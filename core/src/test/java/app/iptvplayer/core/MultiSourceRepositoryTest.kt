package app.iptvplayer.core

import android.content.Context
import androidx.room.Room
import app.iptvplayer.core.db.*
import app.iptvplayer.core.model.*
import app.iptvplayer.core.source.cacheKey
import app.iptvplayer.core.source.userKey
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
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
class MultiSourceRepositoryTest {
    @get:Rule val tmp = TemporaryFolder()
    private val ctx: Context = RuntimeEnvironment.getApplication()
    private lateinit var db: AppDb
    private lateinit var repo: Repository

    @Before fun open() {
        ctx.getSharedPreferences("iptv", Context.MODE_PRIVATE).edit().clear().commit()
        File(ctx.filesDir, "sources.json").delete()
        db = Room.databaseBuilder(ctx, AppDb::class.java, File(tmp.root, "test.db").path).allowMainThreadQueries().build()
        repo = Repository(ctx, db)
    }

    @After fun close() { db.close() }

    private val playlist = """#EXTM3U
        #EXTINF:-1 tvg-id="news" tvg-chno="7" group-title="Same",Same news
        http://stream/shared.ts
        #EXTINF:-1 tvg-id="news" tvg-chno="7" group-title="Same",Same news
        http://stream/shared.ts
        #EXTINF:-1 type="movie" group-title="Same",Same movie
        http://stream/shared.mkv
        #EXTINF:-1 type="series" group-title="Same",Same show S01E01 Pilot
        http://stream/episode.mkv
    """.trimIndent()

