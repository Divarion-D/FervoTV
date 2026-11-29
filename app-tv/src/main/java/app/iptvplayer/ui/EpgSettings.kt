package app.iptvplayer.ui

import java.net.URI
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.iptvplayer.R
import app.iptvplayer.core.Defaults
import app.iptvplayer.core.Repository
import app.iptvplayer.core.db.EpgSource
import app.iptvplayer.core.db.EpgStatus
import app.iptvplayer.core.db.lastStatus
import app.iptvplayer.core.model.PlaylistRefresh
import app.iptvplayer.core.model.Settings
import app.iptvplayer.initialFocus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Uses the application's repository so refreshes share its EPG lock and scheduling state. */
@Composable
fun EpgSettings(repo: Repository, settings: Settings, onChange: (Settings) -> Unit, onSavingChange: (Boolean) -> Unit = {}) {
    DisposableEffect(Unit) { onDispose { onSavingChange(false) } }
    val sources by remember(repo) { repo.epgSources() }.collectAsState(initial = emptyList())
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var editor by remember { mutableStateOf<EpgSource?>(null) }
    var deleting by remember { mutableStateOf<EpgSource?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    fun run(saving: Boolean = false, action: suspend () -> Unit) {
        if (busy) return
        busy = true
        if (saving) onSavingChange(true)
        error = null
        scope.launch {
            try { action() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = errorText(ctx, e) }
            finally { busy = false; if (saving) onSavingChange(false) }
        }
    }

    error?.let { Text(stringResource(R.string.epg_settings_error, it), color = MaterialTheme.colorScheme.error) }
    if (busy) Text(stringResource(R.string.epg_settings_working))
    editor?.let { source ->
        EpgSourceEditor(source, settings.epgShift, busy, onCancel = { if (!busy) { editor = null; error = null } }) { draft ->
            run(saving = true) {
                val current = repo.epgSources().first()
                require(current.none { it.id != draft.id && it.url == draft.url }) { ctx.getString(R.string.epg_settings_duplicate) }
                val latest = if (draft.id == 0L) repo.addEpgSource(draft.url)
                    else current.first { it.id == draft.id }
                // shortcut: full-row API can race with imports; replace with atomic settings-only API at integration.
                repo.updateEpgSource(latest.copy(url = draft.url, userAgent = draft.userAgent,
                    refresh = draft.refresh, refreshDays = draft.refreshDays, shift = draft.shift))
                editor = null
            }
        }
        return
    }

    EpgGeneralSettings(settings, onChange, enabled = !busy)
    Button(onClick = { editor = EpgSource(url = ""); error = null }, enabled = !busy, modifier = Modifier.initialFocus()) {
        Text(stringResource(R.string.epg_settings_add))
    }
    if (sources.isEmpty()) Text(stringResource(R.string.epg_settings_empty))
    sources.forEach { source ->
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(source.url, style = MaterialTheme.typography.titleMedium)
            Text(source.refresh.label(ctx, source.refreshDays))
            Text(stringResource(R.string.epg_settings_source_shift, source.shift?.toString() ?: ctx.getString(R.string.epg_settings_inherit)))
            Text(stringResource(R.string.epg_settings_saved, source.savedAt?.let { dateTimeText(ctx, it) } ?: ctx.getString(R.string.epg_settings_never)))
            Text(stringResource(R.string.epg_settings_attempt, source.attemptAt?.let { dateTimeText(ctx, it) } ?: ctx.getString(R.string.epg_settings_never)))
            when (val status = source.lastStatus()) {
                is EpgStatus.Loaded -> {
                    Text(stringResource(R.string.epg_settings_loaded, status.result.channels, status.result.programmes, status.result.matched))
                    if (status.result.matched == 0) Text(stringResource(R.string.epg_settings_unmatched))
                    if (status.result.damaged) Text(stringResource(R.string.epg_settings_damaged))
                }
                is EpgStatus.Failed -> Text(stringResource(R.string.epg_settings_failed), color = MaterialTheme.colorScheme.error)
                null -> Text(stringResource(R.string.epg_settings_never))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { editor = source; error = null }, enabled = !busy) { Text(stringResource(R.string.epg_settings_edit)) }
                TextButton(onClick = { run { repo.refreshEpg(source.id) } }, enabled = !busy) { Text(stringResource(R.string.epg_settings_refresh)) }
                TextButton(onClick = { deleting = source }, enabled = !busy) { Text(stringResource(R.string.epg_settings_delete)) }
            }
        }
    }
    deleting?.let { source ->
        AlertDialog(onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.epg_settings_delete)) },
            text = { Text(stringResource(R.string.epg_settings_delete_confirm, source.url)) },
            confirmButton = { TextButton(onClick = { deleting = null; run { repo.removeEpgSource(source.id) } }) { Text(stringResource(R.string.epg_settings_delete)) } },
            dismissButton = { TextButton(onClick = { deleting = null }, modifier = Modifier.initialFocus()) { Text(stringResource(R.string.cancel)) } })
    }
}

