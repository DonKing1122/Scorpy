package com.scorpy.app.data.chat

import androidx.room.withTransaction
import com.scorpy.app.domain.chat.ChatHistoryRepository
import com.scorpy.app.domain.chat.ChatMessage
import com.scorpy.app.domain.chat.Conversation
import com.scorpy.app.domain.chat.MessageDirection
import com.scorpy.app.domain.chat.MessageStatus
import com.scorpy.app.domain.model.AvatarPalette
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class RoomChatHistoryRepository @Inject constructor(
    private val database: ScorpyDatabase,
    private val dao: ChatDao,
) : ChatHistoryRepository {

    override val conversations: Flow<List<Conversation>> = dao.observeConversations()
        .map { rows -> rows.map(ConversationEntity::toDomain) }

    override fun conversation(conversationId: String): Flow<Conversation?> =
        dao.observeConversation(conversationId).map { it?.toDomain() }

    override fun messages(conversationId: String): Flow<List<ChatMessage>> =
        dao.observeMessages(conversationId).map { rows -> rows.map(MessageEntity::toDomain) }

    override suspend fun getConversation(conversationId: String): Conversation? =
        dao.getConversation(conversationId)?.toDomain()

    override suspend fun upsertConversation(peerId: String, nickname: String, avatarColorArgb: Int) {
        if (peerId.isBlank()) return
        val color = AvatarPalette.normalize(avatarColorArgb)
        database.withTransaction {
            val existing = dao.getConversation(peerId)
            val entity = if (existing == null) {
                ConversationEntity(
                    peerId = peerId,
                    nickname = nickname,
                    avatarColorArgb = color,
                    lastMessage = null,
                    lastMessageAt = null,
                    unreadCount = 0,
                )
            } else {
                existing.copy(nickname = nickname, avatarColorArgb = color)
            }
            writeConversation(entity)
        }
    }

    override suspend fun insertMessage(message: ChatMessage) {
        database.withTransaction {
            val existing = dao.getConversation(message.conversationId)
            val base = existing ?: ConversationEntity(
                peerId = message.conversationId,
                nickname = "",
                avatarColorArgb = AvatarPalette.DEFAULT_COLOR,
                lastMessage = null,
                lastMessageAt = null,
                unreadCount = 0,
            )
            val isNewer = base.lastMessageAt == null || message.timestamp >= base.lastMessageAt
            val incoming = message.direction == MessageDirection.INCOMING
            writeConversation(
                base.copy(
                    lastMessage = if (isNewer) preview(message.text) else base.lastMessage,
                    lastMessageAt = if (isNewer) message.timestamp else base.lastMessageAt,
                    unreadCount = if (incoming) base.unreadCount + 1 else base.unreadCount,
                ),
            )
            dao.insertMessage(message.toEntity())
        }
    }

    override suspend fun findMessage(messageId: String): ChatMessage? =
        dao.getMessage(messageId)?.toDomain()

    override suspend fun updateMessageStatus(messageId: String, status: MessageStatus) {
        database.withTransaction {
            val existing = dao.getMessage(messageId) ?: return@withTransaction
            if (existing.direction != MessageDirection.OUTGOING.name) return@withTransaction
            // Only a pending send can change; a late callback must not overwrite FAILED or DELIVERED.
            if (existing.status != MessageStatus.SENDING.name) return@withTransaction
            dao.updateMessageStatus(messageId, status.name)
        }
    }

    override suspend fun markDelivered(messageId: String) {
        database.withTransaction {
            val existing = dao.getMessage(messageId) ?: return@withTransaction
            if (existing.direction != MessageDirection.OUTGOING.name) return@withTransaction
            if (existing.status != MessageStatus.SENDING.name && existing.status != MessageStatus.SENT.name) {
                return@withTransaction
            }
            dao.updateMessageStatus(messageId, MessageStatus.DELIVERED.name)
        }
    }

    override suspend fun failPendingMessages(conversationId: String) {
        dao.failSending(
            conversationId = conversationId,
            sending = MessageStatus.SENDING.name,
            failed = MessageStatus.FAILED.name,
        )
    }

    override suspend fun failAllSending() {
        dao.failAllSending(
            sending = MessageStatus.SENDING.name,
            failed = MessageStatus.FAILED.name,
        )
    }

    override suspend fun markRead(conversationId: String) {
        dao.markRead(conversationId)
    }

    override suspend fun mergeConversations(fromConversationId: String, intoConversationId: String) {
        if (fromConversationId == intoConversationId) return
        database.withTransaction {
            val from = dao.getConversation(fromConversationId) ?: return@withTransaction
            val into = dao.getConversation(intoConversationId)
            val merged = if (into == null) {
                from.copy(peerId = intoConversationId)
            } else {
                val fromIsNewer = from.lastMessageAt != null &&
                    (into.lastMessageAt == null || from.lastMessageAt > into.lastMessageAt)
                into.copy(
                    lastMessage = if (fromIsNewer) from.lastMessage else into.lastMessage,
                    lastMessageAt = if (fromIsNewer) from.lastMessageAt else into.lastMessageAt,
                    unreadCount = into.unreadCount + from.unreadCount,
                )
            }
            // Write the target row first so the foreign key on messages accepts the move.
            if (into == null) {
                writeConversation(merged)
            } else {
                dao.updateConversation(merged)
            }
            dao.moveMessages(fromConversationId, intoConversationId)
            dao.deleteConversation(fromConversationId)
        }
    }

    override suspend fun clearAll() {
        database.withTransaction {
            dao.deleteAllConversations()
        }
    }

    private suspend fun writeConversation(conversation: ConversationEntity) {
        val inserted = dao.insertConversation(conversation)
        if (inserted == -1L) dao.updateConversation(conversation)
    }

    private fun preview(text: String): String =
        if (text.length <= PREVIEW_LENGTH) text else text.take(PREVIEW_LENGTH).trimEnd() + "…"

    private companion object {
        const val PREVIEW_LENGTH = 160
    }
}

private fun ConversationEntity.toDomain(): Conversation = Conversation(
    peerId = peerId,
    nickname = nickname,
    avatarColorArgb = avatarColorArgb,
    lastMessage = lastMessage,
    lastMessageAt = lastMessageAt,
    unreadCount = unreadCount,
)

private fun MessageEntity.toDomain(): ChatMessage = ChatMessage(
    id = id,
    conversationId = conversationId,
    direction = runCatching { MessageDirection.valueOf(direction) }.getOrDefault(MessageDirection.INCOMING),
    text = text,
    timestamp = timestamp,
    status = runCatching { MessageStatus.valueOf(status) }.getOrDefault(MessageStatus.RECEIVED),
)

private fun ChatMessage.toEntity(): MessageEntity = MessageEntity(
    id = id,
    conversationId = conversationId,
    direction = direction.name,
    text = text,
    timestamp = timestamp,
    status = status.name,
)
