package com.astra.assistant.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sqrt

/**
 * Streams 24 kHz, 16-bit little-endian, mono PCM audio returned by Gemini Live API.
 * Supports instant flush() for interruption / Stop button.
 */
class PcmAudioPlayer(
    private val sampleRate: Int = 24_000
) {
    private var audioTrack: AudioTrack? = null
    private var playJob: Job? = null
    private var queue = Channel<ByteArray>(capacity = Channel.UNLIMITED)
    private var skipLeadingSilenceCheck = true

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    fun start(scope: CoroutineScope) {
        if (playJob?.isActive == true) return
        ensureAudioTrack()
        queue = Channel(capacity = Channel.UNLIMITED)

        playJob = scope.launch(Dispatchers.IO) {
            for (chunk in queue) {
                if (!isActive) break
                val track = audioTrack ?: continue
                if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
                    runCatching { track.play() }
                }
                _amplitude.value = computeRmsAmplitude(chunk)
                runCatching { track.write(chunk, 0, chunk.size) }
            }
            _amplitude.value = 0f
        }
    }

    fun enqueue(pcm24k: ByteArray) {
        if (pcm24k.isEmpty()) return
        // Filter tiny leading zero-byte PCM chunks per Gemini Live API best practices
        if (skipLeadingSilenceCheck) {
            if (pcm24k.size <= 4 && pcm24k.all { it == 0.toByte() }) return
            skipLeadingSilenceCheck = false
        }
        queue.trySend(pcm24k)
    }

    /** Immediately drops buffered audio for snappy barge-in / interruption. */
    fun flush() {
        skipLeadingSilenceCheck = true
        while (queue.tryReceive().isSuccess) {
            // drain
        }
        _amplitude.value = 0f
        audioTrack?.let { track ->
            runCatching {
                track.pause()
                track.flush()
                track.play()
            }
        }
    }

    fun stop() {
        playJob?.cancel()
        playJob = null
        queue.close()
        _amplitude.value = 0f
        skipLeadingSilenceCheck = true
        runCatching {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.release()
        }
        audioTrack = null
    }

    private fun ensureAudioTrack() {
        if (audioTrack != null) return
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val bufferSize = maxOf(minBuf * 2, sampleRate / 2)

        audioTrack = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(bufferSize)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
    }

    private fun computeRmsAmplitude(pcm16Le: ByteArray): Float {
        if (pcm16Le.size < 2) return 0f
        var sum = 0.0
        val sampleCount = pcm16Le.size / 2
        var i = 0
        while (i + 1 < pcm16Le.size) {
            val lo = pcm16Le[i].toInt() and 0xFF
            val hi = pcm16Le[i + 1].toInt()
            val sample = (hi shl 8) or lo
            val normalized = sample / 32768.0
            sum += normalized * normalized
            i += 2
        }
        val rms = sqrt(sum / sampleCount).toFloat()
        return (rms * 3.5f).coerceIn(0f, 1f)
    }
}
