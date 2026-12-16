package com.scorpy.app.domain.call

import java.nio.charset.StandardCharsets

/** Call signaling messages exchanged over Nearby Connections payloads. */
sealed interface CallWireMessage {
    val callId: String

    data class Invite(override val callId: String) : CallWireMessage
    data class Accept(override val callId: String) : CallWireMessage
    data class Reject(override val callId: String) : CallWireMessage
    data class Busy(override val callId: String) : CallWireMessage
    data class End(override val callId: String) : CallWireMessage
}

/**
 * Pipe-separated text format that shares the chat prefix with different kinds:
 * `scorpy:v1|call_invite|<callId>`
 * `scorpy:v1|call_accept|<callId>`
 * `scorpy:v1|call_reject|<callId>`
 * `scorpy:v1|call_busy|<callId>`
 * `scorpy:v1|call_end|<callId>`
 *
 * Chat codecs ignore these kinds and this codec ignores chat kinds, so both can read the same
 * payload stream. Malformed payloads return null.
 */
object CallWireCodec {
    private const val PREFIX = "scorpy:v1"
    private const val SEPARATOR = '|'
    private const val KIND_INVITE = "call_invite"
    private const val KIND_ACCEPT = "call_accept"
    private const val KIND_REJECT = "call_reject"
    private const val KIND_BUSY = "call_busy"
    private const val KIND_END = "call_end"
    private val ID_PATTERN = Regex("[A-Za-z0-9_-]{8,64}")

    fun encode(message: CallWireMessage): ByteArray =
        encodeToString(message).encodeToByteArray()

    fun encodeToString(message: CallWireMessage): String {
        val kind = when (message) {
            is CallWireMessage.Invite -> KIND_INVITE
            is CallWireMessage.Accept -> KIND_ACCEPT
            is CallWireMessage.Reject -> KIND_REJECT
            is CallWireMessage.Busy -> KIND_BUSY
            is CallWireMessage.End -> KIND_END
        }
        return listOf(PREFIX, kind, message.callId).joinToString(SEPARATOR.toString())
    }

    fun decode(bytes: ByteArray): CallWireMessage? = runCatching {
        decode(String(bytes, StandardCharsets.UTF_8))
    }.getOrNull()

    fun decode(raw: String): CallWireMessage? {
        val parts = raw.split(SEPARATOR)
        if (parts.size != 3 || parts[0] != PREFIX) return null
        val callId = parts[2]
        if (!ID_PATTERN.matches(callId)) return null
        return when (parts[1]) {
            KIND_INVITE -> CallWireMessage.Invite(callId)
            KIND_ACCEPT -> CallWireMessage.Accept(callId)
            KIND_REJECT -> CallWireMessage.Reject(callId)
            KIND_BUSY -> CallWireMessage.Busy(callId)
            KIND_END -> CallWireMessage.End(callId)
            else -> null
        }
    }
}
