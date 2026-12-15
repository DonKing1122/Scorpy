package com.scorpy.app.domain.model

import java.util.Locale

/**
 * All user-controlled settings. Every value is stored locally in DataStore.
 */
data class AppSettings(
    val nickname: String = "",
    val avatarColorArgb: Int = AvatarPalette.DEFAULT_COLOR,
    val onboardingCompleted: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val language: AppLanguage = AppLanguage.ENGLISH,
    val notificationsEnabled: Boolean = true,
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
) {
    val hasProfile: Boolean
        get() = nickname.isNotBlank()
}

enum class ThemeMode(val storageKey: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromStorage(value: String?): ThemeMode =
            entries.firstOrNull { it.storageKey == value } ?: SYSTEM
    }
}

enum class AppLanguage(val tag: String) {
    RUSSIAN("ru"),
    ENGLISH("en");

    companion object {
        fun fromTag(tag: String?): AppLanguage {
            val normalized = tag?.trim()?.lowercase(Locale.ROOT)?.substringBefore('-')?.substringBefore('_')
            return when (normalized) {
                RUSSIAN.tag -> RUSSIAN
                ENGLISH.tag -> ENGLISH
                else -> ENGLISH
            }
        }

        /** First launch follows the device language: Russian for `ru`, English for everything else. */
        fun systemDefault(locale: Locale = Locale.getDefault()): AppLanguage =
            if (locale.language.equals(RUSSIAN.tag, ignoreCase = true)) RUSSIAN else ENGLISH
    }
}
