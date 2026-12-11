package app.iptvplayer.core.source

import android.content.Context
import android.util.AtomicFile
import app.iptvplayer.core.model.Source
import app.iptvplayer.core.model.SourceEntry
import app.iptvplayer.core.model.SourceRegistryState
import app.iptvplayer.core.model.SourceScope
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException

/** Private connection storage only: no network, catalogue imports or deletion of provider/user data.
 * Calls perform disk IO and belong on the repository's IO dispatcher.
 */
class SourceRegistry internal constructor(context: Context, private val file: AtomicFile) {
    constructor(context: Context) : this(context, AtomicFile(File(context.applicationContext.filesDir, "sources.json")))

    private val context = context.applicationContext

    /** First read migrates legacy preferences once; an explicitly saved empty registry stays empty. */
    fun snapshot(): SourceRegistryState = synchronized(LOCK) { read() ?: migrate() }

    fun add(name: String, label: String, source: Source): SourceEntry {
        val entry = SourceEntry(name = name, label = label, source = source)
        change { old ->
            if (old.entries.isEmpty()) SourceRegistryState(listOf(entry), entry.id, SourceScope.One(entry.id))
            else old.copy(entries = old.entries + entry)
        }
        return entry
    }

    fun update(id: String, name: String, label: String, source: Source): SourceEntry {
        val next = change { old ->
            val entry = old.entries.find { it.id == id } ?: throw IllegalArgumentException("Unknown source ID")
            old.copy(entries = old.entries.map { if (it.id == id) entry.copy(name = name, label = label, source = source) else it })
        }
        return next.entries.first { it.id == id }
    }

    fun setPrimary(id: String): SourceRegistryState = change { it.copy(primaryId = id) }

    fun select(scope: SourceScope): SourceRegistryState = change { it.copy(scope = scope) }

    /** Restore IDs and selection through the same writer and lock as ordinary edits. */
    fun restore(state: SourceRegistryState): SourceRegistryState = change { state }

    /** Removes the connection only; the caller owns confirmation and source-scoped catalogue cleanup. */
    fun remove(id: String): SourceRegistryState = change { old ->
        require(old.entries.any { it.id == id }) { "Unknown source ID" }
        val entries = old.entries.filterNot { it.id == id }
        val primary = old.primaryId.takeIf { it != id } ?: entries.firstOrNull()?.id
        val scope = if (old.scope == SourceScope.One(id)) primary?.let { SourceScope.One(it) } ?: SourceScope.All else old.scope
        SourceRegistryState(entries, primary, scope)
    }

    private fun change(transform: (SourceRegistryState) -> SourceRegistryState): SourceRegistryState = synchronized(LOCK) {
        // Read under the same lock so a second registry instance cannot overwrite a more recent edit.
        val next = transform(snapshot())
        write(next)
        next
    }

    private fun migrate(): SourceRegistryState {
        val prefs = context.getSharedPreferences("iptv", Context.MODE_PRIVATE)
        val source = when (prefs.getString("type", null)) {
            "m3u" -> Source.M3u(prefs.getString("url", "").orEmpty(),
                prefs.getString("userAgent", null), prefs.getString("referer", null))
            "xtream" -> Source.Xtream(prefs.getString("server", "").orEmpty(), prefs.getString("user", "").orEmpty(),
                prefs.getString("pass", "").orEmpty(), prefs.getBoolean("hls", false),
                prefs.getString("userAgent", null), prefs.getString("referer", null))
            else -> null
        }
        val next = if (source == null) SourceRegistryState() else {
            val title = if (source is Source.M3u) "M3U" else "Xtream"
            val entry = SourceEntry(name = title, label = title, source = source,
                legacyCacheKey = source.cacheKey(), legacyUserKey = source.userKey())
            SourceRegistryState(listOf(entry), entry.id, SourceScope.One(entry.id))
        }
        // Keep iptv and all existing snapshots/edits/history intact for the later repository migration.
        write(next)
        return next
    }

    private fun read(): SourceRegistryState? {
        val text = try {
            file.openRead().bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (_: FileNotFoundException) {
            if (file.baseFile.exists() || File(file.baseFile.path + ".bak").exists()) throw IOException("Cannot read source registry")
            return null
        } catch (_: IOException) {
            throw IOException("Cannot read source registry")
        }
        return try {
            val json = JSONObject(text)
            require(json.getInt("version") == 1)
            val entries = json.getJSONArray("entries").let { array -> List(array.length()) { readEntry(array.getJSONObject(it)) } }
            val scope = json.getString("scope").let { if (it == "all") SourceScope.All else SourceScope.One(it) }
            SourceRegistryState(entries, json.nullableString("primaryId"), scope)
        } catch (_: JSONException) {
            throw IOException("Invalid source registry")
        } catch (_: IllegalArgumentException) {
            throw IOException("Invalid source registry")
        }
    }

    private fun write(state: SourceRegistryState) {
        val text = JSONObject().put("version", 1)
            .put("entries", JSONArray(state.entries.map(::entryJson)))
            .put("primaryId", state.primaryId ?: JSONObject.NULL)
            .put("scope", when (val scope = state.scope) { SourceScope.All -> "all"; is SourceScope.One -> scope.sourceId })
            .toString()
        var output: FileOutputStream? = null
        try {
            output = file.startWrite()
            output.write(text.toByteArray(Charsets.UTF_8))
            output.fd.sync()
            file.finishWrite(output)
            output = null
            // AtomicFile can log a failed rename without throwing; don't report an unsaved change as success.
            check(file.openRead().bufferedReader(Charsets.UTF_8).use { it.readText() } == text)
        } catch (_: IOException) {
            output?.let(file::failWrite)
            throw IOException("Cannot save source registry")
        } catch (_: IllegalStateException) {
            throw IOException("Cannot save source registry")
        }
    }

    private fun entryJson(entry: SourceEntry): JSONObject {
        val json = JSONObject().put("id", entry.id).put("name", entry.name).put("label", entry.label)
            .putOpt("legacyCacheKey", entry.legacyCacheKey).putOpt("legacyUserKey", entry.legacyUserKey)
        when (val source = entry.source) {
            is Source.M3u -> json.put("type", "m3u").put("url", source.url)
                .putOpt("userAgent", source.userAgent).putOpt("referer", source.referer)
            is Source.Xtream -> json.put("type", "xtream").put("server", source.server).put("user", source.user)
                .put("pass", source.pass).put("hls", source.hls)
                .putOpt("userAgent", source.userAgent).putOpt("referer", source.referer)
        }
        return json
    }

    private fun readEntry(json: JSONObject): SourceEntry {
        val source = when (json.getString("type")) {
            "m3u" -> Source.M3u(json.getString("url"), json.nullableString("userAgent"), json.nullableString("referer"))
            "xtream" -> Source.Xtream(json.getString("server"), json.getString("user"), json.getString("pass"),
                json.getBoolean("hls"), json.nullableString("userAgent"), json.nullableString("referer"))
            else -> throw IllegalArgumentException("Unknown source type")
        }
        return SourceEntry(json.getString("id"), json.getString("name"), json.getString("label"), source,
            json.nullableString("legacyCacheKey"), json.nullableString("legacyUserKey"))
    }

    private fun JSONObject.nullableString(key: String): String? = if (isNull(key)) null else getString(key)

    private companion object { val LOCK = Any() }
}
