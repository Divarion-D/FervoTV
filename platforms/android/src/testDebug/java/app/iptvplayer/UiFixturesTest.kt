package app.iptvplayer

import android.content.Context
import androidx.room.Room
import app.iptvplayer.core.Repository
import app.iptvplayer.core.db.AppDb
import app.iptvplayer.core.db.ChannelFilter
import app.iptvplayer.core.db.LibraryStore
import app.iptvplayer.core.db.LibraryUser
import app.iptvplayer.core.db.PlaylistStore
import app.iptvplayer.core.db.VodFilter
import app.iptvplayer.core.model.Channel
import app.iptvplayer.core.model.Source
import app.iptvplayer.core.model.VodKind
import app.iptvplayer.core.source.cacheKey
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

@RunWith(RobolectricTestRunner::class)
class UiFixturesTest {
    @get:Rule val tmp = TemporaryFolder()

    private lateinit var db: AppDb

    @Before
    fun open() {
        db = Room.databaseBuilder(RuntimeEnvironment.getApplication(), AppDb::class.java, File(tmp.root, "ui.db").path)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun close() = db.close()

    @Test
    fun seedRejectsNonTestPackageBeforeChangingData() = runBlocking {
        PlaylistStore(db).import("sentinel", savedAt = 42) { it.channel(Channel("Existing", "http://existing", "Test")) }

        assertThrows(IllegalArgumentException::class.java) {
            UiFixtures.seed("io.github.divarion_d.fervotv.debug", db, "http://127.0.0.1:8765")
        }

        assertEquals(42L, PlaylistStore(db).savedAt("sentinel"))
    }

    @Test
    fun seedRejectsUnsafeBaseUrlBeforeChangingData() = runBlocking {
        PlaylistStore(db).import("sentinel", savedAt = 42) { it.channel(Channel("Existing", "http://existing", "Test")) }

        listOf("file:///tmp/media", "http://user:pass@127.0.0.1:8765", "http://127.0.0.1:8765?token=x").forEach { url ->
            assertThrows(IllegalArgumentException::class.java) { UiFixtures.seed(UI_TEST_PACKAGE, db, url) }
        }

        assertEquals(42L, PlaylistStore(db).savedAt("sentinel"))
    }

    @Test
    fun seedIsRepeatableAndProvidesLiveVodEpisodesAndProgress() {
        val source = UiFixtures.seed(UI_TEST_PACKAGE, db, "http://127.0.0.1:8765/")
        val first = snapshot(source)

        assertEquals(source, UiFixtures.seed(UI_TEST_PACKAGE, db, "http://127.0.0.1:8765"))
        assertEquals(first, snapshot(source))
        assertEquals(24, first.channelKeys.size)
        assertEquals(1, first.movieKeys.size)
        assertEquals(1, first.seriesKeys.size)
        assertEquals(4, first.episodeKeys.size)
        assertEquals(30_000L, first.moviePosition)
        assertEquals(15_000L, first.episodePosition)
    }

    @Test
    fun contextFixtureOpensCachedCatalogueThroughRegistryWithoutImport() = runBlocking {
        val context = object : android.content.ContextWrapper(RuntimeEnvironment.getApplication()) {
            override fun getPackageName() = UI_TEST_PACKAGE
        }
        UiFixtures.withFixture(context, "http://127.0.0.1:8765", db) {
            runBlocking {
                val repo = Repository(context, db)
                val entry = repo.sources.value.primary!!
                assertNotNull(repo.savedAt(entry.id))
                assertFalse(repo.refreshRequired(entry.id))
                val channels = repo.firstChannels(ChannelFilter(entry.id), 100)
                val movie = repo.firstVod(VodFilter(entry.id, VodKind.MOVIE), 10).single()
                val series = repo.firstVod(VodFilter(entry.id, VodKind.SERIES), 10).single()
                val episodes = repo.episodes(series)
                assertEquals(24, channels.size)
                assertTrue(channels.all { it.channel.sourceId == entry.id })
                assertEquals(4, episodes.size)
                assertEquals(30_000L, repo.watch(movie.key)?.position)
                assertEquals(15_000L, repo.watch(episodes.first().key)?.position)
            }
        }
    }

    @Test
    fun contextSeedRejectsUnsafeUrlBeforeClearingPreferences() {
        val context = RuntimeEnvironment.getApplication()
        val isolated = object : android.content.ContextWrapper(context) {
            override fun getPackageName() = UI_TEST_PACKAGE
        }
        val prefs = isolated.getSharedPreferences("settings", Context.MODE_PRIVATE)
        prefs.edit().clear().putString("sentinel", "keep").commit()
        assertThrows(IllegalArgumentException::class.java) { UiFixtures.seed(isolated, "file:///tmp/media") }
        assertEquals("keep", prefs.getString("sentinel", null))
    }

    @Test
    fun fixtureRestoresPreferencesAndResetsDataAfterSuccessFailureAndCancellation() = runBlocking {
        val context = object : android.content.ContextWrapper(RuntimeEnvironment.getApplication()) {
            override fun getPackageName() = UI_TEST_PACKAGE
        }
        val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        prefs.edit().clear().putString("sentinel", "keep").putBoolean("flag", true)
            .putInt("int", 2).putLong("long", 3).putFloat("float", 4f).putStringSet("set", setOf("a")).commit()
        val saved = prefs.all.toMap()
        val failures = listOf(null, AssertionError("expected"), java.util.concurrent.CancellationException("expected"))
        failures.forEach { failure ->
            try {
                UiFixtures.withFixture(context, "http://127.0.0.1:8765", db) {
                    assertEquals(24, snapshot(Source.M3u("http://127.0.0.1:8765/playlist-http.m3u")).channelKeys.size)
                    prefs.edit().putString("changed", "remove").commit()
                    if (failure != null) throw failure
                }
                assertNull(failure)
            } catch (actual: Throwable) {
                assertTrue(actual === failure)
            }
            assertEquals(saved, prefs.all)
            assertNull(PlaylistStore(db).savedAt(Source.M3u("http://127.0.0.1:8765/playlist-http.m3u").cacheKey()))
        }
    }

    @Test
    fun resetIsRepeatableAndRejectsForeignPackages() = runBlocking {
        val source = UiFixtures.seed(UI_TEST_PACKAGE, db, "http://127.0.0.1:8765")
        assertThrows(IllegalArgumentException::class.java) { UiFixtures.reset("foreign", db) }
        assertEquals(24, snapshot(source).channelKeys.size)
        repeat(2) { UiFixtures.reset(UI_TEST_PACKAGE, db) }
        assertNull(PlaylistStore(db).savedAt(source.cacheKey()))
    }

    @Test
    fun deadlineInterruptsTheScenarioAndStopsItsTimer() {
        assertThrows(InterruptedException::class.java) {
            withUiDeadline(50) { java.util.concurrent.CountDownLatch(1).await() }
        }
        assertFalse(Thread.currentThread().isInterrupted)
        assertEquals("done", withUiDeadline(1_000) { "done" })
        assertFalse(Thread.getAllStackTraces().keys.any { it.name == "ui-scenario-deadline" && it.isAlive })
    }

    @Test
    fun modeOverrideIsAppliedBeforeTheScenarioAndRestoredOnEveryExit() {
        val context = object : android.content.ContextWrapper(RuntimeEnvironment.getApplication()) {
            override fun getPackageName() = UI_TEST_PACKAGE
        }
        val prefs = context.getSharedPreferences("tv-mode-override", Context.MODE_PRIVATE)
        for (previous in listOf(null, false, true)) {
            prefs.edit().clear().putString("unrelated", "keep").apply()
            if (previous != null) prefs.edit().putBoolean("forcedTv", previous).apply()
            val saved = prefs.all.toMap()
            for (expected in listOf(null, "phone", "tv", "phone-forced-tv")) {
                for (failure in listOf(null, AssertionError("expected"), java.util.concurrent.CancellationException("expected"))) {
                    try {
                        withUiModeOverride(context, expected) {
                            assertEquals(
                                if (expected == null) previous ?: false else expected == "phone-forced-tv",
                                prefs.getBoolean("forcedTv", false),
                            )
                            prefs.edit().putBoolean("forcedTv", !prefs.getBoolean("forcedTv", false)).commit()
                            if (failure != null) throw failure
                        }
                        assertNull(failure)
                    } catch (actual: Throwable) {
                        assertTrue(actual === failure)
                    }
                    assertEquals(saved, prefs.all)
                }
            }
            assertThrows(IllegalArgumentException::class.java) { withUiModeOverride(context, "invalid") {} }
            assertEquals(saved, prefs.all)
        }
        val foreign = object : android.content.ContextWrapper(context) {
            override fun getPackageName() = "io.github.divarion_d.fervotv.debug"
        }
        val saved = prefs.all.toMap()
        assertThrows(IllegalArgumentException::class.java) { withUiModeOverride(foreign, "phone-forced-tv") {} }
        assertEquals(saved, prefs.all)
    }

    private fun snapshot(source: Source.M3u): Snapshot = runBlocking {
        val key = source.cacheKey()
        val playlist = PlaylistStore(db)
        val library = LibraryStore(db)
        val movies = library.first(VodFilter(key, VodKind.MOVIE), 10)
        val series = library.first(VodFilter(key, VodKind.SERIES), 10)
        val episodes = library.episodes(key, series.single().key)
        val user = LibraryUser(db)
        Snapshot(
            channelKeys = playlist.first(ChannelFilter(key), 100).map { it.channel.key },
            movieKeys = movies.map { it.key },
            seriesKeys = series.map { it.key },
            episodeKeys = episodes.map { it.key },
            moviePosition = user.watch(movies.single().key)?.position,
            episodePosition = user.watch(episodes.first().key)?.position,
        )
    }

    private data class Snapshot(
        val channelKeys: List<String>,
        val movieKeys: List<String>,
        val seriesKeys: List<String>,
        val episodeKeys: List<String>,
        val moviePosition: Long?,
        val episodePosition: Long?,
    )
}
