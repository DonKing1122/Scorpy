package com.scorpy.app.data.call

import com.scorpy.app.di.ApplicationScope
import com.scorpy.app.domain.call.CALL_FRAME_BYTES
import com.scorpy.app.domain.call.CALL_RING_TIMEOUT_MS
import com.scorpy.app.domain.call.CallAudioCodec
import com.scorpy.app.domain.call.CallEndReason
import com.scorpy.app.domain.call.CallEvent
import com.scorpy.app.domain.call.CallPeer
import com.scorpy.app.domain.call.CallState
import com.scorpy.app.domain.call.CallWireCodec
import com.scorpy.app.domain.call.CallWireMessage
import com.scorpy.app.domain.call.callIdOrNull
import com.scorpy.app.domain.call.peerOrNull
import com.scorpy.app.domain.chat.ChatHistoryRepository
import com.scorpy.app.domain.chat.ChatPeerDirectory
import com.scorpy.app.domain.model.AvatarPalette
import com.scorpy.app.domain.nearby.NearbyPayload
import com.scorpy.app.domain.nearby.NearbyRepository
import com.scorpy.app.domain.nearby.NearbyState
import com.scorpy.app.domain.repository.SettingsRepository
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Voice call state machine on top of Nearby Connections.
 *
 * Signaling uses [CallWireCodec] messages over the text payload channel. Audio uses fixed 20 ms
 * PCM frames packed by [CallAudioCodec] and sent as binary payloads only while a call is active.
 * One call at a time: an incoming invite during another call gets a busy reply. If both peers call
 * each other at the same time, the device with the smaller id keeps its outgoing call.
 */
