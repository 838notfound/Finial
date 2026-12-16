package com.finial.clock.ui.screens

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.finial.clock.ui.components.BackgroundPermissionChecklist
import com.finial.clock.ui.theme.tabular

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DevicesScreen(
    uiState: PlinthUiState,
    viewModel: PlinthViewModel,
    bottomOverlayClearance: Dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val itemPlacementSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val spatialSizeSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntSize>()
    val fadeSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    var manualHostPort by rememberSaveable(uiState.endpoint?.key) {
        mutableStateOf(uiState.endpoint?.key ?: "")
    }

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
                    Text(
                        text = "Devices",
                        style = MaterialTheme.typography.headlineMediumEmphasized
                    )
                },
                scrollBehavior = scrollBehavior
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
                bottom = bottomOverlayClearance + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (uiState.endpoint != null) {
                item(key = "active_server") {
                    val endpoint = uiState.endpoint
                    val status = uiState.status
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(placementSpec = itemPlacementSpec)
                            .animateContentSize(animationSpec = spatialSizeSpec),
                        shape = MaterialTheme.shapes.extraLarge,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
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
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(imageVector = Icons.Rounded.CheckCircle, contentDescription = null)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = endpoint.serviceName ?: "Manual Plinth Endpoint",
                                        style = MaterialTheme.typography.titleMediumEmphasized
                                    )
                                    Text(
                                        text = endpoint.baseUrl,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }

                            if (status != null) {
                                Surface(
                                    shape = MaterialTheme.shapes.large,
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.45f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        DiagnosticRow("Server", "${status.app} API v${status.apiVersion}")
                                        DiagnosticRow("Bound port", "${status.serverPort}")
                                        DiagnosticRow("Timezone", status.timezone)
                                        DiagnosticRow("Clock format", if (status.use24Hour) "24-hour" else "12-hour")
                                        DiagnosticRow(
                                            "Defaults",
                                            "${status.defaultSnoozeMinutes}m snooze · Ramp ${if (status.defaultVolumeRamp) "on" else "off"}"
                                        )
                                        DiagnosticRow("PIN auth", if (status.authRequired) "Enabled" else "Off")
                                        status.media?.let { statusMedia ->
                                            DiagnosticRow(
                                                "Media bridge",
                                                if (statusMedia.active) {
                                                    statusMedia.title.ifBlank { "Active" }
                                                } else {
                                                    "Idle"
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, endpoint.baseUrl.toUri()))
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.OpenInBrowser,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Web UI")
                                }
                                TextButton(onClick = { viewModel.clearSavedPin() }) {
                                    Text("Clear PIN")
                                }
                                TextButton(onClick = { viewModel.disconnect() }) {
                                    Icon(
                                        imageVector = Icons.Rounded.LinkOff,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Disconnect")
                                }
                            }
                        }
                    }
                }
            }

            item(key = "lan_discovery") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItem(placementSpec = itemPlacementSpec)
                        .animateContentSize(animationSpec = spatialSizeSpec),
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
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "LAN discovery",
                                    style = MaterialTheme.typography.titleMediumEmphasized
                                )
                                Text(
                                    text = "Service type _plinth-alarm._tcp.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (uiState.isDiscovering) {
                                LoadingIndicator(modifier = Modifier.size(28.dp))
                            }
                        }

                        if (uiState.discoveredEndpoints.isEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WifiFind,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = "No Plinth clocks found yet. Enable LAN Alarm Web UI in Plinth Settings or enter host:port below.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            uiState.discoveredEndpoints.forEach { ep ->
                                val isCurrent = uiState.endpoint?.key == ep.key
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { viewModel.selectDiscoveredEndpoint(ep) },
                                    shape = MaterialTheme.shapes.large,
                                    color = if (isCurrent) {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainer
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 56.dp)
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(imageVector = Icons.Rounded.Router, contentDescription = null)
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = ep.serviceName ?: "Plinth",
                                                style = MaterialTheme.typography.titleSmall
                                            )
                                            Text(
                                                text = ep.baseUrl,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            text = if (isCurrent) "Connected" else "Connect",
                                            style = MaterialTheme.typography.labelLargeEmphasized,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(key = "manual_connect") {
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
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Manual host:port",
                            style = MaterialTheme.typography.titleMediumEmphasized
                        )
                        OutlinedTextField(
                            value = manualHostPort,
                            onValueChange = { manualHostPort = it },
                            label = { Text("Plinth address") },
                            placeholder = { Text("e.g. 192.168.1.42:8420") },
                            singleLine = true,
                            isError = uiState.manualEntryError != null,
                            supportingText = {
                                Text(
                                    uiState.manualEntryError
                                        ?: "Use when Wi-Fi AP isolation blocks mDNS multicast"
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            SplitButtonLayout(
                                leadingButton = {
                                    SplitButtonDefaults.LeadingButton(
                                        onClick = { viewModel.connectManual(manualHostPort) },
                                        enabled = manualHostPort.isNotBlank()
                                    ) {
                                        Text(
                                            text = "Connect",
                                            style = MaterialTheme.typography.labelLargeEmphasized
                                        )
                                    }
                                },
                                trailingButton = {
                                    SplitButtonDefaults.TrailingButton(
                                        onClick = { viewModel.startDiscovery() }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = "Rescan LAN"
                                        )
                                    }
                                }
                            )
                        }
                    }
                }
            }

            item(key = "autostart_reliability") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItem(placementSpec = itemPlacementSpec)
                        .animateContentSize(animationSpec = spatialSizeSpec),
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
                                    text = "Reconnect on boot & Wi-Fi and keep remote command sync active",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Switch(
                                checked = uiState.settings.autoConnectOnBootAndWifi,
                                onCheckedChange = { viewModel.setAutoConnectOnBootAndWifi(it) }
                            )
                        }

                        AnimatedVisibility(
                            visible = uiState.settings.autoConnectOnBootAndWifi ||
                                !uiState.backgroundPermissions.allCoreGranted,
                            enter = fadeIn(fadeSpec) + expandVertically(spatialSizeSpec),
                            exit = fadeOut(fadeSpec) + shrinkVertically(spatialSizeSpec)
                        ) {
                            BackgroundPermissionChecklist(permissions = uiState.backgroundPermissions)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagnosticRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.tabular()
        )
    }
}
