package io.openjarvis.android.data.repository

import io.openjarvis.android.data.api.AgentEventsSocketClient
import io.openjarvis.android.data.api.AgentSocketSignal
import io.openjarvis.android.data.api.ApiException
import io.openjarvis.android.data.api.OpenJarvisApiClient
import io.openjarvis.android.data.api.SseEvent
import io.openjarvis.android.data.model.AgentTask
import io.openjarvis.android.data.model.ChatRequestMessage
import io.openjarvis.android.data.model.ConnectionStatus
import io.openjarvis.android.data.model.ManagedAgent
import io.openjarvis.android.data.model.ModelObject
import io.openjarvis.android.data.model.RegisteredAgentInfo
import io.openjarvis.android.data.model.SavingsResponse
import io.openjarvis.android.data.model.ServerSettings
import io.openjarvis.android.data.model.TelemetryEnergyResponse
import io.openjarvis.android.data.model.TelemetryStatsResponse
import io.openjarvis.android.data.model.TraceItem
import io.openjarvis.android.data.model.TranscribeResponse
import io.openjarvis.android.data.prefs.ServerPreferences
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class OperatorsSnapshot(
    val managedAgents: List<ManagedAgent> = emptyList(),
    val tasksByAgent: Map<String, List<AgentTask>> = emptyMap(),
    val registeredFallback: List<RegisteredAgentInfo> = emptyList(),
    val usingFallback: Boolean = false,
    val healthSummary: String? = null,
)

data class TelemetrySnapshot(
    val stats: TelemetryStatsResponse = TelemetryStatsResponse(),
    val energy: TelemetryEnergyResponse = TelemetryEnergyResponse(),
    val savings: SavingsResponse = SavingsResponse(),
    val traces: List<TraceItem> = emptyList(),
)

