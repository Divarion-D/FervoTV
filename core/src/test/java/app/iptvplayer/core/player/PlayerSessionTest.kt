package app.iptvplayer.core.player

import androidx.room.Room
import app.iptvplayer.core.Repository
import app.iptvplayer.core.db.AppDb
import app.iptvplayer.core.db.PlaylistStore
import app.iptvplayer.core.db.EpgStore
import app.iptvplayer.core.model.Channel
import app.iptvplayer.core.source.cacheKey
import kotlinx.coroutines.flow.map
import android.view.SurfaceView
import android.view.View
import app.iptvplayer.core.model.Source
import app.iptvplayer.core.model.Programme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.LooperMode
import android.os.Looper
import java.time.Duration

/** Test engine: records calls, state is set by the test. */
class FakeEngine : PlaybackEngine {
    val calls = mutableListOf<String>()
    var item: PlayItem? = null
    var subtitleSurface: View? = null
    override val state = MutableStateFlow(PlaybackState())
    override fun play(item: PlayItem) { this.item = item; calls += "play ${item.url}" + if (item.start > 0) " @${item.start}" else ""; state.value = state.value.copy(paused = false) }
    override fun retry() { calls += "retry" }
    override fun pause() { calls += "pause"; state.value = state.value.copy(paused = true) }
    override fun resume() { calls += "resume"; state.value = state.value.copy(paused = false) }
    override fun stop() { calls += "stop" }
    override fun setMuted(muted: Boolean) { calls += "muted $muted" }
    override fun setVolume(percent: Int) { calls += "volume $percent" }
    override fun selectAudioTrack(index: Int) { calls += "audio $index" }
    override fun selectSubtitleTrack(index: Int) { calls += "subtitle $index" }
    override fun disableSubtitles() { calls += "subtitles off" }
    override fun setAudioOffset(ms: Long) { calls += "delay $ms"; state.value = state.value.copy(audioOffsetMs = ms) }
    override fun addSubtitle(url: String, mimeType: String?, offsetMs: Long) { calls += "attach subtitle $mimeType $offsetMs" }
    override fun setSubtitleOffset(ms: Long) { calls += "subtitle offset $ms" }
    override fun selectVideoTrack(index: Int) { calls += "video $index" }
    override fun clearVideoTrackOverride() { calls += "video auto" }
    override fun setSpeed(speed: Float) { calls += "speed $speed" }
    override fun setScale(scale: VideoScale) { calls += "scale $scale" }
    override var position = 0L
    override var duration = 0L
    override fun seekTo(ms: Long) { calls += "seek $ms"; position = ms }
    override fun setVideoView(view: View?) { calls += if (view == null) "view null" else "view" }
    override fun setSubtitleView(view: View?) { subtitleSurface = view; calls += if (view == null) "subtitles view null" else "subtitles view" }
    override fun release() { calls += "release" }
    var previousHandler: (() -> Unit)? = null
    var nextHandler: (() -> Unit)? = null
    override fun setMediaNavigationHandlers(previous: (() -> Unit)?, next: (() -> Unit)?) {
        previousHandler = previous
        nextHandler = next
    }
}

@RunWith(RobolectricTestRunner::class) // a real SurfaceView for the view swap
class PlayerSessionTest {
    private val engine = FakeEngine()
    private val session = PlayerSession { engine }

