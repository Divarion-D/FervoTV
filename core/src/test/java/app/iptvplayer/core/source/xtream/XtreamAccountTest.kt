package app.iptvplayer.core.source.xtream

import app.iptvplayer.core.CoreException
import app.iptvplayer.core.ErrorCode
import app.iptvplayer.core.FakeServer
import app.iptvplayer.core.db.AppDb
import app.iptvplayer.core.db.LibraryStore
import app.iptvplayer.core.db.PlaylistStore
import app.iptvplayer.core.model.Channel
import app.iptvplayer.core.model.Source
import app.iptvplayer.core.model.VodEntry
import app.iptvplayer.core.model.VodKind
import app.iptvplayer.core.net.HttpException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class XtreamAccountTest {
    private fun <T> serve(body: String, status: Int = 200, call: (Source.Xtream) -> T): T =
        FakeServer { status to body }.use { server ->
            val source = Source.Xtream(server.url + "/panel/", "test user", "test&password")
            try {
                call(source)
            } finally {
                assertTrue(
                    "Account check must make exactly one player_api request with credentials and no action",
                    server.requests.toList() == listOf("/panel/player_api.php?username=test%20user&password=test%26password"),
                )
            }
        }

    private fun check(body: String, status: Int = 200) = serve(body, status, ::checkXtream)

    @Test
    fun stringFieldsAndEpochSeconds() {
        val info = check("""{"user_info":{"auth":"1","status":"Active","exp_date":"2200000000",
            "is_trial":"1","active_cons":"2","max_connections":"4"}}""")
        assertEquals(XtreamAccountInfo("Active", 2_200_000_000L, true, 2, 4), info)
        assertEquals(true, info.isActive)
    }

    @Test
    fun numericFieldsAndBooleanTrial() {
        for (trial in listOf("0", "false", "\"0\"", "\"false\"")) {
            val info = check("""{"user_info":{"auth":1,"status":"active","exp_date":1797033600,
                "is_trial":$trial,"active_cons":0,"max_connections":3}}""")
            assertEquals(XtreamAccountInfo("active", 1_797_033_600L, false, 0, 3), info)
            assertEquals(true, info.isActive)
        }
        assertEquals(true, check("""{"user_info":{"auth":1,"is_trial":true}}""").isTrial)
    }

    @Test
    fun missingNullAndMalformedOptionalFieldsStayUnknown() {
        for (fields in listOf(
            "",
            """, "status":null,"exp_date":null,"is_trial":null,"active_cons":null,"max_connections":null""",
            """, "status":"","exp_date":"","is_trial":"","active_cons":"","max_connections":""""",
            """, "status":{},"exp_date":"null","is_trial":2,"active_cons":-1,"max_connections":"2147483648"""",
            """, "status":[],"exp_date":"bad","is_trial":{},"active_cons":1.5,"max_connections":[]""",
        )) {
            val info = check("""{"user_info":{"auth":1$fields}}""")
            assertEquals(XtreamAccountInfo(null, null, null, null, null), info)
            assertNull(info.isActive)
        }
    }

    @Test
    fun authenticatedExpiredAndDisabledSubscriptionsAreNotActive() {
        for (status in listOf("Expired", "Disabled", "Banned")) {
            val body = """{"user_info":{"auth":1,"status":"$status","exp_date":"1"}}"""
            val info = check(body)
            assertEquals(status, info.status)
            assertEquals(false, info.isActive)
            assertTrue(serve(body, call = ::xtreamAccepted))
        }
    }

    @Test
    fun rejectedAuthAndHttpErrorsKeepExistingCodesWithoutCredentials() {
        for ((status, body) in listOf(
            200 to """{"user_info":{"auth":0,"status":"Active"}}""",
            200 to """{"user_info":{}}""",
            200 to """{}""",
            401 to "", 403 to "denied",
        )) {
            val error = assertThrows(CoreException::class.java) { check(body, status) }
            assertEquals(ErrorCode.XTREAM_REJECTED, error.code)
            assertEquals("XTREAM_REJECTED", error.message)
            assertNull(error.cause)
            assertFalse(serve(body, status, ::xtreamAccepted))
        }
        val error = assertThrows(HttpException::class.java) { check("unavailable", 503) }
        assertEquals(503, error.code)
        assertEquals("HTTP 503", error.message)
    }

    @Test
    fun malformedJsonIsNotXtreamWithoutLeakingResponseOrUrl() {
        for (body in listOf("<html>test&password</html>", "{", "[]", "")) {
            val error = assertThrows(CoreException::class.java) { check(body) }
            assertEquals(ErrorCode.XTREAM_NOT_XTREAM, error.code)
            assertEquals("XTREAM_NOT_XTREAM", error.message)
            assertNull(error.cause)
        }
    }

    @Test
    fun checkDoesNotCreateOrModifyCatalog() = runBlocking(Dispatchers.IO) {
        val context = RuntimeEnvironment.getApplication()
        val databasesBefore = context.databaseList().toSet()
        val body = """{"user_info":{"auth":1,"status":"Active"}}"""
        check(body)
        assertEquals(databasesBefore, context.databaseList().toSet())

        val db = AppDb.get(context)
        try {
            PlaylistStore(db).import("existing", savedAt = 42) { it.channel(Channel("Existing", "http://fixture/live", "Live")) }
            LibraryStore(db).import("existing", "existing", savedAt = 43) {
                it.item(VodEntry(VodKind.MOVIE, "movie", "Existing movie", "Movies", "http://fixture/movie"))
            }
            fun changes() = db.openHelper.writableDatabase.query("SELECT total_changes()").use {
                it.moveToFirst()
                it.getLong(0)
            }
            val changesBefore = changes()
            val databasesWithCatalog = context.databaseList().toSet()
            check(body)
            assertEquals(changesBefore, changes())
            assertEquals(databasesWithCatalog, context.databaseList().toSet())
            assertEquals(42L, PlaylistStore(db).savedAt("existing"))
            assertEquals(43L, LibraryStore(db).savedAt("existing"))
        } finally {
            db.clearAllTables()
        }
    }
}