    @Test fun collidingHashesKeepScopePagingOriginsAndActionsSeparate() = runBlocking {
        FakeServer { 200 to playlist }.use { server ->
            val sa = Source.M3u("${server.url}/Aa", userAgent = "source-a")
            val sb = Source.M3u("${server.url}/BB", userAgent = "source-b")
            assertEquals(sa.cacheKey(), sb.cacheKey()) // intentional legacy 32-bit collision
            val a = repo.addSource("Provider A", "A", sa)
            val b = repo.addSource("Provider B", "B", sb)
            repo.loadSource(a.id)
            repo.loadSource(b.id)
            assertEquals(listOf("source-a", "source-b"), List(2) { server.headers.take()["user-agent"] })
            repo.selectSources(SourceScope.All)
            val live = repo.firstChannels(ChannelFilter(), 20)
            assertEquals(4, live.size) // duplicate rows within each provider survive
            assertEquals(setOf(a.id, b.id), live.map { it.channel.sourceId }.toSet())
            assertEquals(2, live.map { it.channel.key }.distinct().size)
            assertTrue(live.groupBy { it.channel.sourceId }.values.all { rows -> rows.map { it.occurrence } == listOf(0, 1) })
            assertEquals(setOf("source-a", "source-b"), live.map { it.channel.userAgent }.toSet())
            assertNull(repo.channelByNumber(7)) // shared number must not silently choose a provider
            assertTrue(repo.showSourceLabels().first())
            assertEquals(setOf(a.id, b.id), repo.categories().first().map { it.sourceId }.toSet())
            assertTrue(repo.showSourceLabels(VodKind.MOVIE).first())
            assertEquals(setOf(a.id, b.id), repo.vodCategories(VodKind.MOVIE).first().map { it.sourceId }.toSet())
            val vodCategory = repo.vodGroups(VodKind.MOVIE).first().first { it.sourceId == b.id }
            assertEquals(b.id, repo.firstVod(VodFilter("", VodKind.MOVIE, vodCategory.group), 10).single().sourceId)
            val categories = repo.groups().first().filter { it.group is ChannelGroup.Category }
            for (category in categories) {
                val rows = repo.firstChannels(ChannelFilter(group = category.group), 20)
                assertEquals(2, rows.size)
                assertEquals(setOf(category.sourceId), rows.map { it.channel.sourceId }.toSet())
                assertEquals(category.group, decodeGroup(category.group.encode()))
            }
            val guideNow = java.time.Instant.parse("2026-12-11T12:00:00Z").toEpochMilli()
            val epg = EpgStore(db)
            val guideSource = epg.addSource("http://synthetic/guide").id
            epg.import(guideSource, """<tv><channel id="news"><display-name>Same news</display-name></channel>
                <programme start="20261211113000 +0000" stop="20261211123000 +0000" channel="news"><title>Shared programme</title></programme></tv>""".byteInputStream(), days = 1, now = guideNow)
            val programmes = repo.findProgrammes(ChannelFilter(), "shared", guideNow)
            assertEquals(setOf(a.id, b.id), programmes.map { it.sourceId }.toSet())
            val guidePage = loadPage { PlaylistStore(db).guideSource(ChannelFilter(sourceKeys = listOf(a.id, b.id)), 0, guideNow, guideNow + 60_000) }
            assertEquals(4, guidePage.data.size)
            assertTrue(guidePage.data.all { it.programmes.single().title == "Shared programme" })
            assertEquals(2, repo.search("shared", guideNow).programmes.size)
            val movies = repo.firstVod(VodFilter("", VodKind.MOVIE), 20)
            assertEquals(2, movies.size)
            val selected = movies.first { it.sourceId == a.id }
            repo.setVodFavorite(selected.key, true)
            repo.savePosition(selected, 20_000, 120_000)
            repo.renameVod(selected.key, "Edited movie")
            assertEquals(a.id, repo.historyList().first().single().sourceId)
            assertEquals(a.id, (repo.quickContinue().first() as app.iptvplayer.core.home.VodContinue).watch.sourceId)
            assertEquals(a.id, repo.unfinished(10).first().single().sourceId)
            val channel = live.first { it.channel.sourceId == a.id }.channel
            repo.setFavorite(channel, true)
            repo.zap(a.id, channel.key)
            repo.zap(b.id, live.first { it.channel.sourceId == b.id }.channel.key)
            assertEquals(listOf(channel.key), repo.zapped(a.id))
            repo.watched(channel.key)
            repo.rename(channel.key, "Edited news")
            val collection = repo.createCollection("Shared")
            live.map { it.channel.key }.distinct().forEach { repo.addToCollection(collection, it) }
            assertEquals(2, repo.firstChannels(ChannelFilter(group = ChannelGroup.Collection(collection)), 20).size)
            val page = loadPage(size = 2) { PlaylistStore(db).itemSource(ChannelFilter(sourceKeys = listOf(a.id, b.id)), 0) }
            assertEquals(4, page.data.size + page.itemsAfter)
            val vodPage = loadPage(size = 1) { LibraryStore(db).source(VodFilter("", VodKind.MOVIE, sourceKeys = listOf(a.id, b.id))) }
            assertEquals(2, vodPage.data.size + vodPage.itemsAfter)
            val search = repo.search("same")
            assertEquals(setOf(a.id, b.id), search.channels.map { it.channel.sourceId }.toSet())
            assertEquals(2, search.series.size)
            val showB = search.series.first { it.sourceId == b.id }
            val episodeB = repo.episodes(sa, showB).single() // origin wins over the legacy caller argument
            assertEquals(b.id, episodeB.sourceId)
            repo.savePosition(showB, episodeB, 30_000, 120_000)
            assertEquals(b.id, repo.watch(episodeB.key)?.sourceId)
            assertEquals(sb, repo.sourceFor(episodeB.sourceId))
            assertNull(repo.sourceFor(null))
            val before = server.requests.size
            repo.selectSources(SourceScope.One(b.id))
            assertEquals(2, repo.channelCount(ChannelFilter()))
            assertEquals(0, repo.channelCount(ChannelFilter(group = ChannelGroup.Favorites)))
            assertEquals("Same movie", repo.firstVod(VodFilter("", VodKind.MOVIE), 10).single().title)
            assertFalse(repo.showSourceLabels().first())
            assertEquals(listOf(b.id), repo.historyList().first().map { it.sourceId })
            assertEquals(0, repo.vodCount(VodFilter("", VodKind.MOVIE, VodGroup.Favorites)))
            assertEquals(before, server.requests.size)
            assertEquals(SourceScope.One(b.id), Repository(ctx, db).sources.value.scope)
            val summaries = repo.sourceSummaries().first()
            assertTrue(summaries.all { it.channels == 2 && it.movies == 1 && it.series == 1 && it.savedAt != null })
            val bBefore = repo.firstChannels(ChannelFilter(b.id), 20)
            repo.updateSource(a.id, "A renamed", "AA", sa.copy(userAgent = "new-agent"))
            repo.setPrimarySource(b.id)
            assertTrue(repo.refreshSources(SourceScope.One(a.id)).isEmpty())
            assertEquals(bBefore, repo.firstChannels(ChannelFilter(b.id), 20))
            assertEquals("Edited news", repo.channel(a.id, channel.key)?.channel?.name)
            val deletedConnection = repo.sourceFor(a.id)!!
            repo.deleteSource(a.id)
            assertTrue(runCatching { repo.load(deletedConnection) }.exceptionOrNull() is IllegalStateException)
            assertEquals(listOf(b.id), repo.sources.value.entries.map { it.id })
            assertEquals(b.id, repo.sources.value.primaryId)
            assertEquals(bBefore.map { it.copy(favorite = true) }, repo.firstChannels(ChannelFilter(b.id), 20))
            assertEquals(1, repo.collections().first().size)
            assertEquals(1, repo.firstChannels(ChannelFilter(group = ChannelGroup.Collection(collection)), 20).size)
            assertEquals(b.id, repo.firstChannels(ChannelFilter(group = ChannelGroup.Favorites), 20).single().channel.sourceId)
            assertNull(repo.sourceFor(a.id))
            repo.clearHistory() // selected B only; A's retained history must survive
            repo.selectSources(SourceScope.All)
            assertEquals(listOf(a.id), repo.historyList().first().map { it.sourceId })
            assertEquals(listOf(a.id), loadPage { db.libraryUser().scopedHistory(null, listOf(b.id), true) }.data.map { it.sourceId })
            assertTrue(loadPage { db.libraryUser().scopedHistory(null, listOf(b.id), false) }.data.isEmpty())
        }
    }

