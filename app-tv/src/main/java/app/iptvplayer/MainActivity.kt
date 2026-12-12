package app.iptvplayer

import android.os.Bundle
import android.os.Build
import android.app.PictureInPictureParams
import android.util.Rational
import android.os.StatFs
import android.net.Uri
import android.widget.Toast
import android.content.Intent
import androidx.core.content.FileProvider
import app.iptvplayer.core.Repository
import app.iptvplayer.core.model.Source
import app.iptvplayer.core.player.ExoEngine
import app.iptvplayer.core.player.PlayerSession
import app.iptvplayer.core.player.PlaybackConfig
import app.iptvplayer.core.player.CrashLogger
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.foundation.shape.RoundedCornerShape
import android.content.Context
import kotlinx.coroutines.delay
import app.iptvplayer.ui.DocScreen
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.iptvplayer.core.model.Settings
import app.iptvplayer.ui.Txt
import app.iptvplayer.ui.DateTime
import app.iptvplayer.ui.errorText
import app.iptvplayer.ui.label
import app.iptvplayer.ui.settingsFile
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import app.iptvplayer.ui.IconLabel
import app.iptvplayer.ui.focusRing
import androidx.compose.runtime.key
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.iptvplayer.ui.AppTheme
import app.iptvplayer.ui.BgTask
import app.iptvplayer.ui.LiveScreen
import app.iptvplayer.ui.LibraryScreen
import app.iptvplayer.ui.librarySummary
import app.iptvplayer.core.db.EpgSource
import app.iptvplayer.core.db.LibraryState
import app.iptvplayer.core.model.VodKind
import app.iptvplayer.ui.PhoneNav
import app.iptvplayer.ui.PlaybackOverlay
import app.iptvplayer.ui.Section
import app.iptvplayer.ui.isWideLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.saveable.rememberSaveable
import app.iptvplayer.core.Defaults
import app.iptvplayer.core.net.onlineFlow
import app.iptvplayer.core.update.AppRelease
import app.iptvplayer.core.update.checkLatestRelease
import app.iptvplayer.core.net.httpStream
import androidx.compose.runtime.collectAsState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import app.iptvplayer.ui.SettingsScreen
import app.iptvplayer.ui.LiveManagementScreen
import app.iptvplayer.ui.HomeScreen
import app.iptvplayer.ui.SearchScreen
import app.iptvplayer.ui.MoreScreen
import app.iptvplayer.ui.Jump
import app.iptvplayer.ui.kind
import app.iptvplayer.ui.playJump
import app.iptvplayer.core.home.ContinueItem
import app.iptvplayer.core.model.StartScreen
import app.iptvplayer.ui.SourcesRoute
import app.iptvplayer.ui.SourceEditor
import app.iptvplayer.ui.SourceAccountState
import app.iptvplayer.ui.SourceSelector
import app.iptvplayer.ui.LocalSourceLabels
import app.iptvplayer.ui.LocalCategoryKind
import app.iptvplayer.ui.LocalSourceControls
import app.iptvplayer.ui.sourceLabels
import app.iptvplayer.core.model.SourceScope
import androidx.compose.runtime.CompositionLocalProvider
import kotlin.coroutines.cancellation.CancellationException

internal fun shouldOfferContinueInBackground(source: Source, state: LibraryState?): Boolean =
    source is Source.Xtream && state is LibraryState.Running

/** Recheck after reconnect: a manual refresh may already have satisfied the schedule. */
internal suspend fun runPlaylistSchedule(online: Flow<Boolean>, waitMs: suspend () -> Long?, refresh: suspend () -> Unit) {
    while (true) {
        val wait = waitMs() ?: return
        if (wait > 0) {
            delay(wait)
        } else {
            online.first { it }
            if ((waitMs() ?: return) <= 0) refresh()
        }
    }
}

internal class SourceRefreshQueue {
    private val lock = Mutex()

    suspend fun run(source: Source, currentSource: () -> Source?, refresh: suspend () -> Unit) {
        lock.withLock { if (source == currentSource()) refresh() }
    }
}

@Composable
internal fun BackgroundStatusFrame(state: LibraryState?, online: Boolean, showStatus: Boolean, content: @Composable () -> Unit) {
    val visible = showStatus && (state is LibraryState.Running || !online)
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        // The footer owns the bottom inset; screen navigation must not reserve it a second time.
        Box(Modifier.weight(1f).fillMaxWidth().then(
            if (visible) Modifier.consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)) else Modifier,
        )) { content() }
        if (visible) BackgroundStatus(state, online, Modifier
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .padding(8.dp))
    }
}

@Composable
internal fun BackgroundStatus(state: LibraryState?, online: Boolean, modifier: Modifier = Modifier) {
    val running = state as? LibraryState.Running
    if (running == null && online) return
    Surface(modifier, shape = RoundedCornerShape(16.dp), tonalElevation = 3.dp) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (running != null) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            Text(if (running != null) stringResource(R.string.background_import_count, running.count)
                else stringResource(R.string.background_offline), style = MaterialTheme.typography.bodySmall)
        }
    }
}

