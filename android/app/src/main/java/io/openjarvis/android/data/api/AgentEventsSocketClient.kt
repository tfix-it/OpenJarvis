package io.openjarvis.android.data.api

import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.net.URLEncoder
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import kotlin.math.min

@Serializable
data class AgentEvent(
    val type: String = "",
    val timestamp: Double = 0.0,
    val data: JsonObject = JsonObject(emptyMap()),
) {
    val agentId: String?
        get() = str("agent_id") ?: str("agent")

    val toolName: String?
        get() = str("tool") ?: str("tool_name") ?: str("name")

    val errorDetail: String?
        get() = str("error") ?: str("reason") ?: str("message")

    val isError: Boolean
        get() = type in ERROR_TYPES

    val displaySummary: String
        get() = when (type) {
            TYPE_TICK_START -> "Tick started"
            TYPE_TICK_END -> "Tick completed"
            TYPE_TICK_ERROR -> errorDetail?.let { "Tick error: $it" } ?: "Tick error"
            TYPE_BUDGET_EXCEEDED -> errorDetail?.let { "Budget exceeded: $it" } ?: "Budget exceeded"
            TYPE_STALL_DETECTED -> errorDetail?.let { "Stall detected: $it" } ?: "Stall detected"
            TYPE_MESSAGE_RECEIVED -> str("content")?.take(80) ?: "Message received"
            TYPE_CHECKPOINT_SAVED -> "Checkpoint saved"
            TYPE_TOOL_CALL_START -> toolName?.let { "Calling tool: $it" } ?: "Tool call started"
            TYPE_TOOL_CALL_END -> toolName?.let { "Tool finished: $it" } ?: "Tool call finished"
            TYPE_INFERENCE_START -> str("model")?.let { "Generating ($it)…" } ?: "Generating…"
            TYPE_INFERENCE_END -> str("model")?.let { "Finished ($it)" } ?: "Generation finished"
            else -> type.replace('_', ' ').replaceFirstChar(Char::uppercase)
        }

    private fun str(key: String): String? =
        (data[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

    companion object {
        const val TYPE_TICK_START = "agent_tick_start"
        const val TYPE_TICK_END = "agent_tick_end"
        const val TYPE_TICK_ERROR = "agent_tick_error"
        const val TYPE_BUDGET_EXCEEDED = "agent_budget_exceeded"
        const val TYPE_STALL_DETECTED = "agent_stall_detected"
        const val TYPE_MESSAGE_RECEIVED = "agent_message_received"
        const val TYPE_CHECKPOINT_SAVED = "agent_checkpoint_saved"
        const val TYPE_TOOL_CALL_START = "tool_call_start"
        const val TYPE_TOOL_CALL_END = "tool_call_end"
        const val TYPE_INFERENCE_START = "inference_start"
        const val TYPE_INFERENCE_END = "inference_end"

        private val ERROR_TYPES = setOf(
            TYPE_TICK_ERROR,
            TYPE_BUDGET_EXCEEDED,
            TYPE_STALL_DETECTED,
        )
    }
}

sealed class LiveEventsConnection {
    data object Disconnected : LiveEventsConnection()
    data object Connecting : LiveEventsConnection()
    data object Live : LiveEventsConnection()
    data class Reconnecting(val attempt: Int, val reason: String? = null) : LiveEventsConnection()
}

sealed class AgentSocketSignal {
    data class StateChanged(val state: LiveEventsConnection) : AgentSocketSignal()
    data class EventReceived(val event: AgentEvent) : AgentSocketSignal()
}

/**
 * OkHttp WebSocket client subscribing to OpenJarvis `/v1/agents/events`.
 * Authenticates via `Authorization: Bearer <key>` (accepted by `authenticate_websocket`)
 * and reconnects automatically with capped exponential backoff (1s → 30s).
 */
class AgentEventsSocketClient(
    private val baseUrlProvider: () -> String,
    private val apiKeyProvider: () -> String,
    private val httpClient: OkHttpClient = defaultWebSocketClient(),
    private val json: Json = SseParser.DefaultJson,
    private val timeZoneProvider: () -> String = { ZoneId.systemDefault().id },
    private val maxBackoffMs: Long = 30_000L,
) {

    fun observe(agentId: String? = null): Flow<AgentSocketSignal> = callbackFlow {
        var activeSocket: WebSocket? = null
        var closedByCollector = false
        var attempt = 0

        fun connect() {
            if (closedByCollector || !isActive) return
            val wsUrl = buildWebSocketUrl(baseUrlProvider(), agentId)
            if (wsUrl == null) {
                trySend(AgentSocketSignal.StateChanged(LiveEventsConnection.Disconnected))
                return
            }

            trySend(
                AgentSocketSignal.StateChanged(
                    if (attempt == 0) LiveEventsConnection.Connecting
                    else LiveEventsConnection.Reconnecting(attempt),
                ),
            )

            val requestBuilder = Request.Builder()
                .url(wsUrl)
                .header("X-Timezone", timeZoneProvider())
            val key = apiKeyProvider().trim()
            if (key.isNotEmpty()) {
                requestBuilder.header("Authorization", "Bearer $key")
            }

            activeSocket = httpClient.newWebSocket(
                requestBuilder.build(),
                object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        attempt = 0
                        trySend(AgentSocketSignal.StateChanged(LiveEventsConnection.Live))
                    }

                    override fun onMessage(webSocket: WebSocket, text: String) {
                        parseEvent(text, json)?.let { event ->
                            trySend(AgentSocketSignal.EventReceived(event))
                        }
                    }

                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                        if (closedByCollector || code == NORMAL_CLOSE_CODE) {
                            trySend(AgentSocketSignal.StateChanged(LiveEventsConnection.Disconnected))
                            return
                        }
                        scheduleReconnect(reason.ifBlank { null })
                    }

                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                        if (closedByCollector) return
                        // HTTP 403 / 401 / 404 won't recover quickly without config change; still report clearly
                        val code = response?.code
                        val reason = when (code) {
                            401, 403 -> "Unauthorized ($code)"
                            404 -> "Endpoint unavailable (404)"
                            else -> t.message?.take(60)
                        }
                        if (code == 401 || code == 403 || code == 404) {
                            trySend(AgentSocketSignal.StateChanged(LiveEventsConnection.Reconnecting(attempt + 1, reason)))
                            scheduleReconnect(reason, minDelayMs = 15_000L)
                        } else {
                            scheduleReconnect(reason)
                        }
                    }

                    private fun scheduleReconnect(reason: String?, minDelayMs: Long = 1_000L) {
                        if (closedByCollector || !isActive) return
                        attempt += 1
                        val delayMs = maxOf(minDelayMs, backoffDelayMs(attempt - 1, maxBackoffMs))
                        trySend(AgentSocketSignal.StateChanged(LiveEventsConnection.Reconnecting(attempt, reason)))
                        launch {
                            delay(delayMs)
                            if (!closedByCollector && isActive) {
                                connect()
                            }
                        }
                    }
                },
            )
        }

        connect()

        awaitClose {
            closedByCollector = true
            activeSocket?.close(NORMAL_CLOSE_CODE, "Client closed")
            activeSocket = null
        }
    }

    companion object {
        private const val NORMAL_CLOSE_CODE = 1000

        fun buildWebSocketUrl(rawBaseUrl: String, agentId: String? = null): String? {
            val trimmed = rawBaseUrl.trim().trimEnd('/')
            if (trimmed.isEmpty()) return null
            val withScheme = when {
                trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
                trimmed.startsWith("ws://") || trimmed.startsWith("wss://") -> trimmed
                else -> "http://$trimmed"
            }
            val cleanBase = withScheme.removeSuffix("/v1").trimEnd('/')
            val wsBase = when {
                cleanBase.startsWith("https://") -> "wss://" + cleanBase.removePrefix("https://")
                cleanBase.startsWith("http://") -> "ws://" + cleanBase.removePrefix("http://")
                else -> cleanBase
            }
            val query = agentId?.takeIf { it.isNotBlank() }?.let {
                "?agent_id=${URLEncoder.encode(it, Charsets.UTF_8.name())}"
            }.orEmpty()
            return "$wsBase/v1/agents/events$query"
        }

        fun parseEvent(raw: String, json: Json = SseParser.DefaultJson): AgentEvent? =
            runCatching { json.decodeFromString(AgentEvent.serializer(), raw) }
                .getOrNull()
                ?.takeIf { it.type.isNotBlank() }

        fun backoffDelayMs(retryIndex: Int, maxMs: Long = 30_000L): Long {
            val shift = retryIndex.coerceIn(0, 5)
            return min(maxMs, 1_000L * (1L shl shift))
        }

        fun defaultWebSocketClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS) // Required for long-lived WebSockets
            .pingInterval(25, TimeUnit.SECONDS)
            .build()
    }
}
