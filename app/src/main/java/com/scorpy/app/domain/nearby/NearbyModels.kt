package com.scorpy.app.domain.nearby

/** Service ID shared by advertising and discovery. Both app variants and all users must use the same ID. */
const val NEARBY_SERVICE_ID = "com.scorpy.app"

/** A person visible in discovery, or already connected. */
data class NearbyPeer(
    val endpointId: String,
    val nickname: String,
    val avatarColorArgb: Int,
)

/**
 * A connection that Nearby has initiated and that is waiting for a decision from one or both sides.
 * [authenticationToken] is shown to the user so both devices can compare the same code.
 */
data class NearbyConnectionRequest(
    val endpointId: String,
    val nickname: String,
    val avatarColorArgb: Int,
    val authenticationToken: String,
    val isIncoming: Boolean,
    val acceptedLocally: Boolean = false,
) {
    val peer: NearbyPeer
        get() = NearbyPeer(endpointId, nickname, avatarColorArgb)
}

data class NearbyState(
    val isAdvertising: Boolean = false,
    val isDiscovering: Boolean = false,
    val peers: List<NearbyPeer> = emptyList(),
    val pendingRequests: List<NearbyConnectionRequest> = emptyList(),
    /** Outgoing requests that were sent, but the handshake has not arrived yet. */
    val connectingEndpoints: Set<String> = emptySet(),
    val connectedPeers: List<NearbyPeer> = emptyList(),
) {
    val isSearching: Boolean
        get() = isAdvertising && isDiscovering
}

/** Transient results shown to the user as a snackbar. */
sealed interface NearbyEvent {
    data class Connected(val peer: NearbyPeer) : NearbyEvent
    data class Disconnected(val peer: NearbyPeer) : NearbyEvent
    data class ConnectionDeclined(val peer: NearbyPeer?) : NearbyEvent
    data class ConnectionFailed(val peer: NearbyPeer?) : NearbyEvent
    data class RequestNotSent(val peer: NearbyPeer) : NearbyEvent
    data class AcceptFailed(val peer: NearbyPeer) : NearbyEvent
    data object SessionStartFailed : NearbyEvent
}

/** Small payload with the sender endpoint information. */
class NearbyPayload(
    val endpointId: String,
    val bytes: ByteArray,
)

/** Radio or system settings that must be on before Nearby Connections can discover devices. */
enum class NearbyPrerequisite {
    BLUETOOTH_OFF,
    WIFI_OFF,
    LOCATION_OFF,
}
