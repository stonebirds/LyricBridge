package com.leefly.lyricbridge.media

import android.content.ComponentName
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class MediaSessions(val players: List<String> = emptyList(), val playing: PlaybackSnapshot? = null)

class MediaNotificationListener : NotificationListenerService() {
    private val manager by lazy { getSystemService(MediaSessionManager::class.java) }
    private val component by lazy { ComponentName(this, MediaNotificationListener::class.java) }
    private val handler = Handler(Looper.getMainLooper())
    private val controllers = linkedMapOf<MediaSession.Token, Pair<MediaController, MediaController.Callback>>()
    private val activeListener = MediaSessionManager.OnActiveSessionsChangedListener { updateControllers(it.orEmpty()) }

    override fun onListenerConnected() {
        super.onListenerConnected()
        try {
            manager.addOnActiveSessionsChangedListener(activeListener, component, handler)
            updateControllers(manager.getActiveSessions(component))
        } catch (_: SecurityException) {
            clearControllers()
        }
    }

    override fun onListenerDisconnected() {
        clearControllers()
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        preferenceJob?.cancel()
        clearControllers()
        super.onDestroy()
    }

    private fun clearControllers() {
        manager.removeOnActiveSessionsChangedListener(activeListener)
        controllers.values.forEach { (controller, callback) -> controller.unregisterCallback(callback) }
        controllers.clear()
        mutableSessions.value = MediaSessions()
    }

    private fun updateControllers(active: List<MediaController>) {
        val activeTokens = active.mapTo(mutableSetOf()) { it.sessionToken }
        for (token in controllers.keys.toList()) {
            if (token in activeTokens) continue
            val (controller, callback) = controllers.remove(token) ?: continue
            controller.unregisterCallback(callback)
        }
        for (controller in active) {
            val token = controller.sessionToken
            if (token in controllers) continue
            val callback = object : MediaController.Callback() {
                override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
                override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
                override fun onSessionDestroyed() {
                    val (removed, registered) = controllers.remove(token) ?: return
                    removed.unregisterCallback(registered)
                    publish()
                }
            }
            controller.registerCallback(callback, handler)
            controllers[token] = controller to callback
        }
        publish()
    }

    private fun publish() {
        val snapshots = controllers.values.mapNotNull { (controller, _) -> controller.toSnapshot() }
        val selected = preferredPlayer
        val eligible = if (selected == null) snapshots else snapshots.filter { it.packageName == selected }
        mutableSessions.value = MediaSessions(
            players = snapshots.map { it.packageName }.distinct(),
            playing = eligible.firstOrNull { it.isPlaying } ?: eligible.firstOrNull(),
        )
    }

    private fun MediaController.toSnapshot(): PlaybackSnapshot? {
        val metadata = metadata ?: return null
        val state = playbackState
        val useDisplayTitle = packageName == "com.netease.cloudmusic"
        val title = metadata.text(
            if (useDisplayTitle) MediaMetadata.METADATA_KEY_DISPLAY_TITLE else MediaMetadata.METADATA_KEY_TITLE,
            if (useDisplayTitle) MediaMetadata.METADATA_KEY_TITLE else MediaMetadata.METADATA_KEY_DISPLAY_TITLE,
        ).ifBlank { return null }
        val artist = metadata.text(
            if (useDisplayTitle) MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE else MediaMetadata.METADATA_KEY_ARTIST,
            if (useDisplayTitle) MediaMetadata.METADATA_KEY_ARTIST else MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE,
        )
        return PlaybackSnapshot(
            packageName = packageName,
            title = title,
            artist = artist,
            durationMs = metadata.getLong(MediaMetadata.METADATA_KEY_DURATION),
            positionMs = state?.position?.takeIf { it >= 0 },
            updatedAtMs = state?.lastPositionUpdateTime ?: 0,
            speed = state?.playbackSpeed ?: 0f,
            isPlaying = state?.state == PlaybackState.STATE_PLAYING,
            mediaId = metadata.getString(MediaMetadata.METADATA_KEY_MEDIA_ID).orEmpty(),
        )
    }

    private fun MediaMetadata.text(vararg keys: String): String =
        keys.firstNotNullOfOrNull { getText(it)?.toString()?.trim()?.takeIf(String::isNotEmpty) }.orEmpty()

    companion object {
        private val mutableSessions = MutableStateFlow(MediaSessions())
        private val mutablePreferredPlayer = MutableStateFlow<String?>(null)
        val sessions = mutableSessions.asStateFlow()
        val playerPreference = mutablePreferredPlayer.asStateFlow()
        private val preferredPlayer get() = mutablePreferredPlayer.value

        fun selectPlayer(packageName: String?) {
            mutablePreferredPlayer.value = packageName
        }
    }

    private var preferenceJob: kotlinx.coroutines.Job? = null

    override fun onCreate() {
        super.onCreate()
        preferenceJob = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main.immediate).let { scope ->
            scope.launch { playerPreference.collect { publish() } }
        }
    }
}
