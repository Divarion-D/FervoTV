package app.iptvplayer

import android.view.KeyEvent
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.iptvplayer.core.Repository
import app.iptvplayer.core.model.Source
import app.iptvplayer.core.db.ChannelFilter
import app.iptvplayer.core.source.cacheKey
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalTestApi::class)
class LiveRefreshUiTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var server: ServerSocket
    private lateinit var worker: Thread
    private lateinit var repo: Repository
    private lateinit var source: Source.M3u
    private val body = AtomicReference<String>()
    private val requests = AtomicInteger()
    private val serverFailure = AtomicReference<Throwable>()

    @get:Rule(order = 0)
    val fixture = BoundedDeviceRule()

    @get:Rule(order = 1)
    val playlist = object : ExternalResource() {
        override fun before() {
            server = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
            source = Source.M3u("http://127.0.0.1:${server.localPort}/playlist.m3u")
            body.set(catalog())
            worker = thread(name = "live-refresh-fixture") {
                try {
                    while (!server.isClosed) server.accept().use { socket ->
                        socket.soTimeout = 2_000
                        val reader = socket.getInputStream().bufferedReader()
                        var line = reader.readLine()
                        while (!line.isNullOrEmpty()) line = reader.readLine()
                        val value = body.get()
                        requests.incrementAndGet()
                        val bytes = value.orEmpty().toByteArray(Charsets.UTF_8)
                        socket.getOutputStream().apply {
                            write(("HTTP/1.1 ${if (value == null) "503 Unavailable" else "200 OK"}\r\n" +
                                "Content-Type: application/vnd.apple.mpegurl\r\n" +
                                "Content-Length: ${bytes.size}\r\nConnection: close\r\n\r\n").toByteArray())
                            write(bytes)
                            flush()
                        }
                    }
                } catch (error: Throwable) {
                    if (!server.isClosed) serverFailure.set(error)
                }
            }
            try {
                repo = Repository(context)
                runBlocking { repo.load(source) }
                repo.source = source
            } catch (error: Throwable) {
                after()
                throw error
            }
        }

        override fun after() {
            server.close()
            worker.join(3_000)
            check(!worker.isAlive) { "Synthetic playlist server did not stop" }
            serverFailure.get()?.let { throw AssertionError("Synthetic server failed", it) }
        }
    }

    @get:Rule(order = 2)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun catalog(updated: Boolean = false) = buildString {
        append("#EXTM3U\n")
        if (updated) append("#EXTINF:-1 group-title=\"Synthetic\",Inserted\nhttp://127.0.0.1/inserted\n")
        for (number in 1..80) {
            val title = if (updated && number == 40) "Updated 40" else "Channel $number"
            append("#EXTINF:-1 group-title=\"Synthetic\" tvg-chno=\"$number\",$title\n")
            append("http://127.0.0.1/channel/$number\n")
        }
    }

    private fun row(title: String) = hasText(title) and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)

    private fun key(code: Int) {
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(code)
        compose.waitForIdle()
    }

    private fun focusWithKeys(target: SemanticsMatcher, direction: Int) {
        repeat(24) {
            if (compose.onAllNodes(target and isFocused()).fetchSemanticsNodes().isNotEmpty()) return
            key(direction)
        }
        compose.onNode(target).assertIsFocused()
    }

    private fun activateSetting(id: Int) {
        val target = hasText(context.getString(id)) and hasClickAction()
        if (fixture.tv) {
            focusWithKeys(target, KeyEvent.KEYCODE_DPAD_DOWN)
            key(KeyEvent.KEYCODE_DPAD_CENTER)
        } else {
            compose.waitUntil(5_000) { compose.onAllNodes(target).fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(target).performTouchInput { click() }
        }
    }

    private fun phoneTab(id: Int) = hasText(context.getString(id)) and
        SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)

    private fun refreshFromSettings(success: Boolean) {
        if (fixture.tv) {
            key(KeyEvent.KEYCODE_BACK) // list → categories
            key(KeyEvent.KEYCODE_BACK) // categories → rail
            focusWithKeys(hasContentDescription(context.getString(R.string.section_more)), KeyEvent.KEYCODE_DPAD_DOWN)
            key(KeyEvent.KEYCODE_DPAD_CENTER)
        } else compose.onNode(phoneTab(R.string.section_more)).performTouchInput { click() }
        activateSetting(R.string.section_settings)
        activateSetting(R.string.settings_playlist)
        val before = requests.get()
        activateSetting(R.string.settings_refresh_now)
        compose.waitUntil(10_000) { requests.get() > before }
        val status = context.getString(
            if (success) R.string.playlist_updated_at else R.string.playlist_update_failed, "",
        ).trim()
        val result = hasText(context.getString(R.string.settings_refresh_now)) and
            hasClickAction() and hasText(status, substring = true)
        compose.waitUntil(10_000) { compose.onAllNodes(result).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(result).assertIsDisplayed()
        key(KeyEvent.KEYCODE_BACK) // playlist settings → groups
        key(KeyEvent.KEYCODE_BACK) // settings → More
        if (fixture.tv) {
            key(KeyEvent.KEYCODE_DPAD_LEFT) // More list → rail
            focusWithKeys(hasContentDescription(context.getString(R.string.section_live)), KeyEvent.KEYCODE_DPAD_UP)
            key(KeyEvent.KEYCODE_DPAD_CENTER)
        } else compose.onNode(phoneTab(R.string.section_live)).performTouchInput { click() }
    }

    @Test
    fun screenRefreshKeepsScrollFocusAndCachedListOnFailure() {
        compose.waitUntil(10_000) { compose.onAllNodes(row("Channel 1")).fetchSemanticsNodes().isNotEmpty() }
        if (fixture.tv) {
            compose.waitUntil(5_000) { compose.onAllNodes(row("Channel 1") and isFocused()).fetchSemanticsNodes().isNotEmpty() }
            repeat(39) {
                InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
                compose.waitForIdle()
            }
            compose.onNode(row("Channel 40")).assertIsFocused()
        } else {
            // Use actual swipes: semantic scroll-to would bypass the phone input path.
            repeat(40) {
                if (runCatching { compose.onNode(row("Channel 40")).assertIsDisplayed() }.isFailure) {
                    compose.onRoot().performTouchInput { swipeUp(startY = height * .75f, endY = height * .5f) }
                }
            }
        }
        val before = compose.onNode(row("Channel 40")).assertIsDisplayed().getUnclippedBoundsInRoot()
        val rowStep = (35..39).mapNotNull { n ->
            runCatching { abs((before.top - compose.onNode(row("Channel $n")).getUnclippedBoundsInRoot().top).value) }
                .getOrNull()?.takeIf { it > 0.5f }
        }.minOrNull() ?: error("No adjacent row to measure the viewport tolerance")
        body.set(catalog(updated = true))
        refreshFromSettings(success = true)
        assertEquals(81, runBlocking { repo.channelCount(ChannelFilter(source.cacheKey())) })
        compose.waitUntil(10_000) { runCatching { compose.onNode(row("Updated 40")).assertIsDisplayed() }.isSuccess }
        val after = compose.onNode(row("Updated 40")).getUnclippedBoundsInRoot()
        assertTrue("Refresh lost the viewport anchor: before=$before after=$after", abs((after.top - before.top).value) <= rowStep + 0.5f)
        if (fixture.tv) compose.onNode(row("Updated 40")).assertIsFocused()

        // Fail only this loopback origin; the phone's Wi-Fi and other apps stay untouched.
        body.set(null)
        refreshFromSettings(success = false)
        compose.waitUntil(10_000) { runCatching { compose.onNode(row("Updated 40")).assertIsDisplayed() }.isSuccess }
        val afterFailure = compose.onNode(row("Updated 40")).getUnclippedBoundsInRoot()
        assertTrue("Failed refresh lost the viewport anchor: before=$after after=$afterFailure", abs((afterFailure.top - after.top).value) <= rowStep + 0.5f)
        assertEquals(81, runBlocking { repo.channelCount(ChannelFilter(source.cacheKey())) })
        if (fixture.tv) compose.onNode(row("Updated 40")).assertIsFocused()
    }
}
