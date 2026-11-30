package app.iptvplayer

import android.view.KeyEvent
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.pressKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalTestApi::class)
class NavigationUiTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @get:Rule(order = 0)
    val fixture = BoundedDeviceRule()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun tab(text: String) =
        hasText(text) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)

    private fun channel(text: String) =
        hasText(text) and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)

    @Test
    fun navigatesWithTheDeviceInputMode() {
        val tv = fixture.tv
        if (tv) {
            remoteMovesFocusBetweenLiveChannels()
        } else {
            touchMovesFromLiveToMoreAndBack()
        }
    }

    private fun key(code: Int) {
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(code)
        compose.waitForIdle()
    }

    @Test
    fun searchBackRestoresTheLiveList() {
        val hint = context.getString(R.string.search_channels)
        compose.waitUntil(10_000) { compose.onAllNodes(hasText(hint)).fetchSemanticsNodes().isNotEmpty() }
        if (fixture.tv) {
            // Reach the search pill with the remote, without requesting focus directly.
            repeat(12) {
                if (compose.onAllNodes(hasText(hint) and isFocused()).fetchSemanticsNodes().isEmpty()) {
                    key(KeyEvent.KEYCODE_DPAD_UP)
                }
            }
            repeat(8) {
                if (compose.onAllNodes(hasText(hint) and isFocused()).fetchSemanticsNodes().isEmpty()) key(KeyEvent.KEYCODE_DPAD_LEFT)
            }
            compose.onNodeWithText(hint).assertIsFocused()
            compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)
            key(KeyEvent.KEYCODE_DPAD_CENTER)
        } else {
            compose.onNodeWithText(hint).performTouchInput { click() }
        }
        compose.waitUntil(5_000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size == 1 }
        InstrumentationRegistry.getInstrumentation().sendStringSync("Channel 24")
        // IME Back and application Back can be separate events on a real phone.
        repeat(2) {
            if (compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty()) key(KeyEvent.KEYCODE_BACK)
        }
        compose.waitUntil(10_000) { compose.onAllNodes(channel("Channel 24")).fetchSemanticsNodes().isNotEmpty() }
        if (fixture.tv) {
            key(KeyEvent.KEYCODE_DPAD_DOWN)
            compose.onNode(channel("Channel 24")).assertIsFocused()
        }
        key(KeyEvent.KEYCODE_BACK)
        compose.waitUntil(10_000) { compose.onAllNodes(channel("Test MP4")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(hint).assertIsDisplayed()
        if (fixture.tv) compose.onNodeWithText(hint).assertIsFocused()
    }

    private fun touchMovesFromLiveToMoreAndBack() {
        val configuration = context.resources.configuration
        assertFalse(
            "Phone UI job must use the narrow layout",
            configuration.screenWidthDp >= 600 && configuration.screenWidthDp > configuration.screenHeightDp,
        )
        val live = tab(context.getString(R.string.section_live))
        val more = tab(context.getString(R.string.section_more))

        compose.waitUntil(10_000) { compose.onAllNodes(live).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(live).assertIsSelected()
        compose.onNode(more).performTouchInput { click() }
        compose.onNode(more).assertIsSelected()
        compose.onNodeWithText(context.getString(R.string.more_favorites)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.more_history)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.section_settings)).assertIsDisplayed()

        compose.onNode(live).performTouchInput { click() }
        compose.onNode(live).assertIsSelected()
        compose.onNodeWithText(context.getString(R.string.search_channels)).assertIsDisplayed()
    }

    private fun remoteMovesFocusBetweenLiveChannels() {
        val first = channel("Test MP4")
        val second = channel("Test MPEG-TS")

        compose.waitUntil(10_000) { compose.onAllNodes(first).fetchSemanticsNodes().isNotEmpty() }
        compose.waitUntil(10_000) { runCatching { compose.onNode(first).assertIsFocused() }.isSuccess }
        compose.onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        compose.onNode(second).assertIsFocused()

        compose.onRoot().performKeyInput {
            pressKey(Key.DirectionUp)
            pressKey(Key.DirectionCenter)
        }
        val firstPosition = context.getString(R.string.player_position, 1)
        val secondPosition = context.getString(R.string.player_position, 2)
        compose.waitUntil(10_000) { compose.onAllNodes(hasText(firstPosition)).fetchSemanticsNodes().isNotEmpty() }
        compose.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }

        val next = context.getString(R.string.channel_next)
        val previous = context.getString(R.string.channel_previous)
        compose.waitUntil(5_000) { runCatching { compose.onNodeWithContentDescription(next).fetchSemanticsNode() }.isSuccess }
        compose.onNodeWithContentDescription(next).performTouchInput { click() }
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(secondPosition)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasText("Test MPEG-TS") and hasAnySibling(hasText(secondPosition))).assertIsDisplayed()

        compose.onNodeWithContentDescription(previous).performTouchInput { click() }
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(firstPosition)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasText("Test MP4") and hasAnySibling(hasText(firstPosition))).assertIsDisplayed()

        key(KeyEvent.KEYCODE_BACK) // close controls before testing player key handling
        key(KeyEvent.KEYCODE_2)
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(secondPosition)).fetchSemanticsNodes().isNotEmpty() }
        key(KeyEvent.KEYCODE_LAST_CHANNEL)
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(firstPosition)).fetchSemanticsNodes().isNotEmpty() }
        key(KeyEvent.KEYCODE_CHANNEL_UP)
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(secondPosition)).fetchSemanticsNodes().isNotEmpty() }
        key(KeyEvent.KEYCODE_CHANNEL_DOWN)
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(firstPosition)).fetchSemanticsNodes().isNotEmpty() }
        key(KeyEvent.KEYCODE_BACK)
        try { compose.waitUntil(5_000) { compose.onAllNodes(channel("Test MP4") and isFocused()).fetchSemanticsNodes().isNotEmpty() } }
        catch (e: ComposeTimeoutException) { throw AssertionError(compose.onAllNodes(isRoot(), useUnmergedTree = true).printToString(maxDepth = 50), e) }
    }
}
