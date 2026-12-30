package io.openjarvis.android.voice

import android.content.Context
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.Locale
import java.util.UUID

/**
 * Dual-mode TTS player: plays WAV clips returned by OpenJarvis
 * `/v1/speech/synthesize`, or speaks directly using Android [TextToSpeech].
 */
class TtsManager(private val context: Context) {

    private var androidTts: TextToSpeech? = null
    private var ttsReady = false
    private var mediaPlayer: MediaPlayer? = null
    private var tempAudioFile: File? = null

    private val _speakingMessageId = MutableStateFlow<String?>(null)
    val speakingMessageId: StateFlow<String?> = _speakingMessageId.asStateFlow()

    init {
        androidTts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                androidTts?.language = Locale.getDefault()
                androidTts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit
                    override fun onDone(utteranceId: String?) {
                        if (_speakingMessageId.value == utteranceId) {
                            _speakingMessageId.value = null
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        if (_speakingMessageId.value == utteranceId) {
                            _speakingMessageId.value = null
                        }
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        if (_speakingMessageId.value == utteranceId) {
                            _speakingMessageId.value = null
                        }
                    }
                })
                ttsReady = true
            }
        }
    }

    fun playWavBytes(messageId: String, wavBytes: ByteArray): Result<Unit> = runCatching {
        stop()
        val file = File(context.cacheDir, "oj_tts_${UUID.randomUUID()}.wav")
        file.writeBytes(wavBytes)
        tempAudioFile = file
        _speakingMessageId.value = messageId

        val player = MediaPlayer().apply {
            setDataSource(file.absolutePath)
            setOnCompletionListener {
                cleanupPlayer()
                _speakingMessageId.value = null
            }
            setOnErrorListener { _, _, _ ->
                cleanupPlayer()
                _speakingMessageId.value = null
                true
            }
            prepare()
            start()
        }
        mediaPlayer = player
    }

    fun speakOnDevice(messageId: String, text: String, speed: Float = 1.0f): Boolean {
        stop()
        val tts = androidTts ?: return false
        if (!ttsReady) return false
        val cleaned = sanitizeForSpeech(text)
        if (cleaned.isBlank()) return false
        tts.setSpeechRate(speed.coerceIn(0.5f, 2.0f))
        _speakingMessageId.value = messageId
        val result = tts.speak(cleaned, TextToSpeech.QUEUE_FLUSH, null, messageId)
        if (result != TextToSpeech.SUCCESS) {
            _speakingMessageId.value = null
            return false
        }
        return true
    }

    fun stop() {
        runCatching { androidTts?.stop() }
        cleanupPlayer()
        _speakingMessageId.value = null
    }

    fun release() {
        stop()
        runCatching { androidTts?.shutdown() }
        androidTts = null
        ttsReady = false
    }

    private fun cleanupPlayer() {
        mediaPlayer?.let {
            runCatching { it.stop() }
            runCatching { it.release() }
        }
        mediaPlayer = null
        tempAudioFile?.let { runCatching { it.delete() } }
        tempAudioFile = null
    }

    companion object {
        fun sanitizeForSpeech(raw: String): String = raw
            .replace(Regex("```[\\s\\S]*?```"), " code block omitted ")
            .replace(Regex("`([^`]*)`"), "$1")
            .replace(Regex("\\*\\*([^*]+)\\*\\*"), "$1")
            .replace(Regex("\\*([^*]+)\\*"), "$1")
            .replace(Regex("#{1,6}\\s+"), "")
            .replace(Regex("\\[([^\\]]+)]\\([^)]+\\)"), "$1")
            .trim()
    }
}
