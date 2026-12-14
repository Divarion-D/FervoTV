package app.iptvplayer.webapi.sources

import android.net.Uri
import java.net.IDN
import java.net.URI
import java.util.Locale
import app.iptvplayer.core.Repository
import app.iptvplayer.core.model.Source
import app.iptvplayer.core.model.SourceScope
import app.iptvplayer.core.model.SourceEntry
import app.iptvplayer.core.db.LibraryState
import app.iptvplayer.webapi.WebApiOperation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import org.json.JSONArray
import org.json.JSONObject

/** Connection values are input-only. Repository owns identity, snapshots and scope persistence. */
class SourceOperations(private val repo: Repository) {
    private val mutation = Mutex()
    val operations: Map<String, WebApiOperation> = buildMap {
        put("source.state") { state() }
        put("source.list") { state() }
        for (name in listOf("add", "update", "remove", "retry", "refresh", "select", "primary", "check")) {
            put("source.$name") { args ->
                // Reject before queuing: a browser timeout must never enqueue another import.
                check(mutation.tryLock())
                val result = try { change(name, args) } finally { mutation.unlock() }
                if (name == "select") state() else result
            }
        }
    }

    private suspend fun state(): JSONObject {
        if (mutation.isLocked) return JSONObject().put("loading", true)
        val summaries = repo.sourceSummaries().first()
        val registry = repo.sources.value
        val pending = summaries.firstOrNull { it.savedAt == null || repo.refreshRequired(it.entry.id) }
        return JSONObject().put("loading", false).put("configured", summaries.isNotEmpty())
            .put("editableOptions", true)
            .put("cached", summaries.any { it.savedAt != null }).put("pending", pending != null)
            .put("pendingSourceId", pending?.entry?.id ?: JSONObject.NULL)
            .put("primaryId", registry.primaryId ?: JSONObject.NULL)
            .put("selected", (registry.scope as? SourceScope.One)?.sourceId ?: JSONObject.NULL)
            .put("items", JSONArray().apply {
                for (summary in summaries) {
                    val entry = summary.entry
                    put(JSONObject().put("sourceId", entry.id).put("title", display(entry.name, entry.source))
                        .put("label", display(entry.label, entry.source)).put("type", entry.type.name)
                        .put("channels", summary.channels ?: JSONObject.NULL)
                        .put("movies", summary.movies ?: JSONObject.NULL).put("series", summary.series ?: JSONObject.NULL)
                        .put("savedAt", summary.savedAt ?: JSONObject.NULL)
                        .put("pending", summary.savedAt == null || repo.refreshRequired(entry.id)).apply {
                            (entry.source as? Source.Xtream)?.let { put("hls", it.hls) }
                        })
                }
            })
    }

    private suspend fun change(name: String, args: JSONObject): Any {
        when (name) {
            "select" -> {
                val id = args.opt("sourceId")
                require(id == JSONObject.NULL || id is String)
                if (id is String) require(repo.sourceFor(id) != null)
                repo.selectSources(if (id is String) SourceScope.One(id) else SourceScope.All)
            }
            "primary" -> repo.setPrimarySource(id(args))
            "remove" -> {
                require(args.opt("confirmed") == true)
                repo.deleteSource(id(args))
                return JSONObject().put("removed", true)
            }
            "check" -> {
                val info = if (args.has("sourceId")) repo.checkAccount(id(args)) else repo.checkAccount(connection(args.getJSONObject("connection")))
                requireNotNull(info)
                return JSONObject().put("active", info.isActive ?: JSONObject.NULL)
                    .put("trial", info.isTrial ?: JSONObject.NULL)
                    .put("expiresAtEpochSeconds", info.expiresAtEpochSeconds ?: JSONObject.NULL)
                    .put("activeConnections", info.activeConnections ?: JSONObject.NULL)
                    .put("maxConnections", info.maxConnections ?: JSONObject.NULL)
            }
            "retry" -> load(if (args.has("sourceId")) id(args) else requireNotNull(repo.sources.value.primaryId))
            "refresh" -> {
                val scope = if (args.opt("sourceId") == JSONObject.NULL) SourceScope.All else SourceScope.One(id(args))
                check(repo.refreshSources(scope).isEmpty())
                return JSONObject().put("savedAtMs", repo.sourceSummaries().first()
                    .filter { scope == SourceScope.All || (scope as SourceScope.One).sourceId == it.entry.id }
                    .mapNotNull { it.savedAt }.maxOrNull() ?: JSONObject.NULL)
            }
            "add" -> {
                val input = if (args.has("connection")) args.getJSONObject("connection") else args
                val source = repo.recognize(connection(input))
                val registry = repo.sources.value
                val startup = if (args.has("startup")) (args.opt("startup") as? Boolean ?: throw IllegalArgumentException()) else false
                val entry = registry.entries.firstOrNull { it.source == source } ?: run {
                    val title = text(args, "title", if (source is Source.M3u) "M3U" else "Xtream", 80)
                    val label = text(args, "label", title.take(32), 32)
                    val primary = registry.primary
                    if (startup && registry.entries.size == 1 && primary != null && repo.savedAt(primary.id) == null)
                        repo.updateSource(primary.id, title, label, source)
                    else repo.addSource(title, label, source)
                }
                val count = load(entry.id)
                return if (args.has("connection")) item(entry) else count
            }
            "update" -> {
                val sourceId = id(args)
                val entry = repo.sources.value.entries.first { it.id == sourceId }
                require(!args.has("connection") || !args.has("options"))
                val source = when {
                    args.has("connection") -> repo.recognize(connection(args.getJSONObject("connection"), entry.source))
                    args.has("options") -> options(entry.source, args.getJSONObject("options"))
                    else -> entry.source
                }
                val updated = repo.updateSource(sourceId, text(args, "title", entry.name, 80), text(args, "label", entry.label, 32), source)
                if (source != entry.source || repo.refreshRequired(sourceId)) load(sourceId)
                return item(updated)
            }
        }
        return true
    }

