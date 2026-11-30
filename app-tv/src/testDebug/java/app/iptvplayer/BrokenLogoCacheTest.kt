package app.iptvplayer

import android.content.Context
import app.iptvplayer.core.Defaults
import app.iptvplayer.ui.BrokenLogoCache
import coil.network.HttpException
import java.io.IOException
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BrokenLogoCacheTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val prefs get() = context.getSharedPreferences("broken_logos", Context.MODE_PRIVATE)
    private val untouched = "https://logos.example/untouched.png"

    @Before fun clear() { prefs.edit().clear().commit() }

    private fun cache() = BrokenLogoCache().apply { init(context) }

    private fun httpError(code: Int) = HttpException(
        Response.Builder().request(Request.Builder().url(untouched).build())
            .protocol(Protocol.HTTP_1_1).code(code).message("synthetic").build(),
    )

    @Test fun hostBlockEndsWithTheSessionButIndividualUrlsStayBlocked() {
        val first = cache()
        repeat(Defaults.BROKEN_LOGO_HOST_FAILS) { i ->
            first.failed("https://logos.example/$i.png", httpError(404))
        }
        assertTrue(first.isBroken(untouched))
        val next = cache()
        assertFalse(next.isBroken(untouched))
        assertTrue(next.isBroken("https://logos.example/0.png"))
        assertFalse(prefs.all.keys.any { it.startsWith("host:") })
    }

    @Test fun initializationRemovesLegacyHostBlocksAndExpiredUrlsOnly() {
        val now = System.currentTimeMillis()
        prefs.edit().putLong("host:logos.example", now)
            .putLong("https://logos.example/fresh.png", now)
            .putLong("https://logos.example/expired.png", now - Defaults.BROKEN_LOGO_RETRY_MS - 1)
            .commit()
        val current = cache()
        assertFalse(current.isBroken(untouched))
        assertTrue(current.isBroken("https://logos.example/fresh.png"))
        assertFalse(current.isBroken("https://logos.example/expired.png"))
        assertFalse(prefs.contains("host:logos.example"))
    }

    @Test fun networkAndServerErrorsDoNotBlockUrlsOrContributeToTheHostThreshold() {
        val current = cache()
        repeat(Defaults.BROKEN_LOGO_HOST_FAILS) {
            current.failed(untouched, IOException("synthetic timeout"))
            current.failed(untouched, httpError(503))
        }
        assertFalse(current.isBroken(untouched))
        repeat(Defaults.BROKEN_LOGO_HOST_FAILS - 1) { i ->
            current.failed("https://logos.example/$i.png", httpError(403))
        }
        assertFalse(current.isBroken(untouched))
        current.failed("https://logos.example/last.png", httpError(404))
        assertTrue(current.isBroken(untouched))
    }

    @Test fun aSuccessfulLogoPreventsBlockingItsWholeHost() {
        val current = cache()
        current.loaded("https://logos.example/good.png")
        repeat(Defaults.BROKEN_LOGO_HOST_FAILS + 1) { i ->
            current.failed("https://logos.example/$i.png", httpError(404))
        }
        assertFalse(current.isBroken(untouched))
        assertTrue(current.isBroken("https://logos.example/0.png"))
    }
}
