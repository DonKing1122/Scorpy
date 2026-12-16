package com.scorpy.app.data.call

import com.scorpy.app.domain.call.CALL_FRAME_BYTES
import com.scorpy.app.domain.call.CALL_RING_TIMEOUT_MS
import com.scorpy.app.domain.call.CallAudioCodec
import com.scorpy.app.domain.call.CallEndReason
import com.scorpy.app.domain.call.CallEvent
import com.scorpy.app.domain.call.CallState
import com.scorpy.app.domain.call.CallWireCodec
import com.scorpy.app.domain.call.CallWireMessage
import com.scorpy.app.domain.chat.ChatHistoryRepository
import com.scorpy.app.domain.chat.ChatMessage
import com.scorpy.app.domain.chat.ChatPeerDirectory
import com.scorpy.app.domain.chat.Conversation
import com.scorpy.app.domain.chat.MessageStatus
import com.scorpy.app.domain.model.AppLanguage
import com.scorpy.app.domain.model.AppSettings
import com.scorpy.app.domain.model.AvatarPalette
import com.scorpy.app.domain.model.ThemeMode
import com.scorpy.app.domain.nearby.NearbyEvent
import com.scorpy.app.domain.nearby.NearbyPayload
import com.scorpy.app.domain.nearby.NearbyPeer
import com.scorpy.app.domain.nearby.NearbyRepository
import com.scorpy.app.domain.nearby.NearbyState
import com.scorpy.app.domain.repository.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CallSessionManagerTest {

    private val localDeviceId = "local-device-0001"
    private val bobId = "bob-device-000001"
    private val endpoint = "ep-1"
    private val bobColor = AvatarPalette.COLORS[2]
    private val bob = NearbyPeer(endpoint, "Bob", bobColor)
    private val callId = "a".repeat(32)
    private val otherCallId = "b".repeat(32)

    private class FakeNearbyRepository : NearbyRepository {
        private val _state = MutableStateFlow(NearbyState())
        override val state: StateFlow<NearbyState> = _state
        override val events = MutableSharedFlow<NearbyEvent>(extraBufferCapacity = 32)
        private val _payloads = MutableSharedFlow<NearbyPayload>(extraBufferCapacity = 64)
        override val payloads = _payloads

        val sent = mutableListOf<Pair<String, ByteArray>>()
        var sendSucceeds = true

        fun setConnected(vararg peers: NearbyPeer) {
            _state.value = _state.value.copy(connectedPeers = peers.toList())
        }

        fun deliver(endpointId: String, bytes: ByteArray) {
            _payloads.tryEmit(NearbyPayload(endpointId, bytes))
        }

        fun lastSignal(): CallWireMessage? = CallWireCodec.decode(sent.last().second)

        override fun sendPayload(endpointId: String, bytes: ByteArray, onResult: (Boolean) -> Unit) {
            sent += endpointId to bytes
            onResult(sendSucceeds)
        }

        override fun start(nickname: String, avatarColorArgb: Int) = Unit
        override fun stop() = Unit
        override fun connect(endpointId: String) = Unit
        override fun acceptConnection(endpointId: String) = Unit
        override fun rejectConnection(endpointId: String) = Unit
        override fun disconnect(endpointId: String) = Unit
    }

    private class FakeChatHistoryRepository : ChatHistoryRepository {
        private val stored = mutableMapOf<String, Conversation>()

        fun put(conversation: Conversation) {
            stored[conversation.peerId] = conversation
        }

        override val conversations: Flow<List<Conversation>> = emptyFlow()
        override fun conversation(conversationId: String): Flow<Conversation?> = emptyFlow()
        override fun messages(conversationId: String): Flow<List<ChatMessage>> = emptyFlow()
        override suspend fun getConversation(conversationId: String): Conversation? = stored[conversationId]
        override suspend fun upsertConversation(peerId: String, nickname: String, avatarColorArgb: Int) = Unit
        override suspend fun insertMessage(message: ChatMessage) = Unit
        override suspend fun findMessage(messageId: String): ChatMessage? = null
        override suspend fun updateMessageStatus(messageId: String, status: MessageStatus) = Unit
        override suspend fun markDelivered(messageId: String) = Unit
        override suspend fun failPendingMessages(conversationId: String) = Unit
        override suspend fun failAllSending() = Unit
        override suspend fun markRead(conversationId: String) = Unit
        override suspend fun mergeConversations(fromConversationId: String, intoConversationId: String) = Unit
        override suspend fun clearAll() = Unit
    }

    private class FakePeerDirectory : ChatPeerDirectory {
        val byPeer = mutableMapOf<String, String>()
        val byEndpoint = mutableMapOf<String, String>()

        fun link(peerId: String, endpointId: String) {
            byPeer[peerId] = endpointId
            byEndpoint[endpointId] = peerId
        }

        override fun endpointForPeerId(peerId: String): String? = byPeer[peerId]
        override fun peerIdForEndpoint(endpointId: String): String? = byEndpoint[endpointId]
    }

    private class FakeSettingsRepository : SettingsRepository {
        override val settings = MutableStateFlow(
            AppSettings(
                nickname = "Ann",
                avatarColorArgb = AvatarPalette.COLORS[1],
                onboardingCompleted = true,
                themeMode = ThemeMode.SYSTEM,
                language = AppLanguage.ENGLISH,
            ),
        )

        override suspend fun ensureDeviceId(): String = "local-device-0001"
        override suspend fun updateProfile(nickname: String, avatarColorArgb: Int) = Unit
        override suspend fun setOnboardingCompleted(completed: Boolean) = Unit
        override suspend fun setThemeMode(mode: ThemeMode) = Unit
        override suspend fun setLanguage(language: AppLanguage) = Unit
        override suspend fun setNotificationsEnabled(enabled: Boolean) = Unit
        override suspend fun setSoundEnabled(enabled: Boolean) = Unit
        override suspend fun setVibrationEnabled(enabled: Boolean) = Unit
    }

    private class FakeCallAudioEngine : CallAudioEngine {
        override var isRunning: Boolean = false
            private set
        var failStart = false
        var stopped = 0
        var lastMuted = false
        var lastSpeakerOn = false
        val played = mutableListOf<ByteArray>()
        private var sink: ((ByteArray) -> Unit)? = null

        override fun start(onFrame: (ByteArray) -> Unit) {
            if (failStart) throw IllegalStateException("no microphone")
            isRunning = true
            sink = onFrame
        }

        override fun stop() {
            isRunning = false
            stopped += 1
            sink = null
        }

        override fun setMuted(muted: Boolean) {
            lastMuted = muted
        }

        override fun setSpeakerOn(speakerOn: Boolean) {
            lastSpeakerOn = speakerOn
        }

        override fun play(frame: ByteArray) {
            played += frame.copyOf()
        }

        fun emitFrame(frame: ByteArray) {
            sink?.invoke(frame.copyOf())
        }
    }

    private class FakeCallNotifier : CallNotifier {
        val states = mutableListOf<CallState>()
        override fun onStateChanged(state: CallState) {
            states += state
        }
    }

    private class Harness(scope: CoroutineScope) {
        val nearby = FakeNearbyRepository()
        val history = FakeChatHistoryRepository()
        val directory = FakePeerDirectory()
        val settings = FakeSettingsRepository()
        val audio = FakeCallAudioEngine()
        val notifier = FakeCallNotifier()
        val manager = CallSessionManager(
            nearbyRepository = nearby,
            chatHistoryRepository = history,
            chatPeerDirectory = directory,
            settingsRepository = settings,
            audioEngine = audio,
            notifier = notifier,
            applicationScope = scope,
        )
    }

    private fun TestScope.harness(): Harness = Harness(backgroundScope)

    private suspend fun TestScope.startedHarness(): Harness {
        val harness = harness()
        harness.manager.start()
        runCurrent()
        return harness
    }

    private fun Harness.connectBob() {
        nearby.setConnected(bob)
        directory.link(bobId, endpoint)
        history.put(Conversation(bobId, "Bob", bobColor, null, null, 0))
    }

    private fun TestScope.collectEvents(harness: Harness): MutableList<CallEvent> {
        val events = mutableListOf<CallEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            harness.manager.events.collect { events += it }
        }
        return events
    }

    @Test
    fun `outgoing call sends invite and becomes active after accept`() = runTest {
        val harness = startedHarness()
        harness.connectBob()

        assertTrue(harness.manager.call(bobId, "Bob", bobColor))
        val outgoing = harness.manager.state.value as CallState.Outgoing
        assertEquals(bobId, outgoing.peer.peerId)
        assertEquals("Bob", outgoing.peer.nickname)
        assertEquals(bobColor, outgoing.peer.avatarColorArgb)
        assertEquals(endpoint, harness.nearby.sent.single().first)
        assertEquals(CallWireMessage.Invite(outgoing.callId), harness.nearby.lastSignal())
        assertTrue(harness.notifier.states.last() is CallState.Outgoing)

        harness.nearby.deliver(endpoint, CallWireCodec.encode(CallWireMessage.Accept(outgoing.callId)))
        runCurrent()

        val active = harness.manager.state.value as CallState.Active
        assertEquals(outgoing.callId, active.callId)
        assertEquals(bobId, active.peer.peerId)
        assertTrue(harness.audio.isRunning)
        assertTrue(harness.notifier.states.last() is CallState.Active)
    }

    @Test
    fun `incoming invite rings and accept sends audio both ways`() = runTest {
        val harness = startedHarness()
        harness.connectBob()

        harness.nearby.deliver(endpoint, CallWireCodec.encode(CallWireMessage.Invite(callId)))
        runCurrent()

        val incoming = harness.manager.state.value as CallState.Incoming
        assertEquals(callId, incoming.callId)
        assertEquals("Bob", incoming.peer.nickname)
        assertEquals(bobId, incoming.peer.peerId)
        assertFalse(harness.audio.isRunning)
        assertTrue(harness.notifier.states.last() is CallState.Incoming)

        harness.manager.accept()

        assertTrue(harness.manager.state.value is CallState.Active)
        assertEquals(CallWireMessage.Accept(callId), harness.nearby.lastSignal())
        assertTrue(harness.audio.isRunning)

        val pcm = ByteArray(CALL_FRAME_BYTES) { index -> (index % 100).toByte() }
        harness.audio.emitFrame(pcm)
        val frame = CallAudioCodec.decode(harness.nearby.sent.last().second)
        assertNotNull(frame)
        assertEquals(callId, frame!!.callId)
        assertTrue(pcm.contentEquals(frame.pcm))

        val remotePcm = ByteArray(CALL_FRAME_BYTES) { index -> ((index + 7) % 100).toByte() }
        harness.nearby.deliver(endpoint, CallAudioCodec.encode(callId, remotePcm))
        runCurrent()

        assertEquals(1, harness.audio.played.size)
        assertTrue(remotePcm.contentEquals(harness.audio.played.single()))
    }

    @Test
    fun `declining an incoming call sends reject and stops ringing`() = runTest {
        val harness = startedHarness()
        harness.connectBob()
        harness.nearby.deliver(endpoint, CallWireCodec.encode(CallWireMessage.Invite(callId)))
        runCurrent()

        harness.manager.decline()

        assertEquals(CallState.Idle, harness.manager.state.value)
        assertEquals(CallWireMessage.Reject(callId), harness.nearby.lastSignal())
        assertFalse(harness.audio.isRunning)
        assertTrue(harness.notifier.states.last() is CallState.Idle)
    }

    @Test
    fun `caller sees declined and busy endings`() = runTest {
        val harness = startedHarness()
        val events = collectEvents(harness)
        harness.connectBob()

        assertTrue(harness.manager.call(bobId, "Bob", bobColor))
        val first = harness.manager.state.value as CallState.Outgoing
        harness.nearby.deliver(endpoint, CallWireCodec.encode(CallWireMessage.Reject(first.callId)))
        runCurrent()

        assertEquals(CallState.Idle, harness.manager.state.value)
        assertEquals(CallEvent.Ended("Bob", CallEndReason.DECLINED), events.last())

        assertTrue(harness.manager.call(bobId, "Bob", bobColor))
        val second = harness.manager.state.value as CallState.Outgoing
        harness.nearby.deliver(endpoint, CallWireCodec.encode(CallWireMessage.Busy(second.callId)))
        runCurrent()

        assertEquals(CallState.Idle, harness.manager.state.value)
        assertEquals(CallEvent.Ended("Bob", CallEndReason.BUSY), events.last())
    }

    @Test
    fun `remote end stops the active call and audio`() = runTest {
        val harness = startedHarness()
        val events = collectEvents(harness)
        harness.connectBob()
        harness.nearby.deliver(endpoint, CallWireCodec.encode(CallWireMessage.Invite(callId)))
        runCurrent()
        harness.manager.accept()
        assertTrue(harness.manager.state.value is CallState.Active)

        harness.nearby.deliver(endpoint, CallWireCodec.encode(CallWireMessage.End(callId)))
        runCurrent()

        assertEquals(CallState.Idle, harness.manager.state.value)
        assertFalse(harness.audio.isRunning)
        assertEquals(CallEvent.Ended("Bob", CallEndReason.HUNG_UP), events.last())
    }

    @Test
    fun `disconnect during a call ends it with connection lost`() = runTest {
        val harness = startedHarness()
        val events = collectEvents(harness)
        harness.connectBob()
        harness.nearby.deliver(endpoint, CallWireCodec.encode(CallWireMessage.Invite(callId)))
        runCurrent()
        harness.manager.accept()

        harness.nearby.setConnected()
        runCurrent()

        assertEquals(CallState.Idle, harness.manager.state.value)
        assertFalse(harness.audio.isRunning)
        assertEquals(CallEvent.Ended("Bob", CallEndReason.CONNECTION_LOST), events.last())
    }

    @Test
    fun `unanswered outgoing call times out and is cancelled`() = runTest {
        val harness = startedHarness()
        val events = collectEvents(harness)
        harness.connectBob()
        assertTrue(harness.manager.call(bobId, "Bob", bobColor))
        val outgoing = harness.manager.state.value as CallState.Outgoing

        advanceTimeBy(CALL_RING_TIMEOUT_MS + 1)
        runCurrent()

        assertEquals(CallState.Idle, harness.manager.state.value)
        assertEquals(CallWireMessage.End(outgoing.callId), harness.nearby.lastSignal())
        assertEquals(CallEvent.Ended("Bob", CallEndReason.TIMEOUT), events.last())
    }

    @Test
    fun `second incoming call gets busy while active`() = runTest {
        val harness = startedHarness()
        harness.connectBob()
        harness.nearby.deliver(endpoint, CallWireCodec.encode(CallWireMessage.Invite(callId)))
        runCurrent()
        harness.manager.accept()

        harness.nearby.deliver(endpoint, CallWireCodec.encode(CallWireMessage.Invite(otherCallId)))
        runCurrent()

        val active = harness.manager.state.value as CallState.Active
        assertEquals(callId, active.callId)
        assertEquals(CallWireMessage.Busy(otherCallId), harness.nearby.lastSignal())
    }

    @Test
    fun `glare yields the outgoing call to the incoming invite`() = runTest {
        // "local-device-0001" is greater than "bob-device-000001", so this device yields.
        val harness = startedHarness()
        harness.connectBob()
        assertTrue(harness.manager.call(bobId, "Bob", bobColor))
        val outgoing = harness.manager.state.value as CallState.Outgoing

        harness.nearby.deliver(endpoint, CallWireCodec.encode(CallWireMessage.Invite(callId)))
        runCurrent()

        val incoming = harness.manager.state.value as CallState.Incoming
        assertEquals(callId, incoming.callId)
        assertTrue(
            harness.nearby.sent.any { (_, bytes) -> CallWireCodec.decode(bytes) == CallWireMessage.End(outgoing.callId) },
        )
    }

    @Test
    fun `missing microphone fails the answered call`() = runTest {
        val harness = startedHarness()
        val events = collectEvents(harness)
        harness.connectBob()
        harness.audio.failStart = true
        harness.nearby.deliver(endpoint, CallWireCodec.encode(CallWireMessage.Invite(callId)))
        runCurrent()

        harness.manager.accept()

        assertEquals(CallState.Idle, harness.manager.state.value)
        assertEquals(CallWireMessage.End(callId), harness.nearby.lastSignal())
        assertEquals(CallEvent.Ended("Bob", CallEndReason.FAILED), events.last())
    }

    @Test
    fun `mute and speaker toggles update state and audio engine`() = runTest {
        val harness = startedHarness()
        harness.connectBob()
        harness.nearby.deliver(endpoint, CallWireCodec.encode(CallWireMessage.Invite(callId)))
        runCurrent()
        harness.manager.accept()

        harness.manager.toggleMute()
        harness.manager.toggleSpeaker()

        val active = harness.manager.state.value as CallState.Active
        assertTrue(active.isMuted)
        assertTrue(active.isSpeakerOn)
        assertTrue(harness.audio.lastMuted)
        assertTrue(harness.audio.lastSpeakerOn)

        harness.manager.hangUp()
        assertEquals(CallState.Idle, harness.manager.state.value)
        assertFalse(harness.audio.isRunning)
        assertEquals(CallWireMessage.End(callId), harness.nearby.lastSignal())
    }

    @Test
    fun `audio for another call is ignored`() = runTest {
        val harness = startedHarness()
        harness.connectBob()
        harness.nearby.deliver(endpoint, CallWireCodec.encode(CallWireMessage.Invite(callId)))
        runCurrent()
        harness.manager.accept()

        val pcm = ByteArray(CALL_FRAME_BYTES) { 1 }
        harness.nearby.deliver("ep-other", CallAudioCodec.encode(callId, pcm))
        harness.nearby.deliver(endpoint, CallAudioCodec.encode(otherCallId, pcm))
        harness.nearby.deliver(endpoint, CallAudioCodec.encode(callId, pcm))
        runCurrent()

        assertEquals(1, harness.audio.played.size)
    }
}
