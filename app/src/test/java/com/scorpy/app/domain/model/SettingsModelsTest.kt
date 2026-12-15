package com.scorpy.app.domain.model

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsModelsTest {

    @Test
    fun `theme mode round-trips through storage keys`() {
        ThemeMode.entries.forEach { mode ->
            assertEquals(mode, ThemeMode.fromStorage(mode.storageKey))
        }
    }

    @Test
    fun `unknown theme mode falls back to system`() {
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromStorage(null))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromStorage("unknown"))
    }

    @Test
    fun `language tag parsing accepts region suffixes and falls back to english`() {
        assertEquals(AppLanguage.RUSSIAN, AppLanguage.fromTag("ru"))
        assertEquals(AppLanguage.RUSSIAN, AppLanguage.fromTag("ru-RU"))
        assertEquals(AppLanguage.RUSSIAN, AppLanguage.fromTag("RU_ru"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag("en-US"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag("de"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag(null))
    }

    @Test
    fun `system default follows russian locale only`() {
        assertEquals(AppLanguage.RUSSIAN, AppLanguage.systemDefault(Locale.forLanguageTag("ru-RU")))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.systemDefault(Locale.forLanguageTag("en-US")))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.systemDefault(Locale.forLanguageTag("de-DE")))
    }

    @Test
    fun `avatar palette is unique and normalizes unknown colors`() {
        assertEquals(8, AvatarPalette.COLORS.size)
        assertEquals(AvatarPalette.COLORS.size, AvatarPalette.COLORS.toSet().size)
        assertEquals(AvatarPalette.DEFAULT_COLOR, AvatarPalette.normalize(0x000000))
        AvatarPalette.COLORS.forEach { color ->
            assertEquals(color, AvatarPalette.normalize(color))
        }
    }

    @Test
    fun `profile presence depends on non-blank nickname`() {
        assertFalse(AppSettings().hasProfile)
        assertFalse(AppSettings(nickname = "   ").hasProfile)
        assertTrue(AppSettings(nickname = "Аня").hasProfile)
    }
}
