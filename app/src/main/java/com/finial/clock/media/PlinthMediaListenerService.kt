package com.finial.clock.media

import android.service.notification.NotificationListenerService
import com.finial.clock.FinialApplication

/**
 * Bound automatically by Android when Notification Access is granted. Provides system permission
 * for [android.media.session.MediaSessionManager] and keeps Plinth media bridging active even when
 * Finial is backgrounded or freshly booted.
 */
class PlinthMediaListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        val app = applicationContext as? FinialApplication ?: return
        app.container.mediaBridgeController.onNotificationListenerConnected()
    }

    override fun onListenerDisconnected() {
        val app = applicationContext as? FinialApplication
        app?.container?.mediaBridgeController?.onNotificationListenerDisconnected()
        super.onListenerDisconnected()
    }
}
