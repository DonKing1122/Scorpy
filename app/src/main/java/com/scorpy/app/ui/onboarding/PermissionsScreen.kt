package com.scorpy.app.ui.onboarding

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.scorpy.app.R
import com.scorpy.app.domain.permissions.PermissionPolicy
import com.scorpy.app.ui.components.PulseHalo
import com.scorpy.app.ui.components.ScorpyBackground
import com.scorpy.app.ui.components.ScorpyBackButton
import com.scorpy.app.ui.components.ScorpyOutlinedButton
import com.scorpy.app.ui.components.ScorpyPrimaryButton
import com.scorpy.app.ui.components.ScorpyTextButton
import com.scorpy.app.ui.util.hasAllPermissions
import com.scorpy.app.ui.util.openAppSettings

private const val PAGE_NEARBY = 0
private const val PAGE_MIC = 1
private const val PAGE_NOTIFICATIONS = 2
private const val PAGE_READY = 3
private const val PAGE_COUNT = 4

@Composable
fun PermissionsScreen(
    onBackToProfile: () -> Unit,
    onFinish: () -> Unit,
    isSaving: Boolean,
    saveFailed: Boolean,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scheme = MaterialTheme.colorScheme
    val sdkInt = remember { Build.VERSION.SDK_INT }

    val nearbyPermissions = remember(sdkInt) { PermissionPolicy.nearbyPermissions(sdkInt) }
    val microphonePermissions = remember { PermissionPolicy.microphonePermissions() }
    val notificationPermissions = remember(sdkInt) { PermissionPolicy.notificationPermissions(sdkInt) }

    var nearbyGranted by remember { mutableStateOf(context.hasAllPermissions(nearbyPermissions)) }
    var micGranted by remember { mutableStateOf(context.hasAllPermissions(microphonePermissions)) }
    var notificationsGranted by remember {
        mutableStateOf(
            notificationPermissions.isEmpty() || context.hasAllPermissions(notificationPermissions),
        )
    }

    var page by rememberSaveable { mutableIntStateOf(PAGE_NEARBY) }
    var deniedPage by rememberSaveable { mutableIntStateOf(-1) }
    var requestInFlight by remember { mutableStateOf(false) }

    fun refreshPermissions() {
        nearbyGranted = context.hasAllPermissions(nearbyPermissions)
        micGranted = context.hasAllPermissions(microphonePermissions)
        notificationsGranted = notificationPermissions.isEmpty() ||
            context.hasAllPermissions(notificationPermissions)
    }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        requestInFlight = false
        refreshPermissions()
        val grantedNow = when (page) {
            PAGE_NEARBY -> nearbyGranted
            PAGE_MIC -> micGranted
            PAGE_NOTIFICATIONS -> notificationsGranted
            else -> true
        }
        if (grantedNow) {
            deniedPage = -1
            page = (page + 1).coerceAtMost(PAGE_READY)
        } else {
            deniedPage = page
        }
    }

    // The user may grant access in system settings and come back: refresh the status on resume.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshPermissions()
                requestInFlight = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun requestPage(target: Int) {
        if (requestInFlight) return
        val permissions = when (target) {
            PAGE_NEARBY -> nearbyPermissions
            PAGE_MIC -> microphonePermissions
            PAGE_NOTIFICATIONS -> notificationPermissions
            else -> emptyList()
        }
        if (permissions.isEmpty()) {
            deniedPage = -1
            page = (target + 1).coerceAtMost(PAGE_READY)
            return
        }
        requestInFlight = true
        deniedPage = -1
        launcher.launch(permissions.toTypedArray())
    }

    fun advance(target: Int) {
        deniedPage = -1
        page = (target + 1).coerceAtMost(PAGE_READY)
    }

    fun goBack() {
        deniedPage = -1
        if (page == PAGE_NEARBY) onBackToProfile() else page -= 1
    }

    BackHandler(onBack = ::goBack)

    ScorpyBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 24.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ScorpyBackButton(onClick = ::goBack)
                Spacer(Modifier.weight(1f))
                StepProgress(
                    current = page,
                    total = PAGE_COUNT,
                    modifier = Modifier.width(132.dp),
                )
            }
            Spacer(Modifier.height(10.dp))

            AnimatedContent(
                targetState = page,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                transitionSpec = {
                    val forward = targetState > initialState
                    val enter = slideInHorizontally(
                        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
                        initialOffsetX = { fullWidth -> if (forward) fullWidth / 3 else -fullWidth / 3 },
                    ) + fadeIn(animationSpec = tween(durationMillis = 300, delayMillis = 60))
                    val exit = slideOutHorizontally(
                        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
                        targetOffsetX = { fullWidth -> if (forward) -fullWidth / 4 else fullWidth / 4 },
                    ) + fadeOut(animationSpec = tween(durationMillis = 200))
                    (enter togetherWith exit).using(SizeTransform(clip = false))
                },
                label = "permission-pages",
            ) { currentPage ->
                when (currentPage) {
                    PAGE_NEARBY -> PermissionRequestPage(
                        stepBadge = stringResource(R.string.perm_step_label, 1),
                        icon = Icons.Rounded.WifiTethering,
                        iconTint = scheme.primary,
                        iconBackground = scheme.primaryContainer,
                        title = stringResource(R.string.perm_nearby_title),
                        body = stringResource(
                            if (PermissionPolicy.requiresLocation(sdkInt)) {
                                R.string.perm_nearby_body_android12
                            } else {
                                R.string.perm_nearby_body
                            },
                        ),
                        note = stringResource(
                            if (PermissionPolicy.requiresLocation(sdkInt)) {
                                R.string.perm_nearby_note_location
                            } else {
                                R.string.perm_nearby_note_nearby
                            },
                        ),
                        noteIcon = if (PermissionPolicy.requiresLocation(sdkInt)) {
                            Icons.Rounded.Shield
                        } else {
                            Icons.Rounded.Lock
                        },
                        granted = nearbyGranted,
                        denied = deniedPage == PAGE_NEARBY,
                        deniedText = stringResource(R.string.perm_denied_nearby),
                        optional = false,
                        onAllow = { requestPage(PAGE_NEARBY) },
                        onSkip = { advance(PAGE_NEARBY) },
                        onContinue = { advance(PAGE_NEARBY) },
                        onOpenSettings = { context.openAppSettings() },
                    )

                    PAGE_MIC -> PermissionRequestPage(
                        stepBadge = stringResource(R.string.perm_step_label, 2),
                        icon = Icons.Rounded.Mic,
                        iconTint = scheme.tertiary,
                        iconBackground = scheme.tertiaryContainer,
                        title = stringResource(R.string.perm_mic_title),
                        body = stringResource(R.string.perm_mic_body),
                        note = null,
                        noteIcon = Icons.Rounded.Shield,
                        granted = micGranted,
                        denied = deniedPage == PAGE_MIC,
                        deniedText = stringResource(R.string.perm_denied_mic),
                        optional = true,
                        onAllow = { requestPage(PAGE_MIC) },
                        onSkip = { advance(PAGE_MIC) },
                        onContinue = { advance(PAGE_MIC) },
                        onOpenSettings = { context.openAppSettings() },
                    )

                    PAGE_NOTIFICATIONS -> PermissionRequestPage(
                        stepBadge = stringResource(R.string.perm_step_label, 3),
                        icon = Icons.Rounded.Notifications,
                        iconTint = scheme.secondary,
                        iconBackground = scheme.secondaryContainer,
                        title = stringResource(R.string.perm_notifications_title),
                        body = stringResource(R.string.perm_notifications_body),
                        note = null,
                        noteIcon = Icons.Rounded.Shield,
                        granted = notificationsGranted,
                        denied = deniedPage == PAGE_NOTIFICATIONS,
                        deniedText = stringResource(R.string.perm_denied_notifications),
                        optional = true,
                        onAllow = { requestPage(PAGE_NOTIFICATIONS) },
                        onSkip = { advance(PAGE_NOTIFICATIONS) },
                        onContinue = { advance(PAGE_NOTIFICATIONS) },
                        onOpenSettings = { context.openAppSettings() },
                    )

                    else -> ReadyPage(
                        nearbyGranted = nearbyGranted,
                        micGranted = micGranted,
                        notificationsGranted = notificationsGranted,
                        isSaving = isSaving,
                        saveFailed = saveFailed,
                        onFinish = onFinish,
                    )
                }
            }
        }
    }
}

