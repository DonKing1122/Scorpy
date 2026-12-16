package com.scorpy.app.domain.chat

/** Maps stable peer device ids to the current Nearby endpoint ids and back. */
interface ChatPeerDirectory {
    fun endpointForPeerId(peerId: String): String?
    fun peerIdForEndpoint(endpointId: String): String?
}
