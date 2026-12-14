package app.iptvplayer.web

import android.net.Uri
import android.webkit.WebMessage
import android.webkit.WebMessagePort
import android.webkit.WebView
import androidx.annotation.RequiresApi

/** Keep platform MessagePort classes out of the API21–22 host's signatures. */
@RequiresApi(23)
internal object PortBridge {
    fun connect(web: WebView, origin: String, receive: (String, (String) -> Unit) -> Unit): () -> Unit {
        val ends = web.createWebMessageChannel()
        var closed = false
        ends[0].setWebMessageCallback(object : WebMessagePort.WebMessageCallback() {
            override fun onMessage(sender: WebMessagePort, message: WebMessage) {
                if (!closed) message.data?.let { receive(it) { value -> if (!closed) sender.postMessage(WebMessage(value)) } }
            }
        })
        web.postWebMessage(WebMessage("fervo-design-v1", arrayOf(ends[1])), Uri.parse(origin))
        return { closed = true; ends[0].close() }
    }
}
