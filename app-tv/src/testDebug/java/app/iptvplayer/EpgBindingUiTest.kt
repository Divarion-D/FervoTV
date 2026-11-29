package app.iptvplayer

import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.room.Room
import app.iptvplayer.core.Repository
import app.iptvplayer.core.db.*
import app.iptvplayer.core.model.Channel
import app.iptvplayer.core.epg.EpgEntry
import app.iptvplayer.core.epg.Suggestion
import app.iptvplayer.ui.*
import app.iptvplayer.core.model.Source
import app.iptvplayer.core.source.cacheKey
import kotlinx.coroutines.*
import java.net.ServerSocket
import java.net.InetAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-land")
class EpgBindingUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private lateinit var db: AppDb
    private lateinit var repo: Repository
    private val channel = Channel("Alpha", "http://stream", "All")
    @Before fun setup() {
        db = Room.inMemoryDatabaseBuilder(compose.activity, AppDb::class.java).allowMainThreadQueries().build()
        repo = Repository(compose.activity, db)
        PlaylistStore(db).import("k", userKey = "u") { it.channel(channel) }
        val epg = EpgStore(db)
        epg.import(epg.addSource("http://fixture").id,
            """<tv><channel id="one"><display-name>Alpha One</display-name><icon src="http://logo"/></channel></tv>""".byteInputStream(), 1)
    }
    @After fun cleanup() {
        compose.runOnUiThread { compose.activity.finish() }
        db.close()
    }
    private fun click(id: Int) = compose.onNodeWithText(compose.activity.getString(id)).performClick()
    @Test fun manualLogoShiftAndReset() {
        var open by mutableStateOf(true)
        compose.setContent { AppTheme { if (open) EpgBindingDialog(repo, channel) { open = false } } }
        compose.waitUntil(5000) { compose.onAllNodesWithText("Alpha One · one").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Alpha One · one").performScrollTo().performClick()
        compose.onNode(isToggleable()).performScrollTo().performClick()
        compose.onNodeWithText("+15").performScrollTo().performClick()
        click(R.string.epg_binding_apply)
        compose.waitUntil(5000) { !open }
        val state = runBlocking { UserStore(db).channelState(channel.key) }!!
        assertEquals("one", state.epg)
        assertEquals("http://logo", state.logo)
        assertEquals(15, state.epgShift)
        compose.runOnIdle { open = true }
        compose.waitUntil(5000) { compose.onAllNodesWithText("Alpha One · one").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(compose.activity.getString(R.string.epg_binding_reset)).performScrollTo().performClick()
        compose.waitUntil(5000) { !open }
        assertNull(runBlocking { UserStore(db).channelState(channel.key) }?.epg)
    }
    @Test fun reviewRequiresExplicitChoiceAndCancelKeepsUnbound() {
        var pick by mutableStateOf(false)
        var open by mutableStateOf(true)
        val candidates = listOf(Suggestion(EpgEntry(1, "one", listOf("Alpha One"), null), 0.7))
        compose.setContent { AppTheme {
            if (open) {
                if (pick) EpgBindingDialog(repo, channel, candidates) { open = false }
                else EpgReviewDialog(listOf(channel to candidates), { _, _ -> pick = true }) { open = false }
            }
        } }
        compose.onNodeWithText("Alpha").performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.epg_binding_apply)).assertIsNotEnabled()
        click(R.string.epg_binding_close)
        assertTrue(db.user().epgBindings().isEmpty())
    }
    @Test fun cancelledShortEpgDoesNotWriteOrRequestAgain() {
        val server = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val requests = AtomicInteger()
        val worker = Thread {
            try {
                server.accept().use { socket ->
                    val reader = socket.getInputStream().bufferedReader()
                    val path = reader.readLine()
                    check(path.contains("action=get_short_epg") && path.contains("limit=10"))
                    while (!reader.readLine().isNullOrEmpty()) { }
                    requests.incrementAndGet()
                    started.countDown()
                    check(release.await(5, TimeUnit.SECONDS))
                    val body = """{"epg_listings":[{"title":"U2hvcnQ=","start_timestamp":"1800000000","stop_timestamp":"1800003600"}]}"""
                    socket.getOutputStream().write(("HTTP/1.1 200 OK\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n" + body).toByteArray())
                }
            } catch (_: java.io.IOException) { }
        }
        val source = Source.Xtream("http://127.0.0.1:${server.localPort}", "synthetic", "synthetic")
        val ch = Channel("Unmatched", "http://unused", "All", key = "synthetic|42")
        PlaylistStore(db).import(source.cacheKey(), userKey = "synthetic") { it.channel(ch) }
        worker.start()
        try {
            runBlocking {
                val job = launch(Dispatchers.IO) { repo.loadShortEpg(source, ch) }
                try {
                    assertTrue(started.await(5, TimeUnit.SECONDS))
                    job.cancel()
                } finally { release.countDown(); job.cancelAndJoin() }
                repo.loadShortEpg(source, ch)
            }
            assertEquals(1, requests.get())
            assertNull(EpgStore(db).binding(source.cacheKey(), ch.key)?.epgId)
        } finally {
            release.countDown()
            server.close()
            worker.join(5000)
            assertFalse(worker.isAlive)
        }
    }

}
