package app.iptvplayer

import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.iptvplayer.core.player.PlaybackLog
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlayerFilesUiTest : PlayerDeviceScenario() {
    private fun document(name: String, mime: String): Uri {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "f29-${System.nanoTime()}-$name")
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        }
        return compose.activity.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)!!
    }

    private fun cues(): String {
        // Observe what SubtitleView actually receives, rather than the offset menu value.
        val field = subtitles.javaClass.getDeclaredField("cues").apply { isAccessible = true }
        val cues = field.get(subtitles) as? List<*> ?: return ""
        return cues.joinToString { cue -> cue!!.javaClass.getField("text").get(cue).toString() }
    }

    private fun timeline(): Any {
        val exo = engine.javaClass.getDeclaredField("exo").apply { isAccessible = true }.get(engine)
        return exo.javaClass.getMethod("getCurrentTimeline").apply { isAccessible = true }.invoke(exo)!!
    }

    @Test fun contentSrtAndVttOffsetsChangeVisibleCuesWithoutRestart() {
        assumeTrue("Scoped synthetic Downloads require API29+; older SAF remains manual", Build.VERSION.SDK_INT >= 29)
        val resolver = compose.activity.contentResolver
        for ((extension, mime) in listOf("srt" to "application/x-subrip", "vtt" to "text/vtt")) {
            val uri = document("subtitles.$extension", mime)
            try {
                val body = if (extension == "srt")
                    "1\n00:00:02,000 --> 00:00:04,000\nF29-EARLY\n\n2\n00:00:06,000 --> 00:00:08,000\nF29-LATE\n\n"
                else "WEBVTT\n\n00:02.000 --> 00:04.000\nF29-EARLY\n\n00:06.000 --> 00:08.000\nF29-LATE\n\n"
                resolver.openOutputStream(uri, "wt")!!.bufferedWriter().use { it.write(body) }
                open("/multi.mp4")
                compose.runOnUiThread { player.addSubtitle(uri.toString(), mime) }
                await { player.state.value.subtitleTracks.isNotEmpty() && !player.state.value.buffering }
                compose.runOnUiThread {
                    player.selectSubtitleTrack(player.state.value.subtitleTracks.lastIndex)
                    player.setPaused(true)
                    player.seekTo(5_000)
                }
                await { player.position == 5_000L && player.state.value.paused && !player.state.value.buffering }
                var originalTimeline: Any? = null
                compose.runOnUiThread { originalTimeline = timeline() }
                for ((offset, expected) in listOf(0L to "", 2_000L to "F29-EARLY", -2_000L to "F29-LATE", 0L to "")) {
                    compose.runOnUiThread { player.setSubtitleOffset(offset) }
                    await(5_000) { cues() == expected }
                    compose.runOnUiThread {
                        assertEquals(5_000L, player.position)
                        assertTrue(player.state.value.paused)
                        assertFalse(player.state.value.buffering)
                        assertNull(player.state.value.error)
                        assertSame("Offset must not prepare a new media timeline", originalTimeline, timeline())
                        evidence("$extension offset=$offset position=${player.position} paused=true cue='${cues()}'")
                    }
                }
                compose.runOnUiThread { player.setPaused(false) }
                advancing()
                compose.runOnUiThread { player.setSubtitleOffset(2_000) }
                await(5_000) { cues().contains("F29-EARLY") }
                compose.runOnUiThread {
                    assertFalse(player.state.value.paused)
                    assertSame(originalTimeline, timeline())
                    player.setSubtitleOffset(-2_000)
                }
                await(5_000) { cues().contains("F29-LATE") }
                compose.runOnUiThread {
                    assertFalse(player.state.value.paused)
                    assertSame(originalTimeline, timeline())
                    player.setSubtitleOffset(0)
                }
                advancing()
                compose.runOnUiThread { player.close() }
            } finally { assertEquals(1, resolver.delete(uri, null, null)) }
        }
        evidence("content:// loading verified; system SAF picker/grant flow is a separate manual gate")
    }

    @Test fun logExportsToContentUriAndRedactsSyntheticCredentials() {
        assumeTrue("Scoped synthetic Downloads require API29+", Build.VERSION.SDK_INT >= 29)
        open("/static/test.mp4")
        val context = compose.activity
        val resolver = context.contentResolver
        val uri = document("playback.log", "text/plain")
        try {
            val log = PlaybackLog(context)
            log.record("https://f29.invalid/private?token=f29-secret", "F29 export User-Agent: f29-agent")
            assertTrue(log.export(uri))
            val output = resolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
            assertTrue(output.contains("F29 export"))
            assertTrue(output.contains("https://f29.invalid/***?token=***"))
            assertFalse(output.contains("f29-secret"))
            assertFalse(output.contains("f29-agent"))
            evidence("content URI export readable and redacted; system CreateDocument UI not verified")
        } finally { assertEquals(1, resolver.delete(uri, null, null)) }
    }
}
