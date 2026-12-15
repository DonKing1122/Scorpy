package com.scorpy.app.domain.chat

/**
 * Chat storage boundary. Stage 3 replaces [com.scorpy.app.data.chat.NoOpChatHistoryRepository]
 * with the Room implementation without touching the settings UI.
 */
interface ChatHistoryRepository {
    suspend fun clearAll()
}