    @Test fun changingLegacyConnectionForcesManualRefreshUntilImportSucceeds() = runBlocking {
        var failNew = true
        FakeServer { path ->
            if (path == "/new" && failNew) 503 to "Unavailable"
            else 200 to playlist.replace("Same news", if (path == "/new") "New news" else "Old news")
        }.use { server ->
            val old = Source.M3u("${server.url}/old")
            val changed = old.copy(url = "${server.url}/new")
            repo.settings = repo.settings.copy(playlistRefresh = PlaylistRefresh.MANUAL)
            repo.source = old
            repo.load(old)
            val a = repo.sources.value.primaryId!!
            val b = repo.addSource("B", "B", Source.M3u("${server.url}/other"))
            repo.loadSource(b.id)
            val other = repo.firstChannels(ChannelFilter(b.id), 10)
            assertNotNull(repo.savedAt(old))
            repo.source = changed
            assertEquals(a, repo.sources.value.primaryId)
            assertNull(repo.savedAt(changed))
            repo = Repository(ctx, db)
            assertNull(repo.savedAt(changed)) // pending state survives process recreation
            assertTrue(runCatching { repo.load(changed) }.isFailure)
            assertNull(repo.savedAt(changed))
            assertTrue(repo.firstChannels(ChannelFilter(a), 10).all { it.channel.name == "Old news" })
            failNew = false
            // The existing MainActivity branch must load even in MANUAL mode.
            if (repo.savedAt(changed) == null) repo.load(changed)
            assertNotNull(Repository(ctx, db).savedAt(changed))
            assertTrue(repo.firstChannels(ChannelFilter(a), 10).all { it.channel.name == "New news" })
            assertEquals(other, repo.firstChannels(ChannelFilter(b.id), 10))
            val before = server.requests.size
            repo.updateSource(a, "Renamed", "A", changed)
            assertNotNull(repo.savedAt(changed)) // metadata-only editing does not require a download
            assertEquals(before, server.requests.size)
        }
    }