    private suspend fun load(sourceId: String): Int {
        val count = repo.loadSource(sourceId)
        val state = repo.sourceLibraryStates.first { it[sourceId] !is LibraryState.Running }[sourceId]
        if (state is LibraryState.Failed) throw state.error
        return count
    }

    private fun item(entry: SourceEntry) = JSONObject().put("sourceId", entry.id)
        .put("title", display(entry.name, entry.source)).put("label", display(entry.label, entry.source)).put("type", entry.type.name)

    private fun header(args: JSONObject, key: String, old: String?): String? {
        if (!args.has(key)) return old
        val value = args.opt(key) as? String ?: throw IllegalArgumentException()
        require(value.length <= 1024 && value.none(Char::isISOControl))
        return value.trim().ifEmpty { null }
    }

    private fun options(source: Source, patch: JSONObject): Source {
        require(patch.length() > 0 && patch.keys().asSequence().all { it in setOf("userAgent", "referer", "hls") })
        require(!patch.has("hls") || source is Source.Xtream && patch.opt("hls") is Boolean)
        return when (source) {
            is Source.M3u -> source.copy(userAgent = header(patch, "userAgent", source.userAgent), referer = header(patch, "referer", source.referer))
            is Source.Xtream -> source.copy(userAgent = header(patch, "userAgent", source.userAgent), referer = header(patch, "referer", source.referer),
                hls = if (patch.has("hls")) patch.getBoolean("hls") else source.hls)
        }
    }

    private fun id(args: JSONObject): String = text(args, "sourceId", max = 36).also { require(repo.sourceFor(it) != null) }

    private fun text(args: JSONObject, key: String, default: String? = null, max: Int): String {
        val value = if (args.has(key)) args.opt(key) as? String else default
        return requireNotNull(value).trim().also { require(it.isNotEmpty() && it.length <= max && it.none(Char::isISOControl)) }
    }

    private fun connection(args: JSONObject, previous: Source? = null): Source {
        val type = text(args, "type", if (previous is Source.Xtream) "XTREAM" else "M3U", 6)
        val address = text(args, if (type == "XTREAM") "server" else "url", max = 4096)
        val uri = Uri.parse(address)
        require(uri.scheme in setOf("http", "https") && !uri.host.isNullOrBlank() &&
            (uri.port == -1 || uri.port in 1..65535) && address.none(Char::isWhitespace))
        asciiHost(uri)
        val agent = header(args, "userAgent", when (previous) { is Source.M3u -> previous.userAgent; is Source.Xtream -> previous.userAgent; null -> null })
        val referer = header(args, "referer", when (previous) { is Source.M3u -> previous.referer; is Source.Xtream -> previous.referer; null -> null })
        return when (type) {
            "M3U" -> Source.M3u(address, agent, referer)
            "XTREAM" -> {
                val old = previous as? Source.Xtream
                if (old != null) {
                    require((args.has("user") && args.has("pass")) || sameOrigin(uri, Uri.parse(old.server)))
                }
                val pass = if (args.has("pass")) args.opt("pass") as? String else old?.pass
                require(pass != null && pass.length <= 4096 && pass.none(Char::isISOControl))
                val hls = if (args.has("hls")) args.opt("hls") as? Boolean ?: throw IllegalArgumentException() else old?.hls ?: false
                Source.Xtream(address, text(args, "user", old?.user, 256), pass, hls, agent, referer)
            }
            else -> throw IllegalArgumentException()
        }
    }

    internal fun sameOrigin(first: Uri, second: Uri) = first.scheme == second.scheme &&
        asciiHost(first) == asciiHost(second) && port(first) == port(second)

    private fun asciiHost(uri: Uri): String {
        val host = requireNotNull(uri.host)
        if (host.startsWith("[") && host.endsWith("]")) {
            require('%' !in host && runCatching { URI("http://$host").host }.getOrNull() != null)
            // HttpUrl rejects leading zeros in embedded IPv4; URI accepts them.
            if ('.' in host) require(host.substringAfterLast(':').removeSuffix("]").split('.').all {
                it.length == 1 || !it.startsWith('0')
            })
            return host.lowercase(Locale.US)
        }
        return IDN.toASCII(host).lowercase(Locale.US).also { ascii ->
            // Match HttpUrl's decoded DNS-host checks without rejecting valid IP literals.
            require(ascii.isNotEmpty() && ascii.none { it.code <= 0x1f || it.code >= 0x7f || it in " #%/:?@[\\]" })
        }
    }

    private fun port(uri: Uri) = if (uri.port != -1) uri.port else if (uri.scheme == "https") 443 else 80

    private fun display(value: String, source: Source): String {
        var safe = value.replace(Regex("(?i)[a-z][a-z0-9+.-]*://\\S+"), "[address]")
        if (source is Source.Xtream) for (secret in listOf(source.user, source.pass).filter { it.isNotEmpty() }) safe = safe.replace(secret, "[private]")
        return safe.take(80)
    }
}
