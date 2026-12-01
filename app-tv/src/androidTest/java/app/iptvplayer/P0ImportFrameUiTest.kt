package app.iptvplayer

import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.os.Debug
import android.view.FrameMetrics
import android.view.Window
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.InputDevice
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.iptvplayer.core.Repository
import app.iptvplayer.core.db.ChannelFilter
import app.iptvplayer.core.model.Source
import app.iptvplayer.core.source.cacheKey
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

/** Real MainActivity/Choreographer; no Compose test clock in the measured interval. */
@RunWith(AndroidJUnit4::class)
class P0ImportFrameUiTest {
    @get:Rule val fixture = BoundedDeviceRule()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext

    private fun nodes(text: String): List<AccessibilityNodeInfo> {
        val queue = java.util.ArrayDeque<AccessibilityNodeInfo>()
        instrumentation.uiAutomation.rootInActiveWindow?.let(queue::add)
        val found = mutableListOf<AccessibilityNodeInfo>()
        var visited = 0
        while (queue.isNotEmpty()) {
            check(++visited <= 2_000) { "Accessibility tree exceeded test budget" }
            val node = queue.removeFirst()
            if (!node.refresh()) continue
            if (node.text?.contains(text) == true || node.contentDescription?.contains(text) == true) found += node
            repeat(node.childCount) { node.getChild(it)?.let(queue::add) }
        }
        return found
    }

    private fun action(id: Int): AccessibilityNodeInfo {
        val text = context.getString(id)
        val until = SystemClock.elapsedRealtime() + 10_000
        while (SystemClock.elapsedRealtime() < until) {
            for (node in nodes(text)) {
                var current: AccessibilityNodeInfo? = node
                repeat(6) {
                    val candidate = current
                    if (candidate?.isVisibleToUser == true && candidate.isClickable) return candidate
                    current = candidate?.parent
                }
            }
            SystemClock.sleep(100)
        }
        error("Visible action not found: $text")
    }

    private fun click(id: Int) { check(action(id).performAction(AccessibilityNodeInfo.ACTION_CLICK)) }

