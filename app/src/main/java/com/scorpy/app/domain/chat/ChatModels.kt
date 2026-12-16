package com.scorpy.app.domain.chat

/** Maximum length of one text message, measured in Unicode code points. */
const val MAX_MESSAGE_LENGTH = 4096

enum class MessageDirection {
    OUTGOING,
    INCOMING,
}

enum class MessageStatus {
    /** The send call has started, no result yet. */
    SENDING,
    /** Nearby accepted the payload for transfer. */
    SENT,
    /** The other device confirmed the message with an ack. */
    DELIVERED,
    /** An incoming message saved on this device. */
    RECEIVED,
    /** The payload could not be sent, or the connection ended during the send. */
    FAILED,
}

/** A chat with one person. [peerId] is the stable device id shared in the handshake. */
data class Conversation(
    val peerId: String,
    val nickname: String,
    val avatarColorArgb: Int,
    val lastMessage: String?,
    val lastMessageAt: Long?,
    val unreadCount: Int,
)

data class ChatMessage(
    val id: String,
    val conversationId: String,
    val direction: MessageDirection,
    val text: String,
    val timestamp: Long,
    val status: MessageStatus,
)
