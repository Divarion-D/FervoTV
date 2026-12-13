package app.iptvplayer.webapi

import app.iptvplayer.webapi.library.LibraryOperations
import app.iptvplayer.webapi.live.LiveCatalog
import app.iptvplayer.core.Repository
import app.iptvplayer.core.db.ChannelGroup
import app.iptvplayer.core.db.ChannelFilter
import app.iptvplayer.core.db.Visibility
import app.iptvplayer.core.model.ChannelItem
import app.iptvplayer.core.model.Source
import app.iptvplayer.core.model.SourceScope
import app.iptvplayer.core.player.PlayerSession
import app.iptvplayer.core.player.playItem
import app.iptvplayer.webapi.guide.GuideOperations
import app.iptvplayer.webapi.discovery.DiscoveryOperations
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

typealias WebApiOperation = suspend (JSONObject) -> Any

/** One instance per trusted document. Host owns transport, player surface and lifecycle. No logging of input. */
class WebApi(
    private val repo: Repository,
    player: PlayerSession? = null,
    extensions: (suspend (String) -> ChannelItem) -> Map<String, WebApiOperation> = { emptyMap() },
) {
    private data class Identity(val sourceId: String, val key: String, val occurrence: Int, val source: Source)
    private val library = LibraryOperations(repo)
    private val live = LiveCatalog(repo)
    fun logo(ref: String): ByteArray? = live.logo(ref)
    suspend fun libraryPlayItem(ref: String) = library.playItem(ref)
    suspend fun saveLibraryPlayback(ref: String, position: Long, duration: Long) = library.savePlayback(ref, position, duration)

    private val refs = LinkedHashMap<String, Identity>(16, .75f, true)
    private val commands = Mutex()
    private val running = ConcurrentHashMap<String, Deferred<Any>>()
    private val registeredExtensions = extensions(::resolve)
    private val guide = GuideOperations(repo)
    private val discovery = DiscoveryOperations(repo, library, ::channelDto) { resolve(it, Visibility.ALL) }
    // The only registration point. Later waves supply exact reserved operations, without replacing core handlers.
    private val adapters: Map<String, WebApiOperation> = buildMap {
        put("source.list") { sources() }
        put("source.select") { args ->
            val id = args.opt("sourceId")
            require(id == JSONObject.NULL || id is String)
            if (id is String) require(repo.sourceFor(id) != null)
            repo.selectSources(if (id is String) SourceScope.One(id) else SourceScope.All)
            sources()
        }
        put("catalog.categories") {
            if (it.optString("kind", "live") == "live") live.categories(it) else library.categories(it)
        }
        put("catalog.list") { page(it) }
        put("catalog.episodes") { library.episodes(it) }
        put("position.get") { library.position(it) }
        put("position.set") { library.position(it, write = true) }
        put("search.list") {
            require(string(it, "query").isNotBlank())
            if (it.optString("kind") == "programme") discovery.programmes(it) else page(it, searchCategories = true)
        }
        put("history.list") { discovery.history(it) }
        put("history.remove") { discovery.remove(it) }
        put("favorite.list") { page(it, favorites = true) }
        put("favorite.set") { args ->
            if (library.owns(string(args, "ref"))) library.favorite(args) else {
                val row = resolve(string(args, "ref"))
                val enabled = args.get("enabled")
                require(enabled is Boolean)
                repo.setFavorite(row.channel, enabled)
                enabled
            }
        }
        put("epg.window") { args ->
            val row = resolve(string(args, "ref"))
            guide.window(row, args)
        }
        if (player != null && "player.open" !in registeredExtensions) put("player.open") { args ->
            val ref = string(args, "ref")
            val item = library.playItem(ref) ?: resolve(ref).channel.playItem()
            withContext(Dispatchers.Main.immediate) { player.open(item) }
            JSONObject().put("ref", args.getString("ref")).put("accepted", true)
        }
        for ((op, handler) in registeredExtensions) {
            require(op in WebApiContract.operations && op !in this && op !in setOf("hello", "capabilities", "request.cancel"))
            put(op, handler)
        }
    }

    /** Invalid envelopes have no response. Cancellation bypasses the command queue. */
    suspend fun reply(raw: String): String? {
        if (raw.length > WebApiContract.MAX_REQUEST) return null
        val request = try { JSONObject(raw) } catch (_: JSONException) { return null }
        val id = request.opt("id") as? String ?: return null
        if (!id.matches(Regex("[0-9]{1,10}"))) return null
        val response = JSONObject().put("v", WebApiContract.VERSION).put("id", id)
        try {
            if (request.opt("v") != WebApiContract.VERSION) return response.put("error", "VERSION").toString()
            val args = request.getJSONObject("args")
            val op = request.getString("op")
            val value: Any = when (op) {
                "hello", "capabilities" -> JSONObject().put("version", 1).put("maxPage", WebApiContract.MAX_PAGE)
                    .put("catalogKinds", JSONArray(listOf("live", "movie", "series")))
                    .put("operations", JSONObject().apply {
                        for (name in WebApiContract.operations) put(name, name in adapters || name in setOf("hello", "capabilities", "request.cancel"))
                    })
                "request.cancel" -> {
                    val target = string(args, "id")
                    require(target != id && target.matches(Regex("[0-9]{1,10}")))
                    val job = running[target]?.takeIf { it.isActive }
                    job?.cancel()
                    JSONObject().put("cancelled", job != null)
                }
                else -> {
                    val handler = adapters[op] ?: return response.put("error", "UNSUPPORTED").toString()
                    supervisorScope {
                        val job = async(start = CoroutineStart.LAZY) { commands.withLock { handler(args) } }
                        if (running.putIfAbsent(id, job) != null) {
                            job.cancel()
                            throw IllegalArgumentException()
                        }
                        try {
                            job.start()
                            job.await()
                        } catch (e: CancellationException) {
                            currentCoroutineContext().ensureActive()
                            throw RequestCancelled()
                        } finally {
                            running.remove(id, job)
                        }
                    }
                }
            }
            response.put("value", value)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            response.put("error", when (e) {
                is RequestCancelled -> "CANCELLED"
                is UnknownRef -> "UNKNOWN_REF"
                is Unsupported -> "UNSUPPORTED"
                is JSONException, is IllegalArgumentException -> "INVALID"
                else -> "UNAVAILABLE"
            })
        }
        return response.toString()
    }

    private fun sources(): JSONObject {
        val state = repo.sources.value
        return JSONObject().put("items", JSONArray().apply {
            for (entry in state.entries) put(JSONObject().put("sourceId", entry.id)
                .put("title", display(entry.name)).put("label", display(entry.label)).put("type", entry.type.name))
        }).put("selected", (state.scope as? SourceScope.One)?.sourceId ?: JSONObject.NULL)
    }

    private suspend fun page(args: JSONObject, favorites: Boolean = false, searchCategories: Boolean = false): JSONObject {
        if (args.optString("kind", "live") in setOf("movie", "series")) return library.list(args, favorites)
        if (args.optString("kind", "live") != "live") throw Unsupported()
        val offset = integer(args, "offset", 0, 0, 9_007_199_254_740_991L)
        val limit = integer(args, "limit", 50, 1, WebApiContract.MAX_PAGE.toLong()).toInt()
        val sourceId = if (args.has("sourceId")) string(args, "sourceId").also { require(repo.sourceFor(it) != null) } else ""
        val query = if (args.has("query")) string(args, "query") else ""
        require(query.length <= 256)
        val group = live.group(args, favorites)
        val filter = ChannelFilter(sourceKey = (group as? ChannelGroup.Category)?.sourceId ?: sourceId,
            search = query, group = group)
        val rows = JSONArray()
        val page = repo.channelPage(filter, offset, limit + 1, searchCategories)
        for (row in page.take(limit)) {
            currentCoroutineContext().ensureActive()
            rows.put(channelDto(row))
        }
        val next = offset + rows.length()
        if (page.size > limit && next > 9_007_199_254_740_991L) throw Unsupported()
        return JSONObject().put("items", rows).put("nextOffset",
            if (page.size > limit) next else JSONObject.NULL)
    }

    private fun channelDto(row: ChannelItem): JSONObject {
        val channel = row.channel
        val ref = reference(row)
        return live.decorate(row, ref, JSONObject().put("ref", ref).put("kind", "live")
            .put("sourceId", channel.sourceId).put("title", displayTitle(channel.name, channel.url))
            .put("category", display(channel.group)).put("number", row.number).put("favorite", row.favorite))
    }

    private fun reference(row: ChannelItem): String {
        val channel = row.channel
        val sourceId = requireNotNull(channel.sourceId)
        val identity = Identity(sourceId, channel.key, row.occurrence, requireNotNull(repo.sourceFor(sourceId)))
        refs.entries.firstOrNull { it.value == identity }?.key?.let { refs[it]; return it }
        val ref = UUID.randomUUID().toString()
        refs[ref] = identity
        if (refs.size > 2048) refs.remove(refs.keys.first())
        return ref
    }

    private suspend fun resolve(ref: String) = resolve(ref, Visibility.VISIBLE)

    private suspend fun resolve(ref: String, visibility: Visibility): ChannelItem {
        val identity = refs[ref] ?: throw UnknownRef()
        if (repo.sourceFor(identity.sourceId) != identity.source) throw UnknownRef()
        val filter = ChannelFilter(sourceKey = identity.sourceId, visibility = visibility)
        val index = repo.indexOf(filter, identity.key, identity.occurrence) ?: throw UnknownRef()
        return repo.channelAt(filter, index)?.takeIf {
            it.channel.key == identity.key && it.occurrence == identity.occurrence
        } ?: throw UnknownRef()
    }

    internal companion object {
        fun integer(args: JSONObject, key: String, default: Long, min: Long, max: Long): Long {
            val value = if (args.has(key)) args.get(key) else default
            require(value is Int || value is Long)
            return (value as Number).toLong().also { require(it in min..max) }
        }

        fun string(args: JSONObject, key: String): String = (args.opt(key) as? String) ?: throw IllegalArgumentException()

        // Legacy imports have no flag distinguishing a URL-derived fallback from a provider title.
        fun displayTitle(name: String, url: String?, title: String = name): String {
            val filename = url?.substringBefore('?')?.substringAfterLast('/')
            return if (name.isBlank() || (filename != null && name == filename)) "Без названия" else display(title)
        }

        fun display(value: String) = value.replace(Regex("(?i)[a-z][a-z0-9+.-]*://\\S+"), "[address]").take(512)
    }
    internal class UnknownRef : Exception()
    internal class Unsupported : Exception()
    private class RequestCancelled : Exception()
}
