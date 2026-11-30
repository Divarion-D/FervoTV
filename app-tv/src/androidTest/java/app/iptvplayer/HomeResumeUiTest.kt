package app.iptvplayer

import android.content.pm.ActivityInfo
import android.content.Intent
import android.view.KeyEvent
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.iptvplayer.core.Repository
import app.iptvplayer.core.model.StartScreen
import app.iptvplayer.core.model.VodKind
import app.iptvplayer.core.player.PlayerSession
import app.iptvplayer.core.source.userKey
import app.iptvplayer.core.source.cacheKey
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalTestApi::class)
class HomeResumeUiTest {
    @get:Rule(order = 0) val fixture = BoundedDeviceRule(homeVisibleOnPhone = true)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val repo get() = Repository(context)
    private val movieKey get() = "${repo.source!!.userKey()}|movie|multi"

    // Observe the real Activity-owned engine without adding a production test API.
    private fun session(): PlayerSession = MainActivity::class.java.getDeclaredField("currentPlayer")
        .apply { isAccessible = true }.get(compose.activity) as PlayerSession

    private fun action(text: String) = hasText(text, substring = true) and hasClickAction()

    private fun activate(matcher: SemanticsMatcher) {
        compose.waitUntil(10_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
        val node = compose.onAllNodes(matcher).onFirst()
        if (fixture.tv) {
            compose.waitUntil(5_000) {
                runCatching { node.performSemanticsAction(SemanticsActions.RequestFocus).assertIsFocused() }.isSuccess
            }
            node.assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
        } else node.performTouchInput { click() }
    }

    private fun section(id: Int) {
        val title = context.getString(id)
        activate(if (fixture.tv) hasContentDescription(title) and hasClickAction() else action(title))
    }

    private fun prepareMovie() {
        runBlocking {
            val movie = repo.vodItem(repo.source!!, VodKind.MOVIE, movieKey)!!
            repo.savePosition(movie, 2_000, 120_000)
        }
        val r = repo
        r.settings = r.settings.copy(startScreen = StartScreen.HOME, homeVisible = true, homePreview = false, autoNext = false)
        compose.runOnUiThread { compose.activity.showApp(r) }
    }

    private fun assertPlaying(key: String, from: Long) {
        compose.waitUntil(20_000) {
            var ready = false
            compose.runOnUiThread {
                val p = session()
                ready = p.current?.key == key && !p.state.value.paused && !p.state.value.buffering &&
                    p.state.value.error == null && !p.state.value.ended && p.position >= from && p.duration > from
            }
            ready
        }
        var before = 0L
        compose.runOnUiThread {
            assertTrue("Use reusable VOD fixtures of at least 60 seconds for resume/end-margin checks", session().duration >= 60_000)
            assertEquals(from, session().current!!.start)
            before = session().position
        }
        // A non-paused flag alone does not prove the decoder is playing.
        compose.waitUntil(5_000) {
            var advanced = false
            compose.runOnUiThread { advanced = session().position >= before + 200 && session().state.value.error == null }
            advanced
        }
    }

    @Test fun homeContinueStartsAtSavedPosition() {
        prepareMovie()
        activate(action("Test multi audio subtitles"))
        assertPlaying(movieKey, 2_000)
    }

    @Test fun filmCardContinuesAtSavedPosition() {
        prepareMovie()
        section(R.string.section_movies)
        activate(action("Test multi audio subtitles") and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick))
        activate(action(context.getString(R.string.vod_continue_at, "0:02")))
        assertPlaying(movieKey, 2_000)
    }

