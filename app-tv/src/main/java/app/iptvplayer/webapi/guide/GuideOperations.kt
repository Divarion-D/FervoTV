package app.iptvplayer.webapi.guide

import app.iptvplayer.core.Repository
import app.iptvplayer.core.model.ChannelItem
import app.iptvplayer.webapi.WebApi
import org.json.JSONArray
import org.json.JSONObject

/** Uses the same bindings, shifts and non-overlapping schedule as the native guide. */
internal class GuideOperations(private val repo: Repository) {
    suspend fun window(row: ChannelItem, args: JSONObject): JSONArray {
        require(args.has("fromMs") && args.has("toMs"))
        val from = WebApi.integer(args, "fromMs", 0, 0, 8_640_000_000_000_000L)
        val to = WebApi.integer(args, "toMs", 0, from + 1, from + 86_400_000)
        return JSONArray().apply {
            for (p in repo.schedule(requireNotNull(row.channel.sourceId), row.channel.key, from, to)) {
                put(JSONObject().put("fromMs", p.start).put("toMs", p.stop)
                    .put("title", WebApi.display(p.title)).put("description", WebApi.display(p.description.orEmpty())))
            }
        }
    }
}
