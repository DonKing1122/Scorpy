package com.scorpy.app.domain.model

/**
 * Scorpion-inspired avatar palette. Colors are dark enough for a white initial in both themes.
 */
object AvatarPalette {
    val COLORS: List<Int> = listOf(
        0xFFD97706.toInt(), // amber
        0xFFDC4B2F.toInt(), // ember
        0xFFBE3455.toInt(), // rose
        0xFF8E3FA8.toInt(), // berry
        0xFF4B5BD6.toInt(), // indigo
        0xFF0E8F86.toInt(), // teal
        0xFF4D7C2F.toInt(), // moss
        0xFF3F4652.toInt(), // graphite
    )

    val DEFAULT_COLOR: Int = COLORS.first()

    fun normalize(colorArgb: Int): Int = if (colorArgb in COLORS) colorArgb else DEFAULT_COLOR
}
