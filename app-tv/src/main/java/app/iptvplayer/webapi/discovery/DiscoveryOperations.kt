package app.iptvplayer.webapi.discovery

import app.iptvplayer.core.Repository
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
    private fun offset(args: JSONObject) = WebApi.integer(args, "offset", 0, 0, 500).toInt()
    private fun limit(args: JSONObject) = WebApi.integer(args, "limit", 50, 1, 100).toInt()
    private fun page(rows: List<JSONObject>, offset: Int, limit: Int) = JSONObject()
        .put("items", JSONArray(rows.drop(offset).take(limit)))
        .put("nextOffset", if (offset + limit < rows.size) offset + limit else JSONObject.NULL)

    suspend fun programmes(args: JSONObject): JSONObject {
        val query = WebApi.string(args, "query")
        require(query.isNotBlank() && query.length <= 256)
        val offset = offset(args)
        val limit = limit(args)
        val results = if (args.has("sourceId")) {
            val source = repo.sourceFor(WebApi.string(args, "sourceId")) ?: throw IllegalArgumentException()
            repo.search(source, query, limit = 500)
        } else repo.search(query, limit = 500)
        val rows = results.programmes.mapNotNull { hit ->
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
        val rows = watches.mapNotNull { library.historyItem(it) }.toMutableList()
        if (!unfinished || repo.settings.homeChannels) repo.recentFlow().first().forEach { (row, at) ->
            rows += channelDto(row).put("watchedAt", at)
        }
        return page(rows.sortedByDescending { it.getLong("watchedAt") }, offset, limit)
    }

    suspend fun remove(args: JSONObject): Boolean {
        val ref = WebApi.string(args, "ref")
        if (library.owns(ref)) library.forget(ref) else repo.forgetChannels(listOf(resolve(ref).channel.key))
        return true
    }
}
