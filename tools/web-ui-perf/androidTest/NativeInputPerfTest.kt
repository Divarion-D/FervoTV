package app.iptvplayer

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.view.FrameMetrics
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowInsets
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import android.webkit.WebView
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleCallback
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import app.iptvplayer.core.Repository
import app.iptvplayer.core.db.AppDb
import app.iptvplayer.core.db.ChannelFilter
import app.iptvplayer.core.db.EpgStore
import app.iptvplayer.core.db.PlaylistStore
import app.iptvplayer.core.model.Channel
import app.iptvplayer.core.model.Programme
import app.iptvplayer.web.DesignActivity
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test

/** Host owns snapshot/restore; ActivityScenario and UiAutomation use production clocks only. */
class NativeInputPerfTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)
    private fun clocks() = JSONObject().put("nano_time", System.nanoTime())
        .put("uptime_ms", SystemClock.uptimeMillis()).put("elapsed_realtime_ns", SystemClock.elapsedRealtimeNanos())

    private fun web(view: View): WebView? = if (view is WebView) view else (view as? ViewGroup)?.let { group ->
        (0 until group.childCount).firstNotNullOfOrNull { web(group.getChildAt(it)) }
    }

    private fun js(activity: Activity, code: String): String {
        val latch = CountDownLatch(1)
        var result = "null"
        main { web(activity.window.decorView)!!.evaluateJavascript(code) { result = it; latch.countDown() } }
        check(latch.await(1500, TimeUnit.MILLISECONDS)) { "JS_CALLBACK_TIMEOUT" }
        return result
    }

    private fun await(deadline: Long, condition: () -> Boolean) {
        while (true) {
            check(SystemClock.elapsedRealtime() < deadline) { "READINESS_OR_FOCUS_TIMEOUT" }
            val done = condition()
            check(SystemClock.elapsedRealtime() <= deadline) { "READINESS_OR_FOCUS_TIMEOUT" }
            if (done) return
            Thread.sleep(25)
        }
    }

    private fun accessibility(diagnostic: Boolean): JSONObject {
        val limit = if (diagnostic) 256 else 2000
        val queue = java.util.ArrayDeque<Pair<AccessibilityNodeInfo, Int?>>()
        val focus = JSONArray()
        val accessibilityFocus = JSONArray()
        val matches = JSONArray()
        val tree = JSONArray()
        val value = JSONObject().put("expected_package", context.packageName).put("root_received", false)
            .put("root", JSONObject.NULL).put("rejected_foreign_package", false).put("error", JSONObject.NULL)
        var visited = 0
        var stale = 0
        var truncated = false
        var visible = false
        var root: AccessibilityNodeInfo? = null
        try {
            root = instrumentation.uiAutomation.rootInActiveWindow
            value.put("root_received", root != null)
            root?.let {
                value.put("root", JSONObject().put("package", it.packageName?.toString() ?: JSONObject.NULL)
                    .put("window_id", it.windowId).put("class", it.className?.toString() ?: JSONObject.NULL))
                if (it.packageName?.toString() == context.packageName) {
                    queue.add(it to null)
                    root = null
                } else value.put("rejected_foreign_package", true)
            }
            while (queue.isNotEmpty()) {
                val (node, parent) = queue.removeFirst()
                val index = visited++
                try {
                    if (!node.refresh()) { stale++; continue }
                    if (node.packageName?.toString() != context.packageName) continue
                    val text = node.text?.toString()
                    val description = node.contentDescription?.toString()
                    val hit = text?.contains("Perf 001") == true || description?.contains("Perf 001") == true
                    val item = JSONObject().put("index", index).put("parent", parent ?: JSONObject.NULL)
                        .put("class", node.className?.toString()).put("text", text?.take(160) ?: JSONObject.NULL)
                        .put("resource_id", node.viewIdResourceName ?: JSONObject.NULL)
                        .put("description", description?.take(160) ?: JSONObject.NULL)
                        .put("visible_to_user", node.isVisibleToUser).put("focusable", node.isFocusable)
                        .put("focused", node.isFocused).put("accessibility_focused", node.isAccessibilityFocused)
                        .put("bounds", Rect().also(node::getBoundsInScreen).toShortString())
                    if (diagnostic) tree.put(item)
                    if (hit) { matches.put(item); if (node.isVisibleToUser) visible = true }
                    // Keep diagnostic metadata out of the input-focus comparison.
                    if (node.isFocused) focus.put(JSONObject().put("text", text).put("description", description)
                        .put("bounds", item.getString("bounds")))
                    if (node.isAccessibilityFocused) accessibilityFocus.put(item)
                    for (child in 0 until node.childCount) {
                        if (visited + queue.size >= limit) { truncated = true; break }
                        node.getChild(child)?.let { queue.add(it to index) }
                    }
                } finally { node.recycle() }
            }
        } catch (error: Exception) {
            value.put("error", error.toString())
        } finally {
            root?.recycle()
            while (queue.isNotEmpty()) queue.removeFirst().first.recycle()
        }
        return value.put("focused_nodes", focus).put("accessibility_focused_nodes", accessibilityFocus)
            .put("first_channel_visible", visible).put("perf_001_matches", matches).put("tree", tree)
            .put("visited_nodes", visited).put("node_limit", limit).put("truncated", truncated).put("stale_nodes", stale)
    }

    private fun catalog(): JSONObject {
        val db = AppDb.get(context).openHelper.readableDatabase
        fun count(sql: String) = db.query(sql).use { check(it.moveToFirst()); it.getInt(0) }
        val repo = Repository(context)
        return JSONObject().put("channels", count("SELECT COUNT(*) FROM channel"))
            .put("programmes", count("SELECT COUNT(*) FROM programme"))
            .put("perf_001_count", count("SELECT COUNT(*) FROM channel WHERE name = 'Perf 001'"))
            .put("selected_channels", runBlocking { repo.channelCount(ChannelFilter()) })
            .put("selected_first_channel", runBlocking { repo.channelPage(ChannelFilter(), 0, 1) }.firstOrNull()?.channel?.name)
            .put("preview", repo.settings.preview)
    }

    private fun snapshot(activity: Activity, route: String, diagnostic: Boolean = false): JSONObject {
        val value = clocks()
        main {
            val decor = activity.window.decorView
            val metrics = activity.resources.displayMetrics
            val bounds = Rect().also { decor.getGlobalVisibleRect(it) }
            val insets = decor.rootWindowInsets?.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            value.put("activity", activity.javaClass.name)
                .put("resumed", ActivityLifecycleMonitorRegistry.getInstance().getLifecycleStageOf(activity) == Stage.RESUMED)
                .put("window_focus", activity.hasWindowFocus()).put("attached", decor.isAttachedToWindow)
                .put("shown", decor.isShown).put("hardware_accelerated", decor.isHardwareAccelerated)
                .put("touch_mode", decor.isInTouchMode).put("effective_tv", activity.isTv())
                .put("orientation", activity.resources.configuration.orientation)
                .put("requested_orientation", activity.requestedOrientation)
                .put("decor_px", JSONArray(listOf(decor.width, decor.height))).put("decor_bounds", bounds.toShortString())
                .put("display_metrics", JSONObject().put("width", metrics.widthPixels).put("height", metrics.heightPixels)
                    .put("density_dpi", metrics.densityDpi).put("density", metrics.density.toDouble()))
                .put("insets", insets?.let { JSONArray(listOf(it.left, it.top, it.right, it.bottom)) })
                .put("focused_view", decor.findFocus()?.javaClass?.name ?: JSONObject.NULL)
                .put("view_input_focus", decor.findFocus()?.let { JSONObject().put("class", it.javaClass.name)
                    .put("id", it.id).put("focused", it.isFocused).put("has_focus", it.hasFocus()) } ?: JSONObject.NULL)
            if (diagnostic) {
                val geometry = JSONObject(activity.intent.getStringExtra("composeGeometry") ?: "{}")
                for (name in listOf("wideRoot", "phoneRoot", "railSpace", "columns", "categories", "channelArea", "previewColumn", "Perf 001")) {
                    val node = geometry.optJSONObject(name) ?: JSONObject().put("observed", false)
                    for (key in listOf("composed", "measure_callback", "placed", "focus_callback")) if (!node.has(key)) node.put(key, false)
                    geometry.put(name, node)
                }
                value.put("compose_geometry", geometry).put("layout_branch",
                    activity.intent.getStringExtra("composeGeometryBranch") ?: JSONObject.NULL)
            }
        }
        val nodes = accessibility(diagnostic)
        value.put("accessibility", nodes).put("focused_nodes", nodes.getJSONArray("focused_nodes"))
            .put("first_channel_visible", nodes.getBoolean("first_channel_visible"))
        if (diagnostic) {
            val geometry = value.getJSONObject("compose_geometry")
            for (name in geometry.keys()) {
                val matches = JSONArray()
                val tree = nodes.getJSONArray("tree")
                for (index in 0 until tree.length()) {
                    val node = tree.getJSONObject(index)
                    if (node.optString("resource_id") == "geometry-$name") matches.put(node)
                }
                geometry.getJSONObject(name).put("accessibility_matches", matches)
            }
        }
        if (route == "web") value.put("dom", JSONObject(js(activity, "(function(){var e=document.activeElement,c=document.querySelector('.channel-open');return {id:e&&e.id,text:e&&e.textContent,viewport:[innerWidth,innerHeight],connected:!!FervoData.connected,first:!!c&&c.textContent.indexOf('Perf 001')>=0};})()")))
        return value
    }

    private fun focus(value: JSONObject, route: String) = if (route == "web")
        value.getJSONObject("dom").optString("id") else value.getJSONArray("focused_nodes").toString()

    private fun ready(value: JSONObject) = listOf("resumed", "window_focus", "attached", "shown", "hardware_accelerated", "effective_tv")
        .all(value::getBoolean) && value.getInt("orientation") == android.content.res.Configuration.ORIENTATION_PORTRAIT

    private fun prepare(report: JSONObject, diagnostic: Boolean) {
        val started = SystemClock.elapsedRealtime()
        val until = started + 120_000
        UiFixtures.seed(context, "http://127.0.0.1:8765")
        check(context.getSharedPreferences("web-settings", 0).edit().clear().commit())
        val repo = Repository(context)
        runBlocking { repo.channelPage(ChannelFilter(), 0, 1) }
        val id = repo.sources.value.primaryId!!
        val channels = (1..400).map { Channel("Perf %03d".format(it),
            "http://127.0.0.1:8765/multi.mp4?channel=$it", "Performance", key = "$id|perf-$it", number = it) }
        PlaylistStore(AppDb.get(context)).import(id, userKey = id) { batch -> channels.forEach(batch::channel) }
        val now = System.currentTimeMillis()
        val start = now - now % 86_400_000 - 86_400_000
        val epg = EpgStore(AppDb.get(context))
        channels.forEach { channel ->
            check(SystemClock.elapsedRealtime() < until) { "PREPARATION_DEADLINE" }
            epg.storeShortEpg(channel.key, (0 until 144).map {
                Programme(start + it * 1_800_000L, start + (it + 1) * 1_800_000L, "${channel.name} programme $it")
            }, now)
        }
        check(context.getSharedPreferences("settings", 0).edit().putString("seenVersion",
            context.packageManager.getPackageInfo(context.packageName, 0).versionName).commit())
        check(context.getSharedPreferences("tv-mode-override", 0).edit().putBoolean("forcedTv", true).commit())
        check(!Repository(context).settings.preview)
        val count = runBlocking { repo.channelCount(ChannelFilter()) }
        val programmes = AppDb.get(context).openHelper.readableDatabase.query("SELECT COUNT(*) FROM programme").use {
            check(it.moveToFirst()); it.getInt(0)
        }
        report.put("profile", JSONObject().put("channels", count).put("programmes", programmes).put("epg_start_ms", start)
            .put("source_id", id).put("source", "synthetic-loopback-mp4; cached only, never played")
            .put("preview", false).put("preparation_ms", SystemClock.elapsedRealtime() - started))
        if (diagnostic) report.put("catalog", catalog())
        check(count == 400 && programmes == 57600 && SystemClock.elapsedRealtime() < until) { "PROFILE_OR_PREPARATION_DEADLINE" }
    }

    @Test fun portraitComposeWeb() = capture(false)

    @Test fun diagnoseComposeAccessibility() = capture(true)

    private fun capture(diagnostic: Boolean) {
        val report = JSONObject().put("status", "STARTED").put("routes", JSONObject())
            .put("model", Build.MODEL).put("api", Build.VERSION.SDK_INT).put("device_type", "physical_phone")
            .put("mode", "phone-forced-tv").put("compose_rule_applied", false).put("pairs", if (diagnostic) 0 else 1)
            .put("diagnostic_only", diagnostic)
            .put("cache_policy", "One preparation; shared warm SQLite/ART; first Activity per client; WebView profile cleared by host; no OS/disk cache reset")
            .put("acceptance", "OPEN_THRESHOLD; native frame proxy, not final pixels/focus latency or hardware remote")
        val file = File(context.filesDir, if (diagnostic) "perf-compose-readiness.json" else "perf-native-input.json")
        val accessibilityFlags = instrumentation.uiAutomation.serviceInfo.flags
        var stage = "guard"
        try {
            requireUiTestPackage(context.packageName)
            check(BuildConfig.ENABLE_WEB_UI && Build.VERSION.SDK_INT >= 30)
            check(InstrumentationRegistry.getArguments().getString("expectedMode") == "phone-forced-tv")
            check((context.getSystemService(android.content.Context.UI_MODE_SERVICE) as android.app.UiModeManager)
                .currentModeType == android.content.res.Configuration.UI_MODE_TYPE_NORMAL)
            if (diagnostic) instrumentation.uiAutomation.serviceInfo = instrumentation.uiAutomation.serviceInfo.apply {
                flags = flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
            }
            report.put("webview", WebView.getCurrentWebViewPackage()?.let { "${it.packageName} ${it.versionName}" })
            stage = "prepare"
            file.writeText(report.put("stop_stage", stage).put("last_updated", clocks()).toString(2))
            prepare(report, diagnostic)
            file.writeText(report.put("last_updated", clocks()).toString(2))
            instrumentation.setInTouchMode(false)
            for (route in if (diagnostic) listOf("compose") else listOf("compose", "web")) {
                stage = "$route.launch"
                val result = JSONObject().put("actions", JSONArray()).put("lifecycle", JSONArray())
                report.getJSONObject("routes").put(route, result)
                val routeStarted = SystemClock.elapsedRealtime()
                val deadline = routeStarted + 60_000
                val thread = HandlerThread("native-input-$route").apply { start() }
                val frames = mutableListOf<JSONObject>()
                val count = AtomicLong()
                val drops = AtomicLong()
                var host: Activity? = null
                var scenario: ActivityScenario<Activity>? = null
                val expected = if (route == "compose") MainActivity::class.java else DesignActivity::class.java
                val listener = Window.OnFrameMetricsAvailableListener { _, metrics, lost ->
                    val frame = clocks().put("sequence", count.incrementAndGet()).put("dropped_before", lost)
                    for ((name, metric) in listOf("intended_vsync_ns" to FrameMetrics.INTENDED_VSYNC_TIMESTAMP,
                        "vsync_ns" to FrameMetrics.VSYNC_TIMESTAMP, "total_ns" to FrameMetrics.TOTAL_DURATION,
                        "unknown_delay_ns" to FrameMetrics.UNKNOWN_DELAY_DURATION, "input_ns" to FrameMetrics.INPUT_HANDLING_DURATION,
                        "animation_ns" to FrameMetrics.ANIMATION_DURATION, "layout_ns" to FrameMetrics.LAYOUT_MEASURE_DURATION,
                        "draw_ns" to FrameMetrics.DRAW_DURATION, "sync_ns" to FrameMetrics.SYNC_DURATION,
                        "command_ns" to FrameMetrics.COMMAND_ISSUE_DURATION, "swap_ns" to FrameMetrics.SWAP_BUFFERS_DURATION,
                        "first_draw" to FrameMetrics.FIRST_DRAW_FRAME)) frame.put(name, metrics.getMetric(metric))
                    drops.addAndGet(lost.toLong())
                    synchronized(frames) { frames.add(frame); if (frames.size > 512) frames.removeAt(0) }
                }
                val monitor = ActivityLifecycleMonitorRegistry.getInstance()
                var previousOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                val lifecycle = ActivityLifecycleCallback { activity, state ->
                    if (activity.packageName == context.packageName) {
                        result.getJSONArray("lifecycle").put(clocks().put("activity", activity.javaClass.name).put("stage", state.name))
                        if (state == Stage.CREATED && expected.isInstance(activity)) {
                            host = activity
                            previousOrientation = activity.requestedOrientation
                            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                            activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                            activity.window.addOnFrameMetricsAvailableListener(listener, Handler(thread.looper))
                        }
                    }
                }
                val cleanup = JSONObject()
                try {
                    main { monitor.addLifecycleCallback(lifecycle) }
                    scenario = ActivityScenario.launch(Intent(context, expected).putExtra("compose", route == "compose")
                        .putExtra("composeGeometryDiagnostic", diagnostic))
                    lateinit var activity: Activity
                    scenario.onActivity { activity = it }
                    result.put("activity", activity.javaClass.name)
                    check(activity.javaClass == expected) { "UNEXPECTED_ACTIVITY" }
                    stage = "$route.readiness"
                    val readyUntil = minOf(deadline, SystemClock.elapsedRealtime() + 20_000)
                    if (route == "web") {
                        await(readyUntil) { js(activity, "!!window.FervoData && FervoData.connected && !!document.getElementById('nav-channels')") == "true" }
                        js(activity, "document.getElementById('nav-channels').click()")
                        await(readyUntil) { js(activity, "(function(){var c=document.querySelector('.channel-open');return !!c&&c.textContent.indexOf('Perf 001')>=0;})()") == "true" }
                        js(activity, "document.querySelector('.channel-open').focus()")
                    }
                    var before = JSONObject()
                    await(readyUntil) {
                        before = snapshot(activity, route, diagnostic)
                        if (!result.has("initial_readiness")) result.put("initial_readiness", before)
                        result.put("last_readiness", before)
                        if (diagnostic) file.writeText(report.put("stop_stage", stage).put("last_updated", clocks()).toString(2))
                        check(before.getJSONObject("accessibility").isNull("error")) { "ACCESSIBILITY_READ_ERROR" }
                        ready(before) && count.get() > 0 && (if (route == "compose")
                            before.getBoolean("first_channel_visible") && before.getJSONArray("focused_nodes").length() > 0
                            else before.getJSONObject("dom").getBoolean("first") && focus(before, route).startsWith("ch-"))
                    }
                    result.put("before_input", before).put("baseline_callback_count", count.get()).put("baseline_drops", drops.get())
                    result.put("baseline_frames", synchronized(frames) { JSONArray(frames.toList()) })
                    repeat(if (diagnostic) 0 else 6) { index ->
                        stage = "$route.dpad.${index + 1}"
                        check(SystemClock.elapsedRealtime() < deadline) { "ROUTE_DEADLINE" }
                        val action = JSONObject().put("key", "DPAD_DOWN").put("before", before)
                        result.getJSONArray("actions").put(action)
                        val dispatch = clocks()
                        val dispatchNs = dispatch.getLong("nano_time")
                        action.put("dispatch", dispatch).put("callback_count_before", count.get()).put("drops_before", drops.get())
                        val at = SystemClock.uptimeMillis()
                        for (type in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) check(instrumentation.uiAutomation.injectInputEvent(
                            KeyEvent(at, SystemClock.uptimeMillis(), type, KeyEvent.KEYCODE_DPAD_DOWN, 0), true)) { "KEY_INJECTION_FAILED" }
                        action.put("dispatch_return", clocks())
                        val until = minOf(deadline, SystemClock.elapsedRealtime() + 1500)
                        var after = before
                        var frame: JSONObject? = null
                        try {
                            await(until) {
                                after = snapshot(activity, route)
                                frame = synchronized(frames) { frames.firstOrNull {
                                    it.getLong("intended_vsync_ns") >= dispatchNs && it.getLong("total_ns") > 0 && it.getLong("first_draw") == 0L
                                } }
                                ready(after) && focus(after, route) != focus(before, route) && frame != null
                            }
                        } finally {
                            action.put("after", after).put("callback_count_after", count.get()).put("drops_after", drops.get())
                                .put("focus_changed", focus(after, route) != focus(before, route)).put("frame", frame ?: JSONObject.NULL)
                        }
                        val observed = checkNotNull(frame)
                        action.put("frame_proxy_ms", (observed.getLong("intended_vsync_ns") + observed.getLong("total_ns") - dispatchNs) / 1e6)
                            .put("status", "OBSERVED")
                        before = after
                    }
                    result.put("status", "COMPLETE")
                } finally {
                    // Retain partial frames even when readiness, key injection or the first frame fails.
                    try {
                        if (diagnostic && result.has("last_readiness") && ready(result.getJSONObject("last_readiness"))) {
                            try {
                                val shot = instrumentation.uiAutomation.takeScreenshot()
                                report.put("screenshot", JSONObject().put("captured", shot != null).put("synthetic_only", true))
                                shot?.let { bitmap ->
                                    try {
                                        File(context.filesDir, "perf-compose-synthetic.png").outputStream().use {
                                            check(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
                                        }
                                    } finally { bitmap.recycle() }
                                }
                            } catch (error: Exception) {
                                report.put("screenshot", JSONObject().put("captured", false).put("error", error.toString()))
                            }
                        }
                        main {
                            host?.let {
                                it.window.removeOnFrameMetricsAvailableListener(listener)
                                it.requestedOrientation = previousOrientation
                            }
                            monitor.removeLifecycleCallback(lifecycle)
                        }
                        cleanup.put("listener_removed", true).put("orientation_restored", true)
                        scenario?.close()
                        cleanup.put("scenario_closed", true)
                    } finally {
                        thread.quitSafely(); thread.join(2000)
                        cleanup.put("handler_thread_stopped", !thread.isAlive)
                        result.put("cleanup", cleanup).put("route_ms", SystemClock.elapsedRealtime() - routeStarted)
                            .put("callback_count", count.get()).put("drops", drops.get())
                            .put("frames", synchronized(frames) { JSONArray(frames.toList()) })
                        check(!thread.isAlive) { "FRAME_THREAD_STILL_RUNNING" }
                    }
                }
                check(SystemClock.elapsedRealtime() <= deadline) { "ROUTE_DEADLINE" }
            }
            if (diagnostic) {
                report.put("status", "COMPLETE").put("comparison", "NOT_COMPARABLE")
                stage = "compose.readiness.collected"
                return
            }
            val routes = report.getJSONObject("routes")
            val a = routes.getJSONObject("compose").getJSONObject("before_input")
            val b = routes.getJSONObject("web").getJSONObject("before_input")
            val differences = JSONArray()
            for (key in listOf("decor_px", "decor_bounds", "display_metrics", "insets", "orientation", "touch_mode", "effective_tv")) {
                if (a.opt(key).toString() != b.opt(key).toString()) differences.put(key)
            }
            report.put("viewport_differences", differences).put("comparison", if (differences.length() == 0) "CONDITIONAL_N1" else "NOT_COMPARABLE")
                .put("status", "COMPLETE")
            stage = "complete"
        } catch (error: Throwable) {
            report.put("status", "PARTIAL").put("error", error.toString()).put("comparison", "NOT_COMPARABLE")
            throw error
        } finally {
            try {
                if (diagnostic) instrumentation.uiAutomation.serviceInfo = instrumentation.uiAutomation.serviceInfo.apply { flags = accessibilityFlags }
                if (Build.VERSION.SDK_INT >= 33) instrumentation.resetInTouchMode()
            }
            finally { file.writeText(report.put("stop_stage", stage).put("finished", clocks()).toString(2)) }
        }
    }
}
