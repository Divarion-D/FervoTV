package app.iptvplayer.webapi.live

import app.iptvplayer.core.model.ChannelItem
import app.iptvplayer.core.player.PlayItem
import app.iptvplayer.core.player.PlayerSession
import app.iptvplayer.core.player.playItem
import app.iptvplayer.webapi.WebApi
import app.iptvplayer.webapi.WebApiOperation
import app.iptvplayer.webapi.player.PlayerControls
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

/** Same PlayerSession and surface for preview/full; changing presentation never prepares media. */
internal class LivePlayer(
    private val player: PlayerSession,
    private val present: (JSONObject?) -> Unit,
    private val libraryItem: suspend (String) -> PlayItem? = { null },
    private val savePosition: suspend (String, Long, Long) -> Unit = { _, _, _ -> },
    emit: (String) -> Unit = {},
) {
    private val controls = PlayerControls(player, ::state, {
        generation++
        if (player.state.value.ended) player.seekTo(0)
        player.retry()
    }, emit)
    fun publish() = controls.publish()
    private var active: String? = null
    private var generation = 0
    private val saves = Mutex()
    private var lastSaved: Triple<String?, Long, Long>? = null
    private var previewBounds = JSONObject().put("x", 0).put("y", 0).put("width", 1).put("height", 0.4)

    fun operations(resolve: suspend (String) -> ChannelItem): Map<String, WebApiOperation> = mapOf<String, WebApiOperation>(
        "player.open" to { args ->
            val ref = WebApi.string(args, "ref")
            require(!args.has("muted") || args.opt("muted") is Boolean)
            save()
            val item = libraryItem(ref) ?: resolve(ref).channel.playItem()
            withContext(Dispatchers.Main.immediate) {
                if (active != ref || player.state.value.error != null) {
                    if (active != ref && args.has("muted")) controls.setMuted(args.getBoolean("muted"))
                    active = ref
                    generation++
                    player.open(item)
                }
                state().put("accepted", true)
            }
        },
        "player.state" to { save(); withContext(Dispatchers.Main.immediate) { state() } },
        "player.present" to { args ->
            val mode = WebApi.string(args, "mode")
            require(mode == "preview" || mode == "full")
            val bounds = if (args.has("bounds")) args.getJSONObject("bounds") else if (mode == "full") {
                JSONObject().put("x", 0).put("y", 0).put("width", 1).put("height", 1)
            } else previewBounds
            for (key in listOf("x", "y", "width", "height")) {
                val value = bounds.get(key)
                require(value is Number && value.toDouble().isFinite() && value.toDouble() in 0.0..1.0)
            }
            require(bounds.getDouble("width") > 0 && bounds.getDouble("height") > 0)
            require(bounds.getDouble("x") + bounds.getDouble("width") <= 1.001 && bounds.getDouble("y") + bounds.getDouble("height") <= 1.001)
            withContext(Dispatchers.Main.immediate) {
                controls.guard(args)
                check(active != null)
                if (mode == "preview") previewBounds = bounds
                present(bounds)
                state()
            }
        },
        "player.setPaused" to { args ->
            val paused = args.get("paused")
            require(paused is Boolean)
            withContext(Dispatchers.Main.immediate) { controls.guard(args); check(active != null); player.setPaused(paused); state() }
        },
        "player.seek" to { args ->
            require(args.has("positionMs"))
            val position = WebApi.integer(args, "positionMs", 0, 0, 9_007_199_254_740_991L)
            withContext(Dispatchers.Main.immediate) {
                controls.guard(args)
                check(active != null)
                if (!seekable()) throw WebApi.Unsupported()
                player.seekTo(position.coerceAtMost(player.duration))
                state()
            }
        },
        "player.close" to {
            save()
            withContext(Dispatchers.Main.immediate) {
                active = null
                generation++
                player.close()
                present(null)
                state()
            }
        },
    ) + controls.operations().mapValues { (_, operation) -> onMain(operation) }

    private fun onMain(operation: WebApiOperation): WebApiOperation = { args ->
        withContext(Dispatchers.Main.immediate) { operation(args).also { controls.publish() } }
    }

    suspend fun save() = saves.withLock {
        val snapshot = withContext(Dispatchers.Main.immediate) { Triple(active, player.position, player.duration) }
        val ref = snapshot.first
        if (ref != null && snapshot.second >= 0 && snapshot.third > 0 && snapshot != lastSaved) {
            savePosition(ref, snapshot.second, snapshot.third)
            lastSaved = snapshot
        }
    }

    private fun seekable() = active != null && player.currentItem.value?.live == false && player.duration > 0 && player.position >= 0

    private fun state(): JSONObject {
        val state = player.state.value
        return controls.fields().put("ref", active ?: JSONObject.NULL).put("generation", generation)
            .put("positionMs", player.position.coerceAtLeast(0)).put("durationMs", player.duration.coerceAtLeast(0))
            .put("seekable", seekable()).put("paused", state.paused).put("buffering", state.buffering)
            .put("error", state.error?.kind?.name ?: JSONObject.NULL)
    }
}
