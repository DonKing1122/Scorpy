package com.scorpy.app.service

import android.Manifest
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.scorpy.app.data.call.AndroidCallNotifier
import com.scorpy.app.data.call.CallActions
import com.scorpy.app.data.call.CallSessionManager
import com.scorpy.app.domain.call.CallState
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Keeps an outgoing or active call alive while the app is in the background and shows the
 * ongoing call notification. The microphone foreground service type is declared in the manifest.
 */
@AndroidEntryPoint
class CallForegroundService : Service() {

    @Inject
    lateinit var callSessionManager: CallSessionManager

    @Inject
    lateinit var notifier: AndroidCallNotifier

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var foregroundStarted = false

    override fun onCreate() {
        super.onCreate()
        notifier.ensureChannels()
        scope.launch {
            callSessionManager.state.collect { state -> render(state) }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        render(callSessionManager.state.value)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun render(state: CallState) {
        when (state) {
            CallState.Idle, is CallState.Incoming -> stopCallService()
            is CallState.Outgoing, is CallState.Active -> {
                val notification = notifier.buildOngoingNotification(state) ?: return
                if (!foregroundStarted) {
                    val started = runCatching {
                        startForeground(CallActions.NOTIFICATION_ID_ACTIVE, notification)
                    }.isSuccess
                    if (started) {
                        foregroundStarted = true
                    } else {
                        stopCallService()
                    }
                } else {
                    val canNotify = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
                        PackageManager.PERMISSION_GRANTED
                    if (canNotify) {
                        runCatching {
                            NotificationManagerCompat.from(this)
                                .notify(CallActions.NOTIFICATION_ID_ACTIVE, notification)
                        }
                    }
                }
            }
        }
    }

    private fun stopCallService() {
        if (foregroundStarted) {
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        }
        foregroundStarted = false
        stopSelf()
    }
}
