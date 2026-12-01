package app.iptvplayer.core.player

import android.os.Handler
import android.os.Looper
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.Clock
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.DecoderInputBuffer
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.FormatHolder
import androidx.media3.exoplayer.RendererCapabilities
import androidx.media3.exoplayer.RendererConfiguration
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.SinglePeriodTimeline
import androidx.media3.exoplayer.source.SampleStream
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.SilenceMediaSource
import androidx.media3.exoplayer.source.SingleSampleMediaSource
import androidx.media3.exoplayer.source.MediaPeriod
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.text.TextOutput
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@androidx.annotation.OptIn(UnstableApi::class)
class SubtitleOffsetTest {
    @Test fun mergedSidecarAttachSelectsExternalRenderer() {
        val engine = ExoEngine(RuntimeEnvironment.getApplication())
        val exo = ExoEngine::class.java.getDeclaredField("exo").apply { isAccessible = true }.get(engine) as ExoPlayer
        val selector = ExoEngine::class.java.getDeclaredField("trackSelector").apply { isAccessible = true }.get(engine) as DefaultTrackSelector
        val externalIndex = (0 until exo.rendererCount).single { exo.getRenderer(it).name == "ExternalSubtitleRenderer" }
        try {
            for (mime in listOf(MimeTypes.APPLICATION_SUBRIP, MimeTypes.TEXT_VTT)) {
                val sidecar = MediaItem.SubtitleConfiguration.Builder(android.net.Uri.parse("memory://sidecar"))
                    .setId(ExternalSubtitleRenderer.TRACK_ID).setMimeType(mime)
                    .setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build()
                val source = MergingMediaSource(
                    SilenceMediaSource.Factory().setDurationUs(10_000_000).createMediaSource(),
                    SingleSampleMediaSource.Factory(DataSource.Factory { ByteArrayDataSource(byteArrayOf(1)) })
                        .createMediaSource(sidecar, C.TIME_UNSET),
                )
                var timeline: androidx.media3.common.Timeline? = null
                val caller = MediaSource.MediaSourceCaller { _, value -> timeline = value }
                var period: MediaPeriod? = null
                try {
                    source.prepareSource(caller, null, PlayerId.UNSET)
                    shadowOf(Looper.getMainLooper()).idle()
                    val actualTimeline = checkNotNull(timeline)
                    val id = MediaSource.MediaPeriodId(actualTimeline.getUidOfPeriod(0))
                    val actualPeriod = source.createPeriod(id, androidx.media3.exoplayer.upstream.DefaultAllocator(true, 1024), 0)
                    period = actualPeriod
                    var prepared = false
                    actualPeriod.prepare(object : MediaPeriod.Callback {
                        override fun onPrepared(mediaPeriod: MediaPeriod) { prepared = true }
                        override fun onContinueLoadingRequested(source: MediaPeriod) = Unit
                    }, 0)
                    shadowOf(Looper.getMainLooper()).idle()
                    assertTrue(prepared)
                    val groups = actualPeriod.trackGroups
                    val mergedFormat = (0 until groups.length).map { groups[it].getFormat(0) }.single { it.sampleMimeType == mime }
                    assertEquals("1:${ExternalSubtitleRenderer.TRACK_ID}", mergedFormat.id)
                    val selected = selector.selectTracks(Array(exo.rendererCount) { exo.getRenderer(it).capabilities }, groups, id, actualTimeline)
                    assertNotNull("Merged $mime must use ExternalSubtitleRenderer, not legacy TextRenderer", selected.selections[externalIndex])
                    assertEquals(mergedFormat, selected.selections[externalIndex]!!.selectedFormat)
                } finally {
                    period?.let(source::releasePeriod)
                    source.releaseSource(caller)
                }
            }
        } finally { engine.release() }
    }

    @Test fun srtPositiveNegativeAndResetChangeRealRendererCues() = checkCues(MimeTypes.APPLICATION_SUBRIP,
        "1\n00:00:01,000 --> 00:00:02,000\nFirst\n\n2\n00:00:03,000 --> 00:00:04,000\nSecond\n")

    @Test fun webvttPositiveNegativeAndResetChangeRealRendererCues() = checkCues(MimeTypes.TEXT_VTT,
        "WEBVTT\n\n00:01.000 --> 00:02.000\nFirst\n\n00:03.000 --> 00:04.000\nSecond\n")

