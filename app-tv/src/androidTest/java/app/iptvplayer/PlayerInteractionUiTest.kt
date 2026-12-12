package app.iptvplayer

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.pm.PackageManager
import android.os.Build
import android.view.SurfaceView
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.viewinterop.AndroidView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.core.app.ActivityScenario
import app.iptvplayer.core.model.Channel
import app.iptvplayer.core.model.Programme
import app.iptvplayer.core.model.Source
import app.iptvplayer.core.player.*
import app.iptvplayer.ui.AppTheme
import app.iptvplayer.ui.PlaybackOverlay
import app.iptvplayer.ui.PlayerTools
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.runner.RunWith
import java.net.ServerSocket
import java.net.SocketTimeoutException
import java.util.concurrent.atomic.AtomicInteger

/** Shared device harness: production engine and controls, isolated fixture data only. */
@OptIn(ExperimentalTestApi::class)
abstract class PlayerDeviceScenario {
    @get:Rule(order = 0) val fixture = BoundedDeviceRule()
    @get:Rule(order = 1) val compose = createAndroidComposeRule<ComponentActivity>()
    protected lateinit var player: PlayerSession
    protected lateinit var engine: ExoEngine
    protected lateinit var subtitles: View
    protected val root = "http://127.0.0.1:8765"
    protected var surfaceHidden by mutableStateOf(false)
    protected var pipLayout by mutableStateOf(false)

    @Before fun createPlayer() {
        compose.runOnUiThread {
            compose.activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            player = PlayerSession {
                ExoEngine(compose.activity, PlaybackConfig(preferSoftwareAudio = true)).also { engine = it }
            }
            subtitles = player.createSubtitleView(compose.activity)!!
        }
        compose.setContent {
            AppTheme {
                Box(Modifier.fillMaxSize()) {
                    if (!surfaceHidden) {
                        AndroidView(factory = { SurfaceView(it).also(player::setVideoView) },
                            modifier = Modifier.fillMaxSize(), onRelease = player::releaseVideoView)
                        AndroidView(factory = { subtitles.also(player::setSubtitleView) }, modifier = Modifier.fillMaxSize(),
                            onRelease = player::releaseSubtitleView)
                        PlayerTools(player)
                    }
                    PlaybackOverlay(player, sourceHidden = surfaceHidden, pictureInPicture = pipLayout)
                }
            }
        }
        evidence("device API=${Build.VERSION.SDK_INT} model=${Build.MODEL} forcedTv=${fixture.tv}")
    }

    @After fun releasePlayer() {
        if (::player.isInitialized) compose.runOnUiThread { player.release() }
    }

    protected fun evidence(message: String) = android.util.Log.i("F29", message)

    protected fun await(timeout: Long = 20_000, predicate: () -> Boolean) {
        compose.waitUntil(timeout) {
            var result = false
            compose.runOnUiThread { result = predicate() }
            result
        }
    }

    protected fun open(path: String, live: Boolean = false) {
        compose.runOnUiThread { player.open(PlayItem("$root$path", live = live, title = "F29 synthetic")) }
        advancing()
    }

    protected fun advancing() {
        await { !player.state.value.buffering && !player.state.value.paused && player.state.value.error == null && player.position > 0 }
        var before = 0L
        compose.runOnUiThread { before = player.position }
        await(5_000) { player.position > before + 200 && player.state.value.error == null }
        compose.runOnUiThread { evidence("${player.current?.url?.substringAfterLast('/')} position=${player.position} duration=${player.duration} state=${player.state.value}") }
    }

    protected fun activate(matcher: SemanticsMatcher) {
        val node = compose.onAllNodes(matcher and hasClickAction()).onFirst()
        if (fixture.tv) {
            node.performSemanticsAction(SemanticsActions.RequestFocus)
            node.assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
        } else node.performTouchInput { click() }
    }

    protected fun control(id: Int) = activate(hasContentDescription(compose.activity.getString(id)))
}

