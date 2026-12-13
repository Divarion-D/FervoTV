package app.iptvplayer

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import app.iptvplayer.core.Repository
import app.iptvplayer.core.player.PlayerMemory
import app.iptvplayer.ui.AppTheme
import app.iptvplayer.ui.SettingsScreen
import app.iptvplayer.web.DesignActivity
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Requires the isolated uiTest web profile; no user package or data is touched. */
class WebSettingsUiTest {
    @get:Rule(order = 0) val fixture = BoundedDeviceRule()
    @get:Rule(order = 1) val compose = createEmptyComposeRule()

    @Test fun webWriteComposeReadRestartAndCancelFileChoice() {
        check(BuildConfig.ENABLE_WEB_UI) { "Build the isolated uiTest web profile" }
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val repo = Repository(context)
        val appearance = context.getSharedPreferences("web-settings", 0)
        val originalAppearance = appearance.all
        try {
            fun find(view: View): WebView? = if (view is WebView) view else (view as? ViewGroup)?.let { group ->
                (0 until group.childCount).firstNotNullOfOrNull { find(group.getChildAt(it)) }
            }
            fun js(activity: DesignActivity, code: String): String {
                val latch = CountDownLatch(1)
                var result = "null"
                instrumentation.runOnMainSync {
                    find(activity.window.decorView)!!.evaluateJavascript(code) { result = it; latch.countDown() }
                }
                check(latch.await(5, TimeUnit.SECONDS)) { "JS timed out" }
                return result
            }
            fun waitFor(activity: DesignActivity, code: String, reloading: Boolean = false) {
                val deadline = System.currentTimeMillis() + 20000
                while (true) {
                    // Reload can discard the old document's evaluateJavascript callback (as in WebLiveUiTest).
                    val result = try { js(activity, code) } catch (e: IllegalStateException) {
                        if (!reloading || e.message != "JS timed out") throw e
                        "false"
                    }
                    if (result == "true") return
                    check(System.currentTimeMillis() < deadline) { "Condition failed: $code" }
                    Thread.sleep(100)
                }
            }
            fun phase(name: String) = instrumentation.sendStatus(0, Bundle().apply {
                putString("stream", "SETTINGS_PHONE: $name PASS\n")
            })
            fun openWeb() = ActivityScenario.launch<DesignActivity>(Intent(context, DesignActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            openWeb().use { scenario ->
                lateinit var activity: DesignActivity
                scenario.onActivity { activity = it }
                waitFor(activity, "FervoData.connected && !!document.getElementById('nav-settings')")
                js(activity, "document.getElementById('nav-channels').click(); document.getElementById('nav-settings').click(); document.getElementById('settings-tab-playback').click(); document.getElementById('setting-playerVolume').click(); document.getElementById('settings-option-4').click()")
                waitFor(activity, "FervoData.settings.values.playerVolume === 40 && document.getElementById('overlay').hidden")
                assertEquals(40, Repository(context).settings.playerVolume)
                phase("web-write")
            }
            // Start Compose after closing the singleTask WebView host, which may clear its task.
            ActivityScenario.launch(ComponentActivity::class.java).use { native ->
                native.onActivity { activity ->
                    activity.setContent {
                        AppTheme {
                            SettingsScreen(repo.settings, "", "", "", false, { repo.settings = it }, {}, {},
                                "", false, false, null, {}, {}, {}, {}, {}, PlayerMemory(context), {})
                        }
                    }
                }
                compose.onNodeWithText(context.getString(R.string.settings_player)).performScrollTo().performClick()
                compose.onNodeWithText("40%").performScrollTo().assertIsDisplayed()
                phase("Compose-read")
            }
            openWeb().use { scenario ->
                lateinit var activity: DesignActivity
                scenario.onActivity { activity = it }
                waitFor(activity, "!!document.getElementById('nav-settings') && FervoData.settings.values.playerVolume === 40")
                phase("Activity-restart")
                instrumentation.runOnMainSync {
                    find(activity.window.decorView)!!.evaluateJavascript("document.getElementById('nav-channels').click(); document.getElementById('nav-settings').click(); document.getElementById('settings-tab-sources').click(); document.getElementById('open-demo').click()", null)
                }
                waitFor(activity, "!FervoData.connected && !!document.getElementById('nav-settings')", reloading = true)
                phase("demo-reload")
                js(activity, "document.getElementById('nav-channels').click(); document.getElementById('nav-settings').click(); document.getElementById('settings-tab-sources').click(); document.getElementById('setting-source-m3u').click(); document.getElementById('playlist-file').click(); document.getElementById('playlist-browse').focus()")
                instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_ENTER)
                val choice = DesignActivity::class.java.getDeclaredField("fileChoice").apply { isAccessible = true }
                val deadline = System.currentTimeMillis() + 10000
                while (choice.get(activity) == null) {
                    check(System.currentTimeMillis() < deadline) { "File chooser did not open" }
                    Thread.sleep(100)
                }
                while (true) {
                    val root = instrumentation.uiAutomation.rootInActiveWindow
                    val activePackage = root?.packageName?.toString()
                    root?.recycle()
                    var hostFocused = true
                    instrumentation.runOnMainSync { hostFocused = find(activity.window.decorView)!!.hasWindowFocus() }
                    if (activePackage != null && activePackage != context.packageName &&
                        activePackage != instrumentation.context.packageName && !hostFocused) {
                        phase("file-picker-open ($activePackage)")
                        break
                    }
                    check(System.currentTimeMillis() < deadline) { "System file picker did not become active: $activePackage" }
                    Thread.sleep(100)
                }
                assertTrue(instrumentation.uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK))
                val cancelledBy = System.currentTimeMillis() + 10000
                while (true) {
                    var cancelled = false
                    instrumentation.runOnMainSync {
                        val web = find(activity.window.decorView)!!
                        cancelled = choice.get(activity) == null && web.hasWindowFocus() && web.hasFocus()
                    }
                    if (cancelled) break
                    check(System.currentTimeMillis() < cancelledBy) { "File chooser cancellation or WebView focus is still pending" }
                    Thread.sleep(100)
                }
                waitFor(activity, "document.activeElement.id === 'playlist-browse'")
                assertNull(choice.get(activity))
                assertEquals(40, Repository(context).settings.playerVolume)
                phase("cancel-file-focus")
            }
        } finally {
            appearance.edit().clear().apply {
                for ((key, value) in originalAppearance) when (value) {
                    is String -> putString(key, value)
                    is Boolean -> putBoolean(key, value)
                    is Int -> putInt(key, value)
                }
            }.commit()
        }
    }
}
