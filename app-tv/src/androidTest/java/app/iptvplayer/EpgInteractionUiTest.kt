package app.iptvplayer

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.iptvplayer.core.player.ExoEngine
import app.iptvplayer.core.player.PlayerSession
import app.iptvplayer.core.Repository
import app.iptvplayer.core.db.AppDb
import app.iptvplayer.core.db.EpgStore
import app.iptvplayer.core.db.PlaylistStore
import app.iptvplayer.core.db.UserStore
import app.iptvplayer.core.epg.GuideWindow
import app.iptvplayer.core.epg.HOUR_MS
import app.iptvplayer.core.model.Channel
import app.iptvplayer.core.model.ChannelItem
import app.iptvplayer.core.model.GuideRow
import app.iptvplayer.core.model.Programme
import app.iptvplayer.core.model.Source
import app.iptvplayer.core.source.cacheKey
import app.iptvplayer.ui.*
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.CopyOnWriteArrayList

/** Component interaction contracts; the Activity's real-time ticker is deliberately not replaced. */
@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalTestApi::class)
class EpgInteractionUiTest {
    @get:Rule(order = 0) val fixture = BoundedDeviceRule()
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private var player: PlayerSession? = null
    private lateinit var repo: Repository
    private lateinit var db: AppDb
    private lateinit var server: ServerSocket
    private lateinit var worker: Thread
    private lateinit var source: Source.M3u
    private lateinit var channel: Channel
    private lateinit var boundChannel: Channel
    private val requests = CopyOnWriteArrayList<String>()
    private val responses = CopyOnWriteArrayList<String>()
    private val serverErrors = CopyOnWriteArrayList<Throwable>()
    private val programmes = listOf(
        Programme(NOW - HOUR_MS / 2, NOW + HOUR_MS / 2, "Current bulletin", "Synthetic description"),
        Programme(NOW + HOUR_MS, NOW + 2 * HOUR_MS, "Next bulletin"),
        Programme(NOW + DAY, NOW + DAY + HOUR_MS, "Tomorrow bulletin"),
    )
    private val root get() = "http://127.0.0.1:${server.localPort}"

    @Before fun setup() {
        // Dispose the shell's effects/player before mounting production EPG components on its Activity.
        compose.runOnUiThread { compose.activity.setContent { } }
        compose.waitForIdle()
        db = AppDb.get(context)
        repo = Repository(context, db)
        server = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        worker = Thread({
            try {
                while (!server.isClosed) server.accept().use { socket ->
                    socket.soTimeout = 3000
                    val input = socket.getInputStream().bufferedReader()
                    val request = requireNotNull(input.readLine())
                    while (!input.readLine().isNullOrEmpty()) { }
                    requests += request
                    val error = request.contains("stream_id=43")
                    val body = when {
                        request.contains("/guide.xml") -> xmltv()
                        // shortcut: fixed control ends in 2100; replace when LiveScreen accepts a test clock.
                        request.contains("stream_id=44") -> """{"epg_listings":[{"title":"U2hvcnQgYnVsbGV0aW4=","start_timestamp":"1","stop_timestamp":"4102444800"}]}"""
                        else -> """{"epg_listings":[]}"""
                    }
                    val bytes = body.toByteArray(Charsets.UTF_8)
                    socket.getOutputStream().write(("HTTP/1.1 ${if (error) "503 Unavailable" else "200 OK"}\r\n" +
                        "Content-Length: ${bytes.size}\r\nConnection: close\r\n\r\n").toByteArray())
                    socket.getOutputStream().write(bytes)
                    responses += request
                }
            } catch (e: Exception) {
                if (!server.isClosed) serverErrors += e
            }
        }, "epg-interaction-fixture").also { it.start() }
        source = Source.M3u("$root/playlist.m3u")
        channel = Channel("Manual channel", "$root/unused", "Synthetic")
        boundChannel = Channel("Bulletin", "$root/bound", "Synthetic", tvgId = "bulletin")
        PlaylistStore(db).import(source.cacheKey(), userKey = "epg-interaction") {
            it.channel(channel)
            it.channel(boundChannel)
        }
        val epg = EpgStore(db)
        val id = epg.addSource("$root/guide.xml").id
        importGuide(id)
        assertEquals(3, schedule(boundChannel).size)
    }

