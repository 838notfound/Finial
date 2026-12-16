package com.finial.clock.ui

import android.text.format.DateFormat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.finial.clock.ui.components.AlarmEditorSheet
import com.finial.clock.ui.components.PlinthConnectionSheet
import com.finial.clock.ui.components.PlinthPinDialog
import com.finial.clock.ui.screens.DevicesScreen
import com.finial.clock.ui.screens.MediaScreen
import com.finial.clock.ui.screens.PlinthScreen
import com.finial.clock.ui.screens.PlinthViewModel
import com.finial.clock.ui.screens.SettingsScreen

enum class FinialDestination(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    ALARMS("alarms", "Alarms", Icons.Rounded.Alarm),
    MEDIA("media", "Media", Icons.Rounded.MusicNote),
    DEVICES("devices", "Devices", Icons.Rounded.Devices),
    SETTINGS("settings", "Settings", Icons.Rounded.Settings)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FinialApp(
    widthSizeClass: WindowWidthSizeClass,
    modifier: Modifier = Modifier,
    plinthViewModel: PlinthViewModel = viewModel()
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val useRail = widthSizeClass != WindowWidthSizeClass.Compact
    val plinthUiState by plinthViewModel.uiState.collectAsStateWithLifecycle()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        plinthViewModel.onForegroundStarted()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        plinthViewModel.onForegroundStopped()
    }

    fun navigateTo(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val plinthUse24Hour = plinthUiState.status?.use24Hour ?: DateFormat.is24HourFormat(context)
    val isConnected = plinthUiState.endpoint != null
    val activeDestination = FinialDestination.entries.firstOrNull { dest ->
        currentDestination?.hierarchy?.any { it.route == dest.route } == true
    } ?: FinialDestination.ALARMS
    val activeMedia = plinthUiState.media?.takeIf { it.active }

    val (fabIcon, fabDescription, onFabClick) = when (activeDestination) {
        FinialDestination.ALARMS -> if (isConnected) {
            Triple(Icons.Rounded.Add, "New Plinth alarm") { plinthViewModel.openNewPlinthAlarmEditor() }
        } else {
            Triple(Icons.Rounded.Router, "Connect to Plinth") { plinthViewModel.openConnectionSheet() }
        }
        FinialDestination.MEDIA -> when {
            !isConnected -> Triple(Icons.Rounded.Router, "Connect to Plinth") {
                plinthViewModel.openConnectionSheet()
            }
            activeMedia != null && activeMedia.isPlaying -> Triple(Icons.Rounded.Pause, "Pause media") {
                plinthViewModel.sendMediaCommand("pause")
            }
            activeMedia != null -> Triple(Icons.Rounded.PlayArrow, "Play media") {
                plinthViewModel.sendMediaCommand("play")
            }
            else -> Triple(Icons.Rounded.Refresh, "Refresh media") {
                plinthViewModel.refreshMedia()
            }
        }
        FinialDestination.DEVICES -> Triple(Icons.Rounded.Refresh, "Rescan LAN") {
            plinthViewModel.startDiscovery()
        }
        FinialDestination.SETTINGS -> if (isConnected) {
            Triple(Icons.Rounded.Sync, "Sync Plinth") { plinthViewModel.refreshNow() }
        } else {
            Triple(Icons.Rounded.Router, "Connect to Plinth") { plinthViewModel.openConnectionSheet() }
        }
    }

    val navFadeInSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val navFadeOutSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val navScaleSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val fabScaleSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val fabFadeSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom),
        bottomBar = {
            if (!useRail) {
                ShortNavigationBar {
                    FinialDestination.entries.forEach { dest ->
                        val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                        ShortNavigationBarItem(
                            selected = selected,
                            onClick = { navigateTo(dest.route) },
                            icon = { Icon(dest.icon, contentDescription = null) },
                            label = {
                                Text(
                                    text = dest.label,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            if (!useRail) {
                FloatingActionButton(onClick = onFabClick) {
                    AnimatedContent(
                        targetState = fabIcon to fabDescription,
                        transitionSpec = {
                            (fadeIn(fabFadeSpec) + scaleIn(fabScaleSpec, initialScale = 0.82f)) togetherWith
                                (fadeOut(fabFadeSpec) + scaleOut(fabScaleSpec, targetScale = 0.82f))
                        },
                        label = "compactFabIcon"
                    ) { (icon, desc) ->
                        Icon(imageVector = icon, contentDescription = desc)
                    }
                }
            }
        }
    ) { scaffoldPadding ->
        val bottomContentPadding = scaffoldPadding.calculateBottomPadding()

        Row(modifier = Modifier.fillMaxSize()) {
            if (useRail) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    windowInsets = WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Vertical + WindowInsetsSides.Start
                    ),
                    header = {
                        FloatingActionButton(
                            onClick = onFabClick,
                            modifier = Modifier.padding(top = 8.dp, bottom = 12.dp)
                        ) {
                            AnimatedContent(
                                targetState = fabIcon to fabDescription,
                                transitionSpec = {
                                    (fadeIn(fabFadeSpec) + scaleIn(fabScaleSpec, initialScale = 0.82f)) togetherWith
                                        (fadeOut(fabFadeSpec) + scaleOut(fabScaleSpec, targetScale = 0.82f))
                                },
                                label = "railFabIcon"
                            ) { (icon, desc) ->
                                Icon(imageVector = icon, contentDescription = desc)
                            }
                        }
                    }
                ) {
                    FinialDestination.entries.forEach { dest ->
                        val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateTo(dest.route) },
                            icon = { Icon(dest.icon, contentDescription = null) },
                            label = { Text(dest.label) }
                        )
                    }
                }
            }

            NavHost(
                navController = navController,
                startDestination = FinialDestination.ALARMS.route,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize(),
                enterTransition = {
                    fadeIn(navFadeInSpec) + scaleIn(navScaleSpec, initialScale = 0.94f)
                },
                exitTransition = {
                    fadeOut(navFadeOutSpec)
                },
                popEnterTransition = {
                    fadeIn(navFadeInSpec) + scaleIn(navScaleSpec, initialScale = 0.94f)
                },
                popExitTransition = {
                    fadeOut(navFadeOutSpec)
                }
            ) {
                composable(FinialDestination.ALARMS.route) {
                    PlinthScreen(
                        uiState = plinthUiState,
                        viewModel = plinthViewModel,
                        contentBottomPadding = bottomContentPadding,
                        showFabClearance = !useRail,
                        onOpenMediaTab = { navigateTo(FinialDestination.MEDIA.route) }
                    )
                }
                composable(FinialDestination.MEDIA.route) {
                    MediaScreen(
                        uiState = plinthUiState,
                        viewModel = plinthViewModel,
                        contentBottomPadding = bottomContentPadding,
                        showFabClearance = !useRail
                    )
                }
                composable(FinialDestination.DEVICES.route) {
                    DevicesScreen(
                        uiState = plinthUiState,
                        viewModel = plinthViewModel,
                        contentBottomPadding = bottomContentPadding,
                        showFabClearance = !useRail
                    )
                }
                composable(FinialDestination.SETTINGS.route) {
                    SettingsScreen(
                        contentBottomPadding = bottomContentPadding,
                        showFabClearance = !useRail
                    )
                }
            }
        }
    }

    val editorData = plinthUiState.editorData
    if (editorData != null) {
        AlarmEditorSheet(
            initial = editorData,
            use24Hour = plinthUse24Hour,
            onDismissRequest = { plinthViewModel.dismissEditor() },
            onSave = { result -> plinthViewModel.saveFromEditor(result) },
            onDelete = plinthUiState.editingPlinthAlarmId?.let { id -> { plinthViewModel.deleteAlarm(id) } }
        )
    }

    if (plinthUiState.showConnectionSheet) {
        PlinthConnectionSheet(
            discoveredEndpoints = plinthUiState.discoveredEndpoints,
            activeEndpoint = plinthUiState.endpoint,
            isScanning = plinthUiState.isDiscovering,
            errorText = plinthUiState.manualEntryError,
            onSelectDiscovered = { plinthViewModel.selectDiscoveredEndpoint(it) },
            onConnectManual = { plinthViewModel.connectManual(it) },
            onRescan = { plinthViewModel.startDiscovery() },
            onDismissRequest = { plinthViewModel.dismissConnectionSheet() }
        )
    }

    if (plinthUiState.showPinDialog) {
        PlinthPinDialog(
            endpointLabel = plinthUiState.endpoint?.serviceName ?: plinthUiState.endpoint?.key ?: "Plinth",
            errorText = plinthUiState.pinError,
            onSubmitPin = { plinthViewModel.submitPin(it) },
            onDismiss = { plinthViewModel.dismissPinDialog() }
        )
    }
}
