package com.finial.clock.ui.screens

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.finial.clock.domain.PlinthSoundOption
import com.finial.clock.ui.theme.tabular
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_SOUND_FILE_BYTES = 15L * 1024L * 1024L

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AlarmSoundsScreen(
    uiState: PlinthUiState,
    viewModel: PlinthViewModel,
    isPickerMode: Boolean,
    onSoundPicked: (PlinthSoundOption) -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val snackbarHostState = remember { SnackbarHostState() }
    val itemPlacementSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val fadeSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val uploadBadgeShape = MaterialShapes.Cookie7Sided.toShape()

    var localError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(uiState.endpoint?.key) {
        if (uiState.endpoint != null) {
            viewModel.refreshSounds()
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

    val openAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val readResult = withContext(Dispatchers.IO) {
                readAudioDocument(context, uri)
            }
            readResult.onSuccess { (filename, bytes, mime) ->
                viewModel.uploadAlarmSound(
                    filename = filename,
                    audioBytes = bytes,
                    mimeType = mime,
                    selectIntoDraft = isPickerMode
                )
            }.onFailure { err ->
                localError = err.message ?: "Unable to read selected audio file"
            }
        }
    }

    val sounds = uiState.sounds
    val selectedUri = uiState.editorData?.ringtoneUri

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
                            text = "Alarm sounds",
                            style = MaterialTheme.typography.headlineMediumEmphasized,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val folder = sounds?.soundsFolder.orEmpty()
                        if (folder.isNotBlank()) {
                            Text(
                                text = folder,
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
                    if (uiState.endpoint != null) {
                        IconButton(
                            onClick = { viewModel.refreshSounds() },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh Plinth sounds"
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
        PullToRefreshBox(
            isRefreshing = uiState.isSyncing || uiState.isUploadingSound,
            onRefresh = { viewModel.refreshSounds() },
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
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (uiState.isSyncing || uiState.isUploadingSound) {
                    item(key = "sounds_loading") {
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

                // Upload option pinned cleanly at the top per UX requirement
                item(key = "upload_sound_card") {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(placementSpec = itemPlacementSpec),
                        shape = MaterialTheme.shapes.extraLarge,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .background(
                                            color = MaterialTheme.colorScheme.secondaryContainer,
                                            shape = uploadBadgeShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AudioFile,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Upload your own sound",
                                        style = MaterialTheme.typography.titleMediumEmphasized
                                    )
                                    Text(
                                        text = "MP3, OGG, WAV, M4A, AAC, FLAC, OPUS · max 15 MB",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (sounds != null && !sounds.allFilesGranted) {
                                Surface(
                                    shape = MaterialTheme.shapes.large,
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.WarningAmber,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "Plinth does not have All Files Access granted on the clock device; custom storage uploads may be restricted.",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }

                            Button(
                                onClick = { openAudioLauncher.launch(arrayOf("audio/*")) },
                                enabled = uiState.endpoint != null && !uiState.isUploadingSound,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Upload,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (uiState.isUploadingSound) "Uploading to Plinth..." else "Choose audio file"
                                )
                            }
                        }
                    }
                }

                if (sounds != null) {
                    if (sounds.systemDefaults.isNotEmpty()) {
                        item(key = "header_defaults") {
                            SoundSectionHeader("Defaults", modifier = Modifier.animateItem(placementSpec = itemPlacementSpec))
                        }
                        items(
                            items = sounds.systemDefaults,
                            key = { "default:${it.uri ?: "null"}:${it.title}" }
                        ) { option ->
                            SoundOptionRow(
                                option = option,
                                isSelected = isPickerMode && selectedUri == option.uri,
                                isPickerMode = isPickerMode,
                                onSelect = {
                                    if (isPickerMode) onSoundPicked(option)
                                },
                                onDelete = null,
                                modifier = Modifier.animateItem(placementSpec = itemPlacementSpec)
                            )
                        }
                    }

                    if (sounds.uploadedFiles.isNotEmpty()) {
                        item(key = "header_uploaded") {
                            SoundSectionHeader("Uploaded to Plinth", modifier = Modifier.animateItem(placementSpec = itemPlacementSpec))
                        }
                        items(
                            items = sounds.uploadedFiles,
                            key = { "uploaded:${it.uri ?: it.relativePath}:${it.title}" }
                        ) { option ->
                            SoundOptionRow(
                                option = option,
                                isSelected = isPickerMode && selectedUri == option.uri,
                                isPickerMode = isPickerMode,
                                onSelect = {
                                    if (isPickerMode) onSoundPicked(option)
                                },
                                onDelete = { viewModel.deleteAlarmSound(option) },
                                modifier = Modifier.animateItem(placementSpec = itemPlacementSpec)
                            )
                        }
                    }

                    if (sounds.storageFiles.isNotEmpty()) {
                        item(key = "header_storage") {
                            SoundSectionHeader("Plinth internal storage", modifier = Modifier.animateItem(placementSpec = itemPlacementSpec))
                        }
                        items(
                            items = sounds.storageFiles,
                            key = { "storage:${it.uri ?: it.relativePath}:${it.title}" }
                        ) { option ->
                            SoundOptionRow(
                                option = option,
                                isSelected = isPickerMode && selectedUri == option.uri,
                                isPickerMode = isPickerMode,
                                onSelect = {
                                    if (isPickerMode) onSoundPicked(option)
                                },
                                onDelete = null,
                                modifier = Modifier.animateItem(placementSpec = itemPlacementSpec)
                            )
                        }
                    }

                    if (sounds.systemTones.isNotEmpty()) {
                        item(key = "header_system") {
                            SoundSectionHeader("System alarm tones", modifier = Modifier.animateItem(placementSpec = itemPlacementSpec))
                        }
                        items(
                            items = sounds.systemTones,
                            key = { "tone:${it.uri ?: it.title}" }
                        ) { option ->
                            SoundOptionRow(
                                option = option,
                                isSelected = isPickerMode && selectedUri == option.uri,
                                isPickerMode = isPickerMode,
                                onSelect = {
                                    if (isPickerMode) onSoundPicked(option)
                                },
                                onDelete = null,
                                modifier = Modifier.animateItem(placementSpec = itemPlacementSpec)
                            )
                        }
                    }
                } else if (!uiState.isSyncing) {
                    item(key = "sounds_empty") {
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
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "No sounds loaded from Plinth",
                                    style = MaterialTheme.typography.titleMediumEmphasized
                                )
                                Text(
                                    text = "Pull down to refresh sound options from your Plinth clock.",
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
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SoundSectionHeader(
    title: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMediumEmphasized,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(horizontal = 4.dp, vertical = 2.dp)
    )
}

@Composable
private fun SoundOptionRow(
    option: PlinthSoundOption,
    isSelected: Boolean,
    isPickerMode: Boolean,
    onSelect: () -> Unit,
    onDelete: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val containerColor = if (isSelected) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val contentColor = if (isSelected) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (isPickerMode) {
                    Modifier.clickable(onClick = onSelect)
                } else {
                    Modifier
                }
            ),
        shape = MaterialTheme.shapes.large,
        color = containerColor,
        contentColor = contentColor
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = when {
                    isPickerMode && isSelected -> Icons.Rounded.CheckCircle
                    isPickerMode -> Icons.Rounded.RadioButtonUnchecked
                    option.uri == "" -> Icons.Rounded.NotificationsOff
                    option.category.equals("storage", ignoreCase = true) -> Icons.Rounded.Folder
                    else -> Icons.Rounded.MusicNote
                },
                contentDescription = null,
                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = option.title.ifBlank { "Alarm sound" },
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val metaParts = buildList {
                    if (option.relativePath.isNotBlank()) add(option.relativePath)
                    if (option.sizeBytes > 0L) add(formatByteSize(option.sizeBytes))
                }.joinToString(" · ")
                if (metaParts.isNotBlank()) {
                    Text(
                        text = metaParts,
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (onDelete != null) {
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete uploaded sound ${option.title}"
                    )
                }
            }
        }
    }
}

private fun readAudioDocument(context: Context, uri: Uri): Result<Triple<String, ByteArray, String>> {
    return runCatching {
        val cr = context.contentResolver
        var fileName = "alarm.mp3"
        var declaredSize = -1L
        cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) {
                    cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { fileName = it }
                }
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                    declaredSize = cursor.getLong(sizeIdx)
                }
            }
        }
        if (declaredSize > MAX_SOUND_FILE_BYTES) {
            error("Selected file exceeds Plinth's 15 MB upload limit")
        }
        val bytes = cr.openInputStream(uri)?.use { input ->
            val data = input.readBytes()
            if (data.size.toLong() > MAX_SOUND_FILE_BYTES) {
                error("Selected file exceeds Plinth's 15 MB upload limit")
            }
            data
        } ?: error("Unable to open selected file")
        val mime = cr.getType(uri) ?: "audio/mpeg"
        Triple(fileName, bytes, mime)
    }
}

private fun formatByteSize(bytes: Long): String {
    return when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> "${(bytes / 1024.0).toInt().coerceAtLeast(1)} KB"
        else -> String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    }
}