@Composable
private fun StepProgress(
    current: Int,
    total: Int,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        repeat(total) { index ->
            val active = index <= current
            val color by animateColorAsState(
                targetValue = if (active) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                },
                animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
                label = "step-progress-$index",
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(color),
            )
        }
    }
}

@Composable
private fun StatusPill(text: String) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.82f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun InfoCard(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.72f),
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f),
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(18.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = text,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = contentColor,
            )
        }
    }
}

@Composable
private fun PermissionRequestPage(
    stepBadge: String,
    icon: ImageVector,
    iconTint: Color,
    iconBackground: Color,
    title: String,
    body: String,
    note: String?,
    noteIcon: ImageVector,
    granted: Boolean,
    denied: Boolean,
    deniedText: String,
    optional: Boolean,
    onAllow: () -> Unit,
    onSkip: () -> Unit,
    onContinue: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(top = 6.dp),
        ) {
            StatusPill(text = stepBadge)
            Spacer(Modifier.height(24.dp))
            Box(
                modifier = Modifier
                    .size(106.dp)
                    .clip(RoundedCornerShape(34.dp))
                    .background(iconBackground),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(50.dp),
                )
            }
            Spacer(Modifier.height(22.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = scheme.onBackground,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyLarge,
                color = scheme.onSurfaceVariant,
            )

            if (note != null) {
                Spacer(Modifier.height(18.dp))
                InfoCard(
                    icon = noteIcon,
                    text = note,
                )
            }

            if (granted) {
                Spacer(Modifier.height(14.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = scheme.tertiaryContainer,
                    contentColor = scheme.onTertiaryContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.perm_status_granted),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            } else if (denied) {
                Spacer(Modifier.height(14.dp))
                InfoCard(
                    icon = Icons.Rounded.Info,
                    text = deniedText,
                    containerColor = scheme.errorContainer.copy(alpha = 0.62f),
                    contentColor = scheme.onErrorContainer,
                    iconTint = scheme.error,
                    borderColor = scheme.error.copy(alpha = 0.22f),
                )
            }
            Spacer(Modifier.height(12.dp))
        }

        Spacer(Modifier.height(14.dp))

        when {
            granted -> {
                ScorpyPrimaryButton(
                    text = stringResource(R.string.common_continue),
                    onClick = onContinue,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(14.dp))
            }

            denied -> {
                ScorpyPrimaryButton(
                    text = stringResource(R.string.perm_continue_without),
                    onClick = onContinue,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                ScorpyOutlinedButton(
                    text = stringResource(R.string.perm_open_settings),
                    onClick = onOpenSettings,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(14.dp))
            }

            else -> {
                ScorpyPrimaryButton(
                    text = stringResource(R.string.perm_allow),
                    onClick = onAllow,
                    modifier = Modifier.fillMaxWidth(),
                    icon = null,
                )
                Spacer(Modifier.height(2.dp))
                ScorpyTextButton(
                    text = stringResource(if (optional) R.string.perm_skip else R.string.common_not_now),
                    onClick = onSkip,
                    modifier = Modifier.fillMaxWidth(),
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun ReadyPage(
    nearbyGranted: Boolean,
    micGranted: Boolean,
    notificationsGranted: Boolean,
    isSaving: Boolean,
    saveFailed: Boolean,
    onFinish: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var started by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { started = true }
    val checkScale by animateFloatAsState(
        targetValue = if (started) 1f else 0.35f,
        animationSpec = spring(
            dampingRatio = 0.45f,
            stiffness = Spring.StiffnessLow,
        ),
        label = "ready-check-scale",
    )

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(top = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            StatusPill(text = stringResource(R.string.ready_step_label))
            Spacer(Modifier.height(18.dp))

            Box(
                modifier = Modifier.size(136.dp),
                contentAlignment = Alignment.Center,
            ) {
                PulseHalo(
                    modifier = Modifier.fillMaxSize(),
                    color = scheme.tertiary,
                )
                Box(
                    modifier = Modifier
                        .size(92.dp)
                        .graphicsLayer {
                            scaleX = checkScale
                            scaleY = checkScale
                        }
                        .clip(CircleShape)
                        .background(scheme.tertiaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = stringResource(R.string.cd_ready_check),
                        tint = scheme.onTertiaryContainer,
                        modifier = Modifier.size(46.dp),
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.ready_title),
                style = MaterialTheme.typography.headlineMedium,
                color = scheme.onBackground,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.ready_body),
                style = MaterialTheme.typography.bodyLarge,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(22.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = scheme.surfaceContainerLowest.copy(alpha = 0.74f),
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.42f)),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    ReadyStatusRow(
                        icon = Icons.Rounded.WifiTethering,
                        title = stringResource(R.string.ready_item_nearby),
                        granted = nearbyGranted,
                    )
                    ReadyDivider()
                    ReadyStatusRow(
                        icon = Icons.Rounded.Mic,
                        title = stringResource(R.string.ready_item_mic),
                        granted = micGranted,
                    )
                    ReadyDivider()
                    ReadyStatusRow(
                        icon = Icons.Rounded.Notifications,
                        title = stringResource(R.string.ready_item_notifications),
                        granted = notificationsGranted,
                    )
                }
            }

            val warnings = buildList {
                if (!nearbyGranted) add(R.string.ready_warning_nearby)
                if (!micGranted) add(R.string.ready_warning_mic)
                if (!notificationsGranted) add(R.string.ready_warning_notifications)
            }
            warnings.forEach { warningRes ->
                Spacer(Modifier.height(10.dp))
                InfoCard(
                    icon = Icons.Rounded.Info,
                    text = stringResource(warningRes),
                    containerColor = scheme.errorContainer.copy(alpha = 0.55f),
                    contentColor = scheme.onErrorContainer,
                    iconTint = scheme.error,
                    borderColor = scheme.error.copy(alpha = 0.20f),
                )
            }

            Spacer(Modifier.height(12.dp))
            InfoCard(
                icon = Icons.Rounded.Lock,
                text = stringResource(R.string.ready_note),
            )

            if (saveFailed) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.ready_save_error),
                    modifier = Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.error,
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(12.dp))
        }

        Spacer(Modifier.height(10.dp))
        ScorpyPrimaryButton(
            text = stringResource(R.string.ready_finish),
            onClick = onFinish,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 14.dp),
            loading = isSaving,
        )
    }
}

@Composable
private fun ReadyStatusRow(
    icon: ImageVector,
    title: String,
    granted: Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    val statusColor = if (granted) scheme.tertiary else scheme.error
    val statusText = stringResource(
        if (granted) R.string.perm_status_granted else R.string.perm_status_not_granted,
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(scheme.primary.copy(alpha = 0.11f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = scheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium,
            color = scheme.onSurface,
        )
        Spacer(Modifier.width(8.dp))
        Icon(
            imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.Close,
            contentDescription = null,
            tint = statusColor,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = statusText,
            style = MaterialTheme.typography.labelMedium,
            color = statusColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun ReadyDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 50.dp),
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
    )
}

