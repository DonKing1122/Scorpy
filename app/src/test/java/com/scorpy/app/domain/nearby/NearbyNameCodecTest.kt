package com.scorpy.app.domain.nearby

import com.scorpy.app.domain.model.AvatarPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NearbyNameCodecTest {

    @Test
    fun `round trip keeps nickname and avatar color`() {
        val color = AvatarPalette.COLORS[2]
        val encoded = NearbyNameCodec.encode("Scorpion_77", color)

        val decoded = NearbyNameCodec.decode(encoded)

        assertEquals("Scorpion_77", decoded.nickname)
        assertEquals(color, decoded.avatarColorArgb)
    }

    @Test
    fun `cyrillic and emoji nicknames survive the round trip`() {
        val color = AvatarPalette.COLORS[5]
        val nickname = "🦂 Скорпион"

        val decoded = NearbyNameCodec.decode(NearbyNameCodec.encode(nickname, color))

        assertEquals(nickname, decoded.nickname)
        assertEquals(color, decoded.avatarColorArgb)
    }

    @Test
    fun `separator in nickname is replaced so the payload stays parseable`() {
        val encoded = NearbyNameCodec.encode("Ann|Bob", AvatarPalette.DEFAULT_COLOR)

        val decoded = NearbyNameCodec.decode(encoded)

        assertEquals("Ann Bob", decoded.nickname)
        assertEquals(AvatarPalette.DEFAULT_COLOR, decoded.avatarColorArgb)
    }

    @Test
    fun `plain endpoint name from an older build uses the default color`() {
        val decoded = NearbyNameCodec.decode("  Old Phone  ")

        assertEquals("Old Phone", decoded.nickname)
        assertEquals(AvatarPalette.DEFAULT_COLOR, decoded.avatarColorArgb)
    }

    @Test
    fun `malformed payload keeps a readable nickname and default color`() {
        val missingColor = NearbyNameCodec.decode("scorpy:v1|Ann")
        val badColor = NearbyNameCodec.decode("scorpy:v1|Ann|not-hex")
        val missingName = NearbyNameCodec.decode("scorpy:v1||ffd97706")

        assertEquals("Ann", missingColor.nickname)
        assertEquals(AvatarPalette.DEFAULT_COLOR, missingColor.avatarColorArgb)
        assertEquals("Ann", badColor.nickname)
        assertEquals(AvatarPalette.DEFAULT_COLOR, badColor.avatarColorArgb)
        assertEquals("Scorpy", missingName.nickname)
        assertEquals(AvatarPalette.COLORS[0], missingName.avatarColorArgb)
    }

    @Test
    fun `unknown color is normalized to the palette default`() {
        val decoded = NearbyNameCodec.decode("scorpy:v1|Ann|123456")

        assertEquals("Ann", decoded.nickname)
        assertEquals(AvatarPalette.DEFAULT_COLOR, decoded.avatarColorArgb)
    }

    @Test
    fun `blank endpoint name gets the fallback name`() {
        assertEquals("Scorpy", NearbyNameCodec.decode(null).nickname)
        assertEquals("Scorpy", NearbyNameCodec.decode("   ").nickname)
        assertEquals("Scorpy", NearbyNameCodec.encode("   ", AvatarPalette.DEFAULT_COLOR).substringAfter('|').substringBefore('|'))
    }

    @Test
    fun `long plain name is limited to the nickname limit`() {
        val decoded = NearbyNameCodec.decode("a".repeat(50))

        assertEquals(20, decoded.nickname.length)
        assertTrue(decoded.nickname.all { it == 'a' })
    }
}
