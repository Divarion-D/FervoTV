package app.iptvplayer.ui

import android.view.SurfaceView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import app.iptvplayer.core.model.CornerPosition
import app.iptvplayer.core.model.Settings
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.iptvplayer.R
import app.iptvplayer.core.player.PlayerSession
import app.iptvplayer.isTv
import androidx.compose.ui.res.stringResource

/** The shared session's surface while its source screen is not visible; attaching it never restarts playback. */
@Composable
fun NowPlaying(player: PlayerSession, visible: Boolean, settings: Settings = Settings(), pictureInPicture: Boolean = false) {
    val item by player.currentItem.collectAsState()
    val state by player.state.collectAsState()
    var expanded by remember { mutableStateOf(false) }
    var restoreFocus by remember { mutableStateOf(false) }
    val fullFocus = remember { FocusRequester() }
    val tv = LocalContext.current.isTv()
    if (!visible || item == null) return
    LaunchedEffect(expanded, restoreFocus, pictureInPicture) {
        if (!expanded && restoreFocus && !pictureInPicture) {
            if (tv) { withFrameNanos {}; runCatching { fullFocus.requestFocus() } }
            restoreFocus = false
        }
    }
    if (pictureInPicture) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (state.videoEnabled) PlayerSurface(player, Modifier.fillMaxSize())
            else Text(stringResource(R.string.corner_audio_only), color = Color.White, modifier = Modifier.align(Alignment.Center))
        }
        return
    }

    fun collapse() { expanded = false; restoreFocus = true }
    fun stop() { expanded = false; restoreFocus = false; player.close() }
    if (expanded) Dialog(onDismissRequest = ::collapse, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (state.videoEnabled) PlayerSurface(player, Modifier.fillMaxSize())
            else Text(item?.title ?: stringResource(R.string.now_playing), color = Color.White, modifier = Modifier.align(Alignment.Center))
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(alpha = .85f)).padding(12.dp)) {
                PlayerTools(player)
            }
            Row(Modifier.align(Alignment.TopEnd).padding(16.dp)) {
                TextButton(onClick = ::collapse) { Text(stringResource(R.string.close)) }
                TextButton(onClick = ::stop) { Text(stringResource(R.string.stop)) }
            }
        }
    } else if (state.videoEnabled) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(16.dp)) {
            val alignment = when (settings.playerCornerPosition) {
                CornerPosition.TOP_START -> Alignment.TopStart
                CornerPosition.TOP_END -> Alignment.TopEnd
                CornerPosition.BOTTOM_START -> Alignment.BottomStart
                CornerPosition.BOTTOM_END -> Alignment.BottomEnd
            }
            Column(
                Modifier.align(alignment).width(minOf(settings.playerCornerSize.widthDp.dp, maxWidth))
                    .background(Color.Black, RoundedCornerShape(12.dp)).testTag("cornerPlayer")
                    // A focusable ancestor traps D-pad navigation before its action buttons.
                    .then(if (tv) Modifier else Modifier.clickable { expanded = true }).padding(4.dp),
            ) {
                PlayerSurface(player, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                NowPlayingActions(item?.title, { expanded = true }, ::stop, fullModifier = Modifier.focusRequester(fullFocus))
            }
        }
    } else {
        NowPlayingActions(
            "${item?.title ?: stringResource(R.string.now_playing)} · ${stringResource(R.string.corner_audio_only)}",
            { expanded = true }, ::stop,
            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(horizontal = 16.dp, vertical = 8.dp),
            fullModifier = Modifier.focusRequester(fullFocus),
        )
    }
}

@Composable
private fun PlayerSurface(player: PlayerSession, modifier: Modifier) = Box(modifier) {
    AndroidView(
        factory = { SurfaceView(it).apply { isFocusable = false; player.setVideoView(this) } },
        modifier = Modifier.fillMaxSize().testTag("corner-video-surface"),
        onRelease = { player.releaseVideoView(it) },
    )
    SubtitleOverlay(player, Modifier.fillMaxSize())
}

@Composable
private fun NowPlayingActions(title: String?, onFull: () -> Unit, onStop: () -> Unit, modifier: Modifier = Modifier, fullModifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title ?: stringResource(R.string.now_playing), Modifier.weight(1f), maxLines = 1)
        TextButton(onClick = onFull, modifier = fullModifier) { Text(stringResource(R.string.full_screen)) }
        TextButton(onClick = onStop) { Text(stringResource(R.string.stop)) }
    }
}
