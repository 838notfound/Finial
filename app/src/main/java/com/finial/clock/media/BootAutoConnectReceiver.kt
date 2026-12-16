package com.finial.clock.media

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.finial.clock.FinialApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Automatically wakes Finial after device boot or package update so cached/LAN Plinth discovery
 * and media bridging reconnect without requiring manual launch when autostart is permitted.
 */
class BootAutoConnectReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }
        val app = context.applicationContext as? FinialApplication ?: return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                app.container.mediaBridgeController.onBootOrPackageReplaced()
            } finally {
                pendingResult.finish()
            }
        }
    }
}
