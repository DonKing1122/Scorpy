package com.scorpy.app.data.nearby

import com.google.android.gms.nearby.connection.ConnectionsStatusCodes
import com.scorpy.app.domain.model.AvatarPalette
import com.scorpy.app.domain.nearby.NEARBY_SERVICE_ID
import com.scorpy.app.domain.nearby.NearbyEvent
import com.scorpy.app.domain.nearby.NearbyNameCodec
import com.scorpy.app.domain.nearby.NearbyPayload
import com.scorpy.app.domain.nearby.NearbyPeer
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NearbyRepositoryImplTest {

    private class FakeNearbyTransport : NearbyTransport {
        override var listener: NearbyTransportListener? = null

        var advertiseSucceeds = true
        var discoverySucceeds = true
        var requestSucceeds = true
        var acceptSucceeds = true

        var localName: String? = null
        var serviceId: String? = null
        var discoveryServiceId: String? = null
        val requestCalls = mutableListOf<Pair<String, String>>()
        val accepted = mutableListOf<String>()
        val rejected = mutableListOf<String>()
        val disconnected = mutableListOf<String>()
        val stops = mutableListOf<String>()

        override fun startAdvertising(
            localName: String,
            serviceId: String,
            onResult: (Boolean, Int) -> Unit,
        ) {
            this.localName = localName
            this.serviceId = serviceId
            onResult(advertiseSucceeds, if (advertiseSucceeds) 0 else 13)
        }

        override fun startDiscovery(
            serviceId: String,
            onResult: (Boolean, Int) -> Unit,
        ) {
            discoveryServiceId = serviceId
            onResult(discoverySucceeds, if (discoverySucceeds) 0 else 13)
        }

        override fun stopAdvertising() {
            stops += "advertise"
        }

        override fun stopDiscovery() {
            stops += "discover"
        }

        override fun requestConnection(
            localName: String,
            endpointId: String,
            onResult: (Boolean, Int) -> Unit,
        ) {
            requestCalls += localName to endpointId
            onResult(requestSucceeds, if (requestSucceeds) 0 else 13)
        }

        override fun acceptConnection(
            endpointId: String,
            onResult: (Boolean, Int) -> Unit,
        ) {
            accepted += endpointId
            onResult(acceptSucceeds, if (acceptSucceeds) 0 else 13)
        }

        override fun rejectConnection(endpointId: String) {
            rejected += endpointId
        }

        override fun disconnect(endpointId: String) {
            disconnected += endpointId
        }

        val sentPayloads = mutableListOf<Pair<String, ByteArray>>()
        var payloadSucceeds = true

        override fun sendPayload(endpointId: String, bytes: ByteArray, onResult: (Boolean) -> Unit) {
            sentPayloads += endpointId to bytes
            onResult(payloadSucceeds)
        }
    }

    private fun TestScope.newRepository(
        configure: FakeNearbyTransport.() -> Unit = {},
    ): Pair<NearbyRepositoryImpl, FakeNearbyTransport> {
        val transport = FakeNearbyTransport().apply(configure)
        val repository = NearbyRepositoryImpl(transport)
        return repository to transport
    }

    private fun TestScope.collectEvents(repository: NearbyRepositoryImpl): MutableList<NearbyEvent> {
        val events = mutableListOf<NearbyEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            repository.events.collect { events += it }
        }
        return events
    }

    private fun FakeNearbyTransport.discover(
        endpointId: String,
        nickname: String,
        color: Int = AvatarPalette.DEFAULT_COLOR,
    ) {
        listener?.onEndpointFound(endpointId, NearbyNameCodec.encode(nickname, color))
    }

    private fun FakeNearbyTransport.initiate(
        endpointId: String,
        nickname: String,
        color: Int = AvatarPalette.DEFAULT_COLOR,
        token: String = "1234",
        isIncoming: Boolean = true,
    ) {
        listener?.onConnectionInitiated(
            endpointId = endpointId,
            endpointName = NearbyNameCodec.encode(nickname, color),
            authenticationToken = token,
            isIncoming = isIncoming,
        )
    }

    private fun NearbyRepositoryImpl.connectBothSides(
        transport: FakeNearbyTransport,
        endpointId: String = "ep-1",
        nickname: String = "Bob",
        color: Int = AvatarPalette.COLORS[2],
    ) {
        transport.discover(endpointId, nickname, color)
        connect(endpointId)
        transport.initiate(endpointId, nickname, color, isIncoming = false)
        acceptConnection(endpointId)
        transport.listener?.onConnectionResult(endpointId, true, ConnectionsStatusCodes.STATUS_OK)
    }

    @Test
    fun `start advertises and discovers with the encoded local profile`() = runTest {
        val (repository, transport) = newRepository()

        repository.start("Ann", AvatarPalette.COLORS[1])

        val state = repository.state.value
        assertTrue(state.isAdvertising)
        assertTrue(state.isDiscovering)
        assertTrue(state.isSearching)
        assertEquals(NearbyNameCodec.encode("Ann", AvatarPalette.COLORS[1]), transport.localName)
        assertEquals(NEARBY_SERVICE_ID, transport.serviceId)
        assertEquals(NEARBY_SERVICE_ID, transport.discoveryServiceId)
    }

    @Test
    fun `discovered endpoints are decoded and lost endpoints disappear`() = runTest {
        val (repository, transport) = newRepository()
        repository.start("Ann", AvatarPalette.DEFAULT_COLOR)
        val bobColor = AvatarPalette.COLORS[3]

        transport.discover("ep-bob", "Bob", bobColor)
        transport.listener?.onEndpointFound("ep-plain", "Plain")

        assertEquals(
            listOf(
                NearbyPeer("ep-bob", "Bob", bobColor),
                NearbyPeer("ep-plain", "Plain", AvatarPalette.DEFAULT_COLOR),
            ),
            repository.state.value.peers,
        )

        transport.listener?.onEndpointLost("ep-bob")

        assertEquals(listOf("ep-plain"), repository.state.value.peers.map { it.endpointId })
    }

    @Test
    fun `full handshake connects the peer after both sides accept`() = runTest {
        val (repository, transport) = newRepository()
        val events = collectEvents(repository)
        val bobColor = AvatarPalette.COLORS[2]
        val bob = NearbyPeer("ep-1", "Bob", bobColor)
        repository.start("Ann", AvatarPalette.DEFAULT_COLOR)
        transport.discover("ep-1", "Bob", bobColor)

        repository.connect("ep-1")

        assertEquals("ep-1", transport.requestCalls.single().second)
        assertEquals(NearbyNameCodec.encode("Ann", AvatarPalette.DEFAULT_COLOR), transport.requestCalls.single().first)
        assertEquals(setOf("ep-1"), repository.state.value.connectingEndpoints)

        transport.initiate("ep-1", "Bob", bobColor, token = "4821", isIncoming = false)

        val request = repository.state.value.pendingRequests.single()
        assertEquals("4821", request.authenticationToken)
        assertFalse(request.isIncoming)
        assertFalse(request.acceptedLocally)
        assertTrue(repository.state.value.connectingEndpoints.isEmpty())

        repository.acceptConnection("ep-1")

        assertEquals(listOf("ep-1"), transport.accepted)
        assertTrue(repository.state.value.pendingRequests.single().acceptedLocally)

        transport.listener?.onConnectionResult("ep-1", true, ConnectionsStatusCodes.STATUS_OK)

        val state = repository.state.value
        assertEquals(listOf(bob), state.connectedPeers)
        assertTrue(state.pendingRequests.isEmpty())
        assertTrue(state.peers.isEmpty())
        assertEquals(listOf<NearbyEvent>(NearbyEvent.Connected(bob)), events)
    }

    @Test
    fun `incoming request carries the authentication token and can be declined`() = runTest {
        val (repository, transport) = newRepository()
        repository.start("Ann", AvatarPalette.DEFAULT_COLOR)
        transport.discover("ep-1", "Bob", AvatarPalette.COLORS[2])

        transport.initiate("ep-1", "Bob", AvatarPalette.COLORS[2], token = "7710", isIncoming = true)

        val request = repository.state.value.pendingRequests.single()
        assertEquals("7710", request.authenticationToken)
        assertTrue(request.isIncoming)

        repository.rejectConnection("ep-1")

        assertTrue(repository.state.value.pendingRequests.isEmpty())
        assertEquals(listOf("ep-1"), transport.rejected)
        // The person is still nearby and can be invited again.
        assertEquals(listOf("ep-1"), repository.state.value.peers.map { it.endpointId })
    }

    @Test
    fun `accepted local request that is declined remotely reports the decline`() = runTest {
        val (repository, transport) = newRepository()
        val events = collectEvents(repository)
        val bobColor = AvatarPalette.COLORS[2]
        val bob = NearbyPeer("ep-1", "Bob", bobColor)
        repository.start("Ann", AvatarPalette.DEFAULT_COLOR)
        transport.discover("ep-1", "Bob", bobColor)
        repository.connect("ep-1")
        transport.initiate("ep-1", "Bob", bobColor, token = "4821", isIncoming = false)
        repository.acceptConnection("ep-1")

        transport.listener?.onConnectionResult("ep-1", false, ConnectionsStatusCodes.STATUS_CONNECTION_REJECTED)

        val state = repository.state.value
        assertTrue(state.pendingRequests.isEmpty())
        assertTrue(state.connectedPeers.isEmpty())
        assertEquals(listOf("ep-1"), state.peers.map { it.endpointId })
        assertEquals(listOf<NearbyEvent>(NearbyEvent.ConnectionDeclined(bob)), events)
    }

    @Test
    fun `failed request returns the peer to the available list`() = runTest {
        val (repository, transport) = newRepository { requestSucceeds = false }
        val events = collectEvents(repository)
        val bob = NearbyPeer("ep-1", "Bob", AvatarPalette.DEFAULT_COLOR)
        repository.start("Ann", AvatarPalette.DEFAULT_COLOR)
        transport.discover("ep-1", "Bob")

        repository.connect("ep-1")

        assertTrue(repository.state.value.connectingEndpoints.isEmpty())
        assertTrue(repository.state.value.pendingRequests.isEmpty())
        assertEquals(listOf(bob), repository.state.value.peers)
        assertEquals(listOf<NearbyEvent>(NearbyEvent.RequestNotSent(bob)), events)
    }

    @Test
    fun `stop declines undecided requests and clears the live list`() = runTest {
        val (repository, transport) = newRepository()
        repository.start("Ann", AvatarPalette.DEFAULT_COLOR)
        transport.discover("ep-1", "Bob")
        transport.discover("ep-2", "Cara")
        transport.initiate("ep-1", "Bob", isIncoming = true)
        repository.connect("ep-2")
        transport.initiate("ep-2", "Cara", isIncoming = false)

        repository.stop()

        val state = repository.state.value
        assertFalse(state.isAdvertising)
        assertFalse(state.isDiscovering)
        assertTrue(state.peers.isEmpty())
        assertTrue(state.pendingRequests.isEmpty())
        assertTrue(state.connectingEndpoints.isEmpty())
        assertTrue(transport.rejected.containsAll(listOf("ep-1", "ep-2")))
        assertTrue(transport.stops.containsAll(listOf("advertise", "discover")))
    }

    @Test
    fun `stop cancels a locally accepted handshake and disconnects once it completes`() = runTest {
        val (repository, transport) = newRepository()
        val events = collectEvents(repository)
        repository.start("Ann", AvatarPalette.DEFAULT_COLOR)
        transport.discover("ep-1", "Bob")
        transport.initiate("ep-1", "Bob", isIncoming = true)
        repository.acceptConnection("ep-1")
        assertTrue(repository.state.value.pendingRequests.single().acceptedLocally)

        repository.stop()

        assertTrue(repository.state.value.pendingRequests.isEmpty())
        assertTrue(transport.rejected.isEmpty())

        transport.listener?.onConnectionResult("ep-1", true, ConnectionsStatusCodes.STATUS_OK)

        assertTrue(repository.state.value.connectedPeers.isEmpty())
        assertEquals(listOf("ep-1"), transport.disconnected)
        assertTrue(events.isEmpty())
    }

    @Test
    fun `startup failure stops both halves and emits one error`() = runTest {
        val (repository, transport) = newRepository { advertiseSucceeds = false }
        val events = collectEvents(repository)

        repository.start("Ann", AvatarPalette.DEFAULT_COLOR)

        val state = repository.state.value
        assertFalse(state.isAdvertising)
        assertFalse(state.isDiscovering)
        assertFalse(state.isSearching)
        assertTrue(transport.stops.containsAll(listOf("advertise", "discover")))
        assertEquals(listOf<NearbyEvent>(NearbyEvent.SessionStartFailed), events)
    }

    @Test
    fun `disconnect removes a connected peer without a duplicate notice`() = runTest {
        val (repository, transport) = newRepository()
        val events = collectEvents(repository)
        val bobColor = AvatarPalette.COLORS[2]
        val bob = NearbyPeer("ep-1", "Bob", bobColor)
        repository.start("Ann", AvatarPalette.DEFAULT_COLOR)
        repository.connectBothSides(transport)
        events.clear()

        repository.disconnect("ep-1")

        assertTrue(repository.state.value.connectedPeers.isEmpty())
        assertEquals(listOf("ep-1"), transport.disconnected)
        assertEquals(listOf<NearbyEvent>(NearbyEvent.Disconnected(bob)), events)

        // The Nearby callback for our own disconnect must not show a second snackbar.
        transport.listener?.onDisconnected("ep-1")

        assertEquals(listOf<NearbyEvent>(NearbyEvent.Disconnected(bob)), events)
    }

    @Test
    fun `remote disconnect removes the peer and reports it`() = runTest {
        val (repository, transport) = newRepository()
        val events = collectEvents(repository)
        val bobColor = AvatarPalette.COLORS[2]
        val bob = NearbyPeer("ep-1", "Bob", bobColor)
        repository.start("Ann", AvatarPalette.DEFAULT_COLOR)
        repository.connectBothSides(transport)
        events.clear()

        transport.listener?.onDisconnected("ep-1")

        assertTrue(repository.state.value.connectedPeers.isEmpty())
        assertEquals(listOf<NearbyEvent>(NearbyEvent.Disconnected(bob)), events)
    }

    @Test
    fun `payloads are forwarded both ways only for connected endpoints`() = runTest {
        val (repository, transport) = newRepository()
        val received = mutableListOf<NearbyPayload>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            repository.payloads.collect { received += it }
        }
        repository.start("Ann", AvatarPalette.DEFAULT_COLOR)
        val bytes = "hello".encodeToByteArray()

        var sendResult: Boolean? = null
        repository.sendPayload("ep-1", bytes) { sendResult = it }
        assertEquals(false, sendResult)
        assertTrue(transport.sentPayloads.isEmpty())

        repository.connectBothSides(transport)
        transport.listener?.onPayloadReceived("ep-1", bytes)

        assertEquals(1, received.size)
        assertEquals("ep-1", received.single().endpointId)
        assertTrue(bytes.contentEquals(received.single().bytes))

        repository.sendPayload("ep-1", bytes) { sendResult = it }
        assertEquals(true, sendResult)
        assertEquals("ep-1", transport.sentPayloads.single().first)
        assertTrue(bytes.contentEquals(transport.sentPayloads.single().second))
    }

    @Test
    fun `late handshake after stop is rejected immediately`() = runTest {
        val (repository, transport) = newRepository()
        repository.start("Ann", AvatarPalette.DEFAULT_COLOR)
        transport.discover("ep-1", "Bob")
        repository.connect("ep-1")
        repository.stop()

        transport.initiate("ep-1", "Bob", isIncoming = true)

        assertTrue(repository.state.value.pendingRequests.isEmpty())
        assertEquals(listOf("ep-1"), transport.rejected)
    }
}
