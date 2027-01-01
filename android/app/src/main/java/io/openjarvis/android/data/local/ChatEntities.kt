package io.openjarvis.android.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import io.openjarvis.android.data.model.ChatUiMessage

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey val id: String,
    val title: String,
    val model: String = "",
    @ColumnInfo(name = "created_at_ms") val createdAtMs: Long,
    @ColumnInfo(name = "updated_at_ms") val updatedAtMs: Long,
)

@Entity(
    tableName = "chat_messages",
    foreignKeys = [
        ForeignKey(
            entity = ConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversation_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("conversation_id"),
        Index(value = ["conversation_id", "timestamp_ms"]),
    ],
)
data class ChatMessageEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "conversation_id") val conversationId: String,
    val role: String,
    val content: String,
    @ColumnInfo(name = "timestamp_ms") val timestampMs: Long,
    @ColumnInfo(name = "is_error") val isError: Boolean = false,
    val model: String? = null,
    val engine: String? = null,
    @ColumnInfo(name = "latency_ms") val latencyMs: Long? = null,
    @ColumnInfo(name = "complexity_tier") val complexityTier: String? = null,
) {
    fun toUiMessage(): ChatUiMessage = ChatUiMessage(
        id = id,
        role = role,
        content = content,
        timestampMs = timestampMs,
        isStreaming = false,
        isError = isError,
        model = model,
        engine = engine,
        latencyMs = latencyMs,
        complexityTier = complexityTier,
    )

    companion object {
        fun fromUiMessage(conversationId: String, msg: ChatUiMessage): ChatMessageEntity =
            ChatMessageEntity(
                id = msg.id,
                conversationId = conversationId,
                role = msg.role,
                content = msg.content,
                timestampMs = msg.timestampMs,
                isError = msg.isError,
                model = msg.model,
                engine = msg.engine,
                latencyMs = msg.latencyMs,
                complexityTier = msg.complexityTier,
            )
    }
}

data class ConversationSummary(
    val id: String,
    val title: String,
    val model: String,
    @ColumnInfo(name = "created_at_ms") val createdAtMs: Long,
    @ColumnInfo(name = "updated_at_ms") val updatedAtMs: Long,
    @ColumnInfo(name = "message_count") val messageCount: Int,
    @ColumnInfo(name = "last_message") val lastMessage: String?,
)

/** Derives concise conversation titles from the first user prompt. */
object ConversationTitleGenerator {
    const val DEFAULT_TITLE = "New chat"
    private const val MAX_LENGTH = 48

    fun fromMessage(raw: String): String {
        val collapsed = raw.trim().replace(Regex("\\s+"), " ")
        if (collapsed.isEmpty()) return DEFAULT_TITLE
        if (collapsed.length <= MAX_LENGTH) return collapsed
        val cut = collapsed.take(MAX_LENGTH)
        val lastSpace = cut.lastIndexOf(' ')
        val trimmed = if (lastSpace >= MAX_LENGTH / 2) cut.substring(0, lastSpace) else cut
        return "${trimmed.trimEnd('.', ',', ';', ':')}…"
    }
}
