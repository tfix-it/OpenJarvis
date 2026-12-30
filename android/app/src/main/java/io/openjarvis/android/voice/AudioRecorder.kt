package io.openjarvis.android.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Captures mono 16-bit PCM microphone audio and wraps it in a WAV container
 * for upload to the OpenJarvis `/v1/speech/transcribe` endpoint.
 */
class AudioRecorder(
    private val sampleRateHz: Int = 16_000,
) {
    private val active = AtomicBoolean(false)

    val isRecording: Boolean
        get() = active.get()

    @SuppressLint("MissingPermission")
    suspend fun captureWav(maxMillis: Long = 30_000L): ByteArray = withContext(Dispatchers.IO) {
        val channel = AudioFormat.CHANNEL_IN_MONO
        val encoding = AudioFormat.ENCODING_PCM_16BIT
        val minSize = AudioRecord.getMinBufferSize(sampleRateHz, channel, encoding)
        check(minSize > 0) { "Device does not support $sampleRateHz Hz mono PCM recording" }

        val chunkBytes = maxOf(minSize * 2, 4096)
        val recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            sampleRateHz,
            channel,
            encoding,
            chunkBytes,
        )
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            error("Unable to initialize microphone recorder")
        }

        val captured = ByteArrayOutputStream(sampleRateHz * 2)
        val scratch = ByteArray(chunkBytes)
        val deadline = System.currentTimeMillis() + maxMillis
        active.set(true)

        try {
            recorder.startRecording()
            while (active.get() && currentCoroutineContext().isActive && System.currentTimeMillis() < deadline) {
                val count = recorder.read(scratch, 0, scratch.size)
                if (count > 0) {
                    captured.write(scratch, 0, count)
                }
            }
        } finally {
            active.set(false)
            runCatching { recorder.stop() }
            recorder.release()
        }

        WavEncoder.encodePcm16Mono(captured.toByteArray(), sampleRate = sampleRateHz)
    }

    fun stop() {
        active.set(false)
    }
}
