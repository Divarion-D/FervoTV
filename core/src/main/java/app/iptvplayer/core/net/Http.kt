package app.iptvplayer.core.net

import app.iptvplayer.core.CoreException
import app.iptvplayer.core.Defaults
import app.iptvplayer.core.ErrorCode
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/** Non-2xx answer; [code] lets callers tell "access denied" from other failures. */
class HttpException(val code: Int) : IOException("HTTP $code")

fun httpGet(url: String, userAgent: String = Defaults.USER_AGENT, referer: String? = null, cancellation: Job? = null): String =
    httpStream(url, userAgent, referer, cancellation) { it.bufferedReader().readText() }

/**
 * GET and read the body. Follows redirects manually because HttpURLConnection won't cross http<->https.
 * [userAgent]: an EPG source can have its own (EPG-001).
 */
fun <T> httpStream(url: String, userAgent: String = Defaults.USER_AGENT, referer: String? = null, cancellation: Job? = null, read: (InputStream) -> T): T {
    var u = URL(url)
    repeat(Defaults.MAX_REDIRECTS) {
        val c = u.openConnection() as HttpURLConnection
        c.connectTimeout = Defaults.CONNECT_TIMEOUT_MS
        c.readTimeout = Defaults.READ_TIMEOUT_MS
        c.setRequestProperty("User-Agent", userAgent)
        referer?.takeIf { it.isNotBlank() }?.let { c.setRequestProperty("Referer", it) }
        // A plain child Job completes on parent cancellation even while its coroutine is blocked in read().
        val request = cancellation?.let { Job(it) }
        request?.invokeOnCompletion { cause -> if (cause != null) c.disconnect() }
        try {
            cancellation?.ensureActive()
            c.connect()
            cancellation?.ensureActive()
            val code = c.responseCode
            if (code in 300..399) {
                u = URL(u, c.getHeaderField("Location") ?: throw CoreException(ErrorCode.BAD_REDIRECT, code.toString()))
                return@repeat
            }
            if (code !in 200..299) throw HttpException(code)
            return c.inputStream.use { input ->
                cancellation?.ensureActive()
                read(input).also { cancellation?.ensureActive() }
            }
        } catch (e: Exception) {
            cancellation?.ensureActive()
            throw e
        } finally {
            request?.complete()
            c.disconnect()
        }
    }
    throw CoreException(ErrorCode.TOO_MANY_REDIRECTS)
}