    @Test fun externalSubtitleCommandsAndStateSurviveReopenAndClearOnMediaChange() {
        val movie = PlayItem("http://a/movie", live = false, key = "movie-7")
        session.setSubtitleOffset(100)
        assertEquals(emptyList<String>(), engine.calls)
        session.open(movie)
        session.setPaused(true)
        engine.position = 42_000
        session.addSubtitle("content://private/file", "text/vtt", 250)
        assertEquals("content://private/file", session.currentItem.value?.subtitleUrl)
        assertEquals("text/vtt", session.currentItem.value?.subtitleMimeType)
        assertEquals(250L, session.currentItem.value?.subtitleOffsetMs)
        listOf(-500L, 500L, 0L).forEach {
            session.setSubtitleOffset(it)
            assertEquals(it, session.currentItem.value?.subtitleOffsetMs)
            assertEquals("text/vtt", session.currentItem.value?.subtitleMimeType)
            assertEquals("content://private/file", session.currentItem.value?.subtitleUrl)
        }
        session.open(movie)
        assertEquals(1, engine.calls.count { it.startsWith("play ") })
        assertEquals(true, engine.state.value.paused)
        assertEquals(42_000L, session.position)
        assertEquals(listOf("attach subtitle text/vtt 250", "subtitle offset -500", "subtitle offset 500", "subtitle offset 0"),
            engine.calls.filter { it.startsWith("attach") || it.startsWith("subtitle offset") })
        session.open(PlayItem("http://a/next", live = false))
        assertEquals(null, session.currentItem.value?.subtitleUrl)
        assertEquals(null, session.currentItem.value?.subtitleMimeType)
        assertEquals(0L, session.currentItem.value?.subtitleOffsetMs)
        session.close()
        assertEquals(null, session.currentItem.value)
    }

    @Test fun currentItemIsObservableForTheAppLevelPlayer() {
        val item = PlayItem("http://a/live", title = "News")
        session.open(item)
        assertEquals("News", session.currentItem.value?.title)
        session.close()
        assertEquals(null, session.currentItem.value)
    }

    @Test fun reconfigureKeepsVodPositionPauseAndSessionControls() {
        val first = FakeEngine()
        val second = FakeEngine()
        val player = PlayerSession { first }
        player.open(PlayItem("http://a/film.mkv", live = false))
        first.position = 42_000
        player.setMuted(true)
        player.setSpeed(1.25f)
        player.setPaused(true)
        player.setSleepAtEnd(true)
        player.setAudioOffset(75)
        player.addSubtitle("content://sidecar", "text/vtt", -500)

        player.reconfigure { second }

        assertEquals(listOf("view null", "play http://a/film.mkv", "muted true", "speed 1.25", "pause", "delay 75", "attach subtitle text/vtt -500", "release"), first.calls)
        assertEquals("http://a/film.mkv", player.current?.url)
        assertEquals(42_000L, player.current?.start)
        assertEquals(-500L, second.item?.subtitleOffsetMs)
        assertEquals(75L, second.state.value.audioOffsetMs)
        assertEquals(true, player.sleepAtEnd.value)
        assertEquals(
            listOf("play http://a/film.mkv @42000", "muted true", "delay 75", "speed 1.25", "pause"),
            second.calls.filterNot { it == "view null" },
        )
    }

    @Test fun reconfigureKeepsPlayingAndBothOffsetsForOutputPolicy() {
        val first = FakeEngine()
        val second = FakeEngine()
        val player = PlayerSession { first }
        player.open(PlayItem("http://a/film", live = false, subtitleUrl = "content://sidecar", subtitleMimeType = "text/vtt", subtitleOffsetMs = 500))
        first.position = 12345
        player.setAudioOffset(-75)
        player.reconfigure { second }
        assertEquals(false, second.state.value.paused)
        assertEquals(-75L, second.state.value.audioOffsetMs)
        assertEquals(12345L, second.item?.start)
        assertEquals(500L, second.item?.subtitleOffsetMs)
        player.release()
    }

    @Test fun sourcePlaybackHeadersIgnoreBlanks() {
        assertEquals(
            mapOf("User-Agent" to "TV", "Referer" to "https://portal/"),
            Source.M3u("http://list", "TV", "https://portal/").playbackHeaders(),
        )
        assertEquals(emptyMap<String, String>(), Source.Xtream("http://h", "u", "p", userAgent = " ").playbackHeaders())
    }

