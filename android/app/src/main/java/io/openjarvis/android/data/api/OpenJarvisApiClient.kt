package io.openjarvis.android.data.api

import io.openjarvis.android.data.model.AgentTask
import io.openjarvis.android.data.model.AgentTaskListResponse
import io.openjarvis.android.data.model.AgentsHealthResponse
import io.openjarvis.android.data.model.ChatCompletionRequest
import io.openjarvis.android.data.model.ChatRequestMessage
import io.openjarvis.android.data.model.HealthResponse
import io.openjarvis.android.data.model.ManagedAgent
import io.openjarvis.android.data.model.ManagedAgentListResponse
import io.openjarvis.android.data.model.ModelListResponse
import io.openjarvis.android.data.model.ModelObject
import io.openjarvis.android.data.model.ResetTelemetryResponse
import io.openjarvis.android.data.model.SavingsResponse
import io.openjarvis.android.data.model.ServerInfoResponse
import io.openjarvis.android.data.model.SimpleAgentsFallbackResponse
import io.openjarvis.android.data.model.SpeechHealthResponse
import io.openjarvis.android.data.model.SynthesizeRequest
import io.openjarvis.android.data.model.TelemetryEnergyResponse
import io.openjarvis.android.data.model.TelemetryStatsResponse
import io.openjarvis.android.data.model.TraceItem
import io.openjarvis.android.data.model.TraceListResponse
import io.openjarvis.android.data.model.TranscribeResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.time.ZoneId
import java.util.concurrent.TimeUnit

class ApiException(
    val statusCode: Int,
    override val message: String,
) : IOException(message)

