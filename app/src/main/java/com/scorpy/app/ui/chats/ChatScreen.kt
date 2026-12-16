package com.scorpy.app.ui.chats

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.scorpy.app.R
import com.scorpy.app.domain.chat.ChatMessage
import com.scorpy.app.domain.chat.Conversation
import com.scorpy.app.domain.chat.MessageDirection
import com.scorpy.app.domain.chat.MessageStatus
import com.scorpy.app.domain.model.AvatarPalette
import com.scorpy.app.domain.permissions.PermissionPolicy
import com.scorpy.app.ui.components.ScorpyAvatar
import com.scorpy.app.ui.components.ScorpyBackButton
import com.scorpy.app.ui.components.ScorpyBackground
import com.scorpy.app.ui.util.hasAllPermissions

/** Stage 3 conversation screen: message history, delivery state and the composer. */
@Composable
fun ChatScreen(
    onBack: () -> Unit,
    viewModel: ChatViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val context = LocalContext.current
    val callFailedText = stringResource(R.string.call_event_failed)
    val callMicRequiredText = stringResource(R.string.call_mic_required)
    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            if (!viewModel.startCall()) {
                Toast.makeText(context, callFailedText, Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(context, callMicRequiredText, Toast.LENGTH_SHORT).show()
        }
    }

    LifecycleResumeEffect(viewModel) {
        viewModel.onScreenResumed()
        onPauseOrDispose { viewModel.onScreenPaused() }
    }

    LaunchedEffect(state.messages.size, state.messages.lastOrNull()?.id) {
        if (state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.lastIndex)
        }
    }

    ScorpyBackground {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            ChatTopBar(
                conversation = state.conversation,
                isOnline = state.isOnline,
                canCall = state.isOnline && state.conversation != null,
                onCall = {
                    if (context.hasAllPermissions(PermissionPolicy.microphonePermissions())) {
                        if (!viewModel.startCall()) {
                            Toast.makeText(context, callFailedText, Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                onBack = onBack,
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                if (state.messages.isEmpty()) {
                    ChatEmptyState(modifier = Modifier.align(Alignment.Center))
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(
                            items = state.messages,
                            key = { message -> message.id },
                        ) { message ->
                            MessageBubble(
                                message = message,
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }
                }
            }
            ChatInputBar(
                draft = state.draft,
                isOnline = state.isOnline,
                canSend = state.canSend,
                onDraftChange = viewModel::onDraftChange,
                onSend = viewModel::send,
            )
        }
    }
}

@Composable
private fun ChatTopBar(
    conversation: Conversation?,
    isOnline: Boolean,
    canCall: Boolean,
    onCall: () -> Unit,
    onBack: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val displayName = conversation?.nickname?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.chat_title_fallback)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ScorpyBackButton(onClick = onBack)
        Spacer(Modifier.width(12.dp))
        ScorpyAvatar(
            nickname = displayName,
            colorArgb = conversation?.avatarColorArgb ?: AvatarPalette.DEFAULT_COLOR,
            modifier = Modifier.size(42.dp),
            fontSize = 17.sp,
            contentDescription = stringResource(R.string.cd_avatar, displayName),
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = displayName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = scheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (isOnline) scheme.tertiary else scheme.outline),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(
                        if (isOnline) R.string.chat_status_online else R.string.chat_status_offline,
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        FilledIconButton(
            onClick = onCall,
            enabled = canCall,
            modifier = Modifier.size(44.dp),
            shape = CircleShape,
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = scheme.tertiaryContainer,
                contentColor = scheme.onTertiaryContainer,
                disabledContainerColor = scheme.surfaceContainerHigh,
                disabledContentColor = scheme.onSurfaceVariant.copy(alpha = 0.5f),
            ),
        ) {
            Icon(
                imageVector = Icons.Rounded.Call,
                contentDescription = stringResource(R.string.call_cd_start, displayName),
                modifier = Modifier.size(21.dp),
            )
        }
    }
}

@Composable
private fun ChatEmptyState(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier.padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.chat_empty_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = scheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.chat_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun MessageBubble(
    message: ChatMessage,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val outgoing = message.direction == MessageDirection.OUTGOING
    val container = if (outgoing) scheme.primaryContainer else scheme.surfaceContainerHigh
    val content = if (outgoing) scheme.onPrimaryContainer else scheme.onSurface
    val shape = RoundedCornerShape(
        topStart = 20.dp,
        topEnd = 20.dp,
        bottomStart = if (outgoing) 20.dp else 6.dp,
        bottomEnd = if (outgoing) 6.dp else 20.dp,
    )

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = if (outgoing) Arrangement.End else Arrangement.Start,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 300.dp),
            horizontalAlignment = if (outgoing) Alignment.End else Alignment.Start,
        ) {
            Surface(
                shape = shape,
                color = container,
                contentColor = content,
            ) {
                Text(
                    text = message.text,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = formatMessageTime(message.timestamp),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant.copy(alpha = 0.85f),
                )
                if (outgoing) {
                    Spacer(Modifier.width(4.dp))
                    OutgoingStatusIcon(status = message.status)
                }
            }
        }
    }
}