    @Test fun trackChoicesAndAudioDelayAreRememberedPerItem() {
        val memory = PlayerMemory(RuntimeEnvironment.getApplication())
        listOf(PlayerMemory.Kind.AUDIO_TRACK, PlayerMemory.Kind.SUBTITLE_TRACK, PlayerMemory.Kind.AUDIO_DELAY).forEach(memory::reset)
        val remembered = PlayerSession(memory) { engine }
        remembered.open(PlayItem("http://a", key = "channel-7"))
        remembered.selectAudioTrack(2)
        remembered.disableSubtitles()
        remembered.setAudioOffset(75)

        assertEquals("2", memory.get("channel-7", true, PlayerMemory.Kind.AUDIO_TRACK))
        assertEquals("-1", memory.get("channel-7", true, PlayerMemory.Kind.SUBTITLE_TRACK))
        assertEquals("75", memory.get("channel-7", true, PlayerMemory.Kind.AUDIO_DELAY))

        val secondEngine = FakeEngine()
        PlayerSession(memory) { secondEngine }.open(PlayItem("http://new-url", key = "channel-7"))
        assertEquals(2, secondEngine.item?.rememberedAudioTrack)
        assertEquals(-1, secondEngine.item?.rememberedSubtitleTrack)
        assertEquals(listOf("view null", "play http://new-url", "delay 75"), secondEngine.calls)
    }

    @Test fun currentVideoQualityDelegatesWithoutBeingRemembered() {
        session.open(PlayItem("http://adaptive.m3u8"))
        session.selectVideoTrack(3)
        session.clearVideoTrackOverride()
        assertEquals(listOf("view null", "play http://adaptive.m3u8", "video 3", "video auto"), engine.calls)
    }

    @Test fun workingFormatIsRestoredForLiveButNotVod() {
        val memory = PlayerMemory(RuntimeEnvironment.getApplication())
        memory.reset(PlayerMemory.Kind.FORMAT)
        memory.put("same-item", live = true, PlayerMemory.Kind.FORMAT, "application/x-mpegURL")

        val liveEngine = FakeEngine()
        PlayerSession(memory) { liveEngine }.open(PlayItem("http://a/live", key = "same-item"))
        assertEquals("application/x-mpegURL", liveEngine.item?.rememberedFormat)

        val vodEngine = FakeEngine()
        PlayerSession(memory) { vodEngine }.open(PlayItem("http://a/movie", key = "same-item", live = false))
        assertEquals(null, vodEngine.item?.rememberedFormat)
    }

    @Test fun mediaPreviousAndNextHandlersReachTheEngine() {
        var previous = 0
        var next = 0
        session.setMediaNavigationHandlers({ previous++ }, { next++ })
        engine.previousHandler?.invoke()
        engine.nextHandler?.invoke()
        session.setMediaNavigationHandlers(null, null)
        assertEquals(1, previous)
        assertEquals(1, next)
        assertEquals(null, engine.previousHandler)
        assertEquals(null, engine.nextHandler)
    }

    @Test fun rememberedScaleAndVolumeAreAppliedAndUpdatedForTheCurrentItem() {
        val memory = PlayerMemory(RuntimeEnvironment.getApplication())
        memory.reset(PlayerMemory.Kind.SCALE)
        memory.reset(PlayerMemory.Kind.VOLUME)
        memory.put("movie-42", live = false, PlayerMemory.Kind.SCALE, VideoScale.FILL.name)
        memory.put("movie-42", live = false, PlayerMemory.Kind.VOLUME, "125")
        val remembered = PlayerSession(memory) { engine }

        remembered.open(PlayItem("http://a/film.mp4", key = "movie-42", live = false))
        remembered.setScale(VideoScale.RATIO_4_3)
        remembered.setVolume(75)

        assertEquals(
            listOf("view null", "play http://a/film.mp4", "scale FILL", "volume 125", "scale RATIO_4_3", "volume 75"),
            engine.calls,
        )
        assertEquals(VideoScale.RATIO_4_3.name, memory.get("movie-42", live = false, PlayerMemory.Kind.SCALE))
        assertEquals("75", memory.get("movie-42", live = false, PlayerMemory.Kind.VOLUME))
    }

