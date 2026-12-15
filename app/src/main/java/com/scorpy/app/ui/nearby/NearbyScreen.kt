package com.scorpy.app.ui.nearby

import android.content.res.Resources
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.scorpy.app.R
import com.scorpy.app.domain.nearby.NearbyEvent
import com.scorpy.app.domain.permissions.PermissionPolicy
import com.scorpy.app.ui.components.RadarPulse
import com.scorpy.app.ui.components.ScorpyBackground
import com.scorpy.app.ui.util.openAppSettings
import com.scorpy.app.ui.util.openNearbyPrerequisiteSettings

/**
 * Stage 2 Nearby tab: live advertising and discovery, people nearby, connection requests with
 * accept/decline and an authentication-code check, and the list of established connections.
 */
@Composable
fun NearbyScreen(viewModel: NearbyViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current
    val snackbarHostState = remember { SnackbarHostState() }

    val nearbyPermissions = remember { PermissionPolicy.nearbyPermissions(Build.VERSION.SDK_INT) }
    val permissionRequest = remember(nearbyPermissions) { nearbyPermissions.toTypedArray() }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        viewModel.onPermissionResult()
    }

    LifecycleResumeEffect(viewModel) {
        viewModel.onScreenResumed()
        onPauseOrDispose { viewModel.onScreenPaused() }
    }

    LaunchedEffect(viewModel, resources) {
        viewModel.events.collect { event ->
            snackbarHostState.showSnackbar(eventMessage(resources, event))
        }
    }

    val nearby = state.nearby
    val connectedIds = nearby.connectedPeers.mapTo(HashSet()) { it.endpointId }
    val pendingIds = nearby.pendingRequests.mapTo(HashSet()) { it.endpointId }
    val people = nearby.peers.filter {
        it.endpointId !in connectedIds && it.endpointId !in pendingIds
    }
    val hasLiveActivity = nearby.connectedPeers.isNotEmpty() || nearby.pendingRequests.isNotEmpty()
    val showPeopleSection = state.canShowPeople && (people.isNotEmpty() || !hasLiveActivity)
    val activeRequest = nearby.pendingRequests.firstOrNull { !it.acceptedLocally }

    ScorpyBackground {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .statusBarsPadding(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "header") {
                    NearbyHeader(state)
                }

                item(key = "radar") {
                    NearbyRadar(state = state)
                }

                when {
                    state.needsPermission -> {
                        item(key = "permission") {
                            NearbyPermissionCard(
                                showDenied = state.permissionsRequested,
                                onAllow = { permissionLauncher.launch(permissionRequest) },
                                onOpenSettings = { context.openAppSettings() },
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }

                    state.needsSetup -> {
                        item(key = "setup") {
                            NearbyPrerequisitesCard(
                                missing = state.missingPrerequisites,
                                onOpenPrerequisite = { prerequisite ->
                                    context.openNearbyPrerequisiteSettings(prerequisite)
                                },
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }

                    state.sessionFailed -> {
                        item(key = "error") {
                            NearbySessionErrorCard(
                                onRetry = viewModel::retry,
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }
                }

                if (nearby.connectedPeers.isNotEmpty()) {
                    item(key = "connected_header") {
                        NearbySectionHeader(
                            titleRes = R.string.nearby_connected_title,
                            count = nearby.connectedPeers.size,
                            modifier = Modifier.animateItem(),
                        )
                    }
                    items(
                        items = nearby.connectedPeers,
                        key = { peer -> "connected-${peer.endpointId}" },
                    ) { peer ->
                        NearbyConnectedRow(
                            peer = peer,
                            onDisconnect = { viewModel.disconnect(peer.endpointId) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }

                if (nearby.pendingRequests.isNotEmpty()) {
                    item(key = "pending_header") {
                        NearbySectionHeader(
                            titleRes = R.string.nearby_pending_title,
                            count = nearby.pendingRequests.size,
                            modifier = Modifier.animateItem(),
                        )
                    }
                    items(
                        items = nearby.pendingRequests,
                        key = { request -> "pending-${request.endpointId}" },
                    ) { request ->
                        NearbyRequestRow(
                            request = request,
                            modifier = Modifier.animateItem(),
                        )
                    }
                }

                if (showPeopleSection) {
                    item(key = "people_header") {
                        NearbySectionHeader(
                            titleRes = R.string.nearby_people_title,
                            count = people.size.takeIf { it > 0 },
                            modifier = Modifier.animateItem(),
                        )
                    }
                    if (people.isEmpty()) {
                        item(key = "people_empty") {
                            NearbyEmptyState(
                                isStarting = state.isStarting,
                                modifier = Modifier.animateItem(),
                            )
                        }
                    } else {
                        items(
                            items = people,
                            key = { peer -> "peer-${peer.endpointId}" },
                        ) { peer ->
                            NearbyPeerRow(
                                peer = peer,
                                connecting = peer.endpointId in nearby.connectingEndpoints,
                                onConnect = { viewModel.connect(peer.endpointId) },
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }
                }
            }
        }
    }

    activeRequest?.let { request ->
        key(request.endpointId) {
            ConnectionRequestDialog(
                request = request,
                onAccept = { viewModel.acceptConnection(request.endpointId) },
                onDecline = { viewModel.rejectConnection(request.endpointId) },
            )
        }
    }
}

@Composable
private fun NearbyHeader(state: NearbyUiState) {
    val scheme = MaterialTheme.colorScheme
    val status = headerStatusFor(state)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.tab_nearby),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = scheme.onBackground,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = stringResource(status.subtitleRes),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(10.dp))
        NearbyStatusPill(status)
    }
}

@Composable
private fun NearbyRadar(state: NearbyUiState) {
    val searching = state.isSearching
    val livePeers = if (searching) {
        (state.nearby.peers + state.nearby.pendingRequests.map { it.peer } + state.nearby.connectedPeers)
            .distinctBy { it.endpointId }
    } else {
        emptyList()
    }
    val alpha by animateFloatAsState(
        targetValue = if (searching) 1f else 0.58f,
        animationSpec = tween(durationMillis = 420),
        label = "nearby-radar-alpha",
    )

    RadarPulse(
        modifier = Modifier
            .fillMaxWidth()
            .height(228.dp)
            .graphicsLayer { this.alpha = alpha },
        showBlips = searching && livePeers.isNotEmpty(),
        blipColors = livePeers.take(5).map { Color(it.avatarColorArgb) },
        markSize = 50.dp,
    )
}

private fun eventMessage(resources: Resources, event: NearbyEvent): String = when (event) {
    is NearbyEvent.Connected -> resources.getString(R.string.nearby_event_connected, event.peer.nickname)
    is NearbyEvent.Disconnected -> resources.getString(R.string.nearby_event_disconnected, event.peer.nickname)
    is NearbyEvent.ConnectionDeclined -> event.peer?.let {
        resources.getString(R.string.nearby_event_declined, it.nickname)
    } ?: resources.getString(R.string.nearby_event_failed_generic)
    is NearbyEvent.ConnectionFailed -> event.peer?.let {
        resources.getString(R.string.nearby_event_failed, it.nickname)
    } ?: resources.getString(R.string.nearby_event_failed_generic)
    is NearbyEvent.RequestNotSent -> resources.getString(R.string.nearby_event_request_failed, event.peer.nickname)
    is NearbyEvent.AcceptFailed -> resources.getString(R.string.nearby_event_accept_failed, event.peer.nickname)
    NearbyEvent.SessionStartFailed -> resources.getString(R.string.nearby_event_start_failed)
}
