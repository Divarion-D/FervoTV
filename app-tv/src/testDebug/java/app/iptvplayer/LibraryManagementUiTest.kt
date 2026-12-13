package app.iptvplayer

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.room.Room
import app.iptvplayer.core.Repository
import app.iptvplayer.core.db.*
import app.iptvplayer.core.model.*
import app.iptvplayer.core.player.*
import kotlinx.coroutines.flow.MutableStateFlow
import app.iptvplayer.core.source.cacheKey
import app.iptvplayer.core.source.userKey
import app.iptvplayer.ui.*
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w1280dp-h720dp-land-television")
@OptIn(ExperimentalTestApi::class)
class LibraryManagementUiTest {
    private lateinit var db: AppDb
    @get:Rule(order = 0) val closer = object : TestWatcher() {
        override fun finished(description: Description) { if (::db.isInitialized) db.close() }
    }
    @get:Rule(order = 1) val compose = createAndroidComposeRule<ComponentActivity>()
    private lateinit var repo: Repository
    private val source = Source.M3u("http://127.0.0.1/library.m3u")
    private lateinit var series: VodItem
    private val player = PlayerSession { error("Management must not start playback") }

    @Before fun seed() {
        shadowOf(compose.activity.getSystemService(UiModeManager::class.java))
            .setCurrentModeType(Configuration.UI_MODE_TYPE_TELEVISION)
        listOf("settings", "series").forEach {
            compose.activity.getSharedPreferences(it, Context.MODE_PRIVATE).edit().clear().commit()
        }
        db = Room.inMemoryDatabaseBuilder(compose.activity, AppDb::class.java).allowMainThreadQueries().build()
        repo = Repository(compose.activity, db)
        val store = LibraryStore(db)
        store.import(source.cacheKey(), source.userKey()) { out ->
            out.item(VodEntry(VodKind.SERIES, "show", "Show", "Shows"))
            out.item(VodEntry(VodKind.MOVIE, "alpha", "Alpha", "Drama", url = "http://127.0.0.1/a.mp4"))
            out.item(VodEntry(VodKind.MOVIE, "beta", "Beta", "Drama", url = "http://127.0.0.1/b.mp4"))
            out.item(VodEntry(VodKind.MOVIE, "gamma", "Gamma", "Comedy", url = "http://127.0.0.1/c.mp4"))
        }
        store.storeEpisodes(source.cacheKey(), "show", listOf(
            EpisodeEntry("one", "show", 1, 1, "Show S01E01", "Pilot", "http://127.0.0.1/1.mp4"),
            EpisodeEntry("two", "show", 2, 1, "Show S02E01", "Return", "http://127.0.0.1/2.mp4", plot = "Episode plot", duration = 120000, released = "2026-01-01"),
            EpisodeEntry("three", "show", 2, 2, "Show S02E02", "Finale", "http://127.0.0.1/3.mp4"),
        ))
        series = runBlocking { repo.vodItem(source, VodKind.SERIES, "show")!! }
    }

