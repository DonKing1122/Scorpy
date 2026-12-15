@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.scorpy.app.ui.settings

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.scorpy.app.BuildConfig
import com.scorpy.app.R
import com.scorpy.app.domain.permissions.PermissionPolicy
import com.scorpy.app.ui.components.ScorpyBackground
import com.scorpy.app.ui.util.hasAllPermissions
import com.scorpy.app.ui.util.openAppSettings
import kotlinx.coroutines.launch

private const val SHEET_ABOUT = "about"
private const val SHEET_PRIVACY = "privacy"

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = state.settings
    if (settings == null) {
        SettingsSkeleton()
        return
    }

    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())

    var showEditSheet by rememberSaveable { mutableStateOf(false) }
    var showClearDialog by rememberSaveable { mutableStateOf(false) }
    var openSheet by rememberSaveable { mutableStateOf<String?>(null) }

    fun showSnackbar(
        message: String,
        actionLabel: String? = null,
        onAction: (() -> Unit)? = null,
    ) {
        scope.launch {
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = actionLabel,
                withDismissAction = actionLabel != null,
                duration = if (actionLabel != null) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) {
                onAction?.invoke()
            }
        }
    }

    fun showNotificationsDenied() {
        showSnackbar(
            message = resources.getString(R.string.notifications_permission_denied),
            actionLabel = resources.getString(R.string.common_open_settings),
            onAction = { context.openAppSettings() },
        )
    }

    val notificationPermission = remember {
        PermissionPolicy.notificationPermissions(Build.VERSION.SDK_INT).firstOrNull()
    }
    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            viewModel.setNotificationsEnabled(true)
        } else {
            showNotificationsDenied()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                SettingsEvent.HistoryCleared -> {
                    showClearDialog = false
                    showSnackbar(resources.getString(R.string.history_cleared))
                }
                SettingsEvent.SaveFailed -> {
                    showSnackbar(resources.getString(R.string.settings_save_error))
                }
            }
        }
    }

    val onNotificationsToggle: (Boolean) -> Unit = { enabled ->
        when {
            !enabled -> viewModel.setNotificationsEnabled(false)
            notificationPermission != null &&
                !context.hasAllPermissions(listOf(notificationPermission)) ->
                notificationLauncher.launch(notificationPermission)
            else -> viewModel.setNotificationsEnabled(true)
        }
    }

    val soonLabel = stringResource(R.string.common_soon)

    ScorpyBackground {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                LargeTopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.settings_title),
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = scheme.surfaceContainerLow.copy(alpha = 0.97f),
                        titleContentColor = scheme.onBackground,
                    ),
                    scrollBehavior = scrollBehavior,
                )
            },
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 2.dp,
                    bottom = 28.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                item(key = "profile") {
                    SettingsProfileCard(
                        nickname = settings.nickname,
                        avatarColorArgb = settings.avatarColorArgb,
                        onEdit = { showEditSheet = true },
                    )
                }

                item(key = "appearance") {
                    Column {
                        SettingsSectionLabel(stringResource(R.string.settings_section_appearance))
                        Spacer(Modifier.height(8.dp))
                        SettingsCard {
                            ThemeSelector(
                                selected = settings.themeMode,
                                onSelect = viewModel::setThemeMode,
                            )
                            SettingsDivider(start = 16.dp)
                            LanguageSelector(
                                selected = settings.language,
                                onSelect = viewModel::setLanguage,
                            )
                        }
                    }
                }

                item(key = "notifications") {
                    Column {
                        SettingsSectionLabel(stringResource(R.string.settings_section_notifications))
                        Spacer(Modifier.height(8.dp))
                        SettingsCard {
                            SettingsToggleRow(
                                icon = Icons.Rounded.Notifications,
                                title = stringResource(R.string.settings_notifications_title),
                                subtitle = stringResource(R.string.settings_notifications_subtitle),
                                checked = settings.notificationsEnabled,
                                onCheckedChange = onNotificationsToggle,
                            )
                            SettingsDivider()
                            SettingsToggleRow(
                                icon = Icons.AutoMirrored.Rounded.VolumeUp,
                                title = stringResource(R.string.settings_sound_title),
                                subtitle = stringResource(R.string.settings_sound_subtitle),
                                checked = settings.soundEnabled,
                                onCheckedChange = viewModel::setSoundEnabled,
                            )
                            SettingsDivider()
                            SettingsToggleRow(
                                icon = Icons.Rounded.Vibration,
                                title = stringResource(R.string.settings_vibration_title),
                                subtitle = stringResource(R.string.settings_vibration_subtitle),
                                checked = settings.vibrationEnabled,
                                onCheckedChange = viewModel::setVibrationEnabled,
                            )
                        }
                    }
                }

                item(key = "data") {
                    Column {
                        SettingsSectionLabel(stringResource(R.string.settings_section_data))
                        Spacer(Modifier.height(8.dp))
                        SettingsCard {
                            SettingsActionRow(
                                icon = Icons.Rounded.DeleteOutline,
                                title = stringResource(R.string.settings_clear_history_title),
                                subtitle = stringResource(R.string.settings_clear_history_subtitle),
                                onClick = { showClearDialog = true },
                                iconTint = scheme.error,
                                iconBackground = scheme.error.copy(alpha = 0.11f),
                            )
                        }
                    }
                }

                item(key = "support") {
                    Column {
                        SettingsSectionLabel(stringResource(R.string.settings_section_support))
                        Spacer(Modifier.height(8.dp))
                        SettingsCard {
                            // Stage 5 wires these two rows to Google Play Billing.
                            SettingsActionRow(
                                icon = Icons.Rounded.Block,
                                title = stringResource(R.string.settings_remove_ads_title),
                                subtitle = stringResource(R.string.settings_remove_ads_subtitle),
                                onClick = {},
                                enabled = false,
                                trailingText = soonLabel,
                                showChevron = false,
                            )
                            SettingsDivider()
                            SettingsActionRow(
                                icon = Icons.Rounded.Favorite,
                                title = stringResource(R.string.settings_support_title),
                                subtitle = stringResource(R.string.settings_support_subtitle),
                                onClick = {},
                                enabled = false,
                                iconTint = scheme.tertiary,
                                iconBackground = scheme.tertiaryContainer.copy(alpha = 0.8f),
                                trailingText = soonLabel,
                                showChevron = false,
                            )
                        }
                    }
                }

                item(key = "about") {
                    Column {
                        SettingsSectionLabel(stringResource(R.string.settings_section_about))
                        Spacer(Modifier.height(8.dp))
                        SettingsCard {
                            SettingsActionRow(
                                icon = Icons.Rounded.Info,
                                title = stringResource(R.string.settings_about_title),
                                subtitle = stringResource(R.string.settings_about_subtitle, BuildConfig.VERSION_NAME),
                                onClick = { openSheet = SHEET_ABOUT },
                            )
                            SettingsDivider()
                            SettingsActionRow(
                                icon = Icons.Rounded.PrivacyTip,
                                title = stringResource(R.string.settings_privacy_title),
                                subtitle = stringResource(R.string.settings_privacy_subtitle),
                                onClick = { openSheet = SHEET_PRIVACY },
                                iconTint = scheme.tertiary,
                                iconBackground = scheme.tertiaryContainer.copy(alpha = 0.8f),
                            )
                        }
                    }
                }

                item(key = "footer") {
                    SettingsFooter(versionName = BuildConfig.VERSION_NAME)
                }
            }
        }
    }

    if (showEditSheet) {
        EditProfileSheet(
            currentNickname = settings.nickname,
            currentColorArgb = settings.avatarColorArgb,
            onDismiss = { showEditSheet = false },
            onSave = { nickname, colorArgb ->
                showEditSheet = false
                viewModel.updateProfile(nickname, colorArgb)
            },
        )
    }

    if (showClearDialog) {
        ClearHistoryDialog(
            onDismiss = { showClearDialog = false },
            onConfirm = {
                showClearDialog = false
                viewModel.clearChatHistory()
            },
        )
    }

    when (openSheet) {
        SHEET_ABOUT -> AboutSheet(
            versionName = BuildConfig.VERSION_NAME,
            onDismiss = { openSheet = null },
        )
        SHEET_PRIVACY -> PrivacySheet(
            onDismiss = { openSheet = null },
        )
    }
}
