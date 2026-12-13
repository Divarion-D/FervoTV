package app.iptvplayer

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Debug
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.view.FrameMetrics
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.webkit.WebView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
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
import app.iptvplayer.core.player.PlayerSession
import app.iptvplayer.web.DesignActivity
import java.io.File
import java.lang.reflect.Proxy
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestRule

/** Host runner snapshots/restores .uitest data around prepare, process-cold starts and pair. */
class PerfPairTest {
    private val compose by lazy { createEmptyComposeRule() }
    @get:Rule(order = 0) val fixture = TestRule { base, description ->
        if (description.methodName == "diagnoseFirstInput") BoundedDeviceRule().apply(base, description) else base
    }
    @get:Rule(order = 1) val clock = TestRule { base, description ->
        if (description.methodName in setOf("pair", "diagnoseFirstInput")) compose.apply(base, description) else base
    }
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)
    private fun guard() {
        requireUiTestPackage(context.packageName)
        check(BuildConfig.ENABLE_WEB_UI && Build.VERSION.SDK_INT >= 26)
        check((context.getSystemService(android.content.Context.UI_MODE_SERVICE) as android.app.UiModeManager)
            .currentModeType == android.content.res.Configuration.UI_MODE_TYPE_NORMAL) { "Expected a physical phone" }
        check(InstrumentationRegistry.getArguments().getString("expectedMode") == "phone-forced-tv")
    }

    @Test fun prepare() {
        guard()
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
        channels.forEach { channel -> epg.storeShortEpg(channel.key, (0 until 144).map {
            Programme(start + it * 1_800_000L, start + (it + 1) * 1_800_000L, "${channel.name} programme $it")
        }, now) }
        context.getSharedPreferences("settings", 0).edit().putString("seenVersion",
            context.packageManager.getPackageInfo(context.packageName, 0).versionName).commit()
        context.getSharedPreferences("tv-mode-override", 0).edit().putBoolean("forcedTv", true).commit()
        File(context.filesDir, "perf-profile.json").writeText(JSONObject().put("channels", 400)
            .put("programmes", 57600).put("start", start).put("source", "synthetic-loopback-mp4").toString())
    }

    private fun web(view: View): WebView? = if (view is WebView) view else (view as? ViewGroup)?.let { group ->
        (0 until group.childCount).firstNotNullOfOrNull { web(group.getChildAt(it)) }
    }
    private fun js(activity: Activity, code: String): String {
        val latch = CountDownLatch(1)
        var result = "null"
        main { web(activity.window.decorView)!!.evaluateJavascript(code) { result = it; latch.countDown() } }
        check(latch.await(5, TimeUnit.SECONDS)) { "Javascript callback timeout" }
        return result
    }
    private fun await(condition: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + 20000
        while (!condition()) {
            check(SystemClock.elapsedRealtime() < deadline) { "UI condition timeout" }
            Thread.sleep(20)
        }
    }
    private fun field(owner: Any, name: String): Any = owner.javaClass.getDeclaredField(name)
        .apply { isAccessible = true }.get(owner)!!
    private fun session(activity: Activity): PlayerSession = if (activity is MainActivity)
        field(activity, "currentPlayer") as PlayerSession else DesignActivity::class.java.getDeclaredMethod("getSession")
            .apply { isAccessible = true }.invoke(activity) as PlayerSession

    private fun tap(activity: Activity, route: String): Long {
        val point = if (route == "compose") compose.onNodeWithText("Perf 001").fetchSemanticsNode().boundsInRoot.center.let {
            floatArrayOf(it.x, it.y)
        } else {
            val rect = JSONArray(js(activity, "(function(){var r=document.querySelector('.channel-open').getBoundingClientRect();return [r.x+r.width/2,r.y+r.height/2,innerWidth,innerHeight]})()"))
            val host = web(activity.window.decorView)!!
            val location = IntArray(2)
            main { host.getLocationOnScreen(location) }
            floatArrayOf(location[0] + (rect.getDouble(0) * host.width / rect.getDouble(2)).toFloat(),
                location[1] + (rect.getDouble(1) * host.height / rect.getDouble(3)).toFloat())
        }
        val at = SystemClock.uptimeMillis()
        val started = System.nanoTime()
        listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP).forEach { action ->
            MotionEvent.obtain(at, SystemClock.uptimeMillis(), action, point[0], point[1], 0).also {
                it.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
                instrumentation.sendPointerSync(it); it.recycle()
            }
        }
        return started
    }

    /** One key only. Clock synchronization is an explicitly separate diagnostic control, never a timing sample. */
    @Test fun diagnoseFirstInput() {
        guard()
        check(context.isTv())
        val report = JSONObject().put("status", "STARTED").put("route", "compose")
            .put("device_type", "physical_phone").put("mode", "phone-forced-tv")
            .put("model", Build.MODEL).put("api", Build.VERSION.SDK_INT)
            .put("webview", WebView.getCurrentWebViewPackage()?.versionName)
            .put("profile", "UiFixtures: 24 channels, no EPG import, preview off, no media server")
            .put("compose_rule_applied", true).put("performance_acceptance", "NOT_MEASURED")
            .put("lifecycle", JSONArray())
        val file = File(context.filesDir, "perf-input-diagnostic.json")
        file.delete()
        val thread = HandlerThread("perf-input-diagnostic").apply { start() }
        val frames = mutableListOf<JSONObject>()
        val count = AtomicLong()
        val drops = AtomicLong()
        val dispatch = AtomicLong()
        val control = AtomicLong()
        val baselineFrame = CountDownLatch(1)
        val inputFrame = CountDownLatch(1)
        val controlFrame = CountDownLatch(1)
        var host: MainActivity? = null
        var listenerInstalled = false
        var scenario: ActivityScenario<MainActivity>? = null
        val listener = Window.OnFrameMetricsAvailableListener { _, metrics, lost ->
            val now = System.nanoTime()
            val intended = metrics.getMetric(FrameMetrics.INTENDED_VSYNC_TIMESTAMP)
            val frame = JSONObject().put("sequence", count.incrementAndGet()).put("callback_ns", now)
                .put("intended_vsync_ns", intended).put("total_ns", metrics.getMetric(FrameMetrics.TOTAL_DURATION))
                .put("input_ns", metrics.getMetric(FrameMetrics.INPUT_HANDLING_DURATION)).put("dropped_before", lost)
                .put("phase", if (control.get() > 0) "diagnostic_control" else if (dispatch.get() > 0) "input" else "baseline")
            drops.addAndGet(lost.toLong())
            synchronized(frames) { frames.add(frame); if (frames.size > 64) frames.removeAt(0) }
            baselineFrame.countDown()
            if (dispatch.get() > 0 && intended >= dispatch.get()) inputFrame.countDown()
            if (control.get() > 0 && intended >= control.get()) controlFrame.countDown()
        }
        val monitor = ActivityLifecycleMonitorRegistry.getInstance()
        val lifecycle = ActivityLifecycleCallback { activity, stage ->
            if (activity is MainActivity) {
                report.getJSONArray("lifecycle").put(JSONObject().put("stage", stage.name).put("nano_time", System.nanoTime()))
                if (stage == Stage.CREATED) {
                    host = activity
                    activity.window.addOnFrameMetricsAvailableListener(listener, Handler(thread.looper))
                    listenerInstalled = true
                }
            }
        }
        fun snapshot(): JSONObject {
            val value = JSONObject().put("nano_time", System.nanoTime()).put("uptime_ms", SystemClock.uptimeMillis())
                .put("elapsed_realtime_ns", SystemClock.elapsedRealtimeNanos())
                .put("compose_time_ms", compose.mainClock.currentTime).put("compose_auto_advance", compose.mainClock.autoAdvance)
                .put("callbacks", count.get()).put("drops", drops.get())
            main {
                host?.let { activity ->
                    val decor = activity.window.decorView
                    value.put("lifecycle", activity.lifecycle.currentState.name).put("window_focus", activity.hasWindowFocus())
                        .put("attached", decor.isAttachedToWindow).put("shown", decor.isShown)
                        .put("hardware_accelerated", decor.isHardwareAccelerated).put("touch_mode", decor.isInTouchMode)
                        .put("viewport_px", JSONArray().put(decor.width).put(decor.height))
                        .put("focused_view", decor.findFocus()?.javaClass?.name)
                }
            }
            val focused = JSONArray()
            val queue = java.util.ArrayDeque<android.view.accessibility.AccessibilityNodeInfo>()
            instrumentation.uiAutomation.rootInActiveWindow?.let(queue::add)
            var visited = 0
            var channelVisible = false
            try {
                while (queue.isNotEmpty()) {
                    val node = queue.removeFirst()
                    try {
                        check(++visited <= 2000) { "Diagnostic accessibility budget exceeded" }
                        if (!node.refresh()) continue
                        if (node.isVisibleToUser && node.text?.contains("Test MP4") == true) channelVisible = true
                        if (node.isFocused) {
                            val bounds = android.graphics.Rect().also(node::getBoundsInScreen)
                            focused.put(JSONObject().put("text", node.text?.toString())
                                .put("description", node.contentDescription?.toString()).put("bounds", bounds.toShortString()))
                        }
                        repeat(node.childCount) { node.getChild(it)?.let(queue::add) }
                    } finally { node.recycle() }
                }
            } finally { while (queue.isNotEmpty()) queue.removeFirst().recycle() }
            return value.put("focused_nodes", focused).put("first_channel_visible", channelVisible)
        }
        fun currentFrames() = synchronized(frames) { JSONArray(frames.toList()) }
        val cleanup = JSONObject().put("fixture_restore_owner", "BoundedDeviceRule after method teardown")
        try {
            main { monitor.addLifecycleCallback(lifecycle) }
            scenario = ActivityScenario.launch(Intent(context, MainActivity::class.java).putExtra("compose", true))
            // This establishes readiness outside the input interval, just as the old pair's semantics lookup did.
            compose.waitForIdle()
            check(baselineFrame.await(1500, TimeUnit.MILLISECONDS)) { "NO_BASELINE_CALLBACKS" }
            val before = snapshot()
            report.put("before_input", before).put("baseline_frames", currentFrames())
            check(before.optString("lifecycle") == "RESUMED" && before.optBoolean("window_focus") &&
                before.optBoolean("attached") && before.optBoolean("shown") && before.optBoolean("hardware_accelerated")) {
                "WINDOW_NOT_READY"
            }
            check(before.optBoolean("first_channel_visible") && before.getJSONArray("focused_nodes").length() > 0) {
                "CHANNEL_OR_KEY_FOCUS_NOT_READY"
            }
            report.put("dpad_actions", 1)
            dispatch.set(System.nanoTime())
            val at = SystemClock.uptimeMillis()
            report.put("dispatch_ns", dispatch.get())
            check(instrumentation.uiAutomation.injectInputEvent(KeyEvent(at, at, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN, 0), true))
            check(instrumentation.uiAutomation.injectInputEvent(KeyEvent(at, SystemClock.uptimeMillis(), KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_DOWN, 0), true))
            val inputCallback = inputFrame.await(1500, TimeUnit.MILLISECONDS)
            val after = snapshot()
            report.put("after_input", after).put("input_callback", inputCallback).put("input_frames", currentFrames())
            // Explicit control outside the real-clock input interval; it must never become a performance sample.
            control.set(System.nanoTime())
            report.put("control", "compose.waitForIdle outside input interval; no second DPAD or forced redraw")
            compose.waitForIdle()
            val controlCallback = controlFrame.await(1500, TimeUnit.MILLISECONDS)
            val afterControl = snapshot()
            val inputFocusChanged = before.getJSONArray("focused_nodes").toString() != after.getJSONArray("focused_nodes").toString()
            val focusChanged = before.getJSONArray("focused_nodes").toString() != afterControl.getJSONArray("focused_nodes").toString()
            val clockAdvanced = afterControl.getLong("compose_time_ms") > after.getLong("compose_time_ms")
            report.put("after_control", afterControl).put("control_callback", controlCallback).put("focus_changed", focusChanged)
                .put("input_focus_changed", inputFocusChanged)
            val stalled = !inputCallback && controlCallback && focusChanged && clockAdvanced &&
                before.getLong("compose_time_ms") == after.getLong("compose_time_ms") &&
                after.getBoolean("window_focus") && after.getLong("drops") == before.getLong("drops")
            report.put("status", when {
                stalled -> "VIRTUAL_CLOCK_STALL_CONFIRMED"
                inputCallback && inputFocusChanged -> "REAL_INPUT_FRAME_OBSERVED"
                else -> "UNRESOLVED"
            })
            check(stalled || (inputCallback && inputFocusChanged)) { "INPUT_DIAGNOSIS_UNRESOLVED" }
        } catch (error: Throwable) {
            report.put("error", error.toString())
            if (report.optString("status") == "STARTED") report.put("status", "BLOCKED")
            throw error
        } finally {
            try {
                report.put("final_state", snapshot()).put("frames", currentFrames())
            } finally {
                try {
                    main {
                        if (listenerInstalled) host?.window?.removeOnFrameMetricsAvailableListener(listener)
                        monitor.removeLifecycleCallback(lifecycle)
                    }
                    cleanup.put("listener_removed", true)
                    scenario?.close()
                    cleanup.put("scenario_closed", true)
                } finally {
                    thread.quitSafely(); thread.join(2000)
                    cleanup.put("handler_thread_stopped", !thread.isAlive)
                    report.put("cleanup", cleanup)
                    file.writeText(report.toString(2))
                    instrumentation.sendStatus(0, Bundle().apply { putString("stream", "INPUT_DIAGNOSTIC: ${report.optString("status")}\n") })
                    check(!thread.isAlive) { "Diagnostic frame thread did not stop" }
                }
            }
        }
    }

    @Test fun pair() {
        guard()
        check(context.isTv()) { "Expected the isolated forced-TV override" }
        val report = JSONObject()
        File(context.filesDir, "perf-pair.json").delete()
        instrumentation.setInTouchMode(false)
        try {
            for (route in listOf("compose", "web")) {
                val result = JSONObject()
                report.put(route, result)
                val intent = Intent(context, if (route == "compose") MainActivity::class.java else DesignActivity::class.java)
                    .putExtra("compose", route == "compose").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                ActivityScenario.launch<Activity>(intent).use { scenario ->
                    lateinit var activity: Activity
                    scenario.onActivity { activity = it; it.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
                    result.put("viewport_px", JSONArray().put(activity.resources.displayMetrics.widthPixels)
                        .put(activity.resources.displayMetrics.heightPixels))
                    if (route == "compose") compose.waitUntil(20000) {
                        compose.onAllNodesWithText("Perf 001").fetchSemanticsNodes().isNotEmpty()
                    } else {
                        await { js(activity, "FervoData.connected && !!document.getElementById('nav-channels')") == "true" }
                        js(activity, "document.getElementById('nav-channels').click()")
                        await { js(activity, "!!document.querySelector('.channel-open')") == "true" }
                    }
                    val thread = HandlerThread("perf-frames").apply { start() }
                    val durations = mutableListOf<Double>()
                    val pending = AtomicLong(0)
                    val nextFrame = AtomicLong(0)
                    val drops = AtomicLong(0)
                    val listener = Window.OnFrameMetricsAvailableListener { _, metrics, dropped ->
                        synchronized(durations) { durations.add(metrics.getMetric(FrameMetrics.TOTAL_DURATION) / 1e6) }
                        drops.addAndGet(dropped.toLong())
                        val at = metrics.getMetric(FrameMetrics.INTENDED_VSYNC_TIMESTAMP)
                        if (pending.get() > 0 && at >= pending.get()) nextFrame.compareAndSet(0,
                            at + metrics.getMetric(FrameMetrics.TOTAL_DURATION))
                    }
                    main { activity.window.addOnFrameMetricsAvailableListener(listener, Handler(thread.looper)) }
                    try {
                        val input = JSONArray()
                        repeat(6) {
                            nextFrame.set(0); pending.set(System.nanoTime())
                            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
                            await { nextFrame.get() != 0L }
                            input.put((nextFrame.get() - pending.get()) / 1e6)
                            pending.set(0)
                        }
                        result.put("input_frame_ms", input)
                        // Return to the top without changing the source or data between routes.
                        if (route == "compose") compose.onAllNodes(hasScrollAction() and hasAnyDescendant(hasText("Perf", substring = true)))
                            .onFirst().performScrollToNode(hasText("Perf 001"))
                        else js(activity, "document.getElementById('channel-scroller').scrollTop=0")
                        val first = AtomicLong(0)
                        lateinit var player: PlayerSession
                        main {
                            player = session(activity)
                            val engine = PlayerSession::class.java.getDeclaredMethod("getEngine").apply { isAccessible = true }.invoke(player)
                            val exo = field(engine, "exo")
                            val type = Class.forName("androidx.media3.common.Player\$Listener")
                            val observer = Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { proxy, method, args ->
                                when (method.name) {
                                    "onRenderedFirstFrame" -> { first.compareAndSet(0, System.nanoTime()); null }
                                    "hashCode" -> System.identityHashCode(proxy)
                                    "equals" -> proxy === args?.firstOrNull()
                                    else -> null
                                }
                            }
                            Class.forName("androidx.media3.common.Player").getMethod("addListener", type).invoke(exo, observer)
                        }
                        val started = tap(activity, route)
                        await { first.get() > 0 }
                        result.put("first_frame_ms", JSONArray().put((first.get() - started) / 1e6))
                        main { player.close() }
                        if (route == "compose") {
                            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
                            compose.onNodeWithContentDescription(context.getString(R.string.section_guide)).performClick()
                            compose.waitForIdle()
                        } else {
                            js(activity, "window.fervoBack();document.getElementById('nav-guide').click()")
                            await { js(activity, "!!document.getElementById('guide-scroll') && document.querySelectorAll('.guide-row').length>0") == "true" }
                        }
                        fun visible(): String = if (route == "web") js(activity, "document.getElementById('guide-scroll').scrollTop") else
                            compose.onAllNodes(hasText("Perf", substring = true)).fetchSemanticsNodes().filter {
                                it.boundsInRoot.top >= 0 && it.boundsInRoot.bottom <= activity.window.decorView.height
                            }.joinToString { it.config[SemanticsProperties.Text].toString() }
                        val before = visible()
                        synchronized(durations) { durations.clear() }
                        repeat(6) {
                            val decor = activity.window.decorView
                            val at = SystemClock.uptimeMillis()
                            for (step in 0..12) {
                                val action = if (step == 0) MotionEvent.ACTION_DOWN else if (step == 12) MotionEvent.ACTION_UP else MotionEvent.ACTION_MOVE
                                MotionEvent.obtain(at, SystemClock.uptimeMillis(), action, decor.width * .75f,
                                    decor.height * (.8f - .04f * step), 0).also {
                                    it.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
                                    instrumentation.sendPointerSync(it); it.recycle()
                                }
                                Thread.sleep(12)
                            }
                            Thread.sleep(200)
                        }
                        check(before != visible()) { "EPG scroll did not change visible rows/scrollTop" }
                        val frames = synchronized(durations) { durations.toList() }
                        check(frames.isNotEmpty() && frames.all { it > 0 })
                        result.put("epg_frame_ms", JSONArray(frames)).put("epg_swipes", 6)
                            .put("epg_before", before).put("epg_after", visible()).put("dropped_callbacks", drops.get())
                        val memory = JSONArray()
                        repeat(3) { val info = Debug.MemoryInfo(); Debug.getMemoryInfo(info); memory.put(info.totalPss); Thread.sleep(200) }
                        result.put("app_pss_kib", memory)
                    } finally {
                        main { activity.window.removeOnFrameMetricsAvailableListener(listener) }
                        thread.quitSafely(); thread.join(2000); check(!thread.isAlive)
                    }
                }
            }
        } finally {
            File(context.filesDir, "perf-pair.json").writeText(report.toString(2))
            if (Build.VERSION.SDK_INT >= 33) instrumentation.resetInTouchMode()
        }
    }
}
