package app.iptvplayer

import android.content.Context
import app.iptvplayer.core.Repository
import app.iptvplayer.core.db.AppDb
import app.iptvplayer.core.db.EpgStore
import app.iptvplayer.core.db.LibraryStore
import app.iptvplayer.core.db.PlaylistStore
import app.iptvplayer.core.model.*
import kotlinx.coroutines.runBlocking
import java.io.Closeable
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.util.Collections
import kotlin.concurrent.thread

/** Same names, numbers and live URL, with distinct registry IDs and request headers. No real accounts/media. */
internal class SourceFixtures private constructor(val repo: Repository, val a: SourceEntry, val b: SourceEntry, val server: Server) {
    fun channel(id: String) = "$id|live|1"
    fun movie(id: String) = "$id|movie|1"
    fun series(id: String) = "$id|series|1"
    fun episode(id: String) = "$id|series|1|1|1"

    companion object {
        fun <T> withFixture(context: Context, db: AppDb, block: (SourceFixtures) -> T): T {
            requireUiTestPackage(context.packageName)
            val files = listOf("sources.json", "sources.json.bak").map { File(context.filesDir, it) }
            val saved = files.associateWith { it.takeIf(File::exists)?.readBytes() }
            files.forEach { it.delete() }
            try {
                Server().use { server ->
                    return UiFixtures.withFixture(context, server.url, db) {
                        files.forEach { it.delete() }
                        check(context.getSharedPreferences("iptv", Context.MODE_PRIVATE).edit().clear().commit())
                        db.clearAllTables()
                        val repo = Repository(context, db)
                        val fixture = runBlocking {
                            val a = repo.addSource("Provider A", "A", Source.M3u("${server.url}/list.m3u", "Agent A", "https://a.invalid/"))
                            val b = repo.addSource("Provider B", "B", Source.Xtream(server.url, "fixture", "synthetic", userAgent = "Agent B", referer = "https://b.invalid/"))
                            SourceFixtures(repo, a, b, server).also { fixture ->
                                val now = System.currentTimeMillis()
                                val format = java.text.SimpleDateFormat("yyyyMMddHHmmss Z", java.util.Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }
                                val guide = EpgStore(db)
                                val guideSource = guide.addSource("${server.url}/guide.xml")
                                val xml = """<tv><channel id="fixture"><display-name>Shared channel</display-name></channel><programme start="${format.format(java.util.Date(now - 60_000))}" stop="${format.format(java.util.Date(now + 7_200_000))}" channel="fixture"><title>Shared programme</title></programme></tv>"""
                                guide.import(guideSource.id, xml.byteInputStream(), 2, now)
                                for (entry in listOf(a, b)) {
                                    val id = entry.id
                                    val label = entry.label
                                    PlaylistStore(db).import(id, userKey = id, epgIndex = guide.index()) {
                                        it.channel(Channel("Shared channel", "${server.url}/shared-stream", "Shared category", key = fixture.channel(id), number = 1, tvgId = "fixture",
                                            userAgent = "Agent $label", referer = "https://${label.lowercase()}.invalid/"))
                                    }
                                    LibraryStore(db).apply {
                                        import(id, id) {
                                            it.item(VodEntry(VodKind.MOVIE, fixture.movie(id), "Shared movie", "Shared category", url = "${server.url}/movie-$label.mp4"))
                                            it.item(VodEntry(VodKind.SERIES, fixture.series(id), "Shared series", "Shared category"))
                                        }
                                        storeEpisodes(id, fixture.series(id), listOf(EpisodeEntry(fixture.episode(id), fixture.series(id), 1, 1, "Shared episode", "Pilot", "${server.url}/episode-$label.mp4")))
                                    }
                                    repo.setFavorite(repo.channel(id, fixture.channel(id))!!.channel, true)
                                    repo.setVodFavorite(fixture.movie(id), true)
                                    repo.setVodFavorite(fixture.series(id), true)
                                    repo.watched(fixture.channel(id))
                                    repo.savePosition(repo.vodItem(id, VodKind.MOVIE, fixture.movie(id))!!, 30_000, 120_000)
                                }
                                repo.selectSources(SourceScope.All)
                                repo.settings = repo.settings.copy(homeVisible = true, homePreview = false, autoLogos = false,
                                    preview = false, rememberLive = false, playlistRefresh = PlaylistRefresh.MANUAL, autoNext = false)
                            }
                        }
                        @Suppress("DEPRECATION")
                        val version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }.getOrDefault("")
                        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putString("seenVersion", version).commit()
                        block(fixture)
                    }
                }
            } finally {
                saved.forEach { (file, bytes) -> if (bytes == null) file.delete() else file.writeBytes(bytes) }
            }
        }
    }

    internal class Server : Closeable {
        private val socket = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        val url = "http://127.0.0.1:${socket.localPort}"
        val requests: MutableList<String> = Collections.synchronizedList(mutableListOf())
        private val worker = thread(name = "source-fixture", isDaemon = true) {
            while (!socket.isClosed) {
                val client = try { socket.accept() } catch (_: Exception) { break }
                client.use { connection ->
                    connection.soTimeout = 2_000
                    try {
                        val reader = connection.getInputStream().bufferedReader()
                        val target = reader.readLine()?.split(' ')?.getOrNull(1) ?: return@use
                        val path = target.substringBefore('?')
                        val action = target.substringAfter("action=", "").substringBefore('&')
                        while (!reader.readLine().isNullOrEmpty()) Unit
                        requests += path
                        val body = if (path == "/player_api.php") when (action) {
                            "" -> """{"user_info":{"auth":1,"status":"Active","exp_date":"2000000000","is_trial":"0","active_cons":"1","max_connections":"3"}}"""
                            "get_live_categories", "get_vod_categories", "get_series_categories" -> """[{"category_id":"1","category_name":"Imported"}]"""
                            "get_live_streams" -> """[{"stream_id":101,"name":"Legacy channel","num":1,"category_id":"1","epg_channel_id":"fixture"}]"""
                            "get_vod_streams" -> """[{"stream_id":201,"name":"Imported movie","category_id":"1","container_extension":"mp4"}]"""
                            "get_series" -> """[{"series_id":301,"name":"Imported series","category_id":"1"}]"""
                            else -> "[]"
                        } else when (path) {
                            "/logos/logos.json" -> """[{"channel":"fixture","url":"$url/logo.png"}]"""
                            "/logos/channels.json" -> """[{"id":"fixture","name":"Added channel","alt_names":["Legacy channel","Shared channel"]}]"""
                            else -> "#EXTM3U\n#EXTINF:-1 group-title=\"Imported\",Added channel\n$url/shared-stream\n"
                        }
                        val bytes = body.toByteArray()
                        connection.getOutputStream().apply {
                            write("HTTP/1.1 200 OK\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
                            write(bytes)
                            flush()
                        }
                    } catch (_: java.io.IOException) { /* A cancelled synthetic request closes its socket. */ }
                }
            }
        }
        override fun close() { socket.close(); worker.join(3_000); check(!worker.isAlive) }
    }
}
