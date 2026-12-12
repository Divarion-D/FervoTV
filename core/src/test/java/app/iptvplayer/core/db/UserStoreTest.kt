package app.iptvplayer.core.db

import androidx.room.Room
import app.iptvplayer.core.Repository
import app.iptvplayer.core.loadPage
import app.iptvplayer.core.model.Channel
import app.iptvplayer.core.model.ChannelItem
import app.iptvplayer.core.model.ChannelSort
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

/** LIVE-008, 010, 012–018: user data is keyed by stable keys and survives background refreshes of the source. */
@RunWith(RobolectricTestRunner::class)
class UserStoreTest {
    @get:Rule val tmp = TemporaryFolder()

    private lateinit var db: AppDb
    private lateinit var store: PlaylistStore
    private lateinit var user: UserStore

    @Before
    fun open() {
        db = Room.databaseBuilder(RuntimeEnvironment.getApplication(), AppDb::class.java, File(tmp.root, "t.db").path)
            .allowMainThreadQueries()
            .build()
        store = PlaylistStore(db)
        user = UserStore(db)
    }

    @After
    fun close() = db.close()

    private val playlist = listOf(
        Channel("Первый", "http://a", "Новости", number = 5),
        Channel("Второй", "http://b", "Новости"),
        Channel("Ёлки", "http://c", "Кино", archiveDays = 3),
        Channel("Матч", "http://d", "Спорт", number = 1),
        Channel("Первый", "http://a", "Спорт"), // the same stream in two categories
    )

    /** Every import recreates all channel and category rows. */
    private fun refresh(channels: List<Channel> = playlist) =
        store.import("k", userKey = "u") { import -> channels.forEach(import::channel) }

    private fun list(group: ChannelGroup = ChannelGroup.All, sort: ChannelSort = ChannelSort.PROVIDER, visibility: Visibility = Visibility.VISIBLE): List<ChannelItem> =
        runBlocking { loadPage { store.itemSource(ChannelFilter("k", group, sort = sort, visibility = visibility), 0) }.data }

    private fun names(group: ChannelGroup = ChannelGroup.All, sort: ChannelSort = ChannelSort.PROVIDER) = list(group, sort).map { it.channel.name }

    private fun cat(name: String) = ChannelGroup.Category(name)

    @Test
    fun favoritesInUserOrderSurviveRefresh() {
        refresh()
        user.setFavorite("k", "http://a", true)
        user.setFavorite("k", "http://d", true)
        assertEquals(listOf("Первый", "Матч"), names(ChannelGroup.Favorites)) // the duplicate stream listed once
        user.reorder("k", ChannelGroup.Favorites, listOf("http://d", "http://a"))
        refresh()
        assertEquals(listOf("Матч", "Первый"), names(ChannelGroup.Favorites))
        assertEquals(listOf(true, false, false, true, true), list().map { it.favorite })
        user.setFavorite("k", "http://d", false)
        assertEquals(listOf("Первый"), names(ChannelGroup.Favorites))
        assertEquals(0, rowsOf("channel_state", "ckey = 'http://d'")) // nothing left to keep
    }

    @Test fun favoriteCanBeToggledAtomicallyFromThePlayer() {
        refresh()
        assertTrue(user.toggleFavorite("k", "http://a"))
        assertEquals(listOf("Первый"), names(ChannelGroup.Favorites))
        assertEquals(false, user.toggleFavorite("k", "http://a"))
        assertEquals(emptyList<String>(), names(ChannelGroup.Favorites))
    }

    // --- LIVE-008: favourites follow the user to another source by name ---

    /** Another playlist: other keys (URLs), some of the same names. */
    private val other = listOf(
        Channel("Новости 24", "http://n/1", "Новости"),
        Channel("ПЕРВЫЙ", "http://n/2", "Новости"), // the same name but for case: only the second choice
        Channel("Первый", "http://n/3", "Эфирные"), // exactly the name: wins
        Channel("елки", "http://n/4", "Кино"), // «Ёлки» ignoring case and ё
        Channel("Спорт 1", "http://n/5", "Спорт"),
        Channel("СПОРТ-1", "http://n/6", "Спорт"),
    )

    private fun switchTo(key: String, channels: List<Channel>) = store.import(key, userKey = key) { import -> channels.forEach(import::channel) }

