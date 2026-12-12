package app.iptvplayer.web

import android.content.Intent
import android.content.ActivityNotFoundException
import android.net.Uri
import android.os.Bundle
import android.os.Build
import android.view.ViewGroup
import android.webkit.*
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import app.iptvplayer.MainActivity
import app.iptvplayer.BuildConfig
import app.iptvplayer.core.Repository
import app.iptvplayer.core.db.ChannelFilter
import app.iptvplayer.core.model.Channel
import app.iptvplayer.core.model.Source
import app.iptvplayer.isTv
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

/** Host for the complete packaged website. Only the local top document receives a port. */
class DesignActivity : ComponentActivity() {
    private lateinit var web: WebView
    private val repo by lazy { Repository(applicationContext) }
    private val commands = Mutex()
    private var importing = false
    private val channels = mutableMapOf<String, Channel>()
    private var port: WebMessagePort? = null
    private var fileChoice: ValueCallback<Array<Uri>>? = null
    private var leaving = false
    private var webReleased = false
    private var backPending = false
    private val startupTimeout = Runnable { returnToCompose() }
    private val backTimeout = Runnable { backPending = false; returnToCompose() }
    private val pickFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val callback = fileChoice
        fileChoice = null
        callback?.onReceiveValue(uri?.takeIf { it.scheme == "content" }?.let { arrayOf(it) })
    }
    private val index by lazy { "$ORIGIN/index.html?host=android&mode=" + if (isTv()) "tv" else "mobile" }
    private val files by lazy {
        setOf("index.html", "styles.css", "startup.js", "app.js", "playback.js", "demo-data.js") +
            assets.list("assets").orEmpty().map { "assets/$it" }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!shouldLaunch(intent)) {
            returnToCompose()
            return
        }
        withWeb { openWeb(savedInstanceState) }
        onBackPressedDispatcher.addCallback(this) {
            if (leaving || backPending) return@addCallback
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
        web = WebView(this)
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(view: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
                fileChoice?.onReceiveValue(null)
                fileChoice = null
                if (view.url != index || params.mode != FileChooserParams.MODE_OPEN) {
                    callback.onReceiveValue(null)
                    return true
                }
                fileChoice = callback
                try {
                    pickFile.launch(arrayOf("*/*"))
                } catch (_: ActivityNotFoundException) {
                    fileChoice = null
                    callback.onReceiveValue(null)
                }
                return true
            }
        }
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, url: String) = url != index
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
                !request.isForMainFrame || request.method != "GET" || request.url.toString() != index
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse {
                val path = request.url.encodedPath.orEmpty().removePrefix("/")
                if (request.method != "GET" || request.url.scheme != "https" ||
                    request.url.encodedAuthority != Uri.parse(ORIGIN).authority || path !in files) {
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
                port?.close()
                port = null
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) returnToCompose()
            }

            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                if (request.isForMainFrame) returnToCompose()
            }

            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                returnToCompose()
                return true
            }

            override fun onPageFinished(view: WebView, url: String) = withWeb {
                if (leaving || url != index || view.url != index || port != null) return@withWeb
                val ends = view.createWebMessageChannel()
                port = ends[0]
                ends[0].setWebMessageCallback(object : WebMessagePort.WebMessageCallback() {
                    override fun onMessage(sender: WebMessagePort, message: WebMessage) {
                        if (sender !== port) return
                        val raw = message.data ?: return
                        if (raw == "fervo-design-ready-v1") {
                            web.removeCallbacks(startupTimeout)
                            return
                        }
                        if (raw.length > 8192) return
                        val request = runCatching { JSONObject(raw) }.getOrNull() ?: return
                        val id = request.opt("id") as? String ?: return
                        if (!id.matches(Regex("[0-9]{1,10}"))) return
                        lifecycleScope.launch {
                            val reply = JSONObject().put("v", 1).put("id", id)
                            try {
                                require(request.getInt("v") == 1)
                                val op = request.getString("op")
                                val value = if (op == "source.state") execute(request) else {
                                    val startsImport = op == "source.add" || op == "source.retry"
                                    check(!startsImport || !importing)
                                    if (startsImport) importing = true
                                    try {
                                        commands.withLock { execute(request) }
                                    } finally {
                                        if (startsImport) importing = false
                                    }
                                }
                                reply.put("value", value)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                reply.put("error", if (e is IllegalArgumentException) "INVALID" else "UNAVAILABLE")
                            }
                            if (sender === port) withWeb { sender.postMessage(WebMessage(reply.toString())) }
                        }
                    }
                })
                view.postWebMessage(WebMessage("fervo-design-v1", arrayOf(ends[1])), Uri.parse(ORIGIN))
            }
        }
        setContentView(web)
        web.postDelayed(startupTimeout, 15000)
        // shortcut: restore browser history only; restore SPA routes when the site exposes a state contract.
        val restored = savedInstanceState?.getBundle("web")?.let { web.restoreState(it) }
        if (restored == null) web.loadUrl(index)
        else if ((0 until restored.size).any { restored.getItemAtIndex(it).url != index }) {
            returnToCompose()
            return
        }
        web.requestFocus()
    }

    private suspend fun execute(request: JSONObject): Any = when (request.getString("op")) {
        "source.state" -> {
            // Repository.savedAt also takes the import lock; polling must not wait for the import.
            if (importing) JSONObject().put("configured", true).put("pending", false).put("loading", true) else {
                val entries = repo.sources.value.entries
                JSONObject().put("configured", entries.isNotEmpty()).put("loading", false)
                    .put("pending", entries.size == 1 && repo.savedAt(entries.first().id) == null)
            }
        }
        "source.add" -> {
            val value = request.getJSONObject("args").getString("url").trim()
            val uri = Uri.parse(value)
            require(value.length in 1..4096 && uri.scheme in setOf("http", "https") && !uri.host.isNullOrBlank())
            val source = Source.M3u(value)
            val primary = repo.sources.value.primary
            val entry = when {
                primary == null -> repo.addSource("M3U", "M3U", source)
                primary.source == source -> primary
                repo.sources.value.entries.size == 1 && primary.source is Source.M3u && repo.savedAt(primary.id) == null ->
                    repo.updateSource(primary.id, primary.name, primary.label, source)
                else -> throw IllegalArgumentException()
            }
            repo.loadSource(entry.id)
        }
        "source.retry" -> repo.loadSource(checkNotNull(repo.sources.value.primaryId))
        "catalog.channels" -> JSONArray().apply {
            val rows = repo.firstChannels(ChannelFilter(), 200)
            channels.clear()
            for (row in rows) {
                val ref = "channel-" + row.channel.id
                channels[ref] = row.channel
                put(JSONObject().put("id", ref).put("title", row.channel.name)
                    .put("number", row.number).put("category", row.channel.group).put("favorite", row.favorite))
            }
        }
        "favorite.set" -> {
            val args = request.getJSONObject("args")
            val channel = requireNotNull(channels[args.getString("id")])
            val enabled = args.get("enabled")
            require(enabled is Boolean)
            repo.setFavorite(channel, enabled)
            enabled
        }
        "app.classic" -> {
            returnToCompose()
            true
        }
        else -> throw IllegalArgumentException()
    }

    private inline fun withWeb(action: () -> Unit) {
        try {
            action()
        } catch (_: RuntimeException) {
            returnToCompose()
        } catch (_: LinkageError) {
            returnToCompose()
        }
    }

    private fun returnToCompose() {
        if (leaving || isFinishing || isDestroyed) return
        leaving = true
        releaseWeb()
        startActivity(Intent(this, MainActivity::class.java).putExtra("compose", true)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        finish()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        if (::web.isInitialized && !leaving) withWeb {
            val state = Bundle()
            if (web.saveState(state) != null) outState.putBundle("web", state)
        }
        super.onSaveInstanceState(outState)
    }

    override fun onPause() {
        if (::web.isInitialized && !leaving) withWeb { web.onPause() }
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (::web.isInitialized && !leaving) withWeb { web.onResume() }
    }

    private fun releaseWeb() {
        runCatching { fileChoice?.onReceiveValue(null) }
        fileChoice = null
        runCatching { port?.close() }
        port = null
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
        super.onDestroy()
    }

    companion object {
        private const val ORIGIN = "https://appassets.androidplatform.net"

        internal fun shouldLaunch(intent: Intent, enabled: Boolean = BuildConfig.ENABLE_WEB_UI) =
            enabled && Build.VERSION.SDK_INT >= 23 && !intent.getBooleanExtra("compose", false)
    }
}
