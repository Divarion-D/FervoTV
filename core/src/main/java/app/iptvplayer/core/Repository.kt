package app.iptvplayer.core

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import app.iptvplayer.core.backup.Backup
import app.iptvplayer.core.backup.readBackup
import app.iptvplayer.core.backup.writeBackup
import app.iptvplayer.core.db.AppDb
import app.iptvplayer.core.db.CategoryCount
import app.iptvplayer.core.db.ChannelFilter
import app.iptvplayer.core.db.ChannelGroup
import app.iptvplayer.core.db.decodeGroup
import app.iptvplayer.core.db.encode
import app.iptvplayer.core.db.CollectionRow
import app.iptvplayer.core.db.Edits
import app.iptvplayer.core.db.EpgResult
import app.iptvplayer.core.db.EpgSource
import app.iptvplayer.core.db.EpgStore
import app.iptvplayer.core.db.GroupCount
import app.iptvplayer.core.db.PlaylistStore
import app.iptvplayer.core.db.ProgrammeHit
import app.iptvplayer.core.db.UserStore
import app.iptvplayer.core.db.failedStatus
import app.iptvplayer.core.epg.AutoMatch
import app.iptvplayer.core.epg.EpgEntry
import app.iptvplayer.core.epg.Suggestion
import app.iptvplayer.core.epg.unpacked
import app.iptvplayer.core.logos.LogoIndex
import app.iptvplayer.core.model.Airing
import app.iptvplayer.core.model.Channel
import app.iptvplayer.core.model.ChannelItem
import app.iptvplayer.core.model.ChannelSort
import app.iptvplayer.core.model.GuideRow
import app.iptvplayer.core.model.PlaylistRefresh
import app.iptvplayer.core.model.Programme
import app.iptvplayer.core.model.Settings
import app.iptvplayer.core.model.Source
import app.iptvplayer.core.model.SourceEntry
import app.iptvplayer.core.model.SourceScope
import app.iptvplayer.core.model.SourceSummary
import app.iptvplayer.core.model.SourceRegistryState
import app.iptvplayer.core.source.userKey
import app.iptvplayer.core.source.SourceRegistry
import app.iptvplayer.core.db.adoptSources
import app.iptvplayer.core.db.Visibility
import app.iptvplayer.core.source.xtream.checkXtream
import app.iptvplayer.core.source.xtream.XtreamAccountInfo
import app.iptvplayer.core.net.httpStream
import app.iptvplayer.core.source.cacheKey
import app.iptvplayer.core.source.xtream.loadShortEpg
import app.iptvplayer.core.source.xtream.xtreamStreamId
import app.iptvplayer.core.source.xtream.xtreamXmltvUrl
import app.iptvplayer.core.source.readCacheChannels
import app.iptvplayer.core.source.readCacheHeader
import app.iptvplayer.core.source.xtream.loadXtream
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import app.iptvplayer.core.db.LibraryResult
import app.iptvplayer.core.db.LibraryState
import app.iptvplayer.core.db.LibraryStore
import app.iptvplayer.core.db.LibraryUser
import app.iptvplayer.core.db.VodCollection
import app.iptvplayer.core.db.VodFilter
import app.iptvplayer.core.db.VodGroup
import app.iptvplayer.core.db.VodGroupCount
import app.iptvplayer.core.db.Watch
import app.iptvplayer.core.model.Episode
import app.iptvplayer.core.model.SeriesView
import app.iptvplayer.core.model.VodInfo
import app.iptvplayer.core.model.VodItem
import app.iptvplayer.core.model.VodKind
import app.iptvplayer.core.model.safeDisplayTitle
import app.iptvplayer.core.model.safeHistoryTitle
import app.iptvplayer.core.source.m3u.parseM3uEntries
import app.iptvplayer.core.source.m3uSection
import app.iptvplayer.core.source.xtream.loadXtreamEpisodes
import app.iptvplayer.core.source.xtream.loadXtreamLibrary
import app.iptvplayer.core.source.xtream.loadXtreamVodInfo
import app.iptvplayer.core.source.xtream.xtreamAccepted
import app.iptvplayer.core.source.xtream.xtreamOfM3uUrl
import app.iptvplayer.core.db.changes
import app.iptvplayer.core.db.searchText
import app.iptvplayer.core.home.ContinueItem
import app.iptvplayer.core.home.quickContinue
import app.iptvplayer.core.model.nextEpisode
import app.iptvplayer.core.search.SearchKind
import app.iptvplayer.core.search.SearchResults
import app.iptvplayer.core.search.ranked
import app.iptvplayer.core.player.PlayerMemory
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import java.io.File
import java.io.FileNotFoundException
import java.io.InputStream
import java.io.OutputStream
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.coroutineContext

data class EpgMatchReview(val running: Boolean = false, val result: AutoMatch? = null, val error: String? = null,
    val dismissed: Boolean = false, val handled: Set<String> = emptySet())

