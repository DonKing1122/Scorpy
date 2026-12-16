package com.scorpy.app.ui.chats

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.scorpy.app.data.call.CallSessionManager
import com.scorpy.app.data.chat.ChatSessionManager
import com.scorpy.app.domain.chat.ChatHistoryRepository
import com.scorpy.app.domain.chat.ChatMessage
import com.scorpy.app.domain.chat.Conversation
import com.scorpy.app.domain.chat.MAX_MESSAGE_LENGTH
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ChatUiState(
    val conversation: Conversation? = null,
    val messages: List<ChatMessage> = emptyList(),
    val draft: String = "",
    val isOnline: Boolean = false,
) {
    val canSend: Boolean
        get() = isOnline && draft.isNotBlank()
}

@HiltViewModel
class ChatViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val chatHistoryRepository: ChatHistoryRepository,
    private val chatSessionManager: ChatSessionManager,
    private val callSessionManager: CallSessionManager,
) : ViewModel() {

    private val conversationId: String = checkNotNull(savedStateHandle[ARG_CONVERSATION_ID]) {
        "conversationId navigation argument is missing"
    }

    private val draft = MutableStateFlow("")
    private val resumed = MutableStateFlow(false)

    val uiState: StateFlow<ChatUiState> = combine(
        chatHistoryRepository.conversation(conversationId).catch { emit(null) },
        chatHistoryRepository.messages(conversationId).catch { emit(emptyList()) },
        chatSessionManager.onlinePeerIds,
        draft,
    ) { conversation, messages, onlinePeerIds, draftText ->
        ChatUiState(
            conversation = conversation,
            messages = messages,
            draft = draftText,
            isOnline = conversationId in onlinePeerIds,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000),
        initialValue = ChatUiState(),
    )

    init {
        viewModelScope.launch {
            chatHistoryRepository.messages(conversationId).collect { messages ->
                if (messages.isNotEmpty() && resumed.value) {
                    chatHistoryRepository.markRead(conversationId)
                }
            }
        }
    }

    fun onScreenResumed() {
        resumed.value = true
        viewModelScope.launch {
            chatHistoryRepository.markRead(conversationId)
        }
    }

    fun onScreenPaused() {
        resumed.value = false
    }

    fun onDraftChange(value: String) {
        val cleaned = value.filterNot { it.isISOControl() && it != '\n' && it != '\t' }
        draft.value = if (cleaned.length > MAX_MESSAGE_LENGTH) cleaned.take(MAX_MESSAGE_LENGTH) else cleaned
    }

    /** Starts an outgoing voice call to the open conversation. Returns false when it cannot start. */
    fun startCall(): Boolean {
        val conversation = uiState.value.conversation ?: return false
        if (conversationId !in chatSessionManager.onlinePeerIds.value) return false
        return callSessionManager.call(
            peerId = conversation.peerId,
            nickname = conversation.nickname,
            avatarColorArgb = conversation.avatarColorArgb,
        )
    }

    fun send() {
        val text = draft.value.trim()
        if (text.isEmpty()) return
        if (conversationId !in chatSessionManager.onlinePeerIds.value) return
        draft.value = ""
        viewModelScope.launch {
            val sent = chatSessionManager.sendText(conversationId, text)
            if (!sent && draft.value.isEmpty()) {
                draft.value = text
            }
        }
    }

    companion object {
        const val ARG_CONVERSATION_ID = "conversationId"
    }
}
