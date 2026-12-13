package app.iptvplayer

import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import app.iptvplayer.core.Repository
import app.iptvplayer.core.db.AppDb
import app.iptvplayer.core.db.ChannelFilter
import app.iptvplayer.core.db.LibraryStore
import app.iptvplayer.core.model.Channel
import app.iptvplayer.core.model.VodKind
import app.iptvplayer.web.DesignActivity
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.json.JSONTokener
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Synthetic media and the isolated package only; this is phone evidence, not physical TV acceptance. */
class WebPlayerControlsUiTest {
    @get:Rule val lifecycle = BoundedDeviceRule()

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
                it.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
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
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
            // Paused VOD can let the phone sleep before the foreground transition.
            android.os.ParcelFileDescriptor.AutoCloseInputStream(
                instrumentation.uiAutomation.executeShellCommand("input keyevent KEYCODE_WAKEUP"),
            ).use { it.readBytes() }
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
            assertTrue(state().getBoolean("paused"))
            context.openFileOutput("fervotv71-result.json", 0).bufferedWriter().use {
                it.write(JSONObject().put("deviceType", "phone").put("mode", InstrumentationRegistry.getArguments().getString("expectedMode"))
                    .put("api", android.os.Build.VERSION.SDK_INT).put("decodedFrame", colored).put("first", p1).put("second", p2)
                    .put("audioTracks", 2).put("subtitleTracks", 1).put("pausedAfterForeground", true).toString(2))
            }
        }
    }
}