/** Stores the source and settings, imports the playlist into the database and serves it. The one entry point for the apps. */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class Repository(private val ctx: Context, private val db: AppDb = AppDb.get(ctx), val clock: StateFlow<Long>? = null) {
    private val prefs = ctx.getSharedPreferences("iptv", Context.MODE_PRIVATE)
    private val settingsPrefs = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val seriesPrefs = ctx.getSharedPreferences("series", Context.MODE_PRIVATE)
    private val store = PlaylistStore(db) { clock?.value ?: System.currentTimeMillis() }
    private val epg = EpgStore(db)
    private val user = UserStore(db)
    private val library = LibraryStore(db)
    private val libraryUser = LibraryUser(db)
    val playerMemory = PlayerMemory(ctx)

    /** Library imports, one at a time; taken after [importLock] when both are needed (M3U). */
    private val libraryLock = Mutex()

    /** The Xtream library import runs here, after [load] has returned (SRC-016). */
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val libraryProgress = MutableStateFlow<LibraryState?>(null)

    /** SRC-016: the library import of the source — running (with a count), done (with what changed) or failed; null = none yet. */
    val libraryState: StateFlow<LibraryState?> = libraryProgress.asStateFlow()

    /** Imports (download, legacy-cache migration) write one at a time. */
    private val importLock = Mutex()

    /** Guide imports, one at a time (separately from playlists: a big XMLTV doesn't hold up a playlist refresh). */
    private val epgLock = Mutex()

    /** Guide refreshes tried in this run (source id → time), for the schedule as [PlaylistRefresh.waitMs] wants it. */
    private val epgAttempts = ConcurrentHashMap<Long, Long>()

    /** Short EPG asked in this run (channel key → time): a channel the server has no guide for isn't asked every time. */
    private val shortEpgAsked = ConcurrentHashMap<String, Long>()
    private val shortEpgLock = Mutex()
    private val matchReviews = MutableStateFlow<Map<String, EpgMatchReview>>(emptyMap())
    val sourceEpgMatchReviews: StateFlow<Map<String, EpgMatchReview>> = matchReviews.asStateFlow()
    private val legacyMatchReviews = MutableStateFlow<Map<String, EpgMatchReview>>(emptyMap())
    /** Single-source screens still read cacheKey; ambiguous hashes have no compatibility alias. */
    val epgMatchReviews: StateFlow<Map<String, EpgMatchReview>> = legacyMatchReviews.asStateFlow()

    private fun updateMatchReviews(transform: (Map<String, EpgMatchReview>) -> Map<String, EpgMatchReview>): Map<String, EpgMatchReview> =
        synchronized(matchReviews) {
            val next = transform(matchReviews.value)
            matchReviews.value = next
            val aliases = sources.value.entries.groupBy { it.source.cacheKey() }.mapNotNull { (key, entries) ->
                entries.singleOrNull()?.let { next[it.id] }?.let { key to it }
            }.toMap()
            legacyMatchReviews.value = next.filterKeys { it.toLongOrNull() != null } + aliases
            next
        }

    private fun isCurrentEpgConnection(s: Source, key: String): Boolean {
        val entries = sources.value.entries
        return entries.any { it.id == key && it.source == s } || (entries.isEmpty() && key == s.cacheKey())
    }

    fun startEpgMatch(s: Source) = startEpgMatch(s, catalogueKey(s))
    fun startEpgMatch(sourceId: String) = startEpgMatch(entry(sourceId).source, sourceId)

    private fun startEpgMatch(s: Source, key: String) {
        synchronized(matchReviews) {
            if (!isCurrentEpgConnection(s, key) || matchReviews.value[key]?.running == true) return
            updateMatchReviews { it + (key to EpgMatchReview(running = true)) }
        }
        background.launch {
            try { sourceWork(key) { autoMatchEpg(s, key) } }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                updateMatchReviews { states ->
                    if (!isCurrentEpgConnection(s, key)) return@updateMatchReviews states
                    states + (key to (states[key] ?: EpgMatchReview()).copy(
                        running = false, error = e.message ?: e.javaClass.simpleName,
                    ))
                }
            }
        }
    }

    fun dismissEpgReview(s: Source, dismissed: Boolean = true) = dismissEpgReview(catalogueKey(s), dismissed)
    fun dismissEpgReview(sourceId: String, dismissed: Boolean = true) {
        updateMatchReviews { states ->
            val state = states[sourceId] ?: return@updateMatchReviews states
            states + (sourceId to state.copy(dismissed = dismissed))
        }
    }

    fun acceptEpgReview(s: Source, channelKey: String) = acceptEpgReview(catalogueKey(s), channelKey)
    fun acceptEpgReview(sourceId: String, channelKey: String) {
        updateMatchReviews { states ->
            val state = states[sourceId] ?: return@updateMatchReviews states
            states + (sourceId to state.copy(handled = state.handled + channelKey,
                result = state.result?.let { AutoMatch(it.sure, it.unsure.filter { it.first.key != channelKey }) }))
        }
    }

    suspend fun channelEpgShift(key: String): Int? = user.channelState(key)?.epgShift

    private val registry = SourceRegistry(ctx)
    private val sourceState = MutableStateFlow(registry.snapshot())
    val sources: StateFlow<app.iptvplayer.core.model.SourceRegistryState> = sourceState.asStateFlow()
    private val sourceJobs = mutableMapOf<String, MutableSet<Job>>()
    private val unavailable = mutableSetOf<String>()
    private val managementLock = Mutex()
    private val retiredConnections = mutableSetOf<Source>()
    private val libraryJobs = ConcurrentHashMap<String, Job>()
    private val libraryStates = MutableStateFlow<Map<String, LibraryState>>(emptyMap())
    val sourceLibraryStates: StateFlow<Map<String, LibraryState>> = libraryStates.asStateFlow()

    private fun libraryStatus(id: String, state: LibraryState?) {
        libraryProgress.value = state
        libraryStates.update { if (state == null) it - id else it + (id to state) }
    }
    @Volatile private var sourcesPrepared = false

    private fun publishSources() {
        val next = registry.snapshot()
        val previous = sourceState.value
        if (next.entries != previous.entries) sourcesPrepared = false
        val changed = previous.entries.filter { old -> next.entries.none { it.id == old.id && it.source == old.source } }.map { it.id }.toSet()
        synchronized(matchReviews) {
            // Drop old channels before the new connection can expose their review under its cacheKey.
            if (changed.isNotEmpty()) updateMatchReviews { it - changed }
            sourceState.value = next
            updateMatchReviews { it }
        }
    }

    private fun prepareSources() {
        if (!sourcesPrepared) synchronized(registry) {
            if (!sourcesPrepared) {
                migrateLegacyCache(ctx.filesDir, store)
                db.adoptSources(sources.value.entries)
                for (entry in sources.value.entries) if (prefs.getBoolean("episodesDirty:${entry.id}", false)) {
                    library.invalidateEpisodes(entry.id)
                    prefs.edit().remove("episodesDirty:${entry.id}").apply()
                }
                sourcesPrepared = true
            }
        }
    }

    private fun entry(id: String): SourceEntry = sources.value.entries.find { it.id == id }
        ?: throw IllegalArgumentException("Unknown source ID")

    /** Null provenance is deliberately not resolved to the primary account. */
    fun sourceFor(sourceId: String?): Source? = sources.value.entries.find { it.id == sourceId }?.source
    fun sourceLabel(sourceId: String?): String? = sources.value.entries.find { it.id == sourceId }?.label

    private fun sourceEntry(s: Source): SourceEntry? {
        val matches = sources.value.entries.filter { it.source == s }
        require(matches.size <= 1) { "Ambiguous connection; use the source ID" }
        return matches.singleOrNull()
    }
    private fun catalogueKey(s: Source): String = sourceEntry(s)?.id ?: s.cacheKey()
    private fun SourceEntry.itemKey(key: String): String =
        if (legacyCacheKey != null || key.startsWith("$id|")) key else "$id|$key"

    private fun selectedIds(scope: SourceScope = sources.value.scope): List<String> = when (scope) {
        SourceScope.All -> sources.value.entries.map { it.id }
        is SourceScope.One -> listOf(entry(scope.sourceId).id)
    }

    private fun resolveKey(key: String): String {
        if (sources.value.entries.any { it.id == key }) return key
        val matches = sources.value.entries.filter { it.source.cacheKey() == key || it.legacyCacheKey == key }
        require(matches.size <= 1) { "Ambiguous legacy cache key; use the source ID" }
        return matches.singleOrNull()?.id ?: key
    }

    private fun scoped(f: ChannelFilter): ChannelFilter = f.copy(
        sourceKey = resolveKey(f.sourceKey), sourceKeys = f.sourceKeys ?: if (f.sourceKey.isEmpty()) selectedIds() else null)
    private fun scoped(f: VodFilter): VodFilter = f.copy(
        sourceKey = resolveKey(f.sourceKey), sourceKeys = f.sourceKeys ?: if (f.sourceKey.isEmpty()) selectedIds() else null)

    /** Compatible single-source facade; W3 uses explicit CRUD and persisted All/One. */
    var source: Source?
        get() = sources.value.primary?.source
        set(value) {
            val primary = sources.value.primary
            when {
                value == null -> sources.value.entries.forEach { registry.remove(it.id) }
                primary != null -> registry.update(primary.id, primary.name, primary.label, value)
                else -> registry.add(if (value is Source.M3u) "M3U" else "Xtream", if (value is Source.M3u) "M3U" else "Xtream", value)
            }
            // Legacy preferences remain readable by W3 callers; catalogue identity never uses them.
            val e = prefs.edit().remove("passwordMissing")
            if (primary != null && primary.source != value) {
                e.putBoolean("refreshRequired:${primary.id}", true)
                if (primary.source is Source.Xtream) e.putBoolean("episodesDirty:${primary.id}", true)
            }
            when (value) {
                is Source.M3u -> e.putString("type", "m3u").putString("url", value.url)
                    .putString("userAgent", value.userAgent).putString("referer", value.referer)
                is Source.Xtream -> e.putString("type", "xtream").putString("server", value.server)
                    .putString("user", value.user).putString("pass", value.pass).putBoolean("hls", value.hls)
                    .putString("userAgent", value.userAgent).putString("referer", value.referer)
                null -> e.remove("type")
            }
            e.apply()
            publishSources()
        }

    suspend fun addSource(name: String, label: String, source: Source): SourceEntry = withContext(Dispatchers.IO) {
        managementLock.withLock { registry.add(name, label, source).also { publishSources() } }
    }

    suspend fun selectSources(scope: SourceScope) = io { registry.select(scope); publishSources() }
    suspend fun setPrimarySource(id: String) = io { registry.setPrimary(id); publishSources() }

    private suspend fun <T> sourceWork(id: String, block: suspend () -> T): T = coroutineScope {
        val job = coroutineContext[Job]!!
        synchronized(sourceJobs) {
            entry(id)
            check(id !in unavailable) { "Source is being changed" }
            sourceJobs.getOrPut(id) { mutableSetOf() }.add(job)
        }
        try { block() } finally { synchronized(sourceJobs) {
            sourceJobs[id]?.let { it.remove(job); if (it.isEmpty()) sourceJobs.remove(id) }
        } }
    }

    private suspend fun stopSource(id: String) {
        val jobs = synchronized(sourceJobs) {
            entry(id); unavailable.add(id)
            (sourceJobs[id]?.toList().orEmpty() + listOfNotNull(libraryJobs[id])).distinct()
        }
        jobs.forEach { it.cancel() }
        jobs.forEach { it.join() }
    }

    suspend fun updateSource(id: String, name: String, label: String, source: Source): SourceEntry = withContext(Dispatchers.IO) {
        managementLock.withLock {
            val previous = entry(id).source
            stopSource(id)
            try {
                registry.update(id, name, label, source).also {
                    if (previous != source) {
                        retiredConnections.add(previous)
                        prefs.edit().putBoolean("refreshRequired:$id", true)
                            .putBoolean("episodesDirty:$id", previous is Source.Xtream).apply()
                    }
                    if (sources.value.primaryId == id) prefs.edit().remove("passwordMissing").apply()
                    vodInfos.clear()
                    publishSources()
                }
            } finally { synchronized(sourceJobs) { unavailable.remove(id) } }
        }
    }

    /** Caller owns confirmation. No in-flight producer can publish after removal. Shared EPG/collections stay. */
    suspend fun deleteSource(id: String) = withContext(Dispatchers.IO) {
        managementLock.withLock {
            val previous = entry(id).source
            stopSource(id)
            try {
                importLock.withLock { libraryLock.withLock {
                    prepareSources()
                    db.runInTransaction { store.delete(id); library.delete(id) }
                    registry.remove(id)
                    prefs.edit().remove("refreshRequired:$id").remove("episodesDirty:$id").apply()
                    retiredConnections.add(previous)
                    publishSources()
                } }
                libraryJobs.remove(id)
                libraryStates.update { it - id }
                updateMatchReviews { it - id }
            } finally { synchronized(sourceJobs) { unavailable.remove(id) } }
        }
    }

    fun sourceSummaries(): Flow<List<SourceSummary>> = combine(sources, db.changes("source", "channel", "library", "vod")) { state, _ ->
        withContext(Dispatchers.IO) {
            prepareSources()
            state.entries.map { e ->
                val liveAt = store.savedAt(e.id)
                val vodAt = library.savedAt(e.id)
                SourceSummary(e,
                    liveAt?.let { store.countOf(ChannelFilter(e.id, visibility = Visibility.ALL)) },
                    vodAt?.let { library.count(VodFilter(e.id, VodKind.MOVIE, visibility = Visibility.ALL)) },
                    vodAt?.let { library.count(VodFilter(e.id, VodKind.SERIES, visibility = Visibility.ALL)) },
                    listOfNotNull(liveAt, vodAt).maxOrNull())
            }
        }
    }

    fun showSourceLabels(kind: VodKind? = null): Flow<Boolean> = sourceSummaries().map { summaries ->
        summaries.count { summary -> summary.entry.id in selectedIds() && when (kind) {
            null -> (summary.channels ?: 0) > 0
            VodKind.MOVIE -> (summary.movies ?: 0) > 0
            VodKind.SERIES -> (summary.series ?: 0) > 0
        } } > 1
    }

    suspend fun checkAccount(source: Source): XtreamAccountInfo? = withContext(Dispatchers.IO) {
        (source as? Source.Xtream)?.let { runInterruptible { checkXtream(it) } }
    }
    suspend fun checkAccount(id: String): XtreamAccountInfo? = sourceWork(id) { checkAccount(entry(id).source) }

    /** Sequential refresh; onImported follows the live commit even if the later VOD import fails. */
    suspend fun refreshSources(scope: SourceScope = sources.value.scope, onImported: suspend (String) -> Unit = {}): Map<String, Exception> {
        val errors = linkedMapOf<String, Exception>()
        for (id in selectedIds(scope)) try {
            loadSource(id)
            onImported(id)
            libraryJobs[id]?.join()
            (libraryStates.value[id] as? LibraryState.Failed)?.let { errors[id] = it.error }
        } catch (e: CancellationException) { throw e }
          catch (e: Exception) { errors[id] = e }
        return errors
    }

    var settings: Settings
        get() = Settings(
            autoLogos = settingsPrefs.getBoolean("autoLogos", Defaults.AUTO_LOGOS),
            logoSource = settingsPrefs.getString("logoSource", null) ?: Defaults.LOGO_SOURCE,
            playlistRefresh = settingsPrefs.getString("playlistRefresh", null)
                ?.let { name -> PlaylistRefresh.entries.find { it.name == name } }
                ?: Defaults.PLAYLIST_REFRESH,
            refreshDays = settingsPrefs.getInt("refreshDays", Defaults.PLAYLIST_REFRESH_DAYS),
            epgDays = settingsPrefs.getInt("epgDays", Defaults.EPG_DAYS).coerceIn(Defaults.EPG_DAYS_RANGE),
            epgShift = settingsPrefs.getInt("epgShift", Defaults.EPG_SHIFT),
            channelSort = settingsPrefs.getString("channelSort", null)
                ?.let { name -> ChannelSort.entries.find { it.name == name } }
                ?: Defaults.CHANNEL_SORT,
            preview = settingsPrefs.getBoolean("preview", Defaults.PREVIEW),
            previewSound = settingsPrefs.getBoolean("previewSound", Defaults.PREVIEW_SOUND),
            rememberLive = settingsPrefs.getBoolean("rememberLive", Defaults.REMEMBER_LIVE),
            liveTiles = if (settingsPrefs.contains("liveTiles")) settingsPrefs.getBoolean("liveTiles", false) else null,
            liveGuide = settingsPrefs.getBoolean("liveGuide", Defaults.LIVE_GUIDE),
            guideEmpty = settingsPrefs.getBoolean("guideEmpty", Defaults.GUIDE_EMPTY),
            language = settingsPrefs.getString("language", null) ?: Defaults.LANGUAGE,
            resume = enumPref("resume", Defaults.RESUME),
            autoNext = settingsPrefs.getBoolean("autoNext", Defaults.AUTO_NEXT),
            movieSort = enumPref("movieSort", Defaults.VOD_SORT),
            seriesSort = enumPref("seriesSort", Defaults.VOD_SORT),
            movieList = settingsPrefs.getBoolean("movieList", false),
            seriesList = settingsPrefs.getBoolean("seriesList", false),
            startScreen = enumPref("startScreen", Defaults.START_SCREEN),
            homeRows = settingsPrefs.getString("homeRows", null).orEmpty(),
            homeChannels = settingsPrefs.getBoolean("homeChannels", Defaults.HOME_CHANNELS),
            homeGuide = settingsPrefs.getBoolean("homeGuide", Defaults.HOME_GUIDE),
            homeVisible = settingsPrefs.getBoolean("homeVisible", Defaults.HOME_VISIBLE),
            homePreview = settingsPrefs.getBoolean("homePreview", Defaults.HOME_PREVIEW),
            playerGiveUpSeconds = settingsPrefs.getInt("playerGiveUpSeconds", Defaults.PLAYER_GIVE_UP_SECONDS).coerceIn(0, 300),
            playerReconnectAttempts = settingsPrefs.getInt("playerReconnectAttempts", Defaults.PLAYER_RECONNECT_ATTEMPTS).coerceIn(0, 20),
            playerAudioLanguages = settingsPrefs.getString("playerAudioLanguages", "").orEmpty(),
            playerSoftwareAudio = settingsPrefs.getBoolean("playerSoftwareAudio", false),
            playerSubtitleLanguages = settingsPrefs.getString("playerSubtitleLanguages", "").orEmpty(),
            playerDisplayMode = settingsPrefs.getString("playerDisplayMode", "") ?: "",
            playerDisplayPauseMs = settingsPrefs.getInt("playerDisplayPauseMs", 0).coerceIn(0, 2000),
            playerStereo = settingsPrefs.getBoolean("playerStereo", false),
            playerMatchFrameRate = settingsPrefs.getBoolean("playerMatchFrameRate", false),
            playerAudioOnly = settingsPrefs.getBoolean("playerAudioOnly", false),
            playerVolume = settingsPrefs.getInt("playerVolume", Defaults.PLAYER_VOLUME).coerceIn(0, 150),
            playerMinBufferSeconds = settingsPrefs.getInt("playerMinBufferSeconds", Defaults.PLAYER_MIN_BUFFER_MS / 1_000).coerceIn(1, 60),
            playerMaxBufferSeconds = settingsPrefs.getInt("playerMaxBufferSeconds", Defaults.PLAYER_MAX_BUFFER_MS / 1_000).coerceIn(2, 120),
            playerPrebufferSeconds = settingsPrefs.getInt("playerPrebufferSeconds", Defaults.PLAYER_BUFFER_FOR_PLAYBACK_MS / 1_000).coerceIn(0, 30),
            playerMaxVideoHeight = settingsPrefs.getInt("playerMaxVideoHeight", 0).takeIf { it in setOf(0, 720, 1080, 2160) } ?: 0,
            playerAudioDelayMs = settingsPrefs.getInt("playerAudioDelayMs", 0).coerceIn(-500, 500),
            playerSubtitleEmbeddedStyles = settingsPrefs.getBoolean("playerSubtitleEmbeddedStyles", true),
            playerSubtitleFont = enumPref("playerSubtitleFont", app.iptvplayer.core.model.SubtitleFont.SANS),
            playerSubtitleSize = settingsPrefs.getInt("playerSubtitleSize", 100).coerceIn(50, 200),
            playerSubtitleColor = enumPref("playerSubtitleColor", app.iptvplayer.core.model.SubtitleColor.WHITE),
            playerSubtitleBackground = enumPref("playerSubtitleBackground", app.iptvplayer.core.model.SubtitleBackground.TRANSLUCENT),
            playerSubtitlePosition = enumPref("playerSubtitlePosition", app.iptvplayer.core.model.SubtitlePosition.BOTTOM),
            playerNightMode = settingsPrefs.getBoolean("playerNightMode", false),
            playerNormalizeVolume = settingsPrefs.getBoolean("playerNormalizeVolume", false),
            playerVerboseLogging = settingsPrefs.getBoolean("playerVerboseLogging", false),
            playerMeasuredMetrics = settingsPrefs.getBoolean("playerMeasuredMetrics", false),
            playerExternalLive = settingsPrefs.getBoolean("playerExternalLive", false),
            playerExternalMovies = settingsPrefs.getBoolean("playerExternalMovies", false),
            playerExternalSeries = settingsPrefs.getBoolean("playerExternalSeries", false),
            playerSeekSeconds = settingsPrefs.getInt("playerSeekSeconds", 10).takeIf { it in setOf(5, 10, 15, 30, 60) } ?: 10,
        )
        set(v) {
            settingsPrefs.edit()
                .putBoolean("autoLogos", v.autoLogos)
                .putString("logoSource", v.logoSource)
                .putString("playlistRefresh", v.playlistRefresh.name)
                .putInt("refreshDays", v.refreshDays)
                .putInt("epgDays", v.epgDays)
                .putInt("epgShift", v.epgShift)
                .putString("channelSort", v.channelSort.name)
                .putBoolean("preview", v.preview)
                .putBoolean("previewSound", v.previewSound)
                .putBoolean("rememberLive", v.rememberLive)
                .putBoolean("liveGuide", v.liveGuide)
                .putBoolean("guideEmpty", v.guideEmpty)
                .putString("language", v.language)
                .putString("resume", v.resume.name)
                .putBoolean("autoNext", v.autoNext)
                .putString("movieSort", v.movieSort.name)
                .putString("seriesSort", v.seriesSort.name)
                .putBoolean("movieList", v.movieList)
                .putBoolean("seriesList", v.seriesList)
                .putString("startScreen", v.startScreen.name)
                .putString("homeRows", v.homeRows)
                .putBoolean("homeChannels", v.homeChannels)
                .putBoolean("homeGuide", v.homeGuide)
                .putBoolean("homeVisible", v.homeVisible)
                .putBoolean("homePreview", v.homePreview)
                .putInt("playerGiveUpSeconds", v.playerGiveUpSeconds)
                .putInt("playerReconnectAttempts", v.playerReconnectAttempts)
                .putString("playerAudioLanguages", v.playerAudioLanguages)
                .putBoolean("playerSoftwareAudio", v.playerSoftwareAudio)
                .putString("playerSubtitleLanguages", v.playerSubtitleLanguages)
                .putString("playerDisplayMode", v.playerDisplayMode)
                .putInt("playerDisplayPauseMs", v.playerDisplayPauseMs.coerceIn(0, 2000))
                .putBoolean("playerStereo", v.playerStereo)
                .putBoolean("playerMatchFrameRate", v.playerMatchFrameRate)
                .putBoolean("playerAudioOnly", v.playerAudioOnly)
                .putInt("playerVolume", v.playerVolume)
                .putInt("playerMinBufferSeconds", v.playerMinBufferSeconds)
                .putInt("playerMaxBufferSeconds", v.playerMaxBufferSeconds)
                .putInt("playerPrebufferSeconds", v.playerPrebufferSeconds)
                .putInt("playerMaxVideoHeight", v.playerMaxVideoHeight)
                .putInt("playerAudioDelayMs", v.playerAudioDelayMs)
                .putBoolean("playerSubtitleEmbeddedStyles", v.playerSubtitleEmbeddedStyles)
                .putString("playerSubtitleFont", v.playerSubtitleFont.name)
                .putInt("playerSubtitleSize", v.playerSubtitleSize)
                .putString("playerSubtitleColor", v.playerSubtitleColor.name)
                .putString("playerSubtitleBackground", v.playerSubtitleBackground.name)
                .putString("playerSubtitlePosition", v.playerSubtitlePosition.name)
                .putBoolean("playerNightMode", v.playerNightMode)
                .putBoolean("playerNormalizeVolume", v.playerNormalizeVolume)
                .putBoolean("playerVerboseLogging", v.playerVerboseLogging)
                .putBoolean("playerMeasuredMetrics", v.playerMeasuredMetrics)
                .putBoolean("playerExternalLive", v.playerExternalLive)
                .putBoolean("playerExternalMovies", v.playerExternalMovies)
                .putBoolean("playerExternalSeries", v.playerExternalSeries)
                .putInt("playerSeekSeconds", v.playerSeekSeconds)
                .apply { if (v.liveTiles == null) remove("liveTiles") else putBoolean("liveTiles", v.liveTiles) }
                .apply()
        }

    private inline fun <reified E : Enum<E>> enumPref(key: String, default: E): E =
        settingsPrefs.getString(key, null)?.let { name -> enumValues<E>().find { it.name == name } } ?: default

    /** BAK-011: every restored account needs its own usable password, including after a partial repair. */
    val passwordMissing: Boolean get() = sources.value.entries.any { (it.source as? Source.Xtream)?.pass?.isBlank() == true }

    /** The list the live section was left on (LIVE-017); the channel is the most recent of [recentKeys]. */
    var lastGroup: ChannelGroup
        get() = decodeGroup(settingsPrefs.getString("lastGroup", null))
        set(g) = settingsPrefs.edit().putString("lastGroup", g.encode()).apply()

    /**
     * Should "Что нового" be offered for [version]? Once per new version, and only after an update ([updated]:
     * the package was replaced, not freshly installed). Pending offers remain until [acknowledgeChangelog].
     */
    fun offerChangelog(version: String, updated: Boolean): Boolean {
        val offer = changelogDue(settingsPrefs.getString("seenVersion", null), version, updated)
        if (!offer) acknowledgeChangelog(version) // A fresh install establishes the baseline without a prompt.
        return offer
    }

    fun acknowledgeChangelog(version: String) {
        settingsPrefs.edit().putString("seenVersion", version).apply()
    }

    /**
     * When the saved channels of [s] were downloaded; null if nothing is saved for this source.
     * The first call after an update from v0.1 moves its `playlist.tsv` into the database.
     */
    suspend fun savedAt(s: Source): Long? = savedAt(catalogueKey(s))
    fun refreshRequired(sourceId: String): Boolean = prefs.getBoolean("refreshRequired:$sourceId", false)
    suspend fun savedAt(sourceId: String): Long? = withContext(Dispatchers.IO) {
        importLock.withLock { prepareSources() }
        if (refreshRequired(sourceId)) null else store.savedAt(sourceId)
    }

    /**
     * Downloads (or reads) the playlist and streams it into the database, replacing the saved channels. Returns their
     * number. M3U films and series (SRC-010) go to the library in the same pass; an Xtream account's library is
     * imported after it in the background ([libraryState], SRC-011, SRC-016), the channels are usable meanwhile.
     */
    suspend fun load(s: Source): Int {
        val e = withContext(Dispatchers.IO) { managementLock.withLock {
            sourceEntry(s) ?: run {
                check(s !in retiredConnections) { "Source was removed or changed; add it explicitly" }
                val name = if (s is Source.M3u) "M3U" else "Xtream"
                registry.add(name, name, s).also { publishSources() }
            }
        } }
        return loadSource(e.id)
    }

    suspend fun loadSource(id: String): Int = sourceWork(id) { withContext(Dispatchers.IO) {
        val entry = entry(id)
        val s = entry.source
        val job = coroutineContext
        importLock.withLock {
            prepareSources()
            libraryJobs[id]?.cancelAndJoin()
            libraryProgress.value = null
            val count = when (s) {
                is Source.M3u -> libraryLock.withLock {
                    var library = 0
                    store.import(id, userKey = entry.legacyUserKey ?: id, epgIndex = epg.index(), emptyOk = { library > 0 }) { import ->
                        val r = importLibrary(entry) { lib ->
                            readM3u(s, job[Job]) { reader ->
                                parseM3uEntries(reader, s.url, import::epgUrls) { e ->
                                    job.ensureActive()
                                    val channel = e.channel.copy(radio = e.radio, key = entry.itemKey(e.channel.key)).withSourceHeaders(s)
                                    when (val kind = if (e.radio) null else m3uSection(e.type, channel.url, channel.name)) {
                                        null -> import.channel(channel)
                                        else -> lib.m3u(channel, kind)
                                    }
                                }
                            }
                        }
                        library = r.movies + r.series
                    }
                }
                is Source.Xtream -> store.import(id, userKey = entry.legacyUserKey ?: id, epgIndex = epg.index()) { import ->
                    job.ensureActive()
                    loadXtream(s, { job.ensureActive(); import.category(it) }) { ch -> job.ensureActive(); import.channel(ch.copy(key = entry.itemKey(ch.key)).withSourceHeaders(s)) }
                    job.ensureActive()
                }
            }
            if (sourceFor(id) == s) prefs.edit().remove("refreshRequired:$id").apply()
            if (s is Source.Xtream) startLibrary(entry)
            count
        }
    } }

    private fun Channel.withSourceHeaders(s: Source): Channel {
        val userAgent = when (s) { is Source.M3u -> s.userAgent; is Source.Xtream -> s.userAgent }
        val referer = when (s) { is Source.M3u -> s.referer; is Source.Xtream -> s.referer }
        return copy(userAgent = this.userAgent ?: userAgent, referer = this.referer ?: referer)
    }

    private fun readM3u(s: Source.M3u, cancellation: Job?, read: (java.io.Reader) -> Unit) {
        if (s.url.startsWith("content://")) {
            // Permission revoked, file moved or USB drive removed: the user has to pick it again.
            val input = try {
                ctx.contentResolver.openInputStream(Uri.parse(s.url))
            } catch (e: SecurityException) {
                null
            } catch (e: FileNotFoundException) {
                null
            } ?: throw CoreException(ErrorCode.FILE_LOST)
            input.reader().use(read)
        } else {
            httpStream(s.url, s.userAgent ?: Defaults.USER_AGENT, s.referer, cancellation) { input -> input.reader().use(read) }
        }
    }

    /** A library import with its state published; the caller holds [libraryLock]. */
    private fun importLibrary(entry: SourceEntry, fill: (LibraryStore.Import) -> Unit): LibraryResult {
        libraryStatus(entry.id, LibraryState.Running(0))
        try {
            val r = library.import(entry.id, entry.legacyUserKey ?: entry.id, onProgress = { libraryStatus(entry.id, LibraryState.Running(it)) }, fill = fill)
            libraryStatus(entry.id, LibraryState.Done(r))
            return r
        } catch (e: CancellationException) {
            libraryStatus(entry.id, null)
            throw e
        } catch (e: Exception) {
            libraryStatus(entry.id, LibraryState.Failed(e))
            throw e
        }
    }

    private fun startLibrary(entry: SourceEntry) {
        libraryStatus(entry.id, LibraryState.Running(0)) // waiting for its turn counts as running
        val id = entry.id
        val s = entry.source as Source.Xtream
        libraryJobs[id] = background.launch {
            try { sourceWork(id) {
                val job = coroutineContext
                libraryLock.withLock {
                    importLibrary(entry) { lib -> loadXtreamLibrary(s, lib::category, job[Job]) { job.ensureActive(); lib.item(it.copy(key = entry.itemKey(it.key))) } }
                }
            } } catch (e: CancellationException) {
                libraryStatus(entry.id, null)
                throw e
            } catch (e: Exception) {
                libraryStatus(entry.id, LibraryState.Failed(e))
            }
        }
    }

    /**
     * SRC-012: an M3U link of an Xtream panel (`…/get.php?username=…&password=…`) whose account the server accepts
     * becomes that Xtream source; anything else (another link, rejected, no network) stays as it is, without an error.
     */
    suspend fun recognize(s: Source): Source = withContext(Dispatchers.IO) {
        val x = (s as? Source.M3u)?.let { xtreamOfM3uUrl(it.url)?.copy(userAgent = it.userAgent, referer = it.referer) }
        if (x != null && xtreamAccepted(x)) x else s
    }

    fun categories(s: Source, withHidden: Boolean = false): Flow<List<CategoryCount>> = sourceState.flatMapLatest { withContext(Dispatchers.IO) { prepareSources() }; store.categories(catalogueKey(s), withHidden) }

    /** The category column: service lists, collections, categories (LIVE-010). */
    fun groups(s: Source, withHidden: Boolean = false): Flow<List<GroupCount>> = sourceState.flatMapLatest { withContext(Dispatchers.IO) { prepareSources() }; store.groups(catalogueKey(s), withHidden) }

    fun channels(f: ChannelFilter): Flow<PagingData<Channel>> = sourceState.flatMapLatest { withContext(Dispatchers.IO) { prepareSources() }; store.channels(scoped(f)) }

    /** Live rows with now/next (EPG-006); the shift of [settings] is applied. */
    fun items(f: ChannelFilter): Flow<PagingData<ChannelItem>> = sourceState.flatMapLatest { withContext(Dispatchers.IO) { prepareSources() }; store.items(scoped(f), settings.epgShift, clock ?: app.iptvplayer.core.db.minuteTicks()) }
    /** Programme grid rows for [from, to) (EPG-008); the first page starts at row [initialKey]. */
    fun guide(f: ChannelFilter, from: Long, to: Long, initialKey: Int? = null): Flow<PagingData<GuideRow>> =
        sourceState.flatMapLatest { withContext(Dispatchers.IO) { prepareSources() }; store.guide(scoped(f), settings.epgShift, from, to, initialKey, clock ?: app.iptvplayer.core.db.minuteTicks()) }

    /** EPG-010 "Поиск" in the grid: programmes of the list by title, from [from] on, soonest first (channel key, programme). */
    suspend fun findProgrammes(f: ChannelFilter, text: String, from: Long,
        limit: Int = Defaults.GUIDE_SEARCH_LIMIT, to: Long = Long.MAX_VALUE): List<ProgrammeHit> =
        withContext(Dispatchers.IO) { prepareSources(); store.findProgrammes(scoped(f), settings.epgShift, text, from, limit, to) }

    /** Includes settings changes while the player outlives its screen. */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun airing(s: Source, key: String): Flow<Airing> = airing(catalogueKey(s), key)

    fun airing(sourceId: String, key: String): Flow<Airing> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, changed ->
            if (changed == null || changed == "epgShift") trySend(settings.epgShift)
        }
        settingsPrefs.registerOnSharedPreferenceChangeListener(listener)
        trySend(settings.epgShift)
        awaitClose { settingsPrefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged().flatMapLatest { shift ->
        withContext(Dispatchers.IO) { prepareSources() }
        store.airing(sourceId, key, shift).onStart { emit(Airing(null, null, null)) }
    }

    suspend fun schedule(s: Source, key: String, from: Long, to: Long): List<Programme> =
        schedule(catalogueKey(s), key, from, to)

    suspend fun schedule(sourceId: String, key: String, from: Long, to: Long): List<Programme> = withContext(Dispatchers.IO) {
        prepareSources(); store.schedule(sourceId, key, settings.epgShift, from, to)
    }

    suspend fun channelAt(f: ChannelFilter, index: Int): ChannelItem? = withContext(Dispatchers.IO) { prepareSources(); store.channelAt(scoped(f), index) }

    suspend fun firstChannels(f: ChannelFilter, n: Int): List<ChannelItem> = withContext(Dispatchers.IO) { prepareSources(); store.first(scoped(f), n) }

    suspend fun channelPage(f: ChannelFilter, offset: Long, n: Int, searchCategories: Boolean = false): List<ChannelItem> = withContext(Dispatchers.IO) {
        prepareSources(); store.slice(scoped(f), offset, n, searchCategories)
    }

    suspend fun channel(s: Source, key: String): ChannelItem? = withContext(Dispatchers.IO) { prepareSources(); store.channel(catalogueKey(s), key) }

    suspend fun indexOf(f: ChannelFilter, key: String, occurrence: Int? = null): Int? = withContext(Dispatchers.IO) { prepareSources(); store.indexOf(scoped(f), key, occurrence) }

    suspend fun channelByNumber(s: Source, number: Int): Channel? = withContext(Dispatchers.IO) { prepareSources(); store.channelByNumber(catalogueKey(s), number) }

    fun categories(sourceId: String, withHidden: Boolean = false): Flow<List<CategoryCount>> = sourceState.flatMapLatest {
        withContext(Dispatchers.IO) { prepareSources() }
        store.categories(entry(sourceId).id, withHidden).map { rows -> rows.map { it.copy(sourceId = sourceId) } }
    }

    fun categories(withHidden: Boolean = false): Flow<List<CategoryCount>> = sourceState.flatMapLatest {
        withContext(Dispatchers.IO) { prepareSources() }
        val flows = selectedIds().map { store.categories(it, withHidden) }
        if (flows.isEmpty()) flowOf(emptyList()) else combine(flows) { it.flatMap { rows -> rows } }
    }

    fun groups(withHidden: Boolean = false): Flow<List<GroupCount>> = sourceState.flatMapLatest {
        withContext(Dispatchers.IO) { prepareSources() }
        val flows = selectedIds().map { store.groups(it, withHidden) }
        if (flows.isEmpty()) flowOf(emptyList()) else combine(flows) { lists ->
            lists.flatMap { it }.map { row ->
                val group = row.group
                if (group is ChannelGroup.Category) row.copy(group = group.copy(sourceId = row.sourceId)) else row
            }.groupBy { it.group }.values.map { rows -> rows.first().copy(count = rows.sumOf { it.count }) }
        }
    }

    fun vodCategories(kind: VodKind, withHidden: Boolean = false): Flow<List<CategoryCount>> = sourceState.flatMapLatest {
        withContext(Dispatchers.IO) { prepareSources() }
        val flows = selectedIds().map { library.categories(it, kind, withHidden) }
        if (flows.isEmpty()) flowOf(emptyList()) else combine(flows) { it.flatMap { rows -> rows } }
    }

    fun vodGroups(kind: VodKind, withHidden: Boolean = false): Flow<List<VodGroupCount>> = sourceState.flatMapLatest {
        withContext(Dispatchers.IO) { prepareSources() }
        val flows = selectedIds().map { library.groups(it, kind, withHidden) }
        if (flows.isEmpty()) flowOf(emptyList()) else combine(flows) { lists ->
            lists.flatMap { it }.map { row ->
                val group = row.group
                if (group is VodGroup.Category) row.copy(group = group.copy(sourceId = row.sourceId)) else row
            }.groupBy { it.group }.values.map { rows -> rows.first().copy(count = rows.sumOf { it.count }) }
        }
    }

    fun libraryKinds(): Flow<Set<VodKind>> = sourceSummaries().map { summaries ->
        buildSet {
            for (s in summaries.filter { it.entry.id in selectedIds() }) {
                if ((s.movies ?: 0) > 0) add(VodKind.MOVIE)
                if ((s.series ?: 0) > 0) add(VodKind.SERIES)
            }
        }
    }

    fun recentFlow(): Flow<List<Pair<ChannelItem, Long>>> = sourceState.flatMapLatest {
        val flows = selectedIds().map { id ->
            db.changes("recent", "source", "channel_state").map { recentById(id) }
        }
        if (flows.isEmpty()) flowOf(emptyList()) else combine(flows) { rows ->
            rows.flatMap { it }.sortedByDescending { it.second }.take(Defaults.RECENT_CHANNELS)
        }
    }

    fun quickContinue(): Flow<ContinueItem?> = sourceState.flatMapLatest {
        withContext(Dispatchers.IO) { prepareSources() }
        val flows = selectedIds().map { quickContinueById(it) }
        if (flows.isEmpty()) flowOf(null) else combine(flows) { rows -> rows.filterNotNull().maxByOrNull { it.at } }
    }

    suspend fun channel(sourceId: String, key: String): ChannelItem? = withContext(Dispatchers.IO) {
        prepareSources(); entry(sourceId); store.channel(sourceId, key)
    }
    suspend fun vodItem(sourceId: String, kind: VodKind, key: String, occurrence: Int = 0): VodItem? = withContext(Dispatchers.IO) {
        require(occurrence >= 0)
        prepareSources(); entry(sourceId); library.item(sourceId, kind, key, occurrence)
    }
    suspend fun matchingVodItem(sourceId: String, kind: VodKind, key: String, name: String, url: String?): VodItem? = withContext(Dispatchers.IO) {
        prepareSources(); entry(sourceId); library.matchingItem(sourceId, kind, key, name, url)
    }
    suspend fun episode(sourceId: String, key: String): Episode? = withContext(Dispatchers.IO) {
        prepareSources(); entry(sourceId); library.episode(sourceId, key)
    }
    suspend fun episodes(series: VodItem, refresh: Boolean = false): List<Episode> =
        episodes(entry(requireNotNull(series.sourceId)).source, series, refresh)
    suspend fun vodInfo(movie: VodItem): VodInfo? = vodInfo(entry(requireNotNull(movie.sourceId)).source, movie)
    suspend fun setFavorite(channel: Channel, on: Boolean) = io {
        user.setFavorite(entry(requireNotNull(channel.sourceId)).id, channel.key, on)
    }
    suspend fun channelByNumber(number: Int): Channel? = withContext(Dispatchers.IO) {
        prepareSources()
        val ids = selectedIds()
        // A number shared by two providers needs a source selection; never guess one.
        ids.mapNotNull { store.channelByNumber(it, number) }.singleOrNull()
    }

    // --- User data (LIVE-008, 012–018): blocking database writes, run off the main thread ---

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { prepareSources(); block() }

    private fun channelSourceKey(fallback: Source, key: String): String = db.query(
        androidx.sqlite.db.SimpleSQLiteQuery("SELECT s.sourceKey FROM channel ch JOIN source s ON s.id = ch.sourceId WHERE s.savedAt IS NOT NULL AND ch.ckey = ? LIMIT 1", arrayOf(key))
    ).use { if (it.moveToFirst()) it.getString(0) else catalogueKey(fallback) }

    suspend fun setFavorite(s: Source, key: String, on: Boolean) = io { user.setFavorite(channelSourceKey(s, key), key, on) }
    suspend fun toggleFavorite(s: Source, key: String): Boolean = io { user.toggleFavorite(channelSourceKey(s, key), key) }
    suspend fun setHidden(keys: List<String>, hidden: Boolean) = io { user.setHidden(keys, hidden) }
    suspend fun setHiddenRange(
        f: ChannelFilter,
        startKey: String?,
        startOccurrence: Int,
        endKey: String,
        endOccurrence: Int,
        hidden: Boolean,
    ) = io {
        db.runInTransaction {
            val keys = store.keysBetween(scoped(f), startKey, startOccurrence, endKey, endOccurrence)
            // Leave room for the hidden bind on Android SQLite versions limited to 999 variables.
            keys.chunked(500).forEach { user.setHidden(it, hidden) }
        }
    }
    suspend fun rename(key: String, name: String?) = io { user.rename(key, name) }
    suspend fun setCategoriesHidden(s: Source, names: List<String>, hidden: Boolean) = io { user.setCategoriesHidden(catalogueKey(s), names, hidden) }
    suspend fun renameCategory(s: Source, name: String, title: String?) = io { user.renameCategory(catalogueKey(s), name, title) }
    suspend fun reorderCategories(s: Source, names: List<String>) = io { user.reorderCategories(catalogueKey(s), names) }
    suspend fun reorder(s: Source, group: ChannelGroup, keys: List<String>) = io { user.reorder(catalogueKey(s), group, keys) }

    suspend fun setCategoriesHidden(sourceId: String, names: List<String>, hidden: Boolean) = io {
        user.setCategoriesHidden(entry(sourceId).id, names, hidden)
    }
    suspend fun renameCategory(sourceId: String, name: String, title: String?) = io {
        user.renameCategory(entry(sourceId).id, name, title)
    }
    suspend fun reorderCategories(sourceId: String, names: List<String>) = io {
        user.reorderCategories(entry(sourceId).id, names)
    }
    suspend fun reorder(sourceId: String, group: ChannelGroup, keys: List<String>) = io {
        user.reorder(entry(sourceId).id, group, keys)
    }
    suspend fun setVodCategoriesHidden(sourceId: String, kind: VodKind, names: List<String>, hidden: Boolean) = io {
        libraryUser.setCategoriesHidden(entry(sourceId).id, kind, names, hidden)
    }
    suspend fun renameVodCategory(sourceId: String, kind: VodKind, name: String, title: String?) = io {
        libraryUser.renameCategory(entry(sourceId).id, kind, name, title)
    }
    suspend fun reorderVodCategories(sourceId: String, kind: VodKind, names: List<String>) = io {
        libraryUser.reorderCategories(entry(sourceId).id, kind, names)
    }
    suspend fun reorderVod(sourceId: String, kind: VodKind, group: VodGroup, keys: List<String>) = io {
        libraryUser.reorder(entry(sourceId).id, kind, group, keys)
    }

    fun collections(): Flow<List<CollectionRow>> = user.collections()
    suspend fun createCollection(name: String): Long = io { user.createCollection(name) }
    suspend fun renameCollection(id: Long, name: String) = io { user.renameCollection(id, name) }
    suspend fun reorderCollections(ids: List<Long>) = io { user.reorderCollections(ids) }
    suspend fun deleteCollection(id: Long) = io { user.deleteCollection(id) }
    suspend fun addToCollection(id: Long, key: String) = io { user.addToCollection(id, key) }
    suspend fun removeFromCollection(id: Long, key: String) = io { user.removeFromCollection(id, key) }

    suspend fun edits(s: Source, category: String?): Edits = io { user.edits(catalogueKey(s), category) }
    suspend fun resetEdits(s: Source, category: String?) = io { user.reset(catalogueKey(s), category) }
    suspend fun edits(sourceId: String, category: String?): Edits = io { user.edits(entry(sourceId).id, category) }
    suspend fun resetEdits(sourceId: String, category: String?) = io { user.reset(entry(sourceId).id, category) }

    /** A channel was watched long enough for "Недавние" (LIVE-010, see [app.iptvplayer.core.player.WatchTimer]). */
    suspend fun watched(key: String) = io {
        val origin = key.substringBefore('|').takeIf { id -> sources.value.entries.any { it.id == id } }
        user.watched(key, sourceId = origin)
    }

    /** Keys of the channels of [s] in "Недавние", most recent first. */
    suspend fun recentKeys(s: Source): List<String> = withContext(Dispatchers.IO) { prepareSources(); user.recentKeys(catalogueKey(s)) }

    /**
     * The last two channels started, however briefly, most recent first: [0] the last channel (LIVE-017), [1] the
     * previous one (LIVE-018). Kept with the source: another source starts without them.
     */
    val zapped: List<String> get() = sources.value.primaryId?.let(::zapped).orEmpty()

    fun zapped(sourceId: String): List<String> {
        val old = entry(sourceId).legacyCacheKey?.let { prefs.getString("zapped", null) }
        return prefs.getString("zapped:$sourceId", old)?.split('\n')?.filter { it.isNotEmpty() }.orEmpty()
    }

    /** Last full-screen channel in the current selection, before the one-minute recent-history threshold. */
    suspend fun lastZapped(): ChannelItem? = withContext(Dispatchers.IO) {
        prepareSources()
        val id = (sources.value.scope as? SourceScope.One)?.sourceId
            ?: prefs.getString("lastZapSource", sources.value.primaryId)
        if (id == null || id !in selectedIds()) null
        else zapped(id).firstOrNull()?.let { store.channel(id, it) }
    }

    /** A channel started playing in full screen; W3 passes its provenance explicitly. */
    fun zap(key: String) { sources.value.primaryId?.let { zap(it, key) } }
    fun zap(sourceId: String, key: String) {
        val list = zapped(sourceId)
        prefs.edit().putString("lastZapSource", sourceId).apply {
            if (list.firstOrNull() != key) putString("zapped:$sourceId", (listOf(key) + list.take(1)).joinToString("\n"))
        }.apply()
    }

    /** LIVE-020: the last watched channels of [s] with the time each was watched, most recent first. */
    private suspend fun recentById(id: String): List<Pair<ChannelItem, Long>> = withContext(Dispatchers.IO) {
        prepareSources()
        user.recent(id).mapNotNull { r -> store.channel(id, r.ckey)?.let { it to r.watchedAt } }
    }
    suspend fun recent(s: Source): List<Pair<ChannelItem, Long>> = recentById(catalogueKey(s))

    /** [recent] as it changes (watching, a refresh, edits, «Удалить»): the home rows and the history (HOME-002/004/013). */
    fun recentFlow(s: Source): Flow<List<Pair<ChannelItem, Long>>> =
        db.changes("recent", "source", "channel_state").map { recent(s) }

    /** Number of channels of a list (HOME-008, HOME-014 counts). */
    suspend fun channelCount(f: ChannelFilter): Int = withContext(Dispatchers.IO) { prepareSources(); store.countOf(scoped(f)) }

    /** HOME-013 «Удалить» on a channel: it leaves the history and «Недавние». */
    suspend fun forgetChannels(keys: List<String>) = io { user.forgetRecent(keys) }

    // --- Global search (HOME-007…011) ---

    /**
     * HOME-007: one query across the source — channels, programmes on now or within [Defaults.SEARCH_AHEAD_MS]
     * (HOME-009), films and series; up to [limit] of each, best matches first ([ranked]), with counts (HOME-008).
     * The same word rules as the sections' own search (HOME-010); the kinds are looked up in parallel.
     */
    suspend fun search(s: Source, query: String, now: Long = System.currentTimeMillis(), limit: Int = Defaults.SEARCH_LIMIT): SearchResults {
        val q = query.trim()
        if (searchText(q).isBlank()) return SearchResults(q)
        return searchKeys(catalogueKey(s), null, q, now, limit)
    }

    suspend fun search(query: String, now: Long = System.currentTimeMillis(), limit: Int = Defaults.SEARCH_LIMIT): SearchResults =
        searchKeys("", selectedIds(), query.trim(), now, limit)

    private suspend fun searchKeys(key: String, ids: List<String>?, q: String, now: Long, limit: Int): SearchResults {
        withContext(Dispatchers.IO) { prepareSources() }
        if (searchText(q).isBlank()) return SearchResults(q)
        val ch = ChannelFilter(key, search = q, sourceKeys = ids)
        fun vod(kind: VodKind) = VodFilter(key, kind, search = q, sourceKeys = ids)
        return coroutineScope {
            val channels = async(Dispatchers.IO) { store.first(ch, limit) }
            val channelCount = async(Dispatchers.IO) { store.countOf(ch) }
            val programmes = async(Dispatchers.IO) {
                findProgrammes(ChannelFilter(key, sourceKeys = ids), q, now, limit, now + Defaults.SEARCH_AHEAD_MS)
            }
            val movies = async(Dispatchers.IO) { library.first(vod(VodKind.MOVIE), limit) }
            val movieCount = async(Dispatchers.IO) { library.count(vod(VodKind.MOVIE)) }
            val series = async(Dispatchers.IO) { library.first(vod(VodKind.SERIES), limit) }
            val seriesCount = async(Dispatchers.IO) { library.count(vod(VodKind.SERIES)) }
            val p = programmes.await()
            SearchResults(
                q,
                channels.await().ranked(q) { it.channel.name },
                p,
                movies.await().ranked(q) { it.title },
                series.await().ranked(q) { it.title },
                mapOf(
                    SearchKind.CHANNELS to channelCount.await(), SearchKind.PROGRAMMES to p.size,
                    SearchKind.MOVIES to movieCount.await(), SearchKind.SERIES to seriesCount.await(),
                ),
            )
        }
    }

    /** HOME-011: recent queries, the latest first (kept with the settings, not in the settings file). */
    val searches: List<String>
        get() = settingsPrefs.getString("searches", null)?.split('\n')?.filter { it.isNotBlank() }.orEmpty()

    fun rememberSearch(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        putSearches(listOf(q) + searches.filter { !it.equals(q, ignoreCase = true) })
    }

    fun forgetSearch(query: String) = putSearches(searches - query)

    fun clearSearches() = putSearches(emptyList())

    private fun putSearches(list: List<String>) =
        settingsPrefs.edit().putString("searches", list.take(Defaults.SEARCH_RECENT).joinToString("\n")).apply()

    // --- Library: films and series (SRC-010, SRC-011, VOD-001…012) ---

    /** VOD-001, UI-007: the library sections [s] has (a section without films or series isn't shown). */
    fun libraryKinds(s: Source): Flow<Set<VodKind>> = sourceState.flatMapLatest { withContext(Dispatchers.IO) { prepareSources() }; library.kinds(catalogueKey(s)) }

    private val vodInfos = ConcurrentHashMap<String, VodInfo>()

    /**
     * VOD-004: details the catalogue doesn't carry (duration, cast…) — Xtream asks get_vod_info once per run; M3U has
     * none (null). Errors throw; the card shows what it has.
     */
    suspend fun vodInfo(s: Source, movie: VodItem): VodInfo? = withContext(Dispatchers.IO) {
        val s = movie.sourceId?.let { sourceFor(it) ?: return@withContext null } ?: s
        if (s !is Source.Xtream || movie.kind != VodKind.MOVIE) return@withContext null
        vodInfos[movie.key] ?: loadXtreamVodInfo(s, movie.key).also { vodInfos[movie.key] = it }
    }

    /** VOD-006: episode order and hiding watched ones, per series (kept with the settings, not in the settings file). */
    fun seriesView(key: String): SeriesView {
        val v = seriesPrefs.getString(key, null) ?: return SeriesView()
        return SeriesView(newestFirst = 'n' in v, hideWatched = 'h' in v)
    }

    fun setSeriesView(key: String, v: SeriesView) {
        val code = (if (v.newestFirst) "n" else "") + (if (v.hideWatched) "h" else "")
        seriesPrefs.edit().apply { if (code.isEmpty()) remove(key) else putString(key, code) }.apply()
    }

    /** When the library of [s] was imported; null = not yet. */
    suspend fun librarySavedAt(s: Source): Long? = withContext(Dispatchers.IO) { prepareSources(); library.savedAt(catalogueKey(s)) }

    /** The category column of a section: «Избранное», «Недавние», «Все», collections, categories (VOD-001). */
    fun vodGroups(s: Source, kind: VodKind, withHidden: Boolean = false): Flow<List<VodGroupCount>> = sourceState.flatMapLatest { withContext(Dispatchers.IO) { prepareSources() }; library.groups(catalogueKey(s), kind, withHidden) }

    fun vodCategories(s: Source, kind: VodKind, withHidden: Boolean = false): Flow<List<CategoryCount>> =
        sourceState.flatMapLatest { withContext(Dispatchers.IO) { prepareSources() }; library.categories(catalogueKey(s), kind, withHidden) }

    /** A catalogue, paged (VOD-001, VOD-003); search by word starts like the channels (HOME-010). */
    fun vod(f: VodFilter): Flow<PagingData<VodItem>> = sourceState.flatMapLatest { withContext(Dispatchers.IO) { prepareSources() }; library.items(scoped(f)) }

    /** Number of items of a list (HOME-008 counts). */
    suspend fun vodCount(f: VodFilter): Int = io { library.count(scoped(f)) }

    /** The first [n] items of a list (HOME-007: up to 500 of each kind). */
    suspend fun firstVod(f: VodFilter, n: Int): List<VodItem> = withContext(Dispatchers.IO) { prepareSources(); library.first(scoped(f), n) }

    suspend fun vodPage(f: VodFilter, offset: Long, n: Int): List<VodItem> = withContext(Dispatchers.IO) {
        prepareSources(); library.slice(scoped(f), offset, n)
    }

    suspend fun vodItem(s: Source, kind: VodKind, key: String): VodItem? = withContext(Dispatchers.IO) { prepareSources(); library.item(catalogueKey(s), kind, key) }

    suspend fun vodIndexOf(f: VodFilter, key: String): Int? = withContext(Dispatchers.IO) { prepareSources(); library.indexOf(scoped(f), key) }

    /**
     * Episodes of [series] with their progress, specials (season 0) last. Xtream loads them on first opening
     * (get_series_info) and again when older than [Defaults.EPISODES_MAX_AGE_MS] or [refresh]; a failed reload
     * keeps the stored ones, a failed first load throws (HttpException carries the server's code, SRC-011).
     */
    suspend fun episodes(s: Source, series: VodItem, refresh: Boolean = false): List<Episode> =
        readEpisodes(s, series, refresh, null, 0)

    suspend fun episodePage(series: VodItem, offset: Long, n: Int): List<Episode> {
        require(offset >= 0 && n in 1..101)
        return readEpisodes(entry(requireNotNull(series.sourceId)).source, series, false, offset, n)
    }

    private suspend fun readEpisodes(s: Source, series: VodItem, refresh: Boolean, offset: Long?, n: Int): List<Episode> {
        val origin = series.sourceId?.let { entry(it).source } ?: s
        val id = series.sourceId ?: catalogueKey(origin)
        return sourceWork(id) {
            withContext(Dispatchers.IO) {
                prepareSources()
                val s = origin
                val key = id
                if (s is Source.Xtream) {
                    val at = library.episodesAt(key, series.key)
                    if (refresh || at == null || System.currentTimeMillis() - at > Defaults.EPISODES_MAX_AGE_MS) {
                        try {
                            library.storeEpisodes(key, series.key, loadXtreamEpisodes(s, series.key, series.title))
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            if (at == null) throw e
                        }
                    }
                }
                if (offset == null) library.episodes(key, series.key) else library.episodeSlice(key, series.key, offset, n)
            }
        }
    }

    /** An episode by key (from history or the home row), if stored. */
    suspend fun episode(s: Source, key: String): Episode? = withContext(Dispatchers.IO) { prepareSources(); library.episode(catalogueKey(s), key) }

    suspend fun setVodFavorite(key: String, on: Boolean) = io { libraryUser.setFavorite(key, on) }
    suspend fun setVodHidden(keys: List<String>, hidden: Boolean) = io { libraryUser.setHidden(keys, hidden) }
    suspend fun renameVod(key: String, name: String?) = io { libraryUser.rename(key, name) }
    suspend fun setVodCategoriesHidden(s: Source, kind: VodKind, names: List<String>, hidden: Boolean) =
        io { libraryUser.setCategoriesHidden(catalogueKey(s), kind, names, hidden) }
    suspend fun renameVodCategory(s: Source, kind: VodKind, name: String, title: String?) = io { libraryUser.renameCategory(catalogueKey(s), kind, name, title) }
    suspend fun reorderVodCategories(s: Source, kind: VodKind, names: List<String>) = io { libraryUser.reorderCategories(catalogueKey(s), kind, names) }
    suspend fun reorderVod(s: Source, kind: VodKind, group: VodGroup, keys: List<String>) = io { libraryUser.reorder(catalogueKey(s), kind, group, keys) }

    fun vodCollections(kind: VodKind): Flow<List<VodCollection>> = libraryUser.collections(kind)
    suspend fun createVodCollection(kind: VodKind, name: String): Long = io { libraryUser.createCollection(kind, name) }
    suspend fun renameVodCollection(id: Long, name: String) = io { libraryUser.renameCollection(id, name) }
    suspend fun reorderVodCollections(ids: List<Long>) = io { libraryUser.reorderCollections(ids) }
    suspend fun deleteVodCollection(id: Long) = io { libraryUser.deleteCollection(id) }
    suspend fun addToVodCollection(id: Long, key: String) = io { libraryUser.addToCollection(id, key) }
    suspend fun removeFromVodCollection(id: Long, key: String) = io { libraryUser.removeFromCollection(id, key) }

    suspend fun vodEdits(s: Source, kind: VodKind, category: String?): Edits = io { libraryUser.edits(catalogueKey(s), kind, category) }
    suspend fun resetVodEdits(s: Source, kind: VodKind, category: String?) = io { libraryUser.reset(catalogueKey(s), kind, category) }
    suspend fun vodEdits(sourceId: String, kind: VodKind, category: String?): Edits = io { libraryUser.edits(entry(sourceId).id, kind, category) }
    suspend fun resetVodEdits(sourceId: String, kind: VodKind, category: String?) = io { libraryUser.reset(entry(sourceId).id, kind, category) }

    // --- Watching (VOD-008, VOD-010, HOME-002, HOME-013) ---

    /** VOD-010: where a film stopped; near the end it becomes watched instead (VOD-008). Call it periodically too. */
    suspend fun savePosition(movie: VodItem, position: Long, duration: Long) = io { libraryUser.savePosition(movie.watchRow(), position, duration) }

    suspend fun savePosition(series: VodItem, episode: Episode, position: Long, duration: Long) =
        io { libraryUser.savePosition(episode.watchRow(series), position, duration) }

    /** VOD-008: mark a film watched / not watched. */
    suspend fun setWatched(movie: VodItem, watched: Boolean) = io { libraryUser.setWatched(listOf(movie.watchRow()), watched) }

    /** VOD-008: mark episodes (one, or a season's) watched / not watched. */
    suspend fun setWatched(series: VodItem, episodes: List<Episode>, watched: Boolean) =
        io { libraryUser.setWatched(episodes.map { it.watchRow(series) }, watched) }

    suspend fun watch(key: String): Watch? = libraryUser.watch(key)

    /** HOME-013: everything watched, the latest first; [kind] null = all. */
    fun history(kind: VodKind? = null): Flow<PagingData<Watch>> =
        sourceState.flatMapLatest { state ->
            withContext(Dispatchers.IO) { prepareSources() }
            Pager(PagingConfig(pageSize = Defaults.VOD_PAGE_SIZE)) {
                db.libraryUser().scopedHistory(kind, selectedIds(), state.scope == SourceScope.All)
            }.flow
        }

    /** HOME-002: started films and the last episode of started series; [source] limits to playable, visible titles. */
    fun unfinished(limit: Int, source: Source? = null): Flow<List<Watch>> = sourceState.flatMapLatest {
        withContext(Dispatchers.IO) { prepareSources() }
        val ids = source?.let { listOf(catalogueKey(it)) } ?: selectedIds()
        if (ids.isEmpty()) flowOf(emptyList()) else combine(ids.map { libraryUser.unfinished(limit, it) }) { lists ->
            lists.flatMap { it }.sortedByDescending { it.watchedAt }.take(limit)
        }
    }

    /** HOME-013 «Удалить» / «Очистить историю»: with their marks and positions; clearing forgets the recent channels too. */
    suspend fun forget(keys: List<String>) = io { libraryUser.forget(keys) }
    suspend fun clearHistory() = io {
        db.runInTransaction {
            when (val scope = sources.value.scope) {
                SourceScope.All -> { libraryUser.clearHistory(); user.clearRecent() }
                is SourceScope.One -> {
                    db.openHelper.writableDatabase.execSQL("DELETE FROM watch WHERE sourceId = ?", arrayOf(scope.sourceId))
                    user.clearRecent(scope.sourceId)
                }
            }
        }
    }

    /** HOME-013 screen: the latest films and episodes watched, as they change. */
    fun historyList(limit: Int = Defaults.HISTORY_LIMIT): Flow<List<Watch>> = sourceState.flatMapLatest { state ->
        withContext(Dispatchers.IO) { prepareSources() }
        db.libraryUser().scopedLatest(limit, selectedIds(), state.scope == SourceScope.All)
    }

    /**
     * HOME-006: what «Продолжить» starts now ([quickContinue]); follows watching. The episode after a finished one is
     * looked up among the stored episodes only (no network).
     */
    fun quickContinue(s: Source): Flow<ContinueItem?> = quickContinueById(catalogueKey(s))
        .onStart { withContext(Dispatchers.IO) { prepareSources() } }

    private fun quickContinueById(id: String): Flow<ContinueItem?> =
        combine(libraryUser.unfinished(1, id), libraryUser.lastFinishedEpisode(id),
            db.changes("recent", "source", "channel_state").map { recentById(id) }) { unfinished, finished, channels ->
            val next = finished?.seriesKey?.let { series ->
                val list = library.episodes(id, series)
                list.find { it.key == finished.vkey }?.let { nextEpisode(list, it) }
            }
            quickContinue(unfinished.firstOrNull(), finished, next, channels.firstOrNull())
        }.distinctUntilChanged()

    // --- Guide (EPG-001…007) ---

    fun epgSources(): Flow<List<EpgSource>> = epg.sources()

    /** "Взять из плейлиста" (EPG-001, SRC-008): the M3U header's addresses, the account's xmltv.php for Xtream. */
    suspend fun playlistEpgUrls(s: Source): List<String> = playlistEpgUrls(s, catalogueKey(s))
    suspend fun playlistEpgUrls(sourceId: String): List<String> = playlistEpgUrls(entry(sourceId).source, sourceId)
    private suspend fun playlistEpgUrls(s: Source, sourceId: String): List<String> = when (s) {
        is Source.M3u -> store.epgUrls(sourceId)
        is Source.Xtream -> listOf(xtreamXmltvUrl(s))
    }

    /** Adds a guide source; it is downloaded by [refreshEpg] / [refreshDueEpg], not here (the user agrees first). */
    suspend fun addEpgSource(url: String): EpgSource = io { epg.addSource(url) }

    suspend fun addEpgSource(source: EpgSource): EpgSource = io { epg.addSource(source) }

    /** User-Agent, schedule, shift, priority of a source. */
    suspend fun updateEpgSource(s: EpgSource) = io { epg.updateSource(s) }

    suspend fun removeEpgSource(id: Long) = withContext(Dispatchers.IO) { epgLock.withLock { epg.removeSource(id) } }

    /**
     * Downloads and imports one guide source (EPG-003) in the background; screens keep the old guide until it ends.
     * The result (or the error) is also stored as the source's status.
     */
    suspend fun refreshEpg(id: Long): EpgResult = withContext(Dispatchers.IO) {
        val job = coroutineContext
        epgLock.withLock {
            val src = epg.source(id) ?: throw CoreException(ErrorCode.EPG_SOURCE_GONE)
            val now = System.currentTimeMillis()
            epgAttempts[id] = now
            try {
                httpStream(src.url, src.userAgent ?: Defaults.USER_AGENT) { input ->
                    epg.import(id, unpacked(input), settings.epgDays, now) { job.ensureActive() }
                }.also {
                    updateMatchReviews { states -> states.mapValues { (_, state) -> state.copy(result = null, error = null) } }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                epg.attempted(id, now, failedStatus(e))
                throw e
            }
        }
    }

    /** How long until the next guide source is due (null = none by time), for a scheduling loop like the playlist's. */
    suspend fun epgWaitMs(): Long? {
        val now = System.currentTimeMillis()
        return epg.sourceList().mapNotNull { it.refresh.waitMs(it.savedAt ?: 0, epgAttempts[it.id] ?: 0, now, it.refreshDays) }.minOrNull()
    }

    /** Refreshes the guide sources that are due; a failing one doesn't stop the others. Returns the errors. */
    suspend fun refreshDueEpg(): List<Exception> {
        val now = System.currentTimeMillis()
        val errors = ArrayList<Exception>()
        for (src in epg.sourceList()) {
            val wait = src.refresh.waitMs(src.savedAt ?: 0, epgAttempts[src.id] ?: 0, now, src.refreshDays) ?: continue
            if (wait > 0) continue
            try {
                refreshEpg(src.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errors += e
            }
        }
        return errors
    }

    /**
     * Xtream short EPG (EPG-002) of a channel no XMLTV covers: the current and next programmes from the server,
     * stored like any guide. Cached: asked again when less than an hour of it is left. Call it for the channel
     * the user is looking at (preview, player).
     */
    suspend fun loadShortEpg(s: Source, ch: Channel) {
        val origin = ch.sourceId?.let { entry(it).source } ?: s
        val id = ch.sourceId ?: catalogueKey(origin)
        sourceWork(id) {
            withContext(Dispatchers.IO) {
                val s = origin
                shortEpgLock.withLock {
                    coroutineContext.ensureActive()
                    if (s !is Source.Xtream || !epg.needsShortEpg(id, ch.key)) return@withLock
                    val now = System.currentTimeMillis()
                    if (now - (shortEpgAsked[ch.key] ?: 0) < Defaults.SHORT_EPG_AHEAD_MS) return@withLock
                    shortEpgAsked[ch.key] = now
                    val list = runInterruptible { loadShortEpg(s, xtreamStreamId(ch.key), Defaults.SHORT_EPG_LIMIT) }
                    coroutineContext.ensureActive()
                    if (list.isNotEmpty()) epgLock.withLock {
                        coroutineContext.ensureActive()
                        epg.storeShortEpg(ch.key, list, now)
                    }
                }
            }
        }
    }

    /**
     * EPG-005 "Сопоставить автоматически" for the channels of [s] without a guide: sure pairs are bound, the rest is
     * returned for review. Guides that now have to provide programmes for more channels are downloaded again.
     */
    suspend fun autoMatchEpg(s: Source): AutoMatch = autoMatchEpg(s, catalogueKey(s))

    private suspend fun autoMatchEpg(s: Source, key: String): AutoMatch {
        val (result, refetch) = withContext(Dispatchers.IO) { epgLock.withLock {
            if (!isCurrentEpgConnection(s, key)) throw CancellationException("Source changed")
            epg.autoMatch(key).also { (result, _) ->
                updateMatchReviews { states ->
                    if (!isCurrentEpgConnection(s, key)) throw CancellationException("Source changed")
                    states + (key to EpgMatchReview(running = true, result = result))
                }
            }
        } }
        val errors = refreshBoundEpg(refetch)
        return withContext(Dispatchers.IO) { epgLock.withLock {
            if (!isCurrentEpgConnection(s, key)) throw CancellationException("Source changed")
            val current = matchReviews.value[key] ?: return@withLock result
            val reviewed = current.result ?: AutoMatch(result.sure, result.unsure.mapNotNull { (channel, _) ->
                if (channel.key in current.handled) return@mapNotNull null
                val suggestions = epg.suggestions(channel.name)
                val bound = epg.binding(key, channel.key)?.epgId
                if (suggestions.any { it.entry.id == bound }) null
                else suggestions.take(Defaults.EPG_MATCH_SUGGESTIONS).filter { it.score >= Defaults.EPG_MATCH_MIN }
                    .takeIf { it.isNotEmpty() }?.let { channel to it }
            })
            val published = updateMatchReviews { states ->
                if (!isCurrentEpgConnection(s, key)) throw CancellationException("Source changed")
                val state = states[key] ?: return@updateMatchReviews states
                val remaining = if (state.handled.isEmpty()) reviewed
                    else AutoMatch(reviewed.sure, reviewed.unsure.filter { it.first.key !in state.handled })
                states + (key to state.copy(running = false, result = remaining, error = errors.takeIf { it.isNotEmpty() }
                    ?.joinToString("; ") { it.message ?: it.javaClass.simpleName }))
            }
            published[key]?.result ?: reviewed
        } }
    }

    /** "Привязать телегид": all guide channels, the most similar to [name] first. */
    suspend fun epgSuggestions(name: String): List<Suggestion> = io { epg.suggestions(name) }

    /**
     * The user's guide bindings (EPG-004/005; null entry = back to automatic), [takeLogo] = the guide's logo too.
     * They win over automatic binding and survive refreshes. Optional shifts commit in the same transaction.
     * Returns refresh errors separately from the saved edit.
     */
    suspend fun bindEpg(
        bindings: List<Pair<String, EpgEntry?>>, takeLogo: Boolean = false, shifts: Map<String, Int?> = emptyMap(),
    ): List<Exception> {
        val refetch = withContext(Dispatchers.IO) {
            epgLock.withLock { epg.bind(bindings.map { (key, e) -> Triple(key, e?.xmltvId, e?.icon) }, takeLogo, shifts) }
        }
        return refreshBoundEpg(refetch)
    }

    /** Refresh failures don't undo a committed edit or hide the matching result. */
    private suspend fun refreshBoundEpg(ids: Set<Long>): List<Exception> {
        val errors = ArrayList<Exception>()
        for (id in ids) {
            try { refreshEpg(id) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { errors += e }
        }
        return errors
    }

    /** The channel's own guide shift in minutes (EPG-007), null = the source's / global one. */
    suspend fun setEpgShift(key: String, minutes: Int?) = io {
        require(minutes == null || (minutes in -840..840 && minutes % 15 == 0))
        user.setEpgShift(key, minutes)
    }

    // --- Settings file (BAK-011) ---

    /** What a settings file holds, as it is now: the source, settings, guide sources and every channel edit. */
    suspend fun backup(): Backup = io {
        Backup(
            registry = sources.value, settings = settings, guides = epg.sourceRows(), channels = user.dump(),
            library = libraryUser.dump(), watched = libraryUser.watched(),
        )
    }

    /** Writes the settings file to [out] (and closes it); the Xtream password only [withPassword]. */
    suspend fun saveSettingsFile(out: OutputStream, withPassword: Boolean, appVersion: String) {
        val b = backup()
        io { writeBackup(out, b, withPassword, appVersion, System.currentTimeMillis()) }
    }

    /** Reads a settings file; nothing changes yet. A foreign, damaged or newer file throws [CoreException] (BACKUP_…). */
    suspend fun readSettingsFile(input: InputStream): Backup = io { input.use(::readBackup) }

    /**
     * Replaces the current settings with those of [b] (parts it doesn't have stay). Guide sources are replaced (their
     * guides download again), channel edits replaced in one transaction. The caller then refreshes the source.
     */
    suspend fun restore(b: Backup) = withContext(Dispatchers.IO) {
        managementLock.withLock {
            val previous = sources.value
            val restored = b.registry?.let { state ->
                // Password-free exports omit the legacy cache hash, but imported item keys must stay unprefixed.
                state.copy(entries = state.entries.map { entry ->
                    if (entry.legacyUserKey != null && entry.legacyCacheKey == null) entry.copy(legacyCacheKey = entry.id) else entry
                })
            } ?: b.source?.let { connection ->
                // Version 1 keys were not namespaced: retain their aliases when importing on a fresh install too.
                val primary = previous.primary
                val name = if (connection is Source.M3u) "M3U" else "Xtream"
                val entry = SourceEntry(id = primary?.id ?: java.util.UUID.randomUUID().toString(),
                    name = primary?.name ?: name, label = primary?.label ?: name, source = connection,
                    legacyCacheKey = connection.cacheKey(), legacyUserKey = connection.userKey())
                if (primary == null) SourceRegistryState(listOf(entry), entry.id, SourceScope.One(entry.id))
                else previous.copy(entries = previous.entries.map { if (it.id == primary.id) entry else it })
            }
            val oldIds = previous.entries.map { it.id }
            try {
                oldIds.forEach { stopSource(it) }
                importLock.withLock { libraryLock.withLock { epgLock.withLock {
                    db.runInTransaction {
                        val others = if (b.registry == null && b.source != null) previous.entries.filter { it.id != previous.primaryId } else emptyList()
                        fun ownedCategory(key: String) = others.any { key.startsWith("${it.legacyUserKey ?: it.id}|") }
                        val otherIds = others.map { it.id }
                        val slots = otherIds.joinToString(",") { "?" }
                        fun ownedChannel(key: String) = others.any { key.startsWith("${it.id}|") } || db.query(
                            androidx.sqlite.db.SimpleSQLiteQuery("SELECT EXISTS(SELECT 1 FROM channel ch JOIN source s ON s.id = ch.sourceId WHERE s.savedAt IS NOT NULL AND s.sourceKey IN ($slots) AND ch.ckey = ?)",
                                (otherIds + key).toTypedArray()),
                        ).use { it.moveToFirst(); it.getInt(0) != 0 }
                        fun ownedVod(key: String) = others.any { key.startsWith("${it.id}|") } || db.query(
                            androidx.sqlite.db.SimpleSQLiteQuery("SELECT EXISTS(SELECT 1 FROM vod v JOIN library l ON l.id = v.libraryId WHERE l.savedAt IS NOT NULL AND l.sourceKey IN ($slots) AND v.ckey = ?)",
                                (otherIds + key).toTypedArray()),
                        ).use { it.moveToFirst(); it.getInt(0) != 0 }
                        b.guides?.let(epg::replaceSources)
                        b.channels?.let { saved ->
                            val old = user.dump()
                            user.replace(if (others.isEmpty()) saved else saved.copy(
                                channels = saved.channels + old.channels.filter { ownedChannel(it.ckey) },
                                categories = saved.categories + old.categories.filter { ownedCategory(it.ckey) },
                                order = old.order.filterKeys(::ownedCategory) + saved.order,
                                collections = saved.collections + old.collections.map { it.copy(channels = it.channels.filter(::ownedChannel)) }.filter { it.channels.isNotEmpty() },
                            ))
                        }
                        b.library?.let { saved ->
                            val old = libraryUser.dump()
                            libraryUser.replace(if (others.isEmpty()) saved else saved.copy(
                                items = saved.items + old.items.filter { ownedVod(it.vkey) },
                                categories = saved.categories + old.categories.filter { ownedCategory(it.ckey) },
                                order = old.order.filterKeys(::ownedCategory) + saved.order,
                                collections = saved.collections + old.collections.map { it.copy(items = it.items.filter(::ownedVod)) }.filter { it.items.isNotEmpty() },
                            ))
                        }
                        b.watched?.let { rows ->
                            val saved = if (b.source != null && b.registry == null) rows.map { it.copy(sourceId = it.sourceId ?: restored?.primaryId) } else rows
                            val kept = if (others.isEmpty()) emptyList() else libraryUser.watched().filter { row ->
                                others.any { it.id == row.sourceId } || (row.sourceId == null && ownedVod(row.seriesKey ?: row.vkey)) }
                            libraryUser.replaceWatched((saved + kept).distinctBy { it.vkey })
                        }
                        epg.rebind()
                    }
                    b.settings?.let { settings = it }
                    if (b.channels != null) lastGroup = ChannelGroup.All
                    if (restored != null) {
                        registry.restore(restored)
                        val edit = prefs.edit().putBoolean("passwordMissing", b.passwordMissing && b.registry == null)
                        restored.entries.forEach { next ->
                            val old = previous.entries.find { it.id == next.id } ?: return@forEach
                            if (old.source != next.source || old.legacyUserKey != next.legacyUserKey ||
                                (old.legacyCacheKey == null) != (next.legacyCacheKey == null)) {
                                edit.putBoolean("refreshRequired:${next.id}", true)
                            }
                            if (old.source is Source.Xtream && old.source != next.source)
                                edit.putBoolean("episodesDirty:${next.id}", true)
                        }
                        edit.apply()
                        publishSources()
                    }
                    vodInfos.clear()
                } } }
            } finally { synchronized(sourceJobs) { unavailable.removeAll(oldIds.toSet()) } }
        }
    }

    /**
     * Matches the saved channels of [s] against the logo database [logoSource] (or clears the matches when null)
     * and stores the result next to the channels. Returns (channels with a logo found, all channels).
     */
    suspend fun matchLogos(s: Source, logoSource: String?): Pair<Int, Int> = matchLogos(catalogueKey(s), logoSource)
    suspend fun matchLogos(sourceId: String, logoSource: String?): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val key = sourceId
        val job = coroutineContext
        val index = logoSource?.let { LogoIndex.load(ctx, it, store.allChannels(key)) }
        store.applyAutoLogos(key) { ch -> job.ensureActive(); index?.find(ch) }
    }
}

private fun VodItem.watchRow() = Watch(key, VodKind.MOVIE, title = safeHistoryTitle(), image = poster,
    watchedAt = 0, sourceId = sourceId, titleSafe = true)

private fun Episode.watchRow(series: VodItem) =
    Watch(key, VodKind.SERIES, series.key, season, episode, series.safeHistoryTitle(),
        safeDisplayTitle(name, url, title ?: "Серия $episode"), image ?: series.poster,
        watchedAt = 0, sourceId = sourceId ?: series.sourceId, titleSafe = true)

/** [seen] = the version the user last ran (null: none recorded, e.g. updated from 0.1, which didn't record it). */
internal fun changelogDue(seen: String?, current: String, updated: Boolean): Boolean =
    if (seen == null) updated else seen != current

/**
 * v0.1 kept the last playlist in `filesDir/playlist.tsv`. Moves it into the database (keeping its source key and
 * download time, so offline start and the refresh schedule carry on) and deletes the file. A damaged file is
 * deleted too: v0.1 would have ignored it as well.
 */
internal fun migrateLegacyCache(filesDir: File, store: PlaylistStore) {
    val file = File(filesDir, "playlist.tsv")
    if (file.exists()) {
        runCatching {
            file.bufferedReader().use { r ->
                val header = readCacheHeader(r) ?: return@use
                store.import(header.sourceKey, header.savedAt) { import -> readCacheChannels(r, import::channel) }
            }
        }
        file.delete()
    }
    File(filesDir, "playlist.tsv.tmp").delete()
}
