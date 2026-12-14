package app.iptvplayer

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import app.iptvplayer.core.Repository
import app.iptvplayer.web.DesignActivity
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.ServerSocket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** UI-022 acceptance on a phone, also runnable with expectedMode=phone-forced-tv. */
class WebLocalizationUiTest {
    @get:Rule val fixture = BoundedDeviceRule()

    @Test fun regionalLanguageKeepsRegistrySpelling() {
        val languages = listOf("", "pt", "pt-br", "zh-hant", "ru", "en")
        val canonical = java.util.Locale.forLanguageTag("pt-br").toLanguageTag()
        assertEquals("pt-BR", canonical)
        assertEquals("pt-br", languageFromRegistry(canonical, languages))
        assertEquals("zh-hant", languageFromRegistry("zh-Hant", languages))
        assertEquals("pt", languageFromRegistry("PT-PT", languages))
        assertEquals("ru", languageFromRegistry("ru-RU", languages))
        assertEquals("en", languageFromRegistry("en", languages))
        assertEquals("", languageFromRegistry("", languages))
        assertEquals("", languageFromRegistry("fr-FR", languages))
    }

    @Test fun homeEnglishSettingsRussianAndRestart() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val repo = Repository(context)
        val oldPlatform = platformLanguage(context)
        val server = ServerSocket(0)
        val serving = thread(name = "localization-fixture") {
            try {
                while (!server.isClosed) server.accept().use { socket ->
                    socket.soTimeout = 5000
                    val reader = socket.getInputStream().bufferedReader()
                    while (!reader.readLine().isNullOrEmpty()) { /* Consume request headers. */ }
                    val body = "#EXTM3U\n#EXTINF:-1,Название из IPTV\nhttps://media.invalid/localization.m3u8\n".toByteArray()
                    socket.getOutputStream().apply {
                        write("HTTP/1.1 200 OK\r\nContent-Type: audio/x-mpegurl; charset=utf-8\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
                        write(body)
                    }
                }
            } catch (_: java.net.SocketException) { check(server.isClosed) }
        }
        fun find(view: View): WebView? = if (view is WebView) view else (view as? ViewGroup)?.let { group ->
            (0 until group.childCount).firstNotNullOfOrNull { find(group.getChildAt(it)) }
        }
        fun js(activity: DesignActivity, code: String): String {
            val latch = CountDownLatch(1)
            var value = "null"
            instrumentation.runOnMainSync {
                find(activity.window.decorView)!!.evaluateJavascript(code) { value = it; latch.countDown() }
            }
            check(latch.await(5, TimeUnit.SECONDS)) { "JS timed out" }
            return value
        }
        fun waitFor(activity: DesignActivity, code: String, reloading: Boolean = false) {
            val deadline = System.currentTimeMillis() + 20000
            while (true) {
                val result = try { js(activity, code) } catch (error: IllegalStateException) {
                    if (!reloading || error.message != "JS timed out") throw error
                    "false"
                }
                if (result == "true") return
                check(System.currentTimeMillis() < deadline) {
                    "Condition failed: $code; " + js(activity, "JSON.stringify({url:location.href,language:window.FervoI18n&&FervoI18n.selection(),nav:!!document.getElementById('nav-settings'),overlay:document.getElementById('overlay').textContent,notice:document.getElementById('notice').textContent})")
                }
                Thread.sleep(100)
            }
        }
        fun phase(name: String) = instrumentation.sendStatus(0, Bundle().apply {
            putString("stream", "LOCALIZATION_PHONE (${if (fixture.tv) "forced-TV" else "touch"}): $name PASS\n")
        })
        fun open() = ActivityScenario.launch<DesignActivity>(Intent(context, DesignActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try {
            repo.source = null
            repo.settings = repo.settings.copy(language = "ru", autoLogos = false, preview = false)
            instrumentation.runOnMainSync { applyLanguage(context, "ru") }
            open().use { scenario ->
                lateinit var activity: DesignActivity
                scenario.onActivity { activity = it }
                waitFor(activity, "!!document.getElementById('nav-settings')")
                val savedNavigation = js(activity, "localStorage.getItem('fervo-tv.playlist.navigation')")
                try {
                    js(activity, "localStorage.removeItem('fervo-tv.playlist.navigation'); window.__f88Reload=true; history.replaceState(null,''); location.reload()")
                    waitFor(activity, "!window.__f88Reload && !!document.querySelector('.screen-home') && FervoI18n.selection() === 'ru'", reloading = true)
                    assertEquals("true", js(activity, "!document.getElementById('setup') && !document.getElementById('startup-language') && document.getElementById('main').textContent.includes('Настройки → Источники')"))
                    phase("empty-Home")
                    js(activity, "document.getElementById('nav-settings').click(); document.getElementById('settings-tab-sources').click(); document.getElementById('settings-source-file').focus()")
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
                            phase("file-picker-open ($activePackage)")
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
                    waitFor(activity, "document.activeElement.id === 'settings-source-file'")
                    assertFalse(choice.getBoolean(settingsFile))
                    phase("cancel-file-focus")
                    js(activity, "document.getElementById('settings-home').click()")
                    waitFor(activity, "!!document.getElementById('settings-tab-interface')")
                    js(activity, "document.getElementById('settings-tab-interface').click()")
                    waitFor(activity, "!!document.getElementById('setting-language') && !document.getElementById('setting-language').disabled")
                    if (oldPlatform != null) {
                        instrumentation.runOnMainSync { applyLanguage(context, "en") }
                        waitFor(activity, "FervoI18n.selection() === 'en'")
                        js(activity, "document.getElementById('setting-language').click()")
                        waitFor(activity, "!!document.getElementById('settings-option-1') && !document.getElementById('settings-option-1').disabled")
                        js(activity, "document.getElementById('settings-option-1').click()")
                        waitFor(activity, "FervoI18n.selection() === 'ru' && document.getElementById('overlay').hidden")
                        phase("platform-language-settings-resync")
                    }
                    js(activity, "window.languageDocument=88; document.getElementById('setting-language').click()")
                    waitFor(activity, "!!document.getElementById('settings-option-2') && !document.getElementById('settings-option-2').disabled")
                    js(activity, "document.getElementById('settings-option-2').click()")
                    waitFor(activity, "FervoI18n.selection() === 'en' && document.getElementById('overlay').hidden")
                    js(activity, "document.getElementById('settings-home').click()")
                    waitFor(activity, "!!document.getElementById('settings-tab-sources')")
                    js(activity, "document.getElementById('settings-tab-sources').click()")
                    waitFor(activity, "!!document.getElementById('source-add-m3u')")
                    js(activity, "document.getElementById('source-add-m3u').click()")
                    js(activity, "var nameField=document.getElementById('playlist-name'); nameField.value='Fixture'; nameField.dispatchEvent(new Event('input',{bubbles:true})); var url=document.getElementById('playlist-draft-url'); url.value='http://127.0.0.1:${server.localPort}/playlist.m3u'; url.dispatchEvent(new Event('input',{bubbles:true})); document.getElementById('playlist-save').click()")
                    waitFor(activity, "!window.fervoSources.isBusy() && FervoData.catalogs.channels.length === 1 && !!document.getElementById('source-add-m3u')")
                    phase("settings-import")
                    assertEquals(fixture.tv.toString(), js(activity, "document.documentElement.classList.contains('mode-tv')"))
                    js(activity, "document.getElementById('nav-channels').click()")
                    waitFor(activity, "document.getElementById('main').textContent.includes('Название из IPTV')")
                    js(activity, "document.getElementById('nav-settings').click(); document.getElementById('settings-tab-interface').click(); document.getElementById('setting-language').click()")
                    // Send one invalid patch through the real port to exercise the translated API failure.
                    js(activity, "var originalCall=FervoData.api.call; FervoData.api.call=function(op,args){if(op==='settings.set'){FervoData.api.call=originalCall; return originalCall(op,{values:{language:'invalid'}});} return originalCall(op,args);}; document.getElementById('settings-option-1').click()")
                    waitFor(activity, "document.getElementById('notice').textContent === 'Could not save the setting. Try again.' && !document.getElementById('settings-option-1').disabled")
                    assertEquals("\"en\"", js(activity, "FervoI18n.selection()"))
                    phase("API-error-keeps-English")
                    js(activity, "document.getElementById('settings-option-1').click()")
                    waitFor(activity, "FervoI18n.selection() === 'ru' && document.getElementById('overlay').hidden")
                    assertEquals("88", js(activity, "window.languageDocument"))
                    assertEquals("ru", Repository(context).settings.language)
                    assertEquals("\"Настройки\"", js(activity, "document.getElementById('nav-settings').textContent"))
                    js(activity, "document.getElementById('nav-channels').click()")
                    waitFor(activity, "document.getElementById('main').textContent.includes('Название из IPTV')")
                    phase("settings-Russian-without-reload")
                } finally {
                    js(activity, if (savedNavigation == "null") "localStorage.removeItem('fervo-tv.playlist.navigation')"
                        else "localStorage.setItem('fervo-tv.playlist.navigation',$savedNavigation)")
                }
            }
            // The WebView host imported the source through its own Repository snapshot.
            val savedRepo = Repository(context)
            assertFalse(savedRepo.sources.value.entries.isEmpty())
            val bytes = ByteArrayOutputStream()
            runBlocking { savedRepo.saveSettingsFile(bytes, false, "UI-022") }
            val backup = runBlocking { savedRepo.readSettingsFile(ByteArrayInputStream(bytes.toByteArray())) }
            assertEquals("ru", backup.settings!!.language)
            savedRepo.settings = savedRepo.settings.copy(language = "en")
            runBlocking { savedRepo.restore(backup) }
            instrumentation.runOnMainSync { applyLanguage(context, savedRepo.settings.language) }
            open().use { scenario ->
                lateinit var activity: DesignActivity
                scenario.onActivity { activity = it }
                waitFor(activity, "!!document.getElementById('nav-settings') && FervoI18n.selection() === 'ru'")
                assertEquals("\"Настройки\"", js(activity, "document.getElementById('nav-settings').textContent"))
                phase("backup-and-Activity-restart")
            }
        } finally {
            server.close()
            serving.join(6000)
            check(!serving.isAlive) { "Fixture thread still running" }
            instrumentation.runOnMainSync { if (oldPlatform != null) applyLanguage(context, oldPlatform) }
        }
    }
}
