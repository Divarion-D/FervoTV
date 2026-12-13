package app.iptvplayer.ui

import app.iptvplayer.findActivity
import androidx.activity.compose.BackHandler
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.unit.Dp
import app.iptvplayer.core.epg.DAY_MS
import app.iptvplayer.core.epg.HOUR_MS
import app.iptvplayer.core.epg.floorTo
import app.iptvplayer.core.epg.guideWindow
import app.iptvplayer.core.epg.openingView
import app.iptvplayer.core.input.VideoPanel
import java.util.Date
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.positionInWindow
import org.json.JSONArray
import org.json.JSONObject
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import android.os.SystemClock
import app.iptvplayer.core.player.WatchTimer
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import app.iptvplayer.R
import app.iptvplayer.core.Defaults
import app.iptvplayer.core.Repository
import app.iptvplayer.core.db.ChannelFilter
import app.iptvplayer.core.db.ChannelGroup
import app.iptvplayer.core.db.GroupCount
import app.iptvplayer.core.db.Visibility
import app.iptvplayer.core.db.decodeGroup
import app.iptvplayer.core.home.ContinueItem
import app.iptvplayer.core.home.jumpLists
import app.iptvplayer.core.db.encode
import app.iptvplayer.core.db.matchesWords
import app.iptvplayer.core.db.minuteTicks
import app.iptvplayer.core.input.Action
import app.iptvplayer.core.input.ExitGuard
import app.iptvplayer.core.model.ChannelItem
import app.iptvplayer.core.model.ChannelSort
import app.iptvplayer.core.model.Programme
import app.iptvplayer.core.model.Settings
import app.iptvplayer.core.model.Source
import app.iptvplayer.core.model.VodKind
import app.iptvplayer.core.player.PlayItem
import app.iptvplayer.core.player.playItem
import app.iptvplayer.core.player.PlayerSession
import app.iptvplayer.isTv
import app.iptvplayer.remoteKeys
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException

/** Where the remote's focus is: decides Back, the key hints and where ▶ from the rail goes back to. */
private enum class Area { Rail, Top, Categories, List, Schedule, Grid }

/** An open sheet: title, the channel it is about (logo in the header), its groups of lines. */
private class SheetSpec(val title: String, val channel: ChannelItem?, val groups: List<SheetGroup>, val categories: Boolean = false)

private class ReorderSpec(
    val title: String,
    val items: List<ReorderEntry>,
    val startKey: String,
    val save: suspend (List<String>) -> Unit,
    val restore: suspend () -> Unit,
)

private val GroupSaver = Saver<ChannelGroup, String>({ it.encode() }, ::decodeGroup)

// Enabled only by the isolated native collector; forwards the same constraints, size and placement.
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
private fun Modifier.liveGeometry(intent: android.content.Intent?, name: String): Modifier {
    if (intent == null) return this
    fun record(update: (JSONObject) -> Unit) {
        val report = JSONObject(intent.getStringExtra("composeGeometry") ?: "{}")
        val node = report.optJSONObject(name) ?: JSONObject()
        update(node)
        report.put(name, node.put("observed", true).put("uptime_ms", SystemClock.uptimeMillis()))
        intent.putExtra("composeGeometry", report.toString())
    }
    record { it.put("composed", true) }
    return this.semantics { testTag = "geometry-$name"; testTagsAsResourceId = true }.layout { measurable, constraints ->
        val child = measurable.measure(constraints)
        record { it.put("measure_callback", true).put("constraints_px", JSONArray(listOf(constraints.minWidth, constraints.maxWidth,
            constraints.minHeight, constraints.maxHeight)))
            .put("measured_px", JSONArray(listOf(child.width, child.height))) }
        layout(child.width, child.height) { child.place(0, 0) }
    }.onGloballyPositioned { coordinates ->
        val bounds = coordinates.boundsInWindow()
        val position = coordinates.positionInWindow()
        record { it.put("placed", true).put("attached", coordinates.isAttached)
            .put("size_px", JSONArray(listOf(coordinates.size.width, coordinates.size.height)))
            .put("position_in_window_px", JSONArray(listOf(position.x, position.y)))
            .put("clipped_bounds_in_window_px", JSONArray(listOf(bounds.left, bounds.top, bounds.right, bounds.bottom)))
            .put("visible_area", bounds.width > 0 && bounds.height > 0) }
    }.onFocusChanged { state ->
        record { it.put("focus_callback", true).put("is_focused", state.isFocused)
            .put("has_focus", state.hasFocus).put("is_captured", state.isCaptured) }
    }
}

/** TV, and any screen from 600 dp held in landscape (tablet, phone on its side); the rest gets the phone layout. */
@Composable
fun isWideLayout(): Boolean {
    val ctx = LocalContext.current
    val conf = LocalConfiguration.current
    return remember { ctx.isTv() } || (conf.screenWidthDp >= 600 && conf.screenWidthDp > conf.screenHeightDp)
}

/**
 * «Эфир» (33-design 6.1) and, with [guide], «Телегид» (6.2, LIVE-022): the same list shown as the programme grid,
 * with the same category, preview window, full screen and menus. Wide screen (TV, tablet): rail, categories, channel rows (or tiles), the preview window
 * with the programme, a top bar with tools and the clock, key hints on TV. Phone: search and tools on top, the
 * preview window once a channel is tapped, category chips, rows or tiles; every action is a tap or a long press.
 *
 * Owns the playback session on this screen: the focused channel plays in the window after a pause
 * ([Defaults.PREVIEW_DELAY_MS]), OK or a tap opens it full screen without a restart (the same stream), and closing
 * the full screen brings it back to the window. Saveable state (list, queries, the channel to come back to)
 * survives Настройки opened over it (see App).
 */
