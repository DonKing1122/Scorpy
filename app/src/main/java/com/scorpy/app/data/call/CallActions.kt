package com.scorpy.app.data.call

/** Shared ids and intent actions for call notifications, the service and the receiver. */
object CallActions {
    const val CHANNEL_INCOMING = "incoming_calls"
    const val CHANNEL_ACTIVE = "active_calls"

    const val NOTIFICATION_ID_INCOMING = 4101
    const val NOTIFICATION_ID_ACTIVE = 4102

    const val ACTION_ACCEPT_CALL = "com.scorpy.app.action.ACCEPT_CALL"
    const val ACTION_DECLINE_CALL = "com.scorpy.app.action.DECLINE_CALL"
    const val ACTION_END_CALL = "com.scorpy.app.action.END_CALL"
    const val ACTION_TOGGLE_MUTE = "com.scorpy.app.action.TOGGLE_MUTE"
    const val ACTION_TOGGLE_SPEAKER = "com.scorpy.app.action.TOGGLE_SPEAKER"
}
