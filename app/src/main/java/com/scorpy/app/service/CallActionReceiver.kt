package com.scorpy.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.scorpy.app.data.call.CallActions
import com.scorpy.app.data.call.CallSessionManager
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** Handles call notification actions that do not need the UI to open. */
@AndroidEntryPoint
class CallActionReceiver : BroadcastReceiver() {

    @Inject
    lateinit var callSessionManager: CallSessionManager

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            CallActions.ACTION_DECLINE_CALL -> callSessionManager.decline()
            CallActions.ACTION_END_CALL -> callSessionManager.hangUp()
            CallActions.ACTION_TOGGLE_MUTE -> callSessionManager.toggleMute()
            CallActions.ACTION_TOGGLE_SPEAKER -> callSessionManager.toggleSpeaker()
        }
    }
}
