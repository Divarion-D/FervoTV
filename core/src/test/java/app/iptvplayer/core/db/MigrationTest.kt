package app.iptvplayer.core.db

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import app.iptvplayer.core.loadPage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

/**
 * A database of version 1, built from its exported schema (`core/schemas/…/1.json`) the way Room 2.6 created it on
 * devices, is opened by the current version. Room checks the migrated schema against the entities on open, so a
 * migration that misses a column or index fails here; the saved channels must stay usable.
 */
@RunWith(RobolectricTestRunner::class)
class MigrationTest {
    @get:Rule val tmp = TemporaryFolder()

    /** A database file of [version] as Room created it from its exported schema, filled by [fill]. */
    private fun oldDatabase(version: Int, fill: (SQLiteDatabase) -> Unit): File {
        val file = File(tmp.root, "fervo.db")
        val schema = JSONObject(File("schemas/app.iptvplayer.core.db.AppDb/$version.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val e = entities.getJSONObject(i)
                val table = e.getString("tableName")
                db.execSQL(e.getString("createSql").replace("\${TABLE_NAME}", table))
                val indices = e.optJSONArray("indices") ?: continue
                for (j in 0 until indices.length()) db.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.version = version
            fill(db)
        }
        return file
    }

    private fun open(file: File) = Room.databaseBuilder(RuntimeEnvironment.getApplication(), AppDb::class.java, file.path)
        .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13)
        .allowMainThreadQueries()
        .build()

    @Test @org.robolectric.annotation.Config(sdk = [34])
    fun version12To13KeepsHistoryWithoutCertifyingOldCaptions() {
        val file = oldDatabase(12) { old ->
            old.execSQL("INSERT INTO watch(vkey, kind, title, position, duration, watched, watchedAt) VALUES ('old', 'MOVIE', 'PRIVATE-TOKEN.mp4', 20000, 120000, 0, 42)")
        }
        val db = open(file)
        try {
            val watch = runBlocking { LibraryUser(db).watch("old") }!!
            assertEquals("PRIVATE-TOKEN.mp4", watch.title)
            assertEquals(false, watch.titleSafe)
            assertEquals(20_000L, watch.position)
        } finally { db.close() }
    }

    @Test @org.robolectric.annotation.Config(sdk = [34])
    fun version11To12RetainsLibraryAndHistoryButLeavesOldNameOriginUnknown() {
        val file = oldDatabase(11) { old ->
            old.execSQL("INSERT INTO library(id, sourceKey, savedAt) VALUES (1, 'source', 42)")
            old.execSQL("INSERT INTO vod_category(id, libraryId, kind, name, position, ckey) VALUES (1, 1, 'SERIES', 'Shows', 0, 'category')")
            old.execSQL("""INSERT INTO vod(libraryId, categoryId, kind, position, name, title, sortName, tags, added, ckey)
                VALUES (1, 1, 'SERIES', 0, 'SYNTH-TOKEN', 'SYNTH-TOKEN', 'synthtoken', '', 42, 'series')""")
            old.execSQL("INSERT INTO watch(vkey, kind, title, position, duration, watched, watchedAt) VALUES ('episode', 'SERIES', 'Show', 20000, 120000, 0, 42)")
        }
        val db = open(file)
        try {
            val row = runBlocking { LibraryStore(db).item("source", app.iptvplayer.core.model.VodKind.SERIES, "series") }!!
            assertEquals("SYNTH-TOKEN", row.name) // Data stays intact; the API decides whether it may be displayed.
            assertEquals(null, row.nameSafe)
            assertEquals(20000L, runBlocking { LibraryUser(db).watch("episode") }!!.position)
            LibraryStore(db).import("source", "source") { sink -> sink.m3u(
                app.iptvplayer.core.model.Channel("S01E01.mp4", "https://synthetic.invalid/S01E01.mp4", "Sherlock"), app.iptvplayer.core.model.VodKind.SERIES) }
            val fresh = runBlocking { LibraryStore(db).first(VodFilter("source", app.iptvplayer.core.model.VodKind.SERIES), 10) }.single()
            assertEquals("Sherlock", fresh.name)
            assertEquals(true, fresh.nameSafe)
        } finally { db.close() }
    }

