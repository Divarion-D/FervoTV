package app.iptvplayer

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.Debug
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Process
import android.os.StatFs
import android.os.SystemClock
import android.os.Trace
import android.view.FrameMetrics
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.iptvplayer.core.Repository
import app.iptvplayer.core.db.AppDb
import app.iptvplayer.core.db.ChannelFilter
import app.iptvplayer.core.db.EpgStore
import app.iptvplayer.core.db.LibraryStore
import app.iptvplayer.core.db.PlaylistStore
import app.iptvplayer.core.db.VodFilter
import app.iptvplayer.core.epg.unpacked
import app.iptvplayer.core.model.Settings
import app.iptvplayer.core.model.Source
import app.iptvplayer.core.model.VodKind
import app.iptvplayer.core.player.PlayerSession
import app.iptvplayer.core.source.cacheKey
import app.iptvplayer.core.source.userKey
import app.iptvplayer.core.source.m3u.parseM3uEntries
import app.iptvplayer.ui.AppTheme
import app.iptvplayer.ui.LibraryScreen
import app.iptvplayer.ui.LiveScreen
import java.io.File
import java.io.FilterInputStream
import java.io.InputStream
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.json.JSONArray
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * One method per invocation. Push one generated input with run-as into
 * files/catalog-performance/input. Pass -e catalogRunId <unique-id> and
 * -e expectedMode phone|phone-forced-tv; small -> medium -> large, or small -> xmltv.
 * External supervisor must own the serial lock and TERM/KILL after 300/600 seconds.
 * Measures production LibraryScreen / XMLTV LiveScreen with an isolated DB, no playback/network.
 * catalogDiagnostics=true adds per-frame/phase data and sampling only for small/phone; it adds measurement overhead.
 */
