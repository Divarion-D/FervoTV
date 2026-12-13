package app.iptvplayer.webapi.library

import app.iptvplayer.core.Repository
import app.iptvplayer.core.db.VodFilter
import app.iptvplayer.core.db.VodGroup
import app.iptvplayer.core.db.Watch
import app.iptvplayer.core.model.*
import app.iptvplayer.core.player.PlayItem
import app.iptvplayer.core.player.PlaybackContent
import app.iptvplayer.core.player.playbackHeaders
import app.iptvplayer.webapi.WebApi
import java.util.UUID
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

/** Private, document-local identities; provider keys, credentials and media URLs never enter DTOs. */
internal class LibraryOperations(private val repo: Repository) {
    private data class Identity(val sourceId: String, val kind: VodKind, val key: String, val source: Source, val series: String? = null)
    private class Reference(val identity: Identity, row: VodItem) {
        var occurrence = row.occurrence
        var observedName = row.providerName
        var observedUrl = row.url
        var guarded = row.duplicate
        fun matches(row: VodItem) = row.providerName == observedName && row.url == observedUrl
        fun accepts(row: VodItem, stable: Boolean) = (!guarded && stable) || matches(row)
        fun observe(row: VodItem) {
            occurrence = row.occurrence
            observedName = row.providerName
            observedUrl = row.url
            guarded = row.duplicate
        }
    }
    private data class Category(val sourceId: String, val kind: VodKind, val name: String, val source: Source)
    // The document can still display earlier pages; their refs live until this WebApi is discarded.
    private val refs = hashMapOf<String, Reference>()
    private val references = hashMapOf<Identity, MutableList<String>>()
    private val categories = linkedMapOf<String, Category>()
    private val unavailableHistory = hashMapOf<String, Watch>()
    private val unavailableRefs = hashMapOf<String, String>()

    fun owns(ref: String) = ref in refs
    fun ownsHistory(ref: String) = owns(ref) || ref in unavailableHistory
    private fun kind(args: JSONObject) = when (WebApi.string(args, "kind")) {
        "movie" -> VodKind.MOVIE
        "series" -> VodKind.SERIES
        else -> throw IllegalArgumentException()
    }
    private fun offset(args: JSONObject) = WebApi.integer(args, "offset", 0, 0, 9_007_199_254_740_991L)
    private fun limit(args: JSONObject) = WebApi.integer(args, "limit", 50, 1, 100).toInt()
    private fun page(rows: List<JSONObject>, offset: Long, limit: Int) = JSONObject()
        .put("items", JSONArray(rows.take(limit))).put("nextOffset", if (rows.size > limit) offset + limit else JSONObject.NULL)

    private fun restrict(identity: Identity) {
        references[identity]?.forEach { refs.getValue(it).guarded = true }
    }

    private suspend fun reference(row: VodItem, episode: Episode? = null): String {
        val id = requireNotNull(row.sourceId)
        val identity = Identity(id, row.kind, episode?.key ?: row.key, requireNotNull(repo.sourceFor(id)), if (episode != null) row.key else null)
        val known = references.getOrPut(identity) { arrayListOf() }
        // A filtered page still proves a collision for every earlier ref of this source/kind/ID.
        if (row.duplicate) restrict(identity)
        val ref = known.firstOrNull {
            val previous = refs.getValue(it)
            previous.occurrence == row.occurrence && previous.accepts(row, stableKey(row))
        } ?: known.filter { refs.getValue(it).matches(row) }.singleOrNull()?.takeIf {
            repo.matchingVodItem(id, row.kind, row.key, row.providerName, row.url)?.occurrence == row.occurrence
        } ?: UUID.randomUUID().toString().also { refs[it] = Reference(identity, row); known += it }
        refs.getValue(ref).observe(row)
        return ref
    }

    private fun stableKey(row: VodItem): Boolean = !row.duplicate &&
        (row.key.substringBeforeLast('|').endsWith(if (row.kind == VodKind.MOVIE) "|movie" else "|series") ||
            (row.url != null && row.key.endsWith("|${row.url}")))

    private fun title(row: VodItem) = WebApi.display(row.safeHistoryTitle())
    private fun episodeTitle(row: Episode) = WebApi.display(safeDisplayTitle(row.name, row.url, row.title ?: "Серия ${row.episode}"))