    @Test fun version10To11PreservesRecentAndRecoversOnlyKnownOrigins() {
        val a = "11111111-1111-1111-1111-111111111111"
        val b = "22222222-2222-2222-2222-222222222222"
        val file = oldDatabase(10) { old ->
            old.execSQL("INSERT INTO source(id, sourceKey, savedAt, epgUrls) VALUES (1, '$a', 42, ''), (2, '$b', 42, '')")
            old.execSQL("INSERT INTO category(id, sourceId, name, position, ckey) VALUES (1, 1, 'A', 0, 'a'), (2, 2, 'B', 0, 'b')")
            old.execSQL("""INSERT INTO channel(sourceId, categoryId, position, name, url, ckey) VALUES
                (1, 1, 0, 'Known', 'http://known', 'known'), (2, 2, 0, 'Other', 'http://other', 'other'),
                (1, 1, 1, 'Shared', 'http://shared', 'shared'), (2, 2, 1, 'Shared', 'http://shared', 'shared')""")
            old.execSQL("INSERT INTO recent(ckey, watchedAt) VALUES ('known', 1), ('other', 2), ('$a|gone', 3), ('unknown', 4), ('shared', 5)")
        }
        val db = open(file)
        try {
            val origins = db.query("SELECT ckey, sourceId FROM recent ORDER BY watchedAt", emptyArray()).use { rows ->
                buildMap<String, String?> { while (rows.moveToNext()) put(rows.getString(0), if (rows.isNull(1)) null else rows.getString(1)) }
            }
            assertEquals(mapOf("known" to a, "other" to b, "$a|gone" to a, "unknown" to null, "shared" to null), origins)
            UserStore(db).clearRecent(a)
            db.query("SELECT COUNT(*) FROM recent", emptyArray()).use { rows -> rows.moveToFirst(); assertEquals(3, rows.getInt(0)) }
        } finally { db.close() }
    }

    @Test fun version9To10KeepsHistoryWithoutGuessingItsProvider() {
        val file = oldDatabase(9) { old ->
            old.execSQL("INSERT INTO watch(vkey, kind, title, position, duration, watched, watchedAt) VALUES ('old', 'MOVIE', 'Old', 20000, 120000, 0, 42)")
        }
        val db = open(file)
        try {
            val watch = runBlocking { LibraryUser(db).watch("old") }!!
            assertEquals(20_000L, watch.position)
            assertEquals(null, watch.sourceId)
        } finally { db.close() }
    }

    @Test fun version7To8PreservesUserDataAndStoresBadges() {
        val file = oldDatabase(7) { db ->
            db.execSQL("INSERT INTO source(id, sourceKey, savedAt, epgUrls) VALUES (1, 'k', 42, '')")
            db.execSQL("INSERT INTO category(id, sourceId, name, position, ckey) VALUES (1, 1, 'News', 0, 'k|News')")
            db.execSQL("INSERT INTO channel(id, sourceId, categoryId, position, name, url, ckey) VALUES (1, 1, 1, 0, 'News', 'http://a', 'http://a')")
            db.execSQL("INSERT INTO channel_state(ckey, name, favorite) VALUES ('http://a', 'My news', 0)")
            db.execSQL("INSERT INTO recent(ckey, watchedAt) VALUES ('http://a', 1000)")
        }
        val db = open(file)
        try {
            val store = PlaylistStore(db)
            fun favorite() = runBlocking {
                loadPage { store.itemSource(ChannelFilter("k", ChannelGroup.Favorites), 0) }.data.single()
            }
            val before = favorite()
            assertEquals("My news", before.channel.name)
            assertEquals(null, before.channel.quality)
            assertEquals(null, before.channel.country)
            val tagged = app.iptvplayer.core.source.m3u.parseM3u(
                "#EXTINF:-1 tvg-quality=\"HD\" tvg-country=\"RU\" group-title=\"News\",News\nhttp://a"
            ).single()
            store.import("k") { it.channel(tagged) }
            assertEquals("HD" to "RU", favorite().channel.let { it.quality to it.country })
            assertEquals("My news", favorite().channel.name)
            assertEquals(before.channel.key, favorite().channel.key)
            assertEquals(listOf("http://a"), runBlocking { UserStore(db).recentKeys("k") })
            assertEquals("HD" to "RU", store.allChannels("k").single().let { it.quality to it.country })
        } finally {
            db.close()
        }
    }

