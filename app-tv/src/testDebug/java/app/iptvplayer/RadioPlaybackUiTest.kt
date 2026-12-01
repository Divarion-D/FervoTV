package app.iptvplayer

import android.net.Uri
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.room.Room
import app.iptvplayer.core.Repository
import app.iptvplayer.core.db.AppDb
import app.iptvplayer.core.db.ChannelFilter
import app.iptvplayer.core.model.ChannelItem
import app.iptvplayer.core.model.Source
import app.iptvplayer.core.player.*
import app.iptvplayer.core.source.cacheKey
import app.iptvplayer.ui.AppTheme
import app.iptvplayer.ui.NowPlaying
import app.iptvplayer.ui.VideoWindow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-land")
class RadioPlaybackUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val engine = TestEngine()
    private var created = 0
    private val player = PlayerSession { created++; engine }
    private var corner by mutableStateOf(false)
    private var selected by mutableStateOf<ChannelItem?>(null)

    @After fun cleanup() { compose.runOnIdle { player.release() } }

    @Test fun importedRadioHidesSourceAndCornerVideoWithOneSessionAndStop() {
        val ctx = compose.activity
        val source = Source.M3u("content://radio/ui.m3u")
        val text = "#EXTM3U\n#EXTINF:-1 radio=\"true\",Station\nhttps://fixture/one\n#EXTINF:-1,Radio video\nhttps://fixture/radio.mp3\n"
        shadowOf(ctx.contentResolver).registerInputStreamSupplier(Uri.parse(source.url)) { text.byteInputStream() }
        val db = Room.inMemoryDatabaseBuilder(ctx, AppDb::class.java).allowMainThreadQueries().build()
        val rows = try {
            runBlocking {
                val repo = Repository(ctx, db)
                assertEquals(2, repo.load(source))
                val filter = ChannelFilter(source.cacheKey())
                listOf(0, 1).map { repo.channelAt(filter, it)!! }
            }
        } finally { db.close() }
        val radio = rows.first()
        val video = rows.last()
        compose.runOnIdle { selected = video; player.open(video.channel.playItem()) }
        compose.setContent {
            AppTheme { Box(Modifier.fillMaxSize()) {
                if (corner) NowPlaying(player, true)
                else VideoWindow(selected, true, player, false, null, Modifier) {}
            } }
        }
        compose.onNodeWithTag("live-video-surface").assertExists()
        assertFalse(player.current!!.radio)
        // A real source surface must hide its old frame immediately, before recomposition.
        compose.runOnIdle {
            val surface = engine.surface!!
            selected = radio
            player.open(radio.channel.playItem())
            assertEquals(View.INVISIBLE, surface.visibility)
            assertNull(engine.surface)
            assertFalse(player.state.value.videoEnabled)
        }
        compose.onNodeWithTag("live-video-surface").assertDoesNotExist()
        compose.runOnIdle { corner = true }
        compose.onNodeWithText("Station · Audio only").assertIsDisplayed()
        compose.onNodeWithTag("corner-video-surface").assertDoesNotExist()
        compose.onNodeWithText("Full screen").performClick()
        compose.onNodeWithTag("corner-video-surface").assertDoesNotExist()
        assertEquals(2, engine.plays)
        compose.onNodeWithText("Close").performClick()
        compose.runOnIdle { player.open(video.channel.playItem()) }
        compose.onNodeWithTag("corner-video-surface").assertExists()
        assertTrue(player.state.value.videoEnabled)
        compose.runOnIdle {
            player.open(radio.channel.playItem())
            player.setVideoEnabled(true)
            assertFalse(player.state.value.videoEnabled)
        }
        compose.onNodeWithText("Stop").performClick()
        assertNull(player.current)
        assertEquals(1, created)
        assertEquals(1, engine.stops)
        assertNull(engine.surface)
        compose.onNodeWithText("Station · Audio only").assertDoesNotExist()
    }

    private class TestEngine : PlaybackEngine {
        override val state = MutableStateFlow(PlaybackState())
        override val position = 0L
        override val duration = 0L
        var plays = 0
        var stops = 0
        var surface: View? = null
        override fun play(item: PlayItem) { plays++; state.value = PlaybackState() }
        override fun setVideoEnabled(enabled: Boolean) { state.value = state.value.copy(videoEnabled = enabled) }
        override fun setVideoView(view: View?) { surface = view }
        override fun stop() { stops++ }
        override fun retry() = Unit
        override fun pause() = Unit
        override fun resume() = Unit
        override fun setMuted(muted: Boolean) = Unit
        override fun seekTo(ms: Long) = Unit
        override fun release() = Unit
    }
}
