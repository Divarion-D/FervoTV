package app.iptvplayer.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import app.iptvplayer.R
import app.iptvplayer.core.Repository
import app.iptvplayer.core.input.Action
import app.iptvplayer.core.model.Source
import app.iptvplayer.core.model.SourceEntry
import app.iptvplayer.core.model.SourceSummary
import app.iptvplayer.core.model.SourceType
import app.iptvplayer.core.source.xtream.XtreamAccountInfo
import app.iptvplayer.initialFocus
import app.iptvplayer.isTv
import app.iptvplayer.remoteKeys
import java.net.URI
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlin.coroutines.cancellation.CancellationException

/** Real repository operations live here; the reusable forms only emit callbacks. */
@Composable
fun SourcesRoute(repo: Repository, onBack: () -> Unit, onDeleting: suspend (String) -> Unit, onLoadFile: () -> Unit) {
    val state by repo.sources.collectAsState()
    val summaries by remember(repo) { repo.sourceSummaries() }.collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf(state.entries.isEmpty()) }
    var entry by remember { mutableStateOf<SourceEntry?>(null) }
    var saving by remember { mutableStateOf(false) }
    var saveFailed by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<String?>(null) }
    var deleteFailed by remember { mutableStateOf(false) }
    var accounts by remember { mutableStateOf<Map<String, SourceAccountState>>(emptyMap()) }
    var draftAccount by remember { mutableStateOf(SourceAccountState()) }
    var draftJob by remember { mutableStateOf<Job?>(null) }
    fun check(id: String?, source: Source.Xtream? = null) {
        if (id == null) draftJob?.cancel()
        val job = scope.launch {
            fun publish(value: SourceAccountState) {
                if (id == null) draftAccount = value else accounts = accounts + (id to value)
            }
            publish(SourceAccountState(loading = true))
            try { publish(SourceAccountState(info = if (id == null) repo.checkAccount(source!!) else repo.checkAccount(id))) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { publish(SourceAccountState(failed = true)) }
        }
        if (id == null) draftJob = job
    }
    if (editing) SourceEditor(
        entry, saving = saving, saveFailed = saveFailed, account = draftAccount,
        onCheck = { check(null, it) },
        onCancel = { draftJob?.cancel(); if (state.entries.isEmpty()) onBack() else editing = false },
        onLoadFile = onLoadFile,
        onSave = { draft -> scope.launch {
            saving = true
            saveFailed = false
            try {
                val old = state.entries.find { it.id == draft.id }
                val saved = if (old == null) repo.addSource(draft.name, draft.label, draft.source)
                    else repo.updateSource(draft.id, draft.name, draft.label, draft.source)
                // Retry a failed first import as an edit of the same identity, never add another entry.
                entry = saved
                if (old == null || old.source != saved.source || repo.savedAt(saved.id) == null) repo.loadSource(saved.id)
                accounts = accounts - saved.id
                editing = false
                onBack()
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { saveFailed = true }
            finally { saving = false }
        } },
    ) else SourcesScreen(
        summaries, state.primaryId, isWideLayout(), accounts = accounts, deletingId = deleting, deleteFailed = deleteFailed, operationFailed = saveFailed,
        onAdd = { draftJob?.cancel(); entry = null; draftAccount = SourceAccountState(); saveFailed = false; editing = true },
        onEdit = { id -> draftJob?.cancel(); entry = state.entries.first { it.id == id }; draftAccount = SourceAccountState(); saveFailed = false; editing = true },
        onCheck = { check(it) },
        onPrimary = { id -> scope.launch {
            try { repo.setPrimarySource(id) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { saveFailed = true }
        } },
        onDelete = { id -> scope.launch {
            deleting = id
            deleteFailed = false
            try {
                onDeleting(id)
                repo.deleteSource(id)
                if (repo.sources.value.entries.isEmpty()) { entry = null; editing = true }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { deleteFailed = true }
            finally { deleting = null }
        } },
        onBack = onBack,
    )
}

/** Errors are deliberately generic: provider exceptions can contain a password or a credential URL. */
data class SourceAccountState(
    val loading: Boolean = false,
    val info: XtreamAccountInfo? = null,
    val failed: Boolean = false,
)

/** Stateless catalogue operations. The owner supplies account checks and source-scoped deletion progress. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SourcesScreen(
    sources: List<SourceSummary>,
    primaryId: String?,
    wide: Boolean,
    onAdd: () -> Unit,
    onEdit: (String) -> Unit,
    onDelete: (String) -> Unit,
    onPrimary: (String) -> Unit,
    onCheck: (String) -> Unit,
    onBack: () -> Unit,
    accounts: Map<String, SourceAccountState> = emptyMap(),
    deletingId: String? = null,
    deleteFailed: Boolean = false,
    operationFailed: Boolean = false,
) {
    var actions by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf<SourceEntry?>(null) }
    var restoreFocus by remember { mutableStateOf<FocusRequester?>(null) }
    val busy = deletingId != null
    BackHandler { if (!busy) onBack() }
    LaunchedEffect(actions, confirm) {
        if (actions == null && confirm == null) {
            withFrameNanos {}
            restoreFocus?.let { runCatching { it.requestFocus() } }
            restoreFocus = null
        }
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopAppBar(
            title = { Text(stringResource(R.string.sources_title)) },
            navigationIcon = { BackButton({ if (!busy) onBack() }) },
        )
        Button(onClick = onAdd, enabled = !busy, modifier = Modifier.padding(16.dp).initialFocus().focusRing(CircleShape)) {
            IconLabel(R.drawable.ic_playlist_add, stringResource(R.string.sources_add))
        }
        if (operationFailed) Text(stringResource(R.string.sources_save_error), color = MaterialTheme.colorScheme.error)
        if (deleteFailed) Text(stringResource(R.string.sources_delete_error), color = MaterialTheme.colorScheme.error)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (sources.isEmpty()) item { Text(stringResource(R.string.sources_empty), Modifier.padding(16.dp)) }
            items(sources, key = { it.entry.id }) { summary ->
                val entry = summary.entry
                val focus = remember { FocusRequester() }
                val account = accounts[entry.id] ?: SourceAccountState()
                val unknown = stringResource(R.string.sources_unknown)
                val details = listOf(
                    stringResource(R.string.sources_identity, entry.label, sourceTypeLabel(entry.type)),
                    stringResource(R.string.sources_counts, summary.channels?.toString() ?: unknown,
                        summary.movies?.toString() ?: unknown, summary.series?.toString() ?: unknown),
                    stringResource(R.string.sources_updated, summary.savedAt?.let(::sourceDate) ?: unknown),
                ) + if (primaryId == entry.id) listOf(stringResource(R.string.sources_primary)) else emptyList()
                fun menu() { if (!busy) { restoreFocus = focus; actions = entry.id } }
                Column(Modifier.padding(horizontal = 16.dp)) {
                    SettingItem(
                        R.drawable.ic_dns, entry.name, details.joinToString("\n"),
                        modifier = Modifier.focusRequester(focus)
                            .semantics { if (busy) disabled() }
                            .remoteKeys({ action, long ->
                                if (action == Action.Menu || action == Action.Ok && long) { menu(); true } else false
                            }, handleOk = false),
                        trailing = {
                            IconButton(onClick = { menu() }, enabled = !busy, modifier = Modifier.focusRing(CircleShape)) {
                                Icon(painterResource(R.drawable.ic_more), stringResource(R.string.sources_actions, entry.name))
                            }
                        },
                    ) { if (!busy) onEdit(entry.id) }
                    if (entry.source is Source.Xtream) {
                        SourceAccountDetails(account)
                        OutlinedButton(
                            onClick = { onCheck(entry.id) }, enabled = !busy && !account.loading,
                            modifier = Modifier.focusRing(CircleShape),
                        ) { IconLabel(R.drawable.ic_check_circle, stringResource(R.string.sources_check)) }
                    }
                    if (deletingId == entry.id) SourceProgress(stringResource(R.string.sources_deleting))
                }
            }
        }
    }
    val target = sources.find { it.entry.id == actions }?.entry
    if (target != null && !busy) {
        val lines = buildList {
            add(SheetItem(R.drawable.ic_edit, stringResource(R.string.sources_edit)) { onEdit(target.id) })
            if (target.id != primaryId) add(SheetItem(R.drawable.ic_star_fill, stringResource(R.string.sources_make_primary)) { onPrimary(target.id) })
            add(SheetItem(R.drawable.ic_delete, stringResource(R.string.delete), danger = true) { confirm = target })
        }
        ActionSheet(target.name, null, listOf(null to lines), wide, onDismiss = { actions = null })
    }
    confirm?.let { targetEntry ->
        ConfirmDialog(
            stringResource(R.string.sources_delete_title), stringResource(R.string.sources_delete_confirm, targetEntry.name),
            stringResource(R.string.delete), onConfirm = { if (!busy) onDelete(targetEntry.id) }, onDismiss = { confirm = null },
        )
    }
}

/** Draft fields stay local; saving/checking only emits a callback. Editing preserves ID and migration aliases. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SourceEditor(
    initial: SourceEntry?,
    onSave: (SourceEntry) -> Unit,
    onCheck: (Source.Xtream) -> Unit,
    onCancel: () -> Unit,
    account: SourceAccountState = SourceAccountState(),
    saving: Boolean = false,
    saveFailed: Boolean = false,
    onLoadFile: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val original = initial?.source
    val x = original as? Source.Xtream
    var name by rememberSaveable(initial?.id) { mutableStateOf(initial?.name.orEmpty()) }
    var label by rememberSaveable(initial?.id) { mutableStateOf(initial?.label.orEmpty()) }
    var type by rememberSaveable(initial?.id) { mutableStateOf(initial?.type ?: SourceType.M3U) }
    var url by rememberSaveable(initial?.id) { mutableStateOf((original as? Source.M3u)?.url.orEmpty()) }
    var server by rememberSaveable(initial?.id) { mutableStateOf(x?.server.orEmpty()) }
    var user by rememberSaveable(initial?.id) { mutableStateOf(x?.user.orEmpty()) }
    var password by rememberSaveable(initial?.id) { mutableStateOf(x?.pass.orEmpty()) }
    var hls by rememberSaveable(initial?.id) { mutableStateOf(x?.hls ?: false) }
    var agent by rememberSaveable(initial?.id) { mutableStateOf(when (original) { is Source.M3u -> original.userAgent; is Source.Xtream -> original.userAgent; null -> null }.orEmpty()) }
    var referer by rememberSaveable(initial?.id) { mutableStateOf(when (original) { is Source.M3u -> original.referer; is Source.Xtream -> original.referer; null -> null }.orEmpty()) }
    var checkedSource by remember(initial) { mutableStateOf(x) }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            url = uri.toString()
        }
    }
    val address = sourceAddress(if (type == SourceType.M3U) url else server, local = type == SourceType.M3U)
    val validHeaders = listOf(agent, referer).none { it.any { c -> c.isISOControl() } }
    val connection = if (address == null || !validHeaders) null else when (type) {
        SourceType.M3U -> Source.M3u(address, agent.trim().ifEmpty { null }, referer.trim().ifEmpty { null })
        SourceType.XTREAM -> if (user.isBlank() || user.any { it.isISOControl() } || password.any { it.isISOControl() }) null
            else Source.Xtream(address, user.trim(), password, hls, agent.trim().ifEmpty { null }, referer.trim().ifEmpty { null })
    }
    val valid = name.isNotBlank() && label.isNotBlank() && connection != null
    BackHandler { if (!saving) onCancel() }
    Column(Modifier.fillMaxSize().safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        TopAppBar(
            title = { Text(stringResource(if (initial == null) R.string.sources_add else R.string.sources_edit)) },
            navigationIcon = { BackButton({ if (!saving) onCancel() }) },
        )
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (onLoadFile != null) OutlinedButton(onClick = onLoadFile, enabled = !saving, modifier = Modifier.focusRing(CircleShape)) {
                Text(stringResource(R.string.settings_file_load))
            }
            SourceField(name, { name = it }, stringResource(R.string.sources_name), R.drawable.ic_edit, !saving, Modifier.initialFocus())
            SourceField(label, { label = it }, stringResource(R.string.sources_label), R.drawable.ic_edit, !saving)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SourceType.entries.forEachIndexed { index, value ->
                    val shape = SegmentedButtonDefaults.itemShape(index, SourceType.entries.size)
                    SegmentedButton(type == value, { type = value }, shape, enabled = !saving, modifier = Modifier.focusRing(shape)) {
                        Text(sourceTypeLabel(value))
                    }
                }
            }
            if (type == SourceType.M3U) {
                SourceField(url, { url = it }, stringResource(R.string.field_playlist_url), R.drawable.ic_link, !saving)
                OutlinedButton(onClick = { pickFile.launch(arrayOf("*/*")) }, enabled = !saving, modifier = Modifier.focusRing(CircleShape)) {
                    IconLabel(R.drawable.ic_folder_open, stringResource(R.string.choose_file))
                }
            } else {
                SourceField(server, { server = it }, stringResource(R.string.field_server), R.drawable.ic_dns, !saving)
                SourceField(user, { user = it }, stringResource(R.string.field_login), R.drawable.ic_person, !saving)
                SourceField(password, { password = it }, stringResource(R.string.field_password), R.drawable.ic_key, !saving, password = true)
                SettingItem(R.drawable.ic_tv, stringResource(R.string.xtream_hls), stringResource(R.string.xtream_hls_summary),
                    trailing = { Switch(hls, onCheckedChange = null) }) { if (!saving) hls = !hls }
            }
            SourceField(agent, { agent = it }, stringResource(R.string.field_user_agent), R.drawable.ic_link, !saving)
            SourceField(referer, { referer = it }, stringResource(R.string.field_referer), R.drawable.ic_link, !saving)
            if (type == SourceType.XTREAM) {
                OutlinedButton(
                    onClick = { (connection as? Source.Xtream)?.let { checkedSource = it; onCheck(it) } },
                    enabled = connection is Source.Xtream && !saving && !account.loading, modifier = Modifier.focusRing(CircleShape),
                ) { IconLabel(R.drawable.ic_check_circle, stringResource(R.string.sources_check)) }
                // A response for previous credentials must not describe a changed draft.
                if (checkedSource != null && checkedSource == connection) SourceAccountDetails(account)
            }
            if (connection == null && (url.isNotBlank() || server.isNotBlank())) {
                Text(stringResource(R.string.sources_invalid_connection), color = MaterialTheme.colorScheme.error)
            }
            if (saveFailed) Text(stringResource(R.string.sources_save_error), color = MaterialTheme.colorScheme.error)
            if (saving) SourceProgress(stringResource(R.string.sources_saving))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    if (valid && !saving) connection?.let { source ->
                        onSave(initial?.copy(name = name.trim(), label = label.trim(), source = source)
                            ?: SourceEntry(name = name.trim(), label = label.trim(), source = source))
                    }
                }, enabled = valid && !saving, modifier = Modifier.focusRing(CircleShape)) { Text(stringResource(R.string.save)) }
                TextButton(onClick = onCancel, enabled = !saving, modifier = Modifier.focusRing(CircleShape)) { Text(stringResource(R.string.cancel)) }
            }
        }
    }
}