    @Test fun savingEnteredPasswordClearsRestoreFlagAcrossRestart() = runBlocking {
        val missing = Source.Xtream("http://synthetic", "fixture", "")
        val backup = app.iptvplayer.core.backup.Backup(source = missing, passwordMissing = true)
        repo.restore(backup)
        assertTrue(repo.passwordMissing)
        repo.source = missing.copy(pass = "entered")
        assertFalse(repo.passwordMissing)
        assertFalse(Repository(ctx, db).passwordMissing)
        repo.restore(backup)
        assertTrue(repo.passwordMissing) // importing a password-free file must still prompt
        repo.updateSource(repo.sources.value.primaryId!!, "X", "X", missing.copy(pass = "entered"))
        assertFalse(Repository(ctx, db).passwordMissing)
    }

    @Test fun epgReviewsKeepSynchronousLegacyReadsAndDoNotAliasCollidingHashes() = runBlocking {
        FakeServer { 200 to "#EXTM3U\n#EXTINF:-1,Alpha\nhttp://stream/alpha.ts\n" }.use { server ->
            val source = Source.M3u("${server.url}/Aa")
            val a = repo.addSource("A", "A", source)
            repo.loadSource(a.id)
            val epg = EpgStore(db)
            val id = epg.addSource("http://synthetic/guide").id
            epg.import(id, """<tv><channel id="one"><display-name>Alpha One</display-name></channel>
                <channel id="two"><display-name>Alpha Two</display-name></channel></tv>""".byteInputStream(), days = 1)
            repo.startEpgMatch(source)
            val review = withTimeout(5_000) {
                repo.epgMatchReviews.first { it[source.cacheKey()]?.let { !it.running && it.result != null } == true }
            }.getValue(source.cacheKey())
            assertEquals(1, review.result!!.unsure.size)
            assertEquals(review, repo.sourceEpgMatchReviews.value[a.id])
            repo.dismissEpgReview(source)
            assertTrue(repo.epgMatchReviews.value.getValue(source.cacheKey()).dismissed)
            repo.acceptEpgReview(source, review.result.unsure.single().first.key)
            assertTrue(repo.epgMatchReviews.value.getValue(source.cacheKey()).result!!.unsure.isEmpty())
            val colliding = source.copy(url = "${server.url}/BB")
            assertEquals(source.cacheKey(), colliding.cacheKey())
            val b = repo.addSource("B", "B", colliding)
            assertNull(repo.epgMatchReviews.value[source.cacheKey()])
            assertNotNull(repo.sourceEpgMatchReviews.value[a.id])
            repo.deleteSource(b.id)
            assertNotNull(repo.epgMatchReviews.value[source.cacheKey()])
        }
    }

    @Test fun legacyConnectionEditDropsOldEpgReviewBeforePublishingAlias() = runBlocking {
        connectionEditDropsOldEpgReview(legacyFacade = true)
    }

    @Test fun registryConnectionEditDropsOldEpgReviewBeforePublishingAlias() = runBlocking {
        connectionEditDropsOldEpgReview(legacyFacade = false)
    }

