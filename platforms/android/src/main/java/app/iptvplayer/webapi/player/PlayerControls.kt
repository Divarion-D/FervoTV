package app.iptvplayer.webapi.player

import app.iptvplayer.core.player.PlayerSession
import app.iptvplayer.webapi.WebApi
import app.iptvplayer.webapi.WebApiOperation
import org.json.JSONArray
import org.json.JSONObject

/** Document-owned commands; snapshots contain no provider addresses or engine error details. */
internal class PlayerControls(
    private val player: PlayerSession,
    private val snapshot: () -> JSONObject,
    private val retry: () -> Unit,
    private val emit: (String) -> Unit,
) {
    private var muted = false
    private var subscription: String? = null
    private var serial = 0
    private var sequence = 0L
    private var lastTracks = ""
    private var lastError = ""

    fun guard(args: JSONObject) {
        val state = snapshot()
        if (args.has("ref") && args.opt("ref") != state.opt("ref") ||
            args.has("generation") && args.opt("generation") != state.opt("generation")) throw WebApi.UnknownRef()
    }

    fun setMuted(value: Boolean) { muted = value; player.setMuted(value) }

    fun fields(): JSONObject {
        val state = player.state.value
        return JSONObject().put("muted", muted).put("ended", state.ended)
            .put("audioTracks", JSONArray().apply {
                state.audioTracks.forEachIndexed { index, track ->
                    put(JSONObject().put("index", index).put("label", listOfNotNull(track.language, track.codec,
                        track.channels.takeIf { it > 0 }?.let { "$it ch" }).joinToString(" · ").ifEmpty { "Audio ${index + 1}" })
                        .put("selected", track.selected))
                }
            }).put("subtitleTracks", JSONArray().apply {
                state.subtitleTracks.forEachIndexed { index, track ->
                    put(JSONObject().put("index", index).put("label", listOfNotNull(track.language, track.codec)
                        .joinToString(" · ").ifEmpty { "Subtitle ${index + 1}" }).put("selected", track.selected))
                }
            })
    }

    fun operations(): Map<String, WebApiOperation> = mapOf(
        "player.tracks" to { snapshot() },
        "player.retry" to { args -> guard(args); check(!snapshot().isNull("ref")); retry(); snapshot() },
        "player.setMuted" to { args ->
            guard(args)
            val value = args.get("muted")
            require(value is Boolean)
            check(!snapshot().isNull("ref"))
            setMuted(value)
            snapshot()
        },
        "player.selectTrack" to { args ->
            guard(args)
            check(!snapshot().isNull("ref"))
            val kind = WebApi.string(args, "kind")
            val index = WebApi.integer(args, "index", -2, -1, Int.MAX_VALUE.toLong()).toInt()
            when (kind) {
                "audio" -> { require(index in player.state.value.audioTracks.indices); player.selectAudioTrack(index) }
                "subtitle" -> {
                    require(index == -1 || index in player.state.value.subtitleTracks.indices)
                    if (index == -1) player.disableSubtitles() else player.selectSubtitleTrack(index)
                }
                else -> throw IllegalArgumentException()
            }
            snapshot()
        },
        "player.subscribe" to {
            subscription = "player-${++serial}"
            sequence = 0
            lastTracks = ""
            lastError = ""
            JSONObject().put("subscription", subscription).put("state", snapshot())
        },
        "player.unsubscribe" to { args ->
            if (WebApi.string(args, "subscription") == subscription) subscription = null
            JSONObject().put("unsubscribed", true)
        },
    )

    fun publish() {
        val token = subscription ?: return
        val value = snapshot()
        fun send(event: String) = emit(JSONObject().put("v", 1).put("event", event).put("subscription", token)
            .put("sequence", ++sequence).put("value", value).toString())
        send("player.state")
        val tracks = value.getJSONArray("audioTracks").toString() + value.getJSONArray("subtitleTracks").toString()
        if (tracks != lastTracks) { lastTracks = tracks; send("player.tracks") }
        val error = value.optString("error")
        if (!value.isNull("error") && error != lastError) send("player.error")
        lastError = error
    }
}
