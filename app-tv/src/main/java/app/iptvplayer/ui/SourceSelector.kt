package app.iptvplayer.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import app.iptvplayer.R
import app.iptvplayer.core.model.SourceScope
import app.iptvplayer.core.model.SourceSummary

/** Selection only emits a scope; the owner persists it. Refresh is a separate, explicit action. */
@Composable
fun SourceSelector(
    sources: List<SourceSummary>,
    scope: SourceScope,
    wide: Boolean,
    onSelect: (SourceScope) -> Unit,
    onRefresh: (SourceScope) -> Unit,
    modifier: Modifier = Modifier,
    refreshing: Boolean = false,
) {
    var open by remember { mutableStateOf(false) }
    var restoreFocus by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val all = stringResource(R.string.sources_all)
    val selected = (scope as? SourceScope.One)?.let { one -> sources.find { it.entry.id == one.sourceId } }
    Column {
        OutlinedButton(
            onClick = { open = true },
            enabled = sources.isNotEmpty(),
            modifier = modifier.focusRequester(focus).focusRing(CircleShape),
        ) { IconLabel(R.drawable.ic_dns, selected?.entry?.label ?: all) }
        if (refreshing) Text(stringResource(R.string.sources_refreshing))
    }
    LaunchedEffect(open) {
        if (!open && restoreFocus) {
            withFrameNanos {}
            runCatching { focus.requestFocus() }
            restoreFocus = false
        }
    }
    if (open) {
        val unknown = stringResource(R.string.sources_unknown)
        val choices = listOf(SheetItem(R.drawable.ic_dns, all, selected = scope == SourceScope.All) {
            onSelect(SourceScope.All)
        }) + sources.map { summary ->
            val one = SourceScope.One(summary.entry.id)
            SheetItem(
                R.drawable.ic_dns,
                stringResource(R.string.sources_scope_item, summary.entry.label, summary.channels?.toString() ?: unknown),
                selected = scope == one,
            ) { onSelect(one) }
        }
        val refresh = if (refreshing) emptyList() else buildList {
            if (selected != null) add(SheetItem(R.drawable.ic_refresh, stringResource(R.string.sources_refresh_selected)) {
                onRefresh(SourceScope.One(selected.entry.id))
            })
            add(SheetItem(R.drawable.ic_refresh, stringResource(R.string.sources_refresh_all)) { onRefresh(SourceScope.All) })
        }
        ActionSheet(
            all, null, listOf(null to choices, null to refresh), wide,
            onDismiss = { open = false; restoreFocus = true },
        )
    }
}
