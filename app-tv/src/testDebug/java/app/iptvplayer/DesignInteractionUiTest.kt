package app.iptvplayer

import android.app.UiModeManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.test.ext.junit.rules.ActivityScenarioRule
import org.robolectric.shadows.ShadowDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import app.iptvplayer.core.model.Settings
import app.iptvplayer.core.player.PlayerMemory
import app.iptvplayer.ui.AppTheme
import app.iptvplayer.ui.SettingsScreen
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "en-w360dp-h800dp-port-mdpi")
class DesignInteractionUiTest {
    @get:Rule(order = 0) val input = RemoteInputModeRule { it.methodName.startsWith("television") }
    @get:Rule(order = 1) val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun portraitSettingsAfterTouchAndBack() = settingsRoundTrip(false, "portrait")

    @Test
    @Config(qualifiers = "en-w800dp-h360dp-land-mdpi")
    fun landscapeSettingsAfterTouchAndBack() = settingsRoundTrip(false, "landscape")

    @Test
    @Config(qualifiers = "en-w1280dp-h720dp-land-television-mdpi")
    fun televisionSettingsAfterOkAndBack() = settingsRoundTrip(true, "television")

    @Test fun portraitMoreAfterTouchAndBack() = moreRoundTrip(false, "portrait")

    @Test
    @Config(qualifiers = "en-w800dp-h360dp-land-mdpi")
    fun landscapeMoreAfterTouchAndBack() = moreRoundTrip(false, "landscape")

    @Test
    @Config(qualifiers = "en-w1280dp-h720dp-land-television-mdpi")
    fun televisionMoreAfterRailOkAndBack() = moreRoundTrip(true, "television")

