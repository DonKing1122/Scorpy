package com.scorpy.app.data.call

import com.scorpy.app.domain.call.CallState

/** Shows notifications and keeps the call foreground service in sync with the call state. */
interface CallNotifier {
    fun onStateChanged(state: CallState)
}
