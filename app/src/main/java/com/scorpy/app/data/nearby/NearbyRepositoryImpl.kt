package com.scorpy.app.data.nearby

import com.google.android.gms.nearby.connection.ConnectionsStatusCodes
import com.scorpy.app.domain.nearby.NEARBY_SERVICE_ID
import com.scorpy.app.domain.nearby.NearbyConnectionRequest
import com.scorpy.app.domain.nearby.NearbyEvent
import com.scorpy.app.domain.nearby.NearbyNameCodec
import com.scorpy.app.domain.nearby.NearbyPayload
import com.scorpy.app.domain.nearby.NearbyPeer
import com.scorpy.app.domain.nearby.NearbyRepository
import com.scorpy.app.domain.nearby.NearbyState
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Connection state machine for Stage 2.
 *
 * - [start] advertises this device and discovers peers at the same time.
 * - A tap on a peer sends a connection request.
 * - Both devices must accept the request after comparing the authentication token.
 * - [stop] stops advertising and discovery, declines undecided requests and keeps established
 *   connections. A session generation counter ignores late callbacks from old sessions.
 */
@Singleton
class NearbyRepositoryImpl @Inject constructor(
    private val transport: NearbyTransport,
) : NearbyRepository {

    private val _state = MutableStateFlow(NearbyState())
    override val state: StateFlow<NearbyState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<NearbyEvent>(extraBufferCapacity = 32)
    override val events: SharedFlow<NearbyEvent> = _events.asSharedFlow()

    private val _payloads = MutableSharedFlow<NearbyPayload>(extraBufferCapacity = 64)
    override val payloads: SharedFlow<NearbyPayload> = _payloads.asSharedFlow()

    private var active = false
    private var generation = 0
    private var localName = ""

    /** Requests that were already accepted locally when scanning stopped; disconnect as soon as they connect. */
    private val cancelOnConnect = mutableSetOf<String>()

    /** Endpoints disconnected by this device, so the callback does not produce a second event. */
    private val locallyDisconnected = mutableSetOf<String>()

    private val transportListener = object : NearbyTransportListener {
        override fun onEndpointFound(endpointId: String, endpointName: String) {
            handleEndpointFound(endpointId, endpointName)
        }

        override fun onEndpointLost(endpointId: String) {
            handleEndpointLost(endpointId)
        }

        override fun onConnectionInitiated(
            endpointId: String,
            endpointName: String,
            authenticationToken: String,
            isIncoming: Boolean,
        ) {
            handleConnectionInitiated(endpointId, endpointName, authenticationToken, isIncoming)
        }

        override fun onConnectionResult(endpointId: String, isSuccess: Boolean, statusCode: Int) {
            handleConnectionResult(endpointId, isSuccess, statusCode)
        }

        override fun onDisconnected(endpointId: String) {
            handleDisconnected(endpointId)
        }

        override fun onPayloadReceived(endpointId: String, bytes: ByteArray) {
            handlePayloadReceived(endpointId, bytes)
        }
    }

    init {
        transport.listener = transportListener
    }

    @Synchronized
    override fun start(nickname: String, avatarColorArgb: Int) {
        if (active) return
        active = true
        val startGeneration = ++generation
        localName = NearbyNameCodec.encode(nickname, avatarColorArgb)
        cancelOnConnect.clear()
        _state.update {
            it.copy(
                isAdvertising = false,
                isDiscovering = false,
                peers = emptyList(),
                pendingRequests = emptyList(),
                connectingEndpoints = emptySet(),
            )
        }
        transport.startAdvertising(localName, NEARBY_SERVICE_ID) { success, _ ->
            handleAdvertisingStarted(startGeneration, success)
        }
        transport.startDiscovery(NEARBY_SERVICE_ID) { success, _ ->
            handleDiscoveryStarted(startGeneration, success)
        }
    }

    @Synchronized
    override fun stop() {
        generation++
        active = false
        transport.stopAdvertising()
        transport.stopDiscovery()

        val snapshot = _state.value
        snapshot.pendingRequests.forEach { request ->
            if (request.acceptedLocally) {
                cancelOnConnect += request.endpointId
            } else {
                transport.rejectConnection(request.endpointId)
            }
        }
        cancelOnConnect += snapshot.connectingEndpoints

        _state.update {
            it.copy(
                isAdvertising = false,
                isDiscovering = false,
                peers = emptyList(),
                pendingRequests = emptyList(),
                connectingEndpoints = emptySet(),
            )
        }
    }

    @Synchronized
    override fun connect(endpointId: String) {
        if (!active) return
        val snapshot = _state.value
        val peer = snapshot.peers.firstOrNull { it.endpointId == endpointId } ?: return
        if (snapshot.connectedPeers.any { it.endpointId == endpointId }) return
        if (snapshot.pendingRequests.any { it.endpointId == endpointId }) return
        if (endpointId in snapshot.connectingEndpoints) return
        if (localName.isEmpty()) return

        _state.update { it.copy(connectingEndpoints = it.connectingEndpoints + endpointId) }
        transport.requestConnection(localName, endpointId) { success, _ ->
            handleRequestSent(endpointId, peer, success)
        }
    }

    @Synchronized
    override fun acceptConnection(endpointId: String) {
        val request = _state.value.pendingRequests.firstOrNull { it.endpointId == endpointId } ?: return
        if (request.acceptedLocally) return
        transport.acceptConnection(endpointId) { success, _ ->
            handleAcceptedLocally(endpointId, success)
        }
    }

    @Synchronized
    override fun rejectConnection(endpointId: String) {
        val request = _state.value.pendingRequests.firstOrNull { it.endpointId == endpointId } ?: return
        _state.update { current ->
            current.copy(pendingRequests = current.pendingRequests.filterNot { it.endpointId == endpointId })
        }
        if (request.acceptedLocally) {
            // Nearby cannot reject a request that was already accepted. Close it on connect instead.
            cancelOnConnect += endpointId
        } else {
            transport.rejectConnection(endpointId)
        }
    }

    @Synchronized
    override fun disconnect(endpointId: String) {
        val peer = _state.value.connectedPeers.firstOrNull { it.endpointId == endpointId } ?: return
        locallyDisconnected += endpointId
        _state.update { current ->
            current.copy(connectedPeers = current.connectedPeers.filterNot { it.endpointId == endpointId })
        }
        transport.disconnect(endpointId)
        _events.tryEmit(NearbyEvent.Disconnected(peer))
    }

    override fun sendPayload(endpointId: String, bytes: ByteArray, onResult: (success: Boolean) -> Unit) {
        val connected = synchronized(this) {
            _state.value.connectedPeers.any { it.endpointId == endpointId }
        }
        if (!connected || bytes.isEmpty()) {
            onResult(false)
            return
        }
        transport.sendPayload(endpointId, bytes, onResult)
    }

    private fun handlePayloadReceived(endpointId: String, bytes: ByteArray) {
        if (bytes.isEmpty()) return
        _payloads.tryEmit(NearbyPayload(endpointId, bytes))
    }

    @Synchronized
    private fun handleAdvertisingStarted(startGeneration: Int, success: Boolean) {
        if (startGeneration != generation || !active) {
            if (success && !active) transport.stopAdvertising()
            return
        }
        if (success) {
            _state.update { it.copy(isAdvertising = true) }
        } else {
            failSessionLocked(startGeneration)
        }
    }

    @Synchronized
    private fun handleDiscoveryStarted(startGeneration: Int, success: Boolean) {
        if (startGeneration != generation || !active) {
            if (success && !active) transport.stopDiscovery()
            return
        }
        if (success) {
            _state.update { it.copy(isDiscovering = true) }
        } else {
            failSessionLocked(startGeneration)
        }
    }

    /** If either half of scanning fails, stop the other half and report one clear error. */
    private fun failSessionLocked(startGeneration: Int) {
        if (startGeneration != generation) return
        generation++
        active = false
        transport.stopAdvertising()
        transport.stopDiscovery()
        _state.update { it.copy(isAdvertising = false, isDiscovering = false) }
        _events.tryEmit(NearbyEvent.SessionStartFailed)
    }

    @Synchronized
    private fun handleEndpointFound(endpointId: String, endpointName: String) {
        if (!active) return
        val decoded = NearbyNameCodec.decode(endpointName)
        val peer = NearbyPeer(
            endpointId = endpointId,
            nickname = decoded.nickname,
            avatarColorArgb = decoded.avatarColorArgb,
        )
        _state.update { current ->
            current.copy(
                peers = current.peers.replacePeer(peer).sortedWith(peerOrder),
            )
        }
    }

    @Synchronized
    private fun handleEndpointLost(endpointId: String) {
        _state.update { current ->
            current.copy(peers = current.peers.filterNot { it.endpointId == endpointId })
        }
    }

    @Synchronized
    private fun handleRequestSent(endpointId: String, peer: NearbyPeer, success: Boolean) {
        if (!success) {
            _state.update { it.copy(connectingEndpoints = it.connectingEndpoints - endpointId) }
            if (active) _events.tryEmit(NearbyEvent.RequestNotSent(peer))
            return
        }
        // The handshake callback may arrive before this task callback; in that case it has already
        // moved the endpoint from "connecting" to the pending request list.
        _state.update { current ->
            val handshakeArrived = current.pendingRequests.any { it.endpointId == endpointId } ||
                current.connectedPeers.any { it.endpointId == endpointId }
            if (handshakeArrived) {
                current.copy(connectingEndpoints = current.connectingEndpoints - endpointId)
            } else {
                current
            }
        }
    }

    @Synchronized
    private fun handleConnectionInitiated(
        endpointId: String,
        endpointName: String,
        authenticationToken: String,
        isIncoming: Boolean,
    ) {
        if (!active) {
            _state.update { it.copy(connectingEndpoints = it.connectingEndpoints - endpointId) }
            transport.rejectConnection(endpointId)
            return
        }
        val snapshot = _state.value
        if (snapshot.connectedPeers.any { it.endpointId == endpointId }) {
            // A second handshake for an established endpoint: keep only the existing connection.
            transport.rejectConnection(endpointId)
            return
        }

        val decoded = NearbyNameCodec.decode(endpointName)
        val known = snapshot.peers.firstOrNull { it.endpointId == endpointId }
        val peer = if (endpointName.isBlank() && known != null) {
            known
        } else {
            NearbyPeer(endpointId, decoded.nickname, decoded.avatarColorArgb)
        }

        _state.update { current ->
            val existing = current.pendingRequests.firstOrNull { it.endpointId == endpointId }
            val request = if (existing != null) {
                existing.copy(
                    nickname = peer.nickname,
                    avatarColorArgb = peer.avatarColorArgb,
                    authenticationToken = if (existing.acceptedLocally) existing.authenticationToken else authenticationToken,
                    isIncoming = if (existing.acceptedLocally) existing.isIncoming else isIncoming,
                )
            } else {
                NearbyConnectionRequest(
                    endpointId = endpointId,
                    nickname = peer.nickname,
                    avatarColorArgb = peer.avatarColorArgb,
                    authenticationToken = authenticationToken,
                    isIncoming = isIncoming,
                    acceptedLocally = false,
                )
            }
            current.copy(
                connectingEndpoints = current.connectingEndpoints - endpointId,
                pendingRequests = current.pendingRequests.replaceRequest(request),
                peers = current.peers.replacePeer(peer).sortedWith(peerOrder),
            )
        }
    }

    @Synchronized
    private fun handleAcceptedLocally(endpointId: String, success: Boolean) {
        val request = _state.value.pendingRequests.firstOrNull { it.endpointId == endpointId }
        if (success) {
            _state.update { current ->
                current.copy(
                    pendingRequests = current.pendingRequests.map { item ->
                        if (item.endpointId == endpointId) item.copy(acceptedLocally = true) else item
                    },
                )
            }
        } else {
            _state.update { current ->
                current.copy(
                    pendingRequests = current.pendingRequests.filterNot { it.endpointId == endpointId },
                    connectingEndpoints = current.connectingEndpoints - endpointId,
                )
            }
            if (active && request != null) {
                _events.tryEmit(NearbyEvent.AcceptFailed(request.peer))
            }
        }
    }

    @Synchronized
    private fun handleConnectionResult(endpointId: String, isSuccess: Boolean, statusCode: Int) {
        val snapshot = _state.value
        val pending = snapshot.pendingRequests.firstOrNull { it.endpointId == endpointId }
        val canceled = cancelOnConnect.remove(endpointId)
        val peer = pending?.peer
            ?: snapshot.connectedPeers.firstOrNull { it.endpointId == endpointId }
            ?: snapshot.peers.firstOrNull { it.endpointId == endpointId }

        if (isSuccess) {
            locallyDisconnected.remove(endpointId)
            _state.update { current ->
                current.copy(
                    pendingRequests = current.pendingRequests.filterNot { it.endpointId == endpointId },
                    connectingEndpoints = current.connectingEndpoints - endpointId,
                )
            }
            if (!active || canceled) {
                transport.disconnect(endpointId)
                return
            }
            if (peer == null) {
                transport.disconnect(endpointId)
                return
            }
            _state.update { current ->
                current.copy(
                    connectedPeers = current.connectedPeers.replacePeer(peer).sortedWith(peerOrder),
                    peers = current.peers.filterNot { it.endpointId == endpointId },
                )
            }
            _events.tryEmit(NearbyEvent.Connected(peer))
            return
        }

        _state.update { current ->
            current.copy(
                pendingRequests = current.pendingRequests.filterNot { it.endpointId == endpointId },
                connectingEndpoints = current.connectingEndpoints - endpointId,
            )
        }
        if (!active) return
        if (statusCode == ConnectionsStatusCodes.STATUS_ALREADY_CONNECTED_TO_ENDPOINT) return
        if (statusCode == ConnectionsStatusCodes.STATUS_CONNECTION_REJECTED) {
            peer?.let { _events.tryEmit(NearbyEvent.ConnectionDeclined(it)) }
        } else {
            _events.tryEmit(NearbyEvent.ConnectionFailed(peer))
        }
    }

    @Synchronized
    private fun handleDisconnected(endpointId: String) {
        val wasLocal = locallyDisconnected.remove(endpointId)
        val snapshot = _state.value
        val peer = snapshot.connectedPeers.firstOrNull { it.endpointId == endpointId }
            ?: snapshot.pendingRequests.firstOrNull { it.endpointId == endpointId }?.peer
        _state.update { current ->
            current.copy(
                connectedPeers = current.connectedPeers.filterNot { it.endpointId == endpointId },
                pendingRequests = current.pendingRequests.filterNot { it.endpointId == endpointId },
                connectingEndpoints = current.connectingEndpoints - endpointId,
            )
        }
        if (!wasLocal && active && peer != null) {
            _events.tryEmit(NearbyEvent.Disconnected(peer))
        }
    }

    private fun List<NearbyPeer>.replacePeer(peer: NearbyPeer): List<NearbyPeer> {
        val index = indexOfFirst { it.endpointId == peer.endpointId }
        return if (index < 0) this + peer else toMutableList().also { it[index] = peer }
    }

    private fun List<NearbyConnectionRequest>.replaceRequest(
        request: NearbyConnectionRequest,
    ): List<NearbyConnectionRequest> {
        val index = indexOfFirst { it.endpointId == request.endpointId }
        return if (index < 0) this + request else toMutableList().also { it[index] = request }
    }

    private val peerOrder: Comparator<NearbyPeer> = compareBy(
        { it.nickname.lowercase(Locale.ROOT) },
        { it.endpointId },
    )
}
