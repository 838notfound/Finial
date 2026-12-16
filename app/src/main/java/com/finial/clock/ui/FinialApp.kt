package com.finial.clock.ui

import android.text.format.DateFormat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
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

private fun destinationIndex(route: String?): Int {
    return FinialDestination.entries.indexOfFirst { it.route == route }.coerceAtLeast(0)
}

private val FloatingBarClearance = 92.dp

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

    val bottomClearance = if (useRail) 0.dp else FloatingBarClearance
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

    val navSpatialSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val navFadeInSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val navFadeOutSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val fabScaleSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val fabFadeSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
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
                                        (fadeIn(fabFadeSpec) + scaleIn(fabScaleSpec, initialScale = 0.78f)) togetherWith
                                            (fadeOut(fabFadeSpec) + scaleOut(fabScaleSpec, targetScale = 0.78f))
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
                                icon = { Icon(dest.icon, contentDescription = dest.label) },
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
                        val forward = destinationIndex(targetState.destination.route) >=
                            destinationIndex(initialState.destination.route)
                        fadeIn(navFadeInSpec) + slideInHorizontally(navSpatialSpec) { width ->
                            if (forward) width / 5 else -width / 5
                        }
                    },
                    exitTransition = {
                        val forward = destinationIndex(targetState.destination.route) >=
                            destinationIndex(initialState.destination.route)
                        fadeOut(navFadeOutSpec) + slideOutHorizontally(navSpatialSpec) { width ->
                            if (forward) -width / 8 else width / 8
                        }
                    },
                    popEnterTransition = {
                        val forward = destinationIndex(targetState.destination.route) >=
                            destinationIndex(initialState.destination.route)
                        fadeIn(navFadeInSpec) + slideInHorizontally(navSpatialSpec) { width ->
                            if (forward) width / 5 else -width / 5
                        }
                    },
                    popExitTransition = {
                        val forward = destinationIndex(targetState.destination.route) >=
                            destinationIndex(initialState.destination.route)
                        fadeOut(navFadeOutSpec) + slideOutHorizontally(navSpatialSpec) { width ->
                            if (forward) -width / 8 else width / 8
                        }
                    }
                ) {
                    composable(FinialDestination.ALARMS.route) {
                        PlinthScreen(
                            uiState = plinthUiState,
                            viewModel = plinthViewModel,
                            bottomOverlayClearance = bottomClearance,
                            onOpenMediaTab = { navigateTo(FinialDestination.MEDIA.route) }
                        )
                    }
                    composable(FinialDestination.MEDIA.route) {
                        MediaScreen(
                            uiState = plinthUiState,
                            viewModel = plinthViewModel,
                            bottomOverlayClearance = bottomClearance
                        )
                    }
                    composable(FinialDestination.DEVICES.route) {
                        DevicesScreen(
                            uiState = plinthUiState,
                            viewModel = plinthViewModel,
                            bottomOverlayClearance = bottomClearance
                        )
                    }
                    composable(FinialDestination.SETTINGS.route) {
                        SettingsScreen(
                            bottomOverlayClearance = bottomClearance
                        )
                    }
                }
            }

            if (!useRail) {
                val spatialSpec = MaterialTheme.motionScheme.fastSpatialSpec<IntSize>()
                val effectsSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
                val pillShapes = ToggleButtonShapes(
                    shape = CircleShape,
                    pressedShape = MaterialTheme.shapes.large,
                    checkedShape = CircleShape
                )
                val pillColors = ToggleButtonDefaults.colors(
                    containerColor = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )

                HorizontalFloatingToolbar(
                    expanded = true,
                    floatingActionButton = {
                        FloatingToolbarDefaults.StandardFloatingActionButton(
                            onClick = onFabClick
                        ) {
                            AnimatedContent(
                                targetState = fabIcon to fabDescription,
                                transitionSpec = {
                                    (fadeIn(fabFadeSpec) + scaleIn(fabScaleSpec, initialScale = 0.78f)) togetherWith
                                        (fadeOut(fabFadeSpec) + scaleOut(fabScaleSpec, targetScale = 0.78f))
                                },
                                label = "floatingToolbarFabIcon"
                            ) { (icon, desc) ->
                                Icon(imageVector = icon, contentDescription = desc)
                            }
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 10.dp, vertical = 12.dp),
                    colors = FloatingToolbarDefaults.standardFloatingToolbarColors(
                        toolbarContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        toolbarContentColor = MaterialTheme.colorScheme.onSurface,
                        fabContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        fabContentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    contentPadding = PaddingValues(horizontal = 4.dp),
                    expandedShadowElevation = 6.dp
                ) {
                    FinialDestination.entries.forEach { dest ->
                        val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                        ToggleButton(
                            checked = selected,
                            onCheckedChange = { navigateTo(dest.route) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .widthIn(min = 48.dp),
                            shapes = pillShapes,
                            colors = pillColors,
                            contentPadding = PaddingValues(
                                horizontal = if (selected) 10.dp else 8.dp,
                                vertical = 10.dp
                            )
                        ) {
                            AnimatedVisibility(
                                visible = selected,
                                enter = fadeIn(effectsSpec) + expandHorizontally(spatialSpec),
                                exit = fadeOut(effectsSpec) + shrinkHorizontally(spatialSpec)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = dest.icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                }
                            }
                            Text(
                                text = dest.label,
                                style = if (selected) {
                                    MaterialTheme.typography.labelMediumEmphasized
                                } else {
                                    MaterialTheme.typography.labelMedium
                                },
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Clip
                            )
                        }
                    }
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