@RunWith(AndroidJUnit4::class)
class PlayerInteractionUiTest : PlayerDeviceScenario() {
    @Test fun systemPipReturnsToSameActivityAndPlayingSession() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        assumeTrue("BLOCKED: OS PiP requires API26+ and advertised support", Build.VERSION.SDK_INT >= 26 &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE))
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            lateinit var activity: MainActivity
            scenario.onActivity { activity = it }
            val field = MainActivity::class.java.getDeclaredField("currentPlayer").apply { isAccessible = true }
            await { field.get(activity) != null }
            lateinit var actual: PlayerSession
            compose.runOnUiThread {
                actual = field.get(activity) as PlayerSession
                actual.open(PlayItem("$root/multi.mp4", live = false, title = "F29 OS PiP"))
            }
            await { actual.position > 0 && !actual.state.value.buffering && !actual.state.value.paused }
            var before = 0L
            compose.runOnUiThread { before = actual.position }
            assertTrue(instrumentation.uiAutomation.performGlobalAction(
                android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME))
            await(10_000) { activity.isInPictureInPictureMode }
            await(5_000) { actual.position > before + 300 && !actual.state.value.paused && actual.state.value.error == null }
            compose.runOnUiThread {
                assertSame(actual, field.get(activity))
                before = actual.position
                evidence("OS PiP entered position=$before paused=${actual.state.value.paused}")
            }
            val automation = instrumentation.uiAutomation
            val service = automation.serviceInfo
            val previousFlags = service.flags
            try {
                service.flags = previousFlags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
                automation.serviceInfo = service
                val expand = AccessibilityNodeInfo.AccessibilityAction.ACTION_EXPAND
                var pipControl: AccessibilityNodeInfo? = null
                compose.waitUntil(5_000) {
                    pipControl = automation.windows.firstOrNull { it.isInPictureInPictureMode }?.root
                    pipControl?.actionList?.contains(expand) == true
                }
                assertTrue("Android did not expand the PiP window", pipControl!!.performAction(expand.id))
            } finally {
                service.flags = previousFlags
                automation.serviceInfo = service
            }
            try {
                await(10_000) { !activity.isInPictureInPictureMode && activity.lifecycle.currentState.isAtLeast(
                    androidx.lifecycle.Lifecycle.State.RESUMED) }
            } catch (failure: ComposeTimeoutException) {
                compose.runOnUiThread {
                    evidence("OS PiP return: inPip=${activity.isInPictureInPictureMode} " +
                        "lifecycle=${activity.lifecycle.currentState} focused=${activity.hasWindowFocus()} " +
                        "sameSession=${actual === field.get(activity)} position=${actual.position}")
                }
                throw failure
            }
            scenario.onActivity { assertSame(activity, it) }
            await(5_000) { actual.position > before + 200 && !actual.state.value.paused && actual.state.value.error == null }
            compose.runOnUiThread {
                assertSame(actual, field.get(activity))
                assertEquals("$root/multi.mp4", actual.current!!.url)
                evidence("OS PiP returned to same Activity/session position=${actual.position}")
                actual.close()
            }
        }
    }

    @Test fun formatsAdvanceWithRealEngine() {
        // Existing short fixtures only; this matrix makes no HDMI/HDR or acoustic claim.
        for (path in listOf("/static/test.mp4", "/static/test-avc.ts", "/static/hls/live.m3u8",
            "/static/test-dts.mkv", "/static/dash/stream.mpd", "/static/test-extensionless")) {
            open(path)
            compose.runOnUiThread {
                assertTrue("No selected audio for $path", player.state.value.audioTracks.any { it.selected })
                assertTrue("No video dimensions for $path", player.state.value.height > 0)
                player.close()
            }
        }
    }

    @Test fun headersAreRequiredAndSourceAndStreamHeadersReachEndpoint() {
        val path = "$root/static/test-headers.mp4"
        compose.runOnUiThread { player.open(PlayItem(path, live = false)) }
        await { player.state.value.error != null }
        compose.runOnUiThread { evidence("headers rejected: ${player.state.value.error}") }
        val source = Source.M3u("$root/playlist-http.m3u", userAgent = "FervoTV-Media-Test", referer = "https://media-test.invalid/")
        val stream = Channel("Headers", path, "Synthetic", userAgent = "FervoTV-Media-Test", referer = "https://media-test.invalid/").playItem(live = false)
        for (headers in listOf(source.playbackHeaders(), stream.headers)) {
            compose.runOnUiThread {
                player.close()
                player.open(PlayItem(path, live = false, headers = headers))
            }
            advancing()
        }
    }

    @Test fun controlsTracksAndSoftwareTogglePreservePausedState() {
        open("/multi.mp4")
        await { player.state.value.audioTracks.size >= 2 && player.state.value.subtitleTracks.isNotEmpty() }
        control(R.string.player_pause)
        await { player.state.value.paused }
        control(R.string.seek_forward)
        await { player.position >= 9_000 }
        compose.runOnUiThread {
            player.selectAudioTrack(1)
            player.selectSubtitleTrack(0)
            player.setSpeed(1.25f)
            player.setAudioOffset(100)
        }
        await { player.state.value.audioTracks[1].selected && player.state.value.subtitleTracks[0].selected }
        for (software in listOf(false, true)) {
            var before = 0L
            var item: PlayItem? = null
            compose.runOnUiThread {
                before = player.position
                item = player.current
                player.reconfigure { ExoEngine(compose.activity, PlaybackConfig(preferSoftwareAudio = software)) }
            }
            await { !player.state.value.buffering && player.state.value.audioTracks.size >= 2 }
            compose.runOnUiThread {
                assertEquals(item!!.key, player.current!!.key)
                assertEquals(before, player.position)
                assertTrue(player.state.value.paused)
                assertEquals(1.25f, player.state.value.speed)
                assertEquals(100L, player.state.value.audioOffsetMs)
                evidence("software=$software position=${player.position} paused=${player.state.value.paused}")
            }
        }
        control(R.string.player_play)
        advancing()
    }

    @Test fun reconnectRecoversBeforeDeadlineAndStopsAfterDeadline() {
        val requests = AtomicInteger()
        val server = ServerSocket(0).apply { soTimeout = 200 }
        val recover = java.util.concurrent.atomic.AtomicBoolean(false)
        val worker = Thread {
            while (!server.isClosed) {
                try {
                    server.accept().use { socket ->
                        socket.soTimeout = 1_000
                        val reader = socket.getInputStream().bufferedReader()
                        while (!reader.readLine().isNullOrEmpty()) { /* drain headers */ }
                        requests.incrementAndGet()
                        val response = if (recover.get()) "HTTP/1.1 307 Temporary Redirect\r\nLocation: $root/static/test.mp4\r\n"
                            else "HTTP/1.1 503 Service Unavailable\r\n"
                        socket.getOutputStream().write((response + "Content-Length: 0\r\nConnection: close\r\n\r\n").toByteArray())
                    }
                } catch (_: SocketTimeoutException) {
                    // Poll close without leaving a blocked owned thread.
                } catch (error: java.io.IOException) { if (!server.isClosed) throw error }
            }
        }.apply { start() }
        try {
            compose.runOnUiThread {
                player.reconfigure { ExoEngine(compose.activity, PlaybackConfig(giveUpAfterMs = 5_000, reconnectAttempts = 3)) }
                player.open(PlayItem("http://127.0.0.1:${server.localPort}/recover.mp4"))
            }
            await { player.state.value.reconnecting }
            recover.set(true)
            advancing()
            assertTrue(requests.get() >= 2)
            recover.set(false)
            compose.runOnUiThread { player.open(PlayItem("http://127.0.0.1:${server.localPort}/deadline.mp4")) }
            await(30_000) { player.state.value.error?.detail == "RECONNECT_TIMEOUT" }
            compose.runOnUiThread {
                assertFalse(player.state.value.reconnecting)
                evidence("deadline requests=${requests.get()} state=${player.state.value}")
                player.close()
            }
        } finally {
            server.close()
            worker.join(2_000)
            assertFalse("HTTP fixture thread leaked", worker.isAlive)
        }
    }

    @Test fun radioAndProgrammeTimerKeepRealSession() {
        open("/multi.mp4")
        compose.runOnUiThread { surfaceHidden = true; pipLayout = true }
        advancing()
        compose.onNodeWithTag("cornerPlayer").assertDoesNotExist()
        compose.runOnUiThread {
            surfaceHidden = false
            pipLayout = false
            player.open(PlayItem("$root/multi.mp4", live = false, radio = true, title = "Radio"))
        }
        advancing()
        compose.onNodeWithTag("pip-video-surface").assertDoesNotExist()
        compose.runOnUiThread {
            assertFalse(player.state.value.videoEnabled)
            player.background()
            assertTrue(player.state.value.paused)
            player.foreground()
        }
        advancing()
        compose.runOnUiThread { player.open(PlayItem("$root/static/test.mp4", title = "Timer")) }
        advancing()
        compose.runOnUiThread {
            val now = System.currentTimeMillis()
            player.updateProgramme(player.current!!.key, Programme(now - 1_000, now + 2_000, "Synthetic end"))
            assertTrue(player.setSleepAtProgrammeEnd(now))
        }
        await(5_000) { player.current == null }
        evidence("programme timer closed stream; PiP layout only, OS PiP not verified")
    }
}