    @Test fun import100kKeepsRealActivityFramesBelow100ms() {
        check(!fixture.tv && android.os.Build.VERSION.SDK_INT >= 24)
        val large = AtomicBoolean()
        val failure = AtomicReference<Throwable>()
        val server = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val worker = thread(name = "p0-streamed-playlist") {
            try {
                while (!server.isClosed) server.accept().use { socket ->
                    socket.soTimeout = 2_000
                    val input = socket.getInputStream().bufferedReader()
                    while (!input.readLine().isNullOrEmpty()) { /* request headers */ }
                    val count = if (large.get()) 100_000 else 80
                    socket.getOutputStream().bufferedWriter().use { out ->
                        out.write("HTTP/1.0 200 OK\r\nContent-Type: application/vnd.apple.mpegurl\r\nConnection: close\r\n\r\n#EXTM3U\n")
                        repeat(count) { i ->
                            out.write("#EXTINF:-1 group-title=\"Synthetic\",Channel $i\nhttp://127.0.0.1/channel/$i\n")
                        }
                    }
                }
            } catch (e: Throwable) { if (!server.isClosed) failure.set(e) }
        }
        val repo = Repository(context)
        val source = Source.M3u("http://127.0.0.1:${server.localPort}/playlist.m3u")
        val frameThread = HandlerThread("p0-real-frames").apply { start() }
        val frames = AtomicLong()
        val slow = AtomicLong()
        val max = AtomicLong()
        val dropped = AtomicLong()
        val measuring = AtomicBoolean()
        val browsing = AtomicBoolean()
        val sampleCount = AtomicLong()
        val slowSamples = LongArray(128 * 12)
        val listener = Window.OnFrameMetricsAvailableListener { _, metrics, lost ->
            if (measuring.get()) {
                val ns = metrics.getMetric(FrameMetrics.TOTAL_DURATION)
                frames.incrementAndGet()
                max.updateAndGet { maxOf(it, ns) }
                if (ns > 100_000_000) {
                    slow.incrementAndGet()
                    val slot = sampleCount.getAndIncrement().toInt()
                    if (slot < 128) {
                        val base = slot * 12
                        slowSamples[base] = System.nanoTime()
                        for ((index, metric) in listOf(FrameMetrics.INTENDED_VSYNC_TIMESTAMP, FrameMetrics.TOTAL_DURATION,
                            FrameMetrics.UNKNOWN_DELAY_DURATION, FrameMetrics.LAYOUT_MEASURE_DURATION, FrameMetrics.DRAW_DURATION,
                            FrameMetrics.ANIMATION_DURATION, FrameMetrics.INPUT_HANDLING_DURATION, FrameMetrics.SYNC_DURATION,
                            FrameMetrics.COMMAND_ISSUE_DURATION, FrameMetrics.SWAP_BUFFERS_DURATION).withIndex()) {
                            slowSamples[base + index + 1] = metrics.getMetric(metric)
                        }
                        slowSamples[base + 11] = if (browsing.get()) 1 else 0
                    }
                }
                dropped.addAndGet(lost.toLong())
            }
        }
        var window: Window? = null
        var scenario: ActivityScenario<MainActivity>? = null
        val report = JSONObject().put("api", android.os.Build.VERSION.SDK_INT)
            .put("device", android.os.Build.MODEL).put("channels", 100_000)
        try {
            runBlocking { repo.load(source) }
            repo.source = source
            scenario = ActivityScenario.launch(MainActivity::class.java)
            val readyDeadline = SystemClock.elapsedRealtime() + 10_000
            while (nodes("Channel 0").none { it.isVisibleToUser }) {
                check(SystemClock.elapsedRealtime() < readyDeadline) { "Initial playlist did not appear" }
                SystemClock.sleep(100)
            }
            click(R.string.section_more)
            click(R.string.section_settings)
            click(R.string.settings_playlist)
            instrumentation.waitForIdleSync()
            scenario.onActivity {
                window = it.window
                it.window.addOnFrameMetricsAvailableListener(listener, Handler(frameThread.looper))
            }
            large.set(true)
            val refresh = action(R.string.settings_refresh_now)
            val start = SystemClock.elapsedRealtime()
            report.put("measure_start_ns", System.nanoTime()).put("gc_before", JSONObject(Debug.getRuntimeStats()))
            measuring.set(true)
            check(refresh.performAction(AccessibilityNodeInfo.ACTION_CLICK))
            val deadline = start + 120_000
            var count = 80
            while (count != 100_000 && SystemClock.elapsedRealtime() < deadline) {
                failure.get()?.let { throw AssertionError("Synthetic server failed", it) }
                SystemClock.sleep(100)
                count = runBlocking { repo.channelCount(ChannelFilter(source.cacheKey())) }
            }
            // Include the completion UI, without driving layout through Compose's test clock.
            instrumentation.waitForIdleSync()
            SystemClock.sleep(250)
            measuring.set(false)
            report.put("import_ms", SystemClock.elapsedRealtime() - start).put("actual_channels", count)
                .put("gc_after", JSONObject(Debug.getRuntimeStats()))
                .put("import_frames", frames.get()).put("import_max_frame_ms", max.get() / 1_000_000.0)
                .put("import_slow_frames", slow.get()).put("import_dropped", dropped.get())
            assertEquals(100_000, count)
            assertTrue("No measured frames", frames.get() > 0)
            assertEquals("Frame callbacks lost", 0L, dropped.get())
            val importSlow = slow.get()
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            click(R.string.section_live)
            val visibleDeadline = SystemClock.elapsedRealtime() + 10_000
            while (nodes("Channel 0").none { it.isVisibleToUser }) {
                check(SystemClock.elapsedRealtime() < visibleDeadline) { "Imported list did not appear" }
                SystemClock.sleep(100)
            }
            instrumentation.waitForIdleSync()
            val scroll = nodes("Channel 0").asSequence()
                .flatMap { node -> generateSequence(node) { it.parent }.take(12) }
                .firstOrNull { it.isScrollable } ?: error("Imported channel list is not scrollable")
            val bounds = Rect().also(scroll::getBoundsInScreen)
            check(bounds.width() > 0 && bounds.height() > 0)
            fun visibleRows(): Set<String> = nodes("Channel ").filter { node ->
                val row = Rect().also(node::getBoundsInScreen)
                node.isVisibleToUser && Rect.intersects(bounds, row)
            }.flatMap { node -> Regex("Channel \\d+").findAll(node.text?.toString().orEmpty()).map { it.value }.toList() }.toSet()
            val beforeRows = visibleRows()
            check(beforeRows.isNotEmpty())
            report.put("scroll_bounds", org.json.JSONArray(listOf(bounds.left, bounds.top, bounds.right, bounds.bottom)))
            val pointers = arrayOf(MotionEvent.PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_FINGER })
            val coordinates = arrayOf(MotionEvent.PointerCoords().apply { pressure = 1f; size = 1f })
            frames.set(0); slow.set(0); max.set(0); dropped.set(0)
            browsing.set(true)
            measuring.set(true)
            repeat(6) {
                val down = SystemClock.uptimeMillis()
                for (step in 0..12) {
                    val action = when (step) { 0 -> MotionEvent.ACTION_DOWN; 12 -> MotionEvent.ACTION_UP; else -> MotionEvent.ACTION_MOVE }
                    coordinates[0].x = bounds.centerX().toFloat()
                    coordinates[0].y = bounds.top + bounds.height() * (.75f - .4f * step / 12f)
                    val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, 1, pointers, coordinates,
                        0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0)
                    try { check(instrumentation.uiAutomation.injectInputEvent(event, true)) }
                    finally { event.recycle() }
                    SystemClock.sleep(25)
                }
                SystemClock.sleep(100)
            }
            instrumentation.waitForIdleSync()
            SystemClock.sleep(250)
            measuring.set(false)
            report.put("browse_frames", frames.get()).put("browse_max_frame_ms", max.get() / 1_000_000.0)
                .put("browse_slow_frames", slow.get()).put("browse_dropped", dropped.get())
            val afterRows = visibleRows()
            report.put("visible_before", org.json.JSONArray(beforeRows.toList())).put("visible_after", org.json.JSONArray(afterRows.toList()))
            if (afterRows == beforeRows) runCatching {
                context.getExternalFilesDir(null)?.let { dir ->
                    instrumentation.uiAutomation.takeScreenshot()?.let { bitmap ->
                        try {
                            val file = File(dir, "p0-scroll-failure.png")
                            file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                            report.put("screenshot", file.absolutePath)
                        } finally { bitmap.recycle() }
                    }
                }
            }.onFailure { report.put("screenshot_error", it.javaClass.simpleName) }
            assertTrue("No browsing frames", frames.get() > 0)
            assertEquals("Browsing frames lost", 0L, dropped.get())
            assertEquals("100k list scrolling has frames >100 ms", 0L, slow.get())
            assertTrue("Swipes did not move the list", afterRows.isNotEmpty() && afterRows != beforeRows)
            assertEquals("Import caused frames >100 ms; see p0-import-frames.json", 0L, importSlow)
        } finally {
            measuring.set(false)
            scenario?.onActivity { window?.removeOnFrameMetricsAvailableListener(listener) }
            scenario?.close()
            frameThread.quitSafely()
            frameThread.join(3_000)
            server.close()
            worker.join(3_000)
            report.put("frames", frames.get()).put("max_frame_ms", max.get() / 1_000_000.0)
                .put("slow_frames", slow.get()).put("dropped", dropped.get())
            val samples = org.json.JSONArray()
            for (i in 0 until minOf(sampleCount.get().toInt(), 128)) {
                val sample = org.json.JSONArray()
                repeat(12) { sample.put(slowSamples[i * 12 + it]) }
                samples.put(sample)
            }
            report.put("slow_samples", samples).put("slow_sample_fields", "callback_ns,intended_vsync_ns,total_ns,unknown_ns,layout_ns,draw_ns,animation_ns,input_ns,sync_ns,command_ns,swap_ns,browsing")
            File(context.filesDir, "p0-import-frames.json").writeText(report.toString(2))
            instrumentation.sendStatus(0, android.os.Bundle().apply { putString("p0_frames", report.toString()) })
            check(!worker.isAlive && !frameThread.isAlive) { "Frame/server worker did not stop" }
        }
    }
}
