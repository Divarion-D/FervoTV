package app.iptvplayer.core.player

import androidx.media3.common.PlaybackException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DecoderPolicyTest {
    @Test fun requiringPcmDuringPlaybackRetainsPositionPauseSpeedAndOffset() {
        val engine = ExoEngine(RuntimeEnvironment.getApplication())
        try {
            engine.play(PlayItem("file:///missing-policy-fixture.mp4", live = false, start = 42_000))
            engine.pause()
            engine.setSpeed(1.25f)
            engine.setMuted(true)
            engine.setAudioOffset(-75)
            engine.setVolume(125)
            assertEquals(42_000L, engine.position)
            assertTrue(engine.state.value.paused)
            assertEquals(1.25f, engine.state.value.speed)
            assertEquals(-75L, engine.state.value.audioOffsetMs)
            assertEquals(125, engine.state.value.volume)
        } finally {
            engine.release()
        }
    }

    @Test fun hardwareKeepsUhdWhileSoftwareRequiresKnownHdDimensions() {
        listOf(3840 to 2160, 7680 to 4320, -1 to -1).forEach { (width, height) ->
            assertTrue(videoDecoderAllowed(false, width, height))
            assertFalse(videoDecoderAllowed(true, width, height))
        }
        assertTrue(videoDecoderAllowed(true, 1920, 1080))
        assertTrue(videoDecoderAllowed(true, 1080, 1920))
        assertFalse(videoDecoderAllowed(true, 2560, 1080))
        assertFalse(videoDecoderAllowed(true, 0, 1080))
    }

    @Test fun autoSurroundIsDefaultAndDspOrOffsetRequiresDecodedPcm() {
        assertFalse(requiresPcm(100, false, false, 0))
        assertFalse(requiresPcm(50, false, false, 0))
        assertTrue(requiresPcm(101, false, false, 0))
        assertTrue(requiresPcm(100, true, false, 0))
        assertTrue(requiresPcm(100, false, true, 0))
        assertTrue(requiresPcm(100, false, false, -25))
        assertTrue(requiresPcm(100, false, false, 25))
    }

    @Test fun outputFailureCanSelectOnlyAvailableStereoOnceWithoutDrmBypass() {
        listOf(PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED, PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED).forEach {
            assertTrue(shouldRetryStereo(it, false, true, false))
            assertFalse(shouldRetryStereo(it, true, true, false))
            assertFalse(shouldRetryStereo(it, false, false, false))
            assertFalse(shouldRetryStereo(it, false, true, true))
        }
        assertFalse(shouldRetryStereo(PlaybackException.ERROR_CODE_DECODER_INIT_FAILED, false, true, false))
        assertFalse(shouldRetryStereo(PlaybackException.ERROR_CODE_DRM_LICENSE_ACQUISITION_FAILED, false, true, false))
    }
}
