package com.scorpy.app.ui.chats

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.scorpy.app.R
import com.scorpy.app.domain.chat.Conversation
import com.scorpy.app.ui.components.EmptyChatsIllustration
import com.scorpy.app.ui.components.ScorpyAvatar
import com.scorpy.app.ui.components.ScorpyBackground

/** Stage 3 Chats tab: local Room-backed list of conversations. */
@Composable
fun ChatsScreen(
    onOpenChat: (String) -> Unit,
    viewModel: ChatsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    ScorpyBackground {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "header") {
                ChatsHeader()
            }
            if (state.conversations.isEmpty()) {
                item(key = "empty") {
                    ChatsEmptyState()
                }
            } else {
                items(
                    items = state.conversations,
                    key = { conversation -> conversation.peerId },
                ) { conversation ->
                    ConversationRow(
                        conversation = conversation,
                        online = conversation.peerId in state.onlinePeerIds,
                        onClick = { onOpenChat(conversation.peerId) },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatsHeader() {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 6.dp),
    ) {
        Text(
            text = stringResource(R.string.tab_chats),
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = scheme.onBackground,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = stringResource(R.string.chats_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ChatsEmptyState() {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 18.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        EmptyChatsIllustration(
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp),
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.chats_empty_title),
            modifier = Modifier.padding(horizontal = 4.dp),
            style = MaterialTheme.typography.headlineSmall,
            color = scheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.chats_empty_body),
            modifier = Modifier.padding(horizontal = 8.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ConversationRow(
    conversation: Conversation,
    online: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val displayName = conversation.nickname.ifBlank { stringResource(R.string.chat_title_fallback) }
    val openDescription = stringResource(R.string.chats_cd_open, displayName)
    val preview = conversation.lastMessage?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.chats_no_messages)

    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = openDescription },
        shape = RoundedCornerShape(22.dp),
        color = scheme.surfaceContainerLow.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.34f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box {
                ScorpyAvatar(
                    nickname = displayName,
                    colorArgb = conversation.avatarColorArgb,
                    modifier = Modifier.size(50.dp),
                    fontSize = 20.sp,
                    contentDescription = stringResource(R.string.cd_avatar, displayName),
                )
                if (online) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(15.dp)
                            .clip(CircleShape)
                            .background(scheme.surfaceContainerLow)
                            .padding(2.5.dp)
                            .clip(CircleShape)
                            .background(scheme.tertiary),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = preview,
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                conversation.lastMessageAt?.let { timestamp ->
                    Text(
                        text = formatConversationTime(timestamp),
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                if (conversation.unreadCount > 0) {
                    val unreadDescription = stringResource(R.string.chats_unread_description, conversation.unreadCount)
                    Surface(
                        modifier = Modifier.semantics { contentDescription = unreadDescription },
                        shape = CircleShape,
                        color = scheme.primary,
                        contentColor = scheme.onPrimary,
                    ) {
                        Text(
                            text = if (conversation.unreadCount > 99) "99+" else conversation.unreadCount.toString(),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}
