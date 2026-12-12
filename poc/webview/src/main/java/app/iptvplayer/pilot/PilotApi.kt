package app.iptvplayer.pilot

import android.util.Log
import app.iptvplayer.core.Repository
import app.iptvplayer.core.db.ChannelFilter
import app.iptvplayer.core.db.VodFilter
import app.iptvplayer.core.model.Channel
import app.iptvplayer.core.model.Source
import app.iptvplayer.core.model.VodItem
import app.iptvplayer.core.model.VodKind
import app.iptvplayer.core.player.PlayItem
import app.iptvplayer.core.player.PlayerSession
import app.iptvplayer.core.player.playItem
import app.iptvplayer.core.player.playbackHeaders
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.util.UUID

/** Bounded catalogue for the isolated loopback source. Provider keys stay inside this adapter. */
internal class PilotApi(
    private val repo: Repository,
    private val player: PlayerSession,
    private val present: (full: Boolean) -> Unit,
) {
    private val source = Source.M3u("http://127.0.0.1:8765/playlist-http.m3u")
    private val channels = mutableMapOf<String, Channel>()
    private val films = mutableMapOf<String, VodItem>()
    private var active: String? = null
    private var generation = 0
    private val commands = Mutex()

    suspend fun reply(request: JSONObject, id: String): JSONObject = commands.withLock {
        val response = JSONObject().put("v", 1).put("id", id)
        try {
            if (request.opt("v") != 1) return@withLock response.put("error", "VERSION")
            val args = request.getJSONObject("args")
            val value: Any = when (request.getString("op")) {
                "hello" -> JSONObject().put("version", 1).put("engine", "media3").put("livePreview", true)
                "catalog.list" -> catalog()
                "player.open" -> open(args.getString("ref"))
                "player.present" -> {
                    check(active != null)
                    val mode = args.getString("mode")
                    require(mode == "preview" || mode == "full")
                    require(mode != "preview" || active in channels)
                    present(mode == "full")
                    Log.i(TAG, "present ref=$active mode=$mode generation=$generation pos=${player.position}")
                    state()
                }
                "player.state" -> state()
                "player.setPaused" -> {
                    require(active in films)
                    val paused = args.get("paused")
                    require(paused is Boolean)
                    player.setPaused(paused)
                    state()
                }
                "player.seek" -> {
                    val pos = args.get("positionMs")
                    require(pos is Int || pos is Long)
                    val target = (pos as Number).toLong()
                    require(active in films && target in 0..player.duration && player.duration > 0)
                    player.seekTo(target)
                    state()
                }
                "player.close" -> {
                    checkpoint()
                    player.close()
                    active = null
                    present(false)
                    state()
                }
                else -> return@withLock response.put("error", "UNSUPPORTED")
            }
            response.put("value", value)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            response.put("error", when (e) {
                is JSONException, is IllegalArgumentException -> "INVALID"
                is IllegalStateException -> "NOT_READY"
                else -> "UNAVAILABLE"
            })
        }
    }

    private suspend fun catalog(): JSONArray {
        if (repo.savedAt(source) == null) repo.load(source)
        fun ref(kind: String, key: String, occurrence: Int = 0): String {
            val identity = "$kind\u0000$key\u0000$occurrence"
            return UUID.nameUUIDFromBytes(identity.toByteArray(Charsets.UTF_8)).toString()
        }
        val live = repo.firstChannels(ChannelFilter(), 32).associate { row ->
            ref("live", row.channel.key, row.occurrence) to row.channel
        }
        val movies = repo.firstVod(VodFilter("", VodKind.MOVIE), 8).associateBy { ref("movie", it.key) }
        channels.clear()
        channels.putAll(live)
        films.clear()
        films.putAll(movies)
        fun row(id: String, kind: String, title: String) =
            JSONObject().put("ref", id).put("kind", kind).put("title", title)
        return JSONArray().apply {
            for ((id, channel) in live) put(row(id, "live", channel.name))
            for ((id, movie) in movies) put(row(id, "movie", movie.name))
        }
    }

    private suspend fun open(ref: String): JSONObject {
        require(ref in channels || ref in films)
        if (ref != active || player.state.value.error != null) {
            checkpoint()
            val item = channels[ref]?.playItem() ?: films.getValue(ref).let { movie ->
                val watch = repo.watch(movie.key)
                PlayItem(
                    url = checkNotNull(movie.url), key = movie.key, title = movie.name,
                    live = false, start = watch?.position?.takeUnless { watch.watched } ?: 0L,
                    headers = source.playbackHeaders(),
                )
            }
            player.open(item)
            active = ref
            generation++
            Log.i(TAG, "open ref=$ref generation=$generation start=${item.start}")
        }
        return state()
    }

    private fun state(): JSONObject {
        val playback = player.state.value
        return JSONObject().put("ref", active ?: JSONObject.NULL).put("generation", generation)
            .put("positionMs", player.position.coerceAtLeast(0)).put("durationMs", player.duration.coerceAtLeast(0))
            .put("buffering", playback.buffering).put("paused", playback.paused)
            .put("error", playback.error?.kind?.name ?: JSONObject.NULL)
    }

    suspend fun saveOnBackground() = commands.withLock { checkpoint() }

    private suspend fun checkpoint() {
        val movie = films[active] ?: return
        val position = player.position
        val duration = player.duration
        if (duration > 0 && position > 0) {
            repo.savePosition(movie, position, duration)
            Log.i(TAG, "saved ref=$active pos=$position")
        }
    }

    companion object { const val TAG = "FervoWebPilot" }
}
