package app.iptvplayer.core.backup

import app.iptvplayer.core.CoreException
import app.iptvplayer.core.ErrorCode
import app.iptvplayer.core.db.ChannelState
import app.iptvplayer.core.db.EpgSource
import app.iptvplayer.core.db.LibraryData
import app.iptvplayer.core.db.UserData
import app.iptvplayer.core.db.VodState
import app.iptvplayer.core.db.Watch
import app.iptvplayer.core.model.Settings
import app.iptvplayer.core.model.Source
import app.iptvplayer.core.model.SourceEntry
import app.iptvplayer.core.model.SourceRegistryState
import app.iptvplayer.core.model.SourceScope
import app.iptvplayer.core.model.VodKind
import app.iptvplayer.core.source.cacheKey
import app.iptvplayer.core.source.userKey
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
class MultiSourceSettingsFileTest {
    private val first = SourceEntry(
        "10000000-0000-0000-0000-000000000001", "Provider", "P",
        Source.Xtream("https://fixture.invalid", "fixture-user", "fixture-password", true, "fixture-agent", "fixture-referer"),
        legacyCacheKey = "legacy-cache", legacyUserKey = "legacy-user",
    )
    private val second = SourceEntry(
        "10000000-0000-0000-0000-000000000002", "Provider", "P",
        Source.M3u("content://fixture/playlist", "playlist-agent", "playlist-referer"),
    )
    private val third = first.copy(id = "10000000-0000-0000-0000-000000000003",
        source = (first.source as Source.Xtream).copy(pass = "other-password"), legacyCacheKey = null, legacyUserKey = null)
    private val registry = SourceRegistryState(listOf(first, second), second.id, SourceScope.One(first.id))

    private fun save(backup: Backup = Backup(registry = registry), withPassword: Boolean = true): ByteArray =
        ByteArrayOutputStream().also { writeBackup(it, backup, withPassword, "fixture", 0) }.toByteArray()

    private fun files(bytes: ByteArray): Map<String, String> = ZipInputStream(bytes.inputStream()).use { zip ->
        buildMap { generateSequence { zip.nextEntry }.forEach { put(it.name, zip.readBytes().toString(Charsets.UTF_8)) } }
    }

    private fun zip(files: Map<String, String>): ByteArray = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { zip -> files.forEach { (name, text) ->
            zip.putNextEntry(ZipEntry(name))
            zip.write(text.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        } }
    }.toByteArray()

    private fun damagedRegistry(edit: (JSONObject) -> Unit): ByteArray {
        val parts = files(save()).toMutableMap()
        parts["sources.json"] = JSONObject(parts.getValue("sources.json")).apply(edit).toString()
        return zip(parts)
    }

    private fun assertCorrupt(bytes: ByteArray) {
        val error = assertThrows(CoreException::class.java) { readBackup(bytes.inputStream()) }
        assertEquals(ErrorCode.BACKUP_CORRUPT, error.code)
        assertEquals("BACKUP_CORRUPT", error.message)
        assertNull(error.cause)
    }

    @Test fun twoSourcesPrimaryAndAllOrOneRoundTripWithOtherParts() {
        for (scope in listOf(SourceScope.All, SourceScope.One(first.id))) {
            val backup = Backup(
                registry = registry.copy(scope = scope), settings = Settings(language = "en", playerVolume = 75),
                guides = listOf(EpgSource(url = "https://guide.invalid/epg.xml")),
                channels = UserData(channels = listOf(ChannelState("channel-key", name = "Edited", favorite = 0))),
                library = LibraryData(items = listOf(VodState("movie-key", hidden = true))),
                watched = listOf(Watch("episode-key", VodKind.SERIES, "series-key", 1, 2, "Show",
                    position = 123_000, duration = 7_200_000, watchedAt = 456)),
            )
            val bytes = save(backup)
            assertEquals(backup, readBackup(bytes.inputStream()))
            assertEquals(2, JSONObject(files(bytes).getValue("manifest.json")).getInt("formatVersion"))
            assertFalse(files(bytes).containsKey("source.json"))
        }
    }

