package io.openjarvis.android.data.api

import io.openjarvis.android.data.model.ChatCompletionChunk
import kotlinx.serialization.json.Json

sealed class SseEvent {
    data class Chunk(val chunk: ChatCompletionChunk) : SseEvent()
    data class RawData(val event: String?, val data: String) : SseEvent()
    data object Done : SseEvent()
}

/**
 * Pure parser for OpenJarvis Server-Sent Events (`POST /v1/chat/completions` with `stream: true`).
 * Kept Android-free for fast JVM unit testing.
 */
class SseParser(
    private val json: Json = DefaultJson,
) {
    private var currentEvent: String? = null

    fun parseLine(rawLine: String): SseEvent? {
        val line = rawLine.trimEnd('\r')
        return when {
            line.startsWith("event:") -> {
                currentEvent = line.removePrefix("event:").trim()
                null
            }
            line.startsWith("data:") -> {
                val payload = line.removePrefix("data:").trimStart()
                val evt = currentEvent
                currentEvent = null
                if (payload == "[DONE]") {
                    SseEvent.Done
                } else {
                    val decoded = runCatching {
                        json.decodeFromString(ChatCompletionChunk.serializer(), payload)
                    }.getOrNull()
                    if (decoded != null) {
                        SseEvent.Chunk(decoded)
                    } else {
                        SseEvent.RawData(evt, payload)
                    }
                }
            }
            line.isBlank() -> {
                currentEvent = null
                null
            }
            else -> null
        }
    }

    fun reset() {
        currentEvent = null
    }

    companion object {
        val DefaultJson: Json = Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
            encodeDefaults = true
        }
    }
}