    private fun items(sourceKey: String, group: ChannelGroup = ChannelGroup.All): List<ChannelItem> =
        runBlocking { loadPage { store.itemSource(ChannelFilter(sourceKey, group), 0) }.data }

    private fun favoritesCount(sourceKey: String) =
        runBlocking { store.groups(sourceKey).first() }.first { it.group == ChannelGroup.Favorites }.count

    @Test
    fun legacyFavoriteNamesUseAllAcceptedSources() {
        refresh()
        db.user().touchChannel("http://n/1")
        db.openHelper.writableDatabase.execSQL("UPDATE channel_state SET favorite = 0 WHERE ckey = 'http://n/1'")
        switchTo("k2", other)
        val favorite = runBlocking { user.channelState("http://n/1") }!!
        assertEquals("Новости 24", favorite.favoriteName)
        assertEquals(matchName("Новости 24"), favorite.favoriteMatch)
        switchTo("k3", listOf(Channel("НОВОСТИ 24", "http://third", "News")))
        assertEquals(listOf("http://third"), items("k3", ChannelGroup.Favorites).map { it.channel.key })
    }

    @Test
    fun favoritesAreFoundInAnotherSourceByName() {
        refresh(playlist + Channel("Спорт-1", "http://e", "Спорт"))
        user.setFavorite("k", "http://c", true) // Ёлки
        user.setFavorite("k", "http://a", true) // Первый
        user.setFavorite("k", "http://d", true) // Матч: not in the other source
        user.setFavorite("k", "http://e", true) // Спорт-1: twice in the other source
        user.reorder("k", ChannelGroup.Favorites, listOf("http://e", "http://d", "http://a", "http://c"))
        user.rename("http://a", "Мой первый") // the user's name doesn't change what is looked for

        switchTo("k2", other)
        assertEquals(listOf("http://n/5", "http://n/3", "http://n/4"), items("k2", ChannelGroup.Favorites).map { it.channel.key })
        assertEquals(listOf(false, false, true, true, true, false), items("k2").map { it.favorite })
        assertEquals(3, favoritesCount("k2"))

        // Back in the first source: every favourite by key again, Матч included, in the user's order.
        switchTo("k", playlist + Channel("Спорт-1", "http://e", "Спорт"))
        assertEquals(listOf("Спорт-1", "Матч", "Мой первый", "Ёлки"), names(ChannelGroup.Favorites))
        assertEquals(4, favoritesCount("k"))
    }

    @Test
    fun favoritesAddedOrRemovedInAnotherSource() {
        refresh()
        user.setFavorite("k", "http://a", true)
        user.setFavorite("k", "http://d", true)
        switchTo("k2", other)
        assertEquals(listOf("Первый"), items("k2", ChannelGroup.Favorites).map { it.channel.name })

        user.setFavorite("k2", "http://n/1", true) // added here: last, with this source's name
        user.setFavorite("k2", "http://n/3", true) // already a favourite (found by name): stays where it is
        assertEquals(listOf("Первый", "Новости 24"), items("k2", ChannelGroup.Favorites).map { it.channel.name })
        user.reorder("k2", ChannelGroup.Favorites, listOf("http://n/1", "http://n/3"))
        assertEquals(listOf("Новости 24", "Первый"), items("k2", ChannelGroup.Favorites).map { it.channel.name })
        user.setFavorite("k2", "http://n/3", false) // removes the favourite it was found by
        assertEquals(listOf("Новости 24"), items("k2", ChannelGroup.Favorites).map { it.channel.name })

        refresh()
        assertEquals(listOf("Матч"), names(ChannelGroup.Favorites)) // Первый is gone for good, Новости 24 isn't here
        switchTo("k3", listOf(Channel("НОВОСТИ 24", "http://m/1", "Новости")))
        assertEquals(listOf("НОВОСТИ 24"), items("k3", ChannelGroup.Favorites).map { it.channel.name })
    }

