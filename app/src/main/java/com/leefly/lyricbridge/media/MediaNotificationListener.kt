package com.leefly.lyricbridge.media

import android.service.notification.NotificationListenerService

class MediaNotificationListener : NotificationListenerService() {
    override fun onListenerConnected() {
        super.onListenerConnected()
        MediaSessionSource.get(this).setListenerConnected(true)
    }

    override fun onListenerDisconnected() {
        MediaSessionSource.get(this).setListenerConnected(false)
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        MediaSessionSource.get(this).setListenerConnected(false)
        super.onDestroy()
    }
}
