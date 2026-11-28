package com.leefly.lyricbridge.ui.musicscreen

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.leefly.lyricbridge.device.PairedScreenStore
import com.leefly.lyricbridge.lyrics.LocalLyrics
import com.leefly.lyricbridge.lyrics.LrcLibLyrics
import com.leefly.lyricbridge.lyrics.LrcDocument
import com.leefly.lyricbridge.lyrics.LyricFrame
import com.leefly.lyricbridge.lyrics.frameAt
import com.leefly.lyricbridge.media.MediaAccess
import com.leefly.lyricbridge.media.MediaSessionSource
import com.leefly.lyricbridge.media.PlaybackSnapshot
import com.leefly.lyricbridge.sync.ScreenLyricsSyncService
import com.leefly.lyricbridge.sync.ScreenSyncState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MusicScreenState(
    val playback: PlaybackSnapshot?,
    val mediaAccess: MediaAccess,
    val players: List<String>,
    val selectedPlayer: String?,
    val onSelectPlayer: (String?) -> Unit,
    val onRefreshPlayer: () -> Unit,
    val positionMs: Long?,
    val frame: LyricFrame?,
    val lyricLoaded: Boolean,
    val offsetMs: Long,
    val message: String?,
    val lyricStatus: String?,
    val canRetryLyrics: Boolean,
    val onlineLyricsEnabled: Boolean,
    val hasPairedScreen: Boolean,
    val screenSyncEnabled: Boolean,
    val screenSyncStatus: String?,
    val onOnlineLyricsChange: (Boolean) -> Unit,
    val onScreenSyncChange: (Boolean) -> Unit,
    val onRetryLyrics: () -> Unit,
    val onImport: () -> Unit,
    val onOffset: (Long) -> Unit,
)

@Composable
fun rememberMusicScreenState(): MusicScreenState {
    val context = LocalContext.current
    val repository = remember(context) { LocalLyrics(context.applicationContext) }
    val pairedScreens = remember(context) { PairedScreenStore(context.applicationContext) }
    val pairedScreenVersion by pairedScreens.changes.collectAsState()
    val pairedScreen = remember(pairedScreenVersion) { pairedScreens.load() }
    val screenSync by ScreenSyncState.snapshot.collectAsState()
    val lyricPreferences = remember(context) { context.getSharedPreferences("lyrics", Context.MODE_PRIVATE) }
    var onlineEnabled by remember(lyricPreferences) {
        mutableStateOf(lyricPreferences.getBoolean("online_enabled", false))
    }
    val media = remember(context) { MediaSessionSource.get(context) }
    val sessions by media.sessions.collectAsState()
    val playback = sessions.playing
    val track = playback?.trackKey
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var lyrics by remember(track) { mutableStateOf<LrcDocument?>(null) }
    var imported by remember(track) { mutableStateOf(false) }
    var lookupRetry by remember(track) { mutableIntStateOf(0) }
    var lyricStatus by remember(track) { mutableStateOf<String?>(null) }
    var canRetry by remember(track) { mutableStateOf(false) }
    var offset by remember(track) { mutableLongStateOf(track?.let(repository::offset) ?: 0) }
    var importTrack by rememberSaveable { mutableStateOf<String?>(null) }
    var message by remember(track) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val importing = importTrack
        importTrack = null
        if (uri != null && importing != null) {
            scope.launch {
                try {
                    val document = withContext(Dispatchers.IO) { repository.import(importing, uri) }
                    if (media.sessions.value.playing?.trackKey == importing) {
                        lyrics = document
                        imported = true
                        lyricStatus = "本地导入"
                        canRetry = false
                        message = "已导入歌词"
                    }
                } catch (exception: java.io.IOException) {
                    message = "无法读取歌词文件"
                } catch (exception: IllegalArgumentException) {
                    message = exception.message ?: "歌词格式无效"
                } catch (exception: SecurityException) {
                    message = "无法访问所选歌词文件"
                }
            }
        }
    }
    LaunchedEffect(playback) {
        now = SystemClock.elapsedRealtime()
        if (playback?.isPlaying == true) {
            while (true) {
                delay(150)
                now = SystemClock.elapsedRealtime()
            }
        }
    }
    val trackDuration = playback?.durationMs
    LaunchedEffect(track, trackDuration, lookupRetry, imported, onlineEnabled) {
        if (playback == null || track == null || imported) return@LaunchedEffect
        canRetry = false
        lyricStatus = if (onlineEnabled) "正在查找同步歌词" else null
        try {
            val local = withContext(Dispatchers.IO) { repository.load(track) }
            if (local != null) {
                lyrics = local
                imported = true
                lyricStatus = "本地导入"
                return@LaunchedEffect
            }
            val cached = withContext(Dispatchers.IO) { repository.loadOnline(track) }
            if (cached != null) {
                lyrics = cached
                lyricStatus = "在线歌词 · LRCLIB"
                return@LaunchedEffect
            }
            if (!onlineEnabled) return@LaunchedEffect
            if (context.checkSelfPermission(Manifest.permission.INTERNET) != PackageManager.PERMISSION_GRANTED) {
                lyricStatus = "当前版本缺少联网权限，请安装标准版或导入 LRC"
                return@LaunchedEffect
            }
            if (playback.artist.isBlank()) {
                lyricStatus = "播放器还未提供歌手，可手动导入 LRC"
                return@LaunchedEffect
            }
            val online = withContext(Dispatchers.IO) {
                LrcLibLyrics.find(playback.title, playback.artist, playback.durationMs)
                    ?.let { text -> repository.saveOnline(track, text) }
            }
            lyrics = online
            lyricStatus = if (online != null) "在线歌词 · LRCLIB" else "未找到匹配的同步歌词，可导入 LRC"
            canRetry = online == null
        } catch (_: SecurityException) {
            lyricStatus = "系统拒绝联网，请检查应用的联网设置后重试"
            canRetry = true
        } catch (_: java.io.IOException) {
            lyricStatus = "读取歌词失败，请检查网络后重试"
            canRetry = true
        } catch (_: org.json.JSONException) {
            lyricStatus = "在线歌词数据异常，可稍后重试"
            canRetry = true
        } catch (_: IllegalArgumentException) {
            lyricStatus = "本地歌词格式无效，可重新导入"
        }
    }
    val position = playback?.positionAt(now)
    val document = lyrics
    val frame = position?.let { document?.frameAt(it, offset) }
    val screenSyncEnabled = screenSync.enabled || ScreenLyricsSyncService.isRequested(context)
    return MusicScreenState(
        playback, sessions.access, sessions.players, sessions.selectedPlayer,
        media::selectPlayer, media::refresh, position,
        frame, document != null, offset, message,
        lyricStatus, canRetry, onlineEnabled, pairedScreen != null, screenSyncEnabled, screenSync.status,
        onOnlineLyricsChange = { enabled ->
            lyricPreferences.edit().putBoolean("online_enabled", enabled).apply()
            onlineEnabled = enabled
        },
        onScreenSyncChange = { enabled ->
            if (enabled) {
                if (pairedScreen != null) ScreenLyricsSyncService.start(context.applicationContext)
            } else {
                ScreenLyricsSyncService.stop(context.applicationContext)
            }
        },
        onRetryLyrics = { lookupRetry++ },
        onImport = {
            if (track != null) {
                importTrack = track
                launcher.launch(arrayOf("text/*", "application/octet-stream", "application/x-lrc"))
            }
        },
        onOffset = { delta ->
            if (track != null) {
                offset = (offset + delta).coerceIn(-60_000, 60_000)
                repository.saveOffset(track, offset)
            }
        },
    )
}