    private fun checkCues(mime: String, text: String) {
        val output = mutableListOf<CueGroup>()
        val renderer = ExternalSubtitleRenderer(object : TextOutput {
            override fun onCues(cueGroup: CueGroup) { output += cueGroup }
        }, Handler(Looper.getMainLooper()))
        val format = Format.Builder().setId(ExternalSubtitleRenderer.TRACK_ID).setSampleMimeType(mime).build()
        val source = SidecarStream(format, text.toByteArray())
        renderer.init(0, PlayerId.UNSET, Clock.DEFAULT)
        // Match ExoPlayer's renderer clock offset, not just a zero-based test clock.
        val origin = 1_000_000_000_000L
        renderer.enable(RendererConfiguration.DEFAULT, arrayOf(format), source, origin, false, true,
            origin, origin, MediaSource.MediaPeriodId("movie"))
        renderer.setCurrentStreamFinal()
        fun render(ms: Long) { repeat(3) { renderer.render(origin + ms * 1000, 0) }; shadowOf(Looper.getMainLooper()).idle() }
        fun offset(ms: Long) {
            renderer.handleMessage(ExternalSubtitleRenderer.MSG_OFFSET, ms)
            shadowOf(Looper.getMainLooper()).idle()
        }
        fun cues() = output.last().cues.map { it.text.toString() }
        try {
            render(1500)
            assertEquals(listOf("First"), cues())
            assertEquals(1_500_000L, output.last().presentationTimeUs)
            // Renderer remains enabled (paused), and changing offset immediately updates visible cues.
            offset(1000)
            assertEquals(emptyList<String>(), cues())
            offset(-2000)
            assertEquals(listOf("Second"), cues())
            offset(0)
            assertEquals(listOf("First"), cues())
            renderer.start()
            render(3500)
            assertEquals(listOf("Second"), cues())
            renderer.stop()
            offset(2000)
            assertEquals(listOf("First"), cues())
            offset(0)
            assertEquals(listOf("Second"), cues())
            render(5000)
            assertEquals(emptyList<String>(), cues())
            assertTrue(renderer.isEnded())
            offset(2000)
            assertEquals(listOf("Second"), cues())
            assertFalse(renderer.isEnded())
            offset(Long.MAX_VALUE)
            assertEquals(emptyList<String>(), cues())
            offset(Long.MIN_VALUE)
            assertEquals(emptyList<String>(), cues())
            offset(0)
            renderer.resetPosition(origin + 1500_000)
            render(1500)
            assertEquals(listOf("First"), cues())
            assertEquals(1, source.samplesRead)
            renderer.disable()
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(emptyList<String>(), cues())
        } finally {
            if (renderer.state == androidx.media3.exoplayer.Renderer.STATE_STARTED) renderer.stop()
            if (renderer.state == androidx.media3.exoplayer.Renderer.STATE_ENABLED) renderer.disable()
            renderer.release()
        }
    }

    @Test fun srtDelayedCueCannotHoldPlaybackPastMediaEnd() = checkMediaEnd(MimeTypes.APPLICATION_SUBRIP,
        "1\n00:00:01,000 --> 00:00:20,000\nLong cue\n")

    @Test fun webvttDelayedCueCannotHoldPlaybackPastMediaEnd() = checkMediaEnd(MimeTypes.TEXT_VTT,
        "WEBVTT\n\n00:01.000 --> 00:20.000\nLong cue\n")

    private fun checkMediaEnd(mime: String, text: String) {
        val output = mutableListOf<CueGroup>()
        val renderer = ExternalSubtitleRenderer(object : TextOutput {
            override fun onCues(cueGroup: CueGroup) { output += cueGroup }
        }, Handler(Looper.getMainLooper()))
        val format = Format.Builder().setId(ExternalSubtitleRenderer.TRACK_ID).setSampleMimeType(mime).build()
        val media = MediaItem.fromUri("file:///movie.mp4")
        val movie = SinglePeriodTimeline(5_000_000, true, false, false, null, media)
        val origin = 1_000_000_000_000L
        renderer.init(0, PlayerId.UNSET, Clock.DEFAULT)
        renderer.setTimeline(movie)
        renderer.enable(RendererConfiguration.DEFAULT, arrayOf(format), SidecarStream(format, text.toByteArray()),
            origin, false, true, origin, origin, MediaSource.MediaPeriodId(movie.getUidOfPeriod(0)))
        renderer.setCurrentStreamFinal()
        fun render(ms: Long) { repeat(3) { renderer.render(origin + ms * 1000, 0) }; shadowOf(Looper.getMainLooper()).idle() }
        fun offset(ms: Long) { renderer.handleMessage(ExternalSubtitleRenderer.MSG_OFFSET, ms); shadowOf(Looper.getMainLooper()).idle() }
        fun cues() = output.last().cues.map { it.text.toString() }
        try {
            render(1500)
            assertEquals(listOf("Long cue"), cues())
            offset(1000)
            assertEquals(emptyList<String>(), cues())
            render(4999)
            assertEquals(listOf("Long cue"), cues())
            assertFalse(renderer.isEnded())
            render(5000)
            assertTrue(renderer.isEnded())
            assertEquals(emptyList<String>(), cues())
            // Even an offset change after A/V end must not revive cues or block STATE_ENDED.
            offset(-1000)
            assertTrue(renderer.isEnded())
            assertEquals(emptyList<String>(), cues())
            offset(60_000)
            assertTrue(renderer.isEnded())
            assertEquals(emptyList<String>(), cues())
            offset(0)
            renderer.resetPosition(origin + 2_000_000)
            renderer.setCurrentStreamFinal()
            render(2000)
            assertFalse(renderer.isEnded())
            assertEquals(listOf("Long cue"), cues())
            // Use the latest media timeline, including duration discovered/updated after prepare.
            renderer.setTimeline(SinglePeriodTimeline(8_000_000, true, false, false, null, media))
            render(6000)
            assertFalse(renderer.isEnded())
            assertEquals(listOf("Long cue"), cues())
            render(8000)
            assertTrue(renderer.isEnded())
            assertEquals(emptyList<String>(), cues())
        } finally {
            renderer.disable()
            renderer.release()
        }
    }