class OpenJarvisRepository(
    val preferences: ServerPreferences,
) {
    private val _currentSettings = MutableStateFlow(ServerSettings())
    val currentSettings: StateFlow<ServerSettings> = _currentSettings.asStateFlow()

    private val _connectionStatus = MutableStateFlow<ConnectionStatus>(ConnectionStatus.Checking)
    val connectionStatus: StateFlow<ConnectionStatus> = _connectionStatus.asStateFlow()

    private val _models = MutableStateFlow<List<ModelObject>>(emptyList())
    val models: StateFlow<List<ModelObject>> = _models.asStateFlow()

    private val _selectedModel = MutableStateFlow("")
    val selectedModel: StateFlow<String> = _selectedModel.asStateFlow()

    private val initMutex = Mutex()
    private var initialized = false

    val apiClient = OpenJarvisApiClient(
        baseUrlProvider = { _currentSettings.value.serverUrl },
        apiKeyProvider = { _currentSettings.value.apiKey },
    )

    val agentEventsClient = AgentEventsSocketClient(
        baseUrlProvider = { _currentSettings.value.serverUrl },
        apiKeyProvider = { _currentSettings.value.apiKey },
    )

    fun observeAgentEvents(agentId: String? = null): Flow<AgentSocketSignal> =
        agentEventsClient.observe(agentId)

    suspend fun ensureInitialized() {
        initMutex.withLock {
            if (!initialized) {
                val loaded = preferences.settingsFlow.first()
                _currentSettings.value = loaded
                _selectedModel.value = loaded.defaultModel
                initialized = true
            }
        }
    }

    suspend fun saveSettings(settings: ServerSettings) {
        preferences.save(settings)
        _currentSettings.value = settings
        if (settings.defaultModel.isNotBlank()) {
            _selectedModel.value = settings.defaultModel
        }
    }

    suspend fun selectModel(modelId: String) {
        _selectedModel.value = modelId
        preferences.updateDefaultModel(modelId)
        _currentSettings.value = _currentSettings.value.copy(defaultModel = modelId)
    }

    suspend fun setAutoSpeak(enabled: Boolean) {
        preferences.updateAutoSpeak(enabled)
        _currentSettings.value = _currentSettings.value.copy(autoSpeakResponses = enabled)
    }

    suspend fun checkConnection(): ConnectionStatus {
        ensureInitialized()
        val url = _currentSettings.value.serverUrl.trim()
        if (url.isEmpty()) {
            _connectionStatus.value = ConnectionStatus.Unconfigured
            return _connectionStatus.value
        }
        _connectionStatus.value = ConnectionStatus.Checking
        val started = System.currentTimeMillis()
        return try {
            apiClient.getHealth()
            val latency = (System.currentTimeMillis() - started).coerceAtLeast(1L)

            val (info, sttHealth, ttsHealth) = coroutineScope {
                val infoDeferred = async { runCatching { apiClient.getServerInfo() }.getOrNull() }
                val sttDeferred = async { runCatching { apiClient.getSpeechHealth() }.getOrNull() }
                val ttsDeferred = async { runCatching { apiClient.getTtsHealth() }.getOrNull() }
                Triple(infoDeferred.await(), sttDeferred.await(), ttsDeferred.await())
            }

            // Refresh models opportunistically
            runCatching { apiClient.listModels() }.onSuccess { list ->
                _models.value = list
                if (_selectedModel.value.isBlank() || list.none { it.id == _selectedModel.value }) {
                    val preferred = info?.model?.takeIf { m -> list.any { it.id == m } }
                        ?: list.firstOrNull()?.id
                        ?: info?.model.orEmpty()
                    if (preferred.isNotBlank()) {
                        _selectedModel.value = preferred
                    }
                }
            }

            val connected = ConnectionStatus.Connected(
                model = info?.model.orEmpty().ifBlank { _selectedModel.value },
                engine = info?.engine.orEmpty(),
                agent = info?.agent,
                latencyMs = latency,
                sttAvailable = sttHealth?.available == true,
                sttBackend = sttHealth?.backend,
                ttsAvailable = ttsHealth?.available == true,
                ttsBackend = ttsHealth?.backend,
            )
            _connectionStatus.value = connected
            connected
        } catch (e: Exception) {
            val status = ConnectionStatus.Disconnected(e.message ?: "Unable to reach server")
            _connectionStatus.value = status
            status
        }
    }

    suspend fun refreshModels(): Result<List<ModelObject>> {
        ensureInitialized()
        return runCatching {
            val list = apiClient.listModels()
            _models.value = list
            if (_selectedModel.value.isBlank() && list.isNotEmpty()) {
                _selectedModel.value = list.first().id
            }
            list
        }
    }

    fun streamChat(
        model: String,
        messages: List<ChatRequestMessage>,
    ): Flow<SseEvent> {
        val settings = _currentSettings.value
        val withSystem = if (settings.systemPrompt.isNotBlank() && messages.none { it.role == "system" }) {
            listOf(ChatRequestMessage(role = "system", content = settings.systemPrompt.trim())) + messages
        } else {
            messages
        }
        return apiClient.streamChat(
            model = model,
            messages = withSystem,
            temperature = settings.temperature,
            maxTokens = settings.maxTokens,
        )
    }

    suspend fun fetchOperators(): Result<OperatorsSnapshot> {
        ensureInitialized()
        return runCatching {
            try {
                val agents = apiClient.listManagedAgents()
                val tasksMap = coroutineScope {
                    agents.associate { agent ->
                        agent.id to async {
                            runCatching { apiClient.listAgentTasks(agent.id) }.getOrDefault(emptyList())
                        }
                    }.mapValues { it.value.await() }
                }
                val health = runCatching { apiClient.getAgentsHealth() }.getOrNull()
                val summary = health?.let { h ->
                    buildString {
                        if (h.status != null) append(h.status.replaceFirstChar(Char::uppercase))
                        h.running?.let { if (isNotEmpty()) append(" · "); append("$it running") }
                        h.paused?.let { if (isNotEmpty()) append(" · "); append("$it paused") }
                        h.errors?.let { if (it > 0) append(" · $it errors") }
                    }.ifBlank { null }
                }
                OperatorsSnapshot(
                    managedAgents = agents,
                    tasksByAgent = tasksMap,
                    usingFallback = false,
                    healthSummary = summary,
                )
            } catch (e: ApiException) {
                if (e.statusCode == 404 || e.statusCode == 501) {
                    val fallback = apiClient.listFallbackAgents()
                    OperatorsSnapshot(
                        registeredFallback = fallback.registered,
                        usingFallback = true,
                        healthSummary = "Agent Manager not mounted — showing registered agents",
                    )
                } else {
                    throw e
                }
            }
        }
    }

    suspend fun runAgent(agentId: String): Result<Unit> = runCatching {
        apiClient.runManagedAgent(agentId)
    }

    suspend fun pauseAgent(agentId: String): Result<Unit> = runCatching {
        apiClient.pauseManagedAgent(agentId)
    }

    suspend fun resumeAgent(agentId: String): Result<Unit> = runCatching {
        apiClient.resumeManagedAgent(agentId)
    }

    suspend fun fetchTelemetry(traceLimit: Int = 30): Result<TelemetrySnapshot> {
        ensureInitialized()
        return runCatching {
            coroutineScope {
                val statsDef = async { apiClient.getTelemetryStats() }
                val energyDef = async { apiClient.getTelemetryEnergy() }
                val savingsDef = async { apiClient.getSavings() }
                val tracesDef = async { apiClient.listTraces(limit = traceLimit) }
                TelemetrySnapshot(
                    stats = statsDef.await(),
                    energy = energyDef.await(),
                    savings = savingsDef.await(),
                    traces = tracesDef.await(),
                )
            }
        }
    }

    suspend fun fetchTraceDetail(traceId: String): Result<TraceItem> {
        ensureInitialized()
        return runCatching { apiClient.getTrace(traceId) }
    }

    suspend fun resetTelemetry(): Result<Int> = runCatching {
        apiClient.resetTelemetry().recordsCleared
    }

    suspend fun transcribeAudio(wavBytes: ByteArray): Result<TranscribeResponse> = runCatching {
        apiClient.transcribeAudio(wavBytes)
    }

    suspend fun synthesizeSpeech(text: String, speed: Float): Result<ByteArray> = runCatching {
        apiClient.synthesizeSpeech(text = text, speed = speed)
    }
}
