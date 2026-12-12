package app.iptvplayer

import android.app.UiModeManager
import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.StateRestorationTester
import app.iptvplayer.core.model.Source
import app.iptvplayer.core.model.SourceEntry
import app.iptvplayer.core.model.SourceScope
import app.iptvplayer.core.model.SourceSummary
import app.iptvplayer.core.source.xtream.XtreamAccountInfo
import app.iptvplayer.ui.AppTheme
import app.iptvplayer.ui.ActionSheet
import app.iptvplayer.ui.SheetItem
import app.iptvplayer.ui.SourceAccountState
import app.iptvplayer.ui.SourceEditor
import app.iptvplayer.ui.SourceSelector
import app.iptvplayer.ui.SourcesScreen
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "en-w360dp-h800dp-port-mdpi")
class SourcesManagementUiTest {
    @get:Rule(order = 0) val input = RemoteInputModeRule { it.methodName.startsWith("remote") }
    @get:Rule(order = 1) val compose = createAndroidComposeRule<ComponentActivity>()
    private val first = SourceEntry(name = "Provider A", label = "A", source = Source.M3u("https://a.invalid/list.m3u"))
    private val second = SourceEntry(name = "Provider B", label = "B", source = Source.Xtream("https://b.invalid", "test-user", "test-pass", true, "Test agent", "https://ref.invalid/"),
        legacyCacheKey = "old-cache", legacyUserKey = "old-user")
    private val summaries get() = listOf(SourceSummary(first, 12, 4, 2, 1_800_000_000_000), SourceSummary(second, 34))
    private var originalMode = Configuration.UI_MODE_TYPE_NORMAL

    @Before fun setup() {
        val mode = compose.activity.getSystemService(UiModeManager::class.java)
        originalMode = mode.currentModeType
        shadowOf(mode).setCurrentModeType(compose.activity.resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK)
    }

    @After fun cleanup() {
        shadowOf(compose.activity.getSystemService(UiModeManager::class.java)).setCurrentModeType(originalMode)
    }

    private fun text(id: Int, vararg args: Any) = compose.activity.getString(id, *args)
    private fun button(id: Int) = compose.onNode(hasText(text(id)) and hasClickAction())
    private fun click(id: Int) = button(id).performScrollTo().performTouchInput { click() }
    private fun field(id: Int, value: String) = compose.onNode(hasText(text(id)) and hasSetTextAction()).performScrollTo().performTextReplacement(value)
    @Suppress("DEPRECATION")
    private fun back() {
        compose.runOnIdle {
            val dialog = ShadowDialog.getLatestDialog()?.takeIf { it.isShowing }
            if (dialog != null) dialog.onBackPressed() else compose.activity.onBackPressedDispatcher.onBackPressed()
        }
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
    }
    private fun key(value: Key) = compose.onRoot().performKeyInput { pressKey(value) }
    private fun actions(entry: SourceEntry) = compose.onNodeWithContentDescription(text(R.string.sources_actions, entry.name)).performScrollTo().performTouchInput { click() }

    @Test fun touchCreateM3uValidatesConnectionAndHeaders() {
        val saved = mutableListOf<SourceEntry>()
        var checks = 0
        compose.setContent { AppTheme { SourceEditor(null, { saved += it }, { checks++ }, {}) } }
        button(R.string.save).assertIsNotEnabled()
        field(R.string.sources_name, " New source ")
        compose.onNode(hasText(text(R.string.sources_label)) and hasSetTextAction()).assertDoesNotExist()
        for (invalid in listOf("https://bad host/list", "file:///tmp/list.m3u", "ftp://a.invalid/list", "http://a.invalid:70000/list")) {
            field(R.string.field_playlist_url, invalid)
            button(R.string.save).assertIsNotEnabled()
        }
        field(R.string.field_playlist_url, "content://synthetic.provider/document/list")
        button(R.string.save).assertIsEnabled()
        field(R.string.field_playlist_url, "a.invalid/list.m3u")
        field(R.string.field_user_agent, "bad\r\nHeader: value")
        button(R.string.save).assertIsNotEnabled()
        field(R.string.field_user_agent, " Fixture agent ")
        field(R.string.field_referer, " https://ref.invalid/ ")
        click(R.string.save)
        assertEquals(1, saved.size)
        assertEquals("New source", saved.single().name)
        assertEquals("New source", saved.single().label)
        assertEquals(Source.M3u("http://a.invalid/list.m3u", "Fixture agent", "https://ref.invalid/"), saved.single().source)
        assertNotEquals(first.id, saved.single().id)
        assertEquals(0, checks)
        compose.onNodeWithText(text(R.string.sources_check)).assertDoesNotExist()
    }

