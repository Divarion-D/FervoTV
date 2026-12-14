package app.iptvplayer

import android.app.Activity
import android.content.Intent
import android.os.Process
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import app.iptvplayer.core.Repository
import app.iptvplayer.core.db.AppDb
import app.iptvplayer.core.db.LibraryStore
import app.iptvplayer.core.db.LibraryUser
import app.iptvplayer.core.db.Watch
import app.iptvplayer.core.db.PlaylistStore
import app.iptvplayer.core.model.Channel
import app.iptvplayer.core.model.PlaylistRefresh
import app.iptvplayer.core.model.Source
import app.iptvplayer.core.model.VodEntry
import app.iptvplayer.core.model.VodKind
import app.iptvplayer.web.DesignActivity
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.json.JSONTokener
import org.junit.Assert.*
import org.junit.Test

/** Two separate instrumentation processes; run_cold_resume.py owns the fresh package and cleanup. */
class WebColdResumeUiTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private lateinit var activity: DesignActivity
    private val mode get() = InstrumentationRegistry.getArguments().getString("expectedMode")!!

    private fun guard() {
        check(context.packageName == "io.github.divarion_d.fervotv.uitest.upgrade74")
        check(instrumentation.context.packageName == context.packageName + ".test")
        check(mode in setOf("phone", "phone-forced-tv"))
        check(BuildConfig.ENABLE_WEB_UI)
        assertEquals(android.content.res.Configuration.UI_MODE_TYPE_NORMAL,
            (context.getSystemService(android.content.Context.UI_MODE_SERVICE) as android.app.UiModeManager).currentModeType)
        assertFalse(context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK))
        check(context.getSharedPreferences("tv-mode-override", 0).edit().putBoolean("forcedTv", mode == "phone-forced-tv").commit())
        assertEquals(mode == "phone-forced-tv", context.isTv())
        instrumentation.setInTouchMode(mode == "phone")
    }

    private fun launch() {
        instrumentation.runOnMainSync {
            context.startActivity(Intent(context, MainActivity::class.java).setAction(Intent.ACTION_MAIN)
                .addCategory(if (mode == "phone") Intent.CATEGORY_LAUNCHER else Intent.CATEGORY_LEANBACK_LAUNCHER)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        val end = android.os.SystemClock.elapsedRealtime() + 20_000
        var host: Activity? = null
        while (host == null) {
            instrumentation.runOnMainSync {
                host = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                    .firstOrNull { it is DesignActivity }
            }
            check(android.os.SystemClock.elapsedRealtime() < end) { "No WebView launcher Activity" }
            if (host == null) Thread.sleep(100)
        }
        activity = host as DesignActivity
        waitFor("window.FervoData && FervoData.connected && !!document.querySelector('[id^=continue-movies-]')")
    }

    private fun web(view: View): WebView? = if (view is WebView) view else (view as? ViewGroup)?.let { group ->
        (0 until group.childCount).firstNotNullOfOrNull { web(group.getChildAt(it)) }
    }
    private fun js(code: String): String {
        val ready = CountDownLatch(1)
        var value = "null"
        instrumentation.runOnMainSync { web(activity.window.decorView)!!.evaluateJavascript(code) { value = it; ready.countDown() } }
        check(ready.await(5, TimeUnit.SECONDS)) { "JS timed out" }
        return value
    }
    private fun waitFor(condition: String) {
        val end = android.os.SystemClock.elapsedRealtime() + 20_000
        while (js(condition) != "true") {
            check(android.os.SystemClock.elapsedRealtime() < end) { condition }
            Thread.sleep(100)
        }
    }
    private fun call(op: String, args: JSONObject = JSONObject()): JSONObject {
        js("window.__coldReply=null;FervoData.api.call(${JSONObject.quote(op)},$args).then(v=>window.__coldReply={value:v},e=>window.__coldReply={error:e.code})")
        waitFor("window.__coldReply!==null")
        val value = JSONObject(JSONTokener(js("JSON.stringify(__coldReply)")).nextValue() as String)
        check(!value.has("error")) { value.toString() }
        return value.getJSONObject("value")
    }

    @Test fun seedAndSeek() = runBlocking {
        guard()
        check(!File(context.filesDir, "sources.json").exists()) { "Requires a fresh package" }
        val repo = Repository(context)
        repo.settings = repo.settings.copy(autoLogos = false, preview = false, homeVisible = true,
            homePreview = false, playlistRefresh = PlaylistRefresh.MANUAL, playerVolume = 40)
        val source = repo.addSource("Cold fixture", "F79", Source.M3u("https://example.invalid/f79.m3u"))
        PlaylistStore(AppDb.get(context)).import(source.id, userKey = source.id) {
            it.channel(Channel("Cold live", "http://127.0.0.1:8765/multi.mp4", "Cold"))
        }
        val movie = VodEntry(VodKind.MOVIE, "cold-movie", "Cold movie", "Cold", url = "http://127.0.0.1:8765/multi.mp4")
        LibraryStore(AppDb.get(context)).import(source.id, source.id) { it.item(movie) }
        repo.setVodFavorite(movie.key, true)
        LibraryUser(AppDb.get(context)).savePosition(Watch(movie.key, VodKind.MOVIE, title = movie.name,
            watchedAt = 0, sourceId = source.id, titleSafe = true), 2_000, 120_000)
        try {
            launch()
            js("document.querySelector('[id^=continue-movies-]').click()")
            waitFor("FervoData.live.state().durationMs>=60000 && !FervoData.live.state().buffering && FervoData.live.state().positionMs>=2000")
            js("var s=document.getElementById('player-seek');s.value=25;s.dispatchEvent(new Event('input',{bubbles:true}))")
            waitFor("Math.abs(FervoData.live.state().positionMs-25000)<1000")
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            waitFor("document.getElementById('player').hidden && FervoData.live.state().ref===null")
            val saved = repo.watch(movie.key)!!.position
            assertTrue(saved in 24_000..30_000)
            File(context.filesDir, "f79-cold-before.json").writeText(JSONObject().put("pid", Process.myPid())
                .put("mode", mode).put("positionMs", saved).put("sourceId", source.id).put("volume", 40)
                .put("movieFavorite", true).toString())
        } finally { if (::activity.isInitialized) instrumentation.runOnMainSync { activity.finish() } }
    }

    @Test fun resumeAfterProcessStop() = runBlocking {
        guard()
        val before = JSONObject(File(context.filesDir, "f79-cold-before.json").readText())
        assertNotEquals("Must be a fresh process", before.getInt("pid"), Process.myPid())
        val repo = Repository(context)
        assertEquals(before.getString("sourceId"), repo.sources.value.primaryId)
        assertEquals(40, repo.settings.playerVolume)
        assertNotNull(AppDb.get(context).libraryUser().allStates().single { it.vkey == "cold-movie" }.favorite)
        assertEquals(before.getLong("positionMs"), repo.watch("cold-movie")!!.position)
        try {
            launch()
            js("document.querySelector('[id^=continue-movies-]').click()")
            val saved = before.getLong("positionMs")
            waitFor("FervoData.live.state().durationMs>=60000 && !FervoData.live.state().buffering && FervoData.live.state().positionMs >= $saved")
            val state = call("player.state")
            waitFor("FervoData.live.state().positionMs >= ${state.getLong("positionMs") + 200}")
            File(context.filesDir, "f79-cold-after.json").writeText(JSONObject(before.toString())
                .put("pid", Process.myPid()).put("resumedPositionMs", state.getLong("positionMs")).put("status", "PASS").toString())
        } finally { if (::activity.isInitialized) instrumentation.runOnMainSync { activity.finish() } }
    }
}
