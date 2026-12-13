package app.iptvplayer

import android.app.UiModeManager
import android.content.res.Configuration
import android.os.SystemClock
import android.view.SurfaceView
import android.view.ViewGroup
import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.ui.platform.ComposeView
import androidx.room.Room
import androidx.room.RoomDatabase
import app.iptvplayer.core.db.AppDb
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicInteger
import app.iptvplayer.ui.MAX_REORDER_CHANNELS
import kotlinx.coroutines.*
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import android.view.View
import android.net.Uri
import org.robolectric.Shadows.shadowOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.input.key.Key
import app.iptvplayer.core.Defaults
import app.iptvplayer.core.source.cacheKey
import app.iptvplayer.core.Repository
import app.iptvplayer.core.db.EpgStore
import app.iptvplayer.core.model.Programme
import app.iptvplayer.core.model.Settings
import app.iptvplayer.core.model.Source
import app.iptvplayer.core.player.PlayerSession
import app.iptvplayer.core.player.PlaybackEngine
import app.iptvplayer.core.player.PlaybackState
import app.iptvplayer.core.player.PlayItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import app.iptvplayer.ui.AppTheme
import app.iptvplayer.ui.LiveManagementScreen
import app.iptvplayer.ui.LiveScreen
import app.iptvplayer.ui.SearchScreen
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w1280dp-h720dp-land-television")
@OptIn(ExperimentalTestApi::class)
class LiveNavigationTest {
    @get:Rule(order = 0) val input = RemoteInputModeRule()
    @get:Rule(order = 3) val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule(order = 1) val tmp = TemporaryFolder()
    private lateinit var repo: Repository
    private lateinit var source: Source
    private lateinit var playlist: java.io.File
    private var database: AppDb? = null
    // Compose must cancel its Room collectors before the database closes; the temporary directory is removed last.
    @get:Rule(order = 2) val databaseCloser = object : TestWatcher() {
        override fun finished(description: Description) { database?.close() }
    }
    private val engine = TestEngine()
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val blockPage = AtomicBoolean(false)
    private val pageStarted = CountDownLatch(1)
    private val pageReleased = CountDownLatch(1)
    private val pageDelayMs = AtomicLong(0)
    private val blockOrder = AtomicBoolean(false)
    private val orderStarted = CountDownLatch(1)
    private val orderReleased = CountDownLatch(1)
    private val orderWrites = AtomicInteger(0)
    private val ticks = MutableStateFlow(System.currentTimeMillis())

    @After fun close() {
        orderReleased.countDown()
        pageReleased.countDown()
        runBlocking { background.coroutineContext[Job]?.cancelAndJoin() }
        compose.runOnUiThread {
            val root = compose.activity.findViewById<ViewGroup>(android.R.id.content)
            (root.getChildAt(0) as? ComposeView)?.disposeComposition()
        }
    }

    private fun start(
        tv: Boolean = true,
        channels: Int = 30,
        duplicate: Boolean = false,
        settings: Settings = Settings(preview = false, rememberLive = false, liveTiles = false),
        favorite: Int? = null,
        search: Boolean = false,
        schedule: Boolean = false,
        management: Boolean = false,
        collection: String? = null,
    ) {
        shadowOf(compose.activity.getSystemService(UiModeManager::class.java)).setCurrentModeType(if (tv) Configuration.UI_MODE_TYPE_TELEVISION else Configuration.UI_MODE_TYPE_NORMAL)
        val file = tmp.newFile("live.m3u")
        playlist = file
        file.writeText("#EXTM3U\n" + (1..channels).joinToString("") {
            "#EXTINF:-1 group-title=\"News\",Channel $it\nhttps://example.invalid/${if (duplicate && it == 4) 1 else it}\n"
        })
        source = Source.M3u("content://test/live.m3u")
        shadowOf(compose.activity.contentResolver).registerInputStreamSupplier(Uri.parse("content://test/live.m3u")) { file.inputStream() }
        val db = Room.databaseBuilder(compose.activity, AppDb::class.java, tmp.newFile("live.db").path)
            .allowMainThreadQueries()
            .setQueryCallback(object : RoomDatabase.QueryCallback {
                override fun onQuery(sqlQuery: String, bindArgs: List<Any?>) {
                    if (sqlQuery.startsWith("DELETE FROM channel_order")) {
                        orderWrites.incrementAndGet()
                        if (blockOrder.compareAndSet(true, false)) {
                            orderStarted.countDown()
                            check(orderReleased.await(20, TimeUnit.SECONDS))
                        }
                    }
                    if (sqlQuery.contains("FROM channel ch")) {
                        if (blockPage.compareAndSet(true, false)) {
                            pageStarted.countDown()
                            check(pageReleased.await(10, TimeUnit.SECONDS))
                        }
                        if (sqlQuery.startsWith("SELECT ch.id AS id")) Thread.sleep(pageDelayMs.get())
                    }
                }
            }, Executor { it.run() }).build()
        database = db
        repo = Repository(compose.activity, db)
        runBlocking {
            repo.load(source)
            favorite?.let { repo.setFavorite(source, "https://example.invalid/$it", true) }
            collection?.let {
                val id = repo.createCollection(it)
                val channel = repo.firstChannels(app.iptvplayer.core.db.ChannelFilter(source.cacheKey()), 1).single()
                repo.addToCollection(id, channel.channel.key)
            }
        }
        if (schedule) {
            val now = System.currentTimeMillis()
            EpgStore(db).storeShortEpg(
                "https://example.invalid/1",
                listOf(
                    Programme(now - 30 * 60_000, now + 30 * 60_000, "Current programme"),
                    Programme(now + 30 * 60_000, now + 90 * 60_000, "Future programme", "Future details"),
                ),
                now,
            )
            EpgStore(db).storeShortEpg(
                "https://example.invalid/2",
                listOf(
                    Programme(now - 30 * 60_000, now + 30 * 60_000, "Channel 2 current"),
                    Programme(now + 30 * 60_000, now + 90 * 60_000, "Channel 2 future"),
                ),
                now,
            )
        }
        val player = PlayerSession { engine }
        compose.setContent {
            AppTheme {
                if (management) LiveManagementScreen(repo, source, onClose = {})
                else if (search) SearchScreen(
                    repo, source, player, Settings(preview = false), true, null, emptySet(), null, {}, { _, _ -> }, null,
                ) else LiveScreen(repo, source, player,
                    settings, true, null, {}, ticks = ticks)
            }
        }
        if (!search && !management) compose.waitUntil(10_000) { compose.onAllNodesWithText("Channel 1").fetchSemanticsNodes().isNotEmpty() }
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
    }

