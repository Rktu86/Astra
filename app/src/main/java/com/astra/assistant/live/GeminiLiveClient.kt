package com.astra.assistant.live

import android.util.Base64
import com.astra.assistant.domain.model.AssistantConfig
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit

sealed interface GeminiLiveEvent {
    data object Connected : GeminiLiveEvent
    data object SetupComplete : GeminiLiveEvent
    data class AudioChunk(val pcm24k: ByteArray) : GeminiLiveEvent
    data class UserTranscript(val text: String) : GeminiLiveEvent
    data class ModelTranscript(val text: String) : GeminiLiveEvent
    data object Interrupted : GeminiLiveEvent
    data object TurnComplete : GeminiLiveEvent
    data class GoAway(val timeLeft: String?) : GeminiLiveEvent
    data class Disconnected(val code: Int, val reason: String) : GeminiLiveEvent
    data class Error(val message: String) : GeminiLiveEvent
}

/**
 * WebSocket client for the Gemini Live API BidiGenerateContent (v1beta).
 * Supports real-time bidirectional audio, live input/output transcriptions,
 * text chat turns, and instant interruption handling.
 */
class GeminiLiveClient {
    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private var webSocket: WebSocket? = null

    private val _events = MutableSharedFlow<GeminiLiveEvent>(extraBufferCapacity = 128)
    val events: SharedFlow<GeminiLiveEvent> = _events.asSharedFlow()

    val isConnected: Boolean
        get() = webSocket != null

    fun connect(config: AssistantConfig) {
        disconnect()
        val apiKey = config.apiKey.trim()
        if (apiKey.isEmpty()) {
            _events.tryEmit(GeminiLiveEvent.Error("API key missing. Add your Gemini API key in Setup or Settings."))
            return
        }

        val url =
            "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key=$apiKey"
        val request = Request.Builder().url(url).build()

        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                _events.tryEmit(GeminiLiveEvent.Connected)
                sendSetup(webSocket, config)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleServerMessage(text)
            }

            override fun onMessage(webSocket: WebSocket, bytes: okio.ByteString) {
                handleServerMessage(bytes.utf8())
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (this@GeminiLiveClient.webSocket === webSocket) {
                    this@GeminiLiveClient.webSocket = null
                }
                _events.tryEmit(GeminiLiveEvent.Disconnected(code, reason.ifBlank { "Session closed" }))
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (this@GeminiLiveClient.webSocket === webSocket) {
                    this@GeminiLiveClient.webSocket = null
                }
                val codeInfo = response?.let { " (HTTP ${it.code})" }.orEmpty()
                _events.tryEmit(GeminiLiveEvent.Error("Connection failed$codeInfo: ${t.localizedMessage ?: "Unknown error"}"))
            }
        })
    }

    private fun sendSetup(ws: WebSocket, config: AssistantConfig) {
        val modelPath = if (config.modelName.startsWith("models/")) {
            config.modelName
        } else {
            "models/${config.modelName}"
        }

        val payload = buildJsonObject {
            putJsonObject("setup") {
                put("model", modelPath)
                putJsonObject("generationConfig") {
                    put("responseModalities", buildJsonArray { add(JsonPrimitive("AUDIO")) })
                    putJsonObject("speechConfig") {
                        putJsonObject("voiceConfig") {
                            putJsonObject("prebuiltVoiceConfig") {
                                put("voiceName", config.voiceName)
                            }
                        }
                    }
                }
                putJsonObject("systemInstruction") {
                    put("parts", buildJsonArray {
                        add(buildJsonObject { put("text", config.buildSystemInstruction()) })
                    })
                }
                putJsonObject("inputAudioTranscription") {}
                putJsonObject("outputAudioTranscription") {}
            }
        }
        ws.send(payload.toString())
    }

    fun sendAudioChunk(pcm16k: ByteArray) {
        val ws = webSocket ?: return
        val b64 = Base64.encodeToString(pcm16k, Base64.NO_WRAP)
        val payload = buildJsonObject {
            putJsonObject("realtimeInput") {
                putJsonObject("audio") {
                    put("mimeType", "audio/pcm;rate=16000")
                    put("data", b64)
                }
            }
        }
        ws.send(payload.toString())
    }

    fun sendAudioStreamEnd() {
        val ws = webSocket ?: return
        val payload = buildJsonObject {
            putJsonObject("realtimeInput") {
                put("audioStreamEnd", true)
            }
        }
        ws.send(payload.toString())
    }

    fun sendTextMessage(text: String) {
        val ws = webSocket ?: return
        val clean = text.trim()
        if (clean.isEmpty()) return
        val payload = buildJsonObject {
            putJsonObject("realtimeInput") {
                put("text", clean)
            }
        }
        ws.send(payload.toString())
    }

    fun disconnect() {
        val ws = webSocket
        webSocket = null
        ws?.close(1000, "User stopped")
    }

    private fun handleServerMessage(rawJson: String) {
        val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return

        if (root.containsKey("setupComplete")) {
            _events.tryEmit(GeminiLiveEvent.SetupComplete)
            return
        }

        root["goAway"]?.jsonObject?.let { goAway ->
            val timeLeft = goAway["timeLeft"]?.jsonPrimitive?.contentOrNull
            _events.tryEmit(GeminiLiveEvent.GoAway(timeLeft))
            return
        }

        root["error"]?.jsonObject?.let { err ->
            val msg = err["message"]?.jsonPrimitive?.contentOrNull ?: "Gemini Live API error"
            _events.tryEmit(GeminiLiveEvent.Error(msg))
            return
        }

        val serverContent = root["serverContent"]?.jsonObject ?: return
        parseServerContent(serverContent)
    }

    private fun parseServerContent(sc: JsonObject) {
        if (sc["interrupted"]?.jsonPrimitive?.booleanOrNull == true) {
            _events.tryEmit(GeminiLiveEvent.Interrupted)
        }

        sc["inputTranscription"]?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotEmpty() }
            ?.let { _events.tryEmit(GeminiLiveEvent.UserTranscript(it)) }

        sc["outputTranscription"]?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotEmpty() }
            ?.let { _events.tryEmit(GeminiLiveEvent.ModelTranscript(it)) }

        sc["modelTurn"]?.jsonObject?.get("parts")?.jsonArray?.forEach { partEl ->
            val inlineData = partEl.jsonObject["inlineData"]?.jsonObject ?: return@forEach
            val mimeType = inlineData["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val dataB64 = inlineData["data"]?.jsonPrimitive?.contentOrNull ?: return@forEach
            if (mimeType.startsWith("audio/pcm")) {
                val pcmBytes = runCatching { Base64.decode(dataB64, Base64.DEFAULT) }.getOrNull()
                if (pcmBytes != null && pcmBytes.isNotEmpty()) {
                    _events.tryEmit(GeminiLiveEvent.AudioChunk(pcmBytes))
                }
            }
        }

        val turnComplete = sc["turnComplete"]?.jsonPrimitive?.booleanOrNull == true
        val interactionIdle = sc["interactionStatus"]?.jsonPrimitive?.contentOrNull == "IDLE"
        if (turnComplete || interactionIdle) {
            _events.tryEmit(GeminiLiveEvent.TurnComplete)
        }
    }
}
