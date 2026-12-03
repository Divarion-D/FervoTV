package app.iptvplayer

import android.view.KeyEvent
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.swipe
import androidx.compose.ui.geometry.Offset
import android.content.pm.ActivityInfo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.hasProgressBarRangeInfo
import app.iptvplayer.core.Repository
import app.iptvplayer.core.player.PlayerSession
import app.iptvplayer.core.player.ExoEngine
import app.iptvplayer.core.db.PlaylistStore
import app.iptvplayer.core.source.cacheKey
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.printToString
import java.io.File
import androidx.compose.ui.test.hasClickAction
import app.iptvplayer.core.db.AppDb
import org.junit.rules.ExternalResource
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalTestApi::class)
class NavigationUiTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @get:Rule(order = 0)
    val fixture = BoundedDeviceRule()

    @get:Rule(order = 1)
    val pendingMedia = object : ExternalResource() {
        private lateinit var server: ServerSocket
        private lateinit var worker: Thread
        private val sockets = CopyOnWriteArrayList<Socket>()
        private var acceptanceMethod = false
        private var liveAcceptance = false
        override fun apply(base: org.junit.runners.model.Statement, description: org.junit.runner.Description): org.junit.runners.model.Statement {
            acceptanceMethod = description.methodName == "navigatesWithTheDeviceInputMode"
            return super.apply(base, description)
        }
        override fun before() {
            liveAcceptance = fixture.tv && acceptanceMethod
            if (liveAcceptance) {
                // This route needs decoded media, unlike the loading-key regressions below.
                val db = AppDb.get(context)
                val repo = Repository(context, db)
                repo.settings = repo.settings.copy(preview = true, liveTiles = false)
                val source = checkNotNull(repo.source)
                val store = PlaylistStore(db)
                val channels = store.allChannels(source.cacheKey()).toList().mapIndexed { i, ch ->
                    ch.copy(url = "http://127.0.0.1:8765/multi.mp4?channel=$i")
                }
                store.import(source.cacheKey()) { batch -> channels.forEach(batch::channel) }
                // Seed history to test the panel independently of its 60-second eligibility rule.
                runBlocking { repo.watched(channels[1].key); kotlinx.coroutines.delay(10); repo.watched(channels[0].key) }
                return
            }
            server = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
            worker = thread(name = "p0-pending-media") {
                try { while (!server.isClosed) sockets += server.accept() }
                catch (e: java.net.SocketException) { if (!server.isClosed) throw e }
            }
            try {
                val db = AppDb.get(context)
                val source = UiFixtures.seed(context.packageName, db, "http://127.0.0.1:${server.localPort}")
                Repository(context, db).source = source
            } catch (e: Throwable) { after(); throw e }
        }
        override fun after() {
            if (liveAcceptance) return
            server.close()
            worker.join(3_000)
            sockets.forEach { it.close() }
            check(!worker.isAlive)
        }
    }

    @get:Rule(order = 2)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun tab(text: String) =
        hasText(text) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)

    private fun channel(text: String) =
        hasText(text) and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)

    @Test
    fun navigatesWithTheDeviceInputMode() {
        val tv = fixture.tv
        if (tv) {
            try {
                remoteMovesFocusBetweenLiveChannels()
            } catch (failure: Throwable) {
                // Preserve the actual failing surface before Activity/fixture teardown.
                runCatching {
                    File(context.filesDir, "p1-live-failure.txt").writeText(
                        failure.toString() + "\n" + compose.onAllNodes(isRoot(), useUnmergedTree = true).printToString(60),
                    )
                    InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()?.let { bitmap ->
                        File(context.filesDir, "p1-live-failure.png").outputStream().use {
                            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                        }
                        bitmap.recycle()
                    }
                }.onFailure { failure.addSuppressed(it) }
                throw failure
            }
        } else {
            touchMovesFromLiveToMoreAndBack()
        }
    }

    private fun key(code: Int) {
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(code)
        compose.waitForIdle()
    }

    private fun position(number: Int) {
        val text = context.getString(R.string.player_position, number)
        compose.waitUntil(10_000) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(text).assertIsDisplayed()
    }

    private fun openFirstPlayer() {
        compose.waitUntil(10_000) { compose.onAllNodes(channel("Test MP4")).fetchSemanticsNodes().isNotEmpty() }
        if (fixture.tv) {
            compose.onNode(channel("Test MP4")).assertIsFocused()
            key(KeyEvent.KEYCODE_DPAD_CENTER)
        } else compose.onNode(channel("Test MP4")).performTouchInput { click() }
        position(1)
    }

    @Test fun channelKeysWrapDuringLoadingAndControlsReturnFocus() {
        openFirstPlayer()
        compose.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertIsDisplayed()
        for ((code, expected) in listOf(
            KeyEvent.KEYCODE_CHANNEL_UP to 2, KeyEvent.KEYCODE_CHANNEL_DOWN to 1,
            KeyEvent.KEYCODE_CHANNEL_DOWN to 24, KeyEvent.KEYCODE_CHANNEL_UP to 1,
            KeyEvent.KEYCODE_PAGE_UP to 2, KeyEvent.KEYCODE_PAGE_DOWN to 1,
            KeyEvent.KEYCODE_DPAD_UP to 2, KeyEvent.KEYCODE_DPAD_DOWN to 1,
            KeyEvent.KEYCODE_MEDIA_NEXT to 2, KeyEvent.KEYCODE_MEDIA_PREVIOUS to 1,
        )) { key(code); position(expected) }
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        compose.onNodeWithContentDescription(context.getString(R.string.channel_next)).assertIsDisplayed()
        key(KeyEvent.KEYCODE_CHANNEL_DOWN); position(24)
        key(KeyEvent.KEYCODE_CHANNEL_UP); position(1)
        key(KeyEvent.KEYCODE_BACK) // controls
        key(KeyEvent.KEYCODE_BACK) // player
        compose.waitUntil(10_000) { compose.onAllNodes(channel("Test MP4")).fetchSemanticsNodes().isNotEmpty() }
        if (fixture.tv) compose.onNode(channel("Test MP4")).assertIsFocused()
    }

    @Test fun previousControlWalksAdjacentChannelsInsteadOfRecalling() {
        openFirstPlayer()
        key(KeyEvent.KEYCODE_CHANNEL_UP); position(2)
        key(KeyEvent.KEYCODE_CHANNEL_UP); position(3)
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        val previous = compose.onNodeWithContentDescription(context.getString(R.string.channel_previous))
        previous.performTouchInput { click() }; position(2)
        previous.performTouchInput { click() }; position(1)
    }

    @Test fun sideRailReturnsToTheSameChannel() {
        check(fixture.tv)
        compose.waitUntil(10_000) { compose.onAllNodes(channel("Test MP4")).fetchSemanticsNodes().isNotEmpty() }
        key(KeyEvent.KEYCODE_DPAD_DOWN)
        compose.onNode(channel("Test MPEG-TS")).assertIsFocused()
        key(KeyEvent.KEYCODE_BACK)
        key(KeyEvent.KEYCODE_BACK)
        compose.onNodeWithContentDescription(context.getString(R.string.section_live)).assertIsFocused()
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        val category = hasText(context.getString(R.string.group_all)) and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)
        compose.waitUntil(5_000) { compose.onAllNodes(category and isFocused()).fetchSemanticsNodes().isNotEmpty() }
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        compose.waitUntil(5_000) { compose.onAllNodes(channel("Test MPEG-TS") and isFocused()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(channel("Test MPEG-TS")).assertIsFocused()
    }

    @Test fun phonePortraitGesturesAndTouchTargets() = phoneGestures(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT)
    @Test fun phoneLandscapeGesturesAndTouchTargets() = phoneGestures(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE)

    private fun phoneGestures(orientation: Int) {
        check(!fixture.tv)
        compose.runOnUiThread { compose.activity.requestedOrientation = orientation }
        compose.waitForIdle()
        compose.onNode(channel("Test MP4")).performTouchInput { longClick() }
        compose.onNodeWithText(context.getString(R.string.menu_watching).uppercase()).assertIsDisplayed()
        key(KeyEvent.KEYCODE_BACK)
        openFirstPlayer()
        compose.onRoot().performTouchInput { click(Offset(width * .5f, height * .4f)) }
        for (id in listOf(R.string.channel_previous, R.string.channel_next)) {
            val bounds = compose.onNodeWithContentDescription(context.getString(id)).getUnclippedBoundsInRoot()
            org.junit.Assert.assertTrue("Touch width", bounds.right - bounds.left >= 48.dp)
            org.junit.Assert.assertTrue("Touch height", bounds.bottom - bounds.top >= 48.dp)
        }
        key(KeyEvent.KEYCODE_BACK)
        compose.onRoot().performTouchInput { swipe(Offset(width * .5f, height * .7f), Offset(width * .5f, height * .3f), 400) }
        position(2)
        compose.onRoot().performTouchInput { swipe(Offset(width * .5f, height * .3f), Offset(width * .5f, height * .7f), 400) }
        position(1)
        compose.onRoot().performTouchInput { swipe(Offset(width * .1f, height * .5f), Offset(width * .5f, height * .5f), 400) }
        compose.waitUntil(5_000) { runCatching { compose.onNodeWithTag("video-panel").assertIsDisplayed() }.isSuccess }
        compose.onNode(hasTestTag("video-panel") and hasText(context.getString(R.string.group_all))).assertIsDisplayed()
        key(KeyEvent.KEYCODE_BACK)
        compose.onNodeWithTag("video-panel").assertDoesNotExist()
        compose.onRoot().performTouchInput { swipe(Offset(width * .9f, height * .5f), Offset(width * .5f, height * .5f), 400) }
        compose.waitUntil(5_000) { runCatching { compose.onNodeWithTag("video-panel").assertIsDisplayed() }.isSuccess }
        compose.onNode(hasTestTag("video-panel") and hasText(context.getString(R.string.panel_recent))).assertIsDisplayed()
        key(KeyEvent.KEYCODE_BACK)
        compose.onNodeWithTag("video-panel").assertDoesNotExist()
        key(KeyEvent.KEYCODE_BACK)
        compose.onNode(channel("Test MP4")).assertIsDisplayed()
    }

    @Test
    fun searchBackRestoresTheLiveList() {
        val hint = context.getString(R.string.search_channels)
        compose.waitUntil(10_000) { compose.onAllNodes(hasText(hint)).fetchSemanticsNodes().isNotEmpty() }
        if (fixture.tv) {
            // Reach the search pill with the remote, without requesting focus directly.
            repeat(12) {
                if (compose.onAllNodes(hasText(hint) and isFocused()).fetchSemanticsNodes().isEmpty()) {
                    key(KeyEvent.KEYCODE_DPAD_UP)
                }
            }
            repeat(8) {
                if (compose.onAllNodes(hasText(hint) and isFocused()).fetchSemanticsNodes().isEmpty()) key(KeyEvent.KEYCODE_DPAD_LEFT)
            }
            compose.onNodeWithText(hint).assertIsFocused()
            compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)
            key(KeyEvent.KEYCODE_DPAD_CENTER)
        } else {
            compose.onNodeWithText(hint).performTouchInput { click() }
        }
        compose.waitUntil(5_000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size == 1 }
        InstrumentationRegistry.getInstrumentation().sendStringSync("Channel 24")
        // IME Back and application Back can be separate events on a real phone.
        repeat(2) {
            if (compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty()) key(KeyEvent.KEYCODE_BACK)
        }
        compose.waitUntil(10_000) { compose.onAllNodes(channel("Channel 24")).fetchSemanticsNodes().isNotEmpty() }
        if (fixture.tv) {
            key(KeyEvent.KEYCODE_DPAD_DOWN)
            compose.onNode(channel("Channel 24")).assertIsFocused()
        }
        key(KeyEvent.KEYCODE_BACK)
        compose.waitUntil(10_000) { compose.onAllNodes(channel("Test MP4")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(hint).assertIsDisplayed()
        if (fixture.tv) compose.onNodeWithText(hint).assertIsFocused()
    }

    private fun touchMovesFromLiveToMoreAndBack() {
        val configuration = context.resources.configuration
        assertFalse(
            "Phone UI job must use the narrow layout",
            configuration.screenWidthDp >= 600 && configuration.screenWidthDp > configuration.screenHeightDp,
        )
        val live = tab(context.getString(R.string.section_live))
        val more = tab(context.getString(R.string.section_more))

        compose.waitUntil(10_000) { compose.onAllNodes(live).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(live).assertIsSelected()
        compose.onNode(more).performTouchInput { click() }
        compose.onNode(more).assertIsSelected()
        compose.onNodeWithText(context.getString(R.string.more_favorites)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.more_history)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.section_settings)).assertIsDisplayed()

        compose.onNode(live).performTouchInput { click() }
        compose.onNode(live).assertIsSelected()
        compose.onNodeWithText(context.getString(R.string.search_channels)).assertIsDisplayed()
    }

    private fun session(): PlayerSession = MainActivity::class.java.getDeclaredField("currentPlayer")
        .apply { isAccessible = true }.get(compose.activity) as PlayerSession

    private fun playing() {
        compose.waitUntil(20_000) {
            var ready = false
            compose.runOnUiThread {
                session().let { ready = it.current != null && !it.state.value.buffering &&
                    !it.state.value.paused && it.state.value.error == null && it.position > 0 }
            }
            ready
        }
        var before = 0L
        compose.runOnUiThread { before = session().position }
        compose.waitUntil(5_000) {
            var advancing = false
            compose.runOnUiThread { advancing = session().position > before + 200 && session().state.value.error == null }
            advancing
        }
    }

    private fun evidence(step: String) {
        InstrumentationRegistry.getInstrumentation().sendStatus(0, android.os.Bundle().apply {
            putString("navigation_step", step)
        })
    }

    private fun awaitFocus(matcher: SemanticsMatcher) {
        compose.waitUntil(10_000) { compose.onAllNodes(matcher and isFocused()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(matcher).assertIsFocused().assertIsDisplayed()
    }

    private fun hint(key: String, action: Int) {
        // The footer caption can repeat a heading; identify its preceding key label.
        val afterKey = SemanticsMatcher("hint caption after $key") { caption ->
            val siblings = caption.parent?.children.orEmpty()
            val index = siblings.indexOfFirst { it.id == caption.id }
            index > 0 && hasText(key).matches(siblings[index - 1])
        }
        compose.onNode(hasText(context.getString(action)) and afterKey).assertIsDisplayed()
    }

    private fun remoteMovesFocusBetweenLiveChannels() {
        val first = channel("Test MP4")
        awaitFocus(first)
        hint(context.getString(R.string.key_ok), R.string.hint_watch)
        hint("◀", R.string.hint_categories)
        evidence("list rows and remote hints visible")

        // Page in the list, then return via categories and the section rail.
        key(KeyEvent.KEYCODE_CHANNEL_DOWN)
        awaitFocus(channel("Channel 11"))
        key(KeyEvent.KEYCODE_CHANNEL_UP)
        awaitFocus(first)
        key(KeyEvent.KEYCODE_BACK)
        hint("▶", R.string.hint_channels)
        key(KeyEvent.KEYCODE_BACK)
        awaitFocus(androidx.compose.ui.test.hasContentDescription(context.getString(R.string.section_live)))
        hint(context.getString(R.string.key_ok), R.string.hint_open)
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitFocus(first)
        evidence("list page 1 -> 11 -> 1; rail -> categories -> same row")

        playing()
        compose.onNodeWithTag("live-video-surface").assertIsDisplayed()
        val player = session()
        lateinit var exo: Any
        lateinit var timeline: Any
        var previewPosition = 0L
        compose.runOnUiThread {
            val engine = PlayerSession::class.java.getDeclaredMethod("getEngine")
                .apply { isAccessible = true }.invoke(player) as ExoEngine
            exo = ExoEngine::class.java.getDeclaredField("exo").apply { isAccessible = true }
                .get(engine)
            timeline = exo.javaClass.getMethod("getCurrentTimeline").apply { isAccessible = true }.invoke(exo)
            previewPosition = player.position
            assertEquals(1, exo.javaClass.getMethod("getMediaItemCount").apply { isAccessible = true }.invoke(exo))
        }
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        position(1)
        compose.onNodeWithTag("live-preview-overlay").assertDoesNotExist()
        playing()
        compose.runOnUiThread {
            assertSame("Activity must retain its playback session", player, session())
            assertSame("Fullscreen must retain the prepared media timeline", timeline, exo.javaClass.getMethod("getCurrentTimeline").apply { isAccessible = true }.invoke(exo))
            assertTrue("Playback must continue past the preview position", player.position > previewPosition)
        }
        evidence("decoded preview -> fullscreen: same session/timeline, advancing position")

        // 1 -> 3 makes Recall (1) distinguishable from the adjacent previous channel (2).
        key(KeyEvent.KEYCODE_3)
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        position(3)
        key(KeyEvent.KEYCODE_LAST_CHANNEL); position(1)
        key(KeyEvent.KEYCODE_LAST_CHANNEL); position(3)
        key(KeyEvent.KEYCODE_CHANNEL_DOWN); position(2)
        key(KeyEvent.KEYCODE_CHANNEL_DOWN); position(1)
        key(KeyEvent.KEYCODE_CHANNEL_UP); position(2)
        evidence("digit 3 + OK; Recall 3 -> 1 -> 3; adjacent CH- 3 -> 2 -> 1; CH+ -> 2")

        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        val panel = hasAnyAncestor(hasTestTag("video-panel"))
        compose.waitUntil(5_000) { compose.onAllNodes(hasTestTag("video-panel")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasText(context.getString(R.string.panel_recent)) and hasTestTag("video-panel")).assertIsDisplayed()
        val recentFirst = hasText("1  Test MP4") and hasClickAction() and panel
        awaitFocus(recentFirst)
        key(KeyEvent.KEYCODE_DPAD_DOWN)
        awaitFocus(hasText("2  Test MPEG-TS") and hasClickAction() and panel)
        key(KeyEvent.KEYCODE_DPAD_UP)
        awaitFocus(recentFirst)
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        position(1)
        compose.onNodeWithTag("video-panel").assertDoesNotExist()
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        compose.waitUntil(5_000) { compose.onAllNodes(hasTestTag("video-panel")).fetchSemanticsNodes().isNotEmpty() }
        key(KeyEvent.KEYCODE_BACK)
        compose.onNodeWithTag("video-panel").assertDoesNotExist()
        position(1)
        evidence("seeded recent panel: D-pad first -> second -> first; OK switches 2 -> 1; reopen and Back dismiss")

        key(KeyEvent.KEYCODE_BACK)
        awaitFocus(first)
        compose.onNodeWithTag("live-video-surface").assertIsDisplayed()
        playing()
        compose.runOnUiThread { assertSame(player, session()) }
        evidence("Back fullscreen -> preview/list, focus on last watched channel 1, playback advances")
    }
}