    @Test
    fun hideAndRenameChannelsAndCategories() {
        refresh()
        assertEquals(
            listOf("http://b", "http://c", "http://d"),
            runBlocking { store.keys(ChannelFilter("k", visibility = Visibility.ALL), 1..3) },
        )
        user.setHidden(listOf("http://b"), true)
        user.rename("http://c", "Ёлочки")
        refresh()
        assertEquals(listOf("Первый", "Ёлочки", "Матч", "Первый"), names())
        assertEquals(listOf("Второй"), list(visibility = Visibility.HIDDEN).map { it.channel.name })
        assertEquals(5, list(visibility = Visibility.ALL).size)
        assertEquals(1, runBlocking { store.categories("k").first() }.first { it.name == "Новости" }.count)

        // A hidden category hides its channels from «Все», not from the user's own lists.
        user.setFavorite("k", "http://c", true)
        user.setCategoriesHidden("k", listOf("Кино"), true)
        user.renameCategory("k", "Спорт", "Футбол")
        refresh()
        val cats = runBlocking { store.categories("k").first() }
        assertEquals(listOf("Новости" to "Новости", "Спорт" to "Футбол"), cats.map { it.name to it.title })
        assertEquals(listOf(false, true, false), runBlocking { store.categories("k", withHidden = true).first() }.map { it.hidden })
        assertEquals(listOf("Первый", "Матч", "Первый"), names())
        assertEquals(listOf("Ёлочки"), names(ChannelGroup.Favorites))
        assertEquals(listOf("Ёлочки"), names(cat("Кино"))) // opened directly (management screen)
        // The category column with hidden ones, to bring them back (LIVE-012).
        val all = runBlocking { store.groups("k", withHidden = true).first() }.filter { it.group is ChannelGroup.Category }
        assertEquals(listOf("Новости" to false, "Кино" to true, "Футбол" to false), all.map { it.title to it.hidden })
        assertEquals(2, runBlocking { store.groups("k").first() }.count { it.group is ChannelGroup.Category })
    }

    @Test
    fun rangeVisibilityResolvesStableAnchorsTogether() {
        refresh()
        refresh(listOf(Channel("Новый", "http://new", "Новости")) + playlist)
        val filter = ChannelFilter("k", visibility = Visibility.ALL)
        val repo = Repository(RuntimeEnvironment.getApplication(), db)

        runBlocking { repo.setHiddenRange(filter, "missing", 0, "http://d", 0, true) }
        assertEquals(listOf("Матч"), list(visibility = Visibility.HIDDEN).map { it.channel.name })
        runBlocking { repo.setHiddenRange(filter, null, 0, "http://d", 0, false) }
        runBlocking { repo.setHiddenRange(filter, "http://b", 0, "http://d", 0, true) }

        assertEquals(listOf("Второй", "Ёлки", "Матч"), list(visibility = Visibility.HIDDEN).map { it.channel.name })
    }

    /** LIVE-013/015: manual order on top of the provider's; new channels go after; reset brings the playlist back. */
    @Test
    fun manualOrderAndReset() {
        refresh()
        user.reorder("k", cat("Новости"), listOf("http://b", "http://a"))
        user.reorderCategories("k", listOf("Спорт", "Новости", "Кино"))
        user.rename("http://a", "Мой первый")
        user.setFavorite("k", "http://a", true)
        refresh(playlist + Channel("Третий", "http://e", "Новости"))
        assertEquals(listOf("Второй", "Мой первый", "Третий"), names(cat("Новости")))
        assertEquals(listOf("Спорт", "Новости", "Кино"), runBlocking { store.categories("k").first() }.map { it.name })

        val edits = user.edits("k", "Новости")
        assertEquals(listOf("Первый → Мой первый"), edits.renamed)
        assertEquals(listOf("Новости"), edits.reordered)
        user.reset("k", "Новости")
        assertEquals(listOf("Первый", "Второй", "Третий"), names(cat("Новости")))
        assertEquals(listOf("Первый"), names(ChannelGroup.Favorites)) // favorites stay
        assertEquals(listOf("Спорт", "Новости", "Кино"), runBlocking { store.categories("k").first() }.map { it.name })

        assertTrue(user.edits("k", null).categoryOrder)
        user.reset("k", null)
        assertTrue(user.edits("k", null).isEmpty)
        assertEquals(listOf("Новости", "Кино", "Спорт"), runBlocking { store.categories("k").first() }.map { it.name })
    }