internal fun epgScheduleKey(sources: List<EpgSource>) = sources.map { Triple(it.id, it.refresh, it.refreshDays) }

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
internal suspend fun runEpgSchedule(repo: Repository, online: Flow<Boolean>, refresh: suspend () -> Unit) {
    while (true) {
        combine(repo.epgSources().map(::epgScheduleKey).distinctUntilChanged(), online) { _, connected -> connected }
            .transformLatest { connected ->
                if (connected) {
                    val wait = repo.epgWaitMs()
                    if (wait != null) {
                        if (wait > 0) delay(wait)
                        emit(Unit)
                    }
                }
            }.first()
        // Schedule changes cancel the wait, never an import already in progress.
        refresh()
    }
}

class MainActivity : ComponentActivity() {
    // Stable across Activity recreation, while a replacement repository resets the composition.
    private var contentGeneration = 0
    private var currentPlayer: PlayerSession? = null
    private var pip by mutableStateOf(false)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (!intent.hasExtra("compose") && this.intent.getBooleanExtra("compose", false)) {
            intent.putExtra("compose", true)
        }
        setIntent(intent)
        if (applyTvModeIntent(intent)) recreate()
    }

    override fun onStart() {
        super.onStart()
        currentPlayer?.foreground()
    }

    override fun onStop() {
        if (Build.VERSION.SDK_INT < 26 || !isInPictureInPictureMode) currentPlayer?.background()
        super.onStop()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT >= 26 && currentPlayer?.current != null &&
            currentPlayer?.state?.value?.videoEnabled == true &&
            packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)
        ) {
            // OEMs can reject PiP even when the feature is advertised.
            runCatching { enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build()) }
        }
    }

    override fun onPictureInPictureModeChanged(inPictureInPicture: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(inPictureInPicture, newConfig)
        pip = inPictureInPicture
        if (!inPictureInPicture && !lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) currentPlayer?.background()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Always-dark UI: light system bar icons regardless of the system theme. Screens pad themselves with
        // safeDrawingPadding; the player stays full-bleed.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        applyTvModeIntent(intent)
        if (BuildConfig.BUILD_TYPE in listOf("debug", "uiTest")) {
            val realDeviceMode = (getSystemService(Context.UI_MODE_SERVICE) as android.app.UiModeManager).currentModeType
            android.util.Log.i("TvMode", "realDeviceMode=$realDeviceMode effectiveAppMode=${if (isTv()) "tv" else "phone"}")
        }
        CrashLogger.install(applicationContext)
        val repo = Repository(applicationContext)
        // Android 13+: the language may have been changed in the system's app settings (UI-022).
        platformLanguage(this)?.let { if (it != repo.settings.language) repo.settings = repo.settings.copy(language = it) }
        if (app.iptvplayer.web.DesignActivity.shouldLaunch(intent)) {
            try {
                startActivity(Intent(this, app.iptvplayer.web.DesignActivity::class.java))
                finish()
                return
            } catch (_: RuntimeException) {
                // A missing/disabled host must leave the existing Compose entry usable.
                intent.putExtra("compose", true)
            }
        }
        showApp(repo)
        // The root Surface paints the whole screen anyway: a window background under it is one more full-screen fill per frame.
        window.setBackgroundDrawable(null)
    }

    internal fun showApp(repo: Repository) {
        val generation = ++contentGeneration
        setContent {
            key(generation) {
                var language by remember { mutableStateOf(repo.settings.language) }
                Localized(language) {
                    AppTheme {
                        Surface(Modifier.fillMaxSize()) { App(repo, onLanguage = { language = it }, onPlayer = { currentPlayer = it }, pictureInPicture = pip) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun App(repo: Repository, onLanguage: (String) -> Unit, onPlayer: (PlayerSession?) -> Unit = {}, pictureInPicture: Boolean = false, connectivity: Flow<Boolean>? = null, automaticUpdateCheck: Boolean = BuildConfig.ENABLE_AUTOMATIC_UPDATE_CHECK) {
    val registry by repo.sources.collectAsState()
    val summaries by remember(repo) { repo.sourceSummaries() }.collectAsState(emptyList())
    val source by rememberUpdatedState(registry.primary?.source)
    var sourcesOpen by rememberSaveable { mutableStateOf(repo.sources.value.entries.isEmpty()) }
    var deferredPasswords by remember { mutableStateOf<Set<String>>(emptySet()) }
    val passwordEntry = registry.entries.firstOrNull { (it.source as? Source.Xtream)?.pass?.isBlank() == true && it.id !in deferredPasswords }
    val askPassword = passwordEntry != null
    var passwordSaving by remember { mutableStateOf(false) }
    var passwordFailed by remember { mutableStateOf(false) }
    var passwordAccount by remember { mutableStateOf(SourceAccountState()) }
    LaunchedEffect(passwordEntry?.id) { passwordAccount = SourceAccountState(); passwordFailed = false }
    var ready by remember { mutableStateOf(false) } // the source's channels are saved in the database
    var initialLibraryReady by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Exception?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var settings by remember { mutableStateOf(repo.settings) }
    var settingsOpen by remember { mutableStateOf(false) }
    var liveManagement by rememberSaveable { mutableStateOf(false) }
    var liveManagementCategory by rememberSaveable { mutableStateOf<String?>(null) }
    var logoStatus by remember { mutableStateOf<Txt?>(null) }
    var logosFound by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    val refreshQueue = remember { SourceRefreshQueue() }
    var playlistStatus by remember { mutableStateOf<Txt?>(null) }
    var refreshRequest by remember { mutableIntStateOf(0) }
    var task by remember { mutableStateOf<BgTask?>(null) } // what runs in the background (UI-015)
    val ctx = LocalContext.current
    val onlineFlow = remember(connectivity) { connectivity ?: onlineFlow(ctx.applicationContext) }
    val online by onlineFlow.collectAsState(initial = false)
    val libraryState by repo.libraryState.collectAsState()
    val scope = rememberCoroutineScope()
    var logoJob by remember { mutableStateOf<Job?>(null) }
    var lastAttempt by remember { mutableLongStateOf(0L) } // last playlist refresh tried in this run
    // Screens keep their state (filters, scroll, focused row) while another screen is open on top of them.
    val screens = rememberSaveableStateHolder()
    // «Эфир» as the list or the programme grid (LIVE-022: the setting picks how it opens).
    var guide by rememberSaveable { mutableStateOf(repo.settings.liveGuide) }
    // The section on screen (UI-007); the app opens on the home screen or «Эфир» (HOME-001, the setting).
    val startSection = if (settings.homeVisible && settings.startScreen == StartScreen.HOME) Section.Home else Section.Live
    var section by rememberSaveable { mutableStateOf(startSection) }
    // «Фильмы» / «Сериалы» are shown only when the source has them (VOD-001, UI-007).
    val kinds by remember(repo) { repo.libraryKinds() }.collectAsState(initial = null)
    val libraryKinds = kinds.orEmpty()
    LaunchedEffect(kinds, settings.homeVisible) {
        if (!settings.homeVisible && section == Section.Home) section = Section.Live
    }
    val wide = isWideLayout()
    // HOME-002/006/012: a section opened on one item, and where Back from there goes.
    var jump by remember { mutableStateOf<Jump?>(null) }
    var backTo by rememberSaveable { mutableStateOf<Section?>(null) }
    val shown = if (section == Section.Live && guide) Section.Guide else section

    /** To section [s]; with [j] opened on one item, Back returning to [from]. */
    fun go(s: Section, j: Jump? = null, from: Section? = null) {
        val target = if (s == Section.Home && !settings.homeVisible) Section.Live else s
        if (target == Section.Live || target == Section.Guide) {
            guide = target == Section.Guide
            section = Section.Live
        } else section = target
        jump = j
        backTo = from
    }

    fun jumpTo(s: Section, j: Jump) = go(s, j, from = shown)

    // HOME-006: what «Продолжить» starts, for the top bars.
    val continueItem by remember(repo) { repo.quickContinue() }.collectAsState(initial = null)
    val onContinue: (ContinueItem) -> Unit = { item -> item.playJump().let { (s, j) -> jumpTo(s, j) } }
    // Back at a section's root: where a jump came from; on a phone the start section; else the screen's own double Back.
    val sectionBack: (() -> Unit)? = backTo?.let { b -> { go(b) } } ?: if (!wide && shown != startSection) ({ go(startSection) }) else null

    // One playback session above the screens (spec 01 §6.3); released with the activity.
    fun newPlayerEngine() = ExoEngine(
        ctx.applicationContext,
        PlaybackConfig(
            giveUpAfterMs = settings.playerGiveUpSeconds * 1_000L,
            reconnectAttempts = settings.playerReconnectAttempts,
            defaultVolume = settings.playerVolume,
            audioOnly = settings.playerAudioOnly,
            preferredAudioLanguages = settings.playerAudioLanguages.split(',').map(String::trim).filter(String::isNotEmpty),
            preferSoftwareAudio = settings.playerSoftwareAudio,
            preferredSubtitleLanguages = settings.playerSubtitleLanguages.split(',').map(String::trim).filter(String::isNotEmpty),
            minBufferMs = settings.playerMinBufferSeconds * 1_000,
            maxBufferMs = maxOf(settings.playerMaxBufferSeconds, settings.playerMinBufferSeconds + 1) * 1_000,
            bufferForPlaybackMs = settings.playerPrebufferSeconds * 1_000,
            matchFrameRate = settings.playerMatchFrameRate,
            displayMode = settings.playerDisplayMode,
            displayPauseMs = settings.playerDisplayPauseMs,
            stereo = settings.playerStereo,
            maxVideoHeight = settings.playerMaxVideoHeight,
            defaultAudioDelayMs = settings.playerAudioDelayMs,
            subtitleEmbeddedStyles = settings.playerSubtitleEmbeddedStyles,
            subtitleFont = settings.playerSubtitleFont,
            subtitleSize = settings.playerSubtitleSize,
            subtitleColor = settings.playerSubtitleColor,
            subtitleBackground = settings.playerSubtitleBackground,
            subtitlePosition = settings.playerSubtitlePosition,
            nightMode = settings.playerNightMode,
            normalizeVolume = settings.playerNormalizeVolume,
            verboseLogging = settings.playerVerboseLogging,
            measuredMetrics = settings.playerMeasuredMetrics,
        ),
        window = (ctx as? android.app.Activity)?.window,
    )
    val player = remember { PlayerSession(repo.playerMemory, ::newPlayerEngine) }
    val playingItem by player.currentItem.collectAsState()
    var playbackSourceId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(settings.playerSoftwareAudio, settings.playerStereo, settings.playerDisplayMode, settings.playerDisplayPauseMs, settings.playerMatchFrameRate) { player.reconfigure(::newPlayerEngine) }
    LaunchedEffect(section) { player.close() }
    DisposableEffect(player) {
        onPlayer(player)
        onDispose {
            onPlayer(null)
            player.release()
        }
    }

    // After an update: offer "Что нового" once.
    val version = remember { installedVersion(ctx) }
    var changelogOffer by rememberSaveable { mutableStateOf(false) }
    var changelogOpen by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { changelogOffer = repo.offerChangelog(version.first, version.second) }
    fun dismissChangelog(showChanges: Boolean = false) {
        repo.acknowledgeChangelog(version.first)
        changelogOffer = false
        if (showChanges) changelogOpen = true
    }

    // BAK-009: the first slice is an explicit check with release notes; downloading/installing follows after it.
    var updateChecking by remember { mutableStateOf(false) }
    var updateInstalling by remember { mutableStateOf(false) }
    var updateStatus by remember { mutableStateOf<Txt?>(null) }
    var availableUpdate by remember { mutableStateOf<AppRelease?>(null) }
    fun checkForUpdate() {
        if (updateChecking) return
        scope.launch {
            updateChecking = true
            updateStatus = Txt(R.string.update_checking)
            availableUpdate = null
            runCatching {
                withContext(Dispatchers.IO) {
                    checkLatestRelease(version.first, Build.SUPPORTED_ABIS.toList())
                }
            }.onSuccess { release ->
                availableUpdate = release
                updateStatus = if (release == null) Txt(R.string.update_none) else Txt(R.string.update_available, release.version)
            }.onFailure { e -> updateStatus = Txt(R.string.update_failed, errorText(ctx, e)) }
            updateChecking = false
        }
    }
    fun installUpdate(release: AppRelease) {
        if (updateInstalling) return
        scope.launch {
            updateInstalling = true
            updateStatus = Txt(R.string.update_downloading)
            try {
                val file = File(ctx.cacheDir, "updates/${release.apk.name}")
                val enough = release.apk.size <= 0L || StatFs(ctx.cacheDir.path).availableBytes >= release.apk.size + (1L shl 20)
                if (!enough) {
                    updateStatus = Txt(R.string.update_no_space)
                    return@launch
                }
                withContext(Dispatchers.IO) {
                    val complete = file.isFile && file.length() > 0L && (release.apk.size <= 0L || file.length() == release.apk.size)
                    if (!complete) {
                        file.parentFile?.mkdirs()
                        httpStream(release.apk.url) { input -> file.outputStream().use { input.copyTo(it) } }
                    }
                }
                if (Build.VERSION.SDK_INT >= 26 && !ctx.packageManager.canRequestPackageInstalls()) {
                    ctx.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}")))
                    updateStatus = Txt(R.string.update_allow_install)
                    return@launch
                }
                val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
                ctx.startActivity(Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            } catch (e: Exception) {
                updateStatus = Txt(R.string.update_failed, errorText(ctx, e))
            } finally {
                updateInstalling = false
            }
        }
    }
    // BAK-009: check once when the app opens; failures stay silent here and remain visible in Settings.
    LaunchedEffect(Unit) {
        if (automaticUpdateCheck) checkForUpdate()
    }

    // Channels are shown right away; logos found in the index are stored next to them and fill in when ready.
    suspend fun loadLogos(sourceId: String) {
        val on = settings.autoLogos
        logosFound = null
        logoStatus = Txt(if (on) R.string.logos_finding else R.string.logos_off)
        if (on) task = BgTask(ctx.getString(R.string.task_logos))
        try {
            // Off: clears the stored matches.
            val (found, total) = repo.matchLogos(sourceId, settings.logoSource.takeIf { on })
            if (on) {
                logosFound = found to total
                task = BgTask(ctx.resources.getQuantityString(R.plurals.logos_found, total, found, total), ok = true)
            }
        } catch (e: CancellationException) {
            if (task?.ok == null) task = null
            throw e
        } catch (e: Exception) {
            logoStatus = Txt(R.string.logos_failed, errorText(ctx, e))
            task = BgTask(ctx.getString(R.string.task_logos_failed), ok = false)
        }
    }

    // One logo job at a time: a newer import cancels matching for the older one.
    fun startLogos(sourceId: String) {
        logoJob?.cancel()
        logoJob = scope.launch { loadLogos(sourceId) }
    }

    fun finishInitialLoad(sourceId: String) {
        playlistStatus = Txt(R.string.playlist_updated_at, DateTime(System.currentTimeMillis()))
        ready = true
        initialLibraryReady = false
        startLogos(sourceId)
    }

    /**
     * Downloads the playlist into the database. With saved channels on screen a failure only reports (they stay
     * usable offline); without them it shows the error screen.
     */
    suspend fun refresh(sourceId: String) {
        val s = repo.sourceFor(sourceId) ?: return
        refreshQueue.run(s, { repo.sources.value.primary?.takeIf { it.id == sourceId }?.source }) {
            refreshing = true
            lastAttempt = System.currentTimeMillis()
            playlistStatus = Txt(R.string.playlist_updating)
            if (ready) task = BgTask(ctx.getString(R.string.task_playlist))
            try {
                repo.loadSource(sourceId)
                if (repo.sources.value.primaryId != sourceId || repo.sourceFor(sourceId) != s) return@run
            } catch (e: CancellationException) {
                if (repo.sources.value.primaryId == sourceId && repo.sourceFor(sourceId) == s && task?.ok == null) task = null
                throw e
            } catch (e: Exception) {
                if (repo.sources.value.primaryId != sourceId || repo.sourceFor(sourceId) != s) return@run
                if (!ready) {
                    error = e
                } else {
                    playlistStatus = Txt(R.string.playlist_update_failed, errorText(ctx, e))
                    task = BgTask(ctx.getString(R.string.task_playlist_failed), ok = false)
                    withContext(Dispatchers.Main.immediate) {
                        Toast.makeText(ctx, ctx.getString(R.string.refresh_failed_toast), Toast.LENGTH_LONG).show()
                    }
                }
                return@run
            } finally {
                refreshing = false
            }
            if (ready) {
                // An M3U's films and series came with it (SRC-016): what changed in them, when there are any.
                val summary = (repo.libraryState.value as? LibraryState.Done)?.result?.takeIf { s is Source.M3u }?.let { librarySummary(ctx, it) }
                task = BgTask(summary ?: ctx.getString(R.string.task_playlist_done), ok = true)
            }
            if (!ready && shouldOfferContinueInBackground(s, repo.libraryState.value)) {
                initialLibraryReady = true
                return@run
            }
            finishInitialLoad(sourceId)
        }
    }

    // SRC-016: an Xtream library imports in the background after the channels: its progress, then what changed.
    // (An M3U's library comes with the playlist itself: its summary is the playlist's.)
    LaunchedEffect(Unit) {
        repo.libraryState.collect { st ->
            if (source !is Source.Xtream) return@collect
            task = when (st) {
                is LibraryState.Running -> task
                is LibraryState.Done -> BgTask(librarySummary(ctx, st.result) ?: ctx.getString(R.string.task_library_done), ok = true)
                is LibraryState.Failed -> BgTask(ctx.getString(R.string.task_library_failed, errorText(ctx, st.error)), ok = false)
                null -> task
            }
        }
    }

    // Logo settings changed: re-match against the saved channels.
    LaunchedEffect(settings.autoLogos, settings.logoSource) {
        if (ready) registry.primaryId?.let { startLogos(it) }
    }

    // Saved channels first, network second: the app opens instantly and still works without internet.
    // Outside the branches below so opening/cancelling the source editor doesn't reload the playlist.
    LaunchedEffect(registry.primaryId, source, attempt, askPassword, sourcesOpen) {
        if (sourcesOpen) return@LaunchedEffect
        val sourceId = registry.primaryId ?: return@LaunchedEffect
        val s = source ?: return@LaunchedEffect
        if (askPassword || (s as? Source.Xtream)?.pass?.isBlank() == true) return@LaunchedEffect
        ready = false
        initialLibraryReady = false
        error = null
        lastAttempt = 0L
        val savedAt = repo.savedAt(sourceId)
        if (savedAt == null) {
            val cachedAt = repo.sourceSummaries().first().mapNotNull { it.savedAt }.maxOrNull()
            if (cachedAt != null) {
                ready = true
                playlistStatus = Txt(R.string.playlist_saved_at, DateTime(cachedAt))
                if (!repo.refreshRequired(sourceId)) return@LaunchedEffect
            }
            // SRC-012: a new M3U link of an Xtream panel is kept as that account (with its films and series).
            val recognized = repo.recognize(s)
            if (recognized != s) {
                registry.primary?.let { repo.updateSource(it.id, it.name, it.label, recognized) }
                return@LaunchedEffect
            }
            refresh(sourceId)
            return@LaunchedEffect
        }
        ready = true
        playlistStatus = Txt(R.string.playlist_saved_at, DateTime(savedAt))
        // Logo matching starts right away, in parallel with the first frame of the grid.
        startLogos(sourceId)
    }

    LaunchedEffect(registry.entries, askPassword, sourcesOpen) {
        if (sourcesOpen || askPassword) return@LaunchedEffect
        for (entry in registry.entries) {
            if (entry.id == registry.primaryId || (entry.source as? Source.Xtream)?.pass?.isBlank() == true) continue
            if (repo.savedAt(entry.id) == null) {
                try { repo.loadSource(entry.id) }
                catch (e: CancellationException) { throw e }
                catch (_: Exception) { task = BgTask(ctx.getString(R.string.task_playlist_failed), ok = false) }
            }
        }
    }

    // Background refresh on schedule (SRC-005), checked again for as long as the app runs: a TV app can stay open for days.
    LaunchedEffect(registry.primaryId, source, ready, settings.playlistRefresh, settings.refreshDays) {
        val sourceId = registry.primaryId ?: return@LaunchedEffect
        if (!ready) return@LaunchedEffect
        runPlaylistSchedule(onlineFlow, waitMs = {
            repo.savedAt(sourceId)?.let { savedAt ->
                settings.playlistRefresh.waitMs(savedAt, lastAttempt, System.currentTimeMillis(), settings.refreshDays)
            }
        }, refresh = { refresh(sourceId) })
    }

    // Guide sources on their schedule (EPG-003), new ones right away; without network it waits for it.
    LaunchedEffect(ready) {
        if (!ready) return@LaunchedEffect
        runEpgSchedule(repo, onlineFlow) {
            task = BgTask(ctx.getString(R.string.task_epg))
            val failed = try {
                repo.refreshDueEpg().isNotEmpty()
            } catch (e: CancellationException) {
                if (task?.ok == null) task = null
                throw e
            }
            task = BgTask(ctx.getString(if (failed) R.string.task_epg_failed else R.string.task_epg_done), ok = !failed)
        }
    }

    // A task's result stays for a few seconds (UI-015).
    LaunchedEffect(task) {
        if (task?.ok != null) {
            delay(Defaults.TOAST_MS)
            task = null
        }
    }

    // "Обновить плейлист сейчас" in Настройки.
    LaunchedEffect(refreshRequest) {
        if (refreshRequest > 0) {
            refreshing = true
            try {
                val failures = repo.refreshSources(onImported = ::loadLogos)
                task = BgTask(ctx.getString(if (failures.isEmpty()) R.string.task_playlist_done else R.string.task_playlist_failed), ok = failures.isEmpty())
            } finally { refreshing = false }
        }
    }

    fun changeSettings(s: Settings) {
        repo.settings = s
        settings = s
    }

    // UI-022: the interface language applies at once; screens keep their state.
    LaunchedEffect(settings.language) {
        applyLanguage(ctx, settings.language)
        onLanguage(settings.language)
    }

    // BAK-011: a settings file replaced everything: the screens start again, the source and the guide download again
    // (the guide sources are new, so they are due right away).
    val file = settingsFile(repo) {
        player.close()
        settings = repo.settings
        guide = settings.liveGuide
        deferredPasswords = emptySet()
        sourcesOpen = false
        settingsOpen = false
        resetScreens(screens)
        go(if (settings.homeVisible && settings.startScreen == StartScreen.HOME) Section.Home else Section.Live)
        attempt++
    }

    val err = error
    val src = source
    val sourceControls: @Composable () -> Unit = {
            Row(Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SourceSelector(summaries, registry.scope, wide,
                    onSelect = { selected -> scope.launch {
                        try { repo.selectSources(selected) }
                        catch (e: CancellationException) { throw e }
                        catch (_: Exception) { task = BgTask(ctx.getString(R.string.sources_save_error), ok = false) }
                    } },
                    onRefresh = { selected -> scope.launch {
                        if (!refreshing) {
                            refreshing = true
                            try {
                                val failures = repo.refreshSources(selected, onImported = ::loadLogos)
                                task = BgTask(ctx.getString(if (failures.isEmpty()) R.string.task_playlist_done else R.string.task_playlist_failed), ok = failures.isEmpty())
                            } finally { refreshing = false }
                        }
                    } }, refreshing = refreshing,
                )
                OutlinedButton(onClick = { sourcesOpen = true }, Modifier.focusRing(CircleShape)) {
                    IconLabel(R.drawable.ic_dns, stringResource(R.string.sources_title))
                }
            }
    }
    CompositionLocalProvider(LocalSourceLabels provides sourceLabels(summaries, registry.scope),
        LocalCategoryKind provides section.kind(), LocalSourceControls provides sourceControls) {
    BackgroundStatusFrame(libraryState, online, showStatus = src != null && !sourcesOpen && !askPassword) {
    when {
        changelogOpen -> DocScreen(stringResource(R.string.whats_new), "CHANGELOG.md", onClose = { changelogOpen = false })
        sourcesOpen || src == null -> SourcesRoute(repo,
            onBack = { if (repo.sources.value.entries.isEmpty()) ctx.findActivity()?.finish() else sourcesOpen = false }, onLoadFile = file.load,
            onDeleting = { id -> if (player.current != null && playbackSourceId == id) player.close() },
        )
        passwordEntry != null -> key(passwordEntry.id) {
            SourceEditor(passwordEntry, saving = passwordSaving, saveFailed = passwordFailed, account = passwordAccount,
                onSave = { draft -> scope.launch {
                    if ((draft.source as? Source.Xtream)?.pass?.isBlank() == true) { passwordFailed = true; return@launch }
                    passwordSaving = true
                    passwordFailed = false
                    try { repo.updateSource(draft.id, draft.name, draft.label, draft.source) }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { passwordFailed = true }
                    finally { passwordSaving = false }
                } },
                onCheck = { connection -> scope.launch {
                    passwordAccount = SourceAccountState(loading = true)
                    try {
                        val info = repo.checkAccount(connection)
                        if (repo.sources.value.entries.firstOrNull { (it.source as? Source.Xtream)?.pass?.isBlank() == true }?.id == passwordEntry.id)
                            passwordAccount = SourceAccountState(info = info)
                    }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { passwordAccount = SourceAccountState(failed = true) }
                } },
                onCancel = { deferredPasswords = deferredPasswords + passwordEntry.id; sourcesOpen = true },
            )
        }
        liveManagement -> LiveManagementScreen(repo, src, liveManagementCategory) {
            liveManagement = false
            liveManagementCategory = null
        }
        settingsOpen -> screens.SaveableStateProvider("settings") {
            var epgSaving by remember { mutableStateOf(false) }
            val close = { if (!epgSaving) { settingsOpen = false; screens.removeState("settings") } }
            val content: @Composable () -> Unit = {
                SettingsScreen(
                    settings, src.label(LocalContext.current),
                    logosFound?.let { (found, total) -> pluralStringResource(R.plurals.logos_found, total, found, total) } ?: logoStatus?.text().orEmpty(),
                    playlistStatus?.text().orEmpty(), refreshing,
                    onChange = ::changeSettings,
                    onEditSource = { sourcesOpen = true },
                    onRefreshNow = { refreshRequest++ },
                    updateStatus = updateStatus?.text().orEmpty(),
                    updateChecking = updateChecking,
                    updateInstalling = updateInstalling,
                    availableUpdate = availableUpdate,
                    onCheckUpdate = ::checkForUpdate,
                    onInstallUpdate = ::installUpdate,
                    onDismissUpdate = { availableUpdate = null },
                    onSaveFile = file.save,
                    onLoadFile = file.load,
                    playerMemory = repo.playerMemory,
                    onManageLive = { liveManagement = true },
                    onClose = close,
                    epgRepository = repo,
                    onEpgSavingChange = { epgSaving = it },
                )
            }
            // Phone: Настройки are the «Ещё» tab, over the same bottom navigation.
            if (wide) content() else Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).consumeWindowInsets(WindowInsets.navigationBars)) { content() }
                PhoneNav(Section.More, libraryKinds, settings.homeVisible) { s ->
                    if (!epgSaving) {
                        close()
                        go(s)
                    }
                }
            }
        }
        err != null -> Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                painterResource(R.drawable.ic_error), contentDescription = null,
                modifier = Modifier.size(56.dp), tint = MaterialTheme.colorScheme.error,
            )
            Text(stringResource(R.string.playlist_failed), style = MaterialTheme.typography.titleLarge)
            Text(errorText(LocalContext.current, err), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { attempt++ }, Modifier.initialFocus().focusRing(CircleShape)) {
                    IconLabel(R.drawable.ic_refresh, stringResource(R.string.retry))
                }
                OutlinedButton(onClick = { sourcesOpen = true }, Modifier.focusRing(CircleShape)) {
                    IconLabel(R.drawable.ic_playlist_play, stringResource(R.string.source))
                }
            }
        }
        !ready -> Column(
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CircularProgressIndicator()
            Text(
                stringResource(if (initialLibraryReady) R.string.loading_library_background else R.string.loading_playlist),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (initialLibraryReady) Button(
                onClick = { registry.primaryId?.let(::finishInitialLoad) },
                Modifier.focusRing(CircleShape),
            ) { IconLabel(R.drawable.ic_playlist_play, stringResource(R.string.continue_in_background)) }
            // No cache yet (first start) and a slow/dead source: let the user switch the playlist instead of waiting.
            OutlinedButton(onClick = { settingsOpen = true }, Modifier.initialFocus().focusRing(CircleShape)) {
                IconLabel(R.drawable.ic_settings, stringResource(R.string.section_settings))
            }
        }
        section == Section.Home -> screens.SaveableStateProvider("home") {
            var preservePlayback by remember { mutableStateOf(playingItem != null) }
            LaunchedEffect(playingItem) { if (playingItem == null) preservePlayback = false }
            HomeScreen(repo, src, player, settings.copy(homePreview = settings.homePreview && !preservePlayback), online, task, libraryKinds, continueItem, onSection = { go(it) }, onJump = ::jumpTo, onBack = sectionBack, onPlaybackSource = { playbackSourceId = it })
        }
        section == Section.Search -> screens.SaveableStateProvider("search") {
            SearchScreen(
                repo, src, player, settings, online, task, libraryKinds, continueItem,
                onSection = { go(it) }, onJump = ::jumpTo, onBack = sectionBack,
                onPlaybackSource = { playbackSourceId = it },
            )
        }
        section == Section.More -> screens.SaveableStateProvider("more") {
            MoreScreen(
                repo, src, src.label(LocalContext.current), online, task, libraryKinds, settings.homeVisible, continueItem,
                onSection = { go(it) }, onJump = ::jumpTo, onOpenSettings = { settingsOpen = true }, onBack = sectionBack,
            )
        }
        section.kind() != null -> {
            val kind = section.kind()!!
            screens.SaveableStateProvider("library-$kind") {
                LibraryScreen(
                    repo, src, player, settings, online, task, kind, libraryKinds,
                    onSettings = ::changeSettings,
                    onSection = { go(it) },
                    jump = jump, onJumpDone = { jump = null }, onBack = sectionBack,
                    continueItem = continueItem, onContinue = onContinue,
                    onPlaybackSource = { playbackSourceId = it },
                )
            }
        }
        else -> screens.SaveableStateProvider("channels") {
            LiveScreen(
                repo, src, player, settings, online, task,
                onSettings = ::changeSettings,
                guide = guide,
                onGuide = { guide = it; backTo = null },
                library = libraryKinds,
                onSection = { go(it) },
                jump = jump, onJumpDone = { jump = null }, onBack = sectionBack,
                continueItem = continueItem, onContinue = onContinue,
                ticks = repo.clock,
                onPlaybackSource = { playbackSourceId = it },
            )
        }
    }
    }

    }

    PlaybackOverlay(
        player,
        sourceHidden = settingsOpen || liveManagement || changelogOpen || sourcesOpen || askPassword || src == null || section == Section.More,
        pictureInPicture = pictureInPicture,
    )

    if (changelogOffer && availableUpdate == null) {
        val shape = RoundedCornerShape(50)
        AlertDialog(
            onDismissRequest = { dismissChangelog() },
            icon = { Icon(painterResource(R.drawable.ic_history), contentDescription = null) },
            title = { Text(stringResource(R.string.updated_title)) },
            text = { Text(stringResource(R.string.updated_text, version.first)) },
            confirmButton = {
                TextButton(
                    onClick = { dismissChangelog(showChanges = true) },
                    Modifier.initialFocus().focusRing(shape),
                ) { Text(stringResource(R.string.whats_new)) }
            },
            dismissButton = {
                TextButton(onClick = { dismissChangelog() }, Modifier.focusRing(shape)) { Text(stringResource(R.string.later)) }
            },
        )
    }
    if (availableUpdate != null && !settingsOpen) {
        val release = availableUpdate!!
        val shape = RoundedCornerShape(50)
        AlertDialog(
            onDismissRequest = { availableUpdate = null },
            icon = { Icon(painterResource(R.drawable.ic_refresh), contentDescription = null) },
            title = { Text(stringResource(R.string.update_available_title, release.version)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.update_prompt_text))
                    Text(release.notes.ifBlank { stringResource(R.string.update_no_notes) })
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { installUpdate(release) },
                    enabled = !updateInstalling,
                    modifier = Modifier.initialFocus().focusRing(shape),
                ) { Text(stringResource(if (updateInstalling) R.string.update_downloading else R.string.update_now)) }
            },
            dismissButton = {
                TextButton(onClick = { availableUpdate = null }, Modifier.focusRing(shape)) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

/** Another source or a settings file: every screen starts from scratch. */
private fun resetScreens(screens: androidx.compose.runtime.saveable.SaveableStateHolder) {
    listOf("settings", "channels", "home", "search", "more").forEach(screens::removeState)
    VodKind.entries.forEach { screens.removeState("library-$it") }
}

/** (versionName, was updated rather than freshly installed). */
private fun installedVersion(ctx: Context): Pair<String, Boolean> {
    @Suppress("DEPRECATION") // getPackageInfo(String, PackageInfoFlags) is API 33+
    val info = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
    return info.versionName.orEmpty() to (info.lastUpdateTime != info.firstInstallTime)
}
