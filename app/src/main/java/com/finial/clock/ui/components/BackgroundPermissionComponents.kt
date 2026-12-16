package com.finial.clock.ui.components

import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.finial.clock.media.BackgroundPermissionHealth
import com.finial.clock.media.BackgroundPermissionHelper

@Composable
fun BackgroundPermissionChecklist(
    permissions: BackgroundPermissionHealth,
    modifier: Modifier = Modifier,
    rowContainerColor: Color = MaterialTheme.colorScheme.surfaceContainer
) {
    val context = LocalContext.current
    fun launch(intent: Intent) {
        runCatching { context.startActivity(intent) }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BackgroundPermissionRow(
            icon = Icons.Rounded.NotificationsActive,
            title = "Notification access",
            subtitle = if (permissions.hasNotificationAccess) {
                "Granted — MediaSession bridge stays bound across restarts"
            } else {
                "Required for automatic phone media detection and Plinth control"
            },
            granted = permissions.hasNotificationAccess,
            showCheck = true,
            actionLabel = if (permissions.hasNotificationAccess) "Review" else "Enable",
            actionEnabled = true,
            containerColor = rowContainerColor,
            onAction = {
                launch(BackgroundPermissionHelper.notificationListenerSettingsIntent(context))
            }
        )

        BackgroundPermissionRow(
            icon = Icons.Rounded.BatteryChargingFull,
            title = "Unrestricted battery",
            subtitle = if (permissions.isIgnoringBatteryOptimizations) {
                "Granted — LAN auto-connect & command sync exempt from Doze"
            } else {
                "Recommended so background Wi-Fi reconnection works reliably"
            },
            granted = permissions.isIgnoringBatteryOptimizations,
            showCheck = true,
            actionLabel = if (permissions.isIgnoringBatteryOptimizations) "Allowed" else "Allow",
            actionEnabled = !permissions.isIgnoringBatteryOptimizations,
            containerColor = rowContainerColor,
            onAction = {
                launch(BackgroundPermissionHelper.batteryOptimizationIntent(context))
            }
        )

        BackgroundPermissionRow(
            icon = Icons.Rounded.Security,
            title = permissions.oemLabel ?: "App startup & background settings",
            subtitle = if (permissions.hasOemAutoStartScreen) {
                "Allow autostart so Finial reconnects automatically after reboot"
            } else {
                "Review OS battery and background launch permissions"
            },
            granted = false,
            showCheck = false,
            actionLabel = "Open",
            actionEnabled = true,
            containerColor = rowContainerColor,
            onAction = {
                launch(BackgroundPermissionHelper.oemAutoStartIntent(context))
            }
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BackgroundPermissionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    showCheck: Boolean,
    actionLabel: String,
    actionEnabled: Boolean,
    containerColor: Color,
    onAction: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fadeSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()

    Surface(
        shape = MaterialTheme.shapes.large,
        color = containerColor,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AnimatedContent(
                targetState = granted && showCheck,
                transitionSpec = { fadeIn(fadeSpec) togetherWith fadeOut(fadeSpec) },
                label = "permissionIcon"
            ) { isChecked ->
                Icon(
                    imageVector = if (isChecked) Icons.Rounded.CheckCircle else icon,
                    contentDescription = null,
                    tint = if (isChecked) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FilledTonalButton(
                onClick = onAction,
                enabled = actionEnabled
            ) {
                Text(actionLabel)
            }
        }
    }
}
