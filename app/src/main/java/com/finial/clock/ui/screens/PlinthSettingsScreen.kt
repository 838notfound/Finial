package com.finial.clock.ui.screens

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.DeveloperMode
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RoundedCorner
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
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
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.finial.clock.data.plinth.PlinthPatchAlarmDefaultsSettings
import com.finial.clock.data.plinth.PlinthPatchAmbientSettings
import com.finial.clock.data.plinth.PlinthPatchClockSettings
import com.finial.clock.data.plinth.PlinthPatchLightBlackoutSettings
import com.finial.clock.data.plinth.PlinthPatchRootSettings
import com.finial.clock.data.plinth.PlinthPatchSettingsRequest
import com.finial.clock.data.plinth.PlinthPatchWebServerSettings
import com.finial.clock.domain.AmbientLightScale
import com.finial.clock.domain.ClockVariableFontSpec
import com.finial.clock.domain.DaysMask
import com.finial.clock.domain.PlinthAmbientLightReading
import com.finial.clock.domain.PlinthConfigImportResult
import com.finial.clock.domain.PlinthFontAxisSpec
import com.finial.clock.domain.PlinthLightBlackoutSettings
import com.finial.clock.ui.components.ConnectedOptionGroup
import com.finial.clock.ui.components.WrappingOptionGroup
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.finial.clock.ui.components.WeekdaySelector
import com.finial.clock.ui.components.formatHourMinuteParts
import com.finial.clock.ui.theme.tabular
import kotlin.math.roundToInt

private enum class AmbientTimeTarget {
    START,
    END
}

