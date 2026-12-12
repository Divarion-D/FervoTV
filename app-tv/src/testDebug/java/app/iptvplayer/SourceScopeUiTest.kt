package app.iptvplayer

import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.room.Room
import app.iptvplayer.core.Repository
import app.iptvplayer.core.source.userKey
import app.iptvplayer.core.db.*
import app.iptvplayer.core.model.*
import app.iptvplayer.core.player.*
import app.iptvplayer.ui.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], packageName = "io.github.divarion_d.fervotv.uitest", qualifiers = "en-w360dp-h800dp-port-mdpi")
class SourceScopeUiTest {
    private var database: AppDb? = null
    @get:Rule(order = 0) val databaseLifetime = object : org.junit.rules.ExternalResource() {
        override fun after() { database?.close(); database = null }
    }
    @get:Rule(order = 1) val compose = createAndroidComposeRule<ComponentActivity>()

    private fun fixture(block: (SourceFixtures) -> Unit) {
        val db = Room.inMemoryDatabaseBuilder(compose.activity, AppDb::class.java).allowMainThreadQueries().build()
        val context = object : android.content.ContextWrapper(compose.activity) {
            override fun getPackageName() = UI_TEST_PACKAGE
        }
        database = db
        SourceFixtures.withFixture(context, db, block)
    }

    private fun dispose() {
        compose.runOnIdle { compose.activity.setContent {} }
        compose.waitForIdle()
    }

