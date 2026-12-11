package app.iptvplayer

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.iptvplayer.core.Repository
import app.iptvplayer.core.db.AppDb
import app.iptvplayer.core.db.ChannelFilter
import app.iptvplayer.core.model.SourceScope
import app.iptvplayer.core.model.VodKind
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestRule
import org.junit.runners.model.Statement
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalTestApi::class)
class SourcesUiTest {
    @get:Rule(order = 0) val device = BoundedDeviceRule()
    private lateinit var fixture: SourceFixtures
    @get:Rule(order = 1) val sources = TestRule { base, _ -> object : Statement() {
        override fun evaluate() {
            SourceFixtures.withFixture(context, AppDb.get(context)) { fixture = it; base.evaluate() }
        }
    } }
    @get:Rule(order = 2) val compose = createAndroidComposeRule<MainActivity>()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val repo get() = Repository(context)
    @Before fun awaitInitialFocus() {
        if (device.tv) compose.waitUntil(10_000) {
            compose.onAllNodes(hasText("Shared movie", substring = true) and isFocused()).fetchSemanticsNodes().isNotEmpty()
        }
    }
    private fun text(id: Int) = context.getString(id)
    private fun action(value: String) = hasText(value, substring = true) and hasClickAction()
    private fun activate(matcher: SemanticsMatcher) {
        val enabled = matcher and isEnabled()
        compose.waitUntil(10_000) { compose.onAllNodes(enabled).fetchSemanticsNodes().isNotEmpty() }
        val node = compose.onAllNodes(enabled).onFirst()
        runCatching { node.performScrollTo() }
        if (device.tv) {
            compose.waitUntil(5_000) { runCatching { node.performSemanticsAction(SemanticsActions.RequestFocus).assertIsFocused() }.isSuccess }
            node.assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
        } else node.performTouchInput { click() }
    }
    private fun click(id: Int) = activate(action(text(id)))
    private fun field(id: Int, value: String) = compose.onNode(hasText(text(id)) and hasSetTextAction()).performScrollTo().performTextReplacement(value)
    private fun manager() {
        awaitInitialFocus()
        click(R.string.sources_title)
        compose.onNode(action(text(R.string.sources_add))).assertExists()
        val first = repo.sources.value.entries.first().name
        compose.waitUntil(10_000) { compose.onAllNodes(action(first)).fetchSemanticsNodes().isNotEmpty() }
    }
    private fun edit(name: String) {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(action(name))
        activate(action(name))
    }
    private fun delete(name: String) {
        val actions = hasContentDescription(context.getString(R.string.sources_actions, name))
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(actions)
        activate(actions)
        click(R.string.delete)
        activate(hasText(text(R.string.delete)) and hasClickAction() and hasAnyAncestor(isDialog()))
    }
    private fun count(id: String) = runBlocking { repo.channelCount(ChannelFilter(id)) }

    @Test fun manageSourcesPreservesOtherProvider() {
        manager()
        edit("Provider B")
        compose.onNode(hasText(text(R.string.sources_label)) and hasSetTextAction()).assertDoesNotExist()
        field(R.string.sources_name, "Edited B")
        click(R.string.save)
        compose.waitUntil(10_000) { repo.sources.value.entries.any { it.name == "Edited B" } }
        assertEquals("B", repo.sources.value.entries.first { it.id == fixture.b.id }.label)
        manager()
        click(R.string.sources_add)
        field(R.string.sources_name, "Provider C")
        compose.onNode(hasText(text(R.string.sources_label)) and hasSetTextAction()).assertDoesNotExist()
        field(R.string.field_playlist_url, "${fixture.server.url}/extra.m3u")
        click(R.string.save)
        compose.waitUntil(10_000) { repo.sources.value.entries.size == 3 }
        assertEquals("Provider C", repo.sources.value.entries.last().label)
        compose.waitUntil(10_000) { repo.sources.value.entries.lastOrNull()?.let { count(it.id) == 1 } == true }
        assertEquals(1, count(fixture.a.id))
        assertEquals(1, count(fixture.b.id))
        manager()
        delete("Provider C")
        compose.waitUntil(10_000) { repo.sources.value.entries.size == 2 }
        delete("Provider A")
        compose.waitUntil(10_000) { repo.sources.value.entries.size == 1 }
        assertEquals(fixture.b.id, repo.sources.value.primaryId)
        assertEquals(1, count(fixture.b.id))
        assertNotNull(runBlocking { repo.vodItem(fixture.b.id, VodKind.MOVIE, fixture.movie(fixture.b.id)) })
        delete("Edited B")
        compose.waitUntil(10_000) { repo.sources.value.entries.isEmpty() }
        compose.onNode(hasText(text(R.string.sources_name)) and hasSetTextAction()).assertExists()
    }

    @Test fun globalScopeSurvivesRestartWithoutImport() {
        activate(action(text(R.string.sources_all)))
        activate(action("B ·"))
        compose.waitUntil { repo.sources.value.scope == SourceScope.One(fixture.b.id) }
        compose.activityRule.scenario.recreate()
        awaitInitialFocus()
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("B") and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(SourceScope.One(fixture.b.id), Repository(context).sources.value.scope)
        activate(hasText("B") and hasClickAction())
        activate(action(text(R.string.sources_all)))
        compose.waitUntil { Repository(context).sources.value.scope == SourceScope.All }
        assertEquals(1, count(fixture.a.id))
        assertEquals(1, count(fixture.b.id))
        assertTrue(fixture.server.requests.isEmpty())
    }

    @Test fun accountCheckDoesNotImport() {
        manager()
        click(R.string.sources_check)
        compose.waitUntil(10_000) { fixture.server.requests.size == 1 }
        val connections = context.getString(R.string.sources_connections, "1", "3")
        compose.waitUntil(10_000) { compose.onAllNodes(hasText(connections)).fetchSemanticsNodes().isNotEmpty() }
        edit("Provider B")
        click(R.string.sources_check)
        compose.waitUntil(10_000) { fixture.server.requests.size == 2 }
        compose.waitUntil(10_000) { compose.onAllNodes(hasText(connections)).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(fixture.server.requests.all { it == "/player_api.php" })
        assertEquals(1, count(fixture.a.id))
        assertEquals(1, count(fixture.b.id))
        assertEquals(listOf(fixture.a.id, fixture.b.id), repo.sources.value.entries.map { it.id })
    }
}
