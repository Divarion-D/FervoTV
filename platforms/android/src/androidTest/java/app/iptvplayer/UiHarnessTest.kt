package app.iptvplayer

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.Rule

class UiHarnessTest {
    @get:Rule
    val lifecycle = BoundedDeviceRule()

    @Test
    fun targetPackageIsIsolated() {
        val packageName = InstrumentationRegistry.getInstrumentation().targetContext.packageName
        requireUiTestPackage(packageName)
    }
}
