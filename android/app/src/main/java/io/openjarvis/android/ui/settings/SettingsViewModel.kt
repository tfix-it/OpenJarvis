package io.openjarvis.android.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import io.openjarvis.android.data.model.ConnectionStatus
import io.openjarvis.android.data.model.ServerSettings
import io.openjarvis.android.data.model.VoiceEngineMode
import io.openjarvis.android.data.repository.OpenJarvisRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val serverUrl: String = ServerSettings.DEFAULT_SERVER_URL,
    val apiKey: String = "",
    val defaultModel: String = "",
    val systemPrompt: String = "",
    val temperature: Float = 0.7f,
    val maxTokens: String = "1024",
    val sttMode: VoiceEngineMode = VoiceEngineMode.AUTO,
    val ttsMode: VoiceEngineMode = VoiceEngineMode.AUTO,
    val autoSpeakResponses: Boolean = false,
    val ttsSpeed: Float = 1.0f,
    val isTesting: Boolean = false,
    val statusMessage: String? = null,
    val statusIsError: Boolean = false,
    val showApiKey: Boolean = false,
)

class SettingsViewModel(
    private val repository: OpenJarvisRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    val connectionStatus: StateFlow<ConnectionStatus> = repository.connectionStatus

    init {
        viewModelScope.launch {
            repository.ensureInitialized()
            val s = repository.currentSettings.value
            _uiState.value = SettingsUiState(
                serverUrl = s.serverUrl,
                apiKey = s.apiKey,
                defaultModel = s.defaultModel,
                systemPrompt = s.systemPrompt,
                temperature = s.temperature,
                maxTokens = s.maxTokens.toString(),
                sttMode = s.sttMode,
                ttsMode = s.ttsMode,
                autoSpeakResponses = s.autoSpeakResponses,
                ttsSpeed = s.ttsSpeed,
            )
        }
    }

    fun updateServerUrl(v: String) = _uiState.update { it.copy(serverUrl = v, statusMessage = null) }
    fun updateApiKey(v: String) = _uiState.update { it.copy(apiKey = v, statusMessage = null) }
    fun toggleApiKeyVisibility() = _uiState.update { it.copy(showApiKey = !it.showApiKey) }
    fun updateDefaultModel(v: String) = _uiState.update { it.copy(defaultModel = v) }
    fun updateSystemPrompt(v: String) = _uiState.update { it.copy(systemPrompt = v) }
    fun updateTemperature(v: Float) = _uiState.update { it.copy(temperature = v) }
    fun updateMaxTokens(v: String) = _uiState.update { it.copy(maxTokens = v.filter(Char::isDigit)) }
    fun updateSttMode(m: VoiceEngineMode) = _uiState.update { it.copy(sttMode = m) }
    fun updateTtsMode(m: VoiceEngineMode) = _uiState.update { it.copy(ttsMode = m) }
    fun updateAutoSpeak(v: Boolean) = _uiState.update { it.copy(autoSpeakResponses = v) }
    fun updateTtsSpeed(v: Float) = _uiState.update { it.copy(ttsSpeed = v) }

    fun saveAndTest() {
        viewModelScope.launch {
            val s = _uiState.value
            val parsedMaxTokens = s.maxTokens.toIntOrNull()?.coerceIn(64, 16384) ?: 1024
            val toSave = ServerSettings(
                serverUrl = s.serverUrl.trim(),
                apiKey = s.apiKey.trim(),
                defaultModel = s.defaultModel.trim(),
                systemPrompt = s.systemPrompt,
                temperature = s.temperature,
                maxTokens = parsedMaxTokens,
                sttMode = s.sttMode,
                ttsMode = s.ttsMode,
                autoSpeakResponses = s.autoSpeakResponses,
                ttsSpeed = s.ttsSpeed,
            )
            _uiState.update { it.copy(isTesting = true, statusMessage = null, maxTokens = parsedMaxTokens.toString()) }
            repository.saveSettings(toSave)
            when (val result = repository.checkConnection()) {
                is ConnectionStatus.Connected -> {
                    val info = buildString {
                        append("Connected (${result.latencyMs}ms)")
                        if (result.model.isNotBlank()) append(" · ${result.model}")
                        if (result.engine.isNotBlank()) append(" [${result.engine}]")
                        append("\nSTT: ${if (result.sttAvailable) result.sttBackend ?: "server" else "on-device fallback"}")
                        append(" · TTS: ${if (result.ttsAvailable) result.ttsBackend ?: "server" else "on-device fallback"}")
                    }
                    _uiState.update {
                        it.copy(
                            isTesting = false,
                            statusMessage = info,
                            statusIsError = false,
                            defaultModel = it.defaultModel.ifBlank { result.model },
                        )
                    }
                }
                is ConnectionStatus.Disconnected -> {
                    _uiState.update {
                        it.copy(
                            isTesting = false,
                            statusMessage = "Saved, but unreachable: ${result.reason}",
                            statusIsError = true,
                        )
                    }
                }
                else -> {
                    _uiState.update {
                        it.copy(
                            isTesting = false,
                            statusMessage = "Settings saved",
                            statusIsError = false,
                        )
                    }
                }
            }
        }
    }

    class Factory(private val repository: OpenJarvisRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            SettingsViewModel(repository) as T
    }
}
