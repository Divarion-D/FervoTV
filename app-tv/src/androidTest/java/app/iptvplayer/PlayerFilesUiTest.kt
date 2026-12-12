package app.iptvplayer

import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.provider.DocumentsContract
import android.os.Process
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.result.ActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.iptvplayer.core.player.PlaybackLog
import app.iptvplayer.ui.displayName
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicReference

@RunWith(AndroidJUnit4::class)
class PlayerFilesUiTest : PlayerDeviceScenario() {
    private fun pickerNode(control: String, predicate: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        fun find(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
            if (node == null) return null
            if (predicate(node)) return node
            for (index in 0 until node.childCount) find(node.getChild(index))?.let { return it }
            return null
        }
        val deadline = SystemClock.elapsedRealtime() + 10_000
        while (SystemClock.elapsedRealtime() < deadline) {
            val root = automation.rootInActiveWindow
            if (root?.packageName?.toString()?.endsWith(".documentsui") == true) {
                find(root)?.let { return it }
            }
            SystemClock.sleep(100)
        }
        error("BLOCKED: system DocumentsUI did not expose $control")
    }

    private fun clickPicker(node: AccessibilityNodeInfo) {
        var target = node
        while (!target.isClickable) target = target.parent ?: error("Picker item is not clickable")
        assertTrue(target.performAction(AccessibilityNodeInfo.ACTION_CLICK))
    }