private val CLOCK_FONT_OPTIONS = listOf(
    "default" to "Roboto (Default)",
    "google_sans_flex" to "Google Sans Flex",
    "montserrat" to "Montserrat",
    "barlow_condensed" to "Barlow Condensed",
    "roboto_mono" to "Roboto Mono",
    "rubik" to "Rubik",
    "roboto_slab" to "Roboto Slab",
    "space_grotesk" to "Space Grotesk",
    "inter" to "Inter"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PlinthSettingsScreen(
    uiState: PlinthUiState,
    viewModel: PlinthViewModel,
    onOpenAlarmSounds: () -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val snackbarHostState = remember { SnackbarHostState() }
    val itemPlacementSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val fadeSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()

    var ambientPickerTarget by remember { mutableStateOf<AmbientTimeTarget?>(null) }
    var showPortDialog by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var showSysfsDialog by remember { mutableStateOf(false) }
    var showDisableServerConfirm by remember { mutableStateOf(false) }
    var liveLightWatchEnabled by remember { mutableStateOf(false) }

    var exportIncludeSettings by remember { mutableStateOf(true) }
    var exportIncludeAlarms by remember { mutableStateOf(true) }
    var exportIncludeCalendar by remember { mutableStateOf(true) }
    var importAlarmMode by remember { mutableStateOf("replace") }
    var importSyncCalendar by remember { mutableStateOf(true) }
    var pendingConfigExport by remember { mutableStateOf<String?>(null) }

    val exportConfigLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri: Uri? ->
        val raw = pendingConfigExport
        pendingConfigExport = null
        if (uri == null || raw == null) return@rememberLauncherForActivityResult
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(raw.toByteArray(Charsets.UTF_8))
                    } ?: error("Unable to open destination file")
                }
            }
            snackbarHostState.showSnackbar(
                if (res.isSuccess) "Saved .plconf backup"
                else (res.exceptionOrNull()?.message ?: "Failed to save .plconf backup")
            )
        }
    }

    val importConfigLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val readRes = withContext(Dispatchers.IO) {
                readPlconfDocument(context, uri)
            }
            readRes.onSuccess { jsonText ->
                viewModel.importConfigBackup(
                    rawJson = jsonText,
                    mode = importAlarmMode,
                    syncCalendar = importSyncCalendar
                )
            }.onFailure { err ->
                snackbarHostState.showSnackbar(err.message ?: "Unable to read .plconf file")
            }
        }
    }

    LaunchedEffect(uiState.endpoint?.key) {
        if (uiState.endpoint != null) {
            viewModel.refreshDeviceSettings()
            viewModel.refreshAmbientLight(silent = true)
        } else {
            liveLightWatchEnabled = false
        }
    }

    LaunchedEffect(liveLightWatchEnabled, uiState.endpoint?.key) {
        if (liveLightWatchEnabled && uiState.endpoint != null) {
            while (isActive) {
                viewModel.refreshAmbientLight(silent = true)
                delay(1_500L)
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

    val endpoint = uiState.endpoint
    val deviceSettings = uiState.deviceSettings
    val status = uiState.status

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
                            text = "Plinth device settings",
                            style = MaterialTheme.typography.headlineMediumEmphasized,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitle = buildList {
                            endpoint?.serviceName?.takeIf { it.isNotBlank() }?.let { add(it) }
                            status?.appVersion?.takeIf { it.isNotBlank() }?.let { add("v$it") }
                            status?.timezone?.takeIf { it.isNotBlank() }?.let { add(it) }
                        }.joinToString(" · ")
                        if (subtitle.isNotBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    if (endpoint != null) {
                        IconButton(
                            onClick = {
                                viewModel.refreshDeviceSettings()
                                viewModel.refreshAmbientLight(silent = true)
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh device settings"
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
                modifier = Modifier.navigationBarsPadding()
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
                    text = "Pair a Plinth clock from the Devices tab to manage its clock, ambient mode, alarms, and hardware settings.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            return@Scaffold
        }

        PullToRefreshBox(
            isRefreshing = uiState.isSyncing,
            onRefresh = {
                viewModel.refreshDeviceSettings()
                viewModel.refreshAmbientLight(silent = true)
            },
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
                    bottom = 32.dp
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (uiState.isSyncing) {
                    item(key = "settings_loading") {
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

                if (deviceSettings == null) {
                    item(key = "settings_empty_loading") {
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
                                        text = "Loading Plinth settings",
                                        style = MaterialTheme.typography.titleMediumEmphasized
                                    )
                                    Text(
                                        text = "Fetching /api/v1/settings from ${endpoint.host}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    return@LazyColumn
                }

                val clock = deviceSettings.clock
                val ambient = deviceSettings.ambient
                val lightBlackout = deviceSettings.lightBlackout
                val alarms = deviceSettings.alarms
                val webServer = deviceSettings.webServer
                val root = deviceSettings.root
                val storage = deviceSettings.storage

                item(key = "plinth_clock_display") {
                    PlinthSectionCard(
                        title = "Clock & display",
                        modifier = Modifier.animateItem(placementSpec = itemPlacementSpec)
                    ) {
                        SettingsToggleRow(
                            title = "24-hour clock",
                            subtitle = "Format desk clock and alarm times in 24-hour time",
                            checked = clock.use24Hour,
                            onCheckedChange = { checked ->
                                viewModel.patchDeviceSettings(
                                    PlinthPatchSettingsRequest(
                                        clock = PlinthPatchClockSettings(use24Hour = checked)
                                    )
                                )
                            }
                        )
                        SettingsToggleRow(
                            title = "Show seconds",
                            subtitle = "Display live seconds on Plinth's main clock face",
                            checked = clock.showSeconds,
                            onCheckedChange = { checked ->
                                viewModel.patchDeviceSettings(
                                    PlinthPatchSettingsRequest(
                                        clock = PlinthPatchClockSettings(showSeconds = checked)
                                    )
                                )
                            }
                        )
                        SettingsToggleRow(
                            title = "Burn-in pixel shift",
                            subtitle = "Slowly shift OLED elements on the desk display",
                            checked = clock.burnInShift,
                            onCheckedChange = { checked ->
                                viewModel.patchDeviceSettings(
                                    PlinthPatchSettingsRequest(
                                        clock = PlinthPatchClockSettings(burnInShift = checked)
                                    )
                                )
                            }
                        )

                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Accent color",
                                style = MaterialTheme.typography.titleSmall
                            )
                            WrappingOptionGroup(
                                options = listOf(
                                    "teal" to "Teal",
                                    "amber" to "Amber",
                                    "blue_grey" to "Blue grey",
                                    "red" to "Red"
                                ),
                                selected = clock.accentColor,
                                onSelect = { key ->
                                    if (clock.accentColor != key) {
                                        viewModel.patchDeviceSettings(
                                            PlinthPatchSettingsRequest(
                                                clock = PlinthPatchClockSettings(accentColor = key)
                                            )
                                        )
                                    }
                                }
                            )
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Clock font",
                                style = MaterialTheme.typography.titleSmall
                            )
                            WrappingOptionGroup(
                                options = CLOCK_FONT_OPTIONS,
                                selected = clock.clockFont,
                                onSelect = { key ->
                                    if (clock.clockFont != key) {
                                        viewModel.patchDeviceSettings(
                                            PlinthPatchSettingsRequest(
                                                clock = PlinthPatchClockSettings(clockFont = key)
                                            )
                                        )
                                    }
                                }
                            )
                            VariableFontAxesPanel(
                                fontKey = clock.clockFont,
                                axes = clock.axesFor(clock.clockFont),
                                currentOverrides = clock.fontAxes[clock.clockFont].orEmpty(),
                                onUpdateAxis = { tag, value ->
                                    val updatedFontMap = LinkedHashMap<String, Float>(
                                        clock.fontAxes[clock.clockFont].orEmpty()
                                    )
                                    updatedFontMap[tag] = value
                                    viewModel.patchDeviceSettings(
                                        PlinthPatchSettingsRequest(
                                            clock = PlinthPatchClockSettings(
                                                fontAxes = mapOf(clock.clockFont to updatedFontMap)
                                            )
                                        )
                                    )
                                },
                                onResetAxes = {
                                    val defaults = ClockVariableFontSpec.defaultValuesFor(
                                        clock.axesFor(clock.clockFont)
                                    )
                                    if (defaults.isNotEmpty()) {
                                        viewModel.patchDeviceSettings(
                                            PlinthPatchSettingsRequest(
                                                clock = PlinthPatchClockSettings(
                                                    fontAxes = mapOf(clock.clockFont to defaults)
                                                )
                                            )
                                        )
                                    }
                                }
                            )
                        }

                        SettingsToggleRow(
                            title = "Apply clock font to day & date",
                            subtitle = "Also use the selected clock font for day of week and date",
                            checked = clock.applyFontToDate,
                            onCheckedChange = { checked ->
                                viewModel.patchDeviceSettings(
                                    PlinthPatchSettingsRequest(
                                        clock = PlinthPatchClockSettings(applyFontToDate = checked)
                                    )
                                )
                            }
                        )

                        SettingsToggleRow(
                            title = "Use system auto-brightness",
                            subtitle = "Follow Android auto-brightness without affecting room-light auto-blackout",
                            checked = clock.autoBrightness,
                            onCheckedChange = { checked ->
                                viewModel.patchDeviceSettings(
                                    PlinthPatchSettingsRequest(
                                        clock = PlinthPatchClockSettings(autoBrightness = checked)
                                    )
                                )
                            }
                        )

                        SteppedPercentSlider(
                            label = "Desk brightness",
                            currentValue = clock.deskBrightness,
                            minValue = 1,
                            maxValue = 100,
                            unitSuffix = "%",
                            enabled = !clock.autoBrightness,
                            onCommitValue = { target ->
                                viewModel.patchDeviceSettings(
                                    PlinthPatchSettingsRequest(
                                        clock = PlinthPatchClockSettings(deskBrightness = target)
                                    )
                                )
                            }
                        )

                        SettingsToggleRow(
                            title = "Prioritize Media page when playing",
                            subtitle = "Place Media beside Clock during active playback and move Calendar further",
                            checked = clock.mediaPrioritizePage,
                            onCheckedChange = { checked ->
                                viewModel.patchDeviceSettings(
                                    PlinthPatchSettingsRequest(
                                        clock = PlinthPatchClockSettings(mediaPrioritizePage = checked)
                                    )
                                )
                            }
                        )

                        SettingsToggleRow(
                            title = "Slightly rounded corners",
                            subtitle = "Soften sharp card, button, and highlight corners on Plinth",
                            checked = clock.roundedCorners,
                            onCheckedChange = { checked ->
                                viewModel.patchDeviceSettings(
                                    PlinthPatchSettingsRequest(
                                        clock = PlinthPatchClockSettings(roundedCorners = checked)
                                    )
                                )
                            }
                        )

                        SteppedPercentSlider(
                            label = "Corner rounding",
                            currentValue = clock.cornerRadiusDp,
                            minValue = 2,
                            maxValue = 12,
                            unitSuffix = "dp",
                            enabled = clock.roundedCorners,
                            onCommitValue = { target ->
                                viewModel.patchDeviceSettings(
                                    PlinthPatchSettingsRequest(
                                        clock = PlinthPatchClockSettings(cornerRadiusDp = target)
                                    )
                                )
                            }
                        )
                    }
                }

                item(key = "plinth_ambient_mode") {
                    PlinthSectionCard(
                        title = "Ambient night mode",
                        modifier = Modifier.animateItem(placementSpec = itemPlacementSpec)
                    ) {
                        SettingsToggleRow(
                            title = "Enable ambient schedule",
                            subtitle = "Dim or black out the desk display overnight on selected days",
                            checked = ambient.enabled,
                            onCheckedChange = { checked ->
                                viewModel.patchDeviceSettings(
                                    PlinthPatchSettingsRequest(
                                        ambient = PlinthPatchAmbientSettings(enabled = checked)
                                    )
                                )
                            }
                        )

                        val startParts = formatHourMinuteParts(
                            hour = ambient.startMinutes / 60,
                            minute = ambient.startMinutes % 60,
                            use24Hour = clock.use24Hour
                        )
                        val endParts = formatHourMinuteParts(
                            hour = ambient.endMinutes / 60,
                            minute = ambient.endMinutes % 60,
                            use24Hour = clock.use24Hour
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { ambientPickerTarget = AmbientTimeTarget.START },
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.surfaceContainer
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "Starts",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = listOfNotNull(startParts.digits, startParts.amPm).joinToString(" "),
                                        style = MaterialTheme.typography.titleMediumEmphasized.tabular()
                                    )
                                }
                            }
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { ambientPickerTarget = AmbientTimeTarget.END },
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.surfaceContainer
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "Ends",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = listOfNotNull(endParts.digits, endParts.amPm).joinToString(" "),
                                        style = MaterialTheme.typography.titleMediumEmphasized.tabular()
                                    )
                                }
                            }
                        }

                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Active nights",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = DaysMask.formatSummary(ambient.daysMask),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            WeekdaySelector(
                                daysMask = ambient.daysMask,
                                onDaysMaskChange = { mask ->
                                    viewModel.patchDeviceSettings(
                                        PlinthPatchSettingsRequest(
                                            ambient = PlinthPatchAmbientSettings(
                                                daysMask = mask,
                                                days = DaysMask.toDaysList(mask)
                                            )
                                        )
                                    )
                                }
                            )
                        }

                        SteppedPercentSlider(
                            label = "Tap-to-wake duration",
                            currentValue = ambient.wakeSeconds,
                            minValue = 3,
                            maxValue = 30,
                            unitSuffix = "s",
                            onCommitValue = { target ->
                                viewModel.patchDeviceSettings(
                                    PlinthPatchSettingsRequest(
                                        ambient = PlinthPatchAmbientSettings(wakeSeconds = target)
                                    )
                                )
                            }
                        )

                        SteppedPercentSlider(
                            label = "Wake brightness",
                            currentValue = ambient.wakeBrightness,
                            minValue = 1,
                            maxValue = 50,
                            unitSuffix = "%",
                            onCommitValue = { target ->
                                viewModel.patchDeviceSettings(
                                    PlinthPatchSettingsRequest(
                                        ambient = PlinthPatchAmbientSettings(wakeBrightness = target)
                                    )
                                )
                            }
                        )

                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Non-root screen behavior",
                                style = MaterialTheme.typography.titleSmall
                            )
                            ConnectedOptionGroup(
                                options = listOf(
                                    "black_screen" to "Black screen",
                                    "display_sleep" to "Display sleep"
                                ),
                                selected = ambient.nonRootBehavior,
                                onSelect = { key ->
                                    if (ambient.nonRootBehavior != key) {
                                        viewModel.patchDeviceSettings(
                                            PlinthPatchSettingsRequest(
                                                ambient = PlinthPatchAmbientSettings(nonRootBehavior = key)
                                            )
                                        )
                                    }
                                }
                            )
                        }
                    }
                }

                item(key = "plinth_light_blackout") {
                    PlinthSectionCard(
                        title = "Auto light blackout",
                        modifier = Modifier.animateItem(placementSpec = itemPlacementSpec)
                    ) {
                        LightBlackoutSectionContent(
                            settings = lightBlackout,
                            reading = uiState.ambientLight,
                            isReadingLoading = uiState.isAmbientLightLoading,
                            isLiveWatchEnabled = liveLightWatchEnabled,
                            onToggleLiveWatch = { enabled ->
                                liveLightWatchEnabled = enabled
                            },
                            onCheckLightNow = {
                                viewModel.refreshAmbientLight(silent = false)
                            },
                            onPatchLightBlackout = { patch ->
                                viewModel.patchDeviceSettings(
                                    PlinthPatchSettingsRequest(lightBlackout = patch)
                                )
                            }
                        )
                    }
                }

                item(key = "plinth_alarm_defaults") {
                    PlinthSectionCard(
                        title = "Alarm defaults & sounds",
                        modifier = Modifier.animateItem(placementSpec = itemPlacementSpec)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Default snooze duration",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "${alarms.defaultSnoozeMinutes} min",
                                    style = MaterialTheme.typography.labelLargeEmphasized.tabular(),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            ConnectedOptionGroup(
                                options = listOf(5, 9, 10, 15, 20, 30).map { it to "${it}m" },
                                selected = alarms.defaultSnoozeMinutes,
                                onSelect = { mins ->
                                    if (alarms.defaultSnoozeMinutes != mins) {
                                        viewModel.patchDeviceSettings(
                                            PlinthPatchSettingsRequest(
                                                alarms = PlinthPatchAlarmDefaultsSettings(
                                                    defaultSnoozeMinutes = mins
                                                )
                                            )
                                        )
                                    }
                                }
                            )
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Auto-dismiss alarm after",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = if (alarms.autoDismissMinutes == 0) {
                                        "Never"
                                    } else {
                                        "${alarms.autoDismissMinutes} min"
                                    },
                                    style = MaterialTheme.typography.labelLargeEmphasized.tabular(),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            WrappingOptionGroup(
                                options = listOf(
                                    1 to "1m",
                                    2 to "2m",
                                    5 to "5m",
                                    10 to "10m",
                                    15 to "15m",
                                    30 to "30m",
                                    0 to "Never"
                                ),
                                selected = alarms.autoDismissMinutes,
                                onSelect = { mins ->
                                    if (alarms.autoDismissMinutes != mins) {
                                        viewModel.patchDeviceSettings(
                                            PlinthPatchSettingsRequest(
                                                alarms = PlinthPatchAlarmDefaultsSettings(
                                                    autoDismissMinutes = mins
                                                )
                                            )
                                        )
                                    }
                                }
                            )
                        }

                        SettingsToggleRow(
                            title = "Default gradual volume ramp",
                            subtitle = "Fade new Plinth alarms in gently by default",
                            checked = alarms.defaultVolumeRamp,
                            onCheckedChange = { checked ->
                                viewModel.patchDeviceSettings(
                                    PlinthPatchSettingsRequest(
                                        alarms = PlinthPatchAlarmDefaultsSettings(defaultVolumeRamp = checked)
                                    )
                                )
                            }
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenAlarmSounds)
                                .heightIn(min = 56.dp)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Alarm sounds & custom uploads",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                val soundSummary = uiState.sounds?.let { s ->
                                    "${s.uploadedFiles.size} uploaded · ${s.systemTones.size} system tones"
                                } ?: "Browse tones and upload custom audio to Plinth"
                                Text(
                                    text = soundSummary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                item(key = "plinth_web_server") {
                    PlinthSectionCard(
                        title = "Remote LAN server & security",
                        modifier = Modifier.animateItem(placementSpec = itemPlacementSpec)
                    ) {
                        SettingsToggleRow(
                            title = "Enable LAN web API server",
                            subtitle = if (webServer.enabled) {
                                "Listening on port ${webServer.activePort}"
                            } else {
                                "Disabled on Plinth"
                            },
                            checked = webServer.enabled,
                            onCheckedChange = { checked ->
                                if (checked) {
                                    viewModel.patchDeviceSettings(
                                        PlinthPatchSettingsRequest(
                                            webServer = PlinthPatchWebServerSettings(enabled = true)
                                        )
                                    )
                                } else {
                                    showDisableServerConfirm = true
                                }
                            }
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showPortDialog = true }
                                .heightIn(min = 56.dp)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Preferred HTTP port",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = if (webServer.preferredPort == 0) {
                                        "0 (ephemeral OS-assigned port; active ${webServer.activePort})"
                                    } else {
                                        "${webServer.preferredPort} (active ${webServer.activePort})"
                                    },
                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(onClick = { showPortDialog = true }) {
                                Text("Change")
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showPinDialog = true }
                                .heightIn(min = 56.dp)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Web API PIN",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = if (webServer.pinSet) {
                                            "Protected with a Plinth PIN"
                                        } else {
                                            "No PIN set (open on local Wi-Fi)"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            TextButton(onClick = { showPinDialog = true }) {
                                Text(if (webServer.pinSet) "Update" else "Set PIN")
                            }
                        }
                    }
                }

                item(key = "plinth_root_backlight") {
                    PlinthSectionCard(
                        title = "Root hardware backlight",
                        modifier = Modifier.animateItem(placementSpec = itemPlacementSpec)
                    ) {
                        SettingsToggleRow(
                            title = "Use root sysfs dimming",
                            subtitle = "Control physical panel backlight directly via su during ambient mode",
                            checked = root.enabled,
                            onCheckedChange = { checked ->
                                viewModel.patchDeviceSettings(
                                    PlinthPatchSettingsRequest(
                                        root = PlinthPatchRootSettings(enabled = checked)
                                    )
                                )
                            }
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showSysfsDialog = true }
                                .heightIn(min = 56.dp)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeveloperMode,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Sysfs backlight path override",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = root.sysfsPathOverride.ifBlank {
                                            "Auto-detect (${root.detectedSysfsPath ?: "none detected"})"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            TextButton(onClick = { showSysfsDialog = true }) {
                                Text("Edit")
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.probeRootBacklight() },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Text("Probe root")
                            }
                            FilledTonalButton(
                                onClick = { viewModel.testRootBacklight() },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Text("Test backlight")
                            }
                        }

                        val probe = uiState.rootProbeResult
                        val testResult = uiState.rootTestResult
                        if (probe != null || testResult != null) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (probe != null) {
                                        Text(
                                            text = if (probe.rootAvailable) {
                                                "Probe: su available · brightness ${probe.currentBrightness ?: "-"} / ${probe.maxBrightness}"
                                            } else {
                                                "Probe: su root unavailable"
                                            },
                                            style = MaterialTheme.typography.bodySmall.tabular()
                                        )
                                        if (!probe.detectedSysfsPath.isNullOrBlank()) {
                                            Text(
                                                text = "Detected: ${probe.detectedSysfsPath}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (testResult != null) {
                                        Text(
                                            text = if (testResult.success) {
                                                "Backlight test passed: ${testResult.detail}"
                                            } else {
                                                "Backlight test failed: ${testResult.detail}"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (testResult.success) {
                                                MaterialTheme.colorScheme.onSurface
                                            } else {
                                                MaterialTheme.colorScheme.error
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "plinth_config_backup") {
                    PlinthSectionCard(
                        title = "Config backup & restore (.plconf)",
                        modifier = Modifier.animateItem(placementSpec = itemPlacementSpec)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Export or restore settings, alarms, and Google Calendar session as a portable .plconf bundle (max 4 MB). Backups include plaintext PIN and OAuth tokens when selected — store them privately.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        SettingsToggleRow(
                            title = "Include settings",
                            subtitle = "Clock, fonts, ambient mode, light blackout, alarms, web server",
                            checked = exportIncludeSettings,
                            onCheckedChange = { exportIncludeSettings = it }
                        )
                        SettingsToggleRow(
                            title = "Include alarms",
                            subtitle = "All saved alarms on Plinth",
                            checked = exportIncludeAlarms,
                            onCheckedChange = { exportIncludeAlarms = it }
                        )
                        SettingsToggleRow(
                            title = "Include Google Calendar session",
                            subtitle = "OAuth credentials, tokens, and cached calendars",
                            checked = exportIncludeCalendar,
                            onCheckedChange = { exportIncludeCalendar = it }
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Alarm import mode",
                                style = MaterialTheme.typography.titleSmall
                            )
                            ConnectedOptionGroup(
                                options = listOf(
                                    "replace" to "Replace",
                                    "merge" to "Merge"
                                ),
                                selected = importAlarmMode,
                                onSelect = { importAlarmMode = it }
                            )
                        }
                        SettingsToggleRow(
                            title = "Sync calendar after import",
                            subtitle = "Run Google Calendar sync when a session is restored",
                            checked = importSyncCalendar,
                            onCheckedChange = { importSyncCalendar = it }
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    viewModel.exportConfigBackup(
                                        includeSettings = exportIncludeSettings,
                                        includeAlarms = exportIncludeAlarms,
                                        includeCalendarSession = exportIncludeCalendar
                                    ) { rawJson ->
                                        pendingConfigExport = rawJson
                                        val stamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")
                                            .format(LocalDateTime.now())
                                        exportConfigLauncher.launch("plinth-config-$stamp.plconf")
                                    }
                                },
                                enabled = !uiState.isConfigBusy &&
                                    (exportIncludeSettings || exportIncludeAlarms || exportIncludeCalendar),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Text("Export .plconf", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = { importConfigLauncher.launch(arrayOf("*/*")) },
                                enabled = !uiState.isConfigBusy,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Text("Import .plconf", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (uiState.isConfigBusy) {
                            LinearWavyProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp)
                            )
                        }
                        uiState.lastConfigImportResult?.let { result ->
                            ConfigImportSummaryBox(
                                result = result,
                                onDismiss = { viewModel.clearConfigImportResult() }
                            )
                        }
                    }
                }

                item(key = "plinth_storage") {
                    PlinthSectionCard(
                        title = "Storage & custom sounds folder",
                        modifier = Modifier.animateItem(placementSpec = itemPlacementSpec)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = if (storage.allFilesGranted) {
                                    Icons.Rounded.Folder
                                } else {
                                    Icons.Rounded.WarningAmber
                                },
                                contentDescription = null,
                                tint = if (storage.allFilesGranted) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.error
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (storage.allFilesGranted) {
                                        "All-files storage permission granted"
                                    } else {
                                        "All-files permission not granted on Plinth"
                                    },
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = storage.soundsFolder.ifBlank {
                                        "Manage storage permission directly on the Plinth device to scan local audio files"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val currentSettings = deviceSettings
    if (ambientPickerTarget != null && currentSettings != null) {
        val target = ambientPickerTarget!!
        val initialMinutes = if (target == AmbientTimeTarget.START) {
            currentSettings.ambient.startMinutes
        } else {
            currentSettings.ambient.endMinutes
        }
        AmbientTimePickerDialog(
            title = if (target == AmbientTimeTarget.START) "Ambient start time" else "Ambient end time",
            initialHour = (initialMinutes / 60).coerceIn(0, 23),
            initialMinute = (initialMinutes % 60).coerceIn(0, 59),
            use24Hour = currentSettings.clock.use24Hour,
            onDismiss = { ambientPickerTarget = null },
            onConfirm = { hour, minute ->
                val totalMinutes = hour * 60 + minute
                val ambientPatch = if (target == AmbientTimeTarget.START) {
                    PlinthPatchAmbientSettings(startMinutes = totalMinutes)
                } else {
                    PlinthPatchAmbientSettings(endMinutes = totalMinutes)
                }
                ambientPickerTarget = null
                viewModel.patchDeviceSettings(
                    PlinthPatchSettingsRequest(ambient = ambientPatch)
                )
            }
        )
    }

    if (showPortDialog && currentSettings != null) {
        PreferredPortDialog(
            currentPort = currentSettings.webServer.preferredPort,
            onDismiss = { showPortDialog = false },
            onConfirm = { newPort ->
                showPortDialog = false
                viewModel.patchDeviceSettings(
                    request = PlinthPatchSettingsRequest(
                        webServer = PlinthPatchWebServerSettings(preferredPort = newPort)
                    ),
                    successMessage = "Updated preferred port to $newPort"
                )
            }
        )
    }

    if (showPinDialog && currentSettings != null) {
        WebServerPinDialog(
            pinCurrentlySet = currentSettings.webServer.pinSet,
            onDismiss = { showPinDialog = false },
            onUpdatePin = { pin ->
                showPinDialog = false
                viewModel.updateWebServerPin(pin)
            }
        )
    }

    if (showSysfsDialog && currentSettings != null) {
        SysfsOverrideDialog(
            currentOverride = currentSettings.root.sysfsPathOverride,
            detectedPath = currentSettings.root.detectedSysfsPath,
            onDismiss = { showSysfsDialog = false },
            onConfirm = { newPath ->
                showSysfsDialog = false
                viewModel.patchDeviceSettings(
                    request = PlinthPatchSettingsRequest(
                        root = PlinthPatchRootSettings(sysfsPathOverride = newPath.trim())
                    ),
                    successMessage = "Updated sysfs path override"
                )
            }
        )
    }

    if (showDisableServerConfirm) {
        AlertDialog(
            onDismissRequest = { showDisableServerConfirm = false },
            icon = { Icon(Icons.Rounded.WarningAmber, contentDescription = null) },
            title = { Text("Disable Plinth LAN server?") },
            text = {
                Text(
                    "Turning off Plinth's HTTP server will disconnect Finial after the settings request finishes. You will need to re-enable remote control directly on your Plinth desk clock."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDisableServerConfirm = false
                        viewModel.patchDeviceSettings(
                            request = PlinthPatchSettingsRequest(
                                webServer = PlinthPatchWebServerSettings(enabled = false)
                            ),
                            successMessage = "Plinth LAN server disabled"
                        )
                    }
                ) {
                    Text("Disable")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDisableServerConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun PlinthSectionCard(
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
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SteppedPercentSlider(
    label: String,
    currentValue: Int,
    minValue: Int,
    maxValue: Int,
    unitSuffix: String,
    onCommitValue: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val span = (maxValue - minValue).coerceAtLeast(1)
    val serverFraction = ((currentValue - minValue).toFloat() / span.toFloat()).coerceIn(0f, 1f)
    var isDragging by remember { mutableStateOf(false) }
    val sliderState = remember(minValue, maxValue) {
        SliderState(value = serverFraction)
    }

    LaunchedEffect(serverFraction, isDragging) {
        if (!isDragging) {
            sliderState.value = serverFraction
        }
    }

    val displayedInt = ((sliderState.value * span.toFloat()).roundToInt() + minValue)
        .coerceIn(minValue, maxValue)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = when (unitSuffix) {
                        "%" -> Icons.Rounded.BrightnessMedium
                        "dp" -> Icons.Rounded.RoundedCorner
                        else -> Icons.Rounded.NightsStay
                    },
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "$displayedInt$unitSuffix",
                style = MaterialTheme.typography.titleSmallEmphasized.tabular(),
                color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
        Slider(
            state = sliderState,
            enabled = enabled,
            onValueChange = { fraction ->
                isDragging = true
                sliderState.value = fraction
            },
            onValueChangeFinished = {
                val target = ((sliderState.value * span.toFloat()).roundToInt() + minValue)
                    .coerceIn(minValue, maxValue)
                isDragging = false
                if (target != currentValue) {
                    onCommitValue(target)
                }
            },
            interactionSource = interaction,
            thumb = {
                SliderDefaults.Thumb(
                    interactionSource = interaction,
                    enabled = enabled,
                    modifier = Modifier.height(28.dp)
                )
            },
            track = { state ->
                LinearWavyProgressIndicator(
                    progress = { state.coercedValueAsFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    amplitude = { 0f }
                )
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AmbientTimePickerDialog(
    title: String,
    initialHour: Int,
    initialMinute: Int,
    use24Hour: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit
) {
    var showDial by remember { mutableStateOf(true) }
    val state = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = use24Hour
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = title, style = MaterialTheme.typography.titleLargeEmphasized)
                IconButton(
                    onClick = { showDial = !showDial },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = if (showDial) Icons.Rounded.Keyboard else Icons.Rounded.AccessTime,
                        contentDescription = if (showDial) "Switch to keyboard input" else "Switch to clock dial"
                    )
                }
            }
        },
        text = {
            if (showDial) {
                TimePicker(state = state)
            } else {
                TimeInput(state = state)
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(state.hour, state.minute) }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun PreferredPortDialog(
    currentPort: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    var text by remember(currentPort) { mutableStateOf(currentPort.toString()) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Preferred HTTP port") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Set 8420 (default), any port between 1024 and 65535, or 0 for an ephemeral port. Finial will track NSD if Plinth moves ports.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { input ->
                        text = input.filter { it.isDigit() }.take(5)
                        error = null
                    },
                    label = { Text("Port") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = error != null,
                    supportingText = error?.let { msg -> { Text(msg) } },
                    modifier = Modifier.fillMaxWidth()
                )
                TextButton(onClick = {
                    text = "8420"
                    error = null
                }) {
                    Text("Reset to default (8420)")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsed = text.toIntOrNull()
                    if (parsed == null || (parsed != 0 && parsed !in 1024..65535)) {
                        error = "Enter 0 or 1024..65535"
                    } else {
                        onConfirm(parsed)
                    }
                }
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun WebServerPinDialog(
    pinCurrentlySet: Boolean,
    onDismiss: () -> Unit,
    onUpdatePin: (String) -> Unit
) {
    var pin by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (pinCurrentlySet) "Update Plinth PIN" else "Set Plinth PIN") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Clients must pass this PIN in X-Plinth-Pin when set. Finial automatically caches the updated PIN so your session continues smoothly.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it },
                    label = { Text("New PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (pinCurrentlySet) {
                    TextButton(onClick = { onUpdatePin("") }) {
                        Text("Clear PIN")
                    }
                }
                Button(
                    onClick = { onUpdatePin(pin) },
                    enabled = pin.trim().isNotEmpty()
                ) {
                    Text("Save")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun SysfsOverrideDialog(
    currentOverride: String,
    detectedPath: String?,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var path by remember(currentOverride) { mutableStateOf(currentOverride) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sysfs backlight path") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Leave blank to auto-detect. Detected: ${detectedPath ?: "none"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = path,
                    onValueChange = { path = it },
                    label = { Text("Sysfs brightness file path") },
                    placeholder = { Text("/sys/class/backlight/.../brightness") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (path.isNotBlank()) {
                    TextButton(onClick = { onConfirm("") }) {
                        Text("Clear")
                    }
                }
                Button(onClick = { onConfirm(path) }) {
                    Text("Save")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LightBlackoutSectionContent(
    settings: PlinthLightBlackoutSettings,
    reading: PlinthAmbientLightReading?,
    isReadingLoading: Boolean,
    isLiveWatchEnabled: Boolean,
    onToggleLiveWatch: (Boolean) -> Unit,
    onCheckLightNow: () -> Unit,
    onPatchLightBlackout: (PlinthPatchLightBlackoutSettings) -> Unit
) {
    val sensorAvailable = reading?.sensorAvailable ?: settings.sensorAvailable
    val sampledLux = if (sensorAvailable) reading?.lux else null
    val maxIdx = AmbientLightScale.maxSliderIndex.toFloat()

    var isDraggingOff by remember { mutableStateOf(false) }
    var isDraggingOn by remember { mutableStateOf(false) }
    var draftOffIdx by remember { mutableStateOf(AmbientLightScale.luxToSliderIndex(settings.turnOffLux)) }
    var draftOnIdx by remember {
        mutableStateOf(AmbientLightScale.luxToSliderIndex(maxOf(settings.turnOffLux, settings.turnOnLux)))
    }

    LaunchedEffect(settings.turnOffLux, settings.turnOnLux, isDraggingOff, isDraggingOn) {
        if (!isDraggingOff && !isDraggingOn) {
            draftOffIdx = AmbientLightScale.luxToSliderIndex(settings.turnOffLux)
            draftOnIdx = AmbientLightScale.luxToSliderIndex(maxOf(settings.turnOffLux, settings.turnOnLux))
        }
    }

    val offSliderState = remember { SliderState(value = draftOffIdx / maxIdx) }
    val onSliderState = remember { SliderState(value = draftOnIdx / maxIdx) }

    LaunchedEffect(draftOffIdx, isDraggingOff) {
        if (!isDraggingOff) {
            offSliderState.value = (draftOffIdx / maxIdx).coerceIn(0f, 1f)
        }
    }
    LaunchedEffect(draftOnIdx, isDraggingOn) {
        if (!isDraggingOn) {
            onSliderState.value = (draftOnIdx / maxIdx).coerceIn(0f, 1f)
        }
    }

    val displayedOffLux = if (isDraggingOff || isDraggingOn) {
        AmbientLightScale.sliderIndexToLux(draftOffIdx)
    } else {
        settings.turnOffLux
    }
    val displayedOnLux = if (isDraggingOff || isDraggingOn) {
        if (settings.turnOnLux > AmbientLightScale.LUX_STEPS.last() && !isDraggingOn) {
            maxOf(settings.turnOnLux, displayedOffLux)
        } else {
            maxOf(AmbientLightScale.sliderIndexToLux(draftOnIdx), displayedOffLux)
        }
    } else {
        maxOf(settings.turnOnLux, settings.turnOffLux)
    }

    val targetLuxFraction = if (sampledLux != null) AmbientLightScale.luxToFraction(sampledLux) else 0f
    val animatedLuxFraction = animateFloatAsState(
        targetValue = targetLuxFraction,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "ambientLuxFill"
    )
    val offMarkerFraction = AmbientLightScale.luxToFraction(displayedOffLux.toDouble())
    val onMarkerFraction = AmbientLightScale.luxToFraction(displayedOnLux.toDouble())

    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val fillColor = MaterialTheme.colorScheme.primary
    val offMarkerColor = MaterialTheme.colorScheme.error
    val onMarkerColor = MaterialTheme.colorScheme.onSurface

    SettingsToggleRow(
        title = "Auto blackout by room light",
        subtitle = if (sensorAvailable) {
            "Turn display off in darkness and restore when light returns"
        } else {
            "No ambient light sensor detected on this Plinth device"
        },
        checked = settings.enabled,
        enabled = sensorAvailable,
        onCheckedChange = { checked ->
            onPatchLightBlackout(PlinthPatchLightBlackoutSettings(enabled = checked))
        }
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BrightnessAuto,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Live room light reading",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (isReadingLoading) {
                    LoadingIndicator(modifier = Modifier.size(20.dp))
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (!sensorAvailable) "N/A" else AmbientLightScale.formatLux(sampledLux),
                    style = MaterialTheme.typography.headlineSmallEmphasized.tabular(),
                    color = MaterialTheme.colorScheme.onSurface
                )
                val descriptionText = when {
                    !sensorAvailable -> "No ambient light sensor detected"
                    reading == null -> "Tap Check now to read Plinth's light sensor"
                    sampledLux == null -> reading.description.ifBlank { "Waiting for sensor reading" }
                    reading.isDark -> "${reading.description.ifBlank { "Dark room" }} · Display dark state"
                    else -> reading.description.ifBlank { "Room light sampled" }
                }
                Text(
                    text = descriptionText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Capsule light meter rendered in draw phase with M3 color roles only
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .drawBehind {
                        val corner = CornerRadius(size.height / 2f, size.height / 2f)
                        drawRoundRect(
                            color = trackColor,
                            size = size,
                            cornerRadius = corner
                        )
                        val fillWidth = (size.width * animatedLuxFraction.value).coerceIn(0f, size.width)
                        if (fillWidth > 0f) {
                            drawRoundRect(
                                color = fillColor,
                                size = Size(fillWidth, size.height),
                                cornerRadius = corner
                            )
                        }
                        val markerWidth = 2.5.dp.toPx()
                        val offX = (size.width * offMarkerFraction - markerWidth / 2f)
                            .coerceIn(0f, (size.width - markerWidth).coerceAtLeast(0f))
                        drawRect(
                            color = offMarkerColor,
                            topLeft = Offset(offX, 0f),
                            size = Size(markerWidth, size.height)
                        )
                        val onX = (size.width * onMarkerFraction - markerWidth / 2f)
                            .coerceIn(0f, (size.width - markerWidth).coerceAtLeast(0f))
                        drawRect(
                            color = onMarkerColor,
                            topLeft = Offset(onX, 0f),
                            size = Size(markerWidth, size.height)
                        )
                    }
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                reading?.sensorName?.takeIf { it.isNotBlank() }?.let { sensor ->
                    Text(
                        text = sensor,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .drawBehind { drawCircle(color = offMarkerColor) }
                    )
                    Text(
                        text = "Off",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .drawBehind { drawCircle(color = onMarkerColor) }
                    )
                    Text(
                        text = "On",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onCheckLightNow,
                    enabled = !isReadingLoading,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = if (isReadingLoading) "Checking..." else "Check now",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                ToggleButton(
                    checked = isLiveWatchEnabled,
                    onCheckedChange = onToggleLiveWatch,
                    enabled = sensorAvailable,
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = ToggleButtonDefaults.colors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                ) {
                    Text(
                        text = if (isLiveWatchEnabled) "Live watch: On" else "Live watch: Off",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    // Turn off below slider with hysteresis coupling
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
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "Turn off below", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "$displayedOffLux lx",
                    style = MaterialTheme.typography.titleSmallEmphasized.tabular(),
                    color = MaterialTheme.colorScheme.primary
                )
            }
            TextButton(
                onClick = {
                    val lux = sampledLux ?: return@TextButton
                    val nextOffIdx = AmbientLightScale.luxToSliderIndex(lux)
                    val nextOff = AmbientLightScale.sliderIndexToLux(nextOffIdx)
                    val nextOn = maxOf(settings.turnOnLux, nextOff)
                    draftOffIdx = nextOffIdx
                    draftOnIdx = AmbientLightScale.luxToSliderIndex(nextOn)
                    onPatchLightBlackout(
                        PlinthPatchLightBlackoutSettings(
                            turnOffLux = nextOff,
                            turnOnLux = nextOn
                        )
                    )
                },
                enabled = sampledLux != null,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Use current")
            }
        }
        val offInteraction = remember { MutableInteractionSource() }
        Slider(
            state = offSliderState,
            enabled = sensorAvailable,
            onValueChange = { fraction ->
                isDraggingOff = true
                val idx = (fraction * maxIdx).roundToInt().coerceIn(0, AmbientLightScale.maxSliderIndex)
                offSliderState.value = idx / maxIdx
                draftOffIdx = idx
                if (settings.turnOnLux <= AmbientLightScale.LUX_STEPS.last() && draftOnIdx < idx) {
                    draftOnIdx = idx
                    onSliderState.value = idx / maxIdx
                }
            },
            onValueChangeFinished = {
                val nextOff = AmbientLightScale.sliderIndexToLux(draftOffIdx)
                val nextOn = maxOf(settings.turnOnLux, nextOff)
                isDraggingOff = false
                if (nextOff != settings.turnOffLux || nextOn != settings.turnOnLux) {
                    onPatchLightBlackout(
                        PlinthPatchLightBlackoutSettings(
                            turnOffLux = nextOff,
                            turnOnLux = nextOn
                        )
                    )
                }
            },
            interactionSource = offInteraction,
            modifier = Modifier.fillMaxWidth(),
            thumb = {
                SliderDefaults.Thumb(
                    interactionSource = offInteraction,
                    enabled = sensorAvailable,
                    modifier = Modifier.height(28.dp)
                )
            },
            track = { state ->
                LinearWavyProgressIndicator(
                    progress = { state.coercedValueAsFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    color = if (sensorAvailable) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    amplitude = { 0f }
                )
            }
        )
    }

    // Turn on above slider with hysteresis coupling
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
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "Turn on above", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "$displayedOnLux lx",
                    style = MaterialTheme.typography.titleSmallEmphasized.tabular(),
                    color = MaterialTheme.colorScheme.primary
                )
            }
            TextButton(
                onClick = {
                    val lux = sampledLux ?: return@TextButton
                    val nextOnIdx = AmbientLightScale.luxToSliderIndex(lux)
                    val nextOn = AmbientLightScale.sliderIndexToLux(nextOnIdx)
                    val nextOff = minOf(settings.turnOffLux, nextOn)
                    draftOnIdx = nextOnIdx
                    draftOffIdx = AmbientLightScale.luxToSliderIndex(nextOff)
                    onPatchLightBlackout(
                        PlinthPatchLightBlackoutSettings(
                            turnOffLux = nextOff,
                            turnOnLux = nextOn
                        )
                    )
                },
                enabled = sampledLux != null,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Use current")
            }
        }
        val onInteraction = remember { MutableInteractionSource() }
        Slider(
            state = onSliderState,
            enabled = sensorAvailable,
            onValueChange = { fraction ->
                isDraggingOn = true
                val idx = (fraction * maxIdx).roundToInt().coerceIn(0, AmbientLightScale.maxSliderIndex)
                onSliderState.value = idx / maxIdx
                draftOnIdx = idx
                if (draftOffIdx > idx) {
                    draftOffIdx = idx
                    offSliderState.value = idx / maxIdx
                }
            },
            onValueChangeFinished = {
                val nextOn = AmbientLightScale.sliderIndexToLux(draftOnIdx)
                val nextOff = minOf(settings.turnOffLux, nextOn)
                isDraggingOn = false
                if (nextOn != settings.turnOnLux || nextOff != settings.turnOffLux) {
                    onPatchLightBlackout(
                        PlinthPatchLightBlackoutSettings(
                            turnOffLux = nextOff,
                            turnOnLux = nextOn
                        )
                    )
                }
            },
            interactionSource = onInteraction,
            modifier = Modifier.fillMaxWidth(),
            thumb = {
                SliderDefaults.Thumb(
                    interactionSource = onInteraction,
                    enabled = sensorAvailable,
                    modifier = Modifier.height(28.dp)
                )
            },
            track = { state ->
                LinearWavyProgressIndicator(
                    progress = { state.coercedValueAsFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    color = if (sensorAvailable) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    amplitude = { 0f }
                )
            }
        )
    }

    SteppedPercentSlider(
        label = "Hold delay",
        currentValue = settings.debounceSeconds,
        minValue = 1,
        maxValue = 30,
        unitSuffix = "s",
        onCommitValue = { target ->
            onPatchLightBlackout(PlinthPatchLightBlackoutSettings(debounceSeconds = target))
        }
    )
}

@Composable
private fun ConfigImportSummaryBox(
    result: PlinthConfigImportResult,
    onDismiss: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Last import summary",
                    style = MaterialTheme.typography.titleSmall
                )
                TextButton(onClick = onDismiss) {
                    Text("Dismiss")
                }
            }
            Text(
                text = buildString {
                    append("Settings: ").append(if (result.settingsRestored) "restored" else "skipped")
                    append(" · Alarms: ").append(result.alarmsImported).append(" (").append(result.alarmMode).append(")")
                    if (result.calendarSessionRestored) {
                        append(" · Calendar: ").append(result.accountEmail ?: "restored")
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            result.warnings.forEach { warn ->
                Text(
                    text = "Warning: $warn",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun VariableFontAxesPanel(
    fontKey: String,
    axes: List<PlinthFontAxisSpec>,
    currentOverrides: Map<String, Float>,
    onUpdateAxis: (String, Float) -> Unit,
    onResetAxes: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasCustom = remember(axes, currentOverrides) {
        ClockVariableFontSpec.hasCustomValues(axes, currentOverrides)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Variable font axes",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                TextButton(
                    onClick = onResetAxes,
                    enabled = hasCustom,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Reset axes")
                }
            }

            if (axes.isEmpty()) {
                Text(
                    text = "This static font has no adjustable variable axes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
                )
            } else {
                axes.forEach { axis ->
                    val currentValue = axis.clamp(currentOverrides[axis.tag] ?: axis.defaultValue)
                    if (axis.isToggle) {
                        SettingsToggleRow(
                            title = "${axis.label} (${axis.tag})",
                            subtitle = "Apply ${axis.label.lowercase(java.util.Locale.US)} style on Plinth",
                            checked = currentValue >= 0.5f,
                            onCheckedChange = { checked ->
                                onUpdateAxis(axis.tag, if (checked) 1f else 0f)
                            }
                        )
                    } else {
                        FontAxisSliderRow(
                            fontKey = fontKey,
                            axis = axis,
                            currentValue = currentValue,
                            onCommitValue = { snapped -> onUpdateAxis(axis.tag, snapped) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FontAxisSliderRow(
    fontKey: String,
    axis: PlinthFontAxisSpec,
    currentValue: Float,
    onCommitValue: (Float) -> Unit
) {
    val span = (axis.max - axis.min).coerceAtLeast(0.001f)
    val serverFraction = ((currentValue - axis.min) / span).coerceIn(0f, 1f)
    var isDragging by remember(fontKey, axis.tag) { mutableStateOf(false) }
    val sliderState = remember(fontKey, axis.tag, axis.min, axis.max) {
        SliderState(value = serverFraction)
    }

    LaunchedEffect(serverFraction, isDragging) {
        if (!isDragging) {
            sliderState.value = serverFraction
        }
    }

    val rawDisplay = axis.min + (sliderState.value * span)
    val snappedDisplay = axis.clamp(rawDisplay)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${axis.label} (${axis.tag})",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = axis.formatNumeric(snappedDisplay),
                style = MaterialTheme.typography.titleSmallEmphasized.tabular(),
                color = MaterialTheme.colorScheme.primary
            )
        }
        val interaction = remember { MutableInteractionSource() }
        Slider(
            state = sliderState,
            onValueChange = { fraction ->
                isDragging = true
                sliderState.value = fraction
            },
            onValueChangeFinished = {
                val target = axis.clamp(axis.min + (sliderState.value * span))
                sliderState.value = ((target - axis.min) / span).coerceIn(0f, 1f)
                isDragging = false
                if (kotlin.math.abs(target - currentValue) >= 0.01f) {
                    onCommitValue(target)
                }
            },
            interactionSource = interaction,
            modifier = Modifier.fillMaxWidth(),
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

private const val MAX_PLCONF_BYTES = 4 * 1024 * 1024

private fun readPlconfDocument(context: Context, uri: Uri): Result<String> = runCatching {
    val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
        input.readBytes()
    } ?: error("Unable to open selected .plconf file")
    if (bytes.size > MAX_PLCONF_BYTES) {
        error("Selected .plconf file exceeds 4 MB limit")
    }
    val text = bytes.toString(Charsets.UTF_8).trim()
    require(text.startsWith("{")) { "Selected file is not a valid .plconf JSON object" }
    text
}
