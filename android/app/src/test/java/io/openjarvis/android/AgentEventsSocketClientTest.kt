package io.openjarvis.android

import io.openjarvis.android.data.api.AgentEvent
import io.openjarvis.android.data.api.AgentEventsSocketClient
import io.openjarvis.android.data.api.AgentSocketSignal
import io.openjarvis.android.data.api.LiveEventsConnection
import io.openjarvis.android.data.model.ManagedAgent
import io.openjarvis.android.ui.operators.OperatorsUiState
import io.openjarvis.android.ui.operators.reduceAgentEvent
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentEventsSocketClientTest {

    @Test
    fun buildsWebSocketUrlsFromHttpAndHttpsBases() {
        assertEquals(
            "ws://10.0.2.2:8000/v1/agents/events",
            AgentEventsSocketClient.buildWebSocketUrl("http://10.0.2.2:8000/"),
        )
        assertEquals(
            "wss://jarvis.example.com/v1/agents/events?agent_id=agent+1",
            AgentEventsSocketClient.buildWebSocketUrl("https://jarvis.example.com/v1", "agent 1"),
        )
        assertNull(AgentEventsSocketClient.buildWebSocketUrl("   "))
    }

    @Test
    fun computesCappedExponentialBackoff() {
        assertEquals(1_000L, AgentEventsSocketClient.backoffDelayMs(0))
        assertEquals(2_000L, AgentEventsSocketClient.backoffDelayMs(1))
        assertEquals(4_000L, AgentEventsSocketClient.backoffDelayMs(2))
        assertEquals(30_000L, AgentEventsSocketClient.backoffDelayMs(5))
        assertEquals(30_000L, AgentEventsSocketClient.backoffDelayMs(12))
    }

    @Test
    fun parsesValidEventsAndIgnoresMalformedPayloads() {
        val tick = AgentEventsSocketClient.parseEvent(
            """{"type":"tool_call_start","timestamp":1735624800.5,"data":{"agent":"a1","tool":"web_search"}}""",
        )!!
        assertEquals("tool_call_start", tick.type)
        assertEquals("a1", tick.agentId)
        assertEquals("Calling tool: web_search", tick.displaySummary)
        assertFalse(tick.isError)

        val err = AgentEventsSocketClient.parseEvent(
            """{"type":"agent_tick_error","timestamp":1735624801.0,"data":{"agent_id":"a1","error":"Timeout"}}""",
        )!!
        assertTrue(err.isError)
        assertEquals("Tick error: Timeout", err.displaySummary)

        assertNull(AgentEventsSocketClient.parseEvent("not json"))
        assertNull(AgentEventsSocketClient.parseEvent("""{"timestamp":1}"""))
    }

    @Test
    fun reducerUpdatesAgentStatusActivityAndRefreshFlag() {
        val initial = OperatorsUiState(
            agents = listOf(ManagedAgent(id = "a1", name = "Digest", status = "idle", totalRuns = 3)),
        )

        val (afterStart, refreshStart) = reduceAgentEvent(
            initial,
            AgentEvent(
                type = AgentEvent.TYPE_TICK_START,
                data = buildJsonObject { put("agent_id", "a1") },
            ),
        )
        assertFalse(refreshStart)
        assertEquals("running", afterStart.agents.single().status)
        assertEquals("Running tick…", afterStart.agents.single().currentActivity)

        val (afterTool, refreshTool) = reduceAgentEvent(
            afterStart,
            AgentEvent(
                type = AgentEvent.TYPE_TOOL_CALL_START,
                data = buildJsonObject {
                    put("agent", "a1")
                    put("tool", "calendar_list")
                },
            ),
        )
        assertFalse(refreshTool)
        assertEquals("Calling tool: calendar_list", afterTool.agents.single().currentActivity)

        val (afterEnd, refreshEnd) = reduceAgentEvent(
            afterTool,
            AgentEvent(
                type = AgentEvent.TYPE_TICK_END,
                data = buildJsonObject { put("agent_id", "a1") },
            ),
        )
        assertTrue(refreshEnd)
        assertEquals("idle", afterEnd.agents.single().status)
        assertEquals(4, afterEnd.agents.single().totalRuns)
        assertEquals(3, afterEnd.recentEvents.size)

        val (afterError, refreshError) = reduceAgentEvent(
            afterEnd,
            AgentEvent(
                type = AgentEvent.TYPE_TICK_ERROR,
                data = buildJsonObject {
                    put("agent_id", "a1")
                    put("error", "Model offline")
                },
            ),
            maxFeedItems = 2,
        )
        assertTrue(refreshError)
        assertEquals("error", afterError.agents.single().status)
        assertEquals("Tick error: Model offline", afterError.agents.single().currentActivity)
        assertEquals(2, afterError.recentEvents.size)
    }

    @Test
    fun receivesLiveWebSocketEventWithBearerAuth() = runTest {
        val server = MockWebServer()
        var serverSocket: WebSocket? = null
        server.enqueue(
            MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    serverSocket = webSocket
                    webSocket.send(
                        """{"type":"agent_tick_start","timestamp":1735624800.0,"data":{"agent_id":"a1"}}""",
                    )
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    webSocket.close(code, reason)
                }
            }),
        )
        server.start()
        val okHttp = AgentEventsSocketClient.defaultWebSocketClient()
        try {
            val client = AgentEventsSocketClient(
                baseUrlProvider = { server.url("/").toString() },
                apiKeyProvider = { "oj_sk_ws_test" },
                httpClient = okHttp,
            )
            val signals = client.observe(agentId = "a1").take(3).toList()
            assertEquals(LiveEventsConnection.Connecting, (signals[0] as AgentSocketSignal.StateChanged).state)
            assertEquals(LiveEventsConnection.Live, (signals[1] as AgentSocketSignal.StateChanged).state)
            val evt = (signals[2] as AgentSocketSignal.EventReceived).event
            assertEquals("agent_tick_start", evt.type)
            assertEquals("a1", evt.agentId)

            val request = server.takeRequest()
            assertEquals("/v1/agents/events?agent_id=a1", request.path)
            assertEquals("Bearer oj_sk_ws_test", request.getHeader("Authorization"))
        } finally {
            serverSocket?.close(1000, "test complete")
            okHttp.dispatcher.executorService.shutdown()
            okHttp.connectionPool.evictAll()
            server.shutdown()
        }
    }
}