    @Test fun touchEditXtreamMasksPasswordAndPreservesIdentity() {
        val saved = mutableListOf<SourceEntry>()
        val checked = mutableListOf<Source.Xtream>()
        var state by mutableStateOf(SourceAccountState())
        compose.setContent { AppTheme { SourceEditor(second, { saved += it }, { checked += it }, {}, account = state) } }
        val password = compose.onNode(hasText(text(R.string.field_password)) and hasSetTextAction())
        password.performScrollTo().assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password))
        field(R.string.field_server, "https://bad host")
        button(R.string.sources_check).assertIsNotEnabled()
        field(R.string.field_server, "https://b.invalid")
        field(R.string.field_login, " ")
        button(R.string.save).assertIsNotEnabled()
        field(R.string.field_login, "changed-user")
        field(R.string.field_password, " changed password ")
        click(R.string.sources_check)
        assertEquals(1, checked.size)
        assertTrue(checked.single().pass == " changed password ")
        assertTrue(saved.isEmpty())
        compose.runOnIdle { state = SourceAccountState(loading = true) }
        button(R.string.sources_check).assertIsNotEnabled()
        compose.onNodeWithText(text(R.string.sources_checking)).performScrollTo().assertIsDisplayed()
        compose.runOnIdle { state = SourceAccountState(failed = true) }
        compose.onNodeWithText(text(R.string.sources_check_error)).performScrollTo().assertIsDisplayed()
        compose.runOnIdle { state = SourceAccountState(info = XtreamAccountInfo("Expired", null, null, 0, null)) }
        compose.onNodeWithText(text(R.string.sources_expiry, text(R.string.sources_unknown))).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(text(R.string.sources_active, text(R.string.sources_no))).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(text(R.string.sources_trial, text(R.string.sources_unknown))).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(text(R.string.sources_connections, "0", text(R.string.sources_unknown))).performScrollTo().assertIsDisplayed()
        field(R.string.sources_name, "Edited")
        field(R.string.field_password, "")
        compose.onNodeWithText(text(R.string.sources_active, text(R.string.sources_no))).assertDoesNotExist()
        click(R.string.save)
        val result = saved.single()
        assertEquals(second.copy(name = "Edited", source = (second.source as Source.Xtream).copy(user = "changed-user", pass = "")), result)
        assertEquals(1, checked.size)
    }

    @Test fun touchCancelBackAndBusyEditorNeverSave() {
        var saves = 0
        var cancels = 0
        var saving by mutableStateOf(false)
        var failed by mutableStateOf(false)
        compose.setContent { AppTheme { SourceEditor(first, { saves++ }, {}, { cancels++ }, saving = saving, saveFailed = failed) } }
        field(R.string.sources_name, "Unsaved")
        click(R.string.cancel)
        back()
        assertEquals(2, cancels)
        compose.runOnIdle { saving = true }
        button(R.string.save).assertIsNotEnabled()
        button(R.string.cancel).assertIsNotEnabled()
        back()
        assertEquals(2, cancels)
        compose.onNodeWithText(text(R.string.sources_saving)).performScrollTo().assertIsDisplayed()
        compose.runOnIdle { saving = false; failed = true }
        compose.onNodeWithText(text(R.string.sources_save_error)).performScrollTo().assertIsDisplayed()
        assertEquals(0, saves)
        assertEquals("Provider A", first.name)
    }

    @Test fun touchNewM3uDraftSurvivesSavedStateRestore() {
        val saved = mutableListOf<SourceEntry>()
        var checks = 0
        val restoration = StateRestorationTester(compose)
        restoration.setContent { AppTheme { SourceEditor(null, { saved += it }, { checks++ }, {}) } }
        field(R.string.sources_name, "New draft")
        field(R.string.field_playlist_url, "content://synthetic.provider/document/list")
        field(R.string.field_user_agent, "Draft agent")
        field(R.string.field_referer, "https://draft.invalid/")
        restoration.emulateSavedInstanceStateRestore()
        assertTrue(saved.isEmpty())
        assertEquals(0, checks)
        button(R.string.save).assertIsEnabled()
        click(R.string.save)
        assertEquals("New draft", saved.single().name)
        assertEquals("New draft", saved.single().label)
        assertEquals(Source.M3u("content://synthetic.provider/document/list", "Draft agent", "https://draft.invalid/"), saved.single().source)
    }

    @Test fun touchEditedXtreamDraftRestoresAllFieldsAndResetsForAnotherSource() {
        val saved = mutableListOf<SourceEntry>()
        var initial by mutableStateOf(second)
        val restoration = StateRestorationTester(compose)
        restoration.setContent { AppTheme { SourceEditor(initial, { saved += it }, {}, {}) } }
        field(R.string.sources_name, "Edited draft")
        compose.onNode(hasText(text(R.string.sources_label)) and hasSetTextAction()).assertDoesNotExist()
        field(R.string.field_server, "https://edited.invalid")
        field(R.string.field_login, "draft-user")
        field(R.string.field_password, " draft password ")
        click(R.string.xtream_hls)
        field(R.string.field_user_agent, "Draft agent")
        field(R.string.field_referer, "https://draft.invalid/")
        click(R.string.sources_type_m3u)
        field(R.string.field_playlist_url, "https://draft.invalid/list.m3u")
        restoration.emulateSavedInstanceStateRestore()
        button(R.string.sources_type_m3u).assertIsSelected()
        compose.onNode(hasText(text(R.string.field_playlist_url)) and hasSetTextAction()).assertTextContains("https://draft.invalid/list.m3u")
        click(R.string.sources_type_xtream)
        compose.onNode(hasText(text(R.string.field_password)) and hasSetTextAction())
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password))
        assertTrue(saved.isEmpty())
        click(R.string.save)
        assertEquals(second.copy(name = "Edited draft", source = Source.Xtream(
            "https://edited.invalid", "draft-user", " draft password ", false, "Draft agent", "https://draft.invalid/",
        )), saved.single())
        compose.runOnIdle { initial = first }
        compose.onNode(hasText(text(R.string.sources_name)) and hasSetTextAction()).assertTextContains(first.name)
        button(R.string.sources_type_m3u).assertIsSelected()
        click(R.string.save)
        assertEquals(first, saved.last())
    }

    @Test fun touchListActionsConfirmOnceAndDisplayDeletionProgress() {
        var adds = 0
        val edited = mutableListOf<String>()
        val primaries = mutableListOf<String>()
        val deleted = mutableListOf<String>()
        val checked = mutableListOf<String>()
        var deleting by mutableStateOf<String?>(null)
        var primary by mutableStateOf(first.id)
        compose.setContent { AppTheme {
            SourcesScreen(summaries, primary, false, { adds++ }, { edited += it },
                { deleted += it; deleting = it }, { primaries += it; primary = it }, { checked += it }, {}, deletingId = deleting)
        } }
        button(R.string.sources_add).performTouchInput { click() }
        compose.onNode(hasText(first.name) and hasClickAction()).performClick()
        assertEquals(1, adds)
        assertEquals(listOf(first.id), edited)
        compose.onNodeWithText(text(R.string.sources_counts, "12", "4", "2"), substring = true).assertExists()
        click(R.string.sources_check)
        assertEquals(listOf(second.id), checked)
        actions(second)
        click(R.string.sources_make_primary)
        assertEquals(listOf(second.id), primaries)
        actions(second)
        compose.onNodeWithText(text(R.string.sources_make_primary)).assertDoesNotExist()
        click(R.string.delete)
        compose.onNodeWithText(text(R.string.sources_delete_confirm, second.name)).assertIsDisplayed()
        button(R.string.cancel).performClick()
        assertTrue(deleted.isEmpty())
        actions(second)
        click(R.string.delete)
        back()
        assertTrue(deleted.isEmpty())
        actions(second)
        click(R.string.delete)
        button(R.string.delete).performClick()
        assertEquals(listOf(second.id), deleted)
        compose.onAllNodes(isDialog()).assertCountEquals(0)
        button(R.string.sources_add).assertIsNotEnabled()
        compose.onNodeWithText(text(R.string.sources_deleting)).performScrollTo().assertIsDisplayed()
        compose.onNode(hasText(first.name) and hasClickAction()).assertExists()
    }

    @Test fun touchRowAccountLoadingFailureAndNullableValues() {
        var account by mutableStateOf(SourceAccountState(loading = true))
        compose.setContent { AppTheme {
            SourcesScreen(listOf(summaries[1]), second.id, false, {}, {}, {}, {}, {}, {}, accounts = mapOf(second.id to account))
        } }
        button(R.string.sources_check).assertIsNotEnabled()
        compose.onNodeWithText(text(R.string.sources_checking)).assertExists()
        compose.runOnIdle { account = SourceAccountState(failed = true) }
        compose.onNodeWithText(text(R.string.sources_check_error)).assertExists()
        button(R.string.sources_check).assertIsEnabled()
        compose.runOnIdle { account = SourceAccountState(info = XtreamAccountInfo(null, null, null, null, null)) }
        val unknown = text(R.string.sources_unknown)
        for (id in listOf(R.string.sources_expiry, R.string.sources_active, R.string.sources_trial)) {
            compose.onNodeWithText(text(id, unknown)).assertExists()
        }
        compose.onNodeWithText(text(R.string.sources_connections, unknown, unknown)).assertExists()
        compose.runOnIdle { account = SourceAccountState(info = XtreamAccountInfo("Active", 1_800_000_000, true, 1, 2)) }
        val date = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(1_800_000_000_000))
        compose.onNodeWithText(text(R.string.sources_expiry, date)).assertExists()
        compose.onNodeWithText(text(R.string.sources_active, text(R.string.sources_yes))).assertExists()
        compose.onNodeWithText(text(R.string.sources_trial, text(R.string.sources_yes))).assertExists()
        compose.onNodeWithText(text(R.string.sources_connections, "1", "2")).assertExists()
    }

    @Test fun touchScopeDoesNotRefreshAndRefreshIsExplicit() {
        var scope by mutableStateOf<SourceScope>(SourceScope.All)
        val selections = mutableListOf<SourceScope>()
        val refreshes = mutableListOf<SourceScope>()
        var refreshing by mutableStateOf(false)
        compose.setContent { AppTheme {
            SourceSelector(summaries, scope, false, { scope = it; selections += it }, { refreshes += it }, refreshing = refreshing)
        } }
        button(R.string.sources_all).performClick()
        compose.onNodeWithText(text(R.string.sources_scope_item, "B", "34")).performClick()
        assertEquals(listOf(SourceScope.One(second.id)), selections)
        assertTrue(refreshes.isEmpty())
        compose.onNode(hasText("B") and hasClickAction()).performClick()
        click(R.string.sources_refresh_selected)
        assertEquals(listOf(SourceScope.One(second.id)), refreshes)
        compose.onNode(hasText("B") and hasClickAction()).performClick()
        click(R.string.sources_refresh_all)
        assertEquals(listOf(SourceScope.One(second.id), SourceScope.All), refreshes)
        compose.onNode(hasText("B") and hasClickAction()).performClick()
        back()
        assertEquals(1, selections.size)
        compose.runOnIdle { refreshing = true }
        compose.onNode(hasText("B") and hasClickAction()).performClick()
        compose.onNodeWithText(text(R.string.sources_refresh_all)).assertDoesNotExist()
        compose.onNode(hasText(text(R.string.sources_all)) and hasClickAction()).performClick()
        assertEquals(SourceScope.All, scope)
        assertEquals(2, refreshes.size)
    }

    @Test @Config(qualifiers = "en-w1280dp-h720dp-land-television-mdpi")
    fun remoteListMenuAndConfirmationRestoreFocus() {
        val edited = mutableListOf<String>()
        var deleted = 0
        compose.setContent { AppTheme {
            SourcesScreen(listOf(summaries[0]), first.id, true, {}, { edited += it }, { deleted++ }, {}, {}, {})
        } }
        button(R.string.sources_add).assertIsFocused()
        key(Key.DirectionDown)
        val row = compose.onNode(hasText(first.name) and hasClickAction())
        row.assertIsFocused()
        key(Key.Menu)
        button(R.string.sources_edit).assertIsFocused()
        key(Key.DirectionDown)
        button(R.string.delete).assertIsFocused()
        key(Key.DirectionCenter)
        button(R.string.cancel).assertIsFocused()
        back()
        row.assertIsFocused()
        assertEquals(0, deleted)
        key(Key.DirectionCenter)
        assertEquals(listOf(first.id), edited)
    }

    @Test @Config(qualifiers = "en-w1280dp-h720dp-land-television-mdpi")
    fun remoteSelectorUsesOkAndBackWithoutRefresh() {
        var scope by mutableStateOf<SourceScope>(SourceScope.All)
        var refreshes = 0
        compose.setContent { AppTheme {
            SourceSelector(summaries, scope, true, { scope = it }, { refreshes++ }, Modifier.initialFocus())
        } }
        button(R.string.sources_all).assertIsFocused()
        key(Key.DirectionCenter)
        key(Key.DirectionDown)
        compose.onNodeWithText(text(R.string.sources_scope_item, "A", "12")).assertIsFocused()
        key(Key.DirectionCenter)
        compose.onNode(hasText("A") and hasClickAction()).assertIsFocused()
        assertEquals(SourceScope.One(first.id), scope)
        key(Key.DirectionCenter)
        back()
        compose.onNode(hasText("A") and hasClickAction()).assertIsFocused()
        assertEquals(0, refreshes)
    }

    @Test @Config(qualifiers = "en-w1280dp-h720dp-land-television-mdpi")
    fun remoteLongSourceSelectorFocusesSelectedBeyondFirstPage() {
        val sources = List(30) { index -> SourceSummary(first.copy(id = java.util.UUID.randomUUID().toString(), label = "P$index"), index) }
        var scope by mutableStateOf<SourceScope>(SourceScope.One(sources.last().entry.id))
        val selections = mutableListOf<SourceScope>()
        var refreshes = 0
        compose.setContent { AppTheme {
            SourceSelector(sources, scope, true, { scope = it; selections += it }, { refreshes++ }, Modifier.initialFocus())
        } }
        key(Key.DirectionCenter)
        compose.onNodeWithText(text(R.string.sources_scope_item, "P29", "29")).assertIsDisplayed().assertIsFocused()
        assertTrue(selections.isEmpty())
        key(Key.DirectionUp)
        compose.onNodeWithText(text(R.string.sources_scope_item, "P28", "28")).assertIsFocused()
        key(Key.DirectionCenter)
        assertEquals(listOf(SourceScope.One(sources[28].entry.id)), selections)
        compose.onNode(hasText("P28") and hasClickAction()).assertIsFocused()
        assertEquals(0, refreshes)
    }

    @Test fun remoteLongPhoneSheetFocusesSelectionWithCaptionsAndHeader() {
        var open by mutableStateOf(true)
        var dismisses = 0
        var chosen = 0
        val before = List(30) { index -> SheetItem(null, "Option $index") {} }
        val selected = SheetItem(null, "Selected", selected = true) { chosen++ }
        compose.setContent { AppTheme {
            if (open) ActionSheet("Choices", null, listOf("First group" to before, "Last group" to listOf(selected)), false,
                header = { androidx.compose.material3.Text("Header") }, onDismiss = { open = false; dismisses++ })
        } }
        compose.onNodeWithText("Selected").assertIsDisplayed().assertIsFocused()
        compose.onNodeWithText("Selected").performKeyInput { pressKey(Key.DirectionCenter) }
        assertEquals(1, chosen)
        assertEquals(1, dismisses)
        compose.onAllNodes(isDialog()).assertCountEquals(0)
    }

    @Test @Config(qualifiers = "en-w1280dp-h720dp-land-television-mdpi")
    fun remoteEditorStartsAtNameAndBackCancels() {
        var cancelled = 0
        var saves = 0
        compose.setContent { AppTheme { SourceEditor(first, { saves++ }, {}, { cancelled++ }) } }
        compose.onNode(hasText(text(R.string.sources_name)) and hasSetTextAction()).assertIsFocused()
        key(Key.DirectionDown)
        compose.onNode(isFocused()).assert(hasText(text(R.string.sources_type_m3u)) or hasText(text(R.string.sources_type_xtream)))
        back()
        assertEquals(1, cancelled)
        assertEquals(0, saves)
    }
}
