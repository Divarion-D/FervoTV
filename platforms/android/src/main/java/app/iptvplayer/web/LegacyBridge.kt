package app.iptvplayer.web

import android.webkit.WebView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONObject

/** Provider-backed messaging works on API21–22 without an all-frame JavaScript interface. */
internal object LegacyBridge {
    fun supported() = WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)

    fun accepts(origin: String, mainFrame: Boolean, url: String?, index: String, token: Int, document: Int) =
        origin == "https://appassets.androidplatform.net" && mainFrame && url == index && token == document

    fun install(web: WebView, origin: String, index: () -> String, document: () -> Int,
                receive: (String, (String) -> Unit) -> Unit): () -> Unit {
        WebViewCompat.addWebMessageListener(web, "FervoNative", setOf(origin)) { view, message, source, mainFrame, reply ->
            if (message.type != androidx.webkit.WebMessageCompat.TYPE_STRING) return@addWebMessageListener
            val raw = message.data ?: return@addWebMessageListener
            if (raw.length > 8192 * 2 + 64) return@addWebMessageListener
            val envelope = runCatching { JSONObject(raw) }.getOrNull() ?: return@addWebMessageListener
            if (!accepts(source.toString(), mainFrame, view.url, index(), envelope.optInt("document", -1), document())) return@addWebMessageListener
            (envelope.opt("data") as? String)?.let { receive(it, reply::postMessage) }
        }
        return { WebViewCompat.removeWebMessageListener(web, "FervoNative") }
    }
}
