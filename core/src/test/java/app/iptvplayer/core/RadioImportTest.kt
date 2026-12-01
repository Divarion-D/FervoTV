package app.iptvplayer.core

import android.net.Uri
import androidx.room.Room
import app.iptvplayer.core.db.AppDb
import app.iptvplayer.core.db.PlaylistStore
import app.iptvplayer.core.model.Source
import app.iptvplayer.core.player.playItem
import app.iptvplayer.core.source.cacheKey
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RadioImportTest {
    @Test fun explicitRadioSurvivesRepositoryRefreshAndStableIdentity() = runBlocking {
        val ctx = RuntimeEnvironment.getApplication()
        val source = Source.M3u("content://radio/import.m3u")
        var text = "#EXTM3U\n" + listOf("radio=\"true\"", "radio=\"1\"", "type=\"radio\"", "tvg-type=\"radio\"", "radio=\"false\"", "")
            .mapIndexed { i, attr -> "#EXTINF:-1 $attr group-title=\"Stations\",Radio $i\nhttps://fixture/radio/$i.mp3\n" }.joinToString("")
        shadowOf(ctx.contentResolver).registerInputStreamSupplier(Uri.parse(source.url)) { text.byteInputStream() }
        val db = Room.inMemoryDatabaseBuilder(ctx, AppDb::class.java).allowMainThreadQueries().build()
        try {
            val repo = Repository(ctx, db)
            assertEquals(6, repo.load(source))
            val first = PlaylistStore(db).allChannels(source.cacheKey()).toList()
            assertEquals(listOf(true, true, true, true, false, false), first.map { it.radio })
            assertEquals(first.map { it.radio }, first.map { it.playItem().radio })
            text = text.replace("radio=\"true\"", "radio=\"false\"")
            assertEquals(6, repo.load(source))
            val refreshed = PlaylistStore(db).allChannels(source.cacheKey()).toList()
            assertEquals(first.map { it.key }, refreshed.map { it.key })
            assertEquals(listOf(false, true, true, true, false, false), refreshed.map { it.playItem().radio })
        } finally { db.close() }
    }
}
