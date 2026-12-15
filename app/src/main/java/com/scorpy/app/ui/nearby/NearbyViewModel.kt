package com.scorpy.app.ui.nearby

import android.content.Context
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.scorpy.app.data.nearby.NearbyPrerequisiteChecker
import com.scorpy.app.domain.model.AppSettings
import com.scorpy.app.domain.model.AvatarPalette
import com.scorpy.app.domain.nearby.NearbyEvent
import com.scorpy.app.domain.nearby.NearbyPrerequisite
import com.scorpy.app.domain.nearby.NearbyRepository
import com.scorpy.app.domain.nearby.NearbyState
import com.scorpy.app.domain.permissions.PermissionPolicy
import com.scorpy.app.domain.repository.SettingsRepository
import com.scorpy.app.ui.util.hasAllPermissions
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class NearbyUiState(
    val isProfileReady: Boolean = false,
    val hasPermission: Boolean = false,
    val permissionsRequested: Boolean = false,
    val missingPrerequisites: Set<NearbyPrerequisite> = emptySet(),
    val sessionRequested: Boolean = false,
    val sessionFailed: Boolean = false,
    val nearby: NearbyState = NearbyState(),
) {
    val needsPermission: Boolean
        get() = !hasPermission

    val needsSetup: Boolean
        get() = hasPermission && missingPrerequisites.isNotEmpty()

    val isStarting: Boolean
        get() = sessionRequested && !sessionFailed && !nearby.isSearching

    val isSearching: Boolean
        get() = sessionRequested && !sessionFailed && nearby.isSearching

    val canShowPeople: Boolean
        get() = hasPermission && missingPrerequisites.isEmpty() && isProfileReady && !sessionFailed
}

@HiltViewModel
class NearbyViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val nearbyRepository: NearbyRepository,
    private val settingsRepository: SettingsRepository,
    private val prerequisiteChecker: NearbyPrerequisiteChecker,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        NearbyUiState(hasPermission = currentHasPermission()),
    )
    val uiState: StateFlow<NearbyUiState> = _uiState.asStateFlow()

    val events: SharedFlow<NearbyEvent> = nearbyRepository.events

    private var screenResumed = false
    private var profileLoaded = false
    private var localNickname = ""
    private var localColor = AvatarPalette.DEFAULT_COLOR

    init {
        viewModelScope.launch {
            nearbyRepository.state.collect { nearby ->
                _uiState.update { it.copy(nearby = nearby) }
            }
        }
        viewModelScope.launch {
            nearbyRepository.events.collect { event ->
                if (event is NearbyEvent.SessionStartFailed) {
                    _uiState.update { it.copy(sessionFailed = true) }
                }
            }
        }
        viewModelScope.launch {
            settingsRepository.settings
                .catch { emit(AppSettings()) }
                .collect { settings -> onProfileSnapshot(settings) }
        }
    }

    /** Called from LifecycleResumeEffect. Refreshes permissions/radios and starts scanning when possible. */
    fun onScreenResumed() {
        screenResumed = true
        refreshEnvironment()
        syncSession()
    }

    /** Called when the Nearby screen leaves the foreground. Scanning stops; connected peers stay. */
    fun onScreenPaused() {
        screenResumed = false
        syncSession()
    }

    /** The system permission dialog has returned. */
    fun onPermissionResult() {
        _uiState.update { it.copy(permissionsRequested = true) }
        refreshEnvironment()
        syncSession()
    }

    fun connect(endpointId: String) = nearbyRepository.connect(endpointId)

    fun acceptConnection(endpointId: String) = nearbyRepository.acceptConnection(endpointId)

    fun rejectConnection(endpointId: String) = nearbyRepository.rejectConnection(endpointId)

    fun disconnect(endpointId: String) = nearbyRepository.disconnect(endpointId)

    /** Manual retry after scanning could not start. */
    fun retry() {
        val state = _uiState.value
        if (!canRunSession(state)) {
            syncSession()
            return
        }
        if (state.sessionRequested) nearbyRepository.stop()
        _uiState.update { it.copy(sessionRequested = true, sessionFailed = false) }
        nearbyRepository.start(localNickname, localColor)
    }

    private fun onProfileSnapshot(settings: AppSettings) {
        val newNickname = settings.nickname.trim()
        val newColor = settings.avatarColorArgb
        val profileChanged = profileLoaded && (localNickname != newNickname || localColor != newColor)
        profileLoaded = true
        localNickname = newNickname
        localColor = newColor
        _uiState.update { it.copy(isProfileReady = settings.hasProfile) }

        val state = _uiState.value
        if (profileChanged && state.sessionRequested) {
            if (canRunSession(state)) {
                // Advertise the new nickname/color right away while keeping the session active.
                nearbyRepository.stop()
                _uiState.update { it.copy(sessionFailed = false) }
                nearbyRepository.start(localNickname, localColor)
            } else {
                syncSession()
            }
        } else {
            syncSession()
        }
    }

    private fun refreshEnvironment() {
        val hasPermission = currentHasPermission()
        val missing = if (hasPermission) {
            runCatching { prerequisiteChecker.missingPrerequisites() }.getOrDefault(emptySet())
        } else {
            emptySet()
        }
        _uiState.update { it.copy(hasPermission = hasPermission, missingPrerequisites = missing) }
    }

    private fun syncSession() {
        val state = _uiState.value
        val shouldRun = canRunSession(state)
        when {
            shouldRun && !state.sessionRequested -> {
                _uiState.update { it.copy(sessionRequested = true, sessionFailed = false) }
                nearbyRepository.start(localNickname, localColor)
            }
            !shouldRun && state.sessionRequested -> {
                nearbyRepository.stop()
                _uiState.update { it.copy(sessionRequested = false, sessionFailed = false) }
            }
            !shouldRun && state.sessionFailed -> {
                _uiState.update { it.copy(sessionFailed = false) }
            }
        }
    }

    private fun canRunSession(state: NearbyUiState): Boolean =
        screenResumed &&
            state.hasPermission &&
            state.missingPrerequisites.isEmpty() &&
            profileLoaded &&
            localNickname.isNotBlank()

    private fun currentHasPermission(): Boolean = context.hasAllPermissions(
        PermissionPolicy.nearbyPermissions(Build.VERSION.SDK_INT),
    )
}
