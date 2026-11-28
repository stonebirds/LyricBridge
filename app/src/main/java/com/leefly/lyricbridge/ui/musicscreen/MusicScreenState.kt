package com.leefly.lyricbridge.ui.musicscreen

import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.leefly.lyricbridge.lyrics.LocalLyrics
import com.leefly.lyricbridge.lyrics.LrcDocument
import com.leefly.lyricbridge.lyrics.LyricFrame
import com.leefly.lyricbridge.lyrics.frameAt
import com.leefly.lyricbridge.media.MediaNotificationListener
import com.leefly.lyricbridge.media.PlaybackSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MusicScreenState(
    val playback: PlaybackSnapshot?,
    val players: List<String>,
    val selectedPlayer: String?,
    val positionMs: Long?,
    val frame: LyricFrame?,
    val lyricLoaded: Boolean,
    val offsetMs: Long,
    val message: String?,
    val onImport: () -> Unit,
    val onOffset: (Long) -> Unit,
)

@Composable
fun rememberMusicScreenState(): MusicScreenState {
    val context = LocalContext.current
    val repository = remember(context) { LocalLyrics(context.applicationContext) }
    val sessions by MediaNotificationListener.sessions.collectAsState()
    val selected by MediaNotificationListener.playerPreference.collectAsState()
    val playback = sessions.playing
    val track = playback?.trackKey
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var lyrics by remember { mutableStateOf<Pair<String, LrcDocument>?>(null) }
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
                    if (MediaNotificationListener.sessions.value.playing?.trackKey == importing) {
                        lyrics = importing to document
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
    LaunchedEffect(track) {
        if (track != null) {
            try {
                val cached = withContext(Dispatchers.IO) { repository.load(track) }
                if (lyrics?.first != track) lyrics = cached?.let { track to it }
            } catch (_: java.io.IOException) {
                message = "无法读取本地歌词"
            } catch (_: IllegalArgumentException) {
                message = "本地歌词超出大小限制"
            }
        }
    }
    val position = playback?.positionAt(now)
    val document = lyrics?.takeIf { it.first == track }?.second
    return MusicScreenState(
        playback, sessions.players, selected, position,
        position?.let { document?.frameAt(it, offset) }, document != null, offset, message,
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
