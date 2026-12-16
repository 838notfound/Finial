package com.finial.clock.media

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.runtime.Immutable
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri

@Immutable
data class BackgroundPermissionHealth(
    val hasNotificationAccess: Boolean,
    val isIgnoringBatteryOptimizations: Boolean,
    val hasOemAutoStartScreen: Boolean,
    val oemLabel: String?
) {
    val allCoreGranted: Boolean
        get() = hasNotificationAccess && isIgnoringBatteryOptimizations
}

object BackgroundPermissionHelper {

    fun checkHealth(context: Context): BackgroundPermissionHealth {
        val oemMatch = findOemAutoStartComponent(context)
        return BackgroundPermissionHealth(
            hasNotificationAccess = hasNotificationAccess(context),
            isIgnoringBatteryOptimizations = isIgnoringBatteryOptimizations(context),
            hasOemAutoStartScreen = oemMatch != null,
            oemLabel = oemMatch?.second
        )
    }

    fun hasNotificationAccess(context: Context): Boolean {
        return NotificationManagerCompat.getEnabledListenerPackages(context)
            .contains(context.packageName)
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val powerManager = context.getSystemService(PowerManager::class.java) ?: return false
        return powerManager.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun notificationListenerSettingsIntent(context: Context): Intent {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val detailIntent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).apply {
                putExtra(
                    Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                    ComponentName(context, PlinthMediaListenerService::class.java).flattenToString()
                )
            }
            if (context.packageManager.resolveActivity(detailIntent, 0) != null) {
                return detailIntent
            }
        }
        return Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
    }

    fun batteryOptimizationIntent(context: Context): Intent {
        val requestIntent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = "package:${context.packageName}".toUri()
        }
        if (context.packageManager.resolveActivity(requestIntent, 0) != null) {
            return requestIntent
        }
        return Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    }

    fun oemAutoStartIntent(context: Context): Intent {
        return findOemAutoStartComponent(context)?.first
            ?: Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = "package:${context.packageName}".toUri()
            }
    }

    private fun findOemAutoStartComponent(context: Context): Pair<Intent, String>? {
        val candidates = listOf(
            ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity") to "Xiaomi / HyperOS Autostart",
            ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity") to "ColorOS / Realme Autostart",
            ComponentName("com.oplus.safecenter", "com.oplus.safecenter.permission.startup.StartupAppListActivity") to "OnePlus / OxygenOS Autostart",
            ComponentName("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity") to "Oppo / ColorOS Autostart",
            ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity") to "iQOO / Funtouch Autostart",
            ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity") to "Vivo Background Start",
            ComponentName("com.asus.mobilemanager", "com.asus.mobilemanager.entry.FunctionActivity") to "ASUS Auto-Start Manager",
            ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity") to "Huawei App Launch",
            ComponentName("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity") to "Samsung Background Limits"
        )
        val pm = context.packageManager
        for ((component, label) in candidates) {
            val intent = Intent().setComponent(component)
            if (pm.resolveActivity(intent, 0) != null) {
                return intent to label
            }
        }
        return null
    }
}
