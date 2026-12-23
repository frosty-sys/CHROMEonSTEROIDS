package com.frostysys.ui.tv

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frostysys.RnaMediaNotificationListenerService
import com.frostysys.ui.theme.CyanPrimary
import kotlinx.coroutines.delay

const val KEY_SHOW_NOW_PLAYING_WIDGET = "show_now_playing_widget"

data class TvNowPlayingState(
    val hasPermission: Boolean = false,
    val hasActiveSession: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val artBitmap: Bitmap? = null
)

object TvMediaSessionMonitor {

    fun hasNotificationListenerPermission(context: Context): Boolean {
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ).orEmpty()
        return enabled.contains(context.packageName, ignoreCase = true)
    }

    fun openNotificationListenerSettings(context: Context) {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    private fun findPrimaryController(context: Context): MediaController? {
        if (!hasNotificationListenerPermission(context)) return null
        return runCatching {
            val msm = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
                ?: return null
            val component = ComponentName(context, RnaMediaNotificationListenerService::class.java)
            val controllers = msm.getActiveSessions(component).orEmpty()
            controllers.firstOrNull {
                val st = it.playbackState?.state
                st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_BUFFERING
            } ?: controllers.firstOrNull { it.metadata != null }
        }.getOrNull()
    }

    fun readNowPlayingState(context: Context): TvNowPlayingState {
        val hasPerm = hasNotificationListenerPermission(context)
        if (!hasPerm) return TvNowPlayingState(hasPermission = false)
        val controller = findPrimaryController(context)
            ?: return TvNowPlayingState(hasPermission = true, hasActiveSession = false)
        val meta = controller.metadata
        val pb = controller.playbackState
        val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: ""
        val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
            ?: ""
        val art = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        val duration = meta?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        val pos = pb?.position ?: 0L
        val isPlaying = pb?.state == PlaybackState.STATE_PLAYING || pb?.state == PlaybackState.STATE_BUFFERING

        return TvNowPlayingState(
            hasPermission = true,
            hasActiveSession = title.isNotBlank() || isPlaying,
            title = title.ifBlank { "Media" },
            artist = artist,
            isPlaying = isPlaying,
            positionMs = pos.coerceAtLeast(0L),
            durationMs = duration.coerceAtLeast(0L),
            artBitmap = art
        )
    }

    fun dispatchTransport(context: Context, action: String) {
        val controller = findPrimaryController(context)
        if (controller != null) {
            when (action) {
                "prev" -> controller.transportControls.skipToPrevious()
                "next" -> controller.transportControls.skipToNext()
                "toggle" -> {
                    val state = controller.playbackState?.state
                    if (state == PlaybackState.STATE_PLAYING) {
                        controller.transportControls.pause()
                    } else {
                        controller.transportControls.play()
                    }
                }
            }
            return
        }
        // Fallback: dispatch standard hardware media key event via AudioManager
        val keyCode = when (action) {
            "prev" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
            else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        }
        runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        }
    }
}

@Composable
fun TvNowPlayingMiniPlayer(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var state by remember { mutableStateOf(TvMediaSessionMonitor.readNowPlayingState(context)) }

    LaunchedEffect(Unit) {
        while (true) {
            state = TvMediaSessionMonitor.readNowPlayingState(context)
            delay(if (state.isPlaying) 1_500L else 4_000L)
        }
    }

    // Only render when permission is missing (so user can enable it) OR an active media session exists
    if (state.hasPermission && !state.hasActiveSession) return

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xCC131829),
        border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.35f)),
        modifier = modifier
            .widthIn(min = 260.dp, max = 460.dp)
            .testTag("tv_now_playing_mini_player")
    ) {
        if (!state.hasPermission) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Default.MusicNote, "Now Playing", tint = CyanPrimary, modifier = Modifier.size(18.dp))
                Text(
                    text = "Now Playing",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                NowPlayingIconBtn(Icons.Default.SkipPrevious, "Previous") {
                    TvMediaSessionMonitor.dispatchTransport(context, "prev")
                }
                NowPlayingIconBtn(Icons.Default.PlayArrow, "Play/Pause") {
                    TvMediaSessionMonitor.dispatchTransport(context, "toggle")
                }
                NowPlayingIconBtn(Icons.Default.SkipNext, "Next") {
                    TvMediaSessionMonitor.dispatchTransport(context, "next")
                }
                NowPlayingIconBtn(Icons.Default.Settings, "Media Access") {
                    TvMediaSessionMonitor.openNotificationListenerSettings(context)
                }
            }
        } else {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val art = state.artBitmap
                    if (art != null) {
                        Image(
                            bitmap = art.asImageBitmap(),
                            contentDescription = state.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(9.dp))
                        )
                    } else {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(CyanPrimary.copy(alpha = 0.18f))
                        ) {
                            Icon(Icons.Default.MusicNote, null, tint = CyanPrimary, modifier = Modifier.size(20.dp))
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.title,
                            color = Color.White,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (state.artist.isNotBlank()) {
                            Text(
                                text = state.artist,
                                color = Color(0xFFA6AECB),
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    NowPlayingIconBtn(Icons.Default.SkipPrevious, "Previous") {
                        TvMediaSessionMonitor.dispatchTransport(context, "prev")
                    }
                    NowPlayingIconBtn(
                        icon = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        desc = if (state.isPlaying) "Pause" else "Play"
                    ) {
                        TvMediaSessionMonitor.dispatchTransport(context, "toggle")
                        state = TvMediaSessionMonitor.readNowPlayingState(context)
                    }
                    NowPlayingIconBtn(Icons.Default.SkipNext, "Next") {
                        TvMediaSessionMonitor.dispatchTransport(context, "next")
                    }
                }

                if (state.durationMs > 0L) {
                    val progress = (state.positionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { progress },
                        color = CyanPrimary,
                        trackColor = Color(0x33FFFFFF),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                    )
                }
            }
        }
    }
}

@Composable
private fun NowPlayingIconBtn(
    icon: ImageVector,
    desc: String,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        shape = CircleShape,
        color = if (focused) Color.White else Color(0xFF232B44),
        border = BorderStroke(if (focused) 2.dp else 0.dp, if (focused) CyanPrimary else Color.Transparent),
        modifier = Modifier
            .size(32.dp)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .focusable()
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = desc,
                tint = if (focused) Color(0xFF0E121D) else Color.White,
                modifier = Modifier.size(17.dp)
            )
        }
    }
}
