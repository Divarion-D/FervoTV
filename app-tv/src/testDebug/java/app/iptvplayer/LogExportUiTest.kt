package app.iptvplayer

import android.app.Activity
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.content.pm.ProviderInfo
import android.net.Uri
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import app.iptvplayer.core.player.PlayItem
import app.iptvplayer.core.player.PlaybackEngine
import app.iptvplayer.core.player.PlaybackLog
import app.iptvplayer.core.player.PlaybackState
import app.iptvplayer.core.player.PlayerSession
import app.iptvplayer.ui.AppTheme
import app.iptvplayer.ui.PlayerTools
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-port")
class LogExportUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val engine = LogEngine()
    private val uri = Uri.parse("content://log-export-test/document/42")
    private lateinit var target: File
    private var writes = 0
    private var deniedWrite = false

    private fun startPlayer(denied: Boolean = false): PlayerSession {
        target = File(compose.activity.cacheDir, "chosen-log.txt").apply { writeText("staleSentinel".repeat(500)) }
        ShadowContentResolver.registerProviderInternal("log-export-test", object : ContentProvider() {
            override fun onCreate() = true
            override fun getType(uri: Uri) = "text/plain"
            override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, order: String?) = null
            override fun insert(uri: Uri, values: ContentValues?): Uri? = null
            override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0
            override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
            override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
                if (denied) {
                    deniedWrite = true
                    throw SecurityException("grantSentinel")
                }
                assertEquals("wt", mode)
                writes++
                return ParcelFileDescriptor.open(target, ParcelFileDescriptor.MODE_WRITE_ONLY or ParcelFileDescriptor.MODE_TRUNCATE)
            }
        }.apply {
            attachInfo(compose.activity, ProviderInfo().apply { authority = "log-export-test" })
        })
        ShadowToast.reset()
        val player = PlayerSession { engine }
        player.open(PlayItem("https://example.test/video", live = false))
        compose.setContent { AppTheme { PlayerTools(player) } }
        return player
    }

    private fun launchPicker() {
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.section_more)).performTouchInput { click() }
        val title = compose.activity.getString(R.string.log_export_action)
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(title))
        // shortcut: host sheet activation uses semantics; physical remote acceptance is separate.
        compose.onNodeWithText(title).performSemanticsAction(SemanticsActions.OnClick)
    }

    private fun deliverResult(code: Int, data: Intent?) {
        compose.runOnUiThread {
            val launch = shadowOf(compose.activity).nextStartedActivityForResult
            assertEquals(Intent.ACTION_CREATE_DOCUMENT, launch.intent.action)
            assertEquals("text/plain", launch.intent.type)
            assertEquals("fervotv-playback-errors.log", launch.intent.getStringExtra(Intent.EXTRA_TITLE))
            compose.activity.activityResultRegistry.dispatchResult(launch.requestCode, code, data)
        }
        compose.waitForIdle()
    }

    private fun assertPlayback(player: PlayerSession) {
        assertEquals(12_000L, player.position)
        assertEquals(1, engine.playCalls)
        assertEquals(0, engine.interruptions)
    }

    @After fun cleanup() {
        if (::target.isInitialized) target.delete()
        File(compose.activity.filesDir, "playback-errors.log").delete()
    }

    @Test fun selectedDocumentReceivesMaskedLogAndSuccessMessage() {
        val player = startPlayer()
        PlaybackLog(compose.activity).recordCrash(IllegalStateException("failed https://userSentinel:passSentinel@example.test/live/keySentinel?token=querySentinel\nUser-Agent: agentSentinel\nReferer: refSentinel\n{\"password\":\"jsonPassSentinel with spaces\"}"))
        launchPicker()
        deliverResult(Activity.RESULT_OK, Intent().setData(uri).addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION))
        compose.waitUntil(5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            ShadowToast.getTextOfLatestToast() != null
        }
        assertEquals(compose.activity.getString(R.string.log_export_saved), ShadowToast.getTextOfLatestToast())
        assertEquals(1, writes)
        assertFalse(target.readText().contains("Sentinel"))
        assertTrue(target.readText().contains("IllegalStateException"))
        assertPlayback(player)
    }

    @Test fun cancellationIsSilentAndPickerCanReopen() {
        val player = startPlayer()
        repeat(2) {
            launchPicker()
            deliverResult(Activity.RESULT_CANCELED, null)
        }
        assertEquals(0, writes)
        assertNull(ShadowToast.getTextOfLatestToast())
        assertPlayback(player)
    }

    @Test fun deniedWriteGrantShowsSafeErrorAndKeepsPlayback() {
        val player = startPlayer(denied = true)
        launchPicker()
        deliverResult(Activity.RESULT_OK, Intent().setData(uri))
        compose.waitUntil(5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            ShadowToast.getTextOfLatestToast() != null
        }
        assertEquals(compose.activity.getString(R.string.log_export_failed), ShadowToast.getTextOfLatestToast())
        assertTrue(deniedWrite)
        assertEquals(0, writes)
        assertPlayback(player)
    }

    private class LogEngine : PlaybackEngine {
        override val state = MutableStateFlow(PlaybackState())
        override val position = 12_000L
        override val duration = 60_000L
        var playCalls = 0
        var interruptions = 0
        override fun play(item: PlayItem) { playCalls++ }
        override fun retry() { interruptions++ }
        override fun pause() { interruptions++ }
        override fun resume() { interruptions++ }
        override fun stop() { interruptions++ }
        override fun setMuted(muted: Boolean) = Unit
        override fun seekTo(ms: Long) { interruptions++ }
        override fun setVideoView(view: View?) = Unit
        override fun release() { interruptions++ }
    }
}
