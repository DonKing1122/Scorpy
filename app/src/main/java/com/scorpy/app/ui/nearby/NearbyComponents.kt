package com.scorpy.app.ui.nearby

import androidx.annotation.StringRes
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scorpy.app.R
import com.scorpy.app.domain.nearby.NearbyConnectionRequest
import com.scorpy.app.domain.nearby.NearbyPeer
import com.scorpy.app.domain.nearby.NearbyPrerequisite
import com.scorpy.app.ui.components.ScorpyAvatar
import com.scorpy.app.ui.components.ScorpyPrimaryButton
import com.scorpy.app.ui.components.ScorpyTextButton
import com.scorpy.app.ui.components.TypingDots

internal enum class NearbyHeaderStatus(
    @StringRes val labelRes: Int,
    @StringRes val subtitleRes: Int,
) {
    PERMISSION(R.string.nearby_status_permission, R.string.nearby_subtitle_permission),
    SETUP(R.string.nearby_status_setup, R.string.nearby_subtitle_setup),
    ERROR(R.string.nearby_status_error, R.string.nearby_subtitle_error),
    STARTING(R.string.nearby_status_starting, R.string.nearby_subtitle_starting),
    SEARCHING(R.string.nearby_status_searching, R.string.nearby_subtitle_searching),
    PAUSED(R.string.nearby_status_paused, R.string.nearby_subtitle_paused),
}

internal fun headerStatusFor(state: NearbyUiState): NearbyHeaderStatus = when {
    state.needsPermission -> NearbyHeaderStatus.PERMISSION
    state.needsSetup -> NearbyHeaderStatus.SETUP
    state.sessionFailed -> NearbyHeaderStatus.ERROR
    state.isSearching -> NearbyHeaderStatus.SEARCHING
    state.isStarting -> NearbyHeaderStatus.STARTING
    else -> NearbyHeaderStatus.PAUSED
}

@Composable
internal fun NearbyStatusPill(status: NearbyHeaderStatus) {
    val scheme = MaterialTheme.colorScheme
    val container: Color
    val content: Color
    when (status) {
        NearbyHeaderStatus.SEARCHING -> {
            container = scheme.primaryContainer.copy(alpha = 0.84f)
            content = scheme.onPrimaryContainer
        }
        NearbyHeaderStatus.STARTING, NearbyHeaderStatus.PAUSED -> {
            container = scheme.surfaceContainerHigh.copy(alpha = 0.88f)
            content = scheme.onSurfaceVariant
        }
        NearbyHeaderStatus.PERMISSION, NearbyHeaderStatus.SETUP -> {
            container = scheme.primaryContainer.copy(alpha = 0.84f)
            content = scheme.onPrimaryContainer
        }
        NearbyHeaderStatus.ERROR -> {
            container = scheme.errorContainer.copy(alpha = 0.92f)
            content = scheme.onErrorContainer
        }
    }

    Surface(
        shape = CircleShape,
        color = container,
        contentColor = content,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when (status) {
                NearbyHeaderStatus.SEARCHING -> PulsingDot(color = content)
                NearbyHeaderStatus.STARTING -> CircularProgressIndicator(
                    modifier = Modifier.size(12.dp),
                    strokeWidth = 2.dp,
                    color = content,
                )
                NearbyHeaderStatus.PERMISSION, NearbyHeaderStatus.SETUP -> Icon(
                    imageVector = Icons.Rounded.WifiTethering,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                )
                NearbyHeaderStatus.ERROR -> Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                )
                NearbyHeaderStatus.PAUSED -> Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(content.copy(alpha = 0.6f)),
                )
            }
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(status.labelRes),
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun PulsingDot(color: Color) {
    val transition = rememberInfiniteTransition(label = "nearby-status-dot")
    val pulse by transition.animateFloat(
        initialValue = 0.5f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "nearby-status-dot-pulse",
    )
    Box(
        modifier = Modifier
            .size(8.dp)
            .graphicsLayer {
                alpha = pulse
                scaleX = 0.8f + 0.25f * pulse
                scaleY = 0.8f + 0.25f * pulse
            }
            .clip(CircleShape)
            .background(color),
    )
}

