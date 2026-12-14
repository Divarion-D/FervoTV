package app.iptvplayer.webapi.sources

import android.content.Context
import android.net.Uri
import java.net.IDN
import androidx.room.Room
import app.iptvplayer.core.Repository
import app.iptvplayer.core.db.AppDb
import app.iptvplayer.core.db.ChannelFilter
import app.iptvplayer.core.model.Source
import app.iptvplayer.core.model.SourceScope
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.io.File
import java.net.ServerSocket
import java.net.SocketException
import kotlin.concurrent.thread
import kotlinx.coroutines.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SourceImportTest {
    @Test fun xtreamAddWaitsForItsBackgroundLibrary() = runBlocking {
        val context: Context = RuntimeEnvironment.getApplication()
        for (name in listOf("iptv", "settings", "series")) context.getSharedPreferences(name, 0).edit().clear().commit()
        for (suffix in listOf("", ".bak", ".new")) File(context.filesDir, "sources.json$suffix").delete()
        val db = Room.inMemoryDatabaseBuilder(context, AppDb::class.java).allowMainThreadQueries().build()
        val server = ServerSocket(0)
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val worker = thread {
            try {
                while (!server.isClosed) server.accept().use { socket ->
                    val path = socket.getInputStream().bufferedReader().readLine().orEmpty()
                    val body = when {
                        "/player_api.php" in path && "action=" !in path -> """{"user_info":{"auth":1}}"""
                        "get_live_streams" in path -> """[{"stream_id":1,"name":"Live"}]"""
                        "get_vod_streams" in path -> {
                            entered.countDown()
                            check(release.await(5, TimeUnit.SECONDS))
                            """[{"stream_id":7,"name":"Imported film","container_extension":"mp4"}]"""
                        }
                        else -> "[]"
                    }.toByteArray()
                    socket.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray() + body)
                }
            } catch (_: SocketException) { }
        }
        try {
            val repo = Repository(context, db)
            val api = SourceOperations(repo)
            val added = async(Dispatchers.IO) { api.operations.getValue("source.add")(JSONObject().put("connection", JSONObject()
                .put("type", "XTREAM").put("server", "http://127.0.0.1:${server.localPort}").put("user", "synthetic").put("pass", "synthetic"))) }
            withContext(Dispatchers.IO) { assertTrue(entered.await(5, TimeUnit.SECONDS)) }
            assertFalse(added.isCompleted)
            assertTrue((api.operations.getValue("source.state")(JSONObject()) as JSONObject).getBoolean("loading"))
            release.countDown()
            withTimeout(5_000) { added.await() }
            val movies = repo.vodPage(app.iptvplayer.core.db.VodFilter("", app.iptvplayer.core.model.VodKind.MOVIE), 0, 10)
            assertEquals("Imported film", movies.single().title)
        } finally {
            release.countDown()
            server.close()
            withContext(Dispatchers.IO) { worker.join(5_000) }
            assertFalse(worker.isAlive)
            db.close()
        }
    }

    @Test fun editAndRestartKeepOtherSourceAndSelectionWithCacheAndRetry() = runBlocking {
        val context: Context = RuntimeEnvironment.getApplication()
        fun clear() {
            for (name in listOf("iptv", "settings", "series")) context.getSharedPreferences(name, 0).edit().clear().commit()
            for (suffix in listOf("", ".bak", ".new")) File(context.filesDir, "sources.json$suffix").delete()
        }
        clear()
        val db = Room.inMemoryDatabaseBuilder(context, AppDb::class.java).allowMainThreadQueries().build()
        val server = ServerSocket(0)
        val base = "http://127.0.0.1:${server.localPort}"
        val failNext = AtomicBoolean(false)
        val requests = CopyOnWriteArrayList<String>()
        val worker = thread {
            try {
                while (!server.isClosed) server.accept().use { socket ->
                    val request = socket.getInputStream().bufferedReader().readLine().orEmpty()
                    val path = request.substringAfter("GET ").substringBefore(' ')
                    requests += path
                    val body = when {
                        path.substringBefore('?').endsWith("/player_api.php") && "action=" !in path -> """{"user_info":{"auth":1,"status":"Active","exp_date":"2000000000","is_trial":"0","active_cons":"1","max_connections":"2"}}"""
                        "get_live_categories" in path -> """[{"category_id":"1","category_name":"News"}]"""
                        "get_live_streams" in path -> """[{"stream_id":1,"name":"Xtream news","category_id":"1"}]"""
                        path.substringBefore('?').endsWith("/player_api.php") -> "[]"
                        else -> "#EXTM3U\n#EXTINF:-1,${path.substringAfter('/')}\n$base/stream.ts\n"
                    }
                    val status = if (path == "/broken.m3u" || failNext.getAndSet(false)) "503 Unavailable" else "200 OK"
                    val bytes = body.toByteArray()
                    socket.getOutputStream().write("HTTP/1.1 $status\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray() + bytes)
                }
            } catch (_: SocketException) { }
        }
        try {
            var repo = Repository(context, db)
            var api = SourceOperations(repo)
            suspend fun call(op: String, args: JSONObject = JSONObject()) = requireNotNull(api.operations["source.$op"])(args)
            suspend fun state() = call("state") as JSONObject
            for ((unicode, ascii) in listOf("i.invalid" to "i.invalid", "ı.invalid" to "xn--cfa.invalid", "İ.invalid" to "xn--i-9bb.invalid")) {
                assertEquals(ascii, IDN.toASCII(unicode).lowercase(java.util.Locale.US))
                assertTrue(api.sameOrigin(Uri.parse("http://$unicode"), Uri.parse("http://$ascii:80")))
                if (ascii != "i.invalid") assertFalse(api.sameOrigin(Uri.parse("http://i.invalid"), Uri.parse("http://$ascii")))
            }
            for ((implicit, explicit) in listOf("http://i.invalid" to "http://I.INVALID:80", "https://i.invalid" to "https://I.INVALID:443")) {
                assertTrue(api.sameOrigin(Uri.parse(implicit), Uri.parse(explicit)))
                assertTrue(api.sameOrigin(Uri.parse(explicit), Uri.parse(implicit)))
            }
            assertFalse(api.sameOrigin(Uri.parse("http://i.invalid"), Uri.parse("https://i.invalid")))
            assertFalse(api.sameOrigin(Uri.parse("http://i.invalid:80"), Uri.parse("http://i.invalid:81")))
            assertTrue(api.sameOrigin(Uri.parse("http://[::1]"), Uri.parse("http://[::1]:80")))
            assertTrue(api.sameOrigin(Uri.parse("http://tv_box.invalid"), Uri.parse("http://TV_BOX.invalid:80")))
            assertTrue(api.sameOrigin(Uri.parse("http://tv%2Ebox.invalid"), Uri.parse("http://tv.box.invalid")))
            // Host InetAddress collapses mapped IPv6 to IPv4; compare the decoder before canonicalization.
            val decodeIpv6 = Class.forName("com.android.okhttp.HttpUrl\$Builder").getDeclaredMethod(
                "decodeIpv6", String::class.java, Int::class.javaPrimitiveType, Int::class.javaPrimitiveType
            ).apply { isAccessible = true }
            fun decodeHost(host: String) = decodeIpv6.invoke(null, host, 1, host.length - 1)
            for (host in listOf("[::ffff:127.0.0.1]", "[::127.0.0.1]", "[::ffff:0.0.0.0]",
                "[0:0:0:0:0:ffff:192.168.0.1]")) {
                assertNotNull(decodeHost(host))
                assertTrue(api.sameOrigin(Uri.parse("http://$host"), Uri.parse("http://$host:80")))
            }
            val invalidIpv4Hosts = listOf("[::ffff:127.0.0.01]", "[::ffff:0127.0.0.1]",
                "[::ffff:127.00.0.1]", "[::ffff:127.0.00.1]", "[::ffff:127.0.0.00]",
                "[::127.0.0.01]", "[0:0:0:0:0:ffff:127.0.0.01]")
            for (host in invalidIpv4Hosts) assertNull(decodeHost(host))
            fun add(path: String) = JSONObject().put("connection", JSONObject().put("url", "$base/$path").put("type", "M3U")).put("title", path)
            assertFalse(state().getBoolean("configured"))
            failNext.set(true)
            try {
                call("add", add("a.m3u"))
                fail("Expected failed first import")
            } catch (_: java.io.IOException) { }
            assertFalse(state().getBoolean("cached"))
            assertTrue(state().getBoolean("pending"))
            val a = repo.sources.value.entries.single().id
            call("retry", JSONObject().put("sourceId", a))
            val modern = call("add", add("a.m3u")) as JSONObject
            assertEquals(a, modern.getString("sourceId"))
            assertEquals("M3U", modern.getString("type"))
            assertFalse(modern.has("connection"))
            assertEquals(a, repo.sources.value.entries.single().id)
            assertEquals(1, call("add", JSONObject().put("url", "$base/a.m3u")))
            assertEquals(a, repo.sources.value.entries.single().id)
            call("add", add("b.m3u"))
            val b = repo.sources.value.entries.last().id
            call("select", JSONObject().put("sourceId", b))
            call("primary", JSONObject().put("sourceId", b))
            suspend fun other() = repo.channelPage(ChannelFilter(b), 0, 10).map { it.copy(channel = it.channel.copy(id = 0)) }
            val otherBefore = other()
            assertEquals(1, otherBefore.size)
            try {
                call("update", add("broken.m3u").put("sourceId", a))
                fail("Expected failed import")
            } catch (_: java.io.IOException) { }
            assertTrue(state().getBoolean("cached"))
            assertTrue(state().getBoolean("pending"))
            assertEquals(1, repo.channelPage(ChannelFilter(a), 0, 10).size)
            call("update", add("updated.m3u").put("sourceId", a))
            assertFalse(state().getBoolean("pending"))
            // Recreate both Repository and adapter: registry and All/One must come from persisted data.
            repo = Repository(context, db)
            api = SourceOperations(repo)
            assertEquals(setOf(a, b), repo.sources.value.entries.map { it.id }.toSet())
            assertEquals(b, state().getString("selected"))
            assertEquals(b, state().getString("primaryId"))
            assertEquals(otherBefore, other())
            assertEquals("updated.m3u", repo.channelPage(ChannelFilter(a), 0, 10).single().channel.name)
            call("refresh", JSONObject().put("sourceId", b))
            assertEquals(otherBefore, other())
            call("add", add("get.php?username=SENTINEL-user&password=SENTINEL-pass"))
            val x = repo.sources.value.entries.last()
            assertTrue(x.source is Source.Xtream)
            val account = call("check", JSONObject().put("sourceId", x.id)) as JSONObject
            assertEquals(2, account.getInt("maxConnections"))
            assertTrue(account.getBoolean("active"))
            assertTrue(repo.refreshSources(SourceScope.All).isEmpty())
            val wire = state().toString() + account.toString()
            assertFalse(wire.contains("http://"))
            assertFalse(wire.contains("SENTINEL"))
            val current = repo.sourceFor(x.id) as Source.Xtream
            repo.updateSource(x.id, "iptv", "tv", current.copy(user = "tv", pass = "private-pass"))
            call("update", JSONObject().put("sourceId", x.id).put("connection",
                JSONObject().put("type", "XTREAM").put("server", "$base/panel")))
            assertEquals("iptv", repo.sources.value.entries.first { it.id == x.id }.name)
            assertEquals("tv", repo.sources.value.entries.first { it.id == x.id }.label)
            assertEquals("tv", (repo.sourceFor(x.id) as Source.Xtream).user)
            assertTrue(repo.refreshSources(SourceScope.All).isEmpty())
            val original = repo.sourceFor(x.id)
            val sentBefore = requests.size
            val otherServers = listOf(base.replace("http:", "https:"), base.replace("127.0.0.1", "localhost"),
                "http://127.0.0.1:${server.localPort + 1}")
            for (address in otherServers) for (provided in listOf("neither", "user", "pass")) {
                val connection = JSONObject().put("type", "XTREAM").put("server", address)
                if (provided == "user") connection.put("user", "replacement-user")
                if (provided == "pass") connection.put("pass", "replacement-pass")
                try {
                    call("update", JSONObject().put("sourceId", x.id).put("connection", connection))
                    fail("Changed server needs both credentials")
                } catch (_: IllegalArgumentException) { }
                assertEquals(original, repo.sourceFor(x.id))
            }
            assertEquals(sentBefore, requests.size)
            for (host in listOf("ı.invalid", "xn--cfa.invalid", "İ.invalid", "xn--i-9bb.invalid")) {
                val ascii = (original as Source.Xtream).copy(server = "http://i.invalid")
                repo.updateSource(x.id, "iptv", "tv", ascii)
                try {
                    call("update", JSONObject().put("sourceId", x.id).put("connection", JSONObject()
                        .put("type", "XTREAM").put("server", "http://$host")))
                    fail("Different IDN host needs explicit credentials")
                } catch (_: IllegalArgumentException) { }
                assertEquals(ascii, repo.sourceFor(x.id))
            }
            assertEquals(sentBefore, requests.size)
            repo.updateSource(x.id, "iptv", "tv", original as Source.Xtream)
            call("update", JSONObject().put("sourceId", x.id).put("connection", JSONObject()
                .put("type", "XTREAM").put("server", base.replace("127.0.0.1", "localhost"))
                .put("user", "replacement-user").put("pass", "replacement-pass")))
            call("update", JSONObject().put("sourceId", x.id).put("connection", JSONObject()
                .put("type", "XTREAM").put("server", base.replace("127.0.0.1", "LOCALHOST"))))
            assertEquals("replacement-pass", (repo.sourceFor(x.id) as Source.Xtream).pass)
            assertTrue(requests.drop(sentBefore).isNotEmpty())
            assertTrue(requests.drop(sentBefore).none { "username=tv" in it || "private-pass" in it })
            call("update", JSONObject().put("sourceId", x.id).put("connection", JSONObject()
                .put("type", "XTREAM").put("server", base)
                .put("user", "empty-password-user").put("pass", "")))
            assertEquals("", (repo.sourceFor(x.id) as Source.Xtream).pass)
            assertEquals("empty-password-user", (repo.sourceFor(x.id) as Source.Xtream).user)
            assertTrue(repo.refreshSources(SourceScope.All).isEmpty())
            repo.updateSource(x.id, "iptv", "tv", (repo.sourceFor(x.id) as Source.Xtream)
                .copy(server = "http://${"a".repeat(64)}.invalid"))
            call("update", JSONObject().put("sourceId", x.id).put("connection", JSONObject()
                .put("type", "XTREAM").put("server", base)
                .put("user", "recovered-user").put("pass", "recovered-pass")))
            val repaired = repo.sourceFor(x.id) as Source.Xtream
            assertEquals(base, repaired.server)
            assertEquals("recovered-user", repaired.user)
            assertEquals("recovered-pass", repaired.pass)
            assertEquals(repaired, Repository(context, db).sourceFor(x.id))
            assertTrue(repo.refreshSources(SourceScope.All).isEmpty())
            val registryBeforeBadAddress = repo.sources.value
            val channelsBeforeBadAddress = mapOf(x.id to repo.channelPage(ChannelFilter(x.id), 0, 10),
                b to repo.channelPage(ChannelFilter(b), 0, 10))
            val requestsBeforeBadAddress = requests.size
            val invalidHosts = listOf("${"b".repeat(64)}.invalid", "tv%20box.invalid", "tv%09box.invalid",
                "tv%00box.invalid", "tv%7Fbox.invalid", "tv%23box.invalid", "tv%25box.invalid",
                "tv%2Fbox.invalid", "tv%3Abox.invalid", "tv%3Fbox.invalid", "tv%40box.invalid",
                "tv%5Bbox.invalid", "tv%5Cbox.invalid", "tv%5Dbox.invalid", "tv%E3%80%80box.invalid",
                "[not-ipv6]", "[:::1]", "[::1%25zone]") + invalidIpv4Hosts
            for (type in listOf("XTREAM", "M3U")) for (host in invalidHosts) {
                val targetId = if (type == "M3U") b else x.id
                val connection = JSONObject().put("type", type)
                    .put(if (type == "XTREAM") "server" else "url", "http://$host/list.m3u")
                    .put("user", "new-user").put("pass", "new-pass")
                try {
                    call("update", JSONObject().put("sourceId", targetId).put("title", "Must not persist")
                        .put("label", "BAD").put("connection", connection))
                    fail("Invalid new host must not replace a working connection")
                } catch (_: IllegalArgumentException) { }
                assertEquals(registryBeforeBadAddress, repo.sources.value)
                assertEquals(channelsBeforeBadAddress.getValue(targetId), repo.channelPage(ChannelFilter(targetId), 0, 10))
                assertEquals(requestsBeforeBadAddress, requests.size)
            }
            assertEquals(registryBeforeBadAddress, Repository(context, db).sources.value)
            // Edit public source options without reading/re-entering connection credentials.
            for ((target, patch) in listOf(
                x.id to JSONObject().put("hls", "true"), a to JSONObject().put("hls", true),
                x.id to JSONObject().put("userAgent", "good").put("referer", "bad\r\nHeader"),
                x.id to JSONObject().put("server", "https://foreign.invalid"),
                x.id to JSONObject().put("userAgent", JSONObject.NULL))) {
                try {
                    call("update", JSONObject().put("sourceId", target).put("title", "Must not persist").put("options", patch))
                    fail("Invalid options must be atomic")
                } catch (_: IllegalArgumentException) { }
                assertEquals(registryBeforeBadAddress, repo.sources.value)
                assertEquals(requestsBeforeBadAddress, requests.size)
            }
            val originalOptions = repo.sourceFor(x.id) as Source.Xtream
            call("update", JSONObject().put("sourceId", x.id).put("options", JSONObject()
                .put("hls", true).put("userAgent", "SENTINEL-agent").put("referer", "https://private.invalid")))
            val changedOptions = originalOptions.copy(hls = true, userAgent = "SENTINEL-agent", referer = "https://private.invalid")
            assertEquals(changedOptions, Repository(context, db).sourceFor(x.id))
            assertTrue(state().getBoolean("editableOptions"))
            val wireRows = state().getJSONArray("items")
            val wireSource = (0 until wireRows.length()).map { wireRows.getJSONObject(it) }.single { it.getString("sourceId") == x.id }
            assertTrue(wireSource.getBoolean("hls"))
            assertFalse(state().toString().contains("SENTINEL"))
            assertFalse(state().toString().contains("private.invalid"))
            call("update", JSONObject().put("sourceId", x.id).put("options", JSONObject().put("userAgent", "")))
            assertEquals(changedOptions.copy(userAgent = null), repo.sourceFor(x.id))
            call("update", JSONObject().put("sourceId", x.id).put("options", JSONObject().put("hls", false).put("referer", "")))
            assertEquals(originalOptions, Repository(context, db).sourceFor(x.id))
            val m3u = repo.sourceFor(a) as Source.M3u
            call("update", JSONObject().put("sourceId", a).put("options", JSONObject().put("userAgent", "test-agent")))
            assertEquals(m3u.copy(userAgent = "test-agent"), Repository(context, db).sourceFor(a))
            assertEquals(otherBefore, other())
            assertEquals(b, state().getString("selected"))
            assertEquals(b, state().getString("primaryId"))
            try {
                call("remove", JSONObject().put("sourceId", a))
                fail("Removal needs confirmation")
            } catch (_: IllegalArgumentException) { }
            call("remove", JSONObject().put("sourceId", a).put("confirmed", true))
            assertEquals(otherBefore, other())
            call("select", JSONObject().put("sourceId", JSONObject.NULL))
            assertTrue(state().isNull("selected"))
        } finally {
            server.close()
            worker.join(3000)
            db.close()
            clear()
        }
    }
}
