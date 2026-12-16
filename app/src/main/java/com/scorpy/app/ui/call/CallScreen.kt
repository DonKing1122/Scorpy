package com.scorpy.app.ui.call

import android.Manifest
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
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
import com.scorpy.app.domain.call.CallEvent
import com.scorpy.app.domain.call.CallEndReason
import com.scorpy.app.domain.call.CallState
import com.scorpy.app.domain.call.peerOrNull
import com.scorpy.app.domain.permissions.PermissionPolicy
import com.scorpy.app.ui.components.PulseHalo
import com.scorpy.app.ui.components.ScorpyAvatar
import com.scorpy.app.ui.components.ScorpyBackground
import com.scorpy.app.ui.util.hasAllPermissions
import kotlinx.coroutines.delay

/** Full-screen call layer shown above the app while a call is ringing or active. */
@Composable
fun CallOverlay(viewModel: CallViewModel = hiltViewModel()) {
    val state by viewModel.callState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            Toast.makeText(context, callEventText(context, event), Toast.LENGTH_SHORT).show()
        }
    }

    AnimatedVisibility(
        visible = state !is CallState.Idle,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(160)),
    ) {
        CallScreen(
            state = state,
            onAccept = viewModel::accept,
            onDecline = viewModel::decline,
            onEnd = viewModel::hangUp,
            onToggleMute = viewModel::toggleMute,
            onToggleSpeaker = viewModel::toggleSpeaker,
        )
    }
}

@Composable
fun CallScreen(
    state: CallState,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    onEnd: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
) {
    val peer = state.peerOrNull ?: return
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val micRequiredText = stringResource(R.string.call_mic_required)

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            onAccept()
        } else {
            Toast.makeText(context, micRequiredText, Toast.LENGTH_SHORT).show()
            onDecline()
        }
    }
    val acceptWithPermission = {
        if (context.hasAllPermissions(PermissionPolicy.microphonePermissions())) {
            onAccept()
        } else {
            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    BackHandler {
        if (state is CallState.Incoming) onDecline()
    }

    ScorpyBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(36.dp))
            Box(contentAlignment = Alignment.Center) {
                if (state is CallState.Incoming || state is CallState.Outgoing) {
                    PulseHalo(
                        modifier = Modifier.size(196.dp),
                        color = if (state is CallState.Incoming) scheme.tertiary else scheme.primary,
                    )
                }
                ScorpyAvatar(
                    nickname = peer.nickname,
                    colorArgb = peer.avatarColorArgb,
                    modifier = Modifier.size(136.dp),
                    fontSize = 50.sp,
                    contentDescription = stringResource(R.string.cd_avatar, peer.nickname),
                )
            }
            Spacer(Modifier.height(26.dp))
            Text(
                text = peer.nickname,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = scheme.onBackground,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            when (state) {
                is CallState.Incoming -> CallStatusText(stringResource(R.string.call_status_incoming))
                is CallState.Outgoing -> CallStatusText(stringResource(R.string.call_status_calling))
                is CallState.Active -> CallStatusText(rememberCallDuration(state.startedAt))
                CallState.Idle -> Unit
            }
            Spacer(Modifier.weight(1f))
            when (state) {
                is CallState.Incoming -> Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CallRoundButton(
                        icon = Icons.Rounded.CallEnd,
                        label = stringResource(R.string.call_decline),
                        containerColor = scheme.errorContainer,
                        contentColor = scheme.onErrorContainer,
                        onClick = onDecline,
                        description = stringResource(R.string.call_cd_decline),
                    )
                    CallRoundButton(
                        icon = Icons.Rounded.Call,
                        label = stringResource(R.string.call_accept),
                        containerColor = scheme.tertiary,
                        contentColor = scheme.onTertiary,
                        onClick = acceptWithPermission,
                        description = stringResource(R.string.call_cd_accept),
                    )
                }
                is CallState.Outgoing -> CallRoundButton(
                    icon = Icons.Rounded.CallEnd,
                    label = stringResource(R.string.call_cancel),
                    containerColor = scheme.errorContainer,
                    contentColor = scheme.onErrorContainer,
                    onClick = onEnd,
                    description = stringResource(R.string.call_cd_end),
                )
                is CallState.Active -> Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CallRoundButton(
                        icon = if (state.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        label = stringResource(if (state.isMuted) R.string.call_unmute else R.string.call_mute),
                        containerColor = if (state.isMuted) scheme.primary else scheme.surfaceContainerHigh,
                        contentColor = if (state.isMuted) scheme.onPrimary else scheme.onSurface,
                        onClick = onToggleMute,
                        description = stringResource(
                            if (state.isMuted) R.string.call_cd_unmute else R.string.call_cd_mute,
                        ),
                    )
                    CallRoundButton(
                        icon = Icons.Rounded.CallEnd,
                        label = stringResource(R.string.call_end),
                        containerColor = scheme.error,
                        contentColor = scheme.onError,
                        onClick = onEnd,
                        description = stringResource(R.string.call_cd_end),
                    )
                    CallRoundButton(
                        icon = if (state.isSpeakerOn) {
                            Icons.AutoMirrored.Rounded.VolumeUp
                        } else {
                            Icons.AutoMirrored.Rounded.VolumeOff
                        },
                        label = stringResource(if (state.isSpeakerOn) R.string.call_speaker_off else R.string.call_speaker),
                        containerColor = if (state.isSpeakerOn) scheme.primary else scheme.surfaceContainerHigh,
                        contentColor = if (state.isSpeakerOn) scheme.onPrimary else scheme.onSurface,
                        onClick = onToggleSpeaker,
                        description = stringResource(
                            if (state.isSpeakerOn) R.string.call_cd_speaker_off else R.string.call_cd_speaker,
                        ),
                    )
                }
                CallState.Idle -> Unit
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun CallStatusText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun CallRoundButton(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    description: String,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            onClick = onClick,
            modifier = Modifier
                .size(72.dp)
                .semantics { contentDescription = description },
            shape = CircleShape,
            color = containerColor,
            contentColor = contentColor,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(30.dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

@Composable
private fun rememberCallDuration(startedAt: Long): String {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(startedAt) {
        while (true) {
            now = System.currentTimeMillis()
            delay(500L)
        }
    }
    return formatCallDuration(now - startedAt)
}

private fun callEventText(context: Context, event: CallEvent): String = when (event) {
    is CallEvent.Ended -> when (event.reason) {
        CallEndReason.DECLINED -> context.getString(R.string.call_event_declined, event.peerName)
        CallEndReason.BUSY -> context.getString(R.string.call_event_busy, event.peerName)
        CallEndReason.CANCELED -> context.getString(R.string.call_event_canceled, event.peerName)
        CallEndReason.CONNECTION_LOST -> context.getString(R.string.call_event_connection_lost)
        CallEndReason.TIMEOUT -> context.getString(R.string.call_event_timeout)
        CallEndReason.FAILED -> context.getString(R.string.call_event_failed)
        CallEndReason.HUNG_UP -> context.getString(R.string.call_event_ended)
    }
}