@Composable
fun LiveScreen(
    repo: Repository,
    source: Source,
    player: PlayerSession,
    settings: Settings,
    online: Boolean,
    task: BgTask?,
    onSettings: (Settings) -> Unit,
    ticks: Flow<Long>? = null,
    guide: Boolean = false,
    onGuide: (Boolean) -> Unit = {},
    library: Set<VodKind> = emptySet(),
    onSection: (Section) -> Unit = {},
    jump: Jump? = null,
    onJumpDone: () -> Unit = {},
    onBack: (() -> Unit)? = null,
    continueItem: ContinueItem? = null,
    onContinue: (ContinueItem) -> Unit = {},
    onPlaybackSource: (String?) -> Unit = {},
) {
    fun currentTime() = repo.clock?.value ?: System.currentTimeMillis()
    val ctx = LocalContext.current
    val backDispatcher = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val tv = remember { ctx.isTv() }
    val conf = LocalConfiguration.current
    // Wide layout: TV, and any screen from 600 dp held in landscape (tablet, phone on its side); a phone in landscape
    // (height under 480 dp) gets narrower columns and small margins, while keeping the section rail.
    // Forced-TV keeps remote input on narrow phones, but its fixed columns do not fit.
    val wide = isWideLayout() && conf.screenWidthDp >= 600
    val guideNow by rememberUpdatedState(guide)
    val compact = !tv && conf.screenHeightDp < 480
    val geometryIntent = ctx.findActivity()?.intent?.takeIf {
        ctx.packageName.endsWith(".uitest") && it.getBooleanExtra("composeGeometryDiagnostic", false)
    }
    SideEffect {
        geometryIntent?.putExtra("composeGeometryBranch", if (wide) (if (compact) "compact" else "wide") else "phone")
    }
    val useTiles = settings.liveTiles ?: (!tv && !wide) // LIVE-005: TV defaults to rows, including narrow phones
    val tilesNow by rememberUpdatedState(useTiles)
    val scope = rememberCoroutineScope()
    fun str(id: Int, vararg args: Any): String = ctx.getString(id, *args)

    // --- What is listed ---
    var group by rememberSaveable(stateSaver = GroupSaver) {
        mutableStateOf(if (settings.rememberLive) repo.lastGroup else ChannelGroup.All)
    }
    var started by rememberSaveable { mutableStateOf(false) } // the first list is settled (SET-011)
    var query by rememberSaveable { mutableStateOf("") }
    var search by remember { mutableStateOf(query.trim()) } // query after the input delay
    var groupQuery by rememberSaveable { mutableStateOf("") }
    var showHidden by rememberSaveable { mutableStateOf(false) }
    val groupsRaw by remember(source, showHidden) { repo.groups(showHidden) }.collectAsState(initial = null)
    val groupsAll = groupsRaw?.let { remember(it, ctx, conf) { it.named(ctx) } } // UI-022: the service lists named here
    val searchGroups = (groupsAll?.size ?: 0) >= Defaults.CATEGORY_SEARCH_MIN
    val groups = remember(groupsAll, groupQuery, searchGroups) {
        groupsAll.orEmpty().filter { !searchGroups || matchesWords(it.title, groupQuery) }
    }
    val currentGroupsAll by rememberUpdatedState(groupsAll)
    val currentGroups by rememberUpdatedState(groups)
    val groupTitle = groupsAll?.find { it.group == group }?.title ?: stringResource(R.string.group_all)

    // The list the section opens on (LIVE-017 / SET-011): the remembered one, or else the first one with channels.
    LaunchedEffect(groupsAll) {
        val list = groupsAll ?: return@LaunchedEffect
        if (!started) {
            started = true
            if (!settings.rememberLive) group = list.firstOrNull { it.count > 0 }?.group ?: ChannelGroup.All
        }
        // A background refresh (or a deleted collection) can drop the list on screen.
        if (list.isNotEmpty() && list.none { it.group == group }) group = ChannelGroup.All
    }
    LaunchedEffect(group) { repo.lastGroup = group }
    LaunchedEffect(query) {
        if (query.isNotBlank()) delay(Defaults.SEARCH_DEBOUNCE_MS)
        search = query.trim()
    }
    // By source key and list, not row ids: the same filter keeps working when a refresh replaces the rows.
    fun filterFor(g: ChannelGroup, s: String = "") = ChannelFilter(
        "", g, s, settings.channelSort, if (showHidden) Visibility.ALL else Visibility.VISIBLE,
        guideOnly = guide && !settings.guideEmpty,
    )
    val filter = filterFor(group, search)
    val currentFilter by rememberUpdatedState(filter)
    val items = remember(filter, settings.epgShift) { repo.items(filter) }.collectAsLazyPagingItems()
    val currentItems by rememberUpdatedState(items)
    val now by remember(ticks, repo) { ticks ?: repo.clock ?: minuteTicks() }.collectAsState(currentTime()) // one tick for all rows

    // --- Focus ---
    val listState = rememberLazyListState()
    var listCenterOffset by remember { mutableIntStateOf(0) }
    val gridState = rememberLazyGridState()
    val catState = rememberLazyListState()
    var returnKey by rememberSaveable { mutableStateOf<String?>(null) } // the channel to put the focus back on
    var listTarget by rememberSaveable { mutableIntStateOf(0) } // the row the list's focus requester sits on
    var refocus by rememberSaveable { mutableStateOf(true) } // on start, after the player and after Настройки
    val listFocus = remember { FocusRequester() }
    val catFocus = remember { FocusRequester() }
    var catTarget by remember { mutableIntStateOf(0) }
    val searchFocus = remember { FocusRequester() }
    val groupSearchFocus = remember { FocusRequester() }
    val railFocus = rememberRailFocus()
    val railLive = railFocus.getValue(Section.Live)
    val scheduleFocus = remember { FocusRequester() }
    val scheduleState = rememberLazyListState()
    var area by remember { mutableStateOf(Area.List) }
    var beforeRail by remember { mutableStateOf(Area.List) }
    val inputGeneration = remember { intArrayOf(0) } // read in handlers only; input must not recompose the search field
    var focusGeneration by remember { mutableIntStateOf(0) }
    val focusedRow = remember { intArrayOf(0) } // read in handlers only: moving the focus recomposes nothing
    val focusedCat = remember { intArrayOf(0) }
    var focusedProgramme by remember { mutableStateOf<Programme?>(null) }
    var selected by remember { mutableStateOf<ChannelItem?>(null) } // focused (TV) or tapped (phone) channel

    // --- Programme grid (EPG-008…011) ---
    val cursor = rememberSaveable(saver = GuideCursor.Saver) { GuideCursor(openingView(currentTime(), 4 * HOUR_MS)) }
    val gridFocus = remember { FocusRequester() }
    val guideListState = rememberLazyListState()
    val previewHeight = remember { intArrayOf(0) } // phone: the window over the list, px (read in a layout callback)
    val railGuide = railFocus.getValue(Section.Guide)
    var window by remember { mutableStateOf(guideWindow(cursor.viewStart, cursor.span, null)) }
    LaunchedEffect(cursor) {
        snapshotFlow { cursor.viewStart to cursor.span }.collect { (v, sp) -> window = guideWindow(v, sp, window) }
    }
    LaunchedEffect(cursor) { snapshotFlow { cursor.row }.collect { focusedRow[0] = it } }
    val guideRows = if (guide) {
        remember(filter, window, settings.epgShift) { repo.guide(filter, window.from, window.to, (cursor.row - 10).coerceAtLeast(0)) }
            .collectAsLazyPagingItems()
    } else null
    val epgSources by remember { repo.epgSources() }.collectAsState(initial = null)
    var epgUrls by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(repo.sources.collectAsState().value) { epgUrls = repo.sources.value.entries.filter { repo.sources.value.scope == app.iptvplayer.core.model.SourceScope.All || (repo.sources.value.scope as? app.iptvplayer.core.model.SourceScope.One)?.sourceId == it.id }.flatMap { runCatching { repo.playlistEpgUrls(it.id) }.getOrDefault(emptyList()) }.distinct() }

    // --- Panels over the full-screen video (LIVE-019/020) ---
    var panel by remember { mutableStateOf(VideoPanel.None) }
    var panelGroup by remember { mutableStateOf<ChannelGroup>(ChannelGroup.All) }
    var panelStart by remember { mutableStateOf<Int?>(null) }
    var recent by remember { mutableStateOf<List<Pair<ChannelItem, Long>>?>(null) }

    // --- Playback, sheets, messages ---
    var preview by remember { mutableStateOf<ChannelItem?>(null) } // the channel in the window
    var playingKey by remember { mutableStateOf<String?>(null) } // what the session plays for this screen
    var fullscreen by remember { mutableStateOf(false) }
    var playbackSourceId by remember { mutableStateOf<String?>(null) }
    var jumpBack by remember { mutableStateOf(false) } // Back from the list goes back where the jump came from
    var jumpPlay by remember { mutableStateOf(false) } // and so does closing the player it started
    var playIndex by remember { mutableIntStateOf(0) }
    val sourceState by repo.sources.collectAsState()
    val activeSources = sourceState.entries.filter { sourceState.scope == app.iptvplayer.core.model.SourceScope.All || (sourceState.scope as? app.iptvplayer.core.model.SourceScope.One)?.sourceId == it.id }
    val epgReviews by repo.sourceEpgMatchReviews.collectAsState()
    val epgReview = activeSources.mapNotNull { epgReviews[it.id] }.firstOrNull { it.running || it.error != null || it.result != null }
    var bindingChannel by remember(source) { mutableStateOf<app.iptvplayer.core.model.Channel?>(null) }
    var bindingSuggestions by remember(source) { mutableStateOf<List<app.iptvplayer.core.epg.Suggestion>?>(null) }
    var schedule by remember { mutableStateOf<Pair<String, List<Programme>>?>(null) }
    var scheduleMode by remember { mutableStateOf(false) }
    var pendingSchedule by remember { mutableStateOf<Pair<String, Long>?>(null) }
    var sheet by remember { mutableStateOf<SheetSpec?>(null) }
    var reorder by remember { mutableStateOf<ReorderSpec?>(null) }
    var reorderSaving by remember { mutableStateOf(false) }
    var management by remember { mutableStateOf(false) }
    var managementCategory by remember { mutableStateOf<String?>(null) }
    var managementSourceId by remember { mutableStateOf<String?>(null) }
    var dialog by remember { mutableStateOf<(@Composable () -> Unit)?>(null) }
    var toast by remember { mutableStateOf<Pair<String, Long>?>(null) }
    fun say(text: String) {
        toast = text to System.nanoTime()
    }
    LaunchedEffect(epgReview) {
        epgReview?.result?.let {
            say(str(R.string.guide_match_done, it.sure.size, it.unsure.size))
        }
        epgReview?.error?.let { say(str(if (epgReview.result != null) R.string.epg_binding_refresh_failed else R.string.guide_match_failed, it)) }
    }
    fun scheduleFor(key: String?) = schedule?.takeIf { it.first == key }?.second.orEmpty()
    val currentPlayback by player.currentItem.collectAsState()
    LaunchedEffect(source, currentPlayback?.key, currentPlayback?.live) {
        val playing = currentPlayback?.takeIf { it.live } ?: return@LaunchedEffect
        repo.channelInSources(playing.key)?.channel?.sourceId?.let { id ->
            playbackSourceId = id
            player.observeProgramme(playing.key, repo.airing(id, playing.key).map { it.now })
        }
    }

    LaunchedEffect(toast) {
        if (toast != null) {
            delay(Defaults.TOAST_MS)
            toast = null
        }
    }

    // The activity owns playback lifecycle; this screen only tracks whether viewing counts as watch time.
    var inFront by remember { mutableStateOf(true) }
    LifecycleStartEffect(player) {
        inFront = true
        onStopOrDispose {
            inFront = false
        }
    }

    // LIVE-010: "Недавние" gets a channel after a minute of watching it without a break, in full screen or the window.
    LaunchedEffect(player) {
        val timer = WatchTimer()
        while (true) {
            val st = player.state.value
            val key = (if (fullscreen) returnKey else playingKey).takeIf { inFront && !st.paused && st.error == null }
            timer.update(key, SystemClock.elapsedRealtime())?.let { repo.watched(it) }
            delay(1_000)
        }
    }
    // The activity owns the shared session and stops it when changing sections.

    fun showPreview(item: ChannelItem) {
        preview = item
        if (!settings.preview) {
            if (playingKey != null) player.close()
            playingKey = null
            return
        }
        player.setMuted(!settings.previewSound)
        playbackSourceId = item.channel.sourceId
        onPlaybackSource(item.channel.sourceId)
        player.open(item.channel.playItem())
        playingKey = item.channel.key
    }

    fun watch(index: Int, item: ChannelItem) {
        if (settings.playerExternalLive && openExternalPlayer(ctx, item.channel.playItem(), title = item.channel.name)) {
            player.close()
            playingKey = null
            return
        }
        playbackSourceId = item.channel.sourceId
        returnKey = item.channel.key
        playIndex = index
        listTarget = index
        focusedRow[0] = index
        refocus = false
        scheduleMode = false
        player.setMuted(false)
        fullscreen = true
    }

    fun closeFullscreen() {
        // Started from the home screen or «Продолжить»: back there (HOME-002).
        val back = onBack
        if (jumpPlay && back != null) {
            jumpPlay = false
            fullscreen = false
            panel = VideoPanel.None
            back()
            return
        }
        jumpPlay = false
        fullscreen = false
        panel = VideoPanel.None
        refocus = true
        val key = returnKey
        if (!settings.preview || key == null) {
            player.close()
            playingKey = null
            preview = null
            return
        }
        // The stream goes on in the window.
        player.setMuted(!settings.previewSound)
        playingKey = key
        // Only if nothing else was picked meanwhile: a late answer must not bring back a channel tapped before.
        scope.launch { repo.channelInSources(key)?.let { if (playingKey == key && !fullscreen) preview = it } }
    }

    // TV: the focused channel starts in the window after a pause, so scrolling doesn't open every stream.
    LaunchedEffect(selected?.channel?.key) {
        val item = selected ?: return@LaunchedEffect
        if (!tv || fullscreen || guideNow) return@LaunchedEffect // the grid plays a channel on OK (EPG-011)
        if (playingKey != item.channel.key) delay(Defaults.PREVIEW_DELAY_MS)
        showPreview(item)
    }

    // The selected channel's programme (LIVE-006/007); Xtream without XMLTV asks the server's short EPG (EPG-002).
    LaunchedEffect(source, selected?.channel?.key, now / 60_000, bindingChannel) {
        val ch = selected?.channel ?: return@LaunchedEffect
        if (schedule?.first != ch.key) schedule = null
        delay(150)
        val t = currentTime()
        val from = t - if (ch.archiveDays > 0) Defaults.EPG_PAST_MS else 0
        val to = t + Defaults.SCHEDULE_HOURS * 3_600_000L
        val cached = repo.schedule(requireNotNull(ch.sourceId), ch.key, from, to)
        if (selected?.channel?.key == ch.key) schedule = ch.key to cached
        try {
            repo.loadShortEpg(source, ch)
            val loaded = repo.schedule(requireNotNull(ch.sourceId), ch.key, from, to)
            if (selected?.channel?.key == ch.key) schedule = ch.key to loaded
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // no short EPG: the panel says there is no programme
        }
    }

    // --- Moving the focus from code ---
    suspend fun focusRow(index: Int, wanted: () -> Boolean = { true }) = withContext(Dispatchers.Main.immediate) {
        val generation = inputGeneration[0]
        val request = ++focusGeneration
        val i = index.coerceIn(0, (items.itemCount - 1).coerceAtLeast(0))
        val rowId = items.itemSnapshotList.getOrNull(i)?.channel?.id
        val stillWanted = {
            wanted() && !fullscreen && sheet == null && dialog == null && bindingChannel == null && reorder == null && !management && generation == inputGeneration[0] && request == focusGeneration && i < items.itemCount &&
                (rowId == null || items.itemSnapshotList.getOrNull(i)?.channel?.id == rowId)
        }
        if (!stillWanted()) return@withContext
        // A database lookup can resume off-thread in tests; remeasure the list on its next UI frame.
        withFrameNanos {}
        if (!stillWanted()) return@withContext
        listTarget = i
        if (guideNow) {
            cursor.row = i
            if (tv) {
                withFrameNanos {}
                runCatching { gridFocus.requestFocus() }
            }
            return@withContext
        }
        if (tilesNow) gridState.requestScrollToItem(i) else listState.requestScrollToItem(i, -listCenterOffset)
        if (tv) {
            items[i]
            snapshotFlow { !stillWanted() || items.itemSnapshotList.getOrNull(i) != null }.first { it }
            if (!stillWanted()) return@withContext
            // Older TV devices can compose the first lazy row a frame later than the scroll request.
            repeat(2) {
                withFrameNanos {}
                if (!stillWanted()) return@withContext
                runCatching { listFocus.requestFocus() }
            }
            delay(120)
            if (!stillWanted()) return@withContext
            runCatching { listFocus.requestFocus() }
        }
        if (!tilesNow) listState.requestScrollToItem(i, -listCenterOffset)
    }

    LaunchedEffect(selected?.channel?.key, fullscreen, guideNow, tilesNow, listCenterOffset, area, refocus) {
        if (!refocus && tv && !fullscreen && !scheduleMode && !guideNow && !tilesNow && selected != null && area == Area.List) focusRow(focusedRow[0]) { area == Area.List }
    }

    // Replacing database rows can move focus to the rail before the refreshed page is composed.
    LaunchedEffect(items) {
        var target: ChannelItem? = null
        var generation = inputGeneration[0]
        snapshotFlow {
            val state = items.loadState.refresh
            state to if (state is LoadState.Loading) selected else null
        }.collectLatest { (state, selection) ->
            when (state) {
                is LoadState.Loading -> {
                    target = selection.takeIf { tv && !fullscreen && area == Area.List }
                    generation = inputGeneration[0]
                }
                is LoadState.NotLoading -> {
                    val item = target ?: return@collectLatest
                    target = null
                    val wanted = { generation == inputGeneration[0] && !fullscreen }
                    withFrameNanos {}
                    if (!wanted() || area == Area.List) return@collectLatest
                    val at = repo.indexOf(currentFilter, item.channel.key, item.occurrence) ?: focusedRow[0]
                    focusRow(at, wanted)
                }
                else -> target = null
            }
        }
    }

    LaunchedEffect(Unit) {
        if (tv) refocus = true
    }

    fun focusCategory(index: Int) {
        if (compact || !wide) {
            runCatching { catFocus.requestFocus() }
            return
        }
        val generation = inputGeneration[0]
        val request = ++focusGeneration
        scope.launch(Dispatchers.Main.immediate) {
            area = Area.Categories
            catTarget = index.coerceIn(0, (currentGroups.size - 1).coerceAtLeast(0))
            catState.requestScrollToItem(catTarget)
            repeat(2) {
                withFrameNanos {}
                if (generation != inputGeneration[0] || request != focusGeneration || fullscreen || sheet != null || dialog != null || bindingChannel != null || reorder != null || management) return@launch
                runCatching { catFocus.requestFocus() }
            }
        }
    }

    fun focusSelectedCategory() = focusCategory(currentGroups.indexOfFirst { it.group == group }.coerceAtLeast(0))

    fun enterSchedule() {
        val key = selected?.channel?.key ?: return
        if (scheduleFor(key).isEmpty()) {
            pendingSchedule = key to SystemClock.elapsedRealtime()
            return
        }
        focusedProgramme = null
        scheduleMode = true
        focusGeneration++
    }

    LaunchedEffect(pendingSchedule, schedule, selected?.channel?.key, area, fullscreen) {
        val (key, requestedAt) = pendingSchedule ?: return@LaunchedEffect
        // shortcut: honor an early Right for 5 s; extend if short EPG routinely needs longer.
        if (area != Area.List || fullscreen || selected?.channel?.key != key || SystemClock.elapsedRealtime() - requestedAt > 5_000) pendingSchedule = null
        else if (scheduleFor(key).isNotEmpty()) {
            pendingSchedule = null
            enterSchedule()
        }
    }

    /** After a sheet or a dialog: back on the element it was opened on (UI-011). */
    fun restoreFocus() {
        if (!tv) return
        val targetArea = area
        scope.launch {
            withFrameNanos {}
            when (targetArea) {
                Area.Categories -> focusCategory(focusedCat[0])
                Area.Schedule -> runCatching { scheduleFocus.requestFocus() }
                else -> focusRow(focusedRow[0])
            }
        }
    }

    fun closeDialog() {
        dialog = null
        restoreFocus()
    }

    // On start, after the player and Настройки: the focus (and scroll) where the user was (LIVE-017, UI-005).
    val hasItems = items.itemCount > 0
    LaunchedEffect(refocus, hasItems) {
        if (!refocus) return@LaunchedEffect
        if (!hasItems) return@LaunchedEffect
        if (returnKey == null && settings.rememberLive) returnKey = repo.lastZapped()?.channel?.key
            ?: repo.recentFlow().first().firstOrNull()?.first?.channel?.key
        val at = returnKey?.let { repo.indexOf(currentFilter, it) } ?: listTarget
        focusRow(at)
        refocus = false
    }

    // A list the user picked opens at the top.
    var lastFilter by remember { mutableStateOf(filter) }
    LaunchedEffect(filter) {
        if (filter != lastFilter) {
            lastFilter = filter
            listTarget = 0
            focusedRow[0] = 0
            cursor.row = 0
            listState.scrollToItem(0)
            gridState.scrollToItem(0)
        }
    }

    // --- Opened on one channel (HOME-002, HOME-006, HOME-012): its list, the focus on it, full screen to play ---
    LaunchedEffect(jump?.id) {
        val j = jump ?: return@LaunchedEffect
        try {
        val lists = snapshotFlow { groupsAll }.first { it != null }.orEmpty()
        snapshotFlow { started }.first { it }
        val wanted = j.group?.let(::decodeGroup)
        // Its own list when the column has it, else «Все» (a hidden or renamed-away category).
        val candidates = jumpLists(wanted, group, lists.map { it.group }, ChannelGroup.All)
        var target: Pair<ChannelGroup, Int>? = null
        for (g in candidates) {
            val i = repo.indexOf(filterFor(g), j.key) ?: continue
            target = g to i
            break
        }
        val (g, index) = target ?: run { say(str(R.string.jump_missing)); return@LaunchedEffect }
        query = ""
        search = ""
        group = g
        lastFilter = filterFor(g) // the list opens on the channel, not at the top
        listTarget = index
        focusedRow[0] = index
        cursor.row = index
        returnKey = j.key
        jumpBack = j.mode != JumpMode.PLAY
        refocus = true
        if (j.mode == JumpMode.PLAY) {
            snapshotFlow { refocus }.first { !it }
            val item = repo.channelInSources(j.key, j.sourceId) ?: return@LaunchedEffect
            jumpPlay = true
            watch(index, item)
        }
        } finally {
            // Acknowledging earlier changes the effect's key and cancels the lookup/play request.
            if (isActive) onJumpDone()
        }
    }

    // --- Number and previous channel from the player (LIVE-009, LIVE-018) ---
    suspend fun find(zap: Zap): Int? {
        val key = when (zap) {
            is Zap.Number -> repo.channelByNumber(zap.n)?.key ?: run { say(str(R.string.no_channel_number, zap.n)); return null }
            Zap.Previous -> playbackSourceId?.let(repo::zapped)?.getOrNull(1) ?: run { say(str(R.string.no_previous_channel)); return null }
            is Zap.Pick -> zap.key
        }
        // Picked in another list over the video (LIVE-019): the section follows to that list.
        val g = (zap as? Zap.Pick)?.group
        if (g != null && g != group) {
            query = ""
            search = ""
            group = g
            repo.indexOf(filterFor(g), key)?.let { return it }
        } else repo.indexOf(currentFilter, key)?.let { return it }
        // Not in the list on screen: the section switches to all channels (numbers belong to the whole source).
        query = ""
        search = ""
        group = ChannelGroup.All
        return repo.indexOf(filterFor(ChannelGroup.All), key)
    }

    // --- Menus (LIVE-011…015, UI-011) ---
    fun newCollection(item: ChannelItem?) {
        dialog = {
            TextDialog(str(R.string.collection_new_title), "", null, { name ->
                if (name.isNotBlank()) scope.launch {
                    val id = repo.createCollection(name)
                    if (item != null) {
                        repo.addToCollection(id, item.channel.key)
                        say(str(R.string.collection_added, name.trim()))
                    }
                }
            }) { closeDialog() }
        }
    }

    fun addToCollection(item: ChannelItem) {
        scope.launch {
            val list = repo.collections().first()
            sheet = SheetSpec(
                str(R.string.collection_pick), item,
                listOf(
                    null to list.map { c ->
                        SheetItem(R.drawable.ic_playlist_play, c.name) {
                            scope.launch { repo.addToCollection(c.id, item.channel.key) }
                            say(str(R.string.collection_added, c.name))
                        }
                    } + SheetItem(R.drawable.ic_new_label, str(R.string.collection_new)) { newCollection(item) },
                ),
            )
        }
    }

    fun startChannelOrder(item: ChannelItem, list: ChannelGroup = group) {
        if (list !is ChannelGroup.Category && list !is ChannelGroup.Collection && list != ChannelGroup.Favorites) return
        scope.launch {
            val f = filterFor(list).copy(search = "", sort = ChannelSort.PROVIDER, visibility = Visibility.ALL, guideOnly = false)
            val rows = repo.firstChannels(f, MAX_REORDER_CHANNELS + 1)
            if (rows.size > MAX_REORDER_CHANNELS) {
                say(str(R.string.reorder_too_large, MAX_REORDER_CHANNELS))
                return@launch
            }
            reorder = ReorderSpec(
                groupsAll?.find { it.group == list }?.title ?: str(R.string.channel_order),
                rows.distinctBy { it.channel.key }.map { ReorderEntry(it.channel.key, it.channel.name) }, item.channel.key,
                save = { keys ->
                    if (list == ChannelGroup.Favorites) rows.map { requireNotNull(it.channel.sourceId) }.distinct().forEach { repo.reorder(it, list, keys) }
                    else repo.reorder(requireNotNull(item.channel.sourceId), list, keys)
                    if (settings.channelSort != ChannelSort.PROVIDER) onSettings(settings.copy(channelSort = ChannelSort.PROVIDER))
                },
                restore = {
                    val at = repo.indexOf(currentFilter, item.channel.key, item.occurrence)
                    if (at != null) {
                        currentItems.refresh()
                        kotlinx.coroutines.withTimeoutOrNull(5_000) {
                            snapshotFlow {
                                val page = currentItems
                                if (at < page.itemCount) page[at]?.channel?.key == item.channel.key && page.loadState.refresh is LoadState.NotLoading else false
                            }.first { it }
                            focusRow(at)
                        }
                    }
                },
            )
        }
    }

    fun startCollectionOrder(gc: GroupCount) {
        val collection = gc.group as? ChannelGroup.Collection ?: return
        scope.launch {
            val rows = repo.collections().first()
            reorder = ReorderSpec(
                str(R.string.collection_order), rows.map { ReorderEntry(it.id.toString(), it.name) }, collection.id.toString(),
                save = { ids -> repo.reorderCollections(ids.map(String::toLong)) },
                restore = {
                    val ordered = repo.groups(showHidden).first()
                    kotlinx.coroutines.withTimeoutOrNull(5_000) {
                        snapshotFlow { currentGroupsAll == ordered.named(ctx) }.first { it }
                        focusCategory(currentGroups.indexOfFirst { it.group == gc.group })
                    }
                },
            )
        }
    }

    fun startCategoryOrder(gc: GroupCount) {
        val category = gc.group as? ChannelGroup.Category ?: return
        scope.launch {
            val rows = repo.categories(withHidden = true).first().filter { it.sourceId == category.sourceId }
            reorder = ReorderSpec(
                str(R.string.reset_category_order), rows.map { ReorderEntry(it.name, it.title) }, category.name,
                save = { names -> repo.reorderCategories(requireNotNull(category.sourceId), names) },
                restore = {
                    val ordered = repo.groups(showHidden).first()
                    kotlinx.coroutines.withTimeoutOrNull(5_000) {
                        snapshotFlow { currentGroupsAll == ordered.named(ctx) }.first { it }
                        focusCategory(currentGroups.indexOfFirst { it.group == gc.group })
                    }
                },
            )
        }
    }

    /** LIVE-015: what changes, then back as in the playlist; [category] null = all categories. */
    fun resetEdits(category: String?, title: String?, sourceId: String? = null) {
        scope.launch {
            val state = repo.sources.value
            val owners = state.entries.filter { if (sourceId != null) it.id == sourceId else state.scope == app.iptvplayer.core.model.SourceScope.All || (state.scope as? app.iptvplayer.core.model.SourceScope.One)?.sourceId == it.id }
            val edits = owners.map { repo.edits(it.id, category) }
            val e = app.iptvplayer.core.db.Edits(edits.flatMap { it.renamed }, edits.flatMap { it.hidden }, edits.flatMap { it.reordered }, edits.any { it.categoryOrder })
            if (e.isEmpty) {
                say(str(R.string.reset_none))
                return@launch
            }
            val order = listOfNotNull(str(R.string.reset_category_order).takeIf { e.categoryOrder }) + e.reordered.map { groupName(ctx, it) }
            val text = listOf(str(R.string.reset_names) to e.renamed, str(R.string.reset_hidden) to e.hidden, str(R.string.reset_order) to order)
                .filter { it.second.isNotEmpty() }
                .joinToString("\n") { (what, list) -> "$what: " + list.take(5).joinToString(", ") + if (list.size > 5) " " + ctx.resources.getQuantityString(R.plurals.reset_more, list.size - 5, list.size - 5) else "" }
            dialog = {
                ConfirmDialog(
                    if (title != null) str(R.string.reset_category_title, title) else str(R.string.reset_all_title),
                    text + "\n\n" + str(R.string.reset_keeps), str(R.string.reset),
                    { scope.launch { owners.forEach { repo.resetEdits(it.id, category) } } },
                ) { closeDialog() }
            }
        }
    }

    fun channelMenu(item: ChannelItem, index: Int) {
        val ch = item.channel
        val g = group
        sheet = SheetSpec(
            ch.name, item,
            listOf(
                str(R.string.menu_watching) to listOfNotNull(
                    SheetItem(R.drawable.ic_play_arrow, str(R.string.watch)) { watch(index, item) },
                    ch.playItem().takeIf { it.drmLicenseUrl == null && it.drmScheme == null }?.let { play ->
                        SheetItem(R.drawable.ic_link, str(R.string.player_external)) { openExternalPlayer(ctx, play, title = ch.name) }
                    },
                ),
                str(R.string.menu_channel) to listOfNotNull(
                    if (scheduleFor(ch.key).isNotEmpty()) SheetItem(R.drawable.ic_schedule, str(R.string.hint_schedule), onClick = ::enterSchedule) else null,
                    if (item.favorite) SheetItem(R.drawable.ic_favorite_fill, str(R.string.favorite_remove)) { scope.launch { repo.setFavorite(ch, false) } }
                    else SheetItem(R.drawable.ic_favorite, str(R.string.favorite_add)) { scope.launch { repo.setFavorite(ch, true) } },
                    SheetItem(R.drawable.ic_link, str(R.string.epg_binding_menu)) {
                        bindingSuggestions = null
                        bindingChannel = ch
                    },
                    SheetItem(R.drawable.ic_playlist_add, str(R.string.collection_add)) { addToCollection(item) },
                    (g as? ChannelGroup.Collection)?.let { c ->
                        SheetItem(R.drawable.ic_playlist_remove, str(R.string.collection_remove)) { scope.launch { repo.removeFromCollection(c.id, ch.key) } }
                    },
                    if (g is ChannelGroup.Category || g is ChannelGroup.Collection || g == ChannelGroup.Favorites)
                        SheetItem(R.drawable.ic_swap_vert, str(R.string.fav_move)) { startChannelOrder(item, g) }
                    else null,
                    SheetItem(R.drawable.ic_edit, str(R.string.rename)) {
                        dialog = {
                            TextDialog(str(R.string.channel_name), ch.name, str(R.string.name_reset_hint), { scope.launch { repo.rename(ch.key, it) } }) { closeDialog() }
                        }
                    },
                    if (item.hidden) SheetItem(R.drawable.ic_visibility, str(R.string.show)) { scope.launch { repo.setHidden(listOf(ch.key), false) } }
                    else SheetItem(R.drawable.ic_visibility_off, str(R.string.hide), danger = true) { scope.launch { repo.setHidden(listOf(ch.key), true) } },
                ),
            ),
        )
    }

    fun groupMenu(gc: GroupCount) {
        val g = gc.group
        val lines = mutableListOf<SheetItem>()
        when (g) {
            is ChannelGroup.Category -> {
                lines += SheetItem(R.drawable.ic_swap_vert, str(R.string.fav_move)) { startCategoryOrder(gc) }
                lines += SheetItem(R.drawable.ic_edit, str(R.string.rename)) {
                    dialog = {
                        TextDialog(str(R.string.category_name), gc.title, str(R.string.name_reset_hint), { scope.launch { repo.renameCategory(requireNotNull(g.sourceId), g.name, it) } }) { closeDialog() }
                    }
                }
                lines += if (gc.hidden) SheetItem(R.drawable.ic_visibility, str(R.string.category_show)) { scope.launch { repo.setCategoriesHidden(requireNotNull(g.sourceId), listOf(g.name), false) } }
                else SheetItem(R.drawable.ic_visibility_off, str(R.string.category_hide), danger = true) { scope.launch { repo.setCategoriesHidden(requireNotNull(g.sourceId), listOf(g.name), true) } }
                lines += SheetItem(R.drawable.ic_replay, str(R.string.reset_category)) { resetEdits(g.name, gc.title, g.sourceId) }
            }
            is ChannelGroup.Collection -> {
                lines += SheetItem(R.drawable.ic_swap_vert, str(R.string.fav_move)) { startCollectionOrder(gc) }
                lines += SheetItem(R.drawable.ic_edit, str(R.string.collection_rename)) {
                    dialog = {
                        TextDialog(str(R.string.collection_name), gc.title, null, { if (it.isNotBlank()) scope.launch { repo.renameCollection(g.id, it) } }) { closeDialog() }
                    }
                }
                lines += SheetItem(R.drawable.ic_delete, str(R.string.collection_delete), danger = true) {
                    dialog = {
                        ConfirmDialog(str(R.string.collection_delete_title, gc.title), str(R.string.collection_delete_text), str(R.string.delete), { scope.launch { repo.deleteCollection(g.id) } }) { closeDialog() }
                    }
                }
            }
            ChannelGroup.All -> lines += SheetItem(R.drawable.ic_replay, str(R.string.reset_all)) { resetEdits(null, null) }
            else -> {}
        }
        lines += SheetItem(R.drawable.ic_category, str(R.string.manage_live)) {
            managementCategory = (g as? ChannelGroup.Category)?.name
            managementSourceId = (g as? ChannelGroup.Category)?.sourceId
            management = true
        }
        lines += SheetItem(R.drawable.ic_new_label, str(R.string.collection_new)) { newCollection(null) }
        lines += if (showHidden) SheetItem(R.drawable.ic_visibility_off, str(R.string.hide_hidden)) { showHidden = false }
        else SheetItem(R.drawable.ic_visibility, str(R.string.show_hidden)) { showHidden = true }
        sheet = SheetSpec(gc.title, null, listOf(null to lines))
    }

    fun sortMenu() {
        sheet = SheetSpec(
            str(R.string.channel_order), null,
            listOf(null to ChannelSort.entries.map { s -> SheetItem(null, str(s.title()), selected = s == settings.channelSort) { onSettings(settings.copy(channelSort = s)) } }),
        )
    }

    /** EPG-009: "Смотреть канал", "В избранное"; reminders, recording and catch-up come with their phases. */
    fun programmeMenu(item: ChannelItem, p: Programme, index: Int) {
        val hm = android.text.format.DateFormat.getTimeFormat(ctx)
        val at = "${hm.format(p.start)}–${hm.format(p.stop)}"
        val key = item.channel.key
        sheet = SheetSpec(
            p.title, item,
            listOf(
                (at + (p.description?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: "")) to listOf(
                    SheetItem(R.drawable.ic_play_arrow, str(R.string.watch_channel)) { watch(index, item) },
                    if (item.favorite) SheetItem(R.drawable.ic_favorite_fill, str(R.string.favorite_remove)) { scope.launch { repo.setFavorite(item.channel, false) } }
                    else SheetItem(R.drawable.ic_favorite, str(R.string.favorite_add)) { scope.launch { repo.setFavorite(item.channel, true) } },
                ),
            ),
        )
    }

    // --- Rows: tap / OK ---
    /** TV OK: full screen (or retry a failed preview). Touch: first tap previews, a second one opens full screen. */
    fun activate(index: Int, item: ChannelItem, touch: Boolean) {
        val inWindow = settings.preview && playingKey == item.channel.key
        when {
            !touch && inWindow && player.state.value.error != null -> player.retry()
            touch && settings.preview && preview?.channel?.key != item.channel.key -> {
                selected = item
                showPreview(item)
            }
            else -> watch(index, item)
        }
    }

    fun openPreviewFull() {
        val p = preview ?: return
        scope.launch {
            val i = repo.indexOf(currentFilter, p.channel.key) ?: focusedRow[0]
            if (preview?.channel?.key == p.channel.key && !fullscreen) watch(i, p) // another tap may have come first
        }
    }

    // --- The grid: OK, menus and tools (EPG-009…011) ---
    /** First OK on a channel plays it in the window (moving along the rows doesn't), the second one opens full screen. */
    fun gridChannel(index: Int, item: ChannelItem, long: Boolean) {
        focusedRow[0] = index
        val key = item.channel.key
        when {
            long -> channelMenu(item, index)
            settings.preview && playingKey == key && player.state.value.error != null -> player.retry()
            preview?.channel?.key == key && (!settings.preview || playingKey == key) -> watch(index, item)
            else -> {
                selected = item
                showPreview(item)
            }
        }
    }

    /** The programme on now: watch the channel; one before or after it: its menu. A gap is the channel's. */
    fun gridProgramme(index: Int, item: ChannelItem, p: Programme?, long: Boolean) {
        if (p == null) return gridChannel(index, item, long)
        focusedRow[0] = index
        val t = currentTime()
        if (!long && p.start <= t && t < p.stop) watch(index, item) else programmeMenu(item, p, index)
    }

    fun dayLabel(day: Long, today: Long): String = when ((day - today + DAY_MS / 2).floorDiv(DAY_MS)) {
        -1L -> str(R.string.day_yesterday)
        0L -> str(R.string.day_today)
        1L -> str(R.string.day_tomorrow)
        else -> dayText(day)
    }

    fun today(t: Long) = floorTo(t, DAY_MS, zoneOffset(t))

    fun guideNowView() {
        val t = currentTime()
        cursor.placed = true
        cursor.show(t, t, settings.epgDays)
    }

    /** "День": yesterday … the guide's last day; another day opens at the same time of day. */
    fun daySheet(shown: Long) {
        val t = currentTime()
        val today = today(t)
        sheet = SheetSpec(
            str(R.string.guide_day), null,
            listOf(null to (-1 until settings.epgDays).map { today + it * DAY_MS }.map { d ->
                SheetItem(R.drawable.ic_calendar, dayLabel(d, today), selected = d == shown) {
                    if (d == today) guideNowView() else {
                        val v = cursor.viewStart
                        cursor.placed = true
                        cursor.viewStart = (d + (v - floorTo(v, DAY_MS, zoneOffset(v)))).coerceIn(cursor.range(t, settings.epgDays))
                        cursor.at = cursor.viewStart
                    }
                }
            }),
        )
    }

    /** "Категория": the same lists as the live section's column, collections included. */
    fun categorySheet() {
        sheet = SheetSpec(
            str(R.string.guide_category), null,
            listOf(null to groupsAll.orEmpty().map { g -> SheetItem(groupIcon(g.group), g.title, selected = g.group == group) { group = g.group } }) +
                if (compact) listOf(null to listOf(SheetItem(R.drawable.ic_category, str(R.string.manage_live)) {
                    managementCategory = null
                    management = true
                })) else emptyList(),
            categories = true,
        )
    }

    /** The preview window on or off (the same setting as in the live section, EPG-011). */
    fun togglePreview() {
        val on = !settings.preview
        onSettings(settings.copy(preview = on))
        val p = preview
        if (!on) {
            if (playingKey != null) player.close()
            playingKey = null
        } else if (p != null) {
            player.setMuted(!settings.previewSound)
            playbackSourceId = p.channel.sourceId
            onPlaybackSource(p.channel.sourceId)
            player.open(p.channel.playItem())
            playingKey = p.channel.key
        }
    }

    /** "Порядок": the channel order, channels without a programme, the video window. */
    fun guideOrderSheet() {
        sheet = SheetSpec(
            str(R.string.channel_order), null,
            listOf(
                null to ChannelSort.entries.map { s -> SheetItem(null, str(s.title()), selected = s == settings.channelSort) { onSettings(settings.copy(channelSort = s)) } },
                str(R.string.guide_show) to listOf(
                    SheetItem(R.drawable.ic_visibility, str(R.string.guide_show_empty), checked = settings.guideEmpty) { onSettings(settings.copy(guideEmpty = !settings.guideEmpty)) },
                    SheetItem(R.drawable.ic_live_tv, str(R.string.guide_video), checked = settings.preview) { togglePreview() },
                ),
            ),
        )
    }

    /** A found channel or programme: the cursor goes there. */
    fun guideJump(key: String, at: Long?) {
        scope.launch {
            val i = repo.indexOf(currentFilter, key) ?: run { say(str(R.string.guide_not_in_list)); return@launch }
            focusedRow[0] = i
            if (at != null) {
                val t = currentTime()
                cursor.placed = true
                cursor.show(maxOf(at, t), t, settings.epgDays)
                cursor.inRow = true
            } else cursor.inRow = false
            focusRow(i)
        }
    }

    /** "Поиск" (EPG-010): channels and programmes of the list by name; picking one moves the cursor to it. */
    fun guideSearch() {
        dialog = {
            TextDialog(str(R.string.guide_search), "", str(R.string.guide_search_hint), { text ->
                val q = text.trim()
                if (q.isNotEmpty()) scope.launch {
                    val t = currentTime()
                    val f = currentFilter
                    val channels = repo.firstChannels(f.copy(search = q), Defaults.LIST_PAGE)
                    val programmes = repo.findProgrammes(f, q, t)
                    if (channels.isEmpty() && programmes.isEmpty()) {
                        say(str(R.string.guide_found_none, q))
                        return@launch
                    }
                    val hm = android.text.format.DateFormat.getTimeFormat(ctx)
                    val today = today(t)
                    sheet = SheetSpec(
                        q, null,
                        listOf(
                            str(R.string.guide_found_channels) to channels.map { ch -> SheetItem(R.drawable.ic_tv, ch.channel.name) { guideJump(ch.channel.key, null) } },
                            str(R.string.guide_found_programmes) to programmes.map { h ->
                                val start = h.programme.start
                                val day = today(start)
                                val time = hm.format(Date(start)).let { if (day == today) it else dayLabel(day, today) + " " + it }
                                SheetItem(R.drawable.ic_schedule, str(R.string.guide_hit, time, h.programme.title, h.channel)) { guideJump(h.key, start) }
                            },
                        ).filter { it.second.isNotEmpty() },
                    )
                }
            }) { closeDialog() }
        }
    }

    fun autoMatch() {
        activeSources.forEach { entry ->
            if (repo.sourceEpgMatchReviews.value[entry.id]?.result?.unsure?.isNotEmpty() == true) repo.dismissEpgReview(entry.id, dismissed = false)
            else repo.startEpgMatch(entry.id)
        }
    }

    /** No guide yet: the playlist's own guide addresses (EPG-001 "Взять из плейлиста"); App downloads new sources. */
    fun loadPlaylistGuide() {
        scope.launch { epgUrls.forEach { repo.addEpgSource(it) } }
    }

    fun page(down: Boolean, long: Boolean, at: Int, count: Int, perRow: Int): Int = when {
        long -> if (down) count - 1 else 0
        down -> at + Defaults.LIST_PAGE * perRow
        else -> at - Defaults.LIST_PAGE * perRow
    }

    fun listKeys(a: Action, long: Boolean): Boolean {
        val i = focusedRow[0]
        return when (a) {
            Action.Ok, Action.Menu -> {
                val item = (if (i in 0 until items.itemCount) items.peek(i) else null) ?: return true // a list reloading can be empty for a moment
                if (long || a == Action.Menu) channelMenu(item, i) else activate(i, item, touch = false)
                true
            }
            Action.ChannelUp, Action.ChannelDown -> {
                val perRow = if (tilesNow) gridState.layoutInfo.visibleItemsInfo.count { it.row == 0 }.coerceAtLeast(1) else 1
                scope.launch { focusRow(page(a == Action.ChannelDown, long, i, items.itemCount, perRow)) }
                true
            }
            Action.Left -> if ((!wide && !tv) || tilesNow) false else { focusSelectedCategory(); true }
            Action.Right -> if (!wide || tilesNow) false else { enterSchedule(); true }
            else -> false
        }
    }

    fun categoryKeys(a: Action, long: Boolean): Boolean {
        val i = focusedCat[0]
        val g = currentGroups.getOrNull(i)
        return when (a) {
            Action.Ok, Action.Menu -> {
                if (g != null) { if (long || a == Action.Menu) groupMenu(g) else group = g.group }
                true
            }
            // CH± only move the focus here; OK opens (LIVE-021).
            Action.ChannelUp, Action.ChannelDown -> { focusCategory(page(a == Action.ChannelDown, long, i, currentGroups.size, 1)); true }
            Action.Right -> { scope.launch { focusRow(focusedRow[0]) }; true }
            else -> false
        }
    }

    fun leaveSchedule() {
        val generation = inputGeneration[0]
        scope.launch {
            kotlinx.coroutines.withTimeoutOrNull(5_000) {
                if (currentItems.loadState.refresh is LoadState.Error) return@withTimeoutOrNull
                val item = selected ?: return@withTimeoutOrNull
                val at = repo.indexOf(currentFilter, item.channel.key, item.occurrence) ?: focusedRow[0]
                val target = repo.channelAt(currentFilter, at) ?: return@withTimeoutOrNull
                snapshotFlow {
                    val page = currentItems
                    page.loadState.refresh is LoadState.Error ||
                        (at < page.itemCount && page.loadState.refresh is LoadState.NotLoading &&
                            page[at]?.channel?.id == target.channel.id)
                }.first { it }
                if (generation != inputGeneration[0] || !scheduleMode || currentItems.loadState.refresh is LoadState.Error) return@withTimeoutOrNull
                scheduleMode = false
                focusRow(at) { generation == inputGeneration[0] }
            }
            if (generation == inputGeneration[0]) {
                scheduleMode = false
                if (area != Area.List) searchFocus.requestFocus()
            }
        }
    }

    fun scheduleKeys(a: Action, long: Boolean): Boolean {
        val item = selected ?: return false
        return when (a) {
            Action.Ok, Action.Menu -> {
                val p = focusedProgramme ?: return true
                if (!long && a == Action.Ok && p.start <= currentTime()) watch(focusedRow[0], item) else programmeMenu(item, p, focusedRow[0])
                true
            }
            Action.Left -> { leaveSchedule(); true }
            else -> false
        }
    }

    // --- Back (UI-007: in the rail a second Back within 2 s leaves the app) ---
    val exit = remember { ExitGuard() }
    BackHandler(!fullscreen) {
        val back = onBack
        if (back != null) back()
        else if (exit.press(System.currentTimeMillis())) ctx.findActivity()?.finish()
        else say(str(if (tv) R.string.exit_again_tv else R.string.exit_again_touch))
    }
    BackHandler(!wide && guide && !fullscreen) { onGuide(false) } // phone: «Телегид» → «Эфир», then exit
    BackHandler(!wide && preview != null && !fullscreen) {
        preview = null
        player.close()
        playingKey = null
    }
    BackHandler(tv && wide && area == Area.Categories && groupQuery.isEmpty()) { runCatching { railLive.requestFocus() } }
    BackHandler(tv && !guide && (area == Area.List || area == Area.Top) && query.isEmpty()) { focusSelectedCategory() }
    BackHandler(tv && wide && guide && (area == Area.Grid || area == Area.Top)) { runCatching { railGuide.requestFocus() } }
    BackHandler(guide && cursor.inRow && area == Area.Grid && !fullscreen) { cursor.inRow = false }
    // HOME-012: opened on a found channel — Back from the list goes straight back to the search.
    BackHandler(jumpBack && onBack != null && !fullscreen && !scheduleMode) { onBack?.invoke() }
    BackHandler(!fullscreen && groupQuery.isNotEmpty() && (!tv || area == Area.Categories)) {
        groupQuery = ""
        if (tv) runCatching { groupSearchFocus.requestFocus() }
    }
    // Back in the list first clears the search and puts the focus on its field.
    BackHandler(!fullscreen && query.isNotEmpty() && (!tv || area == Area.List || area == Area.Top)) {
        query = ""
        if (tv) runCatching { searchFocus.requestFocus() }
    }
    BackHandler(scheduleMode && !fullscreen) { leaveSchedule() }
    BackHandler(fullscreen) { closeFullscreen() }
    BackHandler(fullscreen && panel != VideoPanel.None) { panel = VideoPanel.None }

    // Switching «Эфир» ⇄ «Телегид»: the same row in the other view.
    var lastGuide by remember { mutableStateOf(guide) }
    LaunchedEffect(guide) {
        if (guide == lastGuide) return@LaunchedEffect
        lastGuide = guide
        if (guide) cursor.inRow = false
        focusRow(focusedRow[0])
    }

    // Panels over the video: what they list.
    val panelFilter = filterFor(panelGroup, if (panelGroup == group) search else "")
    LaunchedEffect(panel, panelGroup) {
        when (panel) {
            VideoPanel.Channels -> {
                panelStart = null
                panelStart = returnKey?.let { repo.indexOf(panelFilter, it) } ?: 0
            }
            VideoPanel.Recent -> {
                recent = null
                recent = repo.recentFlow().first()
            }
            else -> {}
        }
    }
    fun openPanel(p: VideoPanel) {
        if (p == VideoPanel.Channels && panel == VideoPanel.None) panelGroup = group // the list the channel was started from
        panel = p
    }

    // --- Parts shared by both layouts ---
    val channelArea: @Composable (Modifier, Boolean) -> Unit = { modifier, tall ->
        val loaded = items.loadState.refresh is LoadState.NotLoading
        if (items.itemCount == 0 && loaded) {
            if (group == ChannelGroup.Favorites && search.isEmpty()) {
                EmptyState(
                    R.drawable.ic_star_fill, stringResource(R.string.favorites_empty),
                    stringResource(if (tv) R.string.favorites_hint_tv else R.string.favorites_hint_touch), modifier.fillMaxWidth(),
                )
            } else EmptyState(R.drawable.ic_search, stringResource(R.string.nothing_found), null, modifier.fillMaxWidth())
        } else {
            val keyed = Modifier.testTag("live-channel-area")
                .onFocusChanged { if (it.hasFocus) area = Area.List }
                .remoteKeys(::listKeys)
            val row: @Composable (Int, Modifier) -> Unit = { i, m ->
                val item = items[i]
                var rowFocused by remember { mutableStateOf(false) }
                val onFocus = {
                    focusedRow[0] = i
                    if (item != null) {
                        selected = item
                        returnKey = item.channel.key
                    }
                }
                LaunchedEffect(item, rowFocused) {
                    if (rowFocused && item != null) onFocus()
                }
                val observed = if (item?.channel?.name == "Perf 001") m.liveGeometry(geometryIntent, "Perf 001") else m
                val mod = (if (i == listTarget) observed.focusRequester(listFocus) else observed)
                    .onFocusChanged { rowFocused = it.isFocused }
                val chosen = item != null && item.channel.key == playingKey && focusedRow[0] == i
                if (useTiles) ChannelCard(item, chosen, now, tv, mod, onFocus, { if (item != null) activate(i, item, touch = true) }) { if (item != null) channelMenu(item, i) }
                else ChannelRow(item, chosen, now, tall, mod, onFocus, { if (item != null) activate(i, item, touch = true) }) { if (item != null) channelMenu(item, i) }
            }
            if (useTiles) LazyVerticalGrid(
                GridCells.Adaptive(if (wide && !compact) 150.dp else 104.dp),
                modifier.liveGeometry(geometryIntent, "channelArea").then(keyed),
                gridState,
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(if (wide && !compact) 16.dp else 12.dp),
                horizontalArrangement = Arrangement.spacedBy(if (wide && !compact) 16.dp else 12.dp),
            ) {
                items(items.itemCount, key = items.itemKey { "${it.channel.key}|${it.occurrence}" }) { i -> row(i, Modifier) }
            } else BoxWithConstraints(modifier.liveGeometry(geometryIntent, "channelArea").then(keyed)) {
                val centerOffset = with(LocalDensity.current) { ((maxHeight - 60.dp) / 2).roundToPx() }
                SideEffect { listCenterOffset = centerOffset }
                LazyColumn(
                    Modifier.fillMaxSize(), listState,
                    contentPadding = PaddingValues(vertical = ((maxHeight - 60.dp) / 2).coerceAtLeast(0.dp)),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(items.itemCount, key = items.itemKey { "${it.channel.key}|${it.occurrence}" }) { i -> row(i, Modifier) }
                }
            }
        }
    }

    val groupSearch: (@Composable (Modifier) -> Unit)? = if (searchGroups) {
        { m -> SearchField(groupQuery, { groupQuery = it }, stringResource(R.string.search_categories), groupSearchFocus, m, height = if (wide) 40.dp else 48.dp, onEdit = { inputGeneration[0]++ }) }
    } else null
    val viewIcon = if (useTiles) R.drawable.ic_view_list else R.drawable.ic_grid_view
    val viewLabel = stringResource(if (useTiles) R.string.view_list else R.string.view_tiles)
    val searchHint = stringResource(R.string.search_channels)
    val orderLabel = stringResource(R.string.channel_order)
    // Back to this screen's default view = no saved choice, so each layout keeps its own default.
    val toggleView = { onSettings(settings.copy(liveTiles = (!useTiles).takeIf { it != (!tv && !wide) })) }
    val guideLabel = stringResource(R.string.section_guide)
    val categoriesLabel = stringResource(R.string.categories)
    val listLabel = stringResource(R.string.view_list)

    // The grid's tools (EPG-010): day, now, category, order, search, matching.
    val guideTools: @Composable (Dp) -> Unit = { h ->
        val shownDay by remember { derivedStateOf { floorTo(cursor.viewStart + cursor.span / 3, DAY_MS, zoneOffset(cursor.viewStart)) } }
        ToolChip(R.drawable.ic_calendar, dayLabel(shownDay, today(now)), height = h) { daySheet(shownDay) }
        ToolButton(R.drawable.ic_schedule, stringResource(R.string.guide_now), size = h, onClick = ::guideNowView)
        ToolChip(groupIcon(group), groupTitle, Modifier.widthIn(max = 160.dp), height = h, onClick = ::categorySheet)
        ToolButton(R.drawable.ic_sort, orderLabel, size = h, onClick = ::guideOrderSheet)
        ToolButton(R.drawable.ic_search, stringResource(R.string.guide_search), size = h, onClick = ::guideSearch)
        if (epgSources?.isNotEmpty() == true) ToolButton(R.drawable.ic_link, stringResource(R.string.guide_match), size = h, onClick = ::autoMatch)
    }
    val guideDetails: @Composable (Modifier) -> Unit = { m ->
        if (epgSources?.isEmpty() == true) GuideMissing(epgUrls.isNotEmpty(), m, ::loadPlaylistGuide)
        else if (guideRows != null) GuideDetails(guideRows, window, cursor, now, m)
    }
    val guideGrid: @Composable (Modifier, Boolean) -> Unit = { m, tall ->
        if (guideRows != null) GuideGrid(
            guideRows, window, cursor, settings.epgDays, now, preview?.channel?.key, tall, gridFocus, m,
            onFocusIn = { area = Area.Grid }, onChannel = ::gridChannel, onProgramme = ::gridProgramme, listState = guideListState,
        )
    }

    // Each layout is its own composable lambda: one function this size fails ART's verifier in debug builds.
    val wideLayout: @Composable BoxScope.() -> Unit = {
            val c = MaterialTheme.colorScheme
            Row(Modifier.fillMaxSize().then(if (tv) Modifier else Modifier.safeDrawingPadding()).liveGeometry(geometryIntent, "wideRoot")) {
                Spacer(Modifier.width(if (compact) 64.dp else 80.dp).liveGeometry(geometryIntent, "railSpace")) // the rail is drawn over the content (it opens over it)
                Column(
                    Modifier.weight(1f).fillMaxHeight().padding(
                        start = 16.dp, end = if (tv) 48.dp else if (compact) 16.dp else 24.dp,
                        top = if (compact) 8.dp else 24.dp, bottom = if (tv) 24.dp else if (compact) 8.dp else 16.dp,
                    ),
                ) {
                    LocalSourceControls.current()
                    // Top bar (4.6)
                    Row(
                        Modifier.fillMaxWidth().height(if (compact) 48.dp else 40.dp).testTag("live-toolbar")
                            .then(if (compact && guide) Modifier.horizontalScroll(rememberScrollState()) else Modifier)
                            .onFocusChanged { if (it.hasFocus) area = Area.Top },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp),
                    ) {
                        if (guide) {
                            Text(guideLabel, style = TvType.titleSmall, maxLines = 1)
                            Spacer(Modifier.weight(1f))
                            guideTools(40.dp)
                            ToolButton(R.drawable.ic_view_list, listLabel) { onGuide(false) } // LIVE-022: back to the list
                        } else {
                            if (compact) ToolChip(
                                groupIcon(group), groupTitle,
                                Modifier.widthIn(max = 144.dp).focusRequester(catFocus).semantics { contentDescription = categoriesLabel },
                                height = 48.dp, onClick = ::categorySheet,
                            ) else Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                Text(stringResource(R.string.section_live), style = TvType.titleSmall)
                                Text(
                                    " " + stringResource(R.string.title_with_list, groupTitle), style = TvType.titleSmall.copy(fontWeight = FontWeight.Normal), color = c.onSurfaceVariant,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                            SearchField(
                                query, { query = it }, searchHint, searchFocus,
                                if (compact) Modifier.weight(1f) else Modifier.width(240.dp),
                                height = if (compact) 48.dp else 40.dp, onEdit = { inputGeneration[0]++ },
                            )
                            ToolButton(viewIcon, viewLabel, size = if (compact) 48.dp else 40.dp, onClick = toggleView)
                            ToolButton(R.drawable.ic_sort, orderLabel, size = if (compact) 48.dp else 40.dp, onClick = ::sortMenu)
                            if (!compact) ToolButton(R.drawable.ic_guide, stringResource(R.string.view_guide)) { onGuide(true) } // LIVE-022
                        }
                        ContinueButton(
                            continueItem, if (compact) Modifier.widthIn(max = 112.dp) else Modifier,
                            height = if (compact) 48.dp else 40.dp, onClick = onContinue,
                        ) // HOME-006
                        if (!online) OfflineMark()
                        if (!compact) Clock() // a phone shows its own clock
                    }
                    Spacer(Modifier.height(if (compact) 8.dp else 12.dp))
                    if (guide) {
                        // «Телегид» (6.2): the window and the focused programme over the grid.
                        Row(Modifier.fillMaxWidth().height(if (compact) 72.dp else 96.dp)) {
                            if (!fullscreen) VideoWindow(
                                preview, playingKey != null && playingKey == preview?.channel?.key, player, !online,
                                if (!settings.preview) stringResource(R.string.preview_off) else null,
                                Modifier.width(if (compact) 128.dp else 171.dp), ::openPreviewFull,
                            )
                            Spacer(Modifier.width(16.dp))
                            guideDetails(Modifier.weight(1f).fillMaxHeight())
                        }
                        Spacer(Modifier.height(8.dp))
                        guideGrid(Modifier.weight(1f).fillMaxWidth(), false)
                    } else Row(Modifier.weight(1f).liveGeometry(geometryIntent, "columns")) {
                        // A short phone uses the category chooser in the toolbar.
                        if (!compact) {
                            Column(
                                Modifier.width(176.dp).fillMaxHeight().liveGeometry(geometryIntent, "categories").background(c.surfaceContainerLow, RoundedCornerShape(24.dp))
                                    .padding(horizontal = 8.dp, vertical = 12.dp)
                                    .onFocusChanged { if (it.hasFocus) area = Area.Categories },
                            ) {
                                Text(stringResource(R.string.categories), style = TvType.label, color = c.onSurfaceVariant, modifier = Modifier.padding(start = 10.dp, bottom = 8.dp))
                                groupSearch?.invoke(Modifier.fillMaxWidth().padding(bottom = 8.dp))
                                LazyColumn(Modifier.remoteKeys(::categoryKeys, handleOk = false), catState) {
                                    itemsIndexed(groups, key = { _, g -> g.group.encode() }) { i, g ->
                                        CategoryItem(
                                            g, g.group == group,
                                            if (i == catTarget) Modifier.focusRequester(catFocus) else Modifier,
                                            onFocus = { focusedCat[0] = i },
                                            onClick = { group = g.group },
                                            onLongClick = { groupMenu(g) },
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.width(16.dp))
                        }
                        channelArea(Modifier.weight(1f).fillMaxHeight(), false)
                        Spacer(Modifier.width(16.dp))
                        // Preview and programme (272)
                        BoxWithConstraints(Modifier.width(if (compact) 240.dp else 272.dp).fillMaxHeight().liveGeometry(geometryIntent, "previewColumn")) {
                            val previewMaxWidth = maxHeight / 2 * (16f / 9f)
                            Column(Modifier.fillMaxSize()) {
                                if (!fullscreen) VideoWindow(
                                    preview, playingKey != null && playingKey == preview?.channel?.key, player, !online,
                                    if (!settings.preview) stringResource(R.string.preview_off) else null,
                                    // Reserve space for programme text on short forced-TV screens.
                                    Modifier.widthIn(max = previewMaxWidth).align(Alignment.CenterHorizontally), ::openPreviewFull,
                                )
                                Spacer(Modifier.height(12.dp))
                                val item = selected ?: preview
                                val itemSchedule = scheduleFor(item?.channel?.key)
                                if (scheduleMode && item != null && itemSchedule.isNotEmpty()) ScheduleList(
                                    itemSchedule, item.channel.archiveDays > 0, now, scheduleFocus, focusedProgramme, scheduleState,
                                    Modifier.weight(1f).fillMaxWidth().onFocusChanged { if (it.hasFocus) area = Area.Schedule }.remoteKeys(::scheduleKeys),
                                    onFocus = { focusedProgramme = it },
                                ) { p -> if (p.start <= currentTime()) watch(focusedRow[0], item) else programmeMenu(item, p, focusedRow[0]) }
                                else DetailsPanel(item, itemSchedule, now, Modifier.weight(1f).fillMaxWidth())
                            }
                        }
                    }
                    // Key hints (TV) and the background task
                    if (tv || task != null) Row(Modifier.fillMaxWidth().padding(top = 4.dp).height(32.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (tv) {
                            val ok = stringResource(R.string.key_ok)
                            val longOk = stringResource(R.string.key_long_ok)
                            @Composable fun h(key: String, action: Int) = key to stringResource(action)
                            Hints(
                                when (area) {
                                    Area.List -> listOf(h(ok, R.string.hint_watch), h("◀", R.string.hint_categories), h("▶", R.string.hint_schedule), h(longOk, R.string.hint_actions))
                                    Area.Categories -> listOf(h(ok, R.string.hint_select), h("▶", R.string.hint_channels), h("◀", R.string.hint_menu), h(longOk, R.string.hint_actions))
                                    Area.Schedule -> listOf(h(ok, R.string.hint_watch_or_details), h("◀", R.string.hint_to_channel))
                                    Area.Rail -> listOf(h(ok, R.string.hint_open), h("▶", R.string.hint_back), h(stringResource(R.string.key_back), R.string.hint_exit))
                                    Area.Top -> listOf(h(ok, R.string.hint_select), h("▼", R.string.hint_to_list))
                                    Area.Grid -> if (cursor.inRow) listOf(
                                        h(ok, R.string.hint_watch_or_details), h("◀ ▶", R.string.hint_programmes), h(stringResource(R.string.key_back), R.string.hint_to_channel), h(longOk, R.string.hint_menu),
                                    ) else listOf(h("▶", R.string.hint_programmes), h(ok, R.string.hint_window_full), h(longOk, R.string.hint_menu))
                                },
                                Modifier,
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        task?.let { TaskPill(it, Modifier) }
                    }
                }
            }
            SectionRail(
                if (guide) Section.Guide else Section.Live, library, railFocus, settings.homeVisible,
                onSection = onSection,
                onCurrent = { scope.launch { focusRow(focusedRow[0]) } },
                // ▶ goes back exactly where the focus came from (UI-007).
                onRight = {
                    when (beforeRail) {
                        Area.Categories -> focusCategory(focusedCat[0])
                        Area.Top -> if (guide) scope.launch { focusRow(focusedRow[0]) } else runCatching { searchFocus.requestFocus() }
                        else -> scope.launch { focusRow(focusedRow[0]) }
                    }
                },
                suppressExpansion = refocus,
            ) { inside ->
                if (inside && area != Area.Rail) {
                    beforeRail = area
                    area = Area.Rail
                }
            }
    }
    val phoneLayout: @Composable BoxScope.() -> Unit = {
            // Phone (6.7): «Эфир» or «Телегид» over the bottom navigation.
            Column(Modifier.fillMaxSize().liveGeometry(geometryIntent, "phoneRoot")) {
            Column(Modifier.weight(1f).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(horizontal = 16.dp)) {
                LocalSourceControls.current()
                if (guide) Row(
                    Modifier.padding(top = 8.dp).fillMaxWidth().horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (!online) OfflineMark()
                    guideTools(48.dp)
                    if (Section.Guide !in phoneSections(library, settings.homeVisible)) ToolButton(R.drawable.ic_view_list, listLabel, size = 48.dp) { onGuide(false) }
                } else Row(Modifier.padding(top = 8.dp).onFocusChanged { if (it.hasFocus) area = Area.Top }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!online) OfflineMark()
                    SearchField(query, { query = it }, searchHint, searchFocus, Modifier.weight(1f), height = 48.dp, onEdit = { inputGeneration[0]++ })
                    ToolButton(viewIcon, viewLabel, size = 48.dp, onClick = toggleView)
                    ToolButton(R.drawable.ic_sort, orderLabel, size = 48.dp, onClick = ::sortMenu)
                    if (Section.Guide !in phoneSections(library, settings.homeVisible)) ToolButton(R.drawable.ic_guide, stringResource(R.string.view_guide), size = 48.dp) { onGuide(true) }
                }
                if (continueItem != null) ContinueButton(continueItem, Modifier.padding(top = 8.dp), height = 48.dp, onClick = onContinue)
                // The window opens over the list and pushes it down: the list scrolls by as much, so the channel just
                // tapped stays under the finger and a second tap on it opens full screen (not the one that slid there).
                Column(Modifier.fillMaxWidth().onSizeChanged { size ->
                    val delta = size.height - previewHeight[0]
                    previewHeight[0] = size.height
                    if (delta != 0) scope.launch {
                        when {
                            guide -> guideListState.scrollBy(delta.toFloat())
                            useTiles -> gridState.scrollBy(delta.toFloat())
                            else -> listState.scrollBy(delta.toFloat())
                        }
                    }
                }) {
                if (!fullscreen && (!tv || settings.preview)) preview?.let { p ->
                    VideoWindow(
                        p, playingKey == p.channel.key, player, !online, null, Modifier.padding(top = 8.dp), ::openPreviewFull,
                    )
                    val cur = scheduleFor(p.channel.key).firstOrNull { it.start <= now && it.stop > now } ?: p.now?.takeIf { it.stop > now }
                    if (cur != null) Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        Text(stringResource(R.string.programme_left, cur.title, cur.minutesLeft(now)), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.fillMaxWidth().height(6.dp).progressLine(cur.progress(now), Ext.nowTrack, Ext.now, 2.dp))
                    }
                }
                }
                if (guide) {
                    if (epgSources?.isEmpty() == true) guideDetails(Modifier.fillMaxWidth().padding(vertical = 8.dp))
                    Spacer(Modifier.height(8.dp))
                    guideGrid(Modifier.weight(1f).fillMaxWidth(), true)
                } else {
                    if (tv) ToolChip(
                        groupIcon(group), groupTitle,
                        Modifier.padding(vertical = 8.dp).focusRequester(catFocus)
                            .semantics { contentDescription = categoriesLabel }
                            .onFocusChanged { if (it.hasFocus) area = Area.Categories }
                            .remoteKeys { a, long ->
                                when (a) {
                                    Action.Ok, Action.Menu -> {
                                        if (long || a == Action.Menu) currentGroupsAll?.find { it.group == group }?.let(::groupMenu)
                                        else categorySheet()
                                        true
                                    }
                                    Action.Right -> { scope.launch { focusRow(focusedRow[0]) }; true }
                                    else -> false
                                }
                            },
                        height = 48.dp, onClick = ::categorySheet,
                    ) else CategoryChips(groups, group, groupSearch, { group = it }, ::groupMenu)
                    channelArea(Modifier.weight(1f), true)
                }
            }
            PhoneNav(if (guide && Section.Guide in phoneSections(library, settings.homeVisible)) Section.Guide else Section.Live, library, settings.homeVisible, onSection)
            }
            task?.let { TaskPill(it, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 92.dp)) }
            }

    Box(Modifier.fillMaxSize()
        .onPreviewKeyEvent { event ->
            if (event.type == KeyEventType.KeyDown) inputGeneration[0]++
            // Focusable Compose children otherwise consume TV Back before BackHandler sees it.
            if (tv && event.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_BACK && backDispatcher != null) {
                if (event.type == KeyEventType.KeyUp) backDispatcher.onBackPressed()
                true
            } else false
        }
        .pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                inputGeneration[0]++
            }
        }
    ) {
        if (wide) wideLayout() else phoneLayout()

        if (fullscreen) {
            PlayerScreen(
                player, items.itemCount, playIndex, !online,
                channelAt = { i -> repo.channelAt(currentFilter, i) },
                onIndexChange = { i, ch ->
                    playbackSourceId = ch.sourceId
                    onPlaybackSource(ch.sourceId)
                    playIndex = i
                    returnKey = ch.key
                    ch.sourceId?.let { repo.zap(it, ch.key) }
                },
                find = { find(it) },
                panelOpen = panel != VideoPanel.None,
                onSide = { a -> openPanel(panel.next(a)) },
                onFavorite = { ch -> scope.launch { repo.channelInSources(ch.key, ch.sourceId)?.let { repo.setFavorite(ch, !it.favorite) } } },
            ) { jump ->
                val pick = { item: ChannelItem, g: ChannelGroup? ->
                    panel = VideoPanel.None
                    jump(Zap.Pick(item.channel.key, g))
                }
                val side = { a: Action -> openPanel(panel.next(a)); true }
                val close = { panel = VideoPanel.None }
                when (panel) {
                    VideoPanel.Channels -> {
                        val panelItems = remember(panelFilter, settings.epgShift) { repo.items(panelFilter) }.collectAsLazyPagingItems()
                        val title = groupsAll?.find { it.group == panelGroup }?.title ?: stringResource(R.string.hint_channels)
                        ChannelsPanel(title, panelItems, panelStart, returnKey, now, { pick(it, panelGroup) }, side, close)
                    }
                    VideoPanel.Categories -> CategoriesPanel(groupsAll.orEmpty(), panelGroup, { g -> panelGroup = g; openPanel(VideoPanel.Channels) }, side, close)
                    VideoPanel.Recent -> RecentPanel(recent, returnKey, now, { pick(it, null) }, side, close)
                    VideoPanel.None -> {}
                }
            }
        }
        sheet?.let { s ->
            val searchable = s.categories && searchGroups
            val sheetGroups = if (searchable) s.groups.mapIndexed { i, (title, lines) ->
                title to if (i == 0) lines.filter { matchesWords(it.label, groupQuery) } else lines
            } else s.groups
            ActionSheet(s.title, s.channel?.channel, sheetGroups, wide, header = if (searchable) {
                {
                    BackHandler(groupQuery.isNotEmpty()) {
                        groupQuery = ""
                        runCatching { groupSearchFocus.requestFocus() }
                    }
                    SearchField(groupQuery, { groupQuery = it }, stringResource(R.string.search_categories), groupSearchFocus, Modifier.fillMaxWidth(), height = 48.dp)
                }
            } else null) {
                sheet = null
                restoreFocus()
            }
        }
        toast?.let { (text, _) ->
            Toast(text, Modifier.align(Alignment.BottomCenter).then(if (wide) Modifier.padding(bottom = 84.dp) else Modifier.navigationBarsPadding().padding(bottom = 136.dp))) // over the task pill
        }
        if (management) Dialog(
            onDismissRequest = { management = false; restoreFocus() },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            LiveManagementScreen(repo, source, managementCategory, managementSourceId) {
                management = false
                restoreFocus()
            }
        }
        reorder?.let { r ->
            val cancel = { if (!reorderSaving) { reorder = null; restoreFocus() } }
            Dialog(
                onDismissRequest = cancel,
                properties = DialogProperties(
                    usePlatformDefaultWidth = false, decorFitsSystemWindows = false,
                    dismissOnBackPress = !reorderSaving, dismissOnClickOutside = !reorderSaving,
                ),
            ) {
                Box(Modifier.fillMaxSize()) {
                    ReorderMode(
                        r.title, r.items, r.startKey,
                        onSave = { keys -> if (!reorderSaving) {
                            reorderSaving = true
                            scope.launch {
                                try {
                                    r.save(keys)
                                    reorder = null
                                    r.restore()
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    say(errorText(ctx, e))
                                } finally {
                                    reorderSaving = false
                                }
                            }
                        } },
                        onCancel = cancel,
                        saving = reorderSaving,
                    )
                    toast?.let { (text, _) -> Toast(text, Modifier.align(Alignment.BottomCenter)) }
                }
            }
        }
    }
    if (bindingChannel == null) activeSources.forEach { entry -> EpgPendingReview(repo, entry.id) { ch, candidates ->
        bindingSuggestions = candidates
        bindingChannel = ch
    } }
    bindingChannel?.let { ch ->
        EpgBindingDialog(repo, ch, bindingSuggestions, onBound = { ch.sourceId?.let { repo.acceptEpgReview(it, ch.key) } }) {
            bindingChannel = null
            restoreFocus()
        }
    }
    dialog?.invoke()
}
