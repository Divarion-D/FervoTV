package app.iptvplayer.webapi.settings

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.graphics.Rect
import android.graphics.Matrix
import android.view.TextureView
import android.widget.FrameLayout
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebMessage
import android.webkit.WebMessagePort
import android.webkit.WebView
import androidx.activity.ComponentActivity
import app.iptvplayer.inLanguage
import app.iptvplayer.R
import app.iptvplayer.core.Repository
import app.iptvplayer.core.player.PlayerMemory
import app.iptvplayer.web.DesignActivity
import app.iptvplayer.webapi.WebApi
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowWebView

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-land-television")
class SettingsDataTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    @Before fun before() = clear()
    @After fun after() = clear()
    private fun clear() {
        for (name in listOf("settings", "web-settings", "player_memory")) context.getSharedPreferences(name, 0).edit().clear().commit()
    }
    private fun web(activity: DesignActivity) = DesignActivity::class.java.getDeclaredField("web")
        .apply { isAccessible = true }.get(activity) as WebView
    private fun api() = WebApi(Repository(context), extensions = { SettingsOperations(context, Repository(context)).operations })
    private suspend fun call(api: WebApi, op: String, args: JSONObject = JSONObject()) = JSONObject(api.reply(
        JSONObject().put("v", 1).put("id", "1").put("op", op).put("args", args).toString())!!)

    @Test fun webMessageWriteSurvivesNewRepositoryAndActivity() {
        Robolectric.buildActivity(DesignActivity::class.java).setup().use { host ->
            val web = web(host.get())
            val client = shadowOf(web).webViewClient!!
            client.onPageStarted(web, web.url!!, null)
            client.onPageFinished(web, web.url!!)
            val port = shadowOf(web).createdPorts.last()[1]
            var response: String? = null
            port.setWebMessageCallback(object : WebMessagePort.WebMessageCallback() {
                override fun onMessage(sender: WebMessagePort, message: WebMessage) { response = message.data }
            })
            port.postMessage(WebMessage("""{"v":1,"id":"1","op":"settings.set","args":{"values":{"playerVolume":40,"theme":"fjord","cover":true}}}"""))
            shadowOf(android.os.Looper.getMainLooper()).idle()
            assertNotNull(response)
            assertFalse(JSONObject(response!!).has("error"))
            val frame = DesignActivity::class.java.getDeclaredField("frame").apply { isAccessible = true }.get(host.get()) as FrameLayout
            frame.layout(0, 0, 400, 400)
            DesignActivity::class.java.getDeclaredMethod("present", JSONObject::class.java).apply { isAccessible = true }
                .invoke(host.get(), JSONObject("""{"x":0,"y":0,"width":1,"height":1}"""))
            val surface = frame.getChildAt(0) as TextureView
            assertEquals(400, surface.layoutParams.width)
            val transform = FloatArray(9)
            surface.getTransform(Matrix()).getValues(transform)
            assertTrue(transform[Matrix.MSCALE_X] > 1f)
            host.recreate()
        }
        val repo = Repository(context)
        assertEquals(40, repo.settings.playerVolume)
        runBlocking {
            val state = call(api(), "settings.get").getJSONObject("value").getJSONObject("values")
            assertEquals(40, state.getInt("playerVolume"))
            assertEquals("fjord", state.getString("theme"))
            assertTrue(state.getBoolean("cover"))
            // A later repository write keeps unrelated preferences and is visible in the next web document.
            repo.settings = repo.settings.copy(previewSound = true)
            assertTrue(call(api(), "settings.get").getJSONObject("value").getJSONObject("values").getBoolean("previewSound"))
        }
    }

    @Test fun invalidPatchIsAtomicAndMuteRestoresAudibleVolumeWithoutExposingPrivatePreferences() = runBlocking {
        val repo = Repository(context)
        repo.settings = repo.settings.copy(playerVolume = 70, playerAudioDelayMs = 125)
        val api = api()
        for (patch in listOf(
            JSONObject().put("previewSound", true).put("epgDays", 99),
            JSONObject().put("theme", "pine").put("unknown", true),
            JSONObject().put("preview", "true"), JSONObject().put("epgDays", 1.5),
            JSONObject().put("epgShift", 1), JSONObject().put("playlistRefresh", "BAD"),
            JSONObject().put("muted", true).put("playerVolume", 20), JSONObject().put("theme", "../secret"),
        )) assertEquals("INVALID", call(api, "settings.set", JSONObject().put("values", patch)).getString("error"))
        assertFalse(repo.settings.previewSound)
        assertEquals(7, repo.settings.epgDays)
        assertEquals("graphite", call(api, "settings.get").getJSONObject("value").getJSONObject("values").getString("theme"))
        for (muted in listOf(true, false)) {
            val result = call(api, "settings.set", JSONObject().put("values", JSONObject().put("muted", muted))).getJSONObject("value")
            assertEquals(muted, result.getJSONObject("values").getBoolean("muted"))
            assertEquals(if (muted) 0 else 70, repo.settings.playerVolume)
        }
        assertEquals(125, repo.settings.playerAudioDelayMs)
        call(api, "settings.set", JSONObject().put("values", JSONObject().put("playerVolume", 40)))
        call(api, "settings.set", JSONObject().put("values", JSONObject().put("playerVolume", 0)))
        call(api, "settings.set", JSONObject().put("values", JSONObject().put("playerVolume", 0)))
        call(this@SettingsDataTest.api(), "settings.set", JSONObject().put("values", JSONObject().put("muted", false)))
        assertEquals(40, repo.settings.playerVolume)
        assertFalse(call(api, "settings.get").toString().contains("playerAudioDelayMs"))
        assertEquals("INVALID", call(api, "settings.get", JSONObject().put("document", "../sources.json")).getString("error"))
        assertTrue(call(api, "settings.get", JSONObject().put("document", "licenses")).getJSONObject("value").getString("text").isNotBlank())
        assertEquals("INVALID", call(api, "settings.action", JSONObject().put("action", "https://foreign.invalid")).getString("error"))
    }

    @Test fun fileActionsAreExplicitAndRemovedRouteIsRejected() = runBlocking {
        val actions = mutableListOf<String>()
        val api = WebApi(Repository(context), extensions = {
            SettingsOperations(context, Repository(context), settingsFile = { actions.add(it) }).operations
        })
        for (action in listOf("source-file", "save-file", "load-file")) {
            assertTrue(call(api, "settings.action", JSONObject().put("action", action)).getBoolean("value"))
        }
        assertEquals(listOf("source-file", "save-file", "load-file"), actions)
        assertEquals("INVALID", call(api, "settings.action", JSONObject().put("action", "classic")).getString("error"))
    }


    @Test fun playerMemoryResetsRequireConfirmationAndKeepUnrelatedProfile() = runBlocking {
        val repo = Repository(context)
        repo.settings = repo.settings.copy(playerVolume = 70, playerAudioDelayMs = 125)
        val memory = PlayerMemory(context)
        val api = api()
        fun seed() { for (kind in PlayerMemory.Kind.entries) for (live in listOf(true, false)) memory.put("synthetic-private-key", live, kind, "choice") }
        seed()
        val before = call(api, "settings.get").getJSONObject("value")
        assertFalse(before.toString().contains("synthetic-private-key"))
        assertEquals(2, before.getJSONObject("playerMemory").getInt("reset-engine"))
        assertEquals(1, before.getJSONObject("playerMemory").getInt("reset-live-format"))
        for (args in listOf(JSONObject().put("action", "reset-scale"),
            JSONObject().put("action", "reset-scale").put("confirmed", "true"),
            JSONObject().put("action", "reset-scale").put("confirmed", true).put("extra", true),
            JSONObject().put("action", "reset-all").put("confirmed", true))) {
            assertEquals("INVALID", call(api, "settings.action", args).getString("error"))
            assertNotNull(memory.get("synthetic-private-key", true, PlayerMemory.Kind.SCALE))
        }
        val actions = listOf("reset-engine", "reset-live-engine", "reset-live-format", "reset-scale", "reset-volume", "reset-audio-delay", "reset-audio-track", "reset-subtitle-track")
        val kinds = listOf(PlayerMemory.Kind.ENGINE, PlayerMemory.Kind.ENGINE, PlayerMemory.Kind.FORMAT,
            PlayerMemory.Kind.SCALE, PlayerMemory.Kind.VOLUME, PlayerMemory.Kind.AUDIO_DELAY, PlayerMemory.Kind.AUDIO_TRACK, PlayerMemory.Kind.SUBTITLE_TRACK)
        for ((index, action) in actions.withIndex()) {
            seed()
            val result = call(api, "settings.action", JSONObject().put("action", action).put("confirmed", true)).getJSONObject("value")
            assertEquals(0, result.getJSONObject("playerMemory").getInt(action))
            val liveOnly = action in listOf("reset-live-engine", "reset-live-format")
            for (kind in PlayerMemory.Kind.entries) for (live in listOf(true, false)) {
                val cleared = kind == kinds[index] && (live || !liveOnly)
                assertEquals(if (cleared) null else "choice", PlayerMemory(context).get("synthetic-private-key", live, kind))
            }
            assertEquals(70, Repository(context).settings.playerVolume)
            assertEquals(125, Repository(context).settings.playerAudioDelayMs)
        }
    }

    @Test @Config(shadows = [FocusTrackingWebView::class])
    fun nativeFileActionsDoNotOverlapAndCancelUnlocksTheNextAction() {
        Robolectric.buildActivity(DesignActivity::class.java).setup().use { host ->
            val activity = host.get()
            val web = web(activity)
            val client = shadowOf(web).webViewClient!!
            client.onPageStarted(web, web.url!!, null)
            client.onPageFinished(web, web.url!!)
            shadowOf(web).createdPorts.last()[1].postMessage(WebMessage("fervo-design-ready-v1"))
            shadowOf(android.os.Looper.getMainLooper()).idle()
            val files = DesignActivity::class.java.getDeclaredField("settingsFile").apply { isAccessible = true }
                .get(activity) as app.iptvplayer.web.SettingsFile
            files.action("save-file")
            assertThrows(IllegalStateException::class.java) { files.action("load-file") }
            org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog().cancel()
            shadowOf(android.os.Looper.getMainLooper()).idle()
            files.action("load-file")
            val launch = shadowOf(activity).nextStartedActivityForResult
            assertEquals(Intent.ACTION_OPEN_DOCUMENT, launch.intent.action)
            activity.activityResultRegistry.dispatchResult(launch.requestCode, Activity.RESULT_CANCELED, null)
            web.evaluateJavascript("window.__cancelSentinel = true", null)
            files.action("source-file")
            val sourceLaunch = shadowOf(activity).nextStartedActivityForResult
            assertEquals(Intent.ACTION_OPEN_DOCUMENT, sourceLaunch.intent.action)
            val focusShadow = Shadow.extract<FocusTrackingWebView>(web)
            val focusRequests = focusShadow.focusRequests
            activity.activityResultRegistry.dispatchResult(sourceLaunch.requestCode, Activity.RESULT_CANCELED, null)
            shadowOf(android.os.Looper.getMainLooper()).idle()
            assertEquals("window.fervoFileChoiceDone && window.fervoFileChoiceDone()", shadowOf(web).lastEvaluatedJavascript)
            assertEquals(focusRequests + 1, focusShadow.focusRequests)
            files.action("save-file")
            org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog().cancel()
            shadowOf(android.os.Looper.getMainLooper()).idle()
        }
    }

    // Native WebView focus is exercised on-device; the host provider only records the request.
    @Implements(WebView::class)
    class FocusTrackingWebView : ShadowWebView() {
        var focusRequests = 0
        @Implementation
        protected fun requestFocus(direction: Int, rectangle: Rect?): Boolean { focusRequests++; return false }
    }

    @Test @Config(sdk = [25, 34])
    fun errorUsesTheLanguageChosenAfterHostCreation() = runBlocking {
        app.iptvplayer.applyLanguage(context, "")
        Robolectric.buildActivity(DesignActivity::class.java).setup().use { host ->
            val activity = host.get()
            val api = WebApi(Repository(context), extensions = { SettingsOperations(activity, Repository(context)).operations })
            assertFalse(call(api, "settings.set", JSONObject().put("values", JSONObject().put("language", "ru"))).has("error"))
            val web = web(activity)
            @Suppress("DEPRECATION")
            shadowOf(web).webViewClient!!.onReceivedError(web, -2, "synthetic", web.url)
            val retry = activity.findViewById<android.widget.Button>(R.id.web_retry)
            assertEquals(context.inLanguage("ru").getString(R.string.retry), retry.text.toString())
        }
        app.iptvplayer.applyLanguage(context, "")
    }

    @Test fun cancellingSystemFileChoiceCompletesCallbackAndRestoresWebFocus() {
        Robolectric.buildActivity(DesignActivity::class.java).setup().use { host ->
            val activity = host.get()
            val web = web(activity)
            var called = false
            val callback = ValueCallback<Array<Uri>> { result -> called = true; assertNull(result) }
            val params = object : WebChromeClient.FileChooserParams() {
                override fun getMode() = WebChromeClient.FileChooserParams.MODE_OPEN
                override fun getAcceptTypes() = arrayOf(".m3u")
                override fun isCaptureEnabled() = false
                override fun getTitle(): CharSequence? = null
                override fun getFilenameHint(): String? = null
                override fun createIntent() = Intent(Intent.ACTION_OPEN_DOCUMENT)
            }
            assertTrue(shadowOf(web).webChromeClient!!.onShowFileChooser(web, callback, params))
            val launch = shadowOf(activity).nextStartedActivityForResult
            assertEquals(Intent.ACTION_OPEN_DOCUMENT, launch.intent.action)
            activity.activityResultRegistry.dispatchResult(launch.requestCode, Activity.RESULT_CANCELED, null)
            assertTrue(called)
            assertEquals("window.fervoFileChoiceDone && window.fervoFileChoiceDone()", shadowOf(web).lastEvaluatedJavascript)
        }
    }
}
