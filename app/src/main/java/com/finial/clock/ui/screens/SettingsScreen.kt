package com.finial.clock.ui.screens

import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.finial.clock.domain.ThemeMode
import com.finial.clock.ui.components.BackgroundPermissionChecklist

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsScreen(
    contentBottomPadding: Dp,
    showFabClearance: Boolean,
    plinthUiState: PlinthUiState,
    onOpenPlinthSettings: () -> Unit,
    onOpenCalendarSync: () -> Unit,
    onOpenAlarmSounds: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = uiState.settings
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val snackbarHostState = remember { SnackbarHostState() }
    val itemPlacementSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val fadeSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermissions()
    }

    LaunchedEffect(uiState.statusBanner) {
        val msg = uiState.statusBanner
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets.safeDrawing.only(
            WindowInsetsSides.Top + WindowInsetsSides.Horizontal
        ),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.headlineMediumEmphasized
                    )
                },
                scrollBehavior = scrollBehavior
            )
        },
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = contentBottomPadding)
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = contentBottomPadding + if (showFabClearance) 88.dp else 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (plinthUiState.endpoint != null) {
                item(key = "plinth_device_hub") {
                    val deviceSettings = plinthUiState.deviceSettings
                    val calStatus = plinthUiState.calendarStatus
                    val sounds = plinthUiState.sounds
                    SettingsSection(
                        title = "Plinth Desk Clock",
                        modifier = Modifier.animateItem(placementSpec = itemPlacementSpec)
                    ) {
                        val deviceSummary = if (deviceSettings != null) {
                            buildString {
                                append(if (deviceSettings.clock.use24Hour) "24h clock" else "12h clock")
                                append(" · ")
                                append(if (deviceSettings.ambient.enabled) "Ambient on" else "Ambient off")
                                append(" · Port ${deviceSettings.webServer.activePort}")
                            }
                        } else {
                            "Clock display, ambient mode, PIN & hardware backlight"
                        }
                        SettingsNavRow(
                            icon = Icons.Rounded.Tune,
                            title = "Plinth device settings",
                            subtitle = deviceSummary,
                            onClick = onOpenPlinthSettings
                        )

                        val calendarSummary = when {
                            calStatus == null -> "Google OAuth, calendars & sync schedule"
                            calStatus.signedIn -> {
                                val email = calStatus.accountEmail?.ifBlank { null } ?: "Signed in"
                                "$email · ${calStatus.itemCount} items"
                            }
                            calStatus.oauthConfigured -> "OAuth ready — finish Google sign-in"
                            else -> "Set up Google Calendar sync on Plinth"
                        }
                        SettingsNavRow(
                            icon = Icons.Rounded.CalendarMonth,
                            title = "Google Calendar sync",
                            subtitle = calendarSummary,
                            onClick = onOpenCalendarSync
                        )

                        val soundsSummary = if (sounds != null) {
                            "${sounds.uploadedFiles.size} uploaded · ${sounds.systemTones.size} system tones"
                        } else {
                            "Browse tones & upload custom alarm audio"
                        }
                        SettingsNavRow(
                            icon = Icons.Rounded.MusicNote,
                            title = "Alarm sounds & custom uploads",
                            subtitle = soundsSummary,
                            onClick = onOpenAlarmSounds
                        )
                    }
                }
            }

            item(key = "appearance") {
                SettingsSection(
                    title = "Appearance",
                    modifier = Modifier.animateItem(placementSpec = itemPlacementSpec)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(text = "Theme", style = MaterialTheme.typography.titleSmall)
                        ButtonGroup(
                            overflowIndicator = { ButtonGroupDefaults.OverflowIndicator(it) },
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                ThemeMode.SYSTEM to "System",
                                ThemeMode.LIGHT to "Light",
                                ThemeMode.DARK to "Dark"
                            ).forEach { (mode, label) ->
                                toggleableItem(
                                    checked = settings.themeMode == mode,
                                    label = label,
                                    onCheckedChange = { viewModel.setThemeMode(mode) },
                                    weight = 1f
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    Modifier.clickable { viewModel.setDynamicColor(!settings.useDynamicColor) }
                                } else {
                                    Modifier
                                }
                            )
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = "Dynamic Material You", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    "Adapt palette from wallpaper or use Material Expressive theme"
                                } else {
                                    "Using Material Expressive fallback palette (Android 12+ for wallpaper colors)"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = settings.useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                            onCheckedChange = { viewModel.setDynamicColor(it) },
                            enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                        )
                    }
                }
            }

            item(key = "auto_connect_media") {
                SettingsSection(
                    title = "Auto-Connect & Media Bridge",
                    modifier = Modifier.animateItem(placementSpec = itemPlacementSpec)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                viewModel.setAutoConnectOnBootAndWifi(!settings.autoConnectOnBootAndWifi)
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = "Auto-connect on boot & Wi-Fi", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Re-discover Plinth on boot and network changes without opening the app",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = settings.autoConnectOnBootAndWifi,
                            onCheckedChange = { viewModel.setAutoConnectOnBootAndWifi(it) }
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                viewModel.setMediaBridgeEnabled(!settings.mediaBridgeEnabled)
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = "Phone media bridge", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Mirror phone playback, progress, and artwork to Plinth",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = settings.mediaBridgeEnabled,
                            onCheckedChange = { viewModel.setMediaBridgeEnabled(it) }
                        )
                    }
                }
            }

            if (settings.autoConnectOnBootAndWifi || settings.mediaBridgeEnabled) {
                item(key = "auto_connect_permissions") {
                    BackgroundPermissionChecklist(
                        permissions = uiState.backgroundPermissions,
                        modifier = Modifier.animateItem(
                            fadeInSpec = fadeSpec,
                            placementSpec = itemPlacementSpec,
                            fadeOutSpec = fadeSpec
                        )
                    )
                }
            }

            item(key = "plinth_sync") {
                SettingsSection(
                    title = "Plinth Connection",
                    modifier = Modifier.animateItem(placementSpec = itemPlacementSpec)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Foreground status & alarm refresh",
                            style = MaterialTheme.typography.titleSmall
                        )
                        ButtonGroup(
                            overflowIndicator = { ButtonGroupDefaults.OverflowIndicator(it) },
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(10, 15, 30).forEach { sec ->
                                toggleableItem(
                                    checked = settings.plinthPollingSeconds == sec,
                                    label = "${sec}s",
                                    onCheckedChange = { viewModel.setPlinthPollingSeconds(sec) },
                                    weight = 1f
                                )
                            }
                        }

                        if (uiState.endpoint != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = uiState.endpoint!!.serviceName ?: uiState.endpoint!!.host,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Text(
                                        text = uiState.endpoint!!.baseUrl,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row {
                                    TextButton(onClick = { viewModel.clearSavedPlinthPin() }) {
                                        Text("Clear PIN")
                                    }
                                    TextButton(onClick = { viewModel.disconnectPlinth() }) {
                                        Text("Disconnect")
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = "No Plinth device paired yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item(key = "protocol") {
                SettingsSection(
                    title = "Plinth Protocol",
                    modifier = Modifier.animateItem(placementSpec = itemPlacementSpec)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Companion-only client",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Alarms run strictly on your Plinth desk clock. Finial communicates over HTTP/1.1 LAN REST, discovers clocks via _plinth-alarm._tcp., and bridges MediaSession metadata, artwork, and playback commands.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSection(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMediumEmphasized,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(modifier = Modifier.fillMaxWidth(), content = content)
        }
    }
}

@Composable
private fun SettingsNavRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