@Composable
private fun OutgoingStatusIcon(status: MessageStatus) {
    val scheme = MaterialTheme.colorScheme
    val icon: ImageVector
    val descriptionRes: Int
    val tint: Color
    when (status) {
        MessageStatus.SENDING -> {
            icon = Icons.Rounded.Schedule
            descriptionRes = R.string.chat_cd_sending
            tint = scheme.onSurfaceVariant
        }
        MessageStatus.SENT -> {
            icon = Icons.Rounded.Check
            descriptionRes = R.string.chat_cd_sent
            tint = scheme.onSurfaceVariant
        }
        MessageStatus.DELIVERED -> {
            icon = Icons.Rounded.DoneAll
            descriptionRes = R.string.chat_cd_delivered
            tint = scheme.tertiary
        }
        MessageStatus.FAILED -> {
            icon = Icons.Rounded.ErrorOutline
            descriptionRes = R.string.chat_cd_failed
            tint = scheme.error
        }
        MessageStatus.RECEIVED -> return
    }
    Icon(
        imageVector = icon,
        contentDescription = stringResource(descriptionRes),
        tint = tint,
        modifier = Modifier.size(14.dp),
    )
}

@Composable
private fun ChatInputBar(
    draft: String,
    isOnline: Boolean,
    canSend: Boolean,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        color = scheme.surfaceContainerLow.copy(alpha = 0.97f),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            if (!isOnline) {
                Text(
                    text = stringResource(R.string.chat_offline_hint),
                    modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 8.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                )
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(24.dp),
                    color = scheme.surfaceContainerHigh.copy(alpha = 0.92f),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        scheme.outlineVariant.copy(alpha = 0.4f),
                    ),
                ) {
                    BasicTextField(
                        value = draft,
                        onValueChange = onDraftChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
                        cursorBrush = SolidColor(scheme.primary),
                        maxLines = 6,
                        decorationBox = { innerTextField ->
                            Box {
                                if (draft.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.chat_input_hint),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = scheme.onSurfaceVariant.copy(alpha = 0.72f),
                                    )
                                }
                                innerTextField()
                            }
                        },
                    )
                }
                Spacer(Modifier.width(8.dp))
                FilledIconButton(
                    onClick = onSend,
                    enabled = canSend,
                    modifier = Modifier.size(48.dp),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = scheme.primary,
                        contentColor = scheme.onPrimary,
                        disabledContainerColor = scheme.surfaceContainerHighest,
                        disabledContentColor = scheme.onSurfaceVariant.copy(alpha = 0.55f),
                    ),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = stringResource(R.string.chat_cd_send),
                        modifier = Modifier.size(21.dp),
                    )
                }
            }
        }
    }
}
