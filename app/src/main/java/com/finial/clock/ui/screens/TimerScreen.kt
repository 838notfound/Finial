package com.finial.clock.ui.screens

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.finial.clock.data.plinth.PlinthPatchTimerSettingsRequest
import com.finial.clock.domain.PlinthPomodoroSegment
import com.finial.clock.domain.PlinthTimerSessionRecord
import com.finial.clock.domain.PlinthTimerSettings
import com.finial.clock.domain.formatCountdownMillis
import com.finial.clock.ui.theme.tabular
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TimerScreen(
    uiState: PlinthUiState,
    viewModel: PlinthViewModel,
    contentBottomPadding: Dp,
    showFabClearance: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val snackbarHostState = remember { SnackbarHostState() }
    val itemPlacementSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val fadeSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()

    val endpoint = uiState.endpoint
    val timer = uiState.timerSnapshot
    val sessions = uiState.timerSessions

    var selectedModeTab by remember { mutableStateOf("standard") }
    var hoursInput by remember { mutableStateOf("0") }
    var minutesInput by remember { mutableStateOf("15") }
    var secondsInput by remember { mutableStateOf("0") }
    var timerLabelInput by remember { mutableStateOf("") }

    var pomodoroTotalInput by remember { mutableStateOf("120") }
    var pomodoroLabelInput by remember { mutableStateOf("") }
    var draftTree by remember { mutableStateOf<List<PlinthPomodoroSegment>>(emptyList()) }
    var pendingExportJson by remember { mutableStateOf<String?>(null) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showCancelPomodoroConfirm by remember { mutableStateOf(false) }
    var localNowElapsed by remember { mutableStateOf(SystemClock.elapsedRealtime()) }

    val exportSessionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        val json = pendingExportJson
        pendingExportJson = null
        if (uri == null || json == null) return@rememberLauncherForActivityResult
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                writeUtf8Text(context, uri, json)
            }
            snackbarHostState.showSnackbar(
                if (saved.isSuccess) "Saved plinth-timer-sessions.json"
                else (saved.exceptionOrNull()?.message ?: "Failed to save session export")
            )
        }
    }

    LaunchedEffect(endpoint?.key) {
        if (endpoint != null) {
            viewModel.refreshTimerScreen()
        }
    }

    LaunchedEffect(timer?.savedPomodoroTree) {
        val saved = timer?.savedPomodoroTree
        if (!saved.isNullOrEmpty() && draftTree.isEmpty()) {
            draftTree = saved
        }
    }

    LaunchedEffect(timer?.status, timer?.syncedAtElapsedRealtimeMillis) {
        localNowElapsed = SystemClock.elapsedRealtime()
        if (timer?.status == "running") {
            while (isActive) {
                delay(250L)
                localNowElapsed = SystemClock.elapsedRealtime()
                if (timer.computeLiveRemainingMillis(localNowElapsed) <= 0L) {
                    viewModel.refreshTimer(silent = true)
                    delay(1_000L)
                }
            }
        }
    }

    LaunchedEffect(uiState.feedbackMessage) {
        val msg = uiState.feedbackMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearFeedbackMessage()
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets.safeDrawing.only(
            WindowInsetsSides.Top + WindowInsetsSides.Horizontal
        ),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Timers",
                            style = MaterialTheme.typography.headlineMediumEmphasized,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (endpoint != null) {
                            Text(
                                text = endpoint.serviceName ?: endpoint.host,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                actions = {
                    if (endpoint != null) {
                        IconButton(
                            onClick = { viewModel.refreshTimerScreen() },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh timer state"
                            )
                        }
                    }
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
        if (endpoint == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Rounded.Router,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "No Plinth desk clock connected",
                    style = MaterialTheme.typography.titleMediumEmphasized
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Connect to your Plinth desk clock to start countdown timers, plan Pomodoro sessions, and switch display pages.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(onClick = { viewModel.openConnectionSheet() }) {
                    Text("Connect to Plinth")
                }
            }
            return@Scaffold
        }

        PullToRefreshBox(
            isRefreshing = uiState.isTimerBusy,
            onRefresh = { viewModel.refreshTimerScreen() },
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
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (uiState.isTimerBusy) {
                    item(key = "timer_loading") {
                        LinearWavyProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem(
                                    fadeInSpec = fadeSpec,
                                    placementSpec = itemPlacementSpec,
                                    fadeOutSpec = fadeSpec
                                )
                        )
                    }
                }

                if (timer == null) {
                    item(key = "timer_initial_loader") {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem(placementSpec = itemPlacementSpec),
                            shape = MaterialTheme.shapes.extraLarge,
                            color = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                LoadingIndicator()
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "Loading Plinth timers",
                                        style = MaterialTheme.typography.titleMediumEmphasized
                                    )
                                    Text(
                                        text = "Checking /api/v1/timer on ${endpoint.host}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    return@LazyColumn
                }

                // Remote Plinth display page switcher
                item(key = "plinth_page_switcher") {
                    TimerSectionCard(
                        title = "Plinth display page",
                        modifier = Modifier.animateItem(placementSpec = itemPlacementSpec)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ButtonGroup(
                                overflowIndicator = { ButtonGroupDefaults.OverflowIndicator(it) },
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    "clock" to "Clock",
                                    "timer" to "Timer",
                                    "calendar" to "Calendar",
                                    "media" to "Media"
                                ).forEach { (pageKey, label) ->
                                    toggleableItem(
                                        checked = timer.currentPage == pageKey,
                                        label = label,
                                        onCheckedChange = {
                                            if (timer.currentPage != pageKey) {
                                                viewModel.setPlinthDisplayPage(pageKey, wake = true)
                                            }
                                        },
                                        weight = 1f
                                    )
                                }
                            }
                        }
                    }
                }

                // Hero active timer card
                item(key = "active_timer_hero") {
                    val liveRemaining = timer.computeLiveRemainingMillis(localNowElapsed)
                    val liveProgress = timer.computeLiveProgress(localNowElapsed)
                    val isRunning = timer.status == "running"
                    val isPaused = timer.status == "paused"
                    val isActive = isRunning || isPaused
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
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (isRunning) {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHighest
                                    }
                                ) {
                                    Text(
                                        text = when {
                                            timer.mode == "pomodoro" && timer.activeSegment != null ->
                                                "Pomodoro · ${timer.activeSegment.phase.replaceFirstChar { it.uppercase() }}"
                                            timer.mode == "pomodoro" -> "Pomodoro"
                                            else -> "Countdown"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isRunning) {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                    )
                                }
                                Text(
                                    text = timer.status.replaceFirstChar { it.uppercase() },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Box(contentAlignment = Alignment.Center) {
                                CircularWavyProgressIndicator(
                                    progress = { if (timer.totalDurationMillis > 0L) liveProgress else 0f },
                                    modifier = Modifier.size(184.dp),
                                    color = if (isRunning) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    amplitude = { if (isRunning) 0.35f else 0f }
                                )
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = formatCountdownMillis(liveRemaining),
                                        style = MaterialTheme.typography.displaySmallEmphasized.tabular(),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    val subText = when {
                                        timer.activeSegment != null && timer.activeTree.isNotEmpty() ->
                                            "${timer.activeSegment.label} (${timer.activeSegmentIndex + 1}/${timer.activeTree.size})"
                                        timer.label.isNotBlank() -> timer.label
                                        timer.status == "completed" && timer.lastCompletedLabel.isNotBlank() ->
                                            "Done: ${timer.lastCompletedLabel}"
                                        else -> "Ready"
                                    }
                                    Text(
                                        text = subText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            if (timer.mode == "pomodoro" && timer.activeFormula.isNotBlank()) {
                                Text(
                                    text = "Plan: ${timer.activeFormula}",
                                    style = MaterialTheme.typography.labelMedium.tabular(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (isActive) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            if (isRunning) viewModel.pauseTimer() else viewModel.resumeTimer()
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (isRunning) "Pause" else "Resume")
                                    }
                                    if (timer.mode == "pomodoro") {
                                        FilledTonalButton(
                                            onClick = { viewModel.skipTimer() },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.SkipNext,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Skip")
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            if (timer.mode == "pomodoro" && isActive) {
                                                showCancelPomodoroConfirm = true
                                            } else {
                                                viewModel.resetTimer()
                                            }
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Stop,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (timer.mode == "pomodoro") "Cancel" else "Reset")
                                    }
                                }
                            }
                        }
                    }
                }

                // Hide mode selector / new session creator while a timer or Pomodoro is active (matches Plinth v1.3.1)
                val isTimerOrPomodoroActive = timer.status == "running" || timer.status == "paused"
                if (!isTimerOrPomodoroActive) {
                    item(key = "timer_creator") {
                    TimerSectionCard(
                        title = "Start session",
                        modifier = Modifier.animateItem(placementSpec = itemPlacementSpec)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ButtonGroup(
                                overflowIndicator = { ButtonGroupDefaults.OverflowIndicator(it) },
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    "standard" to "Countdown",
                                    "pomodoro" to "Pomodoro"
                                ).forEach { (key, label) ->
                                    toggleableItem(
                                        checked = selectedModeTab == key,
                                        label = label,
                                        onCheckedChange = { selectedModeTab = key },
                                        weight = 1f
                                    )
                                }
                            }

                            if (selectedModeTab == "standard") {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(
                                        Triple(0, 5, "5m"),
                                        Triple(0, 10, "10m"),
                                        Triple(0, 15, "15m"),
                                        Triple(0, 25, "25m"),
                                        Triple(0, 30, "30m"),
                                        Triple(1, 0, "1h")
                                    ).forEach { (h, m, label) ->
                                        val selected = hoursInput == h.toString() &&
                                            minutesInput == m.toString() &&
                                            secondsInput == "0"
                                        ToggleButton(
                                            checked = selected,
                                            onCheckedChange = {
                                                hoursInput = h.toString()
                                                minutesInput = m.toString()
                                                secondsInput = "0"
                                            },
                                            modifier = Modifier.heightIn(min = 48.dp),
                                            colors = ToggleButtonDefaults.colors(
                                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                        ) {
                                            Text(label, maxLines = 1)
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = hoursInput,
                                        onValueChange = { hoursInput = it.filter(Char::isDigit).take(2) },
                                        label = { Text("Hrs") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = minutesInput,
                                        onValueChange = { minutesInput = it.filter(Char::isDigit).take(3) },
                                        label = { Text("Min") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = secondsInput,
                                        onValueChange = { secondsInput = it.filter(Char::isDigit).take(3) },
                                        label = { Text("Sec") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                OutlinedTextField(
                                    value = timerLabelInput,
                                    onValueChange = { timerLabelInput = it.take(80) },
                                    label = { Text("Label (optional)") },
                                    placeholder = { Text("Tea, laundry, focus...") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                val h = hoursInput.toIntOrNull() ?: 0
                                val m = minutesInput.toIntOrNull() ?: 0
                                val s = secondsInput.toIntOrNull() ?: 0
                                val canStart = (h * 3600L + m * 60L + s) > 0L
                                Button(
                                    onClick = {
                                        viewModel.startStandardTimer(
                                            hours = h,
                                            minutes = m,
                                            seconds = s,
                                            label = timerLabelInput.trim()
                                        )
                                    },
                                    enabled = canStart && !uiState.isTimerBusy,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Rounded.Timer, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Start countdown")
                                }
                            } else {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(30, 60, 90, 120, 130).forEach { mins ->
                                        ToggleButton(
                                            checked = pomodoroTotalInput == mins.toString(),
                                            onCheckedChange = { pomodoroTotalInput = mins.toString() },
                                            modifier = Modifier.heightIn(min = 48.dp),
                                            colors = ToggleButtonDefaults.colors(
                                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                        ) {
                                            Text("${mins}m", maxLines = 1)
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = pomodoroTotalInput,
                                        onValueChange = { pomodoroTotalInput = it.filter(Char::isDigit).take(3) },
                                        label = { Text("Total minutes") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier.weight(1f)
                                    )
                                    FilledTonalButton(
                                        onClick = {
                                            val mins = pomodoroTotalInput.toIntOrNull()?.coerceIn(1, 720) ?: 120
                                            viewModel.planPomodoro(mins) { plan ->
                                                draftTree = plan.segments
                                            }
                                        },
                                        enabled = (pomodoroTotalInput.toIntOrNull() ?: 0) in 1..720 && !uiState.isTimerBusy,
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("Auto-split")
                                    }
                                }

                                OutlinedTextField(
                                    value = pomodoroLabelInput,
                                    onValueChange = { pomodoroLabelInput = it.take(80) },
                                    label = { Text("Session label (optional)") },
                                    placeholder = { Text("Deep work, exam prep...") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                if (draftTree.isNotEmpty()) {
                                    val formula = draftTree.joinToString("-") { seg ->
                                        if (seg.phase == "break") "(${seg.durationMinutes})" else "${seg.durationMinutes}"
                                    }
                                    val totalMins = draftTree.sumOf { it.durationMinutes }
                                    Text(
                                        text = "Session tree ($totalMins min): $formula",
                                        style = MaterialTheme.typography.titleSmall.tabular(),
                                        color = MaterialTheme.colorScheme.primary
                                    )

                                    draftTree.forEachIndexed { index, seg ->
                                        PomodoroSegmentRow(
                                            segment = seg,
                                            canRemove = draftTree.size > 1,
                                            onTogglePhase = {
                                                val nextPhase = if (seg.phase == "break") "focus" else "break"
                                                val nextLabel = if (nextPhase == "break") "Break" else "Focus"
                                                draftTree = draftTree.toMutableList().apply {
                                                    set(index, seg.copy(phase = nextPhase, label = nextLabel))
                                                }
                                            },
                                            onDeltaMinutes = { delta ->
                                                val next = (seg.durationMinutes + delta).coerceIn(1, 240)
                                                draftTree = draftTree.toMutableList().apply {
                                                    set(index, seg.copy(durationMinutes = next))
                                                }
                                            },
                                            onRemove = {
                                                draftTree = draftTree.toMutableList().apply { removeAt(index) }
                                            }
                                        )
                                    }
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            val nextIdx = draftTree.size + 1
                                            draftTree = draftTree + PlinthPomodoroSegment(
                                                id = "seg_$nextIdx",
                                                phase = "focus",
                                                durationMinutes = 25,
                                                label = "Focus"
                                            )
                                        },
                                        enabled = draftTree.size < 48,
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Focus")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val nextIdx = draftTree.size + 1
                                            draftTree = draftTree + PlinthPomodoroSegment(
                                                id = "seg_$nextIdx",
                                                phase = "break",
                                                durationMinutes = 5,
                                                label = "Break"
                                            )
                                        },
                                        enabled = draftTree.size < 48,
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Break")
                                    }
                                    if (draftTree.isNotEmpty()) {
                                        FilledTonalButton(
                                            onClick = { viewModel.savePomodoroTree(draftTree) },
                                            enabled = !uiState.isTimerBusy,
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Text("Save tree")
                                        }
                                    }
                                }

                                Button(
                                    onClick = {
                                        if (draftTree.isNotEmpty()) {
                                            viewModel.startPomodoro(
                                                segments = draftTree,
                                                label = pomodoroLabelInput.trim()
                                            )
                                        } else {
                                            val mins = pomodoroTotalInput.toIntOrNull()?.coerceIn(1, 720) ?: 120
                                            viewModel.startPomodoro(
                                                totalMinutes = mins,
                                                label = pomodoroLabelInput.trim()
                                            )
                                        }
                                    },
                                    enabled = !uiState.isTimerBusy,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Start Pomodoro")
                                }
                            }
                        }
                    }
                }
                }

                // Timer & Pomodoro Settings
                item(key = "timer_settings") {
                    TimerSettingsCard(
                        settings = timer.settings,
                        onPatch = { req -> viewModel.patchTimerSettings(req) },
                        modifier = Modifier.animateItem(placementSpec = itemPlacementSpec)
                    )
                }

                // Session history header + export/clear (no statistics UI)
                item(key = "timer_sessions_header") {
                    TimerSectionCard(
                        title = "Session log",
                        modifier = Modifier.animateItem(placementSpec = itemPlacementSpec)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "${sessions?.count ?: timer.sessionCount} recorded sessions in unified plinth-timer-sessions.json",
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        viewModel.exportTimerSessions { rawJson ->
                                            pendingExportJson = rawJson
                                            exportSessionsLauncher.launch("plinth-timer-sessions.json")
                                        }
                                    },
                                    enabled = !uiState.isTimerBusy,
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Export JSON")
                                }
                                OutlinedButton(
                                    onClick = { showClearConfirm = true },
                                    enabled = (sessions?.count ?: timer.sessionCount) > 0 && !uiState.isTimerBusy,
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Clear log")
                                }
                            }
                        }
                    }
                }

                val recentSessions = sessions?.sessions?.asReversed()?.take(20).orEmpty()
                items(
                    items = recentSessions,
                    key = { rec -> "ts_${rec.id}_${rec.endedAtMillis}" }
                ) { rec ->
                    TimerSessionRecordRow(
                        record = rec,
                        modifier = Modifier.animateItem(placementSpec = itemPlacementSpec)
                    )
                }
            }
        }
    }

    if (showCancelPomodoroConfirm) {
        AlertDialog(
            onDismissRequest = { showCancelPomodoroConfirm = false },
            title = { Text("Cancel active Pomodoro?") },
            text = {
                Text("Progress and pauses so far will still be saved to plinth-timer-sessions.json.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCancelPomodoroConfirm = false
                        viewModel.resetTimer()
                    }
                ) {
                    Text("Cancel session")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCancelPomodoroConfirm = false }) {
                    Text("Keep running")
                }
            }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear session log?") },
            text = {
                Text("This permanently deletes all saved timer and Pomodoro session history on your Plinth desk clock.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearConfirm = false
                        viewModel.clearTimerSessions()
                    }
                ) {
                    Text("Clear")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun TimerSectionCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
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
            content()
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PomodoroSegmentRow(
    segment: PlinthPomodoroSegment,
    canRemove: Boolean,
    onTogglePhase: () -> Unit,
    onDeltaMinutes: (Int) -> Unit,
    onRemove: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ToggleButton(
                checked = segment.phase == "focus",
                onCheckedChange = { onTogglePhase() },
                modifier = Modifier.heightIn(min = 48.dp),
                colors = ToggleButtonDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            ) {
                Text(if (segment.phase == "break") "Break" else "Focus", maxLines = 1)
            }
            Spacer(modifier = Modifier.weight(1f))
            IconButton(
                onClick = { onDeltaMinutes(-5) },
                enabled = segment.durationMinutes > 1,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(Icons.Rounded.Remove, contentDescription = "Decrease duration")
            }
            Text(
                text = "${segment.durationMinutes}m",
                style = MaterialTheme.typography.titleSmallEmphasized.tabular(),
                color = MaterialTheme.colorScheme.onSurface
            )
            IconButton(
                onClick = { onDeltaMinutes(5) },
                enabled = segment.durationMinutes < 240,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Increase duration")
            }
            IconButton(
                onClick = onRemove,
                enabled = canRemove,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "Remove segment",
                    tint = if (canRemove) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.outline
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TimerSettingsCard(
    settings: PlinthTimerSettings,
    onPatch: (PlinthPatchTimerSettingsRequest) -> Unit,
    modifier: Modifier = Modifier
) {
    TimerSectionCard(title = "Timer behavior & volume", modifier = modifier) {
        Column(modifier = Modifier.fillMaxWidth()) {
            TimerPercentSlider(
                label = "Timer chime volume",
                currentValue = settings.timerVolumePercent,
                onCommit = { v -> onPatch(PlinthPatchTimerSettingsRequest(timerVolumePercent = v)) }
            )
            TimerPercentSlider(
                label = "Pomodoro chime volume",
                currentValue = settings.pomodoroVolumePercent,
                onCommit = { v -> onPatch(PlinthPatchTimerSettingsRequest(pomodoroVolumePercent = v)) }
            )
            TimerToggleRow(
                title = "Switch Plinth screen on start",
                subtitle = "Open the Timer page on Plinth when started remotely",
                checked = settings.autoSwitchOnRemoteStart,
                onCheckedChange = { onPatch(PlinthPatchTimerSettingsRequest(autoSwitchOnRemoteStart = it)) }
            )
            TimerToggleRow(
                title = "Pause timer when alarm rings",
                subtitle = "Keep timer paused instead of continuing silently behind an alarm",
                checked = settings.pauseOnAlarm,
                onCheckedChange = { onPatch(PlinthPatchTimerSettingsRequest(pauseOnAlarm = it)) }
            )
            TimerToggleRow(
                title = "Auto-start Pomodoro breaks",
                subtitle = "Begin break countdown automatically after each focus block",
                checked = settings.autoStartPomodoroBreaks,
                onCheckedChange = { onPatch(PlinthPatchTimerSettingsRequest(autoStartPomodoroBreaks = it)) }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TimerPercentSlider(
    label: String,
    currentValue: Int,
    onCommit: (Int) -> Unit
) {
    val span = 95f // 5..100
    var isDragging by remember { mutableStateOf(false) }
    var draftVal by remember { mutableIntStateOf(currentValue.coerceIn(5, 100)) }
    val sliderState = remember { SliderState(value = ((currentValue.coerceIn(5, 100) - 5) / span)) }

    LaunchedEffect(currentValue, isDragging) {
        if (!isDragging) {
            val clamped = currentValue.coerceIn(5, 100)
            draftVal = clamped
            sliderState.value = (clamped - 5) / span
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = label, style = MaterialTheme.typography.titleSmall)
            Text(
                text = "${draftVal}%",
                style = MaterialTheme.typography.titleSmallEmphasized.tabular(),
                color = MaterialTheme.colorScheme.primary
            )
        }
        val interaction = remember { MutableInteractionSource() }
        Slider(
            state = sliderState,
            onValueChange = { frac ->
                isDragging = true
                sliderState.value = frac
                draftVal = (5 + (frac * span).roundToInt()).coerceIn(5, 100)
            },
            onValueChangeFinished = {
                isDragging = false
                if (draftVal != currentValue) {
                    onCommit(draftVal)
                }
            },
            interactionSource = interaction,
            thumb = {
                SliderDefaults.Thumb(
                    interactionSource = interaction,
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
                    amplitude = { 0f }
                )
            }
        )
    }
}

@Composable
private fun TimerToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun TimerSessionRecordRow(
    record: PlinthTimerSessionRecord,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = record.label.ifBlank {
                        record.phase.replaceFirstChar { it.uppercase() }
                    },
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val locale = LocalLocale.current.platformLocale
                val ts = if (record.endedAtMillis > 0L) {
                    val zdt = Instant.ofEpochMilli(record.endedAtMillis).atZone(ZoneId.systemDefault())
                    DateTimeFormatter.ofPattern("MMM d, HH:mm", locale).format(zdt)
                } else {
                    ""
                }
                Text(
                    text = buildString {
                        append(record.kind.replaceFirstChar { it.uppercase() })
                        append(" · ")
                        append(record.outcome.ifBlank { "recorded" })
                        if (record.skipped && record.skippedAtSeconds != null) {
                            append(" at ${record.skippedAtSeconds}s")
                        }
                        if (record.pauseCount > 0) {
                            append(" · ${record.pauseCount} pause${if (record.pauseCount == 1) "" else "s"} (${record.totalPausedSeconds}s)")
                        }
                        if (ts.isNotBlank()) append(" · $ts")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "${record.actualDurationSeconds / 60}m / ${record.plannedDurationSeconds / 60}m",
                style = MaterialTheme.typography.labelLargeEmphasized.tabular(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun writeUtf8Text(context: Context, uri: Uri, text: String): Result<Unit> = runCatching {
    context.contentResolver.openOutputStream(uri)?.use { out ->
        out.write(text.toByteArray(Charsets.UTF_8))
    } ?: error("Unable to open destination file")
}