@Composable
internal fun NearbySectionHeader(
    @StringRes titleRes: Int,
    modifier: Modifier = Modifier,
    count: Int? = null,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp, start = 2.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(titleRes),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = scheme.onBackground,
        )
        if (count != null) {
            Surface(
                shape = CircleShape,
                color = scheme.surfaceContainerHigh.copy(alpha = 0.82f),
                contentColor = scheme.onSurfaceVariant,
            ) {
                Text(
                    text = count.toString(),
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun NearbyInfoCard(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    bodyIsError: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        color = scheme.surfaceContainerHigh.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.38f)),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Surface(
                    modifier = Modifier.size(44.dp),
                    shape = RoundedCornerShape(15.dp),
                    color = scheme.primaryContainer.copy(alpha = 0.86f),
                    contentColor = scheme.onPrimaryContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (bodyIsError) scheme.error else scheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            content()
        }
    }
}

@Composable
internal fun NearbyPermissionCard(
    showDenied: Boolean,
    onAllow: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    NearbyInfoCard(
        icon = Icons.Rounded.WifiTethering,
        title = stringResource(R.string.nearby_permission_title),
        body = stringResource(
            if (showDenied) R.string.nearby_permission_denied else R.string.nearby_permission_body,
        ),
        modifier = modifier,
        bodyIsError = showDenied,
    ) {
        if (showDenied) {
            ScorpyPrimaryButton(
                text = stringResource(R.string.common_open_settings),
                onClick = onOpenSettings,
                modifier = Modifier.fillMaxWidth(),
                icon = null,
            )
            Spacer(Modifier.height(6.dp))
            ScorpyTextButton(
                text = stringResource(R.string.nearby_permission_try_again),
                onClick = onAllow,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            ScorpyPrimaryButton(
                text = stringResource(R.string.nearby_permission_allow),
                onClick = onAllow,
                modifier = Modifier.fillMaxWidth(),
                icon = null,
            )
        }
    }
}

@Composable
internal fun NearbyPrerequisitesCard(
    missing: Set<NearbyPrerequisite>,
    onOpenPrerequisite: (NearbyPrerequisite) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    NearbyInfoCard(
        icon = Icons.Rounded.WifiTethering,
        title = stringResource(R.string.nearby_prereq_title),
        body = stringResource(R.string.nearby_prereq_body),
        modifier = modifier,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            NearbyPrerequisite.entries
                .filter { it in missing }
                .forEach { prerequisite ->
                    val (icon, labelRes) = when (prerequisite) {
                        NearbyPrerequisite.BLUETOOTH_OFF -> Icons.Rounded.Bluetooth to R.string.nearby_prereq_bluetooth
                        NearbyPrerequisite.WIFI_OFF -> Icons.Rounded.Wifi to R.string.nearby_prereq_wifi
                        NearbyPrerequisite.LOCATION_OFF -> Icons.Rounded.LocationOn to R.string.nearby_prereq_location
                    }
                    Surface(
                        onClick = { onOpenPrerequisite(prerequisite) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = scheme.surfaceContainerLowest.copy(alpha = 0.76f),
                        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.32f)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = scheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = stringResource(labelRes),
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.titleSmall,
                                color = scheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.nearby_prereq_open),
                                style = MaterialTheme.typography.labelMedium,
                                color = scheme.primary,
                            )
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = scheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
        }
    }
}

@Composable
internal fun NearbySessionErrorCard(
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    NearbyInfoCard(
        icon = Icons.Rounded.ErrorOutline,
        title = stringResource(R.string.nearby_error_title),
        body = stringResource(R.string.nearby_error_body),
        modifier = modifier,
    ) {
        ScorpyPrimaryButton(
            text = stringResource(R.string.nearby_retry),
            onClick = onRetry,
            modifier = Modifier.fillMaxWidth(),
            icon = Icons.Rounded.Refresh,
        )
    }
}

