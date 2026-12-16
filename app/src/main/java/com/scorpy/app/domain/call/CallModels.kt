package com.scorpy.app.domain.call

/** How long an unanswered call rings before it is cancelled automatically. */
const val CALL_RING_TIMEOUT_MS = 45_000L

/** The person on the other side of a call. [peerId] is the stable device id, [endpointId] is Nearby. */
data class CallPeer(
    val peerId: String,
    val endpointId: String,
    val nickname: String,
    val avatarColorArgb: Int,
)

sealed interface CallState {
    data object Idle : CallState

    data class Outgoing(
        val callId: String,
        val peer: CallPeer,
        val startedAt: Long,
    ) : CallState

    data class Incoming(
        val callId: String,
        val peer: CallPeer,
        val startedAt: Long,
    ) : CallState

    data class Active(
        val callId: String,
        val peer: CallPeer,
        val startedAt: Long,
        val isMuted: Boolean = false,
        val isSpeakerOn: Boolean = false,
    ) : CallState
}

val CallState.callIdOrNull: String?
    get() = when (this) {
        CallState.Idle -> null
        is CallState.Outgoing -> callId
        is CallState.Incoming -> callId
        is CallState.Active -> callId
    }

val CallState.peerOrNull: CallPeer?
    get() = when (this) {
        CallState.Idle -> null
        is CallState.Outgoing -> peer
        is CallState.Incoming -> peer
        is CallState.Active -> peer
    }

enum class CallEndReason {
    HUNG_UP,
    DECLINED,
    BUSY,
    CANCELED,
    TIMEOUT,
    CONNECTION_LOST,
    FAILED,
}

sealed interface CallEvent {
    data class Ended(val peerName: String, val reason: CallEndReason) : CallEvent
}
