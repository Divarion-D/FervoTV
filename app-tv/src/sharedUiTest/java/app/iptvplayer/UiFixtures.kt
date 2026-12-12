package app.iptvplayer

import android.content.Context
import android.content.SharedPreferences
import app.iptvplayer.core.Repository
import app.iptvplayer.core.db.AppDb
import app.iptvplayer.core.db.LibraryStore
import app.iptvplayer.core.db.LibraryUser
import app.iptvplayer.core.db.PlaylistStore
import app.iptvplayer.core.db.Watch
import app.iptvplayer.core.model.Channel
import app.iptvplayer.core.model.EpisodeEntry
import app.iptvplayer.core.model.PlaylistRefresh
import app.iptvplayer.core.model.Source
import app.iptvplayer.core.model.SourceEntry
import app.iptvplayer.core.model.SourceRegistryState
import app.iptvplayer.core.model.SourceScope
import app.iptvplayer.core.model.VodEntry
import app.iptvplayer.core.model.VodKind
import app.iptvplayer.core.source.cacheKey
import app.iptvplayer.core.source.SourceRegistry
import app.iptvplayer.core.source.userKey
import java.net.URI

internal object UiFixtures {
    private const val SAVED_AT = 1_700_000_000_000L

    private val preferenceNames = listOf("iptv", "settings", "series", "player_memory", "broken_logos")

    fun <T> withFixture(context: Context, baseUrl: String, db: AppDb, block: () -> T): T {
        requireUiTestPackage(context.packageName)
        normalizedBaseUrl(baseUrl)
        val saved = preferenceNames.associateWith { name ->
            context.getSharedPreferences(name, Context.MODE_PRIVATE).all.toMap()
        }
        val registryFiles = listOf("sources.json", "sources.json.bak").map { java.io.File(context.filesDir, it) }
        val registrySaved = registryFiles.associateWith { it.takeIf(java.io.File::exists)?.readBytes() }
        registryFiles.forEach { it.delete() }
        try {
            seed(context, baseUrl, db)
            return block()
        } finally {
            // Cancellation must not prevent restoring the next scenario's state.
            val interrupted = Thread.interrupted()
            try {
                try {
                    reset(context.packageName, db)
                } finally {
                    registrySaved.forEach { (file, bytes) -> if (bytes == null) file.delete() else file.writeBytes(bytes) }
                    saved.forEach { (name, values) ->
                        val editor = context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear()
                        values.forEach { (key, value) -> editor.restore(key, value) }
                        check(editor.commit()) { "Cannot restore UI-test preferences: $name" }
                    }
                }
            } finally {
                if (interrupted) Thread.currentThread().interrupt()
            }
        }
    }

    private fun SharedPreferences.Editor.restore(key: String, value: Any?) {
        when (value) {
            null -> remove(key)
            is String -> putString(key, value)
            is Boolean -> putBoolean(key, value)
            is Int -> putInt(key, value)
            is Long -> putLong(key, value)
            is Float -> putFloat(key, value)
            is Set<*> -> putStringSet(key, value.map { it as String }.toSet())
            else -> error("Unsupported preference: $key")
        }
    }

    internal fun reset(packageName: String, db: AppDb) {
        requireUiTestPackage(packageName)
        db.clearAllTables()
    }

    fun seed(context: Context, baseUrl: String, database: AppDb? = null) {
        requireUiTestPackage(context.packageName)
        normalizedBaseUrl(baseUrl)
        preferenceNames.forEach { name ->
            check(context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit())
        }
        val db = database ?: AppDb.get(context)
        val source = seed(context.packageName, db, baseUrl)
        val entry = SourceEntry(name = "M3U", label = "M3U", source = source,
            legacyCacheKey = source.cacheKey(), legacyUserKey = source.userKey())
        SourceRegistry(context).restore(SourceRegistryState(listOf(entry), entry.id, SourceScope.One(entry.id)))
        Repository(context, db).apply {
            this.source = source
            settings = settings.copy(
                autoLogos = false,
                playlistRefresh = PlaylistRefresh.MANUAL,
                preview = false,
                homeVisible = false,
                homePreview = false,
            )
        }
    }

    internal fun seed(packageName: String, db: AppDb, baseUrl: String): Source.M3u {
        requireUiTestPackage(packageName)
        val root = normalizedBaseUrl(baseUrl)
        val source = Source.M3u("$root/playlist-http.m3u")
        val sourceKey = source.cacheKey()
        val userKey = source.userKey()

        reset(packageName, db)
        PlaylistStore(db).import(sourceKey, savedAt = SAVED_AT, userKey = userKey) { fixtureLive(root).forEach(it::channel) }

        val movieKey = "$userKey|movie|multi"
        val seriesKey = "$userKey|series|test-series"
        val library = LibraryStore(db)
        library.import(sourceKey, userKey, savedAt = SAVED_AT) {
            it.item(
                VodEntry(
                    VodKind.MOVIE, movieKey, "Test multi audio subtitles (2026) [4K]", "Movies",
                    url = "$root/multi.mp4", plot = "Synthetic movie for UI tests", genre = "Test",
                )
            )
            it.item(
                VodEntry(
                    VodKind.SERIES, seriesKey, "Test Series", "Series",
                    plot = "Two deterministic seasons", genre = "Test",
                )
            )
        }
        val episodes = listOf(
            EpisodeEntry("$seriesKey|1|1", seriesKey, 1, 1, "Test Series S01E01", "Pilot", "$root/episode1.mp4"),
            EpisodeEntry("$seriesKey|1|2", seriesKey, 1, 2, "Test Series S01E02", "Second", "$root/episode2.mp4"),
            EpisodeEntry("$seriesKey|2|1", seriesKey, 2, 1, "Test Series S02E01", "Return", "$root/episode1.mp4"),
            EpisodeEntry("$seriesKey|2|2", seriesKey, 2, 2, "Test Series S02E02", "Finale", "$root/episode2.mp4"),
        )
        library.storeEpisodes(sourceKey, seriesKey, episodes, at = SAVED_AT)

        val user = LibraryUser(db, clock = { SAVED_AT + 1 })
        user.savePosition(Watch(movieKey, VodKind.MOVIE, title = "Test multi audio subtitles", watchedAt = 0), 30_000, 120_000)
        user.savePosition(
            Watch(episodes.first().key, VodKind.SERIES, seriesKey, 1, 1, "Test Series", "Pilot", watchedAt = 0),
            15_000,
            120_000,
        )
        return source
    }

