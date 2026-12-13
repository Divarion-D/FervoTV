package app.iptvplayer.pilot

import android.app.Activity
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.SurfaceView
import android.view.WindowManager
import android.webkit.WebMessage
import android.webkit.WebMessagePort
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import app.iptvplayer.core.Repository
import app.iptvplayer.core.player.ExoEngine
import app.iptvplayer.core.player.PlayerSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.json.JSONObject
import kotlin.math.roundToInt

class PilotActivity : Activity() {
    private val ui = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private val repo by lazy { Repository(applicationContext) }
    private val session by lazy { PlayerSession(repo.playerMemory) { ExoEngine(this, window = window) } }
    private val api by lazy { PilotApi(repo, session, ::present) }
    private lateinit var frame: FrameLayout
    private lateinit var surface: SurfaceView
    private lateinit var web: WebView
    private var port: WebMessagePort? = null
    private var full = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        frame = FrameLayout(this).also { it.setBackgroundColor(Color.BLACK) }
        surface = SurfaceView(this)
        frame.addView(surface)
        session.setVideoView(surface)
        web = WebView(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            settings.javaScriptEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            webViewClient = LocalPage()
        }
        frame.addView(web)
        setContentView(frame)
        frame.addOnLayoutChangeListener { _, l, t, r, b, oldL, oldT, oldR, oldB ->
            if (r-l != oldR-oldL || b-t != oldB-oldT) resize()
        }
        ui.launch { session.state.map { it.aspect }.distinctUntilChanged().collect { resize() } }
        web.loadUrl(INDEX)
        web.requestFocus()
    }

    private fun present(fullscreen: Boolean) {
        full = fullscreen
        resize()
    }

    private fun resize() {
        if (frame.width == 0 || frame.height == 0) return
        val available = if (full) frame.height else (frame.height * 0.4f).roundToInt()
        val aspect = session.state.value.aspect.takeIf { it.isFinite() && it > 0 } ?: (16f/9)
        val width = minOf(frame.width, (available * aspect).roundToInt()).coerceAtLeast(1)
        val height = minOf(available, (width / aspect).roundToInt()).coerceAtLeast(1)
        surface.layoutParams = FrameLayout.LayoutParams(width, height, Gravity.TOP or Gravity.CENTER_HORIZONTAL)
            .apply { topMargin = (available - height) / 2 }
    }

    private inner class LocalPage : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, url: String) = true
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true

        override fun shouldInterceptRequest(view: WebView, req: WebResourceRequest): WebResourceResponse {
            val url = req.url
            val path = url.encodedPath
            val mime = FILES[path]
            if (req.method == "GET" && url.scheme == "https" && url.encodedAuthority == ORIGIN.authority &&
                url.query == null && mime != null) {
                return WebResourceResponse(mime, "utf-8", assets.open(checkNotNull(path).drop(1)))
            }
            return WebResourceResponse("text/plain", "utf-8", 403, "Denied", emptyMap(), "".byteInputStream())
        }

        override fun onPageFinished(view: WebView, url: String) {
            if (url != INDEX || view.url != INDEX || port != null) return
            val ends = view.createWebMessageChannel()
            port = ends[0]
            ends[0].setWebMessageCallback(object : WebMessagePort.WebMessageCallback() {
                override fun onMessage(sender: WebMessagePort, message: WebMessage) {
                    val raw = message.data ?: return
                    if (raw.length > 1024) return
                    val request = runCatching { JSONObject(raw) }.getOrNull() ?: return
                    val id = request.opt("id") as? String ?: return
                    if (!REQUEST_ID.matches(id)) return
                    ui.launch {
                        val response = api.reply(request, id)
                        if (port === sender) sender.postMessage(WebMessage(response.toString()))
                    }
                }
            })
            view.postWebMessage(WebMessage("fervo-pilot-v1", arrayOf(ends[1])), ORIGIN)
        }
    }

    @Deprecated("Isolated pilot uses Activity Back on API 23+")
    override fun onBackPressed() {
        web.evaluateJavascript("window.pilotBack && window.pilotBack()") {
            if (it != "true") finish()
        }
    }

    override fun onPause() {
        ui.launch {
            try {
                api.saveOnBackground()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                android.util.Log.w(PilotApi.TAG, "background checkpoint failed")
            }
        }
        session.background()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        session.foreground()
    }

    override fun onDestroy() {
        ui.cancel()
        port?.close()
        port = null
        session.release()
        frame.removeView(web)
        web.destroy()
        super.onDestroy()
    }

    private companion object {
        val ORIGIN: Uri = Uri.parse("https://appassets.androidplatform.net")
        const val INDEX = "https://appassets.androidplatform.net/index.html"
        val FILES = mapOf("/index.html" to "text/html", "/ui.js" to "application/javascript",
            "/bridge.js" to "application/javascript", "/style.css" to "text/css")
        val REQUEST_ID = Regex("[0-9]{1,10}")
    }
}
