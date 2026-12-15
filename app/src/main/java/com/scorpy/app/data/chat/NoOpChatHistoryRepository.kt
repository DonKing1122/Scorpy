package com.scorpy.app.data.chat

import com.scorpy.app.domain.chat.ChatHistoryRepository
import javax.inject.Inject

/**
 * Stage 1 placeholder: there is no Room database yet, so there is nothing to delete.
 * Stage 3 replaces this binding with the Room-backed chat repository.
 */
class NoOpChatHistoryRepository @Inject constructor() : ChatHistoryRepository {
    override suspend fun clearAll() = Unit
}
