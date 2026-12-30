package io.openjarvis.android

import io.openjarvis.android.data.api.SseEvent
import io.openjarvis.android.data.api.SseParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SseParserTest {

    private val parser = SseParser()

    @Test
    fun parsesDeltaChunk() {
        val line = """data: {"id":"chatcmpl-1","object":"chat.completion.chunk","model":"llama3.2","choices":[{"index":0,"delta":{"content":"Hello"}}]}"""
        val event = parser.parseLine(line)
        assertTrue(event is SseEvent.Chunk)
        val chunk = (event as SseEvent.Chunk).chunk
        assertEquals("llama3.2", chunk.model)
        assertEquals("Hello", chunk.choices.first().delta.content)
    }

    @Test
    fun parsesFinishChunkWithTelemetryAndComplexity() {
        val line = """data: {"id":"chatcmpl-1","model":"qwen3","choices":[{"index":0,"delta":{},"finish_reason":"stop"}],"telemetry":{"engine":"ollama"},"complexity":{"score":0.42,"tier":"simple","suggested_max_tokens":512}}"""
        val event = parser.parseLine(line) as SseEvent.Chunk
        assertEquals("stop", event.chunk.choices.first().finishReason)
        assertEquals("ollama", event.chunk.telemetry?.engine)
        assertEquals("simple", event.chunk.complexity?.tier)
    }

    @Test
    fun parsesDoneSentinelAndIgnoresBlankLines() {
        assertNull(parser.parseLine(""))
        assertNull(parser.parseLine("   "))
        assertEquals(SseEvent.Done, parser.parseLine("data: [DONE]"))
    }

    @Test
    fun preservesEventNameForNonChunkPayloads() {
        assertNull(parser.parseLine("event: status"))
        val raw = parser.parseLine("data: plain-text-payload") as SseEvent.RawData
        assertEquals("status", raw.event)
        assertEquals("plain-text-payload", raw.data)
    }
}