    @Test fun identicalConnectionsKeepDistinctIdsAndOrder() {
        val duplicate = first.copy(id = second.id)
        val state = SourceRegistryState(listOf(first, duplicate), duplicate.id, SourceScope.All)
        assertEquals(state, readBackup(save(Backup(registry = state)).inputStream()).registry)
    }

    @Test fun passwordFlagCoversEveryXtreamAndPreservesM3u() {
        val state = registry.copy(entries = registry.entries + third)
        val backup = Backup(registry = state)
        val without = save(backup, withPassword = false)
        val entries = JSONObject(files(without).getValue("sources.json")).getJSONArray("entries")
        for (i in 0 until entries.length()) assertFalse(entries.getJSONObject(i).has("password"))
        val restored = readBackup(without.inputStream())
        assertEquals(setOf(first.id, third.id), restored.missingPasswordSourceIds)
        assertTrue(restored.passwordMissing)
        assertEquals(state.copy(entries = state.entries.map { entry ->
            val source = entry.source
            if (source is Source.Xtream) entry.copy(source = source.copy(pass = ""), legacyCacheKey = null) else entry
        }), restored.registry)
        assertEquals(backup, readBackup(save(backup, withPassword = true).inputStream()))
        // Export must not mutate the in-memory credentials.
        assertEquals("fixture-password", (state.entries[0].source as Source.Xtream).pass)
        assertEquals("other-password", (state.entries[2].source as Source.Xtream).pass)
    }

    @Test fun passwordFreeExportOmitsPasswordDerivedCacheAliases() {
        val state = registry.copy(entries = (registry.entries + third).map { entry ->
            entry.copy(legacyCacheKey = entry.source.cacheKey(), legacyUserKey = entry.source.userKey())
        })
        val backup = Backup(registry = state)
        val without = save(backup, withPassword = false)
        val rows = JSONObject(files(without).getValue("sources.json")).getJSONArray("entries")
        assertFalse(rows.getJSONObject(0).has("legacyCacheKey"))
        assertEquals(second.source.cacheKey(), rows.getJSONObject(1).getString("legacyCacheKey"))
        assertFalse(rows.getJSONObject(2).has("legacyCacheKey"))
        val restored = readBackup(without.inputStream()).registry!!
        assertEquals(listOf(null, second.source.cacheKey(), null), restored.entries.map { it.legacyCacheKey })
        assertEquals(state.entries.map { it.legacyUserKey }, restored.entries.map { it.legacyUserKey })
        assertEquals(backup, readBackup(save(backup, withPassword = true).inputStream()))
    }

    @Test fun missingNullAndEmptyPasswordsAreTrackedBySourceId() {
        for (password in listOf(null, JSONObject.NULL, "", " ")) {
            val restored = readBackup(damagedRegistry { json ->
                json.getJSONArray("entries").getJSONObject(0).put("password", password)
            }.inputStream())
            assertTrue(restored.passwordMissing)
            assertEquals(setOf(first.id), restored.missingPasswordSourceIds)
            assertEquals(second, restored.registry!!.entries[1])
        }
        val state = registry.copy(entries = listOf(second), primaryId = second.id, scope = SourceScope.All)
        val m3u = readBackup(save(Backup(registry = state), withPassword = false).inputStream())
        assertFalse(m3u.passwordMissing)
        assertTrue(m3u.missingPasswordSourceIds.isEmpty())
    }

    @Test fun emptyRegistryAndAbsentRegistryRemainDifferent() {
        assertEquals(SourceRegistryState(), readBackup(save(Backup(registry = SourceRegistryState())).inputStream()).registry)
        assertEquals(Backup(settings = Settings()), readBackup(save(Backup(settings = Settings())).inputStream()))
    }

