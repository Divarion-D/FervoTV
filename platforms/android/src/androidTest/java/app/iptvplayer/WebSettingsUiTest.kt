package app.iptvplayer

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import app.iptvplayer.core.Repository
import app.iptvplayer.core.player.PlayerMemory
import app.iptvplayer.web.DesignActivity
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Requires the isolated uiTest web profile; no user package or data is touched. */
class WebSettingsUiTest {
    @get:Rule(order = 0) val fixture = BoundedDeviceRule()

    @Test fun webWriteRestartAndCancelFileChoice() {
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
            openWeb().use { scenario ->
                lateinit var activity: DesignActivity
                scenario.onActivity { activity = it }
                waitFor(activity, "!!document.getElementById('nav-settings') && FervoData.settings.values.playerVolume === 40")
                phase("Activity-restart")
                js(activity, "document.getElementById('nav-channels').click(); document.getElementById('nav-settings').click(); document.getElementById('settings-tab-sources').click(); window.__a2FileChoiceCount=0; var choiceDone=window.fervoFileChoiceDone; window.fervoFileChoiceDone=function(){window.__a2FileChoiceCount++; return choiceDone.apply(this, arguments);}")
                repeat(2) { attempt ->
                    js(activity, "document.getElementById('settings-source-file').focus()")
                    instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_ENTER)
                    val settingsFile = DesignActivity::class.java.getDeclaredField("settingsFile").apply { isAccessible = true }.get(activity)
                    val choice = settingsFile.javaClass.getDeclaredField("busy").apply { isAccessible = true }
                    val deadline = System.currentTimeMillis() + 10000
                    while (!choice.getBoolean(settingsFile)) {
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
                            phase("file-picker-open-${attempt + 1} ($activePackage)")
                            break
                        }
                        check(System.currentTimeMillis() < deadline) { "System file picker did not become active: $activePackage" }
                        Thread.sleep(100)
                    }
                    js(activity, "document.activeElement.blur()")
                    assertTrue(instrumentation.uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK))
                    val cancelledBy = System.currentTimeMillis() + 10000
                    while (true) {
                        var cancelled = false
                        instrumentation.runOnMainSync {
                            val web = find(activity.window.decorView)!!
                            cancelled = !choice.getBoolean(settingsFile) && web.hasWindowFocus() && web.hasFocus()
                        }
                        if (cancelled) break
                        check(System.currentTimeMillis() < cancelledBy) { "File chooser cancellation or WebView focus is still pending" }
                        Thread.sleep(100)
                    }
                    waitFor(activity, "document.activeElement.id === 'settings-source-file' && window.__a2FileChoiceCount === ${attempt + 1}")
                    assertFalse(choice.getBoolean(settingsFile))
                    assertEquals(40, Repository(context).settings.playerVolume)
                    phase("cancel-native-callback-focus-${attempt + 1}")
                }
                phase("next-file-action-after-cancel")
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