@Composable
private fun EpgSourceEditor(source: EpgSource, globalShift: Int, busy: Boolean, onCancel: () -> Unit, onSave: (EpgSource) -> Unit) {
    var url by remember(source.id) { mutableStateOf(source.url) }
    var agent by remember(source.id) { mutableStateOf(source.userAgent.orEmpty()) }
    var refresh by remember(source.id) { mutableStateOf(source.refresh) }
    var refreshDays by remember(source.id) { mutableStateOf(source.refreshDays) }
    var shift by remember(source.id) { mutableStateOf(source.shift) }
    var schedule by remember { mutableStateOf(false) }
    var days by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val address = runCatching { URI(url.trim()) }.getOrNull()
    val valid = address?.scheme?.lowercase() in listOf("http", "https") && !address?.host.isNullOrBlank()
    val validAgent = agent.none { it.isISOControl() }
    BackHandler { if (!busy) onCancel() }
    OutlinedTextField(url, { url = it }, Modifier.fillMaxWidth().initialFocus(), label = { Text(stringResource(R.string.epg_settings_url)) },
        singleLine = true, enabled = !busy, isError = url.isNotEmpty() && !valid)
    if (url.isNotEmpty() && !valid) Text(stringResource(R.string.epg_settings_invalid_url))
    OutlinedTextField(agent, { agent = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.epg_settings_agent)) },
        singleLine = true, enabled = !busy, isError = !validAgent)
    SettingItem(R.drawable.ic_schedule, stringResource(R.string.epg_settings_schedule), refresh.label(ctx, refreshDays)) { if (!busy) schedule = true }
    if (refresh == PlaylistRefresh.EVERY_N_DAYS) SettingItem(R.drawable.ic_schedule, stringResource(R.string.settings_refresh_interval), daysText(ctx, refreshDays)) { if (!busy) days = true }
    if (schedule) ChoiceDialog(stringResource(R.string.epg_settings_schedule), PlaylistRefresh.entries, refresh,
        { it.label(ctx, refreshDays) }, { refresh = it; schedule = false }, { schedule = false })
    if (days) ChoiceDialog(stringResource(R.string.settings_refresh_interval), Defaults.PLAYLIST_REFRESH_DAYS_OPTIONS, refreshDays,
        { daysText(ctx, it) }, { refreshDays = it; days = false }, { days = false })
    TextButton(onClick = { shift = if (shift == null) globalShift else null }, enabled = !busy) {
        Text(stringResource(if (shift == null) R.string.epg_settings_inherit else R.string.epg_settings_own_shift))
    }
    shift?.let { EpgShift(it, enabled = !busy) { value -> shift = value } }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { onSave(source.copy(url = url.trim(), userAgent = agent.trim().ifEmpty { null }, refresh = refresh, refreshDays = refreshDays, shift = shift)) }, enabled = valid && validAgent && !busy) { Text(stringResource(R.string.epg_settings_save)) }
        TextButton(onClick = onCancel, enabled = !busy) { Text(stringResource(R.string.cancel)) }
    }
}

@Composable
private fun EpgShift(value: Int, enabled: Boolean, onChange: (Int) -> Unit) {
    Text(stringResource(R.string.epg_settings_shift, value))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = { onChange(value - Defaults.EPG_SHIFT_STEP) }, enabled = enabled && value > -Defaults.EPG_SHIFT_MAX) { Text(stringResource(R.string.epg_settings_earlier)) }
        TextButton(onClick = { onChange(value + Defaults.EPG_SHIFT_STEP) }, enabled = enabled && value < Defaults.EPG_SHIFT_MAX) { Text(stringResource(R.string.epg_settings_later)) }
    }
}

@Composable
internal fun EpgGeneralSettings(settings: Settings, onChange: (Settings) -> Unit, enabled: Boolean = true) {
    val ctx = LocalContext.current
    EpgShift(settings.epgShift, enabled) { onChange(settings.copy(epgShift = it)) }
    var days by remember { mutableStateOf(false) }
    SettingItem(R.drawable.ic_schedule, stringResource(R.string.epg_settings_days), daysText(ctx, settings.epgDays)) { if (enabled) days = true }
    if (days) ChoiceDialog(stringResource(R.string.epg_settings_days), Defaults.EPG_DAYS_RANGE.toList(), settings.epgDays,
        { daysText(ctx, it) }, { onChange(settings.copy(epgDays = it)); days = false }, { days = false })
}
