package com.finial.clock.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.finial.clock.domain.PlinthMediaState
import com.finial.clock.media.ArtworkEncoder
import com.finial.clock.media.BackgroundPermissionHealth
import com.finial.clock.media.BackgroundPermissionHelper
import com.finial.clock.media.MediaBridgeStatus
import com.finial.clock.ui.components.BackgroundPermissionChecklist
import com.finial.clock.ui.theme.tabular
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MediaScreen(
    uiState: PlinthUiState,
    viewModel: PlinthViewModel,
    bottomOverlayClearance: Dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val itemPlacementSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val verticalSpatialSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntSize>()
    val effectsSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermissions()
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
                    Column {
                        Text(
                            text = "Media",
                            style = MaterialTheme.typography.headlineMediumEmphasized,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (uiState.endpoint != null) {
                            Text(
                                text = uiState.endpoint.serviceName ?: uiState.endpoint.host,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                actions = {
                    if (uiState.endpoint != null) {
                        IconButton(
                            onClick = { viewModel.refreshMedia() },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh media from Plinth"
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
            onRefresh = { viewModel.refreshMedia() },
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
                    bottom = bottomOverlayClearance + 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item(key = "media_sync_bar") {
                    AnimatedVisibility(
                        visible = uiState.isSyncing,
                        enter = fadeIn(effectsSpec) + expandVertically(verticalSpatialSpec),
                        exit = fadeOut(effectsSpec) + shrinkVertically(verticalSpatialSpec),
                        modifier = Modifier.animateItem(placementSpec = itemPlacementSpec)
                    ) {
                        LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }

                if (uiState.endpoint == null) {
                    item(key = "media_unpaired") {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem(placementSpec = itemPlacementSpec),
                            shape = MaterialTheme.shapes.extraLarge,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .background(
                                                color = MaterialTheme.colorScheme.secondaryContainer,
                                                shape = MaterialShapes.Cookie7Sided.toShape()
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.MusicNote,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = "No Plinth device connected",
                                            style = MaterialTheme.typography.titleMediumEmphasized
                                        )
                                        Text(
                                            text = "Pair a Plinth clock to control and mirror playback",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Button(
                                    onClick = { viewModel.openConnectionSheet() },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Router,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Connect to Plinth")
                                }
                            }
                        }
                    }
                } else {
                    if (uiState.connectionError != null) {
                        item(key = "media_conn_error") {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateItem(placementSpec = itemPlacementSpec),
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(imageVector = Icons.Rounded.WifiOff, contentDescription = null)
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = uiState.connectionError,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    TextButton(onClick = { viewModel.refreshNow() }) {
                                        Text("Retry")
                                    }
                                }
                            }
                        }
                    }

                    item(key = "now_playing_card") {
                        PlinthNowPlayingCard(
                            media = uiState.media,
                            elapsedRealtimeMillis = uiState.elapsedRealtimeMillis,
                            onCommand = { action, pos -> viewModel.sendMediaCommand(action, pos) },
                            onRefreshMedia = { viewModel.refreshMedia() },
                            onClearMedia = { viewModel.clearPlinthMedia() },
                            modifier = Modifier.animateItem(placementSpec = itemPlacementSpec)
                        )
                    }
                }

                item(key = "media_bridge_card") {
                    PhoneMediaBridgeCard(
                        enabled = uiState.settings.mediaBridgeEnabled,
                        hasNotificationAccess = uiState.backgroundPermissions.hasNotificationAccess,
                        bridgeStatus = uiState.bridgeStatus,
                        onToggleEnabled = { viewModel.setMediaBridgeEnabled(it) },
                        onOpenNotificationAccess = {
                            context.startActivity(
                                BackgroundPermissionHelper.notificationListenerSettingsIntent(context)
                            )
                        },
                        modifier = Modifier.animateItem(placementSpec = itemPlacementSpec)
                    )
                }

                item(key = "autostart_card") {
                    BackgroundAutostartCard(
                        autoConnectEnabled = uiState.settings.autoConnectOnBootAndWifi,
                        permissions = uiState.backgroundPermissions,
                        onToggleAutoConnect = { viewModel.setAutoConnectOnBootAndWifi(it) },
                        modifier = Modifier.animateItem(placementSpec = itemPlacementSpec)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun PlinthNowPlayingCard(
    media: PlinthMediaState?,
    elapsedRealtimeMillis: Long,
    onCommand: (String, Long?) -> Unit,
    onRefreshMedia: () -> Unit,
    onClearMedia: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeMedia = media?.takeIf { it.active }
    val spatialSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntSize>()
    val effectsSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()

    Card(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = spatialSpec),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    ) {
        AnimatedContent(
            targetState = activeMedia != null,
            transitionSpec = {
                fadeIn(effectsSpec) togetherWith fadeOut(effectsSpec)
            },
            label = "nowPlayingPresence"
        ) { hasActive ->
            if (!hasActive || activeMedia == null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .background(
                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                shape = MaterialShapes.Cookie7Sided.toShape()
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Text(
                        text = "Nothing playing on Plinth",
                        style = MaterialTheme.typography.titleMediumEmphasized
                    )
                    Text(
                        text = "Start audio on this phone when the media bridge is enabled, or play directly on Plinth.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FilledTonalButton(onClick = onRefreshMedia) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Check Plinth")
                    }
                }
            } else {
                ActiveMediaPlayerBody(
                    media = activeMedia,
                    elapsedRealtimeMillis = elapsedRealtimeMillis,
                    onCommand = onCommand,
                    onClearMedia = onClearMedia
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun ActiveMediaPlayerBody(
    media: PlinthMediaState,
    elapsedRealtimeMillis: Long,
    onCommand: (String, Long?) -> Unit,
    onClearMedia: () -> Unit
) {
    val trackMotionSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val fadeSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val artworkScale by animateFloatAsState(
        targetValue = if (media.isPlaying) 1.0f else 0.93f,
        animationSpec = MaterialTheme.motionScheme.slowSpatialSpec(),
        label = "artworkBreathScale"
    )

    val decodedArtwork = remember(media.title, media.artworkRevision, media.artworkBase64) {
        ArtworkEncoder.decodeBase64ToBitmap(media.artworkBase64)
    }

    val livePositionMillis = media.estimatedPositionMillis(elapsedRealtimeMillis)
    val liveFraction = if (media.durationMillis > 0L) {
        (livePositionMillis.toFloat() / media.durationMillis.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    var isScrubbing by remember(media.title, media.artist) { mutableStateOf(false) }
    val sliderState = remember(media.title, media.artist, media.durationMillis) {
        SliderState(value = liveFraction)
    }
    LaunchedEffect(liveFraction, isScrubbing) {
        if (!isScrubbing) {
            sliderState.value = liveFraction
        }
    }

    val displayedPosMillis = if (isScrubbing && media.durationMillis > 0L) {
        (sliderState.value * media.durationMillis).toLong()
    } else {
        livePositionMillis
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            AnimatedContent(
                targetState = Triple(media.title, media.artworkRevision, decodedArtwork != null),
                transitionSpec = {
                    fadeIn(fadeSpec) togetherWith fadeOut(fadeSpec)
                },
                label = "artworkTransition"
            ) { (_, _, hasBmp) ->
                val bmp = if (hasBmp) decodedArtwork else null
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Album artwork for ${media.title}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(92.dp)
                            .scale(artworkScale)
                            .clip(MaterialTheme.shapes.large)
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .scale(artworkScale)
                            .background(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = MaterialShapes.Cookie9Sided.toShape()
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Album,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }
            }

            AnimatedContent(
                targetState = Triple(media.title, media.artist, media.album),
                transitionSpec = {
                    (fadeIn(fadeSpec) + slideInVertically(trackMotionSpec) { it / 4 }) togetherWith
                        (fadeOut(fadeSpec) + slideOutVertically(trackMotionSpec) { -it / 4 })
                },
                modifier = Modifier.weight(1f),
                label = "trackMetadata"
            ) { (title, artist, album) ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = title.ifBlank { "Untitled track" },
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (artist.isNotBlank()) {
                        Text(
                            text = artist,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (media.sourceApp.isNotBlank()) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHighest
                            ) {
                                Text(
                                    text = media.sourceApp,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        if (album.isNotBlank()) {
                            Text(
                                text = album,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (media.durationMillis > 0L) {
                val sliderInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                Slider(
                    state = sliderState,
                    onValueChange = { fraction ->
                        isScrubbing = true
                        sliderState.value = fraction
                    },
                    onValueChangeFinished = {
                        val seekPos = (sliderState.value * media.durationMillis)
                            .toLong()
                            .coerceIn(0L, media.durationMillis)
                        isScrubbing = false
                        onCommand("seek", seekPos)
                    },
                    interactionSource = sliderInteraction,
                    thumb = {
                        SliderDefaults.Thumb(
                            interactionSource = sliderInteraction,
                            modifier = Modifier.height(28.dp)
                        )
                    },
                    track = { state ->
                        LinearWavyProgressIndicator(
                            progress = { state.coercedValueAsFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            amplitude = { if (media.isPlaying && !isScrubbing) 1f else 0f }
                        )
                    }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatMediaDuration(displayedPosMillis),
                        style = MaterialTheme.typography.labelMedium.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = formatMediaDuration(media.durationMillis),
                        style = MaterialTheme.typography.labelMedium.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LinearWavyProgressIndicator(
                    progress = { if (media.isPlaying) 0.5f else 0f },
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    amplitude = { if (media.isPlaying) 1f else 0f }
                )
                Text(
                    text = if (media.isPlaying) "Live · Playing" else "Paused",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            FilledTonalIconButton(
                onClick = { onCommand("previous", null) },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = "Previous track"
                )
            }

            ToggleButton(
                checked = media.isPlaying,
                onCheckedChange = { wantPlay ->
                    onCommand(if (wantPlay) "play" else "pause", null)
                },
                modifier = Modifier
                    .heightIn(min = 56.dp)
                    .width(128.dp),
                shapes = ToggleButtonShapes(
                    shape = CircleShape,
                    pressedShape = MaterialTheme.shapes.large,
                    checkedShape = MaterialTheme.shapes.extraLarge
                ),
                colors = ToggleButtonDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            ) {
                AnimatedContent(
                    targetState = media.isPlaying,
                    transitionSpec = {
                        fadeIn(fadeSpec) togetherWith fadeOut(fadeSpec)
                    },
                    label = "playPauseToggleContent"
                ) { playing ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (playing) "Pause" else "Play",
                            style = MaterialTheme.typography.labelLargeEmphasized
                        )
                    }
                }
            }

            FilledTonalIconButton(
                onClick = { onCommand("next", null) },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Next track"
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "State: ${media.state.replace('_', ' ')}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(onClick = onClearMedia) {
                Icon(
                    imageVector = Icons.Rounded.ClearAll,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Clear on Plinth")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PhoneMediaBridgeCard(
    enabled: Boolean,
    hasNotificationAccess: Boolean,
    bridgeStatus: MediaBridgeStatus,
    onToggleEnabled: (Boolean) -> Unit,
    onOpenNotificationAccess: () -> Unit,
    modifier: Modifier = Modifier
) {
    val spatialSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntSize>()
    val effectsSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = spatialSpec),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Phone to Plinth media bridge",
                        style = MaterialTheme.typography.titleMediumEmphasized
                    )
                    Text(
                        text = "Mirror phone playback and artwork to your desk clock and accept Plinth transport commands.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggleEnabled
                )
            }

            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                AnimatedContent(
                    targetState = Triple(enabled, hasNotificationAccess, bridgeStatus.activeLocalTrackTitle),
                    transitionSpec = {
                        fadeIn(effectsSpec) togetherWith fadeOut(effectsSpec)
                    },
                    label = "bridgeStatusBanner"
                ) { (bridgeOn, notifOk, localTitle) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = when {
                                !bridgeOn -> Icons.Rounded.MusicNote
                                !notifOk -> Icons.Rounded.NotificationsActive
                                bridgeStatus.isCommandLoopRunning -> Icons.Rounded.Sync
                                else -> Icons.Rounded.CheckCircle
                            },
                            contentDescription = null,
                            tint = if (bridgeOn && notifOk) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    !bridgeOn -> "Media bridge turned off"
                                    !notifOk -> "Notification access needed to read phone playback"
                                    localTitle != null -> "Mirroring: $localTitle"
                                    bridgeStatus.listenerConnected -> "Listening for active audio sessions on this phone"
                                    else -> "Ready once Notification Listener binds"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            val subText = buildList {
                                if (bridgeStatus.activeLocalSourceApp != null) {
                                    add(bridgeStatus.activeLocalSourceApp)
                                }
                                if (bridgeStatus.isCommandLoopRunning) {
                                    add("Plinth remote command loop active")
                                }
                                if (bridgeStatus.lastSyncError != null) {
                                    add(bridgeStatus.lastSyncError)
                                }
                            }.joinToString(" · ")
                            if (subText.isNotBlank()) {
                                Text(
                                    text = subText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = enabled && !hasNotificationAccess,
                enter = fadeIn(effectsSpec) + expandVertically(spatialSpec),
                exit = fadeOut(effectsSpec) + shrinkVertically(spatialSpec)
            ) {
                FilledTonalButton(
                    onClick = onOpenNotificationAccess,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Grant Notification Access")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BackgroundAutostartCard(
    autoConnectEnabled: Boolean,
    permissions: BackgroundPermissionHealth,
    onToggleAutoConnect: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Auto-connect & autostart",
                        style = MaterialTheme.typography.titleMediumEmphasized
                    )
                    Text(
                        text = "Automatically reconnect to Plinth after device boot and whenever Wi-Fi joins.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = autoConnectEnabled,
                    onCheckedChange = onToggleAutoConnect
                )
            }

            BackgroundPermissionChecklist(permissions = permissions)
        }
    }
}

private fun formatMediaDuration(millis: Long): String {
    val totalSeconds = (millis / 1_000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}
