package io.openjarvis.android.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

// ---------------------------------------------------------------------------
// Server health & metadata
// ---------------------------------------------------------------------------

@Serializable
data class HealthResponse(
    val status: String = "unknown",
)

@Serializable
data class ServerInfoResponse(
    val model: String = "",
    val agent: String? = null,
    val engine: String = "",
)

@Serializable
data class SpeechHealthResponse(
    val available: Boolean = false,
    val backend: String? = null,
    @SerialName("voice_id") val voiceId: String? = null,
    val speed: Float? = null,
    val reason: String? = null,
)

@Serializable
data class TranscribeResponse(
    val text: String = "",
    val language: String? = null,
    val confidence: Double? = null,
    @SerialName("duration_seconds") val durationSeconds: Double? = null,
)

@Serializable
data class SynthesizeRequest(
    val text: String,
    @SerialName("voice_id") val voiceId: String? = null,
    val speed: Float? = null,
)

// ---------------------------------------------------------------------------
// Models & chat completions
// ---------------------------------------------------------------------------

@Serializable
data class ModelObject(
    val id: String,
    val `object`: String = "model",
    val created: Long = 0L,
    @SerialName("owned_by") val ownedBy: String = "openjarvis",
)

@Serializable
data class ModelListResponse(
    val `object`: String = "list",
    val data: List<ModelObject> = emptyList(),
)

@Serializable
data class ChatRequestMessage(
    val role: String,
    val content: String,
)

@Serializable
data class ChatCompletionRequest(
    val model: String,
    val messages: List<ChatRequestMessage>,
    val temperature: Float = 0.7f,
    @SerialName("max_tokens") val maxTokens: Int = 1024,
    val stream: Boolean = true,
)

@Serializable
data class DeltaMessage(
    val role: String? = null,
    val content: String? = null,
)

@Serializable
data class StreamChoice(
    val index: Int = 0,
    val delta: DeltaMessage = DeltaMessage(),
    @SerialName("finish_reason") val finishReason: String? = null,
)

@Serializable
data class StreamTelemetry(
    val engine: String? = null,
    @SerialName("tokens_per_second") val tokensPerSecond: Double? = null,
)

@Serializable
data class ComplexityInfo(
    val score: Double = 0.0,
    val tier: String = "",
    @SerialName("suggested_max_tokens") val suggestedMaxTokens: Int = 0,
)

@Serializable
data class ChatCompletionChunk(
    val id: String = "",
    val `object`: String = "chat.completion.chunk",
    val created: Long = 0L,
    val model: String = "",
    val choices: List<StreamChoice> = emptyList(),
    val telemetry: StreamTelemetry? = null,
    val complexity: ComplexityInfo? = null,
)

data class ChatUiMessage(
    val id: String,
    val role: String,
    val content: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val isStreaming: Boolean = false,
    val isError: Boolean = false,
    val model: String? = null,
    val engine: String? = null,
    val latencyMs: Long? = null,
    val complexityTier: String? = null,
)

// ---------------------------------------------------------------------------
// Operators / Managed Agents & Tasks
// ---------------------------------------------------------------------------

@Serializable
data class ManagedAgentListResponse(
    val agents: List<ManagedAgent> = emptyList(),
)

@Serializable
data class ManagedAgent(
    val id: String = "",
    val name: String = "",
    @SerialName("agent_type") val agentType: String = "",
    val status: String = "idle",
    @SerialName("summary_memory") val summaryMemory: String = "",
    @SerialName("current_activity") val currentActivity: String = "",
    @SerialName("created_at") val createdAt: Double? = null,
    @SerialName("updated_at") val updatedAt: Double? = null,
    @SerialName("last_run_at") val lastRunAt: Double? = null,
    @SerialName("last_activity_at") val lastActivityAt: Double? = null,
    @SerialName("total_runs") val totalRuns: Int = 0,
    @SerialName("total_tokens") val totalTokens: Long = 0L,
    @SerialName("total_cost") val totalCost: Double = 0.0,
    @SerialName("input_tokens") val inputTokens: Long = 0L,
    @SerialName("output_tokens") val outputTokens: Long = 0L,
    @SerialName("stall_retries") val stallRetries: Int = 0,
    val config: JsonObject = JsonObject(emptyMap()),
)

@Serializable
data class AgentTaskListResponse(
    val tasks: List<AgentTask> = emptyList(),
)

@Serializable
data class AgentTask(
    val id: String = "",
    @SerialName("agent_id") val agentId: String = "",
    val description: String = "",
    val status: String = "pending",
    val progress: JsonObject = JsonObject(emptyMap()),
    val findings: List<JsonElement> = emptyList(),
    @SerialName("created_at") val createdAt: Double? = null,
)

@Serializable
data class RegisteredAgentInfo(
    val key: String = "",
    val `class`: String = "",
    @SerialName("accepts_tools") val acceptsTools: Boolean = false,
)

@Serializable
data class SimpleAgentsFallbackResponse(
    val registered: List<RegisteredAgentInfo> = emptyList(),
    val running: List<JsonObject> = emptyList(),
)

@Serializable
data class AgentsHealthResponse(
    val status: String? = null,
    val healthy: Boolean? = null,
    val running: Int? = null,
    val paused: Int? = null,
    val errors: Int? = null,
)

// ---------------------------------------------------------------------------
// Telemetry, Energy & Savings
// ---------------------------------------------------------------------------