    private fun shown(text: String) {
        compose.waitUntil(10_000) { compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun click(id: Int) {
        val text = compose.activity.getString(id)
        shown(text)
        val node = compose.onNode(hasText(text) and hasClickAction())
        runCatching { node.performScrollTo() }
        node.performClick()
    }

    @Test fun getPhpFormRecognizesXtreamWithoutManualLabel() = fixture { f ->
        compose.setContent { AppTheme { SourcesRoute(f.repo, {}, {}, {}) } }
        fun field(id: Int, value: String) = compose.onNode(hasText(compose.activity.getString(id)) and hasSetTextAction()).performScrollTo().performTextReplacement(value)
        try {
            click(R.string.sources_add)
            compose.onNode(hasText(compose.activity.getString(R.string.sources_label)) and hasSetTextAction()).assertDoesNotExist()
            field(R.string.sources_name, "Provider C")
            field(R.string.field_playlist_url, "${f.server.url}/get.php?username=fixture&password=synthetic&type=m3u_plus&output=ts")
            field(R.string.field_user_agent, "Agent C")
            field(R.string.field_referer, "https://c.invalid/")
            click(R.string.save)
            compose.waitUntil(10_000) { f.repo.sources.value.entries.any { it.name == "Provider C" } }
            val saved = f.repo.sources.value.entries.last()
            assertEquals("Provider C", saved.label)
            assertEquals(Source.Xtream(f.server.url, "fixture", "synthetic", userAgent = "Agent C", referer = "https://c.invalid/"), saved.source)
            compose.waitUntil(10_000) { runBlocking { f.repo.vodCount(VodFilter(saved.id, VodKind.MOVIE)) == 1 && f.repo.vodCount(VodFilter(saved.id, VodKind.SERIES)) == 1 } }
            assertEquals(1, runBlocking { f.repo.channelCount(ChannelFilter(f.b.id)) })
        } finally { dispose() }
    }

    @Test fun restoredPrimaryRefreshesItsConnectionDespiteCachedCatalogues() = fixture { f ->
        runBlocking {
            val backup = f.repo.backup()
            val state = backup.registry!!
            f.repo.restore(backup.copy(registry = state.copy(entries = state.entries.map {
                if (it.id == f.a.id) it.copy(source = Source.M3u("${f.server.url}/changed.m3u")) else it
            })))
        }
        f.repo.settings = f.repo.settings.copy(homeVisible = false)
        try {
            compose.setContent { AppTheme { App(f.repo, {}, connectivity = kotlinx.coroutines.flow.flowOf(false), automaticUpdateCheck = false) } }
            shown("Shared channel")
            compose.waitUntil(10_000) { runBlocking { f.repo.channelAt(ChannelFilter(f.a.id), 0)?.channel?.name == "Added channel" } }
            assertFalse(f.repo.refreshRequired(f.a.id))
            assertTrue(f.server.requests.contains("/changed.m3u"))
            assertEquals(1, runBlocking { f.repo.channelCount(ChannelFilter(f.b.id)) })
            assertEquals(listOf(f.a.id, f.b.id), f.repo.sources.value.entries.map { it.id })
        } finally { dispose() }
    }

    @Test fun selectorRefreshRematchesEveryProvider() = fixture { manualRefreshRematches(it, settingsPage = false) }
    @Test fun settingsRefreshRematchesEveryProvider() = fixture { manualRefreshRematches(it, settingsPage = true) }

    private fun manualRefreshRematches(f: SourceFixtures, settingsPage: Boolean) {
        val logos = "${f.server.url}/logos"
        val expected = "${f.server.url}/logo.png"
        f.repo.settings = f.repo.settings.copy(homeVisible = false, autoLogos = true, logoSource = logos)
        runBlocking { f.repo.matchLogos(f.b.id, logos) }
        fun logo(id: String) = runBlocking { f.repo.channelAt(ChannelFilter(id), 0)?.channel?.autoLogo }
        try {
            compose.setContent { AppTheme { App(f.repo, {}, connectivity = kotlinx.coroutines.flow.flowOf(false), automaticUpdateCheck = false) } }
            compose.waitUntil(10_000) { logo(f.a.id) == expected }
            if (settingsPage) {
                click(R.string.section_more)
                click(R.string.section_settings)
                click(R.string.settings_playlist)
                click(R.string.settings_refresh_now)
            } else {
                click(R.string.sources_all)
                click(R.string.sources_refresh_all)
            }
            compose.waitUntil(10_000) { f.server.requests.contains("/list.m3u") && runBlocking { f.repo.channelAt(ChannelFilter(f.b.id), 0)?.channel?.name == "Legacy channel" } }
            compose.waitUntil(10_000) { logo(f.a.id) == expected && logo(f.b.id) == expected }
            assertEquals(1, runBlocking { f.repo.channelCount(ChannelFilter(f.a.id)) })
            assertEquals(1, runBlocking { f.repo.channelCount(ChannelFilter(f.b.id)) })
        } finally { dispose() }
    }

    @Test fun allSectionsFollowAllOneWithoutHttp() = fixture { f ->
        val repo = f.repo
        val player = PlayerSession { Engine() }
        var section by mutableStateOf(Section.Live)
        try {
            compose.setContent {
                val state by repo.sources.collectAsState()
                val summaries by remember { repo.sourceSummaries() }.collectAsState(emptyList())
                CompositionLocalProvider(LocalSourceLabels provides sourceLabels(summaries, state.scope), LocalCategoryKind provides section.kind()) {
                    AppTheme {
                        val settings = repo.settings.copy(guideEmpty = true)
                        when (section) {
                            Section.Live, Section.Guide -> LiveScreen(repo, f.a.source, player, settings, true, null, {}, guide = section == Section.Guide)
                            Section.Movies, Section.Series -> LibraryScreen(repo, f.a.source, player, settings, true, null,
                                section.kind()!!, setOf(VodKind.MOVIE, VodKind.SERIES), {}, {})
                            Section.Home -> HomeScreen(repo, f.a.source, player, settings, true, null, setOf(VodKind.MOVIE, VodKind.SERIES), null, {}, { _, _ -> }, null)
                            Section.Search -> SearchScreen(repo, f.a.source, player, settings, true, null, setOf(VodKind.MOVIE, VodKind.SERIES), null, {}, { _, _ -> }, null)
                            else -> MoreScreen(repo, f.a.source, "A", true, null, setOf(VodKind.MOVIE, VodKind.SERIES), true, null, {}, { _, _ -> }, {}, null)
                        }
                    }
                }
            }
            for (page in listOf(Section.Live, Section.Guide, Section.Movies, Section.Series, Section.Home, Section.Search, Section.More)) {
                compose.runOnIdle { section = page }
                for (selection in listOf(SourceScope.All, SourceScope.One(f.a.id), SourceScope.One(f.b.id))) {
                    runBlocking { repo.selectSources(selection) }
                    if (page == Section.Search) {
                        compose.onNode(hasSetTextAction()).performTextReplacement("Shared")
                    }
                    if (page == Section.More && selection == SourceScope.All) {
                        val favorites = compose.activity.getString(R.string.more_favorites)
                        shown(favorites)
                        compose.onNode(hasText(favorites) and hasClickAction()).performClick()
                        shown("Shared channel · B")
                        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
                        compose.mainClock.advanceTimeByFrame()
                        val history = compose.activity.getString(R.string.more_history)
                        compose.onNode(hasText(history) and hasClickAction()).performClick()
                        shown("Shared channel · B")
                    }
                    val name = when (page) {
                        Section.Movies -> "Shared movie"
                        Section.Series -> "Shared series"
                        Section.More -> compose.activity.getString(R.string.more_history)
                        else -> "Shared channel"
                    }
                    shown(name)
                    val count = if (selection == SourceScope.All) 2 else 1
                    runBlocking {
                        assertEquals(count, repo.channelCount(ChannelFilter()))
                        assertEquals(count, repo.vodCount(VodFilter("", VodKind.MOVIE)))
                        assertEquals(count, repo.vodCount(VodFilter("", VodKind.SERIES)))
                        assertEquals(count, repo.recentFlow().first().size)
                        assertEquals(count, repo.historyList().first().size)
                    }
                }
            }
            assertTrue("Scope changes and cached sections must not import", f.server.requests.isEmpty())
        } finally { dispose(); player.release() }
    }

    @Test fun livePlaybackUsesSelectedRowsHeadersAndKeepsOrigin() = fixture { f ->
        val engine = Engine()
        val player = PlayerSession { engine }
        var owner: String? = null
        try {
            compose.setContent {
                val state by f.repo.sources.collectAsState()
                val summaries by remember { f.repo.sourceSummaries() }.collectAsState(emptyList())
                CompositionLocalProvider(LocalSourceLabels provides sourceLabels(summaries, state.scope)) {
                    AppTheme { LiveScreen(f.repo, f.a.source, player, f.repo.settings.copy(preview = true), true, null, {}, onPlaybackSource = { owner = it }) }
                }
            }
            shown("Shared channel · B")
            compose.onNode(hasText("Shared channel · B") and hasClickAction()).performClick()
            compose.waitUntil(10_000) { engine.item?.key == f.channel(f.b.id) }
            assertEquals("${f.server.url}/shared-stream", engine.item!!.url)
            assertEquals("Agent B", engine.item!!.headers["User-Agent"])
            runBlocking { f.repo.selectSources(SourceScope.One(f.a.id)) }
            compose.waitForIdle()
            assertEquals(f.channel(f.b.id), player.current!!.key)
            assertEquals(f.b.id, owner)
            assertTrue(f.server.requests.isEmpty())
        } finally { dispose(); player.release() }
    }

    @Test fun movieAndEpisodePlaybackKeepOriginAfterScopeChange() = fixture { f ->
        val repo = f.repo
        val engine = Engine()
        val player = PlayerSession { engine }
        var kind by mutableStateOf(VodKind.MOVIE)
        var jump by mutableStateOf(Jump(f.movie(f.b.id), null, JumpMode.PLAY, sourceId = f.b.id))
        try {
            compose.setContent { AppTheme {
                key(kind) { LibraryScreen(repo, f.a.source, player, repo.settings, true, null, kind,
                    setOf(VodKind.MOVIE, VodKind.SERIES), {}, {}, jump, onJumpDone = {}) }
            } }
            compose.waitUntil(10_000) { engine.item?.url == "${f.server.url}/movie-B.mp4" }
            assertEquals("Agent B", engine.item!!.headers["User-Agent"])
            assertEquals("https://b.invalid/", engine.item!!.headers["Referer"])
            runBlocking { repo.selectSources(SourceScope.One(f.a.id)) }
            compose.waitForIdle()
            assertEquals(f.movie(f.b.id), player.current!!.key)
            assertEquals("${f.server.url}/movie-B.mp4", player.current!!.url)
            compose.runOnIdle {
                kind = VodKind.SERIES
                jump = Jump(f.series(f.b.id), null, JumpMode.PLAY, episode = f.episode(f.b.id), sourceId = f.b.id)
            }
            compose.waitUntil(10_000) { engine.item?.url == "${f.server.url}/episode-B.mp4" }
            assertEquals("Agent B", engine.item!!.headers["User-Agent"])
            assertTrue(f.server.requests.isEmpty())
        } finally { dispose(); player.release() }
    }

    @Test fun settingsRoundTripKeepsIdsScopeAndBothProviders() = fixture { f -> runBlocking {
        val repo = f.repo
        repo.selectSources(SourceScope.One(f.b.id))
        val output = ByteArrayOutputStream()
        repo.saveSettingsFile(output, withPassword = true, appVersion = "test")
        repo.selectSources(SourceScope.One(f.a.id))
        repo.setVodFavorite(f.movie(f.b.id), false)
        repo.restore(repo.readSettingsFile(ByteArrayInputStream(output.toByteArray())))
        assertEquals(listOf(f.a.id, f.b.id), repo.sources.value.entries.map { it.id })
        assertEquals(SourceScope.One(f.b.id), Repository(compose.activity).sources.value.scope)
        assertEquals(f.b.id, repo.channelInSources(f.channel(f.b.id))!!.channel.sourceId)
        assertTrue(repo.vodItem(f.b.id, VodKind.MOVIE, f.movie(f.b.id))!!.favorite)
        assertEquals(30_000L, repo.vodItem(f.b.id, VodKind.MOVIE, f.movie(f.b.id))!!.progress!!.position)
        assertNotNull(repo.vodItem(f.a.id, VodKind.MOVIE, f.movie(f.a.id)))
        val without = ByteArrayOutputStream()
        repo.saveSettingsFile(without, withPassword = false, appVersion = "test")
        val read = repo.readSettingsFile(ByteArrayInputStream(without.toByteArray()))
        assertEquals(setOf(f.b.id), read.missingPasswordSourceIds)
        assertTrue(f.server.requests.isEmpty())
    } }

    @Test fun selectorPersistsWithoutImportAndCategoryConversionsKeepOrigin() = fixture { f ->
        val repo = f.repo
        compose.setContent {
            val state by repo.sources.collectAsState()
            val summaries by remember { repo.sourceSummaries() }.collectAsState(emptyList())
            AppTheme { SourceSelector(summaries, state.scope, false, { runBlocking { repo.selectSources(it) } }, {}) }
        }
        shown("All sources")
        compose.onNode(hasText("All sources") and hasClickAction()).performClick()
        compose.onNode(hasText("B · Channels: 1") and hasClickAction()).performClick()
        compose.waitUntil { repo.sources.value.scope == SourceScope.One(f.b.id) }
        assertEquals(SourceScope.One(f.b.id), Repository(compose.activity).sources.value.scope)
        val group = VodGroup.Category("Shared category", f.b.id)
        assertEquals(group, group.asChannelGroup().asVodGroup())
        assertEquals(f.b.id, f.repo.sourceFor(f.b.id)?.let { f.b.id })
        assertTrue(f.server.requests.isEmpty())
        dispose()
    }

    @Test fun managementCrudAndAccountChecksKeepOtherProvider() = fixture { f ->
        val repo = f.repo
        compose.setContent { AppTheme { SourcesRoute(repo, {}, {}, {}) } }
        fun click(id: Int) {
            val node = compose.onNode(hasText(compose.activity.getString(id)) and hasClickAction())
            runCatching { node.performScrollTo() }
            node.performClick()
        }
        fun field(id: Int, value: String) = compose.onNode(hasText(compose.activity.getString(id)) and hasSetTextAction()).performScrollTo().performTextReplacement(value)
        fun actions(name: String) {
            val label = compose.activity.getString(R.string.sources_actions, name)
            compose.waitUntil(10_000) { compose.onAllNodes(hasContentDescription(label)).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithContentDescription(label).performScrollTo().performClick()
        }
        fun delete(name: String) {
            actions(name)
            click(R.string.delete)
            compose.onNode(hasText(compose.activity.getString(R.string.delete)) and hasClickAction() and hasAnyAncestor(isDialog())).performClick()
        }
        try {
            shown("Provider B")
            click(R.string.sources_check)
            shown("Connections: 1 / 3")
            assertEquals(listOf("/player_api.php"), f.server.requests.toList())
            compose.onNode(hasText("Provider B", substring = true) and hasClickAction()).performScrollTo().performClick()
            field(R.string.sources_name, "Edited B")
            click(R.string.save)
            shown("Edited B")
            compose.waitUntil(10_000) { repo.sources.value.entries.any { it.name == "Edited B" } }
            assertEquals(f.b.id, repo.sources.value.entries.first { it.name == "Edited B" }.id)
            assertEquals("B", repo.sources.value.entries.first { it.id == f.b.id }.label)
            click(R.string.sources_add)
            field(R.string.sources_name, "Provider C")
            field(R.string.field_playlist_url, "${f.server.url}/extra.m3u")
            click(R.string.save)
            shown("Provider C")
            compose.waitUntil(10_000) { compose.onAllNodes(hasContentDescription(compose.activity.getString(R.string.sources_actions, "Provider C"))).fetchSemanticsNodes().isNotEmpty() }
            assertEquals(3, repo.sources.value.entries.size)
            assertEquals("Provider C", repo.sources.value.entries.last().label)
            delete("Provider C")
            compose.waitUntil(10_000) { repo.sources.value.entries.size == 2 }
            actions("Edited B")
            click(R.string.sources_make_primary)
            compose.waitUntil(10_000) { repo.sources.value.primaryId == f.b.id }
            delete("Provider A")
            compose.waitUntil(10_000) { repo.sources.value.entries.size == 1 }
            runBlocking {
                assertEquals(1, repo.channelCount(ChannelFilter(f.b.id)))
                assertNotNull(repo.vodItem(f.b.id, VodKind.MOVIE, f.movie(f.b.id)))
            }
            delete("Edited B")
            compose.waitUntil(10_000) { repo.sources.value.entries.isEmpty() }
            compose.onNode(hasText(compose.activity.getString(R.string.sources_name)) and hasSetTextAction()).assertExists()
        } finally { dispose() }
    }

    @Test fun legacyFileKeepsOldItemKeysAndSecondRegistryEntry() = fixture { f -> runBlocking {
        val old = Source.M3u("${f.server.url}/legacy.m3u")
        val channelKey = "${f.server.url}/shared-stream"
        f.repo.restore(app.iptvplayer.core.backup.Backup(source = old,
            channels = UserData(channels = listOf(ChannelState(channelKey, favorite = 0, favoriteName = "Added channel"))),
            library = LibraryData(), watched = emptyList()))
        assertEquals(listOf(f.a.id, f.b.id), f.repo.sources.value.entries.map { it.id })
        f.repo.loadSource(f.a.id)
        assertTrue(f.repo.channel(f.a.id, channelKey)!!.favorite)
        assertEquals(f.a.id, f.repo.channel(f.a.id, channelKey)!!.channel.sourceId)
        assertNotNull(f.repo.vodItem(f.b.id, VodKind.MOVIE, f.movie(f.b.id)))
        assertEquals(1, f.repo.channelCount(ChannelFilter(f.b.id)))
        assertTrue(f.repo.channel(f.b.id, f.channel(f.b.id))!!.favorite)
        val keptMovie = f.repo.vodItem(f.b.id, VodKind.MOVIE, f.movie(f.b.id))!!
        assertTrue(keptMovie.favorite)
        assertEquals(30_000L, keptMovie.progress!!.position)
    } }

    @Test fun restoreIdentifiesEveryMissingPassword() = fixture { f -> runBlocking {
        f.repo.updateSource(f.a.id, f.a.name, f.a.label, Source.Xtream(f.server.url, "second-fixture", "synthetic-a"))
        val output = ByteArrayOutputStream()
        f.repo.saveSettingsFile(output, withPassword = false, appVersion = "test")
        val saved = f.repo.readSettingsFile(ByteArrayInputStream(output.toByteArray()))
        assertEquals(setOf(f.a.id, f.b.id), saved.missingPasswordSourceIds)
        f.repo.restore(saved)
        assertEquals(2, f.repo.sources.value.entries.count { (it.source as? Source.Xtream)?.pass?.isBlank() == true })
        for (entry in f.repo.sources.value.entries) {
            val connection = entry.source as Source.Xtream
            f.repo.updateSource(entry.id, entry.name, entry.label, connection.copy(pass = "entered-locally"))
        }
        assertTrue(f.repo.sources.value.entries.none { (it.source as? Source.Xtream)?.pass?.isBlank() == true })
        assertEquals(listOf(f.a.id, f.b.id), f.repo.sources.value.entries.map { it.id })
        assertTrue(f.server.requests.isEmpty())
    } }

    @Test fun migratedPasswordFreeBackupKeepsLegacyKeysAfterImport() = fixture { f -> runBlocking {
        val connection = Source.Xtream(f.server.url, "legacy-fixture", "synthetic-password")
        val legacyKey = "${connection.userKey()}|101"
        val migrated = f.a.copy(source = connection, legacyCacheKey = "private-cache-hash", legacyUserKey = connection.userKey())
        val state = SourceRegistryState(listOf(migrated), migrated.id, SourceScope.One(migrated.id))
        val output = ByteArrayOutputStream()
        val backup = app.iptvplayer.core.backup.Backup(registry = state,
            channels = UserData(channels = listOf(ChannelState(legacyKey, favorite = 0, favoriteName = "Legacy channel"))))
        app.iptvplayer.core.backup.writeBackup(output, backup, false, "test", 0)
        f.repo.restore(f.repo.readSettingsFile(ByteArrayInputStream(output.toByteArray())))
        f.repo.updateSource(migrated.id, migrated.name, migrated.label, connection)
        assertTrue(f.repo.refreshSources(SourceScope.One(migrated.id)).isEmpty())
        val item = f.repo.channel(migrated.id, legacyKey)!!
        assertEquals(migrated.id, item.channel.sourceId)
        assertTrue(item.favorite)
        assertEquals(legacyKey, item.channel.key)
    } }

    @Test fun uncachedPrimaryDoesNotFetchOrHideCachedSelection() = fixture { f ->
        runBlocking {
            val unloaded = f.repo.addSource("Uncached primary", "C", f.a.source)
            f.repo.setPrimarySource(unloaded.id)
            f.repo.selectSources(SourceScope.One(f.b.id))
        }
        f.repo.settings = f.repo.settings.copy(homeVisible = false)
        @Suppress("DEPRECATION")
        val version = compose.activity.packageManager.getPackageInfo(compose.activity.packageName, 0).versionName.orEmpty()
        compose.activity.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE).edit().putString("seenVersion", version).commit()
        try {
            compose.setContent { AppTheme { App(f.repo, {}, connectivity = kotlinx.coroutines.flow.flowOf(false), automaticUpdateCheck = false) } }
            shown("Shared channel")
            assertEquals(SourceScope.One(f.b.id), f.repo.sources.value.scope)
            assertTrue("Starting a cached selection must not import an uncached primary", f.server.requests.isEmpty())
        } finally { dispose() }
    }

    @Test fun appKeepsNewAndEditedSourceDraftsAfterStateRestoration() = fixture { f ->
        val restoration = StateRestorationTester(compose)
        fun field(id: Int) = compose.onNode(hasText(compose.activity.getString(id)) and hasSetTextAction())
        try {
            restoration.setContent { AppTheme { App(f.repo, {}, connectivity = kotlinx.coroutines.flow.flowOf(false), automaticUpdateCheck = false) } }
            click(R.string.sources_title)
            click(R.string.sources_add)
            field(R.string.sources_name).performScrollTo().performTextReplacement("Draft C")
            field(R.string.field_playlist_url).performScrollTo().performTextReplacement("content://fixture/draft")
            restoration.emulateSavedInstanceStateRestore()
            field(R.string.sources_name).assertTextContains("Draft C")
            field(R.string.field_playlist_url).assertTextContains("content://fixture/draft")
            click(R.string.cancel)
            shown("Provider B")
            compose.onNode(hasText("Provider B", substring = true) and hasClickAction()).performScrollTo().performClick()
            field(R.string.sources_name).performScrollTo().performTextReplacement("Edited draft B")
            field(R.string.field_password).performScrollTo().performTextReplacement("draft-password")
            restoration.emulateSavedInstanceStateRestore()
            field(R.string.sources_name).assertTextContains("Edited draft B")
            field(R.string.field_login).assertTextContains("fixture")
            field(R.string.field_password).assert(SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.Password))
            assertTrue(f.server.requests.isEmpty())
            click(R.string.save)
            compose.waitUntil(10_000) {
                f.repo.sources.value.entries.find { it.id == f.b.id }?.let {
                    it.name == "Edited draft B" && (it.source as? Source.Xtream)?.pass == "draft-password"
                } == true && f.repo.sourceLibraryStates.value[f.b.id] is LibraryState.Done
            }
            assertEquals(listOf(f.a.id, f.b.id), f.repo.sources.value.entries.map { it.id })
        } finally { dispose() }
    }

    @Test fun appReimportsLegacyFileOnUnchangedPrimaryConnection() = fixture { f ->
        val legacyKey = "${f.server.url}/shared-stream"
        runBlocking {
            f.repo.restore(app.iptvplayer.core.backup.Backup(source = f.a.source,
                channels = UserData(channels = listOf(ChannelState(legacyKey, name = "Restored channel", favorite = 0)))))
        }
        f.repo.settings = f.repo.settings.copy(homeVisible = false)
        try {
            compose.setContent { AppTheme { App(f.repo, {}, connectivity = kotlinx.coroutines.flow.flowOf(false), automaticUpdateCheck = false) } }
            shown("Restored channel")
            assertTrue(runBlocking { f.repo.channel(f.a.id, legacyKey)!!.favorite })
            assertFalse(f.repo.refreshRequired(f.a.id))
            assertEquals(1, runBlocking { f.repo.channelCount(ChannelFilter(f.b.id)) })
        } finally { dispose() }
    }

    private class Engine : PlaybackEngine {
        override val state = MutableStateFlow(PlaybackState(paused = false))
        var item: PlayItem? = null
        override val position = 30_000L
        override val duration = 120_000L
        override fun play(item: PlayItem) { this.item = item }
        override fun pause() { state.value = state.value.copy(paused = true) }
        override fun resume() { state.value = state.value.copy(paused = false) }
        override fun seekTo(ms: Long) = Unit
        override fun retry() = Unit
        override fun stop() = Unit
        override fun setMuted(muted: Boolean) = Unit
        override fun setVideoView(view: View?) = Unit
        override fun release() = Unit
    }
}
