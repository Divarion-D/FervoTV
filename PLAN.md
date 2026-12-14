# Fervo TV

> Исторический план реализации, включая удалённые Compose-экраны. Текущие пути после FERVOTV-80 — в [карте компонентов](docs/spec/01-architecture.md); старые пути открываются по [ревизии отчёта](docs/qa/component-layout.md#исторические-пути).

[Живой roadmap](docs/spec/90-roadmap.md) · [Связи записей с требованиями](docs/spec/92-task-traceability.md)

Исторические чекбоксы описывают рабочие записи плана. Статусы функций ведутся в roadmap.

## Сверить итог P0–P3 {#p0-p3-reconciliation}

- [x] Сопоставить 128 ID с результатами четырёх эпик и сохранить непроверенные критерии {#p0-p3-f34-audit}
  by: codex
  from: FERVOTV-34
  tech: база2a97740, 02.12.2026; [сводка проверок](docs/spec/91-verification.md) и docs/spec/90-roadmap.md. P0 функциональный phone scope закрыт; P1/P2/P3 частично. F20 последние28 phone/forced-TV PASS; F22 remote13 PASS/1 PiP FAIL; A1 host8 PASS/1 TV focus FAIL. Это разные наборы/heads, не новый общий PASS.
- [ ] Доработать PLR-014 перед аппаратной приёмкой F32 {#p0-p3-plr014-development}
  tech: реализовать режим «Многоканальный», пользовательский Dolby/DTS passthrough и полный fallback по тишине/underrun. Auto/Stereo сейчас ограничивает выбор дорожки; downmix не гарантируется. Отдельную задачу разработки назначает арбитр по HUMAN.md; F32 manual следует после реализации.
- [ ] Закрыть подтверждённые отказы и провести отсутствующую приёмку {#p0-p3-open-gates}
  tech: F10 clock/Day/Now/management; F17/F21 кадры каталога FAIL и большие ступени не проверены; F40 SAF grant/reopen; F41 OS PiP; F22 A1 host TV focus; F37 tunneling; PLR-017/018 второй backend; F32 manual hardware/акустика, human visual. Полный CI/release gate и TV emulator не проверены. Новые runtime-проверки F34 не запускает.


## Import provider catalogs {#ingestion}

- [x] Завершать импорт и отмену без зависшего состояния {#ingestion-background-state}
  by: codex
  from: agent


tech: `Repository.kt` coordinates the M3U and Xtream implementations under `core/source` and the shared HTTP client under `core/net`.
needs: [persistence]
links: [experience, playback, media-lab]
files: [core/src/main/java/app/iptvplayer/core/Repository.kt, core/src/main/java/app/iptvplayer/core/source/**, core/src/main/java/app/iptvplayer/core/net/**, core/src/test/java/app/iptvplayer/core/source/**, core/src/test/java/app/iptvplayer/core/net/**, core/src/test/java/app/iptvplayer/core/model/PlaylistRefreshTest.kt]

- [x] Parse live and VOD entries from M3U and Xtream providers {#ingestion-parse-providers}
  tech: `core/src/main/java/app/iptvplayer/core/source/m3u/M3uParser.kt`; `core/src/main/java/app/iptvplayer/core/source/xtream/Xtream.kt`; `core/src/main/java/app/iptvplayer/core/source/xtream/XtreamLibrary.kt`
- [x] Cache provider responses and reload them through one repository API {#ingestion-cache-sources}
  tech: `core/src/main/java/app/iptvplayer/core/source/PlaylistCache.kt`; `core/src/main/java/app/iptvplayer/core/Repository.kt` (`load`, `recognize`, `episodes`)
- [ ] Combine multiple provider accounts in one library {#ingestion-multiple-providers}
  from: roadmap
  tech: `SRC-013`–`SRC-015`: implemented UUID registry, independent catalogues, shared All/One, source-aware actions, account checks and settings recovery; acceptance remains partial. Evidence and remaining checks: `docs/P4_MULTI_SOURCE_CHECKS.md`; phase P4 is not closed.

## Preserve catalogs and viewing state {#persistence}

tech: Room entities, DAOs, migrations and exported schemas live under `core/db` and `core/schemas`.
links: [ingestion, experience, configuration]
files: [core/src/main/java/app/iptvplayer/core/db/**, core/src/main/java/app/iptvplayer/core/model/**, core/src/test/java/app/iptvplayer/core/db/**, core/schemas/**]

- [x] Store channels, EPG, films and episodes with paging and full-text search {#persistence-catalogs}
  tech: `core/src/main/java/app/iptvplayer/core/db/Db.kt`; `PlaylistStore.kt`; `EpgStore.kt`; `LibraryStore.kt`; `core/schemas/app.iptvplayer.core.db.AppDb/7.json`
- [x] Preserve favorites, edits, collections, history and resume positions {#persistence-user-state}
  tech: `core/src/main/java/app/iptvplayer/core/db/UserStore.kt`; `LibraryUser.kt`; `core/src/test/java/app/iptvplayer/core/db/UserStoreTest.kt`; `LibraryStoreTest.kt`
- [x] Prove categories return exactly to the playlist {#experience-live-reset}
  by: codex
  from: roadmap
  tech: `core/src/test/java/app/iptvplayer/core/db/UserStoreTest.kt` covers LIVE-015 reset scope and preserved user data
- [x] Keep favorite channels available across source changes {#persistence-live-favorites}
  by: codex
  from: roadmap
  tech: stable channel keys and stored source names resolve the first current-source match without deleting unmatched favorites

- [x] Скрывать выбранный диапазон каналов одной транзакцией {#persistence-live-hidden-range}
  by: codex
  from: roadmap
  tech: Repository.setHiddenRange/PlaylistStore.keysBetween; фильтр, порядок, occurrence; SQL-запись по 500 ключей внутри общей транзакции; прежние 2 core-теста PASS, новая регрессия 1001 ключа/отката не запущена по назначению 16:54

## Navigate live, guide and library content {#experience}

- [x] Связать медленный кадр с фазой теста и стеком UI {#media-lab-f17-frame-stages}
  by: codex
  from: agent
  tech: opt-in probe только в instrumentation; compile/test APK PASS run-drqr6u4j exit0/46.693с; ровно один small run-12b4ybie FAIL5/6,max4698.34мс,exit1/27.257с. Все6 frames/20 phase events/sample2.33MiB без overflow; Кадр №2 связан с first-screen и test-clock measureAndLayoutForTest (4051мс из4355мс UNKNOWN), import worker закончился5.76с раньше. Owned cleanup/Asleep проверены; production APK/A2/A3/пороги неизменны, A1 не принят.

- [!] Измерить малый каталог на подключённом телефоне перед большими ступенями {#experience-f17-catalog-phone}
  by: codex
  from: agent
  tech: итоговый small/phone run-b8aogvd4 FAIL:3/6 кадров>100мс,max824.016мс,search14.94/12.64мс; exit1/12.836с,deadline300с. Medium/large/XMLTV/forced-TV остановлены. Ранние manifest/display отказы сохранены; итоговые cleanup/override/Asleep проверены, A1 device не принят; .gradle/f17-finish/.

- [x] Разместить общий статус ниже экранов без перекрытия шапки и фокуса {#experience-f17-status-layout}
  by: codex
  from: agent
  tech: A2; общий BackgroundStatusFrame выделяет место под экраном и переносит нижние системные отступы в footer; MainActivity использует тот же контейнер, что целевой тест настоящего SettingsScreen. Dirty записи сохранены в .gradle/f17-status-rework/baseline.patch; новое назначение владельца подтвердило compile и один host-метод PASS (run-53kz_z69), hardware не проверялось.

- [x] Подтвердить совместную геометрию настроек и статуса одним целевым тестом {#experience-f17-status-check}
  by: codex
  from: agent
  tech: новое назначение владельца: run-53kz_z69 compileDebugKotlin + один новый метод PASS1/1,0skip,exit0/218.235с,deadline720с,cleanup чистый. JUnit/result в .gradle/f17-finish/. Старый BLOCKED preflight сохранён историей; hardware не проверено.

- [x] Исправить подтверждённые отказы телефонных сценариев F20 {#experience-f20-phone-routes-fix}
  by: codex
  from: agent
  tech: bounded focus, каталогный OnLongClick, search scroll/IME и task return по исходному intent; production не менялся, проверены только затронутые ветки

- [x] Выполнить новые сценарии F20 на подключённом телефоне {#experience-f20-phone-connected}
  by: codex
  from: agent
  tech: 51 запуск:33PASS/18FAIL в истории; последние28 ячеек PASS/0skip, принимаются без повтора неизменённых веток; own server/app/reverse cleanup подтверждён

- [x] Исправить отмену и выход из TV-плеера в сценариях F20 {#experience-f20-review-back}
  by: codex
  from: agent

- [x] Расширить телефонные маршруты продолжения, поиска и истории {#experience-f20-device-routes}
  by: codex
  from: roadmap
  tech: 7 HomeResume + 4 LibrarySearchHistory ×2 режима:22/22 последних применимых PASS; головы и история FAIL — .task-conveyor/task/F20-PHONE-CHECK.md
- [x] Скомпилировать новые сценарии и проверить их на телефоне {#experience-f20-checks}
  by: codex
  from: roadmap
  tech: телефон подключён: API33; финальный compile+2 APK PASS на2e56f16 exit0/53.355s run-_ke2281c; матрица28/28 последних применимых PASS,0 skip, cleanup чистый; .task-conveyor/task/F20-PHONE-CHECK.md

- [x] Показывать счётчик импорта и возобновлять обновление после offline {#experience-background-status}
  by: codex
  from: agent
- [x] Проверить фоновые состояния ограниченными host-тестами {#experience-background-checks}
  by: codex
  from: agent
  tech: FERVOTV-31: compile core/app-tv и 5/5 targeted host tests PASS; run-mq0ofwvy, exit0, 291.417s, cleanup чистый; без APK/ADB/TV
  tech: Rework: run-bx6wmb49 exit124/30.071s на общем host-lock до Gradle; 0 тестов, compile не запускалась, cleanup чистый; нужен назначенный арбитром повтор из HUMAN.md
  tech: Назначенный арбитром run-ofoh27ee: compile core/app-tv и 7/7 targeted host PASS, exit0/276.717s, cleanup чистый; host-поручения HUMAN закрыты, PAT остаётся владельцу


tech: the adaptive Compose shell in `app-tv` consumes home, search, guide and logo projections from `core`.
needs: [ingestion, persistence]
links: [playback, configuration]

files: [core/src/main/java/app/iptvplayer/core/epg/**, core/src/main/java/app/iptvplayer/core/home/**, core/src/main/java/app/iptvplayer/core/search/**, core/src/main/java/app/iptvplayer/core/logos/**, app-tv/src/main/java/app/iptvplayer/MainActivity.kt, app-tv/src/main/java/app/iptvplayer/Input.kt, app-tv/src/main/java/app/iptvplayer/ui/HomeScreen.kt, app-tv/src/main/java/app/iptvplayer/ui/Live*.kt, app-tv/src/main/java/app/iptvplayer/ui/ReorderMode.kt, app-tv/src/main/java/app/iptvplayer/ui/GuideGrid.kt, app-tv/src/main/java/app/iptvplayer/ui/EpgBinding.kt, app-tv/src/main/java/app/iptvplayer/ui/LibraryScreen.kt, app-tv/src/main/java/app/iptvplayer/ui/SearchScreen.kt, app-tv/src/main/java/app/iptvplayer/ui/MoreScreen.kt, app-tv/src/main/java/app/iptvplayer/ui/VodPages.kt, app-tv/src/main/java/app/iptvplayer/ui/VodParts.kt, app-tv/src/main/java/app/iptvplayer/ui/Sections.kt, app-tv/src/main/java/app/iptvplayer/ui/ChannelLogo.kt, app-tv/src/main/res/**, app-tv/src/debug/**, app-tv/src/uiTest/**, app-tv/src/sharedUiTest/**, app-tv/src/testDebug/**, app-tv/src/androidTest/**]

- [x] Подтвердить итоговый порядок после исправления тестового меню {#experience-f18-verification}
  by: codex
  from: agent
  tech: новый REWORK; один compile + collectionAndCategoryOrderSaveWhileBackDiscardsItemDraft на f291125; без повторов принятых методов и без изменения кода; PASS compile+1 test/0 skip, exit0/59.380s, cleanup чистый, run-l9cj1597; HUMAN закрыт

- [x] Завершить сохранение порядка после отмены черновика {#experience-f18-final-save}
  by: codex
  from: agent
  tech: events.txt очищается; run-y7usyx6m подтвердил зависание в performScrollTo после завершённого waitFor; заменено на assertIsDisplayed + UI OnLongClick. Diagnostic compile PASS, timeout exit124/180.994s, cleanup чистый; финальный diff после timeout не запускался; открыто только подтверждение последнего Save, повторный запуск не назначен, старые поручения HUMAN сняты


- [x] Сохранить меню и этапы управления видеотекой без буферизации {#experience-f18-file-diag}
  by: codex
  from: agent
  tech: снимок доказал отсутствие overlay после Menu; host OnLongClick исправил восстановление: compile+1 PASS/0 skip exit0/73.428s (run-kmt_ur0z). Порядок: Back закрыл Dialog и assert отмены прошёл; timeout на повторном menu Alpha перед финальным Save, exit124/180.934s, cleanup чистый (run-wllzsmck); актуален один HUMAN, повторов нет


- [x] Установить точку отказа меню и отмены черновика {#experience-f18-stage-rework}
  by: codex
  from: agent
  tech: новое REWORK; test-only фокус+Menu и dispatcher ComponentDialog; compile PASS; timeout240s, exit124/241.017s, cleanup чистый (run-1qr46pqz); один видимый FAIL, второй без verdict/JUnit; буферизованные stage-логи не дали локализацию и удалены; HUMAN открыт, повторов нет


- [x] Проверить восстановление скрытого фильма и отмену порядка {#experience-f18-two-rework}
  by: codex
  from: agent
  tech: P2/A2; test-only scrollToNode и KEYCODE_BACK в Dialog; compile PASS;2 tests:0 PASS/2 FAIL/0 skip, exit1/476.703s, cleanup чистый (run-jjvmq3j1). Остатки: меню Shelf не появляется, OOM ShadowTrace в сценарии порядка; после OOM повторов/повышения heap нет, HUMAN открыт


- [x] Устранить четыре отказа сценариев управления видеотекой {#experience-f18-four-fail-rework}
  by: codex
  from: agent
  tech: первая доработка run-7u2r77ec; test-only ожидания/фокус lazy-меню/категорий/IO reorder; compile PASS;4 tests:2 PASS/2 FAIL/0 skip, exit1/118.602s, cleanup чистый (run-ilwl5b6f). Полностью PASS: episodeGrid, oversizedOrder; остатки Show hidden и Back Dialog переданы арбитру, повторов нет


- [x] Проверить компиляцию и пять сценариев видеотеки в свободном host-окне {#experience-f18-arbiter-host}
  by: codex
  from: agent
  tech: назначение арбитра; preflight до720s без Gradle, затем один bounded compileDebugKotlin + LibraryManagementUiTest; исходная dirty-правка .task/LESSONS-NEW.md сохранена; HEAD23405a9; preflight free10.002s; compile PASS; 5 tests:1 PASS/4 FAIL/0 skip, exit1/318.556s, cleanup чистый; run-7u2r77ec; повторов нет, нужна оценка арбитра

- [x] Восстановить нажатие кнопок сериала пультом на узком экране {#experience-f18-remote-rework}
  by: codex
  from: agent
  tech: A0/P1 из .task/REWORK.md; VodPages.kt, LibraryManagementUiTest.kt; handleOk=false и регрессия кнопок/сезона/эпизода; compile/test BLOCKED на host-lock, exit124/30.034s, 0 тестов, cleanup чистый (run-2j56et0x)

- [x] Завершить управление подборками и вид эпизодов {#experience-f18-library}
  by: codex
  from: roadmap
  tech: FERVOTV-18; LibraryScreen.kt, VodPages.kt, VodParts.kt, LibraryManagementUiTest.kt, values*/library_management.xml; общий ReorderMode, ограниченный черновик, сетка/список и сохранение сезона; 4 новых host-сценария; compile/test BLOCKED: общий lock занят, exit124/30.051s, Gradle не запущен, cleanup чистый (run-q2s_438c)

- [x] Свести main с эфиром и провести единое время через Activity и телегид {#knowledge-f10-main-clock-step2}
  by: codex
  from: agent
  tech: шаг 2 после F12; main 6bba669 интегрирована только в epic; compile core/app/uiTest/AndroidTest успешна; 2 core + 6 UI + Settings route + строгий Activity/Day/Now clock = 10 принятых host-методов; последний run-2ai7w2d2 exit0, cleanup чистый. [раздел F10](docs/spec/91-verification.md#f10-общие-часы-эфира-и-телегида) сохраняет ранние FAIL и единичный Compose-сбой. Device 7/20 остаётся FAIL; F15 первым, F16 ждёт телефон; ADB/acceptance не запускались

- [x] Исправить подтверждённые ошибки телефонной матрицы {#experience-f10-device-fixes}
  by: codex
  from: agent
  tech: 11 FAIL на26c4571; сохранить смысл assertions и пользовательские маршруты, исправлять причины в production/fixtures по evidence, проверять только затронутые методы последовательно под locks; без commit/push/приёмочных гейтов
  tech: 2026-11-30: общая матрица cycle-22-final-matrix:20/20 PASS (phone10, phone-forced-tv10),0 skipped/infra; source/APK hashes, locks, forcedTv, исходные sleep/rotation/stay-on/reverse проверены. Landscape только у тестовой Activity. История19/1 и остановки15/20 из-за старого rotation fixture сохранена; исходные настройки восстановлены. Host8/8 PASS (run-iosbyy02), обе подписи и исходный keystore проверены. Device runtime/fixture/APK после20/20 неизменны; позже исправлен только host-тест (ожидания UI/main-loop и селектор меню). Итог в .task/F10-DEVICE-CHECK.md, JSON/JUnit/патчи/логи сохранены. Commit/push/гейтов нет.

- [x] Выполнить телефонную матрицу W3 и сохранить ошибки по каждому методу {#experience-f10-phone-matrix-20261129}
  by: codex
  from: agent
  tech: Два .uitest APK PASS; 20 device-запусков, 7 PASS/13 FAIL/0 skip. Phone6/10, forced-TV1/10; cleanup без потомков, TV override восстановлен. .task/F10-DEVICE-CHECK.md и .gradle/scoped-check/epic-device-matrix-20261129/junit.xml. Приёмка остаётся FAIL.

- [x] Дополнить телефонные маршруты эфира поиском, обновлением и пультовым вводом {#experience-f15-routes}
  by: codex
  from: roadmap
  tech: FERVOTV-15; только NavigationUiTest, LiveGuideUiTest, LiveRefreshUiTest; native touch и phone-forced-tv отдельно
- [x] Подтвердить новые маршруты ограниченными запусками на телефоне {#experience-f15-checks}
  by: codex
  from: roadmap
  tech: 2026-11-30: на рабочем дереве epic26c4571 с исправлениями все5 методов в phone и phone-forced-tv PASS (10/10); единая матрица cycle-22-final-matrix и финальная сверка cleanup/settings чистые. Это device-проверка; конвейерные гейты не запускались.
  tech: История FERVOTV-10@2a95853: device выполнены 5 методов × 2 режима; phone PASS4/FAIL1, forced-TV PASS0/FAIL5. Refresh phone: Updated 40 не виден после refresh (строка180); forced-TV: ожидание focus. Приёмка FAIL; .task/F10-DEVICE-CHECK.md.
  tech: Исторический снимок владельца до передачи базы: 2026-11-29 USB ADB доступен (get-state=device); новый блокер — чистая обновлённая база F10 ещё не передана, база F15 2a95853, F10 HEAD af3452f после F12; [архив отчёта F15](https://github.com/Divarion-D/FervoTV/blob/198db439cf7fa65bff4d932e5d81848e42a1a92d/.task/REPORT.md). Исторически: FERVOTV-15 rework: A1 UI refresh через Settings вместо прямого repo.load; compileUiTestAndroidTestKotlin PASS exit0/201.144s, run-c8efgkv4; A1 снято повторным ревью; A2 phone/forced-TV BLOCKED (ADB devices повторно пуст); runner cleanup чистый; .task-conveyor/task/REPORT.md и HUMAN.md

- [x] Route home, live TV, guide, VOD, search, favorites and history in one shell {#experience-route-sections}
  tech: `app-tv/src/main/java/app/iptvplayer/MainActivity.kt`; `ui/Sections.kt`; `ui/HomeScreen.kt`; `ui/LiveScreen.kt`; `ui/LibraryScreen.kt`; `ui/SearchScreen.kt`; `ui/MoreScreen.kt`
- [x] Explain which navigation tests support forced TV on a phone {#experience-tv-override-review}
  by: codex
  from: agent
  tech: src/debug/TV_MODE.md; A1 integration handoff in .task/HUMAN.md, NavigationUiTest belongs to FERVOTV-9

- [x] Enable TV UI on a phone only for debug and UI tests {#experience-tv-override}
  by: codex
  from: roadmap
  tech: Input.kt, MainActivity.kt, src/debug/TV_MODE.md and TvModeOverrideTest.kt; 8 host tests and compileUiTestKotlin passed; device/hardware not run

- [x] Render remote-aware lists, grids, guide navigation and adaptive layouts {#experience-adaptive-navigation}
  tech: `app-tv/src/main/java/app/iptvplayer/Input.kt`; `ui/LiveParts.kt`; `ui/GuideGrid.kt`; `app-tv/src/testDebug/java/app/iptvplayer/LiveNavigationTest.kt`
- [x] Show and toggle favorite channels across live surfaces {#experience-live-favorites}
  by: codex
  from: roadmap
  tech: live rows, tiles, guide, search and player surfaces expose the favorite toggle and marker; `LiveNavigationTest.kt` covers touch and TV remote paths
- [x] Keep live preview delayed and reuse its stream in full screen {#experience-live-preview}
  by: codex
  from: roadmap
  tech: `ui/LiveScreen.kt`; `ui/LiveParts.kt`; `core/Defaults.kt`; `app-tv/src/testDebug/java/app/iptvplayer/LiveNavigationTest.kt`
- [~] Automate end-to-end touch and TV-remote interaction routes {#experience-device-ui-matrix}
  by: codex
  from: roadmap
  tech: `NavigationUiTest.kt`, `LiveGuideUiTest.kt`, `LibrarySearchHistoryUiTest.kt` and `SettingsUiTest.kt` compile independent touch/remote routes; emulator execution remains pending
- [x] Isolate device UI tests in a dedicated application variant {#experience-ui-test-variant}
  by: codex
  tech: `app-tv/build.gradle.kts`; `UiTestPackage.kt`; `UiHarnessTest.kt`; assembled packages `io.github.divarion_d.fervotv.uitest` and `.uitest.test`
- [x] Seed repeatable synthetic catalog and playback data {#experience-ui-test-fixtures}
  by: codex
  tech: `UiFixtures.kt` uses `PlaylistStore`, `LibraryStore` and `LibraryUser`; `UiFixturesTest.kt` proves package/URL rejection and repeatable live/VOD/episode/progress state
- [~] Drive core screen routes with real touch and remote events {#experience-ui-test-routes}
  by: codex
  from: roadmap
  tech: `NavigationUiTest.kt` contains touch `Live → More → Live` and DPAD focus movement between seeded channels; `make test-ui-build` compiles both routes, while device execution remains pending

- [x] Восстанавливать настройки и очищать fixture после device-сценария {#experience-bounded-device-lifecycle}
  by: codex
  from: roadmap
  tech: FERVOTV-9; BoundedDeviceRule с кооперативным дедлайном 240s, UiFixtures и четыре device-класса; player освобождает внутреннее Compose/Activity rule; Repository/AppDb lifecycle API остаётся блокером вне scope

- [x] Подтвердить host-тесты и компиляцию instrumentation для FERVOTV-9 {#experience-bounded-device-checks}
  by: codex
  from: agent
  tech: Rework: UiFixturesTest 8 + UiTestPackageTest 2, failures/errors/skip 0; compileUiTestAndroidTestKotlin PASS; runner exit 0, 270.756s, cleanup без потомков; device не запускался

- [x] Восстанавливать TV override после instrumentation-сценария {#experience-device-tv-override-cleanup}
  by: codex
  from: agent
  tech: A2 ревью FERVOTV-9; контракт FERVOTV-8 tv-mode-override/forcedTv; runner остаётся интеграционным блокером вне scope

- [!] Завершить перемещение и управление скрытыми каналами {#experience-live-management}
  by: codex
  from: roadmap
  tech: FERVOTV-11; A1 и SQL-limit исправлены; ранее compile + 2 core + 6 ReorderMode PASS; назначенный повтор Live дал 8/8 FAIL (переходы категорий/меню), остаток в HUMAN.md; вход из настроек — финализатор FERVOTV-10

- [x] Перемещать каналы, избранное, категории и подборки через существующее хранилище {#experience-live-move-mode}
  by: codex
  tech: ReorderMode с черновиком, OK, Save/Back, CH± и touch drag; LiveScreen и новые host-регрессии; выполнение проверок BLOCKED

- [x] Исключить отмену и повторный Save во время записи порядка {#experience-live-order-saving}
  by: codex
  tech: Rework A0; синхронный guard перед coroutine, busy в Dialog/BackHandler/кнопках/черновике, finally восстанавливает управление; регрессии подготовлены, host BLOCKED

- [x] Ограничить память черновика без усечения списка {#experience-live-order-size}
  by: codex
  tech: Rework A2; запрос не более 2001 строки, отказ целиком для списка >2000 каналов, локализованное объяснение; регрессия подготовлена, host BLOCKED

- [x] Управлять видимостью категорий и каналов с фильтром {#experience-live-visibility-management}
  by: codex
  tech: LiveParts; фильтр Все/Видимые/Скрытые, переименование, диапазоны категорий и каналов; Repository.setHiddenRange атомарен; UI-regression: назначенный прогон 8/8 FAIL на переходах, остаток в HUMAN.md; device не запускался

- [x] Показывать качество и страну из тегов в строках каналов {#experience-live-badges}
  by: codex
  from: roadmap
  tech: M3uParser, Channel, PlaylistStore, Room 7→8, LiveParts; rework: compile core/app-tv, parser 1 + migration 1 + UI 6 PASS, schema 8 экспортирована KSP

- [x] Сохранять название канала при длинных метках в мини-гиде {#experience-live-badges-width}
  by: codex
  from: agent
  tech: LiveParts, LiveBadgesUiTest: 280 dp, оба тега/значка, доступная ширина названия >=60 dp; UI 6/6 PASS, core 2/2 PASS, schema 8.json

- [x] Проверять сомнительные привязки, выбирать логотип и сдвиг канала {#experience-epg-binding}
  by: codex
  from: roadmap
  tech: LiveScreen/EpgBinding, Repository/EpgStore; новые targeted-регрессии, host-приёмка не подтверждена
- [x] Сохранять выбор EPG целиком и сохранять проверку при сбое загрузки {#experience-epg-binding-rework}
  by: codex
  from: agent
  tech: A0 atomic binding/shift и publish-before-refetch; A1 dismissed review; scoped регрессии
- [!] Подтвердить компиляцию и новые EPG-регрессии {#experience-epg-binding-checks}
  by: codex
  from: agent
  tech: на эпике aa0ced5 compile core/app PASS run-nrx1j6pb; перед core-тестом lock busy, exit75 до запуска Gradle, два метода и EpgBindingUiTest остаются BLOCKED; .task/F13-CHECK.md

- [~] Провести управляемое время через Activity и экран эфира {#experience-live-clock-contract}
  by: codex
  tech: Шаг 2 назначен арбитром F10; общий StateFlow через Repository/Paging и MainActivity.showApp в LiveScreen/Day/Now. ActivityGuideClockTest проверяет реальный shell; scoped host-проверка идёт. Телефон доступен, его приёмка остаётся последовательно за F15/F16 и пока не подтверждена.

- [x] Добавить отдельные сценарии взаимодействия с EPG {#experience-epg-interaction-device}
  by: codex
  from: roadmap
  tech: EpgInteractionUiTest.kt; 5 методов: контролируемое время, сетка, binding/logo/shift, short EPG и подсказки LiveScreen; compileUiTestAndroidTestKotlin PASS, exit 0, 253.905 с, cleanup чистый; выполненных тестов 0, устройство отсутствует

- [x] Подтвердить EPG на телефоне в touch и forced-TV {#experience-epg-interaction-phone}
  by: codex
  from: roadmap
  tech: 2026-11-30: на рабочем дереве epic26c4571 с исправлениями все5 методов в phone и phone-forced-tv PASS (10/10); единая матрица cycle-22-final-matrix и финальная сверка cleanup/settings чистые. Это device-проверка; конвейерные гейты не запускались.
  tech: История FERVOTV-10@2a95853: 5 методов × 2 режима выполнены; phone PASS2/FAIL3, forced-TV PASS1/FAIL4. Ошибки grid/day, scroll, focus/visibility и No compose hierarchies; cleanup чистый. ADB-блокер снят, device acceptance FAIL; .task/F10-DEVICE-CHECK.md.
  tech: Исторический снимок владельца до передачи базы: 2026-11-29: USB device доступен; REWORK требует передачи исправленной базы F10 и освобождения телефона F15. feature/FERVOTV-16 остаётся на 2a95853, epic на af3452f; передача не зафиксирована. В этом ходе тестов 0; .task/HUMAN.md и REPORT.md.

- [x] Проверить short EPG через выбор канала в эфире {#experience-short-epg-screen}
  by: codex
  from: agent
  tech: Rework A1; EpgInteractionUiTest; добавлены assertions LiveScreen → HTTP → UI с успешным контролем; compile PASS, exit 0, 46.239 с, cleanup чистый; A2 phone BLOCKED

- [x] Отличать ошибку HTTP от пустой программы в тесте {#experience-short-epg-http-error}
  by: codex
  from: agent
  tech: EpgInteractionUiTest; assertions типа/кода HttpException(503) и второго HTTP-запроса после cooldown; compile PASS, exit 0, 48.024 с, cleanup чистый; device BLOCKED

## Play streams across supported formats {#playback}

tech: `PlaybackEngine` and `PlayerSession` isolate the Compose controls from the Media3 `ExoEngine` and its bundled FFmpeg audio renderer.
needs: [ingestion, persistence]
links: [experience, media-lab]
files: [core/src/main/java/app/iptvplayer/core/player/**, core/src/main/java/app/iptvplayer/core/input/**, core/src/test/java/app/iptvplayer/core/player/**, app-tv/src/main/java/app/iptvplayer/ui/NowPlaying.kt, app-tv/src/main/java/app/iptvplayer/ui/PlayerScreen.kt, app-tv/src/main/java/app/iptvplayer/ui/PlayerTools.kt, app-tv/src/main/java/app/iptvplayer/ui/SubtitleOverlay.kt, app-tv/src/main/java/app/iptvplayer/ui/VideoPanels.kt, app-tv/src/main/java/app/iptvplayer/ui/VodPlayer.kt, third_party/media3-ffmpeg/**, tools/build-media3-ffmpeg.sh]

- [x] Own playback lifecycle, retries, recovery and remembered stream format {#playback-session}
  tech: `core/src/main/java/app/iptvplayer/core/player/Playback.kt`; `ExoEngine.kt`; `PlayerMemory.kt`; `core/src/test/java/app/iptvplayer/core/player/PlayerSessionTest.kt`; `ExoRecoveryTest.kt`
- [x] Control tracks, subtitles, scale, speed, volume, delay and stream diagnostics {#playback-controls}
  tech: `app-tv/src/main/java/app/iptvplayer/ui/PlayerTools.kt`; `VodPlayer.kt`; `core/src/main/java/app/iptvplayer/core/player/AudioDelayProcessor.kt`; `AudioEffectsProcessor.kt`; `VideoDetails.kt`
- [x] Switch live channels from the transport buttons instead of seeking {#playback-live-transport}
  tech: `PlayerTools.kt`; `PlayerScreen.kt`; `NavigationUiTest.kt`; `make test-ui-build`; `make test-ui-host`
- [x] Decode unsupported audio with the bundled Media3 FFmpeg extension {#playback-ffmpeg-audio}
  tech: `third_party/media3-ffmpeg/media3-decoder-ffmpeg-1.5.1.aar`; `third_party/media3-ffmpeg/README.md`; `app-tv/build.gradle.kts`; `tools/build-media3-ffmpeg.sh`
- [ ] Add and select a second playback backend {#playback-alternative-engine}
  from: roadmap
  tech: `PLR-017` and `PLR-018` remain open in `docs/spec/90-roadmap.md`; `Playback.kt` names libmpv only as a possible backend and no implementation exists

## Configure, back up and update installations {#configuration}

- [x] Дождаться полного восстановления копии в URI-сценарии {#configuration-f20-restore-wait}
  by: codex
  from: agent
  tech: P2/A2 wait полного restore принят: URI phone PASS run-yvbki4ke и forced-TV PASS run-lm_q69v8; ранние compile BLOCKED остаются историей

- [x] Загрузить синтетическую копию через экран настроек {#configuration-f20-review-uri}
  by: codex
  from: agent

- [x] Подготовить проверку синтетической копии настроек {#configuration-f20-backup}
  by: codex
  from: roadmap
  tech: 3 Settings ×2 режима:6/6 последних применимых PASS — Repository roundtrip/privacy, UI cancel и synthetic URI import; внешний picker/межустановочный перенос не проверены

tech: settings are persisted in the core model, serialized by `SettingsFile`, and presented by the setup/settings Compose screens.
needs: [persistence]
links: [experience, delivery]
files: [core/src/main/java/app/iptvplayer/core/Defaults.kt, core/src/main/java/app/iptvplayer/core/Qr.kt, core/src/main/java/app/iptvplayer/core/backup/**, core/src/main/java/app/iptvplayer/core/update/**, core/src/test/java/app/iptvplayer/core/backup/**, core/src/test/java/app/iptvplayer/core/update/**, app-tv/src/main/java/app/iptvplayer/Language.kt, app-tv/src/main/java/app/iptvplayer/ui/SettingsFile.kt, app-tv/src/main/java/app/iptvplayer/ui/SettingsScreen.kt, app-tv/src/main/java/app/iptvplayer/ui/SettingHelp.kt, app-tv/src/main/res/values/settings_help.xml, app-tv/src/main/res/values-en/settings_help.xml, app-tv/src/testDebug/java/app/iptvplayer/SettingHelpUiTest.kt, app-tv/src/main/java/app/iptvplayer/ui/EpgSettings.kt, app-tv/src/main/res/values/epg_settings.xml, app-tv/src/main/res/values-en/epg_settings.xml, app-tv/src/testDebug/java/app/iptvplayer/EpgSettingsUiTest.kt, app-tv/src/main/java/app/iptvplayer/ui/SetupScreen.kt]

- [x] Дочитывать длинную справку плеера пультом до конца {#configuration-setting-help-scroll}
  by: codex
  from: agent
  tech: REWORK P2/A2; добавлены D-pad handler и RU/EN регрессии вниз до maxValue, вверх, Back и неизменность; финальная host-проверка на epic5728f076: run-ffofluj5 PASS5/5
- [x] Объяснять смысл, варианты и рекомендуемые значения существующих групп {#configuration-setting-help}
  by: codex
  from: roadmap
  tech: FERVOTV-19; RU/EN, touch/D-pad, Back и возврат фокуса без изменения настроек
- [x] Проверить справку настроек на host и скомпилировать app-tv {#configuration-setting-help-checks}
  from: roadmap
  by: codex
  tech: Назначенный арбитром один run-ffofluj5 на epic5728f076: compileDebugKotlin PASS, SettingHelpUiTest5/5 PASS, fail/error/skip0, exit0/574.152s, cleanup чистый. .task-conveyor/task/F19-CHECK.md. Прежний lock-timeout сохранён как история; product/tests/ADB не менялись, повторов нет

- [x] Persist settings and move them between devices in a validated backup file {#configuration-backup}
  tech: `core/src/main/java/app/iptvplayer/core/backup/SettingsFile.kt`; `Repository.kt` (`backup`, `saveSettingsFile`, `restore`); `core/src/test/java/app/iptvplayer/core/backup/SettingsFileTest.kt`
- [x] Check, download and hand an APK to the Android installer {#configuration-updates}
  tech: `core/src/main/java/app/iptvplayer/core/update/AppUpdate.kt`; `app-tv/src/main/java/app/iptvplayer/MainActivity.kt` (`checkForUpdate`, `installUpdate`)

- [x] Не возвращать обработанный канал после дозагрузки телегида {#configuration-epg-handled-during-refetch}
  by: codex
  from: agent
  tech: handled в EpgMatchReview сохраняет принятый ключ при result=null; пересчёт и финальный StateFlow исключают обработанные каналы. run-z8mu4xfa: reset/success/failure PASS3/3, fail/error/skip0, compileDebugKotlin PASS, exit0/243.612s, cleanup чистый; .task-conveyor/task/F12-ATOMIC-CREATE.md

- [x] Сохранять ручной выбор после успешной дозагрузки телегида {#configuration-epg-refetch-review}
  by: codex
  from: agent
  tech: Repository.autoMatchEpg пересчитывает инвалидированные unsure по текущему гиду, исключает привязанные XMLTV, сохраняет sure/dismissed; run-u8vpdwaq: три точных EpgBindingUiTest PASS3/3, fail/error/skip0, compileDebugKotlin PASS, exit0/216.131s, cleanup чистый; .task-conveyor/task/F12-ATOMIC-CREATE.md

- [x] Обновлять кандидатов сопоставления после замены XMLTV {#configuration-epg-refresh-candidates}
  by: codex
  from: agent
  tech: Repository.matchReviews/refreshEpg, LiveScreen.autoMatch; успешный импорт очищает result, ошибка сохраняет; публикация под epgLock. run-3il1qnz1: compileDebugKotlin и два точных EpgBindingUiTest PASS2/2, fail/error/skip0, exit0/234.855s, cleanup чистый; .task-conveyor/task/F12-ATOMIC-CREATE.md

- [x] Добавлять пустой XMLTV без обхода существующих каналов {#configuration-epg-create-without-rebind}
  by: codex
  from: agent
  tech: A2, удалён только rebind из EpgStore.addSource; run-_whbdnr5 на 3069398: atomic-create/CRUD PASS2/2, fail/error/skip0, compileDebugKotlin PASS, exit0/314.071s, cleanup чистый; rebind при update/import сохранён

- [x] Создавать XMLTV сразу с выбранными настройками {#configuration-epg-atomic-create}
  by: codex
  from: agent
  tech: Repository.addEpgSource/EpgStore.addSource и EpgSettings; дедупликация URL, атомарный INSERT без промежуточного DAILY; A2: rebind только при update/import, не для пустого источника
- [x] Проверить атомарное создание и затронутый CRUD {#configuration-epg-atomic-create-checks}
  by: codex
  from: agent
  tech: run-pnw0f1lc на 2a958537; compileDebugKotlin + EpgStoreTest.addSourcePublishesSelectedSettingsAtomically и touchCrudScheduleAndCancelledDeletion PASS2/2, fail/error/skip0, exit0/324.166s, cleanup чистый; .task-conveyor/task/F12-ATOMIC-CREATE.md; device не запускался

- [x] Управлять XMLTV-источниками, расписанием и сдвигом времени {#configuration-epg-settings}
  by: codex
  from: roadmap
  tech: Общий repo подключён в MainActivity, ключ планировщика id/refresh/refreshDays, атомарное сохранение в EpgStore; назначенные host-проверки PASS, device/hardware не запускались

- [x] Проверить настройки XMLTV на синтетическом Repository {#configuration-epg-checks}
  by: codex
  from: agent
  tech: Последующее прямое назначение арбитра: на epic/FERVOTV-10@ebc1827 compileDebugKotlin и два scheduler-метода PASS2/2, run-aegt7b1i, exit0/258.866s, cleanup чистый; device/остальные проверки не повторялись; .task/F12-CHECK.md

- [x] Подготовить редактор XMLTV и общие настройки телегида {#configuration-epg-ui}
  by: codex
  tech: SettingsScreen/EpgSettings, CRUD/подтверждение удаления, статусы, расписание, User-Agent, сдвиг ±14ч с шагом 15мин и RU/EN; parser/storage не менялись

- [x] Запретить отмену сохранения XMLTV через кнопку и Back {#configuration-epg-save-guard}
  by: codex
  from: agent
  tech: EpgSettings и SettingsScreen; тест savingBlocksCancelSystemBackAndToolbarBack PASS с остановленной записью; после завершения навигация доступна

- [x] Сохранять настройки источника без потери результата импорта {#configuration-epg-atomic-save}
  by: codex
  from: agent
  tech: EpgStore.updateSource читает актуальную строку в транзакции, сохраняет служебные поля и rebind; updateSourceSettingsPreservesImportState PASS; Repository/миграции не менялись

- [x] Удерживать настройки открытыми при сохранении на телефоне {#configuration-epg-phone-save}
  by: codex
  from: agent
  tech: A2 закрыт: SettingsScreen передаёт saving в MainActivity, close/нижняя навигация заблокированы на время save; host подтвердил передачу true/false, phone/device не запускались

- [!] Завершать загрузку телегида при изменении расписания {#configuration-epg-schedule-import}
  by: codex
  from: agent
  tech: A2 реализован: один effect по ready, cancellable flow только для ожидания, import после first(); новый slow-HTTP тест. Проверка BLOCKED: lock timeout 30.032s/exit124, Gradle не запускался; .task/HUMAN.md

## Build and ship one universal Android app {#delivery}

- [x] Объявить тестовую Activity в APK изолированных проверок каталога {#delivery-f17-catalog-manifest}
  by: codex
  from: agent
  tech: добавлен уже используемый ui-test-manifest в uiTestImplementation; compile и два APK PASS run-qi5173nv exit0/285.292с,cleanup чистый. Новый small дошёл до реального экрана/кадров, отсутствие Activity исправлено; release не меняется, итоговые метрики отдельно FAIL.

tech: Gradle includes only `core` and the universal `app-tv`; Make and GitHub Actions build, test, sign and verify that APK.
needs: [playback, configuration]
links: [media-lab, knowledge]
files: [settings.gradle.kts, build.gradle.kts, core/build.gradle.kts, app-tv/build.gradle.kts, gradle.properties, gradle/**, gradlew, gradlew.bat, Makefile, tools/run-scoped-check.py, tools/tests/test_scoped_check.py, .github/workflows/**, app-tv/src/main/AndroidManifest.xml]

- [x] Объединить только задачи W2 и опубликовать epic/FERVOTV-17 {#delivery-f17-w2-merge}
  by: codex
  from: agent
  tech: F20 mergef65df46, F21 mergedbd4a2c, оба --no-ff. Конфликты только PLAN/REPORT и переименования HUMAN; все архивы/evidence F19/PAT сохранены. Ancestry, ID плана, точное содержимое product/tests, Python/JSONL, markers и diff --check PASS. Push только epic; Gradle/device/приёмку не запускали, владелец повторит конвейер.

- [x] Объединить задачи W1 и опубликовать epic/FERVOTV-17 {#delivery-f17-w1-merge}
  by: codex
  from: agent
  tech: F19 уже в базе; F31 merge212e027 и F18 merge82b1d47 (--no-ff). Конфликты только PLAN/HUMAN/REPORT, записи сохранены. Ancestry, точное содержимое product/test, ID плана, XML, markers и diff --check проверены. Push только epic/FERVOTV-17; Gradle/device/приёмку повторяет конвейер.

- [x] Assemble phone, tablet and TV support from the single `app-tv` module {#delivery-universal-app}
  tech: `settings.gradle.kts` includes `:core` and `:app-tv`; `app-tv/build.gradle.kts`; `app-tv/src/main/AndroidManifest.xml`
- [x] Gate debug and release builds with tests, lint, signing and APK verification {#delivery-gates}
  tech: `Makefile` targets `check`, `release`, `verify`, `ci-release`; `.github/workflows/ci.yml`; `.github/workflows/release.yml`
- [~] Run isolated device UI jobs on phone and TV emulators {#delivery-device-ui-ci}
  by: codex
  from: roadmap
  tech: `.github/workflows/ui-tests.yml` defines fixed phone API 35 and Android TV API 36 jobs with retained reports; successful execution remains pending
- [x] Expose safe host and device UI-test commands through Make {#delivery-ui-test-commands}
  by: codex
  tech: `Makefile` targets `test-ui-host`, `test-ui-build` and `test-ui-device`; device execution rejects a missing `ANDROID_SERIAL`

- [x] Bound checks across worktrees and clean up only owned processes {#delivery-bounded-checks}
  by: codex
  from: roadmap
  tech: shared host and serial locks, deadlines, JVM budgets, scoped Make and CI entrypoints; 6 fake-process tests plus the clean/evidence regression passed; Gradle/device checks not run

- [x] Preserve default test commands and let builds run beside the fixture server {#delivery-bounded-rework}
  by: codex
  from: agent
  tech: optional host filter, separate bounded server lock, fake runner tests in UI CI; 9 fake tests passed, syntax/dry-runs passed, no Gradle/device runs

- [x] Разрешить отдельный forced-TV режим во внешнем runner {#delivery-forced-tv-mode}
  by: codex
  from: agent
  tech: Повторное A2 прямо требует добавить --mode phone-forced-tv в runner волны 1; существующий forwarding передаёт одноимённый expectedMode; Input/MainActivity соседней волны 2 не меняются

## Exercise media compatibility locally {#media-lab}

- [!] Найти источник медленных кадров малой ступени каталога {#media-lab-f17-frame-source}
  by: codex
  from: agent
  tech: история run-x6xcy4om FAIL3/6,max913мс сохранена; новый назначенный per-frame/sampling probe run-12b4ybie установил путь Frame2 через test clock → measureAndLayoutForTest → LazyGrid/text, без import на main для этой очереди. Sampling влияет на время, исходный FAIL не принят; устранение влияния драйвера/оценка UI требуют отдельного назначения. Разбор F17-FRAME-ANALYSIS.md, A1 остаётся открыт.

- [x] Измерять первый экран до проверки меню передачи {#media-lab-f21-screen-timing}
  by: codex
  from: agent
  tech: REWORK P2/A2 выполнен: таймер до assertIsDisplayed; название передачи и кадры после него. Compile нового изменения BLOCKED до host-окна после F20; прежний PASS не переносится, новых процессов нет


- [x] Показать импортированную передачу в телегиде {#media-lab-f21-guide-rework}
  by: codex
  from: agent
  tech: REWORK P2/A1; guide=true, видимое Show N, phone canvas через меню без playback. Fixtures3/3 PASS run-tjz8gm_x; compile PASS run-hqj28zn3 exit0/168.5с, cleanup чистый; device не назначен


- [x] Показать импортированную программу и измерить кадры экрана {#media-lab-f21-xmltv-rework}
  by: codex
  from: agent
  tech: REWORK P2/A1; unpacked(), LiveScreen после XMLTV, видимая строка + post_import_screen_frames>0 до PASS. Scoped host run-8gskb3aq exit124/30.056с на lock до Python/Gradle;0 tests, cleanup чистый, повторов нет


- [x] Генерировать каталоги потоком и измерять их с жёстким бюджетом {#media-lab-catalog-budget}
  by: codex
  from: roadmap
  tech: FERVOTV-21; streaming M3U/gzip XMLTV, small fixture tests, isolated on-disk DB + production LibraryScreen; RAM/storage/byte/time/DB guards, search <200ms, frame <=100ms; device not run
- [!] Подтвердить телефонные метрики больших каталогов {#media-lab-catalog-checks}
  by: codex
  from: roadmap
  tech: Host закрыт назначенным REWORK:3/3 fixtures PASS, scoped compile PASS exit0/168.5с; cleanup чистый. Исторические lock-timeout сохранены в .task-conveyor/task/F21-CHECK.md. Device BLOCKED: очередь serial-lock F20 → F21, только явная передача свободного телефона; подключение через F20, без дублей. Нужен600с/input контракт, см.HUMAN.md


tech: Python tools generate finite fixtures and launch on-demand FFmpeg processes for continuous HTTP streams with byte-range support.
needs: [delivery]
links: [ingestion, playback]
files: [tools/catalog-fixtures.py, tools/tests/test_catalog_fixtures.py, tools/media-fixtures.py, tools/media-test-server.py, tools/tests/test_media_fixtures.py, tools/tests/test_media_server.py]

- [x] Generate and probe representative finite containers, manifests, tracks and subtitles {#media-lab-fixtures}
  tech: `tools/media-fixtures.py`; `tools/tests/test_media_fixtures.py`
- [x] Serve continuous live TS, MP4, MKV, HLS and DASH streams on demand {#media-lab-continuous-streams}
  tech: `tools/media-test-server.py`; `tools/tests/test_media_server.py`; `Makefile` targets `media-serve` and `test-media-fixtures`

## Keep the repository map auditable {#knowledge}

- [x] Сохранить доказательства и узкий следующий шаг разбора кадров {#knowledge-f17-frame-evidence}
  by: codex
  from: agent
  tech: F17-FRAME-ANALYSIS.md, REPORT.md, F21-CHECK.md и только новый HUMAN содержат подтверждённые UI-затраты, ограничения привязки FrameMetrics и один конкретный следующий probe. Старый/диагностический FAIL не принят; код/пороги/APK неизменны, owned cleanup проверена, повторных запусков/публикации нет.

- [x] Подготовить доработку эпики к публикации и ревью {#knowledge-f17-publish-review}
  by: codex
  from: agent
  tech: scoped результаты и остаток A1 записаны в REPORT/F21-CHECK, исходные dirty и удаление HUMAN конвейером сохранены; A2 host PASS1/1, A3 docs обновлены, F21 compile/APK PASS, small device FAIL по кадрам. Подготовлены3 новых урока; публикация commit/push epic и issue to-review — по прямому назначению владельца, без merge/deploy.

- [x] Обновить описание сетки эпизодов и перемещения видеотеки {#knowledge-f17-vod-docs}
  by: codex
  from: agent
  tech: A3; VOD-005/012/013 описывают сетку/список, сохранение сезона, reorder категорий/подборок/элементов и предел2000; загрузки/отдельный экран/hardware остаются открытыми. A1 не закрыт.

- [x] Закрыть оставшуюся компиляцию замеров каталога на объединённой эпике {#knowledge-f21-final-host}
  by: codex
  from: agent
  tech: новое назначение владельца: run-tfz1hz47 scoped compile финального CatalogPerformance + оба изолированных APK PASS,exit0/419.658с,deadline720с,cleanup чистый. Предыдущие lock-BLOCKED и ошибочная поздняя настройка debug signing run-_j0usrki exit1/35.738с остаются историей. Device/PAT этим не закрываются.

- [x] Проверить полный дифф видеотеки, справки, фоновых задач и общей приёмки перед слиянием {#knowledge-f17-final-review}
  by: codex
  from: agent
  tech: epic fcb1858; общая база с main198db43, main c5d0698 содержит ещё два docs-коммита. Дифф эпики37 файлов; сравнение концов веток52, main-only документы не удалены эпикой. diff --check PASS; merge-tree main/epic exit0 без конфликтов, ветки/index/worktree не слиты. Нужны доработки: финальная compile/device-проверка F21 открыта, общий статус перекрывает шапки экранов, VOD spec/backlog устарели. PAT остаётся владельцу в F31-CHECK.md; новых Gradle/ADB/массовых проверок, commit/push/merge нет.

- [x] Отделить блокеры F20 от унаследованных передач {#knowledge-f20-human-archive}
  by: codex
  from: agent

- [x] Передать завершённое host-окно F21 задаче F20 {#knowledge-f21-host-handoff}
  by: codex
  from: agent


- [x] Закрепить очередь передачи телефона от F20 к F21 {#knowledge-f21-device-handoff}
  by: codex
  from: agent


- [x] Отделить текущие блокеры F21 от унаследованных поручений {#knowledge-f21-handoff}
  by: codex
  from: agent
  tech: сохранить исходный HUMAN из базы5728f07 отдельным архивом; старые проверки не запускать, PAT остаётся в F31


- [x] Сохранить поручение отозвать раскрытый ключ до подтверждения владельца {#knowledge-f31-pat-handoff}
  by: codex
  from: agent

kind: knowledge
tech: component boundaries and status rules are defined in `AGENTS.md` and `CLAUDE.md`; supporting specifications and acceptance records live under `docs`.
links: [delivery, experience, playback]
files: [PLAN.md, AGENTS.md, CLAUDE.md, README.md, docs/**, .task/HUMAN.md, .task-conveyor/task/REPORT.md, .task-conveyor/task/F17-FRAME-ANALYSIS.md, .task/LESSONS-NEW.md, .task-conveyor/task/F17-HUMAN-HISTORY.md, .task-conveyor/task/F19-CHECK.md, .task-conveyor/task/F31-CHECK.md, .task-conveyor/task/HUMAN-ARCHIVE.md, .task-conveyor/task/F20-PHONE-CHECK.md, .task-conveyor/task/F20-PHONE-RESULTS.jsonl, .task-conveyor/task/F21-CHECK.md, .task-conveyor/task/F21-INHERITED-HUMAN.md]



- [x] Отделить текущие остатки F17 от истории передач F10 {#knowledge-f17-human-triage}
  by: codex
  from: agent
  tech: исходный HUMAN5728f076 побайтно сохранён в .task/F17-HUMAN-HISTORY.md; текущий F19 host закрыт5/5, PAT открыт только в F31-CHECK.md. Финализация ждёт завершения и чистых ревью F20/F21; W2/accept/final-review/master не запускались Текущий путь архива: `.task-conveyor/task/F17-HUMAN-HISTORY.md`.

- [x] Сохранить открытые передачи эпики при доработке справки {#knowledge-f19-human-handoff}
  by: codex
  from: agent
  tech: .task/HUMAN.md из базы 198db43; текущий статус F19 отдельно, PAT не копировать

- [x] Сохранить передачи эпики и убрать закрытые блокеры F12 {#knowledge-f12-human-handoff}
  by: codex
  from: agent
  tech: .task/HUMAN.md; базовые записи 2a958537 восстановлены побайтно под отдельным заголовком, закрытые блокеры F12 заменены статусом/evidence; содержимое сверено, diff --check PASS; production/tests не менялись

- [x] Разобрать замечание об устаревших кандидатах телегида {#knowledge-f12-review-a1}
  by: codex
  from: agent
  tech: diff F12 от 2a958537 — 7 файлов; A1 относится к LiveScreen/Repository из F13, вне scope; передан арбитру в .task/HUMAN.md, не исправлен; подробности .task-conveyor/task/F12-ATOMIC-CREATE.md; production/tests не менялись, повторов нет
- [x] Зафиксировать доступность телефона и готовность базы F10 для F15 {#knowledge-f15-adb-handoff}
  by: codex
  from: agent
  tech: [архив отчёта F15](https://github.com/Divarion-D/FervoTV/blob/198db439cf7fa65bff4d932e5d81848e42a1a92d/.task/REPORT.md); get-state=device, exit0/0.019s; база F15 2a95853, F10 HEAD af3452f после F12, F10 staged без unmerged-файлов, передача базы не подтверждена; сборок/методов 0, ожидание интеграции

- [x] Влить оставшиеся изменения W3 и опубликовать эпику {#knowledge-f10-w3-current-merge}
  by: codex
  from: agent
  tech: F15 7fda261 и F16 440d5de приняты последовательными --no-ff; записи F10/F15/F16 сохранены; публикация epic после diff/ancestry/сохранности документов; новых device-проверок нет

- [x] Влить новые коммиты W1 и опубликовать ветку эпики {#knowledge-f10-w1-rework-merge}
  by: codex
  from: agent
  tech: F12 d3fa1d3 влита --no-ff merge af3452f37c420cccc6b0759ed89ee93c1f15f7c2 и push epic/FERVOTV-10 подтверждён. F11 52ce3e6 уже предок; её ветки локально/на origin отсутствуют. Dirty PLAN/HUMAN возвращены: конфликт PLAN объединён, 85 исходных и 89 входящих ID сохранены; HUMAN исходный целиком. Backup .gradle/w1-merge-backup/20261129T165028Z + stash a876f976. Product tree совпадает с F12; unmerged/маркеры/diff --check чисто; остальные refs не менялись. Новых Gradle/device/accept/final-review нет, приёмку повторяет владелец.

- [x] Вернуть владельцам незакрытые исправления и сохранить доказательства приёмки {#knowledge-f10-rework-recovery}
  by: codex
  from: agent
  tech: backup .gradle/rework-recovery/20261129T154256Z (dirty PLAN/HUMAN, refs, 238 log files); F12 In Progress, worktree восстановлен prepare-only от 2a95853, rework-task запрос забран и агент running; F15/F16 To Do, worktrees/REWORK.md подготовлены без запуска. Очередь F12 → F10 integration/clock → F15 → F16 в .task/F10-REWORK-OWNERS.md. Исправления и приёмка ещё не завершены; accept-wave/final-review не запускались.

- [ ] Свести main и clock-контракт после передачи проверенного исправления F12 {#knowledge-f10-rework-integration}
  by: codex
  from: agent
  tech: дождаться окончания владения F12; сохранить dirty PLAN/HUMAN; устранить конфликты/дубли в epic, сохранить Settings route и пультовые регрессии main; затем передать чистую базу F15/F16

- [x] Проверить весь дифф эпики перед слиянием и сверить остатки подзадач {#knowledge-f10-final-review}
  by: codex
  from: agent
  tech: merge-base c77d951...epic 2a95853 (38 файлов), current main 6bba669..epic (55 файлов); merge-tree подтвердил конфликты в 9 файлах и дублирование LiveManagementScreen/rangeBetween в автоматически объединённом LiveParts. Другие замечания: неатомарное создание XMLTV до UA/расписания, отсутствующий вход управления из настроек, незакрытый Activity/LiveScreen clock-контракт. diff --check/XML RU-EN/schema 7→8 PASS; targeted LiveNavigationTest остановлен до сценария из-за read-only ~/.robolectric-download-lock, run-usu_xdg4 exit1/65.895s, cleanup чистый. ADB-телефон доступен; чужая текущая device-приёмка не изменена. Вердикт ревью: нужны доработки.

- [x] Backfill the component map from code, artifacts and recent Git history {#knowledge-backfill}
  by: codex
  tech: `PLAN.md`; `settings.gradle.kts`; source paths cited above; Git commits `22a2151`, `0457282`, and `d74f44b`
- [x] Record release and device-acceptance boundaries separately from implementation {#knowledge-acceptance-records}
  tech: `docs/PRE_RELEASE.md`; [телефон и host](docs/spec/91-verification.md#телефон-и-host); [физический TV](docs/spec/91-verification.md#физический-tv-03112026)

- [x] Merge only W1 candidates into epic/FERVOTV-5 and publish the result {#knowledge-fervotv5-w1-merge}
  by: codex
  from: agent
  tech: feature/FERVOTV-7 then feature/FERVOTV-6, separate --no-ff merges; both plans preserved; 9 runner tests, shell syntax, Make dry-runs and conflict-marker checks passed; Gradle/device acceptance remains with the pipeline

- [x] Сверить 128 функций P0–P3 с main и историческими worktree {#knowledge-p0p3-audit}
  by: codex
  from: roadmap
  tech: [сводка проверок](docs/spec/91-verification.md) и спецификации; код и device acceptance не меняются

- [x] Согласовать число модулей в архитектурной спецификации {#knowledge-p0p3-modules}
  by: codex
  from: agent
  tech: docs/spec/01-architecture.md; замечание A1 архитектурного ревью FERVOTV-7

- [x] Integrate W2 candidates without merging other feature branches {#knowledge-fervotv5-w2-merge}
  by: codex
  from: agent
  tech: FERVOTV-8 already merged; FERVOTV-9 merged with --no-ff; both plans preserved; 9 runner tests, fake-ADB forced-TV forwarding, shell syntax and Make dry-run passed; Gradle/device acceptance not run

- [x] Влить только ветки первой волны FERVOTV-10 {#knowledge-fervotv10-w1-merge}
  by: codex
  from: agent
  tech: merge 1ac9784 (F11 52ce3e6), c4169ae (F12 132685b), оба --no-ff; конфликт только PLAN.md, все записи сохранены; ancestry/отсутствие маркеров/точное содержимое файлов/XML/diff --check PASS; тесты не повторялись

- [x] Проверить смену расписания XMLTV без отмены импорта {#knowledge-fervotv12-scheduler-check}
  by: codex
  from: agent
  tech: epic/FERVOTV-10@ebc1827, run-aegt7b1i: compileDebugKotlin PASS + два точных метода EpgSettingsUiTest PASS2/2; fail/error/skip0, exit0/258.866s, cleanup чистый; F11/W2/device не запускались

- [x] Влить ветки второй волны FERVOTV-10 {#knowledge-fervotv10-w2-merge}
  by: codex
  from: agent
  tech: merge1db87bb (F14@217e97c), merged3b4c64 (F13@3e96b1e), оба --no-ff; конфликт только PLAN, записи обеих задач и результаты F12 сохранены; ancestry/содержимое файлов/XML/JSON/маркеры/diff PASS; новые тесты не запускались

- [!] Проверить сохранение привязки EPG и обработку ошибок обновления {#knowledge-fervotv13-host-check}
  by: codex
  from: agent
  tech: aa0ced5, compile core/app PASS run-nrx1j6pb exit0/146.987s/cleanup чистый; preflight первого core-теста busy exit75, Gradle не запускался, все3 тестовых фильтра BLOCKED, без повторов; .task/F13-CHECK.md

- [x] Зафиксировать владельца времени и границу сквозной приёмки {#knowledge-live-clock-handoff}
  by: codex
  from: agent
  tech: назначение арбитра для финализатора F10; PLAN.md, .task-conveyor/task/REPORT.md и HUMAN.md

- [x] Влить ветки третьей волны FERVOTV-10 {#knowledge-fervotv10-w3-merge}
  by: codex
  from: agent
  tech: merge8951731 (F16@6759bc2), merge990149b (F15@f450813), оба --no-ff; объединены PLAN и отчёты, кодовых конфликтов нет; ancestry/содержимое тестов/сохранность записей/маркеры/diff PASS; новые тесты не запускались

## decisions

- 2026-11-30: Арбитр назначил следующий единственный small с per-frame/phase/sampling probe. Добавить opt-in catalogDiagnostics только для small/phone, чтобы sampling не изменял обычные performance-запуски; все прежние кадры и assertions сохраняются. Собирать только изменённый instrumentation APK; production исправления, большие ступени и дополнительные small не разрешены. После одного запуска — owned cleanup, evidence, commit/push и issue to-review по прямому назначению владельца.

- 2026-11-30: FrameMetrics отчёт сохраняет только общий максимум/счётчики от регистрации listener перед импортом до конца deep-page; фаз/времени каждого кадра нет. Для одного разрешённого диагностического small использовать неизменённый daef150 APK с внешней Perfetto/gfxinfo трассой: это не исключает кадры, не прогревает маршрут и не меняет assertions. Старый FAIL не принимается независимо от результата диагностики.

- 2026-11-30: Первый phone/small F21 обнаружил отсутствие ComponentActivity в uiTest manifest до выполнения measure(). Добавить существующий ui-test-manifest в uiTestImplementation, не менять release/пороги/production. После отдельного восстановления private override и уборки повторить только small на новом APK; ранее принятый A2 host-тест неизменён и не повторяется.

- 2026-11-30: Новое назначение A2/A3 выполняется в эпике после удаления worktree F31. Общий статус получает собственное место под содержимым вместо наложения; совместную геометрию и сохранение фокуса проверяет один тест настоящего SettingsScreen в том же контейнере. A1/метрики/PAT остаются открытыми, повтор исчерпанного host-назначения F21 запрещён; новые проверки только по доступному lock в назначенном scope.

- 2026-11-30: Новое назначение разрешает merge/push W2 F17 строго feature/FERVOTV-20 и feature/FERVOTV-21 после ancestry. Перед merge сохранить существующие изменения разбора HUMAN/F19, включая удалённый текущий HUMAN и полный архив. Прежний запрет merge W2 относится к прошлому ходу; новая работа не разрешает финализацию/приёмку/master и другие feature-ветки.

- 2026-11-30: Арбитр разрешил только разбор HUMAN F17 и один scoped host-прогон F19 на epic5728f076 (compileDebugKotlin + SettingHelpUiTest, deadline720, ожидание общего lock до30с, без повторов timeout/OOM). Product/tests не менять. Историю F10/F11–F16 хранить отдельно; PAT открыт централизованно в F31. Финализация ждёт завершения и чистых ревью F20/F21; W2/accept/final-review/master не запускать.

- 2026-11-30: W1 FERVOTV-17 принимает строго feature/FERVOTV-19, feature/FERVOTV-31, feature/FERVOTV-18 после merge-base --is-ancestor. F19 уже влита; F31 и F18 вливаются последовательно с --no-ff. F20/F21 и остальные ветки исключены; публикация только epic/FERVOTV-17.

- 2026-11-30: Установленный ScrollableNode Compose 1.7.6 принимает только PageUp/PageDown; FERVOTV-19 локально обрабатывает D-pad ↑/↓ в справке, границы оставляют обычный переход фокуса. Финальный прогон передан арбитру после lock-timeout.

- 2026-11-30: FERVOTV-19 rework проверяет чтение справки PLAYER до нижней границы настоящими D-pad событиями; прежние передачи HUMAN восстанавливаются из базы без объявления их закрытыми.

- 2026-11-30: FERVOTV-19 добавляет справочную строку в существующие группы и прокручиваемое пояснение через штатный AlertDialog; рекомендуемые значения читаются из Settings(), справка не вызывает onChange.

- 2026-11-30: Explicit arbitration authorizes one bounded host run for FERVOTV-31 after the prior lock timeout. Close only the host-run handoff on success; keep PAT revocation pending owner confirmation.

- 2026-11-30: Latest FERVOTV-31 review reports no new product defects; PAT revocation remains with the GitHub owner, and the blocked host run requires arbitration. Historical F10 dismissals do not close these actions.

- 2026-11-30: FERVOTV-31 re-review restores the unresolved PAT revocation action in HUMAN.md; retain it until the GitHub owner confirms revocation. No product changes or automatic repeat of the blocked host run.

- 2026-11-30: Rework FERVOTV-31 fixes HTTP cancellation through Http.kt and Xtream helpers as required by both reviews; propagate an optional Job only for library imports. Serialize shell refreshes instead of dropping a new source, discard obsolete results. Offline uses a neutral message for manual and scheduled modes.

- 2026-11-30: FERVOTV-31 reuses LibraryState counts with indeterminate progress because streaming producers have no total; shell owns presentation and offline scheduling, without changing sibling screens.

- 2026-11-30: По прямому назначению пользователя сохранить проверенные device-исправления локальным коммитом. Исходные dirty-записи PLAN от предыдущей проверки остаются вне коммита; .task/.gradle отчёты и логи сохраняются локально. Push и конвейерные гейты не запускать.

- 2026-11-30: Итог device-доработки: глобальный UiAutomation rotation freeze исключён из fixture после измеренных ошибок восстановления; landscape запрашивает только тестовая Activity. Финальные20 device и8 host PASS; исходные FAIL/infra сохранены, данные основного приложения не тронуты. Product/AndroidTest источники после device-матрицы не менялись; host-only ожидания main-loop проверены отдельным чистым запуском.

- 2026-11-29: Новый device-loop дошёл до настоящих UI-ошибок после repo IO: Toast и ExoPlayer вызываются с DefaultDispatcher-worker. Исправить MainActivity.refresh и PlayerScreen границей Dispatchers.Main.immediate. Для тестов сохранить один ряд допуска, измеряя реальный шаг соседних строк; TV rail проверять по устойчивому accessible label, двигаться к скрытым пунктам настоящими клавишами. Binding/дневной touch диагностировать через состояние диалога/события, не менять ожидание результата.

- 2026-11-29: Диагностика physical forced-TV дала нулевую ширину канала в портретном TV-layout. Стенд phone-forced-tv будет явно горизонтальным через UiAutomation rotation с UNFREEZE после Activity; phone не вращать. Refresh проверять по unclipped геометрии полной строки, сохраняя допустимое смещение не более одной строки; проверка факта обновления/503/фокуса остаётся. Системную шторку закрывать и подтверждать Awake до instrumentation.

- 2026-11-29: Пользователь назначил исправить11 device FAIL. Разрешены минимальные изменения LiveScreen (восстановление viewport/focus) и существующих instrumentation helper/fixtures (touch/remote mode, scroll и геометрия), без ослабления проверок и подмены экранного refresh прямым API. Espresso callback-сбой исследуется по первому InterruptedException, сетевой onlineFlow без evidence не менять. Исходный dirty PLAN/отчёт архивированы; одна общая последовательная проверка, без параллельных агентов/ADB, commit/push и конвейерных гейтов.

- 2026-11-29: FERVOTV-16 сохраняет очередь REWORK: до явной передачи исправленной базы F10 и устройства F15 не менять EpgInteractionUiTest, не сливать промежуточную epic и не запускать Gradle/instrumentation. По текущему запросу пользователя публикуется только отчёт блокера, статус In Review; приёмка не пройдена.

- 2026-11-29: F15 проверяет только доступность USB ADB и передачу базы по F10-REWORK-OWNERS.md. До чистой обновлённой базы F10 сборка и device-прогоны запрещены; матрица на 2a95853 остаётся историческим результатом.

- 2026-11-29: Повторное назначение F15 разрешает commit/push и issue to-review даже при внешнем блокере. A1 снято; A2 остаётся открытым до передачи чистой базы F10 после интеграции main/clock. F12 уже в epic@af3452f, но это не передача базы F15; старые APK не запускать.

- 2026-11-29: По обоим ревью F15 доказательство ADB и ожидание базы хранятся в отслеживаемом .task-conveyor/task/REPORT.md; ссылки на локальный неотслеживаемый handoff убрать. Проверки устройства по-прежнему ждут передачи базы F10.

- 2026-11-29: Оба ревью сняли замечание о ссылке; остаётся A2 device. В F10 больше нет unmerged-файлов, но интеграция ещё staged на af3452f, чистая база не передана. Сохраняем гейт F10 → F15, старую базу не запускаем.

- 2026-11-29: По прямому назначению владельца принять только отсутствующие головы W3: F15 7fda261, затем F16 440d5de. Изменения входящих веток ограничены PLAN/HUMAN/REPORT; объединить записи с актуальной передачей main/clock без потери истории. Другие feature/main, ADB, новые приёмочные гейты не трогать; push только epic/FERVOTV-10.

- 2026-11-29: Прямое назначение арбитра разрешает шаг 2: merge main 6bba669 в epic после принятого F12 af3452f, разрешение конфликтов без потери обоих контрактов, единый управляемый clock Activity→LiveScreen→Day/Now и узкие host-проверки. Исходные dirty PLAN/HUMAN архивированы и сохранены отдельно в stash; в новый коммит не включать их как свою работу. F15 первым после передачи базы, F16 только после освобождения телефона; никаких ADB, других агентов или acceptance/final-review сейчас.

- 2026-11-29: A1/P2 документационного ревью: коммит конвейера 355c37b сократил HUMAN до устаревших блокеров F12 и удалил передачи эпики. Восстановить записи из базы 2a958537 без изменения содержания как историческую передачу прежним владельцам F10/следующих волн; убрать закрытые блокеры F12, указать evidence. Production/tests не менять и принятые проверки не повторять.

- 2026-11-29: P1/A0 очередного ревью: acceptEpgReview обязан сохранять обработанный ключ даже при result=null во время refetch. Хранить ключи в существующем EpgMatchReview до нового запуска сопоставления, исключать их при пересчёте и окончательной публикации с учётом последнего StateFlow. Добавить точную регрессию принятия сброса между инвалидированием и завершением refetch; остальные владельцы/fixtures не затрагиваются.

- 2026-11-29: A0/P1 ревью F12: успешный refetch внутри autoMatchEpg инвалидирует прежний result, но завершение должно вернуть актуальных кандидатов ручного выбора. Под существующим epgLock пересчитать только оставшиеся непривязанные unsure через EpgStore.suggestions, без новых автопривязок/сетевых циклов. Ошибка без успешной замены сохраняет исходный result; dismissed и sure сохраняются. Проверить успешный refetch, внешний refresh и ошибку точными методами.

- 2026-11-29: Для A1 публикация рассчитанных matchReviews выполняется под тем же epgLock, что autoMatch и успешный импорт: иначе старый расчёт может опубликоваться после инвалидирования. Успешный refresh очищает result/error всех обзоров (гиды общие), сохраняя running до завершения текущего задания; ошибка refresh кэш не очищает. LiveScreen.autoMatch читает актуальный StateFlow при действии.

- 2026-11-29: Арбитр назначил F12 владельцем A1 и разрешил только Repository.matchReviews/refreshEpg, LiveScreen.autoMatch и узкую регрессию. Инвалидировать устаревшие кандидаты после успешной замены XMLTV; сохранить публикацию результата до refetch и доступность при сетевой ошибке по контракту F13. F10 idle; прочие production/fixtures не менять. A1 закрывается только после точных host-проверок и компиляции.

- 2026-11-29: A2 ревью F12: новый XMLTV ещё не содержит каналов, поэтому addSource не должен запускать полный rebind. Удалить только этот обход; атомарный INSERT выбранных полей и дедупликация остаются, rebind при update/import сохраняется. Проверить только затронутые atomic-create/CRUD и compileDebugKotlin.

- 2026-11-29: Rework F12: единственное A1 относится к LiveScreen.autoMatch и сохранённому Repository.matchReviews из базы F13, вне разрешённого scope атомарного создания. Не менять production соседнего владельца: передать арбитру назначение владельца сброса кандидатов после успешной замены XMLTV. Это открытый остаток, не исправленный дефект; принятые проверки неизменённого кода не повторять.

- 2026-11-29: Прямое назначение владельца FERVOTV-12 разрешает только API добавления Repository, EpgStore, EpgSettings и их узкие тесты. Новый XMLTV сохраняется с UA/расписанием/сдвигом одной транзакцией до публикации; URL API и дедупликация сохранены. MainActivity/общие fixtures и root-планы F10 не менять.
- 2026-11-29: По прямому назначению владельца влить только ещё не слитые кандидаты W1 (--no-ff), затем push epic/FERVOTV-10. F12 d3fa1d3 не предок, F11 последний опубликованный 52ce3e6 уже предок; отсутствующую ветку F11 не воссоздавать. Dirty PLAN/HUMAN сохраняются отдельно и возвращаются после мержа; ветки F13–F16, другие feature и main не менять. Новые тесты/accept-wave/final-review не запускать: приёмку повторит владелец.

- 2026-11-29: Доработка после финального ревью: сначала штатное восстановление закрытых подзадач через источник задач и prepare-only окружения от epic/FERVOTV-10; затем последовательное владение общими файлами: F12 (атомарное создание XMLTV), F10 (интеграция main и clock-контракт), F15 (live/navigation device), F16 (EPG device). Старые волны и отсутствие ADB не дают PASS; фактическая матрица 7 PASS/13 FAIL. Force, merge в main и final-review до исправлений/чистых scoped-проверок запрещены.

- 2026-11-29: Финальное ревью сверяет и merge-base c77d951...epic 2a95853 (38 файлов), и текущую main 6bba669..epic (55 файлов): main содержит дополнительные live-интеграции. Перенос/merge не выполняется; расхождения проверяются как риск интеграции.

- 2026-11-29: Владелец назначил device-проверки FERVOTV-10 после подключения USB-телефона. Собрать отдельные .uitest APK на текущей ветке эпики, затем выполнить методы Navigation/LiveGuide/LiveRefresh/EpgInteraction по одному в phone и phone-forced-tv с serial lock и deadline 300. Пользовательские пакеты и production не менять; результаты записать отдельно от незакрытого clock-контракта.

- 2026-11-29: По прямому назначению владельца влить только недостающие W3 feature/FERVOTV-16@6759bc2, затем feature/FERVOTV-15@f450813, по одной --no-ff. Сохранить dirty PLAN с host-результатами F13 и clock-owner. F16 включает .task/HUMAN.md и REPORT.md, поэтому перед merge сохранить и закоммитить местные отчёты финализатора, затем объединить их с F16 без потери границ приёмки. Push только epic/FERVOTV-10; новых проверок/волн не запускать.

- 2026-11-29: Арбитр назначил владельцем сквозного clock-контракта Activity/LiveScreen интегратора/финализатора FERVOTV-10. F16 владеет только EpgInteractionUiTest и не меняет production/общие fixtures. Управляемое время должно пройти через реальный Activity/LiveScreen и пользовательские Day/Now; компонентный now в DetailsPanel не закрывает этот критерий. Device F16 уже эскалирован из-за пустого ADB; сквозной phone PASS не подтверждён. Сейчас только запись остатка, без production/W3/проверок/волн.


- 2026-11-29: Арбитр назначил только оставшиеся host-проверки F13 на aa0ced5. До нагрузки проверен свободный host-lock. Удалённый REPORT восстановлен из сохранённого журнала F13 01a227b5-9fa4-74e2-a885-35d5ad3f9c04: compile --offline, deadline720 и отдельные targeted core/UI. При busy/failure остановиться; F11/HTTP disconnect/вход из настроек остаются прежними остатками.

- 2026-11-29: Rework FERVOTV-16 по двум ревью: после assertions cooldown отдельно проверить HttpException(503) на новом Repository с тем же fixture/db; instance-local cooldown не должен подавлять контрольный HTTP-запрос. UI-сценарий сохранить, production не менять.

- 2026-11-29: Rework FERVOTV-16 A1: short EPG проверять выбором каналов в настоящем LiveScreen; добавить успешный ответ как контроль передачи данных до UI, затем []/503. Production и общие fixtures не менять. A2: ADB по-прежнему без устройств.

- 2026-11-29: FERVOTV-16 добавляет только отдельный instrumentation-класс и отчёт. Переиспользует BoundedDeviceRule и production-компоненты с явным now; LiveScreen не имеет clock injection, автоматический ticker всей Activity не подменять. SDK ADB доступен, список устройств пуст: phone touch/forced-TV BLOCKED.

- 2026-11-29: Повторное ревью FERVOTV-15 сняло A1; остался только A2 (device). ADB devices вновь пуст, телефонные проверки BLOCKED. Код и ранее скомпилированный контракт не меняются, Gradle повторно не запускать; арбитру передать внешнюю зависимость в HUMAN.md.

- 2026-11-29: Rework FERVOTV-15 A1: обновление в LiveRefreshUiTest запускать через More → Settings → Playlist → Update, проверять экранный результат успеха/503 и возвращаться к сохранённому списку; прямой repo.load допустим только для подготовки fixture. A2 требует реального ADB-телефона.

- 2026-11-29: FERVOTV-15 расширяет только три разрешённых instrumentation-класса; общий fixture/rule и production не меняются. Недоступные контракты и воспроизведённые production-дефекты передаются арбитру. docs/TESTING.md читается из основного checkout, где он существует.

- 2026-11-29: По прямому назначению владельца влить только недостающие W2 feature/FERVOTV-14@217e97c и feature/FERVOTV-13@3e96b1e в epic/FERVOTV-10. Обе ancestor exit1. Сначала сохранить незакоммиченную запись фактического PASS F12, затем выполнить два --no-ff, объединить планы и push только эпики. Ветки F15/F16 и прочие не менять; тестовую приёмку повторяет конвейер.

- 2026-11-29: Новое назначение арбитра ограничено проверкой F12 на текущей эпике ebc1827. Точная команда восстановления найдена в сохранённом журнале сессии F12 01a22775-b1c8-7862-99cc-05e1bdf58478; исходный worktree/REPORT удалены после W1. Один bounded запуск compileDebugKotlin и двух scheduler-тестов, без повторов/новых фиксов/F11/W2.

- 2026-11-29: Rework FERVOTV-13: binding/logo/shift сохраняются одной транзакцией до refetch; результат auto публикуется до refetch и сохраняется при ошибке. Закрытие review хранится вместе с результатом в Repository. Новый запрос rework разрешает один последовательный scoped цикл.

- 2026-11-29: FERVOTV-13 после timeout общего host-lock (exit 124) прекращает нагрузку без повторов. Компиляция и targeted host-тесты BLOCKED. Мгновенный disconnect синхронного Xtream HTTP требует контракта вне scope; арбитраж в .task/HUMAN.md.

- 2026-11-29: FERVOTV-13 использует существующие binding/shift/short API; результат сопоставления хранит Repository, чтобы проверка ждала возврата в эфир. UTC в базе не меняются; short-запрос отменяется при смене выбора и ограничен существующим cooldown.

- 2026-11-29: W1 объединена строго по коммитам веток. Незакоммиченные LiveNavigationTest/PLAN в F11 сохранены вне интеграции: ранее полученные 6 PASS/2 FAIL и две последующие непроверенные правки относятся к dirty F11, не к опубликованному дереву эпики. Приёмка тестов и вход в управление из настроек остаются открытыми; review clean не заменяет результаты прогонов.

- 2026-11-29: По прямому назначению владельца интегрировать только W1 FERVOTV-10: feature/FERVOTV-11 (52ce3e6), затем feature/FERVOTV-12 (132685b), по одной --no-ff. Обе ещё не предки эпики. Прочие feature-ветки и dirty worktree F11 не менять; конфликты PLAN объединять с сохранением обеих задач. Push только epic/FERVOTV-10. Тестовую приёмку повторит конвейер.
- 2026-11-29: Rework SQL-limit: setHiddenRange записывает порциями по 500 ключей внутри исходной транзакции (ещё один bind занимает hidden). Добавить hiddenRange-регрессию 1001 ключа/отката; по назначению 16:54 запускать только восемь UI-методов, новую core-регрессию передать арбитру.

- 2026-11-29: По уточнению арбитра разрешён атомарный setHiddenRange/keysBetween в Repository/PlaylistStore и hiddenRange*-регрессии в PlaylistStoreTest; минимальный контракт читается из LIVE-012 20c0c7b. Настройки остаются финализатору FERVOTV-10. Назначен один последовательный bounded цикл проверок.

- 2026-11-29: Rework A0 блокирует Back/Cancel/outside и повторный Save до завершения записи; A2 ограничивает черновик 2000 каналами с отказом целиком при превышении. A1 требует общего atomic API вне scope, остаётся арбитру.

- 2026-11-29: Экраны управления и перемещения открываются в полноэкранном Compose Dialog, чтобы фокус пульта и touch не попадали в перекрытый эфир; host-регрессии обращаются к активному диалогу.

- 2026-11-29: FERVOTV-11 не переносит отсутствующий Repository.setHiddenRange через UI-обход: диапазоны каналов и вход из настроек требуют расширения scope арбитром. Доступны диапазоны категорий и поштучное управление каналами.

- 2026-11-29: FERVOTV-11 сравнивает старые LIVE worktree только на чтение и завершает управление через существующие Repository/UserStore API; проверки ограничены task scope.
- 2026-11-29: A2 последнего ревью: изменения расписания должны будить только ожидание, не отменять текущий XMLTV import. MainActivity сохраняет один structured scheduler effect по ready, ожидание следит за ключом источников. Проверить новый сценарий медленного синтетического HTTP import и прежнюю регрессию ключа; принятые CRUD/core не повторять.

- 2026-11-29: Арбитр расширил scope FERVOTV-12 на MainActivity (repo, ключ расписания), EpgStore и его targeted-тест. Сохранить настройки с чтением актуальной строки внутри существующей транзакции/rebind, не менять Repository/схему. A2 закрыть передачей saving в Activity и guard нижней навигации. Выполнить только назначенные core-метод и три UI-метода.

- 2026-11-29: Rework FERVOTV-12 устраняет отмену во время сохранения в UI scope, включая родительский Back/заголовок. TASK.md по-прежнему запрещает MainActivity/Repository/DAO: подключение repo, перезапуск планировщика и атомарное обновление полей передать арбитру с точным контрактом, не объявлять исправленными. Новый запрос на rework разрешает один scoped-прогон после прошлого lock-timeout.

- 2026-11-29: После exit 124 при ожидании общего host-lock FERVOTV-12 прекращает проверки согласно TASK.md. Не запускать Gradle повторно; два исправленных host-метода передать конвейеру, cleanup runner чистый.

- 2026-11-29: FERVOTV-12 использует существующие EPG API через параметр SettingsScreen. MainActivity вне разрешённого scope: передачу общего Repository оставить интегратору в HUMAN.md; отдельный Repository с независимым epgLock не создавать.
- [x] Проверить всю эпику перед мержем и сверить стыки подзадач {#knowledge-fervotv5-final-review}
  by: codex
  from: agent
  tech: полный diff main...57410bc (35 файлов), замечания подзадач закрыты; 9 runner-тестов PASS, bash syntax и diff-check PASS; README/PRE_RELEASE не передают обязательный TEST_FILTER, TV_MODE.md не отражает интегрированный expectedMode; Gradle/ADB/устройства не запускались

- [x] Обновить команды приёмки и описание forced-TV после интеграции {#knowledge-fervotv5-review-docs}
  by: codex
  from: agent
  tech: README.md, docs/PRE_RELEASE.md, app-tv/src/debug/TV_MODE.md; A2/A3 закрыты, 9 Make dry-runs (3 примера × 3 режима) и diff-check PASS; передача expectedMode и восстановление override сверены с кодом, Gradle/ADB не запускались

- [x] Назначить безопасный перенос управления диапазоном каналов {#knowledge-fervotv11-scope}
  by: codex
  from: agent
  tech: FERVOTV-11 owns the missing atomic range API and scoped checks; settings integration stays with the epic

- [x] Назначить подключение источников EPG к общему Repository {#knowledge-fervotv12-integration}
  by: codex
  from: agent
  tech: FERVOTV-12 MainActivity SettingsScreen argument and two corrected EpgSettingsUiTest methods

- [x] Проверить невлитые ветки и несохранённые остатки прошлых этапов {#knowledge-unmerged-branches}
  by: codex
  tech: `docs/BRANCH_AUDIT.md`; audited the earlier main cc03288 snapshot, seven old LIVE heads retain changes, three AO trees equal merged squash PRs; dirty layers preserved

- [!] Влить полезные остатки старых LIVE-веток без потери избранного и тестов {#knowledge-legacy-integration}
  by: codex
  from: agent
  tech: prepared commit `6bba66981067df726414d968b5ae59080a4b6bbe`; 40 targeted checks and instrumentation compile PASS, cleanup empty; original .git/FETCH_HEAD is read-only, final fast-forward blocked; see `docs/LEGACY_LIVE_INTEGRATION.md`

- [x] Подготовить и проверить объединение семи старых LIVE-веток {#knowledge-legacy-integration-ready}
  by: codex
  tech: `docs/LEGACY_LIVE_INTEGRATION.md`; preserved source dirty/index layers, retained all regression methods, integrated accepted FERVOTV-5 baseline; no push or branch deletion

- [x] Подготовить проверенный аудит Android, webOS и Tizen и план миграции {#knowledge-multiplatform-audit}
  by: codex
  from: agent
  tech: docs/MULTIPLATFORM_AUDIT.md и приложения CODE_AUDIT/WEBOS/TIZEN/TASKS, docs/spec/34-multiplatform.md; 67 planned задач, 14 MPT требований, DAG/links PASS; код/PoC/device не запускались, решение ждёт владельца

## decisions

- 2026-11-30: По заданию владельца провести только аудит мультиплатформенности. Результаты размещаются в docs и существующей спецификации; архитектура условная до PoC/утверждения. Код, зависимости, схемы БД, GitHub и пользовательские документы не менять. Новые компоненты карты не нужны. Прежнее откладывание KMP «после P6» теперь отмечается как историческое: исследование разрешено текущим заданием до окончания P6, реализация по отдельному решению.


- 2026-11-29: FERVOTV-12 исправляет атомарное сохранение EPG через существующий Repository.updateEpgSource → EpgStore.updateSource, без изменения Repository.kt, принадлежащего FERVOTV-11. Разрешены EpgStore.kt/EpgStoreTest.kt и MainActivity (передача repo и ключ расписания id/refresh/refreshDays); статус/время/позицию сохранять. Локальный TASK.md синхронизировать с опубликованным scope.

- 2026-11-29: Owner-requested legacy integration is prepared in an independent checkout because original Git metadata is read-only. Include the seven useful LIVE heads and reviewed LIVE-007 net fixes; exclude LIVE-008/015 rollbacks and backup/AO duplicates. Keep the accepted FERVOTV-5 baseline. Final main fast-forward remains blocked by filesystem permissions; the verified bundle and all source worktree/index snapshots are preserved.

- 2026-11-29: FERVOTV-12 дополнительно владеет только передачей epgRepository=repo в вызове SettingsScreen в MainActivity; FERVOTV-11 MainActivity не меняет. Не создавать второй Repository. После lock-only отказа назначить единственный прогон двух исправленных EpgSettingsUiTest; остальные успешные методы не повторять.

- 2026-11-29: Расширить FERVOTV-11 только на Repository.setHiddenRange, PlaylistStore.keysBetween и узкую регрессию в PlaylistStoreTest: FERVOTV-12 эти файлы не меняет. SettingsScreen остаётся у FERVOTV-12 до приёмки W1; вход в управление из настроек подключит финализатор FERVOTV-10. После подтверждённого lock-only отказа назначить один новый ограниченный цикл обязательных проверок, без автоповторов.

- 2026-11-29: Доработка финального ревью ограничена документацией: описать обязательный Class#method, отдельную сборку APK и действующий DEVICE_MODE/expectedMode. Проверить команды через Make dry-run; код и аппаратную приёмку не менять.

- 2026-11-29: W2 integration is limited to feature/FERVOTV-9 and feature/FERVOTV-8. Keep the existing FERVOTV-8 merge, merge only the missing FERVOTV-9 head, and publish epic/FERVOTV-5 after conflict resolution and focused checks.

- 2026-11-29: FERVOTV-8 A1 is an integration dependency owned by FERVOTV-9: NavigationUiTest and raw-mode/Leanback validation are explicitly assigned there. Commit 862c1bf already separates native TV from phone-forced-tv. Document the boundary here and ask the pipeline arbiter to verify it at wave integration; do not duplicate or merge sibling work.

- 2026-11-29: FERVOTV-8 uses one debug/uiTest preference shared by Activity and targetContext, set before Composition by a launch extra; mode changes recreate Activity. Release ignores it. Device acceptance is outside this task.

- 2026-11-29: Повторное REWORK A2 разрешает минимально дополнить choices runner волны 1 значением phone-forced-tv; прежнее решение оставить runner арбитру пересмотрено. Forwarding expectedMode и Make уже поддерживают строку без преобразований. Production-код FERVOTV-8 не переносится. Принятые Kotlin-тесты и compile не повторять: их код и контракт не меняются.

- 2026-11-29: По A2 FERVOTV-9 применяет и восстанавливает tv-mode-override/forcedTv согласно уже опубликованному контракту FERVOTV-8. Input/MainActivity и runner не переносить из соседних веток; расширение --mode runner требует арбитража при мерже волны.

- 2026-11-29: FERVOTV-9 добавляет lifecycle в существующий .uitest стенд. Activity/Compose остаются владельцами player; внешний runner владеет ADB/server и жёстким дедлайном. Режимы phone, tv и phone-forced-tv проверяются раздельно; отсутствующие контракты соседних задач фиксируются в .task/HUMAN.md.

- 2026-11-29: W1 acceptance integrates only feature/FERVOTV-7 and feature/FERVOTV-6 after ancestry checks. Later waves and other feature branches remain outside this merge; publish only epic/FERVOTV-5.

- 2026-11-29: По A1 ревью FERVOTV-7 уточнить связанный контракт docs/spec/01-architecture.md: два действующих модуля, engine-mpv только проектируется. Код и сборка не меняются.

- 2026-11-29: FERVOTV-7 фиксирует реализацию на cc03288 отдельно от приёмки; старые worktree читаются без переноса изменений. Отсутствующий docs/TESTING.md принадлежит runner соседней задачи и не создаётся здесь.

- 2026-11-29: Review rework restores unfiltered human test commands and adds runner self-checks to CI. Only the HTTP fixture server gets a separate lock; fixture generation/tests retain the shared host lock. Keep the server deadline per task and arbitration in .task/HUMAN.md. Read the untracked docs/TESTING.md from the primary checkout; no document restoration is needed.

- 2026-11-29: FERVOTV-6 adds one Linux runner to existing Make commands; device execution installs prebuilt isolated APKs and runs one method without Gradle. Keep broad human/CI commands, bound each invocation, and preserve Gradle 1g/core 256m. docs/TESTING.md is absent and requires pipeline arbitration.

- 2026-11-09: LIVE-006 production behavior already exists in `LiveScreen.kt`, `LiveParts.kt`, settings and player-session handoff. This task will add focused regression coverage for delayed focus playback and stream reuse instead of duplicating the feature; DL-009 and physical-TV acceptance stay separate.

- 2026-11-07: Replaced the placeholder `setup` node with eight session-ownable components derived from the current source tree. IDs introduced by this backfill are now stable.
- 2026-11-07: Treated code and tracked build inputs as implementation evidence, then recent Git history, then acceptance/handoff records. README and roadmap claims were used only for unchecked intent.
- 2026-11-07: Omitted `app-mobile` as a component: commit `22a2151` removed its source, and `settings.gradle.kts` now includes only `core` and `app-tv`. The roadmap's older three-module P0 criterion is stale.
- 2026-11-07: Left multi-provider aggregation, the device UI matrix/CI, and an alternative playback backend unchecked. Their planning documents name them, but the corresponding aggregate source model, `androidTest`/`uiTest` harness and second engine were not found in code.
- 2026-11-07: Did not promote partial device observations to `[x]`; the checked playback tasks are limited to source and automated-test artifacts, while hardware acceptance remains bounded by the P3 device reports.
- 2026-11-07: Split the device UI matrix into independent screen-route test classes over the shared deterministic fixtures. Production UI changes require a reproduced route failure; agents may report missing semantics instead of editing shared screens speculatively.
- 2026-11-07: Kept the phone emulator on API 35 but moved the TV job to API 36: the official SDK repository has no Android TV API 35 image, while `system-images;android-36;android-tv;x86_64` is published. The first API 35 TV job failed before Gradle for that exact missing package.
- 2026-11-08: Live transport buttons will reuse the fullscreen player's existing circular channel index navigation; VOD keeps seek and episode controls unchanged. This changes only the two touch-panel actions and their labels/icons, not remote key behavior.
- 2026-11-09: LIVE-015 keeps the existing reset implementation and adds one focused regression test because the menu, preview and transactional reset already exist; no duplicate reset path is introduced.
- 2026-11-09: Assign the LIVE-015 reset proof to `persistence`, which owns its only changed artifact under `core/db`.
- 2026-11-09: Split LIVE-008 ownership between persistence and experience so the component map assigns storage to core and favorite controls to app-tv.

- 2026-11-29: FERVOTV-14 хранит только явные M3U tvg-quality/tvg-country (trim, пустое = null), без вывода из имени/URL. В модели и БД пути нет: добавить nullable quality/country и миграцию 7→8; Repository/LiveScreen не менять.

- 2026-11-29: Rework FERVOTV-14 ограничивает группу меток одной третью остатка ширины после логотипа/номера/значков; название сохраняет две трети даже в мини-гиде 280 dp. Экспорт 8.json получить через KSP.

- 2026-11-30: FERVOTV-18 переиспользует ReorderMode и Repository API без изменения общего контракта. Черновик элементов ограничен MAX_REORDER_CHANNELS, большие списки отклоняются без усечения. Вид эпизодов и выбранный сезон — отдельные ключи в существующих settings preferences (UiFixtures уже восстанавливает это хранилище), отдельно от SeriesView (порядок/hidden); каталог остаётся Paging.

- 2026-11-30: Rework FERVOTV-18 A0/P1: обычный OK на странице сериала обрабатывают собственные clickable кнопок/эпизодов; общий remoteKeys(handleOk=false) сохраняет Menu/долгий OK эпизода. Общий Input.kt и соседние задачи не меняются.

- 2026-11-30: Арбитр назначил FERVOTV-18 один дополнительный host-проход после лёгкого preflight до12мин; product/tests/shared core не менять, commit/push/review/ADB запрещены. Предел reorder2000 и отказ целиком остаются документированным ограничением; paged reorder API не назначается.

- 2026-11-30: F18: назначена первая доработка четырёх FAIL run-7u2r77ec. Сначала исправляются подтверждённые разрывы синхронизации/видимости тестов; product менять только при доказанной необходимости. Один scoped проход четырёх методов, без narrow remote. Baseline dirty отчётов/LESSONS сохраняется отдельно от нового коммита.

- 2026-11-30: F18 P2/A2: исправить только драйвер двух оставшихся UI-сценариев; ленивое меню прокручивать контейнером, Back доставлять Dialog. Product/shared API не менять, ранее PASS не повторять.

- 2026-11-30: F18 новый REWORK: один новый ограниченный диагностический проход двух остающихся сценариев с отметками этапов. Открытие Shelf проверяется пультовым Menu, Back адресуется dispatcher ComponentDialog; причина прежнего OOM пока не установлена, heap/лимиты не повышать.

- 2026-11-30: F18 новое REWORK/HUMAN: назначенная файловая диагностика двух методов раздельно, без изменения heap. Новый timeout/OOM останавливает всю нагрузку; baseline dirty сохраняется отдельно.

- 2026-11-30: F18 новый REWORK: журнал диагностируемого теста очищается на старте. Повторное меню Alpha разбивается на ожидание/прокрутку/UI OnLongClick с файловыми отметками; исходные assertions и product не меняются.

- 2026-11-30: Уточнение арбитра: второго запуска не назначено, текущую нагрузку не повторять. HUMAN содержит только фактически открытый результат финального Save, без старых поручений на новое назначение. Второе уведомление process-slow — событие серии ревью, не два новых timeout; problems/advice сохранить локально, внешний отчёт не отправлять.

- 2026-11-30: Новый запрос доработки F18 по REWORK назначает проверку единственного оставшегося метода после уже внесённого assertIsDisplayed. Предыдущие runner завершены; один текущий scoped запуск, без product/test изменений.

- 2026-11-30: Финальная целевая проверка F18 на f291125 PASS: compile+1 test,0 skip, exit0/59.380s, cleanup чистый (run-l9cj1597). Последний Save принят; диагностические задачи закрыты актуальным результатом, исторические FAIL не переписаны. HUMAN больше не содержит открытых поручений; единого5/5/device PASS не заявлять.

## decisions

- FERVOTV-20: расширять только три разрешённых androidTest-файла; PLAN и task-отчёты сопровождают работу. ADB devices пуст: phone/forced-TV остаются BLOCKED, выполняется compile androidTest без запуска эмулятора. Для проверки реальной сессии тест читает private currentPlayer через reflection, production API не меняется.

- FERVOTV-20: по уточнению арбитра перенести унаследованную часть HUMAN побайтно в .task/HUMAN-ARCHIVE.md; активный HUMAN содержит только три новых блокера F20. Старые результаты остаются историей. Поручение по PAT централизовано в F31, подтверждения исполнения нет; настройки/секреты и human-done не трогать. Текущий путь архива: `.task-conveyor/task/HUMAN-ARCHIVE.md`.

- FERVOTV-20 REWORK: A1 исправляется аппаратным Back в TV-сценариях (после ошибки первый Back скрывает panel, второй закрывает плеер). A2: использовать существующий FileProvider .uitest cache/updates и ActivityMonitor для возврата синтетического URI в настоящий OpenDocument launcher; production/provider/manifest не менять. Это проверка UI-контракта импорта, а не внешнего системного picker. Новый REWORK назначает один ограниченный compile androidTest; ADB перепроверен, список пуст. Исходное удаление LESSONS-NEW конвейером не включать в коммит.

- FERVOTV-20 REWORK-2: ожидание URI import должно включать настройки, очищенный пароль источника и passwordMissing вместе с history/library; порядок Repository.restore не менять. Выполнить один compile androidTest; ADB пуст, device-метод остаётся BLOCKED.

- FERVOTV-20: владелец подключил телефон и назначил продолжение. Один compile+assemble обоих .uitest APK текущего head, затем методы по одному с явным serial и locks. Исходные удаления HUMAN/LESSONS-NEW принадлежат конвейеру; старый HUMAN не восстанавливать автоматически. Только новые остатки после проверки.

- FERVOTV-20 phone: URI touch PASS; forced-TV rail RequestFocus не удержан; каталогный selector совпадает с быстрым Continue; EPG hit может находиться ниже viewport; history Back может закрыть клавиатуру. Исправлять только тестовые helpers/селекторы/scroll. Background ActivityScenario остановилась на PAUSED: заменить принудительное CREATED реальным moveTaskToBack/возвратом task, сохранить проверки pause/позиции/rotation. Сохранять исходную матрицу 6fc7097, повторять только затронутые методы на новой тестовой голове.

- FERVOTV-20 device: focus-wait исправил forced-TV URI и history/favorite menu; поиск должен открывать TV SearchField pill и завершать ввод IME Search до проверки Back. Изменяются только search/hidden сценарии, остальные уже пройденные ветки не повторяются.

- FERVOTV-20 background: реальный moveTaskToBack достиг pause, но возврат через Instrumentation.startActivitySync уничтожил ActivityScenario Activity (NPE, run-iwl4w827). Возвращать task обычным startActivity с копией исходного intent и REORDER_TO_FRONT/SINGLE_TOP, без создания новой Activity; сохранить assertSame.

- FERVOTV-21: целевой EPG — 300 000 000 байт распакованного XML по EPG-003 (12-epg.md); противоречие с 90-roadmap.md сохраняем в отчёте. Каждая ступень запускается отдельно, следующая требует PASS предыдущей; вход/БД/время/RAM/storage ограничены. Production и общий runner не меняются.

- FERVOTV-21, уточнение арбитра: HUMAN содержит только текущие блокеры F21; унаследованные поручения сохраняются побайтно в .task/F21-INHERITED-HUMAN.md и не назначаются повторно. Отзыв PAT остаётся открытым в F31. Новые проверки после timeout не назначены; решение о XML300МБ уже принято по EPG-003 и само по себе не блокирует F21. Текущий путь архива: `.task-conveyor/task/F21-INHERITED-HUMAN.md`.

- FERVOTV-21 REWORK: XMLTV содержит live-каналы, поэтому после импорта показываем LiveScreen с отключённым preview; VOD-ступени сохраняют LibraryScreen. PASS требует кадров после появления реального экрана, gzip проходит через общий unpacked(); ресурсные пороги и isolation не меняются.

- FERVOTV-21 второй REWORK: XMLTV открывает guide=true; в phone portrait canvas проверяем через длинное нажатие на ячейку передачи и название её меню, в forced-TV — название в GuideDetails. Глобальная ориентация и production не меняются; назначение арбитра разрешает host-проход только после свободного nonblocking preflight.

- FERVOTV-21, назначение арбитра: SDK adb devices -l пуст по проверке арбитра; подключение уже передано владельцу через F20. Не дублировать запрос; serial-lock порядок F20 → F21, нагрузка F21 только после явной передачи свободного телефона. Host закрыт ранее и не повторяется.

- FERVOTV-21, передача host-окна: завершённый run-hqj28zn3 exit0/168.5с с чистым cleanup освобождает host-lock штатным выходом runner; новых нагрузок F21 не запускать. Следующее окно — один compileUiTestAndroidTestKotlin финального HEAD F20; чужие процессы не трогать. Device остаётся F20 → F21.

- FERVOTV-21 REWORK P2/A2: first_screen_ms заканчивается на видимой строке первого экрана. Долгое нажатие, название передачи и ожидание frame callback остаются обязательными проверками после замера. Новая host-нагрузка не назначается до передачи окна обратно от F20; прежний compile PASS не переносить на изменённый HEAD.