    @Test fun onlyMarkedExternalSrtAndWebvttUseOffsetRenderer() {
        val renderer = ExternalSubtitleRenderer(object : TextOutput { override fun onCues(cueGroup: CueGroup) = Unit }, Handler(Looper.getMainLooper()))
        listOf(MimeTypes.APPLICATION_SUBRIP, MimeTypes.TEXT_VTT).forEach { mime ->
            val embedded = Format.Builder().setSampleMimeType(mime).build()
            assertEquals(C.FORMAT_UNSUPPORTED_TYPE, RendererCapabilities.getFormatSupport(renderer.supportsFormat(embedded)))
            assertEquals(C.FORMAT_HANDLED, RendererCapabilities.getFormatSupport(renderer.supportsFormat(
                embedded.buildUpon().setId(ExternalSubtitleRenderer.TRACK_ID).build())))
        }
        val bitmap = Format.Builder().setId(ExternalSubtitleRenderer.TRACK_ID).setSampleMimeType(MimeTypes.APPLICATION_PGS).build()
        assertEquals(C.FORMAT_UNSUPPORTED_TYPE, RendererCapabilities.getFormatSupport(renderer.supportsFormat(bitmap)))
    }

    @Test fun offsetCommandsDoNotPrepareReplacePlaySeekOrChangePauseAndPosition() {
        val engine = ExoEngine(RuntimeEnvironment.getApplication())
        val field = ExoEngine::class.java.getDeclaredField("exo").apply { isAccessible = true }
        val exo = field.get(engine) as ExoPlayer
        val calls = mutableListOf<String>()
        val observed = Proxy.newProxyInstance(ExoPlayer::class.java.classLoader, arrayOf(ExoPlayer::class.java)) { _, method, args ->
            calls += method.name
            try { method.invoke(exo, *(args ?: emptyArray())) } catch (e: InvocationTargetException) { throw e.cause!! }
        } as ExoPlayer
        field.set(engine, observed)
        try {
            engine.play(PlayItem("file:///missing-offset-fixture.mp4", live = false, start = 42_000,
                subtitleUrl = "file:///sidecar.srt", subtitleMimeType = MimeTypes.APPLICATION_SUBRIP))
            listOf(false, true).forEach { paused ->
                if (paused) engine.pause() else engine.resume()
                val media = exo.currentMediaItem
                val position = engine.position
                val playWhenReady = exo.playWhenReady
                calls.clear()
                listOf(500L, -500L, 0L).forEach(engine::setSubtitleOffset)
                assertEquals(listOf("createMessage", "createMessage", "createMessage"), calls)
                assertSame(media, exo.currentMediaItem)
                assertEquals(position, engine.position)
                assertEquals(playWhenReady, exo.playWhenReady)
                assertEquals(paused, engine.state.value.paused)
            }
            // Attaching another file may prepare, but must preserve pause and position.
            engine.pause()
            engine.addSubtitle("file:///replacement.vtt", MimeTypes.TEXT_VTT, -250)
            assertFalse(exo.playWhenReady)
            assertEquals(42_000L, engine.position)
            engine.play(PlayItem("file:///next.mp4", live = false))
            calls.clear()
            engine.setSubtitleOffset(1000)
            assertEquals(emptyList<String>(), calls)
        } finally {
            engine.release()
        }
    }

    /** The complete sidecar sample supplied by SingleSampleMediaSource, through BaseRenderer.readSource. */
    private class SidecarStream(val format: Format, val bytes: ByteArray) : SampleStream {
        private var formatRead = false
        var samplesRead = 0
        override fun isReady() = true
        override fun maybeThrowError() = Unit
        override fun skipData(positionUs: Long) = 0
        override fun readData(holder: FormatHolder, buffer: DecoderInputBuffer, flags: Int): Int {
            if (!formatRead) {
                holder.format = format
                formatRead = true
                return C.RESULT_FORMAT_READ
            }
            if (samplesRead == 0) {
                buffer.ensureSpaceForWrite(bytes.size)
                buffer.data!!.put(bytes)
                buffer.timeUs = 0
                buffer.setFlags(C.BUFFER_FLAG_KEY_FRAME)
                samplesRead++
            } else buffer.setFlags(C.BUFFER_FLAG_END_OF_STREAM)
            return C.RESULT_BUFFER_READ
        }
    }
}