    private suspend fun connectionEditDropsOldEpgReview(legacyFacade: Boolean) {
        FakeServer { path ->
            val names = when (path) { "/BB" -> listOf("Gamma"); "/Cc" -> listOf("Beta"); else -> listOf("Alpha", "Beta") }
            200 to ("#EXTM3U\n" + names.joinToString("\n") { "#EXTINF:-1,$it\nhttp://stream/$it.ts" })
        }.use { server ->
            val a = repo.addSource("A", "A", Source.M3u("${server.url}/Aa"))
            val b = repo.addSource("B", "B", Source.M3u("${server.url}/Cc"))
            repo.loadSource(a.id)
            repo.loadSource(b.id)
            val epg = EpgStore(db)
            val guide = epg.addSource("http://synthetic/guide").id
            val xml = "<tv>" + listOf("Alpha", "Beta", "Gamma").joinToString("") { name ->
                """<channel id="$name-one"><display-name>$name One</display-name></channel>
                    <channel id="$name-two"><display-name>$name Two</display-name></channel>"""
            } + "</tv>"
            epg.import(guide, xml.byteInputStream(), days = 1)
            val old = repo.autoMatchEpg(a.source)
            assertEquals(2, old.unsure.size)
            repo.dismissEpgReview(a.source)
            repo.acceptEpgReview(a.source, old.unsure.first().first.key)
            repo.autoMatchEpg(b.source)
            val aReview = repo.sourceEpgMatchReviews.value.getValue(a.id)
            val bReview = repo.sourceEpgMatchReviews.value.getValue(b.id)
            assertEquals(1, aReview.result!!.unsure.size)
            assertTrue(aReview.dismissed)
            assertFalse(aReview.handled.isEmpty())
            repo.selectSources(SourceScope.One(b.id))
            repo.selectSources(SourceScope.All)
            repo.updateSource(a.id, "A renamed", "AA", a.source)
            assertEquals(aReview, repo.sourceEpgMatchReviews.value[a.id])
            val changed = (a.source as Source.M3u).copy(url = "${server.url}/BB")
            assertEquals(a.source.cacheKey(), changed.cacheKey()) // connection equality must win over the old hash
            val before = server.requests.size
            if (legacyFacade) repo.source = changed else repo.updateSource(a.id, "A changed", "A", changed)
            assertNull(repo.sourceEpgMatchReviews.value[a.id])
            assertNull(repo.epgMatchReviews.value[a.source.cacheKey()])
            assertNull(repo.epgMatchReviews.value[changed.cacheKey()])
            assertEquals(bReview, repo.sourceEpgMatchReviews.value[b.id])
            assertEquals(bReview, repo.epgMatchReviews.value[b.source.cacheKey()])
            assertEquals(before, server.requests.size)
            repo.loadSource(a.id)
            repo.startEpgMatch(changed)
            val refreshed = withTimeout(5_000) {
                repo.epgMatchReviews.first { states -> states[changed.cacheKey()]?.let { !it.running && it.result != null } == true }
            }.getValue(changed.cacheKey())
            assertEquals(listOf("Gamma"), refreshed.result!!.unsure.map { it.first.name })
            assertTrue(refreshed.handled.isEmpty())
            assertFalse(refreshed.dismissed)
            assertEquals(bReview, repo.sourceEpgMatchReviews.value[b.id])
        }
    }

    @Test fun unfinishedEpgMatchCannotPublishAfterLegacyConnectionChanges() = runBlocking {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val armed = java.util.concurrent.atomic.AtomicBoolean(false)
        var matching: Job? = null
        db.close()
        db = Room.databaseBuilder(ctx, AppDb::class.java, File(tmp.root, "epg-race.db").path)
            .allowMainThreadQueries()
            .setQueryCallback(androidx.room.RoomDatabase.QueryCallback { sql, _ ->
                if (sql.contains("FROM channel ch JOIN category cat") && armed.compareAndSet(true, false)) {
                    entered.countDown()
                    check(release.await(5, TimeUnit.SECONDS)) { "EPG query was not released" }
                }
            }, java.util.concurrent.Executor { it.run() })
            .build()
        repo = Repository(ctx, db)
        try {
            FakeServer { path ->
                val name = when (path) { "/BB" -> "Gamma"; "/Cc" -> "Beta"; else -> "Alpha" }
                200 to "#EXTM3U\n#EXTINF:-1,$name\nhttp://stream/$name.ts\n"
            }.use { server ->
                val a = repo.addSource("A", "A", Source.M3u("${server.url}/Aa"))
                val b = repo.addSource("B", "B", Source.M3u("${server.url}/Cc"))
                repo.loadSource(a.id)
                repo.loadSource(b.id)
                val epg = EpgStore(db)
                val id = epg.addSource("http://synthetic/guide").id
                val xml = "<tv>" + listOf("Alpha", "Beta", "Gamma").joinToString("") { name ->
                    """<channel id="$name-one"><display-name>$name One</display-name></channel>
                        <channel id="$name-two"><display-name>$name Two</display-name></channel>"""
                } + "</tv>"
                epg.import(id, xml.byteInputStream(), days = 1)
                repo.autoMatchEpg(a.source)
                repo.autoMatchEpg(b.source)
                val bReview = repo.sourceEpgMatchReviews.value.getValue(b.id)
                armed.set(true)
                val oldMatch = async(Dispatchers.IO) { repo.autoMatchEpg(a.source) }
                matching = oldMatch
                assertTrue(entered.await(5, TimeUnit.SECONDS))
                val changed = (a.source as Source.M3u).copy(url = "${server.url}/BB")
                assertEquals(a.source.cacheKey(), changed.cacheKey())
                repo.source = changed
                assertNull(repo.sourceEpgMatchReviews.value[a.id])
                assertNull(repo.epgMatchReviews.value[changed.cacheKey()])
                release.countDown()
                withTimeout(5_000) { oldMatch.join() }
                assertTrue(oldMatch.isCancelled)
                assertNull(repo.sourceEpgMatchReviews.value[a.id])
                assertNull(repo.epgMatchReviews.value[changed.cacheKey()])
                assertEquals(bReview, repo.sourceEpgMatchReviews.value[b.id])
                repo.loadSource(a.id)
                val fresh = repo.autoMatchEpg(changed)
                assertEquals(listOf("Gamma"), fresh.unsure.map { it.first.name })
                assertEquals(bReview, repo.sourceEpgMatchReviews.value[b.id])
            }
        } finally {
            release.countDown()
            withContext(NonCancellable) { matching?.cancelAndJoin() }
        }
    }

