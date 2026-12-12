package app.iptvplayer

import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.view.KeyEvent
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import app.iptvplayer.core.Repository
import app.iptvplayer.core.db.ChannelFilter
import app.iptvplayer.core.db.AppDb
import app.iptvplayer.core.db.PlaylistStore
import app.iptvplayer.core.model.Source
import app.iptvplayer.core.model.SourceScope
import app.iptvplayer.core.model.Channel
import app.iptvplayer.webapi.WebApi
import app.iptvplayer.web.DesignActivity
import java.io.ByteArrayOutputStream
import java.net.ServerSocket
import java.net.SocketException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Run with the local web-ui init script; only the isolated .uitest package is used. */
class WebLiveUiTest {
    @get:Rule val lifecycle = BoundedDeviceRule()

    @Test fun previewFullNeighbourBackKeepsRefAndScroll() {
        org.junit.Assume.assumeTrue("Requires the isolated web-ui profile", BuildConfig.ENABLE_WEB_UI)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        assertEquals("phone-forced-tv", InstrumentationRegistry.getArguments().getString("expectedMode"))
        assertFalse(context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK))
        val media = context.assets.open("assets/live.mp4").use { it.readBytes() }
        val logo = ByteArrayOutputStream().use { out ->
            val image = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
            image.eraseColor(android.graphics.Color.GREEN)
            image.compress(Bitmap.CompressFormat.PNG, 100, out)
            image.recycle()
            out.toByteArray()
        }
        ServerSocket(0).use { server ->
            val worker = Thread {
                try {
                    while (!server.isClosed) server.accept().use { socket ->
                        socket.soTimeout = 5000
                        val reader = socket.getInputStream().bufferedReader()
                        val request = reader.readLine().orEmpty()
                        var range: String? = null
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                            if (line.startsWith("Range:", true)) range = line.substringAfter(':').trim()
                        }
                        val image = request.contains("/logo")
                        val bytes = if (image) logo else media
                        val start = range?.substringAfter("bytes=")?.substringBefore('-')?.toIntOrNull()?.coerceIn(0, bytes.lastIndex) ?: 0
                        val headers = "HTTP/1.1 ${if (range == null) "200 OK" else "206 Partial Content"}\r\n" +
                            "Content-Type: ${if (image) "image/png" else "video/mp4"}\r\nContent-Length: ${bytes.size - start}\r\n" +
                            "Accept-Ranges: bytes\r\n" + (if (range == null) "" else "Content-Range: bytes $start-${bytes.lastIndex}/${bytes.size}\r\n") + "Connection: close\r\n\r\n"
                        try { socket.getOutputStream().apply { write(headers.toByteArray()); write(bytes, start, bytes.size - start); flush() } }
                        catch (_: java.io.IOException) { /* Decoder may cancel a range. */ }
                    }
                } catch (_: SocketException) { check(server.isClosed) }
            }.apply { start() }
            try {
                val repo = Repository(context)
                runBlocking { repo.channelPage(ChannelFilter(), 0, 1) }
                val id = repo.sources.value.primaryId!!
                val base = "http://127.0.0.1:${server.localPort}"
                PlaylistStore(AppDb.get(context)).import(id) { sink ->
                    repeat(125) { i ->
                        val url = "$base/live?channel=${if (i == 1) 0 else i}"
                        sink.channel(Channel(when (i) { 0 -> "Первый"; 50 -> "Новости дня"; 100 -> "Новости в кино"; 124 -> "Outside favorite"; else -> "Same channel" }, url, if (i < 100) "Новости" else "Outside", logo = "$base/logo", key = "$id|$url", number = i + 1))
                    }
                }
                runBlocking {
                    repo.rename("$id|$base/live?channel=40", "Edited channel")
                    repo.renameCategory(id, "Новости", "Текущие новости")
                    repo.setFavorite(requireNotNull(repo.channelAt(ChannelFilter(sourceKey = id), 124)).channel, true)
                }
                ActivityScenario.launch(DesignActivity::class.java).use { scenario ->
                    lateinit var activity: DesignActivity
                    scenario.onActivity { activity = it; it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
                    fun find(view: View): WebView? = if (view is WebView) view else (view as? ViewGroup)?.let { group ->
                        (0 until group.childCount).firstNotNullOfOrNull { find(group.getChildAt(it)) }
                    }
                    fun js(code: String): String {
                        val latch = CountDownLatch(1)
                        var result = "null"
                        instrumentation.runOnMainSync {
                            find(activity.window.decorView)!!.evaluateJavascript(code) { result = it; latch.countDown() }
                        }
                        check(latch.await(5, TimeUnit.SECONDS)) { "JS timed out" }
                        return result
                    }
                    fun waitFor(code: String) {
                        val deadline = System.currentTimeMillis() + 20000
                        while (true) {
                            // Navigation can discard an evaluateJavascript callback with the old document.
                            val result = try { js(code) } catch (e: IllegalStateException) {
                                if (e.message != "JS timed out") throw e
                                "false"
                            }
                            if (result == "true") return
                            check(System.currentTimeMillis() < deadline) { "Condition failed: $code" }
                            Thread.sleep(100)
                        }
                    }
                    waitFor("!!document.getElementById('nav-channels')")
                    val savedSettings = js("localStorage.getItem('fervo-tv.playlist.settings')")
                    val savedNavigation = js("localStorage.getItem('fervo-tv.playlist.navigation')")
                    try {
                        js("localStorage.setItem('fervo-tv.playlist.settings', JSON.stringify({muted:true,theme:'graphite'})); localStorage.removeItem('fervo-tv.playlist.navigation'); history.replaceState(null,''); window.__fervoOldDocument=true; location.reload()")
                        waitFor("!window.__fervoOldDocument && !!document.getElementById('nav-channels') && !!document.querySelector('.screen-home')")
                        val api = DesignActivity::class.java.getDeclaredField("api").apply { isAccessible = true }.get(activity) as WebApi
                        var requestId = 9000000000L
                        fun call(op: String, args: JSONObject = JSONObject()): JSONObject = JSONObject(runBlocking {
                            api.reply(JSONObject().put("v", 1).put("id", (++requestId).toString()).put("op", op).put("args", args).toString())!!
                        }).getJSONObject("value")
                        val byCategory = call("search.list", JSONObject().put("query", "Новости").put("limit", 100))
                        assertEquals(100, byCategory.getJSONArray("items").length())
                        assertEquals("Первый", byCategory.getJSONArray("items").getJSONObject(0).getString("title"))
                        assertEquals(100, byCategory.getInt("nextOffset"))
                        val categoryTail = call("search.list", JSONObject().put("query", "Новости").put("limit", 100).put("offset", 100))
                        assertEquals(1, categoryTail.getJSONArray("items").length())
                        assertEquals("Новости в кино", categoryTail.getJSONArray("items").getJSONObject(0).getString("title"))
                        assertTrue(categoryTail.isNull("nextOffset"))
                        assertEquals(100, call("search.list", JSONObject().put("query", "Текущие").put("limit", 100)).getJSONArray("items").length())
                        val firstRef = org.json.JSONTokener(js("FervoData.catalogs.channels[0].ref")).nextValue() as String
                        val opened = call("player.open", JSONObject().put("ref", firstRef))
                        assertTrue(opened.getBoolean("accepted"))
                        val presented = call("player.present", JSONObject().put("mode", "preview"))
                        assertEquals(opened.getInt("generation"), presented.getInt("generation"))
                        instrumentation.runOnMainSync {
                            val bounds = DesignActivity::class.java.getDeclaredField("bounds").apply { isAccessible = true }.get(activity) as JSONObject
                            assertEquals(0.4, bounds.getDouble("height"), 0.001)
                        }
                        call("player.close")
                        js("document.getElementById('nav-channels').click()")
                        waitFor("document.querySelectorAll('.channel-open').length === 100")
                        js("document.getElementById('channel-filter-2').click()")
                        waitFor("FervoData.live.currentFilter.indexOf('category:') === 0")
                        js("document.getElementById('nav-search').click()")
                        waitFor("!!document.getElementById('search-input')")
                        assertEquals("256", js("document.getElementById('search-input').maxLength"))
                        js("document.getElementById('search-input').value='я'.repeat(300); document.getElementById('search-input').dispatchEvent(new Event('input',{bubbles:true}))")
                        waitFor("FervoData.live.collections.search.query.length===256 && !FervoData.live.collections.search.pending")
                        assertEquals("256", js("document.getElementById('search-input').value.length"))
                        assertEquals("false", js("!!FervoData.live.collections.search.dirty"))
                        js("document.getElementById('search-input').value='Outside favorite'; document.getElementById('search-input').dispatchEvent(new Event('input',{bubbles:true}))")
                        waitFor("document.querySelectorAll('.result-open').length === 1 && document.getElementById('results').textContent.indexOf('Outside favorite') >= 0")
                        js("document.getElementById('nav-favorites').click()")
                        waitFor("document.querySelectorAll('.result-open').length === 1 && document.getElementById('results').textContent.indexOf('Outside favorite') >= 0")
                        js("document.getElementById('nav-channels').click()")
                        waitFor("document.querySelectorAll('.channel-open').length === 100")
                        js("document.getElementById('channel-filter-3').click()")
                        waitFor("document.querySelectorAll('.channel-open').length === 25")
                        js("window.guideRef=FervoData.live.items[24].ref; document.getElementById('ch-'+guideRef).focus()")
                        waitFor("document.getElementById('preview-guide').getAttribute('data-id') === guideRef")
                        js("document.getElementById('preview-guide').click()")
                        waitFor("document.querySelectorAll('.guide-channel-label').length === 25")
                        assertEquals("true", js("Array.from(document.querySelectorAll('.guide-channel-label')).some(n=>n.textContent.indexOf('Outside favorite')>=0)"))
                        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
                        waitFor("!!document.getElementById('channel-filter-2')")
                        js("document.getElementById('channel-filter-2').click()")
                        waitFor("document.querySelectorAll('.channel-open').length === 100")
                        for (theme in listOf("fjord", "pine", "plum")) {
                            js("document.documentElement.setAttribute('data-theme','$theme')")
                            assertEquals("\"rgba(0, 0, 0, 0)\"", js("getComputedStyle(document.getElementById('main')).backgroundColor"))
                        }
                        js("document.documentElement.setAttribute('data-theme','graphite')")
                        js("window.originalRef=FervoData.catalogs.channels[40].id; document.getElementById('ch-'+originalRef).scrollIntoView(); document.getElementById('ch-'+originalRef).focus()")
                        waitFor("FervoData.live.state().ref === originalRef && !FervoData.live.state().buffering && FervoData.live.state().positionMs > 0")
                        assertEquals("\"Edited channel\"", js("FervoData.item('channels', originalRef).title"))
                        instrumentation.runOnMainSync {
                            val session = activity.javaClass.getDeclaredMethod("getSession").apply { isAccessible = true }.invoke(activity)
                            val lazyEngine = session.javaClass.getDeclaredField("lazyEngine").apply { isAccessible = true }.get(session) as Lazy<*>
                            val engine = lazyEngine.value!!
                            val exo = engine.javaClass.getDeclaredField("exo").apply { isAccessible = true }.get(engine)
                            assertEquals(0f, exo.javaClass.getMethod("getVolume").apply { isAccessible = true }.invoke(exo) as Float, 0f)
                        }
                        waitFor("document.querySelector('.channel-logo img').naturalWidth > 0")
                        fun texture(): TextureView {
                            val frame = find(activity.window.decorView)!!.parent as ViewGroup
                            return (0 until frame.childCount).map { frame.getChildAt(it) }.filterIsInstance<TextureView>().single()
                        }
                        fun nativeWidth(): Int {
                            var width = 0
                            instrumentation.runOnMainSync { width = texture().width }
                            return width
                        }
                        val previewWidth = nativeWidth()
                        val preview = JSONObject(js("JSON.stringify(FervoData.live.state())").let { org.json.JSONTokener(it).nextValue() as String })
                        val scroll = js("document.getElementById('channel-scroller').scrollTop")
                        assertTrue(scroll.toDouble() > 0)
                        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
                        waitFor("!document.getElementById('player').hidden && document.documentElement.classList.contains('native-full')")
                        waitFor("FervoData.live.state().ref === originalRef")
                        val presentationDeadline = System.currentTimeMillis() + 20000
                        while (nativeWidth() <= previewWidth) {
                            check(System.currentTimeMillis() < presentationDeadline) { "Native surface did not expand" }
                            Thread.sleep(100)
                        }
                        assertEquals(preview.getInt("generation").toString(), js("FervoData.live.state().generation"))
                        js("document.getElementById('player-next').focus()")
                        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
                        waitFor("FervoData.live.state().ref !== originalRef && !FervoData.live.state().buffering")
                        val neighbourGeneration = js("FervoData.live.state().generation").toInt()
                        assertTrue(neighbourGeneration > preview.getInt("generation"))
                        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
                        waitFor("document.getElementById('player').hidden && FervoData.live.state().ref === originalRef && !FervoData.live.state().buffering && FervoData.live.state().positionMs > 0")
                        assertEquals("\"ch-" + (org.json.JSONTokener(js("originalRef")).nextValue() as String) + "\"", js("document.activeElement.id"))
                        assertEquals(scroll.toDouble(), js("document.getElementById('channel-scroller').scrollTop").toDouble(), 1.0)
                        // Read the native surface, not the DOM placeholder.
                        var colored = false
                        instrumentation.runOnMainSync {
                            texture().bitmap?.let { bitmap ->
                                val colors = (0..8).map { i -> bitmap.getPixel((bitmap.width - 1) * i / 8, bitmap.height / 2) }.toSet()
                                colored = colors.size > 2
                                bitmap.recycle()
                            }
                        }
                        assertTrue("Native preview contains a decoded image", colored)
                        js("document.getElementById('channel-filter-3').click()")
                        waitFor("document.querySelectorAll('.channel-open').length === 25")
                        js("document.getElementById('preview-guide').click()")
                        waitFor("document.querySelectorAll('.guide-channel-label').length === 25")
                        js("document.getElementById('nav-home').click()")
                        waitFor("!!document.querySelector('.screen-home')")
                        val activeRepo = activity.javaClass.getDeclaredMethod("getRepo").apply { isAccessible = true }.invoke(activity) as Repository
                        val freshSource = runBlocking { activeRepo.addSource("Fresh source", "NEW", Source.M3u("$base/fresh.m3u")) }
                        PlaylistStore(AppDb.get(context)).import(freshSource.id) { sink ->
                            sink.channel(Channel("Fresh source channel", "$base/live?fresh", "Fresh", key = "${freshSource.id}|$base/live?fresh"))
                        }
                        runBlocking { activeRepo.selectSources(SourceScope.One(freshSource.id)) }
                        js("FervoData.live.invalidate(); FervoData.live.load('all')")
                        waitFor("FervoData.catalogs.channels.length===1 && FervoData.catalogs.channels[0].title==='Fresh source channel'")
                        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
                        waitFor("document.querySelectorAll('.guide-channel-label').length === 1")
                        assertEquals("true", js("document.querySelector('.guide-channel-label').textContent.indexOf('Fresh source channel')>=0"))
                        context.filesDir.resolve("web-live-check.json").writeText(JSONObject().put("deviceType", "phone")
                            .put("mode", "phone-forced-tv").put("api", android.os.Build.VERSION.SDK_INT).put("previewGeneration", preview.getInt("generation"))
                            .put("neighbourGeneration", neighbourGeneration).put("restoredRef", true).put("restoredFocus", true)
                            .put("restoredScroll", true).put("decodedImage", colored).put("themedPreview", true)
                            .put("mutedNative", true).put("v1AcceptedAndDefaultBounds", true).put("independentSearchFavorites", true)
                            .put("categorySearchBeforePaging", true).put("guideSelectedChannel", true).put("boundedSearchInput", true)
                            .put("guideHistoryScopeReset", true).toString())
                    } finally {
                        js("var saved=$savedSettings; if(saved===null)localStorage.removeItem('fervo-tv.playlist.settings');else localStorage.setItem('fervo-tv.playlist.settings',saved)")
                        js("var saved=$savedNavigation; if(saved===null)localStorage.removeItem('fervo-tv.playlist.navigation');else localStorage.setItem('fervo-tv.playlist.navigation',saved)")
                    }
                }
            } finally { server.close(); worker.join(6000); check(!worker.isAlive) }
        }
    }
}
