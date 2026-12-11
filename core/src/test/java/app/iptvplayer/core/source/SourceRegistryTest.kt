package app.iptvplayer.core.source

import android.content.Context
import android.util.AtomicFile
import app.iptvplayer.core.model.Source
import app.iptvplayer.core.model.SourceEntry
import app.iptvplayer.core.model.SourceRegistryState
import app.iptvplayer.core.model.SourceScope
import app.iptvplayer.core.model.SourceSummary
import app.iptvplayer.core.model.SourceType
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
class SourceRegistryTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val prefs = context.getSharedPreferences("iptv", Context.MODE_PRIVATE)
    private val file = File(context.filesDir, "sources.json")
    private val xtream = Source.Xtream("https://fixture.invalid", "fixture-user", "fixture-pass", true, "fixture-agent", "fixture-referer")
    private val playlist = Source.M3u("content://fixture/playlist", "fixture-agent", "fixture-referer")

    @Before fun setup() = cleanup()

    @After fun cleanup() {
        prefs.edit().clear().commit()
        listOf(file, File(file.path + ".bak"), File(file.path + ".new")).forEach { it.deleteRecursively() }
    }

    private fun seed(source: Source) {
        val editor = prefs.edit().clear()
        when (source) {
            is Source.M3u -> editor.putString("type", "m3u").putString("url", source.url)
                .putString("userAgent", source.userAgent).putString("referer", source.referer)
            is Source.Xtream -> editor.putString("type", "xtream").putString("server", source.server)
                .putString("user", source.user).putString("pass", source.pass).putBoolean("hls", source.hls)
                .putString("userAgent", source.userAgent).putString("referer", source.referer)
        }
        assertTrue(editor.commit())
    }

    private fun failingRegistry() = SourceRegistry(context, object : AtomicFile(file) {
        // A real staged write followed by an IO error, on both old (.bak) and new (.new) AtomicFile versions.
        override fun startWrite(): FileOutputStream = super.startWrite().also { it.close() }
    })

    @Test fun legacyXtreamMigratesOnceWithoutTouchingOtherStorage() {
        seed(xtream)
        val legacy = prefs.all
        val oldCache = File(context.filesDir, "playlist.tsv").apply { writeText("existing catalogue and timestamp") }
        val oldDatabase = context.getDatabasePath("iptv.db").apply {
            parentFile!!.mkdirs()
            writeBytes(byteArrayOf(1, 2, 3, 4)) // Opaque old catalogue/user/history bytes; the registry must never open them.
        }
        try {
            val registry = SourceRegistry(context)
            val first = registry.snapshot()
            val entry = first.entries.single()
            assertTrue(entry.source == xtream)
            assertEquals(SourceType.XTREAM, entry.type)
            assertEquals(xtream.cacheKey(), entry.legacyCacheKey)
            assertTrue(entry.legacyUserKey == xtream.userKey())
            assertEquals(entry.id, first.primaryId)
            assertEquals(SourceScope.One(entry.id), first.scope)
            assertEquals(first, registry.snapshot())
            assertEquals(first, SourceRegistry(context).snapshot())
            assertTrue(legacy == prefs.all)
            assertEquals("existing catalogue and timestamp", oldCache.readText())
            assertArrayEquals(byteArrayOf(1, 2, 3, 4), oldDatabase.readBytes())
        } finally {
            oldCache.delete()
            oldDatabase.delete()
        }
    }

    @Test fun legacyLocalM3uPreservesUriHeadersAndAliases() {
        seed(playlist)
        val state = SourceRegistry(context).snapshot()
        val entry = state.entries.single()
        assertTrue(entry.source == playlist)
        assertEquals(SourceType.M3U, entry.type)
        assertEquals(playlist.cacheKey(), entry.legacyCacheKey)
        assertTrue(entry.legacyUserKey == playlist.userKey())
        assertEquals(state, SourceRegistry(context).snapshot())
    }

    @Test fun emptyRegistryMeansSetupAndMigrationIsNotRepeated() {
        val registry = SourceRegistry(context)
        assertEquals(SourceRegistryState(), registry.snapshot())
        seed(xtream)
        assertEquals(SourceRegistryState(), SourceRegistry(context).snapshot())
        assertNull(registry.snapshot().primary)
    }

    @Test fun primaryAndAllOrOneScopeSurviveRestartIndependently() {
        val registry = SourceRegistry(context)
        val first = registry.add("First", "F", playlist)
        val second = registry.add("Second", "S", xtream)
        assertEquals(first.id, registry.snapshot().primaryId)
        assertEquals(SourceScope.One(first.id), registry.snapshot().scope)
        registry.setPrimary(second.id)
        assertEquals(SourceScope.One(first.id), registry.snapshot().scope)
        registry.select(SourceScope.All)
        assertEquals(SourceScope.All, SourceRegistry(context).snapshot().scope)
        assertEquals(second, SourceRegistry(context).snapshot().primary)
        registry.select(SourceScope.One(first.id))
        assertEquals(registry.snapshot(), SourceRegistry(context).snapshot())
    }

    @Test fun removalFallsBackToPrimaryThenNextAndLastDoesNotResurrectLegacy() {
        seed(xtream)
        val registry = SourceRegistry(context)
        val first = registry.snapshot().entries.single()
        val second = registry.add("Second", "S", playlist)
        val third = registry.add("Third", "T", playlist)
        registry.select(SourceScope.One(second.id))
        val fallback = registry.remove(second.id)
        assertEquals(first.id, fallback.primaryId)
        assertEquals(SourceScope.One(first.id), fallback.scope)
        assertEquals(listOf(first, third), fallback.entries)
        val next = registry.remove(first.id)
        assertEquals(third, next.primary)
        assertEquals(SourceScope.One(third.id), next.scope)
        assertEquals(SourceRegistryState(), registry.remove(third.id))
        assertEquals(SourceRegistryState(), SourceRegistry(context).snapshot())
        assertEquals("xtream", prefs.getString("type", null))
    }

    @Test fun removingPrimaryPreservesAnotherSelectionAndAllScope() {
        val registry = SourceRegistry(context)
        val first = registry.add("First", "F", playlist)
        val second = registry.add("Second", "S", xtream)
        registry.select(SourceScope.One(second.id))
        assertEquals(SourceScope.One(second.id), registry.remove(first.id).scope)
        val third = registry.add("Third", "T", playlist)
        registry.select(SourceScope.All)
        assertEquals(SourceScope.All, registry.remove(second.id).scope)
        assertEquals(third.id, registry.snapshot().primaryId)
        assertEquals(SourceRegistryState(), registry.remove(third.id))
    }

    @Test fun passwordFormatHeadersAndMetadataEditsKeepIdAndMigrationAliases() {
        seed(xtream)
        val registry = SourceRegistry(context)
        val old = registry.snapshot().entries.single()
        val edited = xtream.copy(pass = "changed-pass", hls = false, userAgent = "changed-agent", referer = null)
        assertNotEquals(xtream.cacheKey(), edited.cacheKey())
        val entry = registry.update(old.id, "Renamed", "R", edited)
        assertEquals(old.id, entry.id)
        assertEquals(old.legacyCacheKey, entry.legacyCacheKey)
        assertTrue(old.legacyUserKey == entry.legacyUserKey)
        assertTrue(entry.source == edited)
        assertEquals(entry, SourceRegistry(context).snapshot().entries.single())
        assertEquals(SourceScope.One(old.id), registry.snapshot().scope)

        val m3u = registry.add("Playlist", "P", playlist)
        val updated = registry.update(m3u.id, m3u.name, m3u.label, playlist.copy(userAgent = "changed-agent", referer = null))
        assertEquals(m3u.id, updated.id)
        assertEquals(2, SourceRegistry(context).snapshot().entries.size)
    }

    @Test fun cacheKeyCollisionsAndIdenticalNamesDoNotMergeSources() {
        val a = Source.M3u("https://fixture.invalid/Aa")
        val b = Source.M3u("https://fixture.invalid/BB")
        assertEquals(a.cacheKey(), b.cacheKey())
        val registry = SourceRegistry(context)
        val first = registry.add("Same", "S", a)
        val second = registry.add("Same", "S", b)
        assertNotEquals(first.id, second.id)
        assertNull(first.legacyCacheKey)
        assertNull(second.legacyCacheKey)
        assertEquals(listOf(first, second), SourceRegistry(context).snapshot().entries)
    }

    @Test fun multipleInstancesReadLatestStateBeforeEditing() {
        val first = SourceRegistry(context)
        val second = SourceRegistry(context)
        first.snapshot()
        second.snapshot()
        val a = first.add("First", "F", playlist)
        val b = second.add("Second", "S", xtream)
        first.setPrimary(b.id)
        second.select(SourceScope.All)
        assertEquals(listOf(a, b), first.snapshot().entries)
        assertEquals(b.id, first.snapshot().primaryId)
        assertEquals(SourceScope.All, first.snapshot().scope)
    }

    @Test fun failedSaveKeepsOldRecordScopeAndFileAcrossRestart() {
        seed(xtream)
        val registry = SourceRegistry(context)
        val old = registry.snapshot()
        val bytes = file.readBytes()
        val entry = old.entries.single()
        val failure = assertThrows(IOException::class.java) {
            failingRegistry().update(entry.id, "Edited", "E", xtream.copy(pass = "changed-pass"))
        }
        assertEquals("Cannot save source registry", failure.message)
        assertNull(failure.cause)
        assertEquals(old, registry.snapshot())
        assertEquals(old, SourceRegistry(context).snapshot())
        assertTrue(bytes.contentEquals(file.readBytes()))
    }

    @Test fun failedMigrationLeavesLegacyUntouchedAndCanBeRetried() {
        seed(xtream)
        val legacy = prefs.all
        assertThrows(IOException::class.java) { failingRegistry().snapshot() }
        assertTrue(legacy == prefs.all)
        assertFalse(file.exists())
        assertTrue(SourceRegistry(context).snapshot().entries.single().source == xtream)
    }

    @Test fun invalidChangesKeepTheSavedRegistry() {
        val registry = SourceRegistry(context)
        val entry = registry.add("First", "F", playlist)
        val old = registry.snapshot()
        val missing = UUID.randomUUID().toString()
        assertThrows(IllegalArgumentException::class.java) { registry.setPrimary(missing) }
        assertThrows(IllegalArgumentException::class.java) { registry.select(SourceScope.One(missing)) }
        assertThrows(IllegalArgumentException::class.java) { registry.remove(missing) }
        assertThrows(IllegalArgumentException::class.java) { registry.update(missing, "Name", "N", playlist) }
        assertThrows(IllegalArgumentException::class.java) { registry.update(entry.id, " ", "N", playlist) }
        assertThrows(IllegalArgumentException::class.java) { registry.add("Bad", "B", Source.M3u("")) }
        assertEquals(old, SourceRegistry(context).snapshot())
    }

    @Test fun credentialsNeverAppearInIdsOrRegistryDiagnosticsAndUnknownCountsStayNull() {
        seed(xtream)
        val entry = SourceRegistry(context).snapshot().entries.single()
        assertEquals(UUID.fromString(entry.id).toString(), entry.id)
        assertNotEquals(xtream.cacheKey(), entry.id)
        val summary = SourceSummary(entry)
        assertNull(summary.channels)
        assertNull(summary.movies)
        assertNull(summary.series)
        assertNull(summary.savedAt)
        val diagnostics = SourceRegistry(context).snapshot().toString() + entry + summary
        listOf(xtream.server, xtream.user, xtream.pass, xtream.userAgent!!, xtream.referer!!).forEach {
            assertFalse(diagnostics.contains(it))
            assertFalse(entry.id.contains(it))
        }
        val invalidId = assertThrows(IllegalArgumentException::class.java) {
            SourceEntry(id = xtream.pass, name = "Name", label = "N", source = xtream)
        }
        assertFalse(invalidId.toString().contains(xtream.pass))
        val corrupt = "{\"version\":\"${xtream.pass}\"}"
        file.writeText(corrupt)
        val failure = assertThrows(IOException::class.java) { SourceRegistry(context).snapshot() }
        assertEquals("Invalid source registry", failure.message)
        assertNull(failure.cause)
        assertTrue(corrupt == file.readText())
    }
}
