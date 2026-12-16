package com.scorpy.app.data.chat

import com.scorpy.app.di.ApplicationScope
import com.scorpy.app.domain.chat.ChatHistoryRepository
import com.scorpy.app.domain.chat.ChatMessage
import com.scorpy.app.domain.chat.ChatPeerDirectory
import com.scorpy.app.domain.chat.ChatWireCodec
import com.scorpy.app.domain.chat.ChatWireMessage
import com.scorpy.app.domain.chat.MAX_MESSAGE_LENGTH
import com.scorpy.app.domain.chat.MessageDirection
import com.scorpy.app.domain.chat.MessageStatus
import com.scorpy.app.domain.model.AppSettings
import com.scorpy.app.domain.model.AvatarPalette
import com.scorpy.app.domain.nearby.NearbyPayload
import com.scorpy.app.domain.nearby.NearbyPeer
import com.scorpy.app.domain.nearby.NearbyRepository
import com.scorpy.app.domain.nearby.NearbyState
import com.scorpy.app.domain.repository.SettingsRepository
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Connects the Nearby transport with the Room-backed chat history.
 *
 * After a connection is established both devices send a [ChatWireMessage.Hello] with a stable
 * device id. Text messages are saved locally, acknowledged by the receiver, and the ack moves the
 * outgoing message to [MessageStatus.DELIVERED]. All mapping state is in memory; the chat history
 * itself lives in Room.
 */
