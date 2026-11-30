package app.iptvplayer.core

import app.iptvplayer.core.backup.Backup
import app.iptvplayer.core.backup.readBackup
import app.iptvplayer.core.backup.writeBackup
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import android.content.Context
import androidx.room.Room
import app.iptvplayer.core.db.AppDb
import app.iptvplayer.core.model.SubtitleBackground
import app.iptvplayer.core.model.SubtitleColor
import app.iptvplayer.core.model.SubtitleFont
import app.iptvplayer.core.model.SubtitlePosition
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class SettingsPersistenceTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private lateinit var db: AppDb

    @Before fun setup() {
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().commit()
        db = Room.inMemoryDatabaseBuilder(context, AppDb::class.java).allowMainThreadQueries().build()
    }

    @After fun close() = db.close()

    @Test fun displayAndAudioOutputDefaultsAndPersistence() {
        val repo = Repository(context, db)
        assertEquals("", repo.settings.playerDisplayMode)
        assertEquals(0, repo.settings.playerDisplayPauseMs)
        assertEquals(false, repo.settings.playerStereo)
        repo.settings = repo.settings.copy(playerDisplayMode = "1920x1080@50.0", playerDisplayPauseMs = 500, playerStereo = true)
        val restored = Repository(context, db).settings
        assertEquals("1920x1080@50.0", restored.playerDisplayMode)
        assertEquals(500, restored.playerDisplayPauseMs)
        assertEquals(true, restored.playerStereo)
        repo.settings = restored.copy(playerDisplayPauseMs = 9000)
        assertEquals(2000, Repository(context, db).settings.playerDisplayPauseMs)
    }

    @Test fun displayAndAudioOutputBackupRestoresSettingsAndReadsLegacyDefaults() {
        val repo = Repository(context, db)
        val selected = repo.settings.copy(playerDisplayMode = "1920x1080@50.0", playerDisplayPauseMs = 500, playerStereo = true)
        repo.settings = selected
        val bytes = ByteArrayOutputStream().also {
            writeBackup(it, Backup(settings = repo.settings), withPassword = false, appVersion = "test", now = 0)
        }.toByteArray()
        repo.settings = app.iptvplayer.core.model.Settings()
        repo.settings = readBackup(bytes.inputStream()).settings!!
        assertEquals(selected, Repository(context, db).settings)

        fun readSettings(json: String): app.iptvplayer.core.model.Settings {
            val archive = ByteArrayOutputStream()
            ZipOutputStream(archive).use { zip ->
                for ((name, content) in listOf(
                    "manifest.json" to """{"format":"fervo","formatVersion":1,"parts":["settings"]}""",
                    "settings.json" to json,
                )) {
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(content.toByteArray())
                    zip.closeEntry()
                }
            }
            return readBackup(archive.toByteArray().inputStream()).settings!!
        }
        val legacy = readSettings("{}")
        assertEquals("", legacy.playerDisplayMode)
        assertEquals(0, legacy.playerDisplayPauseMs)
        assertEquals(false, legacy.playerStereo)
        assertEquals(0, readSettings("""{"playerDisplayPauseMs":-1}""").playerDisplayPauseMs)
        assertEquals(2000, readSettings("""{"playerDisplayPauseMs":9000}""").playerDisplayPauseMs)
    }

    @Test fun playerNetworkAndQualitySettingsSurviveRepositoryRecreation() {
        val repo = Repository(context, db)
        repo.settings = repo.settings.copy(
            playerMinBufferSeconds = 15,
            playerMaxBufferSeconds = 90,
            playerPrebufferSeconds = 10,
            playerMaxVideoHeight = 1080,
            playerAudioDelayMs = -75,
            playerSoftwareAudio = true,
            playerSubtitleEmbeddedStyles = false,
            playerSubtitleFont = SubtitleFont.MONO,
            playerSubtitleSize = 150,
            playerSubtitleColor = SubtitleColor.CYAN,
            playerSubtitleBackground = SubtitleBackground.BLACK,
            playerSubtitlePosition = SubtitlePosition.TOP,
            playerNightMode = true,
            playerNormalizeVolume = true,
            playerVerboseLogging = true,
            playerMeasuredMetrics = true,
            playerExternalLive = true,
            playerExternalMovies = true,
            playerExternalSeries = true,
            playerSeekSeconds = 30,
        )

        val restored = Repository(context, db).settings
        assertEquals(15, restored.playerMinBufferSeconds)
        assertEquals(90, restored.playerMaxBufferSeconds)
        assertEquals(10, restored.playerPrebufferSeconds)
        assertEquals(1080, restored.playerMaxVideoHeight)
        assertEquals(-75, restored.playerAudioDelayMs)
        assertEquals(true, restored.playerSoftwareAudio)
        assertEquals(false, restored.playerSubtitleEmbeddedStyles)
        assertEquals(SubtitleFont.MONO, restored.playerSubtitleFont)
        assertEquals(150, restored.playerSubtitleSize)
        assertEquals(SubtitleColor.CYAN, restored.playerSubtitleColor)
        assertEquals(SubtitleBackground.BLACK, restored.playerSubtitleBackground)
        assertEquals(SubtitlePosition.TOP, restored.playerSubtitlePosition)
        assertEquals(true, restored.playerNightMode)
        assertEquals(true, restored.playerNormalizeVolume)
        assertEquals(true, restored.playerVerboseLogging)
        assertEquals(true, restored.playerMeasuredMetrics)
        assertEquals(true, restored.playerExternalLive)
        assertEquals(true, restored.playerExternalMovies)
        assertEquals(true, restored.playerExternalSeries)
        assertEquals(30, restored.playerSeekSeconds)
    }
}
