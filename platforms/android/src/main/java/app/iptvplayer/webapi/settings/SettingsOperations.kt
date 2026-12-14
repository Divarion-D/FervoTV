package app.iptvplayer.webapi.settings

import android.content.Context
import android.content.Intent
import android.content.ActivityNotFoundException
import android.net.Uri
import app.iptvplayer.BuildConfig
import app.iptvplayer.supportedLanguages
import app.iptvplayer.applyLanguage
import app.iptvplayer.platformLanguage
import app.iptvplayer.systemLanguageTag
import app.iptvplayer.core.Defaults
import app.iptvplayer.core.Repository
import app.iptvplayer.core.model.PlaylistRefresh
import app.iptvplayer.core.player.PlayerMemory
import app.iptvplayer.webapi.WebApiOperation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Only explicit public settings cross the bridge; source credentials and arbitrary preferences never do. */
class SettingsOperations(
    private val context: Context,
    private val repo: Repository,
    private val changed: (volumeChanged: Boolean) -> Unit = {},
    private val settingsFile: (String) -> Unit = {},
) {
    private val appearance = context.getSharedPreferences("web-settings", Context.MODE_PRIVATE)
    private val memory = PlayerMemory(context)
    private val languages by lazy { supportedLanguages(context) }
    private val resets = mapOf(
        "reset-engine" to (PlayerMemory.Kind.ENGINE to false),
        "reset-live-engine" to (PlayerMemory.Kind.ENGINE to true),
        "reset-live-format" to (PlayerMemory.Kind.FORMAT to true),
        "reset-scale" to (PlayerMemory.Kind.SCALE to false),
        "reset-volume" to (PlayerMemory.Kind.VOLUME to false),
        "reset-audio-delay" to (PlayerMemory.Kind.AUDIO_DELAY to false),
        "reset-audio-track" to (PlayerMemory.Kind.AUDIO_TRACK to false),
        "reset-subtitle-track" to (PlayerMemory.Kind.SUBTITLE_TRACK to false),
    )
    val cover get() = appearance.getBoolean("cover", false)
    private val themes = setOf("graphite", "fjord", "pine", "plum")
    private val booleans = setOf("shadows", "muted", "cover", "preview", "previewSound", "rememberLive", "guideEmpty", "autoLogos", "autoNext")
    private val numbers = mapOf("epgDays" to Defaults.EPG_DAYS_RANGE, "epgShift" to -Defaults.EPG_SHIFT_MAX..Defaults.EPG_SHIFT_MAX,
        "refreshDays" to 2..30, "playerVolume" to 0..150)

    val operations: Map<String, WebApiOperation> = mapOf(
        "settings.get" to { args ->
            require(args.keys().asSequence().all { it == "document" })
            if (args.has("document")) {
                val file = when (args.get("document")) {
                    "changelog" -> "CHANGELOG.md"
                    "licenses" -> "LICENSES.md"
                    else -> throw IllegalArgumentException()
                }
                JSONObject().put("text", withContext(Dispatchers.IO) { context.assets.open(file).bufferedReader().use { it.readText() } })
            } else read()
        },
        "settings.set" to { args ->
            require(args.length() == 1)
            val patch = args.getJSONObject("values")
            require(patch.length() > 0)
            // Validate the entire patch before touching either store.
            for (key in patch.keys()) {
                val value = patch.get(key)
                when (key) {
                    in booleans -> require(value is Boolean)
                    in numbers -> require(value is Number && value.toDouble().isFinite() &&
                        value.toDouble() == value.toInt().toDouble() && value.toInt() in numbers.getValue(key))
                    "theme" -> require(value is String && value in themes)
                    "language" -> require(value is String && value in languages)
                    "playlistRefresh" -> require(value is String && PlaylistRefresh.entries.any { it.name == value })
                    else -> throw IllegalArgumentException()
                }
            }
            require(!patch.has("epgShift") || patch.getInt("epgShift") % Defaults.EPG_SHIFT_STEP == 0)
            require(!patch.has("muted") || !patch.has("playerVolume"))
            val s = repo.settings
            fun flag(key: String, previous: Boolean) = if (patch.has(key)) patch.getBoolean(key) else previous
            fun number(key: String, previous: Int) = if (patch.has(key)) patch.getInt(key) else previous
            val volume = if (patch.has("muted")) {
                if (patch.getBoolean("muted")) 0 else appearance.getInt("audibleVolume", Defaults.PLAYER_VOLUME)
            } else number("playerVolume", s.playerVolume)
            repo.settings = s.copy(
                language = if (patch.has("language")) patch.getString("language") else s.language,
                preview = flag("preview", s.preview), previewSound = flag("previewSound", s.previewSound),
                rememberLive = flag("rememberLive", s.rememberLive), guideEmpty = flag("guideEmpty", s.guideEmpty),
                autoLogos = flag("autoLogos", s.autoLogos), autoNext = flag("autoNext", s.autoNext),
                epgDays = number("epgDays", s.epgDays), epgShift = number("epgShift", s.epgShift),
                refreshDays = number("refreshDays", s.refreshDays), playerVolume = volume,
                playlistRefresh = if (patch.has("playlistRefresh")) PlaylistRefresh.valueOf(patch.getString("playlistRefresh")) else s.playlistRefresh,
            )
            appearance.edit().apply {
                if (volume == 0 && s.playerVolume > 0) putInt("audibleVolume", s.playerVolume)
                if (patch.has("theme")) putString("theme", patch.getString("theme"))
                for (key in listOf("shadows", "cover")) if (patch.has(key)) putBoolean(key, patch.getBoolean(key))
            }.apply()
            withContext(Dispatchers.Main.immediate) {
                if (patch.has("language")) applyLanguage(context, patch.getString("language"))
                changed(s.playerVolume != volume)
            }
            read()
        },
        "settings.action" to { args ->
            val reset = resets[args.optString("action")]
            if (reset != null) {
                require(args.length() == 2 && args.opt("confirmed") == true)
                memory.reset(reset.first, reset.second)
                read()
            } else {
                require(args.length() == 1)
                withContext(Dispatchers.Main.immediate) {
                    when (args.get("action")) {
                        "source-file", "save-file", "load-file" -> settingsFile(args.getString("action"))
                        "repository" -> try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Defaults.GITHUB_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        } catch (_: ActivityNotFoundException) { /* The URL remains visible on the page. */ }
                        else -> throw IllegalArgumentException()
                    }
                }
                true
            }
        },
    )

    private fun read(): JSONObject {
        val s = repo.settings
        val counts = memory.counts()
        return JSONObject().put("systemLanguage", systemLanguageTag())
            .put("playerMemory", JSONObject().put("reset-engine", counts.engine).put("reset-live-engine", counts.liveEngine)
                .put("reset-live-format", counts.liveFormat).put("reset-scale", counts.scale).put("reset-volume", counts.volume)
                .put("reset-audio-delay", counts.audioDelay).put("reset-audio-track", counts.audioTrack)
                .put("reset-subtitle-track", counts.subtitleTrack))
            .put("values", JSONObject()
            .put("language", (platformLanguage(context) ?: s.language).takeIf { it in languages } ?: "")
            .put("theme", appearance.getString("theme", "graphite").takeIf { it in themes } ?: "graphite")
            .put("shadows", appearance.getBoolean("shadows", true)).put("cover", cover).put("muted", s.playerVolume == 0)
            .put("preview", s.preview).put("previewSound", s.previewSound).put("rememberLive", s.rememberLive)
            .put("guideEmpty", s.guideEmpty).put("autoLogos", s.autoLogos).put("autoNext", s.autoNext)
            .put("epgDays", s.epgDays).put("epgShift", s.epgShift).put("playlistRefresh", s.playlistRefresh.name)
            .put("refreshDays", s.refreshDays).put("playerVolume", s.playerVolume))
            .put("about", JSONObject().put("version", BuildConfig.VERSION_NAME).put("build", BuildConfig.VERSION_CODE)
                .put("debug", BuildConfig.DEBUG).put("author", Defaults.AUTHOR).put("repository", Defaults.GITHUB_URL))
    }
}
