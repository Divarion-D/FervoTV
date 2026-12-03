package app.iptvplayer

import android.app.UiModeManager
import android.content.res.Configuration
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.room.Room
import androidx.room.RoomDatabase
import app.iptvplayer.core.Repository
import app.iptvplayer.core.db.AppDb
import app.iptvplayer.core.db.EpgStore
import app.iptvplayer.core.db.PlaylistStore
import app.iptvplayer.core.model.Channel
import app.iptvplayer.core.model.PlaylistRefresh
import app.iptvplayer.core.model.Settings
import app.iptvplayer.ui.AppTheme
import app.iptvplayer.ui.SettingsScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.Shadows.shadowOf
import java.net.InetAddress
import java.net.ServerSocket
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-land-television")
class EpgSettingsUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private lateinit var db: AppDb
    private lateinit var repo: Repository
    private var settings by mutableStateOf(Settings())
    private var server: ServerSocket? = null
    private var serverThread: Thread? = null
    private var originalMode = Configuration.UI_MODE_TYPE_NORMAL
    private val blockSave = AtomicBoolean(false)
    private val saveStarted = CountDownLatch(1)
    private val releaseSave = CountDownLatch(1)
    private val releaseResponse = CountDownLatch(1)
    @Volatile private var refreshCompleted = false
    @Volatile private var refreshCancelled = false
    @Volatile private var parentSaving = false
    @Volatile private var scheduleRuns = 0
    @Volatile private var scheduleWait: Long? = Long.MIN_VALUE
    @Volatile private var observedAttempt: Long? = null

    @Before fun setup() {
        val mode = compose.activity.getSystemService(UiModeManager::class.java)
        originalMode = mode.currentModeType
        shadowOf(mode).setCurrentModeType(compose.activity.resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK)
        db = Room.inMemoryDatabaseBuilder(compose.activity, AppDb::class.java).allowMainThreadQueries()
            .setQueryCallback(object : RoomDatabase.QueryCallback {
                override fun onQuery(sqlQuery: String, bindArgs: List<Any?>) {
                    if (sqlQuery.startsWith("UPDATE") && sqlQuery.contains("epg_source") && blockSave.compareAndSet(true, false)) {
                        saveStarted.countDown()
                        check(releaseSave.await(30, TimeUnit.SECONDS))
                    }
                }
            }, Executor { it.run() }).build()
        repo = Repository(compose.activity, db)
    }

    @After fun cleanup() {
        releaseSave.countDown()
        releaseResponse.countDown()
        server?.close()
        serverThread?.join(5000)
        assertFalse(serverThread?.isAlive == true)
        shadowOf(compose.activity.getSystemService(UiModeManager::class.java)).setCurrentModeType(originalMode)
        compose.runOnUiThread { compose.activity.finish() }
        db.close()
    }

    private fun rows() = runBlocking { repo.epgSources().first() }
    private fun text(id: Int) = compose.activity.getString(id)
    private fun click(id: Int) = compose.onNodeWithText(text(id)).performScrollTo().performClick()
    private fun open(repository: Repository? = repo, watchSchedule: Boolean = false, runSchedule: Boolean = false) {
        compose.setContent {
            AppTheme {
                if (runSchedule) LaunchedEffect(repo) {
                    runEpgSchedule(repo, flowOf(true)) {
                        try {
                            repo.refreshDueEpg()
                            refreshCompleted = true
                        } catch (e: CancellationException) {
                            refreshCancelled = true
                            throw e
                        }
                    }
                }
                if (watchSchedule) {
                    val sources by remember(repo) { repo.epgSources() }.collectAsState(initial = emptyList())
                    SideEffect { observedAttempt = sources.singleOrNull()?.attemptAt }
                    LaunchedEffect(epgScheduleKey(sources)) {
                        scheduleWait = repo.epgWaitMs()
                        scheduleRuns++
                    }
                }
                SettingsScreen(settings, "", "", "", false, { settings = it; repo.settings = it }, {}, {},
                    "", false, false, null, {}, {}, {}, {}, {}, repo.playerMemory, {}, epgRepository = repository,
                    onEpgSavingChange = { parentSaving = it })
            }
        }
        click(R.string.epg_settings_title)
    }
    private fun field(id: Int, value: String) = compose.onNodeWithText(text(id)).performScrollTo().performTextReplacement(value)
    private fun awaitSources(count: Int) = compose.waitUntil(5000) { rows().size == count }
    private fun back() = compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

    @Test @Config(qualifiers = "en-port")
    fun touchCrudScheduleAndCancelledDeletion() {
        open()
        click(R.string.epg_settings_add)
        field(R.string.epg_settings_url, "file:///tmp/guide.xml")
        compose.onNodeWithText(text(R.string.epg_settings_save)).assertIsNotEnabled()
        field(R.string.epg_settings_url, "https://bad host/guide.xml")
        compose.onNodeWithText(text(R.string.epg_settings_save)).assertIsNotEnabled()
        field(R.string.epg_settings_url, "https://example.invalid/guide.xml.gz")
        field(R.string.epg_settings_agent, "Test agent")
        click(R.string.epg_settings_schedule)
        compose.onNodeWithText(text(R.string.refresh_manual)).performScrollTo().performClick()
        compose.onAllNodes(isDialog()).assertCountEquals(0)
        click(R.string.epg_settings_save)
        awaitSources(1)
        assertEquals("Test agent", rows().single().userAgent)
        assertEquals(PlaylistRefresh.MANUAL, rows().single().refresh)
        assertNull(runBlocking { repo.epgWaitMs() })
        click(R.string.epg_settings_edit)
        field(R.string.epg_settings_url, "https://example.invalid/edited.xml")
        click(R.string.epg_settings_save)
        compose.waitUntil(5000) { rows().single().url.endsWith("edited.xml") }
        click(R.string.epg_settings_delete)
        compose.onNodeWithText(text(R.string.cancel)).performClick()
        assertEquals(1, rows().size)
        click(R.string.epg_settings_delete)
        compose.onNode(hasText(text(R.string.epg_settings_delete)) and hasClickAction() and hasAnyAncestor(isDialog())).performClick()
        compose.onAllNodes(isDialog()).assertCountEquals(0)
        awaitSources(0)
    }

    @Test fun changingScheduleDuringImportKeepsDownloadRunning() {
        val listener = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).also { server = it }
        val started = CountDownLatch(1)
        val prefix = "<tv>"
        val suffix = "<channel id=\"demo\"><display-name>Demo</display-name></channel></tv>"
        serverThread = Thread({
            try {
                listener.accept().use { socket ->
                    socket.soTimeout = 5000
                    val reader = socket.getInputStream().bufferedReader()
                    while (!reader.readLine().isNullOrEmpty()) { }
                    val output = socket.getOutputStream()
                    output.write(("HTTP/1.1 200 OK\r\nContent-Length: ${(prefix + suffix).toByteArray().size}\r\nConnection: close\r\n\r\n" + prefix).toByteArray())
                    output.flush()
                    started.countDown()
                    check(releaseResponse.await(30, TimeUnit.SECONDS))
                    output.write(suffix.toByteArray())
                    output.flush()
                }
            } catch (e: IOException) {
                if (!listener.isClosed) throw e
            }
        }, "epg-slow-import-fixture").apply { isDaemon = true; start() }
        runBlocking { repo.addEpgSource("http://127.0.0.1:${listener.localPort}/guide") }
        open(runSchedule = true)
        try {
            compose.waitUntil(5000) { started.count == 0L }
            click(R.string.epg_settings_edit)
            click(R.string.epg_settings_schedule)
            compose.onNodeWithText(text(R.string.refresh_weekly)).performScrollTo().performClick()
            click(R.string.epg_settings_save)
            compose.waitUntil(5000) { rows().single().refresh == PlaylistRefresh.WEEKLY && !parentSaving }
            assertFalse(refreshCancelled)
            assertFalse(refreshCompleted)
        } finally {
            releaseResponse.countDown()
        }
        compose.waitUntil(5000) { refreshCompleted && rows().single().savedAt != null }
        assertFalse(refreshCancelled)
        assertTrue(rows().single().status!!.startsWith("ok "))
    }

    @Test fun changingManualScheduleRestartsEffectWithoutImportStatusRestarts() {
        val source = runBlocking { repo.addEpgSource("https://example.invalid/guide.xml") }
        runBlocking { repo.updateEpgSource(source.copy(refresh = PlaylistRefresh.MANUAL)) }
        open(watchSchedule = true)
        compose.waitUntil(5000) { scheduleRuns > 0 && scheduleWait == null }
        compose.onNodeWithText(source.url).assertExists()
        val before = scheduleRuns
        click(R.string.epg_settings_edit)
        click(R.string.epg_settings_schedule)
        compose.onNodeWithText(text(R.string.refresh_daily)).performScrollTo().performClick()
        blockSave.set(true)
        try {
            click(R.string.epg_settings_save)
            compose.waitUntil(5000) { saveStarted.count == 0L }
            assertTrue(parentSaving)
        } finally {
            releaseSave.countDown()
        }
        compose.waitUntil(5000) { scheduleRuns > before && scheduleWait != null && !parentSaving }
        assertTrue(scheduleWait!! <= 0)
        assertEquals(PlaylistRefresh.DAILY, rows().single().refresh)

        val afterSave = scheduleRuns
        val now = System.currentTimeMillis()
        db.epg().saved(source.id, now, "ok 0 0 0 0")
        compose.waitUntil(5000) { observedAttempt == now }
        compose.waitForIdle()
        assertEquals(afterSave, scheduleRuns)
        runBlocking { repo.updateEpgSource(rows().single().copy(refreshDays = 5)) }
        compose.waitUntil(5000) { scheduleRuns > afterSave }
        assertTrue(scheduleWait!! > 0)
    }

    @Test fun globalSettingsWorkBeforeRepositoryIntegration() {
        settings = settings.copy(epgShift = -840)
        open(repository = null)
        compose.onNodeWithText(text(R.string.epg_settings_unavailable)).assertExists()
        compose.onNodeWithText(text(R.string.epg_settings_earlier)).assertIsNotEnabled()
        click(R.string.epg_settings_later)
        assertEquals(-825, settings.epgShift)
        click(R.string.epg_settings_days)
        compose.onNodeWithText(compose.activity.resources.getQuantityString(R.plurals.days, 1, 1)).performScrollTo().performClick()
        compose.onAllNodes(isDialog()).assertCountEquals(0)
        assertEquals(1, settings.epgDays)
    }

    @Test fun savingBlocksCancelSystemBackAndToolbarBack() {
        runBlocking { repo.addEpgSource("https://example.invalid/guide.xml") }
        open()
        click(R.string.epg_settings_edit)
        field(R.string.epg_settings_url, "https://example.invalid/saved.xml")
        blockSave.set(true)
        try {
            click(R.string.epg_settings_save)
            compose.waitUntil(5000) { saveStarted.count == 0L }
            compose.onNodeWithText(text(R.string.cancel)).performScrollTo().assertIsNotEnabled()
            back()
            compose.onNodeWithText(text(R.string.epg_settings_url)).assertExists()
            compose.onNodeWithContentDescription(text(R.string.back)).performClick()
            compose.onNodeWithText(text(R.string.epg_settings_url)).assertExists()
        } finally {
            releaseSave.countDown()
        }
        compose.waitUntil(5000) { rows().single().url.endsWith("saved.xml") }
        compose.onNodeWithText(text(R.string.epg_settings_edit)).assertExists()
        back()
        compose.onNodeWithText(text(R.string.settings_playlist)).assertExists()
    }

    @Test fun backDiscardsEditsAndReturnsToSettingsGroups() {
        runBlocking { repo.addEpgSource("https://example.invalid/guide.xml") }
        open()
        click(R.string.epg_settings_edit)
        field(R.string.epg_settings_url, "https://example.invalid/discarded.xml")
        back()
        compose.onNodeWithText("https://example.invalid/guide.xml").assertExists()
        assertTrue(rows().single().url.endsWith("guide.xml"))
        back()
        compose.onNodeWithText(text(R.string.settings_playlist)).assertExists()
    }

    @Test fun remoteChangesGlobalShiftAndSourceCanInheritAgain() {
        runBlocking { repo.addEpgSource("https://example.invalid/guide.xml") }
        settings = settings.copy(epgShift = 840)
        open()
        compose.onNodeWithText(text(R.string.epg_settings_later)).assertIsNotEnabled()
        // Exercise the same focused button's real DPAD center handling.
        compose.onNodeWithText(text(R.string.epg_settings_earlier)).performScrollTo().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.RequestFocus) { it() }
        compose.runOnUiThread {
            compose.activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER))
            compose.activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER))
        }
        compose.waitUntil(5000) { settings.epgShift == 825 }
        click(R.string.epg_settings_edit)
        click(R.string.epg_settings_inherit)
        click(R.string.epg_settings_earlier)
        click(R.string.epg_settings_save)
        compose.waitUntil(5000) { rows().single().shift == 810 }
        click(R.string.epg_settings_edit)
        click(R.string.epg_settings_own_shift)
        click(R.string.epg_settings_save)
        compose.waitUntil(5000) { rows().single().shift == null }
        assertEquals(825, settings.epgShift)
    }

    @Test @Config(qualifiers = "en-port")
    fun manualGzipRefreshRejectsHtmlAndKeepsGuide() {
        val listener = ServerSocket(0, 2, InetAddress.getByName("127.0.0.1")).also { server = it }
        val now = System.currentTimeMillis()
        val format = DateTimeFormatter.ofPattern("yyyyMMddHHmmss Z").withZone(ZoneOffset.UTC)
        val xml = """<tv><channel id="demo"><display-name>Demo</display-name></channel>
            <programme channel="demo" start="${format.format(Instant.ofEpochMilli(now - 60000))}" stop="${format.format(Instant.ofEpochMilli(now + 3600000))}"><title>Downloaded</title></programme></tv>"""
        val gzip = java.io.ByteArrayOutputStream().also { out ->
            java.util.zip.GZIPOutputStream(out).use { it.write(xml.toByteArray()) }
        }.toByteArray()
        val agents = java.util.concurrent.CopyOnWriteArrayList<String>()
        serverThread = Thread({
            try {
                for (body in listOf(gzip, "<html><body>Unavailable</body></html>".toByteArray())) {
                    listener.accept().use { socket ->
                        socket.soTimeout = 5000
                        val reader = socket.getInputStream().bufferedReader()
                        var line = reader.readLine()
                        while (!line.isNullOrEmpty()) {
                            if (line.startsWith("User-Agent:", ignoreCase = true)) agents += line.substringAfter(':').trim()
                            line = reader.readLine()
                        }
                        socket.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray() + body)
                    }
                }
            } catch (e: IOException) { if (!listener.isClosed) throw e }
        }, "epg-gzip-html-fixture").apply { isDaemon = true; start() }
        PlaylistStore(db).import("fixture", userKey = "fixture") {
            it.channel(Channel("Demo", "https://example.invalid/channel", "Test", tvgId = "demo"))
        }
        open()
        click(R.string.epg_settings_add)
        field(R.string.epg_settings_url, "http://127.0.0.1:${listener.localPort}/guide")
        field(R.string.epg_settings_agent, "F45 synthetic")
        click(R.string.epg_settings_save)
        awaitSources(1)
        click(R.string.epg_settings_refresh)
        compose.waitUntil(5000) { rows().single().savedAt != null }
        val imported = rows().single()
        assertEquals("ok 1 1 1 0", imported.status)
        compose.waitUntil(5000) {
            runCatching { compose.onNodeWithText(text(R.string.epg_settings_refresh)).assertIsEnabled() }.isSuccess
        }
        click(R.string.epg_settings_refresh)
        compose.waitUntil(5000) { rows().single().status?.startsWith("error ") == true }
        compose.onNodeWithText(text(R.string.epg_settings_failed)).performScrollTo().assertExists()
        assertEquals(imported.savedAt, rows().single().savedAt)
        assertEquals(listOf("F45 synthetic", "F45 synthetic"), agents.toList())
        val programme = db.epg().programmes(listOf(db.epg().channel(imported.id, "demo")!!.id), now - 60000, now + 3600000).single()
        assertEquals("Downloaded", programme.title)
    }

    @Test fun displaysUnmatchedAndFailedRefreshKeepsPreviousGuide() {
        val listener = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).also { server = it }
        serverThread = Thread({
            try {
                listener.accept().use { socket ->
                    socket.soTimeout = 5000
                    val reader = socket.getInputStream().bufferedReader()
                    while (!reader.readLine().isNullOrEmpty()) { /* consume request headers */ }
                    socket.getOutputStream().write("HTTP/1.1 503 Service Unavailable\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                }
            } catch (e: IOException) {
                if (!listener.isClosed) throw e
            }
        }, "epg-settings-fixture").apply { isDaemon = true; start() }
        val source = runBlocking { repo.addEpgSource("http://127.0.0.1:${listener.localPort}/guide") }
        PlaylistStore(db).import("fixture", userKey = "fixture", epgIndex = EpgStore(db).index()) { output ->
            output.channel(Channel("Demo", "https://example.invalid/channel", "Test", tvgId = "demo"))
        }
        val now = System.currentTimeMillis()
        val format = DateTimeFormatter.ofPattern("yyyyMMddHHmmss Z").withZone(ZoneOffset.UTC)
        val xml = """<tv><channel id="demo"><display-name>Demo</display-name></channel><programme channel="demo" start="${format.format(Instant.ofEpochMilli(now))}" stop="${format.format(Instant.ofEpochMilli(now + 3600000))}"><title>Preserved programme</title></programme></tv>"""
        val store = EpgStore(db)
        store.import(source.id, xml.byteInputStream(), 1, now)
        val imported = rows().single()
        fun programmeCount(): Int = db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM programme").use { it.moveToFirst(); it.getInt(0) }
        assertEquals(1, programmeCount())
        store.attempted(imported.id, now, "ok 1 1 0 0")
        open()
        compose.onNodeWithText(text(R.string.epg_settings_unmatched)).performScrollTo().assertExists()
        click(R.string.epg_settings_refresh)
        compose.waitUntil(5000) { rows().single().status?.startsWith("error ") == true }
        compose.onNodeWithText(text(R.string.epg_settings_failed)).performScrollTo().assertExists()
        assertEquals(imported.savedAt, rows().single().savedAt)
        assertEquals(1, programmeCount())
    }
}