    @Test
    @LooperMode(LooperMode.Mode.PAUSED)
    fun sleepTimerStopsAtTheDeadlineEvenBetweenTicks() {
        session.open(PlayItem("http://a/film.mp4", live = false))
        session.setSleepTimer(1_500)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1_499))
        assertEquals("http://a/film.mp4", session.current?.url)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1))
        assertEquals(null, session.current)
        assertEquals(null, session.sleepRemainingMs.value)
        assertEquals(listOf("view null", "play http://a/film.mp4", "stop"), engine.calls)
    }

    @Test
    @LooperMode(LooperMode.Mode.PAUSED)
    fun sleepTimerCanBeReplacedAndCancelledWithoutStoppingPlayback() {
        session.open(PlayItem("http://a/1.ts"))
        session.setSleepTimer(1_000)
        session.setSleepTimer(3_000)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        assertEquals(2_000L, session.sleepRemainingMs.value)
        session.setSleepTimer(null)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(4))
        assertEquals("http://a/1.ts", session.current?.url)
        assertEquals(null, session.sleepRemainingMs.value)
        assertEquals(listOf("view null", "play http://a/1.ts"), engine.calls)
    }

    @Test fun sleepAtEndIsConsumedOnceAndSuppressesAutoNext() {
        session.open(PlayItem("http://a/episode.mp4", live = false))
        session.setSleepAtEnd(true)
        assertEquals(true, session.sleepAtEnd.value)
        assertEquals(true, session.consumeSleepAtEnd())
        assertEquals(false, session.consumeSleepAtEnd())
        assertEquals(false, session.sleepAtEnd.value)
        assertEquals(listOf("view null", "play http://a/episode.mp4"), engine.calls)
    }

    @Test
    @LooperMode(LooperMode.Mode.PAUSED)
    fun programmeObservationSurvivesScreenExitAndEnablesNextProgrammeTimer() {
        val first = Programme(0, 1_000, "First")
        val next = Programme(1_000, 2_000, "Next")
        val programmes = MutableStateFlow<Programme?>(first)
        session.open(PlayItem("http://a/1.ts"))
        val screenScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        screenScope.launch { session.observeProgramme("http://a/1.ts", programmes) }
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(first, session.programme.value)
        screenScope.cancel()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        programmes.value = next
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(next, session.programme.value)
        assertEquals(true, session.setSleepAtProgrammeEnd(1_000))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        assertEquals(null, session.current)
        assertEquals(0, programmes.subscriptionCount.value)
        session.release()
    }

    @Test
    @LooperMode(LooperMode.Mode.PAUSED)
    fun programmeObservationReopensSourceOnShiftChangeAfterScreenExit() {
        val context = RuntimeEnvironment.getApplication()
        val db = Room.inMemoryDatabaseBuilder(context, AppDb::class.java).allowMainThreadQueries().build()
        val repo = Repository(context, db)
        val originalSettings = repo.settings
        val screenScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        try {
            repo.settings = originalSettings.copy(epgShift = 0)
            val source = Source.M3u("http://epg-test/list.m3u")
            val channel = Channel("Test", "http://a/1.ts", "Test")
            val now = System.currentTimeMillis()
            val previous = Programme(now - 7_200_000, now - 30_000, "Previous")
            val current = Programme(now - 30_000, now + 3_600_000, "Current")
            PlaylistStore(db).import(source.cacheKey()) { it.channel(channel) }
            EpgStore(db).storeShortEpg(channel.key, listOf(previous, current), now)
            session.open(PlayItem(channel.url, key = channel.key))
            // Construct once: the same Repository flow must react without a screen recreating it.
            val programmes = repo.airing(source, channel.key).map { it.now }
            screenScope.launch { session.observeProgramme(channel.key, programmes) }
            fun awaitProgramme(title: String) {
                val deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(5)
                while (session.programme.value?.title != title && System.nanoTime() < deadline) {
                    shadowOf(Looper.getMainLooper()).idle()
                    Thread.sleep(10) // Room reads run on IO; virtual main time stays unchanged.
                }
                assertEquals(title, session.programme.value?.title)
            }
            awaitProgramme("Current")
            session.setSleepAtProgrammeEnd(now)
            val armed = session.sleepRemainingMs.value
            screenScope.cancel()
            repo.settings = repo.settings.copy(epgShift = 60)
            awaitProgramme("Previous")
            assertEquals(previous.stop + 3_600_000, session.programme.value?.stop)
            assertEquals(armed, session.sleepRemainingMs.value)
            session.setSleepTimer(null)
            assertEquals(true, session.setSleepAtProgrammeEnd(now))
            assertEquals(previous.stop + 3_600_000 - now, session.sleepRemainingMs.value)
        } finally {
            screenScope.cancel()
            session.release()
            shadowOf(Looper.getMainLooper()).idle()
            repo.settings = originalSettings
            db.close()
        }
    }

    @Test
    @LooperMode(LooperMode.Mode.PAUSED)
    fun programmeObservationCancelsOnChannelChangeCloseAndRelease() {
        val programmes = MutableStateFlow<Programme?>(Programme(0, 2_000, "Now"))
        session.open(PlayItem("http://a/1.ts"))
        session.observeProgramme("http://a/1.ts", programmes)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, programmes.subscriptionCount.value)
        session.open(PlayItem("http://a/2.ts"))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(0, programmes.subscriptionCount.value)
        assertEquals(null, session.programme.value)
        session.observeProgramme("http://a/1.ts", programmes)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(0, programmes.subscriptionCount.value)
        session.observeProgramme("http://a/2.ts", programmes)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, programmes.subscriptionCount.value)
        session.close()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(0, programmes.subscriptionCount.value)
        session.open(PlayItem("http://a/2.ts"))
        session.observeProgramme("http://a/2.ts", programmes)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, programmes.subscriptionCount.value)
        session.release()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(0, programmes.subscriptionCount.value)
        assertEquals(null, session.programme.value)
    }

    @Test
    @LooperMode(LooperMode.Mode.PAUSED)
    fun programmeTimerStopsAtCapturedEndAndIgnoresLaterEpgChanges() {
        session.open(PlayItem("http://a/1.ts"))
        session.updateProgramme("http://a/1.ts", app.iptvplayer.core.model.Programme(0, 2_500, "Now"))
        assertEquals(true, session.setSleepAtProgrammeEnd(1_000))
        assertEquals(true, session.sleepAtProgrammeEnd.value)
        session.updateProgramme("http://a/1.ts", app.iptvplayer.core.model.Programme(0, 9_000, "Updated"))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1_499))
        assertEquals("http://a/1.ts", session.current?.url)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1))
        assertEquals(null, session.current)
        assertEquals(false, session.consumeSleepAtEnd())
        session.release()
    }

    @Test
    @LooperMode(LooperMode.Mode.PAUSED)
    fun programmeTimerCancelsOnChannelChangeButMinutesTimerSurvives() {
        session.open(PlayItem("http://a/1.ts"))
        session.updateProgramme("http://a/1.ts", app.iptvplayer.core.model.Programme(0, 2_000, "Now"))
        session.setSleepAtProgrammeEnd(1_000)
        session.open(PlayItem("http://a/2.ts"))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
        assertEquals("http://a/2.ts", session.current?.url)
        assertEquals(null, session.programme.value)
        assertEquals(false, session.sleepAtProgrammeEnd.value)
        assertEquals(null, session.sleepRemainingMs.value)
        session.setSleepTimer(1_000)
        session.open(PlayItem("http://a/3.ts"))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        assertEquals(null, session.current)
        session.release()
    }

    @Test
    @LooperMode(LooperMode.Mode.PAUSED)
    fun programmeTimerRejectsUnknownStaleFutureAndWrongChannelEpg() {
        session.open(PlayItem("http://a/1.ts"))
        assertEquals(false, session.setSleepAtProgrammeEnd(1_000))
        session.updateProgramme("other", app.iptvplayer.core.model.Programme(0, 2_000, "Other"))
        assertEquals(false, session.setSleepAtProgrammeEnd(1_000))
        session.updateProgramme("http://a/1.ts", app.iptvplayer.core.model.Programme(0, 1_000, "Stale"))
        assertEquals(false, session.setSleepAtProgrammeEnd(1_000))
        session.updateProgramme("http://a/1.ts", app.iptvplayer.core.model.Programme(1_001, 2_000, "Future"))
        assertEquals(false, session.setSleepAtProgrammeEnd(1_000))
        session.setSleepAtEnd(true)
        assertEquals(false, session.sleepAtEnd.value)
        session.release()
    }

    @Test
    @LooperMode(LooperMode.Mode.PAUSED)
    fun programmeTimerCanBeReplacedCancelledAndPreservedOnEngineReconfigure() {
        session.open(PlayItem("http://a/1.ts"))
        session.updateProgramme("http://a/1.ts", app.iptvplayer.core.model.Programme(0, 2_000, "Now"))
        session.setSleepTimer(500)
        session.setSleepAtProgrammeEnd(1_000)
        val replacement = FakeEngine()
        session.reconfigure { replacement }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500))
        assertEquals("http://a/1.ts", session.current?.url)
        session.setSleepTimer(null)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        assertEquals("http://a/1.ts", session.current?.url)
        session.setSleepAtProgrammeEnd(1_000)
        session.setSleepTimer(2_000)
        session.open(PlayItem("http://a/movie", live = false))
        session.setSleepAtEnd(true)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3))
        assertEquals("http://a/movie", session.current?.url)
        assertEquals(true, session.consumeSleepAtEnd())
        session.release()
    }

    @Test
    @LooperMode(LooperMode.Mode.PAUSED)
    fun closingTheSessionRemovesTheOldTimerBeforeAnotherChannel() {
        session.open(PlayItem("http://a/1.ts"))
        session.setSleepTimer(1_000)
        session.close()
        session.open(PlayItem("http://a/2.ts"))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
        assertEquals("http://a/2.ts", session.current?.url)
        assertEquals(null, session.sleepRemainingMs.value)
        assertEquals(listOf("view null", "play http://a/1.ts", "stop", "view null", "play http://a/2.ts"), engine.calls)
    }

    @Test
    fun liveIsReleasedInBackgroundAndStartsAgainInFront() {
        session.open(PlayItem("http://a/1.ts"))
        session.background()
        session.foreground()
        assertEquals(listOf("view null", "play http://a/1.ts", "stop", "view null", "play http://a/1.ts"), engine.calls)
    }

    @Test
    fun repeatedLiveBackgroundForegroundKeepsTheSameStream() {
        session.open(PlayItem("http://a/1.ts"))
        repeat(2) {
            session.background()
            session.foreground()
        }

        assertEquals(
            listOf("view null", "play http://a/1.ts", "stop", "view null", "play http://a/1.ts", "stop", "view null", "play http://a/1.ts"),
            engine.calls,
        )
        assertEquals("http://a/1.ts", session.current?.url)
    }

    @Test
    fun nonLivePausesAndContinues() {
        session.open(PlayItem("http://a/film.mp4", live = false))
        session.background()
        session.foreground()
        assertEquals(listOf("view null", "play http://a/film.mp4", "pause", "resume"), engine.calls)
    }

    @Test
    fun explicitVodPauseRemainsPausedThroughBackgroundForegroundSequence() {
        session.open(PlayItem("http://a/film.mp4", live = false))
        session.setPaused(true)
        session.background()
        session.foreground()

        assertEquals(listOf("view null", "play http://a/film.mp4", "pause", "pause"), engine.calls)
        assertEquals("http://a/film.mp4", session.current?.url)
    }

    @Test
    fun closingWhileBackgroundedPreventsAStaleForegroundResume() {
        session.open(PlayItem("http://a/1.ts"))
        session.background()
        session.close()
        session.foreground()

        assertEquals(listOf("view null", "play http://a/1.ts", "stop", "stop"), engine.calls)
        assertEquals(null, session.current)
    }

    @Test
    fun foregroundWithoutBackgroundIsANoOp() {
        session.open(PlayItem("http://a/1.ts"))
        session.foreground() // the screen's first ON_START
        assertEquals(listOf("view null", "play http://a/1.ts"), engine.calls)
    }

    @Test
    fun explicitPauseAndPlayNeverToggleOrReopenTheItem() {
        session.setPaused(true)
        session.setPaused(false)
        assertEquals(emptyList<String>(), engine.calls)
        session.open(PlayItem("http://a/film.mp4", live = false))
        engine.position = 12_000L
        repeat(2) { session.setPaused(false) }
        assertEquals(false, engine.state.value.paused)
        repeat(2) { session.setPaused(true) }
        assertEquals(true, engine.state.value.paused)
        assertEquals(12_000L, session.position)
        assertEquals(1, engine.calls.count { it.startsWith("play ") })
    }

    @Test
    fun togglePauseRetryAndClose() {
        session.togglePause() // nothing open: ignored
        session.retry()
        session.open(PlayItem("http://a/1.ts"))
        session.togglePause()
        session.togglePause()
        session.retry()
        session.close()
        session.foreground() // closed: nothing to continue
        assertEquals(listOf("view null", "play http://a/1.ts", "pause", "resume", "retry", "stop"), engine.calls)
    }

    @Test
    fun engineIsCreatedOnFirstUseOnly() {
        var created = 0
        val lazy = PlayerSession { created++; FakeEngine() }
        lazy.close()
        lazy.release()
        assertEquals(0, created)
        lazy.open(PlayItem("http://a/1.ts"))
        lazy.open(PlayItem("http://a/2.ts"))
        assertEquals(1, created)
    }

    @Test
    fun sameItemGoesOnWithoutRestart() {
        session.open(PlayItem("http://a/1.ts")) // preview
        session.open(PlayItem("http://a/1.ts")) // full screen: the same stream
        engine.state.value = engine.state.value.copy(error = PlaybackError(PlaybackError.Kind.Network, "x"))
        session.open(PlayItem("http://a/1.ts")) // after an error it starts again
        session.open(PlayItem("http://a/2.ts"))
        assertEquals(listOf("view null", "play http://a/1.ts", "view null", "play http://a/1.ts", "view null", "play http://a/2.ts"), engine.calls)
        assertEquals("http://a/2.ts", session.current?.url)
    }

    @Test
    fun filmStartsAtItsPositionAndSeeks() {
        session.seekTo(5_000) // nothing open: ignored
        assertEquals(0, session.position)
        session.open(PlayItem("http://a/film.mp4", live = false, start = 754_000))
        session.seekTo(-3) // never before the start
        session.seekTo(764_000)
        assertEquals(764_000, session.position)
        session.close()
        assertEquals(0, session.position)
        assertEquals(listOf("view null", "play http://a/film.mp4 @754000", "seek 0", "seek 764000", "stop"), engine.calls)
    }

    @Test
    fun viewsSwapInAnyOrder() {
        val ctx = RuntimeEnvironment.getApplication()
        val preview = SurfaceView(ctx)
        val full = SurfaceView(ctx)
        session.setVideoView(preview)
        session.setVideoView(full) // full screen attached first...
        session.releaseVideoView(preview) // ...then the preview goes: the picture stays on full screen
        session.releaseVideoView(full)
        assertEquals(listOf("view", "view", "view null"), engine.calls)
    }

    @Test
    fun subtitleViewsRestoreOnlyStillLiveOwners() {
        val ctx = RuntimeEnvironment.getApplication()
        val preview = View(ctx)
        val pip = View(ctx)
        session.setSubtitleView(preview)
        repeat(2) {
            session.setSubtitleView(pip)
            session.setSubtitleView(pip)
            session.releaseSubtitleView(pip)
            assertEquals(preview, engine.subtitleSurface)
        }
        session.setSubtitleView(pip)
        session.releaseSubtitleView(preview)
        assertEquals(pip, engine.subtitleSurface)
        session.releaseSubtitleView(pip)
        assertEquals(null, engine.subtitleSurface)
        session.setSubtitleView(preview)
        session.setSubtitleView(null)
        session.releaseSubtitleView(preview)
        assertEquals(null, engine.subtitleSurface)
        session.release()
    }

    @Test
    fun subtitleViewsSwapInAnyOrder() {
        val ctx = RuntimeEnvironment.getApplication()
        val preview = View(ctx)
        val full = View(ctx)
        session.setSubtitleView(preview)
        session.setSubtitleView(full)
        session.releaseSubtitleView(preview)
        session.releaseSubtitleView(full)
        assertEquals(listOf("subtitles view", "subtitles view", "subtitles view null"), engine.calls)
    }

    @Test
    fun channelHeadersTravelWithPlayItem() {
        val channel = app.iptvplayer.core.model.Channel(
            "Synthetic", "http://test/stream", "P3",
            userAgent = "FervoTV-Test", referer = "https://test.invalid/",
        )
        session.open(channel.playItem())
        assertEquals(
            mapOf("User-Agent" to "FervoTV-Test", "Referer" to "https://test.invalid/"),
            session.current?.headers,
        )
    }
}
