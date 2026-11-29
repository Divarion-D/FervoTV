package app.iptvplayer

import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.test.platform.app.InstrumentationRegistry
import app.iptvplayer.core.Repository
import app.iptvplayer.core.db.AppDb
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement

/** Outside Compose's rule: its Activity closes (and releases the player) before fixture reset. */
class BoundedDeviceRule(private val homeVisibleOnPhone: Boolean = false) : TestRule {
    var tv: Boolean = false
        private set

    override fun apply(base: Statement, description: Description): Statement = object : Statement() {
        override fun evaluate() {
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            val context = instrumentation.targetContext
            requireUiTestPackage(context.packageName)
            check(instrumentation.context.packageName == "$UI_TEST_PACKAGE.test") { "Unexpected instrumentation package" }
            val rawMode = (context.getSystemService(Context.UI_MODE_SERVICE) as UiModeManager).currentModeType
            check(rawMode in setOf(Configuration.UI_MODE_TYPE_NORMAL, Configuration.UI_MODE_TYPE_TELEVISION)) {
                "Expected a phone or television Android UI mode"
            }
            val expected = InstrumentationRegistry.getArguments().getString("expectedMode")
            withUiModeOverride(context, expected) {
                tv = requireUiDeviceMode(
                    expected,
                    rawMode == Configuration.UI_MODE_TYPE_TELEVISION,
                    context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK),
                    context.isTv(),
                )
                UiFixtures.withFixture(context, "http://127.0.0.1:8765", AppDb.get(context)) {
                    if (homeVisibleOnPhone && !tv) {
                        Repository(context).apply { settings = settings.copy(homeVisible = true) }
                    }
                    @Suppress("DEPRECATION")
                    val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
                    check(context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putString("seenVersion", version).commit())
                    withUiDeadline(240_000) { base.evaluate() }
                }
            }
        }
    }
}
