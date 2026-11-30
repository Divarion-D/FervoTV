package app.iptvplayer.ui

import android.content.Context
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.iptvplayer.R
import app.iptvplayer.core.Defaults
import app.iptvplayer.core.model.Settings
import app.iptvplayer.initialFocus

@Composable
internal fun SettingHelp(group: SettingsGroup, onDismiss: () -> Unit) {
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(group.title)) },
        text = {
            Column(
                Modifier.focusRing(RoundedCornerShape(12))
                    .initialFocus()
                    // Compose handles PageUp/PageDown; remote arrows must scroll before moving focus.
                    .onPreviewKeyEvent { event ->
                        val direction = when (event.key) {
                            Key.DirectionDown -> 1
                            Key.DirectionUp -> -1
                            else -> 0
                        }
                        if (event.type != KeyEventType.KeyDown || direction == 0 ||
                            (direction > 0 && !scroll.canScrollForward) ||
                            (direction < 0 && !scroll.canScrollBackward)
                        ) false else {
                            scope.launch { scroll.scrollBy(direction * scroll.viewportSize / 2f) }
                            true
                        }
                    }
                    .verticalScroll(scroll).focusable(),
            ) {
                Text(stringResource(when (group) {
                    SettingsGroup.PLAYLIST -> R.string.settings_help_playlist
                    SettingsGroup.HOME -> R.string.settings_help_home
                    SettingsGroup.LIVE -> R.string.settings_help_live
                    SettingsGroup.EPG -> R.string.settings_help_epg
                    SettingsGroup.LIBRARY -> R.string.settings_help_library
                    SettingsGroup.PLAYER -> R.string.settings_help_player
                    SettingsGroup.LOGOS -> R.string.settings_help_logos
                    SettingsGroup.INTERFACE -> R.string.settings_help_interface
                    SettingsGroup.FILE -> R.string.settings_help_file
                    SettingsGroup.ABOUT -> R.string.settings_help_about
                }))
                val defaults = settingHelpDefaults(LocalContext.current, group)
                if (defaults.isNotEmpty()) Text(stringResource(R.string.settings_help_defaults, defaults))
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.focusRing(RoundedCornerShape(50))) {
                Text(stringResource(R.string.back))
            }
        },
    )
}

/** Read the same model as a fresh installation, never the user's current values. */
internal fun settingHelpDefaults(ctx: Context, group: SettingsGroup): String {
    val d = Settings()
    fun text(id: Int) = ctx.getString(id)
    fun toggle(value: Boolean) = text(if (value) R.string.settings_help_on else R.string.settings_help_off)
    fun seconds(value: Int) = ctx.getString(R.string.settings_help_seconds, value)
    fun percent(value: Int) = ctx.getString(R.string.settings_help_percent, value)
    fun millis(value: Int) = ctx.getString(R.string.settings_player_audio_delay_summary, value)
    val entries = when (group) {
        SettingsGroup.PLAYLIST -> listOf(
            R.string.settings_auto_refresh to d.playlistRefresh.label(ctx, d.refreshDays),
            R.string.settings_refresh_interval to daysText(ctx, d.refreshDays),
        )
        SettingsGroup.HOME -> listOf(
            R.string.settings_home_visible to toggle(d.homeVisible),
            R.string.settings_home_preview to toggle(d.homePreview),
            R.string.settings_start to text(d.startScreen.title()),
            R.string.settings_home_channels to toggle(d.homeChannels),
            R.string.settings_home_guide to toggle(d.homeGuide),
        )
        SettingsGroup.LIVE -> listOf(
            R.string.settings_preview to toggle(d.preview),
            R.string.settings_preview_sound to toggle(d.previewSound),
            R.string.settings_remember to toggle(d.rememberLive),
            R.string.settings_open_guide to toggle(d.liveGuide),
        )
        SettingsGroup.EPG -> listOf(
            R.string.epg_settings_days to daysText(ctx, d.epgDays),
            R.string.settings_help_shift to ctx.getString(R.string.settings_help_minutes, d.epgShift),
            R.string.epg_settings_schedule to Defaults.EPG_REFRESH.label(ctx, Defaults.PLAYLIST_REFRESH_DAYS),
        )
        SettingsGroup.LIBRARY -> listOf(
            R.string.settings_resume to text(d.resume.title()),
            R.string.settings_auto_next to toggle(d.autoNext),
        )
        SettingsGroup.PLAYER -> listOf(
            R.string.settings_player_give_up to seconds(d.playerGiveUpSeconds),
            R.string.settings_player_reconnect to d.playerReconnectAttempts.toString(),
            R.string.settings_player_audio_languages to d.playerAudioLanguages.ifBlank { text(R.string.settings_help_no_preference) },
            R.string.settings_player_subtitle_languages to d.playerSubtitleLanguages.ifBlank { text(R.string.settings_help_no_preference) },
            R.string.settings_player_software_audio to toggle(d.playerSoftwareAudio),
            R.string.settings_player_match_frame_rate to toggle(d.playerMatchFrameRate),
            R.string.settings_player_audio_only to toggle(d.playerAudioOnly),
            R.string.settings_player_volume to percent(d.playerVolume),
            R.string.settings_player_night_mode to toggle(d.playerNightMode),
            R.string.settings_player_normalize to toggle(d.playerNormalizeVolume),
            R.string.settings_player_verbose_log to toggle(d.playerVerboseLogging),
            R.string.settings_player_measured_metrics to toggle(d.playerMeasuredMetrics),
            R.string.settings_player_external_live to toggle(d.playerExternalLive),
            R.string.settings_player_external_movies to toggle(d.playerExternalMovies),
            R.string.settings_player_external_series to toggle(d.playerExternalSeries),
            R.string.settings_player_seek_step to seconds(d.playerSeekSeconds),
            R.string.settings_player_min_buffer to seconds(d.playerMinBufferSeconds),
            R.string.settings_player_max_buffer to seconds(d.playerMaxBufferSeconds),
            R.string.settings_player_prebuffer to seconds(d.playerPrebufferSeconds),
            R.string.settings_player_max_quality to if (d.playerMaxVideoHeight == 0) text(R.string.settings_player_quality_auto)
                else ctx.getString(R.string.settings_help_quality, d.playerMaxVideoHeight),
            R.string.settings_player_audio_delay to millis(d.playerAudioDelayMs),
            R.string.settings_subtitle_file_style to toggle(d.playerSubtitleEmbeddedStyles),
            R.string.settings_subtitle_font to text(d.playerSubtitleFont.title()),
            R.string.settings_subtitle_size to percent(d.playerSubtitleSize),
            R.string.settings_subtitle_color to text(d.playerSubtitleColor.title()),
            R.string.settings_subtitle_background to text(d.playerSubtitleBackground.title()),
            R.string.settings_subtitle_position to text(d.playerSubtitlePosition.title()),
        )
        SettingsGroup.LOGOS -> listOf(
            R.string.settings_auto_logos to toggle(d.autoLogos),
            R.string.settings_logo_source to d.logoSource,
        )
        SettingsGroup.INTERFACE -> listOf(R.string.settings_language to languageName(ctx, d.language))
        SettingsGroup.FILE, SettingsGroup.ABOUT -> emptyList()
    }
    return entries.joinToString("\n") { (label, value) -> ctx.getString(R.string.settings_help_value, text(label), value) }
}