    @After fun cleanup() {
        compose.runOnUiThread { compose.activity.setContent { } }
        compose.waitForIdle()
        compose.runOnUiThread { player?.release(); compose.activity.finish() }
        if (::server.isInitialized) server.close()
        if (::worker.isInitialized) {
            worker.join(5000)
            assertFalse("Fixture worker must stop", worker.isAlive)
        }
        assertTrue("Fixture server failures: $serverErrors", serverErrors.isEmpty())
        // BoundedDeviceRule restores preferences and clears only .uitest tables after Activity teardown.
    }

    private fun <T> io(block: suspend () -> T): T = runBlocking { withTimeout(10_000) { block() } }
    private fun schedule(ch: Channel) = io { repo.schedule(source, ch.key, NOW - DAY, NOW + 2 * DAY) }
    private fun item(ch: Channel) = ChannelItem(ch, 1, false, false)
    private fun mount(content: @Composable () -> Unit) {
        compose.runOnUiThread { compose.activity.setContent { AppTheme { Box(Modifier.fillMaxSize()) { content() } } } }
    }
    private fun importGuide(id: Long) {
        val connection = URL("$root/guide.xml").openConnection().apply {
            connectTimeout = 3000
            readTimeout = 3000
        }
        connection.getInputStream().use { EpgStore(db).import(id, it, days = 3, now = NOW) }
    }
    private fun xmltv(): String {
        val format = SimpleDateFormat("yyyyMMddHHmmss Z", Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("UTC") }
        return "<tv><channel id=\"bulletin\"><display-name>Bulletin</display-name><icon src=\"$root/logo.png\"/></channel>" +
            programmes.joinToString("") {
                "<programme channel=\"bulletin\" start=\"${format.format(Date(it.start))}\" stop=\"${format.format(Date(it.stop))}\"><title>${it.title}</title><desc>${it.description.orEmpty()}</desc></programme>"
            } + "</tv>"
    }
    private fun button(id: Int) = compose.onNode(hasText(context.getString(id)) and hasClickAction())
    private fun activate(node: SemanticsNodeInteraction) {
        if (generateSequence(node.fetchSemanticsNode().parent) { it.parent }.any { SemanticsActions.ScrollBy in it.config }) node.performScrollTo()
        if (fixture.tv) {
            node.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.RequestFocus) { it() }
            node.assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
        } else node.performTouchInput { click() }
    }

    @Test fun currentNextAndControlledProgrammeChange() {
        val schedule = schedule(boundChannel)
        var now by mutableLongStateOf(NOW)
        mount { DetailsPanel(item(boundChannel), schedule, now, Modifier.fillMaxSize()) }
        compose.onNodeWithText("Current bulletin").assertIsDisplayed()
        compose.onNodeWithText("Synthetic description").assertIsDisplayed()
        compose.onNodeWithText("Next bulletin").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.next_up)).assertIsDisplayed()
        compose.runOnIdle { now = NOW + HOUR_MS }
        compose.onNodeWithText("Current bulletin").assertDoesNotExist()
        compose.onNodeWithText("Next bulletin").assertIsDisplayed()
        compose.onNodeWithText("Tomorrow bulletin").assertIsDisplayed()
        compose.runOnIdle { now = NOW + 3 * HOUR_MS }
        compose.onNodeWithText(context.getString(R.string.no_programme)).assertIsDisplayed()
    }

    @Test fun gridNowGapAndNextDay() {
        val rows = flowOf(PagingData.from(listOf(GuideRow(item(boundChannel), schedule(boundChannel)))))
        val window = GuideWindow(NOW - DAY, NOW + 2 * DAY)
        val cursor = GuideCursor(NOW - HOUR_MS / 2, at = NOW)
        val focus = FocusRequester()
        var chosen: Programme? = null
        var channelClicks = 0
        val hits = mutableListOf<String>()
        mount {
            val paging = rows.collectAsLazyPagingItems()
            Column(Modifier.fillMaxSize()) {
                GuideDetails(paging, window, cursor, NOW, Modifier.fillMaxWidth())
                GuideGrid(paging, window, cursor, 3, NOW, null, true, focus,
                    Modifier.weight(1f).testTag("grid"), {},
                    { _, _, _ -> channelClicks++; hits += "channel@${cursor.viewStart}" },
                    { _, _, p, _ -> chosen = p; hits += "${p?.title}@${cursor.viewStart}" })
            }
        }
        compose.waitUntil(5000) { compose.onAllNodesWithText("Bulletin").fetchSemanticsNodes().isNotEmpty() }
        compose.runOnIdle {
            assertTrue(cursor.placed)
            assertTrue(kotlin.math.abs(cursor.span / 3 - (NOW - cursor.viewStart)) <= 1)
        }
        if (fixture.tv) {
            compose.runOnIdle { focus.requestFocus() }
            compose.onNodeWithTag("grid").assertIsFocused().performKeyInput { pressKey(Key.DirectionRight) }
            compose.runOnIdle { assertTrue(cursor.inRow); assertEquals(NOW, cursor.at) }
            compose.onNodeWithTag("grid").performKeyInput { pressKey(Key.DirectionCenter) }
            compose.runOnIdle { assertEquals("Current bulletin", chosen?.title) }
            compose.onNodeWithTag("grid").performKeyInput { pressKey(Key.DirectionRight) }
            compose.onNodeWithText(context.getString(R.string.no_programme)).assertIsDisplayed()
            compose.onNodeWithTag("grid").performKeyInput { pressKey(Key.DirectionCenter) }
            compose.runOnIdle { assertNull(chosen) }
        } else {
            tapTime(cursor, NOW)
            compose.runOnIdle { assertEquals("Current bulletin", chosen?.title) }
            tapTime(cursor, NOW + 3 * HOUR_MS / 4)
            compose.runOnIdle { assertEquals(1, channelClicks) }
        }
        // GuideCursor is the shared day/Now contract; shell toolbar wiring remains a separate acceptance boundary.
        compose.runOnIdle { cursor.inRow = true; cursor.show(NOW + DAY, NOW, 3) }
        compose.onNodeWithText("Tomorrow bulletin").assertIsDisplayed()
        if (fixture.tv) compose.onNodeWithTag("grid").performKeyInput { pressKey(Key.DirectionCenter) }
        else tapTime(cursor, NOW + DAY + HOUR_MS / 2)
        try { compose.waitUntil(5000) { chosen?.title == "Tomorrow bulletin" } }
        catch (e: ComposeTimeoutException) { throw AssertionError("hits=$hits view=${cursor.viewStart} at=${cursor.at} span=${cursor.span} density=${context.resources.displayMetrics.density}\n" + compose.onRoot().printToString(maxDepth = 50), e) }
        compose.runOnIdle { assertEquals("Tomorrow bulletin", chosen?.title); cursor.show(NOW, NOW, 3) }
        compose.onNodeWithText("Current bulletin").assertIsDisplayed()
    }

    @Test fun guideHintsFollowRemoteAreaAndStayHiddenOnTouch() {
        val settings = repo.settings.copy(preview = false)
        val session = PlayerSession { ExoEngine(context) }.also { player = it }
        mount {
            LiveScreen(repo, source, session, settings, true, null, {}, guide = true)
        }
        compose.waitUntil(5000) { compose.onAllNodesWithText("Bulletin", substring = true).fetchSemanticsNodes().isNotEmpty() }
        if (fixture.tv) {
            compose.waitUntil(5000) {
                compose.onAllNodesWithText(context.getString(R.string.hint_window_full)).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText(context.getString(R.string.hint_programmes)).assertIsDisplayed()
            compose.onRoot().performKeyInput { pressKey(Key.DirectionRight) }
            compose.onNodeWithText(context.getString(R.string.hint_to_channel)).assertIsDisplayed()
            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
            compose.onNodeWithText(context.getString(R.string.hint_window_full)).assertIsDisplayed()
        } else {
            compose.onNodeWithText(context.getString(R.string.key_long_ok)).assertDoesNotExist()
            compose.onNodeWithText(context.getString(R.string.hint_window_full)).assertDoesNotExist()
        }
    }

    private fun tapTime(cursor: GuideCursor, at: Long) {
        compose.runOnIdle { cursor.viewStart = at - HOUR_MS / 4; cursor.placed = true }
        val density = context.resources.displayMetrics.density
        compose.onNodeWithTag("grid").performTouchInput {
            click(Offset((128 + 4 + 150 / 4f) * density, (24 + 26) * density))
        }
    }

    private fun bindingCandidateReady() {
        compose.waitUntil(5000) { !compose.activity.window.decorView.hasWindowFocus() }
        compose.waitUntil(5000) { runCatching { button(R.string.epg_binding_reset).assertIsEnabled() }.isSuccess }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Bulletin · bulletin"))
        compose.onNodeWithText("Bulletin · bulletin").assertIsDisplayed()
    }

    @Test fun manualBindingCancelLogoAndShiftSurviveRefresh() {
        var open by mutableStateOf(true)
        mount { if (open) EpgBindingDialog(repo, channel) { open = false } }
        bindingCandidateReady()
        button(R.string.epg_binding_apply).assertIsNotEnabled()
        activate(compose.onNodeWithText("Bulletin · bulletin"))
        try { compose.waitUntil(5000) { runCatching { button(R.string.epg_binding_apply).assertIsEnabled() }.isSuccess } }
        catch (e: ComposeTimeoutException) { throw AssertionError(compose.onAllNodes(isRoot(), useUnmergedTree = true).printToString(maxDepth = 50), e) }
        activate(button(R.string.epg_binding_close))
        compose.runOnIdle { assertFalse(open) }
        compose.waitUntil(5000) { compose.activity.window.decorView.hasWindowFocus() }
        assertNull(io { UserStore(db).channelState(channel.key) }?.epg)
        compose.runOnIdle { open = true }
        bindingCandidateReady()
        activate(compose.onNodeWithText("Bulletin · bulletin"))
        try { compose.waitUntil(5000) { runCatching { button(R.string.epg_binding_apply).assertIsEnabled() }.isSuccess } }
        catch (e: ComposeTimeoutException) { throw AssertionError(compose.onAllNodes(isRoot(), useUnmergedTree = true).printToString(maxDepth = 50), e) }
        activate(compose.onNodeWithContentDescription(context.getString(R.string.epg_binding_logo)))
        activate(compose.onNodeWithText("+15"))
        button(R.string.epg_binding_apply).assertIsEnabled()
        activate(button(R.string.epg_binding_apply))
        try { compose.waitUntil(5000) { !open } }
        catch (e: ComposeTimeoutException) { throw AssertionError("requests=$requests responses=$responses errors=$serverErrors\n" + compose.onRoot(useUnmergedTree = true).printToString(maxDepth = 50), e) }
        compose.waitUntil(5000) { compose.activity.window.decorView.hasWindowFocus() }
        val state = io { UserStore(db).channelState(channel.key) }!!
        assertEquals("bulletin", state.epg)
        assertEquals("$root/logo.png", state.logo)
        assertEquals(15, state.epgShift)
        repo.settings = repo.settings.copy(epgShift = 60)
        assertEquals(programmes.first().start + 15 * 60_000, schedule(channel).first().start)
        importGuide(io { EpgStore(db).sourceList() }.single().id)
        assertEquals(15, io { UserStore(db).channelState(channel.key) }!!.epgShift)
        assertEquals(programmes.first().start + 15 * 60_000, schedule(channel).first().start)

        // Use the real guide toolbar after refresh; the controlled clock changes no device settings.
        val guideRepo = Repository(context, db, MutableStateFlow(NOW))
        val session = PlayerSession { ExoEngine(context) }.also { player = it }
        var inGuide by mutableStateOf(!fixture.tv)
        mount {
            LiveScreen(guideRepo, source, session, repo.settings.copy(preview = false, epgDays = 3),
                true, null, {}, guide = inGuide, onGuide = { inGuide = it })
        }
        if (fixture.tv) {
            val row = hasText(channel.name) and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)
            compose.waitUntil(5000) { compose.onAllNodes(row and isFocused()).fetchSemanticsNodes().isNotEmpty() }
            compose.onRoot().performKeyInput { pressKey(Key.DirectionRight) }
            val programme = hasText("Current bulletin") and
                SemanticsMatcher.keyIsDefined(SemanticsActions.RequestFocus) and
                SemanticsMatcher.keyNotDefined(SemanticsActions.OnLongClick)
            compose.waitUntil(5000) { compose.onAllNodes(programme and isFocused()).fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(programme).performKeyInput { pressKey(Key.DirectionLeft) }
            compose.waitUntil(5000) { compose.onAllNodes(row and isFocused()).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithContentDescription(context.getString(R.string.view_guide)).performTouchInput { click() }
        }
        compose.waitUntil(5000) {
            compose.onAllNodesWithText("Current bulletin").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Current bulletin").assertIsDisplayed()
        compose.onNodeWithText("Synthetic description").assertIsDisplayed()
        if (fixture.tv) {
            compose.onRoot().performKeyInput { pressKey(Key.DirectionRight) }
            compose.onNodeWithText(context.getString(R.string.hint_to_channel)).assertIsDisplayed()
            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
            compose.onNodeWithText(context.getString(R.string.hint_window_full)).assertIsDisplayed()
        }
        // Toolbar and day sheet use actual touch input, even in forced-TV.
        button(R.string.day_today).performTouchInput { click() }
        button(R.string.day_tomorrow).performTouchInput { click() }
        button(R.string.day_tomorrow).assertIsDisplayed()
        compose.onNodeWithContentDescription(context.getString(R.string.guide_now)).performTouchInput { click() }
        button(R.string.day_today).assertIsDisplayed()
        compose.onNodeWithText("Current bulletin").assertIsDisplayed()

        mount { if (open) EpgBindingDialog(repo, channel) { open = false } }
        compose.runOnIdle { open = true }
        bindingCandidateReady()
        activate(button(R.string.epg_binding_reset))
        compose.waitUntil(5000) { !open }
        assertNull(io { UserStore(db).channelState(channel.key) }?.epg)
        assertTrue(schedule(channel).isEmpty())
    }

    @Test fun shortEpgEmptyAndErrorKeepNoProgrammeAndRespectCooldown() = try {
        val xtream = Source.Xtream(root, "synthetic", "synthetic")
        val empty = Channel("Empty short guide", "$root/empty", "Synthetic", key = "synthetic|42")
        val failed = Channel("Failed short guide", "$root/failed", "Synthetic", key = "synthetic|43")
        val populated = Channel("Populated short guide", "$root/populated", "Synthetic", key = "synthetic|44")
        PlaylistStore(db).import(xtream.cacheKey(), userKey = "synthetic") {
            it.channel(empty); it.channel(failed); it.channel(populated)
        }
        val settings = repo.settings.copy(preview = !fixture.tv, liveTiles = false)
        val session = PlayerSession { ExoEngine(context) }.also { player = it }
        mount { LiveScreen(repo, xtream, session, settings, true, null, {}) }

        fun row(ch: Channel) = hasText(ch.name) and
            SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.OnLongClick)
        fun select(ch: Channel, streamId: Int) {
            compose.waitUntil(5000) { compose.onAllNodes(row(ch)).fetchSemanticsNodes().isNotEmpty() }
            val node = compose.onNode(row(ch))
            if (!fixture.tv) node.performScrollTo()
            if (fixture.tv) {
                val channels = listOf(empty, failed, populated)
                fun focusedIndex() = channels.indexOfFirst {
                    compose.onAllNodes(row(it) and isFocused()).fetchSemanticsNodes().isNotEmpty()
                }
                compose.waitUntil(5000) { focusedIndex() >= 0 }
                repeat(channels.size) {
                    val at = focusedIndex()
                    check(at >= 0) { "No channel has remote focus" }
                    val target = channels.indexOf(ch)
                    if (at != target) {
                        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(
                            if (target > at) android.view.KeyEvent.KEYCODE_DPAD_DOWN else android.view.KeyEvent.KEYCODE_DPAD_UP,
                        )
                        compose.waitForIdle()
                    }
                }
                node.assertIsFocused()
            } else node.performTouchInput { click() }
            compose.waitUntil(5000) {
                responses.any { it.contains("action=get_short_epg") && it.contains("stream_id=$streamId&") }
            }
        }
        // A successful control must reach the screen: removing LiveScreen's request/read path must fail this test.
        select(populated, 44)
        compose.waitUntil(5000) {
            compose.onAllNodes(row(populated) and hasText("Short bulletin")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(row(populated)).assertIsDisplayed()
        for ((ch, id) in listOf(empty to 42, failed to 43)) {
            select(ch, id)
            compose.onNode(row(ch)).assertIsDisplayed()
                .assert(hasText("Short bulletin").not())
            if (fixture.tv) compose.onNodeWithText(context.getString(R.string.no_programme)).assertIsDisplayed()
            assertNull(EpgStore(db).binding(xtream.cacheKey(), ch.key)?.epgId)
            assertTrue(io { repo.schedule(xtream, ch.key, NOW - DAY, NOW + DAY) }.isEmpty())
        }
        // Check cooldown only after the screen initiated both failed/empty requests.
        io { repo.loadShortEpg(xtream, empty); repo.loadShortEpg(xtream, failed) }
        assertEquals(3, requests.count { it.contains("action=get_short_epg") && it.contains("limit=10") })
        for (id in 42..44) assertEquals(1, requests.count {
            it.contains("action=get_short_epg") && it.contains("stream_id=$id&")
        })
        // A fresh instance has no cooldown entry, so this must make a real request and propagate HTTP 503.
        val error = runCatching { io { Repository(context, db).loadShortEpg(xtream, failed) } }.exceptionOrNull()
        assertTrue("HTTP 503 must reach the caller", error is app.iptvplayer.core.net.HttpException)
        assertEquals(503, (error as app.iptvplayer.core.net.HttpException).code)
        assertEquals(2, requests.count { it.contains("action=get_short_epg") && it.contains("stream_id=43&") })
    } catch (failure: Throwable) {
        val semantics = compose.onAllNodes(isRoot(), useUnmergedTree = true).printToString(maxDepth = 50)
        context.openFileOutput("epg-short-failure.txt", 0).bufferedWriter().use {
            it.write("requests=$requests\nresponses=$responses\nerrors=$serverErrors\n$semantics")
        }
        InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()?.let { bitmap ->
            context.openFileOutput("epg-short-failure.png", 0).use {
                bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
            }
            bitmap.recycle()
        }
        throw AssertionError("requests=$requests responses=$responses errors=$serverErrors\n$semantics", failure)
    }

    private companion object {
        val NOW = System.currentTimeMillis() / 60_000 * 60_000
        const val DAY = 24 * HOUR_MS
    }
}
