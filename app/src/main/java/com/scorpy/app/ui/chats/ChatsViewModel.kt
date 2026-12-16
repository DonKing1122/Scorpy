package com.scorpy.app.ui.chats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.scorpy.app.data.chat.ChatSessionManager
import com.scorpy.app.domain.chat.ChatHistoryRepository
import com.scorpy.app.domain.chat.Conversation
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class ChatsUiState(
    val conversations: List<Conversation> = emptyList(),
    val onlinePeerIds: Set<String> = emptySet(),
)

@HiltViewModel
class ChatsViewModel @Inject constructor(
    chatHistoryRepository: ChatHistoryRepository,
    chatSessionManager: ChatSessionManager,
) : ViewModel() {

    val uiState: StateFlow<ChatsUiState> = combine(
        chatHistoryRepository.conversations.catch { emit(emptyList()) },
        chatSessionManager.onlinePeerIds,
    ) { conversations, onlinePeerIds ->
        ChatsUiState(conversations = conversations, onlinePeerIds = onlinePeerIds)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000),
        initialValue = ChatsUiState(),
    )
}
