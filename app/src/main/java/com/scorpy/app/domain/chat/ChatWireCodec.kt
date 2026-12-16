package com.scorpy.app.domain.chat

import com.scorpy.app.domain.model.AvatarPalette
import com.scorpy.app.domain.validation.NicknameValidator
import java.nio.charset.StandardCharsets
import java.util.Base64

/** Small text protocol exchanged over Nearby Connections payloads. */
sealed interface ChatWireMessage {
    /** Sent right after a connection is established to share a stable device id and profile. */
    data class Hello(
        val deviceId: String,
        val nickname: String,
        val avatarColorArgb: Int,
    ) : ChatWireMessage

    data class Text(
        val id: String,
        val sentAt: Long,
        val text: String,
    ) : ChatWireMessage

    /** Confirms that the other device saved the message with [id]. */
    data class Ack(val id: String) : ChatWireMessage
}

/**
 * Line-free, pipe-separated text format:
 * `scorpy:v1|hello|<deviceId>|<b64url nickname>|<color hex>`
 * `scorpy:v1|text|<id>|<sentAt>|<b64url text>`
 * `scorpy:v1|ack|<id>`
 *
 * Text and nicknames are Base64 URL encoded so `|` and control characters cannot break parsing.
 * Any malformed payload returns null and is ignored by the caller.
 */
object ChatWireCodec {
    private const val PREFIX = "scorpy:v1"
    private const val SEPARATOR = '|'
    private const val KIND_HELLO = "hello"
    private const val KIND_TEXT = "text"
    private const val KIND_ACK = "ack"
    private const val FALLBACK_NAME = "Scorpy"
    private val ID_PATTERN = Regex("[A-Za-z0-9_-]{8,64}")

    fun encode(message: ChatWireMessage): ByteArray =
        encodeToString(message).encodeToByteArray()

    fun encodeToString(message: ChatWireMessage): String = when (message) {
        is ChatWireMessage.Hello -> listOf(
            PREFIX,
            KIND_HELLO,
            message.deviceId,
            encodeText(cleanNickname(message.nickname)),
            Integer.toHexString(AvatarPalette.normalize(message.avatarColorArgb)),
        ).joinToString(SEPARATOR.toString())

        is ChatWireMessage.Text -> listOf(
            PREFIX,
            KIND_TEXT,
            message.id,
            message.sentAt.toString(),
            encodeText(message.text),
        ).joinToString(SEPARATOR.toString())

        is ChatWireMessage.Ack -> listOf(PREFIX, KIND_ACK, message.id)
            .joinToString(SEPARATOR.toString())
    }

    fun decode(bytes: ByteArray): ChatWireMessage? = runCatching {
        decode(String(bytes, StandardCharsets.UTF_8))
    }.getOrNull()

    fun decode(raw: String): ChatWireMessage? {
        val parts = raw.split(SEPARATOR)
        if (parts.size < 3 || parts[0] != PREFIX) return null
        return when (parts[1]) {
            KIND_HELLO -> decodeHello(parts)
            KIND_TEXT -> decodeText(parts)
            KIND_ACK -> decodeAck(parts)
            else -> null
        }
    }

    private fun decodeHello(parts: List<String>): ChatWireMessage.Hello? {
        if (parts.size != 5) return null
        val deviceId = parts[2]
        if (!ID_PATTERN.matches(deviceId)) return null
        val nickname = decodeText(parts[3])?.let(::cleanNickname).orEmpty()
        if (nickname.isBlank()) return null
        val color = parts[4].toLongOrNull(16)?.toInt()
            ?.let(AvatarPalette::normalize)
            ?: AvatarPalette.DEFAULT_COLOR
        return ChatWireMessage.Hello(deviceId = deviceId, nickname = nickname, avatarColorArgb = color)
    }

    private fun decodeText(parts: List<String>): ChatWireMessage.Text? {
        if (parts.size != 5) return null
        val id = parts[2]
        if (!ID_PATTERN.matches(id)) return null
        val sentAt = parts[3].toLongOrNull() ?: return null
        if (sentAt <= 0L) return null
        val text = decodeText(parts[4]) ?: return null
        if (text.isEmpty() || NicknameValidator.codePointLength(text) > MAX_MESSAGE_LENGTH) return null
        return ChatWireMessage.Text(id = id, sentAt = sentAt, text = text)
    }

    private fun decodeAck(parts: List<String>): ChatWireMessage.Ack? {
        if (parts.size != 3) return null
        val id = parts[2]
        if (!ID_PATTERN.matches(id)) return null
        return ChatWireMessage.Ack(id)
    }

    private fun cleanNickname(raw: String): String =
        NicknameValidator.normalized(raw).ifBlank { FALLBACK_NAME }

    private fun encodeText(value: String): String {
        val encoder = Base64.getUrlEncoder().withoutPadding()
        return encoder.encodeToString(value.toByteArray(StandardCharsets.UTF_8))
    }

    private fun decodeText(value: String): String? = runCatching {
        String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8)
    }.getOrNull()
}
