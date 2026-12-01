package app.iptvplayer.core.player

import android.app.Activity
import android.view.Display
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDisplayManager

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [25, 34])
class DisplayPolicyTest {
    private fun mode(id: Int, w: Int, h: Int, hz: Float): Display.Mode =
        Display.Mode::class.java.getConstructor(Int::class.javaPrimitiveType, Int::class.javaPrimitiveType,
            Int::class.javaPrimitiveType, Float::class.javaPrimitiveType).newInstance(id, w, h, hz)

    @Test fun onlyAdvertisedAlternativesAreSelectedAndIdsAreNotPersisted() {
        val choices = listOf(DisplayChoice(2, 1920, 1080, 50f), DisplayChoice(3, 3840, 2160, 60f))
        assertNull(DisplayPolicy.select(choices, ""))
        assertNull(DisplayPolicy.select(choices, "1920x1080@120.0"))
        assertNull(DisplayPolicy.select(choices.take(1), choices[0].key))
        assertEquals(2, DisplayPolicy.select(choices, "1920x1080@50.0")?.id)
        assertEquals(9, DisplayPolicy.select(listOf(choices[0].copy(id = 9), choices[1]), choices[0].key)?.id)
    }

    @Test fun windowModeRestoresPreviousPreferenceAndRespectsNewOwner() {
        Robolectric.buildActivity(Activity::class.java).setup().use { activity ->
            val window = activity.get().window
            @Suppress("DEPRECATION") val display = window.windowManager.defaultDisplay
            ShadowDisplayManager.setSupportedModes(display.displayId, mode(1, 1920, 1080, 60f), mode(2, 1920, 1080, 50f))
            val request = DisplayModeRequest(window)
            assertFalse(request.apply(""))
            assertTrue(request.apply("1920x1080@50.0"))
            assertEquals(2, window.attributes.preferredDisplayModeId)
            assertFalse(request.apply("1920x1080@50.0"))
            request.restore()
            assertEquals(0, window.attributes.preferredDisplayModeId)
            assertTrue(request.apply("1920x1080@50.0"))
            window.attributes = window.attributes.apply { preferredDisplayModeId = 1 }
            request.restore()
            assertEquals(1, window.attributes.preferredDisplayModeId)
        }
    }

    @Test fun engineReceivesStereoAndBoundedPauseHonorsUserPauseAndDetach() {
        Robolectric.buildActivity(Activity::class.java).setup().use { activity ->
            val context = activity.get()
            val window = context.window
            @Suppress("DEPRECATION") val display = window.windowManager.defaultDisplay
            ShadowDisplayManager.setSupportedModes(display.displayId, display.mode, mode(1, 1920, 1080, 60f), mode(2, 1920, 1080, 50f))
            for (stereo in listOf(false, true)) {
                val engine = ExoEngine(context, PlaybackConfig(stereo = stereo, displayMode = "1920x1080@50.0", displayPauseMs = 500), window)
                try {
                    val exo = ExoEngine::class.java.getDeclaredField("exo").apply { isAccessible = true }.get(engine) as androidx.media3.exoplayer.ExoPlayer
                    engine.play(PlayItem("http://127.0.0.1:1/film", live = false))
                    assertEquals(if (stereo) 2 else Int.MAX_VALUE, exo.trackSelectionParameters.maxAudioChannelCount)
                    engine.setVideoView(android.view.SurfaceView(context))
                    assertFalse(exo.playWhenReady)
                    engine.pause()
                    org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(600))
                    assertFalse(exo.playWhenReady)
                    assertTrue(engine.state.value.paused)
                    engine.setVideoView(null)
                    assertEquals(0, window.attributes.preferredDisplayModeId)
                    engine.resume()
                    engine.setVideoView(android.view.SurfaceView(context))
                    assertFalse(exo.playWhenReady)
                    engine.setVideoView(null)
                    assertTrue(exo.playWhenReady)
                } finally { engine.release() }
                assertEquals(0, window.attributes.preferredDisplayModeId)
            }
        }
    }

    @Test fun sharedSessionDefersDisplayChangeUntilPlayAndPreservesPauseOnReconfigure() {
        Robolectric.buildActivity(Activity::class.java).setup().use { activity ->
            val context = activity.get()
            val window = context.window
            @Suppress("DEPRECATION") val display = window.windowManager.defaultDisplay
            ShadowDisplayManager.setSupportedModes(display.displayId, display.mode, mode(1, 1920, 1080, 60f), mode(2, 1920, 1080, 50f))
            for (paused in listOf(false, true)) {
                var engine = ExoEngine(context, PlaybackConfig(displayMode = "1920x1080@60.0", displayPauseMs = 500), window)
                val session = PlayerSession { engine }
                fun exo() = ExoEngine::class.java.getDeclaredField("exo").apply { isAccessible = true }
                    .get(engine) as androidx.media3.exoplayer.ExoPlayer
                try {
                    session.setVideoView(android.view.SurfaceView(context))
                    assertEquals(0, window.attributes.preferredDisplayModeId)
                    session.open(PlayItem("http://127.0.0.1:1/film", live = false))
                    assertEquals(1, window.attributes.preferredDisplayModeId)
                    assertFalse(exo().playWhenReady)
                    org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(600))
                    assertTrue(exo().playWhenReady)
                    session.setPaused(paused)
                    session.reconfigure {
                        ExoEngine(context, PlaybackConfig(displayMode = "1920x1080@50.0", displayPauseMs = 500), window)
                            .also { engine = it }
                    }
                    assertEquals(2, window.attributes.preferredDisplayModeId)
                    assertFalse(exo().playWhenReady)
                    org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(600))
                    assertEquals(!paused, exo().playWhenReady)
                    assertEquals(paused, session.state.value.paused)
                } finally { session.release() }
                assertEquals(0, window.attributes.preferredDisplayModeId)
            }
        }
    }

    @Test fun missingWindowHasNoDisplayOptionsOrRequest() {
        assertTrue(DisplayPolicy.supported(null).isEmpty())
        assertFalse(DisplayModeRequest(null).apply("1920x1080@50.0"))
    }
}