    private fun moreRoundTrip(tv: Boolean, layout: String) {
        val manager = compose.activity.getSystemService(UiModeManager::class.java)
        val previous = manager.currentModeType
        shadowOf(manager).setCurrentModeType(if (tv) Configuration.UI_MODE_TYPE_TELEVISION else Configuration.UI_MODE_TYPE_NORMAL)
        val database = androidx.room.Room.inMemoryDatabaseBuilder(compose.activity,
            app.iptvplayer.core.db.AppDb::class.java).allowMainThreadQueries().build()
        try {
            val repo = app.iptvplayer.core.Repository(compose.activity, database)
            compose.setContent {
                AppTheme {
                    app.iptvplayer.ui.MoreScreen(repo, app.iptvplayer.core.model.Source.M3u("https://example.invalid/list.m3u"),
                        "Synthetic source", true, null, app.iptvplayer.core.model.VodKind.entries.toSet(), true, null,
                        onSection = {}, onJump = { _, _ -> }, onOpenSettings = {}, onBack = {})
                }
            }
            val favorites = compose.onNode(hasText(compose.activity.getString(R.string.more_favorites)) and hasClickAction())
            val history = compose.onNode(hasText(compose.activity.getString(R.string.more_history)) and hasClickAction())
            val settings = compose.onNode(hasText(compose.activity.getString(R.string.section_settings)) and hasClickAction())
            val nav = if (layout == "portrait") compose.onNode(hasText(compose.activity.getString(R.string.section_more)) and hasClickAction())
                else compose.onNodeWithContentDescription(compose.activity.getString(R.string.section_more))
            compose.saveCheckpoint("more-$layout-list")
            compose.assertTargets(favorites, history, settings, nav)
            val listBounds = favorites.getUnclippedBoundsInRoot()
            val navBounds = nav.getUnclippedBoundsInRoot()
            assertTrue("Navigation must not cover More content", if (layout == "portrait")
                navBounds.top >= settings.getUnclippedBoundsInRoot().bottom else navBounds.right <= listBounds.left)
            if (tv) {
                favorites.assertIsFocused()
                compose.onRoot().performKeyInput { pressKey(Key.DirectionLeft) }
                compose.saveCheckpoint("more-$layout-after-left")
                compose.onNode(isFocused() and SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.Selected))
                    .assertIsDisplayed()
                // Left enters the nearest rail row; More is pinned at the bottom.
                repeat(8) {
                    if (compose.onAllNodes(hasContentDescription(compose.activity.getString(R.string.section_more)) and isFocused())
                            .fetchSemanticsNodes().isEmpty()) {
                        compose.onRoot().performKeyInput { pressKey(Key.DirectionDown) }
                    }
                }
                nav.assertIsFocused()
                compose.onRoot().performKeyInput { pressKey(Key.DirectionRight) }
                favorites.assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
            } else favorites.performTouchInput { click() }
            compose.saveCheckpoint("more-$layout-favorites")
            compose.onNodeWithText(compose.activity.getString(R.string.favorites_empty)).assertIsDisplayed()
            compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
            compose.saveCheckpoint("more-$layout-after-back")
            compose.assertTargets(favorites, history, settings, nav)
            if (tv) favorites.assertIsFocused()
        } finally {
            // Cancel real Paging/Room collectors before closing this test's private database.
            compose.runOnUiThread {
                val content = compose.activity.findViewById<android.view.ViewGroup>(android.R.id.content)
                (content.getChildAt(0) as? androidx.compose.ui.platform.ComposeView)?.disposeComposition()
            }
            database.close()
            shadowOf(manager).setCurrentModeType(previous)
        }
    }

    private fun settingsRoundTrip(tv: Boolean, layout: String) {
        val mode = shadowOf(compose.activity.getSystemService(UiModeManager::class.java))
        val previous = compose.activity.getSystemService(UiModeManager::class.java).currentModeType
        mode.setCurrentModeType(if (tv) Configuration.UI_MODE_TYPE_TELEVISION else Configuration.UI_MODE_TYPE_NORMAL)
        try {
            var settings by mutableStateOf(Settings())
            compose.setContent {
                AppTheme {
                    SettingsScreen(settings, "", "", "", false, { settings = it }, {}, {},
                        "", false, false, null, {}, {}, {}, {}, {}, PlayerMemory(compose.activity), {})
                }
            }
            val player = compose.onNode(hasText(compose.activity.getString(R.string.settings_player)) and hasClickAction())
            if (tv) {
                // Enter using actual remote traversal; never repair missing application focus.
                compose.onRoot().performKeyInput { pressKey(Key.DirectionDown) }
                repeat(12) {
                    if (compose.onAllNodes(isFocused() and hasText(compose.activity.getString(R.string.settings_player)))
                            .fetchSemanticsNodes().isEmpty()) {
                        compose.onRoot().performKeyInput { pressKey(Key.DirectionDown) }
                    }
                }
                compose.saveCheckpoint("settings-$layout-before-ok")
                player.assertIsFocused()
                player.performKeyInput { pressKey(Key.DirectionCenter) }
            } else {
                player.performScrollTo()
                compose.saveCheckpoint("settings-$layout-before-tap")
                compose.assertTargets(player)
                player.performTouchInput { click() }
            }
            val help = compose.onNode(hasText(compose.activity.getString(R.string.settings_help_title)) and hasClickAction())
            compose.saveCheckpoint("settings-$layout-subpage")
            compose.assertTargets(help)
            if (tv) help.assertIsFocused()
            compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
            compose.saveCheckpoint("settings-$layout-after-back")
            if (tv) player.assertIsFocused()
            compose.assertTargets(player)
        } finally { mode.setCurrentModeType(previous) }
    }
}

// Checkpoints are review artifacts, not pixel-golden assertions or visual acceptance.
internal fun AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity>.saveCheckpoint(
    name: String, root: SemanticsMatcher = isRoot(),
) {
    val directory = File("build/f30-checkpoints").apply { mkdirs() }
    directory.resolve("$name.txt").writeText(onNode(root).printToString())
    val dialog = onAllNodes(isDialog()).fetchSemanticsNodes().isNotEmpty()
    runOnUiThread {
        val view = if (dialog)
            ShadowDialog.getLatestDialog().window!!.decorView else activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        directory.resolve("$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }
}

internal fun ComposeContentTestRule.assertTargets(vararg targets: SemanticsNodeInteraction) {
    val viewport = onRoot().getUnclippedBoundsInRoot()
    val bounds = targets.map {
        it.assertIsDisplayed()
        it.getUnclippedBoundsInRoot().also { b ->
            assertTrue("Touch target must be >=48dp: $b", b.right - b.left >= 48.dp && b.bottom - b.top >= 48.dp)
            assertTrue("Target outside viewport: $b in $viewport", b.left >= viewport.left && b.top >= viewport.top &&
                b.right <= viewport.right && b.bottom <= viewport.bottom)
        }
    }
    bounds.forEachIndexed { index, a ->
        bounds.drop(index + 1).forEach { b ->
            assertTrue("Targets overlap: $a / $b", a.right <= b.left || b.right <= a.left || a.bottom <= b.top || b.bottom <= a.top)
        }
    }
}
