package com.leefly.lyricbridge.sync

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.leefly.lyricbridge.MainActivity
import com.leefly.lyricbridge.R
import com.leefly.lyricbridge.device.PairedScreen
import com.leefly.lyricbridge.device.PairedScreenStore
import com.leefly.lyricbridge.device.wifi.LanNetwork
import com.leefly.lyricbridge.device.wifi.ScreenLyricsClient
import com.leefly.lyricbridge.device.wifi.ScreenLyricsUpdate
import com.leefly.lyricbridge.lyrics.LocalLyrics
import com.leefly.lyricbridge.lyrics.LrcDocument
import com.leefly.lyricbridge.lyrics.LrcLibLyrics
import com.leefly.lyricbridge.lyrics.LyricFrame
import com.leefly.lyricbridge.lyrics.frameAt
import com.leefly.lyricbridge.media.MediaAccess
import com.leefly.lyricbridge.media.MediaSessionSource
import com.leefly.lyricbridge.media.PlaybackSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.min

class ScreenLyricsSyncService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var media: MediaSessionSource
    private lateinit var pairedScreens: PairedScreenStore
    private lateinit var localNetwork: LanNetwork
    private lateinit var lyrics: LocalLyrics
    private lateinit var notifications: NotificationManager
    private var syncJob: Job? = null
    private var stopJob: Job? = null
    private var notificationText: String? = null

    override fun onCreate() {
        super.onCreate()
        media = MediaSessionSource.get(this)
        pairedScreens = PairedScreenStore(this)
        localNetwork = LanNetwork(this)
        lyrics = LocalLyrics(this)
        notifications = getSystemService(NotificationManager::class.java)
        notifications.createNotificationChannel(
            NotificationChannel(
                notificationChannel,
                "桌面屏歌词同步",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "保持音乐歌词和播放进度在后台同步到桌面屏"
                setShowBadge(false)
            },
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == actionStop) {
            stopSynchronizing()
            return START_NOT_STICKY
        }
        if (intent?.action == actionStart || isRequested(this)) {
            startSynchronizing()
            return START_STICKY
        }
        stopSelf()
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        syncJob?.cancel()
        stopJob?.cancel()
        serviceScope.coroutineContext[Job]?.cancel()
        media.setSyncActive(false)
        if (!isRequested(this)) ScreenSyncState.publish(false, "已停止同步")
        super.onDestroy()
    }

    private fun startSynchronizing() {
        preferences(this).edit().putBoolean(preferenceEnabled, true).apply()
        stopJob?.cancel()
        stopJob = null
        startInForeground("正在准备歌词同步")
        if (syncJob?.isActive == true) return
        media.setSyncActive(true)
        syncJob = serviceScope.launch { synchronize() }
    }

    private fun stopSynchronizing() {
        preferences(this).edit().putBoolean(preferenceEnabled, false).apply()
        syncJob?.cancel()
        syncJob = null
        media.setSyncActive(false)
        ScreenSyncState.publish(false, "已停止同步")
        stopJob?.cancel()
        stopJob = serviceScope.launch {
            sendInactive(pairedScreens.load())
            if (isRequested(this@ScreenLyricsSyncService)) return@launch
            ServiceCompat.stopForeground(this@ScreenLyricsSyncService, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private suspend fun synchronize() {
        var activeScreen: PairedScreen? = null
        var trackKey: String? = null
        var document: LrcDocument? = null
        var offsetMs = 0L
        var lastDelivery: DeliveryKey? = null
        var retryAtMs = 0L
        var failures = 0
        var screenCheckedAtMs = 0L
        var activeTarget: String? = null

        while (currentCoroutineContext().isActive) {
            val now = SystemClock.elapsedRealtime()
            if (activeScreen == null || now - screenCheckedAtMs >= screenRefreshMs) {
                val refreshed = pairedScreens.load()
                val refreshedTarget = refreshed?.let { screen ->
                    val address = screen.address
                    "${screen.deviceId}:${address?.host.orEmpty()}:${address?.port ?: 0}"
                }
                if (refreshedTarget != activeTarget) {
                    lastDelivery = null
                    activeTarget = refreshedTarget
                }
                activeScreen = refreshed
                screenCheckedAtMs = now
            }
            val screen = activeScreen
            if (screen == null) {
                publish("请先在设备页连接桌面屏")
                delay(idlePollMs)
                continue
            }
            val screenAddress = screen.address
            if (screenAddress == null) {
                publish("蓝牙已配对，请在设备页搜索同网络设备以恢复歌词同步")
                delay(idlePollMs)
                continue
            }

            val sessions = media.sessions.value
            val playback = sessions.playing
            if (playback == null) {
                val status = when (sessions.access) {
                    MediaAccess.Waiting -> "正在读取播放器"
                    MediaAccess.NeedsPermission -> "需要开启通知使用权"
                    MediaAccess.Unavailable -> "暂时无法读取播放器"
                    MediaAccess.Ready -> "等待播放器开始播放"
                }
                publish(status)
                if (trackKey != null) sendInactive(screen)
                trackKey = null
                document = null
                lastDelivery = null
                delay(idlePollMs)
                continue
            }

            if (trackKey != playback.trackKey) {
                trackKey = playback.trackKey
                lastDelivery = null
                failures = 0
                retryAtMs = 0
                publish("正在加载 ${playback.title} 的歌词")
                document = loadLyrics(playback)
                offsetMs = lyrics.offset(playback.trackKey)
            }

            val positionMs = playback.positionAt(now) ?: 0L
            val frame = document?.frameAt(positionMs, offsetMs)
            val update = playback.toScreenUpdate(frame, positionMs)
            val delivery = DeliveryKey(
                trackKey = playback.trackKey,
                title = playback.title,
                artist = playback.artist,
                previous = frame?.previous.orEmpty(),
                current = frame?.current.orEmpty(),
                next = frame?.next.orEmpty(),
                playing = playback.isPlaying,
                positionBucket = positionMs / progressRefreshMs,
            )

            if (delivery != lastDelivery && now >= retryAtMs) {
                try {
                    withContext(Dispatchers.IO) {
                        ScreenLyricsClient.send(localNetwork.forAddress(screenAddress), screen, update)
                    }
                    failures = 0
                    retryAtMs = 0
                    lastDelivery = delivery
                    publish(if (frame == null) "已连接桌面屏，等待同步歌词" else "正在后台同步到桌面屏")
                } catch (exception: CancellationException) {
                    throw exception
                } catch (_: Exception) {
                    failures++
                    val backoff = min(maximumRetryMs, initialRetryMs shl min(failures - 1, 3))
                    retryAtMs = SystemClock.elapsedRealtime() + backoff
                    activeScreen = null
                    publish("同步中断，正在重试")
                }
            }
            delay(activePollMs)
        }
    }

    private suspend fun loadLyrics(playback: PlaybackSnapshot): LrcDocument? = withContext(Dispatchers.IO) {
        lyrics.load(playback.trackKey)
            ?: lyrics.loadOnline(playback.trackKey)
            ?: if (onlineLyricsEnabled() && playback.artist.isNotBlank()) {
                runCatching {
                    LrcLibLyrics.find(playback.title, playback.artist, playback.durationMs)
                        ?.let { contents -> lyrics.saveOnline(playback.trackKey, contents) }
                }.getOrNull()
            } else {
                null
            }
    }

    private fun onlineLyricsEnabled(): Boolean =
        getSharedPreferences("lyrics", Context.MODE_PRIVATE).getBoolean("online_enabled", false)

    private suspend fun sendInactive(screen: PairedScreen?) {
        val address = screen?.address ?: return
        try {
            withContext(Dispatchers.IO) {
                ScreenLyricsClient.send(
                    localNetwork.forAddress(address),
                    screen,
                    ScreenLyricsUpdate(active = false),
                )
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            // Stopping the local service must not be blocked by an unreachable screen.
        }
    }

    private fun publish(status: String) {
        ScreenSyncState.publish(true, status)
        if (notificationText == status) return
        notificationText = status
        notifications.notify(notificationId, notification(status))
    }

    private fun startInForeground(status: String) {
        notificationText = status
        ServiceCompat.startForeground(
            this,
            notificationId,
            notification(status),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
        )
        ScreenSyncState.publish(true, status)
    }

    private fun notification(status: String): Notification {
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopSync = PendingIntent.getService(
            this,
            1,
            Intent(this, ScreenLyricsSyncService::class.java).setAction(actionStop),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, notificationChannel)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("LyricBridge 正在同步歌词")
            .setContentText(status)
            .setContentIntent(openApp)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(0, "停止同步", stopSync)
            .build()
    }

    private fun PlaybackSnapshot.toScreenUpdate(frame: LyricFrame?, positionMs: Long) = ScreenLyricsUpdate(
        active = true,
        title = title,
        artist = artist,
        previous = frame?.previous.orEmpty(),
        current = frame?.current.orEmpty(),
        next = frame?.next.orEmpty(),
        positionMs = positionMs,
        durationMs = durationMs,
        playing = isPlaying,
    )

    private data class DeliveryKey(
        val trackKey: String,
        val title: String,
        val artist: String,
        val previous: String,
        val current: String,
        val next: String,
        val playing: Boolean,
        val positionBucket: Long,
    )

    companion object {
        private const val actionStart = "com.leefly.lyricbridge.sync.START"
        private const val actionStop = "com.leefly.lyricbridge.sync.STOP"
        private const val preferenceEnabled = "screen_sync_enabled"
        private const val notificationChannel = "screen_lyrics_sync"
        private const val notificationId = 4101
        private const val activePollMs = 100L
        private const val idlePollMs = 500L
        private const val progressRefreshMs = 500L
        private const val screenRefreshMs = 5_000L
        private const val initialRetryMs = 500L
        private const val maximumRetryMs = 5_000L

        fun start(context: Context) {
            preferences(context).edit().putBoolean(preferenceEnabled, true).apply()
            ContextCompat.startForegroundService(
                context,
                Intent(context, ScreenLyricsSyncService::class.java).setAction(actionStart),
            )
        }

        fun stop(context: Context) {
            preferences(context).edit().putBoolean(preferenceEnabled, false).apply()
            context.startService(Intent(context, ScreenLyricsSyncService::class.java).setAction(actionStop))
        }

        fun isRequested(context: Context): Boolean =
            preferences(context).getBoolean(preferenceEnabled, false)

        private fun preferences(context: Context) =
            context.getSharedPreferences("screen_sync", Context.MODE_PRIVATE)
    }
}
