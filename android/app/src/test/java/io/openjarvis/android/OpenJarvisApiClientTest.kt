package io.openjarvis.android

import io.openjarvis.android.data.api.ApiException
import io.openjarvis.android.data.api.OpenJarvisApiClient
import io.openjarvis.android.data.api.SseEvent
import io.openjarvis.android.data.model.ChatRequestMessage
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class OpenJarvisApiClientTest {

    private lateinit var server: MockWebServer
    private lateinit var client: OpenJarvisApiClient
    private var apiKey: String = "oj_sk_test_123"

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = OpenJarvisApiClient(
            baseUrlProvider = { server.url("/v1/").toString() },
            apiKeyProvider = { apiKey },
            timeZoneProvider = { "UTC" },
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun normalizesBaseUrlAndSendsAuthHeaders() = runTest {
        server.enqueue(MockResponse().setBody("""{"object":"list","data":[{"id":"qwen3:8b","owned_by":"ollama"}]}"""))
        val models = client.listModels()
        assertEquals(1, models.size)
        assertEquals("qwen3:8b", models.first().id)

        val recorded = server.takeRequest()
        assertEquals("/v1/models", recorded.path)
        assertEquals("Bearer oj_sk_test_123", recorded.getHeader("Authorization"))
        assertEquals("UTC", recorded.getHeader("X-Timezone"))
    }

    @Test
    fun omitsAuthHeaderWhenKeyBlank() = runTest {
        apiKey = ""
        server.enqueue(MockResponse().setBody("""{"status":"ok"}"""))
        val health = client.getHealth()
        assertEquals("ok", health.status)

        val recorded = server.takeRequest()
        assertEquals("/health", recorded.path)
        assertEquals(null, recorded.getHeader("Authorization"))
    }

    @Test
    fun streamsChatCompletionChunksUntilDone() = runTest {
        val sseBody = listOf(
            """data: {"id":"c1","model":"qwen3","choices":[{"index":0,"delta":{"content":"Hi "}}]}""",
            "",
            """data: {"id":"c1","model":"qwen3","choices":[{"index":0,"delta":{"content":"there!"}}]}""",
            "",
            """data: {"id":"c1","model":"qwen3","choices":[{"index":0,"delta":{},"finish_reason":"stop"}],"telemetry":{"engine":"ollama"}}""",
            "",
            "data: [DONE]",
            "",
        ).joinToString("\n")
        server.enqueue(MockResponse().setHeader("Content-Type", "text/event-stream").setBody(sseBody))

        val events = client.streamChat(
            model = "qwen3",
            messages = listOf(ChatRequestMessage("user", "Hello")),
        ).toList()

        assertEquals(4, events.size)
        assertEquals("Hi ", (events[0] as SseEvent.Chunk).chunk.choices.first().delta.content)
        assertEquals("there!", (events[1] as SseEvent.Chunk).chunk.choices.first().delta.content)
        assertEquals("ollama", (events[2] as SseEvent.Chunk).chunk.telemetry?.engine)
        assertEquals(SseEvent.Done, events[3])
    }

    @Test
    fun decodesManagedAgentsAndTelemetryEndpoints() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{"agents":[{"id":"a1","name":"Morning Digest","agent_type":"monitor_operative","status":"idle","total_runs":4,"total_tokens":1200}]}"""
            )
        )
        server.enqueue(
            MockResponse().setBody(
                """{"total_requests":7,"total_tokens":4500,"avg_throughput_tok_per_sec":42.5}"""
            )
        )
        server.enqueue(
            MockResponse().setBody(
                """{"total_calls":7,"total_tokens":4500,"per_provider":[{"provider":"OpenAI","label":"GPT-5.6 Sol","input_cost":0.01,"output_cost":0.05,"total_cost":0.06}]}"""
            )
        )

        val agents = client.listManagedAgents()
        val stats = client.getTelemetryStats()
        val savings = client.getSavings()

        assertEquals("Morning Digest", agents.single().name)
        assertEquals(7, stats.totalRequests)
        assertEquals(0.06, savings.perProvider.single().totalCost, 0.0001)
    }

    @Test(expected = ApiException::class)
    fun surfacesServerDetailOnError() = runTest {
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"detail":"Invalid API key"}"""))
        client.listModels()
    }

    @Test
    fun stripsMarkdownForTts() {
        val cleaned = io.openjarvis.android.voice.TtsManager.sanitizeForSpeech(
            "Hello **world**! See `code` and ```python\nprint(1)\n``` [docs](https://example.com)."
        )
        assertTrue(!cleaned.contains("**"))
        assertTrue(!cleaned.contains("```"))
        assertTrue(cleaned.contains("world"))
        assertTrue(cleaned.contains("docs"))
    }
}
