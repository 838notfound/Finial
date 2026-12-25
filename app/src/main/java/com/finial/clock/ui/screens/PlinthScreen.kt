package com.finial.clock.ui.screens

import android.content.Intent
import android.text.format.DateFormat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.finial.clock.domain.NextAlarmCalculator
import com.finial.clock.domain.PlinthAlarm
import com.finial.clock.domain.PlinthEndpoint
import com.finial.clock.domain.PlinthStatus
import com.finial.clock.domain.PlinthStatusMedia
import com.finial.clock.ui.components.AlarmSkipDatesDialog
import com.finial.clock.ui.components.ConnectedOptionGroup
import com.finial.clock.ui.components.formatEpochParts
import com.finial.clock.ui.components.formatHourMinuteParts
import com.finial.clock.ui.theme.tabular
import java.time.Instant
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PlinthScreen(
    uiState: PlinthUiState,
    viewModel: PlinthViewModel,
    contentBottomPadding: Dp,
    showFabClearance: Boolean,
    onOpenMediaTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val itemPlacementSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val effectsSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()

    val plinthStatus = uiState.status
    val plinthUse24Hour = plinthStatus?.use24Hour ?: DateFormat.is24HourFormat(context)
    val plinthZone = plinthStatus?.timezone?.let {
        runCatching { ZoneId.of(it) }.getOrNull()
    } ?: ZoneId.systemDefault()
    var skipDialogAlarm by remember { mutableStateOf<PlinthAlarm?>(null) }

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
                    Column {
                        Text(
                            text = uiState.endpoint?.serviceName ?: "Plinth Alarms",
                            style = MaterialTheme.typography.headlineMediumEmphasized,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (uiState.endpoint != null) {
                            Text(
                                text = uiState.endpoint.baseUrl,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    if (uiState.endpoint != null) {
                        IconButton(
                            onClick = { viewModel.refreshNow() },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh from Plinth"
                            )
                        }
                        IconButton(
                            onClick = {
                                val uri = uiState.endpoint.baseUrl.toUri()
                                context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.OpenInBrowser,
                                contentDescription = "Open Plinth Web UI"
                            )
                        }
                    }
                },
                scrollBehavior = scrollBehavior
            )
        }
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = uiState.isSyncing,
            onRefresh = { viewModel.refreshNow() },
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = contentBottomPadding + if (showFabClearance) 88.dp else 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (uiState.isSyncing) {
                    item(key = "sync_bar") {
                        LinearWavyProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem(
                                    fadeInSpec = effectsSpec,
                                    placementSpec = itemPlacementSpec,
                                    fadeOutSpec = effectsSpec
                                )
                        )
                    }
                }

                if (uiState.endpoint == null) {
                    item(key = "unpaired") {
                        PlinthDiscoveryCard(
                            discovered = uiState.discoveredEndpoints,
                            isDiscovering = uiState.isDiscovering,
                            onSelect = { viewModel.selectDiscoveredEndpoint(it) },
                            onManualClick = { viewModel.openConnectionSheet() },
                            modifier = Modifier.animateItem(
                                fadeInSpec = effectsSpec,
                                placementSpec = itemPlacementSpec,
                                fadeOutSpec = effectsSpec
                            )
                        )
                    }
                } else {
                    if (uiState.connectionError != null) {
                        item(key = "conn_error") {
                            PlinthReachabilityBanner(
                                error = uiState.connectionError,
                                isStale = uiState.isOfflineStale,
                                onRetry = { viewModel.refreshNow() },
                                onEditEndpoint = { viewModel.openConnectionSheet() },
                                modifier = Modifier.animateItem(
                                    fadeInSpec = effectsSpec,
                                    placementSpec = itemPlacementSpec,
                                    fadeOutSpec = effectsSpec
                                )
                            )
                        }
                    }

                    if (plinthStatus != null) {
                        item(key = "plinth_hero") {
                            PlinthBedsideHeroCard(
                                status = plinthStatus,
                                elapsedRealtimeMillis = uiState.elapsedRealtimeMillis,
                                plinthZone = plinthZone,
                                use24Hour = plinthUse24Hour,
                                onDisconnect = { viewModel.disconnect() },
                                modifier = Modifier.animateItem(
                                    fadeInSpec = effectsSpec,
                                    placementSpec = itemPlacementSpec,
                                    fadeOutSpec = effectsSpec
                                )
                            )
                        }

                        val currentPage = uiState.timerSnapshot?.currentPage
                        if (currentPage != null) {
                            item(key = "plinth_display_page_switcher") {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .animateItem(
                                            fadeInSpec = effectsSpec,
                                            placementSpec = itemPlacementSpec,
                                            fadeOutSpec = effectsSpec
                                        ),
                                    shape = MaterialTheme.shapes.extraLarge,
                                    color = MaterialTheme.colorScheme.surfaceContainerLow
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "Plinth display page",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        ConnectedOptionGroup(
                                            options = listOf(
                                                "clock" to "Clock",
                                                "timer" to "Timer",
                                                "calendar" to "Calendar",
                                                "media" to "Media"
                                            ),
                                            selected = currentPage,
                                            onSelect = { pageKey ->
                                                if (currentPage != pageKey) {
                                                    viewModel.setPlinthDisplayPage(pageKey, wake = true)
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        val activeMedia = plinthStatus.media?.takeIf { it.active }
                        if (activeMedia != null) {
                            item(key = "plinth_media_strip") {
                                PlinthHeroMediaStrip(
                                    media = activeMedia,
                                    onClick = onOpenMediaTab,
                                    modifier = Modifier.animateItem(
                                        fadeInSpec = effectsSpec,
                                        placementSpec = itemPlacementSpec,
                                        fadeOutSpec = effectsSpec
                                    )
                                )
                            }
                        }
                    }

                    if (uiState.alarms.isEmpty() && !uiState.isSyncing) {
                        item(key = "plinth_empty") {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateItem(placementSpec = itemPlacementSpec),
                                shape = MaterialTheme.shapes.extraLarge,
                                color = MaterialTheme.colorScheme.surfaceContainerLow
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Schedule,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(32.dp)
                                    )
                                    Text(
                                        text = "No alarms on Plinth",
                                        style = MaterialTheme.typography.titleMediumEmphasized
                                    )
                                    Text(
                                        text = "Tap + to schedule a new alarm directly on your Plinth desk clock.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        items(
                            items = uiState.alarms,
                            key = { it.id }
                        ) { alarm ->
                            PlinthAlarmCard(
                                alarm = alarm,
                                status = plinthStatus,
                                elapsedRealtimeMillis = uiState.elapsedRealtimeMillis,
                                use24Hour = plinthUse24Hour,
                                onClick = { viewModel.openEditPlinthAlarmEditor(alarm) },
                                onToggle = { enabled -> viewModel.toggleAlarm(alarm.id, enabled) },
                                onEditSkipDates = { skipDialogAlarm = alarm },
                                onDelete = { viewModel.deleteAlarm(alarm.id) },
                                modifier = Modifier.animateItem(placementSpec = itemPlacementSpec)
                            )
                        }
                    }
                }
            }
        }
    }

    val targetSkipAlarm = skipDialogAlarm
    if (targetSkipAlarm != null) {
        val serverNow = plinthStatus?.estimatedServerNowMillis(uiState.elapsedRealtimeMillis)
            ?: System.currentTimeMillis()
        val nowZoned = Instant.ofEpochMilli(serverNow).atZone(plinthZone)
        val timeParts = formatHourMinuteParts(targetSkipAlarm.hour, targetSkipAlarm.minute, plinthUse24Hour)
        val timeText = "${timeParts.digits}${timeParts.amPm?.let { " $it" } ?: ""}"
        AlarmSkipDatesDialog(
            alarmLabel = targetSkipAlarm.displayLabel,
            alarmTimeText = timeText,
            daysMask = targetSkipAlarm.daysMask,
            today = nowZoned.toLocalDate(),
            alarmHour = targetSkipAlarm.hour,
            alarmMinute = targetSkipAlarm.minute,
            currentTime = nowZoned.toLocalTime(),
            initialSkippedDates = targetSkipAlarm.skippedDates,
            onDismissRequest = { skipDialogAlarm = null },
            onConfirm = { picked ->
                viewModel.updateAlarmSkippedDates(targetSkipAlarm.id, picked)
                skipDialogAlarm = null
            }
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PlinthDiscoveryCard(
    discovered: List<PlinthEndpoint>,
    isDiscovering: Boolean,
    onSelect: (PlinthEndpoint) -> Unit,
    onManualClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Connect to Plinth desk clock",
                        style = MaterialTheme.typography.titleLargeEmphasized
                    )
                    Text(
                        text = "Searching _plinth-alarm._tcp. on your Wi-Fi network",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (isDiscovering) {
                    LoadingIndicator(modifier = Modifier.size(32.dp))
                }
            }

            if (discovered.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    discovered.forEach { ep ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(ep) },
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Router,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ep.serviceName ?: "Plinth",
                                        style = MaterialTheme.typography.titleMediumEmphasized,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = ep.baseUrl,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                Text(
                                    text = "Connect",
                                    style = MaterialTheme.typography.labelLargeEmphasized,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }
            }

            Button(
                onClick = onManualClick,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Enter host:port manually")
            }
        }
    }
}

@Composable
private fun PlinthReachabilityBanner(
    error: String,
    isStale: Boolean,
    onRetry: () -> Unit,
    onEditEndpoint: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(imageVector = Icons.Rounded.WifiOff, contentDescription = null)
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = if (isStale) "Plinth unreachable · showing cached alarms" else "Sync error",
                    style = MaterialTheme.typography.titleSmall
                )
            }
            Text(
                text = error,
                style = MaterialTheme.typography.bodySmall
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = onRetry) {
                    Text("Retry")
                }
                TextButton(onClick = onEditEndpoint) {
                    Text("Change host:port")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PlinthBedsideHeroCard(
    status: PlinthStatus,
    elapsedRealtimeMillis: Long,
    plinthZone: ZoneId,
    use24Hour: Boolean,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val serverNow = status.estimatedServerNowMillis(elapsedRealtimeMillis)
    val clockParts = formatEpochParts(serverNow, plinthZone, use24Hour, includeSeconds = false)
    val badgeShape = MaterialShapes.Cookie7Sided.toShape()

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = badgeShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "${status.app} · API v${status.apiVersion}",
                            style = MaterialTheme.typography.labelLargeEmphasized
                        )
                        Text(
                            text = status.timezone,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                IconButton(
                    onClick = onDisconnect,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LinkOff,
                        contentDescription = "Disconnect from Plinth"
                    )
                }
            }

            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = clockParts.digits,
                    style = MaterialTheme.typography.displayMediumEmphasized.tabular()
                )
                if (clockParts.amPm != null) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = clockParts.amPm,
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }
            }

            val next = status.nextAlarm
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (next != null) {
                        val nextTime = formatEpochParts(next.triggerMillis, plinthZone, use24Hour)
                        val countdown = NextAlarmCalculator.formatCountdown(next.triggerMillis, serverNow)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (next.isSnooze) {
                                    "Bedside snooze $countdown"
                                } else {
                                    "Next on Plinth $countdown"
                                },
                                style = MaterialTheme.typography.titleSmall.tabular()
                            )
                            Text(
                                text = "${next.displayLabel} · ${nextTime.digits}${nextTime.amPm?.let { " $it" } ?: ""}",
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        Text(
                            text = "No alarms armed on Plinth",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }

            Text(
                text = "Defaults: ${status.defaultSnoozeMinutes}m snooze · Ramp ${if (status.defaultVolumeRamp) "on" else "off"}",
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PlinthHeroMediaStrip(
    media: PlinthStatusMedia,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val effectsSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AnimatedContent(
                targetState = media.isPlaying,
                transitionSpec = { fadeIn(effectsSpec) togetherWith fadeOut(effectsSpec) },
                label = "heroMediaIcon"
            ) { playing ->
                Icon(
                    imageVector = if (playing) Icons.Rounded.GraphicEq else Icons.Rounded.Pause,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = media.title.ifBlank { "Now playing" },
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (media.artist.isNotBlank()) {
                    Text(
                        text = media.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Text(
                text = "Media",
                style = MaterialTheme.typography.labelLargeEmphasized,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PlinthAlarmCard(
    alarm: PlinthAlarm,
    status: PlinthStatus?,
    elapsedRealtimeMillis: Long,
    use24Hour: Boolean,
    onClick: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onEditSkipDates: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor = animateColorAsState(
        targetValue = if (alarm.enabled) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "plinthAlarmBg"
    )
    val contentAlpha = animateFloatAsState(
        targetValue = if (alarm.enabled) 1f else 0.65f,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "plinthAlarmAlpha"
    )

    val timeParts = formatHourMinuteParts(alarm.hour, alarm.minute, use24Hour)
    val serverNow = status?.estimatedServerNowMillis(elapsedRealtimeMillis) ?: System.currentTimeMillis()
    val cardShape = MaterialTheme.shapes.extraLarge

    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                shape = cardShape
                clip = true
            }
            .drawBehind { drawRect(containerColor.value) }
            .clickable(onClick = onClick)
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .graphicsLayer { alpha = contentAlpha.value }
                    ) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = timeParts.digits,
                                style = MaterialTheme.typography.displaySmallEmphasized.tabular()
                            )
                            if (timeParts.amPm != null) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = timeParts.amPm,
                                    style = MaterialTheme.typography.titleMediumEmphasized,
                                    modifier = Modifier.padding(bottom = 6.dp)
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = alarm.displayLabel,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "· ${alarm.daysSummary}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Switch(
                        checked = alarm.enabled,
                        onCheckedChange = onToggle
                    )
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete Plinth alarm"
                        )
                    }
                }

                val hasSkipped = alarm.skippedSummary.isNotBlank() || alarm.skippedDates.isNotEmpty()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer { alpha = contentAlpha.value },
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = alarm.ringtoneDescription,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (alarm.nextTriggerMillis != null) {
                            Text(
                                text = "· ${NextAlarmCalculator.formatCountdown(alarm.nextTriggerMillis, serverNow)}",
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1
                            )
                        }
                    }
                    IconButton(
                        onClick = onEditSkipDates,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EventBusy,
                            contentDescription = "Skip or delay alarm dates",
                            tint = if (hasSkipped) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
                if (hasSkipped) {
                    val skipLabel = alarm.skippedSummary.ifBlank {
                        if (alarm.skippedDates.size == 1) alarm.skippedDates.first()
                        else "${alarm.skippedDates.size} dates"
                    }
                    Surface(
                        modifier = Modifier
                            .graphicsLayer { alpha = contentAlpha.value }
                            .clickable(onClick = onEditSkipDates),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.tertiaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.EventBusy,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                text = "Skipping: $skipLabel",
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