    private fun phoneLandscapeViewport() {
        shadowOf(compose.activity.windowManager.defaultDisplay).apply {
            setWidth(800)
            setRealWidth(800)
            setHeight(360)
            setRealHeight(360)
        }
        compose.activity.window.setLayout(800, 360)
    }

    private fun phonePortraitViewport() {
        shadowOf(compose.activity.windowManager.defaultDisplay).apply {
            setWidth(360)
            setRealWidth(360)
            setHeight(800)
            setRealHeight(800)
        }
        compose.activity.window.setLayout(360, 800)
    }

    @Test
    @Config(qualifiers = "en-w800dp-h360dp-land")
    fun landscapePhoneKeepsMainSectionsAtTheLeft() {
        phoneLandscapeViewport()
        start(tv = false)
        val home = compose.onNodeWithContentDescription(compose.activity.getString(R.string.section_home))
        val more = compose.onNodeWithContentDescription(compose.activity.getString(R.string.section_more))
        home.assertIsDisplayed()
        more.assertIsDisplayed()
        val channelLeft = compose.onNodeWithText("Channel 1").getUnclippedBoundsInRoot().left
        assertTrue(home.getUnclippedBoundsInRoot().right <= channelLeft)
        assertTrue(more.getUnclippedBoundsInRoot().right <= channelLeft)
    }