    private fun selectDocument(name: String) {
        fun isDocument(node: AccessibilityNodeInfo) = node.isVisibleToUser &&
            node.viewIdResourceName == "android:id/title" && node.text?.toString() == name

        val item = pickerNode("the test document or search button") {
            val id = it.viewIdResourceName?.substringAfterLast('/')
            isDocument(it) || (it.isVisibleToUser && (id == "search_button" || id == "option_menu_search"))
        }
        val found = isDocument(item)
        clickPicker(item)
        if (found) return

        val query = pickerNode("the search input") {
            it.isEditable && it.viewIdResourceName?.endsWith(":id/search_src_text") == true
        }
        val text = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, name)
        }
        assertTrue(query.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, text))
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand("input keyevent KEYCODE_ENTER"))
            .use { it.readBytes() }
        clickPicker(pickerNode("the test document in search results", ::isDocument))
    }

    @Test fun systemSafCreatesOpensAndReopensSyntheticSubtitles() {
        val context = compose.activity
        val resolver = context.contentResolver
        val result = AtomicReference<ActivityResult?>()
        val launcher = context.activityResultRegistry.register("f29-saf", ActivityResultContracts.StartActivityForResult()) {
            result.set(it)
        }
        var created: Uri? = null
        fun returned(): Intent {
            await { result.get() != null }
            val value = result.getAndSet(null)!!
            assertEquals(android.app.Activity.RESULT_OK, value.resultCode)
            return value.data!!
        }
        try {
            open("/multi.mp4")
            for (extension in listOf("srt", "vtt")) {
                val name = "f29-${System.nanoTime()}.$extension"
                val mime = if (extension == "srt") "application/x-subrip" else "text/vtt"
                val create = Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType(mime).putExtra(Intent.EXTRA_TITLE, name)
                    .putExtra(DocumentsContract.EXTRA_INITIAL_URI,
                        DocumentsContract.buildRootUri("com.android.providers.downloads.documents", "downloads"))
                compose.runOnUiThread { launcher.launch(create) }
                clickPicker(pickerNode("the save button") { it.viewIdResourceName == "android:id/button1" && it.isEnabled })
                val createResult = returned()
                created = createResult.data!!
                val uri = created!!
                assertTrue(createResult.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION != 0)
                val body = if (extension == "srt") "1\n00:00:00,000 --> 00:01:00,000\nF29-SAF\n\n"
                    else "WEBVTT\n\n00:00.000 --> 01:00.000\nF29-SAF\n\n"
                resolver.openOutputStream(uri, "wt")!!.bufferedWriter().use { it.write(body) }
                val savedName = displayName(context, uri)
                evidence("SAF $extension saved using ${uri.authority}")
                repeat(2) {
                    val select = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("*/*").putExtra(DocumentsContract.EXTRA_INITIAL_URI, uri)
                    compose.runOnUiThread { launcher.launch(select) }
                    selectDocument(savedName)
                    val opened = returned()
                    val selected = opened.data!!
                    assertTrue(opened.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
                    assertEquals(PackageManager.PERMISSION_GRANTED,
                        context.checkUriPermission(selected, Process.myPid(), Process.myUid(), Intent.FLAG_GRANT_READ_URI_PERMISSION))
                    assertEquals(body, resolver.openInputStream(selected)!!.bufferedReader().use { it.readText() })
                    compose.runOnUiThread {
                        player.addSubtitle(selected.toString(), mime)
                    }
                    await { player.state.value.error != null || (player.state.value.subtitleTracks.any { it.codec == mime } && !player.state.value.buffering) }
                    compose.runOnUiThread {
                        assertNull("SAF subtitle attachment failed: ${player.state.value}", player.state.value.error)
                        player.selectSubtitleTrack(player.state.value.subtitleTracks.indexOfFirst { it.codec == mime })
                        player.seekTo(1_000)
                    }
                    await { player.state.value.error != null || cues().contains("F29-SAF") }
                    compose.runOnUiThread {
                        assertNull("SAF subtitle cue failed: ${player.state.value}", player.state.value.error)
                    }
                    evidence("SAF $extension open=${it + 1} read grant and actual cue verified")
                }
                assertTrue(DocumentsContract.deleteDocument(resolver, uri))
                created = null
            }
        } finally {
            launcher.unregister()
            created?.let { DocumentsContract.deleteDocument(resolver, it) }
            // Return from our picker if an assertion failed; do not interact with other apps.
            val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
            if (automation.rootInActiveWindow?.packageName?.toString()?.endsWith(".documentsui") == true) {
                automation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
            }
        }
    }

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
        val exo = engine.javaClass.getDeclaredField("exo").apply { isAccessible = true }.get(engine)!!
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
                await { player.state.value.error != null || (player.state.value.subtitleTracks.any { it.codec == mime } && !player.state.value.buffering) }
                compose.runOnUiThread {
                    assertNull("External subtitle attachment failed: ${player.state.value}", player.state.value.error)
                    player.selectSubtitleTrack(player.state.value.subtitleTracks.indexOfFirst { it.codec == mime })
                    player.setPaused(true)
                    player.seekTo(5_000)
                }
                await { player.state.value.error != null || (player.position == 5_000L && player.state.value.paused && !player.state.value.buffering) }
                var originalTimeline: Any? = null
                compose.runOnUiThread {
                    assertNull("Subtitle seek failed: ${player.state.value}", player.state.value.error)
                    originalTimeline = timeline()
                }
                for ((offset, expected) in listOf(0L to "", 2_000L to "F29-EARLY", -2_000L to "F29-LATE", 0L to "")) {
                    compose.runOnUiThread { player.setSubtitleOffset(offset) }
                    await(5_000) { player.state.value.error != null || cues() == expected }
                    compose.runOnUiThread {
                        assertEquals(5_000L, player.position)
                        assertTrue(player.state.value.paused)
                        assertFalse(player.state.value.buffering)
                        assertNull("Subtitle offset failed: ${player.state.value}", player.state.value.error)
                        assertSame("Offset must not prepare a new media timeline", originalTimeline, timeline())
                        evidence("$extension offset=$offset position=${player.position} paused=true cue='${cues()}'")
                    }
                }
                // Cue assertions above use a fixed paused position; playback gets its own check.
                compose.runOnUiThread { player.setPaused(false) }
                advancing()
                compose.runOnUiThread {
                    assertFalse(player.state.value.paused)
                    assertSame(originalTimeline, timeline())
                }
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
            val marker = "F29 export ${System.nanoTime()}"
            // Header redaction may remove the rest of its line, including an adjacent URL.
            log.record("https://f29.invalid/private?token=f29-secret", marker)
            log.record(null, "User-Agent: f29-agent")
            assertTrue(log.export(uri))
            val output = resolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
            val exported = output.lineSequence().single { it.contains(marker) }
            assertTrue(exported.contains("https://f29.invalid/***?token=***"))
            assertFalse(output.contains("f29-secret"))
            assertFalse(output.contains("f29-agent"))
            evidence("content URI export readable and redacted; system CreateDocument UI not verified")
        } finally { assertEquals(1, resolver.delete(uri, null, null)) }
    }
}
