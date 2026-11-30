package app.iptvplayer

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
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
import app.iptvplayer.core.source.cacheKey
import app.iptvplayer.ui.AppTheme
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetAddress
import java.net.ServerSocket

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w400dp-h900dp-port")
class BackgroundStatusUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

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
        compose.onNodeWithText("Offline. Scheduled updates wait for connection.").assertExists()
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
}
