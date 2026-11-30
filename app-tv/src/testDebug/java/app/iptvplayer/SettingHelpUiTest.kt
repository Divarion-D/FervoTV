package app.iptvplayer

import android.app.UiModeManager
import android.content.res.Configuration
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import app.iptvplayer.core.model.Settings
import app.iptvplayer.core.player.PlayerMemory
import app.iptvplayer.ui.AppTheme
import app.iptvplayer.ui.SettingsGroup
import app.iptvplayer.ui.SettingsScreen
import app.iptvplayer.ui.settingHelpDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-land-television")
class SettingHelpUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val original = Settings(playerPrebufferSeconds = 9, epgDays = 3, preview = false)
    private val settings = mutableStateOf(original)
    private var changes = 0
    private var actions = 0

    private var originalMode = Configuration.UI_MODE_TYPE_NORMAL

    @Before fun setDeviceMode() {
        val mode = compose.activity.getSystemService(UiModeManager::class.java)
        originalMode = mode.currentModeType
        shadowOf(mode).setCurrentModeType(compose.activity.resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK)
    }

    @After fun restoreDeviceMode() {
        shadowOf(compose.activity.getSystemService(UiModeManager::class.java)).setCurrentModeType(originalMode)
    }

    private fun show() {
        val memory = PlayerMemory(compose.activity)
        compose.setContent {
            AppTheme {
                SettingsScreen(
                    settings.value, "", "", "", false, { changes++; settings.value = it },
                    { actions++ }, { actions++ }, "", false, false, null,
                    { actions++ }, { actions++ }, { actions++ }, { actions++ }, { actions++ },
                    memory, { actions++ },
                )
            }
        }
    }

    private fun row(id: Int) = compose.onNode(hasText(compose.activity.getString(id)) and hasClickAction())
    private fun touch(id: Int) = row(id).performScrollTo().performTouchInput { click() }
    private fun unchanged() {
        assertEquals(original, settings.value)
        assertEquals(0, changes)
        assertEquals(0, actions)
    }

    private fun allGroupsByTouch() {
        show()
        for (group in SettingsGroup.entries) {
            touch(group.title)
            touch(R.string.settings_help_title)
            compose.onNode(isDialog()).assertIsDisplayed()
            compose.onNode(hasText(compose.activity.getString(group.title)) and hasAnyAncestor(isDialog()))
                .assertIsDisplayed()
            val defaults = settingHelpDefaults(compose.activity, group)
            if (defaults.isNotEmpty()) {
                compose.onNodeWithText(compose.activity.getString(R.string.settings_help_defaults, defaults))
                    .performScrollTo().assertIsDisplayed()
            }
            compose.onNode(hasText(compose.activity.getString(R.string.back)) and hasClickAction() and hasAnyAncestor(isDialog()))
                .performTouchInput { click() }
            compose.onAllNodes(isDialog()).assertCountEquals(0)
            unchanged()
            // Return from the group to the existing group list.
            compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
            compose.waitForIdle()
        }
    }

    @Test @Config(qualifiers = "en-port")
    fun englishTouchHelpCoversEveryExistingGroupWithoutChanges() = allGroupsByTouch()

    @Test @Config(qualifiers = "ru-port")
    fun russianTouchHelpCoversEveryExistingGroupWithoutChanges() = allGroupsByTouch()

    private fun scrollPlayerHelpWithRemote() {
        val scroll = compose.onNode(hasScrollAction() and hasAnyAncestor(isDialog()))
        fun range() = scroll.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
        scroll.assertIsFocused()
        assertTrue("Player help must overflow the dialog", range().maxValue() > 0f)
        val initial = range().value()
        scroll.performKeyInput { pressKey(Key.DirectionDown) }
        compose.waitForIdle()
        assertTrue("D-pad Down must scroll the focused help", range().value() > initial)
        var steps = 0
        while (range().value() < range().maxValue() && steps++ < 120) {
            scroll.performKeyInput { pressKey(Key.DirectionDown) }
            compose.waitForIdle()
        }
        assertEquals("D-pad must reach the last line", range().maxValue(), range().value(), 1f)
        scroll.assertIsFocused()
        val bottom = range().value()
        scroll.performKeyInput { pressKey(Key.DirectionUp) }
        compose.waitForIdle()
        assertTrue("D-pad Up must scroll back", range().value() < bottom)
        unchanged()
    }

    private fun remoteHelpReturnsFocus() {
        show()
        for (group in listOf(SettingsGroup.PLAYER, SettingsGroup.EPG)) {
            touch(group.title)
            row(R.string.settings_help_title).assertIsFocused()
                .performKeyInput { pressKey(Key.DirectionCenter) }
            compose.onNode(isDialog()).assertIsDisplayed()
            if (group == SettingsGroup.PLAYER) scrollPlayerHelpWithRemote()
            // Deliver Android Back to the actual dialog window, rather than the Activity behind it.
            compose.runOnUiThread {
                val dialog = ShadowDialog.getLatestDialog()
                dialog.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK))
                dialog.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK))
            }
            compose.waitForIdle()
            compose.onAllNodes(isDialog()).assertCountEquals(0)
            row(R.string.settings_help_title).assertIsFocused()
            unchanged()
            if (group == SettingsGroup.PLAYER) row(R.string.settings_player_give_up).performScrollTo().assertIsDisplayed()
            else row(R.string.epg_settings_days).performScrollTo().assertIsDisplayed()
            compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
            compose.waitForIdle()
        }
    }

    @Test fun englishRemoteHelpClosesWithBackAndRestoresFocus() = remoteHelpReturnsFocus()

    @Test @Config(qualifiers = "ru-land-television")
    fun russianRemoteHelpClosesWithBackAndRestoresFocus() = remoteHelpReturnsFocus()

    @Test fun recommendationsUseFreshModelValuesInsteadOfCurrentSettings() {
        val ctx = compose.activity
        val d = Settings()
        val player = settingHelpDefaults(ctx, SettingsGroup.PLAYER)
        assertTrue(player.contains(ctx.getString(R.string.settings_help_seconds, d.playerPrebufferSeconds)))
        assertTrue(player.contains(ctx.getString(R.string.settings_help_seconds, d.playerMinBufferSeconds)))
        assertTrue(settingHelpDefaults(ctx, SettingsGroup.EPG).contains(app.iptvplayer.ui.daysText(ctx, d.epgDays)))
        unchanged()
    }
}
