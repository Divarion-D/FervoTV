package app.iptvplayer

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.view.KeyEvent
import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.iptvplayer.core.Repository
import app.iptvplayer.core.db.AppDb
import app.iptvplayer.core.db.EpgStore
import app.iptvplayer.core.db.PlaylistStore
import app.iptvplayer.core.model.Channel
import app.iptvplayer.core.model.Programme
import app.iptvplayer.core.player.PlayerSession
import app.iptvplayer.core.source.cacheKey
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import java.io.File

/** Real Activity/engine. Fixtures precede Activity launch; every UI action is an Android key. */
@RunWith(AndroidJUnit4::class)
class RemoteAcceptanceUiTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    @get:Rule(order = 0) val fixture = BoundedDeviceRule()
    private var programmeStop = 0L
    @get:Rule(order = 1) val data = object : ExternalResource() {
        override fun before() {
            check(fixture.tv)
            val db = AppDb.get(context)
            val repo = Repository(context)
            val method = InstrumentationRegistry.getArguments().getString("class").orEmpty().substringAfter('#')
            repo.settings = repo.settings.copy(homeVisible = InstrumentationRegistry.getArguments()
                .getString("class").orEmpty().endsWith("#homeAndSeriesReturnToTheirFocusedContent"),
                preview = method in setOf("radioCornerAndReturnUseRemote", "videoCornerExpandsAndReturnsWithoutRestart"))
            val source = checkNotNull(repo.source)
            val store = PlaylistStore(db)
            val channels = store.allChannels(source.cacheKey()).toList()
                .mapIndexed { i, ch -> ch.copy(url = "http://127.0.0.1:8765/multi.mp4?channel=$i") }
            store.import(source.cacheKey()) { batch ->
                (channels + Channel("Test Radio", "http://127.0.0.1:8765/multi.mp4?radio", "Radio", radio = true, number = 25)).forEach(batch::channel)
            }
            val now = System.currentTimeMillis()
            programmeStop = now + 90_000
            EpgStore(db).storeShortEpg(channels.first().key, listOf(Programme(now - 60_000, programmeStop, "Remote acceptance programme")), now)
        }
    }
    @get:Rule(order = 2) val compose = createAndroidComposeRule<MainActivity>()
    private val directory get() = File(context.filesDir, "remote-acceptance/" +
        InstrumentationRegistry.getArguments().getString("class").orEmpty().substringAfter('#')).apply { mkdirs() }
    private fun session(): PlayerSession = MainActivity::class.java.getDeclaredField("currentPlayer")
        .apply { isAccessible = true }.get(compose.activity) as PlayerSession
    private fun text(id: Int) = hasText(context.getString(id)) and hasClickAction()
    private fun description(id: Int) = hasContentDescription(context.getString(id)) and hasClickAction()

    private fun checkpoint(name: String) {
        val prefix = File(directory, name)
        instrumentation.uiAutomation.takeScreenshot()?.let { bitmap ->
            prefix.resolveSibling(prefix.name + ".png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
        prefix.resolveSibling(prefix.name + ".txt").writeText(runCatching {
            compose.onAllNodes(isRoot(), useUnmergedTree = true).printToString(60)
        }.getOrElse { it.toString() })
        compose.runOnUiThread {
            File(directory, "lifecycle.txt").appendText("$name stage=${compose.activity.lifecycle.currentState} windowFocus=${compose.activity.hasWindowFocus()}\n")
            session().let { File(directory, "playback.txt").appendText("$name position=${it.position} paused=${it.state.value.paused} video=${it.state.value.videoEnabled} current=${it.current?.key} error=${it.state.value.error}\n") }
        }
    }
    @After fun finalEvidence() {
        runCatching { checkpoint("final-${System.currentTimeMillis()}") }
            .onFailure { File(directory, "capture-errors.txt").appendText(it.toString() + "\n") }
    }
    private fun key(code: Int) {
        File(directory, "keys.txt").appendText("${System.currentTimeMillis()} key=$code\n")
        instrumentation.sendKeyDownUpSync(code)
        compose.waitForIdle()
    }
    private fun focused(matcher: SemanticsMatcher) = compose.onAllNodes(matcher and isFocused())
        .fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
    private fun awaitFocus(matcher: SemanticsMatcher) {
        compose.waitUntil(10_000) { focused(matcher) }
        compose.onNode(matcher and isFocused()).assertIsDisplayed()
    }
    private fun walk(matcher: SemanticsMatcher, direction: Int, limit: Int = 24) {
        repeat(limit) { if (focused(matcher)) return; key(direction) }
        awaitFocus(matcher)
    }
    private fun activate(matcher: SemanticsMatcher, direction: Int = KeyEvent.KEYCODE_DPAD_DOWN) {
        walk(matcher, direction)
        compose.onNode(matcher and isFocused()).assertIsDisplayed()
        key(KeyEvent.KEYCODE_DPAD_CENTER)
    }
    private fun initialRail() {
        awaitFocus(hasText("Test MP4") and hasClickAction())
        key(KeyEvent.KEYCODE_BACK)
        key(KeyEvent.KEYCODE_BACK)
        awaitFocus(description(R.string.section_live))
    }
    private fun railSection(id: Int) {
        activate(description(id))
    }
    private fun playing() {
        compose.waitUntil(20_000) {
            var ready = false
            compose.runOnUiThread { session().let { ready = it.current != null && !it.state.value.buffering && !it.state.value.paused && it.state.value.error == null && it.position > 0 } }
            ready
        }
        var before = 0L
        compose.runOnUiThread { before = session().position }
        compose.waitUntil(5_000) {
            var advances = false
            compose.runOnUiThread { advances = session().position > before + 200 && session().state.value.error == null }
            advances
        }
    }
    private fun movie() {
        initialRail()
        railSection(R.string.section_movies)
        awaitFocus(hasText("Test multi audio subtitles", substring = true) and hasClickAction())
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        val resume = hasText(context.getString(R.string.vod_continue_at, "0:30")) and hasClickAction()
        awaitFocus(resume)
        key(KeyEvent.KEYCODE_ENTER)
        playing()
        checkpoint("movie-started")
    }
    private fun pause() {
        walk(description(R.string.player_pause), KeyEvent.KEYCODE_DPAD_DOWN, 3)
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        compose.waitUntil(5_000) { var paused = false; compose.runOnUiThread { paused = session().state.value.paused }; paused }
        awaitFocus(description(R.string.player_play))
    }
    private fun more() {
        activate(description(R.string.section_more), KeyEvent.KEYCODE_DPAD_RIGHT)
        compose.onNodeWithText(context.getString(R.string.player_controls)).assertIsDisplayed()
    }
    private fun expandCorner() {
        val movies = hasText(context.getString(R.string.label_count, context.getString(R.string.section_movies), 0)) and hasClickAction()
        walk(movies, KeyEvent.KEYCODE_DPAD_RIGHT)
        checkpoint("corner-entry-column")
        activate(text(R.string.full_screen), KeyEvent.KEYCODE_DPAD_DOWN)
    }

    @Test fun settingsScrollAndMoreReturnFocus() {
        initialRail()
        railSection(R.string.section_more)
        awaitFocus(text(R.string.more_favorites))
        key(KeyEvent.KEYCODE_DPAD_DOWN)
        awaitFocus(text(R.string.more_history))
        key(KeyEvent.KEYCODE_ENTER)
        checkpoint("history-open")
        key(KeyEvent.KEYCODE_BACK)
        awaitFocus(text(R.string.more_history))
        key(KeyEvent.KEYCODE_DPAD_DOWN)
        activate(text(R.string.section_settings))
        awaitFocus(text(R.string.settings_playlist))
        walk(text(R.string.settings_player), KeyEvent.KEYCODE_DPAD_DOWN)
        checkpoint("settings-player-scrolled")
        repeat(2) {
            key(KeyEvent.KEYCODE_DPAD_CENTER)
            awaitFocus(text(R.string.settings_help_title))
            key(KeyEvent.KEYCODE_BACK)
            awaitFocus(text(R.string.settings_player))
        }
        checkpoint("settings-player-restored")
        key(KeyEvent.KEYCODE_BACK)
        awaitFocus(text(R.string.section_settings))
    }

    @Test fun homeAndSeriesReturnToTheirFocusedContent() {
        compose.waitUntil(10_000) { compose.onAllNodes(isFocused() and hasText("Test", substring = true)).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() }
        val label = compose.onNode(isFocused()).fetchSemanticsNode().config[SemanticsProperties.Text].first().text
        checkpoint("home-focused-card")
        key(KeyEvent.KEYCODE_DPAD_LEFT)
        compose.onNode(isFocused() and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)).assertIsDisplayed()
        railSection(R.string.section_series)
        awaitFocus(hasText("Test Series") and hasClickAction())
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        checkpoint("series-page")
        key(KeyEvent.KEYCODE_BACK)
        awaitFocus(hasText("Test Series") and hasClickAction())
        key(KeyEvent.KEYCODE_BACK)
        key(KeyEvent.KEYCODE_BACK)
        awaitFocus(description(R.string.section_series))
        activate(description(R.string.section_home), KeyEvent.KEYCODE_DPAD_UP)
        awaitFocus(hasText(label) and hasClickAction())
        checkpoint("home-restored-card")
    }

    @Test fun vodPlayPauseMenuAndBack() {
        movie()
        pause()
        checkpoint("vod-paused")
        more()
        checkpoint("vod-menu")
        key(KeyEvent.KEYCODE_BACK)
        awaitFocus(description(R.string.section_more))
        walk(description(R.string.player_play), KeyEvent.KEYCODE_DPAD_LEFT)
        key(KeyEvent.KEYCODE_ENTER)
        playing()
        key(KeyEvent.KEYCODE_BACK)
        key(KeyEvent.KEYCODE_MENU)
        awaitFocus(description(R.string.player_pause))
        key(KeyEvent.KEYCODE_DPAD_DOWN)
        checkpoint("vod-after-menu-down")
        key(KeyEvent.KEYCODE_DPAD_UP)
        checkpoint("vod-after-menu-up")
        key(KeyEvent.KEYCODE_DPAD_DOWN)
        compose.onNode(description(R.string.player_pause)).assertIsFocused()
        key(KeyEvent.KEYCODE_BACK)
        key(KeyEvent.KEYCODE_BACK)
        compose.onNode(hasText(context.getString(R.string.vod_continue_at, ""), substring = true) and hasClickAction()).assertIsDisplayed()
        checkpoint("vod-returned-to-card")
    }

    @Test fun subtitleOffsetMenuUsesRemoteAndPreservesPlayback() {
        movie()
        pause()
        val file = File(context.cacheDir, "updates/remote-subtitle.srt").apply {
            parentFile!!.mkdirs()
            writeText("1\n00:00:00,000 --> 00:02:00,000\nREMOTE SUBTITLE\n\n")
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val filter = IntentFilter(Intent.ACTION_OPEN_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); addDataType("*/*") }
        val monitor = instrumentation.addMonitor(filter, Instrumentation.ActivityResult(Activity.RESULT_OK,
            Intent().setData(uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)), true)
        try {
            more()
            activate(text(R.string.player_subtitle_file))
            assertEquals(1, monitor.hits)
            compose.waitUntil(10_000) { var attached = false; compose.runOnUiThread { attached = session().current?.subtitleUrl == uri.toString() }; attached }
            more()
            val offset = hasText(context.getString(R.string.player_subtitle_offset, 0L)) and hasClickAction()
            activate(offset)
            compose.onNodeWithText("remote-subtitle.srt").assertIsDisplayed()
            val decrease = text(R.string.player_subtitle_offset_decrease)
            walk(decrease, KeyEvent.KEYCODE_DPAD_LEFT)
            var before = 0L
            compose.runOnUiThread { before = session().position }
            key(KeyEvent.KEYCODE_DPAD_CENTER)
            compose.runOnUiThread { assertEquals(-500L, session().current!!.subtitleOffsetMs); assertTrue(session().state.value.paused); assertEquals(before, session().position) }
            activate(text(R.string.player_subtitle_offset_increase), KeyEvent.KEYCODE_DPAD_RIGHT)
            key(KeyEvent.KEYCODE_DPAD_CENTER)
            compose.runOnUiThread { assertEquals(500L, session().current!!.subtitleOffsetMs) }
            activate(text(R.string.player_subtitle_offset_reset), KeyEvent.KEYCODE_DPAD_RIGHT)
            compose.runOnUiThread { assertEquals(0L, session().current!!.subtitleOffsetMs); assertTrue(session().state.value.paused); assertEquals(before, session().position) }
            checkpoint("subtitle-offset-reset")
            key(KeyEvent.KEYCODE_BACK)
        } finally { instrumentation.removeMonitor(monitor); file.delete() }
    }

    @Test fun radioCornerAndReturnUseRemote() {
        awaitFocus(hasText("Test MP4") and hasClickAction())
        activate(hasText("Test Radio") and hasClickAction())
        playing()
        compose.runOnUiThread { assertTrue(session().current!!.radio); assertFalse(session().state.value.videoEnabled) }
        key(KeyEvent.KEYCODE_BACK)
        awaitFocus(hasText("Test Radio") and hasClickAction())
        key(KeyEvent.KEYCODE_BACK)
        key(KeyEvent.KEYCODE_BACK)
        railSection(R.string.section_more)
        compose.onNodeWithText("Test Radio · ${context.getString(R.string.corner_audio_only)}").assertIsDisplayed()
        checkpoint("radio-more")
        // Natural spatial navigation from More into the shared audio bar.
        expandCorner()
        checkpoint("radio-expanded")
        key(KeyEvent.KEYCODE_BACK)
        awaitFocus(text(R.string.full_screen))
        activate(text(R.string.stop), KeyEvent.KEYCODE_DPAD_RIGHT)
        compose.waitUntil(5_000) { var stopped = false; compose.runOnUiThread { stopped = session().current == null }; stopped }
    }

    @Test fun videoCornerExpandsAndReturnsWithoutRestart() {
        awaitFocus(hasText("Test MP4") and hasClickAction())
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        playing()
        val player = session()
        key(KeyEvent.KEYCODE_BACK)
        awaitFocus(hasText("Test MP4") and hasClickAction())
        key(KeyEvent.KEYCODE_BACK)
        key(KeyEvent.KEYCODE_BACK)
        railSection(R.string.section_more)
        compose.onNodeWithTag("cornerPlayer").assertIsDisplayed()
        checkpoint("video-corner")
        var before = 0L
        compose.runOnUiThread { before = player.position }
        walk(text(R.string.section_settings), KeyEvent.KEYCODE_DPAD_DOWN)
        checkpoint("video-corner-entry-row")
        activate(text(R.string.full_screen), KeyEvent.KEYCODE_DPAD_RIGHT)
        playing()
        assertSame(player, session())
        compose.runOnUiThread { assertTrue(player.position >= before) }
        checkpoint("video-expanded")
        key(KeyEvent.KEYCODE_BACK)
        compose.onNodeWithTag("cornerPlayer").assertIsDisplayed()
        awaitFocus(text(R.string.full_screen))
        activate(text(R.string.stop), KeyEvent.KEYCODE_DPAD_RIGHT)
        compose.runOnUiThread { assertNull(player.current) }
    }

    @Test fun programmeTimerArmsFromEpgThroughRemoteMenu() {
        awaitFocus(hasText("Test MP4") and hasClickAction())
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        playing()
        compose.waitUntil(10_000) { var bound = false; compose.runOnUiThread { bound = session().programme.value?.stop == programmeStop }; bound }
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        walk(description(R.string.section_more), KeyEvent.KEYCODE_DPAD_RIGHT)
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        activate(text(R.string.player_sleep))
        activate(text(R.string.player_sleep_end_programme))
        compose.runOnUiThread { assertTrue(session().sleepAtProgrammeEnd.value); assertTrue(session().sleepRemainingMs.value!! > 0) }
        checkpoint("programme-timer-armed")
        compose.waitUntil(100_000) { var stopped = false; compose.runOnUiThread { stopped = session().current == null }; stopped }
        assertTrue(System.currentTimeMillis() >= programmeStop)
        checkpoint("programme-timer-stopped")
    }

    @Test fun systemPipReturnsUsingRecentAppsKeys() {
        check(Build.VERSION.SDK_INT >= 26 && context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE))
        movie()
        val player = session()
        val activity = compose.activity
        key(KeyEvent.KEYCODE_HOME)
        compose.waitUntil(10_000) { activity.isInPictureInPictureMode }
        key(KeyEvent.KEYCODE_APP_SWITCH)
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        compose.waitUntil(10_000) { !activity.isInPictureInPictureMode && activity.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) }
        assertSame(player, session())
        assertSame(activity, compose.activity)
        playing()
        checkpoint("system-pip-returned")
    }
}
