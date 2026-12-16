package com.scorpy.app.data.chat

import com.scorpy.app.domain.chat.ChatHistoryRepository
import com.scorpy.app.domain.chat.ChatMessage
import com.scorpy.app.domain.chat.ChatWireCodec
import com.scorpy.app.domain.chat.ChatWireMessage
import com.scorpy.app.domain.chat.Conversation
import com.scorpy.app.domain.chat.MessageDirection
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChatSessionManagerTest {

    private val localDeviceId = "local-device-0001"
    private val bobDeviceId = "bob-device-000001"
    private val bobColor = AvatarPalette.COLORS[2]
    private val localColor = AvatarPalette.COLORS[1]
    private val bob = NearbyPeer("ep-1", "Bob", bobColor)

    private class FakeNearbyRepository : NearbyRepository {
        private val _state = MutableStateFlow(NearbyState())
        override val state: StateFlow<NearbyState> = _state
        override val events = MutableSharedFlow<NearbyEvent>(extraBufferCapacity = 32)
        private val _payloads = MutableSharedFlow<NearbyPayload>(extraBufferCapacity = 32)
        override val payloads = _payloads

        var autoComplete = true
        var sendSucceeds = true
        val sent = mutableListOf<Pair<String, String>>()
        val pendingCallbacks = mutableListOf<(Boolean) -> Unit>()

        fun setConnected(vararg peers: NearbyPeer) {
            _state.value = _state.value.copy(connectedPeers = peers.toList())
        }

        fun deliver(endpointId: String, bytes: ByteArray) {
            _payloads.tryEmit(NearbyPayload(endpointId, bytes))
        }

        fun completePending(success: Boolean) {
            val callbacks = pendingCallbacks.toList()
            pendingCallbacks.clear()
            callbacks.forEach { it(success) }
        }

        override fun sendPayload(endpointId: String, bytes: ByteArray, onResult: (Boolean) -> Unit) {
            sent += endpointId to bytes.decodeToString()
            if (autoComplete) onResult(sendSucceeds) else pendingCallbacks += onResult
        }

        override fun start(nickname: String, avatarColorArgb: Int) = Unit
        override fun stop() = Unit
        override fun connect(endpointId: String) = Unit
        override fun acceptConnection(endpointId: String) = Unit
        override fun rejectConnection(endpointId: String) = Unit
        override fun disconnect(endpointId: String) = Unit
    }

    private class FakeChatHistoryRepository : ChatHistoryRepository {
        private val _conversations = MutableStateFlow<Map<String, Conversation>>(emptyMap())
        private val _messages = MutableStateFlow<Map<String, List<ChatMessage>>>(emptyMap())

        override val conversations: Flow<List<Conversation>> = _conversations.map { map ->
            map.values.sortedByDescending { it.lastMessageAt ?: 0L }
        }

        override fun conversation(conversationId: String): Flow<Conversation?> =
            _conversations.map { it[conversationId] }

        override fun messages(conversationId: String): Flow<List<ChatMessage>> =
            _messages.map { it[conversationId].orEmpty() }

        override suspend fun getConversation(conversationId: String): Conversation? =
            _conversations.value[conversationId]

        override suspend fun upsertConversation(peerId: String, nickname: String, avatarColorArgb: Int) {
            val existing = _conversations.value[peerId]
            val updated = existing?.copy(nickname = nickname, avatarColorArgb = avatarColorArgb)
                ?: Conversation(peerId, nickname, avatarColorArgb, null, null, 0)
            _conversations.value = _conversations.value + (peerId to updated)
        }

        override suspend fun insertMessage(message: ChatMessage) {
            val list = _messages.value[message.conversationId].orEmpty()
            if (list.any { it.id == message.id }) return
            _messages.value = _messages.value + (message.conversationId to list + message)
            val base = _conversations.value[message.conversationId]
                ?: Conversation(message.conversationId, "", AvatarPalette.DEFAULT_COLOR, null, null, 0)
            val newer = base.lastMessageAt == null || message.timestamp >= base.lastMessageAt
            val incoming = message.direction == MessageDirection.INCOMING
            _conversations.value = _conversations.value + (
                message.conversationId to base.copy(
                    lastMessage = if (newer) message.text else base.lastMessage,
                    lastMessageAt = if (newer) message.timestamp else base.lastMessageAt,
                    unreadCount = if (incoming) base.unreadCount + 1 else base.unreadCount,
                )
                )
        }

        override suspend fun findMessage(messageId: String): ChatMessage? =
            _messages.value.values.flatten().firstOrNull { it.id == messageId }

        override suspend fun updateMessageStatus(messageId: String, status: MessageStatus) {
            _messages.value = _messages.value.mapValues { (_, list) ->
                list.map { message ->
                    val editable = message.direction == MessageDirection.OUTGOING &&
                        message.status == MessageStatus.SENDING
                    if (message.id == messageId && editable) message.copy(status = status) else message
                }
            }
        }

        override suspend fun markDelivered(messageId: String) {
            _messages.value = _messages.value.mapValues { (_, list) ->
                list.map { message ->
                    val editable = message.direction == MessageDirection.OUTGOING &&
                        (message.status == MessageStatus.SENDING || message.status == MessageStatus.SENT)
                    if (message.id == messageId && editable) {
                        message.copy(status = MessageStatus.DELIVERED)
                    } else {
                        message
                    }
                }
            }
        }

        override suspend fun failPendingMessages(conversationId: String) {
            _messages.value = _messages.value.mapValues { (id, list) ->
                if (id != conversationId) {
                    list
                } else {
                    list.map { if (it.status == MessageStatus.SENDING) it.copy(status = MessageStatus.FAILED) else it }
                }
            }
        }

        override suspend fun failAllSending() {
            _messages.value = _messages.value.mapValues { (_, list) ->
                list.map { if (it.status == MessageStatus.SENDING) it.copy(status = MessageStatus.FAILED) else it }
            }
        }

        override suspend fun markRead(conversationId: String) {
            val existing = _conversations.value[conversationId] ?: return
            _conversations.value = _conversations.value + (conversationId to existing.copy(unreadCount = 0))
        }

        override suspend fun mergeConversations(fromConversationId: String, intoConversationId: String) {
            val from = _conversations.value[fromConversationId] ?: return
            val into = _conversations.value[intoConversationId]
                ?: from.copy(peerId = intoConversationId)
            _conversations.value = (
                _conversations.value + (
                    intoConversationId to into.copy(
                        lastMessage = into.lastMessage ?: from.lastMessage,
                        lastMessageAt = into.lastMessageAt ?: from.lastMessageAt,
                        unreadCount = into.unreadCount + from.unreadCount,
                    )
                    )
                ) - fromConversationId
            val moved = _messages.value[fromConversationId].orEmpty().map {
                it.copy(conversationId = intoConversationId)
            }
            _messages.value = (
                _messages.value + (intoConversationId to _messages.value[intoConversationId].orEmpty() + moved)
                ) - fromConversationId
        }

        override suspend fun clearAll() {
            _conversations.value = emptyMap()
            _messages.value = emptyMap()
        }
    }

    private class FakeSettingsRepository(
        private val deviceId: String,
    ) : SettingsRepository {
        val flow = MutableStateFlow(
            AppSettings(
                nickname = "Ann",
                avatarColorArgb = AvatarPalette.COLORS[1],
                onboardingCompleted = true,
                themeMode = ThemeMode.SYSTEM,
                language = AppLanguage.ENGLISH,
            ),
        )
        override val settings: Flow<AppSettings> = flow

        override suspend fun ensureDeviceId(): String = deviceId
        override suspend fun updateProfile(nickname: String, avatarColorArgb: Int) = Unit
        override suspend fun setOnboardingCompleted(completed: Boolean) = Unit
        override suspend fun setThemeMode(mode: ThemeMode) = Unit
        override suspend fun setLanguage(language: AppLanguage) = Unit
        override suspend fun setNotificationsEnabled(enabled: Boolean) = Unit
        override suspend fun setSoundEnabled(enabled: Boolean) = Unit
        override suspend fun setVibrationEnabled(enabled: Boolean) = Unit
    }

    private class Harness(scope: CoroutineScope, deviceId: String) {
        val nearby = FakeNearbyRepository()
        val history = FakeChatHistoryRepository()
        val settings = FakeSettingsRepository(deviceId)
        val manager = ChatSessionManager(nearby, history, settings, scope)
    }

    private fun TestScope.harness(): Harness = Harness(backgroundScope, localDeviceId)

    private fun TestScope.connectAndGreet(harness: Harness) {
        harness.nearby.setConnected(bob)
        runCurrent()
        harness.nearby.deliver("ep-1", ChatWireCodec.encode(ChatWireMessage.Hello(bobDeviceId, "Bob", bobColor)))
        runCurrent()
    }

    private fun FakeNearbyRepository.lastDecoded(): ChatWireMessage? =
        ChatWireCodec.decode(sent.last().second.encodeToByteArray())

    @Test
    fun `connect sends hello and a received hello creates the conversation`() = runTest {
        val harness = harness()

        harness.manager.start()
        runCurrent()
        harness.nearby.setConnected(bob)
        runCurrent()

        val hello = harness.nearby.lastDecoded()
        assertTrue(hello is ChatWireMessage.Hello)
        hello as ChatWireMessage.Hello
        assertEquals(localDeviceId, hello.deviceId)
        assertEquals("Ann", hello.nickname)
        assertEquals(localColor, hello.avatarColorArgb)
        assertEquals("ep-1", harness.nearby.sent.single().first)
        assertTrue(harness.manager.onlinePeerIds.value.isEmpty())

        harness.nearby.deliver("ep-1", ChatWireCodec.encode(ChatWireMessage.Hello(bobDeviceId, "Bob", bobColor)))
        runCurrent()

        assertEquals(setOf(bobDeviceId), harness.manager.onlinePeerIds.value)
        val conversation = harness.history.getConversation(bobDeviceId)
        assertEquals("Bob", conversation?.nickname)
        assertEquals(bobColor, conversation?.avatarColorArgb)
    }

    @Test
    fun `outgoing text is stored then moves through sent, delivered and ack`() = runTest {
        val harness = harness()
        harness.manager.start()
        runCurrent()
        connectAndGreet(harness)

        val accepted = harness.manager.sendText(bobDeviceId, "  Hi Bob  ")
        runCurrent()

        assertTrue(accepted)
        val wire = harness.nearby.lastDecoded()
        assertTrue(wire is ChatWireMessage.Text)
        wire as ChatWireMessage.Text
        assertEquals("Hi Bob", wire.text)
        val stored = harness.history.findMessage(wire.id)
        assertEquals(MessageDirection.OUTGOING, stored?.direction)
        assertEquals(MessageStatus.SENT, stored?.status)
        assertEquals("Hi Bob", harness.history.getConversation(bobDeviceId)?.lastMessage)

        harness.nearby.deliver("ep-1", ChatWireCodec.encode(ChatWireMessage.Ack(wire.id)))
        runCurrent()

        assertEquals(MessageStatus.DELIVERED, harness.history.findMessage(wire.id)?.status)
    }

    @Test
    fun `incoming text is saved, counts as unread and is acknowledged`() = runTest {
        val harness = harness()
        harness.manager.start()
        runCurrent()
        connectAndGreet(harness)
        val incoming = ChatWireMessage.Text("msg-00000001", 1_700_000_000_000L, "Hello Ann")

        harness.nearby.deliver("ep-1", ChatWireCodec.encode(incoming))
        runCurrent()

        val stored = harness.history.findMessage(incoming.id)
        assertEquals(MessageDirection.INCOMING, stored?.direction)
        assertEquals(MessageStatus.RECEIVED, stored?.status)
        assertEquals("Hello Ann", stored?.text)
        assertEquals(1, harness.history.getConversation(bobDeviceId)?.unreadCount)
        assertEquals(ChatWireMessage.Ack(incoming.id), harness.nearby.lastDecoded())

        // A duplicate delivery must not add a second row or a second unread count.
        harness.nearby.deliver("ep-1", ChatWireCodec.encode(incoming))
        runCurrent()

        assertEquals(1, harness.history.getConversation(bobDeviceId)?.unreadCount)
    }

    @Test
    fun `disconnect fails pending messages and clears online peers`() = runTest {
        val harness = harness()
        harness.nearby.autoComplete = false
        harness.manager.start()
        runCurrent()
        connectAndGreet(harness)

        assertTrue(harness.manager.sendText(bobDeviceId, "Pending"))
        runCurrent()
        val pendingId = harness.history.messages(bobDeviceId).first().single().id
        assertEquals(MessageStatus.SENDING, harness.history.findMessage(pendingId)?.status)

        harness.nearby.setConnected()
        runCurrent()

        assertEquals(MessageStatus.FAILED, harness.history.findMessage(pendingId)?.status)
        assertTrue(harness.manager.onlinePeerIds.value.isEmpty())

        // A late send callback must not overwrite the failed state with SENT.
        harness.nearby.completePending(true)
        runCurrent()
        assertEquals(MessageStatus.FAILED, harness.history.findMessage(pendingId)?.status)
    }

    @Test
    fun `text before hello uses the endpoint id and merges into the real conversation`() = runTest {
        val harness = harness()
        harness.manager.start()
        runCurrent()
        harness.nearby.setConnected(bob)
        runCurrent()
        val early = ChatWireMessage.Text("msg-00000002", 1_700_000_000_000L, "Early bird")

        harness.nearby.deliver("ep-1", ChatWireCodec.encode(early))
        runCurrent()

        assertEquals(MessageDirection.INCOMING, harness.history.findMessage(early.id)?.direction)
        assertNull(harness.history.getConversation(bobDeviceId))

        harness.nearby.deliver("ep-1", ChatWireCodec.encode(ChatWireMessage.Hello(bobDeviceId, "Bob", bobColor)))
        runCurrent()

        assertNull(harness.history.getConversation("ep-1"))
        val conversation = harness.history.getConversation(bobDeviceId)
        assertEquals("Bob", conversation?.nickname)
        assertEquals("Early bird", conversation?.lastMessage)
        assertEquals(bobDeviceId, harness.history.findMessage(early.id)?.conversationId)
    }

    @Test
    fun `invalid payloads and sends to offline peers are ignored`() = runTest {
        val harness = harness()
        harness.manager.start()
        runCurrent()
        connectAndGreet(harness)

        harness.nearby.deliver("ep-1", "not a chat message".encodeToByteArray())
        harness.nearby.deliver("ep-1", "scorpy:v1|ack|bad".encodeToByteArray())
        runCurrent()

        assertFalse(harness.manager.sendText("offline-device-01", "Hi"))
        assertTrue(harness.history.messages("offline-device-01").first().isEmpty())
        assertTrue(harness.history.conversations.first().none { it.peerId == "offline-device-01" })
    }
}
