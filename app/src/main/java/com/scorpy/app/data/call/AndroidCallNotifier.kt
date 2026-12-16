package com.scorpy.app.data.call

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.scorpy.app.MainActivity
import com.scorpy.app.R
import com.scorpy.app.domain.call.CallState
import com.scorpy.app.service.CallActionReceiver
import com.scorpy.app.service.CallForegroundService
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Android notifications for calls.
 *
 * Incoming calls get a high-priority notification with ringtone, vibration, a full-screen intent
 * and Accept / Decline actions. Outgoing and active calls are represented by the foreground
 * service notification built by [buildOngoingNotification].
 */
@Singleton
class AndroidCallNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
) : CallNotifier {

    override fun onStateChanged(state: CallState) {
        ensureChannels()
        when (state) {
            CallState.Idle -> {
                cancelNotification(CallActions.NOTIFICATION_ID_INCOMING)
                cancelNotification(CallActions.NOTIFICATION_ID_ACTIVE)
                stopService()
            }
            is CallState.Incoming -> {
                cancelNotification(CallActions.NOTIFICATION_ID_ACTIVE)
                stopService()
                showIncoming(state)
            }
            is CallState.Outgoing, is CallState.Active -> {
                cancelNotification(CallActions.NOTIFICATION_ID_INCOMING)
                startService()
            }
        }
    }

    fun ensureChannels() {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CallActions.CHANNEL_INCOMING) == null) {
            val ringtone = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val channel = NotificationChannel(
                CallActions.CHANNEL_INCOMING,
                context.getString(R.string.call_channel_incoming),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.call_channel_incoming_desc)
                enableVibration(true)
                vibrationPattern = longArrayOf(0L, 800L, 800L, 800L)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setSound(ringtone, attributes)
            }
            manager.createNotificationChannel(channel)
        }
        if (manager.getNotificationChannel(CallActions.CHANNEL_ACTIVE) == null) {
            val channel = NotificationChannel(
                CallActions.CHANNEL_ACTIVE,
                context.getString(R.string.call_channel_active),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = context.getString(R.string.call_channel_active_desc)
                enableVibration(false)
                setSound(null, null)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun buildOngoingNotification(state: CallState): Notification? {
        val outgoing = state as? CallState.Outgoing
        val active = state as? CallState.Active
        val peer = outgoing?.peer ?: active?.peer ?: return null
        val peerName = peer.nickname.ifBlank { context.getString(R.string.app_name) }
        val status = when (state) {
            is CallState.Outgoing -> context.getString(R.string.call_status_calling)
            is CallState.Active -> context.getString(R.string.call_status_active)
            else -> return null
        }
        val builder = NotificationCompat.Builder(context, CallActions.CHANNEL_ACTIVE)
            .setSmallIcon(R.drawable.ic_call_notification)
            .setContentTitle(peerName)
            .setContentText(status)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openAppPendingIntent())
        if (state is CallState.Active) {
            val muteLabel = context.getString(
                if (state.isMuted) R.string.call_unmute else R.string.call_mute,
            )
            builder.addAction(
                0,
                muteLabel,
                broadcastPendingIntent(CallActions.ACTION_TOGGLE_MUTE, REQUEST_TOGGLE_MUTE),
            )
            val speakerLabel = context.getString(
                if (state.isSpeakerOn) R.string.call_speaker_off else R.string.call_speaker,
            )
            builder.addAction(
                0,
                speakerLabel,
                broadcastPendingIntent(CallActions.ACTION_TOGGLE_SPEAKER, REQUEST_TOGGLE_SPEAKER),
            )
        }
        val endLabel = context.getString(
            if (state is CallState.Outgoing) R.string.call_cancel else R.string.call_end,
        )
        builder.addAction(
            0,
            endLabel,
            broadcastPendingIntent(CallActions.ACTION_END_CALL, REQUEST_END_CALL),
        )
        return builder.build()
    }

    private fun showIncoming(state: CallState.Incoming) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        ) {
            // Without notification permission the in-app call screen still rings while the app is open.
            return
        }
        val peerName = state.peer.nickname.ifBlank { context.getString(R.string.app_name) }
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(context, REQUEST_OPEN, openIntent, PENDING_FLAGS)
        val acceptIntent = Intent(context, MainActivity::class.java).apply {
            action = CallActions.ACTION_ACCEPT_CALL
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val acceptPending = PendingIntent.getActivity(context, REQUEST_ACCEPT, acceptIntent, PENDING_FLAGS)
        val declinePending = broadcastPendingIntent(CallActions.ACTION_DECLINE_CALL, REQUEST_DECLINE)

        val notification = NotificationCompat.Builder(context, CallActions.CHANNEL_INCOMING)
            .setSmallIcon(R.drawable.ic_call_notification)
            .setContentTitle(peerName)
            .setContentText(context.getString(R.string.call_incoming_body, peerName))
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOngoing(true)
            .setAutoCancel(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openPending)
            .setFullScreenIntent(openPending, true)
            .addAction(0, context.getString(R.string.call_decline), declinePending)
            .addAction(0, context.getString(R.string.call_accept), acceptPending)
            .build()
        runCatching {
            NotificationManagerCompat.from(context)
                .notify(CallActions.NOTIFICATION_ID_INCOMING, notification)
        }
    }

    private fun openAppPendingIntent(): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(context, REQUEST_OPEN, intent, PENDING_FLAGS)
    }

    private fun broadcastPendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, CallActionReceiver::class.java).setAction(action)
        return PendingIntent.getBroadcast(context, requestCode, intent, PENDING_FLAGS)
    }

    private fun startService() {
        runCatching {
            val intent = Intent(context, CallForegroundService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }
    }

    private fun stopService() {
        runCatching { context.stopService(Intent(context, CallForegroundService::class.java)) }
    }

    private fun cancelNotification(id: Int) {
        runCatching { NotificationManagerCompat.from(context).cancel(id) }
    }

    private companion object {
        const val REQUEST_OPEN = 100
        const val REQUEST_ACCEPT = 101
        const val REQUEST_DECLINE = 102
        const val REQUEST_END_CALL = 103
        const val REQUEST_TOGGLE_MUTE = 104
        const val REQUEST_TOGGLE_SPEAKER = 105
        const val PENDING_FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    }
}
