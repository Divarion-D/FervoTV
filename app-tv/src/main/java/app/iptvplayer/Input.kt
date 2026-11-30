package app.iptvplayer

import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import app.iptvplayer.core.Defaults
import app.iptvplayer.core.input.Action
import app.iptvplayer.core.input.keyAction
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/** Compose key event → [Action] (key-down only); the key table itself is [keyAction] in core. */
fun KeyEvent.toAction(): Action? =
    if (type == KeyEventType.KeyDown) keyAction(nativeKeyEvent.keyCode) else null

/**
 * Remote keys of one focus area (a list, a column, a sheet) as [Action]s, with long presses told apart: `long` =
 * held past the system long-press timeout (long OK = the item's menu, long CH± = to the start/end, LIVE-021).
 * A key used as long has its repeats and release swallowed. OK always fires on release, so a long OK never also
 * clicks: areas using this handle OK themselves (clickables still get touch). An OK release whose press began
 * elsewhere (a long OK that opened a menu here) is swallowed too, so the menu doesn't fire its first item.
 * Unused keys (arrows, unless [handle] takes them) go on to focus movement as usual, repeats included.
 */
@Composable
fun Modifier.remoteKeys(handle: (Action, long: Boolean) -> Boolean): Modifier = remoteKeys(handle, true)

@Composable
fun Modifier.remoteKeys(handle: (Action, long: Boolean) -> Boolean, handleOk: Boolean): Modifier {
    val down = remember { HashSet<Action>() }
    val held = remember { HashSet<Action>() }
    val latest by rememberUpdatedState(handle)
    return onPreviewKeyEvent { e ->
        val action = keyAction(e.nativeKeyEvent.keyCode) ?: return@onPreviewKeyEvent false
        // List areas keep paging; playback consumes the distinct media key directly.
        val a = if (action == Action.MediaPrevious) Action.ChannelDown else action
        val n = e.nativeKeyEvent
        when (e.type) {
            KeyEventType.KeyDown -> when {
                n.repeatCount == 0 -> {
                    down += a
                    if (a == Action.Ok && !handleOk) false else a == Action.Ok || latest(a, false)
                }
                a !in down -> a == Action.Ok && handleOk
                a in held -> true
                n.isLongPress && latest(a, true) -> { held += a; true }
                else -> a == Action.Ok && handleOk
            }
            KeyEventType.KeyUp -> when {
                !down.remove(a) -> a == Action.Ok && handleOk
                held.remove(a) -> true
                a == Action.Ok && handleOk -> { latest(Action.Ok, false); true }
                else -> false
            }
            else -> false
        }
    }
}

/**
 * Touch → [Action]: tap = Ok, vertical swipe = channel up/down, a swipe in from the left or right edge = Left / Right
 * (the panels over the video, LIVE-019/020). The edge is the outer fifth of the width: the system's own back gesture
 * keeps the very edge.
 * The pointerInput blocks live for the modifier's lifetime, so [onAction] must read
 * state holders rather than capture values.
 */
fun Modifier.touchActions(onAction: (Action) -> Unit): Modifier = this
    .pointerInput(Unit) { detectTapGestures { onAction(Action.Ok) } }
    .pointerInput(Unit) {
        var dy = 0f
        detectVerticalDragGestures(
            onDragStart = { dy = 0f },
            onDragEnd = { if (abs(dy) > Defaults.SWIPE_THRESHOLD_DP.dp.toPx()) onAction(if (dy < 0) Action.ChannelUp else Action.ChannelDown) },
        ) { _, d -> dy += d }
    }
    .pointerInput(Unit) {
        // From where the finger went down (a drag detector reports where it passed the slop, too late for a fast swipe);
        // Consume a recognised horizontal drag so it cannot also toggle the controls as a tap.
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val edge = size.width / 5
            val x0 = down.position.x
            if (x0 >= edge && x0 <= size.width - edge) return@awaitEachGesture
            var end = down.position
            var horizontal = false
            val threshold = Defaults.SWIPE_THRESHOLD_DP.dp.toPx()
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                end = change.position
                val dx = end.x - x0
                if (abs(dx) > threshold && abs(dx) > abs(end.y - down.position.y) &&
                    (dx > 0 && x0 < edge || dx < 0 && x0 > size.width - edge)) horizontal = true
                if (horizontal) change.consume()
                if (!change.pressed) break
            }
            val dx = end.x - x0
            if (abs(dx) < Defaults.SWIPE_THRESHOLD_DP.dp.toPx() || abs(dx) < abs(end.y - down.position.y)) return@awaitEachGesture
            if (dx > 0 && x0 < edge) onAction(Action.Left) else if (dx < 0 && x0 > size.width - edge) onAction(Action.Right)
        }
    }

internal const val TV_MODE_EXTRA = "app.iptvplayer.TV_MODE"
internal const val TV_MODE_PREFS = "tv-mode-override"

internal fun effectiveTvMode(realDeviceMode: Int, forcedTv: Boolean, buildType: String): Boolean =
    realDeviceMode == Configuration.UI_MODE_TYPE_TELEVISION ||
        (buildType in listOf("debug", "uiTest") && forcedTv)

fun Context.isTv(): Boolean = effectiveTvMode(
    (getSystemService(Context.UI_MODE_SERVICE) as UiModeManager).currentModeType,
    BuildConfig.BUILD_TYPE in listOf("debug", "uiTest") &&
        getSharedPreferences(TV_MODE_PREFS, Context.MODE_PRIVATE).getBoolean("forcedTv", false),
    BuildConfig.BUILD_TYPE,
)

/** Shared with instrumentation targetContext; callers recreate the Activity after a change. */
internal fun Context.applyTvModeIntent(intent: Intent): Boolean {
    if (BuildConfig.BUILD_TYPE !in listOf("debug", "uiTest")) return false
    val forcedTv = when (intent.getStringExtra(TV_MODE_EXTRA)) {
        "tv" -> true
        "auto" -> false
        else -> return false
    }
    val prefs = getSharedPreferences(TV_MODE_PREFS, Context.MODE_PRIVATE)
    if (prefs.getBoolean("forcedTv", false) == forcedTv) return false
    prefs.edit().putBoolean("forcedTv", forcedTv).apply()
    return true
}

/** On TV nothing is focused at start, so the remote does nothing until something is. */
@Composable
fun Modifier.initialFocus(): Modifier {
    if (!LocalContext.current.isTv()) return this
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos {}
        runCatching { fr.requestFocus() }
    }
    return focusRequester(fr)
}