    @Test
    fun resetRestoresPlaylistEditsAndKeepsOtherUserData() {
        refresh()
        val collection = user.createCollection("Моя")
        user.addToCollection(collection, "http://a")
        user.setFavorite("k", "http://a", true)
        user.bindEpg(listOf(Triple("http://a", "guide-a", null)), takeLogo = false)
        user.rename("http://a", "Мой первый")
        user.setHidden(listOf("http://b"), true)
        user.renameCategory("k", "Новости", "Мои новости")
        user.setCategoriesHidden("k", listOf("Кино"), true)
        user.reorder("k", cat("Новости"), listOf("http://b", "http://a"))
        user.reorderCategories("k", listOf("Спорт", "Новости", "Кино"))

        switchTo("k2", other)
        user.rename("http://n/1", "Другие новости")
        user.renameCategory("k2", "Новости", "Другой источник")
        refresh()

        user.reset("k", null)

        assertEquals(listOf("Первый", "Второй"), names(cat("Новости")))
        assertEquals(listOf("Новости", "Кино", "Спорт"), runBlocking { store.categories("k").first() }.map { it.title })
        assertEquals(listOf("Первый"), names(ChannelGroup.Favorites))
        assertEquals(listOf("Первый"), names(ChannelGroup.Collection(collection)))
        assertEquals("guide-a", runBlocking { user.channelState("http://a") }?.epg)

        switchTo("k2", other)
        assertEquals("Другие новости", items("k2").first().channel.name)
        assertEquals("Другой источник", runBlocking { store.categories("k2").first() }.first().title)
    }

    /** LIVE-014 and LIVE-010 lists. */
    @Test
    fun collectionsRecentAndServiceGroups() {
        refresh()
        val id = user.createCollection("Моя")
        user.addToCollection(id, "http://d")
        user.addToCollection(id, "http://a")
        user.removeFromCollection(id, "http://a")
        user.watched("http://a", at = 1)
        user.watched("http://d", at = 2)
        refresh()
        assertEquals(listOf("Матч"), names(ChannelGroup.Collection(id)))
        assertEquals(listOf("Матч", "Первый"), names(ChannelGroup.Recent))
        assertEquals(listOf("http://d", "http://a"), runBlocking { user.recentKeys("k") }) // last and previous channel
        assertEquals(listOf("http://d" to 2L, "http://a" to 1L), runBlocking { user.recent("k") }.map { it.ckey to it.watchedAt }) // LIVE-020
        assertEquals(listOf("Ёлки"), names(ChannelGroup.Archive))

        val groups = runBlocking { store.groups("k").first() }
        assertEquals(
            listOf("" to 0, "" to 2, "" to 1, "" to 5, "Моя" to 1, "Новости" to 2, "Кино" to 1, "Спорт" to 2),
            groups.map { it.title to it.count },
        )
        user.deleteCollection(id)
        assertEquals(0, rowsOf("collection_channel", "1"))
    }

    /** LIVE-016 sorting, LIVE-009 numbers, LIVE-017 position of a channel. */
    @Test
    fun sortingNumbersAndPosition() {
        refresh()
        user.setFavorite("k", "http://d", true)
        assertEquals(listOf("Второй", "Ёлки", "Матч", "Первый", "Первый"), names(sort = ChannelSort.NAME)) // ё = е
        assertEquals(listOf(5, 2, 3, 1, 5), list().map { it.number })
        assertEquals(listOf("Матч", "Второй", "Ёлки", "Первый", "Первый"), names(sort = ChannelSort.NUMBER))
        assertEquals(listOf("Матч", "Первый", "Второй", "Ёлки", "Первый"), names(sort = ChannelSort.FAVORITES_FIRST))
        assertEquals(listOf("Ёлки", "Первый", "Второй", "Матч", "Первый"), names(sort = ChannelSort.ARCHIVE_FIRST))
        assertEquals("Матч", runBlocking { store.channelByNumber("k", 1) }?.name)
        assertEquals(null, runBlocking { store.channelByNumber("k", 99) })
        assertEquals(3, runBlocking { store.indexOf(ChannelFilter("k"), "http://d") })
        assertEquals(null, runBlocking { store.indexOf(ChannelFilter("k", cat("Кино")), "http://d") })
    }

    private fun rowsOf(table: String, where: String) =
        db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM $table WHERE $where").use { it.moveToFirst(); it.getInt(0) }
}
