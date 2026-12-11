package app.iptvplayer.core.db

import app.iptvplayer.core.model.SourceEntry

/** Adopt only the registry's explicit legacy aliases. Never guess a provider from a hash or a URL. */
internal fun AppDb.adoptSources(entries: List<SourceEntry>) = runInTransaction {
    val sql = openHelper.writableDatabase
    for (entry in entries) {
        entry.legacyCacheKey?.let { old ->
            for (table in listOf("source", "library")) {
                sql.execSQL("UPDATE $table SET sourceKey = ? WHERE sourceKey = ? AND NOT EXISTS (SELECT 1 FROM $table WHERE sourceKey = ?)",
                    arrayOf(entry.id, old, entry.id))
            }
        }
        // Bounded SQL backfill: unknown old history stays visible in All, without invented provenance.
        sql.execSQL("""UPDATE watch SET sourceId = ? WHERE sourceId IS NULL AND
            (SELECT COUNT(DISTINCT l.sourceKey) FROM library l JOIN vod v ON v.libraryId = l.id
             WHERE l.savedAt IS NOT NULL AND v.ckey = COALESCE(watch.seriesKey, watch.vkey)) = 1 AND
            EXISTS (SELECT 1 FROM library l JOIN vod v ON v.libraryId = l.id
             WHERE l.savedAt IS NOT NULL AND l.sourceKey = ? AND v.ckey = COALESCE(watch.seriesKey, watch.vkey))""",
            arrayOf(entry.id, entry.id))
    }
}