    @Test fun legacySingleSourceStillReadsWithoutInventingRegistryIds() {
        for (source in listOf(first.source, second.source)) for (withPassword in listOf(false, true)) {
            val backup = Backup(source = source, settings = Settings(language = "en"),
                channels = UserData(channels = listOf(ChannelState("legacy-channel", name = "Legacy edit"))))
            val parts = files(save(backup, withPassword)).toMutableMap()
            parts["manifest.json"] = JSONObject(parts.getValue("manifest.json")).put("formatVersion", 1).toString()
            val restored = readBackup(zip(parts).inputStream())
            val expectedSource = if (!withPassword && source is Source.Xtream) source.copy(pass = "") else source
            assertEquals(backup.copy(source = expectedSource, passwordMissing = !withPassword && source is Source.Xtream), restored)
        }
    }

    @Test fun invalidRegistryIsRejectedAsAWholeWithoutCredentialDiagnostics() {
        val mutations = listOf<(JSONObject) -> Unit>(
            { it.getJSONArray("entries").put(it.getJSONArray("entries").getJSONObject(0)) },
            { it.put("primaryId", third.id) },
            { it.put("primaryId", JSONObject.NULL) },
            { it.remove("primaryId") },
            { it.put("scope", third.id) },
            { it.put("scope", JSONObject.NULL) },
            { it.remove("scope") },
            { it.remove("entries") },
            { it.put("entries", "fixture-password") },
            { it.getJSONArray("entries").getJSONObject(0).put("id", "fixture-password") },
            { it.getJSONArray("entries").getJSONObject(0).put("name", " ") },
            { it.getJSONArray("entries").getJSONObject(0).put("label", "") },
            { it.getJSONArray("entries").getJSONObject(0).put("type", "fixture-password") },
            { it.getJSONArray("entries").getJSONObject(0).put("server", "") },
            { it.getJSONArray("entries").getJSONObject(0).put("user", "") },
            { it.getJSONArray("entries").getJSONObject(1).put("url", "") },
            { it.getJSONArray("entries").getJSONObject(0).put("password", JSONArray()) },
            { it.getJSONArray("entries").getJSONObject(0).put("name", JSONObject()) },
            { it.getJSONArray("entries").getJSONObject(0).put("hls", "fixture-password") },
        )
        mutations.forEach { assertCorrupt(damagedRegistry(it)) }
    }

    @Test fun damagedArchiveAndUnsupportedVersionsReturnNoBackup() {
        val good = files(save())
        assertCorrupt(zip(good - "sources.json"))
        assertCorrupt(zip(good + ("sources.json" to "{")))
        assertCorrupt(save().let { it.copyOf(it.size / 2) })
        for (version in listOf(0, -1, "2", 1.5, JSONObject.NULL)) {
            val manifest = JSONObject(good.getValue("manifest.json")).put("formatVersion", version)
            assertCorrupt(zip(good + ("manifest.json" to manifest.toString())))
        }
        val future = JSONObject(good.getValue("manifest.json")).put("formatVersion", FORMAT_VERSION + 1)
        val error = assertThrows(CoreException::class.java) {
            readBackup(zip(good + ("manifest.json" to future.toString())).inputStream())
        }
        assertEquals(ErrorCode.BACKUP_NEWER, error.code)
        assertEquals((FORMAT_VERSION + 1).toString(), error.detail)
    }

    @Test fun ambiguousOrDowngradedSourcePartsAreRejected() {
        val good = files(save())
        val legacy = files(save(Backup(source = first.source))).getValue("source.json")
        val mixed = JSONObject(good.getValue("manifest.json")).apply { getJSONArray("parts").put("source") }
        assertCorrupt(zip(good + mapOf("manifest.json" to mixed.toString(), "source.json" to legacy)))
        val downgraded = JSONObject(good.getValue("manifest.json")).put("formatVersion", 1)
        assertCorrupt(zip(good + ("manifest.json" to downgraded.toString())))
        val repeated = JSONObject(good.getValue("manifest.json")).apply { getJSONArray("parts").put("sources") }
        assertCorrupt(zip(good + ("manifest.json" to repeated.toString())))
        assertThrows(IllegalArgumentException::class.java) { save(Backup(registry = registry, source = first.source)) }
        assertEquals(registry, readBackup(save(Backup(registry = registry, source = second.source)).inputStream()).registry)
    }
}
