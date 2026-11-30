package app.iptvplayer

import android.content.Intent
import android.content.ContextWrapper
import android.content.ActivityNotFoundException
import app.iptvplayer.ui.openExternalPlayer
import org.robolectric.RuntimeEnvironment
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import app.iptvplayer.core.player.PlayItem
import app.iptvplayer.ui.externalPlayerIntent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ExternalPlayerTest {
    @Test fun vodIntentCarriesBestEffortPositionAndTitle() {
        val intent = externalPlayerIntent(PlayItem("https://example.test/movie.mp4", live = false), 12_345, "Movie")
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("https://example.test/movie.mp4", intent.dataString)
        assertEquals("video/*", intent.type)
        assertEquals(12_345L, intent.getLongExtra("position", -1))
        assertEquals("Movie", intent.getStringExtra(Intent.EXTRA_TITLE))
    }

    @Test fun liveIntentDoesNotInventAStartPosition() {
        assertFalse(externalPlayerIntent(PlayItem("https://example.test/live"), 500).hasExtra("position"))
    }

    @Test fun contentIntentGrantsReadAccessWithoutGrantingWriteOrLeakingSubtitles() {
        val intent = externalPlayerIntent(PlayItem("content://media/video/42", live = false, subtitleUrl = "content://private/subtitle"))
        assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertEquals(0, intent.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        assertEquals(intent.data, intent.clipData!!.getItemAt(0).uri)
        assertEquals(1, intent.clipData!!.itemCount)
    }

    @Test fun drmCannotBypassTheGuardViaSettingsOrMenus() {
        val base = PlayItem("https://example.test/live")
        listOf(base.copy(drmLicenseUrl = "https://example.test/license"), base.copy(drmScheme = "widevine")).forEach { item ->
            assertThrows(IllegalArgumentException::class.java) { externalPlayerIntent(item) }
            assertFalse(openExternalPlayer(RuntimeEnvironment.getApplication(), item))
        }
    }

    @Test fun missingHandlerAndSecurityFailureLeaveInternalPlaybackAvailable() {
        listOf(ActivityNotFoundException(), SecurityException()).forEach { failure ->
            val context = object : ContextWrapper(RuntimeEnvironment.getApplication()) {
                override fun startActivity(intent: Intent) { throw failure }
            }
            assertFalse(openExternalPlayer(context, PlayItem("https://example.test/live")))
        }
    }

}
