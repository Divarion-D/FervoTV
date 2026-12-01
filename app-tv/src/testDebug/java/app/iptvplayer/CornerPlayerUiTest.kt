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
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import app.iptvplayer.core.Repository
import app.iptvplayer.core.model.CornerPosition
import app.iptvplayer.core.model.CornerSize
import app.iptvplayer.core.model.Settings
import app.iptvplayer.core.player.PlayItem
import app.iptvplayer.core.player.PlaybackEngine
import app.iptvplayer.core.player.PlaybackState
import app.iptvplayer.core.player.PlayerSession
import app.iptvplayer.ui.AppTheme
import app.iptvplayer.ui.NowPlaying
import app.iptvplayer.ui.SettingsScreen
import app.iptvplayer.ui.VideoWindow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-land")
class CornerPlayerUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val engine = TestEngine()
    private val player = PlayerSession { engine }
    private var settings by mutableStateOf(Settings())
    private var visible by mutableStateOf(true)
    private var pip by mutableStateOf(false)

    @After fun releaseSession() { compose.runOnIdle { player.release() } }

    private fun show() {
        compose.runOnIdle { player.open(PlayItem("http://fixture/video", title = "Station")) }
        compose.setContent {
            AppTheme { Box(Modifier.fillMaxSize()) { NowPlaying(player, visible, settings, pip) } }
        }
    }

    @Test fun pipReturnRestoresExistingTextureViewWithoutRestartOrStaleOwner() {
        var sourceVisible by mutableStateOf(true)
        compose.runOnIdle { player.open(PlayItem("http://fixture/video", title = "Station")) }
        compose.setContent {
            AppTheme { Box(Modifier.fillMaxSize()) {
                if (sourceVisible) VideoWindow(null, true, player, false, null, Modifier) {}
                NowPlaying(player, pip, settings, pictureInPicture = pip)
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
        assertEquals(0, engine.stops)
    }

    @Test fun cornerMovesResizesAndKeepsOneSessionUntilStop() {
        show()
        val corner = compose.onNodeWithTag("cornerPlayer")
        val initial = corner.fetchSemanticsNode().boundsInRoot
        compose.runOnIdle { settings = settings.copy(playerCornerSize = CornerSize.SMALL, playerCornerPosition = CornerPosition.TOP_START) }
        val moved = corner.fetchSemanticsNode().boundsInRoot
        assertTrue(moved.width < initial.width)
        assertTrue(moved.left < initial.left)
        assertTrue(moved.top < initial.top)
        compose.runOnIdle { visible = false }
        corner.assertDoesNotExist()
        compose.runOnIdle { visible = true }
        corner.assertIsDisplayed()
        assertEquals(1, engine.plays)
        compose.onNodeWithText("Stop").performClick()
        corner.assertDoesNotExist()
        assertEquals(null, player.current)
        assertEquals(1, engine.stops)
    }

    @Test fun audioOnlyDetachesSurfaceAndPipKeepsSession() {
        show()
        compose.runOnIdle { pip = true }
        compose.onNodeWithTag("cornerPlayer").assertDoesNotExist()
        assertEquals(1, engine.plays)
        compose.runOnIdle { pip = false; engine.state.value = PlaybackState(videoEnabled = false) }
        compose.onNodeWithTag("cornerPlayer").assertDoesNotExist()
        compose.onNodeWithText("Station · Audio only").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(null, engine.surface)
        }
    }

    @Test fun cornerSettingsPersistAndInvalidValuesUseDefaults() {
        val context = compose.activity
        val repo = Repository(context)
        val original = repo.settings
        try {
            repo.settings = original.copy(playerCornerSize = CornerSize.LARGE, playerCornerPosition = CornerPosition.TOP_END)
            val restored = Repository(context).settings
            assertEquals(CornerSize.LARGE, restored.playerCornerSize)
            assertEquals(CornerPosition.TOP_END, restored.playerCornerPosition)
            context.getSharedPreferences("settings", 0).edit().putString("playerCornerSize", "unknown")
                .putString("playerCornerPosition", "unknown").commit()
            assertEquals(CornerSize.MEDIUM, repo.settings.playerCornerSize)
            assertEquals(CornerPosition.BOTTOM_END, repo.settings.playerCornerPosition)
        } finally { repo.settings = original }
    }

    @Test fun settingsControlsCycleSizesAndCorners() {
        compose.setContent {
            AppTheme {
                SettingsScreen(settings, "", "", "", false, { settings = it }, {}, {}, "", false, false, null,
                    {}, {}, {}, {}, {}, app.iptvplayer.core.player.PlayerMemory(compose.activity), {})
            }
        }
        compose.onNodeWithText(compose.activity.getString(R.string.settings_player)).performScrollTo().performClick()
        val size = compose.activity.getString(R.string.corner_size)
        val position = compose.activity.getString(R.string.corner_position)
        repeat(3) { compose.onNodeWithText(size).performScrollTo().performClick() }
        assertEquals(CornerSize.MEDIUM, settings.playerCornerSize)
        repeat(4) { compose.onNodeWithText(position).performScrollTo().performClick() }
        assertEquals(CornerPosition.BOTTOM_END, settings.playerCornerPosition)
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
