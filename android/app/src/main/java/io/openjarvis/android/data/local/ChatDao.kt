package io.openjarvis.android.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatDao {

    @Query(
        """
        SELECT c.id, c.title, c.model, c.created_at_ms, c.updated_at_ms,
               COUNT(m.id) AS message_count,
               (SELECT cm.content FROM chat_messages cm
                WHERE cm.conversation_id = c.id
                ORDER BY cm.timestamp_ms DESC, cm.id DESC
                LIMIT 1) AS last_message
        FROM conversations c
        LEFT JOIN chat_messages m ON m.conversation_id = c.id
        GROUP BY c.id
        ORDER BY c.updated_at_ms DESC
        """,
    )
    fun observeConversations(): Flow<List<ConversationSummary>>

    @Query(
        """
        SELECT * FROM chat_messages
        WHERE conversation_id = :conversationId
        ORDER BY timestamp_ms ASC, id ASC
        """,
    )
    fun observeMessages(conversationId: String): Flow<List<ChatMessageEntity>>

    @Query(
        """
        SELECT * FROM chat_messages
        WHERE conversation_id = :conversationId
        ORDER BY timestamp_ms ASC, id ASC
        """,
    )
    suspend fun getMessages(conversationId: String): List<ChatMessageEntity>

    @Query("SELECT * FROM conversations WHERE id = :conversationId LIMIT 1")
    suspend fun getConversation(conversationId: String): ConversationEntity?

    @Query("SELECT * FROM conversations ORDER BY updated_at_ms DESC LIMIT 1")
    suspend fun getLatestConversation(): ConversationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConversation(conversation: ConversationEntity)

    @Query(
        """
        UPDATE conversations
        SET title = :title, updated_at_ms = :updatedAtMs
        WHERE id = :conversationId
        """,
    )
    suspend fun updateConversationTitle(conversationId: String, title: String, updatedAtMs: Long)

    @Query(
        """
        UPDATE conversations
        SET model = :model, updated_at_ms = :updatedAtMs
        WHERE id = :conversationId
        """,
    )
    suspend fun touchConversation(conversationId: String, model: String, updatedAtMs: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(message: ChatMessageEntity)

    @Query("DELETE FROM chat_messages WHERE conversation_id = :conversationId")
    suspend fun clearMessages(conversationId: String)

    @Query("DELETE FROM conversations WHERE id = :conversationId")
    suspend fun deleteConversation(conversationId: String)
}
