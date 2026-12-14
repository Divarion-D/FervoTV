package app.iptvplayer

import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleCallback
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import app.iptvplayer.core.Repository
import app.iptvplayer.core.db.AppDb
import app.iptvplayer.core.db.ChannelFilter
import app.iptvplayer.core.db.LibraryStore
import app.iptvplayer.core.model.Channel
import app.iptvplayer.core.model.VodKind
import app.iptvplayer.core.source.userKey
import app.iptvplayer.web.DesignActivity
import java.util.concurrent.CountDownLatch
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Synthetic media and the isolated package only; this is phone evidence, not physical TV acceptance. */
class WebPlayerControlsUiTest {
    @get:Rule val lifecycle = BoundedDeviceRule()

    private fun resumeUi(block: (WebUiSession) -> Unit) {
        WebUiSession(lifecycle.tv).use { ui ->
            runBlocking {
                val movie = ui.repo.vodItem(ui.repo.source!!, VodKind.MOVIE,
                    ui.repo.source!!.userKey() + "|movie|multi")!!
                ui.repo.savePosition(movie, 2_000, 120_000)
            }
            ui.activate("nav-home")
            ui.waitFor("!!document.querySelector('[id^=continue-movies-]')")
            block(ui)
        }
    }

    @Test fun homeContinueStartsAtSavedPosition() = resumeUi { ui ->
        val id = ui.text("document.querySelector('[id^=continue-movies-]').id")
        ui.activate(id)
        ui.playing(ui.activeRef(), 2_000)
    }

    @Test fun filmCardContinuesAtSavedPosition() = resumeUi { ui ->
        openFilm(ui)
        ui.activate("detail-play")
        ui.playing(ui.activeRef(), 2_000)
    }

    @Test fun historyContinuesAtSavedPosition() = resumeUi { ui ->
        ui.activate(ui.text("document.querySelector('[id^=history-movies-]').id"))
        ui.playing(ui.activeRef(), 2_000)
    }

    private fun openFilm(ui: WebUiSession) {
        ui.activate("nav-movies")
        ui.waitFor("!!document.querySelector('[id^=card-movies-]')")
        ui.activate(ui.text("document.querySelector('[id^=card-movies-]').id"))
        ui.waitFor("!!document.getElementById('detail-play')")
    }

