package app.iptvplayer

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import app.iptvplayer.core.model.Channel
import app.iptvplayer.core.model.ChannelItem
import app.iptvplayer.core.model.Programme
import app.iptvplayer.ui.AppTheme
import app.iptvplayer.ui.ChannelRow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-land")
class LiveBadgesUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun row(quality: String?, country: String?, tall: Boolean, guide: Boolean = false) {
        compose.setContent {
            AppTheme {
                ChannelRow(
                    ChannelItem(Channel("News", "http://synthetic", "Group", quality = quality, country = country,
                        archiveDays = 2), 1, true, false,
                        now = if (guide) Programme(0, 120000, "Programme") else null),
                    selected = false, now = 0, tall = tall, modifier = Modifier.width(360.dp),
                    onFocus = {}, onClick = {}, onLongClick = {},
                )
            }
        }
        compose.onNodeWithText("News").assertIsDisplayed()
    }

    @Test fun tvRowShowsBothBadgesAlongsideGuide() {
        row("HD", "RU", tall = false, guide = true)
        compose.onNodeWithContentDescription("Quality: HD", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("Country: RU", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Programme", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test fun phoneRowShowsCountryWithoutQuality() {
        row(null, "US", tall = true)
        compose.onNodeWithContentDescription("Country: US", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("HD", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test fun qualityWithoutCountry() {
        row("4K", null, tall = false)
        compose.onNodeWithContentDescription("Quality: 4K", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test fun missingTagsKeepPlainRow() {
        row(null, null, tall = false)
        compose.onNodeWithText("HD", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("RU", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test fun blankTagsKeepPlainPhoneRow() {
        row(" ", "", tall = true)
        compose.onNodeWithContentDescription("Quality:  ", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("Country: ", useUnmergedTree = true).assertDoesNotExist()
    }
}
