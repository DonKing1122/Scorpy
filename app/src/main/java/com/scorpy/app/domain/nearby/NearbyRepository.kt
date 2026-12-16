package com.scorpy.app.domain.nearby

import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Nearby Connections boundary. One session advertises this device and discovers peers at the
 * same time using [com.google.android.gms.nearby.connection.Strategy.P2P_CLUSTER].
 *
 * [start] and [stop] control scanning. Established connections survive [stop] until the user
 * disconnects or the app process ends.
 */
interface NearbyRepository {
    val state: StateFlow<NearbyState>
    val events: SharedFlow<NearbyEvent>

    /** Payload bytes received from connected endpoints. */
    val payloads: SharedFlow<NearbyPayload>

    fun start(nickname: String, avatarColorArgb: Int)
    fun stop()
    fun connect(endpointId: String)
    fun acceptConnection(endpointId: String)
    fun rejectConnection(endpointId: String)
    fun disconnect(endpointId: String)

    /** Sends bytes to a connected endpoint. [onResult] reports whether Nearby accepted the payload. */
    fun sendPayload(endpointId: String, bytes: ByteArray, onResult: (success: Boolean) -> Unit)
}