    @Test
    @Config(qualifiers = "en-w800dp-h360dp-land")
    fun compactLandscapeUsesCategoryChooserAndLeavesRoomForChannelNames() {
        phoneLandscapeViewport()
        start(tv = false, channels = 3)
        compose.onNodeWithText(compose.activity.getString(R.string.categories)).assertDoesNotExist()
        val row = compose.onNode(hasText("Channel 1") and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick))
        val rowBounds = row.getUnclippedBoundsInRoot()
        assertTrue(rowBounds.right - rowBounds.left >= androidx.compose.ui.unit.Dp(300f))
        row.performSemanticsAction(SemanticsActions.RequestFocus)
        compose.onRoot().performKeyInput { pressKey(Key.DirectionLeft) }
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.categories)).assertIsFocused().performClick()
        compose.onNodeWithText("News").assertIsDisplayed().performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.guide_category)).assertDoesNotExist()
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("Channel 1") and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)).fetchSemanticsNodes().isNotEmpty() }
        row.assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "en-w800dp-h360dp-land")
    fun compactPreviewErrorStaysBelowTheToolbar() {
        phoneLandscapeViewport()
        start(tv = false, channels = 3, settings = Settings(preview = true, rememberLive = false, liveTiles = false))
        compose.onNode(hasText("Channel 1") and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)).performClick()
        compose.runOnIdle {
            engine.state.value = PlaybackState(
                paused = false,
                error = app.iptvplayer.core.player.PlaybackError(app.iptvplayer.core.player.PlaybackError.Kind.Network, "synthetic"),
            )
        }
        compose.onNodeWithText(compose.activity.getString(R.string.preview_error_touch)).assertIsDisplayed()
        val toolbarBottom = compose.onNodeWithTag("live-toolbar").getUnclippedBoundsInRoot().bottom
        val preview = compose.onNodeWithTag("live-preview-overlay").getUnclippedBoundsInRoot()
        assertTrue("Preview must not cover the toolbar", preview.top >= toolbarBottom)
        assertTrue("Preview retains its video aspect ratio", kotlin.math.abs((preview.right - preview.left).value / (preview.bottom - preview.top).value - 16f / 9f) < 0.02f)
    }

    @Test fun managementStartsOnAVisibleRemoteTarget() {
        start(channels = 1, management = true)
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.back)).assertIsFocused()
    }

    @Test
    @Config(qualifiers = "en-w800dp-h360dp-land-television")
    fun forcedTvLandscapeKeepsNoProgrammeVisible() {
        phoneLandscapeViewport()
        start(tv = true, channels = 3)
        compose.onNodeWithText(compose.activity.getString(R.string.no_programme)).assertIsDisplayed()
    }

    @Test fun favoriteTileShowsHeart() {
        start(channels = 1, settings = Settings(preview = false, rememberLive = false, liveTiles = true), favorite = 1)
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.row_favorite)).assertIsDisplayed()
    }

    @Test fun searchResultMenuTogglesFavorite() {
        start(tv = false, channels = 3, search = true)
        compose.onNode(hasSetTextAction()).performTextInput("Channel 1")
        compose.mainClock.advanceTimeBy(500)
        val channel = hasText("Channel 1") and !hasSetTextAction() and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)
        compose.waitUntil(10_000) { compose.onAllNodes(channel).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(channel).performSemanticsAction(SemanticsActions.OnLongClick)
        compose.waitForIdle()
        compose.onNodeWithText(compose.activity.getString(R.string.favorite_add))
            .performSemanticsAction(SemanticsActions.RequestFocus)
        compose.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
        compose.waitForIdle()
        assertTrue(runBlocking { repo.channel(source, "https://example.invalid/1")?.favorite == true })
        compose.waitUntil(10_000) {
            compose.onAllNodesWithContentDescription(compose.activity.getString(R.string.row_favorite)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test fun searchResultRemoteMenusToggleFavoriteAndRestoreFocus() {
        start(channels = 3, search = true)
        compose.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
        compose.waitUntil(5_000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasSetTextAction()).performTextInput("Channel 1")
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitUntil(5_000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isEmpty() }
        compose.mainClock.advanceTimeBy(500)
        val channel = hasText("Channel 1") and !hasSetTextAction() and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)
        compose.waitUntil(10_000) { compose.onAllNodes(channel).fetchSemanticsNodes().isNotEmpty() }
        focusWhenReady(channel)

        compose.onRoot().performKeyInput { pressKey(Key.Menu) }
        compose.onNodeWithText(compose.activity.getString(R.string.favorite_add)).assertIsFocused()
        compose.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
        compose.waitUntil(10_000) { runBlocking { repo.channel(source, "https://example.invalid/1")?.favorite == true } }
        compose.onNode(channel).assertIsFocused()

        compose.runOnUiThread {
            val down = SystemClock.uptimeMillis()
            compose.activity.dispatchKeyEvent(AndroidKeyEvent(down, down, AndroidKeyEvent.ACTION_DOWN, AndroidKeyEvent.KEYCODE_DPAD_CENTER, 0))
            compose.activity.dispatchKeyEvent(AndroidKeyEvent(down, down + 500, AndroidKeyEvent.ACTION_DOWN, AndroidKeyEvent.KEYCODE_DPAD_CENTER, 1, 0, -1, 0, AndroidKeyEvent.FLAG_LONG_PRESS))
            compose.activity.dispatchKeyEvent(AndroidKeyEvent(down, down + 501, AndroidKeyEvent.ACTION_UP, AndroidKeyEvent.KEYCODE_DPAD_CENTER, 0))
        }
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText(compose.activity.getString(R.string.favorite_remove)) and isFocused()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(compose.activity.getString(R.string.favorite_remove)).assertIsFocused()
        compose.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
        compose.waitUntil(10_000) { runBlocking { repo.channel(source, "https://example.invalid/1")?.favorite == false } }
        compose.onNode(channel).assertIsFocused()
    }

    @Test fun opensOnFirstChannelAndRemoteMovesToNext() {
        start()
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick) and hasText("Channel 1")).assertIsFocused()
        compose.onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick) and hasText("Channel 2")).assertIsFocused()
    }

    @Test
    @Config(qualifiers = "en-w360dp-h800dp-port")
    fun portraitForcedTvKeepsChannelAreaVisibleAndRemoteFocus() {
        phonePortraitViewport()
        val prefs = compose.activity.getSharedPreferences(TV_MODE_PREFS, android.content.Context.MODE_PRIVATE)
        val hadOverride = prefs.contains("forcedTv")
        val previous = prefs.getBoolean("forcedTv", false)
        try {
            compose.activity.applyTvModeIntent(android.content.Intent().putExtra(TV_MODE_EXTRA, "tv"))
            start(tv = false, channels = 3, settings = Settings(preview = false, rememberLive = false))
            assertEquals(Configuration.UI_MODE_TYPE_NORMAL, compose.activity.getSystemService(UiModeManager::class.java).currentModeType)
            assertTrue(compose.activity.isTv())
            assertEquals(360, compose.activity.resources.configuration.screenWidthDp)
            assertEquals(Configuration.ORIENTATION_PORTRAIT, compose.activity.resources.configuration.orientation)
            fun visible(node: SemanticsNodeInteraction) {
                node.assertIsDisplayed()
                val bounds = node.fetchSemanticsNode().boundsInRoot
                assertTrue("Visible bounds must have positive width and height: $bounds", bounds.width > 0 && bounds.height > 0)
            }
            val row = SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)
            visible(compose.onNodeWithTag("live-channel-area"))
            visible(compose.onNode(row and hasText("Channel 1")).assertIsFocused())
            compose.onRoot().performKeyInput { pressKey(Key.DirectionDown) }
            visible(compose.onNode(row and hasText("Channel 2")).assertIsFocused())
            compose.onRoot().performKeyInput { pressKey(Key.DirectionLeft) }
            visible(compose.onNodeWithContentDescription(compose.activity.getString(R.string.categories)).assertIsFocused())
            compose.onRoot().performKeyInput { pressKey(Key.DirectionRight) }
            visible(compose.onNode(row and hasText("Channel 2")).assertIsFocused())
            compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
            compose.onNodeWithContentDescription(compose.activity.getString(R.string.categories)).assertIsFocused()
            compose.onRoot().performKeyInput { pressKey(Key.DirectionUp) }
            visible(compose.onNodeWithText(compose.activity.getString(R.string.search_channels)).assertIsFocused())
        } finally {
            prefs.edit().apply { if (hadOverride) putBoolean("forcedTv", previous) else remove("forcedTv") }.commit()
        }
    }

    @Test
    @Config(qualifiers = "en-w360dp-h800dp-port")
    fun portraitForcedTvCategoryMenuRemainsReachable() {
        phonePortraitViewport()
        val prefs = compose.activity.getSharedPreferences(TV_MODE_PREFS, android.content.Context.MODE_PRIVATE)
        val hadOverride = prefs.contains("forcedTv")
        val previous = prefs.getBoolean("forcedTv", false)
        try {
            compose.activity.applyTvModeIntent(android.content.Intent().putExtra(TV_MODE_EXTRA, "tv"))
            start(tv = false, channels = 3, collection = "Portrait collection")
            assertEquals(Configuration.UI_MODE_TYPE_NORMAL, compose.activity.getSystemService(UiModeManager::class.java).currentModeType)
            assertTrue(compose.activity.isTv())
            assertEquals(360, compose.activity.resources.configuration.screenWidthDp)
            assertEquals(Configuration.ORIENTATION_PORTRAIT, compose.activity.resources.configuration.orientation)
            val category = hasContentDescription(compose.activity.getString(R.string.categories))
            compose.onRoot().performKeyInput { pressKey(Key.DirectionLeft) }
            compose.onNode(category).assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
            compose.onNode(hasText("Portrait collection") and hasClickAction()).assertIsDisplayed().performClick()
            val selected = category and hasText("Portrait collection")
            awaitFocus(selected)
            fun action(id: Int) = hasTextExactly(compose.activity.getString(id)) and hasClickAction()
            for (longOk in listOf(false, true)) {
                if (longOk) compose.runOnUiThread {
                    val down = SystemClock.uptimeMillis()
                    compose.activity.dispatchKeyEvent(AndroidKeyEvent(down, down, AndroidKeyEvent.ACTION_DOWN, AndroidKeyEvent.KEYCODE_DPAD_CENTER, 0))
                    compose.activity.dispatchKeyEvent(AndroidKeyEvent(down, down + 500, AndroidKeyEvent.ACTION_DOWN, AndroidKeyEvent.KEYCODE_DPAD_CENTER, 1, 0, -1, 0, AndroidKeyEvent.FLAG_LONG_PRESS))
                    compose.activity.dispatchKeyEvent(AndroidKeyEvent(down, down + 501, AndroidKeyEvent.ACTION_UP, AndroidKeyEvent.KEYCODE_DPAD_CENTER, 0))
                } else compose.onNode(selected).performKeyInput { pressKey(Key.Menu) }
                for (id in listOf(R.string.fav_move, R.string.collection_rename, R.string.collection_delete)) {
                    compose.onNode(action(id)).performScrollTo().assertIsDisplayed()
                }
                compose.runOnUiThread {
                    val dialog = checkNotNull(org.robolectric.shadows.ShadowDialog.getLatestDialog())
                    dialog.dispatchKeyEvent(AndroidKeyEvent(AndroidKeyEvent.ACTION_DOWN, AndroidKeyEvent.KEYCODE_BACK))
                    dialog.dispatchKeyEvent(AndroidKeyEvent(AndroidKeyEvent.ACTION_UP, AndroidKeyEvent.KEYCODE_BACK))
                }
                compose.waitUntil(5_000) { compose.onAllNodes(action(R.string.collection_rename)).fetchSemanticsNodes().isEmpty() }
                awaitFocus(selected)
                compose.onNode(selected).assertIsDisplayed().assertIsFocused()
            }
            compose.onNode(selected).performKeyInput { pressKey(Key.DirectionRight) }
            val channel = hasText("Channel 1") and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)
            awaitFocus(channel)
            compose.onNode(channel).assertIsDisplayed()
            val bounds = compose.onNodeWithTag("live-channel-area").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            assertTrue("Channel area stays visible after category menus: $bounds", bounds.width > 0 && bounds.height > 0)
        } finally {
            prefs.edit().apply { if (hadOverride) putBoolean("forcedTv", previous) else remove("forcedTv") }.commit()
        }
    }

    @Test fun manualMenuKeyOpensGroupedChannelActionsAndBackRestoresFocus() {
        start()
        val channel = SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick) and hasText("Channel 1")
        fun action(id: Int) = hasTextExactly(compose.activity.getString(id)) and hasClickAction()
        val watch = action(R.string.watch)

        compose.onRoot().performKeyInput { pressKey(Key.Menu) }

        compose.onNodeWithText(compose.activity.getString(R.string.menu_watching).uppercase()).assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.menu_channel).uppercase()).assertIsDisplayed()
        compose.onNode(watch).assertIsDisplayed()
        compose.onNode(action(R.string.favorite_add)).assertIsDisplayed()
        compose.onNode(action(R.string.collection_add)).assertIsDisplayed()
        compose.onNode(action(R.string.rename)).assertIsDisplayed()
        compose.onNode(action(R.string.hide)).assertIsDisplayed()
        compose.onNode(action(R.string.hint_schedule)).assertDoesNotExist()

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitUntil(5_000) { compose.onAllNodes(watch).fetchSemanticsNodes().isEmpty() }
        compose.onNode(channel).assertIsFocused()
    }

    @Test fun manualLongOkOpensChannelActions() {
        start()
        compose.runOnUiThread {
            compose.activity.dispatchKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_DPAD_CENTER))
            compose.activity.dispatchKeyEvent(
                android.view.KeyEvent(0, 1, android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_DPAD_CENTER, 1, 0, -1, 0, android.view.KeyEvent.FLAG_LONG_PRESS),
            )
            compose.activity.dispatchKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_DPAD_CENTER))
        }

        compose.onNodeWithText(compose.activity.getString(R.string.menu_watching).uppercase()).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "en-w400dp-h800dp-port")
    fun manualTouchLongPressOpensChannelActions() {
        start(tv = false)

        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick) and hasText("Channel 1"))
            .performTouchInput { longClick() }

        compose.onNodeWithText(compose.activity.getString(R.string.menu_watching).uppercase()).assertIsDisplayed()
        compose.onNode(hasTextExactly(compose.activity.getString(R.string.watch)) and hasClickAction()).assertIsDisplayed()
    }

    @Test fun manualChannelOrderPersistsAfterRefreshAndKeepsFocus() {
        start(channels = 3)
        compose.onNode(hasText("News") and hasClickAction()).performClick()
        val first = hasText("Channel 1") and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)
        focusWhenReady(first)
        compose.onRoot().performKeyInput { pressKey(Key.Menu) }
        compose.onNode(hasTextExactly(compose.activity.getString(R.string.fav_move)) and hasClickAction()).performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithContentDescription(compose.activity.getString(R.string.save)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(isDialog()).performKeyInput { pressKey(Key.DirectionDown); pressKey(Key.DirectionCenter) }
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.save)).performClick()
        val filter = app.iptvplayer.core.db.ChannelFilter(source.cacheKey(), app.iptvplayer.core.db.ChannelGroup.Category("News"))
        compose.waitUntil(10_000) { runBlocking { repo.firstChannels(filter, 3).map { it.channel.name } } == listOf("Channel 2", "Channel 1", "Channel 3") }
        compose.waitUntil(10_000) { compose.onAllNodes(first and isFocused()).fetchSemanticsNodes().isNotEmpty() }
        playlist.appendText("#EXTINF:-1 group-title=\"News\",New channel\nhttps://example.invalid/new\n")
        runBlocking { repo.load(source) }
        assertEquals(listOf("Channel 2", "Channel 1", "Channel 3", "New channel"), runBlocking { repo.firstChannels(filter, 4).map { it.channel.name } })
        compose.waitUntil(10_000) { compose.onAllNodes(first and isFocused()).fetchSemanticsNodes().isNotEmpty() }
        // A new Repository uses persisted Room order instead of any UI draft.
        val reopened = Repository(compose.activity, database!!)
        assertEquals("Channel 2", runBlocking { reopened.firstChannels(filter, 1).single().channel.name })
    }

    @Test fun manualSaveBlocksBackCancelAndDuplicateWrites() {
        start(channels = 3)
        compose.onNode(hasText("News") and hasClickAction()).performClick()
        val channel = hasText("Channel 1") and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)
        focusWhenReady(channel)
        compose.onRoot().performKeyInput { pressKey(Key.Menu) }
        compose.onNode(hasTextExactly(compose.activity.getString(R.string.fav_move)) and hasClickAction()).performClick()
        compose.waitUntil(10_000) { compose.onAllNodes(isDialog()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(isDialog()).performKeyInput { pressKey(Key.DirectionDown); pressKey(Key.DirectionCenter) }
        blockOrder.set(true)
        try {
            compose.onNodeWithContentDescription(compose.activity.getString(R.string.save)).performClick()
            compose.waitUntil(5_000) { orderStarted.count == 0L }
            compose.onNodeWithContentDescription(compose.activity.getString(R.string.save)).assertIsNotEnabled().performClick()
            compose.onNodeWithContentDescription(compose.activity.getString(R.string.cancel)).assertIsNotEnabled().performClick()
            compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
            compose.onNode(isDialog()).assertExists()
        } finally {
            orderReleased.countDown()
        }
        compose.waitUntil(10_000) { compose.onAllNodes(isDialog()).fetchSemanticsNodes().isEmpty() }
        assertEquals(1, orderWrites.get())
        val filter = app.iptvplayer.core.db.ChannelFilter(source.cacheKey(), app.iptvplayer.core.db.ChannelGroup.Category("News"))
        assertEquals(listOf("Channel 2", "Channel 1", "Channel 3"), runBlocking { repo.firstChannels(filter, 3).map { it.channel.name } })
    }

    @Test fun manualOversizedListCannotSaveATruncatedOrder() {
        start(channels = MAX_REORDER_CHANNELS + 1)
        compose.onNode(hasText("News") and hasClickAction()).performClick()
        val channel = hasText("Channel 1") and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)
        focusWhenReady(channel)
        compose.onRoot().performKeyInput { pressKey(Key.Menu) }
        compose.onNode(hasTextExactly(compose.activity.getString(R.string.fav_move)) and hasClickAction()).performClick()
        val message = compose.activity.getString(R.string.reorder_too_large, MAX_REORDER_CHANNELS)
        compose.waitUntil(10_000) { compose.onAllNodesWithText(message).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodes(isDialog()).assertCountEquals(0)
        assertEquals(0, orderWrites.get())
        val filter = app.iptvplayer.core.db.ChannelFilter(source.cacheKey(), app.iptvplayer.core.db.ChannelGroup.Category("News"))
        assertEquals(0, runBlocking { repo.indexOf(filter, "https://example.invalid/1") })
    }

    @Test fun manualManagementFiltersHiddenChannels() {
        start(channels = 3)
        compose.onNode(hasText("News") and hasClickAction())
            .performSemanticsAction(SemanticsActions.OnLongClick)
        compose.onNodeWithText(compose.activity.getString(R.string.manage_live)).performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText(compose.activity.getString(R.string.manage_range_hint)).fetchSemanticsNodes().isNotEmpty() }
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("Channel 1") and hasClickAction() and hasAnyAncestor(isDialog())).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasText("Channel 1") and hasClickAction() and hasAnyAncestor(isDialog())).performClick()
        compose.onAllNodesWithContentDescription(compose.activity.getString(R.string.hide))[0].performClick()
        compose.waitUntil(10_000) { runBlocking { repo.channel(source, "https://example.invalid/1")?.hidden == true } }
        compose.onNodeWithText(compose.activity.getString(R.string.filter_visible)).performClick()
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("Channel 1") and hasClickAction() and hasAnyAncestor(isDialog())).fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText(compose.activity.getString(R.string.filter_hidden)).performClick()
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("Channel 1") and hasClickAction() and hasAnyAncestor(isDialog())).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithContentDescription(compose.activity.getString(R.string.show))[0].performClick()
        compose.waitUntil(10_000) { runBlocking { repo.channel(source, "https://example.invalid/1")?.hidden == false } }
        assertTrue(runBlocking { repo.channel(source, "https://example.invalid/2")?.hidden == false })
    }

    @Test fun manualManagementAppliesChannelRangeWithLongPress() {
        start(channels = 3)
        compose.onNode(hasText("News") and hasClickAction()).performSemanticsAction(SemanticsActions.OnLongClick)
        compose.onNodeWithText(compose.activity.getString(R.string.manage_live)).performClick()
        val first = hasText("Channel 1") and hasClickAction() and hasAnyAncestor(isDialog())
        compose.waitUntil(10_000) { compose.onAllNodes(first).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(first).performClick()
        compose.onAllNodesWithContentDescription(compose.activity.getString(R.string.hide))[2]
            .performTouchInput { longClick() }
        compose.waitUntil(10_000) { runBlocking { (1..3).all { repo.channel(source, "https://example.invalid/$it")?.hidden == true } } }
        compose.onNodeWithText(compose.activity.getString(R.string.filter_hidden)).performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithContentDescription(compose.activity.getString(R.string.show)).fetchSemanticsNodes().size == 3 }
        compose.onAllNodesWithContentDescription(compose.activity.getString(R.string.show)).assertCountEquals(3)
    }

    @Test fun manualManagementAppliesCategoryRange() {
        start(channels = 3)
        playlist.writeText(playlist.readText().replace("group-title=\"News\",Channel 3", "group-title=\"Sports\",Channel 3"))
        runBlocking { repo.load(source) }
        compose.onNode(hasText(compose.activity.getString(R.string.group_all)) and hasClickAction())
            .performSemanticsAction(SemanticsActions.OnLongClick)
        compose.onNodeWithText(compose.activity.getString(R.string.manage_live)).performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText(compose.activity.getString(R.string.manage_range_hint)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasText("News") and hasText(compose.activity.getString(R.string.manage_channel_count, 2))).performClick()
        compose.onAllNodesWithContentDescription(compose.activity.getString(R.string.hide))[1]
            .performSemanticsAction(SemanticsActions.OnLongClick)
        compose.waitUntil(10_000) { runBlocking { repo.categories(source, true).first().all { it.hidden } } }
        compose.onNodeWithText(compose.activity.getString(R.string.filter_hidden)).performClick()
        compose.onAllNodesWithContentDescription(compose.activity.getString(R.string.show)).assertCountEquals(2)
    }

    private fun focusWhenReady(row: SemanticsMatcher) {
        compose.waitUntil(10_000) { compose.onAllNodes(row).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(row).performSemanticsAction(SemanticsActions.RequestFocus)
        compose.waitUntil(5_000) { compose.onAllNodes(row and isFocused()).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun moveFirstChannelInList(title: String) {
        compose.onNode(hasText(title) and hasClickAction()).performClick()
        val first = hasText("Channel 1") and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)
        compose.waitUntil(10_000) { compose.onAllNodes(first).fetchSemanticsNodes().isNotEmpty() }
        focusWhenReady(first)
        compose.onRoot().performKeyInput { pressKey(Key.Menu) }
        compose.onNode(hasTextExactly(compose.activity.getString(R.string.fav_move)) and hasClickAction()).performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithContentDescription(compose.activity.getString(R.string.save)).fetchSemanticsNodes().isNotEmpty() }
        compose.waitUntil(5_000) { compose.onAllNodes(isFocused() and hasAnyAncestor(isDialog())).fetchSemanticsNodes().isNotEmpty() }
        compose.runOnUiThread {
            val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
            for (key in listOf(AndroidKeyEvent.KEYCODE_DPAD_DOWN, AndroidKeyEvent.KEYCODE_DPAD_CENTER)) {
                for (action in listOf(AndroidKeyEvent.ACTION_DOWN, AndroidKeyEvent.ACTION_UP)) {
                    dialog.dispatchKeyEvent(AndroidKeyEvent(action, key))
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.save)).performSemanticsAction(SemanticsActions.OnClick) { it() }
        compose.waitUntil(10_000) { compose.onAllNodes(first and isFocused()).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun manualFavoritesAndCollectionUseTheirOwnPersistentOrder() {
        start(channels = 3)
        val collection = runBlocking {
            val id = repo.createCollection("My channels")
            (1..3).forEach {
                repo.setFavorite(source, "https://example.invalid/$it", true)
                repo.addToCollection(id, "https://example.invalid/$it")
            }
            id
        }
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("My channels") and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
        moveFirstChannelInList(compose.activity.getString(R.string.group_favorites))
        val favorites = app.iptvplayer.core.db.ChannelFilter(source.cacheKey(), app.iptvplayer.core.db.ChannelGroup.Favorites)
        assertEquals(listOf("Channel 2", "Channel 1", "Channel 3"), runBlocking { repo.firstChannels(favorites, 3).map { it.channel.name } })
        moveFirstChannelInList("My channels")
        val list = favorites.copy(group = app.iptvplayer.core.db.ChannelGroup.Collection(collection))
        assertEquals(listOf("Channel 2", "Channel 1", "Channel 3"), runBlocking { repo.firstChannels(list, 3).map { it.channel.name } })
        assertEquals("Channel 1", runBlocking { repo.firstChannels(list.copy(group = app.iptvplayer.core.db.ChannelGroup.Category("News")), 1).single().channel.name })
    }

    @Test fun manualCategoriesAndCollectionsKeepFocusAfterMoving() {
        start(channels = 3)
        playlist.writeText(playlist.readText().replace("group-title=\"News\",Channel 3", "group-title=\"Sports\",Channel 3"))
        runBlocking {
            repo.load(source)
            repo.createCollection("First list")
            repo.createCollection("Second list")
        }
        fun moveCategory(title: String) {
            compose.waitUntil(10_000) { compose.onAllNodes(hasText(title) and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(hasText(title) and hasClickAction()).performSemanticsAction(SemanticsActions.OnLongClick)
            compose.onNode(hasTextExactly(compose.activity.getString(R.string.fav_move)) and hasClickAction()).performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithContentDescription(compose.activity.getString(R.string.save)).fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(isDialog()).performKeyInput { pressKey(Key.DirectionDown); pressKey(Key.DirectionCenter) }
            compose.onNodeWithContentDescription(compose.activity.getString(R.string.save)).performClick()
            compose.waitUntil(10_000) { compose.onAllNodes(hasText(title) and isFocused()).fetchSemanticsNodes().isNotEmpty() }
        }
        moveCategory("News")
        assertEquals(listOf("Sports", "News"), runBlocking { repo.categories(source).first().map { it.name } })
        moveCategory("First list")
        assertEquals(listOf("Second list", "First list"), runBlocking { repo.collections().first().map { it.name } })
    }

    @Test fun rapidFocusStartsOnlyTheSettledPreviewAndFullscreenReusesIt() {
        start(settings = Settings(preview = true, previewSound = false, rememberLive = false, liveTiles = false))
        compose.waitUntil(10_000) { engine.played.isNotEmpty() }
        engine.played.clear()
        compose.mainClock.autoAdvance = false

        compose.onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        compose.mainClock.advanceTimeBy(Defaults.PREVIEW_DELAY_MS / 2)
        compose.onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        compose.mainClock.advanceTimeBy(Defaults.PREVIEW_DELAY_MS - 100)
        compose.runOnIdle { assertTrue(engine.played.isEmpty()) }

        compose.mainClock.advanceTimeBy(100)
        compose.runOnIdle { assertEquals(listOf("https://example.invalid/3"), engine.played.map { it.url }) }
        compose.mainClock.autoAdvance = true
        compose.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
        compose.runOnIdle {
            assertTrue(engine.view is SurfaceView)
            assertEquals(1, engine.played.size)
            assertEquals(0, engine.stops)
            assertEquals(0, engine.releases)
        }
    }

    @Test fun rightOpensScheduleAndLeftReturnsToTheSameChannel() {
        start(schedule = true)

        compose.waitUntil(5_000) { compose.onAllNodesWithText("Future programme", substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Channel 1") and isFocused()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(compose.activity.getString(R.string.hint_schedule)).assertIsDisplayed()
        compose.onRoot().performKeyInput { pressKey(Key.DirectionRight) }
        compose.waitForIdle()
        val current = SemanticsMatcher.keyIsDefined(SemanticsActions.RequestFocus) and
            SemanticsMatcher.keyNotDefined(SemanticsActions.OnLongClick) and hasText("Current programme")
        awaitFocus(current)
        ticks.value += 60_000
        compose.waitForIdle()
        compose.onNode(current).assertIsFocused()
        compose.onNode(current and isFocused()).performKeyInput { pressKey(Key.DirectionLeft) }
        awaitFocus(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick) and hasText("Channel 1"))
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick) and hasText("Channel 1")).assertIsFocused()
    }

    private fun awaitFocus(target: SemanticsMatcher, timeout: Long = 5_000) {
        try {
            compose.waitUntil(timeout) { compose.onAllNodes(target and isFocused()).fetchSemanticsNodes().isNotEmpty() }
        } catch (error: ComposeTimeoutException) {
            throw AssertionError("Missing focus: $target\n" + compose.onRoot(useUnmergedTree = true).printToString(), error)
        }
    }

    @Test fun scheduleReturnsToTheSameDuplicateAfterReloadWithLeftAndBack() {
        start(schedule = true, duplicate = true)
        val channelRow = SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)
        val current = SemanticsMatcher.keyIsDefined(SemanticsActions.RequestFocus) and
            SemanticsMatcher.keyNotDefined(SemanticsActions.OnLongClick) and hasText("Current programme")
        focusWhenReady(channelRow and hasText("Channel 4"))
        var title = "Channel 4"
        repeat(2) { refresh ->
            compose.onRoot().performKeyInput { pressKey(Key.DirectionRight) }
            awaitFocus(current)
            val updated = "Updated 4 - $refresh"
            playlist.writeText(playlist.readText().replace("$title\n", "$updated\n")
                .replace("#EXTM3U\n", "#EXTM3U\n#EXTINF:-1 group-title=\"News\",Inserted $refresh\nhttps://example.invalid/new/$refresh\n"))
            runBlocking { repo.load(source) }
            if (refresh == 0) compose.onNode(current).performKeyInput { pressKey(Key.DirectionLeft) }
            else compose.onNode(current).performKeyInput { pressKey(Key.Back) }
            awaitFocus(channelRow and hasText(updated))
            title = updated
        }
    }

    @Test fun backLeavesScheduleWhenPagingRefreshTimesOut() {
        start(schedule = true)
        compose.onRoot().performKeyInput { pressKey(Key.DirectionRight) }
        val current = SemanticsMatcher.keyIsDefined(SemanticsActions.RequestFocus) and
            SemanticsMatcher.keyNotDefined(SemanticsActions.OnLongClick) and hasText("Current programme")
        awaitFocus(current)
        blockPage.set(true)
        database!!.runInTransaction {
            database!!.openHelper.writableDatabase.execSQL("UPDATE channel SET name = name")
        }
        compose.waitUntil(5_000) { pageStarted.count == 0L }
        val release = background.launch { delay(6_000); pageReleased.countDown() }
        try {
            compose.onNode(current).performKeyInput { pressKey(Key.Back) }
            compose.mainClock.advanceTimeBy(6_000)
            awaitFocus(hasText(compose.activity.getString(R.string.search_channels)), 10_000)
            compose.onAllNodes(current).assertCountEquals(0)
        } finally {
            pageReleased.countDown()
            release.cancel()
        }
    }

    @Test fun rapidChannelChangeDoesNotOpenThePreviousSchedule() {
        start(schedule = true)

        compose.waitUntil(5_000) { compose.onAllNodesWithText("Current programme", substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        val channel = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick) and hasText("Channel 2"))
        channel.assertIsFocused().performKeyInput { pressKey(Key.DirectionRight) }
        compose.mainClock.advanceTimeBy(100)
        compose.waitForIdle()
        val ownSchedule = SemanticsMatcher.keyIsDefined(SemanticsActions.RequestFocus) and
            SemanticsMatcher.keyNotDefined(SemanticsActions.OnLongClick) and hasText("Channel 2 current") and isFocused()
        assertTrue(compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick) and hasText("Channel 2") and isFocused()).fetchSemanticsNodes().isNotEmpty() ||
            compose.onAllNodes(ownSchedule).fetchSemanticsNodes().isNotEmpty())
        compose.onAllNodes(hasText("Current programme") and isFocused()).assertCountEquals(0)
    }

    @Test fun futureProgrammeOpensChannelMenu() {
        start(schedule = true)

        compose.waitUntil(5_000) { compose.onAllNodesWithText("Future programme", substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Channel 1") and isFocused()).fetchSemanticsNodes().isNotEmpty() }
        compose.onRoot().performKeyInput { pressKey(Key.DirectionRight) }
        compose.waitForIdle()
        val programmeRow = SemanticsMatcher.keyIsDefined(SemanticsActions.RequestFocus) and
            SemanticsMatcher.keyNotDefined(SemanticsActions.OnLongClick)
        val current = programmeRow and hasText("Current programme") and isFocused()
        compose.waitUntil(5_000) { compose.onAllNodes(current).fetchSemanticsNodes().isNotEmpty() }
        val future = compose.onNode(programmeRow and hasText("Future programme"))
        future.performSemanticsAction(SemanticsActions.RequestFocus)
        future.assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
        compose.waitUntil(5_000) {
            runCatching { compose.onNodeWithText(compose.activity.getString(R.string.watch_channel)).assertIsDisplayed() }.isSuccess
        }
        compose.onNodeWithText("Future details", substring = true, ignoreCase = true).assertIsDisplayed()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitUntil(5_000) { compose.onAllNodes(programmeRow and hasText("Future programme") and isFocused()).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun mediaPreviousKeepsPagingOutsideFullscreen() {
        start(channels = 30)
        compose.runOnUiThread {
            compose.activity.dispatchKeyEvent(AndroidKeyEvent(AndroidKeyEvent.ACTION_DOWN, AndroidKeyEvent.KEYCODE_MEDIA_PREVIOUS))
            compose.activity.dispatchKeyEvent(AndroidKeyEvent(AndroidKeyEvent.ACTION_UP, AndroidKeyEvent.KEYCODE_MEDIA_PREVIOUS))
        }
        val target = hasText("Channel ${Defaults.LIST_PAGE + 1}") and isFocused()
        compose.waitUntil(5_000) { compose.onAllNodes(target).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun nativeMediaPreviousRecallsBetweenTwoPlayingChannels() {
        start(channels = 3)
        compose.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
        val firstPosition = compose.activity.getString(R.string.player_position, 1)
        compose.waitUntil(5_000) { compose.onAllNodesWithText(firstPosition).fetchSemanticsNodes().isNotEmpty() }
        compose.onRoot().performKeyInput { pressKey(Key.DirectionUp) }
        try { compose.waitUntil(5_000) { compose.waitForIdle(); engine.played.lastOrNull()?.url == "https://example.invalid/2" } }
        catch (e: ComposeTimeoutException) { throw AssertionError("played=${engine.played.map { it.url }}\n" + compose.onRoot(useUnmergedTree = true).printToString(maxDepth = 50), e) }
        fun previous() = compose.runOnUiThread {
            compose.activity.dispatchKeyEvent(AndroidKeyEvent(AndroidKeyEvent.ACTION_DOWN, AndroidKeyEvent.KEYCODE_MEDIA_PREVIOUS))
            compose.activity.dispatchKeyEvent(AndroidKeyEvent(AndroidKeyEvent.ACTION_UP, AndroidKeyEvent.KEYCODE_MEDIA_PREVIOUS))
        }
        previous()
        compose.waitUntil(5_000) { compose.waitForIdle(); engine.played.lastOrNull()?.url == "https://example.invalid/1" }
        previous()
        compose.waitUntil(5_000) { compose.waitForIdle(); engine.played.lastOrNull()?.url == "https://example.invalid/2" }
    }

    @Test fun mediaSessionPreviousRecallsChannelAndClearsOnExit() {
        start(channels = 3)
        compose.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
        val firstPosition = compose.activity.getString(R.string.player_position, 1)
        compose.waitUntil(5_000) { compose.onAllNodesWithText(firstPosition).fetchSemanticsNodes().isNotEmpty() }
        compose.waitUntil(5_000) { compose.waitForIdle(); engine.previousHandler != null }
        compose.onRoot().performKeyInput { pressKey(Key.DirectionUp) }
        try { compose.waitUntil(5_000) { compose.waitForIdle(); engine.played.lastOrNull()?.url == "https://example.invalid/2" } }
        catch (e: ComposeTimeoutException) { throw AssertionError("played=${engine.played.map { it.url }}\n" + compose.onRoot(useUnmergedTree = true).printToString(maxDepth = 50), e) }

        compose.runOnUiThread { engine.previousHandler?.invoke() }
        compose.waitUntil(5_000) { compose.waitForIdle(); engine.played.lastOrNull()?.url == "https://example.invalid/1" }
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitUntil(5_000) { compose.waitForIdle(); engine.previousHandler == null }
    }

    @Test fun searchOpensOnlyOnOkAndBackClearsQueryToTheField() {
        start()
        val hint = compose.activity.getString(R.string.search_channels)
        compose.onNodeWithText(hint).performSemanticsAction(SemanticsActions.RequestFocus)
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        compose.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
        compose.onNode(hasSetTextAction()).performTextInput("Channel 4")
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitUntil(10_000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isEmpty() }
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick) and hasText("Channel 4")).performSemanticsAction(SemanticsActions.RequestFocus)
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText(hint).assertIsFocused()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Channel 1").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(hint).assertIsFocused()
    }

    @Test
    @Config(qualifiers = "en-w400dp-h800dp-port")
    fun touchSearchSurvivesOpeningAndClosingThePlayer() {
        start(tv = false)
        compose.onNodeWithText(compose.activity.getString(R.string.search_channels)).performTouchInput { click() }
        compose.onNode(hasSetTextAction()).performTextInput("Channel 4")
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitUntil(10_000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isEmpty() }
        compose.waitUntil(10_000) { compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick) and hasText("Channel 4")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick) and hasText("Channel 4"))
            .performTouchInput { click() }
        compose.runOnIdle { assertTrue(engine.view is SurfaceView) }
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.runOnIdle { assertNull(engine.view) }
        val channel = SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick) and hasText("Channel 4")
        compose.waitUntil(10_000) { runCatching { compose.onNode(channel).assertIsDisplayed() }.isSuccess }
        compose.onNode(channel).assertIsDisplayed()
        compose.onAllNodesWithText(compose.activity.getString(R.string.search_channels)).assertCountEquals(0)
    }

    @Test fun refreshKeepsFocusedChannelAfterRowsAreRenamedAndReordered() {
        start()
        compose.onRoot().performKeyInput { repeat(3) { pressKey(Key.DirectionDown) } }
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick) and hasText("Channel 4")).assertIsFocused()
        var title = "Channel 4"
        repeat(5) { refresh ->
            val updated = "Updated 4 - $refresh"
            playlist.writeText(playlist.readText().replace("$title\n", "$updated\n")
                .replace("#EXTM3U\n", "#EXTM3U\n#EXTINF:-1 group-title=\"News\",Inserted $refresh\nhttps://example.invalid/new/$refresh\n"))
            runBlocking { repo.load(source) }
            compose.waitUntil(10_000) { compose.onAllNodesWithText(updated).fetchSemanticsNodes().isNotEmpty() }
            compose.waitForIdle()
            compose.waitUntil(5_000) { compose.onAllNodes(hasText(updated) and isFocused()).fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick) and hasText(updated)).assertIsFocused()
            title = updated
        }
    }

    @Test fun refreshDoesNotTakeFocusFromSearch() {
        start()
        compose.onRoot().performKeyInput { repeat(3) { pressKey(Key.DirectionDown) } }
        val hint = compose.activity.getString(R.string.search_channels)
        compose.onNodeWithText(hint).performTouchInput { click() }
        compose.onNode(hasSetTextAction()).assertIsFocused()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText(hint).assertIsFocused()
        playlist.writeText(playlist.readText().replace("Channel 4\n", "Updated 4\n"))
        runBlocking { repo.load(source) }
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Updated 4").fetchSemanticsNodes().isNotEmpty() }
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText(hint).assertIsFocused()
    }

    @Test fun refreshRestoresTheFocusedDuplicateOccurrence() {
        start(duplicate = true)
        compose.onRoot().performKeyInput { repeat(3) { pressKey(Key.DirectionDown) } }
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick) and hasText("Channel 4")).assertIsFocused()
        playlist.writeText(playlist.readText().replace("Channel 4\n", "Updated 4\n")
            .replace("#EXTM3U\n", "#EXTM3U\n#EXTINF:-1,Inserted\nhttps://example.invalid/new\n"))
        runBlocking { repo.load(source) }
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("Updated 4") and isFocused()).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun refreshWhileLoading(action: () -> Unit) {
        blockPage.set(true)
        playlist.writeText(playlist.readText().replace("Channel 4\n", "Updated 4\n"))
        val refresh = background.async { repo.load(source) }
        compose.waitUntil(10_000) { pageStarted.count == 0L }
        try { action() } finally { pageReleased.countDown() }
        runBlocking { withTimeout(10_000) { refresh.await() } }
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Updated 4").fetchSemanticsNodes().isNotEmpty() }
        compose.mainClock.advanceTimeBy(500)
    }

    @Test fun inputDuringRefreshKeepsTheNewlySelectedChannel() {
        start()
        compose.onRoot().performKeyInput { repeat(3) { pressKey(Key.DirectionDown) } }
        refreshWhileLoading {
            compose.onRoot().performKeyInput { pressKey(Key.DirectionDown) }
            compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick) and hasText("Channel 5")).assertIsFocused()
        }
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick) and hasText("Channel 5")).assertIsFocused()
    }

    @Test fun inputDuringRefreshKeepsSearchEditing() {
        start()
        compose.onRoot().performKeyInput { repeat(3) { pressKey(Key.DirectionDown) } }
        refreshWhileLoading {
            compose.onNodeWithText(compose.activity.getString(R.string.search_channels))
                .performTouchInput { click() }
            compose.onNode(hasSetTextAction()).assertIsFocused()
        }
        compose.onNode(hasSetTextAction()).assertIsFocused()
    }

    @Test fun inputDuringRefreshKeepsThePlayerOpen() {
        start()
        compose.onRoot().performKeyInput { repeat(3) { pressKey(Key.DirectionDown) } }
        refreshWhileLoading {
            compose.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
            compose.runOnIdle { assertTrue(engine.view is SurfaceView) }
        }
        compose.runOnIdle { assertTrue(engine.view is SurfaceView) }
    }

    @Test fun refreshWaitsForADistantPageToLoad() {
        start(channels = 1_000)
        compose.onNode(hasScrollToIndexAction() and hasAnyDescendant(hasText("Channel 1"))).performScrollToIndex(300)
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Channel 301").fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick) and hasText("Channel 301"))
            .performSemanticsAction(SemanticsActions.RequestFocus)
        compose.mainClock.advanceTimeBy(500)
        playlist.writeText(playlist.readText().replace("#EXTM3U\n", "#EXTM3U\n" + (1..500).joinToString("") {
            "#EXTINF:-1 group-title=\"News\",Inserted $it\nhttps://example.invalid/new/$it\n"
        }).replace("Channel 301\n", "Updated 301\n"))
        pageDelayMs.set(300)
        runBlocking { repo.load(source) }
        compose.waitUntil(15_000) { compose.onAllNodes(hasText("Updated 301") and isFocused()).fetchSemanticsNodes().isNotEmpty() }
    }

    private class TestEngine : PlaybackEngine {
        override val state = MutableStateFlow(PlaybackState())
        override val position = 0L
        override val duration = 0L
        val played = mutableListOf<PlayItem>()
        override fun play(item: PlayItem) { played += item }
        override fun pause() = Unit
        override fun resume() = Unit
        override fun seekTo(ms: Long) = Unit
        override fun retry() = Unit
        var stops = 0
        override fun stop() { stops++ }
        override fun setMuted(muted: Boolean) = Unit
        var view: View? = null
        override fun setVideoView(view: View?) { this.view = view }
        var previousHandler: (() -> Unit)? = null
        override fun setMediaNavigationHandlers(previous: (() -> Unit)?, next: (() -> Unit)?) { previousHandler = previous }
        var releases = 0
        override fun release() { releases++ }
    }
}
