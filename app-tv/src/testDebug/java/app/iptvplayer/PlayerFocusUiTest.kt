package app.iptvplayer

import android.app.UiModeManager
import android.content.res.Configuration
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import app.iptvplayer.core.model.VodItem
import app.iptvplayer.core.model.VodKind
import app.iptvplayer.core.player.PlayItem
import app.iptvplayer.core.player.PlaybackEngine
import app.iptvplayer.core.player.PlaybackState
import app.iptvplayer.core.player.PlayerSession
import app.iptvplayer.ui.AppTheme
import app.iptvplayer.ui.VodPlay
import app.iptvplayer.ui.VodPlayer
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "en-w360dp-h800dp-port-mdpi")
class PlayerFocusUiTest {
    @get:Rule(order = 0) val input = RemoteInputModeRule()
    @get:Rule(order = 1) val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun portraitPlayerControlsAfterOkMenuAndBack() = playerRoundTrip(false, "portrait")

    @Test
    @Config(qualifiers = "en-w800dp-h360dp-land-mdpi")
    fun landscapePlayerControlsAfterOkMenuAndBack() = playerRoundTrip(false, "landscape")

    @Test
    @Config(qualifiers = "en-w1280dp-h720dp-land-television-mdpi")
    fun televisionPlayerControlsAfterOkMenuAndBack() = playerRoundTrip(true, "television")

    private fun playerRoundTrip(tv: Boolean, layout: String) {
        val manager = compose.activity.getSystemService(UiModeManager::class.java)
        val previous = manager.currentModeType
        shadowOf(manager).setCurrentModeType(if (tv) Configuration.UI_MODE_TYPE_TELEVISION else Configuration.UI_MODE_TYPE_NORMAL)
        java.io.File("build/f30-checkpoints/player-key-delivery.txt").apply {
            parentFile.mkdirs()
            appendText("layout=$layout tv=$tv\n")
        }
        val diagnostics = java.io.File("build/f30-checkpoints/player-$layout-lifecycle.txt").apply {
            parentFile.mkdirs()
            writeText("layout=$layout tv=$tv\n")
        }
        val engine = TestEngine { diagnostics.appendText("$it\n") }
        val player = PlayerSession { engine }
        var closed = 0
        try {
            val film = VodItem("film", VodKind.MOVIE, "Film", "Film", null, emptyList(), "Test",
                null, null, null, 0, null, null, "https://example.invalid/film.mp4", false, false, null)
            compose.mainClock.autoAdvance = false
            compose.setContent {
                AppTheme {
                    val observed by player.state.collectAsState()
                    SideEffect {
                        diagnostics.appendText("composition sessionPaused=${observed.paused} enginePaused=${engine.state.value.paused} current=${player.current?.url}\n")
                    }
                    VodPlayer(player, VodPlay(film), emptyMap(), "Film", null, false, false, null, null,
                        onSave = { _, _, _ -> }, onEpisode = {}, onClose = { closed++ })
                }
            }
            compose.mainClock.advanceTimeBy(100)
            fun record(stage: String) {
                compose.runOnIdle {
                    diagnostics.appendText("$stage sessionPaused=${player.state.value.paused} enginePaused=${engine.state.value.paused} current=${player.current?.url}\n")
                }
                java.io.File("build/f30-checkpoints/player-$layout-$stage.txt").writeText(compose.onRoot().printToString())
            }
            record("before-ok")
            assertEquals("play() must start the fixture playing", false, engine.state.value.paused)
            // Pause through the surface's OK handler, then enter controls through D-pad.
            remote(Key.DirectionCenter)
            compose.mainClock.advanceTimeBy(100)
            record("after-ok")
            assertEquals("OK must pause through the input handler", true, engine.state.value.paused)
            compose.mainClock.autoAdvance = true
            remote(Key.DirectionDown)
            record("after-down")
            val play = compose.onNodeWithContentDescription(compose.activity.getString(R.string.player_play))
            val more = compose.onNodeWithContentDescription(compose.activity.getString(R.string.section_more))
            compose.saveCheckpoint("player-$layout-after-ok")
            play.assertIsFocused()
            compose.assertTargets(play, more)
            val steps = if (layout == "portrait") listOf(Key.DirectionDown, Key.DirectionRight)
                else List(6) { Key.DirectionRight }
            steps.forEach { key -> remote(key) }
            more.assertIsFocused()
            remote(Key.DirectionCenter)
            // The menu owns a separate dialog window on both layouts.
            val sheet = compose.onNodeWithText(compose.activity.getString(R.string.player_controls))
            sheet.assertIsDisplayed()
            compose.saveCheckpoint("player-$layout-menu", isDialog())
            assertEquals("Menu must retain a focused element", 1,
                compose.onAllNodes(isFocused() and hasAnyAncestor(isDialog())).fetchSemanticsNodes().size)
            compose.runOnUiThread { ShadowDialog.getLatestDialog().onBackPressed() }
            compose.saveCheckpoint("player-$layout-after-menu-back")
            sheet.assertDoesNotExist()
            more.assertIsFocused()
            compose.assertTargets(play, more)
            assertEquals(emptyList<Long>(), engine.seeks)
            assertEquals(0, closed)
            compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
            play.assertDoesNotExist()
            remote(Key.Menu)
            remote(Key.DirectionDown)
            play.assertIsFocused()
            compose.assertTargets(play, more)
            compose.saveCheckpoint("player-$layout-after-menu-key")
        } finally {
            compose.runOnIdle { player.release() }
            shadowOf(manager).setCurrentModeType(previous)
        }
    }

    private fun remote(key: Key) {
        val log = java.io.File("build/f30-checkpoints/player-key-delivery.txt").apply { parentFile.mkdirs() }
        compose.runOnUiThread {
            for (action in listOf(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.ACTION_UP)) {
                val handled = compose.activity.dispatchKeyEvent(android.view.KeyEvent(action, key.nativeKeyCode))
                log.appendText("key=${key.nativeKeyCode} action=$action handled=$handled windowFocus=${compose.activity.hasWindowFocus()} view=${compose.activity.currentFocus?.javaClass?.simpleName}\n")
            }
        }
        compose.waitForIdle()
    }

    private class TestEngine(private val log: (String) -> Unit) : PlaybackEngine {
        override val state = MutableStateFlow(PlaybackState())
        override val position = 120_000L
        override val duration = 300_000L
        val seeks = mutableListOf<Long>()
        override fun play(item: PlayItem) {
            log("play url=${item.url} beforePaused=${state.value.paused}")
            // Match ExoEngine.play(): prepare then play, rather than the idle state's paused default.
            state.value = PlaybackState(paused = false)
            log("play afterPaused=${state.value.paused}")
        }
        override fun pause() {
            log("pause beforePaused=${state.value.paused}")
            state.value = state.value.copy(paused = true)
        }
        override fun resume() {
            log("resume beforePaused=${state.value.paused}")
            state.value = state.value.copy(paused = false)
        }
        override fun seekTo(ms: Long) { seeks += ms }
        override fun retry() = Unit
        override fun stop() = Unit
        override fun setMuted(muted: Boolean) = Unit
        override fun setVideoView(view: View?) = Unit
        override fun release() { log("release paused=${state.value.paused}") }
    }
}
