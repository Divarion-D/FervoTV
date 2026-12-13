package app.iptvplayer.webapi.discovery

import app.iptvplayer.core.Repository
import app.iptvplayer.core.Defaults
import app.iptvplayer.core.db.ChannelFilter
import app.iptvplayer.core.db.Watch
import app.iptvplayer.core.model.ChannelItem
import app.iptvplayer.webapi.WebApi
import app.iptvplayer.webapi.library.LibraryOperations
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

/** Discovery shares the catalogues' document-local refs and the Compose Repository state. */
internal class DiscoveryOperations(
    private val repo: Repository,
    private val library: LibraryOperations,
    private val channelDto: (ChannelItem) -> JSONObject,
    private val resolve: suspend (String) -> ChannelItem,
) {
    private data class HistoryEntry(val at: Long, val watch: Watch? = null, val channel: ChannelItem? = null)
    private fun offset(args: JSONObject) = WebApi.integer(args, "offset", 0, 0, Int.MAX_VALUE.toLong()).toInt()
    private fun limit(args: JSONObject) = WebApi.integer(args, "limit", 50, 1, 100).toInt()
    private fun page(rows: List<JSONObject>, offset: Int, limit: Int) = JSONObject()
        .put("items", JSONArray(rows.drop(offset).take(limit)))
        .put("nextOffset", if (offset.toLong() + limit < rows.size) offset + limit else JSONObject.NULL)

    suspend fun programmes(args: JSONObject): JSONObject {
        val query = WebApi.string(args, "query")
        require(query.isNotBlank() && query.length <= 256)
        val offset = offset(args)
        val limit = limit(args)
        val sourceId = if (args.has("sourceId")) WebApi.string(args, "sourceId").also {
            require(repo.sourceFor(it) != null)
        } else ""
        val now = System.currentTimeMillis()
        val results = repo.findProgrammes(ChannelFilter(sourceKey = sourceId), query, now, 500, now + Defaults.SEARCH_AHEAD_MS)
        val rows = results.mapNotNull { hit ->
            val channel = hit.sourceId?.let { repo.channel(it, hit.key) } ?: return@mapNotNull null
            JSONObject().put("kind", "programme").put("title", WebApi.display(hit.programme.title))
                .put("startMs", hit.programme.start).put("endMs", hit.programme.stop)
                .put("channel", channelDto(channel))
        }
        return page(rows, offset, limit)
    }

    suspend fun history(args: JSONObject): JSONObject {
        val offset = offset(args)
        val limit = limit(args)
        val unfinished = if (args.has("unfinished")) args.opt("unfinished").also { require(it is Boolean) } == true else false
        val watches = if (unfinished) repo.unfinished(500).first() else repo.historyList(500).first()
        val entries = watches.map { HistoryEntry(it.watchedAt, watch = it) }.toMutableList()
        if (!unfinished || repo.settings.homeChannels) repo.recentFlow().first().forEach { (row, at) ->
            entries += HistoryEntry(at, channel = row)
        }
        val rows = mutableListOf<JSONObject>()
        var skipped = 0
        for (entry in entries.sortedByDescending { it.at }) {
            val row = entry.watch?.let { library.historyItem(it) }
                ?: if (entry.channel != null) channelDto(entry.channel).put("watchedAt", entry.at) else continue
            if (skipped < offset) { skipped++; continue }
            rows += row
            if (rows.size > limit) break
        }
        return JSONObject().put("items", JSONArray(rows.take(limit)))
            .put("nextOffset", if (rows.size > limit) offset + limit else JSONObject.NULL)
    }

    suspend fun remove(args: JSONObject): Boolean {
        val ref = WebApi.string(args, "ref")
        if (library.ownsHistory(ref)) library.forget(ref) else repo.forgetChannels(listOf(resolve(ref).channel.key))
        return true
    }
}
