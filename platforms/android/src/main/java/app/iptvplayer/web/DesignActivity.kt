package app.iptvplayer.web

import android.content.Intent
import android.content.ActivityNotFoundException
import android.net.Uri
import android.os.Bundle
import android.os.Build
import android.content.res.Configuration
import android.os.SystemClock
import android.view.ViewGroup
import android.view.TextureView
import android.view.View
import android.view.KeyEvent
import android.widget.FrameLayout
import android.graphics.Color
import android.graphics.Matrix
import app.iptvplayer.core.player.ExoEngine
import app.iptvplayer.core.player.PlayerSession
import app.iptvplayer.core.player.WatchTimer
import app.iptvplayer.webapi.WebApi
import app.iptvplayer.webapi.live.LivePlayer
import kotlin.math.roundToInt
import android.webkit.*
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.iptvplayer.R
import app.iptvplayer.applyTvModeIntent
import app.iptvplayer.inLanguage
import app.iptvplayer.platformLanguage
import app.iptvplayer.core.Repository
import app.iptvplayer.webapi.sources.SourceOperations
import app.iptvplayer.webapi.settings.SettingsOperations
import app.iptvplayer.core.player.PlaybackConfig
import app.iptvplayer.isTv
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import org.json.JSONObject

/** Host for the complete packaged website. Only the local top document receives a port. */
open class DesignActivity : ComponentActivity() {
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val key = when (event.keyCode) {
            KeyEvent.KEYCODE_CHANNEL_UP -> "ChannelUp"
            KeyEvent.KEYCODE_CHANNEL_DOWN -> "ChannelDown"
            KeyEvent.KEYCODE_PAGE_UP -> "PageUp"
            KeyEvent.KEYCODE_PAGE_DOWN -> "PageDown"
            KeyEvent.KEYCODE_MEDIA_NEXT -> "MediaTrackNext"
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> "MediaTrackPrevious"
            KeyEvent.KEYCODE_LAST_CHANNEL -> "LastChannel"
            else -> null
        }
        val paging = key in setOf("ChannelUp", "ChannelDown", "PageUp", "PageDown")
        if (key != null && !leaving && !webReleased && ::web.isInitialized &&
            (bounds?.optDouble("height", 0.0) == 1.0 || (paging && isTv()))) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) withWeb {
                web.evaluateJavascript("window.fervoPlayerKey && window.fervoPlayerKey(${JSONObject.quote(key)})", null)
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        platformLanguage(this)?.let { if (it != repo.settings.language) repo.settings = repo.settings.copy(language = it) }
        if (::web.isInitialized && !webReleased) web.evaluateJavascript("window.fervoRefreshLanguage && window.fervoRefreshLanguage()", null)
    }
    private lateinit var web: WebView
    private val repo by lazy { Repository(applicationContext) }
    private val sourceApi by lazy { SourceOperations(repo) }
    private val settingsApi by lazy { SettingsOperations(this, repo, changed = { volumeChanged ->
        if (volumeChanged) session.reconfigure(::newEngine)
        present(bounds)
    }, settingsFile = { settingsFile.action(it) }) }
    private fun newEngine() = ExoEngine(this, PlaybackConfig(defaultVolume = repo.settings.playerVolume), window = window)
    private val session by lazy { PlayerSession(repo.playerMemory, ::newEngine) }
    private var api: WebApi? = null
    private var nativePlayer: LivePlayer? = null
    private lateinit var frame: FrameLayout
    private lateinit var surface: TextureView
    private var subtitles: View? = null
    private var bounds: JSONObject? = null

    private fun present(value: JSONObject?) {
        bounds = value
        surface.visibility = if (value == null) View.GONE else View.VISIBLE
        val state = session.state.value
        surface.keepScreenOn = value != null && session.currentItem.value != null && !state.paused && !state.ended && state.error == null
        subtitles?.visibility = surface.visibility
        if (value == null || frame.width == 0 || frame.height == 0) return
        val width = (value.getDouble("width") * frame.width).roundToInt().coerceAtLeast(1)
        val height = (value.getDouble("height") * frame.height).roundToInt().coerceAtLeast(1)
        val aspect = session.state.value.aspect.takeIf { it.isFinite() && it > 0 } ?: (16f / 9)
        val fill = settingsApi.cover
        val w = if (fill) width else minOf(width, (height * aspect).roundToInt()).coerceAtLeast(1)
        val h = if (fill) height else minOf(height, (w / aspect).roundToInt()).coerceAtLeast(1)
        surface.setTransform(Matrix().apply {
            if (fill) setScale(maxOf(1f, aspect * h / w), maxOf(1f, w / (aspect * h)), w / 2f, h / 2f)
        })
        val params = FrameLayout.LayoutParams(w, h).apply {
            leftMargin = (value.getDouble("x") * frame.width).roundToInt() + (width - w) / 2
            topMargin = (value.getDouble("y") * frame.height).roundToInt() + (height - h) / 2
        }
        subtitles?.layoutParams = FrameLayout.LayoutParams(params)
        val old = surface.layoutParams as? FrameLayout.LayoutParams
        if (old == null || old.width != w || old.height != h || old.leftMargin != params.leftMargin || old.topMargin != params.topMargin) surface.layoutParams = params
        val color = value.optString("background")
        if (color.matches(Regex("#[0-9a-fA-F]{6}"))) frame.setBackgroundColor(Color.parseColor(color))
    }
    private var send: ((String) -> Unit)? = null
    private var disconnect: (() -> Unit)? = null
    private var document = 0
    private var bridgeStarted = false
    private val settingsFile = SettingsFile(this, { repo }, ::restoreFileFocus) {
        app.iptvplayer.applyLanguage(this, repo.settings.language)
        recreate()
    }
    private var fileChoice: ValueCallback<Array<Uri>>? = null
    private var leaving = false
    private var webReleased = false
    private var backPending = false
    private val startupTimeout = Runnable { showFailure(R.string.web_start_timeout) }
    private val backTimeout = Runnable { backPending = false; showFailure(R.string.web_back_timeout) }
    private val pickFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val callback = fileChoice
        fileChoice = null
        callback?.onReceiveValue(uri?.takeIf { it.scheme == "content" }?.let { arrayOf(it) })
        restoreFileFocus()
    }
    private fun restoreFileFocus() {
        if (::web.isInitialized && !leaving && !webReleased) withWeb {
            web.requestFocus()
            web.evaluateJavascript("window.fervoFileChoiceDone && window.fervoFileChoiceDone()", null)
        }
    }
    private val index by lazy { "$ORIGIN/index.html?host=android&mode=" + if (isTv()) "tv" else "mobile" }
    private val files by lazy {
        setOf("index.html", "styles.css", "locales.js", "i18n.js", "startup.js", "app.js", "playback.js", "data.js", "api/contract.js", "api/client.js", "api/live.js", "api/sources.js", "api/library.js", "api/guide.js", "api/discovery.js", "api/settings.js") +
            assets.list("assets").orEmpty().map { "assets/$it" }
    }

    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(if (Build.VERSION.SDK_INT >= 33) base else base.inLanguage(Repository(base).settings.language))
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (applyTvModeIntent(intent)) recreate()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app.iptvplayer.core.player.CrashLogger.install(applicationContext)
        platformLanguage(this)?.let { if (it != repo.settings.language) repo.settings = repo.settings.copy(language = it) }
        applyTvModeIntent(intent)
        withWeb { openWeb(savedInstanceState) }
        trackWatchHistory()
        onBackPressedDispatcher.addCallback(this) {
            if (leaving) { finish(); return@addCallback }
            if (backPending) return@addCallback
            backPending = true
            web.postDelayed(backTimeout, 1000)
            withWeb {
                web.evaluateJavascript("window.fervoBack && window.fervoBack()") {
                    web.removeCallbacks(backTimeout)
                    backPending = false
                    if (!leaving && it != "true") finish()
                }
            }
        }
    }

    private fun openWeb(savedInstanceState: Bundle?) {
        frame = FrameLayout(this).also { it.setBackgroundColor(Color.rgb(31, 27, 24)) }
        surface = TextureView(this).also { it.visibility = View.GONE }
        frame.addView(surface)
        session.setVideoView(surface)
        subtitles = session.createSubtitleView(this)?.also {
            frame.addView(it, FrameLayout.LayoutParams(-1, -1))
            session.setSubtitleView(it)
        }
        web = WebView(this)
        web.setBackgroundColor(Color.TRANSPARENT)
        lifecycleScope.launch { session.state.collect { present(bounds); nativePlayer?.publish() } }
        frame.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> present(bounds) }
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
        }
        if (Build.VERSION.SDK_INT < 23) {
            if (!LegacyBridge.supported()) {
                showFailure(R.string.web_update_required)
                return
            }
            disconnect = LegacyBridge.install(web, ORIGIN, { index }, { document }) { raw, reply -> receive(raw, document, reply) }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(view: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
                fileChoice?.onReceiveValue(null)
                fileChoice = null
                if (view.url != index || params.mode != FileChooserParams.MODE_OPEN) {
                    callback.onReceiveValue(null)
                    restoreFileFocus()
                    return true
                }
                fileChoice = callback
                try {
                    pickFile.launch(arrayOf("*/*"))
                } catch (_: ActivityNotFoundException) {
                    fileChoice = null
                    callback.onReceiveValue(null)
                    restoreFileFocus()
                }
                return true
            }
        }
        web.webViewClient = when {
            Build.VERSION.SDK_INT >= 26 -> RendererClient()
            Build.VERSION.SDK_INT >= 23 -> ErrorClient()
            else -> HostClient()
        }

        frame.addView(web, FrameLayout.LayoutParams(-1, -1))
        setContentView(frame)
        web.postDelayed(startupTimeout, 15000)
        // shortcut: restore browser history only; restore SPA routes when the site exposes a state contract.
        val restored = savedInstanceState?.getBundle("web")?.let { web.restoreState(it) }
        if (restored == null) web.loadUrl(index)
        else if ((0 until restored.size).any { restored.getItemAtIndex(it).url != index }) {
            showFailure(R.string.web_load_failed)
            return
        }
        web.requestFocus()
    }

    private open inner class HostClient : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, url: String) = url != index
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
            !request.isForMainFrame || request.method != "GET" || request.url.toString() != index
        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse {
            val path = request.url.encodedPath.orEmpty().removePrefix("/")
            if (request.method == "GET" && request.url.scheme == "https" &&
                request.url.encodedAuthority == Uri.parse(ORIGIN).authority && path.startsWith("live-logo/")) {
                val image = api?.logo(path.removePrefix("live-logo/"))
                return WebResourceResponse("image/png", null, if (image == null) 404 else 200,
                    if (image == null) "Missing" else "OK", emptyMap(), image?.inputStream())
            }
            if (request.method != "GET" || request.url.scheme != "https" ||
                request.url.encodedAuthority != Uri.parse(ORIGIN).authority || (path !in files || (path == "index.html" && !request.isForMainFrame))) {
                return WebResourceResponse("text/plain", "utf-8", 403, "Denied", emptyMap(), null)
            }
            val mime = when (path.substringAfterLast('.')) {
                "html" -> "text/html"
                "js" -> "application/javascript"
                "css" -> "text/css"
                "svg" -> "image/svg+xml"
                "jpg" -> "image/jpeg"
                "woff" -> "font/woff"
                "mp4" -> "video/mp4"
                "vtt" -> "text/vtt"
                else -> "text/plain"
            }
            val stream = try { assets.open(path) } catch (_: java.io.IOException) {
                return WebResourceResponse("text/plain", "utf-8", 404, "Missing", emptyMap(), null)
            }
            return WebResourceResponse(mime, null, 200, "OK", mapOf("Content-Security-Policy" to
                "default-src 'self'; style-src 'self' 'unsafe-inline'; frame-src 'none'; object-src 'none'; base-uri 'none'; form-action 'none'"), stream)
        }

        override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) = withWeb {
            view.removeCallbacks(startupTimeout)
            view.postDelayed(startupTimeout, 15000)
            fileChoice?.onReceiveValue(null)
            fileChoice = null
            document++
            bridgeStarted = false
            send = null
            if (Build.VERSION.SDK_INT >= 23) { disconnect?.invoke(); disconnect = null }
            session.close()
            present(null)
            val adapter = LivePlayer(session, ::present,
                libraryItem = { api?.libraryPlayItem(it) },
                savePosition = { ref, position, duration -> api?.saveLibraryPlayback(ref, position, duration); Unit },
                emit = { event -> send?.invoke(event) })
            nativePlayer = adapter
            api = WebApi(repo, session, extensions = { resolve -> adapter.operations(resolve) + settingsApi.operations })
        }

        @Suppress("DEPRECATION")
        override fun onReceivedError(view: WebView, code: Int, description: String?, failingUrl: String?) {
            if (failingUrl == index) showFailure(R.string.web_load_failed)
        }

        override fun onPageFinished(view: WebView, url: String) = withWeb {
            if (leaving || url != index || view.url != index || bridgeStarted) return@withWeb
            bridgeStarted = true
            val generation = document
            if (Build.VERSION.SDK_INT >= 23) {
                disconnect = PortBridge.connect(view, ORIGIN) { raw, reply -> receive(raw, generation, reply) }
            } else {
                view.evaluateJavascript("window.fervoConnectNative && window.fervoConnectNative($generation)", null)
            }
        }
    }

    @androidx.annotation.RequiresApi(23)
    private open inner class ErrorClient : HostClient() {
        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (request.isForMainFrame) showFailure(R.string.web_load_failed)
        }
        override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
            if (request.isForMainFrame) showFailure(R.string.web_load_failed)
        }
    }

    @androidx.annotation.RequiresApi(26)
    private inner class RendererClient : ErrorClient() {
        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            showFailure(R.string.web_load_failed)
            return true
        }
    }

    private fun receive(raw: String, generation: Int, reply: (String) -> Unit) {
        if (leaving || generation != document || web.url != index) return
        send = { value -> if (!leaving && generation == document && web.url == index) withWeb { reply(value) } }
        if (raw == "fervo-design-ready-v1") {
            web.removeCallbacks(startupTimeout)
            return
        }
        if (raw.length > 8192) return
        val request = runCatching { JSONObject(raw) }.getOrNull() ?: return
        val id = request.opt("id") as? String ?: return
        if (!id.matches(Regex("[0-9]{1,10}"))) return
        lifecycleScope.launch {
            val response = if (request.optString("op") !in sourceApi.operations) api?.reply(raw) else {
                val result = JSONObject().put("v", 1).put("id", id)
                try {
                    require(request.getInt("v") == 1)
                    result.put("value", sourceApi.operations.getValue(request.getString("op"))(request.getJSONObject("args")))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    result.put("error", if (e is IllegalArgumentException) "INVALID" else "UNAVAILABLE")
                }
                result.toString()
            }
            if (response != null && !leaving && generation == document) send?.invoke(response)
        }
    }

    private inline fun withWeb(action: () -> Unit) {
        try {
            action()
        } catch (_: RuntimeException) {
            showFailure(R.string.web_load_failed)
        } catch (_: LinkageError) {
            showFailure(R.string.web_load_failed)
        }
    }

    private fun showFailure(message: Int) {
        if (leaving || isFinishing || isDestroyed) return
        leaving = true
        releaseWeb()
        session.close()
        val localized = inLanguage(platformLanguage(this) ?: repo.settings.language)
        val layout = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER
            setPadding(32, 32, 32, 32)
        }
        layout.addView(android.widget.TextView(this).apply { text = localized.getString(message) })
        layout.addView(android.widget.Button(this).apply {
            id = R.id.web_retry
            text = localized.getString(R.string.retry)
            setOnClickListener { recreate() }
        })
        layout.addView(android.widget.Button(this).apply {
            text = localized.getString(R.string.hint_exit)
            setOnClickListener { finish() }
        })
        setContentView(layout)
        layout.findViewById<View>(R.id.web_retry).requestFocus()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        if (::web.isInitialized && !leaving) withWeb {
            val state = Bundle()
            if (web.saveState(state) != null) outState.putBundle("web", state)
        }
        super.onSaveInstanceState(outState)
    }

    private fun trackWatchHistory() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                val timer = WatchTimer()
                while (true) {
                    val state = session.state.value
                    val item = session.currentItem.value
                    val key = item?.takeIf { it.live && !state.paused && !state.ended && state.error == null }?.key
                    timer.update(key, SystemClock.elapsedRealtime())?.let { repo.watched(it) }
                    delay(1_000)
                }
            }
        }
    }

    override fun onPause() {
        lifecycleScope.launch { runCatching { nativePlayer?.save() } }
        if (::web.isInitialized && !leaving) withWeb { web.onPause() }
        if (Build.VERSION.SDK_INT < 26 || !isInPictureInPictureMode) session.background()
        super.onPause()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT >= 26 && !leaving && bounds?.optDouble("height") == 1.0 &&
            session.currentItem.value != null && session.state.value.videoEnabled &&
            packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
            runCatching { enterPictureInPictureMode(android.app.PictureInPictureParams.Builder()
                .setAspectRatio(android.util.Rational(16, 9)).build()) }
        }
    }

    override fun onPictureInPictureModeChanged(inPictureInPicture: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(inPictureInPicture, newConfig)
        if (::web.isInitialized && !webReleased) web.visibility = if (inPictureInPicture) View.INVISIBLE else View.VISIBLE
        if (!inPictureInPicture && !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) session.background()
    }

    override fun onResume() {
        super.onResume()
        session.foreground()
        if (::web.isInitialized && !leaving) withWeb { web.onResume() }
    }

    private fun releaseWeb() {
        runCatching { fileChoice?.onReceiveValue(null) }
        fileChoice = null
        document++
        send = null
        runCatching { disconnect?.invoke() }
        disconnect = null
        if (::web.isInitialized && !webReleased) {
            webReleased = true
            web.removeCallbacks(startupTimeout)
            web.removeCallbacks(backTimeout)
            (web.parent as? ViewGroup)?.removeView(web)
            runCatching { web.destroy() }
        }
    }

    override fun onDestroy() {
        releaseWeb()
        session.release()
        super.onDestroy()
    }

    companion object {
        private const val ORIGIN = "https://appassets.androidplatform.net"

    }
}
