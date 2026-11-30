package app.iptvplayer.core.player

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.RendererCapabilities
import androidx.media3.exoplayer.mediacodec.MediaCodecAdapter
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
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
@androidx.annotation.OptIn(UnstableApi::class)
class DecoderPolicyTest {
    @Test fun capabilitiesAndInitializationUseTheSameDecoderPolicy() {
        val software = codec("software", software = true)
        val hardware = codec("hardware", software = false)
        val uhd = Format.Builder().setSampleMimeType(MimeTypes.VIDEO_H264).setWidth(3840).setHeight(2160).build()
        val hd = uhd.buildUpon().setWidth(1920).setHeight(1080).build()
        val unknown = uhd.buildUpon().setWidth(Format.NO_VALUE).setHeight(Format.NO_VALUE).build()
        listOf(uhd, unknown).forEach { format ->
            val softwareRenderer = renderer(listOf(software))
            assertEquals(C.FORMAT_UNSUPPORTED_SUBTYPE, RendererCapabilities.getFormatSupport(softwareRenderer.supportsFormat(format)))
            assertTrue(softwareRenderer.decoders(format).isEmpty())
        }
        val softwareRenderer = renderer(listOf(software))
        assertTrue(RendererCapabilities.getFormatSupport(softwareRenderer.supportsFormat(hd)) != C.FORMAT_UNSUPPORTED_SUBTYPE)
        assertEquals(listOf(software), softwareRenderer.decoders(hd))

        val mixed = renderer(listOf(software, hardware))
        assertEquals(RendererCapabilities.HARDWARE_ACCELERATION_SUPPORTED,
            RendererCapabilities.getHardwareAccelerationSupport(mixed.supportsFormat(uhd)))
        assertEquals(listOf(hardware), mixed.decoders(uhd))
    }

    @Test fun decoderPolicyPreservesSecureQueries() {
        val requests = mutableListOf<Boolean>()
        val selector = MediaCodecSelector { _, secure, _ ->
            requests += secure
            emptyList()
        }
        val renderer = FixtureRenderer(selector)
        val format = Format.Builder().setSampleMimeType(MimeTypes.VIDEO_H264).setWidth(3840).setHeight(2160).build()
        assertTrue(renderer.decoders(format, secure = true).isEmpty())
        assertEquals(listOf(true), requests)
    }

    private fun codec(name: String, software: Boolean): MediaCodecInfo = MediaCodecInfo.newInstance(
        name, MimeTypes.VIDEO_H264, MimeTypes.VIDEO_H264, null, !software, software, !software, false, false,
    )

    private fun renderer(codecs: List<MediaCodecInfo>) = FixtureRenderer(MediaCodecSelector { _, _, _ -> codecs })

    private class FixtureRenderer(private val selector: MediaCodecSelector) : PolicyVideoRenderer(
        RuntimeEnvironment.getApplication(), MediaCodecAdapter.Factory.getDefault(RuntimeEnvironment.getApplication()),
        selector, 0, true, null, null,
    ) {
        fun decoders(format: Format, secure: Boolean = false): List<MediaCodecInfo> = getDecoderInfos(selector, format, secure)
    }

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
