package app.iptvplayer

import android.content.Intent
import android.os.Bundle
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

    @Test fun wizardEnglishSettingsRussianAndRestart() {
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
        fun waitFor(activity: DesignActivity, code: String) {
            val deadline = System.currentTimeMillis() + 20000
            while (js(activity, code) != "true") {
                check(System.currentTimeMillis() < deadline) {
                    "Condition failed: $code; " + js(activity, "JSON.stringify({url:location.href,language:window.FervoI18n&&FervoI18n.selection(),setup:document.getElementById('setup-status').textContent,submit:document.getElementById('import-playlist').disabled,nav:!!document.getElementById('nav-settings')})")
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
                waitFor(activity, "!!window.FervoI18n && !document.getElementById('startup-language').disabled && FervoI18n.selection() === 'ru'")
                assertEquals("\"Добавить плейлист\"", js(activity, "document.getElementById('setup-title').textContent"))
                phase("old-selection")
                if (oldPlatform != null) {
                    instrumentation.runOnMainSync { applyLanguage(context, "en") }
                    waitFor(activity, "FervoI18n.selection() === 'en' && document.getElementById('startup-language').value === 'en'")
                    js(activity, "var select=document.getElementById('startup-language'); select.value='ru'; select.dispatchEvent(new Event('change'))")
                    waitFor(activity, "FervoI18n.selection() === 'ru' && !document.getElementById('startup-language').disabled")
                    phase("platform-language-selector-resync")
                }
                js(activity, "window.languageDocument=78; var select=document.getElementById('startup-language'); select.value='en'; select.dispatchEvent(new Event('change'))")
                waitFor(activity, "FervoI18n.selection() === 'en' && !document.getElementById('startup-language').disabled")
                assertEquals("\"Add playlist\"", js(activity, "document.getElementById('setup-title').textContent"))
                js(activity, "document.getElementById('playlist-url').value='https://example.invalid/'+'x'.repeat(4096); document.getElementById('playlist-form').dispatchEvent(new Event('submit',{cancelable:true}))")
                waitFor(activity, "document.getElementById('setup-status').textContent === 'The playlist address must not exceed 4096 characters.'")
                phase("wizard-English-error")
                js(activity, "document.getElementById('playlist-url').value='http://127.0.0.1:${server.localPort}/playlist.m3u'; document.getElementById('playlist-form').dispatchEvent(new Event('submit',{cancelable:true}))")
                waitFor(activity, "!!document.getElementById('nav-settings') && FervoData.connected")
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
                assertEquals("78", js(activity, "window.languageDocument"))
                assertEquals("ru", Repository(context).settings.language)
                assertEquals("\"Настройки\"", js(activity, "document.getElementById('nav-settings').textContent"))
                js(activity, "document.getElementById('nav-channels').click()")
                waitFor(activity, "document.getElementById('main').textContent.includes('Название из IPTV')")
                phase("settings-Russian-without-reload")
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
