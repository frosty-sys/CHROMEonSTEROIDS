package com.frostysys

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Lightweight NotificationListenerService enabling MediaSessionManager.getActiveSessions()
 * for the optional Now Playing mini-player widget.
 */
class RnaMediaNotificationListenerService : NotificationListenerService() {
    override fun onListenerConnected() {
        super.onListenerConnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        // Not used; media state is read directly from MediaSessionManager
    }
}
