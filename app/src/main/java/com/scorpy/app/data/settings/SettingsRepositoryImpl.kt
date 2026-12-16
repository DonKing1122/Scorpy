package com.scorpy.app.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import com.scorpy.app.domain.model.AppLanguage
import com.scorpy.app.domain.model.AppSettings
import com.scorpy.app.domain.model.AvatarPalette
import com.scorpy.app.domain.model.ThemeMode
import com.scorpy.app.domain.repository.SettingsRepository
import com.scorpy.app.domain.validation.NicknameValidator
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map

class SettingsRepositoryImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {

    override val settings: Flow<AppSettings> = dataStore.data
        .catch { throwable ->
            if (throwable is IOException) emit(emptyPreferences()) else throw throwable
        }
        .map { preferences -> preferences.toAppSettings() }

    override suspend fun updateProfile(nickname: String, avatarColorArgb: Int) {
        val cleanNickname = NicknameValidator.normalized(nickname)
        dataStore.edit { preferences ->
            preferences[SettingsKeys.NICKNAME] = cleanNickname
            preferences[SettingsKeys.AVATAR_COLOR] = AvatarPalette.normalize(avatarColorArgb)
        }
    }

    override suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { preferences ->
            preferences[SettingsKeys.ONBOARDING_COMPLETED] = completed
        }
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { preferences ->
            preferences[SettingsKeys.THEME_MODE] = mode.storageKey
        }
    }

    override suspend fun setLanguage(language: AppLanguage) {
        dataStore.edit { preferences ->
            preferences[SettingsKeys.LANGUAGE] = language.tag
        }
    }

    override suspend fun setNotificationsEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[SettingsKeys.NOTIFICATIONS_ENABLED] = enabled
        }
    }

    override suspend fun setSoundEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[SettingsKeys.SOUND_ENABLED] = enabled
        }
    }

    override suspend fun setVibrationEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[SettingsKeys.VIBRATION_ENABLED] = enabled
        }
    }

    override suspend fun ensureDeviceId(): String {
        val existing = dataStore.data
            .catch { throwable ->
                if (throwable is IOException) emit(emptyPreferences()) else throw throwable
            }
            .map { preferences -> preferences[SettingsKeys.DEVICE_ID] }
            .firstOrNull()
        if (!existing.isNullOrBlank()) return existing

        var deviceId = ""
        dataStore.edit { preferences ->
            val current = preferences[SettingsKeys.DEVICE_ID]
            if (!current.isNullOrBlank()) {
                deviceId = current
            } else {
                deviceId = UUID.randomUUID().toString().replace("-", "")
                preferences[SettingsKeys.DEVICE_ID] = deviceId
            }
        }
        return deviceId
    }
}
