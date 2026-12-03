package app.iptvplayer

import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import org.junit.rules.TestRule
import org.junit.runners.model.Statement
import app.iptvplayer.core.model.Source
import app.iptvplayer.core.db.ChannelFilter
import app.iptvplayer.core.db.ChannelGroup
import app.iptvplayer.core.db.Visibility
import app.iptvplayer.core.source.cacheKey
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasParent
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.swipe
import org.junit.Assert.assertEquals
import android.view.ViewConfiguration
import android.view.KeyEvent
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.longClick
import app.iptvplayer.core.Repository
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertTrue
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
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.pressKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalTestApi::class)
class LiveGuideUiTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @get:Rule(order = 0)
    val fixture = BoundedDeviceRule()

    private val playlistRequests = AtomicInteger()
    private val updatedPlaylist = AtomicBoolean()

    @get:Rule(order = 1)
    val playlist = TestRule { base, description ->
        object : Statement() {
            override fun evaluate() {
                if (description.methodName != "channelMenuFavoritesHiddenResetAndReorderCancel") {
                    base.evaluate()
                    return
                }
                val server = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
                val failure = AtomicReference<Throwable>()
                val worker = thread(name = "management-playlist") {
                    try {
                        while (!server.isClosed) server.accept().use { socket ->
                            socket.soTimeout = 2_000
                            val reader = socket.getInputStream().bufferedReader()
                            var line = reader.readLine()
                            while (!line.isNullOrEmpty()) line = reader.readLine()
                            val title = if (updatedPlaylist.get()) "Provider MP4 refreshed" else "Test MP4"
                            val text = "#EXTM3U\n" + listOf(
                                Triple("Formats", title, "mp4"),
                                Triple("Formats", if (updatedPlaylist.get()) "Provider TS refreshed" else "Test MPEG-TS", "mpeg2.ts"),
                                Triple("Edge cases", "Missing logo", "extensionless"),
                                Triple("Sports", "Test Sports", "sports"),
                                Triple("News", "Test News", "news"),
                            ).joinToString("") { (group, name, path) ->
                                "#EXTINF:-1 group-title=\"$group\",$name\nhttp://127.0.0.1:8765/live/$path\n"
                            }
                            val bytes = text.toByteArray(Charsets.UTF_8)
                            socket.getOutputStream().apply {
                                write(("HTTP/1.1 200 OK\r\nContent-Type: application/vnd.apple.mpegurl\r\n" +
                                    "Content-Length: ${bytes.size}\r\nConnection: close\r\n\r\n").toByteArray())
                                write(bytes)
                                flush()
                            }
                            playlistRequests.incrementAndGet()
                        }
                    } catch (error: Throwable) {
                        if (!server.isClosed) failure.set(error)
                    }
                }
                try {
                    Repository(context).apply {
                        val synthetic = Source.M3u("http://127.0.0.1:${server.localPort}/playlist.m3u")
                        runBlocking { load(synthetic) }
                        source = synthetic
                    }
                    base.evaluate()
                } finally {
                    server.close()
                    worker.join(3_000)
                    check(!worker.isAlive) { "Management playlist server did not stop" }
                    failure.get()?.let { throw AssertionError("Management playlist server failed", it) }
                }
            }
        }
    }

    @get:Rule(order = 2)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun tab(text: String) =
        (hasText(text) or hasContentDescription(text)) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)

    private fun channel(text: String) =
        hasText(text) and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)

    private fun category(text: String) =
        hasText(text) and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)

    private fun pressBack() {
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.waitForIdle()
    }

    @Test
    fun switchesBetweenLiveAndGuideWithTheDeviceInputMode() {
        val tv = fixture.tv
        if (tv) remoteSwitchesBetweenLiveAndGuide() else touchSwitchesBetweenLiveAndGuide()
    }

    private fun key(code: Int) {
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(code)
        compose.waitForIdle()
    }

    private fun awaitFocused(node: SemanticsNodeInteraction) {
        try { compose.waitUntil(5_000) { runCatching { node.assertIsFocused() }.isSuccess } }
        catch (e: ComposeTimeoutException) { throw AssertionError(compose.onRoot(useUnmergedTree = true).printToString(maxDepth = 50), e) }
    }

    private fun choose(text: String) {
        val action = hasText(text) and hasClickAction()
        if (fixture.tv) {
            repeat(24) {
                if (compose.onAllNodes(action and isFocused()).fetchSemanticsNodes().isNotEmpty()) {
                    key(KeyEvent.KEYCODE_DPAD_CENTER)
                    return
                }
                key(KeyEvent.KEYCODE_DPAD_DOWN)
            }
            error("Remote could not reach $text\n" + compose.onRoot(useUnmergedTree = true).printToString())
        } else {
            compose.waitUntil(5_000) { compose.onAllNodes(action).fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(action).performTouchInput { click() }
        }
    }

    @Test
    fun channelMenuFavoritesHiddenResetAndReorderCancel() {
        val repo = Repository(context)
        val source = checkNotNull(repo.source)
        val channelKey = "http://127.0.0.1:8765/live/mp4"
        val settingsBefore = repo.settings
        runBlocking { repo.setEpgShift(channelKey, 60) }
        var first = channel("Test MP4")
        fun openMenu() {
            if (fixture.tv) {
                compose.waitUntil(5_000) { compose.onAllNodes(first and isFocused()).fetchSemanticsNodes().isNotEmpty() }
                key(KeyEvent.KEYCODE_MENU)
            } else compose.onNode(first).performTouchInput { longClick() }
        }
        compose.waitUntil(10_000) { compose.onAllNodes(first).fetchSemanticsNodes().isNotEmpty() }
        openMenu()
        pressBack()
        compose.onNode(first).assertIsDisplayed()
        openMenu()
        choose(context.getString(R.string.favorite_add))
        compose.waitUntil(5_000) { runBlocking { repo.channel(source, channelKey)?.favorite == true } }
        if (!fixture.tv) {
            openMenu()
            choose(context.getString(R.string.rename))
            compose.onNode(hasSetTextAction()).performTextReplacement("My MP4")
            choose(context.getString(R.string.done))
            first = channel("My MP4")
            compose.waitUntil(5_000) { compose.onAllNodes(first).fetchSemanticsNodes().isNotEmpty() }
            openMenu()
            choose(context.getString(R.string.collection_add))
            choose(context.getString(R.string.collection_new))
            compose.onNode(hasSetTextAction()).performTextReplacement("My collection")
            choose(context.getString(R.string.done))
            compose.waitUntil(5_000) { runBlocking { repo.collections().first().any { it.name == "My collection" } } }
        }
        openMenu()
        choose(context.getString(R.string.hide))
        compose.waitUntil(5_000) { runBlocking { repo.channel(source, channelKey)?.hidden == true } }
        compose.waitUntil(5_000) { compose.onAllNodes(first).fetchSemanticsNodes().isEmpty() }

        val formats = category("Formats")
        val inReorder = hasAnyAncestor(isDialog())
        fun revealCategory(target: SemanticsMatcher) {
            // Favorites and collections can move provider chips outside the composed LazyRow.
            compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange))
                .performScrollToNode(target)
            compose.onNode(target).assertIsDisplayed()
        }
        fun dragFormats() {
            val handle = hasContentDescription(context.getString(R.string.fav_move)) and hasParent(hasAnyDescendant(hasText("Formats"))) and inReorder
            // Consume touch slop, then cross the 28dp reorder threshold exactly once.
            val distance = ViewConfiguration.get(context).scaledTouchSlop + 36 * context.resources.displayMetrics.density
            compose.onNode(handle, useUnmergedTree = true).performTouchInput {
                swipe(Offset(center.x, center.y), Offset(center.x, center.y + distance), 500)
            }
        }
        if (!fixture.tv) {
            revealCategory(formats)
            compose.onNode(formats).performTouchInput { longClick() }
            choose(context.getString(R.string.fav_move))
            dragFormats()
            assertTrue("Draft must actually move Formats", compose.onNode(hasText("Formats") and inReorder).fetchSemanticsNode().boundsInRoot.top >
                compose.onNode(hasText("Edge cases") and inReorder).fetchSemanticsNode().boundsInRoot.top)
            compose.onNodeWithContentDescription(context.getString(R.string.save)).performTouchInput { click() }
            compose.waitUntil(5_000) { runBlocking { repo.categories(source, true).first().first().name == "Edge cases" } }

            val before = playlistRequests.get()
            val savedBefore = checkNotNull(runBlocking { repo.savedAt(source) })
            updatedPlaylist.set(true)
            compose.onNode(tab(context.getString(R.string.section_more))).performTouchInput { click() }
            choose(context.getString(R.string.section_settings))
            choose(context.getString(R.string.settings_playlist))
            choose(context.getString(R.string.settings_refresh_now))
            compose.waitUntil(10_000) {
                playlistRequests.get() > before && runBlocking {
                    (repo.savedAt(source) ?: 0) > savedBefore &&
                        repo.channel(source, "http://127.0.0.1:8765/live/mpeg2.ts")?.channel?.name == "Provider TS refreshed"
                }
            }
            val status = context.getString(R.string.playlist_updated_at, "").trim()
            compose.waitUntil(10_000) {
                compose.onAllNodes(hasText(context.getString(R.string.settings_refresh_now)) and hasText(status, substring = true)).fetchSemanticsNodes().isNotEmpty()
            }
            pressBack()
            pressBack()
            compose.onNode(tab(context.getString(R.string.section_live))).performTouchInput { click() }
            revealCategory(category(context.getString(R.string.group_all)))
            compose.waitUntil(5_000) { compose.onAllNodes(category(context.getString(R.string.group_all))).fetchSemanticsNodes().isNotEmpty() }
            assertTrue("Hidden row stays absent after refresh", compose.onAllNodes(first).fetchSemanticsNodes().isEmpty())
            assertTrue("Hidden edit survives refresh", runBlocking { repo.channel(source, channelKey)?.hidden == true })
            assertEquals("My MP4", runBlocking { repo.channel(source, channelKey)?.channel?.name })
            assertTrue("Favorite survives refresh", runBlocking { repo.channel(source, channelKey)?.favorite == true })
            assertEquals(listOf("Edge cases", "Formats", "Sports", "News"), runBlocking { repo.categories(source, true).first().map { it.name } })
            val collection = runBlocking { repo.collections().first().single { it.name == "My collection" } }
            assertEquals(1, runBlocking { repo.channelCount(ChannelFilter(source.cacheKey(), ChannelGroup.Collection(collection.id), visibility = Visibility.ALL)) })
        }

        val all = category(context.getString(R.string.group_all))
        if (fixture.tv) {
            pressBack()
            awaitFocused(compose.onNode(all))
            key(KeyEvent.KEYCODE_MENU)
            awaitFocused(compose.onNode(hasText(context.getString(R.string.reset_all)) and hasClickAction()))
        } else compose.onNode(all).performTouchInput { longClick() }
        choose(context.getString(R.string.show_hidden))
        compose.waitUntil(5_000) { compose.onAllNodes(first).fetchSemanticsNodes().isNotEmpty() }
        if (fixture.tv) key(KeyEvent.KEYCODE_MENU)
        else {
            revealCategory(all)
            compose.onNode(all).performTouchInput { longClick() }
        }
        choose(context.getString(R.string.reset_all))
        compose.waitUntil(5_000) { compose.onAllNodes(isDialog()).fetchSemanticsNodes().isNotEmpty() }
        // Confirmation has a separate focus order from the vertical action sheet.
        if (fixture.tv) {
            key(KeyEvent.KEYCODE_DPAD_RIGHT)
            key(KeyEvent.KEYCODE_DPAD_CENTER)
        } else choose(context.getString(R.string.reset))
        compose.waitUntil(5_000) { runBlocking { repo.channel(source, channelKey)?.hidden == false } }
        if (!fixture.tv) {
            first = channel("Provider MP4 refreshed")
            compose.waitUntil(5_000) { compose.onAllNodes(first).fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(first).assertIsDisplayed()
            assertEquals("Provider MP4 refreshed", runBlocking { repo.channel(source, channelKey)?.channel?.name })
            val collection = runBlocking { repo.collections().first().single() }
            assertEquals("My collection", collection.name)
            assertEquals(1, runBlocking { repo.channelCount(ChannelFilter(source.cacheKey(), ChannelGroup.Collection(collection.id))) })
            assertEquals(60, runBlocking { repo.channelEpgShift(channelKey) })
            assertEquals(settingsBefore, repo.settings)
        }
        assertTrue("Reset must preserve favorites", runBlocking { repo.channel(source, channelKey)?.favorite == true })

        // Reorder is offered for a concrete category, not the aggregate All list.
        if (fixture.tv) {
            repeat(12) {
                if (compose.onAllNodes(formats and isFocused()).fetchSemanticsNodes().isEmpty()) key(KeyEvent.KEYCODE_DPAD_DOWN)
            }
            compose.onNode(formats).assertIsFocused()
            key(KeyEvent.KEYCODE_MENU)
        } else {
            revealCategory(formats)
            compose.onNode(formats).performTouchInput { longClick() }
        }
        choose(context.getString(R.string.fav_move))
        compose.waitUntil(5_000) { compose.onAllNodes(isDialog()).fetchSemanticsNodes().isNotEmpty() }
        if (fixture.tv) {
            key(KeyEvent.KEYCODE_DPAD_CENTER)
            key(KeyEvent.KEYCODE_DPAD_DOWN)
        } else {
            dragFormats()
            assertTrue("Cancel must discard a changed draft", compose.onNode(hasText("Formats") and inReorder).fetchSemanticsNode().boundsInRoot.top >
                compose.onNode(hasText("Edge cases") and inReorder).fetchSemanticsNode().boundsInRoot.top)
        }
        pressBack() // cancel the draft, retaining the persisted order
        compose.waitUntil(5_000) { compose.onAllNodes(isDialog()).fetchSemanticsNodes().isEmpty() }
        val categories = runBlocking { repo.categories(source, true).first() }
        assertEquals(listOf("Formats", "Edge cases", "Sports", "News"), categories.map { it.name })
        compose.onNode(first).assertIsDisplayed()
    }

    private fun touchSwitchesBetweenLiveAndGuide() {
        val live = tab(context.getString(R.string.section_live))
        val guide = tab(context.getString(R.string.section_guide))

        compose.waitUntil(10_000) { compose.onAllNodes(live).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(guide).performTouchInput { click() }
        try { compose.onNode(guide).assertIsSelected() }
        catch (e: AssertionError) { throw AssertionError(compose.onRoot(useUnmergedTree = true).printToString(), e) }
        compose.onNodeWithText(context.getString(R.string.guide_none_title)).assertIsDisplayed()

        compose.onNode(live).performTouchInput { click() }
        try { compose.onNode(live).assertIsSelected() }
        catch (e: AssertionError) { throw AssertionError(compose.onRoot(useUnmergedTree = true).printToString(), e) }
        compose.onNode(channel("Test MP4")).assertIsDisplayed()
    }

    private fun remoteSwitchesBetweenLiveAndGuide() {
        val liveText = context.getString(R.string.section_live)
        val guideText = context.getString(R.string.section_guide)
        val live = tab(liveText)
        val guide = tab(guideText)
        val first = channel("Test MP4")

        compose.waitUntil(10_000) { compose.onAllNodes(first).fetchSemanticsNodes().isNotEmpty() }
        compose.waitUntil(10_000) { runCatching { compose.onNode(first).assertIsFocused() }.isSuccess }
        pressBack()
        compose.waitUntil(5_000) {
            runCatching { compose.onNode(category(context.getString(R.string.group_all))).assertIsFocused() }.isSuccess
        }
        pressBack()
        awaitFocused(compose.onNodeWithContentDescription(liveText))
        compose.onRoot().performKeyInput {
            pressKey(Key.DirectionDown)
            pressKey(Key.DirectionCenter)
        }
        try { compose.onNode(guide).assertIsSelected() }
        catch (e: AssertionError) { throw AssertionError(compose.onRoot(useUnmergedTree = true).printToString(), e) }
        compose.onNodeWithText(context.getString(R.string.guide_none_title)).assertIsDisplayed()

        pressBack()
        awaitFocused(compose.onNodeWithContentDescription(guideText))
        compose.onRoot().performKeyInput {
            pressKey(Key.DirectionUp)
            pressKey(Key.DirectionCenter)
        }
        try { compose.onNode(live).assertIsSelected() }
        catch (e: AssertionError) { throw AssertionError(compose.onRoot(useUnmergedTree = true).printToString(), e) }
        compose.onNode(channel("Test MP4")).assertIsDisplayed()
    }
}
