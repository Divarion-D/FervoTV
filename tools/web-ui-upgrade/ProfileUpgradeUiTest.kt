package app.iptvplayer

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import app.iptvplayer.core.Repository
import app.iptvplayer.core.db.AppDb
import app.iptvplayer.core.db.ChannelGroup
import app.iptvplayer.core.db.LibraryStore
import app.iptvplayer.core.db.LibraryUser
import app.iptvplayer.core.db.PlaylistStore
import app.iptvplayer.core.db.Watch
import app.iptvplayer.core.model.Channel
import app.iptvplayer.core.model.EpisodeEntry
import app.iptvplayer.core.model.PlaylistRefresh
import app.iptvplayer.core.model.Source
import app.iptvplayer.core.model.StartScreen
import app.iptvplayer.core.model.VodEntry
import app.iptvplayer.core.model.VodKind
import app.iptvplayer.web.DesignActivity
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Three bounded phases of ONE install-r scenario; deliberately no fixture reset between phases. */
class ProfileUpgradeUiTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val root = "https://example.invalid/upgrade74"
    private val a = "$root/a.ts"
    private val b = "$root/b.ts"
    private val movie = "$root/movie.mp4"
    private val series = "$root/series"
    private val episode = "$root/episode.mp4"

    // The test APK is reused after install-r; a compile-time BuildConfig constant would stay stale.
    private fun webEnabled() = context.classLoader.loadClass("app.iptvplayer.BuildConfig")
        .getField("ENABLE_WEB_UI").getBoolean(null)

    private fun guard() {
        check(context.packageName == "io.github.divarion_d.fervotv.uitest.upgrade74")
        check(instrumentation.context.packageName == context.packageName + ".test")
        check((context.getSystemService(android.content.Context.UI_MODE_SERVICE) as android.app.UiModeManager)
            .currentModeType == android.content.res.Configuration.UI_MODE_TYPE_NORMAL) { "This scenario requires a phone" }
    }

    @Test fun seedCompose() = runBlocking {
        guard()
        check(!webEnabled())
        check(!File(context.filesDir, "sources.json").exists()) { "Requires a fresh synthetic package" }
        val repo = Repository(context)
        repo.settings = repo.settings.copy(autoLogos = false, playlistRefresh = PlaylistRefresh.MANUAL,
            preview = false, homePreview = false, homeVisible = false, startScreen = StartScreen.LIVE,
            playerVolume = 65, language = "en")
        val first = repo.addSource("Before source", "OLD", Source.M3u("$root/one.m3u"))
        val second = repo.addSource("Untouched source", "KEEP", Source.M3u("$root/two.m3u"))
        val db = AppDb.get(context)
        PlaylistStore(db).import(first.id, userKey = first.id) {
            it.channel(Channel("Upgrade A", a, "Upgrade"))
            it.channel(Channel("Upgrade B", b, "Upgrade"))
        }
        PlaylistStore(db).import(second.id, userKey = second.id) {
            it.channel(Channel("Untouched channel", "$root/keep.ts", "Keep"))
        }
        LibraryStore(db).apply {
            import(first.id, first.id) {
                it.item(VodEntry(VodKind.MOVIE, movie, "Upgrade Movie", "Movies", url = movie))
                it.item(VodEntry(VodKind.SERIES, series, "Upgrade Series", "Series"))
            }
            storeEpisodes(first.id, series, listOf(EpisodeEntry(episode, series, 1, 1,
                "Upgrade Episode", "Pilot", episode)))
        }
        repo.setFavorite(first.source, a, true)
        repo.setVodFavorite(movie, true)
        repo.reorder(first.id, ChannelGroup.Category("Upgrade"), listOf(b, a))
        LibraryUser(db).apply {
            savePosition(Watch(movie, VodKind.MOVIE, title = "Upgrade Movie", watchedAt = 0,
                sourceId = first.id, titleSafe = true), 30_000, 120_000)
            savePosition(Watch(episode, VodKind.SERIES, series, 1, 1, "Upgrade Series", "Pilot",
                watchedAt = 0, sourceId = first.id, titleSafe = true), 15_000, 120_000)
        }
        repo.acknowledgeChangelog(BuildConfig.VERSION_NAME)
        File(context.filesDir, "upgrade74-sentinel").writeText("FERVOTV-74")
        launch()
        resumed(MainActivity::class.java)
        compose.onNodeWithText("Upgrade B").assertIsDisplayed()
        snapshot("before")
        phase("seed-compose")
        finishActivities()
    }

    @Test fun editWebAndReturn() {
        guard()
        check(webEnabled())
        // This read precedes all web operations: installation must preserve the baseline.
        snapshot("upgraded")
        launch()
        val activity = resumed(DesignActivity::class.java) as DesignActivity
        waitFor(activity, "window.FervoData && FervoData.connected && !!document.getElementById('nav-settings')")
        assertEquals("false", js(activity, "FervoData.demo === true"))
        val sourceId = Repository(context).sources.value.primaryId!!
        js(activity, """
            window.upgradeDone = false;
            FervoData.api.call('source.update', {sourceId: '$sourceId', title: 'After source', label: 'WEB'})
              .then(function () { return FervoData.api.call('catalog.list', {kind: 'live', limit: 100}); })
              .then(function (page) {
                var a = page.items.find(function (row) { return row.title === 'Upgrade A'; });
                var b = page.items.find(function (row) { return row.title === 'Upgrade B'; });
                return FervoData.api.call('favorite.set', {ref: a.ref, enabled: false}).then(function () {
                  return FervoData.api.call('favorite.set', {ref: b.ref, enabled: true});
                });
              }).then(function () { return FervoData.api.call('catalog.list', {kind: 'movie', limit: 100}); })
              .then(function (page) { return FervoData.api.call('position.set', {ref: page.items[0].ref, positionMs: 55000, durationMs: 120000}); })
              .then(function () { return FervoData.api.call('catalog.list', {kind: 'series', limit: 100}); })
              .then(function (page) { return FervoData.api.call('catalog.episodes', {ref: page.items[0].ref, limit: 100}); })
              .then(function (page) { return FervoData.api.call('position.set', {ref: page.items[0].ref, positionMs: 25000, durationMs: 120000}); })
              .then(function () { window.upgradeDone = true; })
              .catch(function (error) { window.upgradeError = String(error); });
        """.trimIndent())
        waitFor(activity, "window.upgradeDone === true")
        js(activity, "document.getElementById('nav-channels').click(); document.getElementById('nav-settings').click(); document.getElementById('settings-tab-playback').click(); document.getElementById('setting-playerVolume').click(); document.getElementById('settings-option-4').click()")
        waitFor(activity, "FervoData.settings.values.playerVolume === 40 && document.getElementById('overlay').hidden")
        snapshot("web-edited")
        phase("web-edit-real-port")
        js(activity, "document.getElementById('settings-home').click()")
        waitFor(activity, "!!document.getElementById('settings-tab-about') && document.getElementById('overlay').hidden")
        js(activity, "document.getElementById('settings-tab-about').click()")
        waitFor(activity, "!!document.getElementById('settings-classic')")
        // Callback may be discarded as the host finishes, so do not wait for evaluateJavascript here.
        instrumentation.runOnMainSync {
            findWeb(activity.window.decorView)!!.evaluateJavascript("document.getElementById('settings-classic').click()", null)
        }
        val native = resumed(MainActivity::class.java)
        check(native.intent.getBooleanExtra("compose", false))
        compose.onNodeWithText("Upgrade B").assertIsDisplayed()
        assertReadModel()
        snapshot("compose")
        phase("classic-main-activity")
        finishActivities()
    }

    @Test fun restartCompose() {
        guard()
        check(webEnabled())
        launch(compose = true)
        resumed(MainActivity::class.java)
        compose.onNodeWithText("Upgrade B").assertIsDisplayed()
        assertReadModel()
        snapshot("restarted")
        phase("cold-compose-read")
        finishActivities()
    }

    private fun assertReadModel() = runBlocking {
        val repo = Repository(context)
        assertEquals("After source", repo.sources.value.primary!!.name)
        assertEquals(40, repo.settings.playerVolume)
        val source = repo.sources.value.primaryId!!
        val rows = repo.firstChannels(app.iptvplayer.core.db.ChannelFilter(source, ChannelGroup.Category("Upgrade")), 10)
        assertEquals(listOf(b, a), rows.map { it.channel.key })
        assertEquals(listOf(b), rows.filter { it.favorite }.map { it.channel.key })
        assertEquals(55_000L, repo.watch(movie)!!.position)
        assertEquals(25_000L, repo.watch(episode)!!.position)
    }

    private fun snapshot(name: String) {
        val db = AppDb.get(context).openHelper.readableDatabase
        fun rows(sql: String) = JSONArray().apply {
            db.query(sql).use { cursor -> while (cursor.moveToNext()) put(JSONObject().apply {
                cursor.columnNames.forEachIndexed { index, column ->
                    put(column, if (cursor.isNull(index)) JSONObject.NULL else when (cursor.getType(index)) {
                        android.database.Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(index)
                        else -> cursor.getString(index)
                    })
                }
            }) }
        }
        fun prefs(name: String) = JSONObject(context.getSharedPreferences(name, 0).all)
        @Suppress("DEPRECATION")
        val signatures = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures!!
        val identity = JSONObject().put("applicationId", context.packageName).put("uid", context.applicationInfo.uid)
            .put("dataDir", context.applicationInfo.dataDir).put("database", context.getDatabasePath("fervo.db").path)
            .put("schemaVersion", db.version).put("certificateSha256", JSONArray(signatures.map { signature ->
                MessageDigest.getInstance("SHA-256").digest(signature.toByteArray()).joinToString("") { "%02x".format(it) }
            }))
        val profile = JSONObject().put("sources", JSONObject(File(context.filesDir, "sources.json").readText()))
            .put("settings", prefs("settings"))
            .put("favorites", JSONObject().put("live", rows("SELECT ckey, favorite FROM channel_state WHERE favorite IS NOT NULL ORDER BY favorite, ckey"))
                .put("vod", rows("SELECT vkey, favorite FROM vod_state WHERE favorite IS NOT NULL ORDER BY favorite, vkey")))
            .put("positions", rows("SELECT vkey, kind, seriesKey, sourceId, position, duration, watched FROM watch ORDER BY vkey"))
            .put("order", rows("SELECT * FROM channel_order ORDER BY list, position"))
            .put("catalog", rows("SELECT s.sourceKey, ch.ckey FROM source s JOIN channel ch ON ch.sourceId = s.id ORDER BY s.sourceKey, ch.ckey"))
            .put("library", rows("SELECT l.sourceKey, v.ckey, v.kind FROM library l JOIN vod v ON v.libraryId = l.id ORDER BY l.sourceKey, v.ckey"))
            .put("episodes", rows("SELECT ckey, seriesKey, season, episode, url FROM episode ORDER BY ckey"))
            .put("otherPreferences", JSONObject().apply { for (key in listOf("iptv", "series", "player_memory")) put(key, prefs(key)) })
            .put("sentinel", File(context.filesDir, "upgrade74-sentinel").readText())
        File(context.filesDir, "upgrade74-$name.json").writeText(JSONObject().put("identity", identity)
            .put("versionCode", context.packageManager.getPackageInfo(context.packageName, 0).versionCode)
            .put("device", JSONObject().put("model", android.os.Build.MODEL).put("sdk", android.os.Build.VERSION.SDK_INT)
                .put("realMode", (context.getSystemService(android.content.Context.UI_MODE_SERVICE) as android.app.UiModeManager).currentModeType)
                .put("leanback", context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)))
            .put("webEnabled", webEnabled()).put("profile", profile).toString(2))
    }

    private fun launch(compose: Boolean = false) {
        instrumentation.runOnMainSync {
            context.startActivity(Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).apply { if (compose) putExtra("compose", true) })
        }
    }

    private fun resumed(type: Class<out Activity>): Activity {
        var result: Activity? = null
        val deadline = System.currentTimeMillis() + 20_000
        while (result == null && System.currentTimeMillis() < deadline) {
            instrumentation.runOnMainSync {
                result = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).firstOrNull { type.isInstance(it) }
            }
            if (result == null) Thread.sleep(100)
        }
        return checkNotNull(result) { "No resumed ${type.simpleName}" }
    }

    private fun finishActivities() = instrumentation.runOnMainSync {
        ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).toList().forEach { it.finish() }
    }

    private fun findWeb(view: View): WebView? = if (view is WebView) view else (view as? ViewGroup)?.let { group ->
        (0 until group.childCount).firstNotNullOfOrNull { findWeb(group.getChildAt(it)) }
    }

    private fun js(activity: Activity, code: String): String {
        val latch = CountDownLatch(1)
        var value = "null"
        instrumentation.runOnMainSync { findWeb(activity.window.decorView)!!.evaluateJavascript(code) { value = it; latch.countDown() } }
        check(latch.await(5, TimeUnit.SECONDS)) { "JavaScript timed out" }
        return value
    }

    private fun waitFor(activity: Activity, code: String) {
        val deadline = System.currentTimeMillis() + 20_000
        while (js(activity, code) != "true") {
            val error = js(activity, "window.upgradeError || null")
            check(error == "null") { error }
            check(System.currentTimeMillis() < deadline) { "Condition timed out: $code" }
            Thread.sleep(100)
        }
    }

    private fun phase(name: String) = instrumentation.sendStatus(0, Bundle().apply {
        putString("stream", "UPGRADE74: $name PASS\n")
    })
}