    @After fun release() { player.release() }
    // Persist each checkpoint because Gradle buffers stderr until the test finishes.
    private val diagnostics = java.io.File("build/f18-diagnostics").apply { mkdirs() }
    private fun checkpoint(stage: String) {
        diagnostics.resolve("events.txt").appendText("${System.nanoTime()} $stage\n")
    }
    private fun text(id: Int) = compose.activity.getString(id)
    private fun click(id: Int) {
        val node = compose.onNode(hasText(text(id)) and hasClickAction())
        node.performScrollTo().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.RequestFocus) { it() }
        node.assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
    }
    private fun waitForOrder() = compose.waitUntil(5000) {
        compose.onAllNodes(isDialog()).fetchSemanticsNodes().isNotEmpty()
    }
    private fun waitForAbsent(label: String) = compose.waitUntil(5000) {
        compose.onAllNodesWithText(label).fetchSemanticsNodes().isEmpty()
    }
    private fun back() = compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
    private fun waitFor(label: String) = compose.waitUntil(5000) {
        compose.onAllNodes(hasText(label, substring = true) and hasClickAction()).fetchSemanticsNodes().isNotEmpty()
    }
    private fun group(label: String) = compose.onNode(hasText(label, substring = true) and hasClickAction())
    private fun menu(label: String) { waitFor(label); group(label).performScrollTo().performTouchInput { longClick() } }
    private fun library() {
        compose.setContent { AppTheme {
            var settings by remember { mutableStateOf(Settings()) }
            LibraryScreen(repo, source, player, settings, true, null, VodKind.MOVIE,
                setOf(VodKind.MOVIE, VodKind.SERIES), { settings = it }, {})
        } }
        waitFor("Alpha")
    }

    @Test fun oldHistorySelectionPlaysThatEpisodeInsteadOfTheLatestUnfinishedOne() {
        val id = runBlocking { repo.addSource("Synthetic", "S", source).id }
        val key = "$id|series|9"
        val old = "$key|1|1"
        val store = LibraryStore(db)
        store.import(id, id) { it.item(VodEntry(VodKind.SERIES, key, "Legacy show", "Shows")) }
        store.storeEpisodes(id, key, (1..2).map { number -> EpisodeEntry("$key|1|$number", key, 1, number,
            "Episode $number", "Episode $number", "https://synthetic.invalid/${100+number}.mp4") })
        db.libraryUser().putWatch((1..2).map { number -> Watch("$key|1|$number", VodKind.SERIES,
            seriesKey = key, season = 1, episode = number, title = "Legacy show", position = number * 20000L,
            duration = 600000, watchedAt = number.toLong(), sourceId = id) })
        assertHistoryJump(source, id, key, old, "https://synthetic.invalid/101.mp4")
    }

    @Test fun coldHistorySelectionResolvesAgainAfterTheRealEpisodeLoad() {
        val listener = java.net.ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1"))
        listener.soTimeout = 10000
        val base = "http://127.0.0.1:${listener.localPort}"
        val request = java.util.concurrent.atomic.AtomicReference<String>()
        val server = kotlin.concurrent.thread(isDaemon = true, name = "history-episode-fixture") {
            listener.accept().use { socket ->
                socket.soTimeout = 10000
                val input = socket.getInputStream().bufferedReader()
                request.set(input.readLine())
                while (!input.readLine().isNullOrEmpty()) { }
                val body = """{"episodes":{"1":[{"id":"101","episode_num":1,"title":"Episode 1","container_extension":"mp4"},{"id":"102","episode_num":2,"title":"Episode 2","container_extension":"mp4"}]}}""".toByteArray()
                socket.getOutputStream().apply {
                    write("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
                    write(body)
                    flush()
                }
            }
        }
        try {
            val connection = Source.Xtream(base, "u", "SYNTH-PASS")
            val id = runBlocking { repo.addSource("Synthetic", "S", connection).id }
            val key = "$id|$base|u|series|9"
            LibraryStore(db).import(id, id) { it.item(VodEntry(VodKind.SERIES, key, "Show", "Shows")) }
            db.libraryUser().putWatch((1..2).map { number -> Watch("$key|1|$number", VodKind.SERIES,
                seriesKey = key, season = 1, episode = number, title = "Show", position = number * 20000L,
                duration = 600000, watchedAt = number.toLong(), sourceId = id) })
            assertNull(runBlocking { repo.episode(id, "$key|1|1") })
            assertHistoryJump(connection, id, key, "$key|1|1", "$base/series/u/SYNTH-PASS/101.mp4")
            assertTrue(request.get().contains("action=get_series_info"))
            assertTrue(request.get().contains("series_id=9"))
        } finally {
            listener.close()
            server.join(1000)
        }
    }

    private fun assertHistoryJump(connection: Source, id: String, key: String, old: String, expectedUrl: String) {
        val session = PlayerSession { object : PlaybackEngine {
            override val state = MutableStateFlow(PlaybackState())
            override val position = 0L
            override val duration = 600000L
            override fun play(item: PlayItem) = Unit
            override fun retry() = Unit
            override fun pause() = Unit
            override fun resume() = Unit
            override fun setMuted(muted: Boolean) = Unit
            override fun seekTo(ms: Long) = Unit
            override fun stop() = Unit
            override fun setVideoView(view: android.view.View?) = Unit
            override fun release() = Unit
        } }
        val jump = Jump(key, null, JumpMode.PLAY, episode = old, sourceId = id)
        var shown by mutableStateOf(true)
        try {
            compose.setContent { AppTheme {
                if (shown) LibraryScreen(repo, connection, session, Settings(), true, null, VodKind.SERIES, setOf(VodKind.SERIES), {}, {}, jump = jump)
            } }
            compose.waitUntil(10000) { session.currentItem.value != null }
            val playing = session.currentItem.value!!
            assertEquals("$key|id|101", playing.key)
            assertEquals(expectedUrl, playing.url)
            assertEquals(20000L, playing.start)
        } finally {
            compose.runOnIdle { shown = false }
            compose.waitForIdle()
            session.release()
        }
    }

    @Test fun episodeGridKeepsSeasonProgressHiddenAndBackAcrossReopen() {
        runBlocking {
            repo.savePosition(series, repo.episodes(source, series).first { it.key == "two" }, 30000, 120000)
            repo.setWatched(series, listOf(repo.episodes(source, series).first { it.key == "three" }), true)
        }
        var opened by mutableStateOf(true)
        var plays = 0
        compose.setContent { AppTheme {
            if (opened) SeriesPage(repo, source, series, true, null, { emptyList() }, { _, _, _ -> plays++ }, {}, { opened = false })
        } }
        waitFor("Season 2")
        group("Season 2").performClick()
        compose.onNodeWithContentDescription(text(R.string.library_episode_grid)).performClick()
        compose.onNodeWithTag("episodes-grid").assertExists()
        compose.onNodeWithText("Episode plot").assertExists()
        click(R.string.vod_menu)
        click(R.string.vod_hide_watched)
        waitForAbsent("2. Finale")
        compose.onNodeWithText("2. Finale").assertDoesNotExist()
        back()
        compose.runOnIdle { assertFalse(opened); opened = true }
        compose.waitUntil(5000) { compose.onAllNodesWithText("1. Return").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("episodes-grid").assertExists()
        waitForAbsent("2. Finale")
        compose.onNodeWithText("2. Finale").assertDoesNotExist()
        compose.onNodeWithContentDescription(text(R.string.view_list)).performClick()
        compose.onNodeWithTag("episodes-list").assertExists()
        assertEquals(30000L, runBlocking { repo.episodes(source, series).first { it.key == "two" }.progress!!.position })
        assertEquals(0, plays)
    }

    @Test
    @Config(sdk = [34], qualifiers = "en-w600dp-h960dp-port-television")
    fun narrowSeriesRemoteActivatesHeaderControlsAndEpisodeOnce() {
        var favorites = 0
        val played = mutableListOf<String>()
        compose.setContent { AppTheme {
            SeriesPage(repo, source, series, false, null, { emptyList() },
                { episode, _, _ -> played += episode.key }, { favorites++ }, {})
        } }
        waitFor("Season 1")
        fun press(node: SemanticsNodeInteraction) {
            node.performScrollTo().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.RequestFocus) { it() }
            node.assertIsFocused()
            compose.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
        }
        press(compose.onNode(hasText(text(R.string.favorite_add)) and hasClickAction()))
        compose.runOnIdle { assertEquals(1, favorites); assertTrue(played.isEmpty()) }
        press(compose.onNodeWithContentDescription(text(R.string.library_episode_grid)))
        compose.onNodeWithTag("episodes-grid").assertExists()
        press(group("Season 2"))
        compose.onNodeWithText("1. Return").assertExists()
        press(compose.onNodeWithText("1. Return"))
        compose.runOnIdle { assertEquals(listOf("two"), played) }
        press(compose.onNodeWithContentDescription(text(R.string.view_list)))
        compose.onNodeWithTag("episodes-list").assertExists()
        press(compose.onNode(hasText(text(R.string.vod_menu)) and hasClickAction()))
        compose.onNode(hasText(text(R.string.vod_hide_watched)) and hasAnyAncestor(isDialog())).assertExists()
        back()
        compose.runOnIdle { assertEquals(listOf("two"), played) }
    }

    @Test fun collectionAndCategoryOrderSaveWhileBackDiscardsItemDraft() {
        diagnostics.resolve("events.txt").writeText("")
        checkpoint("order start")
        val first = runBlocking { repo.createVodCollection(VodKind.MOVIE, "First shelf") }
        val second = runBlocking { repo.createVodCollection(VodKind.MOVIE, "Second shelf") }
        runBlocking { repo.addToVodCollection(first, "alpha"); repo.addToVodCollection(first, "beta") }
        library()
        menu("First shelf")
        click(R.string.fav_move)
        waitForOrder()
        compose.onNode(isDialog()).performKeyInput { pressKey(Key.DirectionDown) }
        checkpoint("order Save before")
        compose.onNodeWithContentDescription(text(R.string.save)).performClick()
        compose.waitUntil(5000) { compose.onAllNodes(isDialog()).fetchSemanticsNodes().isEmpty() }
        checkpoint("order wait closed after")
        compose.waitUntil(5000) { runBlocking { repo.vodCollections(VodKind.MOVIE).first().map { it.id } == listOf(second, first) } }
        menu("Drama")
        click(R.string.fav_move)
        waitForOrder()
        compose.onNode(isDialog()).performKeyInput { pressKey(Key.DirectionDown) }
        checkpoint("order Save before")
        compose.onNodeWithContentDescription(text(R.string.save)).performClick()
        compose.waitUntil(5000) { compose.onAllNodes(isDialog()).fetchSemanticsNodes().isEmpty() }
        checkpoint("order wait closed after")
        compose.waitUntil(5000) { runBlocking { repo.vodCategories(source, VodKind.MOVIE, true).first().first().name == "Comedy" } }
        group("First shelf").performClick()
        checkpoint("order item menu before")
        menu("Alpha")
        checkpoint("order item menu after")
        click(R.string.fav_move)
        waitForOrder()
        compose.onNode(isDialog()).performKeyInput { pressKey(Key.DirectionDown) }
        checkpoint("order Back before")
        compose.runOnUiThread {
            val dialog = checkNotNull(org.robolectric.shadows.ShadowDialog.getLatestDialog())
            assertTrue(dialog.isShowing)
            (dialog as androidx.activity.ComponentDialog).onBackPressedDispatcher.onBackPressed()
        }
        checkpoint("order Back after")
        compose.waitUntil(5000) { compose.onAllNodes(isDialog()).fetchSemanticsNodes().isEmpty() }
        checkpoint("order wait closed after")
        val f = VodFilter(source.cacheKey(), VodKind.MOVIE, VodGroup.Collection(first))
        assertEquals(listOf("alpha", "beta"), runBlocking { repo.firstVod(f, 10).map { it.key } })
        checkpoint("order assert cancelled draft after")
        checkpoint("order reopen wait before")
        waitFor("Alpha")
        checkpoint("order reopen wait after; visibility before")
        group("Alpha").assertIsDisplayed()
        checkpoint("order reopen visible; UI long click before")
        group("Alpha").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnLongClick)
        checkpoint("order reopen UI long click after")
        click(R.string.fav_move)
        waitForOrder()
        compose.onNode(isDialog()).performKeyInput { pressKey(Key.DirectionDown) }
        checkpoint("order Save before")
        compose.onNodeWithContentDescription(text(R.string.save)).performClick()
        compose.waitUntil(5000) { compose.onAllNodes(isDialog()).fetchSemanticsNodes().isEmpty() }
        checkpoint("order wait closed after")
        compose.waitUntil(5000) { runBlocking { repo.firstVod(f, 10).map { it.key } == listOf("beta", "alpha") } }
        checkpoint("order complete")
    }

    @Test fun oversizedOrderIsRejectedWithoutSavingAPartialList() {
        LibraryStore(db).import(source.cacheKey(), source.userKey()) { out ->
            repeat(MAX_REORDER_CHANNELS + 1) { n ->
                out.item(VodEntry(VodKind.MOVIE, "large$n", if (n == 0) "Alpha" else "Item $n", "Drama", url = "http://127.0.0.1/$n.mp4"))
            }
        }
        library()
        waitFor("Drama")
        group("Drama").performScrollTo().performClick()
        menu("Alpha")
        click(R.string.fav_move)
        val warning = compose.activity.getString(R.string.reorder_too_large, MAX_REORDER_CHANNELS)
        compose.waitUntil(5000) { compose.onAllNodesWithText(warning).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(isDialog()).assertDoesNotExist()
        assertEquals(MAX_REORDER_CHANNELS + 1, runBlocking {
            repo.vodCount(VodFilter(source.cacheKey(), VodKind.MOVIE, VodGroup.Category("Drama")))
        })
    }

    @Test fun hiddenMovieLeavesCollectionAndSearchAndCanBeRestored() {
        val shelf = runBlocking { repo.createVodCollection(VodKind.MOVIE, "Shelf").also { repo.addToVodCollection(it, "alpha") } }
        library()
        waitFor("Shelf")
        group("Shelf").performScrollTo().performClick()
        menu("Alpha")
        click(R.string.hide)
        compose.waitUntil(5000) { compose.onAllNodesWithText("Alpha").fetchSemanticsNodes().isEmpty() }
        assertTrue(runBlocking { repo.search(source, "Alpha").movies.isEmpty() })
        assertTrue(runBlocking { repo.firstVod(VodFilter(source.cacheKey(), VodKind.MOVIE, VodGroup.Collection(shelf)), 10).isEmpty() })
        group("Shelf").performScrollTo()
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnLongClick)
        waitFor(text(R.string.collection_rename))
        compose.onNode(hasScrollToIndexAction() and hasAnyDescendant(hasText(text(R.string.collection_rename))))
            .performScrollToNode(hasText(text(R.string.show_hidden)))
        click(R.string.show_hidden)
        menu("Alpha")
        click(R.string.show)
        compose.waitUntil(5000) { runBlocking { repo.search(source, "Alpha").movies.size == 1 } }
    }
}