    private fun fixtureLive(root: String): List<Channel> {
        val formats = listOf(
            Channel("Test MP4", "$root/live/mp4", "Formats", tvgId = "media-test-mp4", number = 1),
            Channel("Test MPEG-TS", "$root/live/mpeg2.ts", "Formats", tvgId = "media-test-ts", number = 2),
            Channel("Test HLS", "$root/live/hls.m3u8", "Formats", tvgId = "media-test-hls", number = 3),
            Channel("Test DASH", "$root/live/dash.mpd", "Formats", tvgId = "media-test-dash", number = 4),
            Channel("Missing logo", "$root/live/extensionless", "Edge cases", tvgId = "media-test-no-logo", number = 5),
            Channel(
                "Required headers", "$root/live/headers", "Edge cases", tvgId = "media-test-headers", number = 6,
                userAgent = "FervoTV-Media-Test", referer = "https://media-test.invalid/",
            ),
        )
        val endpoints = listOf("live/mp4", "live/mpeg2.ts", "live/hls.m3u8", "live/dash.mpd")
        return formats + (7..24).map { number ->
            val name = when (number) {
                7, 8 -> "Duplicate channel"
                9 -> "A deliberately very long channel name for layout and truncation checks"
                else -> "Channel $number"
            }
            Channel(
                name = name,
                url = "$root/${endpoints[number % endpoints.size]}?fixture=$number",
                group = if (number % 2 == 0) "News" else "Sports",
                tvgId = "media-test-$number",
                number = number,
            )
        }
    }

    private fun normalizedBaseUrl(value: String): String {
        val base = value.trim().trimEnd('/')
        val uri = runCatching { URI(base) }.getOrNull()
        require(uri != null && uri.scheme in setOf("http", "https") && uri.host != null && uri.userInfo == null && uri.query == null && uri.fragment == null) {
            "UI fixture base URL must be an HTTP(S) origin without credentials, query or fragment"
        }
        return base
    }
}

// FERVOTV-8 applies this private preference before Composition; restore it after Activity teardown.
internal fun <T> withUiModeOverride(context: Context, expected: String?, block: () -> T): T {
    requireUiTestPackage(context.packageName)
    require(expected == null || expected in setOf("phone", "tv", "phone-forced-tv")) {
        "expectedMode must be phone, tv or phone-forced-tv"
    }
    val prefs = context.getSharedPreferences("tv-mode-override", Context.MODE_PRIVATE)
    val existed = prefs.contains("forcedTv")
    val previous = prefs.getBoolean("forcedTv", false)
    try {
        if (expected != null) check(prefs.edit().putBoolean("forcedTv", expected == "phone-forced-tv").commit())
        return block()
    } finally {
        val interrupted = Thread.interrupted()
        try {
            val editor = prefs.edit()
            if (existed) editor.putBoolean("forcedTv", previous) else editor.remove("forcedTv")
            check(editor.commit()) { "Cannot restore UI-test TV override" }
        } finally {
            if (interrupted) Thread.currentThread().interrupt()
        }
    }
}

// A forced layout is evidence about app UI, never about television hardware.
internal fun requireUiDeviceMode(expected: String?, rawTv: Boolean, leanback: Boolean, effectiveTv: Boolean): Boolean {
    val mode = expected ?: if (rawTv) "tv" else "phone"
    require(mode in setOf("phone", "tv", "phone-forced-tv")) {
        "expectedMode must be phone, tv or phone-forced-tv"
    }
    check(rawTv == (mode == "tv")) { "Unexpected raw Android UI mode for $mode" }
    check(effectiveTv == (mode != "phone")) { "Unexpected effective app UI mode for $mode" }
    if (mode == "tv") check(leanback) { "Native TV image must expose Leanback" }
    return effectiveTv
}

/** Interrupt cooperatively on the calling thread so Activity teardown cannot race fixture reset.
 * The external runner owns the hard deadline for uninterruptible Android calls.
 */
internal fun <T> withUiDeadline(milliseconds: Long, block: () -> T): T {
    require(milliseconds > 0)
    val thread = Thread.currentThread()
    val expired = java.util.concurrent.atomic.AtomicBoolean(false)
    val timer = java.util.concurrent.Executors.newSingleThreadScheduledExecutor { runnable ->
        Thread(runnable, "ui-scenario-deadline").apply { isDaemon = true }
    }
    val alarm = timer.schedule({
        expired.set(true)
        thread.interrupt()
    }, milliseconds, java.util.concurrent.TimeUnit.MILLISECONDS)
    try {
        val result = block()
        check(!expired.get()) { "UI scenario exceeded ${milliseconds}ms" }
        return result
    } finally {
        val interrupted = Thread.interrupted()
        alarm.cancel(false)
        timer.shutdownNow()
        check(timer.awaitTermination(5, java.util.concurrent.TimeUnit.SECONDS)) { "UI deadline timer did not stop" }
        if (interrupted && !expired.get()) thread.interrupt()
        if (expired.get()) Thread.interrupted()
    }
}
