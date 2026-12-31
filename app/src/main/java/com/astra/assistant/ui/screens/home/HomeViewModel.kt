package com.astra.assistant.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.astra.assistant.audio.PcmAudioPlayer
import com.astra.assistant.audio.PcmAudioRecorder
import com.astra.assistant.data.preferences.SettingsRepository
import com.astra.assistant.domain.model.AssistantConfig
import com.astra.assistant.domain.model.AssistantState
import com.astra.assistant.domain.model.ChatMessage
import com.astra.assistant.domain.model.MessageSender
import com.astra.assistant.live.GeminiLiveClient
import com.astra.assistant.live.GeminiLiveEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val assistantState: AssistantState = AssistantState.IDLE,
    val statusText: String = "Tap orb to talk with Astra",
    val isMuted: Boolean = false,
    val userCaption: String = "",
    val modelCaption: String = "",
    val messages: List<ChatMessage> = emptyList(),
    val config: AssistantConfig = AssistantConfig()
)

class HomeViewModel(
    private val settingsRepository: SettingsRepository,
    private val liveClient: GeminiLiveClient
) : ViewModel() {

    private val audioPlayer = PcmAudioPlayer()
    private val audioRecorder = PcmAudioRecorder { chunk ->
        liveClient.sendAudioChunk(chunk)
    }

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    val orbAmplitude: StateFlow<Float> = combine(
        audioRecorder.amplitude,
        audioPlayer.amplitude
    ) { mic, spk -> maxOf(mic, spk) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0f)

    private val userTranscriptBuffer = StringBuilder()
    private val modelTranscriptBuffer = StringBuilder()

    init {
        viewModelScope.launch {
            settingsRepository.configFlow.collect { cfg ->
                _uiState.update { it.copy(config = cfg) }
            }
        }
        viewModelScope.launch {
            liveClient.events.collect(::handleLiveEvent)
        }
    }

    fun toggleSession() {
        when (_uiState.value.assistantState) {
            AssistantState.IDLE, AssistantState.ERROR -> startVoiceSession()
            else -> stopSession()
        }
    }

    fun startVoiceSession() {
        val cfg = _uiState.value.config
        if (cfg.apiKey.isBlank()) {
            _uiState.update {
                it.copy(
                    assistantState = AssistantState.ERROR,
                    statusText = "Gemini API key missing — add it in Settings"
                )
            }
            return
        }

        userTranscriptBuffer.clear()
        modelTranscriptBuffer.clear()
        _uiState.update {
            it.copy(
                assistantState = AssistantState.CONNECTING,
                statusText = "Connecting to ${cfg.modelName}…",
                userCaption = "",
                modelCaption = "",
                isMuted = false
            )
        }
        audioRecorder.isMuted = false
        audioPlayer.start(viewModelScope)
        liveClient.connect(cfg)
    }

    fun toggleMute() {
        val next = !_uiState.value.isMuted
        audioRecorder.isMuted = next
        if (next && _uiState.value.assistantState == AssistantState.LISTENING) {
            liveClient.sendAudioStreamEnd()
        }
        _uiState.update {
            it.copy(
                isMuted = next,
                statusText = if (next) "Mic muted" else "Listening…"
            )
        }
    }

    fun sendTextMessage(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return

        if (!liveClient.isConnected) {
            val cfg = _uiState.value.config
            if (cfg.apiKey.isBlank()) {
                _uiState.update {
                    it.copy(
                        assistantState = AssistantState.ERROR,
                        statusText = "Add API key in Settings first"
                    )
                }
                return
            }
            startVoiceSession()
        }

        flushUserBufferAsMessage()
        _uiState.update {
            it.copy(
                messages = it.messages + ChatMessage(sender = MessageSender.USER, text = clean),
                assistantState = AssistantState.THINKING,
                statusText = "Thinking…"
            )
        }
        liveClient.sendTextMessage(clean)
    }

    fun stopSession() {
        audioRecorder.stop()
        audioPlayer.stop()
        liveClient.disconnect()
        flushUserBufferAsMessage()
        flushModelBufferAsMessage()
        _uiState.update {
            it.copy(
                assistantState = AssistantState.IDLE,
                statusText = "Stopped • Tap orb to talk",
                isMuted = false
            )
        }
    }

    private fun handleLiveEvent(event: GeminiLiveEvent) {
        when (event) {
            is GeminiLiveEvent.Connected -> {
                _uiState.update { it.copy(statusText = "Configuring Astra…") }
            }

            is GeminiLiveEvent.SetupComplete -> {
                audioRecorder.start(viewModelScope)
                _uiState.update {
                    it.copy(
                        assistantState = AssistantState.LISTENING,
                        statusText = "Listening… Say anything in Hinglish"
                    )
                }
            }

            is GeminiLiveEvent.AudioChunk -> {
                audioPlayer.enqueue(event.pcm24k)
                if (_uiState.value.assistantState != AssistantState.SPEAKING) {
                    _uiState.update {
                        it.copy(
                            assistantState = AssistantState.SPEAKING,
                            statusText = "Astra is speaking…"
                        )
                    }
                }
            }

            is GeminiLiveEvent.UserTranscript -> {
                userTranscriptBuffer.append(event.text)
                _uiState.update { it.copy(userCaption = userTranscriptBuffer.toString().trim()) }
            }

            is GeminiLiveEvent.ModelTranscript -> {
                modelTranscriptBuffer.append(event.text)
                _uiState.update { it.copy(modelCaption = modelTranscriptBuffer.toString().trim()) }
            }

            is GeminiLiveEvent.Interrupted -> {
                audioPlayer.flush()
                flushModelBufferAsMessage()
                _uiState.update {
                    it.copy(
                        assistantState = AssistantState.LISTENING,
                        statusText = "Interrupted • Listening…"
                    )
                }
            }

            is GeminiLiveEvent.TurnComplete -> {
                flushUserBufferAsMessage()
                flushModelBufferAsMessage()
                _uiState.update {
                    it.copy(
                        assistantState = AssistantState.LISTENING,
                        statusText = if (it.isMuted) "Mic muted" else "Listening…"
                    )
                }
            }

            is GeminiLiveEvent.GoAway -> {
                _uiState.update {
                    it.copy(statusText = "Session expiring soon — restart anytime")
                }
            }

            is GeminiLiveEvent.Disconnected -> {
                audioRecorder.stop()
                audioPlayer.stop()
                flushUserBufferAsMessage()
                flushModelBufferAsMessage()
                _uiState.update {
                    it.copy(
                        assistantState = AssistantState.IDLE,
                        statusText = "Tap orb to talk with Astra",
                        isMuted = false
                    )
                }
            }

            is GeminiLiveEvent.Error -> {
                audioRecorder.stop()
                audioPlayer.stop()
                _uiState.update {
                    it.copy(
                        assistantState = AssistantState.ERROR,
                        statusText = event.message
                    )
                }
            }
        }
    }

    private fun flushUserBufferAsMessage() {
        val text = userTranscriptBuffer.toString().trim()
        userTranscriptBuffer.clear()
        if (text.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    messages = it.messages + ChatMessage(sender = MessageSender.USER, text = text),
                    userCaption = ""
                )
            }
        }
    }

    private fun flushModelBufferAsMessage() {
        val text = modelTranscriptBuffer.toString().trim()
        modelTranscriptBuffer.clear()
        if (text.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    messages = it.messages + ChatMessage(sender = MessageSender.ASSISTANT, text = text),
                    modelCaption = ""
                )
            }
        }
    }

    override fun onCleared() {
        stopSession()
        super.onCleared()
    }

    companion object {
        fun factory(
            settingsRepository: SettingsRepository,
            liveClient: GeminiLiveClient
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return HomeViewModel(settingsRepository, liveClient) as T
            }
        }
    }
}