    @Test fun favoriteMovesByNameOnlyAfterItsProviderIsDeleted() = runBlocking {
        var missing = false
        FakeServer { path ->
            200 to if (path == "/a" && missing) "#EXTM3U\n#EXTINF:-1,Other\nhttp://stream/other.ts\n" else playlist
        }.use { server ->
            val a = repo.addSource("A", "A", Source.M3u("${server.url}/a"))
            val b = repo.addSource("B", "B", Source.M3u("${server.url}/b"))
            repo.loadSource(a.id)
            repo.loadSource(b.id)
            val original = repo.firstChannels(ChannelFilter(a.id), 10).first().channel
            repo.setFavorite(original, true)
            val favorites = ChannelFilter(b.id, group = ChannelGroup.Favorites)
            assertEquals(0, repo.channelCount(favorites))
            missing = true
            repo.loadSource(a.id)
            assertEquals(0, repo.channelCount(favorites)) // active owner stays isolated even without this channel
            repo.deleteSource(a.id)
            val mapped = repo.firstChannels(favorites, 10).single().channel
            assertEquals(b.id, mapped.sourceId)
            assertTrue(mapped.key != original.key)
            repo.setFavorite(mapped, false)
            assertTrue(repo.firstChannels(favorites, 10).isEmpty())
            assertFalse(UserStore(db).dump().channels.any { it.ckey == original.key && it.favorite != null })
        }
    }

    @Test fun clearingRecentUsesStoredOriginAfterChannelDisappears() = runBlocking { clearDisappearedRecent(false) }

    @Test fun clearingRecentKeepsLegacyOriginAfterChannelDisappears() = runBlocking { clearDisappearedRecent(true) }

    private suspend fun clearDisappearedRecent(legacy: Boolean) {
        val source = Source.M3u("http://synthetic/a")
        val original = Channel("Original", "http://stream/original.ts", "All")
        val store = PlaylistStore(db)
        val a = if (legacy) {
            ctx.getSharedPreferences("iptv", Context.MODE_PRIVATE).edit().putString("type", "m3u").putString("url", source.url).commit()
            File(ctx.filesDir, "sources.json").delete()
            store.import(source.cacheKey(), userKey = source.userKey()) { it.channel(original) }
            UserStore(db).watched(original.key, 1)
            repo = Repository(ctx, db)
            repo.sources.value.primary!!
        } else {
            repo.addSource("A", "A", source).also { entry ->
                store.import(entry.id) { it.channel(original.copy(key = "${entry.id}|${original.key}")) }
            }
        }
        val channel = repo.firstChannels(ChannelFilter(a.id), 10).single().channel
        repo.watched(channel.key)
        val b = repo.addSource("B", "B", Source.M3u("http://synthetic/b"))
        val other = original.copy(key = "${b.id}|${original.key}")
        store.import(b.id) { it.channel(other) }
        repo.watched(other.key)
        store.import(a.id) { it.channel(Channel("Replacement", "http://replacement", "All", key = "${a.id}|replacement")) }
        repo.selectSources(SourceScope.One(a.id))
        repo.clearHistory()
        store.import(a.id) { it.channel(channel) }
        assertTrue(repo.recentKeys(source).isEmpty())
        assertEquals(listOf(other.key), repo.recentKeys(b.source))
    }

