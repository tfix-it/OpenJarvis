package io.openjarvis.android.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import io.openjarvis.android.data.api.SseEvent
import io.openjarvis.android.data.model.ChatRequestMessage
import io.openjarvis.android.data.model.ChatUiMessage
import io.openjarvis.android.data.model.ConnectionStatus
import io.openjarvis.android.data.model.ModelObject
import io.openjarvis.android.data.model.VoiceEngineMode
import io.openjarvis.android.data.repository.OpenJarvisRepository
import io.openjarvis.android.voice.AudioRecorder
import io.openjarvis.android.voice.TtsManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class ChatUiState(
    val messages: List<ChatUiMessage> = emptyList(),
    val inputText: String = "",
    val isStreaming: Boolean = false,
    val isRecordingServerAudio: Boolean = false,
    val isTranscribing: Boolean = false,
    val errorMessage: String? = null,
    val showModelSheet: Boolean = false,
    val isRefreshingModels: Boolean = false,
)

class ChatViewModel(
    private val repository: OpenJarvisRepository,
    val ttsManager: TtsManager,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    val connectionStatus: StateFlow<ConnectionStatus> = repository.connectionStatus
    val models: StateFlow<List<ModelObject>> = repository.models
    val selectedModel: StateFlow<String> = repository.selectedModel
    val settings = repository.currentSettings
    val speakingMessageId: StateFlow<String?> = ttsManager.speakingMessageId

    private var streamJob: Job? = null
    private var recordingJob: Job? = null
    private val audioRecorder = AudioRecorder()

    init {
        viewModelScope.launch {
            repository.checkConnection()
        }
    }

    fun onInputChange(text: String) {
        _uiState.update { it.copy(inputText = text, errorMessage = null) }
    }

    fun appendDictatedText(text: String) {
        if (text.isBlank()) return
        _uiState.update { state ->
            val separator = if (state.inputText.isBlank() || state.inputText.endsWith(" ")) "" else " "
            state.copy(inputText = state.inputText + separator + text.trim(), errorMessage = null)
        }
    }

    fun showError(message: String) {
        _uiState.update { it.copy(errorMessage = message) }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun openModelSheet() {
        _uiState.update { it.copy(showModelSheet = true) }
        refreshModels()
    }

    fun closeModelSheet() {
        _uiState.update { it.copy(showModelSheet = false) }
    }

    fun refreshModels() {
        if (_uiState.value.isRefreshingModels) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingModels = true) }
            repository.refreshModels().onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message ?: "Failed to load models") }
            }
            _uiState.update { it.copy(isRefreshingModels = false) }
        }
    }

    fun selectModel(modelId: String) {
        viewModelScope.launch {
            repository.selectModel(modelId)
            _uiState.update { it.copy(showModelSheet = false) }
        }
    }

    fun toggleAutoSpeak() {
        viewModelScope.launch {
            val next = !repository.currentSettings.value.autoSpeakResponses
            repository.setAutoSpeak(next)
            if (!next) ttsManager.stop()
        }
    }

    fun clearConversation() {
        stopStreaming()
        ttsManager.stop()
        _uiState.update { it.copy(messages = emptyList(), errorMessage = null) }
    }

    fun sendMessage(overrideText: String? = null) {
        val text = (overrideText ?: _uiState.value.inputText).trim()
        if (text.isEmpty() || _uiState.value.isStreaming) return

        val model = repository.selectedModel.value.ifBlank {
            val status = repository.connectionStatus.value
            if (status is ConnectionStatus.Connected) status.model else ""
        }
        if (model.isBlank()) {
            _uiState.update {
                it.copy(errorMessage = "No model selected. Configure your server in Settings or refresh models.")
            }
            return
        }

        val userMsg = ChatUiMessage(
            id = UUID.randomUUID().toString(),
            role = "user",
            content = text,
        )
        val assistantId = UUID.randomUUID().toString()
        val assistantPlaceholder = ChatUiMessage(
            id = assistantId,
            role = "assistant",
            content = "",
            isStreaming = true,
            model = model,
        )

        val history = (_uiState.value.messages + userMsg)
            .filter { !it.isError && it.content.isNotBlank() }
            .map { ChatRequestMessage(role = it.role, content = it.content) }

        _uiState.update {
            it.copy(
                messages = it.messages + userMsg + assistantPlaceholder,
                inputText = if (overrideText == null) "" else it.inputText,
                isStreaming = true,
                errorMessage = null,
            )
        }

        val startedAt = System.currentTimeMillis()
        streamJob?.cancel()
        streamJob = viewModelScope.launch {
            val contentBuffer = StringBuilder()
            var detectedEngine: String? = null
            var detectedTier: String? = null

            try {
                repository.streamChat(model = model, messages = history).collect { event ->
                    when (event) {
                        is SseEvent.Chunk -> {
                            val chunk = event.chunk
                            val deltaText = chunk.choices.firstOrNull()?.delta?.content.orEmpty()
                            if (deltaText.isNotEmpty()) {
                                contentBuffer.append(deltaText)
                            }
                            chunk.telemetry?.engine?.takeIf { it.isNotBlank() }?.let {
                                detectedEngine = it
                            }
                            chunk.complexity?.tier?.takeIf { it.isNotBlank() }?.let {
                                detectedTier = it
                            }
                            val currentText = contentBuffer.toString()
                            updateAssistantMessage(assistantId) { msg ->
                                msg.copy(
                                    content = currentText,
                                    engine = detectedEngine ?: msg.engine,
                                    complexityTier = detectedTier ?: msg.complexityTier,
                                )
                            }
                        }
                        is SseEvent.RawData -> Unit
                        SseEvent.Done -> Unit
                    }
                }
                val latency = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
                val finalContent = contentBuffer.toString()
                updateAssistantMessage(assistantId) { msg ->
                    msg.copy(
                        content = finalContent.ifBlank { "(Empty response)" },
                        isStreaming = false,
                        latencyMs = latency,
                        engine = detectedEngine ?: msg.engine,
                        complexityTier = detectedTier ?: msg.complexityTier,
                    )
                }
                if (repository.currentSettings.value.autoSpeakResponses && finalContent.isNotBlank()) {
                    speakMessage(assistantId, finalContent)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                val latency = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
                updateAssistantMessage(assistantId) { msg ->
                    msg.copy(
                        content = contentBuffer.toString().ifBlank { "(Cancelled)" },
                        isStreaming = false,
                        latencyMs = latency,
                    )
                }
                throw e
            } catch (e: Exception) {
                val errText = e.message ?: "Request failed"
                updateAssistantMessage(assistantId) { msg ->
                    msg.copy(
                        content = if (contentBuffer.isNotEmpty()) {
                            "${contentBuffer}\n\n[Error: $errText]"
                        } else {
                            errText
                        },
                        isStreaming = false,
                        isError = true,
                    )
                }
                _uiState.update { it.copy(errorMessage = errText) }
            } finally {
                _uiState.update { it.copy(isStreaming = false) }
            }
        }
    }

    fun stopStreaming() {
        streamJob?.cancel()
        streamJob = null
        _uiState.update { it.copy(isStreaming = false) }
    }

    fun shouldUseServerStt(): Boolean {
        val mode = repository.currentSettings.value.sttMode
        val conn = repository.connectionStatus.value
        val serverReady = conn is ConnectionStatus.Connected && conn.sttAvailable
        return when (mode) {
            VoiceEngineMode.SERVER -> true
            VoiceEngineMode.DEVICE -> false
            VoiceEngineMode.AUTO -> serverReady
        }
    }

    fun toggleServerRecording() {
        if (_uiState.value.isRecordingServerAudio) {
            audioRecorder.stop()
            return
        }
        recordingJob?.cancel()
        recordingJob = viewModelScope.launch {
            _uiState.update { it.copy(isRecordingServerAudio = true, errorMessage = null) }
            try {
                val wavBytes = audioRecorder.captureWav()
                _uiState.update { it.copy(isRecordingServerAudio = false, isTranscribing = true) }
                if (wavBytes.size <= 44) {
                    _uiState.update { it.copy(isTranscribing = false, errorMessage = "No audio captured") }
                    return@launch
                }
                repository.transcribeAudio(wavBytes)
                    .onSuccess { res ->
                        appendDictatedText(res.text)
                    }
                    .onFailure { err ->
                        _uiState.update {
                            it.copy(errorMessage = err.message ?: "Server transcription failed")
                        }
                    }
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.message ?: "Microphone error") }
            } finally {
                _uiState.update { it.copy(isRecordingServerAudio = false, isTranscribing = false) }
            }
        }
    }

    fun toggleSpeakMessage(messageId: String, text: String) {
        if (ttsManager.speakingMessageId.value == messageId) {
            ttsManager.stop()
            return
        }
        speakMessage(messageId, text)
    }

    private fun speakMessage(messageId: String, text: String) {
        val current = repository.currentSettings.value
        val conn = repository.connectionStatus.value
        val serverReady = conn is ConnectionStatus.Connected && conn.ttsAvailable
        val useServer = when (current.ttsMode) {
            VoiceEngineMode.SERVER -> true
            VoiceEngineMode.DEVICE -> false
            VoiceEngineMode.AUTO -> serverReady
        }

        if (useServer) {
            viewModelScope.launch {
                val cleaned = TtsManager.sanitizeForSpeech(text)
                if (cleaned.isBlank()) return@launch
                repository.synthesizeSpeech(cleaned, current.ttsSpeed)
                    .onSuccess { bytes ->
                        ttsManager.playWavBytes(messageId, bytes).onFailure {
                            if (!ttsManager.speakOnDevice(messageId, text, current.ttsSpeed)) {
                                _uiState.update { s -> s.copy(errorMessage = "Audio playback failed") }
                            }
                        }
                    }
                    .onFailure { err ->
                        if (current.ttsMode == VoiceEngineMode.SERVER ||
                            !ttsManager.speakOnDevice(messageId, text, current.ttsSpeed)
                        ) {
                            _uiState.update { s ->
                                s.copy(errorMessage = err.message ?: "Server TTS unavailable")
                            }
                        }
                    }
            }
        } else {
            if (!ttsManager.speakOnDevice(messageId, text, current.ttsSpeed)) {
                _uiState.update { it.copy(errorMessage = "On-device TTS is not ready yet") }
            }
        }
    }

    private fun updateAssistantMessage(id: String, transform: (ChatUiMessage) -> ChatUiMessage) {
        _uiState.update { state ->
            state.copy(
                messages = state.messages.map { msg -> if (msg.id == id) transform(msg) else msg },
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        streamJob?.cancel()
        recordingJob?.cancel()
        audioRecorder.stop()
        ttsManager.stop()
    }

    class Factory(
        private val repository: OpenJarvisRepository,
        private val ttsManager: TtsManager,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            ChatViewModel(repository, ttsManager) as T
    }
}
