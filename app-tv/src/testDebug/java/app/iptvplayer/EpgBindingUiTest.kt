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
import kotlinx.coroutines.flow.first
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

@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-land")
class EpgBindingUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private lateinit var db: AppDb
    private lateinit var repo: Repository
    private var guideServer: ServerSocket? = null
    private var guideWorker: Thread? = null
    private val guideStarted = CountDownLatch(1)
    private val releaseGuide = CountDownLatch(1)
    private var guideResponse = "HTTP/1.1 503 Unavailable\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
    private val channel = Channel("Alpha", "http://stream", "All")
    @Before fun setup() {
        db = Room.inMemoryDatabaseBuilder(compose.activity, AppDb::class.java).allowMainThreadQueries().build()
        repo = Repository(compose.activity, db)
        PlaylistStore(db).import("k", userKey = "u") { it.channel(channel) }
        val epg = EpgStore(db)
        val server = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        guideServer = server
        guideWorker = Thread {
            try {
                server.accept().use { socket ->
                    socket.soTimeout = 5000
                    val reader = socket.getInputStream().bufferedReader()
                    while (!reader.readLine().isNullOrEmpty()) { }
                    guideStarted.countDown()
                    check(releaseGuide.await(10, TimeUnit.SECONDS))
                    socket.getOutputStream().write(guideResponse.toByteArray())
                }
            } catch (_: java.io.IOException) { }
        }.also { it.start() }
        epg.import(epg.addSource("http://127.0.0.1:${server.localPort}/guide.xml").id,
            """<tv><channel id="one"><display-name>Alpha One</display-name><icon src="http://logo"/></channel></tv>""".byteInputStream(), 1)
    }
    @After fun cleanup() {
        releaseGuide.countDown()
        guideServer?.close()
        guideWorker?.join(5000)
        assertFalse(guideWorker?.isAlive == true)
        runBlocking { withTimeout(5000) { repo.epgMatchReviews.first { states -> states.values.none { it.running } } } }
        compose.runOnUiThread { compose.activity.finish() }
        db.close()
    }
    private fun click(id: Int) = compose.onNodeWithText(compose.activity.getString(id)).performClick()
    private fun revealCandidate() {
        compose.waitUntil(5000) {
            runCatching { compose.onNodeWithText(compose.activity.getString(R.string.epg_binding_save_shift)).assertIsEnabled() }.isSuccess
        }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Alpha One · one"))
    }
    @Test fun manualLogoShiftAndReset() {
        var open by mutableStateOf(true)
        compose.setContent { AppTheme { if (open) EpgBindingDialog(repo, channel) { open = false } } }
        revealCandidate()
        compose.onNodeWithText("Alpha One · one").performScrollTo().performClick()
        compose.onNode(isToggleable()).performScrollTo().performClick()
        compose.onNodeWithText("+15").performScrollTo().performClick()
        click(R.string.epg_binding_apply)
        compose.waitUntil(5000) { guideStarted.count == 0L }
        // The edit is complete before the response (and its failure) arrives.
        val state = runBlocking { UserStore(db).channelState(channel.key) }!!
        assertEquals("one", state.epg)
        assertEquals("http://logo", state.logo)
        assertEquals(15, state.epgShift)
        releaseGuide.countDown()
        compose.waitUntil(5000) { compose.onAllNodesWithText("Binding and shift saved. Guide refresh failed:", substring = true).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(open)
        click(R.string.epg_binding_close)
        compose.waitUntil(5000) { !open }
        compose.runOnIdle { open = true }
        revealCandidate()
        compose.onNodeWithText(compose.activity.getString(R.string.epg_binding_reset)).performScrollTo().performClick()
        compose.waitUntil(5000) { !open }
        assertNull(runBlocking { UserStore(db).channelState(channel.key) }?.epg)
    }
    @Test fun channelShiftLowerBoundaryAndInheritance() = channelShiftBoundary(-840)
    @Test fun channelShiftUpperBoundaryAndInheritance() = channelShiftBoundary(840)

    private fun channelShiftBoundary(boundary: Int) {
        UserStore(db).setEpgShift(channel.key, boundary)
        var open by mutableStateOf(true)
        compose.setContent { AppTheme { if (open) EpgBindingDialog(repo, channel) { open = false } } }
        revealCandidate()
        val blocked = if (boundary < 0) "−15" else "+15"
        val allowed = if (boundary < 0) "+15" else "−15"
        compose.onNodeWithText(blocked).performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText(allowed).performScrollTo().performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.epg_binding_save_shift)).performScrollTo().performClick()
        compose.waitUntil(5000) { !open }
        assertEquals(boundary + if (boundary < 0) 15 else -15, runBlocking { repo.channelEpgShift(channel.key) })
        compose.runOnIdle { open = true }
        revealCandidate()
        compose.onNodeWithText(compose.activity.getString(R.string.epg_binding_inherit)).performScrollTo().performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.epg_binding_save_shift)).performScrollTo().performClick()
        compose.waitUntil(5000) { !open }
        assertNull(runBlocking { repo.channelEpgShift(channel.key) })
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
    @Test fun successfulXmltvReplacementInvalidatesReviewCandidates() {
        val source = Source.M3u("http://synthetic.invalid/list")
        PlaylistStore(db).import(source.cacheKey(), userKey = "synthetic") { it.channel(channel) }
        val epg = EpgStore(db)
        val id = runBlocking { epg.sourceList() }.single().id
        epg.import(id, """<tv>
            <channel id="one"><display-name>Alpha One</display-name></channel>
            <channel id="two"><display-name>Alpha Two</display-name></channel>
            </tv>""".byteInputStream(), 1)
        val previous = runBlocking { repo.autoMatchEpg(source) }
        assertEquals(setOf("one", "two"), previous.unsure.single().second.map { it.entry.xmltvId }.toSet())
        repo.dismissEpgReview(source)
        compose.setContent { AppTheme { EpgPendingReview(repo, source) { _, _ -> } } }

        val replacement = """<tv>
            <channel id="three"><display-name>Alpha Three</display-name></channel>
            <channel id="four"><display-name>Alpha Four</display-name></channel>
            </tv>"""
        val server = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val worker = Thread {
            try {
                server.accept().use { socket ->
                    socket.soTimeout = 5000
                    val reader = socket.getInputStream().bufferedReader()
                    while (!reader.readLine().isNullOrEmpty()) { }
                    socket.getOutputStream().write(("HTTP/1.1 200 OK\r\nContent-Length: ${replacement.toByteArray().size}\r\nConnection: close\r\n\r\n" + replacement).toByteArray())
                }
            } catch (_: java.io.IOException) { }
        }
        worker.start()
        try {
            runBlocking {
                repo.updateEpgSource(epg.source(id)!!.copy(url = "http://127.0.0.1:${server.localPort}/replacement.xml"))
                repo.refreshEpg(id)
            }
            val invalidated = repo.epgMatchReviews.value[source.cacheKey()]!!
            assertNull(invalidated.result)
            assertFalse(invalidated.running)
            repo.dismissEpgReview(source, dismissed = false)
            compose.onNodeWithText(compose.activity.getString(R.string.epg_binding_review)).assertDoesNotExist()

            repo.startEpgMatch(source)
            compose.waitUntil(5000) { repo.epgMatchReviews.value[source.cacheKey()]?.let { !it.running && it.result != null } == true }
            val current = repo.epgMatchReviews.value[source.cacheKey()]!!.result!!
            assertEquals(setOf("three", "four"), current.unsure.single().second.map { it.entry.xmltvId }.toSet())
            compose.onNodeWithText("Alpha").assertExists()
        } finally {
            server.close()
            worker.join(5000)
            assertFalse(worker.isAlive)
        }
    }

    @Test fun autoMatchKeepsFreshReviewAfterSuccessfulRefetch() = successfulRefetch(resetDuringRefetch = false)

    @Test fun resetDuringRefetchDoesNotRestoreHandledChannel() = successfulRefetch(resetDuringRefetch = true)

    private fun successfulRefetch(resetDuringRefetch: Boolean) {
        val source = Source.M3u("http://synthetic.invalid/list")
        val sure = Channel("International News Networ", "http://sure", "All")
        PlaylistStore(db).import(source.cacheKey(), userKey = "synthetic") { it.channel(channel); it.channel(sure) }
        val epg = EpgStore(db)
        val id = runBlocking { epg.sourceList() }.single().id
        epg.import(id, """<tv>
            <channel id="one"><display-name>Alpha One</display-name></channel>
            <channel id="two"><display-name>Alpha Two</display-name></channel>
            <channel id="sure"><display-name>International News Network</display-name></channel>
            </tv>""".byteInputStream(), 1)
        val replacement = """<tv>
            <channel id="three"><display-name>Alpha Three</display-name></channel>
            <channel id="four"><display-name>Alpha Four</display-name></channel>
            <channel id="sure"><display-name>International News Network</display-name></channel>
            </tv>"""
        guideResponse = "HTTP/1.1 200 OK\r\nContent-Length: ${replacement.toByteArray().size}\r\nConnection: close\r\n\r\n$replacement"
        compose.setContent { AppTheme { EpgPendingReview(repo, source) { _, _ -> } } }
        repo.startEpgMatch(source)
        compose.waitUntil(5000) { guideStarted.count == 0L }
        val published = repo.epgMatchReviews.value[source.cacheKey()]!!
        assertTrue(published.running)
        val initial = requireNotNull(published.result)
        assertEquals(1, initial.sure.size)
        assertEquals(setOf("one", "two"), initial.unsure.single().second.map { it.entry.xmltvId }.toSet())
        compose.onNodeWithText("Alpha").assertExists()
        val reset = if (resetDuringRefetch) CoroutineScope(Dispatchers.Unconfined).launch(start = CoroutineStart.UNDISPATCHED) {
            repo.epgMatchReviews.first { it[source.cacheKey()]?.let { review -> review.running && review.result == null } == true }
            // Reset leaves the channel unbound; its onBound callback can arrive after invalidation.
            assertNull(epg.binding(source.cacheKey(), channel.key)?.epgId)
            repo.acceptEpgReview(source, channel.key)
        } else null
        try {
            releaseGuide.countDown()
            compose.waitUntil(5000) { repo.epgMatchReviews.value[source.cacheKey()]?.running == false }
            val refreshed = repo.epgMatchReviews.value[source.cacheKey()]!!
            assertNull(refreshed.error)
            val current = requireNotNull(refreshed.result)
            assertEquals(1, current.sure.size)
            if (resetDuringRefetch) {
                assertTrue(reset!!.isCompleted)
                assertFalse(reset.isCancelled)
                assertEquals(setOf(channel.key), refreshed.handled)
                assertTrue(current.unsure.isEmpty())
                compose.onNodeWithText("Alpha").assertDoesNotExist()
                repo.startEpgMatch(source)
                compose.waitUntil(5000) { repo.epgMatchReviews.value[source.cacheKey()]?.let { !it.running && it.result != null } == true }
                assertTrue(repo.epgMatchReviews.value[source.cacheKey()]!!.handled.isEmpty())
            } else {
                assertEquals(setOf("three", "four"), current.unsure.single().second.map { it.entry.xmltvId }.toSet())
                compose.onNodeWithText("Alpha").assertExists()
            }
        } finally { runBlocking { reset?.cancelAndJoin() } }
    }

    @Test fun autoMatchKeepsReviewAfterRefreshFailureAndRemount() {
        val source = Source.M3u("http://synthetic.invalid/list")
        val sure = Channel("International News Networ", "http://sure", "All")
        PlaylistStore(db).import(source.cacheKey(), userKey = "synthetic") { it.channel(channel); it.channel(sure) }
        val epg = EpgStore(db)
        val id = runBlocking { epg.sourceList() }.single().id
        epg.import(id, """<tv>
            <channel id="one"><display-name>Alpha One</display-name></channel>
            <channel id="two"><display-name>Alpha Two</display-name></channel>
            <channel id="sure"><display-name>International News Network</display-name></channel>
            </tv>""".byteInputStream(), 1)
        var visible by mutableStateOf(true)
        compose.setContent { AppTheme { if (visible) EpgPendingReview(repo, source) { _, _ -> } } }
        repo.startEpgMatch(source)
        compose.waitUntil(5000) { guideStarted.count == 0L }
        val beforeFailure = repo.epgMatchReviews.value[source.cacheKey()]!!
        assertTrue(beforeFailure.running)
        val result = requireNotNull(beforeFailure.result)
        assertEquals(1, result.sure.size)
        assertEquals(channel.key, result.unsure.single().first.key)
        compose.onNodeWithText("Alpha").assertExists()
        click(R.string.epg_binding_close)
        assertTrue(repo.epgMatchReviews.value[source.cacheKey()]!!.dismissed)
        releaseGuide.countDown()
        compose.waitUntil(5000) { repo.epgMatchReviews.value[source.cacheKey()]?.running == false }
        val failed = repo.epgMatchReviews.value[source.cacheKey()]!!
        assertNotNull(failed.error)
        assertEquals(result, failed.result)
        assertEquals(channel.key, failed.result!!.unsure.single().first.key)
        assertTrue(failed.dismissed)
        compose.runOnIdle { visible = false }
        compose.waitForIdle()
        compose.runOnIdle { visible = true }
        compose.onNodeWithText(compose.activity.getString(R.string.epg_binding_review)).assertDoesNotExist()
        compose.runOnIdle { repo.dismissEpgReview(source, dismissed = false) }
        compose.onNodeWithText("Alpha").assertExists()
    }

    @Test fun nonemptyShortEpgIsDecodedStoredAndThrottled() = shortEpgResponse(200, true)
    @Test fun emptyShortEpgIsThrottled() = shortEpgResponse(200, false)
    @Test fun failedShortEpgIsThrottled() = shortEpgResponse(503, false)

    private fun shortEpgResponse(status: Int, nonempty: Boolean) {
        val server = ServerSocket(0, 2, InetAddress.getByName("127.0.0.1"))
        val requests = java.util.concurrent.CopyOnWriteArrayList<String>()
        val now = System.currentTimeMillis() / 1000
        val body = if (nonempty) """{"epg_listings":[{"title":"U2hvcnQ=","description":"RGV0YWlscw==","start_timestamp":"${now - 60}","stop_timestamp":"${now + 3600}"}]}"""
            else """{"epg_listings":[]}"""
        val worker = Thread {
            try {
                while (!server.isClosed) server.accept().use { socket ->
                    socket.soTimeout = 5000
                    val reader = socket.getInputStream().bufferedReader()
                    requests += reader.readLine()
                    while (!reader.readLine().isNullOrEmpty()) { }
                    socket.getOutputStream().write(("HTTP/1.1 $status Fixture\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n" + body).toByteArray())
                }
            } catch (_: java.io.IOException) { }
        }
        val source = Source.Xtream("http://127.0.0.1:${server.localPort}", "synthetic", "synthetic")
        val ch = Channel("Unmatched", "http://unused", "All", key = "synthetic|42")
        PlaylistStore(db).import(source.cacheKey(), userKey = "synthetic") { it.channel(ch) }
        worker.start()
        try {
            runBlocking {
                val error = runCatching { repo.loadShortEpg(source, ch) }.exceptionOrNull()
                if (status == 200) assertNull(error)
                else assertTrue(error is app.iptvplayer.core.net.HttpException)
                repeat(3) { repo.loadShortEpg(source, ch) }
                val programmes = repo.schedule(source, ch.key, (now - 60) * 1000, (now + 3600) * 1000)
                if (nonempty) {
                    assertEquals("Short", programmes.single().title)
                    assertEquals("Details", programmes.single().description)
                    assertEquals((now - 60) * 1000, programmes.single().start)
                } else {
                    assertTrue(programmes.isEmpty())
                    assertNull(EpgStore(db).binding(source.cacheKey(), ch.key)?.epgId)
                }
            }
            assertEquals(1, requests.size)
            assertTrue(requests.single().contains("action=get_short_epg&stream_id=42&limit=10"))
        } finally {
            server.close()
            worker.join(5000)
            assertFalse(worker.isAlive)
        }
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
