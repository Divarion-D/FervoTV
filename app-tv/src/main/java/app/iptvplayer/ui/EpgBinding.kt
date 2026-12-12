package app.iptvplayer.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import app.iptvplayer.R
import app.iptvplayer.core.Repository
import app.iptvplayer.core.epg.Suggestion
import app.iptvplayer.core.model.Source
import app.iptvplayer.core.model.Channel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Manual selection and uncertain auto matches share the same explicit confirmation. */
@Composable
fun EpgBindingDialog(repo: Repository, channel: Channel, suggestions: List<Suggestion>? = null, onBound: () -> Unit = {}, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val logoLabel = stringResource(R.string.epg_binding_logo)
    val scope = rememberCoroutineScope()
    var candidates by remember(channel.key) { mutableStateOf(suggestions) }
    var selected by remember(channel.key) { mutableStateOf<Long?>(null) }
    var takeLogo by remember(channel.key) { mutableStateOf(false) }
    var shift by remember(channel.key) { mutableStateOf<Int?>(null) }
    var ready by remember(channel.key) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(channel.key) {
        try {
            shift = repo.channelEpgShift(channel.key)
            if (candidates == null) candidates = repo.epgSuggestions(channel.name)
            ready = true
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { error = errorText(ctx, e) }
    }
    fun save(reset: Boolean = false, shiftOnly: Boolean = false) {
        if (busy || !ready || saved) return
        busy = true
        scope.launch {
            try {
                val errors = if (shiftOnly) {
                    repo.setEpgShift(channel.key, shift)
                    emptyList()
                } else repo.bindEpg(
                    listOf(channel.key to if (reset) null else candidates.orEmpty().first { it.entry.id == selected }.entry),
                    takeLogo, shifts = mapOf(channel.key to shift),
                )
                saved = true
                if (!shiftOnly) onBound()
                if (errors.isEmpty()) onClose()
                else {
                    error = ctx.getString(R.string.epg_binding_saved_refresh_failed, errors.joinToString("; ") { errorText(ctx, it) })
                    listState.requestScrollToItem(0)
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = errorText(ctx, e) }
            finally { busy = false }
        }
    }
    val canApply = ready && !busy && !saved && selected != null
    AlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        properties = DialogProperties(dismissOnBackPress = !busy, dismissOnClickOutside = !busy),
        title = { Text(stringResource(R.string.epg_binding_title, channel.name)) },
        text = {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(4.dp), state = listState) {
                item {
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    if (!ready || busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    Row {
                        Checkbox(takeLogo, { takeLogo = it }, enabled = !busy && !saved, modifier = Modifier.semantics { contentDescription = logoLabel })
                        Text(logoLabel)
                    }
                    Text(stringResource(R.string.epg_binding_shift, shift?.toString() ?: stringResource(R.string.epg_binding_auto)))
                    Row {
                        TextButton(onClick = { shift = ((shift ?: 0) / 15 * 15 - 15).coerceAtLeast(-840) }, enabled = ready && !busy && !saved && shift != -840) { Text("−15") }
                        TextButton(onClick = { shift = ((shift ?: 0) / 15 * 15 + 15).coerceAtMost(840) }, enabled = ready && !busy && !saved && shift != 840) { Text("+15") }
                        TextButton(onClick = { shift = null }, enabled = ready && !busy && !saved) { Text(stringResource(R.string.epg_binding_inherit)) }
                    }
                    TextButton(onClick = { save(shiftOnly = true) }, enabled = ready && !busy && !saved) { Text(stringResource(R.string.epg_binding_save_shift)) }
                    TextButton(onClick = { save(reset = true) }, enabled = ready && !busy && !saved) { Text(stringResource(R.string.epg_binding_reset)) }
                    if (ready && candidates.orEmpty().isEmpty()) Text(stringResource(R.string.epg_binding_empty))
                }
                items(candidates.orEmpty(), key = { it.entry.id }) { candidate ->
                    TextButton(onClick = { selected = candidate.entry.id }, enabled = ready && !busy && !saved, modifier = Modifier.fillMaxWidth()) {
                        Text((if (selected == candidate.entry.id) "✓ " else "") + candidate.entry.title + " · " + candidate.entry.xmltvId)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { save() }, enabled = canApply) { Text(stringResource(R.string.epg_binding_apply)) } },
        dismissButton = { TextButton(onClick = onClose, enabled = !busy) { Text(stringResource(R.string.epg_binding_close)) } },
    )
}

@Composable
fun EpgReviewDialog(channels: List<Pair<Channel, List<Suggestion>>>, onPick: (Channel, List<Suggestion>) -> Unit, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.epg_binding_review)) },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(channels, key = { it.first.key }) { (channel, suggestions) ->
                    TextButton(onClick = { onPick(channel, suggestions) }) { Text(channel.name) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.epg_binding_close)) } },
    )
}

/** Dismissal belongs to the result, so re-entering Live doesn't reopen it. */
@Composable
fun EpgPendingReview(repo: Repository, source: Source, onPick: (Channel, List<Suggestion>) -> Unit) {
    repo.sources.value.entries.singleOrNull { it.source == source }?.id?.let { EpgPendingReview(repo, it, onPick) }
}

@Composable
fun EpgPendingReview(repo: Repository, sourceId: String, onPick: (Channel, List<Suggestion>) -> Unit) {
    val states by repo.sourceEpgMatchReviews.collectAsState()
    val review = states[sourceId]
    val channels = review?.result?.unsure.orEmpty()
    if (review?.dismissed == false && channels.isNotEmpty()) {
        EpgReviewDialog(channels, onPick) { repo.dismissEpgReview(sourceId) }
    }
}