@Composable
internal fun NearbyPeerRow(
    peer: NearbyPeer,
    connecting: Boolean,
    onConnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val connectDescription = stringResource(R.string.nearby_cd_connect, peer.nickname)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = scheme.surfaceContainerHigh.copy(alpha = 0.84f),
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.36f)),
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 12.dp, top = 11.dp, bottom = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ScorpyAvatar(
                nickname = peer.nickname,
                colorArgb = peer.avatarColorArgb,
                modifier = Modifier.size(48.dp),
                fontSize = 19.sp,
                contentDescription = stringResource(R.string.cd_avatar, peer.nickname),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = peer.nickname,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = stringResource(
                        if (connecting) R.string.nearby_status_connecting else R.string.nearby_status_available,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(10.dp))
            if (connecting) {
                Surface(
                    modifier = Modifier.size(42.dp),
                    shape = CircleShape,
                    color = scheme.primaryContainer.copy(alpha = 0.56f),
                    contentColor = scheme.onPrimaryContainer,
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.2.dp,
                            color = LocalContentColor.current,
                        )
                    }
                }
            } else {
                Surface(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onConnect()
                    },
                    modifier = Modifier
                        .height(40.dp)
                        .semantics { contentDescription = connectDescription },
                    shape = CircleShape,
                    color = scheme.primary,
                    contentColor = scheme.onPrimary,
                ) {
                    Box(
                        modifier = Modifier
                            .height(40.dp)
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.nearby_connect_action),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun NearbyRequestRow(
    request: NearbyConnectionRequest,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val subtitleRes = when {
        request.acceptedLocally -> R.string.nearby_row_confirming
        request.isIncoming -> R.string.nearby_row_wants_to_connect
        else -> R.string.nearby_row_waiting
    }
    val waiting = request.acceptedLocally || !request.isIncoming

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = scheme.surfaceContainerHigh.copy(alpha = 0.84f),
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.36f)),
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 12.dp, top = 11.dp, bottom = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ScorpyAvatar(
                nickname = request.nickname,
                colorArgb = request.avatarColorArgb,
                modifier = Modifier.size(48.dp),
                fontSize = 19.sp,
                contentDescription = stringResource(R.string.cd_avatar, request.nickname),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = request.nickname,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (waiting) {
                        TypingDots(
                            dotSize = 5.dp,
                            color = scheme.onSurfaceVariant.copy(alpha = 0.8f),
                        )
                        Spacer(Modifier.width(7.dp))
                    }
                    Text(
                        text = stringResource(subtitleRes),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            if (waiting) {
                Surface(
                    modifier = Modifier.size(42.dp),
                    shape = CircleShape,
                    color = scheme.primaryContainer.copy(alpha = 0.56f),
                    contentColor = scheme.onPrimaryContainer,
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.2.dp,
                            color = LocalContentColor.current,
                        )
                    }
                }
            } else {
                Surface(
                    modifier = Modifier.size(42.dp),
                    shape = CircleShape,
                    color = scheme.primaryContainer.copy(alpha = 0.82f),
                    contentColor = scheme.onPrimaryContainer,
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.ChatBubble,
                            contentDescription = null,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun NearbyConnectedRow(
    peer: NearbyPeer,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val disconnectDescription = stringResource(R.string.nearby_cd_disconnect, peer.nickname)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = scheme.surfaceContainerHigh.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, scheme.tertiary.copy(alpha = 0.38f)),
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 10.dp, top = 11.dp, bottom = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ScorpyAvatar(
                nickname = peer.nickname,
                colorArgb = peer.avatarColorArgb,
                modifier = Modifier.size(48.dp),
                fontSize = 19.sp,
                contentDescription = stringResource(R.string.cd_avatar, peer.nickname),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = peer.nickname,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(scheme.tertiary),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.nearby_status_connected),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Surface(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onDisconnect()
                },
                modifier = Modifier
                    .size(42.dp)
                    .semantics { contentDescription = disconnectDescription },
                shape = CircleShape,
                color = scheme.surfaceContainerHighest.copy(alpha = 0.86f),
                contentColor = scheme.onSurfaceVariant,
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.LinkOff,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun NearbyEmptyState(
    isStarting: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            shape = CircleShape,
            color = scheme.surfaceContainerHigh.copy(alpha = 0.78f),
            contentColor = scheme.primary,
            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.3f)),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TypingDots(dotSize = 6.dp, color = scheme.primary)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(
                        if (isStarting) R.string.nearby_status_starting else R.string.nearby_status_searching,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = stringResource(R.string.nearby_empty_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = scheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.nearby_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
