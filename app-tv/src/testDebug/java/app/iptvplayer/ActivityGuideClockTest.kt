package app.iptvplayer

import android.content.Intent
import androidx.activity.compose.setContent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.room.Room
import app.iptvplayer.core.Repository
import app.iptvplayer.core.db.AppDb
import app.iptvplayer.core.db.EpgStore
import app.iptvplayer.core.db.PlaylistStore
import app.iptvplayer.core.model.Channel
import app.iptvplayer.core.model.PlaylistRefresh
import app.iptvplayer.core.model.StartScreen
import app.iptvplayer.core.model.Source
import app.iptvplayer.core.source.cacheKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w400dp-h900dp-port")
class ActivityGuideClockTest {
    @get:Rule val compose = AndroidComposeTestRule(
        ActivityScenarioRule<MainActivity>(Intent(RuntimeEnvironment.getApplication(), MainActivity::class.java)
            .putExtra("compose", true)),
    ) { rule ->
        lateinit var activity: MainActivity
        rule.scenario.onActivity { activity = it }
        activity
    }
    private lateinit var db: AppDb
    private val time = MutableStateFlow(Instant.parse("2030-01-01T12:00:00Z").toEpochMilli())
    private val originalZone = TimeZone.getDefault()

    @Before fun open() {
        println("F10 stage: fixture begins")
        compose.runOnUiThread { compose.activity.setContent { } }
        compose.waitForIdle()
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        db = Room.inMemoryDatabaseBuilder(compose.activity, AppDb::class.java).allowMainThreadQueries().build()
        val repo = Repository(compose.activity, db, time)
        val source = Source.M3u("https://fixture.invalid/clock.m3u")
        repo.source = source
        repo.settings = repo.settings.copy(preview = false, autoLogos = false, liveGuide = true,
            rememberLive = false, startScreen = StartScreen.LIVE, playlistRefresh = PlaylistRefresh.MANUAL)
        repo.acknowledgeChangelog(BuildConfig.VERSION_NAME)
        PlaylistStore(db).import(source.cacheKey()) { it.channel(Channel("Clock channel", "http://unused", "Fixture", tvgId = "clock")) }
        val format = DateTimeFormatter.ofPattern("yyyyMMddHHmmss Z").withZone(ZoneOffset.UTC)
        fun stamp(offset: Long) = format.format(Instant.ofEpochMilli(time.value + offset))
        val xml = """<tv><channel id="clock"><display-name>Clock channel</display-name></channel>
            <programme channel="clock" start="${stamp(-1_800_000)}" stop="${stamp(1_800_000)}"><title>Current bulletin</title></programme>
            <programme channel="clock" start="${stamp(1_800_000)}" stop="${stamp(5_400_000)}"><title>Next bulletin</title></programme>
            <programme channel="clock" start="${stamp(86_400_000)}" stop="${stamp(90_000_000)}"><title>Tomorrow bulletin</title></programme></tv>"""
        val epg = EpgStore(db)
        val id = epg.addSource("https://fixture.invalid/clock.xml").id
        epg.updateSource(epg.source(id)!!.copy(refresh = PlaylistRefresh.MANUAL))
        epg.import(id, xml.byteInputStream(), 3, time.value)
        assertEquals("Current bulletin", runBlocking { repo.schedule(source, "http://unused", time.value, time.value + 1_800_000) }.firstOrNull()?.title)
        compose.runOnUiThread { compose.activity.showApp(repo) }
        awaitText("Today")
        println("F10 stage: fixture ready")
    }

    @After fun close() {
        println("F10 stage: cleanup begins")
        compose.runOnUiThread { compose.activity.setContent { } }
        compose.waitForIdle()
        compose.runOnUiThread { compose.activity.finish() }
        if (::db.isInitialized) db.close()
        TimeZone.setDefault(originalZone)
        println("F10 stage: cleanup done")
    }

    private fun awaitText(text: String) {
        try {
            compose.waitUntil(10_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        } catch (error: ComposeTimeoutException) {
            throw AssertionError("Missing $text\n" + runCatching { compose.onRoot(useUnmergedTree = true).printToString() }.getOrElse { it.toString() }, error)
        }
    }

    private fun awaitButton(text: String) {
        try {
            compose.waitUntil(10_000) {
                runCatching { compose.onNode(hasText(text) and hasClickAction()).assertIsDisplayed() }.isSuccess
            }
        } catch (error: ComposeTimeoutException) {
            throw AssertionError("Missing visible button $text\n" + compose.onRoot(useUnmergedTree = true).printToString(), error)
        }
    }

    @Test
    // Native graphics keeps touch hit-testing aligned with the measured side sheet.
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "en-w1280dp-h720dp-land")
    fun activityClockDrivesProgrammeAndDayNowButtons() {
        awaitText("Current bulletin")
        println("F10 stage: open day")
        compose.onNode(hasText("Today") and hasClickAction()).performClick()
        awaitButton("Tomorrow")
        val menuTree = compose.onRoot(useUnmergedTree = true).printToString()
        println("F10 stage: choose tomorrow")
        compose.onNode(hasText("Tomorrow") and hasClickAction()).assertIsDisplayed().performTouchInput { click() }
        println("F10 stage: assert menu dismissed")
        compose.onNodeWithText("Day").assertDoesNotExist()
        try { awaitButton("Tomorrow") } catch (error: AssertionError) { throw AssertionError("Before choosing day:\n$menuTree", error) }
        println("F10 stage: now")
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.guide_now)).performClick()
        awaitButton("Today")
        awaitText("Current bulletin")
        println("F10 stage: advance clock")
        compose.runOnIdle { time.value += 3_600_000 }
        awaitText("Next bulletin")
        compose.onAllNodesWithText("Current bulletin").assertCountEquals(0)
        println("F10 stage: accepted assertions")
    }

    @Test fun settingsOpensTheSharedChannelManagementScreen() {
        val tab = hasText(compose.activity.getString(R.string.section_more)) and
            SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.Selected)
        compose.onNode(tab).performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.section_settings)).performClick()
        compose.onNode(hasText(compose.activity.getString(R.string.settings_live)) and hasClickAction() and hasAnyAncestor(hasScrollAction())).performClick()
        compose.onNode(hasText(compose.activity.getString(R.string.manage_live)) and hasClickAction()).performScrollTo().performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.manage_range_hint)).assertIsDisplayed()
    }
}