@Serializable
data class TelemetryStatsResponse(
    @SerialName("total_requests") val totalRequests: Int = 0,
    @SerialName("total_tokens") val totalTokens: Long = 0L,
    @SerialName("total_cost") val totalCost: Double = 0.0,
    @SerialName("total_latency") val totalLatency: Double = 0.0,
    @SerialName("total_energy_joules") val totalEnergyJoules: Double = 0.0,
    @SerialName("avg_throughput_tok_per_sec") val avgThroughputTokPerSec: Double = 0.0,
    @SerialName("avg_gpu_utilization_pct") val avgGpuUtilizationPct: Double = 0.0,
    @SerialName("avg_energy_per_output_token_joules") val avgEnergyPerOutputTokenJoules: Double = 0.0,
    @SerialName("avg_throughput_per_watt") val avgThroughputPerWatt: Double = 0.0,
    @SerialName("total_prefill_energy_joules") val totalPrefillEnergyJoules: Double = 0.0,
    @SerialName("total_decode_energy_joules") val totalDecodeEnergyJoules: Double = 0.0,
    @SerialName("total_ane_energy_joules") val totalAneEnergyJoules: Double = 0.0,
    @SerialName("total_soc_energy_joules") val totalSocEnergyJoules: Double = 0.0,
    @SerialName("avg_mean_itl_ms") val avgMeanItlMs: Double = 0.0,
    @SerialName("avg_median_itl_ms") val avgMedianItlMs: Double = 0.0,
    @SerialName("avg_p95_itl_ms") val avgP95ItlMs: Double = 0.0,
    val error: String? = null,
)

@Serializable
data class TelemetryEnergyResponse(
    @SerialName("total_energy_j") val totalEnergyJ: Double = 0.0,
    @SerialName("energy_per_token_j") val energyPerTokenJ: Double = 0.0,
    @SerialName("avg_power_w") val avgPowerW: Double = 0.0,
    @SerialName("cpu_temp_c") val cpuTempC: Double? = null,
    @SerialName("gpu_temp_c") val gpuTempC: Double? = null,
    val error: String? = null,
)

@Serializable
data class ProviderSavings(
    val provider: String = "",
    val label: String = "",
    @SerialName("input_cost") val inputCost: Double = 0.0,
    @SerialName("output_cost") val outputCost: Double = 0.0,
    @SerialName("total_cost") val totalCost: Double = 0.0,
    @SerialName("energy_wh") val energyWh: Double = 0.0,
    @SerialName("energy_joules") val energyJoules: Double = 0.0,
    val flops: Double = 0.0,
)

@Serializable
data class SavingsResponse(
    @SerialName("total_calls") val totalCalls: Int = 0,
    @SerialName("total_prompt_tokens") val totalPromptTokens: Long = 0L,
    @SerialName("total_completion_tokens") val totalCompletionTokens: Long = 0L,
    @SerialName("total_tokens") val totalTokens: Long = 0L,
    @SerialName("local_cost") val localCost: Double = 0.0,
    @SerialName("per_provider") val perProvider: List<ProviderSavings> = emptyList(),
    @SerialName("monthly_projection") val monthlyProjection: Map<String, Double> = emptyMap(),
    @SerialName("session_duration_hours") val sessionDurationHours: Double = 0.0,
    @SerialName("avg_cost_per_query") val avgCostPerQuery: Map<String, Double> = emptyMap(),
)

@Serializable
data class ResetTelemetryResponse(
    val status: String = "ok",
    @SerialName("records_cleared") val recordsCleared: Int = 0,
)

// ---------------------------------------------------------------------------
// Traces
// ---------------------------------------------------------------------------

@Serializable
data class TraceListResponse(
    val traces: List<TraceItem> = emptyList(),
    val error: String? = null,
)

@Serializable
data class TraceStep(
    @SerialName("step_type") val stepType: String = "",
    @SerialName("duration_ms") val durationMs: Long = 0L,
    val data: JsonObject = JsonObject(emptyMap()),
    val error: String? = null,
)

@Serializable
data class TraceItem(
    val id: String = "",
    val query: String = "",
    val agent: String = "",
    val model: String = "",
    val engine: String = "",
    val result: String = "",
    val outcome: String = "",
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("duration_ms") val durationMs: Long = 0L,
    @SerialName("total_tokens") val totalTokens: Int = 0,
    val steps: List<TraceStep> = emptyList(),
)

// ---------------------------------------------------------------------------
// Voice & Connection preferences / status
// ---------------------------------------------------------------------------

enum class VoiceEngineMode(val label: String) {
    AUTO("Auto (Server → Device)"),
    DEVICE("On-device"),
    SERVER("Server"),
}

data class ServerSettings(
    val serverUrl: String = DEFAULT_SERVER_URL,
    val apiKey: String = "",
    val defaultModel: String = "",
    val systemPrompt: String = "",
    val temperature: Float = 0.7f,
    val maxTokens: Int = 1024,
    val sttMode: VoiceEngineMode = VoiceEngineMode.AUTO,
    val ttsMode: VoiceEngineMode = VoiceEngineMode.AUTO,
    val autoSpeakResponses: Boolean = false,
    val ttsSpeed: Float = 1.0f,
) {
    companion object {
        const val DEFAULT_SERVER_URL = "http://10.0.2.2:8000"
    }
}

sealed class ConnectionStatus {
    data object Checking : ConnectionStatus()
    data object Unconfigured : ConnectionStatus()
    data class Connected(
        val model: String = "",
        val engine: String = "",
        val agent: String? = null,
        val latencyMs: Long = 0L,
        val sttAvailable: Boolean = false,
        val sttBackend: String? = null,
        val ttsAvailable: Boolean = false,
        val ttsBackend: String? = null,
    ) : ConnectionStatus()
    data class Disconnected(val reason: String) : ConnectionStatus()
}
