# Fervo TV: аудит существующего кода для мультиплатформенности

Дата проверки: **30.11.2026**. Срез исходников: `6bba66981067df726414d968b5ae59080a4b6bbe`, текущая рабочая копия, без чтения исходников сторонних IPTV-приложений. Этот документ — доказательная часть [общего аудита](MULTIPLATFORM_AUDIT.md), а не утверждение об уже выполненной миграции. Ни один тест или аппаратная приёмка здесь не объявлены выполненными по наличию тестового файла.

## 1. Состав и границы проверки

Проверены конфигурация обоих модулей, manifests, реализации входов/выходов и правил ядра, интерфейс воспроизведения и его потребители, хранение и миграции, парсеры, Android UI, Makefile, три workflow, тестовые сценарии и документация `docs/spec/`, `ARCHITECTURE.md`, `PRE_RELEASE.md`, [архив реестра P0–P3](https://github.com/Divarion-D/FervoTV/blob/3e64295d1d7b4877bb97e4777a7712f56dbe0444/docs/P0_P3_BACKLOG.md). Вложенные `TASK/` — рабочие копии других задач, не дополнительные модули продукта; их изменения не переносились.

Статический подсчёт `*.kt` под указанными каталогами:

| Каталог | Файлы | Строки, включая комментарии и пустые |
|---|---:|---:|
| `core/src/main/java` | 38 | 8 481 |
| `app-tv/src/main/java` | 29 | 11 098 |
| `core/src/test` | 39 | 4 540 |
| `app-tv/src/testDebug` | 12 | 1 813 |
| `app-tv/src/androidTest` | 6 | 519 |

Из 38 файлов ядра прямые `import android.*` есть в 12, `androidx.*` — в 11, `java.*` — в 17, `org.json.*` — в 4. Группы пересекаются; транзитивные ссылки в эти числа не входят. Это **не** оценка доли переносимого кода. Например, формально чистый `EpgMatch.kt` зависит от нормализации из Android-файла `LogoIndex.kt`.

Существовавшие до аудита изменения `PLAN.md`, `TASK/`, `.deploy-merged-tickets`, `docs/BRANCH_AUDIT.md`, `docs/LEGACY_LIVE_INTEGRATION.md`, `docs/TESTING.md` не принадлежат этому аудиту. Состояние Git и сохранность исходного diff проверяет основной исполнитель.

## 2. Что существует сейчас

`settings.gradle.kts` включает только `:core` и `:app-tv`. `core` — **Android library**, а не JVM/KMP-модуль: `com.android.library`, `org.jetbrains.kotlin.android`, KSP. `app-tv` — единое Android-приложение для телефона, планшета и TV. Отдельного `app-mobile`, веб-клиента, `commonMain`, Kotlin/JS, Ktor или kotlinx.serialization сейчас нет.

| Настройка/зависимость | Доказательство | Следствие |
|---|---|---|
| Kotlin 2.1.0, AGP 8.7.3, KSP 2.1.0-1.0.29 | корневой `build.gradle.kts` | Любой переход toolchain — отдельная проверяемая задача; не спутать актуальную доступность KMP с совместимостью этого набора |
| `minSdk = 21` в обоих модулях; compile/target 35 в app | `core/build.gradle.kts`, `app-tv/build.gradle.kts` | Android 5.0 сохранён конфигурацией, но это не новый runtime PASS на API 21 |
| Java/Kotlin target 17 | оба module Gradle | Требование build toolchain не означает Android API 17 или доступность всех Java API на API 21 |
| `kotlinx-coroutines-android:1.8.1` | `core/build.gradle.kts` | `Dispatchers.IO/Main`, Android Main dispatcher не переносятся механической сменой source set |
| Room 2.6.1 + KSP + room-paging; Paging 3.3.5 | `core/build.gradle.kts` | Существующий storage и публичные `PagingData` контракты завязаны на Android/JVM |
| Media3 1.5.1: exoplayer, HLS, DASH, session, UI | `core/build.gradle.kts` | Видеодвижок, PCM и SubtitleView платформенные |
| Compose BOM 2024.12.01, Material3, Activity 1.9.3, Lifecycle 2.8.7, Coil 2.7.0, paging-compose | `app-tv/build.gradle.kts` | Сохранить работающий Android UI. Отдельной зависимости `androidx.tv` в декларациях нет: TV адаптация построена на обычном Compose |
| ZXing core 3.5.3 | `core/build.gradle.kts`, `Qr.kt::qrModules` | JVM QR encoder нельзя объявить переносимым только из-за отсутствия Android imports |
| VersionName 1.0.3 / versionCode 6 | корневой `build.gradle.kts` | Android upgrade обязан сохранять package/signing/монотонность code |

Manifest `app-tv`: INTERNET, REQUEST_INSTALL_PACKAGES, WRITE_EXTERNAL_STORAGE до API 28; touchscreen/leanback optional, оба launcher intent, FileProvider non-exported, PiP и cleartext HTTP. `core/src/main/AndroidManifest.xml` добавляет ACCESS_NETWORK_STATE для `onlineFlow`. Отсутствие permission в manifest app поэтому не ошибка. Объявленных фоновых Service/Receiver/WorkManager в этих manifests нет; фоновые корутины приложения не являются гарантированными системными задачами после смерти процесса.

## 3. Матрица платформенных зависимостей и переносимости

Категории: **П** — полностью переносимый набор правил/данных; **М** — переносимый после небольших изменений; **Р** — существенный рефакторинг; **А** — платформенная реализация; **Н** — недоступность на отдельных платформах; **И** — требуется исследование. П означает пригодность логики для выделения, а не уже доказанную компиляцию текущего файла в JS. Все пути ядра ниже относительны `core/src/main/java/app/iptvplayer/core/`; UI — `app-tv/src/main/java/app/iptvplayer/`.

| Компонент, назначение и текущие символы | Реальные зависимости | Категория; что делать и что сохранять | Риск и необходимые тесты |
|---|---|---|---|
| Данные каналов/EPG/источника/настроек: `model/Model.kt`, `Library.kt` | Kotlin, `Defaults`; `Source.M3u.url` может быть content URI | П для DTO; локальный файл представить платформенным opaque handle на границе. Существующие Android DTO/ключи мигрировать совместимо | `Long` epoch/id через JS interop, nullable/default/enum совместимость; golden DTO и ключей |
| Resume/next season: `model/Watching.kt::resumeChoice`, `nextEpisode`, `seasonTabs` | Kotlin collections | П; выделять вместе с моделями без новой service hierarchy | Сохранить specials/season 0 и порядок; `WatchingTest` |
| Defaults и интервалы обновления: `Defaults.kt`, `Model.kt::PlaylistRefresh.waitMs` | Kotlin; Android USER_AGENT строкой | М: правила отдельно от platform defaults/branding UA, не менять старые значения молча | `PlaylistRefreshTest`, `SettingsPersistenceTest` |
| Коды ошибок: `CoreException.kt` | `java.io.IOException` superclass | М: общий код/безопасная detail; Android mapping к IOException оставить на границе | Не потерять auth vs network/cancel; existing exception assertions |
| Идентификаторы и legacy cache: `source/PlaylistCache.kt::cacheKey`, `userKey`, `readCacheChannels` | `java.io.BufferedReader`; исторический hash алгоритм | М для keys, А для старого файла. Legacy TSV reader остаётся только Android | Изменение hash/URL normalization осиротит пользовательские данные; `PlaylistCacheTest`, migration golden |
| M3U: `source/m3u/M3uParser.kt::parseM3uEntries`, `clearKeyLicense` | Java Reader/BufferedReader/StringReader, URI, URLEncoder | Р для входа; state machine и эмитируемые entries общие, URI/encoding — проверяемые функции; Android Reader adapter сохранить | Chunk boundaries, BOM/CRLF/Unicode/relative URL/DRM headers; `M3uParserTest`, `M3uStreamTest` |
| Классификация фильмов/серий: `source/Titles.kt::cleanTitle`, `episodeMark`, `m3uSection`, `yearOf` | Regex Unicode properties и lookbehind | М, но И до проверки всего итогового JS: перенос семантики regex; при необходимости явный разбор | Кириллица, языковые метки, годы/цифры, null; `TitlesTest` на JVM и legacy JS |
| Xtream: `source/xtream/Xtream.kt::loadXtream`, `checkXtream`, `readLiveStreams`, `readShortEpg` | Android JsonReader/JsonToken/Base64, org.json, Java URLEncoder, HTTP InputStream | Р: сохранить API/path/key/error правила; JSON tokenizer/stream/transport заменить адаптерами после PoC | Large array, broken scalar/auth 401/403, Base64, URL encoding; `XtreamTest` и сетевые fixtures |
| Xtream library: `XtreamLibrary.kt::loadXtreamLibrary`, `loadXtreamEpisodes`, `readVodInfo` | те же JSON/Java URI/URLDecoder; episodes возвращаются List | Р; существующий Android parser работает; общий decoder нужен только после доказательства streaming | Category malformed fallback, .ts/.m3u8 extension, huge seasons; `XtreamLibraryTest` |
| XMLTV/gzip: `epg/Xmltv.kt::parseXmltv`, `unpacked`, `parseXmltvTime` | Android Xml, XmlPullParser, InputStream, GZIPInputStream | Р для stream/tokenizer/gzip; М для времени. Сохранить pull parser Android | Undeclared entities, encoding, timezone, skipped channels, truncation; `XmltvTest` + huge fixture |
| EPG match: `epg/EpgMatch.kt::EpgIndex`, `autoMatch`, `suggestEpg` | Kotlin + `LogoIndex.normName` | М: отделить нормализацию от файла с Context; не менять порядок tie-break | Exact/manual priority, digits similarity, perf 400×3000; `EpgMatchTest`, `EpgStoreTest` |
| Guide rules: `epg/Guide.kt::floorTo`, `guideStep`, `ago` | неявный `java.lang.Math.floorMod` | М: common arithmetic с тем же результатом для отрицательного epoch/timezone | `GuideTest`, отрицательные значения, нестандартные offset |
| Дом/история: `home/Home.kt::continueRow`, `historyDays`, `quickContinue` | DTO `db.Watch` с Room annotation в другом файле | М: выделить neutral history projection; Android entity mapping сохранить | No duplication watching logic, stable ordering; `HomeTest` |
| Поиск: `search/Search.kt::SearchResults`, `searchRank` | `db.ProgrammeHit`, `db.searchText` | М: общие normalization/projection, storage search — adapter | FTS semantics не эквивалентны IndexedDB; `SearchTest` + contract fixtures кириллицы |
| Команды: `input/Action.kt::Action`, `keyAction`, `keyDigit`; `input/Remote.kt` | Android KeyEvent constants только в mapper; clock передаётся в NumberDial/ExitGuard | П для semantic commands/Remote; А для key mapper и Back lifecycle | Раздельные remote tests; `KeyActionTest`, `RemoteTest`; Samsung/LG key matrices |
| Логотипы: `logos/LogoIndex.kt::load`, `build`, `find`, `normName` | Context/cacheDir, Java File, JsonReader, HTTP, IO dispatcher, regex | Р для loader/cache; М для matching rules; Coil остаётся в Android UI | Source stamp/hash collisions, stale fallback, image resource limits; `LogoIndexTest` + HTTP/cache contracts |
| Подложка логотипа: `logos/Backdrop.kt::pickBackdrop` | Kotlin IntArray, неявный `Math.round` | М: common math replacement с edge equivalence; decode/resize pixels платформенный | `BackdropTest`, пустой/прозрачный/тёмный bitmap, bounds |
| Repository: `Repository.kt` | Context, SharedPreferences, contentResolver/Uri, File/IO, Room, Paging, ConcurrentHashMap, IO/Main coroutines | Р: оставить Android facade, извлекать отдельные правила через соседние контракты, не переносить класс целиком | Одна source сейчас; импорт/конкуренция/сохранение настроек; store интеграционные tests |
| Каналы/категории: `db/Db.kt`, `PlaylistStore.kt::import`, `ListSource` | Room, SQLite FTS4, PagingSource, InvalidationTracker, Executors/AtomicReference | А для Android engine. М для filter/group/outcome DTO, Р для общего import protocol | Staging rollback/old visibility, jumping/duplicate occurrence; `PlaylistStoreTest` |
| EPG store: `db/EpgStore.kt::import`, `updateSource`, `Wanted` | Room transactions/stage/FTS, InputStream, clock | А storage, Р import orchestration; нормализованные EPG records общие | Статус partial vs failure, time window/filtering; `EpgStoreTest` |
| VOD store: `db/LibraryStore.kt::import` | Room/FTS/Paging, staged ids, batches | А; сохранить даты добавления/ключи/episodes cache; shared import semantics | `LibraryStoreTest` 150k, search/page, source replacement |
| Пользовательские данные: `db/UserStore.kt`, `LibraryUser.kt` | Room entities/DAO/transactions/Paging | А storage; М DTO, общие collection/favorite/history правила | Переносимость избранного, reset scope/order; `UserStoreTest`, `LibraryStoreTest` |
| Backup: `backup/SettingsFile.kt::Backup`, `readBackup`, `writeBackup` | Room DTO, org.json, Java ZIP/IO/date | Р implementation; общий documented version-1 wire format, Android serializer оставить до cross-platform golden tests | Secrets, corrupt/large/partial backups; `SettingsFileTest`; restore failure tests |
| Playback contract/controller: `player/Playback.kt::PlaybackEngine`, `PlayerSession` | View, Context, Handler/Looper/SystemClock, StateFlow, Main dispatcher, concrete PlayerMemory | Р: control/state общие; native surface/subtitle renderer вынести из contract; scheduler/store injected | Session equality, lazy engine, lifecycle/timers; `PlayerSessionTest`, `WatchTimerTest` |
| Android video/audio/subtitles: `ExoEngine.kt`, `VideoDetails.kt` | Media3/MediaSession/MediaDrm, SurfaceView/TextureView/SubtitleView, Handler | А; сохранить backend и Android-only extensions, common capabilities DTO | Codec/DRM/track/model-dependent runtime; `ExoHeadersTest`, `ExoRecoveryTest`, `VideoDetailsTest` + hardware |
| PCM delay/effects: `AudioDelayProcessor.kt`, `AudioEffectsProcessor.kt` | Media3 AudioProcessor, Java NIO ByteBuffer | А; Н для произвольного PCM DSP через обычный web video API; не обещать веб-эквивалент | `AudioDelayProcessorTest`, `AudioEffectsProcessorTest`; HDMI отдельно |
| Playback memory: `PlayerMemory.kt::get/put/reset` | Context/SharedPreferences, Java MessageDigest | А persistence; М key format/control правила | hashed identities, no preference reset; `PlayerMemoryTest` |
| Playback logs: `PlaybackLog.kt::redactStreamUrl`, `recordCrash`, `exportToDownloads` | Context/File/MediaStore/Uri/Java URI/date/Thread | А sinks; М redaction policy и bounded safe event DTO | credentials in path/query/free text, bounded retention; `PlaybackLogTest` |
| Connectivity: `net/Online.kt::onlineFlow` | Android ConnectivityManager, callbackFlow/synchronized | А; сетевой статус advisory, ошибка запроса первична | callback lifetime/captive portal; per-platform integration tests |
| HTTP: `net/Http.kt::httpStream/httpGet` | HttpURLConnection, URL, IOException/InputStream | А transport; Р streaming/cancellation contract | CORS/header/TLS redirects не переносятся свойствами клиента; `HttpTest`, cross-origin fixtures |
| QR: `Qr.kt::qrModules` | ZXing Java | А либо И JS implementation только при появлении web feature; Android encoder оставить | `MiscTest`, scan roundtrip, no new QR dependency before need |
| Updater: `update/AppUpdate.kt`, MainActivity `checkForUpdate/installUpdate` | org.json/HTTP, Build.SUPPORTED_ABIS, Intent/FileProvider/installer | А, Н как self-update в отдельных store distribution flows; version parser М | `AppUpdateTest`, installer/release channel policy |
| UI: все 29 app-tv source файлов | Compose/Android/R resources/Coil/Paging/Lifecycle | А: сохранить Android. Для двух TV web платформ — один DOM UI, адаптеры remotes/video/packaging | Сценарии/ресурсы общие, не Compose runtime; host+device UI regressions |

## 4. Сеть, потоковый ввод и большие данные

`httpStream` возвращает результат callback над открытым InputStream, ставит connect timeout 15 s/read timeout 60 s и User-Agent/Referer, ограничивает ручные переходы `Defaults.MAX_REDIRECTS = 5`, выполняет `disconnect()` в finally. Нельзя превратить этот API в common, оставив InputStream. Нет общего Request/Response, произвольной header policy, response size cap, abort handle или внедряемого fake transport. Есть `HttpTest`, поэтому transport не следует считать полностью нетестируемым.

`httpGet` читает весь body в строку; он используется для ожидаемо небольших account/categories/release ответов. Ограничения размера этих ответов в helper нет. `loadXtream` и library используют `JsonReader` для больших arrays; заменить их `JSON.parse(await response.text())` — изменение ресурсоёмкости и условий приёмки, а не эквивалентный порт.

`Repository.load` делает `job.ensureActive()` на элементах M3U/Xtream; `EpgStore.import` имеет per-programme `tick`. Блокирующее чтение сокета не прерывается автоматически этими проверками до следующего callback/timeout. Для JS backpressure нужна цепочка «chunk → parser → bounded batch → commit → следующий chunk», не неограниченная очередь promises.

M3U `parseM3uEntries` разбирает строка за строкой; `String` overload намеренно собирает List и непригоден для large imports. XMLTV `parseXmltv` держит open programmes без stop по channel; `EpgStore.import` также хранит карту channel metadata всего XMLTV и соответствия. Поэтому утверждение «память всегда O(1) для произвольного XMLTV» неверно: объём данных channel/длины text всё же имеет значение.

Параметры `Defaults`: import batch 1 000, EPG batch 2 000, channel page 60, VOD page 60. `PlaylistStore.import` и `LibraryStore.import` пишут staging batches и переключают active copy транзакцией. `EpgStore` пишет programme_stage и публикует после разбора; при XmlPullParserException после прочитанных записей допускает частичный новый guide с признаком `damaged`. Это наблюдаемая семантика, её нельзя незаметно заменить универсальным all-or-nothing.

Браузер без readable response stream может удерживать полную строку независимо от streaming tokenizer. Worker отделит CPU, но не устранит буферизацию сетевого body. Без измерений на целевом ТВ нельзя заявить поддержку 100k M3U/300 MiB XMLTV. Для такого пути нужен проверенный packaged transport/file spool либо явно ограниченная функция/поддерживаемый профиль; обязательный внешний proxy не следует из существующей архитектуры.

## 5. Хранение и сохранение Android-данных

`db/Db.kt::AppDb` — Room database **version 7**, файл `fervo.db`; зарегистрированы `MIGRATION_1_2` … `MIGRATION_6_7`. Экспортированы `core/schemas/app.iptvplayer.core.db.AppDb/{1..7}.json`; destructive fallback отсутствует. FTS4 таблицы каналов, VOD и programme, индексы времени/категорий и user-state tables — часть поведения поиска/порядка, не только детали SQL.

Сохранить до, во время и после выделения common:

1. ApplicationId, Android signing identity, имя БД, её schema version/history и SharedPreferences `iptv`, `settings`, `series`, `player_memory`.
2. `Source.cacheKey()` — исторический hash, `Source.userKey()` и stream/VOD keys. Hash нельзя менять как «улучшение переносимости». Stable key у M3U равен URL; у Xtream userKey не зависит от password и container.
3. Читаемый старый `playlist.tsv` и `migrateLegacyCache` до отдельного решения о завершении поддержки обновлений с этих версий.
4. Публичный `Repository`/`PagingData` API для текущих Compose callers; новый общий интерфейс можно адаптировать внутри Android, не переписывая сразу каждый экран.
5. `MigrationTest` и exported JSON не переносить в JS tests и не удалять. Дополнить migration upgrade тестами из сохранённых пользовательских БД (включая шаги 5→6→7), backup roundtrip и Android upgrade без очистки данных.

`ListSource` специально регистрирует Room invalidation observers на выделенном `Executors` потоке: комментарий описывает ранее предотвращённую блокировку UI. Это error/performance handling надо сохранить при реорганизации. Paging placeholders/jumps и `ChannelItem.occurrence` обеспечивают далёкий переход/дубликаты. Web storage adapter должен воспроизвести стабильную семантику, а не экспортировать `PagingData` в JS.

Предложенные storage contracts: neutral `CatalogQuery`, `Page<T>(items, nextCursor, total?, generation)`, `GuideQuery(from,to,channelKeys)`, observable invalidation generation; `UserDataStore` для favorites/order/collections/hidden/renames/history/resume; `SettingsStore`/`SourceStore`; `ImportSession.append(batch)/commit()/abort()`. Не нужен отдельный интерфейс для каждой таблицы. Время/ID — явные единицы, ключи строковые; JS boundary не теряет точность Kotlin Long. IndexedDB index/query planner и нужный inverted index исследуются независимо от SQLite FTS, с одним набором expected results.

## 6. Воспроизведение, поверхности и lifecycle

`PlaybackEngine` уже разделяет UI и ExoPlayer, но `setVideoView(View?)`, `createSubtitleView(Context): View?`, `setSubtitleView(View?)` делают его Android contract. `PlayerSession` живёт над экранами, лениво создаёт engine и публикует StateFlow; session не является уже portable controller.

Важный существующий путь:

- `MainActivity.App` создаёт одну `PlayerSession(repo.playerMemory, ::newPlayerEngine)` через remember и освобождает в dispose.
- `ui/LiveScreen.kt` задерживает превью при фокусе и вызывает `player.open(channel.playItem())`.
- `ui/LiveParts.kt::VideoWindow` прикрепляет SurfaceView; fullscreen `ui/PlayerScreen.kt` прикрепляет другую поверхность.
- `PlayerSession.open` сравнивает effective item с текущим и при отсутствии dropped/error не вызывает play повторно. `releaseVideoView(view)` отсоединяет только текущий view по identity, защищая от обратного порядка dispose.
- `MainActivity.onStart/onStop` вызывает foreground/background: live stop/reopen у live edge, VOD pause/resume. PiP вход защищён API >=26. `HomeScreen` имеет отдельный lifecycle preview; перенос его dispose-поведения требует самостоятельного сценария.

На web должен оставаться **один video/AVPlay instance** с изменением прямоугольника/стиля, а не удаление `<video>` и создание нового. В общем controller нужны item identity, commands/state, lifecycle events, retry decision, sleep timer; на Android сохраняются attach/detach native views. Общий clock обязан различать monotonic для deadlines и epoch для EPG/history; JS background suspension не гарантирует точность таймера без повторного расчёта deadline.

`ExoEngine` сам содержит recovery/fallback, backoff/Retry-After, buffering stall, DRM session, track choices, subtitle styling, metrics и MediaSession. Не переносить engine-specific fallback в общее ядро раньше второго backend: общий controller отвечает за пользовательское намерение и capability/error policy; backend — за Media3 retry mechanics. `setAudioOffset` работает через PCM AudioDelayProcessor; AudioEffectsProcessor — PCM, не обещание того же DSP у AVPlay/HTML5.

`PlaybackCapabilities` предлагается как фактическая возможность instance/device/content: containers/protocols/codecs, DRM schemes, audio/subtitle selection, external subtitles, speed, seek/live seek, aspect/scale, audio/subtitle offsets, fullscreen transition, PiP/multistream, diagnostic metrics. Значения unsupported/unknown/supported с причиной; unsupported controls UI скрывает или отключает с объяснением. Не определять возможность только по названию ОС; DRM/container/codec/profile/resolution/secure path разные измерения.

## 7. Android UI и единый внешний вид

`MainActivity`, `ui/Sections.kt` — оболочка и разделы. `HomeScreen`, `LiveScreen`/`LiveParts`/`GuideGrid`, `LibraryScreen`/`VodPages`/`VodParts`, `SearchScreen`, `MoreScreen`, `SettingsScreen`, `SetupScreen`, `LiveManagementScreen` — пользовательские сценарии. `PlayerScreen`, `PlayerTools`, `VodPlayer`, `NowPlaying`, `VideoPanels`, `SubtitleOverlay` — player surfaces/controls. `Sheet`, `Components`, `ReorderMode`, `ChannelLogo`, `Texts`, `Theme`, `Input`, `Language`, `SettingsFile` — общие UI механизмы Android.

`Input.kt` маппит native keys/touch gestures в `Action`, управляет Compose focus и TV mode; `Back` обрабатывается Android BackHandler отдельно. Web Back/Exit и зарегистрированные Samsung media keys не следует напрямую маппить на Android integer constants. Semantic actions, number dial rules, restoring logical focus identity пригодны к общим сценариям, но focus engine/DOM events должны быть web реализации.

`Theme.kt` хранит конкретную цветовую схему (primary/focus `#FF8C1A`, background `#161310`), `Ext` и `TvType`; спецификация `docs/spec/33-design.md` — источник пользовательских правил. `res/values/strings.xml` и `values-ru/strings.xml`, `Texts.kt`, `Language.kt` содержат локализацию, `res/drawable/ic_*.xml` — единый набор иконок. Общие дизайн-токены и message keys можно экспортировать build step в CSS/JSON, не заменяя Compose theme runtime. VectorDrawable требует конвертации в SVG с проверкой viewport/path/licence, а не прямой загрузки XML в DOM. Plural rules и Android formatting placeholders нужно преобразовать явно. Языковые splits AAB отключены уже сейчас.

Для веб-порта first-class сценарии: visible focus и восстановление по source/list/key/occurrence, виртуализация списка/EPG с ограниченным DOM, короткие меню, input dialog/IME, pointer+DPAD Magic Remote, небольшой animation budget, video overlay/1080p/4K viewport/safe area. Структура экранов общая с Android; визуальное соответствие проверять эталонными screenshot сценариями из текущего Android, не копировать 11 тысяч строк Compose в веб-абстракции.

## 8. Безопасность: наблюдения и условия переноса

| Наблюдение по коду | Последствие/необходимая проверка |
|---|---|
| `Repository.source` сохраняет Xtream pass в private SharedPreferences; stream URL с credentials хранится в SQLite | Это app sandbox, не шифрование. Не отправлять эти значения в analytics/crash remote; определить threat model и доступное платформенное secret storage |
| `.fervo` — ZIP/JSON без encryption; `writeBackup` явно пишет password только при withPassword | Нельзя описывать текущую копию с паролем как защищённую |
| `sourceJson(Source.M3u)` всегда пишет полный URL; channels JSON пишет raw ckey; guide JSON пишет полный URL | При withPassword=false всё ещё возможны credentials/tokens в M3U URL, channel key, XMLTV URL. Критерий P5 «копия без пароля не содержит секретов» не подтверждён текущей реализацией; нужны adversarial fixtures и отдельное решение формат/секреты |
| `readBackup/unzip` считает суммарный decompressed объём и отказывает после 16 MiB; JSON разобран до restore | Имеющийся trust-boundary limit сохранить. ZIP не извлекается на диск; не приписывать path traversal без фактического файлового sink |
| `Repository.restore` обновляет DB транзакцией, затем отдельно settings/source prefs | Crash между шагами не покрыт общей DB+prefs atomicity. Требуются recovery/import marker сценарии до обещания атомарного cross-platform restore |
| `redactStreamUrl` удаляет userinfo/path values/query values; `PlayerMemory` SHA-256 хэширует item identities | Полезные существующие правила сохранить с golden cases; hashed item key не шифрует source/db и не является secret vault |
| `PlaybackLog.record` дописывает файл без rotation/size cap | Длительный logging может занимать storage; перенос не должен умножить проблему. Event string не проходит общую redaction функцию: callers передают ограниченные event names, новым callers это нужно обеспечить контрактом |
| `httpGet` и M3U/XML text builders не имеют общих per-response/per-field caps | Нужны limits на отдельную строку/token/text/depth, decompression ratio/bytes/records, понятные ошибки и rollback; no silent weakening 100k/300MiB fixtures |
| XML parser включён relaxed, но нет явного конфигурирования внешних entities в этом коде | Не утверждается доказанная XXE. В выбранном новом tokenizer нужно явно отключить DTD/external entities и проверить malicious fixtures; сохранить нужную совместимость undeclared entities |
| `usesCleartextTraffic=true`; cross-scheme redirects допустимы | IPTV HTTP поддерживается намеренно. Веб CSP должен разрешать только нужные источники; запрет HTTPS→HTTP нельзя менять молча без учёта провайдеров |
| Updater получает asset metadata/URL из GitHub JSON, кеширует по name, проверяет length, передаёт Android installer | В code path нет собственной content hash verification; OS signature gate остаётся важным. Play-канал должен отделить sideload installer и permission; URL/name trust-boundary требует тестов |

Для DOM новое attack surface — названия/описания/XMLTV/логотипы от провайдера. Render как text nodes, не innerHTML; URL schemes allowlist, запрет javascript/data SVG execution в контенте, защищённые external links, минимальные CSP/privileges, запрет удалённого исполняемого кода. Локальные сетевые endpoint — только явное действие пользователя с session PIN и коротким сроком, без обязательного внешнего сервиса. Рекламный provider получает только ad placement/consent context, а не IPTV URL/credentials/history.

## 9. Нативные библиотеки и сборка

`third_party/media3-ffmpeg/media3-decoder-ffmpeg-1.5.1.aar` подключён напрямую в app-tv. Воспроизводимый script `tools/build-media3-ffmpeg.sh` закрепляет Media3 commit `76088cd6af7f263aba238b7a48d64bd4f060cb8b`, FFmpeg n6.0 commit `ea3d24bbe3c58b171e55fe2151fc7ffaca3ab3d2`, NDK 26.1.10909125, CMake 3.22.1 и API21; в source fetch есть проверки SHA. Audio codecs: dca/truehd/mlp/ac3/eac3; AAR не является общим FFmpeg video backend.

В ходе этого аудита **реально проверены** SHA-256 AAR и ELF program headers четырёх `jni/*/libffmpegJNI.so`: SHA `e7c1feda07ae6ee3f00e881daceb5952a8a577e9a5cdddfa0e153aa42e72394a`; у arm64-v8a/armeabi-v7a/x86/x86_64 все PT_LOAD `p_align=16384`. Это совпадает с README. Не проверены APK ZIP alignment, AAB bundletool output, загрузка библиотек и воспроизведение на устройстве с 16 KiB pages; один ELF факт не доказывает полную Play compatibility. Rebuild в аудите не запускался.

`Makefile` уже предоставляет `debug/release/bundle/dist/ci-release/verify/install/run`, host/core/UI/device tests, FFmpeg rebuild и media fixtures/server. **AAB цель `bundle` уже есть**; требуются channel-specific policy и release gates, а не повторное создание AAB поддержки с нуля. `gradle.properties` ограничивает Gradle 1 GiB/1 worker/no daemon; core JVM tests 256 MiB, app 512 MiB. `tools/run-scoped-check.py` даёт фильтры/deadlines/locks и owned-process cleanup. Новые задачи должны использовать эти ограничения.

Signing secrets читаются из FERVO_* env, Gradle properties или ignored `signing/signing.properties`; `.gitignore` исключает signing, *.jks, *.keystore, local.properties. Из существования ignore не следует проверка всей истории на утечки: такой секретный scanner в этом аудите не запускался.

CI `.github/workflows/ci.yml`: debug tests/lint/assemble; release.yml: tag/version agreement, temporary keystore from secrets, release tests/lint/APK/apksigner, tag-triggered GitHub Release; manual workflow не публикует release. `ui-tests.yml`: phone API35 и TV API36 emulators, runner fake-process tests, build isolated `.uitest`, device scenarios/reports. Сейчас отсутствуют KMP/JS/package web jobs, legacy bundle checks, автоматизированные Smart TV hardware jobs и отдельные platform release workflows. CI Actions с version tags, не commit digest; Gradle dependency locking/verification и npm lockfile отсутствуют в текущих объявленных сборочных входах (npm проекта пока нет).

`core/src/main/assets/LICENSES.md` и FFmpeg README фиксируют LGPL/Apache сведения. Перед новым release дополнить аудит точного source/build options, source/relink obligations, SBOM и лицензий новых JS dependencies; бинарный audit не подменяет правовую приёмку.

## 10. Существующие тесты и как их сохранить

| Уровень | Конкретные файлы/критерии | Действие при миграции |
|---|---|---|
| Чистые правила | WatchingTest, RemoteTest, GuideTest, TitlesTest, HomeTest, SearchTest, EpgMatchTest, BackdropTest | Сохранить JVM тесты; общие fixtures/expected outputs для JS, различия явно разобрать |
| Parsers/HTTP | M3uParserTest, M3uStreamTest, XtreamTest, XtreamLibraryTest, XmltvTest, HttpTest | Retain malformed/streaming/local HTTP tests; transport contract дополнить redirect/header/CORS/abort/large responses |
| Android storage/integration | PlaylistStoreTest, EpgStoreTest, LibraryStoreTest, UserStoreTest, SettingsPersistenceTest, MigrationTest | Оставить Room/Robolectric; IndexedDB adapter запускает тот же поведенческий набор отдельно |
| Import performance | PlaylistStoreTest `hundredThousandChannelsWithoutMemoryGrowth`: 100k, heap growth <8MiB; EpgStoreTest large gzip XMLTV >=300MiB unpacked, <8MiB growth; LibraryStoreTest 150k/200ms gates | Не менять thresholds ради веб-порта. JVM GC heap delta не равен browser resident memory/TV RAM; добавить отдельные device budgets |
| Playback | PlayerSessionTest, ExoRecoveryTest, ExoHeadersTest, PlaybackLogTest, PlayerMemoryTest, AudioDelay/EffectsProcessorTest, VideoDetailsTest, WatchTimerTest | Common fake engine contracts плюс сохранённые Android backend tests; preview→fullscreen счётчик opens/decoder reuse проверять отдельно |
| Compose host | `app-tv/src/testDebug`: LiveNavigationTest, LiveManagementTest, ReorderModeTest, TvModeOverrideTest, PlayerSettingsUiTest, ExternalPlayerTest, SubtitlePickerUiTest, StreamDetailsUiTest, VodControlsTest, ChangelogUiTest, UiFixturesTest, UiTestPackageTest | Не удалять после появления web UI. Native path должен оставаться исполняемым после каждого изменения |
| Device UI | `NavigationUiTest`, `LiveGuideUiTest`, `LibrarySearchHistoryUiTest`, `SettingsUiTest`, `UiHarnessTest`, `BoundedDeviceRule`; shared fixtures | Phone/TV/phone-forced-TV режимы различать; isolated applicationId `.uitest`, pinned synthetic media и cleanup оставить |
| Media/runner tools | `tools/tests/test_media_fixtures.py`, `test_media_server.py`, `test_scoped_check.py`; `media-fixtures.py`, `media-test-server.py` | Переиспользовать legal synthetic HLS/TS/DASH/MP4/MKV/audio/subtitle fixtures для LG/Samsung; test server — инструмент, не production dependency |

`BoundedDeviceRule` проверяет package/инструментацию/raw mode и применяет fixture с 240s cooperative deadline; внешняя обёртка задаёт hard deadline. Это не достаточная модель Smart TV tests, но полезный принцип: session owns fixture/process/cleanup. Нет основания объявлять remote/hardware/codec acceptance завершённой только потому, что test source существует.

Документация `ARCHITECTURE.md` содержит исторические числа тестов/измерения; в текущем отчёте они не повторены как новый PASS. [архив реестра P0–P3](https://github.com/Divarion-D/FervoTV/blob/3e64295d1d7b4877bb97e4777a7712f56dbe0444/docs/P0_P3_BACKLOG.md), [сводка P3](spec/91-verification.md#p3-плеер) и `PRE_RELEASE.md` сохраняют различие implementation / host / phone / physical-TV. Новая мультиплатформенная спецификация должна сохранить прежние ID/фазы/статусы и добавить applicability/capability, не перекрасить весь Android backlog в web-ready.

## 11. Минимальные границы общего ядра

Предложение, не новые файлы/публичный API:

- Общие data/error/action/query DTO; continuation/search/EPG match/title rules, stable identity и refresh policies. До переноса убрать связи с Room DTO и JVM Regex семантикой, сохранив результат fixtures.
- `HttpTransport`: GET request URL/headers/timeout; response status/safe metadata; bounded chunk reader с backpressure и отменой. Не `InputStream`, `Response`, XHR или Context в общем signature. UA/Referer возможность транспорт/engine сообщает явно, запрос не «успешный», если требуемый header silently ignored.
- Один import service для каждой фактической source family с injectable parser input/storage writer; общий streaming protocol только после доказательства старого runtime. Не общий abstraction над каждым XmlPullParser token заранее.
- `CatalogStore`, `UserDataStore`, `Settings/SourceStore`, `PlayerMemoryStore`; Android facade маппит на нынешние Room/Paging/prefs, веб — на IndexedDB. Backup DTO не Room entities.
- `PlaybackEngine` controls/state/capabilities без video surface типов; Android native binding, LG HTMLVideo binding, Samsung AVPlay binding рядом с платформой. UI ownership фиксирует одну сессию и один surface instance при изменении layout.
- Clock/scheduler передаются там, где реально есть deadlines; system installer/file picker/connectivity/IME/remote registration остаются платформой. `expect/actual` нужен лишь для нескольких внутренних leaf-операций, а не для реализации огромного Repository.
- Рекламный контракт `load/show/cancel` + capability/consent/result, no-provider возвращает unavailable и не блокирует playback. Сейчас ad SDK/entitlement/billing в dependencies отсутствуют; общие monetization rules ещё не реализованы.

Сначала PoC с **реальным финальным бандлом**, Unicode/title/EPG fixtures, сетью/headers, IndexedDB и видеоповерхностью на старых поколениях. Kotlin/JS компилятор target не доказывает runtime совместимость JavaScript RegExp, сторонних runtime и Kotlin export Long. Массовое выделение ядра до этих проверок создаст стоимость без доказанного продукта.

## 12. Что проверено и чего не проверяли

Выполнены чтение исходников/config/test expectations, статическая инвентаризация, SHA-256/ELF audit AAR. Не выполнялись Gradle build/test/lint, FFmpeg rebuild, установка/воспроизведение на Android/LG/Samsung, browser compatibility tests, ZIP/AAB alignment, утечки секретов в истории, security penetration tests или production benchmarks. Новая архитектура не реализована. Все performance числа в таблицах — **существующие требования тестов**, не результаты текущего запуска.