    private fun identity(ref: String): Identity {
        val identity = refs[ref]?.identity ?: throw WebApi.UnknownRef()
        if (repo.sourceFor(identity.sourceId) != identity.source) throw WebApi.UnknownRef()
        return identity
    }
    private suspend fun resolve(ref: String): Pair<VodItem, Episode?> {
        val id = identity(ref)
        val previous = refs.getValue(ref)
        val at = repo.vodItem(id.sourceId, id.kind, id.series ?: id.key, previous.occurrence)
        if (at?.duplicate == true) restrict(id)
        val row = at?.takeIf { previous.accepts(it, stableKey(it)) }
            ?: repo.matchingVodItem(id.sourceId, id.kind, id.series ?: id.key, previous.observedName, previous.observedUrl)
            ?: throw WebApi.UnknownRef()
        if (row.hidden) throw WebApi.UnknownRef()
        if (row.duplicate) restrict(id)
        previous.observe(row)
        val episode = if (id.series == null) null else repo.episode(id.sourceId, id.key)
            ?.takeIf { it.seriesKey == row.key } ?: throw WebApi.UnknownRef()
        return row to episode
    }
    private fun progress(position: Long = 0, duration: Long = 0, watched: Boolean = false) = JSONObject()
        .put("positionMs", position).put("durationMs", duration).put("watched", watched)
    private fun progress(value: Progress?) = progress(value?.position ?: 0, value?.duration ?: 0, value?.watched ?: false)
    private suspend fun dto(row: VodItem) = JSONObject().put("ref", reference(row)).put("sourceId", row.sourceId)
        .put("kind", if (row.kind == VodKind.MOVIE) "movie" else "series").put("title", title(row))
        .put("category", WebApi.display(row.category)).put("genre", WebApi.display(row.genre.orEmpty()))
        .put("description", WebApi.display(row.plot.orEmpty())).put("year", row.year ?: JSONObject.NULL)
        .put("favorite", row.favorite).put("progress", progress(row.progress))

    suspend fun list(args: JSONObject, favorites: Boolean = false): JSONObject {
        val kind = kind(args)
        val offset = offset(args)
        val limit = limit(args)
        val sourceId = if (args.has("sourceId")) WebApi.string(args, "sourceId").also { require(repo.sourceFor(it) != null) } else ""
        val query = if (args.has("query")) WebApi.string(args, "query") else ""
        require(query.length <= 256)
        require(!favorites || !args.has("categoryRef"))
        val category = if (args.has("categoryRef")) categories[WebApi.string(args, "categoryRef")]?.also {
            if (repo.sourceFor(it.sourceId) != it.source) throw WebApi.UnknownRef()
            require(it.kind == kind && (sourceId.isEmpty() || sourceId == it.sourceId))
        } ?: throw WebApi.UnknownRef() else null
        val filter = VodFilter(category?.sourceId ?: sourceId, kind, when {
            favorites -> VodGroup.Favorites
            category != null -> VodGroup.Category(category.name, category.sourceId)
            else -> VodGroup.All
        }, search = query)
        return page(repo.vodPage(filter, offset, limit + 1).map { dto(it) }, offset, limit)
    }

    suspend fun categories(args: JSONObject): JSONObject {
        val kind = kind(args)
        val offset = offset(args)
        val limit = limit(args)
        val sourceId = if (args.has("sourceId")) WebApi.string(args, "sourceId").also { require(repo.sourceFor(it) != null) } else null
        val rows = if (sourceId == null) repo.vodCategories(kind).first() else
            repo.vodCategories(requireNotNull(repo.sourceFor(sourceId)), kind).first()
        val items = if (offset >= rows.size) emptyList() else rows.drop(offset.toInt()).take(limit + 1)
        return page(items.map { row ->
            val id = sourceId ?: requireNotNull(row.sourceId)
            val identity = Category(id, kind, row.name, requireNotNull(repo.sourceFor(id)))
            val ref = categories.entries.firstOrNull { it.value == identity }?.key ?: UUID.randomUUID().toString().also {
                categories[it] = identity
            }
            JSONObject().put("ref", ref).put("sourceId", id).put("title", WebApi.display(row.title)).put("count", row.count)
        }, offset, limit)
    }

    suspend fun episodes(args: JSONObject): JSONObject {
        val (series, episode) = resolve(WebApi.string(args, "ref"))
        require(series.kind == VodKind.SERIES && episode == null)
        val offset = offset(args)
        val limit = limit(args)
        val rows = repo.episodePage(series, offset, limit + 1)
        return page(rows.map { row ->
            JSONObject().put("ref", reference(series, row)).put("sourceId", series.sourceId).put("kind", "episode")
                .put("title", episodeTitle(row))
                .put("season", row.season).put("episode", row.episode).put("durationMs", row.duration ?: 0)
                .put("progress", progress(row.progress))
        }, offset, limit)
    }