@Composable
private fun SourceField(value: String, onChange: (String) -> Unit, label: String, @DrawableRes icon: Int,
    enabled: Boolean, modifier: Modifier = Modifier, password: Boolean = false,
) {
    val focus = LocalFocusManager.current
    val tv = LocalContext.current.isTv()
    OutlinedTextField(
        value, onChange, modifier.fillMaxWidth().remoteKeys({ action, _ ->
            // Single-line text fields otherwise consume vertical D-pad keys as cursor movement.
            if (tv) when (action) {
                Action.Up -> focus.moveFocus(FocusDirection.Up)
                Action.Down -> focus.moveFocus(FocusDirection.Down)
                else -> false
            } else false
        }, handleOk = false), enabled = enabled, label = { Text(label) },
        leadingIcon = { Icon(painterResource(icon), contentDescription = null) }, singleLine = true,
        shape = RoundedCornerShape(12.dp),
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
    )
}

@Composable
private fun sourceTypeLabel(type: SourceType): String = stringResource(
    if (type == SourceType.M3U) R.string.sources_type_m3u else R.string.sources_type_xtream,
)

@Composable
private fun SourceProgress(label: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator()
        Text(label)
    }
}

@Composable
private fun SourceAccountDetails(state: SourceAccountState) {
    when {
        state.loading -> SourceProgress(stringResource(R.string.sources_checking))
        state.failed -> Text(stringResource(R.string.sources_check_error), color = MaterialTheme.colorScheme.error)
        else -> {
            val unknown = stringResource(R.string.sources_unknown)
            val info = state.info
            fun flag(value: Boolean?) = when (value) {
                true -> R.string.sources_yes
                false -> R.string.sources_no
                null -> R.string.sources_unknown
            }
            Text(stringResource(R.string.sources_expiry, info?.expiresAtEpochSeconds?.takeIf {
                it > 0 && it <= Long.MAX_VALUE / 1000
            }?.let { sourceDate(it * 1000) } ?: unknown))
            if (info != null) {
                Text(stringResource(R.string.sources_active, stringResource(flag(info.isActive))))
                Text(stringResource(R.string.sources_trial, stringResource(flag(info.isTrial))))
                Text(stringResource(R.string.sources_connections, info.activeConnections?.toString() ?: unknown,
                    info.maxConnections?.toString() ?: unknown))
            }
        }
    }
}

private fun sourceDate(millis: Long): String = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(millis))

private fun sourceAddress(value: String, local: Boolean): String? {
    val text = value.trim().let { if (it.isNotEmpty() && "://" !in it) "http://$it" else it }
    val uri = runCatching { URI(text) }.getOrNull() ?: return null
    return text.takeIf {
        when (uri.scheme?.lowercase()) {
            "http", "https" -> !uri.host.isNullOrBlank() && (uri.port == -1 || uri.port in 1..65535)
            "content" -> local && !uri.authority.isNullOrBlank() && !uri.path.isNullOrBlank()
            else -> false
        }
    }
}
