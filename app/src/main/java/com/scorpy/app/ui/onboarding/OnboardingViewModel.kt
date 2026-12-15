package com.scorpy.app.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.scorpy.app.domain.model.AvatarPalette
import com.scorpy.app.domain.repository.SettingsRepository
import com.scorpy.app.domain.validation.NicknameError
import com.scorpy.app.domain.validation.NicknameValidation
import com.scorpy.app.domain.validation.NicknameValidator
import com.scorpy.app.domain.validation.errorOrNull
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class OnboardingStep {
    WELCOME,
    PROFILE,
    PERMISSIONS,
}

data class OnboardingUiState(
    val isRestoring: Boolean = true,
    val step: OnboardingStep = OnboardingStep.WELCOME,
    val nickname: String = "",
    val avatarColorArgb: Int = AvatarPalette.DEFAULT_COLOR,
    val nicknameError: NicknameError? = null,
    val isSaving: Boolean = false,
    val saveFailed: Boolean = false,
)

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(OnboardingUiState())
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val stored = runCatching { settingsRepository.settings.first() }.getOrNull()
            _uiState.update { state ->
                val hasProfile = stored != null && stored.hasProfile
                state.copy(
                    isRestoring = false,
                    // A saved profile means the user already passed the profile step: resume at permissions.
                    step = if (hasProfile && !stored.onboardingCompleted) {
                        OnboardingStep.PERMISSIONS
                    } else {
                        OnboardingStep.WELCOME
                    },
                    nickname = if (hasProfile) stored.nickname else state.nickname,
                    avatarColorArgb = stored?.avatarColorArgb ?: state.avatarColorArgb,
                )
            }
        }
    }

    fun goToProfile() {
        _uiState.update { it.copy(step = OnboardingStep.PROFILE, saveFailed = false) }
    }

    fun onNicknameChanged(raw: String) {
        val sanitized = NicknameValidator.sanitizeInput(raw)
        _uiState.update { state ->
            state.copy(
                nickname = sanitized,
                nicknameError = if (sanitized.isBlank()) {
                    null
                } else {
                    NicknameValidator.validate(sanitized).errorOrNull()
                },
                saveFailed = false,
            )
        }
    }

    fun onAvatarColorSelected(colorArgb: Int) {
        _uiState.update { state -> state.copy(avatarColorArgb = colorArgb) }
    }

    fun back() {
        _uiState.update { state ->
            when (state.step) {
                OnboardingStep.WELCOME -> state
                OnboardingStep.PROFILE -> state.copy(step = OnboardingStep.WELCOME, saveFailed = false)
                OnboardingStep.PERMISSIONS -> state.copy(step = OnboardingStep.PROFILE, saveFailed = false)
            }
        }
    }

    fun submitProfile() {
        val state = _uiState.value
        if (state.isSaving) return
        val validation = NicknameValidator.validate(state.nickname)
        if (validation is NicknameValidation.Invalid) {
            _uiState.update { it.copy(nicknameError = validation.error) }
            return
        }
        val cleanNickname = NicknameValidator.normalized(state.nickname)
        _uiState.update {
            it.copy(
                isSaving = true,
                saveFailed = false,
                nickname = cleanNickname,
                nicknameError = null,
            )
        }
        viewModelScope.launch {
            val result = runCatching {
                settingsRepository.updateProfile(cleanNickname, state.avatarColorArgb)
            }
            _uiState.update { current ->
                if (result.isSuccess) {
                    current.copy(isSaving = false, step = OnboardingStep.PERMISSIONS)
                } else {
                    current.copy(isSaving = false, saveFailed = true)
                }
            }
        }
    }

    fun completeOnboarding(onSuccess: () -> Unit) {
        if (_uiState.value.isSaving) return
        _uiState.update { it.copy(isSaving = true, saveFailed = false) }
        viewModelScope.launch {
            val result = runCatching { settingsRepository.setOnboardingCompleted(true) }
            _uiState.update { it.copy(isSaving = false, saveFailed = result.isFailure) }
            if (result.isSuccess) {
                onSuccess()
            }
        }
    }
}