    @Test fun resumedVodSurvivesBackgroundAndRotation() = resumeUi { ui ->
        ui.activate(ui.text("document.querySelector('[id^=continue-movies-]').id"))
        val ref = ui.activeRef()
        ui.playing(ref, 2_000)
        val original = ui.activity
        val position = ui.state().getLong("positionMs")
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync { assertTrue(original.moveTaskToBack(true)) }
        val end = android.os.SystemClock.elapsedRealtime() + 10_000
        while (true) {
            var paused = false
            instrumentation.runOnMainSync { paused = ui.session().state.value.paused }
            if (paused) break
            check(android.os.SystemClock.elapsedRealtime() < end) { "Background must pause VOD" }
            Thread.sleep(100)
        }
        ui.context.startActivity(Intent(original.intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
        ui.playing(ref, position)
        val orientation = original.requestedOrientation
        try {
            val landscape = original.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
            instrumentation.runOnMainSync { original.requestedOrientation = if (landscape) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
            ui.waitFor(if (landscape) "innerHeight>innerWidth" else "innerWidth>innerHeight")
            assertSame(original, ui.activity)
            ui.playing(ref, position - 1_000)
        } finally { instrumentation.runOnMainSync { original.requestedOrientation = orientation } }
    }

    @Test fun playbackErrorCanReturnToFilmCard() = resumeUi { ui ->
        val source = ui.repo.source!!
        val key = source.userKey() + "|movie|multi"
        LibraryStore(AppDb.get(ui.context)).import(ui.repo.sources.value.primaryId!!,
            source.userKey()) { sink ->
            sink.item(app.iptvplayer.core.model.VodEntry(VodKind.MOVIE, key, "Test multi audio subtitles", "Movies",
                url = "http://127.0.0.1:8765/f79-missing.mp4"))
        }
        openFilm(ui); ui.activate("detail-play")
        ui.waitFor("!!document.getElementById('player-retry')")
        ui.key(android.view.KeyEvent.KEYCODE_BACK)
        ui.waitFor("document.getElementById('player').hidden && !!document.getElementById('detail-play')")
        assertTrue(ui.state().isNull("ref"))
    }

    private fun openSeasonEnd(ui: WebUiSession) {
        ui.activate("nav-series")
        ui.waitFor("!!document.querySelector('[id^=card-series-]')")
        ui.activate(ui.text("document.querySelector('[id^=card-series-]').id"))
        ui.waitFor("document.querySelectorAll('.episode-row').length===2")
        ui.activate(ui.text("document.querySelectorAll('.episode-row')[1].id"))
        ui.playing(ui.activeRef())
    }

    @Test fun cancellingNextEpisodeKeepsCurrentEpisode() = resumeUi { ui ->
        ui.call("settings.set", JSONObject().put("values", JSONObject().put("autoNext", true)))
        // Read settings through the same restart used by the app; do not patch FervoData.
        ui.restartActivity()
        openSeasonEnd(ui)
        val ref = ui.activeRef()
        ui.seek(ui.state().getLong("durationMs") - 5_000)
        ui.waitFor("!!document.getElementById('auto-next-cancel')")
        if (lifecycle.tv) ui.key(android.view.KeyEvent.KEYCODE_BACK) else ui.activate("auto-next-cancel")
        ui.waitFor("!document.getElementById('auto-next-cancel')")
        assertEquals(ref, ui.state().getString("ref"))
        ui.seek(ui.state().getLong("durationMs") - 300)
        ui.waitFor("document.getElementById('player').hidden && FervoData.live.state().ref===null")
        val series = runBlocking { ui.repo.vodItem(ui.repo.source!!, VodKind.SERIES,
            ui.repo.source!!.userKey() + "|series|test-series")!! }
        assertNull(runBlocking { ui.repo.watch(series.key + "|2|1") })
    }

    @Test fun nextEpisodeCrossesSeasonBoundary() = resumeUi { ui ->
        openSeasonEnd(ui)
        val original = ui.state().getString("ref")
        ui.key(android.view.KeyEvent.KEYCODE_MEDIA_NEXT)
        ui.waitFor("FervoData.live.state().ref!==${JSONObject.quote(original)} && !FervoData.live.state().buffering")
        val current = ui.session().current!!
        assertTrue(current.key!!.endsWith("|2|1"))
        assertEquals(0L, current.start)
    }

    @Test fun vodSeekSurvivesActivityRestart() = resumeUi { ui ->
        openFilm(ui); ui.activate("detail-play")
        val ref = ui.activeRef()
        ui.playing(ref, 2_000)
        ui.seek(25_000)
        ui.activate("player-back")
        ui.waitFor("document.getElementById('player').hidden && FervoData.live.state().ref===null")
        val saved = ui.call("position.get", JSONObject().put("ref", ref))
        assertTrue(saved.getLong("positionMs") in 24_000..30_000)
        ui.restartActivity()
        ui.waitFor("!!document.querySelector('[id^=continue-movies-]') || !!document.getElementById('detail-play')")
        if (ui.js("!!document.getElementById('detail-play')") == "true") ui.activate("detail-play")
        else ui.activate(ui.text("document.querySelector('[id^=continue-movies-]').id"))
        ui.playing(ui.activeRef(), saved.getLong("positionMs"))
        ui.report("vod", JSONObject().put("savedPositionMs", saved.getLong("positionMs")).put("restart", "Activity close and fresh launch; not process death"))
    }

    @Test fun panelTracksSeekRetryAndTwoEpisodes() {
        check(BuildConfig.ENABLE_WEB_UI) { "Build the isolated web-ui profile" }
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val repo = Repository(context)
        runBlocking { repo.channelPage(ChannelFilter(), 0, 1) }
        val id = repo.sources.value.primaryId!!
        LibraryStore(AppDb.get(context)).import(id, id) { sink ->
            for (number in 1..2) sink.m3u(Channel("Panel S01E0$number", "http://127.0.0.1:8765/multi.mp4?ep=$number",
                "Panel", key = "$id|panel-$number"), VodKind.SERIES)
        }
        ActivityScenario.launch(DesignActivity::class.java).use { scenario ->
            lateinit var activity: DesignActivity
            scenario.onActivity {
                activity = it
                it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            }
            fun web(view: View): WebView? = if (view is WebView) view else (view as? ViewGroup)?.let { group ->
                (0 until group.childCount).firstNotNullOfOrNull { web(group.getChildAt(it)) }
            }
            fun js(code: String): String {
                val latch = CountDownLatch(1)
                var result = "null"
                instrumentation.runOnMainSync {
                    web(activity.window.decorView)!!.evaluateJavascript(code) { result = it; latch.countDown() }
                }
                check(latch.await(5, TimeUnit.SECONDS)) { "JS timed out" }
                return result
            }
            fun waitFor(code: String) {
                val deadline = System.currentTimeMillis() + 20000
                while (js(code) != "true") {
                    check(System.currentTimeMillis() < deadline) { "Condition failed: $code; state=" + js("JSON.stringify(FervoData.live.state())") }
                    Thread.sleep(100)
                }
            }
            fun click(id: String) { js("document.getElementById('$id').click()") }
            fun call(op: String, args: JSONObject = JSONObject()): JSONObject {
                js("window.__panelReply=null;FervoData.api.call('${op}',${args}).then(v=>window.__panelReply={value:v},e=>window.__panelReply={error:e.code})")
                waitFor("window.__panelReply!==null")
                val reply = JSONObject(JSONTokener(js("JSON.stringify(__panelReply)")).nextValue() as String)
                check(!reply.has("error")) { reply.toString() }
                return reply.getJSONObject("value")
            }
            fun state() = call("player.state")
            waitFor("!!document.getElementById('nav-series')")
            click("nav-series")
            waitFor("FervoData.catalogs.series.length===1 && !!document.querySelector('[data-action=details]')")
            val series = JSONTokener(js("FervoData.catalogs.series[0].ref")).nextValue() as String
            click("card-series-$series")
            waitFor("document.querySelectorAll('.episode-row').length===2")
            js("window.__episodes=Array.from(document.querySelectorAll('.episode-row')).map(n=>n.id)")
            js("document.getElementById(__episodes[0]).click()")
            waitFor("!document.getElementById('player').hidden && FervoData.live.state().durationMs>0 && !FervoData.live.state().buffering && FervoData.live.state().audioTracks.length===2")
            waitFor("!!document.getElementById('player-audio') && !!document.getElementById('player-subtitles')")
            val first = state().getString("ref")
            val generation = state().getInt("generation")
            var colored = false
            instrumentation.runOnMainSync {
                val parent = web(activity.window.decorView)!!.parent as ViewGroup
                val texture = (0 until parent.childCount).map { parent.getChildAt(it) }.filterIsInstance<TextureView>().single()
                assertTrue("Native surface is shown", texture.isShown)
                assertTrue("Production playback keeps the screen awake", texture.keepScreenOn)
                texture.bitmap?.let { bitmap ->
                    val colors = (0..8).map { i -> bitmap.getPixel((bitmap.width - 1) * i / 8, bitmap.height / 2) }.toSet()
                    colored = colors.size > 2
                    context.openFileOutput("fervotv71-frame.png", 0).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    bitmap.recycle()
                }
            }
            assertTrue("Native surface has a decoded image", colored)
            requireNotNull(instrumentation.uiAutomation.takeScreenshot()).let { bitmap ->
                context.openFileOutput("fervotv71-screen.png", 0).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                bitmap.recycle()
            }
            click("player-toggle"); waitFor("FervoData.live.state().paused===true")
            js("var s=document.getElementById('player-seek');s.value=25;s.dispatchEvent(new Event('input',{bubbles:true}))")
            waitFor("Math.abs(FervoData.live.state().positionMs-25000)<1000")
            click("player-audio"); click("track-option-1")
            waitFor("FervoData.live.state().audioTracks[1].selected===true && document.getElementById('overlay').hidden")
            assertEquals(generation, state().getInt("generation"))
            assertTrue(kotlin.math.abs(state().getLong("positionMs") - 25000) < 1000)
            click("player-subtitles"); click("track-option-0")
            waitFor("FervoData.live.state().subtitleTracks[0].selected===true && document.getElementById('overlay').hidden")
            if (state().getBoolean("muted")) {
                click("player-mute"); waitFor("FervoData.live.state().muted===false")
            }
            click("player-mute"); waitFor("FervoData.live.state().muted===true")
            val represented = call("player.open", JSONObject().put("ref", first).put("muted", false))
            assertTrue("Re-presenting the current session preserves manual mute", represented.getBoolean("muted"))
            assertEquals(generation, represented.getInt("generation"))
            // Retry is a re-prepare of the current item; the existing panel exposes it via its error status.
            js("FervoData.live.control('player.retry').then(v=>window.__retry=v)")
            waitFor("FervoData.live.state().generation>$generation && !FervoData.live.state().buffering")
            click("player-next-episode")
            waitFor("FervoData.live.state().ref!==${JSONObject.quote(first)} && FervoData.live.state().durationMs>0 && !FervoData.live.state().buffering")
            val second = state().getString("ref")
            click("player-toggle"); waitFor("FervoData.live.state().paused===true")
            js("var s=document.getElementById('player-seek');s.value=45;s.dispatchEvent(new Event('input',{bubbles:true}))")
            waitFor("Math.abs(FervoData.live.state().positionMs-45000)<1000")
            click("player-back")
            waitFor("document.getElementById('player').hidden && FervoData.live.state().ref===null")
            val p1 = call("position.get", JSONObject().put("ref", first))
            val p2 = call("position.get", JSONObject().put("ref", second))
            assertTrue(p1.getLong("positionMs") in 24000..30000)
            assertTrue(p2.getLong("positionMs") in 44000..46000)
            js("document.getElementById(__episodes[0]).click()")
            waitFor("FervoData.live.state().ref===${JSONObject.quote(first)} && FervoData.live.state().positionMs>=24000 && !FervoData.live.state().buffering")
            click("player-toggle"); waitFor("FervoData.live.state().paused===true")
            val beforeBackground = state()
            val events = CopyOnWriteArrayList<String>()
            val stopped = CountDownLatch(1)
            val resumed = CountDownLatch(1)
            val monitor = ActivityLifecycleMonitorRegistry.getInstance()
            val callback = ActivityLifecycleCallback { subject, stage ->
                if (subject === activity) {
                    events.add(stage.name)
                    if (stage == Stage.STOPPED) stopped.countDown()
                    if (stage == Stage.RESUMED) resumed.countDown()
                }
            }
            val report = JSONObject().put("deviceType", "phone")
                .put("mode", InstrumentationRegistry.getArguments().getString("expectedMode"))
                .put("api", android.os.Build.VERSION.SDK_INT).put("decodedFrame", colored).put("first", p1).put("second", p2)
                .put("audioTracks", 2).put("subtitleTracks", 1).put("beforeBackground", beforeBackground)
                .put("phase", "background").put("status", "FAIL")
            instrumentation.runOnMainSync { monitor.addLifecycleCallback(callback) }
            try {
                instrumentation.runOnMainSync { assertTrue("Task must move to background", activity.moveTaskToBack(true)) }
                assertTrue("No STOPPED callback: $events", stopped.await(10, TimeUnit.SECONDS))
                instrumentation.runOnMainSync {
                    val session = activity.javaClass.getDeclaredMethod("getSession").apply { isAccessible = true }
                        .invoke(activity) as app.iptvplayer.core.player.PlayerSession
                    assertTrue("Paused VOD must stay paused in the background", session.state.value.paused)
                    report.put("backgroundPositionMs", session.position)
                }
                report.put("phase", "foreground")
                // Match a user waking the phone and returning to the existing singleTask Activity.
                android.os.ParcelFileDescriptor.AutoCloseInputStream(
                    instrumentation.uiAutomation.executeShellCommand("input keyevent KEYCODE_WAKEUP"),
                ).use { it.readBytes() }
                context.startActivity(Intent(activity.intent).setFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP,
                ))
                assertTrue("No RESUMED callback after explicit task return: $events", resumed.await(10, TimeUnit.SECONDS))
                instrumentation.waitForIdleSync()
                instrumentation.runOnMainSync {
                    assertTrue("The same Activity must resume", monitor.getActivitiesInStage(Stage.RESUMED).contains(activity))
                    assertFalse(activity.isFinishing)
                }
                val afterBackground = state()
                report.put("afterBackground", afterBackground)
                assertEquals(beforeBackground.getString("ref"), afterBackground.getString("ref"))
                assertEquals(beforeBackground.getInt("generation"), afterBackground.getInt("generation"))
                assertTrue("Explicit pause must survive foreground", afterBackground.getBoolean("paused"))
                assertTrue("Paused position must survive foreground",
                    kotlin.math.abs(afterBackground.getLong("positionMs") - beforeBackground.getLong("positionMs")) < 1000)
                report.put("pausedAfterForeground", true).put("phase", "complete").put("status", "PASS")
            } finally {
                instrumentation.runOnMainSync { monitor.removeLifecycleCallback(callback) }
                report.put("lifecycle", JSONArray(events))
                context.openFileOutput("fervotv71-result.json", 0).bufferedWriter().use { it.write(report.toString(2)) }
            }
        }
    }
}
