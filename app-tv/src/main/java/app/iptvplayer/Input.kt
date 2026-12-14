package app.iptvplayer

import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
internal const val TV_MODE_EXTRA = "app.iptvplayer.TV_MODE"
internal const val TV_MODE_PREFS = "tv-mode-override"

internal fun effectiveTvMode(realDeviceMode: Int, forcedTv: Boolean, buildType: String): Boolean =
    realDeviceMode == Configuration.UI_MODE_TYPE_TELEVISION ||
        (buildType in listOf("debug", "uiTest") && forcedTv)

fun Context.isTv(): Boolean = effectiveTvMode(
    (getSystemService(Context.UI_MODE_SERVICE) as UiModeManager).currentModeType,
    BuildConfig.BUILD_TYPE in listOf("debug", "uiTest") &&
        getSharedPreferences(TV_MODE_PREFS, Context.MODE_PRIVATE).getBoolean("forcedTv", false),
    BuildConfig.BUILD_TYPE,
)

/** Shared with instrumentation targetContext; callers recreate the Activity after a change. */
internal fun Context.applyTvModeIntent(intent: Intent): Boolean {
    if (BuildConfig.BUILD_TYPE !in listOf("debug", "uiTest")) return false
    val forcedTv = when (intent.getStringExtra(TV_MODE_EXTRA)) {
        "tv" -> true
        "auto" -> false
        else -> return false
    }
    val prefs = getSharedPreferences(TV_MODE_PREFS, Context.MODE_PRIVATE)
    if (prefs.getBoolean("forcedTv", false) == forcedTv) return false
    prefs.edit().putBoolean("forcedTv", forcedTv).apply()
    return true
}
