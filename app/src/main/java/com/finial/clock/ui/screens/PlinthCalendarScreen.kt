package com.finial.clock.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.UploadFile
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
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.finial.clock.data.plinth.PlinthPatchCalendarSettings
import com.finial.clock.data.plinth.PlinthPatchSettingsRequest
import com.finial.clock.domain.PlinthCalendarInfo
import com.finial.clock.ui.components.ConnectedOptionGroup
import com.finial.clock.ui.components.WrappingOptionGroup
import com.finial.clock.ui.theme.tabular
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_CREDENTIALS_JSON_BYTES = 512L * 1024L

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PlinthCalendarScreen(
    uiState: PlinthUiState,
    viewModel: PlinthViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val snackbarHostState = remember { SnackbarHostState() }
    val itemPlacementSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val fadeSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()

    var showManualOAuthForm by remember { mutableStateOf(false) }
    var clientIdInput by remember { mutableStateOf("") }
    var clientSecretInput by remember { mutableStateOf("") }
    var redirectUrlInput by remember(uiState.calendarAuthSession?.sessionId) { mutableStateOf("") }
    var showDisconnectConfirm by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(uiState.endpoint?.key) {
        if (uiState.endpoint != null) {
            viewModel.refreshCalendarScreen()
        }
    }

    LaunchedEffect(uiState.feedbackMessage, localError) {
        val msg = localError ?: uiState.feedbackMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            localError = null
            viewModel.clearFeedbackMessage()
        }
    }

    val openCredentialsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                readUtf8JsonDocument(context, uri)
            }
            result.onSuccess { jsonText ->
                showManualOAuthForm = false
                viewModel.saveCalendarOAuthCredentials(credentialsJson = jsonText)
            }.onFailure { err ->
                localError = err.message ?: "Unable to read credentials JSON"
            }
        }
    }

    val endpoint = uiState.endpoint
    val calendarStatus = uiState.calendarStatus
    val calendarSettings = uiState.deviceSettings?.calendar
    val authSession = uiState.calendarAuthSession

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
                            text = "Google Calendar sync",
                            style = MaterialTheme.typography.headlineMediumEmphasized,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitle = when {
                            endpoint == null -> null
                            calendarStatus?.signedIn == true && !calendarStatus.accountEmail.isNullOrBlank() ->
                                calendarStatus.accountEmail
                            else -> endpoint.serviceName ?: endpoint.host
                        }
                        if (!subtitle.isNullOrBlank()) {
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
                            onClick = { viewModel.refreshCalendarScreen() },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh calendar status"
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
                    text = "Connect to your Plinth desk clock to configure Google Calendar OAuth, calendars, and sync rules.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            return@Scaffold
        }

        PullToRefreshBox(
            isRefreshing = uiState.isSyncing || uiState.isCalendarBusy,
            onRefresh = { viewModel.refreshCalendarScreen() },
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
                if (uiState.isSyncing || uiState.isCalendarBusy) {
                    item(key = "calendar_loading") {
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

                if (calendarStatus == null) {
                    item(key = "calendar_initial_loader") {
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
                                        text = "Loading calendar status",
                                        style = MaterialTheme.typography.titleMediumEmphasized
                                    )
                                    Text(
                                        text = "Checking Google OAuth and calendars on ${endpoint.host}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                } else {
                    item(key = "google_account_status") {
                        CalendarSectionCard(
                            title = "Account & sync",
                            modifier = Modifier.animateItem(placementSpec = itemPlacementSpec)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = if (calendarStatus.signedIn) {
                                            Icons.Rounded.CheckCircle
                                        } else {
                                            Icons.Rounded.CalendarMonth
                                        },
                                        contentDescription = null,
                                        tint = if (calendarStatus.signedIn) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (calendarStatus.signedIn) {
                                                calendarStatus.accountEmail?.ifBlank { null }
                                                    ?: "Signed in to Google Calendar"
                                            } else {
                                                "Not signed in"
                                            },
                                            style = MaterialTheme.typography.titleMediumEmphasized
                                        )
                                        val syncSubtitle = if (calendarStatus.signedIn) {
                                            val whenText = if (calendarStatus.lastSyncMillis > 0L) {
                                                formatSyncTimestamp(calendarStatus.lastSyncMillis)
                                            } else {
                                                "Never synced"
                                            }
                                            buildString {
                                                append("${calendarStatus.itemCount} items · $whenText")
                                                if (calendarStatus.lastSyncStatus.isNotBlank()) {
                                                    append(" (${calendarStatus.lastSyncStatus})")
                                                }
                                            }
                                        } else if (calendarStatus.oauthConfigured) {
                                            "OAuth ready — start Google sign-in below"
                                        } else {
                                            "Upload credentials.json or enter an OAuth Client ID first"
                                        }
                                        Text(
                                            text = syncSubtitle,
                                            style = MaterialTheme.typography.bodySmall.tabular(),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                if (calendarStatus.signedIn) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        FilledTonalButton(
                                            onClick = { viewModel.syncCalendarNow() },
                                            enabled = !uiState.isCalendarBusy,
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Sync,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Sync now")
                                        }
                                        OutlinedButton(
                                            onClick = { showDisconnectConfirm = true },
                                            enabled = !uiState.isCalendarBusy,
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.LinkOff,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Disconnect")
                                        }
                                    }
                                } else if (calendarStatus.oauthConfigured && authSession == null) {
                                    Button(
                                        onClick = { viewModel.startCalendarAuthFlow() },
                                        enabled = !uiState.isCalendarBusy,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                    ) {
                                        Text("Connect Google account")
                                    }
                                }
                            }
                        }
                    }

                    if (authSession != null && !calendarStatus.signedIn) {
                        item(key = "pkce_auth_session") {
                            CalendarSectionCard(
                                title = "Complete Google sign-in",
                                modifier = Modifier.animateItem(
                                    fadeInSpec = fadeSpec,
                                    placementSpec = itemPlacementSpec,
                                    fadeOutSpec = fadeSpec
                                )
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(
                                        text = "1. Open Google sign-in in your browser and approve access.\n2. When the browser redirects to ${authSession.redirectUri}, copy the entire address bar URL (or code) and paste it below.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        FilledTonalButton(
                                            onClick = {
                                                val launched = runCatching {
                                                    context.startActivity(
                                                        Intent(Intent.ACTION_VIEW, Uri.parse(authSession.authUrl))
                                                    )
                                                }.isSuccess
                                                if (!launched) {
                                                    localError = "No browser found to open Google sign-in; copy the URL instead"
                                                }
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Open sign-in")
                                        }

                                        OutlinedButton(
                                            onClick = {
                                                val cm = context.getSystemService(ClipboardManager::class.java)
                                                cm?.setPrimaryClip(
                                                    ClipData.newPlainText(
                                                        "Plinth Google Sign-In URL",
                                                        authSession.authUrl
                                                    )
                                                )
                                                localError = "Sign-in URL copied to clipboard"
                                            },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ContentCopy,
                                                contentDescription = "Copy sign-in URL",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }

                                    OutlinedTextField(
                                        value = redirectUrlInput,
                                        onValueChange = { redirectUrlInput = it },
                                        label = { Text("Redirect URL or code") },
                                        placeholder = { Text("${authSession.redirectUri}?code=...") },
                                        minLines = 2,
                                        maxLines = 4,
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        TextButton(
                                            onClick = { viewModel.clearCalendarAuthSession() },
                                            enabled = !uiState.isCalendarBusy
                                        ) {
                                            Text("Cancel")
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Button(
                                            onClick = {
                                                viewModel.completeCalendarAuthFlow(
                                                    redirectInput = redirectUrlInput.trim(),
                                                    autoSync = true
                                                )
                                            },
                                            enabled = redirectUrlInput.isNotBlank() && !uiState.isCalendarBusy
                                        ) {
                                            Text("Finish sign-in")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item(key = "oauth_credentials_card") {
                        CalendarSectionCard(
                            title = "Google OAuth client",
                            modifier = Modifier.animateItem(placementSpec = itemPlacementSpec)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Key,
                                        contentDescription = null,
                                        tint = if (calendarStatus.oauthConfigured) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (calendarStatus.oauthConfigured) {
                                                "OAuth credentials configured on Plinth"
                                            } else {
                                                "OAuth credentials required"
                                            },
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        val preview = calendarStatus.oauthClientIdPreview?.takeIf { it.isNotBlank() }
                                        Text(
                                            text = preview ?: "Import Google Cloud Desktop credentials.json or paste your Client ID",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    FilledTonalButton(
                                        onClick = {
                                            openCredentialsLauncher.launch(
                                                arrayOf("application/json", "text/plain", "*/*")
                                            )
                                        },
                                        enabled = !uiState.isCalendarBusy,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.UploadFile,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Import JSON")
                                    }

                                    OutlinedButton(
                                        onClick = { showManualOAuthForm = !showManualOAuthForm },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text(if (showManualOAuthForm) "Hide form" else "Enter manually")
                                    }
                                }

                                if (showManualOAuthForm) {
                                    OutlinedTextField(
                                        value = clientIdInput,
                                        onValueChange = { clientIdInput = it },
                                        label = { Text("Google OAuth Client ID") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = clientSecretInput,
                                        onValueChange = { clientSecretInput = it },
                                        label = { Text("Client Secret (optional for Desktop/PKCE)") },
                                        singleLine = true,
                                        visualTransformation = PasswordVisualTransformation(),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Box(
                                        modifier = Modifier.fillMaxWidth(),
                                        contentAlignment = Alignment.CenterEnd
                                    ) {
                                        Button(
                                            onClick = {
                                                viewModel.saveCalendarOAuthCredentials(
                                                    clientId = clientIdInput.trim(),
                                                    clientSecret = clientSecretInput.trim()
                                                )
                                                showManualOAuthForm = false
                                            },
                                            enabled = clientIdInput.trim().isNotEmpty() && !uiState.isCalendarBusy
                                        ) {
                                            Text("Save credentials")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (calendarStatus.calendars.isNotEmpty()) {
                        item(key = "visible_calendars_header") {
                            Text(
                                text = "Visible calendars",
                                style = MaterialTheme.typography.titleMediumEmphasized,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .padding(horizontal = 4.dp)
                                    .animateItem(placementSpec = itemPlacementSpec)
                            )
                        }

                        itemsIndexed(
                            items = calendarStatus.calendars,
                            key = { index, cal -> "cal_${index}_${cal.id}" }
                        ) { _, cal ->
                            CalendarVisibilityRow(
                                calendar = cal,
                                enabled = !uiState.isCalendarBusy,
                                onToggle = { visible ->
                                    viewModel.toggleCalendarVisibility(cal.id, visible)
                                },
                                modifier = Modifier.animateItem(placementSpec = itemPlacementSpec)
                            )
                        }
                    }
                }

                if (calendarSettings != null) {
                    item(key = "calendar_sync_rules") {
                        CalendarSectionCard(
                            title = "Sync preferences & schedule rules",
                            modifier = Modifier.animateItem(placementSpec = itemPlacementSpec)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Lookahead window",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                WrappingOptionGroup(
                                    options = listOf(
                                        "7" to "7 days",
                                        "14" to "14 days",
                                        "30" to "30 days",
                                        "60" to "60 days",
                                        "month_end" to "Month end"
                                    ),
                                    selected = calendarSettings.lookahead,
                                    onSelect = { value ->
                                        viewModel.patchDeviceSettings(
                                            PlinthPatchSettingsRequest(
                                                calendar = PlinthPatchCalendarSettings(lookahead = value)
                                            )
                                        )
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
                                    text = "Background sync interval",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                ConnectedOptionGroup(
                                    options = listOf(
                                        0 to "Manual",
                                        30 to "30m",
                                        60 to "1h",
                                        180 to "3h"
                                    ),
                                    selected = calendarSettings.syncIntervalMinutes,
                                    onSelect = { minutes ->
                                        viewModel.patchDeviceSettings(
                                            PlinthPatchSettingsRequest(
                                                calendar = PlinthPatchCalendarSettings(
                                                    syncIntervalMinutes = minutes
                                                )
                                            )
                                        )
                                    }
                                )
                            }

                            CalendarToggleRow(
                                title = "Sync birthdays",
                                subtitle = "Include birthdays from Contacts calendar",
                                checked = calendarSettings.syncBirthdays,
                                onCheckedChange = { checked ->
                                    viewModel.patchDeviceSettings(
                                        PlinthPatchSettingsRequest(
                                            calendar = PlinthPatchCalendarSettings(syncBirthdays = checked)
                                        )
                                    )
                                }
                            )

                            CalendarToggleRow(
                                title = "Sync Google Tasks",
                                subtitle = "Display upcoming tasks on your Plinth desk screen",
                                checked = calendarSettings.syncTasks,
                                onCheckedChange = { checked ->
                                    viewModel.patchDeviceSettings(
                                        PlinthPatchSettingsRequest(
                                            calendar = PlinthPatchCalendarSettings(syncTasks = checked)
                                        )
                                    )
                                }
                            )

                            CalendarToggleRow(
                                title = "Include undated tasks",
                                subtitle = "Show tasks that have no due date alongside upcoming tasks",
                                checked = calendarSettings.includeUndatedTasks,
                                enabled = calendarSettings.syncTasks,
                                onCheckedChange = { checked ->
                                    viewModel.patchDeviceSettings(
                                        PlinthPatchSettingsRequest(
                                            calendar = PlinthPatchCalendarSettings(includeUndatedTasks = checked)
                                        )
                                    )
                                }
                            )

                            CalendarToggleRow(
                                title = "Week starts on Monday",
                                subtitle = "Align Plinth's calendar agenda grid to Monday-Sunday",
                                checked = calendarSettings.weekStartMonday,
                                onCheckedChange = { checked ->
                                    viewModel.patchDeviceSettings(
                                        PlinthPatchSettingsRequest(
                                            calendar = PlinthPatchCalendarSettings(weekStartMonday = checked)
                                        )
                                    )
                                }
                            )

                            CalendarToggleRow(
                                title = "Auto-return from Calendar",
                                subtitle = "Return to Clock after idling on Calendar with no interaction",
                                checked = calendarSettings.idleTimeoutEnabled,
                                onCheckedChange = { checked ->
                                    viewModel.patchDeviceSettings(
                                        PlinthPatchSettingsRequest(
                                            calendar = PlinthPatchCalendarSettings(idleTimeoutEnabled = checked)
                                        )
                                    )
                                }
                            )

                            val timeoutMin = 5
                            val timeoutMax = 120
                            val timeoutSpan = (timeoutMax - timeoutMin).toFloat()
                            val timeoutFraction = ((calendarSettings.idleTimeoutSeconds - timeoutMin) / timeoutSpan)
                                .coerceIn(0f, 1f)
                            var draggingTimeout by remember { mutableStateOf(false) }
                            val timeoutState = remember { SliderState(value = timeoutFraction) }
                            LaunchedEffect(timeoutFraction, draggingTimeout) {
                                if (!draggingTimeout) {
                                    timeoutState.value = timeoutFraction
                                }
                            }
                            val displayedTimeoutSec = ((timeoutState.value * timeoutSpan).roundToInt() + timeoutMin)
                                .coerceIn(timeoutMin, timeoutMax)
                            val timeoutEnabled = calendarSettings.idleTimeoutEnabled
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Calendar idle timeout",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (timeoutEnabled) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                    Text(
                                        text = "${displayedTimeoutSec}s",
                                        style = MaterialTheme.typography.titleSmallEmphasized.tabular(),
                                        color = if (timeoutEnabled) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                                val timeoutInteraction = remember { MutableInteractionSource() }
                                Slider(
                                    state = timeoutState,
                                    enabled = timeoutEnabled,
                                    onValueChange = { frac ->
                                        draggingTimeout = true
                                        timeoutState.value = frac
                                    },
                                    onValueChangeFinished = {
                                        val target = ((timeoutState.value * timeoutSpan).roundToInt() + timeoutMin)
                                            .coerceIn(timeoutMin, timeoutMax)
                                        draggingTimeout = false
                                        if (target != calendarSettings.idleTimeoutSeconds) {
                                            viewModel.patchDeviceSettings(
                                                PlinthPatchSettingsRequest(
                                                    calendar = PlinthPatchCalendarSettings(idleTimeoutSeconds = target)
                                                )
                                            )
                                        }
                                    },
                                    interactionSource = timeoutInteraction,
                                    thumb = {
                                        SliderDefaults.Thumb(
                                            interactionSource = timeoutInteraction,
                                            enabled = timeoutEnabled,
                                            modifier = Modifier.height(28.dp)
                                        )
                                    },
                                    track = { st ->
                                        LinearWavyProgressIndicator(
                                            progress = { st.coercedValueAsFraction },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 4.dp),
                                            color = if (timeoutEnabled) {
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
                        }
                    }
                }
            }
        }
    }

    if (showDisconnectConfirm) {
        AlertDialog(
            onDismissRequest = { showDisconnectConfirm = false },
            icon = { Icon(Icons.Rounded.LinkOff, contentDescription = null) },
            title = { Text("Disconnect Google Calendar?") },
            text = {
                Text("Plinth will revoke its saved Google token and clear synced calendar events from the desk clock.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDisconnectConfirm = false
                        viewModel.disconnectCalendar()
                    }
                ) {
                    Text("Disconnect")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDisconnectConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun CalendarSectionCard(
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
private fun CalendarToggleRow(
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
            .then(
                if (enabled) Modifier.clickable { onCheckedChange(!checked) } else Modifier
            )
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = if (enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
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

@Composable
private fun CalendarVisibilityRow(
    calendar: PlinthCalendarInfo,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val fallbackColor = MaterialTheme.colorScheme.primary
    val swatchColor = remember(calendar.colorHex, fallbackColor) {
        runCatching { Color(AndroidColor.parseColor(calendar.colorHex)) }
            .getOrDefault(fallbackColor)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (enabled) Modifier.clickable { onToggle(!calendar.visible) } else Modifier
            ),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .drawBehind {
                        drawCircle(color = swatchColor)
                    }
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = calendar.summary.ifBlank { calendar.id },
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (calendar.isPrimary) {
                    Text(
                        text = "Primary calendar",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Switch(
                checked = calendar.visible,
                enabled = enabled,
                onCheckedChange = onToggle
            )
        }
    }
}

private fun formatSyncTimestamp(epochMillis: Long): String {
    val zdt = Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault())
    return DateTimeFormatter.ofPattern("MMM d, HH:mm", Locale.getDefault()).format(zdt)
}

private fun readUtf8JsonDocument(context: Context, uri: Uri): Result<String> {
    return runCatching {
        val cr = context.contentResolver
        var declaredSize = -1L
        cr.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                    declaredSize = cursor.getLong(sizeIdx)
                }
            }
        }
        if (declaredSize > MAX_CREDENTIALS_JSON_BYTES) {
            error("Selected file exceeds 512 KB JSON limit")
        }
        val bytes = cr.openInputStream(uri)?.use { input ->
            val data = input.readBytes()
            if (data.size.toLong() > MAX_CREDENTIALS_JSON_BYTES) {
                error("Selected file exceeds 512 KB JSON limit")
            }
            data
        } ?: error("Unable to open selected credentials file")
        val text = bytes.toString(Charsets.UTF_8).trim()
        require(text.startsWith("{")) { "Selected file is not a Google OAuth JSON object" }
        text
    }
}
