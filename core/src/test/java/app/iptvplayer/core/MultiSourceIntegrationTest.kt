package app.iptvplayer.core

import android.content.Context
import androidx.room.Room
import app.iptvplayer.core.backup.Backup
import app.iptvplayer.core.backup.readBackup
import app.iptvplayer.core.backup.writeBackup
import app.iptvplayer.core.db.*
import app.iptvplayer.core.model.*
import app.iptvplayer.core.source.SourceRegistry
import app.iptvplayer.core.source.cacheKey
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class MultiSourceIntegrationTest {
    @get:Rule val tmp = TemporaryFolder()
    private val ctx: Context = RuntimeEnvironment.getApplication()
    private lateinit var db: AppDb
    private lateinit var repo: Repository
    private lateinit var databaseFile: File

    @Before fun open() {
        clearPreferences()
        databaseFile = File(tmp.root, "integration.db")
        openDatabase()
    }

    @After fun close() {
        db.close()
        clearPreferences()
    }

    private fun clearPreferences() {
        for (name in listOf("iptv", "settings", "series")) {
            ctx.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        }
        for (suffix in listOf("", ".bak", ".new")) File(ctx.filesDir, "sources.json$suffix").delete()
    }

    private fun openDatabase() {
        db = Room.databaseBuilder(ctx, AppDb::class.java, databaseFile.path)
            .addMigrations(MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13)
            .allowMainThreadQueries().build()
        repo = Repository(ctx, db, MutableStateFlow(multiSourceNow))
    }

    private fun restart() { db.close(); openDatabase() }

    // Hash full rows as well as counting them: replacing a snapshot with equally many rows is still a mutation.
    private fun snapshot(): Map<String, Pair<Int, String>> = listOf(
        "source", "category", "channel", "library", "vod_category", "vod", "episode",
        "epg_source", "epg_channel", "programme", "channel_state", "category_state", "recent", "vod_state", "watch",
    ).associateWith { table ->
        db.query("SELECT * FROM $table ORDER BY rowid", emptyArray()).use { rows ->
            val digest = MessageDigest.getInstance("SHA-256")
            while (rows.moveToNext()) {
                for (column in 0 until rows.columnCount) {
                    val value = if (rows.isNull(column)) null else rows.getString(column)
                    digest.update("${value?.length ?: -1}:$value;".toByteArray())
                }
                digest.update('\n'.code.toByte())
            }
            rows.count to digest.digest().joinToString("") { "%02x".format(it) }
        }
    }

    private fun record(stage: String, server: FakeServer) {
        val requests = server.requests.map { path ->
            path.substringBefore('?') + (Regex("[?&]action=([^&]+)").find(path)?.let { "?action=${it.groupValues[1]}" } ?: "")
        }
        println("checkpoint=$stage rows=${snapshot()} http=$requests")
    }

    private fun encode(backup: Backup, withPassword: Boolean = true): ByteArray = ByteArrayOutputStream().also {
        writeBackup(it, backup, withPassword, "integration-fixture", 0)
    }.toByteArray()

    @Test fun legacyUserThroughTwoSourcesRefreshFailureDeletionAndRestart() = runBlocking {
        val failB = AtomicBoolean(false)
        val changedA = AtomicBoolean(false)
        FakeServer { path -> when {
            path == "/guide" -> 200 to multiSourceGuide
            path == "/BB" && failB.get() -> 503 to "Unavailable"
            path == "/Aa" && changedA.get() -> 200 to multiSourcePlaylist.replace("Same news", "Updated news")
            else -> 200 to multiSourcePlaylist
        } }.use { server ->
            val old = Source.M3u("${server.url}/Aa", userAgent = "A-agent")
            val other = Source.M3u("${server.url}/BB", userAgent = "B-agent")
            assertEquals(old.cacheKey(), other.cacheKey())
            db.close()
            databaseFile = File(tmp.root, "legacy9.db")
            legacyMultiSourceDatabase(databaseFile, 9, old)
            ctx.getSharedPreferences("iptv", Context.MODE_PRIVATE).edit()
                .putString("type", "m3u").putString("url", old.url).putString("userAgent", old.userAgent).commit()
            File(ctx.filesDir, "sources.json").delete()
            openDatabase()
            val a = repo.sources.value.primary!!
            assertNotEquals(old.cacheKey(), a.id)
            assertEquals(old.cacheKey(), a.legacyCacheKey)
            assertEquals(42L, repo.savedAt(old))
            assertEquals("Legacy news", repo.firstChannels(ChannelFilter(), 10).single().channel.name)
            assertEquals("Legacy group", repo.categories().first().single().title)
            assertEquals(15, repo.channelEpgShift("http://stream/shared.ts"))
            assertEquals(a.id, repo.watch("http://stream/shared.mkv")!!.sourceId)
            assertNull(repo.watch("unresolved-movie")!!.sourceId)
            assertTrue(server.requests.isEmpty())
            record("legacy9-adopted", server)

            val guide = repo.addEpgSource("${server.url}/guide")
            repo.refreshEpg(guide.id)
            val b = repo.addSource("B", "B", other)
            repo.loadSource(b.id)
            val bChannel = repo.firstChannels(ChannelFilter(b.id), 10).first().channel
            val movieB = repo.firstVod(VodFilter(b.id, VodKind.MOVIE), 10).single()
            val showB = repo.firstVod(VodFilter(b.id, VodKind.SERIES), 10).single()
            val episodeB = repo.episodes(showB).single()
            assertEquals(b.id, episodeB.sourceId)
            repo.setFavorite(bChannel, true)
            repo.rename(bChannel.key, "B news edit")
            repo.renameCategory(b.id, "Same", "B group edit")
            repo.setEpgShift(bChannel.key, -15)
            repo.watched(bChannel.key)
            repo.setVodFavorite(movieB.key, true)
            repo.renameVod(movieB.key, "B movie edit")
            repo.savePosition(movieB, 40_000, 120_000)
            repo.savePosition(showB, episodeB, 50_000, 120_000)
            val bRows = repo.firstChannels(ChannelFilter(b.id), 10)
            val bMovies = repo.firstVod(VodFilter(b.id, VodKind.MOVIE), 10)
            val bEpisodes = repo.episodes(showB)
            val bGuide = repo.findProgrammes(ChannelFilter(b.id), "bulletin", multiSourceNow - 7_200_000)
            assertEquals(listOf("Shared bulletin"), bGuide.map { it.programme.title })
            val bWatch = repo.watch(movieB.key)
            val bEpisodeWatch = repo.watch(episodeB.key)
            record("two-sources-with-B-edits", server)

            val stable = snapshot()
            val requestCount = server.requests.size
            repo.selectSources(SourceScope.All)
            assertEquals(3, repo.channelCount(ChannelFilter()))
            assertEquals(setOf(a.id, b.id), repo.search("same", multiSourceNow).channels.map { it.channel.sourceId }.toSet())
            assertEquals(setOf(a.id, b.id), repo.categories().first().map { it.sourceId }.toSet())
            assertNull(repo.channelByNumber(7))
            repo.selectSources(SourceScope.One(b.id))
            assertEquals(2, repo.channelCount(ChannelFilter()))
            assertTrue(repo.historyList().first().all { it.sourceId == b.id })
            assertEquals(setOf(b.id), repo.recentFlow().first().map { it.first.channel.sourceId }.toSet())
            assertEquals(b.id, (repo.quickContinue().first() as app.iptvplayer.core.home.VodContinue).watch.sourceId)
            assertEquals(stable, snapshot())
            assertEquals(requestCount, server.requests.size)
            repo.setPrimarySource(b.id)
            restart()
            assertEquals(b.id, repo.sources.value.primaryId)
            assertEquals(SourceScope.One(b.id), repo.sources.value.scope)
            assertEquals(repo.sources.value, SourceRegistry(ctx).snapshot())
            assertEquals(stable, snapshot())

            changedA.set(true)
            assertTrue(repo.refreshSources(SourceScope.One(a.id)).isEmpty())
            assertEquals("Legacy news", repo.channel(a.id, "http://stream/shared.ts")!!.channel.name)
            assertEquals(2, repo.channelCount(ChannelFilter(a.id)))
            failB.set(true)
            val beforeFailure = snapshot()
            assertEquals(setOf(b.id), repo.refreshSources(SourceScope.One(b.id)).keys)
            assertEquals(beforeFailure, snapshot())
            record("refresh-A-and-rejected-B", server)
            repo.deleteSource(a.id)
            restart()
            assertEquals(listOf(b.id), repo.sources.value.entries.map { it.id })
            assertEquals(b.id, repo.sources.value.primaryId)
            assertEquals(SourceScope.One(b.id), repo.sources.value.scope)
            assertEquals(bRows, repo.firstChannels(ChannelFilter(), 10))
            assertEquals(bMovies, repo.firstVod(VodFilter("", VodKind.MOVIE), 10))
            assertEquals(bEpisodes, repo.episodes(showB))
            assertEquals(bGuide, repo.findProgrammes(ChannelFilter(), "bulletin", multiSourceNow - 7_200_000))
            assertEquals(bWatch, repo.watch(movieB.key))
            assertEquals(bEpisodeWatch, repo.watch(episodeB.key))
            assertEquals(listOf("B group edit"), repo.categories().first().map { it.title })
            assertEquals(-15, repo.channelEpgShift(bChannel.key))
            assertEquals(listOf(guide.id), repo.epgSources().first().map { it.id })
            assertEquals(1, snapshot().getValue("source").first)
            assertEquals(1, snapshot().getValue("library").first)
            record("deleted-A-restarted-B-preserved", server)
        }
    }

    @Test fun version10MigrationKeepsUnknownOriginsAndLegacyEditsWithoutNetwork() = runBlocking {
        FakeServer { error("Migration must not use HTTP") }.use { server ->
            val old = Source.M3u("${server.url}/old")
            db.close()
            databaseFile = File(tmp.root, "legacy10.db")
            legacyMultiSourceDatabase(databaseFile, 10, old)
            ctx.getSharedPreferences("iptv", Context.MODE_PRIVATE).edit().putString("type", "m3u").putString("url", old.url).commit()
            File(ctx.filesDir, "sources.json").delete()
            openDatabase()
            val id = repo.sources.value.primaryId!!
            assertEquals("Legacy movie", repo.firstVod(VodFilter("", VodKind.MOVIE), 10).single().name)
            assertEquals(id, repo.watch("http://stream/shared.mkv")!!.sourceId)
            assertEquals(20_000L, repo.watch("http://stream/shared.mkv")!!.position)
            repo.selectSources(SourceScope.All)
            assertEquals(setOf(id, null), repo.historyList().first().map { it.sourceId }.toSet())
            val origins = db.query("SELECT ckey, sourceId FROM recent", emptyArray()).use { rows ->
                buildMap<String, String?> { while (rows.moveToNext()) put(rows.getString(0), if (rows.isNull(1)) null else rows.getString(1)) }
            }
            assertEquals(mapOf("http://stream/shared.ts" to id, "unresolved-channel" to null), origins)
            restart()
            assertEquals(id, repo.sources.value.primaryId)
            assertEquals(SourceScope.All, repo.sources.value.scope)
            assertEquals(42L, repo.savedAt(old))
            assertTrue(server.requests.isEmpty())
            record("legacy10-restarted", server)
        }
    }

    @Test fun accountCheckAndScopeSwitchLeavePopulatedSnapshotsUntouched() = runBlocking {
        FakeServer { path ->
            if (path.startsWith("/player_api.php")) 200 to """{"user_info":{"auth":1,"status":"Expired","exp_date":"123","is_trial":"0","active_cons":0}}"""
            else 200 to multiSourcePlaylist
        }.use { server ->
            val a = repo.addSource("A", "A", Source.M3u("${server.url}/a"))
            repo.loadSource(a.id)
            val b = repo.addSource("X", "X", Source.Xtream(server.url, "fixture-user", "fixture-pass"))
            PlaylistStore(db).import(b.id) { it.channel(Channel("Cached X", "http://stream/x", "X", key = "${b.id}|x")) }
            LibraryStore(db).import(b.id, b.id) { it.item(VodEntry(VodKind.MOVIE, "${b.id}|movie", "Cached movie", "X", "http://stream/x.mkv")) }
            val before = snapshot()
            val requests = server.requests.size
            repo.selectSources(SourceScope.One(b.id))
            repo.selectSources(SourceScope.All)
            val info = repo.checkAccount(b.id)!!
            assertEquals(false, info.isActive)
            assertEquals(123L, info.expiresAtEpochSeconds)
            assertEquals(false, info.isTrial)
            assertEquals(0, info.activeConnections)
            assertNull(info.maxConnections)
            assertNull(repo.checkAccount(a.id))
            assertEquals(requests + 1, server.requests.size)
            assertFalse(server.requests.last().contains("action="))
            assertEquals(before, snapshot())
            record("read-only-account-and-scope", server)
        }
    }

    @Test fun deletedSourceCannotReturnFromAnUnfinishedRefresh() = runBlocking {
        val slow = AtomicBoolean(false)
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val answered = CountDownLatch(1)
        FakeServer { path ->
            if (path == "/a" && slow.get()) {
                entered.countDown()
                try { check(release.await(10, TimeUnit.SECONDS)) } finally { answered.countDown() }
            }
            200 to multiSourcePlaylist
        }.use { server ->
            val a = repo.addSource("A", "A", Source.M3u("${server.url}/a"))
            val b = repo.addSource("B", "B", Source.M3u("${server.url}/b"))
            repo.refreshSources(SourceScope.All)
            val bRows = repo.firstChannels(ChannelFilter(b.id), 10)
            val bVod = repo.firstVod(VodFilter(b.id, VodKind.MOVIE), 10)
            slow.set(true)
            val work = async(Dispatchers.IO) { repo.loadSource(a.id) }
            try {
                assertTrue(entered.await(5, TimeUnit.SECONDS))
                withTimeout(5_000) { repo.deleteSource(a.id) }
                release.countDown()
                withTimeout(5_000) { work.join() }
                assertTrue(work.isCancelled)
                assertTrue(answered.await(5, TimeUnit.SECONDS))
                restart()
                assertEquals(listOf(b.id), repo.sources.value.entries.map { it.id })
                assertNull(PlaylistStore(db).savedAt(a.id))
                assertNull(LibraryStore(db).savedAt(a.id))
                assertNull(repo.sourceFor(a.id))
                assertEquals(bRows, repo.firstChannels(ChannelFilter(b.id), 10))
                assertEquals(bVod, repo.firstVod(VodFilter(b.id, VodKind.MOVIE), 10))
                record("deleted-during-refresh", server)
            } finally {
                release.countDown()
                work.cancelAndJoin()
                assertTrue("Slow HTTP handler must finish", answered.await(5, TimeUnit.SECONDS))
            }
        }
    }

    @Test fun repositorySettingsExportIncludesBothSourcesPrimaryAndScope() = runBlocking {
        FakeServer { 200 to multiSourcePlaylist }.use { server ->
            val a = repo.addSource("A", "A", Source.M3u("${server.url}/a"))
            val b = repo.addSource("B", "B", Source.M3u("${server.url}/b"))
            repo.setPrimarySource(b.id)
            repo.selectSources(SourceScope.One(a.id))
            val out = ByteArrayOutputStream()
            repo.saveSettingsFile(out, withPassword = true, appVersion = "integration-fixture")
            val decoded = repo.readSettingsFile(out.toByteArray().inputStream())
            record("repository-settings-export", server)
            assertEquals("Settings export must preserve both registry entries and selection", repo.sources.value, decoded.registry)
        }
    }

    @Test fun settingsRestoreRecoversTwoSourcesAfterDeletionWithStableOrigins() = runBlocking {
        FakeServer { 200 to multiSourcePlaylist }.use { server ->
            val a = repo.addSource("A", "A", Source.M3u("${server.url}/a"))
            val b = repo.addSource("B", "B", Source.M3u("${server.url}/b"))
            repo.refreshSources(SourceScope.All)
            repo.setPrimarySource(b.id)
            repo.selectSources(SourceScope.One(a.id))
            val movie = repo.firstVod(VodFilter(b.id, VodKind.MOVIE), 10).single()
            repo.setVodFavorite(movie.key, true)
            repo.savePosition(movie, 40_000, 120_000)
            val expected = repo.sources.value
            // W2 codec supplies a valid multi-source file independently of W3's Repository export wiring.
            val bytes = encode(repo.backup().copy(source = null, registry = expected))
            repo.deleteSource(a.id)
            val decoded = repo.readSettingsFile(bytes.inputStream())
            assertEquals(expected, decoded.registry)
            val requests = server.requests.size
            repo.restore(decoded)
            restart()
            assertEquals(requests, server.requests.size)
            record("repository-settings-restore", server)
            assertEquals("Settings restore must recover the deleted source with its original ID", expected, repo.sources.value)
            repo.refreshSources(SourceScope.All)
            assertEquals(4, repo.channelCount(ChannelFilter().copy(sourceKeys = listOf(a.id, b.id))))
            assertEquals(b.id, repo.watch(movie.key)!!.sourceId)
            assertEquals(40_000L, repo.watch(movie.key)!!.position)
            assertTrue(repo.firstVod(VodFilter(b.id, VodKind.MOVIE), 10).single().favorite)
            assertEquals(setOf(a.id, b.id), repo.firstChannels(ChannelFilter(sourceKeys = listOf(a.id, b.id)), 10).map { it.channel.sourceId }.toSet())
        }
    }

    @Test fun passwordFreeRestoreTracksEveryAccountAcrossRestartAndPartialRepair() = runBlocking {
        FakeServer { error("Password restoration must not import") }.use { server ->
            val a = repo.addSource("A", "A", Source.Xtream(server.url, "fixture-a", "fixture-pass-a"))
            val b = repo.addSource("B", "B", Source.Xtream(server.url, "fixture-b", "fixture-pass-b"))
            repo.setPrimarySource(b.id)
            repo.selectSources(SourceScope.One(a.id))
            val expected = repo.sources.value
            val decoded = readBackup(encode(Backup(registry = expected), withPassword = false).inputStream())
            assertEquals(setOf(a.id, b.id), decoded.missingPasswordSourceIds)
            assertTrue(decoded.registry!!.entries.all { (it.source as Source.Xtream).pass.isEmpty() })
            clearPreferences()
            repo = Repository(ctx, db)
            repo.restore(decoded)
            restart()
            record("password-free-restore", server)
            assertEquals("Both password-free accounts must be restored", listOf(a.id, b.id), repo.sources.value.entries.map { it.id })
            assertEquals(b.id, repo.sources.value.primaryId)
            assertEquals(SourceScope.One(a.id), repo.sources.value.scope)
            assertTrue(repo.passwordMissing)
            repo.updateSource(b.id, b.name, b.label, b.source)
            restart()
            assertTrue("The other account still needs its password", repo.passwordMissing)
            repo.updateSource(a.id, a.name, a.label, a.source)
            restart()
            assertFalse(repo.passwordMissing)
            assertTrue(server.requests.isEmpty())
        }
    }

    @Test fun settingsCodecPreservesWatchOriginWhenTheCatalogueEntryIsGone() = runBlocking {
        val a = repo.addSource("A", "A", Source.M3u("http://fixture.invalid/a"))
        val b = repo.addSource("B", "B", Source.M3u("http://fixture.invalid/b"))
        val watched = listOf(
            Watch("gone-movie", VodKind.MOVIE, title = "Gone movie", position = 20_000,
                duration = 120_000, watchedAt = 42, sourceId = a.id),
            Watch("gone-episode", VodKind.SERIES, seriesKey = "gone-show", season = 1, episode = 1,
                title = "Gone show", position = 30_000, duration = 120_000, watchedAt = 43, sourceId = b.id),
            Watch("unresolved", VodKind.MOVIE, title = "Unresolved", watchedAt = 44),
        )
        val decoded = repo.readSettingsFile(encode(Backup(registry = repo.sources.value, watched = watched)).inputStream())
        assertEquals("A settings file must preserve known origins without guessing unknown ones", watched, decoded.watched)
    }

    @Test fun changedXtreamConnectionDiscardsEpisodeUrlsButKeepsPositions() = runBlocking {
        for (change in listOf("update", "facade", "restore")) {
            FakeServer { path -> 200 to when {
                "get_series_info" in path -> """{"episodes":{"1":[{"id":"5","episode_num":1,"title":"Pilot","container_extension":"mkv"}]}}"""
                "get_live_streams" in path -> """[{"name":"Live","stream_id":1}]"""
                "get_series" in path && "get_series_categories" !in path -> """[{"name":"Show","series_id":9}]"""
                "action=" in path -> "[]"
                else -> """{"user_info":{"auth":1}}"""
            } }.use { server ->
                val old = Source.Xtream(server.url, "fixture", "old-pass")
                val a = repo.addSource("A", "A", old)
                repo.setPrimarySource(a.id)
                repo.selectSources(SourceScope.One(a.id))
                assertTrue(repo.refreshSources().isEmpty())
                val series = repo.firstVod(VodFilter(a.id, VodKind.SERIES), 10).single()
                val first = repo.episodes(series).single()
                repo.savePosition(series, first, 20_000, 120_000)
                val next = old.copy(pass = "new-pass")
                when (change) {
                    "update" -> repo.updateSource(a.id, a.name, a.label, next)
                    "facade" -> repo.source = next
                    else -> repo.restore(Backup(registry = repo.sources.value.copy(entries = repo.sources.value.entries.map {
                        if (it.id == a.id) it.copy(source = next) else it
                    })))
                }
                restart()
                assertNull("$change must not expose an old credential URL", repo.episode(a.id, first.key))
                assertEquals(20_000L, repo.watch(first.key)!!.position)
                assertTrue(repo.refreshSources().isEmpty())
                val again = repo.firstVod(VodFilter(a.id, VodKind.SERIES), 10).single()
                val episode = repo.episodes(again).single()
                assertEquals(first.key, episode.key)
                assertEquals(20_000L, episode.progress!!.position)
                assertEquals("${server.url}/series/fixture/new-pass/5.mkv", episode.url)
            }
        }
    }

    @Test fun legacyFileOnSameConnectionRequestsImportAndAppliesOriginalKeys() = runBlocking {
        FakeServer { 200 to multiSourcePlaylist }.use { server ->
            val source = Source.M3u("${server.url}/list.m3u")
            val a = repo.addSource("A", "A", source)
            val b = repo.addSource("B", "B", Source.M3u("${server.url}/other.m3u"))
            repo.refreshSources(SourceScope.All)
            val other = repo.firstVod(VodFilter(b.id, VodKind.MOVIE), 10)
            val legacyKey = "http://stream/shared.mkv"
            val file = encode(Backup(source = source, library = LibraryData(items = listOf(
                VodState(legacyKey, name = "Restored title", favorite = 0),
            ))))
            repo.restore(repo.readSettingsFile(file.inputStream()))
            restart()
            assertNull(repo.savedAt(a.id))
            assertTrue(repo.refreshRequired(a.id))
            repo.loadSource(a.id)
            val restored = repo.firstVod(VodFilter(a.id, VodKind.MOVIE), 10).single()
            assertEquals(legacyKey, restored.key)
            assertEquals("Restored title", restored.name)
            assertTrue(restored.favorite)
            assertFalse(repo.refreshRequired(a.id))
            assertEquals(other, repo.firstVod(VodFilter(b.id, VodKind.MOVIE), 10))
        }
    }

    @Test fun lastZapSurvivesRestartBeforeRecentThresholdAndRespectsScope() = runBlocking {
        FakeServer { 200 to multiSourcePlaylist }.use { server ->
            val a = repo.addSource("A", "A", Source.M3u("${server.url}/a"))
            val b = repo.addSource("B", "B", Source.M3u("${server.url}/b"))
            repo.refreshSources(SourceScope.All)
            val ca = repo.firstChannels(ChannelFilter(a.id), 10).first().channel
            val cb = repo.firstChannels(ChannelFilter(b.id), 10).first().channel
            repo.selectSources(SourceScope.All)
            repo.watched(ca.key)
            repo.zap(b.id, cb.key)
            restart()
            assertEquals(cb.key, repo.lastZapped()!!.channel.key)
            assertEquals(ca.key, repo.recentFlow().first().single().first.channel.key)
            repo.selectSources(SourceScope.One(a.id))
            assertNull(repo.lastZapped())
            repo.zap(a.id, ca.key)
            assertEquals(ca.key, repo.lastZapped()!!.channel.key)
            repo.selectSources(SourceScope.All)
            repo.zap(b.id, cb.key)
            assertEquals(cb.key, repo.lastZapped()!!.channel.key)
            repo.deleteSource(b.id)
            assertNull(repo.lastZapped())
        }
    }

    @Test fun versionOneSettingsFileRestoresLegacySourceEditsAndPosition() = runBlocking {
        val source = Source.M3u("http://fixture.invalid/legacy")
        val bytes = encode(Backup(source = source, settings = Settings(language = "en"),
            channels = UserData(channels = listOf(ChannelState("legacy-channel", name = "Legacy edit", favorite = 0))),
            watched = listOf(Watch("legacy-movie", VodKind.MOVIE, title = "Legacy movie", position = 20_000, duration = 120_000, watchedAt = 42))))
        val legacy = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { zip -> ZipInputStream(bytes.inputStream()).use { input ->
                generateSequence { input.nextEntry }.forEach { entry ->
                    val data = input.readBytes()
                    zip.putNextEntry(ZipEntry(entry.name))
                    zip.write(if (entry.name == "manifest.json") JSONObject(data.toString(Charsets.UTF_8)).put("formatVersion", 1).toString().toByteArray() else data)
                    zip.closeEntry()
                }
            } }
        }.toByteArray()
        repo.restore(repo.readSettingsFile(legacy.inputStream()))
        restart()
        assertTrue("Legacy connection is preserved", repo.source == source)
        assertEquals("en", repo.settings.language)
        assertEquals("Legacy edit", UserStore(db).channelState("legacy-channel")!!.name)
        assertEquals(20_000L, repo.watch("legacy-movie")!!.position)
        assertEquals(repo.sources.value.primaryId, repo.watch("legacy-movie")!!.sourceId)
    }
}
