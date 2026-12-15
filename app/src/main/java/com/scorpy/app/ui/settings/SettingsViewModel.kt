package com.scorpy.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.scorpy.app.domain.chat.ChatHistoryRepository
import com.scorpy.app.domain.locale.AppLocaleManager
import com.scorpy.app.domain.model.AppLanguage
import com.scorpy.app.domain.model.AppSettings
import com.scorpy.app.domain.model.ThemeMode
import com.scorpy.app.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val settings: AppSettings? = null,
)

sealed interface SettingsEvent {
    data object HistoryCleared : SettingsEvent
    data object SaveFailed : SettingsEvent
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val localeManager: AppLocaleManager,
    private val chatHistoryRepository: ChatHistoryRepository,
) : ViewModel() {

    val uiState: StateFlow<SettingsUiState> = settingsRepository.settings
        .map { settings -> SettingsUiState(settings = settings) }
        .catch { emit(SettingsUiState(settings = null)) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000),
            initialValue = SettingsUiState(),
        )

    private val _events = Channel<SettingsEvent>(capacity = Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private fun launchUpdate(
        onError: suspend () -> Unit = { _events.send(SettingsEvent.SaveFailed) },
        block: suspend () -> Unit,
    ) {
        viewModelScope.launch {
            try {
                block()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                onError()
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) = launchUpdate {
        settingsRepository.setThemeMode(mode)
    }

    fun setLanguage(language: AppLanguage) = launchUpdate {
        // Persist first so the choice survives the activity recreation triggered by the locale change.
        settingsRepository.setLanguage(language)
        localeManager.setLanguage(language)
    }

    fun updateProfile(nickname: String, avatarColorArgb: Int) = launchUpdate {
        settingsRepository.updateProfile(nickname, avatarColorArgb)
    }

    fun setNotificationsEnabled(enabled: Boolean) = launchUpdate {
        settingsRepository.setNotificationsEnabled(enabled)
    }

    fun setSoundEnabled(enabled: Boolean) = launchUpdate {
        settingsRepository.setSoundEnabled(enabled)
    }

    fun setVibrationEnabled(enabled: Boolean) = launchUpdate {
        settingsRepository.setVibrationEnabled(enabled)
    }

    fun clearChatHistory() = launchUpdate(
        block = {
            chatHistoryRepository.clearAll()
            _events.send(SettingsEvent.HistoryCleared)
        },
    )
}
