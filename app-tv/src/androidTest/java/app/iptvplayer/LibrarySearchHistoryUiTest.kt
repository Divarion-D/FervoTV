package app.iptvplayer

import android.view.KeyEvent
import androidx.compose.ui.input.key.Key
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
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

import androidx.compose.ui.test.*
import app.iptvplayer.core.Repository
import app.iptvplayer.core.db.AppDb
import app.iptvplayer.core.db.EpgStore
import app.iptvplayer.core.model.StartScreen
import app.iptvplayer.core.model.PlaylistRefresh
import app.iptvplayer.core.model.VodKind
import app.iptvplayer.core.source.userKey
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.After
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalTestApi::class)
class LibrarySearchHistoryUiTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @get:Rule(order = 0)
    val fixture = BoundedDeviceRule(homeVisibleOnPhone = true)

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun tab(text: String) = hasText(text) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)

    private fun action(text: String) = hasText(text) and SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick)

    private fun category(text: String) = hasText(text) and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)

    private fun pressBack() {
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.waitForIdle()
    }

    @After fun captureRemoteResult() {
        if (!fixture.tv) return
        val folder = java.io.File(context.filesDir, "remote-acceptance/" +
            InstrumentationRegistry.getArguments().getString("class").orEmpty().substringAfter('#')).apply { mkdirs() }
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        automation.takeScreenshot()?.let { bitmap ->
            folder.resolve("final.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
        folder.resolve("final.txt").writeText(runCatching {
            compose.onAllNodes(isRoot(), useUnmergedTree = true).printToString(60)
        }.getOrElse { it.toString() })
    }

    @Test
    fun opensLibrarySearchAndHistoryWithTheDeviceInputMode() {
        val tv = fixture.tv
        if (tv) remoteOpensLibrarySearchAndHistory() else touchOpensLibrarySearchAndHistory()
    }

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
        activate(if (fixture.tv) hasContentDescription(title) and hasClickAction() else tab(title))
    }

    private fun openSearch() {
        val repo = Repository(context)
        repo.settings = repo.settings.copy(startScreen = StartScreen.HOME, homeVisible = true)
        compose.runOnUiThread { compose.activity.showApp(repo) }
        if (fixture.tv) section(R.string.section_search)
        else activate(hasContentDescription(context.getString(R.string.section_search)) and hasClickAction())
    }

    @Test fun searchFiltersChannelsProgrammesAndVodThenBackClearsQuery() {
        val now = System.currentTimeMillis()
        val epg = EpgStore(AppDb.get(context))
        val guide = epg.addSource("http://127.0.0.1:8765/f20-guide.xml")
        epg.updateSource(guide.copy(refresh = PlaylistRefresh.MANUAL))
        val fmt = SimpleDateFormat("yyyyMMddHHmmss Z", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val xml = """<tv><channel id="media-test-mp4"><display-name>Test MP4</display-name></channel>
            <programme channel="media-test-mp4" start="${fmt.format(Date(now - 60_000))}" stop="${fmt.format(Date(now + 3_600_000))}"><title>Test bulletin F20</title></programme></tv>"""
        epg.import(guide.id, xml.byteInputStream(), 1, now)
        openSearch()
        if (fixture.tv) activate(action(context.getString(R.string.search_everything)))
        compose.onNode(hasSetTextAction()).performTextReplacement("Test")
        compose.onNode(hasSetTextAction()).performImeAction()
        fun await(text: String) = compose.waitUntil(10_000) {
            compose.onAllNodes(hasText(text, substring = true) and hasClickAction()).fetchSemanticsNodes().isNotEmpty()
        }
        await("Test MP4")
        // Only channels when one kind is selected; the second kind adds its own rows.
        val channelChip = context.getString(R.string.search_kind_channels)
        activate(hasText(channelChip, substring = true) and hasClickAction())
        compose.onAllNodes(hasText("Test multi audio subtitles", substring = true) and hasClickAction()).assertCountEquals(0)
        activate(hasText(context.getString(R.string.search_kind_programmes), substring = true) and hasClickAction())
        compose.onNode(hasScrollToNodeAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            .performScrollToNode(hasText("Test bulletin F20"))
        await("Test bulletin F20")
        activate(hasText(context.getString(R.string.label_count, context.getString(R.string.section_movies), 1)) and hasClickAction())
        compose.onNode(hasScrollToNodeAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            .performScrollToNode(hasText("Test multi audio subtitles", substring = true))
        await("Test multi audio subtitles")
        pressBack()
        compose.onNode(action(context.getString(R.string.search_everything))).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.search_quick)).assertIsDisplayed()
    }

    @Test fun smallXtreamImportKeepsLiveUsableAndSearchScopedToSource() {
        val server = java.net.ServerSocket(0, 8, java.net.InetAddress.getByName("127.0.0.1"))
        val release = java.util.concurrent.CountDownLatch(1)
        val requested = java.util.concurrent.CountDownLatch(1)
        val failure = java.util.concurrent.atomic.AtomicReference<Throwable?>()
        val worker = Thread({
            try {
                while (!server.isClosed) server.accept().use { socket ->
                    socket.soTimeout = 5_000
                    val reader = socket.getInputStream().bufferedReader()
                    val line = reader.readLine().orEmpty()
                    while (!reader.readLine().isNullOrEmpty()) { /* consume HTTP headers */ }
                    val action = android.net.Uri.parse(line.substringAfter("GET ").substringBefore(" HTTP/"))
                        .getQueryParameter("action")
                    val body = when (action) {
                        null -> """{"user_info":{"auth":1,"status":"Active"}}"""
                        "get_live_categories", "get_vod_categories", "get_series_categories" ->
                            """[{"category_id":"1","category_name":"F20"}]"""
                        "get_live_streams" -> """[{"stream_id":1,"name":"F20 live","category_id":"1"}]"""
                        "get_vod_streams" -> {
                            requested.countDown()
                            check(release.await(20, java.util.concurrent.TimeUnit.SECONDS)) { "Library release timed out" }
                            """[{"stream_id":2,"name":"F20 movie","category_id":"1","container_extension":"mp4"}]"""
                        }
                        "get_series" -> """[{"series_id":3,"name":"F20 series","category_id":"1"}]"""
                        "get_short_epg" -> """{"epg_listings":[]}"""
                        else -> error("Unexpected fake Xtream action: $action")
                    }.toByteArray()
                    socket.getOutputStream().apply {
                        write("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
                        write(body)
                        flush()
                    }
                }
            } catch (e: Throwable) {
                if (!server.isClosed) failure.set(e)
            }
        }, "f20-fake-xtream").apply { start() }
        val repo = Repository(context)
        val source = app.iptvplayer.core.model.Source.Xtream("http://127.0.0.1:${server.localPort}", "f20", "synthetic")
        try {
            assertEquals(source, runBlocking { repo.recognize(app.iptvplayer.core.model.Source.M3u("${source.server}/get.php?username=f20&password=synthetic")) })
            assertEquals(1, runBlocking { repo.load(source) })
            assertTrue(requested.await(10, java.util.concurrent.TimeUnit.SECONDS))
            assertTrue(repo.libraryState.value is app.iptvplayer.core.db.LibraryState.Running)
            repo.source = source
            repo.settings = repo.settings.copy(startScreen = StartScreen.LIVE, preview = false)
            compose.runOnUiThread { compose.activity.showApp(repo) }
            compose.waitUntil(10_000) { compose.onAllNodes(hasText("F20 live")).fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(hasText("F20 live") and hasClickAction()).assertIsDisplayed()
            release.countDown()
            compose.waitUntil(10_000) { repo.libraryState.value !is app.iptvplayer.core.db.LibraryState.Running }
            val done = repo.libraryState.value as app.iptvplayer.core.db.LibraryState.Done
            assertEquals(1, done.result.movies)
            assertEquals(1, done.result.series)
            val result = runBlocking { repo.search(source, "F20") }
            assertEquals(1, result.channels.size)
            assertEquals(1, result.movies.size)
            assertEquals(1, result.series.size)
            // Previous fixture remains stored, but cannot leak through the active source's search.
            assertTrue(runBlocking { repo.search(source, "Test multi").movies.isEmpty() })
        } finally {
            release.countDown()
            try {
                runBlocking {
                    kotlinx.coroutines.withTimeout(10_000) {
                        repo.libraryState.first { it !is app.iptvplayer.core.db.LibraryState.Running }
                    }
                }
            } finally {
                server.close()
                worker.join(6_000)
                check(!worker.isAlive) { "Fake Xtream server did not stop" }
            }
        }
        failure.get()?.let { throw AssertionError("Fake Xtream failed", it) }
    }

    @Test fun hiddenVodCategoryStaysOutOfSearchAndHome() {
        val repo = Repository(context)
        val source = repo.source!!
        runBlocking { repo.setVodCategoriesHidden(source, VodKind.MOVIE, listOf("Movies"), true) }
        openSearch()
        if (fixture.tv) activate(action(context.getString(R.string.search_everything)))
        compose.onNode(hasSetTextAction()).performTextReplacement("Test multi")
        compose.onNode(hasSetTextAction()).performImeAction()
        // Wait for the final empty result, so an unfinished debounce cannot pass this assertion.
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText(context.getString(R.string.nothing_found))).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onAllNodes(hasText("Test multi audio subtitles", substring = true) and hasClickAction()).assertCountEquals(0)
        pressBack()
        section(R.string.section_home)
        compose.onAllNodes(hasText("Test multi audio subtitles", substring = true) and hasClickAction()).assertCountEquals(0)
        assertNotNull(runBlocking { repo.watch("${source.userKey()}|movie|multi") })
    }

    @Test fun removesHistoryEntryAndFavoriteThroughTheirMenus() {
        val repo = Repository(context)
        val key = "${repo.source!!.userKey()}|movie|multi"
        runBlocking { repo.setVodFavorite(key, true) }
        openSearch()
        section(R.string.section_more)
        activate(action(context.getString(R.string.more_history)))
        fun menu(title: String) {
            val row = hasText(title, substring = true) and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)
            compose.waitUntil(10_000) { compose.onAllNodes(row).fetchSemanticsNodes().isNotEmpty() }
            val node = compose.onAllNodes(row).onFirst()
            if (fixture.tv) {
                node.performSemanticsAction(SemanticsActions.RequestFocus)
                InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_MENU)
            } else node.performTouchInput { longClick() }
        }
        menu("Test multi audio subtitles")
        activate(action(context.getString(R.string.history_remove)))
        compose.waitUntil(10_000) { runBlocking { repo.watch(key) == null } }
        assertTrue(runBlocking { repo.vodItem(repo.source!!, VodKind.MOVIE, key)!!.favorite })
        if (!fixture.tv) activate(hasContentDescription(context.getString(R.string.back)) and hasClickAction())
        activate(action(context.getString(R.string.more_favorites)))
        menu("Test multi audio subtitles")
        activate(action(context.getString(R.string.fav_remove)))
        compose.waitUntil(10_000) { runBlocking { !repo.vodItem(repo.source!!, VodKind.MOVIE, key)!!.favorite } }
        assertNotNull(runBlocking { repo.vodItem(repo.source!!, VodKind.MOVIE, key) })
    }

    private fun touchOpensLibrarySearchAndHistory() {
        val movies = tab(context.getString(R.string.section_movies))
        val series = tab(context.getString(R.string.section_series))
        val home = tab(context.getString(R.string.section_home))
        val more = tab(context.getString(R.string.section_more))

        compose.waitUntil(10_000) { compose.onAllNodes(movies).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(movies).performTouchInput { click() }
        compose.onNode(movies).assertIsSelected()
        compose.waitUntil(10_000) {
            runCatching { compose.onNodeWithText("Test multi audio subtitles", substring = true).assertIsDisplayed() }.isSuccess
        }

        compose.onNode(series).performTouchInput { click() }
        compose.onNode(series).assertIsSelected()
        compose.onNodeWithText("Test Series").assertIsDisplayed()

        compose.onNode(home).performTouchInput { click() }
        compose.onNodeWithContentDescription(context.getString(R.string.section_search)).performTouchInput { click() }
        compose.onNodeWithText(context.getString(R.string.search_everything)).assertIsDisplayed()

        compose.onNode(more).performTouchInput { click() }
        compose.onNodeWithText(context.getString(R.string.more_history)).performTouchInput { click() }
        compose.onNodeWithText("Test multi audio subtitles").assertIsDisplayed()
        compose.onNodeWithText("Test Series").assertIsDisplayed()
    }

    private fun remoteOpensLibrarySearchAndHistory() {
        val live = context.getString(R.string.section_live)
        val movies = context.getString(R.string.section_movies)

        compose.waitUntil(10_000) { compose.onAllNodes(hasText("Test MP4")).fetchSemanticsNodes().isNotEmpty() }
        pressBack()
        compose.waitUntil(10_000) {
            runCatching { compose.onNode(category(context.getString(R.string.group_all))).assertIsFocused() }.isSuccess
        }
        pressBack()
        compose.waitUntil(10_000) { runCatching { compose.onNodeWithContentDescription(live).assertIsFocused() }.isSuccess }
        compose.onRoot().performKeyInput {
            repeat(2) { pressKey(Key.DirectionDown) }
            pressKey(Key.DirectionCenter)
        }
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("Test multi audio subtitles", substring = true)).fetchSemanticsNodes().isNotEmpty() }

        pressBack()
        compose.waitUntil(10_000) {
            runCatching { compose.onNode(category(context.getString(R.string.group_all_movies))).assertIsFocused() }.isSuccess
        }
        pressBack()
        compose.waitUntil(10_000) { runCatching { compose.onNodeWithContentDescription(movies).assertIsFocused() }.isSuccess }
        compose.onRoot().performKeyInput {
            repeat(3) { pressKey(Key.DirectionUp) }
            pressKey(Key.DirectionCenter)
        }
        compose.onNodeWithText(context.getString(R.string.search_everything)).assertIsDisplayed()

        pressBack()
        val searchRail = hasContentDescription(context.getString(R.string.section_search)) and isFocused()
        // Rail-opened Search has the root exit guard, not a return-to-Movies jump.
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_LEFT)
        compose.waitForIdle()
        repeat(8) {
            if (compose.onAllNodes(searchRail).fetchSemanticsNodes().isEmpty()) {
                InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_UP)
                compose.waitForIdle()
            }
        }
        compose.onNode(searchRail).assertIsFocused()
        compose.onRoot().performKeyInput {
            repeat(3) { pressKey(Key.DirectionDown) }
            pressKey(Key.DirectionCenter)
        }
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasContentDescription(movies) and isSelected()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText("Test multi audio subtitles", substring = true) and isFocused()).fetchSemanticsNodes().isNotEmpty()
        }
        pressBack()
        compose.waitUntil(10_000) {
            runCatching { compose.onNode(category(context.getString(R.string.group_all_movies))).assertIsFocused() }.isSuccess
        }
        pressBack()
        compose.waitUntil(10_000) { runCatching { compose.onNodeWithContentDescription(movies).assertIsFocused() }.isSuccess }
        compose.onRoot().performKeyInput {
            repeat(2) { pressKey(Key.DirectionDown) }
            pressKey(Key.DirectionCenter)
        }
        compose.waitUntil(10_000) {
            runCatching { compose.onNode(action(context.getString(R.string.more_favorites))).assertIsFocused() }.isSuccess
        }
        compose.onRoot().performKeyInput {
            pressKey(Key.DirectionDown)
            pressKey(Key.DirectionCenter)
        }
        compose.onNodeWithText("Test multi audio subtitles").assertIsDisplayed()
        compose.onNodeWithText("Test Series").assertIsDisplayed()
    }
}
