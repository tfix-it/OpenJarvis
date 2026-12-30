package io.openjarvis.android.data.repository

import io.openjarvis.android.data.local.ChatDao
import io.openjarvis.android.data.local.ChatMessageEntity
import io.openjarvis.android.data.local.ConversationEntity
import io.openjarvis.android.data.local.ConversationSummary
import io.openjarvis.android.data.local.ConversationTitleGenerator
import io.openjarvis.android.data.model.ChatUiMessage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

/**
 * Persists multi-conversation chat history locally using Room.
 */
class ChatHistoryRepository(
    private val dao: ChatDao,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    val conversations: Flow<List<ConversationSummary>> = dao.observeConversations()

    fun observeMessages(conversationId: String): Flow<List<ChatUiMessage>> =
        dao.observeMessages(conversationId).map { list -> list.map { it.toUiMessage() } }

    suspend fun getMessages(conversationId: String): List<ChatUiMessage> =
        dao.getMessages(conversationId).map { it.toUiMessage() }

    suspend fun getLatestConversation(): ConversationEntity? = dao.getLatestConversation()

    suspend fun getConversation(conversationId: String): ConversationEntity? =
        dao.getConversation(conversationId)

    /**
     * Ensures a conversation row exists (auto-titling from [firstPrompt] when created)
     * and persists [userMessage] atomically in sequential calls.
     */
    suspend fun ensureConversationAndSaveUserMessage(
        existingConversationId: String?,
        firstPrompt: String,
        model: String,
        userMessage: ChatUiMessage,
    ): String {
        val now = clock()
        val id = if (!existingConversationId.isNullOrBlank()) {
            val existing = dao.getConversation(existingConversationId)
            if (existing != null) {
                if (existing.title == ConversationTitleGenerator.DEFAULT_TITLE) {
                    dao.updateConversationTitle(
                        existing.id,
                        ConversationTitleGenerator.fromMessage(firstPrompt),
                        now,
                    )
                }
                dao.touchConversation(existing.id, model, now)
                existing.id
            } else {
                createConversationRow(existingConversationId, firstPrompt, model, now)
            }
        } else {
            createConversationRow(UUID.randomUUID().toString(), firstPrompt, model, now)
        }

        dao.upsertMessage(
            ChatMessageEntity.fromUiMessage(
                conversationId = id,
                msg = userMessage.copy(isStreaming = false),
            ),
        )
        return id
    }

    suspend fun saveMessage(conversationId: String, message: ChatUiMessage, model: String = "") {
        dao.upsertMessage(
            ChatMessageEntity.fromUiMessage(
                conversationId = conversationId,
                msg = message.copy(isStreaming = false),
            ),
        )
        dao.touchConversation(
            conversationId = conversationId,
            model = model.ifBlank { message.model.orEmpty() },
            updatedAtMs = clock(),
        )
    }

    suspend fun renameConversation(conversationId: String, newTitle: String) {
        val cleaned = newTitle.trim()
        if (cleaned.isEmpty()) return
        dao.updateConversationTitle(conversationId, cleaned, clock())
    }

    suspend fun clearMessages(conversationId: String) {
        dao.clearMessages(conversationId)
        dao.updateConversationTitle(conversationId, ConversationTitleGenerator.DEFAULT_TITLE, clock())
    }

    suspend fun deleteConversation(conversationId: String) {
        dao.deleteConversation(conversationId)
    }

    private suspend fun createConversationRow(
        id: String,
        firstPrompt: String,
        model: String,
        now: Long,
    ): String {
        dao.upsertConversation(
            ConversationEntity(
                id = id,
                title = ConversationTitleGenerator.fromMessage(firstPrompt),
                model = model,
                createdAtMs = now,
                updatedAtMs = now,
            ),
        )
        return id
    }
}
