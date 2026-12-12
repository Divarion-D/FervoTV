package app.iptvplayer

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.content.IntentFilter
import android.view.KeyEvent
import androidx.core.content.FileProvider
import java.io.File
import androidx.activity.compose.setContent
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

import androidx.compose.ui.test.*
import app.iptvplayer.core.Repository
import app.iptvplayer.core.CoreException
import app.iptvplayer.core.backup.writeBackup
import app.iptvplayer.core.backup.Backup
import app.iptvplayer.core.model.Source
import app.iptvplayer.core.model.VodKind
import app.iptvplayer.core.source.userKey
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import java.io.ByteArrayOutputStream

@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalTestApi::class)
class SettingsUiTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @get:Rule(order = 0)
    val fixture = BoundedDeviceRule()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun tab(text: String) =
        (hasText(text) or hasContentDescription(text)) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)

    private fun channel(text: String) =
        hasText(text) and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)

    private fun action(text: String) =
        hasText(text) and SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick)

    private fun category(text: String) =
        hasText(text) and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)

    private fun pressBack() {
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.waitForIdle()
    }

    @Test
    fun opensSettingsAndReturnsWithTheDeviceInputMode() {
        val tv = fixture.tv
        if (tv) remoteOpensSettingsAndReturns() else touchOpensSettingsGroupAndReturns()
    }

    @Test fun cancellingSettingsSaveDialogChangesNothing() {
        val repo = Repository(context)
        val before = runBlocking { repo.backup() }
        compose.runOnUiThread {
            compose.activity.setContent {
                app.iptvplayer.ui.AppTheme {
                    val files = app.iptvplayer.ui.settingsFile(repo) { error("Cancel must not restore") }
                    androidx.compose.material3.Button(onClick = files.save) { androidx.compose.material3.Text("F20 save") }
                }
            }
        }
        fun activate(matcher: SemanticsMatcher) {
            val node = compose.onNode(matcher)
            if (fixture.tv) {
                node.performSemanticsAction(SemanticsActions.RequestFocus)
                node.assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
            } else node.performTouchInput { click() }
        }
        activate(hasText("F20 save") and hasClickAction())
        compose.onNodeWithText(context.getString(R.string.settings_file_save_text)).assertIsDisplayed()
        activate(hasText(context.getString(R.string.cancel)) and hasClickAction() and hasAnyAncestor(isDialog()))
        compose.onNodeWithText(context.getString(R.string.settings_file_save_text)).assertDoesNotExist()
        assertEquals(before, runBlocking { repo.backup() })
    }

    @Test fun importsSyntheticDocumentThroughSettingsWithCancelAndError() {
        requireUiTestPackage(context.packageName)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val repo = Repository(context)
        val key = "${repo.source!!.userKey()}|movie|multi"
        runBlocking { repo.setVodFavorite(key, true) }
        val original = runBlocking { repo.backup() }
            .withSource(Source.Xtream("http://127.0.0.1:8765", "f20-transfer", "synthetic-password"))
        val folder = File(context.cacheDir, "updates").apply { mkdirs() }
        val file = File.createTempFile("f20-settings-", ".fervo", folder)
        try {
            file.outputStream().use { writeBackup(it, original, false, "F20-synthetic", 0) }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            assertEquals("content", uri.scheme)
            assertEquals("${context.packageName}.fileprovider", uri.authority)
            runBlocking { repo.setVodFavorite(key, false); repo.forget(listOf(key)) }
            val changed = runBlocking { repo.backup() }

            fun activate(matcher: SemanticsMatcher, scroll: Boolean = false) {
                compose.waitUntil(10_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
                val node = compose.onNode(matcher)
                if (scroll) node.performScrollTo()
                if (fixture.tv) {
                    compose.waitUntil(5_000) {
                        runCatching { node.performSemanticsAction(SemanticsActions.RequestFocus).assertIsFocused() }.isSuccess
                    }
                    node.assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
                } else node.performTouchInput { click() }
            }
            val more = context.getString(R.string.section_more)
            activate(if (fixture.tv) hasContentDescription(more) and hasClickAction() else tab(more))
            activate(action(context.getString(R.string.section_settings)))
            activate(action(context.getString(R.string.settings_file)), scroll = true)

            fun choose(result: Instrumentation.ActivityResult) {
                val filter = IntentFilter(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    addDataType("*/*")
                }
                // Stub only the external picker; the real launcher, URI reader and confirmation UI run.
                val monitor = instrumentation.addMonitor(filter, result, true)
                try {
                    activate(action(context.getString(R.string.settings_file_load)))
                    compose.waitForIdle()
                    assertEquals("OpenDocument must be intercepted exactly once", 1, monitor.hits)
                } finally {
                    instrumentation.removeMonitor(monitor)
                }
            }
            fun returnedFile() = Instrumentation.ActivityResult(Activity.RESULT_OK,
                Intent().setData(uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
            fun awaitText(id: Int) = compose.waitUntil(10_000) {
                compose.onAllNodes(hasText(context.getString(id))).fetchSemanticsNodes().isNotEmpty()
            }
            fun dialogAction(id: Int) = action(context.getString(id)) and hasAnyAncestor(isDialog())

            choose(Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null))
            assertEquals(changed, runBlocking { repo.backup() })
            choose(returnedFile())
            awaitText(R.string.settings_file_replace_title)
            assertEquals(changed, runBlocking { repo.backup() })
            activate(dialogAction(R.string.cancel))
            assertEquals(changed, runBlocking { repo.backup() })

            file.writeText("F20 damaged synthetic file")
            choose(returnedFile())
            awaitText(R.string.settings_file_load_failed)
            assertEquals(changed, runBlocking { repo.backup() })
            activate(dialogAction(R.string.close))

            file.outputStream().use { writeBackup(it, original, false, "F20-synthetic", 0) }
            choose(returnedFile())
            awaitText(R.string.settings_file_replace_title)
            activate(dialogAction(R.string.settings_file_replace))
            compose.waitUntil(10_000) {
                runBlocking {
                    repo.watch(key)?.position == 30_000L && repo.backup().library == original.library &&
                        repo.settings == original.settings &&
                        Repository(context).source == (original.registry!!.primary!!.source as Source.Xtream).copy(pass = "") &&
                        Repository(context).passwordMissing
                }
            }
            assertEquals(original.settings, repo.settings)
            val restored = Repository(context)
            assertEquals((original.registry!!.primary!!.source as Source.Xtream).copy(pass = ""), restored.source)
            assertTrue(restored.passwordMissing) // Missing password must stop automatic provider loading.
        } finally {
            check(file.delete() || !file.exists()) { "Cannot remove synthetic settings file" }
        }
    }

    @Test fun syntheticSettingsFileRestoresHistoryFavoritesAndHidesXtreamPassword() = runBlocking {
        requireUiTestPackage(context.packageName)
        val repo = Repository(context)
        val source = repo.source!!
        val key = "${source.userKey()}|movie|multi"
        repo.setVodFavorite(key, true)
        repo.setVodCategoriesHidden(source, VodKind.MOVIE, listOf("Movies"), true)
        val original = repo.backup()
        val bytes = ByteArrayOutputStream().also { repo.saveSettingsFile(it, false, "F20-synthetic") }.toByteArray()
        repo.setVodFavorite(key, false)
        repo.forget(listOf(key))
        repo.settings = repo.settings.copy(homeVisible = !original.settings!!.homeVisible)
        val changed = repo.backup()
        val pending = repo.readSettingsFile(bytes.inputStream())
        assertEquals(changed, repo.backup()) // Reading, or cancelling before Replace, writes nothing.
        repo.restore(pending)
        assertEquals(original, repo.backup())
        assertEquals(30_000L, repo.watch(key)!!.position)

        val beforeInvalid = repo.backup()
        try {
            repo.readSettingsFile("not a settings file".byteInputStream())
            fail("Damaged settings file must be rejected")
        } catch (_: CoreException) {
            assertEquals(beforeInvalid, repo.backup())
        }
        val synthetic = original.withSource(Source.Xtream("http://127.0.0.1:8765", "f20-user", "f20-password"))
        val sanitized = ByteArrayOutputStream().also { writeBackup(it, synthetic, false, "F20-synthetic", 0) }.toByteArray()
        val noPassword = repo.readSettingsFile(sanitized.inputStream())
        assertTrue(noPassword.passwordMissing)
        assertEquals("", (noPassword.registry!!.primary!!.source as Source.Xtream).pass)
        val included = ByteArrayOutputStream().also { writeBackup(it, synthetic, true, "F20-synthetic", 0) }.toByteArray()
        assertEquals("f20-password", (repo.readSettingsFile(included.inputStream()).registry!!.primary!!.source as Source.Xtream).pass)
    }

    private fun Backup.withSource(source: Source.Xtream): Backup {
        val state = requireNotNull(registry)
        return copy(registry = state.copy(entries = state.entries.map { if (it.id == state.primaryId) it.copy(source = source) else it }))
    }

    private fun touchOpensSettingsGroupAndReturns() {
        val more = tab(context.getString(R.string.section_more))
        val settings = context.getString(R.string.section_settings)
        val playlist = context.getString(R.string.settings_playlist)

        compose.waitUntil(10_000) { compose.onAllNodes(tab(context.getString(R.string.section_live))).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(more).performTouchInput { click() }
        compose.onNode(action(settings)).performTouchInput { click() }
        compose.onNode(action(playlist)).assertIsDisplayed().performTouchInput { click() }
        compose.onNodeWithText(context.getString(R.string.settings_refresh_now)).assertIsDisplayed()

        pressBack()
        compose.onNode(action(playlist)).assertIsDisplayed()
        pressBack()
        compose.onNode(more).assertIsSelected()
        compose.onNodeWithText(context.getString(R.string.more_favorites)).assertIsDisplayed()
    }

    private fun remoteOpensSettingsAndReturns() {
        val live = context.getString(R.string.section_live)
        val settings = action(context.getString(R.string.section_settings))
        val first = channel("Test MP4")

        compose.waitUntil(10_000) { compose.onAllNodes(first).fetchSemanticsNodes().isNotEmpty() }
        compose.waitUntil(10_000) { runCatching { compose.onNode(first).assertIsFocused() }.isSuccess }
        pressBack()
        compose.waitUntil(5_000) {
            runCatching { compose.onNode(category(context.getString(R.string.group_all))).assertIsFocused() }.isSuccess
        }
        pressBack()
        compose.waitUntil(5_000) { runCatching { compose.onNodeWithContentDescription(live).assertIsFocused() }.isSuccess }
        compose.onRoot().performKeyInput {
            repeat(4) { pressKey(Key.DirectionDown) }
            pressKey(Key.DirectionCenter)
        }
        compose.waitUntil(5_000) {
            runCatching { compose.onNode(action(context.getString(R.string.more_favorites))).assertIsFocused() }.isSuccess
        }
        compose.onRoot().performKeyInput { repeat(2) { pressKey(Key.DirectionDown) } }
        compose.onNode(settings).assertIsFocused()
        compose.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
        compose.onNode(action(context.getString(R.string.settings_playlist))).assertIsDisplayed()

        compose.waitUntil(5_000) { runCatching { compose.onNode(action(context.getString(R.string.settings_playlist))).assertIsFocused() }.isSuccess }
        compose.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
        val source = action(context.getString(R.string.settings_source))
        repeat(3) {
            if (compose.onAllNodes(source and isFocused()).fetchSemanticsNodes().isEmpty()) compose.onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        }
        compose.onNode(source).assertIsFocused()
        compose.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
        compose.waitUntil(5_000) { runCatching { compose.onNodeWithText(context.getString(R.string.source_title)).assertIsDisplayed() }.isSuccess }
        pressBack()
        compose.waitUntil(5_000) { runCatching { compose.onNode(source).assertIsFocused() }.isSuccess }
        pressBack()
        compose.waitUntil(5_000) { runCatching { compose.onNode(action(context.getString(R.string.settings_playlist))).assertIsFocused() }.isSuccess }
        pressBack()
        compose.waitUntil(5_000) { runCatching { compose.onNode(settings).assertIsFocused() }.isSuccess }
    }
}
