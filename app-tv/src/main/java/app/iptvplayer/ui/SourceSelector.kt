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
import app.iptvplayer.core.model.VodKind
import app.iptvplayer.core.Repository
import androidx.compose.runtime.staticCompositionLocalOf

internal val LocalSourceControls = staticCompositionLocalOf<@Composable () -> Unit> { {} }

internal val LocalCategoryKind = staticCompositionLocalOf<VodKind?> { null }

internal val LocalSourceLabels = staticCompositionLocalOf<Map<VodKind?, Map<String, String>>> { emptyMap() }

internal fun sourceLabels(summaries: List<SourceSummary>, scope: SourceScope): Map<VodKind?, Map<String, String>> =
    (listOf(null) + VodKind.entries).associateWith { kind ->
        val active = summaries.filter { summary ->
            (scope == SourceScope.All || (scope as? SourceScope.One)?.sourceId == summary.entry.id) && when (kind) {
                null -> (summary.channels ?: 0) > 0
                VodKind.MOVIE -> (summary.movies ?: 0) > 0
                VodKind.SERIES -> (summary.series ?: 0) > 0
            }
        }
        if (active.size > 1) active.associate { it.entry.id to it.entry.label } else emptyMap()
    }

@Composable
internal fun sourceTitle(title: String, sourceId: String?, kind: VodKind? = null): String =
    LocalSourceLabels.current[kind]?.get(sourceId)?.let { "$title · $it" } ?: title

/** Old saved jumps may lack provenance; resolve only an unambiguous owner, independently of the current scope. */
internal suspend fun Repository.channelInSources(key: String, sourceId: String? = null) =
    sources.value.entries.filter { sourceId == null || it.id == sourceId }.mapNotNull { channel(it.id, key) }.singleOrNull()

internal suspend fun Repository.vodInSources(kind: VodKind, key: String, sourceId: String? = null) =
    sources.value.entries.filter { sourceId == null || it.id == sourceId }.mapNotNull { vodItem(it.id, kind, key) }.singleOrNull()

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