@RunWith(AndroidJUnit4::class)
class CatalogPerformanceUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private val mib = 1024L * 1024

    @Test fun small() = measure("small", 100, 150, 240)
    @Test fun medium() = measure("medium", 1000, 1500, 240)
    @Test fun large() = measure("large", 100000, 150000, 540)
    @Test fun xmltv() = measure("epg", 400, 0, 540)

    private fun measure(stage: String, channels: Int, movies: Int, seconds: Int) {
        requireUiTestPackage(context.packageName)
        check(instrumentation.context.packageName == "$UI_TEST_PACKAGE.test")
        check(Build.VERSION.SDK_INT >= 24) { "BLOCKED: FrameMetrics requires API 24" }
        val args = InstrumentationRegistry.getArguments()
        val mode = args.getString("expectedMode")
        check(mode in setOf("phone", "phone-forced-tv")) { "Explicit phone mode required" }
        val diagnostics = args.getString("catalogDiagnostics") == "true"
        check(!diagnostics || (stage == "small" && mode == "phone" && Build.VERSION.SDK_INT >= 26)) {
            "Diagnostics require small/phone and API 26 timestamps"
        }
        val runId = args.getString("catalogRunId").orEmpty()
        check(runId.matches(Regex("[A-Za-z0-9_-]{1,80}"))) { "Unique catalogRunId required" }
        val directory = File(context.filesDir, "catalog-performance").apply { mkdirs() }
        val input = File(directory, "input")
        val report = JSONObject().put("stage", stage).put("run_id", runId).put("mode", mode)
            .put("api", Build.VERSION.SDK_INT).put("device", Build.MODEL)
        val perFrame = JSONArray()
        val phases = JSONArray()
        val methodTrace = File(directory, "$stage-methods.trace")
        var sampling = false
        fun <T> tracePhase(name: String, block: () -> T): T {
            if (!diagnostics) return block()
            fun mark(event: String) {
                phases.put(JSONObject().put("phase", name).put("event", event)
                    .put("elapsed_realtime_ns", SystemClock.elapsedRealtimeNanos()).put("uptime_ns", System.nanoTime())
                    .put("thread", Thread.currentThread().name).put("tid", Process.myTid())
                    .put("is_main", Looper.myLooper() == Looper.getMainLooper()))
            }
            Trace.beginSection("F21.$name")
            try {
                mark("begin")
                return block()
            } finally {
                mark("end")
                Trace.endSection()
            }
        }
        fun stopSampling() {
            if (sampling) tracePhase("sampling_stop") { Debug.stopMethodTracing(); sampling = false }
        }
        val metricFields = listOf(
            "intended_vsync_ns" to FrameMetrics.INTENDED_VSYNC_TIMESTAMP,
            "vsync_ns" to FrameMetrics.VSYNC_TIMESTAMP,
            "first_draw" to FrameMetrics.FIRST_DRAW_FRAME,
            "total_ns" to FrameMetrics.TOTAL_DURATION,
            "unknown_delay_ns" to FrameMetrics.UNKNOWN_DELAY_DURATION,
            "input_ns" to FrameMetrics.INPUT_HANDLING_DURATION,
            "animation_ns" to FrameMetrics.ANIMATION_DURATION,
            "layout_measure_ns" to FrameMetrics.LAYOUT_MEASURE_DURATION,
            "draw_ns" to FrameMetrics.DRAW_DURATION,
            "sync_ns" to FrameMetrics.SYNC_DURATION,
            "command_issue_ns" to FrameMetrics.COMMAND_ISSUE_DURATION,
            "swap_buffers_ns" to FrameMetrics.SWAP_BUFFERS_DURATION,
        )
        val dbName = "catalog-performance.db"
        val dbFile = context.getDatabasePath(dbName)
        val dbCap = if (stage == "epg") 768 * mib else 512 * mib
        val started = SystemClock.elapsedRealtime()
        val deadline = started + seconds * 1000L
        var db: AppDb? = null
        val player = PlayerSession { error("Benchmark must not start playback") }
        val screenReady = AtomicBoolean()
        val screenFrames = AtomicLong()
        val frames = AtomicLong()
        val maxFrame = AtomicLong()
        val slowFrames = AtomicLong()
        val dropped = AtomicLong()
        val frameThread = HandlerThread("catalog-frames").apply { start() }
        val listener = Window.OnFrameMetricsAvailableListener { _, metrics, drop ->
            val ns = metrics.getMetric(FrameMetrics.TOTAL_DURATION)
            val sequence = frames.incrementAndGet()
            if (screenReady.get()) screenFrames.incrementAndGet()
            maxFrame.updateAndGet { maxOf(it, ns) }
            if (ns > 100_000_000) slowFrames.incrementAndGet()
            dropped.addAndGet(drop.toLong())
            if (diagnostics) {
                val frame = JSONObject().put("sequence", sequence).put("dropped_before", drop)
                    .put("callback_elapsed_realtime_ns", SystemClock.elapsedRealtimeNanos())
                    .put("callback_uptime_ns", System.nanoTime()).put("callback_tid", Process.myTid())
                metricFields.forEach { (name, metric) -> frame.put(name, metrics.getMetric(metric)) }
                perFrame.put(frame)
            }
        }
        fun databaseBytes() = listOf("", "-wal", "-shm", "-journal").sumOf { File(dbFile.path + it).length() }
        var nextResourceCheck = 0L
        var peakHeap = 0L
        fun guard() {
            check(!Thread.currentThread().isInterrupted && SystemClock.elapsedRealtime() < deadline) { "BLOCKED: deadline" }
            val now = SystemClock.elapsedRealtime()
            if (now < nextResourceCheck) return
            nextResourceCheck = now + 250
            val runtime = Runtime.getRuntime()
            peakHeap = maxOf(peakHeap, runtime.totalMemory() - runtime.freeMemory())
            val memory = ActivityManager.MemoryInfo()
            (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(memory)
            check(!memory.lowMemory && memory.availMem >= 256 * mib) { "BLOCKED: free RAM" }
            check(StatFs(context.filesDir.path).availableBytes >= 256 * mib) { "BLOCKED: free storage" }
            check(databaseBytes() <= dbCap - 8 * mib) { "BLOCKED: database budget" }
        }
        fun timed(label: String, block: () -> Unit): Double {
            guard()
            val start = SystemClock.elapsedRealtimeNanos()
            try {
                tracePhase(label, block)
            } finally {
                report.put(label, (SystemClock.elapsedRealtimeNanos() - start) / 1_000_000.0)
            }
            guard()
            return report.getDouble(label)
        }
        var listenerInstalled = false
        try {
            if (stage == "small") listOf("small", "medium", "large", "epg").forEach { File(directory, "$it.pass").delete() }
            else {
                val previous = if (stage == "large") "medium" else "small"
                check(File(directory, "$previous.pass").takeIf { it.isFile }?.readText() == "$runId:$mode") {
                    "BLOCKED: $previous must PASS first in this run and mode"
                }
            }
            check(input.isFile && input.length() in 1..320_000_000L) { "BLOCKED: input size" }
            report.put("stored_bytes", input.length()).put("database_cap_bytes", dbCap)
            val memory = ActivityManager.MemoryInfo()
            (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(memory)
            report.put("preflight_available_ram_bytes", memory.availMem)
                .put("preflight_storage_bytes", StatFs(context.filesDir.path).availableBytes)
            check(StatFs(context.filesDir.path).availableBytes >= dbCap * 2 + 256 * mib) { "BLOCKED: storage reserve" }
            guard()
            check(!dbFile.exists()) { "BLOCKED: stale benchmark DB; collect it before removal" }
            val database = Room.databaseBuilder(context, AppDb::class.java, dbName).build()
            db = database
            val sql = database.openHelper.writableDatabase
            val pageSize = sql.query("PRAGMA page_size").use { it.moveToFirst(); it.getLong(0) }
            // Reserve the other half for WAL and abort before the last 8 MiB of total budget.
            val maxPages = dbCap / 2 / pageSize
            sql.query("PRAGMA max_page_count=$maxPages").use {
                check(it.moveToFirst() && it.getLong(0) <= maxPages) { "Cannot enforce database limit" }
            }
            val repo = Repository(context, database)
            val source = Source.M3u("http://127.0.0.1/catalog-performance.m3u")
            val key = source.cacheKey()
            val playlist = PlaylistStore(database)
            val library = LibraryStore(database)
            var loaded by mutableStateOf(false)
            withUiModeOverride(context, mode) {
                val rawTv = (context.getSystemService(Context.UI_MODE_SERVICE) as android.app.UiModeManager)
                    .currentModeType == android.content.res.Configuration.UI_MODE_TYPE_TELEVISION
                requireUiDeviceMode(mode, rawTv,
                    context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK), context.isTv())
                report.put("raw_tv", rawTv)
                compose.setContent { AppTheme {
                    if (!loaded) CircularProgressIndicator()
                    else if (stage == "epg") LiveScreen(repo, source, player,
                        Settings(preview = false), false, null, {}, guide = true)
                    else LibraryScreen(repo, source, player, Settings(), false, null, VodKind.MOVIE,
                        setOf(VodKind.MOVIE), {}, {})
                } }
                compose.runOnUiThread {
                    tracePhase("listener_register") {
                        compose.activity.window.addOnFrameMetricsAvailableListener(listener, Handler(frameThread.looper))
                        listenerInstalled = true
                    }
                }
                var unpackedBytes = 0L
                fun bounded(stream: InputStream) = object : FilterInputStream(stream) {
                    override fun read(): Int {
                        val value = super.read()
                        if (value >= 0) { unpackedBytes++; checkBudget() }
                        return value
                    }
                    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                        val n = `in`.read(buffer, offset, length)
                        if (n > 0) { unpackedBytes += n; checkBudget() }
                        return n
                    }
                    private fun checkBudget() {
                        check(unpackedBytes <= 320_000_000) { "BLOCKED: unpacked byte budget" }
                        guard()
                    }
                }
                timed("import_ms") {
                    if (stage == "epg") {
                        playlist.import(key) { out -> repeat(400) { i ->
                            out.channel(app.iptvplayer.core.model.Channel("live $i", "http://127.0.0.1/$i", "Group", tvgId = "ch$i"))
                        } }
                        val epg = EpgStore(database)
                        val id = epg.addSource("http://127.0.0.1/catalog.xml.gz").id
                        unpacked(input.inputStream()).use { xml ->
                            bounded(xml).use { stream ->
                                val result = epg.import(id, stream, days = 7, tick = ::guard)
                                report.put("programmes", result.programmes).put("matched", result.matched)
                                check(!result.damaged && result.programmes > 0 && result.matched == 400)
                            }
                        }
                        check(unpackedBytes in 300_000_000..300_008_192L) { "Wrong XMLTV target size" }
                    } else {
                        var entries = 0
                        val count = playlist.import(key, userKey = source.userKey()) { live ->
                            val result = library.import(key, source.userKey()) { vod ->
                                bounded(input.inputStream()).bufferedReader().use { reader ->
                                    parseM3uEntries(reader, source.url) { entry ->
                                        if (++entries % 128 == 0) guard()
                                        if (entry.type == "movie") vod.m3u(entry.channel, VodKind.MOVIE)
                                        else live.channel(entry.channel)
                                    }
                                }
                            }
                            check(result.movies == movies)
                        }
                        check(count == channels)
                    }
                }
                report.put("unpacked_bytes", unpackedBytes)
                val channelSearch = timed("live_search_ms") {
                    check(runBlocking { playlist.first(ChannelFilter(key, search = "live 42"), 60) }.isNotEmpty())
                }
                check(channelSearch < 200) { "Search must stay <200ms" }
                if (movies > 0) {
                    timed("first_page_ms") { check(runBlocking { library.first(VodFilter(key, VodKind.MOVIE), 60) }.size == 60) }
                    val search = timed("vod_search_ms") {
                        check(runBlocking { library.first(VodFilter(key, VodKind.MOVIE, search = "needle1"), 60) }.isNotEmpty())
                    }
                    check(search < 200) { "Search must stay <200ms" }
                }
                if (diagnostics) tracePhase("sampling_start") {
                    check(!methodTrace.exists()) { "BLOCKED: stale private method trace" }
                    Debug.startMethodTracingSampling(methodTrace.absolutePath, 16 * 1024 * 1024, 1000)
                    sampling = true
                }
                try {
                    timed("first_screen_ms") {
                        compose.runOnUiThread { loaded = true }
                        val title = if (stage == "epg") "live 0" else "movie 0"
                        compose.waitUntil(10_000) {
                            compose.onAllNodes(hasText(title, substring = true)).fetchSemanticsNodes().isNotEmpty()
                        }
                        compose.onAllNodes(hasText(title, substring = true)).onFirst().assertIsDisplayed()
                    }
                    if (stage == "epg") {
                        if (mode == "phone") {
                            // Canvas cells have no text semantics; long press opens the hit programme without playback.
                            val channel = compose.onNode(hasText("live 0") and hasClickAction()).fetchSemanticsNode().boundsInRoot
                            val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
                            compose.onRoot().performTouchInput {
                                longClick(Offset((channel.right + root.right) / 2 - root.left, channel.center.y - root.top))
                            }
                        }
                        val programme = SemanticsMatcher("imported programme title") { node ->
                            node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { Regex("Show [0-9]+").matches(it.text) }
                        }
                        compose.waitUntil(10_000) { compose.onAllNodes(programme).fetchSemanticsNodes().isNotEmpty() }
                        compose.onAllNodes(programme).onFirst().assertIsDisplayed()
                        report.put("visible_programme_title", compose.onAllNodes(programme).onFirst()
                            .fetchSemanticsNode().config[SemanticsProperties.Text].first().text)
                    }
                    compose.waitForIdle()
                    compose.runOnUiThread {
                        screenReady.set(true)
                        compose.activity.window.decorView.invalidate()
                    }
                    compose.waitUntil(5_000) { screenFrames.get() > 0 }
                    if (movies > 0) {
                        timed("deep_page_ui_ms") {
                            val scroll = SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex)
                            compose.onAllNodes(scroll).onLast().performScrollToIndex(movies - 10)
                            compose.waitUntil(10_000) {
                                compose.onAllNodes(hasText("movie ${movies - 10}", substring = true)).fetchSemanticsNodes().isNotEmpty()
                            }
                        }
                    }
                    compose.waitForIdle()
                } finally {
                    stopSampling()
                }
            }
            compose.runOnUiThread { tracePhase("listener_unregister") {
                compose.activity.window.removeOnFrameMetricsAvailableListener(listener)
            } }
            listenerInstalled = false
            frameThread.quitSafely()
            frameThread.join(5000)
            check(!frameThread.isAlive) { "Frame listener did not stop" }
            check(frames.get() > 0 && screenFrames.get() > 0 && dropped.get() == 0L) { "Missing frame evidence" }
            check(slowFrames.get() == 0L) { "Frames exceeded original 100ms criterion; attribution requires review" }
            report.put("status", "PASS")
        } catch (failure: Throwable) {
            report.put("status", "BLOCKED_OR_FAIL").put("error", failure.toString())
            listOf("small", "medium", "large", "epg").forEach { File(directory, "$it.pass").delete() }
            throw failure
        } finally {
            val cleanupErrors = mutableListOf<String>()
            fun cleanup(label: String, block: () -> Unit) {
                try { block() } catch (failure: Throwable) { cleanupErrors += "$label: $failure" }
            }
            cleanup("sampling") { stopSampling() }
            cleanup("frames") {
                if (listenerInstalled) compose.runOnUiThread { tracePhase("listener_unregister") {
                    compose.activity.window.removeOnFrameMetricsAvailableListener(listener)
                } }
                frameThread.quitSafely()
                frameThread.join(5000)
                check(!frameThread.isAlive) { "Frame listener did not stop" }
            }
            cleanup("composition") {
                compose.runOnUiThread { compose.activity.setContent {} }
                compose.waitForIdle()
            }
            cleanup("player") { player.release() }
            report.put("frames", frames.get()).put("post_import_screen_frames", screenFrames.get()).put("max_frame_ms", maxFrame.get() / 1_000_000.0)
                .put("frames_over_100ms", slowFrames.get()).put("dropped_frame_reports", dropped.get())
                .put("database_bytes", databaseBytes())
            cleanup("database") { db?.close() }
            cleanup("database files") {
                if (db != null) check(context.deleteDatabase(dbName)) { "Benchmark DB cleanup failed" }
            }
            cleanup("input") { check(!input.exists() || input.delete()) { "Input cleanup failed" } }
            if (cleanupErrors.isNotEmpty()) {
                report.put("status", "BLOCKED_OR_FAIL").put("cleanup_errors", cleanupErrors.joinToString("; "))
                listOf("small", "medium", "large", "epg").forEach { File(directory, "$it.pass").delete() }
            }
            report.put("cleanup", if (cleanupErrors.isEmpty()) "done" else "failed")
                .put("elapsed_ms", SystemClock.elapsedRealtime() - started).put("peak_sampled_java_heap_bytes", peakHeap)
            if (diagnostics) report.put("diagnostics", JSONObject().put("frames", perFrame).put("phases", phases)
                .put("method_trace_file", methodTrace.name).put("method_trace_bytes", methodTrace.length())
                .put("sampling_interval_us", 1000).put("sampling_buffer_bytes", 16 * 1024 * 1024)
                .put("sampling_stopped", !sampling))
            File(directory, "$stage.json").writeText(report.toString(2))
            instrumentation.sendStatus(0, Bundle().apply { putString("catalog_metrics", report.toString()) })
            check(cleanupErrors.isEmpty()) { cleanupErrors.joinToString("; ") }
            if (report.optString("status") == "PASS") File(directory, "$stage.pass").writeText("$runId:$mode")
        }
    }
}
