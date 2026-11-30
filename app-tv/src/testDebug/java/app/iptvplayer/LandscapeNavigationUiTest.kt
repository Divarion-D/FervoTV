package app.iptvplayer

import android.app.UiModeManager
import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import app.iptvplayer.core.model.VodKind
import app.iptvplayer.ui.AppTheme
import app.iptvplayer.ui.Section
import app.iptvplayer.ui.SectionFrame
import app.iptvplayer.ui.label
import app.iptvplayer.ui.rememberRailFocus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w800dp-h360dp-land")
class LandscapeNavigationUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Before fun phoneMode() {
        compose.activity.getSharedPreferences(TV_MODE_PREFS, 0).edit().clear().commit()
        shadowOf(compose.activity.getSystemService(UiModeManager::class.java))
            .setCurrentModeType(Configuration.UI_MODE_TYPE_NORMAL)
    }

    private fun frame(onSelect: (Section) -> Unit = {}) {
        compose.setContent {
            AppTheme {
                var section by remember { mutableStateOf(Section.Home) }
                SectionFrame(
                    section, VodKind.entries.toSet(), true, null, "Screen", rememberRailFocus(),
                    onSection = { section = it; onSelect(it) }, onCurrent = {},
                ) { modifier -> Box(modifier.testTag("section-content")) }
            }
        }
    }

    @Test fun landscapeSectionsAreLeftOfContentAndMoreRemainsVisible() {
        frame()
        val home = compose.onNodeWithContentDescription(compose.activity.getString(R.string.section_home))
        val more = compose.onNodeWithContentDescription(compose.activity.getString(R.string.section_more))
        home.assertIsDisplayed()
        more.assertIsDisplayed()
        val content = compose.onNodeWithTag("section-content").getUnclippedBoundsInRoot()
        assertTrue(home.getUnclippedBoundsInRoot().right <= content.left)
        assertTrue(more.getUnclippedBoundsInRoot().right <= content.left)
        val homeBounds = home.getUnclippedBoundsInRoot()
        assertTrue(homeBounds.bottom - homeBounds.top >= 48.dp)
        compose.onAllNodesWithContentDescription(compose.activity.getString(R.string.section_live)).assertCountEquals(1)
    }

    @Test fun shortLandscapeRailScrollsToEverySectionAndSwitchesIt() {
        var selected: Section? = null
        frame { selected = it }
        for (section in listOf(Section.Series, Section.Search, Section.Movies, Section.Guide)) {
            compose.onNodeWithContentDescription(compose.activity.getString(section.label()))
                .performScrollTo().assertIsDisplayed().performClick()
            compose.runOnIdle { assertEquals(section, selected) }
        }
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.section_more))
            .assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(Section.More, selected) }
    }

    @Test
    @Config(qualifiers = "en-w360dp-h800dp-port")
    fun portraitKeepsNavigationBelowContent() {
        frame()
        val content = compose.onNodeWithTag("section-content").getUnclippedBoundsInRoot()
        val home = compose.onNodeWithText(compose.activity.getString(R.string.section_home))
        home.assertIsDisplayed()
        assertTrue(home.getUnclippedBoundsInRoot().top >= content.bottom)
    }
}