class OpenJarvisApiClient(
    private val baseUrlProvider: () -> String,
    private val apiKeyProvider: () -> String,
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val streamingClient: OkHttpClient = defaultStreamingClient(httpClient),
    private val json: Json = SseParser.DefaultJson,
    private val timeZoneProvider: () -> String = { ZoneId.systemDefault().id },
) {

    fun normalizedBaseUrl(raw: String = baseUrlProvider()): String {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isEmpty()) return ""
        val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "http://$trimmed"
        }
        return withScheme.removeSuffix("/v1").trimEnd('/')
    }

    private fun buildRequest(path: String, builder: Request.Builder.() -> Unit = {}): Request {
        val base = normalizedBaseUrl()
        if (base.isEmpty()) {
            throw ApiException(0, "Server URL is not configured")
        }
        val reqBuilder = Request.Builder()
            .url("$base$path")
            .header("Accept", "application/json")
            .header("X-Timezone", timeZoneProvider())

        val key = apiKeyProvider().trim()
        if (key.isNotEmpty()) {
            reqBuilder.header("Authorization", "Bearer $key")
        }
        reqBuilder.builder()
        return reqBuilder.build()
    }

    private suspend fun <T> executeJson(
        request: Request,
        serializer: KSerializer<T>,
        client: OkHttpClient = httpClient,
    ): T = withContext(Dispatchers.IO) {
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw ApiException(response.code, parseErrorMessage(response.code, body))
            }
            json.decodeFromString(serializer, body)
        }
    }

    private suspend fun executeUnit(
        request: Request,
        client: OkHttpClient = httpClient,
    ): String = withContext(Dispatchers.IO) {
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw ApiException(response.code, parseErrorMessage(response.code, body))
            }
            body
        }
    }

    private fun parseErrorMessage(code: Int, body: String): String {
        val detail = runCatching {
            val obj = json.parseToJsonElement(body)
            val str = obj.toString()
            Regex("\"detail\"\\s*:\\s*\"([^\"]+)\"").find(str)?.groupValues?.getOrNull(1)
        }.getOrNull()
        return when {
            !detail.isNullOrBlank() -> "HTTP $code: $detail"
            code == 401 -> "HTTP 401: Unauthorized — check your API key"
            code == 404 -> "HTTP 404: Endpoint not available on this server"
            code == 501 -> "HTTP 501: Feature not configured on server"
            code == 503 -> "HTTP 503: Server engine unavailable"
            else -> "HTTP $code: ${body.take(160).ifBlank { "Request failed" }}"
        }
    }

    // -----------------------------------------------------------------------
    // Health, Info & Models
    // -----------------------------------------------------------------------

    suspend fun getHealth(): HealthResponse =
        executeJson(buildRequest("/health"), HealthResponse.serializer())

    suspend fun getServerInfo(): ServerInfoResponse =
        executeJson(buildRequest("/v1/info"), ServerInfoResponse.serializer())

    suspend fun listModels(): List<ModelObject> =
        executeJson(buildRequest("/v1/models"), ModelListResponse.serializer()).data

    // -----------------------------------------------------------------------
    // Streaming Chat Completions (SSE)
    // -----------------------------------------------------------------------

    fun streamChat(
        model: String,
        messages: List<ChatRequestMessage>,
        temperature: Float = 0.7f,
        maxTokens: Int = 1024,
    ): Flow<SseEvent> = flow {
        val payload = json.encodeToString(
            ChatCompletionRequest.serializer(),
            ChatCompletionRequest(
                model = model,
                messages = messages,
                temperature = temperature,
                maxTokens = maxTokens,
                stream = true,
            ),
        )
        val request = buildRequest("/v1/chat/completions") {
            header("Accept", "text/event-stream")
            header("Cache-Control", "no-cache")
            post(payload.toRequestBody(JSON_MEDIA_TYPE))
        }
        val call: Call = streamingClient.newCall(request)
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    val errBody = response.body?.string().orEmpty()
                    throw ApiException(response.code, parseErrorMessage(response.code, errBody))
                }
                val source = response.body?.source()
                    ?: throw ApiException(response.code, "Empty streaming response")
                val parser = SseParser(json)
                while (currentCoroutineContext().isActive && !source.exhausted()) {
                    val line = source.readUtf8Line() ?: break
                    val event = parser.parseLine(line) ?: continue
                    emit(event)
                    if (event is SseEvent.Done) break
                }
            }
        } finally {
            call.cancel()
        }
    }.flowOn(Dispatchers.IO)

    // -----------------------------------------------------------------------
    // Operators / Managed Agents & Tasks
    // -----------------------------------------------------------------------

    suspend fun listManagedAgents(): List<ManagedAgent> =
        executeJson(buildRequest("/v1/managed-agents"), ManagedAgentListResponse.serializer()).agents

    suspend fun listFallbackAgents(): SimpleAgentsFallbackResponse =
        executeJson(buildRequest("/v1/agents"), SimpleAgentsFallbackResponse.serializer())

    suspend fun getAgentsHealth(): AgentsHealthResponse =
        executeJson(buildRequest("/v1/agents/health"), AgentsHealthResponse.serializer())

    suspend fun listAgentTasks(agentId: String): List<AgentTask> =
        executeJson(
            buildRequest("/v1/managed-agents/$agentId/tasks"),
            AgentTaskListResponse.serializer(),
        ).tasks

    suspend fun runManagedAgent(agentId: String): String =
        executeUnit(
            buildRequest("/v1/managed-agents/$agentId/run") {
                post(EMPTY_JSON.toRequestBody(JSON_MEDIA_TYPE))
            },
        )

    suspend fun pauseManagedAgent(agentId: String): String =
        executeUnit(
            buildRequest("/v1/managed-agents/$agentId/pause") {
                post(EMPTY_JSON.toRequestBody(JSON_MEDIA_TYPE))
            },
        )

    suspend fun resumeManagedAgent(agentId: String): String =
        executeUnit(
            buildRequest("/v1/managed-agents/$agentId/resume") {
                post(EMPTY_JSON.toRequestBody(JSON_MEDIA_TYPE))
            },
        )

    // -----------------------------------------------------------------------
    // Telemetry, Energy, Savings & Traces
    // -----------------------------------------------------------------------

    suspend fun getTelemetryStats(): TelemetryStatsResponse =
        executeJson(buildRequest("/v1/telemetry/stats"), TelemetryStatsResponse.serializer())

    suspend fun getTelemetryEnergy(): TelemetryEnergyResponse =
        executeJson(buildRequest("/v1/telemetry/energy"), TelemetryEnergyResponse.serializer())

    suspend fun getSavings(): SavingsResponse =
        executeJson(buildRequest("/v1/savings"), SavingsResponse.serializer())

    suspend fun resetTelemetry(): ResetTelemetryResponse =
        executeJson(
            buildRequest("/v1/telemetry/reset") {
                post(EMPTY_JSON.toRequestBody(JSON_MEDIA_TYPE))
            },
            ResetTelemetryResponse.serializer(),
        )

    suspend fun listTraces(limit: Int = 30): List<TraceItem> =
        executeJson(buildRequest("/v1/traces?limit=$limit"), TraceListResponse.serializer()).traces

    suspend fun getTrace(traceId: String): TraceItem =
        executeJson(buildRequest("/v1/traces/$traceId"), TraceItem.serializer())

    // -----------------------------------------------------------------------
    // Speech (STT / TTS)
    // -----------------------------------------------------------------------

    suspend fun getSpeechHealth(): SpeechHealthResponse =
        executeJson(buildRequest("/v1/speech/health"), SpeechHealthResponse.serializer())

    suspend fun getTtsHealth(): SpeechHealthResponse =
        executeJson(buildRequest("/v1/speech/tts/health"), SpeechHealthResponse.serializer())

    suspend fun transcribeAudio(
        audioBytes: ByteArray,
        filename: String = "recording.wav",
        language: String? = null,
    ): TranscribeResponse {
        val multipartBuilder = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "file",
                filename,
                audioBytes.toRequestBody("audio/wav".toMediaType()),
            )
        if (!language.isNullOrBlank()) {
            multipartBuilder.addFormDataPart("language", language)
        }
        val request = buildRequest("/v1/speech/transcribe") {
            post(multipartBuilder.build())
        }
        return executeJson(request, TranscribeResponse.serializer())
    }

    suspend fun synthesizeSpeech(
        text: String,
        voiceId: String? = null,
        speed: Float? = null,
    ): ByteArray = withContext(Dispatchers.IO) {
        val payload = json.encodeToString(
            SynthesizeRequest.serializer(),
            SynthesizeRequest(text = text, voiceId = voiceId, speed = speed),
        )
        val request = buildRequest("/v1/speech/synthesize") {
            header("Accept", "audio/wav")
            post(payload.toRequestBody(JSON_MEDIA_TYPE))
        }
        streamingClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val errBody = response.body?.string().orEmpty()
                throw ApiException(response.code, parseErrorMessage(response.code, errBody))
            }
            response.body?.bytes() ?: throw ApiException(response.code, "Empty audio response")
        }
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private const val EMPTY_JSON = "{}"

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()

        fun defaultStreamingClient(base: OkHttpClient): OkHttpClient = base.newBuilder()
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }
}
