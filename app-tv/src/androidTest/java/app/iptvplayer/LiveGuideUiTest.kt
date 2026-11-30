package app.iptvplayer

import android.view.KeyEvent
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.longClick
import app.iptvplayer.core.Repository
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertTrue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.pressKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalTestApi::class)
class LiveGuideUiTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @get:Rule(order = 0)
    val fixture = BoundedDeviceRule()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun tab(text: String) =
        (hasText(text) or hasContentDescription(text)) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)

    private fun channel(text: String) =
        hasText(text) and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)

    private fun category(text: String) =
        hasText(text) and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)

    private fun pressBack() {
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.waitForIdle()
    }

    @Test
    fun switchesBetweenLiveAndGuideWithTheDeviceInputMode() {
        val tv = fixture.tv
        if (tv) remoteSwitchesBetweenLiveAndGuide() else touchSwitchesBetweenLiveAndGuide()
    }

    private fun key(code: Int) {
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(code)
        compose.waitForIdle()
    }

    private fun awaitFocused(node: SemanticsNodeInteraction) {
        try { compose.waitUntil(5_000) { runCatching { node.assertIsFocused() }.isSuccess } }
        catch (e: ComposeTimeoutException) { throw AssertionError(compose.onRoot(useUnmergedTree = true).printToString(maxDepth = 50), e) }
    }

    private fun choose(text: String) {
        val action = hasText(text) and hasClickAction()
        if (fixture.tv) {
            repeat(24) {
                if (compose.onAllNodes(action and isFocused()).fetchSemanticsNodes().isNotEmpty()) {
                    key(KeyEvent.KEYCODE_DPAD_CENTER)
                    return
                }
                key(KeyEvent.KEYCODE_DPAD_DOWN)
            }
            error("Remote could not reach $text\n" + compose.onRoot(useUnmergedTree = true).printToString())
        } else {
            compose.waitUntil(5_000) { compose.onAllNodes(action).fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(action).performTouchInput { click() }
        }
    }

    @Test
    fun channelMenuFavoritesHiddenResetAndReorderCancel() {
        val repo = Repository(context)
        val source = checkNotNull(repo.source)
        val channelKey = "http://127.0.0.1:8765/live/mp4"
        val first = channel("Test MP4")
        fun openMenu() {
            if (fixture.tv) {
                compose.waitUntil(5_000) { compose.onAllNodes(first and isFocused()).fetchSemanticsNodes().isNotEmpty() }
                key(KeyEvent.KEYCODE_MENU)
            } else compose.onNode(first).performTouchInput { longClick() }
        }
        compose.waitUntil(10_000) { compose.onAllNodes(first).fetchSemanticsNodes().isNotEmpty() }
        openMenu()
        choose(context.getString(R.string.favorite_add))
        compose.waitUntil(5_000) { runBlocking { repo.channel(source, channelKey)?.favorite == true } }
        openMenu()
        choose(context.getString(R.string.hide))
        compose.waitUntil(5_000) { runBlocking { repo.channel(source, channelKey)?.hidden == true } }
        compose.waitUntil(5_000) { compose.onAllNodes(first).fetchSemanticsNodes().isEmpty() }

        val all = category(context.getString(R.string.group_all))
        if (fixture.tv) {
            pressBack()
            awaitFocused(compose.onNode(all))
            key(KeyEvent.KEYCODE_MENU)
            awaitFocused(compose.onNode(hasText(context.getString(R.string.reset_all)) and hasClickAction()))
        } else compose.onNode(all).performTouchInput { longClick() }
        choose(context.getString(R.string.show_hidden))
        compose.waitUntil(5_000) { compose.onAllNodes(first).fetchSemanticsNodes().isNotEmpty() }
        if (fixture.tv) key(KeyEvent.KEYCODE_MENU)
        else compose.onNode(all).performTouchInput { longClick() }
        choose(context.getString(R.string.reset_all))
        compose.waitUntil(5_000) { compose.onAllNodes(isDialog()).fetchSemanticsNodes().isNotEmpty() }
        // Confirmation has a separate focus order from the vertical action sheet.
        if (fixture.tv) {
            key(KeyEvent.KEYCODE_DPAD_RIGHT)
            key(KeyEvent.KEYCODE_DPAD_CENTER)
        } else choose(context.getString(R.string.reset))
        compose.waitUntil(5_000) { runBlocking { repo.channel(source, channelKey)?.hidden == false } }
        assertTrue("Reset must preserve favorites", runBlocking { repo.channel(source, channelKey)?.favorite == true })

        // Reorder is offered for a concrete category, not the aggregate All list.
        val formats = category("Formats")
        if (fixture.tv) {
            repeat(12) {
                if (compose.onAllNodes(formats and isFocused()).fetchSemanticsNodes().isEmpty()) key(KeyEvent.KEYCODE_DPAD_DOWN)
            }
            compose.onNode(formats).assertIsFocused()
            key(KeyEvent.KEYCODE_MENU)
        } else compose.onNode(formats).performTouchInput { longClick() }
        choose(context.getString(R.string.fav_move))
        compose.waitUntil(5_000) { compose.onAllNodes(isDialog()).fetchSemanticsNodes().isNotEmpty() }
        if (fixture.tv) {
            key(KeyEvent.KEYCODE_DPAD_CENTER)
            key(KeyEvent.KEYCODE_DPAD_DOWN)
        }
        pressBack() // cancel the draft, retaining the persisted order
        compose.waitUntil(5_000) { compose.onAllNodes(isDialog()).fetchSemanticsNodes().isEmpty() }
        val categories = runBlocking { repo.categories(source, true).first() }
        org.junit.Assert.assertEquals(listOf("Formats", "Edge cases", "Sports", "News"), categories.map { it.name })
    }

    private fun touchSwitchesBetweenLiveAndGuide() {
        val live = tab(context.getString(R.string.section_live))
        val guide = tab(context.getString(R.string.section_guide))

        compose.waitUntil(10_000) { compose.onAllNodes(live).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(guide).performTouchInput { click() }
        try { compose.onNode(guide).assertIsSelected() }
        catch (e: AssertionError) { throw AssertionError(compose.onRoot(useUnmergedTree = true).printToString(), e) }
        compose.onNodeWithText(context.getString(R.string.guide_none_title)).assertIsDisplayed()

        compose.onNode(live).performTouchInput { click() }
        try { compose.onNode(live).assertIsSelected() }
        catch (e: AssertionError) { throw AssertionError(compose.onRoot(useUnmergedTree = true).printToString(), e) }
        compose.onNode(channel("Test MP4")).assertIsDisplayed()
    }

    private fun remoteSwitchesBetweenLiveAndGuide() {
        val liveText = context.getString(R.string.section_live)
        val guideText = context.getString(R.string.section_guide)
        val live = tab(liveText)
        val guide = tab(guideText)
        val first = channel("Test MP4")

        compose.waitUntil(10_000) { compose.onAllNodes(first).fetchSemanticsNodes().isNotEmpty() }
        compose.waitUntil(10_000) { runCatching { compose.onNode(first).assertIsFocused() }.isSuccess }
        pressBack()
        compose.waitUntil(5_000) {
            runCatching { compose.onNode(category(context.getString(R.string.group_all))).assertIsFocused() }.isSuccess
        }
        pressBack()
        awaitFocused(compose.onNodeWithContentDescription(liveText))
        compose.onRoot().performKeyInput {
            pressKey(Key.DirectionDown)
            pressKey(Key.DirectionCenter)
        }
        try { compose.onNode(guide).assertIsSelected() }
        catch (e: AssertionError) { throw AssertionError(compose.onRoot(useUnmergedTree = true).printToString(), e) }
        compose.onNodeWithText(context.getString(R.string.guide_none_title)).assertIsDisplayed()

        pressBack()
        awaitFocused(compose.onNodeWithContentDescription(guideText))
        compose.onRoot().performKeyInput {
            pressKey(Key.DirectionUp)
            pressKey(Key.DirectionCenter)
        }
        try { compose.onNode(live).assertIsSelected() }
        catch (e: AssertionError) { throw AssertionError(compose.onRoot(useUnmergedTree = true).printToString(), e) }
        compose.onNode(channel("Test MP4")).assertIsDisplayed()
    }
}
