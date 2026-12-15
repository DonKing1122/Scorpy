package com.scorpy.app.domain.nearby

import com.scorpy.app.domain.model.AvatarPalette
import com.scorpy.app.domain.validation.NicknameValidator

data class DecodedNearbyName(
    val nickname: String,
    val avatarColorArgb: Int,
)

/**
 * Encodes the local profile into the Nearby endpoint name. Nearby exchanges endpoint names
 * during discovery and the connection handshake, so a peer can show a nickname and avatar
 * color before any payload is sent.
 *
 * Format: `scorpy:v1|<nickname>|<argb-hex>`. The decoder also accepts a plain nickname from
 * older builds or a malformed value and falls back to a readable name with the default color.
 */
object NearbyNameCodec {
    private const val PREFIX = "scorpy:v1"
    private const val SEPARATOR = '|'
    private const val FALLBACK_NAME = "Scorpy"

    fun encode(nickname: String, colorArgb: Int): String {
        val name = cleanNickname(nickname)
            .replace(SEPARATOR, ' ')
            .trim()
            .ifBlank { FALLBACK_NAME }
        return "$PREFIX$SEPARATOR$name$SEPARATOR${Integer.toHexString(colorArgb)}"
    }

    fun decode(raw: String?): DecodedNearbyName {
        val value = raw?.trim().orEmpty()
        val parts = value.split(SEPARATOR, limit = 3)
        if (value.startsWith("$PREFIX$SEPARATOR")) {
            val name = cleanNickname(parts.getOrNull(1).orEmpty()).ifBlank { FALLBACK_NAME }
            val color = parts.getOrNull(2)
                ?.toLongOrNull(16)
                ?.toInt()
                ?.let(AvatarPalette::normalize)
                ?: AvatarPalette.DEFAULT_COLOR
            return DecodedNearbyName(nickname = name, avatarColorArgb = color)
        }
        return DecodedNearbyName(
            nickname = cleanNickname(value).ifBlank { FALLBACK_NAME },
            avatarColorArgb = AvatarPalette.DEFAULT_COLOR,
        )
    }

    private fun cleanNickname(raw: String): String = NicknameValidator.normalized(raw)
}
