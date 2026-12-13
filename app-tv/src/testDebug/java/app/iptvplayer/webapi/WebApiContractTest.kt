package app.iptvplayer.webapi

import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import app.iptvplayer.BuildConfig
import app.iptvplayer.web.DesignActivity
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import android.content.Context
import android.view.View
import androidx.room.Room
import androidx.room.RoomDatabase
import app.iptvplayer.webapi.live.LivePlayer
import app.iptvplayer.core.Repository
import app.iptvplayer.core.db.AppDb
import app.iptvplayer.core.db.LibraryStore
import app.iptvplayer.core.db.Watch
import app.iptvplayer.core.model.EpisodeEntry
import app.iptvplayer.core.model.VodEntry
import app.iptvplayer.core.model.VodKind
import app.iptvplayer.core.db.PlaylistStore
import app.iptvplayer.core.model.Channel
import app.iptvplayer.core.model.Source
import app.iptvplayer.core.model.SourceScope
import app.iptvplayer.core.source.m3u.parseM3u
import app.iptvplayer.core.player.*
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executor
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WebApiContractTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private lateinit var db: AppDb
    private lateinit var repo: Repository
    private lateinit var api: WebApi
    private val engine = RecordingEngine()
    private lateinit var player: PlayerSession
    private var sequence = 0
    private val ids = mutableListOf<String>()
    private val catalogueQueries = CopyOnWriteArrayList<String>()
    private val vodQueries = CopyOnWriteArrayList<Pair<String, List<Any?>>>()
    private val episodeQueries = CopyOnWriteArrayList<String>()

    private fun clear() {
        for (name in listOf("iptv", "settings", "series")) context.getSharedPreferences(name, 0).edit().clear().commit()
        for (suffix in listOf("", ".bak", ".new")) File(context.filesDir, "sources.json$suffix").delete()
    }

    @Before fun setup() = runBlocking {
        clear()
        db = Room.inMemoryDatabaseBuilder(context, AppDb::class.java).allowMainThreadQueries()
            .setQueryCallback(RoomDatabase.QueryCallback { sql, args ->
                if (sql.startsWith("SELECT ch.id AS id,")) catalogueQueries += sql
                if (sql.contains("FROM episode e LEFT JOIN watch")) episodeQueries += sql
                if (sql.startsWith("SELECT") && sql.contains("AS occurrence")) vodQueries += sql to args.toList()
            }, Executor { it.run() }).build()
        repo = Repository(context, db)
        for (i in 1..2) {
            val entry = repo.addSource("Provider $i https://account/SENTINEL-$i", "P$i", Source.M3u("https://account/SENTINEL-$i"))
            ids += entry.id
            withContext(Dispatchers.IO) {
                PlaylistStore(db).import(entry.id) { sink ->
                    repeat(2) { occurrence -> sink.channel(Channel("Same news", "https://stream/SENTINEL-stream", "News",
                        key = "${entry.id}|https://stream/SENTINEL-stream", userAgent = "Agent-$i-$occurrence")) }
                }
            }
        }
        repo.selectSources(SourceScope.All)
        player = PlayerSession { engine }
        api = WebApi(repo, player)
    }

    @After fun teardown() { player.release(); db.close(); clear() }

    private fun request(op: String, args: JSONObject = JSONObject(), id: String = (++sequence).toString(), v: Int = 1) =
        JSONObject().put("v", v).put("id", id).put("op", op).put("args", args).toString()

    private suspend fun call(op: String, args: JSONObject = JSONObject()) = JSONObject(requireNotNull(api.reply(request(op, args))))

    @Test fun historyAcceptsItsOffsetBeyondFiveHundredWhenChannelsAreMerged() = runBlocking {
        withContext(Dispatchers.IO) {
            db.libraryUser().putWatch((1..500).map { n ->
                Watch("old-$n", VodKind.MOVIE, title = "Saved $n", watchedAt = n.toLong())
            })
        }
        for (id in ids) repo.watched("$id|https://stream/SENTINEL-stream")
        val first = call("history.list", JSONObject().put("offset", 500).put("limit", 1)).getJSONObject("value")
        assertEquals(501, first.getInt("nextOffset"))
        val last = call("history.list", JSONObject().put("offset", first.getInt("nextOffset")).put("limit", 1)).getJSONObject("value")
        assertEquals(1, last.getJSONArray("items").length())
        assertTrue(last.isNull("nextOffset"))
        val beyond = call("search.list", JSONObject().put("kind", "programme").put("query", "missing")
            .put("offset", Int.MAX_VALUE)).getJSONObject("value")
        assertEquals(0, beyond.getJSONArray("items").length())
        assertTrue(beyond.isNull("nextOffset"))
    }

    @Test fun historyHidesUnprovenLegacyTitlesButKeepsProgressWithoutPlayableRefs() = runBlocking {
        val key = "PRIVATE-LEGACY-KEY"
        withContext(Dispatchers.IO) {
            db.libraryUser().putWatch(listOf(Watch(key, VodKind.MOVIE, title = "PRIVATE-STREAM-TOKEN.mp4", position = 20000,
                duration = 600000, watchedAt = 1234)))
        }
        val row = call("history.list").getJSONObject("value").getJSONArray("items").getJSONObject(0)
        assertFalse(row.getBoolean("available"))
        assertEquals("Без названия", row.getString("title"))
        assertFalse(row.toString().contains("PRIVATE-STREAM-TOKEN"))
        assertEquals(20000L, row.getJSONObject("progress").getLong("positionMs"))
        assertFalse(row.toString().contains(key))
        val ref = row.getString("ref")
        assertEquals("UNKNOWN_REF", call("player.open", JSONObject().put("ref", ref)).getString("error"))
        assertTrue(call("history.remove", JSONObject().put("ref", ref)).getBoolean("value"))
        assertNull(repo.watch(key))
    }

    @Test fun removedSourceKeepsSafeCaptionsAndNeverExposesFilenameFallbacks() = runBlocking {
        val id = ids[0]
        val fallback = "$id|movie|https://synthetic.invalid/STREAM-TOKEN.mp4"
        val named = "$id|movie|https://synthetic.invalid/NAMED-STREAM-TOKEN.mp4"
        withContext(Dispatchers.IO) {
            LibraryStore(db).import(id, id) { sink ->
                sink.item(VodEntry(VodKind.MOVIE, fallback, "STREAM-TOKEN.mp4", "Films", url = "https://synthetic.invalid/STREAM-TOKEN.mp4"))
                sink.item(VodEntry(VodKind.MOVIE, named, "Named film", "Films", url = "https://synthetic.invalid/NAMED-STREAM-TOKEN.mp4"))
            }
        }
        for (key in listOf(fallback, named)) repo.savePosition(repo.vodItem(id, VodKind.MOVIE, key)!!, 20000, 600000)
        assertTrue(repo.watch(fallback)!!.titleSafe)
        assertEquals("Без названия", repo.watch(fallback)!!.title)
        repo.deleteSource(id)
        val first = call("history.list").getJSONObject("value")
        val again = call("history.list").getJSONObject("value")
        assertFalse(first.toString().contains("STREAM-TOKEN"))
        val rows = first.getJSONArray("items")
        assertEquals(setOf("Без названия", "Named film"), (0 until rows.length()).map { rows.getJSONObject(it).getString("title") }.toSet())
        assertEquals(first.toString(), again.toString())
    }

    @Test fun hiddenHistoryChannelCanBeRemovedButCannotBePlayed() = runBlocking {
        val key = "${ids[0]}|https://stream/SENTINEL-stream"
        repo.watched(key)
        val ref = call("history.list").getJSONObject("value").getJSONArray("items").getJSONObject(0).getString("ref")
        repo.setHidden(listOf(key), true)
        assertEquals("UNKNOWN_REF", call("player.open", JSONObject().put("ref", ref)).getString("error"))
        assertTrue(call("history.remove", JSONObject().put("ref", ref)).getBoolean("value"))
        assertEquals(0, call("history.list").getJSONObject("value").getJSONArray("items").length())
    }

    @Test fun episodeFallbackIncludesItsNumberInCataloguePlayerAndSavedHistory() = runBlocking {
        val id = ids[0]
        val seriesKey = "$id|series|7"
        repo.updateSource(id, "Synthetic", "X", Source.Xtream("https://synthetic.invalid", "u", "p"))
        val entries = listOf(
            EpisodeEntry("$seriesKey|1", seriesKey, 1, 1, "", null, "https://synthetic.invalid/1.mp4"),
            EpisodeEntry("$seriesKey|2", seriesKey, 1, 2, "STREAM-TOKEN.mp4", "STREAM-TOKEN", "https://synthetic.invalid/STREAM-TOKEN.mp4"),
            EpisodeEntry("$seriesKey|3", seriesKey, 1, 3, "Show S01E03", " ", "https://synthetic.invalid/3.mp4"),
            EpisodeEntry("$seriesKey|4", seriesKey, 1, 4, "Named episode", "Named episode", "https://synthetic.invalid/4.mp4"),
        )
        withContext(Dispatchers.IO) {
            val store = LibraryStore(db)
            store.import(id, id) { it.item(VodEntry(VodKind.SERIES, seriesKey, "Show", "Shows")) }
            store.storeEpisodes(id, seriesKey, entries)
        }
        val ref = call("catalog.list", JSONObject().put("kind", "series").put("sourceId", id))
            .getJSONObject("value").getJSONArray("items").getJSONObject(0).getString("ref")
        val page = call("catalog.episodes", JSONObject().put("ref", ref)).getJSONObject("value")
        assertFalse(page.toString().contains("STREAM-TOKEN"))
        val rows = page.getJSONArray("items")
        val expected = listOf("Эпизод 1", "Эпизод 2", "Эпизод 3", "Named episode")
        for (i in 0 until rows.length()) {
            val episodeRef = rows.getJSONObject(i).getString("ref")
            assertEquals(expected[i], rows.getJSONObject(i).getString("title"))
            call("player.open", JSONObject().put("ref", episodeRef))
            assertEquals(expected[i], engine.item!!.title)
            api.saveLibraryPlayback(episodeRef, 20000, 600000)
            assertEquals(expected[i], repo.watch(entries[i].key)!!.episodeTitle)
        }
        val history = call("history.list").getJSONObject("value").getJSONArray("items")
        assertEquals(expected.toSet(), (0 until history.length()).map {
            history.getJSONObject(it).getJSONObject("playback").getString("title")
        }.toSet())
        repo.deleteSource(id)
        val unavailable = call("history.list").getJSONObject("value").getJSONArray("items")
        assertEquals(expected.toSet(), (0 until unavailable.length()).map {
            unavailable.getJSONObject(it).getString("episodeTitle")
        }.toSet())
    }

    @Test fun firstHistoryPageResolvesOnlyItsRowsAndOneLookahead() = runBlocking {
        val id = ids[0]
        withContext(Dispatchers.IO) {
            LibraryStore(db).import(id, id) { sink ->
                for (n in 1..5) sink.item(VodEntry(VodKind.MOVIE, "$id|movie|$n", "Film $n", "Films", url = "https://synthetic.invalid/$n.mp4"))
            }
            db.libraryUser().putWatch((1..5).map { n -> Watch("$id|movie|$n", VodKind.MOVIE,
                title = "Film $n", watchedAt = n.toLong(), sourceId = id) })
        }
        vodQueries.clear()
        val result = call("history.list", JSONObject().put("limit", 1)).getJSONObject("value")
        assertEquals(1, result.getJSONArray("items").length())
        assertEquals(1, result.getInt("nextOffset"))
        assertEquals(2, vodQueries.size)
    }

    @Test fun boundedPagesKeepSourcesOccurrencesAndPrivateRefsSeparate() = runBlocking {
        val first = call("catalog.list", JSONObject().put("limit", 1)).getJSONObject("value")
        val firstRef = first.getJSONArray("items").getJSONObject(0).getString("ref")
        assertEquals(1, first.getInt("nextOffset"))
        val page = call("catalog.list").getJSONObject("value")
        val rows = page.getJSONArray("items")
        assertEquals(4, rows.length())
        assertTrue(page.isNull("nextOffset"))
        assertEquals(firstRef, rows.getJSONObject(0).getString("ref"))
        assertEquals(4, (0 until rows.length()).map { rows.getJSONObject(it).getString("ref") }.toSet().size)
        assertEquals(ids.toSet(), (0 until rows.length()).map { rows.getJSONObject(it).getString("sourceId") }.toSet())
        val wire = page.toString() + call("source.list").toString()
        assertFalse(wire.contains("SENTINEL"))
        assertFalse(wire.contains("https://"))
        for (index in 0 until rows.length()) {
            val row = rows.getJSONObject(index)
            assertTrue(call("player.open", JSONObject().put("ref", row.getString("ref"))).getJSONObject("value").getBoolean("accepted"))
            assertEquals(repo.channelAt(app.iptvplayer.core.db.ChannelFilter(), index)!!.channel.playItem(), engine.item)
        }
        call("favorite.set", JSONObject().put("ref", firstRef).put("enabled", true))
        val selected = rows.getJSONObject(0).getString("sourceId")
        assertTrue(repo.channel(selected, "$selected|https://stream/SENTINEL-stream")!!.favorite)
        val other = ids.first { it != selected }
        assertFalse(repo.channel(other, "$other|https://stream/SENTINEL-stream")!!.favorite)
        assertEquals(1, call("favorite.list").getJSONObject("value").getJSONArray("items").length())
        assertEquals("INVALID", call("catalog.list", JSONObject().put("limit", 101)).getString("error"))
        assertEquals("INVALID", call("catalog.list", JSONObject().put("offset", 1.5)).getString("error"))
    }

    @Test fun selectionAndSearchUseRepositoryWithoutDeletingOtherCatalogues() = runBlocking {
        call("source.select", JSONObject().put("sourceId", ids[1]))
        val rows = call("search.list", JSONObject().put("query", "Same")).getJSONObject("value").getJSONArray("items")
        assertEquals(2, rows.length())
        assertEquals(ids[1], rows.getJSONObject(0).getString("sourceId"))
        call("source.select", JSONObject().put("sourceId", JSONObject.NULL))
        assertEquals(4, call("catalog.list").getJSONObject("value").getJSONArray("items").length())
        for (op in listOf("catalog.list", "search.list")) {
            for (query in listOf(7, true, JSONObject.NULL, JSONObject())) {
                assertEquals("INVALID", call(op, JSONObject().put("query", query)).getString("error"))
            }
        }
    }

    @Test fun aPageAndItsContinuationUseOneCatalogueQueryAndAcceptOffsetsPastOneMillion() = runBlocking {
        catalogueQueries.clear()
        val first = call("catalog.list", JSONObject().put("limit", 3)).getJSONObject("value")
        assertEquals(3, first.getLong("nextOffset"))
        assertEquals(1, catalogueQueries.size)
        val last = call("catalog.list", JSONObject().put("offset", first.getLong("nextOffset")).put("limit", 3)).getJSONObject("value")
        assertEquals(1, last.getJSONArray("items").length())
        assertTrue(last.isNull("nextOffset"))
        assertEquals(0, call("catalog.list", JSONObject().put("offset", 1_000_001)).getJSONObject("value").getJSONArray("items").length())
        assertTrue(call("catalog.list", JSONObject().put("offset", 9_007_199_254_740_991L)).has("value"))
        assertEquals("INVALID", call("catalog.list", JSONObject().put("offset", 9_007_199_254_740_992L)).getString("error"))
    }

    @Test fun savedM3uFallbackNamesNeverExposeStreamTokens() = runBlocking {
        val parsed = parseM3u("""#EXTM3U
            https://stream/SECRET-BARE?token=SECRET-QUERY
            #EXTINF:-1,
            https://stream/SECRET-EMPTY
            #EXTINF:-1 tvg-name="News",
            https://stream/SECRET-TVG
            #EXTINF:-1,Named channel
            https://stream/SECRET-NAMED
        """.trimIndent())
        assertEquals("SECRET-BARE", parsed[0].name)
        withContext(Dispatchers.IO) {
            PlaylistStore(db).import(ids[0]) { sink ->
                for (channel in parsed) sink.channel(channel.copy(key = "${ids[0]}|${channel.key}"))
            }
        }
        repo = Repository(context, db)
        api = WebApi(repo, player)
        val page = call("catalog.list", JSONObject().put("sourceId", ids[0])).getJSONObject("value")
        val rows = page.getJSONArray("items")
        assertEquals(listOf("Без названия", "Без названия", "News", "Named channel"),
            (0 until rows.length()).map { rows.getJSONObject(it).getString("title") })
        assertFalse(page.toString().contains("SECRET"))
        repo.updateSource(ids[0], "Xtream", "X", Source.Xtream("https://synthetic", "SENTINEL-user", "SENTINEL-pass"))
        val cached = call("catalog.list", JSONObject().put("sourceId", ids[0])).getJSONObject("value")
        assertEquals("Без названия", cached.getJSONArray("items").getJSONObject(0).getString("title"))
        assertEquals("Без названия", cached.getJSONArray("items").getJSONObject(1).getString("title"))
        assertFalse(cached.toString().contains("SECRET"))
    }

    @Test fun playerExtensionResolvesCurrentDocumentRefsAndKeepsSourceIdentity() = runBlocking {
        var sourceId: String? = null
        api = WebApi(repo, player, extensions = { resolveChannel -> mapOf(
            "player.open" to { args ->
                val row = resolveChannel(args.getString("ref"))
                sourceId = row.channel.sourceId
                withContext(Dispatchers.Main.immediate) { player.open(row.channel.playItem()) }
                JSONObject().put("ref", args.getString("ref")).put("accepted", true)
            },
        ) })
        val row = call("catalog.list", JSONObject().put("sourceId", ids[1])).getJSONObject("value").getJSONArray("items").getJSONObject(0)
        assertTrue(call("player.open", JSONObject().put("ref", row.getString("ref"))).getJSONObject("value").getBoolean("accepted"))
        assertEquals(ids[1], sourceId)
        assertEquals("Agent-2-0", engine.item!!.headers["User-Agent"])
        assertEquals("UNKNOWN_REF", call("player.open", JSONObject().put("ref", "other-document")).getString("error"))
        val opened = engine.item
        val foreign = WebApi(repo, player)
        val foreignRef = JSONObject(foreign.reply(request("catalog.list"))!!).getJSONObject("value")
            .getJSONArray("items").getJSONObject(0).getString("ref")
        assertEquals("UNKNOWN_REF", call("player.open", JSONObject().put("ref", foreignRef)).getString("error"))
        repo.updateSource(ids[1], "Updated", "U", Source.M3u("https://changed/SENTINEL"))
        assertEquals("UNKNOWN_REF", call("player.open", JSONObject().put("ref", row.getString("ref"))).getString("error"))
        assertSame(opened, engine.item)
    }

    @Test fun epgWindowIsBoundedAndUsesAnIssuedRef() = runBlocking {
        val ref = call("catalog.list").getJSONObject("value").getJSONArray("items").getJSONObject(0).getString("ref")
        val args = JSONObject().put("ref", ref).put("fromMs", 1000).put("toMs", 2000)
        assertEquals(0, call("epg.window", args).getJSONArray("value").length())
        for (boundary in listOf("fromMs", "toMs")) {
            for (invalid in listOf("1000", true, 1.5, JSONObject.NULL)) {
                val bad = JSONObject(args.toString()).put(boundary, invalid)
                assertEquals("INVALID", call("epg.window", bad).getString("error"))
            }
        }
        assertEquals("INVALID", call("epg.window", JSONObject().put("ref", ref).put("toMs", 1000)).getString("error"))
        assertEquals("INVALID", call("epg.window", JSONObject().put("ref", ref).put("fromMs", 1000)).getString("error"))
        assertEquals("INVALID", call("epg.window", args.put("toMs", 1000)).getString("error"))
        assertEquals("INVALID", call("epg.window", args.put("toMs", 86_401_001)).getString("error"))
        assertEquals("UNKNOWN_REF", call("epg.window", args.put("ref", "missing")).getString("error"))
    }

    @Test fun libraryScriptIsServedByTheActualHostAllowlist() {
        assumeTrue(BuildConfig.ENABLE_WEB_UI)
        Robolectric.buildActivity(DesignActivity::class.java).create().use { host ->
            val web = DesignActivity::class.java.getDeclaredField("web").apply { isAccessible = true }.get(host.get()) as WebView
            val client = requireNotNull(shadowOf(web).webViewClient)
            fun fetch(url: String, verb: String = "GET") = client.shouldInterceptRequest(web, object : WebResourceRequest {
                override fun getUrl() = Uri.parse(url)
                override fun isForMainFrame() = false
                override fun isRedirect() = false
                override fun hasGesture() = false
                override fun getMethod() = verb
                override fun getRequestHeaders() = emptyMap<String, String>()
            })!!
            val origin = "https://appassets.androidplatform.net"
            val served = fetch("$origin/api/library.js?v=synthetic")
            assertEquals(200, served.statusCode)
            assertEquals("application/javascript", served.mimeType)
            val expected = host.get().assets.open("api/library.js").bufferedReader().use { it.readText() }
            assertEquals(expected, served.data.bufferedReader().use { it.readText() })
            assertTrue(expected.contains("FervoLibrary"))
            for (url in listOf("$origin/api/unlisted.js", "$origin/api/%6cibrary.js", "$origin/../api/library.js",
                "https://foreign.invalid/api/library.js", "http://appassets.androidplatform.net/api/library.js")) {
                assertEquals(403, fetch(url).statusCode)
            }
            assertEquals(403, fetch("$origin/api/library.js", "POST").statusCode)
        }
    }

    @Test fun libraryPagesFilterAndTwoEpisodePositionsKeepStablePrivateRefs() = runBlocking {
        suspend fun importLibrary() = withContext(Dispatchers.IO) {
            for (id in ids) LibraryStore(db).import(id, id) { sink ->
                sink.item(VodEntry(VodKind.MOVIE, "$id|movie", "Film", "Drama", url = "https://stream/SENTINEL-film"))
                for (number in 1..2) sink.m3u(Channel("Series S02E0$number", "https://stream/SENTINEL-$number", "Shows",
                    key = "$id|episode-$number"), VodKind.SERIES)
            }
        }
        importLibrary()
        val first = call("catalog.list", JSONObject().put("kind", "movie").put("limit", 1)).getJSONObject("value")
        val movie = first.getJSONArray("items").getJSONObject(0)
        assertEquals(1, first.getInt("nextOffset"))
        val second = call("catalog.list", JSONObject().put("kind", "movie").put("offset", 1)).getJSONObject("value")
        assertNotEquals(movie.getString("ref"), second.getJSONArray("items").getJSONObject(0).getString("ref"))
        val category = call("catalog.categories", JSONObject().put("kind", "movie").put("sourceId", ids[0]))
            .getJSONObject("value").getJSONArray("items").getJSONObject(0)
        val filtered = call("catalog.list", JSONObject().put("kind", "movie").put("categoryRef", category.getString("ref")))
            .getJSONObject("value").getJSONArray("items")
        assertEquals(1, filtered.length())
        assertEquals(ids[0], filtered.getJSONObject(0).getString("sourceId"))
        val series = call("catalog.list", JSONObject().put("kind", "series").put("sourceId", ids[0]))
            .getJSONObject("value").getJSONArray("items").getJSONObject(0).getString("ref")
        episodeQueries.clear()
        val episodePage = call("catalog.episodes", JSONObject().put("ref", series).put("limit", 1)).getJSONObject("value")
        assertEquals(1, episodeQueries.size)
        assertTrue(episodeQueries.single().contains("LIMIT ? OFFSET ?"))
        val ep1 = episodePage.getJSONArray("items").getJSONObject(0).getString("ref")
        val ep2 = call("catalog.episodes", JSONObject().put("ref", series).put("offset", 1)).getJSONObject("value")
            .getJSONArray("items").getJSONObject(0).getString("ref")
        assertNotEquals(ep1, ep2)
        for ((ref, position) in listOf(ep1 to 20000L, ep2 to 60000L)) {
            val saved = call("position.set", JSONObject().put("ref", ref).put("positionMs", position).put("durationMs", 600000))
                .getJSONObject("value")
            assertEquals(position, saved.getLong("positionMs"))
        }
        call("player.open", JSONObject().put("ref", ep2))
        assertEquals(60000L, engine.item!!.start)
        assertFalse(engine.item!!.live)
        assertEquals(PlaybackContent.SERIES, engine.item!!.content)
        importLibrary()
        assertEquals(movie.getString("ref"), call("catalog.list", JSONObject().put("kind", "movie"))
            .getJSONObject("value").getJSONArray("items").getJSONObject(0).getString("ref"))
        assertEquals(20000L, call("position.get", JSONObject().put("ref", ep1)).getJSONObject("value").getLong("positionMs"))
        assertEquals("INVALID", call("position.set", JSONObject().put("ref", ep2).put("positionMs", 1.5).put("durationMs", 600000)).getString("error"))
        assertFalse((first.toString() + second + episodePage).contains("SENTINEL"))
        assertEquals("UNKNOWN_REF", call("position.get", JSONObject().put("ref", "https://SENTINEL")).getString("error"))
    }

    @Test fun libraryRefsKeepDuplicateOccurrencesAndSurviveLargePagesWithoutLeakingFallbackTitles() = runBlocking {
        val id = ids[0]
        suspend fun seed(first: Boolean = true) = withContext(Dispatchers.IO) {
            LibraryStore(db).import(id, id) { sink ->
                if (first) sink.item(VodEntry(VodKind.MOVIE, "$id|movie|77", "First", "Drama", url = "https://stream/SENTINEL-first"))
                sink.item(VodEntry(VodKind.MOVIE, "$id|movie|77", "Second", "Drama", url = "https://stream/SENTINEL-second"))
                sink.m3u(Channel("TOKEN-SECRET.mp4", "https://stream/TOKEN-SECRET.mp4?token=SECRET", "Drama", key = "$id|nameless"), VodKind.MOVIE)
                sink.m3u(Channel("", "https://stream/SECRET-empty", "Drama", key = "$id|blank"), VodKind.MOVIE)
                repeat(2050) { number -> sink.item(VodEntry(VodKind.MOVIE, "$id|film-$number", "Film $number", "Drama", url = "https://stream/SENTINEL-$number")) }
            }
        }
        seed()
        fun args(offset: Int, limit: Int = 100) = JSONObject().put("kind", "movie").put("sourceId", id).put("offset", offset).put("limit", limit)
        val first = call("catalog.list", args(0, 4)).getJSONObject("value").getJSONArray("items")
        val refs = (0..1).map { first.getJSONObject(it).getString("ref") }
        val (sql, argsForPlan) = vodQueries.last()
        val plan = db.query(androidx.sqlite.db.SimpleSQLiteQuery("EXPLAIN QUERY PLAN $sql", argsForPlan.toTypedArray())).use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.getString(3)) }
        }
        assertTrue(plan.any { it.contains("previous") && it.contains("index_vod_libraryId_ckey") })
        assertNotEquals(refs[0], refs[1])
        assertEquals("First", first.getJSONObject(0).getString("title"))
        assertEquals("Second", first.getJSONObject(1).getString("title"))
        assertEquals("Без названия", first.getJSONObject(2).getString("title"))
        assertEquals("Без названия", first.getJSONObject(3).getString("title"))
        assertFalse(first.toString().contains("SECRET"))
        for (offset in 0 until 2054 step 100) call("catalog.list", args(offset)).getJSONObject("value")
        for ((ref, suffix) in refs.zip(listOf("first", "second"))) {
            assertTrue(call("player.open", JSONObject().put("ref", ref)).has("value"))
            assertEquals("https://stream/SENTINEL-$suffix", engine.item!!.url)
        }
        seed()
        val imported = call("catalog.list", args(0, 2)).getJSONObject("value").getJSONArray("items")
        assertEquals(refs, (0..1).map { imported.getJSONObject(it).getString("ref") })
        seed(first = false)
        val playing = engine.item
        assertEquals("UNKNOWN_REF", call("player.open", JSONObject().put("ref", refs[0])).getString("error"))
        assertSame(playing, engine.item)
        val remaining = call("catalog.list", args(0, 1)).getJSONObject("value").getJSONArray("items").getJSONObject(0)
        assertEquals("Second", remaining.getString("title"))
        assertNotEquals(refs[0], remaining.getString("ref"))
        // A saved M3U snapshot keeps its provenance even after changing the connection type.
        repo.updateSource(id, "Synthetic account", "X", Source.Xtream("https://synthetic.invalid", "SYNTH-USER", "SYNTH-PASS"))
        val cached = call("catalog.list", args(0, 4)).getJSONObject("value").getJSONArray("items")
        assertEquals("Без названия", cached.getJSONObject(1).getString("title"))
        assertEquals("Без названия", cached.getJSONObject(2).getString("title"))
        assertFalse(cached.toString().contains("SECRET"))
    }

    @Test fun aUniqueXtreamMovieRefKeepsSavingProgressAfterProviderRename() = runBlocking {
        val id = ids[0]
        val key = "$id|https://synthetic.invalid|u|movie|77"
        suspend fun seed(name: String) = withContext(Dispatchers.IO) {
            LibraryStore(db).import(id, id) { it.item(VodEntry(VodKind.MOVIE, key, name, "Films", url = "https://synthetic.invalid/movie/77.mp4")) }
        }
        suspend fun row() = call("catalog.list", JSONObject().put("kind", "movie").put("sourceId", id))
            .getJSONObject("value").getJSONArray("items").getJSONObject(0)
        seed("Before")
        val ref = row().getString("ref")
        call("player.open", JSONObject().put("ref", ref))
        api.saveLibraryPlayback(ref, 20000, 600000)
        seed("After")
        assertEquals("After", row().getString("title"))
        assertEquals(ref, row().getString("ref"))
        api.saveLibraryPlayback(ref, 40000, 600000)
        assertEquals(40000L, repo.watch(key)!!.position)
        assertEquals(40000L, call("position.get", JSONObject().put("ref", ref)).getJSONObject("value").getLong("positionMs"))
    }

    @Test fun anOpenUniqueRefKeepsSavingWhenAnotherFilmWithThatIdAppears() = runBlocking {
        val id = ids[0]
        val key = "$id|https://synthetic.invalid|u|movie|77"
        suspend fun seed(duplicate: Boolean, first: Boolean = true) = withContext(Dispatchers.IO) {
            LibraryStore(db).import(id, id) { sink ->
                if (first) sink.item(VodEntry(VodKind.MOVIE, key, "Original", "Films", url = "https://synthetic.invalid/77.mp4"))
                if (duplicate) sink.item(VodEntry(VodKind.MOVIE, key, "Other", "Films", url = "https://synthetic.invalid/other.mp4"))
            }
        }
        suspend fun rows() = call("catalog.list", JSONObject().put("kind", "movie").put("sourceId", id))
            .getJSONObject("value").getJSONArray("items")
        seed(false)
        val ref = rows().getJSONObject(0).getString("ref")
        call("player.open", JSONObject().put("ref", ref))
        api.saveLibraryPlayback(ref, 20000, 600000)
        seed(true)
        api.saveLibraryPlayback(ref, 40000, 600000)
        assertEquals(40000L, repo.watch(key)!!.position)
        assertTrue(call("player.open", JSONObject().put("ref", ref)).has("value"))
        assertEquals("https://synthetic.invalid/77.mp4", engine.item!!.url)
        seed(true, first = false)
        val playing = engine.item
        assertEquals("UNKNOWN_REF", call("player.open", JSONObject().put("ref", ref)).getString("error"))
        assertSame(playing, engine.item)
        val remaining = rows().getJSONObject(0).getString("ref")
        assertNotEquals(ref, remaining)
        assertTrue(call("player.open", JSONObject().put("ref", remaining)).has("value"))
        assertEquals("https://synthetic.invalid/other.mp4", engine.item!!.url)
    }

    @Test fun listingDuplicatesBindsTheEarlierUniqueRefBeforeEitherPlayerUsesIt() = runBlocking {
        val id = ids[0]
        val key = "$id|https://synthetic.invalid|u|movie|77"
        suspend fun seed(first: Boolean, second: Boolean, name: String = "First") = withContext(Dispatchers.IO) {
            LibraryStore(db).import(id, id) { sink ->
                if (first) sink.item(VodEntry(VodKind.MOVIE, key, name, "Films", url = "https://synthetic.invalid/first.mp4"))
                if (second) sink.item(VodEntry(VodKind.MOVIE, key, "Second", "Films", url = "https://synthetic.invalid/second.mp4"))
            }
        }
        suspend fun rows() = call("catalog.list", JSONObject().put("kind", "movie").put("sourceId", id))
            .getJSONObject("value").getJSONArray("items")
        for (rename in listOf(false, true)) {
            api = WebApi(repo, player)
            seed(true, false)
            val first = rows().getJSONObject(0).getString("ref")
            call("player.open", JSONObject().put("ref", first))
            seed(true, true, if (rename) "Renamed" else "First")
            val duplicates = rows()
            if (!rename) assertEquals(first, duplicates.getJSONObject(0).getString("ref"))
            val second = duplicates.getJSONObject(1).getString("ref")
            assertNotEquals(first, second)
            seed(false, true) // No resolve or playback-save between listing duplicates and removing the first.
            val playing = engine.item
            assertEquals("UNKNOWN_REF", call("player.open", JSONObject().put("ref", first)).getString("error"))
            assertSame(playing, engine.item)
            assertNotEquals(first, rows().getJSONObject(0).getString("ref"))
            assertEquals("UNKNOWN_REF", call("position.get", JSONObject().put("ref", first)).getString("error"))
        }
    }

    @Test fun confirmingOneRemainingFilmAllowsItsOldDuplicateRefToKeepSavingAfterRename() = runBlocking {
        val id = ids[0]
        val key = "$id|https://synthetic.invalid|u|movie|77"
        suspend fun seed(duplicate: Boolean, name: String = "Original") = withContext(Dispatchers.IO) {
            LibraryStore(db).import(id, id) { sink ->
                sink.item(VodEntry(VodKind.MOVIE, key, name, "Films", url = "https://synthetic.invalid/original.mp4"))
                if (duplicate) sink.item(VodEntry(VodKind.MOVIE, key, "Other", "Films", url = "https://synthetic.invalid/other.mp4"))
            }
        }
        suspend fun row() = call("catalog.list", JSONObject().put("kind", "movie").put("sourceId", id))
            .getJSONObject("value").getJSONArray("items").getJSONObject(0)
        seed(true)
        val ref = row().getString("ref")
        call("player.open", JSONObject().put("ref", ref))
        api.saveLibraryPlayback(ref, 20000, 600000)
        seed(false)
        assertEquals(ref, row().getString("ref")) // Same name/URL confirms the unique record before relaxing the guard.
        seed(false, "Renamed")
        api.saveLibraryPlayback(ref, 40000, 600000)
        assertEquals(40000L, repo.watch(key)!!.position)
        assertEquals(ref, row().getString("ref"))
        assertEquals("Renamed", row().getString("title"))
        assertEquals(40000L, call("position.get", JSONObject().put("ref", ref)).getJSONObject("value").getLong("positionMs"))
    }

    @Test fun aFilteredOrPagedSecondDuplicateRestrictsEveryEarlierRefOfThatId() = runBlocking {
        val id = ids[0]
        val key = "$id|https://synthetic.invalid|u|movie|77"
        suspend fun seed(first: Boolean, second: Boolean) = withContext(Dispatchers.IO) {
            LibraryStore(db).import(id, id) { sink ->
                if (first) sink.item(VodEntry(VodKind.MOVIE, key, "First", "Films", url = "https://synthetic.invalid/first.mp4"))
                if (second) sink.item(VodEntry(VodKind.MOVIE, key, "Second", "Films", url = "https://synthetic.invalid/second.mp4"))
            }
        }
        withContext(Dispatchers.IO) {
            LibraryStore(db).import(ids[1], ids[1]) { it.item(VodEntry(VodKind.MOVIE, key, "First", "Films", url = "https://synthetic.invalid/first.mp4")) }
        }
        suspend fun rows(args: JSONObject = JSONObject()) = call("catalog.list", args.put("kind", "movie").put("sourceId", id))
            .getJSONObject("value").getJSONArray("items")
        for (page in listOf(JSONObject().put("query", "Second"), JSONObject().put("offset", 1).put("limit", 1))) {
            api = WebApi(repo, player)
            seed(true, false)
            val first = rows().getJSONObject(0).getString("ref")
            call("player.open", JSONObject().put("ref", first))
            seed(true, true)
            val onlySecond = rows(page)
            assertEquals(1, onlySecond.length())
            assertEquals("Second", onlySecond.getJSONObject(0).getString("title"))
            seed(false, true)
            val playing = engine.item
            assertEquals("UNKNOWN_REF", call("player.open", JSONObject().put("ref", first)).getString("error"))
            assertSame(playing, engine.item)
            assertEquals("UNKNOWN_REF", call("position.get", JSONObject().put("ref", first)).getString("error"))
            assertNotEquals(first, rows().getJSONObject(0).getString("ref"))
        }
    }

    @Test fun aShiftedSecondDuplicateKeepsItsRefAndPlaybackProgressWithOrWithoutCatalogueRefresh() = runBlocking {
        val id = ids[0]
        val key = "$id|https://synthetic.invalid|u|movie|77"
        suspend fun seed(first: Boolean, name: String = "Second") = withContext(Dispatchers.IO) {
            LibraryStore(db).import(id, id) { sink ->
                if (first) sink.item(VodEntry(VodKind.MOVIE, key, "First", "Films", url = "https://synthetic.invalid/first.mp4"))
                sink.item(VodEntry(VodKind.MOVIE, key, name, "Films", url = "https://synthetic.invalid/second.mp4"))
            }
        }
        suspend fun rows() = call("catalog.list", JSONObject().put("kind", "movie").put("sourceId", id))
            .getJSONObject("value").getJSONArray("items")
        for (refresh in listOf(false, true)) {
            api = WebApi(repo, player)
            seed(true)
            val second = rows().getJSONObject(1).getString("ref")
            call("player.open", JSONObject().put("ref", second))
            assertEquals("https://synthetic.invalid/second.mp4", engine.item!!.url)
            api.saveLibraryPlayback(second, 20000, 600000)
            seed(false)
            if (refresh) assertEquals(second, rows().getJSONObject(0).getString("ref"))
            api.saveLibraryPlayback(second, 40000, 600000)
            assertEquals(40000L, repo.watch(key)!!.position)
            assertEquals(second, rows().getJSONObject(0).getString("ref"))
            seed(false, "Renamed second")
            api.saveLibraryPlayback(second, 60000, 600000)
            assertEquals(60000L, repo.watch(key)!!.position)
            assertEquals(60000L, call("position.get", JSONObject().put("ref", second)).getJSONObject("value").getLong("positionMs"))
            assertTrue(call("player.open", JSONObject().put("ref", second)).has("value"))
            assertEquals("https://synthetic.invalid/second.mp4", engine.item!!.url)
            assertEquals(60000L, engine.item!!.start)
        }
    }

    @Test fun identicalMovieFingerprintsInTwoCategoriesHaveDistinctStableRefsInEitherReadOrder() = runBlocking {
        val id = ids[0]
        val key = "$id|https://synthetic.invalid|u|movie|77"
        withContext(Dispatchers.IO) {
            LibraryStore(db).import(id, id) { sink ->
                for (category in listOf("Shelf A", "Shelf B")) sink.item(VodEntry(VodKind.MOVIE, key, "Same film", category,
                    url = "https://synthetic.invalid/movie/77.mp4"))
            }
        }
        fun args() = JSONObject().put("kind", "movie").put("sourceId", id)
        for (order in listOf(listOf("Shelf A", "Shelf B"), listOf("Shelf B", "Shelf A"))) {
            api = WebApi(repo, player)
            val categories = call("catalog.categories", args()).getJSONObject("value").getJSONArray("items")
            val categoryRefs = (0 until categories.length()).associate {
                val row = categories.getJSONObject(it)
                row.getString("title") to row.getString("ref")
            }
            val refs = mutableMapOf<String, String>()
            for (category in order) {
                val rows = call("catalog.list", args().put("categoryRef", categoryRefs.getValue(category)))
                    .getJSONObject("value").getJSONArray("items")
                assertEquals(1, rows.length())
                val row = rows.getJSONObject(0)
                assertEquals("Same film", row.getString("title"))
                assertEquals(category, row.getString("category"))
                refs[category] = row.getString("ref")
            }
            assertNotEquals(refs.getValue("Shelf A"), refs.getValue("Shelf B"))
            repeat(2) {
                val rows = call("catalog.list", args()).getJSONObject("value").getJSONArray("items")
                assertEquals(2, rows.length())
                for ((i, category) in listOf("Shelf A", "Shelf B").withIndex()) {
                    assertEquals(category, rows.getJSONObject(i).getString("category"))
                    assertEquals(refs.getValue(category), rows.getJSONObject(i).getString("ref"))
                }
            }
        }
    }

    @Test fun seriesCardProvenanceSurvivesNeighbourOrderAndEvictedEpisodesAndKeepsGroupNames() = runBlocking {
        val id = ids[0]
        val playlist = """#EXTM3U
#EXTINF:-1 group-title="Shows",
https://synthetic.invalid/series/TOKEN-SYNTH.S01E02.mp4
#EXTINF:-1 group-title="Shows",TOKEN-SYNTH S01E01 Safe episode
https://synthetic.invalid/series/101.mp4
#EXTINF:-1 group-title="Sherlock",
https://synthetic.invalid/series/S01E01.mp4
"""
        withContext(Dispatchers.IO) {
            LibraryStore(db).import(id, id) { sink -> parseM3u(playlist).forEach { sink.m3u(it, VodKind.SERIES) } }
        }
        suspend fun titles(): List<String> {
            val result = call("catalog.list", JSONObject().put("kind", "series").put("sourceId", id)).getJSONObject("value")
            assertFalse(result.toString().contains("TOKEN-SYNTH"))
            val rows = result.getJSONArray("items")
            return (0 until rows.length()).map { rows.getJSONObject(it).getString("title") }
        }
        assertEquals(listOf("Без названия", "Sherlock"), titles())
        assertTrue(episodeQueries.isEmpty())
        repo.updateSource(id, "Synthetic", "X", Source.Xtream("https://synthetic.invalid", "u", "SYNTH-ONE"))
        repo.updateSource(id, "Synthetic", "X", Source.Xtream("https://synthetic.invalid", "u", "SYNTH-TWO"))
        assertEquals(listOf("Без названия", "Sherlock"), titles())
        db.query("SELECT COUNT(*) FROM episode", emptyArray()).use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
        // Pre-provenance snapshots cannot prove their old caption after cache eviction.
        withContext(Dispatchers.IO) { db.openHelper.writableDatabase.execSQL("UPDATE vod SET nameSafe = NULL") }
        assertEquals(listOf("Без названия", "Без названия"), titles())
        val legacy = repo.vodPage(app.iptvplayer.core.db.VodFilter(id, VodKind.SERIES), 0, 10).last()
        repo.renameVod(legacy.key, "My show")
        assertEquals(listOf("Без названия", "My show"), titles())
    }

    @Test fun savedM3uSeriesFallbackDoesNotExposeTheEpisodeUrlToken() = runBlocking {
        val id = ids[0]
        withContext(Dispatchers.IO) {
            LibraryStore(db).import(id, id) { sink ->
                for ((i, token) in listOf("SERIES_SYNTH_TOKEN", "TOKEN-SYNTH.S01E01.mp4").withIndex()) {
                    sink.m3u(Channel(token, "https://synthetic.invalid/series/$token", "Shows", key = "$id|episode$i"), VodKind.SERIES)
                }
            }
        }
        suspend fun check() {
            val result = call("catalog.list", JSONObject().put("kind", "series").put("sourceId", id)).getJSONObject("value")
            val items = result.getJSONArray("items")
            assertEquals(2, items.length())
            for (i in 0 until items.length()) assertEquals("Без названия", items.getJSONObject(i).getString("title"))
            assertFalse(result.toString().contains("SERIES_SYNTH_TOKEN"))
            assertFalse(result.toString().contains("TOKEN-SYNTH"))
            assertTrue(episodeQueries.isEmpty()) // Card provenance never reads the episode cache.
        }
        check()
        repo.updateSource(id, "Synthetic", "X", Source.Xtream("https://synthetic.invalid", "SYNTH-USER", "SYNTH-PASS"))
        check()
    }

    @Test fun savedXtreamVersionsMigrateThePreviouslyPlayableStreamProgressAndKeepSeparateRefs() = runBlocking {
        val id = ids[0]
        val series = "$id|series|9"
        val legacy = "$series|1|1"
        val entries = (101..102).map { number -> EpisodeEntry(legacy, series, 1, 1, "Version $number", "Version $number", "https://synthetic.invalid/series/u/p/$number.mp4") }
        withContext(Dispatchers.IO) {
            val store = LibraryStore(db)
            store.import(id, id) { it.item(VodEntry(VodKind.SERIES, series, "Show", "Shows")) }
            store.storeEpisodes(id, series, entries)
            db.libraryUser().putWatch(listOf(Watch(legacy, VodKind.SERIES, seriesKey = series, season = 1, episode = 1,
                title = "Show", position = 20000, duration = 600000, watchedAt = 1234, sourceId = id)))
        }
        val ref = call("catalog.list", JSONObject().put("kind", "series").put("sourceId", id)).getJSONObject("value").getJSONArray("items").getJSONObject(0).getString("ref")
        suspend fun rows() = call("catalog.episodes", JSONObject().put("ref", ref)).getJSONObject("value").getJSONArray("items")
        val initial = rows()
        val refs = (0..1).map { initial.getJSONObject(it).getString("ref") }
        assertNotEquals(refs[0], refs[1])
        assertEquals(20000L, initial.getJSONObject(0).getJSONObject("progress").getLong("positionMs"))
        assertEquals(0L, initial.getJSONObject(1).getJSONObject("progress").getLong("positionMs"))
        assertEquals(1234L, repo.watch("$series|id|101")!!.watchedAt)
        assertNull(repo.episode(id, legacy)) // Two current versions cannot inherit an ambiguous old selection.
        call("player.open", JSONObject().put("ref", refs[1]))
        assertEquals(entries[1].url, engine.item!!.url)
        call("position.set", JSONObject().put("ref", refs[1]).put("positionMs", 60000).put("durationMs", 600000))
        withContext(Dispatchers.IO) { LibraryStore(db).storeEpisodes(id, series, entries.mapIndexed { i, entry -> entry.copy(key = "$series|id|${101+i}", legacyKey = legacy) }.reversed()) }
        assertEquals(refs.reversed(), (0..1).map { rows().getJSONObject(it).getString("ref") })
        assertEquals(20000L, call("position.get", JSONObject().put("ref", refs[0])).getJSONObject("value").getLong("positionMs"))
        assertEquals(60000L, call("position.get", JSONObject().put("ref", refs[1])).getJSONObject("value").getLong("positionMs"))
    }

    @Test fun nativeSeekValidatesMillisecondsAndUnchangedSnapshotsDoNotRewriteHistory() = runBlocking {
        val saved = mutableListOf<Triple<String, Long, Long>>()
        val adapter = LivePlayer(player, {}, libraryItem = { ref -> PlayItem("https://synthetic", live = ref == "live", key = ref) },
            savePosition = { ref, position, duration -> saved += Triple(ref, position, duration) })
        api = WebApi(repo, player, extensions = adapter::operations)
        assertTrue(call("capabilities").getJSONObject("value").getJSONObject("operations").getBoolean("player.seek"))
        call("player.open", JSONObject().put("ref", "film"))
        engine.duration = 600000
        engine.position = 20000
        call("player.state")
        call("player.setPaused", JSONObject().put("paused", true))
        call("player.state")
        assertEquals(listOf(Triple("film", 20000L, 600000L)), saved)
        for (value in listOf(-1, 1.5, "1000", JSONObject.NULL, 9_007_199_254_740_992L)) {
            assertEquals("INVALID", call("player.seek", JSONObject().put("positionMs", value)).getString("error"))
        }
        assertEquals("INVALID", call("player.seek").getString("error"))
        val seek = call("player.seek", JSONObject().put("positionMs", 40000)).getJSONObject("value")
        assertEquals(40000L, seek.getLong("positionMs"))
        call("player.state")
        call("player.state")
        assertEquals(2, saved.size)
        engine.duration++
        call("player.state")
        call("player.close")
        assertEquals(3, saved.size)
        assertEquals("UNAVAILABLE", call("player.seek", JSONObject().put("positionMs", 1)).getString("error"))
        call("player.open", JSONObject().put("ref", "film"))
        engine.duration = 0
        assertFalse(call("player.state").getJSONObject("value").getBoolean("seekable"))
        assertEquals("UNSUPPORTED", call("player.seek", JSONObject().put("positionMs", 1000)).getString("error"))
        engine.duration = 600000
        val writesBeforeUnknownPosition = saved.size
        engine.position = -1
        call("player.state")
        assertEquals(writesBeforeUnknownPosition, saved.size)
        assertEquals("UNSUPPORTED", call("player.seek", JSONObject().put("positionMs", 1000)).getString("error"))
        engine.position = 0
        assertTrue(call("player.state").getJSONObject("value").getBoolean("seekable"))
        assertEquals(600000L, call("player.seek", JSONObject().put("positionMs", 700000)).getJSONObject("value").getLong("positionMs"))
        call("player.open", JSONObject().put("ref", "live"))
        assertFalse(call("player.state").getJSONObject("value").getBoolean("seekable"))
        assertEquals("UNSUPPORTED", call("player.seek", JSONObject().put("positionMs", 1000)).getString("error"))
    }

    @Test fun versionUnsupportedAndUnknownRefsAreExplicitAndSanitized() = runBlocking {
        assertEquals("VERSION", JSONObject(api.reply(request("hello", v = 0))!!).getString("error"))
        assertEquals("INVALID", call("catalog.episodes").getString("error"))
        assertEquals(0, call("catalog.list", JSONObject().put("kind", "movie")).getJSONObject("value").getJSONArray("items").length())
        assertEquals("UNSUPPORTED", call("unknown").getString("error"))
        assertEquals("UNKNOWN_REF", call("player.open", JSONObject().put("ref", "https://SENTINEL")).getString("error"))
        assertNull(api.reply("{}"))
        assertNull(api.reply("x".repeat(8193)))
        val flags = call("capabilities").getJSONObject("value").getJSONObject("operations")
        assertTrue(flags.getBoolean("player.open"))
        assertFalse(flags.getBoolean("player.tracks"))
        val noPlayer = WebApi(repo)
        val hello = JSONObject(noPlayer.reply(request("hello"))!!).getJSONObject("value")
        assertFalse(hello.getJSONObject("operations").getBoolean("player.open"))
        val ref = call("catalog.list").getJSONObject("value").getJSONArray("items").getJSONObject(0).getString("ref")
        val sourceId = call("catalog.list").getJSONObject("value").getJSONArray("items").getJSONObject(0).getString("sourceId")
        repo.updateSource(sourceId, "Updated", "U", Source.M3u("https://changed/SENTINEL"))
        assertEquals("UNKNOWN_REF", call("player.open", JSONObject().put("ref", ref)).getString("error"))
    }

    @Test fun cancellationInterruptsActiveAndQueuedRequestsAndReleasesQueue() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        var queuedRan = false
        api = WebApi(repo, extensions = { mapOf(
            "settings.set" to { entered.complete(Unit); awaitCancellation() },
            "settings.get" to { queuedRan = true; JSONObject() },
        ) })
        val active = async { api.reply(request("settings.set", id = "100")) }
        entered.await()
        val queued = async(start = CoroutineStart.UNDISPATCHED) { api.reply(request("settings.get", id = "101")) }
        for (target in listOf(100, 101)) {
            assertEquals("INVALID", call("request.cancel", JSONObject().put("id", target)).getString("error"))
        }
        assertFalse(active.isCompleted)
        assertFalse(queued.isCompleted)
        val cancel = call("request.cancel", JSONObject().put("id", "101"))
        assertTrue(cancel.getJSONObject("value").getBoolean("cancelled"))
        assertEquals("CANCELLED", JSONObject(queued.await()!!).getString("error"))
        assertFalse(queuedRan)
        call("request.cancel", JSONObject().put("id", "100"))
        assertEquals("CANCELLED", JSONObject(active.await()!!).getString("error"))
        assertFalse(call("request.cancel", JSONObject().put("id", "100")).getJSONObject("value").getBoolean("cancelled"))
        assertTrue(call("source.list").has("value"))
    }

    private class RecordingEngine : PlaybackEngine {
        var item: PlayItem? = null
        override val state = MutableStateFlow(PlaybackState())
        override var position = 0L
        override var duration = 0L
        override fun play(item: PlayItem) { this.item = item; position = item.start }
        override fun retry() = Unit
        override fun pause() = Unit
        override fun resume() = Unit
        override fun setMuted(muted: Boolean) = Unit
        override fun seekTo(ms: Long) { position = ms }
        override fun stop() = Unit
        override fun setVideoView(view: View?) = Unit
        override fun release() = Unit
    }
}
