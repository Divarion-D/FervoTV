# Fervo TV

## Import provider catalogs {#ingestion}

tech: `Repository.kt` coordinates the M3U and Xtream implementations under `core/source` and the shared HTTP client under `core/net`.
needs: [persistence]
links: [experience, playback, media-lab]
files: [core/src/main/java/app/iptvplayer/core/Repository.kt, core/src/main/java/app/iptvplayer/core/source/**, core/src/main/java/app/iptvplayer/core/net/**, core/src/test/java/app/iptvplayer/core/source/**, core/src/test/java/app/iptvplayer/core/net/**]

- [x] Parse live and VOD entries from M3U and Xtream providers {#ingestion-parse-providers}
  tech: `core/src/main/java/app/iptvplayer/core/source/m3u/M3uParser.kt`; `core/src/main/java/app/iptvplayer/core/source/xtream/Xtream.kt`; `core/src/main/java/app/iptvplayer/core/source/xtream/XtreamLibrary.kt`
- [x] Cache provider responses and reload them through one repository API {#ingestion-cache-sources}
  tech: `core/src/main/java/app/iptvplayer/core/source/PlaylistCache.kt`; `core/src/main/java/app/iptvplayer/core/Repository.kt` (`load`, `recognize`, `episodes`)
- [ ] Combine multiple provider accounts in one library {#ingestion-multiple-providers}
  from: roadmap
  tech: intent is `SRC-013`–`SRC-015` in `docs/spec/90-roadmap.md`; current `Repository.kt` exposes one active `Source`, not a combined source set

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

tech: the adaptive Compose shell in `app-tv` consumes home, search, guide and logo projections from `core`.
needs: [ingestion, persistence]
links: [playback, configuration]

files: [core/src/main/java/app/iptvplayer/core/epg/**, core/src/main/java/app/iptvplayer/core/home/**, core/src/main/java/app/iptvplayer/core/search/**, core/src/main/java/app/iptvplayer/core/logos/**, app-tv/src/main/java/app/iptvplayer/MainActivity.kt, app-tv/src/main/java/app/iptvplayer/Input.kt, app-tv/src/main/java/app/iptvplayer/ui/HomeScreen.kt, app-tv/src/main/java/app/iptvplayer/ui/Live*.kt, app-tv/src/main/java/app/iptvplayer/ui/ReorderMode.kt, app-tv/src/main/java/app/iptvplayer/ui/GuideGrid.kt, app-tv/src/main/java/app/iptvplayer/ui/EpgBinding.kt, app-tv/src/main/java/app/iptvplayer/ui/LibraryScreen.kt, app-tv/src/main/java/app/iptvplayer/ui/SearchScreen.kt, app-tv/src/main/java/app/iptvplayer/ui/MoreScreen.kt, app-tv/src/main/java/app/iptvplayer/ui/VodPages.kt, app-tv/src/main/java/app/iptvplayer/ui/VodParts.kt, app-tv/src/main/java/app/iptvplayer/ui/Sections.kt, app-tv/src/main/java/app/iptvplayer/ui/ChannelLogo.kt, app-tv/src/main/res/**, app-tv/src/debug/**, app-tv/src/uiTest/**, app-tv/src/sharedUiTest/**, app-tv/src/testDebug/**, app-tv/src/androidTest/**]

- [x] Свести main с эфиром и провести единое время через Activity и телегид {#knowledge-f10-main-clock-step2}
  by: codex
  from: agent
  tech: шаг 2 после F12; main 6bba669 интегрирована только в epic; compile core/app/uiTest/AndroidTest успешна; 2 core + 6 UI + Settings route + строгий Activity/Day/Now clock = 10 принятых host-методов; последний run-2ai7w2d2 exit0, cleanup чистый. docs/F10_MAIN_CLOCK.md сохраняет также все FAIL и единичный Compose-сбой. Device 7/20 остаётся FAIL; F15 первым, F16 ждёт телефон; ADB/acceptance не запускались

- [x] Выполнить телефонную матрицу W3 и сохранить ошибки по каждому методу {#experience-f10-phone-matrix-20261129}
  by: codex
  from: agent
  tech: Два .uitest APK PASS; 20 device-запусков, 7 PASS/13 FAIL/0 skip. Phone6/10, forced-TV1/10; cleanup без потомков, TV override восстановлен. .task/F10-DEVICE-CHECK.md и .gradle/scoped-check/epic-device-matrix-20261129/junit.xml. Приёмка остаётся FAIL.

- [x] Дополнить телефонные маршруты эфира поиском, обновлением и пультовым вводом {#experience-f15-routes}
  by: codex
  from: roadmap
  tech: FERVOTV-15; только NavigationUiTest, LiveGuideUiTest, LiveRefreshUiTest; native touch и phone-forced-tv отдельно
- [!] Подтвердить новые маршруты ограниченными запусками на телефоне {#experience-f15-checks}
  by: codex
  from: roadmap

- 2026-11-29: Оба ревью сняли замечание о ссылке; остаётся A2 device. В F10 больше нет unmerged-файлов, но интеграция ещё staged на af3452f, чистая база не передана. Сохраняем гейт F10 → F15, старую базу не запускаем.

- 2026-11-29: По обоим ревью F15 доказательство ADB и ожидание базы хранятся в отслеживаемом .task/REPORT.md; ссылки на локальный неотслеживаемый handoff убрать. Проверки устройства по-прежнему ждут передачи базы F10.

- 2026-11-29: Повторное назначение F15 разрешает commit/push и issue to-review даже при внешнем блокере. A1 снято; A2 остаётся открытым до передачи чистой базы F10 после интеграции main/clock. F12 уже в epic@af3452f, но это не передача базы F15; старые APK не запускать.

- 2026-11-29: F15 проверяет только доступность USB ADB и передачу базы по F10-REWORK-OWNERS.md. До чистой обновлённой базы F10 сборка и device-прогоны запрещены; матрица на 2a95853 остаётся историческим результатом.