    @Test
    fun version1To2KeepsSavedChannels() {
        val file = oldDatabase(1) { db ->

            db.execSQL("INSERT INTO source(id, sourceKey, savedAt) VALUES (1, 'k', 42)")
            db.execSQL("INSERT INTO category(id, sourceId, name, position) VALUES (1, 1, 'Новости', 0), (2, 1, 'Кино', 1)")
            db.execSQL(
                "INSERT INTO channel(id, sourceId, categoryId, position, name, url, logo, tvgId, autoLogo) VALUES " +
                    "(1, 1, 1, 0, 'Первый', 'http://a', NULL, 'one.ru', 'http://auto/1.png'), (2, 1, 2, 1, 'Ёлки', 'http://b', NULL, NULL, NULL)"
            )
            db.execSQL("INSERT INTO channel_fts(rowid, name) VALUES (1, 'первый'), (2, 'елки')")
        }

        val db = open(file)
        try {
            val store = PlaylistStore(db)
            assertEquals(42L, runBlocking { store.savedAt("k") })
            assertEquals(listOf("Новости", "Кино"), runBlocking { store.categories("k").first() }.map { it.name })
            val items = runBlocking { loadPage { store.itemSource(ChannelFilter("k", search = "елк"), 0) }.data }
            assertEquals("Ёлки", items.single().channel.name)
            assertEquals("http://b", items.single().channel.key) // user data can be attached right away
            assertEquals(2, items.single().number)

            UserStore(db).setFavorite("k", "http://a", true)
            val favorites = runBlocking { loadPage { store.itemSource(ChannelFilter("k", ChannelGroup.Favorites), 0) }.data }
            assertEquals(listOf("http://auto/1.png"), favorites.map { it.channel.autoLogo })
        } finally {
            db.close()
        }
    }

    /** P2.1: v2 → v3 adds the library; the channels, every edit, the guide and «Недавние» stay as they were. */
    @Test
    fun version2To3KeepsUserDataAndGuide() {
        val file = oldDatabase(2) { db ->
            db.execSQL("INSERT INTO source(id, sourceKey, savedAt, epgUrls) VALUES (1, 'k', 42, 'http://g/epg.xml')")
            db.execSQL("INSERT INTO category(id, sourceId, name, position, ckey) VALUES (1, 1, 'Новости', 0, 'u|Новости')")
            db.execSQL(
                "INSERT INTO channel(id, sourceId, categoryId, position, name, url, logo, tvgId, autoLogo, ckey, number, archiveDays, epgId) " +
                    "VALUES (1, 1, 1, 0, 'Первый', 'http://a', NULL, 'one', NULL, 'http://a', 1, 3, 1)"
            )
            db.execSQL("INSERT INTO channel_fts(rowid, name) VALUES (1, 'первый')")
            db.execSQL("INSERT INTO channel_state(ckey, name, hidden, favorite, epg, epgShift, logo) VALUES ('http://a', 'Мой первый', 0, 0, 'one', 30, NULL)")
            db.execSQL("INSERT INTO category_state(ckey, name, hidden, position) VALUES ('u|Новости', 'Главное', 0, 0)")
            db.execSQL("INSERT INTO collection(id, name, position) VALUES (1, 'Вечер', 0)")
            db.execSQL("INSERT INTO collection_channel(collectionId, ckey, position) VALUES (1, 'http://a', 0)")
            db.execSQL("INSERT INTO recent(ckey, watchedAt) VALUES ('http://a', 1000)")
            db.execSQL("INSERT INTO epg_source(id, url, userAgent, refresh, refreshDays, shift, position, savedAt, attemptAt, status) VALUES (1, 'http://g/epg.xml', NULL, 'DAILY', 3, NULL, 0, 40, 40, NULL)")
            db.execSQL("INSERT INTO epg_channel(id, sourceId, xmltvId, names, icon) VALUES (1, 1, 'one', 'Первый', NULL)")
            db.execSQL("INSERT INTO programme(id, channelId, start, stop, title, description) VALUES (1, 1, 0, 9000000000000, 'Новости', NULL)")
        }
        val db = open(file)
        try {
            val store = PlaylistStore(db)
            val item = runBlocking { loadPage { store.itemSource(ChannelFilter("k", ChannelGroup.Favorites), 0) }.data }.single()
            assertEquals("Мой первый" to "Новости", item.channel.name to item.now?.title)
            assertEquals(listOf("Главное"), runBlocking { store.categories("k").first() }.map { it.title })
            assertEquals(listOf("http://a"), runBlocking { UserStore(db).recentKeys("k") })
            val collection = runBlocking { UserStore(db).collections().first() }.single()
            assertEquals("Вечер", collection.name)
            assertEquals(1, runBlocking { loadPage { store.itemSource(ChannelFilter("k", ChannelGroup.Collection(collection.id)), 0) }.data }.size)
            assertEquals(listOf("http://g/epg.xml"), runBlocking { EpgStore(db).sources().first() }.map { it.url })

            // The new tables work at once.
            LibraryStore(db).import("k", "u") { it.item(app.iptvplayer.core.model.VodEntry(app.iptvplayer.core.model.VodKind.MOVIE, "m", "Фильм", "Кино", "http://m")) }
            LibraryUser(db).setFavorite("m", true)
            assertEquals(listOf("Фильм"), runBlocking {
                LibraryStore(db).first(VodFilter("k", app.iptvplayer.core.model.VodKind.MOVIE, VodGroup.Favorites), 10)
            }.map { it.name })
        } finally {
            db.close()
        }
    }