@Singleton
class CallSessionManager @Inject constructor(
    private val nearbyRepository: NearbyRepository,
    private val chatHistoryRepository: ChatHistoryRepository,
    private val chatPeerDirectory: ChatPeerDirectory,
    private val settingsRepository: SettingsRepository,
    private val audioEngine: CallAudioEngine,
    private val notifier: CallNotifier,
    @ApplicationScope private val applicationScope: CoroutineScope,
) {
    private val _state = MutableStateFlow<CallState>(CallState.Idle)
    val state: StateFlow<CallState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<CallEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<CallEvent> = _events.asSharedFlow()

    private val lock = Any()
    private var started = false
    private var localDeviceId = ""
    private var timeoutJob: Job? = null

    /** Set only while audio is running, read from the capture thread. */
    @Volatile
    private var audioRoute: AudioRoute? = null

    private data class AudioRoute(val callId: String, val endpointId: String)

    fun start() {
        synchronized(lock) {
            if (started) return
            started = true
        }
        applicationScope.launch {
            localDeviceId = runCatching { settingsRepository.ensureDeviceId() }.getOrDefault("")
            launch {
                nearbyRepository.payloads.collect { payload -> onPayload(payload) }
            }
            launch {
                nearbyRepository.state.collect { nearbyState -> onNearbyState(nearbyState) }
            }
        }
    }

    /**
     * Starts an outgoing call to [peerId]. Returns false when the peer is not connected or another
     * call is already in progress.
     */
    fun call(peerId: String, nickname: String, avatarColorArgb: Int): Boolean {
        val endpointId = chatPeerDirectory.endpointForPeerId(peerId) ?: return false
        val connected = nearbyRepository.state.value.connectedPeers.any { it.endpointId == endpointId }
        if (!connected) return false

        val callId = newCallId()
        val peer = CallPeer(
            peerId = peerId,
            endpointId = endpointId,
            nickname = nickname.trim().ifBlank { FALLBACK_NAME },
            avatarColorArgb = AvatarPalette.normalize(avatarColorArgb),
        )
        synchronized(lock) {
            if (_state.value !is CallState.Idle) return false
            setStateLocked(CallState.Outgoing(callId, peer, System.currentTimeMillis()))
            scheduleTimeoutLocked(callId)
        }
        sendSignal(endpointId, CallWireMessage.Invite(callId)) { success ->
            if (!success) failOutgoing(callId)
        }
        return true
    }

    /** Answers the ringing incoming call. Requires microphone permission. */
    fun accept() {
        var endpoint = ""
        var callId = ""
        var startedAudio = false
        synchronized(lock) {
            val incoming = _state.value as? CallState.Incoming ?: return
            endpoint = incoming.peer.endpointId
            callId = incoming.callId
            cancelTimeoutLocked()
            audioRoute = AudioRoute(callId, endpoint)
            startedAudio = runCatching {
                audioEngine.start { frame -> onAudioFrame(callId, endpoint, frame) }
            }.isSuccess
            if (startedAudio) {
                setStateLocked(CallState.Active(callId, incoming.peer, System.currentTimeMillis()))
            } else {
                audioRoute = null
                stopAudioLocked()
                setStateLocked(CallState.Idle)
                emitEnded(incoming.peer, CallEndReason.FAILED)
            }
        }
        if (startedAudio) {
            sendSignal(endpoint, CallWireMessage.Accept(callId))
        } else {
            sendSignal(endpoint, CallWireMessage.End(callId))
        }
    }

    /** Declines the ringing incoming call. */
    fun decline() {
        var endpoint = ""
        var callId = ""
        synchronized(lock) {
            val incoming = _state.value as? CallState.Incoming ?: return
            endpoint = incoming.peer.endpointId
            callId = incoming.callId
            cancelTimeoutLocked()
            stopAudioLocked()
            setStateLocked(CallState.Idle)
        }
        sendSignal(endpoint, CallWireMessage.Reject(callId))
    }

    /** Ends the outgoing or active call on this device. */
    fun hangUp() {
        var endpoint = ""
        var callId = ""
        synchronized(lock) {
            val current = _state.value
            if (current is CallState.Idle || current is CallState.Incoming) return
            endpoint = current.peerOrNull?.endpointId ?: return
            callId = current.callIdOrNull ?: return
            cancelTimeoutLocked()
            stopAudioLocked()
            setStateLocked(CallState.Idle)
        }
        sendSignal(endpoint, CallWireMessage.End(callId))
    }

    fun toggleMute() {
        synchronized(lock) {
            val current = _state.value as? CallState.Active ?: return
            val muted = !current.isMuted
            audioEngine.setMuted(muted)
            setStateLocked(current.copy(isMuted = muted))
        }
    }

    fun toggleSpeaker() {
        synchronized(lock) {
            val current = _state.value as? CallState.Active ?: return
            val speakerOn = !current.isSpeakerOn
            audioEngine.setSpeakerOn(speakerOn)
            setStateLocked(current.copy(isSpeakerOn = speakerOn))
        }
    }

    private suspend fun onPayload(payload: NearbyPayload) {
        if (CallAudioCodec.isAudioPacket(payload.bytes)) {
            val frame = CallAudioCodec.decode(payload.bytes) ?: return
            val route = audioRoute ?: return
            if (route.callId != frame.callId || route.endpointId != payload.endpointId) return
            val active = synchronized(lock) { _state.value is CallState.Active }
            if (active) audioEngine.play(frame.pcm)
            return
        }
        val message = CallWireCodec.decode(payload.bytes) ?: return
        when (message) {
            is CallWireMessage.Invite -> handleInvite(payload.endpointId, message.callId)
            is CallWireMessage.Accept -> handleAccept(payload.endpointId, message.callId)
            is CallWireMessage.Reject -> handleReject(payload.endpointId, message.callId)
            is CallWireMessage.Busy -> handleBusy(payload.endpointId, message.callId)
            is CallWireMessage.End -> handleRemoteEnd(payload.endpointId, message.callId)
        }
    }

    private suspend fun handleInvite(endpointId: String, callId: String) {
        val peer = resolvePeer(endpointId)
        var busyTo: String? = null
        var endMessage: CallWireMessage.End? = null
        var endEndpoint: String? = null
        synchronized(lock) {
            when (val current = _state.value) {
                is CallState.Idle -> {
                    setStateLocked(CallState.Incoming(callId, peer, System.currentTimeMillis()))
                    scheduleTimeoutLocked(callId)
                }
                is CallState.Outgoing -> {
                    if (current.callId == callId) return
                    val localWins = localDeviceId.isEmpty() || localDeviceId < peer.peerId
                    if (localWins) {
                        busyTo = endpointId
                    } else {
                        // The other device wins the race: drop our outgoing call and ring instead.
                        cancelTimeoutLocked()
                        endMessage = CallWireMessage.End(current.callId)
                        endEndpoint = current.peer.endpointId
                        setStateLocked(CallState.Incoming(callId, peer, System.currentTimeMillis()))
                        scheduleTimeoutLocked(callId)
                    }
                }
                is CallState.Incoming -> if (current.callId != callId) busyTo = endpointId
                is CallState.Active -> if (current.callId != callId) busyTo = endpointId
            }
        }
        busyTo?.let { target -> sendSignal(target, CallWireMessage.Busy(callId)) }
        val message = endMessage
        val target = endEndpoint
        if (message != null && target != null) sendSignal(target, message)
    }

    private fun handleAccept(endpointId: String, callId: String) {
        var audioFailed = false
        synchronized(lock) {
            val current = _state.value as? CallState.Outgoing ?: return
            if (current.callId != callId || current.peer.endpointId != endpointId) return
            cancelTimeoutLocked()
            audioRoute = AudioRoute(callId, endpointId)
            val startedAudio = runCatching {
                audioEngine.start { frame -> onAudioFrame(callId, endpointId, frame) }
            }.isSuccess
            if (startedAudio) {
                setStateLocked(CallState.Active(callId, current.peer, System.currentTimeMillis()))
            } else {
                audioRoute = null
                stopAudioLocked()
                finishLocked(current.peer, CallEndReason.FAILED)
                audioFailed = true
            }
        }
        if (audioFailed) sendSignal(endpointId, CallWireMessage.End(callId))
    }

    private fun handleReject(endpointId: String, callId: String) {
        synchronized(lock) {
            val current = _state.value as? CallState.Outgoing ?: return
            if (current.callId != callId || current.peer.endpointId != endpointId) return
            finishLocked(current.peer, CallEndReason.DECLINED)
        }
    }

    private fun handleBusy(endpointId: String, callId: String) {
        synchronized(lock) {
            val current = _state.value as? CallState.Outgoing ?: return
            if (current.callId != callId || current.peer.endpointId != endpointId) return
            finishLocked(current.peer, CallEndReason.BUSY)
        }
    }

    private fun handleRemoteEnd(endpointId: String, callId: String) {
        synchronized(lock) {
            val current = _state.value
            val peer = current.peerOrNull ?: return
            if (current.callIdOrNull != callId || peer.endpointId != endpointId) return
            val reason = when (current) {
                is CallState.Active, is CallState.Outgoing -> CallEndReason.HUNG_UP
                is CallState.Incoming -> CallEndReason.CANCELED
                CallState.Idle -> return
            }
            finishLocked(peer, reason)
        }
    }

    private fun onNearbyState(nearbyState: NearbyState) {
        synchronized(lock) {
            val current = _state.value
            val peer = current.peerOrNull ?: return
            if (nearbyState.connectedPeers.none { it.endpointId == peer.endpointId }) {
                finishLocked(peer, CallEndReason.CONNECTION_LOST)
            }
        }
    }

    private fun onRingTimeout(callId: String) {
        var message: CallWireMessage? = null
        var endpoint: String? = null
        synchronized(lock) {
            when (val current = _state.value) {
                is CallState.Outgoing -> if (current.callId == callId) {
                    endpoint = current.peer.endpointId
                    message = CallWireMessage.End(callId)
                    finishLocked(current.peer, CallEndReason.TIMEOUT)
                }
                is CallState.Incoming -> if (current.callId == callId) {
                    endpoint = current.peer.endpointId
                    message = CallWireMessage.Reject(callId)
                    finishLocked(current.peer, CallEndReason.TIMEOUT)
                }
                else -> Unit
            }
        }
        val signal = message
        val target = endpoint
        if (signal != null && target != null) sendSignal(target, signal)
    }

    private fun failOutgoing(callId: String) {
        synchronized(lock) {
            val current = _state.value as? CallState.Outgoing ?: return
            if (current.callId != callId) return
            finishLocked(current.peer, CallEndReason.FAILED)
        }
    }

    private suspend fun resolvePeer(endpointId: String): CallPeer {
        val peerId = chatPeerDirectory.peerIdForEndpoint(endpointId) ?: endpointId
        val conversation = runCatching { chatHistoryRepository.getConversation(peerId) }.getOrNull()
        val nearbyPeer = nearbyRepository.state.value.connectedPeers.firstOrNull { it.endpointId == endpointId }
        val nickname = conversation?.nickname?.takeIf { it.isNotBlank() }
            ?: nearbyPeer?.nickname?.takeIf { it.isNotBlank() }
            ?: FALLBACK_NAME
        val color = conversation?.avatarColorArgb
            ?: nearbyPeer?.avatarColorArgb
            ?: AvatarPalette.DEFAULT_COLOR
        return CallPeer(
            peerId = peerId,
            endpointId = endpointId,
            nickname = nickname,
            avatarColorArgb = AvatarPalette.normalize(color),
        )
    }

    private fun onAudioFrame(callId: String, endpointId: String, frame: ByteArray) {
        val route = audioRoute ?: return
        if (route.callId != callId || route.endpointId != endpointId) return
        if (frame.size != CALL_FRAME_BYTES) return
        val packet = runCatching { CallAudioCodec.encode(callId, frame) }.getOrNull() ?: return
        nearbyRepository.sendPayload(endpointId, packet) { /* Audio frames are best effort. */ }
    }

    private fun scheduleTimeoutLocked(callId: String) {
        cancelTimeoutLocked()
        timeoutJob = applicationScope.launch {
            delay(CALL_RING_TIMEOUT_MS)
            onRingTimeout(callId)
        }
    }

    private fun cancelTimeoutLocked() {
        timeoutJob?.cancel()
        timeoutJob = null
    }

    private fun finishLocked(peer: CallPeer, reason: CallEndReason) {
        cancelTimeoutLocked()
        stopAudioLocked()
        setStateLocked(CallState.Idle)
        emitEnded(peer, reason)
    }

    private fun stopAudioLocked() {
        audioRoute = null
        runCatching { audioEngine.stop() }
    }

    private fun setStateLocked(newState: CallState) {
        _state.value = newState
        notifier.onStateChanged(newState)
    }

    private fun emitEnded(peer: CallPeer, reason: CallEndReason) {
        _events.tryEmit(CallEvent.Ended(peer.nickname, reason))
    }

    private fun sendSignal(
        endpointId: String,
        message: CallWireMessage,
        onResult: (Boolean) -> Unit = {},
    ) {
        nearbyRepository.sendPayload(endpointId, CallWireCodec.encode(message), onResult)
    }

    private fun newCallId(): String = UUID.randomUUID().toString().replace("-", "")

    private companion object {
        const val FALLBACK_NAME = "Scorpy"
    }
}
