package com.scorpy.app.data.settings

import androidx.datastore.preferences.core.Preferences
import com.scorpy.app.domain.model.AppLanguage
import com.scorpy.app.domain.model.AppSettings
import com.scorpy.app.domain.model.AvatarPalette
import com.scorpy.app.domain.model.ThemeMode

internal fun Preferences.toAppSettings(): AppSettings = AppSettings(
    nickname = this[SettingsKeys.NICKNAME].orEmpty(),
    avatarColorArgb = AvatarPalette.normalize(this[SettingsKeys.AVATAR_COLOR] ?: AvatarPalette.DEFAULT_COLOR),
    onboardingCompleted = this[SettingsKeys.ONBOARDING_COMPLETED] ?: false,
    themeMode = ThemeMode.fromStorage(this[SettingsKeys.THEME_MODE]),
    language = this[SettingsKeys.LANGUAGE]?.let(AppLanguage::fromTag) ?: AppLanguage.systemDefault(),
    notificationsEnabled = this[SettingsKeys.NOTIFICATIONS_ENABLED] ?: true,
    soundEnabled = this[SettingsKeys.SOUND_ENABLED] ?: true,
    vibrationEnabled = this[SettingsKeys.VIBRATION_ENABLED] ?: true,
)
