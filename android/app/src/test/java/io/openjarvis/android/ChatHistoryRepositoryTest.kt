package io.openjarvis.android

import io.openjarvis.android.data.local.ChatDao
import io.openjarvis.android.data.local.ChatMessageEntity
import io.openjarvis.android.data.local.ConversationEntity
import io.openjarvis.android.data.local.ConversationSummary
import io.openjarvis.android.data.local.ConversationTitleGenerator
import io.openjarvis.android.data.model.ChatUiMessage
import io.openjarvis.android.data.repository.ChatHistoryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeChatDao : ChatDao {
    private val conversations = MutableStateFlow<Map<String, ConversationEntity>>(emptyMap())
    private val messages = MutableStateFlow<Map<String, ChatMessageEntity>>(emptyMap())

    override fun observeConversations(): Flow<List<ConversationSummary>> =
        conversations.map { convMap ->
            val allMsgs = messages.value.values
            convMap.values
                .sortedByDescending { it.updatedAtMs }
                .map { c ->
                    val cMsgs = allMsgs
                        .filter { it.conversationId == c.id }
                        .sortedWith(compareBy({ it.timestampMs }, { it.id }))
                    ConversationSummary(
                        id = c.id,
                        title = c.title,
                        model = c.model,
                        createdAtMs = c.createdAtMs,
                        updatedAtMs = c.updatedAtMs,
                        messageCount = cMsgs.size,
                        lastMessage = cMsgs.lastOrNull()?.content,
                    )
                }
        }

    override fun observeMessages(conversationId: String): Flow<List<ChatMessageEntity>> =
        messages.map { map ->
            map.values
                .filter { it.conversationId == conversationId }
                .sortedWith(compareBy({ it.timestampMs }, { it.id }))
        }

    override suspend fun getMessages(conversationId: String): List<ChatMessageEntity> =
        messages.value.values
            .filter { it.conversationId == conversationId }
            .sortedWith(compareBy({ it.timestampMs }, { it.id }))

    override suspend fun getConversation(conversationId: String): ConversationEntity? =
        conversations.value[conversationId]

    override suspend fun getLatestConversation(): ConversationEntity? =
        conversations.value.values.maxByOrNull { it.updatedAtMs }

    override suspend fun upsertConversation(conversation: ConversationEntity) {
        conversations.value = conversations.value + (conversation.id to conversation)
    }

    override suspend fun updateConversationTitle(conversationId: String, title: String, updatedAtMs: Long) {
        val current = conversations.value[conversationId] ?: return
        conversations.value = conversations.value + (conversationId to current.copy(title = title, updatedAtMs = updatedAtMs))
    }

    override suspend fun touchConversation(conversationId: String, model: String, updatedAtMs: Long) {
        val current = conversations.value[conversationId] ?: return
        conversations.value = conversations.value + (conversationId to current.copy(model = model, updatedAtMs = updatedAtMs))
    }

    override suspend fun upsertMessage(message: ChatMessageEntity) {
        messages.value = messages.value + (message.id to message)
    }

    override suspend fun clearMessages(conversationId: String) {
        messages.value = messages.value.filterValues { it.conversationId != conversationId }
    }

    override suspend fun deleteConversation(conversationId: String) {
        conversations.value = conversations.value - conversationId
        messages.value = messages.value.filterValues { it.conversationId != conversationId }
    }
}

class ChatHistoryRepositoryTest {

    @Test
    fun generatesConciseConversationTitles() {
        assertEquals(
            ConversationTitleGenerator.DEFAULT_TITLE,
            ConversationTitleGenerator.fromMessage("   \n  "),
        )
        assertEquals(
            "Summarize my morning digest",
            ConversationTitleGenerator.fromMessage("  Summarize\nmy   morning digest "),
        )
        val longTitle = ConversationTitleGenerator.fromMessage(
            "Explain the architectural trade-offs between local quantized language models and frontier cloud APIs",
        )
        assertTrue(longTitle.endsWith("…"))
        assertTrue(longTitle.length <= 49)
    }

    @Test
    fun createsPersistsRenamesAndDeletesConversations() = runTest {
        var now = 1_000L
        val dao = FakeChatDao()
        val repo = ChatHistoryRepository(dao = dao, clock = { now })

        val userMsg = ChatUiMessage(id = "u1", role = "user", content = "Hello OpenJarvis", timestampMs = 1_000L)
        val convId = repo.ensureConversationAndSaveUserMessage(
            existingConversationId = null,
            firstPrompt = userMsg.content,
            model = "qwen3:8b",
            userMessage = userMsg,
        )

        now = 2_000L
        val assistantMsg = ChatUiMessage(
            id = "a1",
            role = "assistant",
            content = "Hello! How can I help?",
            timestampMs = 2_000L,
            model = "qwen3:8b",
            engine = "ollama",
            latencyMs = 420L,
            complexityTier = "simple",
        )
        repo.saveMessage(convId, assistantMsg, model = "qwen3:8b")

        val loaded = repo.getMessages(convId)
        assertEquals(2, loaded.size)
        assertEquals("ollama", loaded[1].engine)
        assertEquals(420L, loaded[1].latencyMs)
        assertEquals("simple", loaded[1].complexityTier)

        val summaries = repo.conversations.first()
        assertEquals(1, summaries.size)
        assertEquals("Hello OpenJarvis", summaries.first().title)
        assertEquals(2, summaries.first().messageCount)
        assertEquals("Hello! How can I help?", summaries.first().lastMessage)

        now = 3_000L
        repo.renameConversation(convId, "Greeting Thread")
        assertEquals("Greeting Thread", repo.getConversation(convId)?.title)

        repo.clearMessages(convId)
        assertTrue(repo.getMessages(convId).isEmpty())
        assertEquals(ConversationTitleGenerator.DEFAULT_TITLE, repo.getConversation(convId)?.title)

        // Re-sending after clear auto-titles again
        now = 4_000L
        repo.ensureConversationAndSaveUserMessage(
            existingConversationId = convId,
            firstPrompt = "Draft a release checklist",
            model = "qwen3:8b",
            userMessage = userMsg.copy(id = "u2", content = "Draft a release checklist", timestampMs = 4_000L),
        )
        assertEquals("Draft a release checklist", repo.getConversation(convId)?.title)

        repo.deleteConversation(convId)
        assertNull(repo.getConversation(convId))
        assertTrue(repo.getMessages(convId).isEmpty())
    }
}
