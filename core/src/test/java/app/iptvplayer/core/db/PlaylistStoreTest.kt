package app.iptvplayer.core.db

import androidx.paging.PagingSource
import androidx.room.Room
import androidx.room.RoomDatabase
import app.iptvplayer.core.Repository
import app.iptvplayer.core.model.ChannelSort
import java.util.concurrent.Executor
import app.iptvplayer.core.SyntheticM3u
import app.iptvplayer.core.loadPage
import app.iptvplayer.core.migrateLegacyCache
import app.iptvplayer.core.model.Channel
import app.iptvplayer.core.source.encodePlaylist
import app.iptvplayer.core.source.m3u.parseM3u
import app.iptvplayer.core.usedHeap
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File
import java.io.IOException

/** Room on Robolectric's SQLite: the real schema, FTS and paging queries, on the JVM. */
@RunWith(RobolectricTestRunner::class)
class PlaylistStoreTest {
    @get:Rule val tmp = TemporaryFolder()

    private lateinit var db: AppDb
    private lateinit var store: PlaylistStore
    @Volatile private var expectRangeTransaction = false
    private var rangeQueries = 0
    private val rangeWriteSizes = mutableListOf<Int>()
    @Volatile private var failRangeWriteAt: Int? = null

    @Before
    fun open() {
        // A file, not an in-memory database: WAL and the page cache behave as on a device.
        db = Room.databaseBuilder(RuntimeEnvironment.getApplication(), AppDb::class.java, File(tmp.root, "t.db").path)
            .allowMainThreadQueries()
            .setQueryCallback(object : RoomDatabase.QueryCallback {
                override fun onQuery(sqlQuery: String, bindArgs: List<Any?>) {
                    if (expectRangeTransaction && sqlQuery.startsWith("UPDATE channel_state SET hidden")) {
                        assertTrue(db.inTransaction())
                        assertTrue("One hidden bind plus at most 500 keys", bindArgs.size <= 501)
                        rangeWriteSizes += bindArgs.size
                        check(rangeWriteSizes.size != failRangeWriteAt) { "Injected range batch failure" }
                    }
                    if (expectRangeTransaction && sqlQuery.contains("FROM channel ch")) {
                        assertTrue("Range reads must share the write transaction", db.inTransaction())
                        rangeQueries++
                    }
                }
            }, Executor { it.run() })
            .build()
        store = PlaylistStore(db)
    }

    @After
    fun close() = db.close()

    private val sample = listOf(
        Channel("Первый", "http://a", "Новости", logo = "http://l/1.png", tvgId = "one.ru"),
        Channel("Ёлки ТВ", "http://b", "Кино"),
        Channel("Второй", "http://c", "Новости"),
        Channel("Матч! Футбол 1", "http://d", "Спорт"),
    )

    private fun importSample(key: String = "k", channels: List<Channel> = sample) =
        store.import(key, savedAt = 42) { import ->
            import.category("Новости")
            import.category("Пусто")
            channels.forEach(import::channel)
        }

    private fun page(f: ChannelFilter, size: Int = 100) = runBlocking {
        val p = loadPage(size) { store.itemSource(f, 0) }
        PagingSource.LoadResult.Page(p.data.map { it.channel }, p.prevKey, p.nextKey, p.itemsBefore, p.itemsAfter)
    }

    private fun names(f: ChannelFilter) = page(f).data.map { it.name }