    @Test fun legacySnapshotAndUserKeysAreAdoptedWithoutInventingHistoryOrigin() = runBlocking {
        FakeServer { 200 to playlist }.use { server ->
            val old = Source.M3u("${server.url}/legacy")
            ctx.getSharedPreferences("iptv", Context.MODE_PRIVATE).edit().putString("type", "m3u").putString("url", old.url).commit()
            File(ctx.filesDir, "sources.json").delete()
            val store = PlaylistStore(db)
            val channel = Channel("Same news", "http://stream/shared.ts", "Same")
            store.import(old.cacheKey(), savedAt = 42, userKey = old.userKey()) { it.channel(channel) }
            UserStore(db).setFavorite(old.cacheKey(), channel.key, true)
            UserStore(db).rename(channel.key, "Legacy name")
            UserStore(db).renameCategory(old.cacheKey(), "Same", "Legacy category")
            UserStore(db).watched(channel.key)
            val lib = LibraryStore(db)
            lib.import(old.cacheKey(), old.userKey()) { it.item(VodEntry(VodKind.MOVIE, "old-movie", "Movie", "Same", "http://old.mkv")) }
            LibraryUser(db).savePosition(Watch("old-movie", VodKind.MOVIE, title = "Movie", watchedAt = 1), 20_000, 120_000)
            LibraryUser(db).savePosition(Watch("unresolved", VodKind.MOVIE, title = "Gone", watchedAt = 2), 30_000, 120_000)
            repo = Repository(ctx, db)
            val id = repo.sources.value.primaryId!!
            assertEquals(42L, repo.savedAt(old))
            assertEquals(channel.key, repo.firstChannels(ChannelFilter(), 10).single().channel.key)
            assertEquals("Legacy name", repo.channel(old, channel.key)?.channel?.name)
            assertEquals("Legacy category", repo.categories().first().single().title)
            assertEquals(listOf(channel.key), repo.recentKeys(old))
            assertEquals(id, repo.watch("old-movie")?.sourceId)
            assertNull(repo.watch("unresolved")?.sourceId)
            repo.selectSources(SourceScope.All)
            assertEquals(2, repo.historyList().first().size)
            val changed = old.copy(userAgent = "new-header")
            repo.updateSource(id, "Legacy", "L", changed)
            repo.loadSource(id)
            assertEquals(channel.key, repo.firstChannels(ChannelFilter(), 10).first().channel.key)
            assertEquals("Legacy name", repo.channel(id, channel.key)?.channel?.name)
            assertTrue(repo.firstChannels(ChannelFilter(group = ChannelGroup.Favorites), 10).isNotEmpty())
            assertEquals("Legacy category", repo.categories().first().single().title)
            assertNotNull(repo.watch("old-movie"))
        }
    }

    @Test fun allRefreshIsSequentialAndOneRefreshDoesNotTouchTheOtherProvider() = runBlocking {
        FakeServer { 200 to playlist }.use { server ->
            val a = repo.addSource("A", "A", Source.M3u("${server.url}/a"))
            val b = repo.addSource("B", "B", Source.M3u("${server.url}/b"))
            assertTrue(repo.refreshSources(SourceScope.All).isEmpty())
            assertEquals(listOf("/a", "/b"), server.requests.toList())
            repo.selectSources(SourceScope.One(b.id))
            assertTrue(repo.refreshSources().isEmpty())
            assertEquals(listOf("/a", "/b", "/b"), server.requests.toList())
            assertEquals(2, repo.firstChannels(ChannelFilter(a.id), 10).size)
        }
    }