@Singleton
class ChatSessionManager @Inject constructor(
    private val nearbyRepository: NearbyRepository,
    private val chatHistoryRepository: ChatHistoryRepository,
    private val settingsRepository: SettingsRepository,
    @ApplicationScope     private val applicationScope: CoroutineScope,
) : ChatPeerDirectory {
    private val _onlinePeerIds = MutableStateFlow<Set<String>>(emptySet())

    /** Stable device ids of peers that are connected right now. */
    val onlinePeerIds: StateFlow<Set<String>> = _onlinePeerIds.asStateFlow()

    private val lock = Any()
    private val endpointToPeerId = mutableMapOf<String, String>()
    private val peerIdToEndpoint = mutableMapOf<String, String>()
    private val greetedEndpoints = mutableSetOf<String>()
    private var connectedPeers: List<NearbyPeer> = emptyList()
    private var localDeviceId = ""
    private var localNickname = ""
    private var localColorArgb = AvatarPalette.DEFAULT_COLOR
    private var started = false

    fun start() {
        synchronized(lock) {
            if (started) return
            started = true
        }
        applicationScope.launch {
            runCatching { chatHistoryRepository.failAllSending() }
            localDeviceId = runCatching { settingsRepository.ensureDeviceId() }
                .getOrElse { newId() }
            val initial = runCatching { settingsRepository.settings.first() }.getOrNull()
            if (initial != null) applyLocalProfile(initial)
            launch {
                settingsRepository.settings.collect { settings ->
                    val profileChanged = applyLocalProfile(settings)
                    if (profileChanged) greetConnectedEndpointsAgain()
                }
            }
            launch {
                nearbyRepository.state.collect { state -> onNearbyState(state) }
            }
            launch {
                nearbyRepository.payloads.collect { payload -> onPayload(payload) }
            }
        }
    }

    override fun endpointForPeerId(peerId: String): String? =
        synchronized(lock) { peerIdToEndpoint[peerId] }

    override fun peerIdForEndpoint(endpointId: String): String? =
        synchronized(lock) { endpointToPeerId[endpointId] }

    /**
     * Saves a text message and sends it through Nearby.
     * Returns false when the text is invalid or the peer is not connected right now.
     */
    suspend fun sendText(conversationId: String, rawText: String): Boolean {
        val text = rawText.trim()
        if (text.isEmpty() || text.length > MAX_MESSAGE_LENGTH) return false
        val endpointId = synchronized(lock) { peerIdToEndpoint[conversationId] } ?: return false
        if (localDeviceId.isEmpty()) return false

        val message = ChatMessage(
            id = newId(),
            conversationId = conversationId,
            direction = MessageDirection.OUTGOING,
            text = text,
            timestamp = System.currentTimeMillis(),
            status = MessageStatus.SENDING,
        )
        chatHistoryRepository.insertMessage(message)
        val payload = ChatWireCodec.encode(
            ChatWireMessage.Text(id = message.id, sentAt = message.timestamp, text = text),
        )
        nearbyRepository.sendPayload(endpointId, payload) { success ->
            applicationScope.launch {
                chatHistoryRepository.updateMessageStatus(
                    messageId = message.id,
                    status = if (success) MessageStatus.SENT else MessageStatus.FAILED,
                )
            }
        }
        return true
    }

    private fun applyLocalProfile(settings: AppSettings): Boolean {
        val nickname = settings.nickname.trim()
        val color = AvatarPalette.normalize(settings.avatarColorArgb)
        synchronized(lock) {
            val changed = localNickname != nickname || localColorArgb != color
            localNickname = nickname
            localColorArgb = color
            return changed
        }
    }

    private suspend fun onNearbyState(state: NearbyState) {
        val connected = state.connectedPeers
        val connectedIds = connected.mapTo(HashSet()) { it.endpointId }
        val lostConversationIds = mutableSetOf<String>()
        val toGreet = mutableListOf<NearbyPeer>()

        synchronized(lock) {
            connectedPeers = connected
            val lostEndpoints = endpointToPeerId.keys.filter { it !in connectedIds } +
                greetedEndpoints.filter { it !in connectedIds }
            lostEndpoints.toSet().forEach { endpointId ->
                endpointToPeerId.remove(endpointId)?.let { peerId ->
                    if (peerIdToEndpoint[peerId] == endpointId) peerIdToEndpoint.remove(peerId)
                    lostConversationIds += peerId
                }
                lostConversationIds += endpointId
                greetedEndpoints.remove(endpointId)
            }
            connected.forEach { peer ->
                if (greetedEndpoints.add(peer.endpointId)) toGreet += peer
            }
        }

        lostConversationIds.distinct().forEach { conversationId ->
            chatHistoryRepository.failPendingMessages(conversationId)
        }
        publishOnlinePeers()
        toGreet.forEach { peer -> sendHello(peer.endpointId) }
    }

    private suspend fun onPayload(payload: NearbyPayload) {
        val wire = ChatWireCodec.decode(payload.bytes) ?: return
        when (wire) {
            is ChatWireMessage.Hello -> handleHello(payload.endpointId, wire)
            is ChatWireMessage.Text -> handleIncomingText(payload.endpointId, wire)
            is ChatWireMessage.Ack -> chatHistoryRepository.markDelivered(wire.id)
        }
    }

    private suspend fun handleHello(endpointId: String, hello: ChatWireMessage.Hello) {
        if (hello.deviceId == localDeviceId) return
        val previousPeerId = synchronized(lock) {
            val previous = endpointToPeerId[endpointId]
            if (previous != null && previous != hello.deviceId && peerIdToEndpoint[previous] == endpointId) {
                peerIdToEndpoint.remove(previous)
            }
            endpointToPeerId[endpointId] = hello.deviceId
            peerIdToEndpoint[hello.deviceId] = endpointId
            previous
        }
        chatHistoryRepository.upsertConversation(
            peerId = hello.deviceId,
            nickname = hello.nickname,
            avatarColorArgb = hello.avatarColorArgb,
        )
        val temporaryPeerId = previousPeerId
            ?.takeIf { it != hello.deviceId && it == endpointId }
            ?: endpointId.takeIf {
                it != hello.deviceId && chatHistoryRepository.getConversation(it) != null
            }
        if (temporaryPeerId != null) {
            // Messages that arrived before the hello used the endpoint id as a temporary key.
            chatHistoryRepository.mergeConversations(fromConversationId = temporaryPeerId, intoConversationId = hello.deviceId)
        }
        publishOnlinePeers()
    }

    private suspend fun handleIncomingText(endpointId: String, text: ChatWireMessage.Text) {
        if (chatHistoryRepository.findMessage(text.id) != null) {
            sendAck(endpointId, text.id)
            return
        }
        val conversationId = resolveConversationId(endpointId)
        chatHistoryRepository.insertMessage(
            ChatMessage(
                id = text.id,
                conversationId = conversationId,
                direction = MessageDirection.INCOMING,
                text = text.text,
                timestamp = text.sentAt,
                status = MessageStatus.RECEIVED,
            ),
        )
        sendAck(endpointId, text.id)
    }

    private suspend fun resolveConversationId(endpointId: String): String {
        val knownPeerId = synchronized(lock) { endpointToPeerId[endpointId] }
        if (knownPeerId != null) return knownPeerId
        val peer = synchronized(lock) { connectedPeers.firstOrNull { it.endpointId == endpointId } }
        chatHistoryRepository.upsertConversation(
            peerId = endpointId,
            nickname = peer?.nickname.orEmpty(),
            avatarColorArgb = peer?.avatarColorArgb ?: AvatarPalette.DEFAULT_COLOR,
        )
        return endpointId
    }

    private fun greetConnectedEndpointsAgain() {
        val endpoints = synchronized(lock) {
            connectedPeers.filter { it.endpointId in greetedEndpoints }.map { it.endpointId }
        }
        endpoints.forEach { endpointId -> sendHello(endpointId) }
    }

    private fun sendHello(endpointId: String) {
        val deviceId: String
        val nickname: String
        val color: Int
        synchronized(lock) {
            deviceId = localDeviceId
            nickname = localNickname
            color = localColorArgb
        }
        if (deviceId.isEmpty()) return
        val payload = ChatWireCodec.encode(
            ChatWireMessage.Hello(deviceId = deviceId, nickname = nickname, avatarColorArgb = color),
        )
        nearbyRepository.sendPayload(endpointId, payload) { success ->
            if (!success) {
                synchronized(lock) { greetedEndpoints.remove(endpointId) }
            }
        }
    }

    private fun sendAck(endpointId: String, messageId: String) {
        val payload = ChatWireCodec.encode(ChatWireMessage.Ack(messageId))
        nearbyRepository.sendPayload(endpointId, payload) { /* The ack is best effort. */ }
    }

    private fun publishOnlinePeers() {
        _onlinePeerIds.value = synchronized(lock) { endpointToPeerId.values.toSet() }
    }

    private fun newId(): String = UUID.randomUUID().toString().replace("-", "")
}
