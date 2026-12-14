package app.iptvplayer

import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import app.iptvplayer.core.Repository
import app.iptvplayer.core.db.ChannelFilter
import app.iptvplayer.core.db.PlaylistStore
import app.iptvplayer.core.db.AppDb
import app.iptvplayer.core.player.PlayerSession
import app.iptvplayer.web.DesignActivity
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.json.JSONTokener
import org.junit.Assert.*
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Real DOM/input and the Activity-owned player; BoundedDeviceRule owns data restoration. */
internal class WebUiSession(val tv: Boolean, liveUrl: String = "http://127.0.0.1:8765/multi.mp4", preview: Boolean = false) : AutoCloseable {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    val context = instrumentation.targetContext
    val repo = Repository(context)
    private var scenario: ActivityScenario<DesignActivity>
    lateinit var activity: DesignActivity
        private set
    private val savedNavigation: String

    init {
        requireUiTestPackage(context.packageName)
        runBlocking { repo.channelPage(ChannelFilter(), 0, 1) }
        repo.settings = repo.settings.copy(homeVisible = true, preview = preview, autoNext = false)
        uniformLive(liveUrl)
        if (preview) runBlocking {
            val rows = repo.firstChannels(ChannelFilter(), 2)
            repo.watched(rows[1].channel.key); kotlinx.coroutines.delay(10); repo.watched(rows[0].channel.key)
        }
        // Match the router's explicit intent so onNewIntent keeps ActivityScenario lifecycle tracking.
        scenario = ActivityScenario.launch(Intent(context, DesignActivity::class.java))
        scenario.onActivity {
            activity = it
            if (tv) it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        try {
            waitFor("window.FervoData && FervoData.connected && !!document.getElementById('nav-channels')")
            savedNavigation = js("localStorage.getItem('fervo-tv.playlist.navigation')")
            js("localStorage.removeItem('fervo-tv.playlist.navigation'); window.__f79Reload=true; history.replaceState(null,''); location.reload()")
            waitFor("!window.__f79Reload && !!document.querySelector('.screen-home') && FervoData.connected", reloading = true)
        } catch (failure: Throwable) {
            scenario.close()
            throw failure
        }
    }

    private fun web(view: View): WebView? = if (view is WebView) view else (view as? ViewGroup)?.let { group ->
        (0 until group.childCount).firstNotNullOfOrNull { web(group.getChildAt(it)) }
    }

    fun js(code: String): String {
        val latch = CountDownLatch(1)
        var result = "null"
        instrumentation.runOnMainSync {
            checkNotNull(web(activity.window.decorView)) { "Expected WebView, not Compose fallback" }
                .evaluateJavascript(code) { result = it; latch.countDown() }
        }
        check(latch.await(5, TimeUnit.SECONDS)) { "JS timed out" }
        return result
    }

    fun waitFor(condition: String, reloading: Boolean = false) {
        val end = SystemClock.elapsedRealtime() + 20_000
        while (true) {
            // Navigation can discard a callback belonging to the previous document.
            val result = try { js(condition) } catch (error: IllegalStateException) {
                if (!reloading || error.message != "JS timed out") throw error
                "false"
            }
            if (result == "true") return
            check(SystemClock.elapsedRealtime() < end) { "DOM condition: $condition" }
            Thread.sleep(100)
        }
    }

    fun text(expression: String): String = JSONTokener(js(expression)).nextValue() as String

    fun call(op: String, args: JSONObject = JSONObject()): JSONObject {
        js("window.__f79Reply=null; FervoData.api.call(${JSONObject.quote(op)},$args).then(v=>window.__f79Reply={value:v},e=>window.__f79Reply={error:e.code})")
        waitFor("window.__f79Reply!==null")
        val reply = JSONObject(text("JSON.stringify(__f79Reply)"))
        check(!reply.has("error")) { reply.toString() }
        return reply.getJSONObject("value")
    }

    fun state() = call("player.state")
    fun activeRef(): String {
        waitFor("typeof FervoData.live.state().ref==='string' && !document.getElementById('player').hidden")
        return state().getString("ref")
    }
    fun key(code: Int) = instrumentation.sendKeyDownUpSync(code)

    fun activate(id: String) {
        val quoted = JSONObject.quote(id)
        waitFor("!!document.getElementById($quoted) && !document.getElementById($quoted).disabled")
        if (tv) {
            js("document.getElementById($quoted).focus()")
            waitFor("document.activeElement.id===$quoted")
            key(KeyEvent.KEYCODE_DPAD_CENTER)
        } else {
            js("document.getElementById($quoted).scrollIntoView({block:'center',inline:'center'})")
            val rect = JSONObject(text("JSON.stringify((()=>{var r=document.getElementById($quoted).getBoundingClientRect();return {x:r.x+r.width/2,y:r.y+r.height/2,w:innerWidth,h:innerHeight}})())"))
            touch(rect.getDouble("x") / rect.getDouble("w"), rect.getDouble("y") / rect.getDouble("h"))
        }
    }

    fun touch(x: Double, y: Double, endX: Double = x, endY: Double = y, duration: Long = 50) {
        val location = IntArray(2)
        var width = 0
        var height = 0
        instrumentation.runOnMainSync {
            val view = checkNotNull(web(activity.window.decorView))
            view.getLocationOnScreen(location); width = view.width; height = view.height
        }
        val down = SystemClock.uptimeMillis()
        fun event(action: Int, at: Long, px: Double, py: Double) {
            val event = MotionEvent.obtain(down, at, action, (location[0] + width * px).toFloat(), (location[1] + height * py).toFloat(), 0)
            try { instrumentation.sendPointerSync(event) } finally { event.recycle() }
        }
        event(MotionEvent.ACTION_DOWN, down, x, y)
        if (x != endX || y != endY) for (i in 1..8) {
            SystemClock.sleep(duration / 8)
            event(MotionEvent.ACTION_MOVE, SystemClock.uptimeMillis(), x + (endX - x) * i / 8, y + (endY - y) * i / 8)
        } else SystemClock.sleep(duration)
        event(MotionEvent.ACTION_UP, SystemClock.uptimeMillis(), endX, endY)
    }

    fun channels() {
        activate("nav-channels")
        waitFor("document.querySelectorAll('.channel-open').length===24")
    }

    fun channel(index: Int) = text("FervoData.live.items[$index].ref")
    fun openChannel(index: Int = 0) {
        channels()
        activate("ch-" + channel(index))
        waitFor("!document.getElementById('player').hidden")
    }

    fun uniformLive(url: String = "http://127.0.0.1:8765/multi.mp4") {
        val id = checkNotNull(repo.sources.value.primaryId)
        val store = PlaylistStore(AppDb.get(context))
        val rows = store.allChannels(id).toList().mapIndexed { i, channel -> channel.copy(url = "$url?channel=$i") }
        store.import(id) { batch -> rows.forEach(batch::channel) }
    }

    fun playing(ref: String, from: Long = 0) {
        val quoted = JSONObject.quote(ref)
        waitFor("FervoData.live.state().ref===$quoted && !FervoData.live.state().paused && !FervoData.live.state().buffering && !FervoData.live.state().error && FervoData.live.state().positionMs >= $from && FervoData.live.state().durationMs > $from")
        val before = state().getLong("positionMs")
        waitFor("FervoData.live.state().positionMs >= ${before + 200}")
    }

    fun session(): PlayerSession = DesignActivity::class.java.getDeclaredMethod("getSession")
        .apply { isAccessible = true }.invoke(activity) as PlayerSession

    fun seek(milliseconds: Long) {
        js("var s=document.getElementById('player-seek');s.value=${milliseconds / 1000.0};s.dispatchEvent(new Event('input',{bubbles:true}))")
        waitFor("Math.abs(FervoData.live.state().positionMs-$milliseconds)<1000")
    }

    fun restartActivity() {
        scenario.close()
        scenario = ActivityScenario.launch(Intent(context, DesignActivity::class.java))
        scenario.onActivity { activity = it }
        waitFor("window.FervoData && FervoData.connected && !!document.getElementById('nav-channels')")
    }

    fun report(name: String, value: JSONObject = JSONObject()) {
        value.put("deviceType", "phone").put("api", android.os.Build.VERSION.SDK_INT)
            .put("mode", if (tv) "phone-forced-tv" else "phone").put("status", "PASS")
        context.openFileOutput("f79-$name.json", 0).bufferedWriter().use { it.write(value.toString(2)) }
    }

    override fun close() {
        try {
            if (!activity.isFinishing) js(if (savedNavigation == "null") "localStorage.removeItem('fervo-tv.playlist.navigation')"
                else "localStorage.setItem('fervo-tv.playlist.navigation',$savedNavigation)")
        } finally { scenario.close() }
    }
}
