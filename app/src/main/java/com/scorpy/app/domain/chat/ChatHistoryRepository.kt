package com.scorpy.app.domain.chat

import kotlinx.coroutines.flow.Flow

/**
 * Chat storage boundary backed by Room.
 *
 * Conversations are keyed by the peer's stable device id. Messages are keyed by the sender's
 * message id, so an ack from the other device can find the outgoing row directly.
 */
interface ChatHistoryRepository {
    val conversations: Flow<List<Conversation>>

    fun conversation(conversationId: String): Flow<Conversation?>
    fun messages(conversationId: String): Flow<List<ChatMessage>>

    suspend fun getConversation(conversationId: String): Conversation?

    /** Creates the conversation or updates the stored nickname and avatar color. */
    suspend fun upsertConversation(peerId: String, nickname: String, avatarColorArgb: Int)

    /** Saves a message and updates the conversation preview and unread count. */
    suspend fun insertMessage(message: ChatMessage)

    suspend fun findMessage(messageId: String): ChatMessage?

    suspend fun updateMessageStatus(messageId: String, status: MessageStatus)

    /** Marks an outgoing message as delivered; never downgrades a delivered row. */
    suspend fun markDelivered(messageId: String)

    suspend fun failPendingMessages(conversationId: String)

    /** Marks all messages that were left in [MessageStatus.SENDING] by a past process as failed. */
    suspend fun failAllSending()

    suspend fun markRead(conversationId: String)

    /** Moves messages and preview data from a temporary conversation id into the real one. */
    suspend fun mergeConversations(fromConversationId: String, intoConversationId: String)

    suspend fun clearAll()
}
