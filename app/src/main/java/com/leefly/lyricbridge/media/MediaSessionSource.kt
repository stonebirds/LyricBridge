package com.leefly.lyricbridge.media

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class MediaAccess { Waiting, NeedsPermission, Unavailable, Ready }

data class MediaSessions(
    val access: MediaAccess = MediaAccess.Waiting,
    val players: List<String> = emptyList(),
    val selectedPlayer: String? = null,
    val playing: PlaybackSnapshot? = null,
)

class MediaSessionSource private constructor(private val context: Context) {
    private val manager = context.getSystemService(MediaSessionManager::class.java)
    private val component = ComponentName(context, MediaNotificationListener::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val controllers = linkedMapOf<MediaSession.Token, Pair<MediaController, MediaController.Callback>>()
    private var sessionOrder = emptyList<MediaSession.Token>()
    private val activeListener = MediaSessionManager.OnActiveSessionsChangedListener { active ->
        if (monitoring) updateControllers(active.orEmpty())
    }
    private val preferences = context.getSharedPreferences("media", Context.MODE_PRIVATE)
    private var selected = preferences.getString("player", null)
    private var installedPlayers = emptyList<String>()
    private var foreground = false
    private var syncActive = false
    private var listenerConnected = false
    private var monitoring = false
    private val mutableSessions = MutableStateFlow(MediaSessions(selectedPlayer = selected))
    val sessions = mutableSessions.asStateFlow()

    fun setForeground(value: Boolean) {
        foreground = value
        refresh()
    }

    fun setSyncActive(value: Boolean) {
        syncActive = value
        refresh()
    }

    internal fun setListenerConnected(value: Boolean) {
        listenerConnected = value
        refresh()
    }

    fun selectPlayer(packageName: String?) {
        if (selected == packageName) return
        selected = packageName
        preferences.edit().putString("player", packageName).apply()
        publish(mutableSessions.value.access)
    }

    fun refresh() {
        if (!foreground && !syncActive && !listenerConnected) {
            release()
            return
        }
        installedPlayers = supportedPlayers.filter(::isInstalled)
        if (context.packageName !in NotificationManagerCompat.getEnabledListenerPackages(context)) {
            release()
            publish(MediaAccess.NeedsPermission)
            return
        }

        try {
            // Access can already be granted while Android is still binding the listener service.
            if (!monitoring) {
                manager.addOnActiveSessionsChangedListener(activeListener, component, handler)
                monitoring = true
            }
            updateControllers(manager.getActiveSessions(component))
        } catch (_: SecurityException) {
            release()
            publish(MediaAccess.Unavailable)
        }
    }

    private fun release() {
        if (monitoring) {
            monitoring = false
            manager.removeOnActiveSessionsChangedListener(activeListener)
        }
        controllers.values.forEach { (controller, callback) -> controller.unregisterCallback(callback) }
        controllers.clear()
        sessionOrder = emptyList()
    }

    private fun updateControllers(active: List<MediaController>) {
        sessionOrder = active.map { it.sessionToken }
        val activeTokens = sessionOrder.toSet()
        for (token in controllers.keys.toList()) {
            if (token in activeTokens) continue
            val (controller, callback) = controllers.remove(token) ?: continue
            controller.unregisterCallback(callback)
        }
        for (controller in active) {
            val token = controller.sessionToken
            if (token in controllers) continue
            val callback = object : MediaController.Callback() {
                override fun onMetadataChanged(metadata: MediaMetadata?) {
                    if (token in controllers) publish(MediaAccess.Ready)
                }

                override fun onPlaybackStateChanged(state: PlaybackState?) {
                    if (token in controllers) publish(MediaAccess.Ready)
                }

                override fun onSessionDestroyed() {
                    val (removed, registered) = controllers.remove(token) ?: return
                    removed.unregisterCallback(registered)
                    publish(MediaAccess.Ready)
                }
            }
            controllers[token] = controller to callback
            controller.registerCallback(callback, handler)
        }
        publish(MediaAccess.Ready)
    }

    private fun publish(access: MediaAccess) {
        val active = sessionOrder.mapNotNull { controllers[it]?.first }
        val snapshots = active.mapNotNull { it.toSnapshot() }
        mutableSessions.value = MediaSessions(
            access = access,
            players = (active.map { it.packageName } + installedPlayers + listOfNotNull(selected)).distinct(),
            selectedPlayer = selected,
            playing = selectPlayback(snapshots, selected),
        )
    }

    private fun isInstalled(packageName: String): Boolean = try {
        context.packageManager.getApplicationInfo(packageName, 0).enabled
    } catch (_: PackageManager.NameNotFoundException) {
        false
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
        private val supportedPlayers = listOf("com.tencent.qqmusic", "com.netease.cloudmusic")
        private var instance: MediaSessionSource? = null

        // Both Android entry points and the UI use this source on the main thread.
        fun get(context: Context): MediaSessionSource =
            instance ?: MediaSessionSource(context.applicationContext).also { instance = it }
    }
}

internal fun selectPlayback(snapshots: List<PlaybackSnapshot>, player: String?): PlaybackSnapshot? {
    val eligible = if (player == null) snapshots else snapshots.filter { it.packageName == player }
    return eligible.firstOrNull { it.isPlaying } ?: eligible.firstOrNull()
}
