package app.iptvplayer.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
        if (busy || !ready) return
        busy = true
        scope.launch {
            try {
                if (!shiftOnly) repo.bindEpg(listOf(channel.key to if (reset) null else candidates.orEmpty().first { it.entry.id == selected }.entry), takeLogo)
                repo.setEpgShift(channel.key, shift)
                if (!shiftOnly) onBound()
                onClose()
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = errorText(ctx, e) }
            finally { busy = false }
        }
    }
    AlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        properties = DialogProperties(dismissOnBackPress = !busy, dismissOnClickOutside = !busy),
        title = { Text(stringResource(R.string.epg_binding_title, channel.name)) },
        text = {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                item {
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    if (!ready || busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    Row {
                        Checkbox(takeLogo, { takeLogo = it }, enabled = !busy, modifier = Modifier.semantics { contentDescription = logoLabel })
                        Text(logoLabel)
                    }
                    Text(stringResource(R.string.epg_binding_shift, shift?.toString() ?: stringResource(R.string.epg_binding_auto)))
                    Row {
                        TextButton(onClick = { shift = ((shift ?: 0) / 15 * 15 - 15).coerceAtLeast(-840) }, enabled = ready && !busy && shift != -840) { Text("−15") }
                        TextButton(onClick = { shift = ((shift ?: 0) / 15 * 15 + 15).coerceAtMost(840) }, enabled = ready && !busy && shift != 840) { Text("+15") }
                        TextButton(onClick = { shift = null }, enabled = ready && !busy) { Text(stringResource(R.string.epg_binding_inherit)) }
                    }
                    TextButton(onClick = { save(shiftOnly = true) }, enabled = ready && !busy) { Text(stringResource(R.string.epg_binding_save_shift)) }
                    TextButton(onClick = { save(reset = true) }, enabled = ready && !busy) { Text(stringResource(R.string.epg_binding_reset)) }
                    if (ready && candidates.orEmpty().isEmpty()) Text(stringResource(R.string.epg_binding_empty))
                }
                items(candidates.orEmpty(), key = { it.entry.id }) { candidate ->
                    TextButton(onClick = { selected = candidate.entry.id }, enabled = ready && !busy, modifier = Modifier.fillMaxWidth()) {
                        Text((if (selected == candidate.entry.id) "✓ " else "") + candidate.entry.title + " · " + candidate.entry.xmltvId)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { save() }, enabled = ready && !busy && selected != null) { Text(stringResource(R.string.epg_binding_apply)) } },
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