    @Test
    fun version4To5IndexesSavedGuideAndKeepsTheIndexInSync() {
        val file = oldDatabase(4) { db ->
            db.execSQL("INSERT INTO programme(id, channelId, start, stop, title, description) VALUES (1, 1, 0, 100, 'Ёлки-палки', NULL)")
        }
        val db = open(file)
        try {
            fun titles(query: String): List<String> = db.query(
                "SELECT p.title FROM programme p JOIN programme_fts f ON f.rowid = p.id WHERE programme_fts MATCH ?", arrayOf(query),
            ).use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }
            assertEquals(listOf("Ёлки-палки"), titles("елк* пал*"))
            db.epg().insertProgrammes(listOf(ProgrammeRow(channelId = 2, start = 0, stop = 100, title = "Человек-паук", description = null)))
            assertEquals(listOf("Человек-паук"), titles("челов* пау*"))
            db.epg().deleteChannelProgrammes(2)
            assertEquals(emptyList<String>(), titles("челов* пау*"))
        } finally {
            db.close()
        }
    }

    /**
     * LIVE-008: v3 → v4 names the favourites after their channels in the saved source; one whose channel is gone keeps
     * no name and still works by key. The saved channels can be found by name at once.
     */
    @Test
    fun version3To4NamesFavorites() {
        val file = oldDatabase(3) { db ->
            db.execSQL("INSERT INTO source(id, sourceKey, savedAt, epgUrls) VALUES (1, 'k', 42, '')")
            db.execSQL("INSERT INTO category(id, sourceId, name, position, ckey) VALUES (1, 1, 'Новости', 0, 'u|Новости')")
            db.execSQL(
                "INSERT INTO channel(id, sourceId, categoryId, position, name, url, logo, tvgId, autoLogo, ckey, number, archiveDays, epgId) " +
                    "VALUES (1, 1, 1, 0, 'Первый HD', 'http://a', NULL, NULL, NULL, 'http://a', NULL, 0, NULL), " +
                    "(2, 1, 1, 1, 'Ёлки', 'http://b', NULL, NULL, NULL, 'http://b', NULL, 0, NULL)"
            )
            db.execSQL("INSERT INTO channel_fts(rowid, name) VALUES (1, 'первый hd'), (2, 'елки')")
            db.execSQL(
                "INSERT INTO channel_state(ckey, name, hidden, favorite, epg, epgShift, logo) VALUES " +
                    "('http://a', 'Мой первый', 0, 1, NULL, NULL, NULL), ('http://b', NULL, 0, 0, NULL, NULL, NULL), " +
                    "('http://gone', NULL, 0, 2, NULL, NULL, NULL)"
            )
        }
        val db = open(file)
        try {
            val states = db.user().allChannelStates().associate { it.ckey to (it.favoriteName to it.favoriteMatch) }
            assertEquals(mapOf("http://a" to ("Первый HD" to "первыйhd"), "http://b" to ("Ёлки" to "елки"), "http://gone" to (null to null)), states)
            val store = PlaylistStore(db)
            val favorites = { key: String -> runBlocking { loadPage { store.itemSource(ChannelFilter(key, ChannelGroup.Favorites), 0) }.data }.map { it.channel.name } }
            assertEquals(listOf("Ёлки", "Мой первый"), favorites("k"))

            // Another playlist: the favourites are found there by name; the one known by key only comes back with its channel.
            store.import("k2") { i ->
                i.channel(app.iptvplayer.core.model.Channel("ПЕРВЫЙ-HD", "http://x/1", "Эфир"))
                i.channel(app.iptvplayer.core.model.Channel("Канал", "http://gone", "Эфир"))
            }
            assertEquals(listOf("ПЕРВЫЙ-HD", "Канал"), favorites("k2"))
        } finally {
            db.close()
        }
    }
}
