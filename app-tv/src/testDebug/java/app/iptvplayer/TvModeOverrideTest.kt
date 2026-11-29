package app.iptvplayer

import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class TvModeOverrideTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()

    @Before fun reset() {
        context.getSharedPreferences(TV_MODE_PREFS, Context.MODE_PRIVATE).edit().clear().commit()
        shadowOf(context.getSystemService(Context.UI_MODE_SERVICE) as UiModeManager)
            .setCurrentModeType(Configuration.UI_MODE_TYPE_NORMAL)
    }

    @Test fun autoPhone() {
        assertFalse(context.isTv())
    }

    @Test fun autoTv() {
        shadowOf(context.getSystemService(Context.UI_MODE_SERVICE) as UiModeManager)
            .setCurrentModeType(Configuration.UI_MODE_TYPE_TELEVISION)
        assertTrue(context.isTv())
        context.applyTvModeIntent(mode("auto"))
        assertTrue(context.isTv())
    }

    @Test fun forcedTvIsSharedByActivityContextAndTargetContext() {
        val activityContext = context.createConfigurationContext(Configuration(context.resources.configuration))
        assertTrue(activityContext.applyTvModeIntent(mode("tv")))
        assertTrue(activityContext.isTv())
        assertTrue(context.isTv())
        assertTrue(context.createConfigurationContext(Configuration()).isTv())
        val real = (context.getSystemService(Context.UI_MODE_SERVICE) as UiModeManager).currentModeType
        org.junit.Assert.assertEquals(Configuration.UI_MODE_TYPE_NORMAL, real)
    }

    @Test fun resetReturnsPhoneToAuto() {
        context.applyTvModeIntent(mode("tv"))
        assertTrue(context.applyTvModeIntent(mode("auto")))
        assertFalse(context.isTv())
    }

    @Test fun unchangedOrUnknownExtraDoesNotRequestRecreation() {
        assertFalse(context.applyTvModeIntent(mode("auto")))
        context.applyTvModeIntent(mode("tv"))
        assertFalse(context.applyTvModeIntent(mode("tv")))
        assertFalse(context.applyTvModeIntent(Intent()))
        assertFalse(context.applyTvModeIntent(mode("phone")))
        assertTrue(context.isTv())
    }

    @Test fun uiTestAllowsForcedTv() {
        assertTrue(effectiveTvMode(Configuration.UI_MODE_TYPE_NORMAL, true, "uiTest"))
    }

    @Test fun releaseIgnoresOverride() {
        assertFalse(effectiveTvMode(Configuration.UI_MODE_TYPE_NORMAL, true, "release"))
        assertTrue(effectiveTvMode(Configuration.UI_MODE_TYPE_TELEVISION, true, "release"))
    }

    @Test fun otherBuildTypesIgnoreOverride() {
        assertFalse(effectiveTvMode(Configuration.UI_MODE_TYPE_NORMAL, true, "staging"))
    }

    private fun mode(value: String) = Intent().putExtra(TV_MODE_EXTRA, value)
}
