package app.iptvplayer

import androidx.activity.ComponentActivity
import android.app.UiModeManager
import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.room.Room
import app.iptvplayer.core.Repository
import app.iptvplayer.core.db.ChannelFilter
import app.iptvplayer.core.db.AppDb
import app.iptvplayer.core.db.LibraryState
import app.iptvplayer.core.db.PlaylistStore
import app.iptvplayer.core.model.Channel
import app.iptvplayer.core.model.PlaylistRefresh
import app.iptvplayer.core.model.Source
import app.iptvplayer.core.model.StartScreen
import app.iptvplayer.core.model.Settings
import app.iptvplayer.core.player.PlayerMemory
import app.iptvplayer.core.source.cacheKey
import app.iptvplayer.ui.AppTheme
import app.iptvplayer.ui.SettingsScreen
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w400dp-h900dp-port")
class BackgroundStatusUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun settingsHeaderAndFocusedLastRowStayAboveStatusAndKeepFocus() {
        val mode = compose.activity.getSystemService(UiModeManager::class.java)
        val originalMode = mode.currentModeType
        shadowOf(mode).setCurrentModeType(Configuration.UI_MODE_TYPE_TELEVISION)
        val online = mutableStateOf(true)
        val state = mutableStateOf<LibraryState?>(null)
        val settings = Settings()
        val memory = PlayerMemory(compose.activity)
        var actions = 0
        try {
            compose.setContent { AppTheme {
                BackgroundStatusFrame(state.value, online.value, showStatus = true) {
                    Box(Modifier.fillMaxSize().testTag("settings-screen")) {
                        SettingsScreen(settings, "Fixture", "", "", false, { actions++ },
                            { actions++ }, { actions++ }, "", false, false, null,
                            { actions++ }, { actions++ }, { actions++ }, { actions++ }, { actions++ },
                            memory, { actions++ })
                    }
                }
            } }
            fun row(id: Int) = compose.onNode(hasText(compose.activity.getString(id)) and hasClickAction())
            row(R.string.settings_player).performScrollTo().performClick()
            val fullHeight = compose.onNodeWithTag("settings-screen").fetchSemanticsNode().boundsInRoot.height
            val last = row(R.string.settings_player_reset_subtitle_tracks)
            last.performScrollTo().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.RequestFocus)
            last.assertIsFocused()
            val back = compose.onNodeWithContentDescription(compose.activity.getString(R.string.back))
            for (running in listOf(false, true)) {
                compose.runOnIdle {
                    online.value = false
                    state.value = if (running) LibraryState.Running(250) else null
                }
                last.performScrollTo().assertIsDisplayed().assertIsFocused()
                back.assertIsDisplayed()
                val screen = compose.onNodeWithTag("settings-screen").fetchSemanticsNode().boundsInRoot
                val status = compose.onNodeWithText(if (running)
                    "Library import: 250 processed. Total unknown" else "Offline. Check your connection.")
                    .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
                assertTrue("Status must reserve space below the screen", screen.bottom <= status.top)
                assertTrue("Header must remain inside the screen", back.fetchSemanticsNode().boundsInRoot.bottom <= screen.bottom)
                assertTrue("Focused last row must remain above status", last.fetchSemanticsNode().boundsInRoot.bottom <= screen.bottom)
            }
            compose.runOnIdle { online.value = true; state.value = null }
            last.assertIsFocused()
            assertEquals(fullHeight, compose.onNodeWithTag("settings-screen").fetchSemanticsNode().boundsInRoot.height, 1f)
            assertEquals(0, actions)
        } finally {
            shadowOf(mode).setCurrentModeType(originalMode)
        }
    }

    @Test fun unknownTotalShowsCountAndIndeterminateThenClearsBusy() {
        val state = mutableStateOf<LibraryState?>(LibraryState.Running(0))
        compose.setContent { AppTheme { BackgroundStatus(state.value, true) } }
        compose.onNodeWithText("Library import: 0 processed. Total unknown").assertExists()
        compose.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertExists()
        compose.runOnIdle { state.value = LibraryState.Running(250) }
        compose.onNodeWithText("Library import: 250 processed. Total unknown").assertExists()
        compose.runOnIdle { state.value = LibraryState.Failed(IllegalStateException("fixture")) }
        compose.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertDoesNotExist()
        compose.runOnIdle { state.value = null }
        compose.onNodeWithText("Library import", substring = true).assertDoesNotExist()
    }

    @Test fun offlineIsIdleAndReconnectClearsMessage() {
        val online = mutableStateOf(false)
        compose.setContent { AppTheme { BackgroundStatus(null, online.value) } }
        compose.onNodeWithText("Offline. Check your connection.").assertExists()
        compose.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertDoesNotExist()
        compose.runOnIdle { online.value = true }
        compose.onNodeWithText("Offline.", substring = true).assertDoesNotExist()
    }

    @Test fun deferredRefreshRunsOnceAndManualRefreshWhileOfflineSatisfiesSchedule() = runBlocking {
        withTimeout(5000) {
            val online = MutableStateFlow(false)
            var attempted = 0L
            var calls = 0
            suspend fun waitMs() = PlaylistRefresh.ON_START.waitMs(1, attempted, 100, 3)
            val schedule = launch(start = CoroutineStart.UNDISPATCHED) {
                runPlaylistSchedule(online, ::waitMs) { calls++; attempted = 100 }
            }
            assertEquals(0, calls)
            online.value = true
            schedule.join()
            assertEquals(1, calls)
            online.value = false
            attempted = 0
            val alreadySatisfied = launch(start = CoroutineStart.UNDISPATCHED) {
                runPlaylistSchedule(online, ::waitMs) { calls++; attempted = 100 }
            }
            attempted = 99 // manual refresh finishes before connectivity returns
            online.value = true
            alreadySatisfied.join()
            assertEquals(1, calls)
            online.value = false
            attempted = 0
            val cancelled = launch(start = CoroutineStart.UNDISPATCHED) {
                runPlaylistSchedule(online, ::waitMs) { calls++ }
            }
            cancelled.cancelAndJoin()
            online.value = true
            yield()
            assertEquals(1, calls)
        }
    }

    @Test fun failedImportPreservesCatalogAndPublishesTerminalFailure() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(compose.activity, AppDb::class.java).allowMainThreadQueries().build()
        val server = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
        val worker = Thread {
            server.accept().use { socket ->
                socket.soTimeout = 5000
                val input = socket.getInputStream().bufferedReader()
                while (!input.readLine().isNullOrEmpty()) { }
                socket.getOutputStream().write("HTTP/1.1 503 Unavailable\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
            }
        }
        worker.start()
        try {
            val repo = Repository(compose.activity, db)
            val source = Source.M3u("http://127.0.0.1:${server.localPort}/fixture.m3u")
            val store = PlaylistStore(db)
            store.import(source.cacheKey()) { it.channel(Channel("Saved", "http://fixture/saved", "Fixture")) }
            val saved = repo.savedAt(source)
            try { repo.load(source); fail("Expected HTTP failure") } catch (_: app.iptvplayer.core.net.HttpException) { }
            assertEquals(saved, repo.savedAt(source))
            assertEquals(1, repo.channelCount(ChannelFilter(source.cacheKey())))
            assertTrue(repo.libraryState.value is LibraryState.Failed)
        } finally {
            server.close()
            worker.join(5000)
            assertFalse(worker.isAlive)
            db.close()
        }
    }

    @Test fun realRefreshAfterReconnectShowsProgressAndReplacesPreservedCatalogOnce() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(compose.activity, AppDb::class.java).allowMainThreadQueries().build()
        val repo = Repository(compose.activity, db)
        val online = MutableStateFlow(false)
        val server = ServerSocket(0, 8, InetAddress.getLoopbackAddress())
        val active = AtomicReference<java.net.Socket?>()
        val failure = AtomicReference<Throwable?>()
        val requests = AtomicInteger()
        val release = CountDownLatch(1)
        val worker = Thread {
            try {
                while (!server.isClosed) server.accept().use { socket ->
                    active.set(socket)
                    socket.soTimeout = 5000
                    val input = socket.getInputStream().bufferedReader()
                    while (!input.readLine().isNullOrEmpty()) { }
                    if (requests.incrementAndGet() == 1) {
                        socket.getOutputStream().write("HTTP/1.1 503 Unavailable\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                    } else {
                        check(release.await(60, TimeUnit.SECONDS)) { "Refresh body was not released" }
                        val body = "#EXTM3U\n#EXTINF:-1,Updated\nhttp://fixture/updated\n".toByteArray()
                        socket.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray() + body)
                    }
                    active.set(null)
                }
            } catch (e: Throwable) {
                if (!server.isClosed) failure.set(e)
            }
        }
        val originalSource = repo.source
        val originalSettings = repo.settings
        worker.start()
        try {
            val source = Source.M3u("http://127.0.0.1:${server.localPort}/fixture.m3u")
            val filter = ChannelFilter(source.cacheKey())
            PlaylistStore(db).import(source.cacheKey()) {
                it.channel(Channel("Saved", "http://fixture/saved", "Fixture"))
                it.channel(Channel("Also saved", "http://fixture/other", "Fixture"))
            }
            val savedAt = repo.savedAt(source)
            try { repo.load(source); fail("Expected HTTP failure") }
            catch (_: app.iptvplayer.core.net.HttpException) { }
            assertTrue(repo.libraryState.value is LibraryState.Failed)
            assertEquals(savedAt, repo.savedAt(source))
            assertEquals(listOf("Saved", "Also saved"), repo.firstChannels(filter, 2).map { it.channel.name })

            repo.source = source
            repo.settings = originalSettings.copy(playlistRefresh = PlaylistRefresh.ON_START,
                autoLogos = false, preview = false, homeVisible = false, startScreen = StartScreen.LIVE)
            compose.setContent { AppTheme { App(repo, onLanguage = {}, connectivity = online) } }
            compose.onNodeWithText("Offline. Check your connection.").assertIsDisplayed()
            compose.waitUntil(5000) { compose.onAllNodesWithText("Saved").fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertDoesNotExist()
            assertEquals(1, requests.get()) // offline schedule has made no HTTP request
            online.value = true
            compose.waitUntil(5000) { requests.get() == 2 }
            compose.onNodeWithText("Library import: 0 processed. Total unknown").assertIsDisplayed()
            compose.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertIsDisplayed()
            release.countDown()
            compose.waitUntil(5000) {
                repo.libraryState.value is LibraryState.Done &&
                    compose.onAllNodesWithText("Playlist updated").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Playlist updated").assertIsDisplayed()
            compose.onNodeWithText("Updating the playlist").assertDoesNotExist()
            assertTrue(repo.libraryState.value is LibraryState.Done)
            assertEquals(listOf("Updated"), repo.firstChannels(filter, 2).map { it.channel.name })
            compose.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertDoesNotExist()
            compose.onNodeWithText("Library import", substring = true).assertDoesNotExist()
            online.value = false
            compose.onNodeWithText("Offline. Check your connection.").assertIsDisplayed()
            online.value = true
            compose.onNodeWithText("Offline.", substring = true).assertDoesNotExist()
            assertEquals(2, requests.get())
            assertNull(failure.get())
        } finally {
            release.countDown()
            server.close()
            active.get()?.close()
            compose.activityRule.scenario.close()
            worker.join(5000)
            assertFalse(worker.isAlive)
            repo.source = originalSource
            repo.settings = originalSettings
            db.close()
        }
    }

    @Test fun sourceChangeQueuesNewRefreshAndSkipsObsoleteRequests() = runBlocking {
        withTimeout(5000) {
            val queue = SourceRefreshQueue()
            val first = Source.M3u("http://fixture/first")
            val second = Source.M3u("http://fixture/second")
            var current = first
            val release = CompletableDeferred<Unit>()
            val calls = mutableListOf<Source>()
            val old = launch(start = CoroutineStart.UNDISPATCHED) {
                queue.run(first, { current }) { calls += first; release.await() }
            }
            current = second
            val obsolete = launch(start = CoroutineStart.UNDISPATCHED) {
                queue.run(first, { current }) { fail("Obsolete source refreshed") }
            }
            val next = launch(start = CoroutineStart.UNDISPATCHED) {
                queue.run(second, { current }) { calls += second }
            }
            assertEquals(listOf(first), calls)
            release.complete(Unit)
            joinAll(old, obsolete, next)
            assertEquals(listOf(first, second), calls)
        }
    }

    @Test fun switchingSourceDisconnectsStalledLibraryHeadersAndBody() = runBlocking {
        for (stallHeaders in listOf(true, false)) {
            val db = Room.inMemoryDatabaseBuilder(compose.activity, AppDb::class.java).allowMainThreadQueries().build()
            val repo = Repository(compose.activity, db)
            val server = ServerSocket(0, 8, InetAddress.getLoopbackAddress())
            val active = AtomicReference<java.net.Socket?>()
            val failure = AtomicReference<Throwable?>()
            val stalled = CountDownLatch(1)
            val disconnected = CountDownLatch(1)
            val worker = Thread {
                try {
                    while (!server.isClosed) server.accept().use { socket ->
                        active.set(socket)
                        socket.soTimeout = 5000
                        val reader = socket.getInputStream().bufferedReader()
                        val request = reader.readLine()
                        while (!reader.readLine().isNullOrEmpty()) { }
                        val target = if (stallHeaders) "get_vod_categories" else "get_vod_streams"
                        if (request.contains("action=$target")) {
                            if (!stallHeaders) {
                                socket.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 1000000\r\nConnection: close\r\n\r\n[".toByteArray())
                                socket.getOutputStream().flush()
                            }
                            stalled.countDown()
                            try {
                                assertEquals(-1, socket.getInputStream().read())
                            } catch (_: SocketException) { /* A reset also closes the cancelled request. */ }
                            disconnected.countDown()
                        } else {
                            val body = when {
                                request.contains("/new.m3u") -> "#EXTM3U\n#EXTINF:-1,New source\nhttp://fixture/new\n"
                                request.contains("action=get_live_streams") -> "[{\"stream_id\":1,\"name\":\"Live\"}]"
                                request.contains("action=") -> "[]"
                                else -> "{\"user_info\":{\"auth\":1}}"
                            }
                            val bytes = body.toByteArray()
                            socket.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray() + bytes)
                        }
                        active.set(null)
                    }
                } catch (e: Throwable) {
                    if (!server.isClosed) failure.set(e)
                }
            }
            worker.start()
            try {
                val base = "http://127.0.0.1:${server.localPort}"
                val old = Source.Xtream(base, "fixture", "fixture")
                withTimeout(5000) { repo.load(old) }
                assertTrue("Library request did not stall", stalled.await(5, TimeUnit.SECONDS))
                assertTrue(repo.libraryState.value is LibraryState.Running)
                val next = Source.M3u("$base/new.m3u")
                withTimeout(3000) { assertEquals(1, repo.load(next)) }
                assertTrue("Cancelled socket remained open", disconnected.await(1, TimeUnit.SECONDS))
                assertEquals(1, repo.channelCount(ChannelFilter(next.cacheKey())))
                assertTrue(repo.libraryState.value is LibraryState.Done)
                assertNull(failure.get())
            } finally {
                server.close()
                active.get()?.close()
                worker.join(5000)
                assertFalse(worker.isAlive)
                withTimeout(5000) { repo.libraryState.first { it !is LibraryState.Running } }
                db.close()
            }
        }
    }
}
