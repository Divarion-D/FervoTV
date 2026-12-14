package app.iptvplayer

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class UiTestPackageTest {
    @Test
    fun acceptsOnlyUiTestPackage() {
        requireUiTestPackage(UI_TEST_PACKAGE)
        requireUiTestPackage(F79_UI_TEST_PACKAGE)

        listOf(
            "io.github.divarion_d.fervotv",
            "io.github.divarion_d.fervotv.debug",
            "io.github.divarion_d.fervotv.uitest.other",
            "io.github.divarion_d.fervotv.uitest.f79.other",
        ).forEach { packageName ->
            assertThrows(IllegalArgumentException::class.java) { requireUiTestPackage(packageName) }
        }
    }

    @Test
    fun distinguishesNativeTvFromPhoneForcedTv() {
        assertFalse(requireUiDeviceMode("phone", false, false, false))
        assertTrue(requireUiDeviceMode("tv", true, true, true))
        assertTrue(requireUiDeviceMode("phone-forced-tv", false, false, true))
        assertThrows(IllegalStateException::class.java) { requireUiDeviceMode("tv", false, false, true) }
        assertThrows(IllegalStateException::class.java) { requireUiDeviceMode("tv", true, false, true) }
        assertThrows(IllegalStateException::class.java) { requireUiDeviceMode("phone-forced-tv", true, true, true) }
        assertThrows(IllegalStateException::class.java) { requireUiDeviceMode("phone-forced-tv", false, false, false) }
        assertThrows(IllegalStateException::class.java) { requireUiDeviceMode(null, false, false, true) }
        assertThrows(IllegalArgumentException::class.java) { requireUiDeviceMode("auto", false, false, false) }
    }
}
