package app.iptvplayer

import android.view.View
import android.view.TextureView
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import app.iptvplayer.core.model.Settings
import app.iptvplayer.core.player.PlayItem
import app.iptvplayer.core.player.PlaybackEngine
import app.iptvplayer.core.player.PlaybackState
import app.iptvplayer.core.player.PlayerSession
import app.iptvplayer.ui.AppTheme
import app.iptvplayer.ui.PlaybackOverlay
import app.iptvplayer.ui.SettingsScreen
import app.iptvplayer.ui.VideoWindow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w400dp-h800dp-port")
class PlaybackOverlayUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val engine = TestEngine()
    private val player = PlayerSession { engine }
    private var hidden by mutableStateOf(false)
    private var pip by mutableStateOf(false)

    @After fun releaseSession() { compose.runOnIdle { player.release() } }

    private fun show(radio: Boolean = false) {
        compose.runOnIdle { player.open(PlayItem("http://fixture/video", title = "Station", radio = radio)) }
        compose.setContent {
            AppTheme { Box(Modifier.fillMaxSize()) {
                if (!hidden) VideoWindow(null, true, player, false, null, Modifier) {}
                PlaybackOverlay(player, sourceHidden = hidden, pictureInPicture = pip)
            } }
        }
    }

    @Test fun leavingVideoScreenStopsWithoutCornerInPortrait() = leavingVideoScreen()

    @Test
    @Config(qualifiers = "en-w800dp-h400dp-land")
    fun leavingVideoScreenStopsWithoutCornerInLandscape() = leavingVideoScreen()

    private fun leavingVideoScreen() {
        show()
        compose.runOnIdle { assertNotNull(player.current) }
        compose.runOnIdle { hidden = true }
        compose.waitForIdle()
        compose.onNodeWithTag("cornerPlayer").assertDoesNotExist()
        compose.onNodeWithText("Full screen").assertDoesNotExist()
        compose.runOnIdle {
            assertNull(player.current)
            assertNull(engine.surface)
            assertEquals(1, engine.stops)
        }
    }

    @Test fun hiddenRadioStopsWithoutAnAudioBar() {
        show(radio = true)
        compose.runOnIdle { hidden = true }
        compose.waitForIdle()
        compose.onNodeWithText("Station · Audio only").assertDoesNotExist()
        compose.onNodeWithTag("cornerPlayer").assertDoesNotExist()
        compose.runOnIdle { assertNull(player.current); assertEquals(1, engine.stops) }
        // A late open must not resurrect playback behind settings.
        compose.runOnIdle { player.open(PlayItem("http://fixture/late", radio = true)) }
        compose.waitForIdle()
        compose.runOnIdle { assertNull(player.current); assertEquals(2, engine.stops) }
    }

    @Test fun audioOnlyPipKeepsSessionUntilItsSourceIsHidden() {
        show(radio = true)
        compose.runOnIdle { pip = true; hidden = true }
        compose.onNodeWithText(compose.activity.getString(R.string.player_audio_only)).assertIsDisplayed()
        compose.runOnIdle { assertNotNull(player.current); assertNull(engine.surface); assertEquals(0, engine.stops) }
        compose.runOnIdle { pip = false }
        compose.waitForIdle()
        compose.runOnIdle { assertNull(player.current); assertEquals(1, engine.stops) }
    }

    @Test fun removedCornerControlsAreNotShownInSettings() {
        compose.setContent {
            AppTheme {
                SettingsScreen(Settings(), "", "", "", false, {}, {}, {}, "", false, false, null,
                    {}, {}, {}, {}, {}, app.iptvplayer.core.player.PlayerMemory(compose.activity), {})
            }
        }
        compose.onNodeWithText(compose.activity.getString(R.string.settings_player)).performScrollTo().performClick()
        compose.onNodeWithText("Corner player size").assertDoesNotExist()
        compose.onNodeWithText("Corner player position").assertDoesNotExist()
    }

    @Test fun pipReturnRestoresExistingTextureViewWithoutRestartOrStaleOwner() {
        var sourceVisible by mutableStateOf(true)
        compose.runOnIdle { player.open(PlayItem("http://fixture/video", title = "Station")) }
        compose.setContent {
            AppTheme { Box(Modifier.fillMaxSize()) {
                if (sourceVisible) VideoWindow(null, true, player, false, null, Modifier) {}
                PlaybackOverlay(player, sourceHidden = !sourceVisible, pictureInPicture = pip)
            } }
        }
        compose.waitForIdle()
        val sourceSurface = engine.surface
        assertTrue(sourceSurface is TextureView)
        val sourceSubtitles = engine.subtitleSurface
        assertTrue(sourceSubtitles != null)
        repeat(2) {
            compose.runOnIdle { pip = true }
            compose.waitForIdle()
            assertNotSame(sourceSurface, engine.surface)
            assertTrue(engine.surface is android.view.SurfaceView)
            assertNotSame(sourceSubtitles, engine.subtitleSurface)
            compose.runOnIdle { pip = false }
            compose.waitForIdle()
            assertSame("PiP must return video to the existing TextureView", sourceSurface, engine.surface)
            assertSame("PiP must return subtitles to the existing source overlay", sourceSubtitles, engine.subtitleSurface)
        }
        compose.runOnIdle { pip = true }
        compose.waitForIdle()
        val pipSurface = engine.surface
        val pipSubtitles = engine.subtitleSurface
        compose.runOnIdle { sourceVisible = false }
        compose.waitForIdle()
        assertSame("Disposing the old screen must keep the PiP surface", pipSurface, engine.surface)
        assertSame(pipSubtitles, engine.subtitleSurface)
        compose.runOnIdle { pip = false }
        compose.waitForIdle()
        assertNull("A disposed source surface must never be restored", engine.surface)
        assertNull("A disposed subtitle overlay must never be restored", engine.subtitleSurface)
        assertEquals(1, engine.plays)
        assertEquals(1, engine.stops)
        assertNull(player.current)
    }

    private class TestEngine : PlaybackEngine {
        override val state = MutableStateFlow(PlaybackState())
        var plays = 0
        var stops = 0
        var surface: View? = null
        var subtitleSurface: View? = null
        override val position = 0L
        override val duration = 0L
        override fun play(item: PlayItem) { plays++ }
        override fun retry() = Unit
        override fun pause() = Unit
        override fun resume() = Unit
        override fun setMuted(muted: Boolean) = Unit
        override fun seekTo(ms: Long) = Unit
        override fun stop() { stops++ }
        override fun setVideoView(view: View?) { surface = view }
        override fun createSubtitleView(context: android.content.Context): View = View(context)
        override fun setSubtitleView(view: View?) { subtitleSurface = view }
        override fun release() = Unit
    }
}
