package app.iptvplayer.ui

import android.view.SurfaceView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import app.iptvplayer.R
import app.iptvplayer.core.player.PlayerSession

/** Hidden playback stops; only Android's system PiP may own a surface over another screen. */
@Composable
fun PlaybackOverlay(player: PlayerSession, sourceHidden: Boolean, pictureInPicture: Boolean = false) {
    val item by player.currentItem.collectAsState()
    val state by player.state.collectAsState()
    LaunchedEffect(player, sourceHidden, pictureInPicture, item) {
        if (sourceHidden && !pictureInPicture && item != null) player.close()
    }
    if (!pictureInPicture || item == null) return
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (state.videoEnabled) {
            AndroidView(
                factory = { SurfaceView(it).apply { isFocusable = false; player.setVideoView(this) } },
                modifier = Modifier.fillMaxSize().testTag("pip-video-surface"),
                onRelease = { player.releaseVideoView(it) },
            )
            SubtitleOverlay(player, Modifier.fillMaxSize())
        } else Text(stringResource(R.string.player_audio_only), color = Color.White, modifier = Modifier.align(Alignment.Center))
    }
}