    @Test fun historyContinuesAtSavedPosition() {
        prepareMovie()
        section(R.string.section_more)
        activate(action(context.getString(R.string.more_history)))
        activate(action("Test multi audio subtitles") and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick))
        assertPlaying(movieKey, 2_000)
    }

    @Test fun resumedVodSurvivesBackgroundAndRotation() {
        prepareMovie()
        activate(action("Test multi audio subtitles"))
        assertPlaying(movieKey, 2_000)
        var before = 0L
        compose.runOnUiThread { before = session().position }
        val activity = compose.activity
        val returnToTask = Intent(activity.intent).setFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP,
        )
        compose.runOnUiThread { assertTrue(activity.moveTaskToBack(true)) }
        compose.waitUntil(5_000) {
            var paused = false
            compose.runOnUiThread { paused = session().state.value.paused }
            paused
        }
        context.startActivity(returnToTask)
        compose.waitUntil(10_000) {
            var resumed = false
            compose.runOnUiThread { resumed = !session().state.value.paused && session().position >= before }
            resumed
        }
        assertSame(activity, compose.activity)
        val oldOrientation = compose.activity.requestedOrientation
        val oldActivity = compose.activity
        val wasLandscape = context.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        val targetOrientation = if (wasLandscape) android.content.res.Configuration.ORIENTATION_PORTRAIT else android.content.res.Configuration.ORIENTATION_LANDSCAPE
        try {
            compose.runOnUiThread {
                compose.activity.requestedOrientation = if (wasLandscape)
                    ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            }
            compose.waitUntil(10_000) { compose.activity.resources.configuration.orientation == targetOrientation }
            // Manifest configChanges keeps this Activity and its real playback session alive.
            assertSame(oldActivity, compose.activity)
            compose.waitUntil(20_000) {
                var restored = false
                compose.runOnUiThread {
                    val p = session()
                    restored = p.current?.key == movieKey && p.position >= before - 1_000 &&
                        !p.state.value.paused && !p.state.value.buffering && p.state.value.error == null
                }
                restored
            }
        } finally {
            compose.runOnUiThread { compose.activity.requestedOrientation = oldOrientation }
        }
    }

    @Test fun playbackErrorCanReturnToFilmCard() {
        prepareMovie()
        val source = repo.source!!
        app.iptvplayer.core.db.LibraryStore(app.iptvplayer.core.db.AppDb.get(context)).import(source.cacheKey(), source.userKey()) {
            it.item(app.iptvplayer.core.model.VodEntry(VodKind.MOVIE, movieKey, "Test multi audio subtitles", "Movies",
                url = "http://127.0.0.1:8765/f20-missing.mp4"))
        }
        section(R.string.section_movies)
        activate(action("Test multi audio subtitles") and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick))
        activate(action(context.getString(R.string.vod_continue_at, "0:02")))
        compose.waitUntil(20_000) {
            var failed = false
            compose.runOnUiThread { failed = session().state.value.error != null }
            failed
        }
        compose.onNodeWithContentDescription(context.getString(R.string.retry)).assertIsDisplayed()
        if (fixture.tv) {
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            compose.waitUntil(5_000) {
                compose.onAllNodes(hasContentDescription(context.getString(R.string.retry))).fetchSemanticsNodes().isEmpty()
            }
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        } else activate(hasContentDescription(context.getString(R.string.back)) and hasClickAction())
        compose.waitUntil(10_000) {
            compose.onAllNodes(action(context.getString(R.string.vod_from_start))).fetchSemanticsNodes().isNotEmpty()
        }
        compose.runOnUiThread { assertNull(session().current) }
    }

    @Test fun cancellingNextEpisodeKeepsCurrentEpisode() {
        val seriesKey = "${repo.source!!.userKey()}|series|test-series"
        runBlocking {
            val series = repo.vodItem(repo.source!!, VodKind.SERIES, seriesKey)!!
            repo.savePosition(series, repo.episodes(repo.source!!, series).single { it.season == 1 && it.episode == 2 }, 2_000, 120_000)
        }
        val r = repo
        r.settings = r.settings.copy(startScreen = StartScreen.HOME, homeVisible = true, homePreview = false, autoNext = true)
        compose.runOnUiThread { compose.activity.showApp(r) }
        activate(action("Test Series"))
        assertPlaying("$seriesKey|1|2", 2_000)
        compose.runOnUiThread { session().seekTo((session().duration - 5_000).coerceAtLeast(1)) }
        compose.waitUntil(5_000) {
            compose.onAllNodes(action(context.getString(R.string.watch_now))).fetchSemanticsNodes().isNotEmpty()
        }
        if (fixture.tv) InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        else activate(action(context.getString(R.string.cancel)))
        compose.waitUntil(5_000) {
            compose.onAllNodes(action(context.getString(R.string.watch_now))).fetchSemanticsNodes().isEmpty()
        }
        compose.runOnUiThread { session().setPaused(true) }
        compose.onAllNodes(action(context.getString(R.string.watch_now))).assertCountEquals(0)
        compose.runOnUiThread {
            assertEquals("$seriesKey|1|2", session().current!!.key)
            session().seekTo(session().duration - 300)
            session().setPaused(false)
        }
        compose.waitUntil(10_000) {
            var closed = false
            compose.runOnUiThread { closed = session().current == null }
            closed
        }
        assertNull(runBlocking { repo.watch("$seriesKey|2|1") })
    }

    @Test fun nextEpisodeCrossesSeasonBoundary() {
        val seriesKey = "${repo.source!!.userKey()}|series|test-series"
        runBlocking {
            val series = repo.vodItem(repo.source!!, VodKind.SERIES, seriesKey)!!
            val episodes = repo.episodes(repo.source!!, series)
            repo.savePosition(series, episodes.single { it.season == 1 && it.episode == 2 }, 2_000, 120_000)
        }
        val r = repo
        r.settings = r.settings.copy(startScreen = StartScreen.HOME, homeVisible = true, homePreview = false, autoNext = false)
        compose.runOnUiThread { compose.activity.showApp(r) }
        activate(action("Test Series"))
        assertPlaying("$seriesKey|1|2", 2_000)
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_MEDIA_NEXT)
        assertPlaying("$seriesKey|2|1", 0)
    }
}
