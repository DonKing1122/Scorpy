package com.scorpy.app.ui.call

import androidx.lifecycle.ViewModel
import com.scorpy.app.data.call.CallSessionManager
import com.scorpy.app.domain.call.CallEvent
import com.scorpy.app.domain.call.CallState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

@HiltViewModel
class CallViewModel @Inject constructor(
    private val callSessionManager: CallSessionManager,
) : ViewModel() {

    val callState: StateFlow<CallState> = callSessionManager.state
    val events: SharedFlow<CallEvent> = callSessionManager.events

    fun accept() = callSessionManager.accept()
    fun decline() = callSessionManager.decline()
    fun hangUp() = callSessionManager.hangUp()
    fun toggleMute() = callSessionManager.toggleMute()
    fun toggleSpeaker() = callSessionManager.toggleSpeaker()
}
