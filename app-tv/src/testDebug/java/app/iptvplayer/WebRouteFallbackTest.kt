package app.iptvplayer

import android.content.Intent
import android.os.Bundle
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebSettings
import android.webkit.WebMessage
import android.webkit.WebView
import android.view.TextureView
import android.view.View
import app.iptvplayer.core.player.PlaybackEngine
import app.iptvplayer.core.player.PlaybackError
import app.iptvplayer.core.player.PlaybackState
import app.iptvplayer.core.player.PlayerSession
import app.iptvplayer.core.player.PlayItem
import kotlinx.coroutines.flow.MutableStateFlow
import app.iptvplayer.web.DesignActivity
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowWebView
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WebRouteFallbackTest {
    @Test fun visiblePlaybackOwnsScreenWakeFlag() {
        assumeTrue(BuildConfig.ENABLE_WEB_UI)
        Robolectric.buildActivity(DesignActivity::class.java).create().use { host ->
            val activity = host.get()
            val delegate = DesignActivity::class.java.getDeclaredField("session\$delegate").apply { isAccessible = true }
            val session = (delegate.get(activity) as Lazy<*>).value as PlayerSession
            val engineState = MutableStateFlow(PlaybackState())
            val engine = object : PlaybackEngine {
                override val state = engineState
                override fun play(item: PlayItem) { state.value = PlaybackState(paused = false) }
                override fun pause() { state.value = state.value.copy(paused = true) }
                override fun resume() { state.value = state.value.copy(paused = false) }
                override fun stop() { state.value = PlaybackState() }
                override fun retry() = Unit
                override fun setMuted(muted: Boolean) = Unit
                override val position = 0L
                override val duration = 0L
                override fun seekTo(ms: Long) = Unit
                override fun setVideoView(view: View?) = Unit
                override fun release() = Unit
            }
            session.reconfigure { engine }
            val surface = DesignActivity::class.java.getDeclaredField("surface").apply { isAccessible = true }.get(activity) as TextureView
            val present = DesignActivity::class.java.getDeclaredMethod("present", org.json.JSONObject::class.java).apply { isAccessible = true }
            val bounds = org.json.JSONObject().put("x", 0).put("y", 0).put("width", 1).put("height", 1)
            fun idle() = shadowOf(android.os.Looper.getMainLooper()).idle()
            session.open(PlayItem("https://synthetic.invalid/film.mp4", live = false))
            idle()
            assertFalse("Hidden playback must not keep the screen awake", surface.keepScreenOn)
            present.invoke(activity, bounds)
            assertTrue(surface.keepScreenOn)
            session.setPaused(true); idle(); assertFalse(surface.keepScreenOn)
            session.setPaused(false); idle(); assertTrue(surface.keepScreenOn)
            engineState.value = engineState.value.copy(error = PlaybackError(PlaybackError.Kind.Network, "synthetic"))
            idle(); assertFalse(surface.keepScreenOn)
            engineState.value = PlaybackState(paused = false, ended = true)
            idle(); assertFalse(surface.keepScreenOn)
            engineState.value = PlaybackState(paused = false)
            idle(); assertTrue(surface.keepScreenOn)
            present.invoke(activity, null)
            assertFalse(surface.keepScreenOn)
            session.close(); idle(); assertFalse(surface.keepScreenOn)
        }
    }

    @Test fun launcherRespectsWebBuildFlag() {
        Robolectric.buildActivity(MainActivity::class.java).create().use { host ->
            if (BuildConfig.ENABLE_WEB_UI) {
                assertEquals(DesignActivity::class.java.name, shadowOf(host.get()).nextStartedActivity.component!!.className)
                assertTrue(host.get().isFinishing)
            } else {
                assertFalse(host.get().isFinishing)
            }
            assertNull(shadowOf(host.get()).nextStartedActivity)
        }
        if (!BuildConfig.ENABLE_WEB_UI) Robolectric.buildActivity(DesignActivity::class.java).create().use { host ->
            assertComposeFallback(host.get())
        }
    }

    @Test fun packagedWebsiteMatchesWebBuildFlag() {
        val assets = RuntimeEnvironment.getApplication().assets
        assertEquals(BuildConfig.ENABLE_WEB_UI, "index.html" in assets.list("").orEmpty())
        assertEquals(BuildConfig.ENABLE_WEB_UI, assets.list("assets").orEmpty().any { it.endsWith(".mp4") })
    }

    @Test fun disabledBuildAndComposeOptOutDoNotLaunchWeb() {
        assertTrue(DesignActivity.shouldLaunch(Intent(), enabled = true))
        assertFalse(DesignActivity.shouldLaunch(Intent(), enabled = false))
        val intent = Intent().putExtra("compose", true)
        assertFalse(DesignActivity.shouldLaunch(intent, enabled = true))
        Robolectric.buildActivity(MainActivity::class.java, intent).create().use { host ->
            assertFalse(host.get().isFinishing)
            assertNull(shadowOf(host.get()).nextStartedActivity)
            host.newIntent(Intent(Intent.ACTION_MAIN))
            assertTrue(host.get().intent.getBooleanExtra("compose", false))
            host.saveInstanceState(Bundle()).recreate()
            assertNull(shadowOf(host.get()).nextStartedActivity)
        }
    }

    @Test @Config(sdk = [21, 22])
    fun oldAndroidUsesComposeWithoutCreatingWebView() {
        assertFalse(DesignActivity.shouldLaunch(Intent(), enabled = true))
        Robolectric.buildActivity(MainActivity::class.java).create().use { host ->
            assertNull(shadowOf(host.get()).nextStartedActivity)
            assertFalse(host.get().isFinishing)
        }
        Robolectric.buildActivity(DesignActivity::class.java).create().use { host ->
            assertComposeFallback(host.get())
        }
    }

    @Test @Config(shadows = [BrokenWebView::class])
    fun engineInitializationFailureReturnsToCompose() {
        assumeTrue(BuildConfig.ENABLE_WEB_UI)
        Robolectric.buildActivity(DesignActivity::class.java).create().use { host ->
            assertComposeFallback(host.get())
        }
    }

    @Test fun rendererDeathDestroysWebAndReturnsOnlyOnce() {
        assumeTrue(BuildConfig.ENABLE_WEB_UI)
        Robolectric.buildActivity(DesignActivity::class.java).setup().use { host ->
            val web = web(host.get())
            val client = shadowOf(web).webViewClient!!
            val detail = object : RenderProcessGoneDetail() {
                override fun didCrash() = true
                override fun rendererPriorityAtExit() = 0
            }
            assertTrue(client.onRenderProcessGone(web, detail))
            assertTrue(shadowOf(web).wasDestroyCalled())
            assertNull(web.parent)
            assertComposeFallback(host.get())
            client.onRenderProcessGone(web, detail)
            assertNull(shadowOf(host.get()).nextStartedActivity)
        }
    }

    @Test fun missingBridgeReturnsToComposeAfterBoundedWait() {
        assumeTrue(BuildConfig.ENABLE_WEB_UI)
        Robolectric.buildActivity(DesignActivity::class.java).setup().use { host ->
            shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofSeconds(15))
            assertComposeFallback(host.get())
        }
    }

    @Test fun backUsesSiteStackBeforeExitingAndDoesNotWaitForever() {
        assumeTrue(BuildConfig.ENABLE_WEB_UI)
        Robolectric.buildActivity(DesignActivity::class.java).setup().use { host ->
            val activity = host.get()
            val web = shadowOf(web(activity))
            activity.onBackPressedDispatcher.onBackPressed()
            assertEquals("window.fervoBack && window.fervoBack()", web.lastEvaluatedJavascript)
            web.lastEvaluatedJavascriptCallback.onReceiveValue("true")
            assertFalse(activity.isFinishing)
            activity.onBackPressedDispatcher.onBackPressed()
            web.lastEvaluatedJavascriptCallback.onReceiveValue("false")
            assertTrue(activity.isFinishing)
        }
        Robolectric.buildActivity(DesignActivity::class.java).setup().use { host ->
            host.get().onBackPressedDispatcher.onBackPressed()
            shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
            assertComposeFallback(host.get())
        }
    }

    @Test fun localOriginAndHistorySurviveRecreationAndBackground() {
        assumeTrue(BuildConfig.ENABLE_WEB_UI)
        Robolectric.buildActivity(DesignActivity::class.java).setup().use { host ->
            val first = web(host.get())
            assertTrue(first.url!!.startsWith("https://appassets.androidplatform.net/index.html?host=android&mode="))
            assertFalse(first.settings.allowFileAccess)
            assertFalse(first.settings.allowContentAccess)
            shadowOf(first).pushEntryToHistory(first.url)
            host.pause().stop()
            assertTrue(shadowOf(first).wasOnPauseCalled())
            host.start().resume()
            assertTrue(shadowOf(first).wasOnResumeCalled())
            val url = first.url
            host.recreate()
            assertEquals(url, web(host.get()).url)
            assertTrue(shadowOf(first).wasDestroyCalled())
            assertFalse(host.get().isFinishing)
        }
    }

    @Test fun foreignRestoredHistoryFallsBackToCompose() {
        assumeTrue(BuildConfig.ENABLE_WEB_UI)
        val state = Bundle()
        Robolectric.buildActivity(DesignActivity::class.java).setup().use { host ->
            shadowOf(web(host.get())).pushEntryToHistory("https://foreign.invalid/")
            host.saveInstanceState(state)
            assertNotNull(state.getBundle("web"))
        }
        Robolectric.buildActivity(DesignActivity::class.java).create(state).use { host ->
            assertComposeFallback(host.get())
        }
    }

    @Test fun portAcknowledgementWithoutDataRequestsKeepsDemoOpen() {
        assumeTrue(BuildConfig.ENABLE_WEB_UI)
        Robolectric.buildActivity(DesignActivity::class.java).setup().use { host ->
            val web = web(host.get())
            shadowOf(web).webViewClient!!.onPageFinished(web, web.url!!)
            shadowOf(web).createdPorts.single()[1].postMessage(WebMessage("fervo-design-ready-v1"))
            shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofSeconds(16))
            assertFalse(host.get().isFinishing)
            assertNull(shadowOf(host.get()).nextStartedActivity)
        }
    }

    @Test fun oldPageAcknowledgementDoesNotCancelNewPageTimeout() {
        assumeTrue(BuildConfig.ENABLE_WEB_UI)
        Robolectric.buildActivity(DesignActivity::class.java).setup().use { host ->
            val web = web(host.get())
            val client = shadowOf(web).webViewClient!!
            client.onPageFinished(web, web.url!!)
            val previous = shadowOf(web).createdPorts.single()[0]
            client.onPageStarted(web, web.url!!, null)
            client.onPageFinished(web, web.url!!)
            previous.webMessageCallback.onMessage(previous, WebMessage("fervo-design-ready-v1"))
            shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofSeconds(16))
            assertComposeFallback(host.get())
        }
    }

    private fun web(activity: DesignActivity) =
        DesignActivity::class.java.getDeclaredField("web").apply { isAccessible = true }.get(activity) as WebView

    private fun assertComposeFallback(activity: DesignActivity) {
        val intent = shadowOf(activity).nextStartedActivity
        assertNotNull("Expected a Compose fallback intent", intent)
        assertEquals(MainActivity::class.java.name, intent.component!!.className)
        assertTrue(intent.getBooleanExtra("compose", false))
        assertFalse(DesignActivity.shouldLaunch(intent, enabled = true))
        assertTrue(activity.isFinishing)
    }

    @Implements(WebView::class)
    class BrokenWebView : ShadowWebView() {
        @Implementation override fun getSettings(): WebSettings = throw IllegalStateException("No WebView provider")
    }
}