    suspend fun favorite(args: JSONObject): Boolean {
        val (row, episode) = resolve(WebApi.string(args, "ref"))
        require(episode == null)
        val enabled = args.opt("enabled")
        require(enabled is Boolean)
        repo.setVodFavorite(row.key, enabled)
        return enabled
    }

    suspend fun historyItem(watch: Watch): JSONObject? {
        val id = watch.sourceId
        if (id == null || repo.sourceFor(id) == null) {
            val ref = unavailableRefs.getOrPut(watch.vkey) { UUID.randomUUID().toString() }
            unavailableHistory[ref] = watch
            return JSONObject().put("ref", ref).put("kind", if (watch.kind == VodKind.MOVIE) "movie" else "series")
                .put("available", false).put("title", if (watch.titleSafe) WebApi.display(watch.title) else "Без названия")
                .put("episodeTitle", if (watch.titleSafe) WebApi.display(watch.episodeTitle.orEmpty()) else "")
                .put("watchedAt", watch.watchedAt).put("progress", progress(watch.position, watch.duration, watch.watched))
        }
        if (watch.kind == VodKind.SERIES && watch.seriesKey == null) return null
        val row = repo.vodItem(id, watch.kind, watch.seriesKey ?: watch.vkey)?.takeUnless { it.hidden || it.duplicate } ?: return null
        val episode = if (watch.seriesKey != null) repo.episode(id, watch.vkey)
            ?.takeIf { it.seriesKey == row.key } ?: return null else null
        return dto(row).put("watchedAt", watch.watchedAt).put("playback", JSONObject()
            .put("ref", reference(row, episode)).put("kind", if (episode == null) "movie" else "episode")
            .put("title", if (episode == null) title(row) else episodeTitle(episode))
            .put("season", episode?.season).put("episode", episode?.episode)
            .put("progress", progress(watch.position, watch.duration, watch.watched)))
    }

    suspend fun forget(ref: String) {
        unavailableHistory[ref]?.let { previous ->
            val watch = repo.watch(previous.vkey) ?: throw WebApi.UnknownRef()
            if (watch.sourceId != previous.sourceId || (watch.sourceId != null && repo.sourceFor(watch.sourceId) != null)) throw WebApi.UnknownRef()
            repo.forget(listOf(watch.vkey))
            unavailableHistory.remove(ref)
            unavailableRefs.remove(watch.vkey)
            return
        }
        val (row, episode) = resolve(ref)
        require(row.kind == VodKind.MOVIE || episode != null)
        repo.forget(listOf(episode?.key ?: row.key))
    }

    suspend fun position(args: JSONObject, write: Boolean = false): JSONObject {
        val (row, episode) = resolve(WebApi.string(args, "ref"))
        require(row.kind == VodKind.MOVIE || episode != null)
        if (write) {
            require(args.has("positionMs") && args.has("durationMs"))
            val position = WebApi.integer(args, "positionMs", 0, 0, 9_007_199_254_740_991L)
            val duration = WebApi.integer(args, "durationMs", 0, 0, 9_007_199_254_740_991L)
            if (episode == null) repo.savePosition(row, position, duration) else repo.savePosition(row, episode, position, duration)
        }
        val watch = repo.watch(episode?.key ?: row.key)
        return progress(watch?.position ?: 0, watch?.duration ?: 0, watch?.watched ?: false)
    }

    suspend fun savePlayback(ref: String, position: Long, duration: Long) {
        if (!owns(ref) || duration <= 0) return
        try {
            this.position(JSONObject().put("ref", ref).put("positionMs", position.coerceAtLeast(0)).put("durationMs", duration), write = true)
        } catch (_: WebApi.UnknownRef) { /* A removed source has no playable object to update. */ }
    }

    suspend fun playItem(ref: String): PlayItem? {
        if (!owns(ref)) return null
        val (row, episode) = resolve(ref)
        require(row.kind == VodKind.MOVIE || episode != null)
        val saved = repo.watch(episode?.key ?: row.key)
        return PlayItem(episode?.url ?: requireNotNull(row.url), live = false, start = saved?.position ?: 0,
            key = episode?.key ?: row.key, headers = identity(ref).source.playbackHeaders(), title = if (episode == null) title(row) else episodeTitle(episode),
            content = if (episode == null) PlaybackContent.MOVIE else PlaybackContent.SERIES)
    }
}
