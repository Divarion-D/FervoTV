package app.iptvplayer.webapi.live

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import app.iptvplayer.core.Repository
import app.iptvplayer.core.db.ChannelFilter
import app.iptvplayer.core.db.ChannelGroup
import app.iptvplayer.core.model.ChannelItem
import app.iptvplayer.core.model.Source
import app.iptvplayer.core.net.httpStream
import app.iptvplayer.webapi.WebApi
import java.io.ByteArrayOutputStream
import java.util.UUID
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

/** Document-local category and artwork references. No provider URLs enter the DOM. */
internal class LiveCatalog(private val repo: Repository) {
    private data class Category(val sourceId: String, val name: String, val source: Source)
    private val categories = linkedMapOf<String, Category>()
    private val logos = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val favorites = linkedMapOf<Pair<String?, String>, String>()

    fun group(args: JSONObject, favorite: Boolean): ChannelGroup {
        require(!favorite || !args.has("categoryRef"))
        if (favorite) return ChannelGroup.Favorites
        if (!args.has("categoryRef")) return ChannelGroup.All
        val category = categories[WebApi.string(args, "categoryRef")] ?: throw WebApi.UnknownRef()
        if (repo.sourceFor(category.sourceId) != category.source) throw WebApi.UnknownRef()
        require(!args.has("sourceId") || WebApi.string(args, "sourceId") == category.sourceId)
        return ChannelGroup.Category(category.name, category.sourceId)
    }

    suspend fun categories(args: JSONObject): JSONObject {
        require(!args.has("kind") || WebApi.string(args, "kind") == "live")
        val offset = WebApi.integer(args, "offset", 0, 0, Int.MAX_VALUE.toLong()).toInt()
        val limit = WebApi.integer(args, "limit", 50, 1, 100).toInt()
        val source = if (args.has("sourceId")) WebApi.string(args, "sourceId").also { require(repo.sourceFor(it) != null) } else null
        val rows = if (source == null) repo.categories().first() else repo.categories(source).first()
        val result = JSONArray()
        for (row in rows.drop(offset).take(limit)) {
            val id = requireNotNull(row.sourceId)
            val identity = Category(id, row.name, requireNotNull(repo.sourceFor(id)))
            val ref = categories.entries.firstOrNull { it.value == identity }?.key ?: UUID.randomUUID().toString().also {
                categories[it] = identity
                if (categories.size > 2048) categories.remove(categories.keys.first())
            }
            result.put(JSONObject().put("ref", ref).put("sourceId", id).put("title", WebApi.display(row.title)).put("count", row.count))
        }
        return JSONObject().put("items", result).put("nextOffset", if (offset.toLong() + result.length() < rows.size) offset + result.length() else JSONObject.NULL)
    }

    fun decorate(row: ChannelItem, ref: String, json: JSONObject): JSONObject {
        val key = row.channel.sourceId to row.channel.key
        val family = favorites.getOrPut(key) { UUID.randomUUID().toString() }
        if (favorites.size > 2048) favorites.remove(favorites.keys.first())
        json.put("favoriteGroup", family)
        val logo = row.channel.logo ?: row.channel.autoLogo
        if (logo != null && (logo.startsWith("https://") || logo.startsWith("http://"))) {
            logos[ref] = logo
            if (logos.size > 2048) logos.keys.firstOrNull { it != ref }?.let { logos.remove(it) }
            json.put("logo", "/live-logo/$ref")
        } else logos.remove(ref)
        return json
    }

    fun logo(ref: String): ByteArray? {
        val url = logos[ref] ?: return null
        return runCatching {
            val bytes = httpStream(url) { it.readBytesLimited(2 * 1024 * 1024) }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            require(bounds.outWidth in 1..4096 && bounds.outHeight in 1..4096)
            val options = BitmapFactory.Options().apply { inSampleSize = maxOf(1, maxOf(bounds.outWidth, bounds.outHeight) / 512) }
            val image = requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options))
            try {
                ByteArrayOutputStream().use { out -> image.compress(Bitmap.CompressFormat.PNG, 100, out); out.toByteArray() }
            } finally { image.recycle() }
        }.getOrNull()
    }

    private fun java.io.InputStream.readBytesLimited(limit: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val n = read(buffer)
            if (n < 0) return out.toByteArray()
            require(out.size() + n <= limit)
            out.write(buffer, 0, n)
        }
    }
}