    private fun rows(table: String) = db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM $table").use {
        it.moveToFirst()
        it.getInt(0)
    }

    private fun applyHiddenRange(
        f: ChannelFilter, start: String?, startOccurrence: Int, end: String, endOccurrence: Int, hidden: Boolean = true,
    ) {
        val queriesBefore = rangeQueries
        expectRangeTransaction = true
        try {
            runBlocking {
                Repository(RuntimeEnvironment.getApplication(), db)
                    .setHiddenRange(f, start, startOccurrence, end, endOccurrence, hidden)
            }
        } finally {
            expectRangeTransaction = false
        }
        assertTrue("The real Repository range path must read inside its transaction", rangeQueries > queriesBefore)
    }

    @Test fun radioRoundtripUsesBothQueriesAndRefreshKeepsUserData() {
        val original = sample.first().copy(radio = true)
        importSample(channels = listOf(original))
        val filter = ChannelFilter("k")
        assertTrue(page(filter).data.single().radio)
        assertTrue(store.allChannels("k").single().radio)
        UserStore(db).setFavorite("k", original.key, true)
        importSample(channels = listOf(original.copy(name = "Updated")))
        val refreshed = page(filter.copy(group = ChannelGroup.Favorites)).data.single()
        assertEquals(original.key, refreshed.key)
        assertTrue(refreshed.radio)
        importSample(channels = listOf(original.copy(radio = false)))
        assertFalse(page(filter).data.single().radio)
    }

    @Test fun radioMigrationPreservesVersion8RowsAndDefaultsToVideo() {
        val file = File(tmp.root, "v8.db")
        val schema = org.json.JSONObject(File("schemas/app.iptvplayer.core.db.AppDb/8.json").readText()).getJSONObject("database")
        android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                old.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                val indices = entity.optJSONArray("indices") ?: continue
                for (j in 0 until indices.length()) old.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) old.execSQL(setup.getString(i))
            old.execSQL("INSERT INTO source(id, sourceKey, savedAt, epgUrls) VALUES (1, 'k', 42, '')")
            old.execSQL("INSERT INTO category(id, sourceId, name, position, ckey) VALUES (1, 1, 'News', 0, 'k|News')")
            old.execSQL("INSERT INTO channel(id, sourceId, categoryId, position, name, url, ckey) VALUES (1, 1, 1, 0, 'News', 'http://a', 'http://a')")
            old.execSQL("INSERT INTO channel_state(ckey, name, favorite) VALUES ('http://a', 'My news', 0)")
            old.execSQL("INSERT INTO recent(ckey, watchedAt) VALUES ('http://a', 1000)")
            old.version = 8
        }
        val migrated = Room.databaseBuilder(RuntimeEnvironment.getApplication(), AppDb::class.java, file.path)
            .addMigrations(MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13).allowMainThreadQueries().build()
        try {
            val row = runBlocking { loadPage { PlaylistStore(migrated).itemSource(ChannelFilter("k", ChannelGroup.Favorites), 0) } }.data.single()
            assertFalse(row.channel.radio)
            assertEquals("My news", row.channel.name)
            assertEquals("http://a", row.channel.key)
            assertEquals(listOf("http://a"), runBlocking { UserStore(migrated).recentKeys("k") })
        } finally { migrated.close() }
    }

    @Test fun hiddenRangeChunksLargeUpdatesAndRollsBackTogether() {
        importSample(channels = (0..1000).map { Channel("Channel $it", "key$it", "News") })
        val f = ChannelFilter("k", ChannelGroup.Category("News"), visibility = Visibility.ALL)
        applyHiddenRange(f, "key0", 0, "key1000", 0)
        assertEquals(listOf(501, 501, 2), rangeWriteSizes)
        assertEquals(1001, runBlocking { store.countOf(f.copy(visibility = Visibility.HIDDEN)) })

        rangeWriteSizes.clear()
        applyHiddenRange(f, "key1000", 0, "key0", 0, hidden = false)
        assertEquals(listOf(501, 501, 2), rangeWriteSizes)
        assertEquals(1001, runBlocking { store.countOf(f.copy(visibility = Visibility.VISIBLE)) })

        rangeWriteSizes.clear()
        failRangeWriteAt = 2
        val failure = runCatching { applyHiddenRange(f, "key0", 0, "key1000", 0) }.exceptionOrNull()
        assertTrue(failure is IllegalStateException && failure.message == "Injected range batch failure")
        assertEquals(0, runBlocking { store.countOf(f.copy(visibility = Visibility.HIDDEN)) })
    }

    @Test fun hiddenRangeUsesSortOccurrencesAndMissingAnchorsAtomically() {
        importSample(channels = listOf(
            Channel("Echo", "e", "News"), Channel("Delta", "dup", "News"),
            Channel("Alpha", "a", "News"), Channel("Bravo", "dup", "News"),
            Channel("Charlie", "c", "News"), Channel("Outside", "x", "Other"),
        ))
        val f = ChannelFilter("k", ChannelGroup.Category("News"), sort = ChannelSort.NAME, visibility = Visibility.ALL)
        // Delta is occurrence 0 in provider order, even though NAME sorting puts Bravo before it.
        applyHiddenRange(f, "dup", 0, "e", 0)
        assertEquals(listOf("Bravo", "Delta", "Echo"), names(f.copy(visibility = Visibility.HIDDEN)))
        assertEquals(listOf("Alpha", "Charlie"), names(f.copy(visibility = Visibility.VISIBLE)))
        assertEquals(listOf("Outside"), names(ChannelFilter("k", ChannelGroup.Category("Other"))))

        applyHiddenRange(f.copy(visibility = Visibility.VISIBLE), "missing", 0, "c", 0)
        assertEquals(listOf("Alpha"), names(f.copy(visibility = Visibility.VISIBLE)))
        applyHiddenRange(f, "a", 0, "removed", 0)
        assertEquals(listOf("Alpha"), names(f.copy(visibility = Visibility.VISIBLE)))
        applyHiddenRange(f, null, 0, "dup", 1, hidden = false)
        assertEquals(listOf("Alpha", "Bravo", "Delta"), names(f.copy(visibility = Visibility.VISIBLE)))
    }

    @Test fun hiddenRangeUsesManualSearchOrderAfterRefresh() {
        val channels = listOf(
            Channel("Keep1", "a", "News"), Channel("Ignore", "b", "News"),
            Channel("Keep2", "c", "News"), Channel("Keep3", "d", "News"), Channel("Keep4", "e", "News"),
            Channel("KeepOutside", "x", "Other"),
        )
        importSample(channels = channels)
        val user = UserStore(db)
        user.reorder("k", ChannelGroup.Category("News"), listOf("e", "c", "a", "b", "d"))
        importSample(channels = listOf(Channel("New", "new", "News")) + channels)
        val f = ChannelFilter("k", ChannelGroup.Category("News"), search = "Keep", visibility = Visibility.ALL)
        assertEquals(listOf("Keep4", "Keep2", "Keep1", "Keep3"), names(f))
        applyHiddenRange(f, "d", 0, "c", 0)
        assertEquals(listOf("Keep2", "Keep1", "Keep3"), names(f.copy(visibility = Visibility.HIDDEN)))
        assertEquals(listOf("New", "Ignore", "Keep4", "KeepOutside"), names(ChannelFilter("k")))

        user.setHidden(listOf("a", "c", "d"), false)
        importSample(channels = channels.filter { it.url != "c" })
        applyHiddenRange(f, "c", 0, "a", 0)
        assertEquals(listOf("Keep1"), names(f.copy(visibility = Visibility.HIDDEN)))
        importSample(channels = channels.filter { it.url != "c" && it.url != "a" })
        applyHiddenRange(f, "e", 0, "a", 0)
        assertTrue(names(f.copy(visibility = Visibility.HIDDEN)).isEmpty())
    }

    @Test
    fun importThenReadCategoriesFilterAndSearch() {
        val numbered = sample.map { if (it.name == "Второй") it.copy(number = 303) else it }
        assertEquals(4, importSample(channels = numbered))
        assertEquals(42L, runBlocking { store.savedAt("k") })

        // Provider order (pre-registered first), counts, empty categories hidden.
        assertEquals(
            listOf(CategoryCount("Новости", 2), CategoryCount("Кино", 1), CategoryCount("Спорт", 1)),
            runBlocking { store.categories("k").first() },
        )

        val all = ChannelFilter("k")
        assertEquals(sample.map { it.name }, names(all))
        assertEquals(sample[0], page(all).data[0].copy(id = 0))
        assertEquals(listOf("Первый", "Второй"), names(ChannelFilter("k", group = ChannelGroup.Category("Новости"))))

        // FTS: case, ё/е, word prefixes, several words; inside the selected category only.
        assertEquals(listOf("Ёлки ТВ"), names(ChannelFilter("k", search = "елки")))
        assertEquals(listOf("Ёлки ТВ"), names(ChannelFilter("k", search = "ЁЛ")))
        assertEquals(listOf("Матч! Футбол 1"), names(ChannelFilter("k", search = "фут 1")))
        assertEquals(emptyList<String>(), names(ChannelFilter("k", group = ChannelGroup.Category("Новости"), search = "матч")))
        assertEquals(emptyList<String>(), names(ChannelFilter("k", search = "торой"))) // prefix, not substring
        assertEquals(sample.map { it.name }, names(ChannelFilter("k", search = " !! "))) // nothing to search for

        // Player: channel by position in the filtered list.
        val filtered = runBlocking { store.channelAt(ChannelFilter("k", group = ChannelGroup.Category("Новости")), 1) }
        assertEquals("Второй", filtered?.channel?.name)
        assertEquals(303, filtered?.number) // provider number, not position 2 in this category
        assertNull(runBlocking { store.channelAt(all, 4) })

        // Another source key sees nothing.
        assertNull(runBlocking { store.savedAt("other") })
        assertEquals(emptyList<String>(), names(ChannelFilter("other")))
    }

    @Test
    fun duplicateOccurrenceSurvivesRefreshAndCategoryFiltering() {
        val repeated = listOf(sample[0], sample[1], sample[0].copy(name = "Again", group = "Other"))
        importSample(channels = repeated)
        val filter = ChannelFilter("k")
        val key = sample[0].key
        assertEquals(listOf(0, 0, 1), runBlocking { store.first(filter, 10) }.map { it.occurrence })
        assertEquals(0, runBlocking { store.indexOf(filter, key) })
        assertEquals(2, runBlocking { store.indexOf(filter, key, 1) })
        importSample(channels = listOf(Channel("Inserted", "http://new", "Other")) + repeated)
        assertEquals(3, runBlocking { store.indexOf(filter, key, 1) })
        val category = filter.copy(group = ChannelGroup.Category("Other"))
        assertEquals(1, runBlocking { store.indexOf(category, key, 1) })
        assertEquals(1, runBlocking { store.first(category, 10) }.last().occurrence)
        assertNull(runBlocking { store.indexOf(filter, key, 2) })
    }

    @Test
    fun emptyOrFailedImportKeepsSavedChannels() {
        importSample()
        assertTrue(runCatching { store.import("k") { } }.exceptionOrNull() is IOException)
        val failure = runCatching {
            store.import("k") { import ->
                repeat(2_500) { import.channel(Channel("x$it", "http://x/$it", "g")) } // two batches already written
                throw IOException("обрыв связи")
            }
        }
        assertEquals("обрыв связи", failure.exceptionOrNull()?.message)

        assertEquals(42L, runBlocking { store.savedAt("k") })
        assertEquals(sample.map { it.name }, names(ChannelFilter("k")))
        assertEquals(4, rows("channel")) // the partial import is gone
        assertEquals(4, rows("channel_fts"))
    }

    @Test
    fun savedChannelsStayVisibleUntilTheNewImportFinishes() {
        importSample()
        store.import("k") { import ->
            repeat(2_500) { import.channel(Channel("Новый $it", "http://n/$it", "g")) }
            assertEquals(sample.map { it.name }, names(ChannelFilter("k")))
        }
        assertEquals(2_500, page(ChannelFilter("k")).run { data.size + itemsAfter })
        assertEquals(listOf("Новый 2499"), names(ChannelFilter("k", search = "новый 2499")))
        assertEquals(2_500, rows("channel")) // the previous import is deleted
        assertEquals(2_500, rows("channel_fts"))
    }

    @Test
    fun importsKeepIndependentSourceSnapshots() {
        val a = sample[0].copy(name = "Alpha")
        val b = listOf(sample[1].copy(name = "Beta"), a.copy(group = "Other"), a)
        importSample("a", listOf(a))
        importSample("b", b)
        val bSnapshot = page(ChannelFilter("b")).data
        assertEquals(listOf("Alpha"), names(ChannelFilter("a")))
        assertEquals(b, bSnapshot.map { it.copy(id = 0) })
        assertEquals(42L, runBlocking { store.savedAt("a") })
        store.import("a", savedAt = 84) { import ->
            import.channel(a.copy(name = "Updated"))
            import.flush()
            assertEquals(listOf("Alpha"), names(ChannelFilter("a")))
            assertEquals(bSnapshot, page(ChannelFilter("b")).data)
        }
        assertEquals(84L, runBlocking { store.savedAt("a") })
        assertEquals(42L, runBlocking { store.savedAt("b") })
        assertEquals(listOf("Updated"), names(ChannelFilter("a")))
        assertTrue(names(ChannelFilter("a", search = "alpha")).isEmpty())
        assertEquals(listOf("Beta"), names(ChannelFilter("b", search = "beta")))
        assertEquals(bSnapshot, page(ChannelFilter("b")).data)
        assertEquals(2, rows("source"))
        assertEquals(4, rows("channel"))
        assertEquals(4, rows("channel_fts"))
    }

    @Test
    fun failedAndCancelledImportsKeepAllAcceptedSnapshots() {
        importSample("a", listOf(sample[0]))
        importSample("b", listOf(sample[1]))
        for (key in listOf("b", "new")) {
            for (error in listOf(IOException("failure"), CancellationException("cancelled"))) {
                val failure = runCatching {
                    store.import(key) { import ->
                        import.channel(sample[2])
                        import.flush()
                        throw error
                    }
                }
                assertEquals(error, failure.exceptionOrNull())
                assertEquals(listOf(sample[0].name), names(ChannelFilter("a")))
                assertEquals(listOf(sample[1].name), names(ChannelFilter("b")))
                assertEquals(42L, runBlocking { store.savedAt("b") })
                assertNull(runBlocking { store.savedAt("new") })
                assertEquals(2, rows("source"))
                assertEquals(2, rows("channel_fts"))
            }
        }
        // A killed process leaves an unfinished snapshot; recovering it must keep both accepted ones.
        val abandoned = db.playlist().insertSource(SourceRow(sourceKey = "a", savedAt = null))
        store.Import(abandoned, "a", EpgStore(db).index()).apply { channel(sample[2]); flush() }
        importSample("b", listOf(sample[1]))
        assertTrue(db.playlist().unfinishedSources().isEmpty())
        assertEquals(listOf(sample[0].name), names(ChannelFilter("a")))
        assertEquals(2, rows("channel"))
        assertEquals(2, rows("channel_fts"))
    }

    @Test
    fun deletingSourceKeepsOtherCatalogAndUserData() {
        val epg = EpgStore(db)
        val guide = epg.addSource("http://fixture/guide.xml")
        val a = sample[0].copy(name = "Alpha")
        val b = sample[0].copy(name = "Beta", url = "http://b", key = "http://b")
        for ((key, channel) in listOf("a" to a, "b" to b)) {
            store.import(key, savedAt = 42) { import ->
                import.epgUrls(listOf(guide.url))
                import.channel(channel)
            }
        }
        epg.import(guide.id, """<tv><channel id="one.ru"><display-name>News</display-name></channel>
            <programme channel="one.ru" start="20261211000000 +0000" stop="20261211010000 +0000"><title>News</title></programme></tv>""".byteInputStream(), days = 1, now = java.time.Instant.parse("2026-12-11T00:00:00Z").toEpochMilli())
        val user = UserStore(db)
        for ((key, channel) in listOf("a" to a, "b" to b)) {
            user.setFavorite(key, channel.key, true)
            user.rename(channel.key, "My ${channel.name}")
            user.renameCategory(key, channel.group, "My group")
            user.watched(channel.key, 100)
        }
        val before = user.dump()
        val recent = runBlocking { user.recent("b") }
        val schedule = runBlocking { store.schedule("b", b.key, 0, 0, Long.MAX_VALUE) }
        assertEquals(1, schedule.size)
        // Include an abandoned snapshot of A in the explicit deletion.
        db.playlist().insertSource(SourceRow(sourceKey = "a", savedAt = null))
        store.delete("a")
        store.delete("a")
        store.delete("missing")
        assertNull(runBlocking { store.savedAt("a") })
        assertTrue(names(ChannelFilter("a")).isEmpty())
        assertTrue(db.playlist().snapshots("a").isEmpty())
        assertEquals(listOf("My Beta"), names(ChannelFilter("b", search = "beta")))
        assertEquals(listOf("My Beta"), names(ChannelFilter("b", ChannelGroup.Favorites)))
        assertEquals(before, user.dump())
        assertEquals(recent, runBlocking { user.recent("b") })
        assertEquals(schedule, runBlocking { store.schedule("b", b.key, 0, 0, Long.MAX_VALUE) })
        assertEquals(listOf(guide.id), runBlocking { epg.sources().first() }.map { it.id })
        assertEquals(listOf(guide.url), runBlocking { store.epgUrls("b") })
        assertEquals(42L, runBlocking { store.savedAt("b") })
        assertEquals(1, rows("source"))
        assertEquals(1, rows("category"))
        assertEquals(1, rows("channel"))
        assertEquals(1, rows("channel_fts"))
    }

    @Test
    fun autoLogosAreStoredNextToChannels() {
        importSample()
        assertEquals(1 to 4, store.applyAutoLogos("k") { if (it.tvgId == "one.ru") "http://auto/1.png" else null })
        assertEquals("http://auto/1.png", runBlocking { store.channelAt(ChannelFilter("k"), 0) }?.channel?.autoLogo)
        assertEquals(0 to 4, store.applyAutoLogos("k") { null }) // logos off
        assertNull(runBlocking { store.channelAt(ChannelFilter("k"), 0) }?.channel?.autoLogo)
    }

    @Test
    fun legacyPlaylistTsvMovesIntoTheDatabase() {
        val dir = tmp.newFolder()
        File(dir, "playlist.tsv").writeText(encodePlaylist("k", 1234L, sample))
        File(dir, "playlist.tsv.tmp").writeText("half-written")

        migrateLegacyCache(dir, store)

        assertEquals(1234L, runBlocking { store.savedAt("k") }) // the refresh schedule carries on
        assertEquals(sample, page(ChannelFilter("k")).data.map { it.copy(id = 0) })
        assertEquals(listOf("Новости", "Кино", "Спорт"), runBlocking { store.categories("k").first() }.map { it.name })
        assertFalse(File(dir, "playlist.tsv").exists())
        assertFalse(File(dir, "playlist.tsv.tmp").exists())

        // Damaged file: dropped, the saved channels stay.
        File(dir, "playlist.tsv").writeText("garbage\nlines")
        migrateLegacyCache(dir, store)
        assertFalse(File(dir, "playlist.tsv").exists())
        assertEquals(1234L, runBlocking { store.savedAt("k") })
    }

    /**
     * SRC-006: 100 000 channels, generated while being read, go into the database with a 256 MB test heap
     * (core/build.gradle.kts). Live heap after GC is sampled every 10 000 channels: it must not grow with the
     * import (the channels themselves would take ~40 MB).
     */
    @Test
    fun hundredThousandChannelsWithoutMemoryGrowth() {
        val samples = ArrayList<Long>()
        val start = System.nanoTime()
        val count = store.import("big") { import ->
            parseM3u(SyntheticM3u(100_000), "http://h/list.m3u") { ch ->
                import.channel(ch)
                if (import.count % 10_000 == 0) samples += usedHeap()
            }
        }
        val importMs = (System.nanoTime() - start) / 1_000_000
        assertEquals(100_000, count)
        val growth = samples.max() - samples.first()
        println("100k import: $importMs ms (incl. ${samples.size} forced GCs), heap growth ${growth / 1024} KB")
        assertTrue("heap grew by ${growth / 1024} KB", growth < 8L * 1024 * 1024)

        val cats = runBlocking { store.categories("big").first() }
        assertEquals(50, cats.size)
        assertTrue(cats.all { it.count == 2_000 })

        val t = System.nanoTime()
        val found = names(ChannelFilter("big", search = "канал 4242"))
        println("FTS search over 100k: ${(System.nanoTime() - t) / 1_000_000} ms")
        assertEquals(listOf("Канал 4242 HD") + (0..9).map { "Канал 4242$it HD" }, found)
        assertEquals("Канал 99999 HD", runBlocking { store.channelAt(ChannelFilter("big"), 99_999) }?.channel?.name)
    }
}