    @Test fun identicalConnectionsStillHaveIndependentRegistryIdentities() = runBlocking {
        FakeServer { 200 to playlist }.use { server ->
            val source = Source.M3u("${server.url}/same")
            val a = repo.addSource("First", "A", source)
            val b = repo.addSource("Second", "B", source)
            repo.loadSource(a.id)
            repo.loadSource(b.id)
            repo.selectSources(SourceScope.All)
            assertEquals(4, repo.firstChannels(ChannelFilter(), 10).size)
            assertEquals(2, repo.firstVod(VodFilter("", VodKind.MOVIE), 10).size)
            assertEquals(setOf(a.id, b.id), repo.search("same").series.map { it.sourceId }.toSet())
            assertNull(repo.quickContinue().first())
            repo.deleteSource(a.id)
            assertEquals(2, repo.firstChannels(ChannelFilter(), 10).size)
        }
    }

    @Test fun deletionCancelsAPlaylistReadBeforeRemovingItsSnapshot() = runBlocking {
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        try {
            FakeServer { path ->
                if (path == "/slow") { started.countDown(); release.await(5, TimeUnit.SECONDS) }
                200 to playlist
            }.use { server ->
                val a = repo.addSource("A", "A", Source.M3u("${server.url}/slow"))
                val b = repo.addSource("B", "B", Source.M3u("${server.url}/fast"))
                repo.loadSource(b.id)
                val work = async(Dispatchers.IO) { repo.loadSource(a.id) }
                assertTrue(started.await(5, TimeUnit.SECONDS))
                withTimeout(5_000) { repo.deleteSource(a.id) }
                release.countDown()
                work.join()
                assertTrue(work.isCancelled)
                assertNull(PlaylistStore(db).savedAt(a.id))
                assertEquals(2, repo.firstChannels(ChannelFilter(b.id), 10).size)
            }
        } finally { release.countDown() }
    }

    @Test fun deletionCancelsBackgroundXtreamLibraryAndKeepsSharedGuide() = runBlocking {
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        try {
            FakeServer { path ->
                200 to when {
                    "get_live_categories" in path -> "[]"
                    "get_live_streams" in path -> """[{"stream_id":7,"name":"Same news"}]"""
                    "get_vod_streams" in path -> {
                        started.countDown(); release.await(5, TimeUnit.SECONDS)
                        """[{"stream_id":7,"name":"Same movie","container_extension":"mkv"}]"""
                    }
                    "action=" in path -> "[]"
                    else -> """{"user_info":{"auth":1}}"""
                }
            }.use { server ->
                val a = repo.addSource("X", "X", Source.Xtream(server.url, "fixture", "fixture"))
                val guide = repo.addEpgSource("http://shared/guide.xml")
                repo.loadSource(a.id)
                assertTrue(started.await(5, TimeUnit.SECONDS))
                withTimeout(5_000) { repo.deleteSource(a.id) }
                release.countDown()
                assertNull(LibraryStore(db).savedAt(a.id))
                assertEquals(listOf(guide.id), repo.epgSources().first().map { it.id })
                assertTrue(repo.sources.value.entries.isEmpty())
                assertNull(repo.sources.value.primaryId)
            }
        } finally { release.countDown() }
    }

    @Test fun accountCheckHasNoImportAndKeepsMissingFieldsUnknown() = runBlocking {
        FakeServer { 200 to """{"user_info":{"auth":1,"status":"Expired","exp_date":"123","is_trial":"0","active_cons":0}}""" }.use { server ->
            val a = repo.addSource("X", "X", Source.Xtream(server.url, "fixture", "fixture", userAgent = "origin"))
            val info = repo.checkAccount(a.id)!!
            assertEquals(false, info.isActive)
            assertEquals(123L, info.expiresAtEpochSeconds)
            assertEquals(false, info.isTrial)
            assertEquals(0, info.activeConnections)
            assertNull(info.maxConnections)
            assertEquals(1, server.requests.size)
            assertFalse(server.requests.single().contains("action="))
            assertEquals("origin", server.headers.take()["user-agent"])
            assertNull(repo.sourceSummaries().first().single().savedAt)
            assertNull(repo.checkAccount(Source.M3u("http://unused")))
            assertEquals(1, server.requests.size)
        }
    }
}
