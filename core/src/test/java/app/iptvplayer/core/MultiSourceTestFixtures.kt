package app.iptvplayer.core

import android.database.sqlite.SQLiteDatabase
import app.iptvplayer.core.model.Source
import app.iptvplayer.core.source.cacheKey
import app.iptvplayer.core.source.userKey
import java.io.File
import org.json.JSONObject

internal val multiSourcePlaylist = """#EXTM3U
    #EXTINF:-1 tvg-id="news" tvg-chno="7" group-title="Same",Same news
    http://stream/shared.ts
    #EXTINF:-1 tvg-id="news" tvg-chno="7" group-title="Same",Same news
    http://stream/shared.ts
    #EXTINF:-1 type="movie" group-title="Same",Same movie
    http://stream/shared.mkv
    #EXTINF:-1 type="series" group-title="Same",Same show S01E01 Pilot
    http://stream/episode.mkv
""".trimIndent()

internal const val multiSourceNow = 1_797_163_200_000L // 2026-12-13T12:00:00Z

internal val multiSourceGuide = """<tv><channel id="news"><display-name>Same news</display-name></channel>
    <programme start="20261213110000 +0000" stop="20261213130000 +0000" channel="news"><title>Shared bulletin</title></programme></tv>""".trimIndent()

/** Use the exported old schema, so Room validates the actual migrations before Repository adopts its keys. */
internal fun legacyMultiSourceDatabase(file: File, version: Int, source: Source.M3u) {
    val schema = JSONObject(File("schemas/app.iptvplayer.core.db.AppDb/$version.json").readText()).getJSONObject("database")
    SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
        val entities = schema.getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val entity = entities.getJSONObject(i)
            val table = entity.getString("tableName")
            db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
            val indices = entity.getJSONArray("indices")
            for (j in 0 until indices.length()) {
                db.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
            }
        }
        val setup = schema.getJSONArray("setupQueries")
        for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
        db.version = version
        db.execSQL("INSERT INTO source(id, sourceKey, savedAt) VALUES (1, ?, 42)", arrayOf(source.cacheKey()))
        db.execSQL("INSERT INTO category(id, sourceId, name, position, ckey) VALUES (1, 1, 'Same', 0, ?)", arrayOf("${source.userKey()}|Same"))
        db.execSQL("""INSERT INTO channel(id, sourceId, categoryId, position, name, url, ckey, tvgId, number)
            VALUES (1, 1, 1, 0, 'Same news', 'http://stream/shared.ts', 'http://stream/shared.ts', 'news', 7)""")
        db.execSQL("INSERT INTO channel_fts(rowid, name) VALUES (1, 'same news')")
        db.execSQL("""INSERT INTO channel_state(ckey, name, favorite, favoriteName, favoriteMatch, epgShift)
            VALUES ('http://stream/shared.ts', 'Legacy news', 0, 'Same news', 'samenews', 15)""")
        db.execSQL("INSERT INTO category_state(ckey, name) VALUES (?, 'Legacy group')", arrayOf("${source.userKey()}|Same"))
        db.execSQL("INSERT INTO recent(ckey, watchedAt) VALUES ('http://stream/shared.ts', 42), ('unresolved-channel', 43)")
        db.execSQL("INSERT INTO library(id, sourceKey, savedAt) VALUES (1, ?, 42)", arrayOf(source.cacheKey()))
        db.execSQL("INSERT INTO vod_category(id, libraryId, kind, name, position, ckey) VALUES (1, 1, 'MOVIE', 'Same', 0, ?)", arrayOf("${source.userKey()}|MOVIE|Same"))
        db.execSQL("""INSERT INTO vod(id, libraryId, categoryId, kind, position, name, title, sortName, tags, url, added, ckey)
            VALUES (1, 1, 1, 'MOVIE', 0, 'Same movie', 'Same movie', 'same movie', '', 'http://stream/shared.mkv', 42, 'http://stream/shared.mkv')""")
        db.execSQL("INSERT INTO vod_fts(rowid, name) VALUES (1, 'same movie')")
        db.execSQL("INSERT INTO vod_state(vkey, name, favorite) VALUES ('http://stream/shared.mkv', 'Legacy movie', 0)")
        db.execSQL("""INSERT INTO watch(vkey, kind, title, position, duration, watched, watchedAt)
            VALUES ('http://stream/shared.mkv', 'MOVIE', 'Same movie', 20000, 120000, 0, 42),
                   ('unresolved-movie', 'MOVIE', 'Gone', 30000, 120000, 0, 43)""")
    }
}
