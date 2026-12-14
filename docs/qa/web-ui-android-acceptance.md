# FERVOTV-79 — удаление Compose из Android

14.12.2026. **Код перехода подготовлен в ветке; приёмка/Go-No-Go — частично.**
По последней коррекции владельца удаление готовится до минимального live-стенда.
Это не готовый выпуск и не разрешение мержить старый документационный `c4db560`.
Два clean-ревью этого коммита относились только к документации.

## Что изменено

MainActivity сохраняет стабильное имя обоих launcher-входов, запускает DesignActivity
и завершается. Единственный пользовательский UI — пакетный web-ui в assets **всех**
вариантов. Compose-маршруты/экраны, returnToCompose, classic action, compose-extra и
ENABLE_WEB_UI/fervoWebUi удалены. Ошибки загрузки/renderer, timeout подключения и
неответивший Back показывают native Retry/Exit без автоматического перезапуска;
Retry создаёт свежий WebView, штатный Back из корня завершает Activity.

Сохранены Repository/Room/миграции, Media3/TextureView/субтитры, язык, CrashLogger,
watch history, background/foreground/release и PiP. Общая файловая часть прежних
SettingsFile/Texts перенесена в web/: тот же backup, подтверждение замены/экспорта
паролей, системные диалоги и Downloads fallback. Выбор M3U проходит OpenDocument,
persisted read grant и прежний Repository; JS не получает произвольный URI/Intent.
Файловые действия не перекрываются; отмена освобождает следующий запрос.

## API21–22 и граница моста

minSdk **21** сохранён. API23+ использует прежний platform MessagePort, вынесенный
в PortBridge. Типы новых error/renderer callbacks также изолированы по SDK.
API21–22 получает LegacyBridge на AndroidX WebKit 1.10.0, только при наличии
`WEB_MESSAGE_LISTENER` у provider. Listener устанавливается до загрузки: exact
`https://appassets.androidplatform.net`, `isMainFrame`, точный текущий URL и поколение
документа проверяются до обработки. Старые async replies отбрасываются. Доступ
к file/content URL выключен, subframe index запрещён, CSP закрывает frames/objects.
`addJavascriptInterface`, wildcard origins и понижение изоляции не используются.
[Контракт AndroidX](https://developer.android.com/reference/androidx/webkit/WebViewCompat#addWebMessageListener(android.webkit.WebView,java.lang.String,java.util.Set,androidx.webkit.WebViewCompat.WebMessageListener)).

При отсутствии feature показывается требование обновить Android System WebView
с Retry/Exit. Это **реализованный совместимый путь; minimum runtime не проверен**.
На хосте нет API21–22 system-image/AVD/emulator или /dev/kvm; доступный физический
телефон API33 не заменяет минимум. Нужен реальный API21–22 provider: подключение,
request/reply/events, reload/stale replies, проигрывание и ошибочный старт. До этого
и согласованного Android Go/No-Go выпуск/мерж не разрешён. SDK не повышен.

## Перенос обязательных сценариев

NavigationUiTest/HomeResumeUiTest удалены после переноса контрактов на WebView.
Методы перенесены на изолированный .uitest-профиль; ниже зафиксирован адресный
API33 functional PASS после подключения телефона. Остальные методы не прогонялись.
Остальные удалённые Compose UI-тесты больше не тестируют существующий интерфейс;
их исторические PASS не переносятся на WebView. Core/API tests/fixtures сохранены.

| Исходный метод | WebView-метод в androidTest | Контракт |
|---|---|---|
| NavigationUiTest.navigatesWithTheDeviceInputMode | WebLiveUiTest.navigatesWithTheDeviceInputMode + remotePreviewDigitsRecallAndRecentKeepSession | Оба launcher intent, live → player → Back; remote paging, preview/full с тем же timeline/session, цифры/Recall, recent-панель |
| channelKeysWrapDuringLoadingAndControlsReturnFocus | WebLiveUiTest.channelKeysWrapDuringLoadingAndControlsReturnFocus | Pending HTTP, CHANNEL/PAGE/DPAD/MEDIA keycodes, wrap и возврат focus |
| previousControlWalksAdjacentChannelsInsteadOfRecalling | WebLiveUiTest.previousControlWalksAdjacentChannelsInsteadOfRecalling | Previous 3 → 2 → 1 без recall |
| sideRailReturnsToTheSameChannel | WebLiveUiTest.sideRailReturnsToTheSameChannel | Rail → тот же канал |
| phonePortraitGesturesAndTouchTargets / phoneLandscapeGesturesAndTouchTargets | Одноимённые WebLiveUiTest | Long press, свайпы каналов/панелей, цели ≥48 CSS px в обеих ориентациях |
| searchBackRestoresTheLiveList | WebLiveUiTest.searchBackRestoresTheLiveList | Реальный ввод, IME/Back, live-список |
| HomeResumeUiTest.homeContinueStartsAtSavedPosition | WebPlayerControlsUiTest.homeContinueStartsAtSavedPosition | Home Continue, позиция и продвижение native player |
| filmCardContinuesAtSavedPosition | WebPlayerControlsUiTest.filmCardContinuesAtSavedPosition | Карточка фильма → продолжение |
| historyContinuesAtSavedPosition | WebPlayerControlsUiTest.historyContinuesAtSavedPosition | История → продолжение |
| resumedVodSurvivesBackgroundAndRotation | WebPlayerControlsUiTest.resumedVodSurvivesBackgroundAndRotation | Активное VOD, background/foreground и rotation |
| playbackErrorCanReturnToFilmCard | WebPlayerControlsUiTest.playbackErrorCanReturnToFilmCard | Недоступный media URL, Retry и Back к карточке |
| cancellingNextEpisodeKeepsCurrentEpisode | WebPlayerControlsUiTest.cancellingNextEpisodeKeepsCurrentEpisode | Отмена auto-next, завершение текущего без записи следующего |
| nextEpisodeCrossesSeasonBoundary | WebPlayerControlsUiTest.nextEpisodeCrossesSeasonBoundary | MEDIA_NEXT через границу сезонов, start=0 |

Проверка отсутствующего документа теперь называется
`WebLiveUiTest.missingPackagedDocumentShowsRetryWithoutStartingAnotherActivity`:
диагностика, отсутствие цикла и ручной Retry. WebSettingsUiTest проверяет web-write,
Repository, повторную Activity и отмену системного выбора без Compose-read.
WebColdResumeUiTest остаётся двухпроцессным WebView-сценарием. Compose-only F74/F75
instrumentation/profile удалены; исторические snapshots/арифметика сохранены,
старые команды требуют ревизии `8223097`.

## Единственный отчёт о сбое ADB

Прежняя попытка .uitest.f79 на **физическом TECNO CH6i/API33** установила оба
синтетических APK, но потеряла ADB на первом
`WebLiveUiTest#navigatesWithTheDeviceInputMode`/phone. `run-tdnd8w0s`: exit255,
84.849s, JUnit-результата нет; initial cleanup_errors=[1,124,124]. Причина потери
транспорта и результат начавшегося теста неизвестны. После reconnect выполнена
только cleanup: `.gradle/fervotv79/device-cleanup.json` PASS/errors=[], оба своих
пакета удалены, процессов нет. Базовый .uitest и пользовательский release не трогались.
Это не media PASS и не доказанная ошибка только среды. Повторных F76/test-release
прогонов в этом изменении нет; стенд/runner не расширяются.

## Факты выпуска и открытый остаток

Владельцем уже подтверждён signed test release 1.0.3 `f7ce0bf`, WebView включён,
SHA-256 `ef1bfcd65aed58bc9d55aaab064c28a371a89b504c6beb2fa5851d31106e971c`.
TECNO CH6i/Android13, firmware CH6i-H6921A-T-RU-240619V2327, WebView158.0.8127.92:
update поверх release без очистки, подпись/байты/foreground DesignActivity/WebView
совпали. Запуск повторно не доказывался; наблюдение, медиаприёмка и performance
этим не подтверждены. Новый APK пользователю не устанавливался.

SET разобран по прежнему коду ниже: PlayerMemory и реальные параметры источника
восстановлены. DNS/прокси и закрепление до удаления Compose не были реализованы;
их прежнее включение в HUMAN как потерянных функций было ошибкой.
Изолированное обновление без clear-data с сохранностью settings/favorites/VOD и
ручной Retry проверены на API33 (результаты ниже). Остаток приёмки: minimum
provider и согласованное Android Go/No-Go по наблюдению/допускам. Phone forced-TV не является аппаратной TV-приёмкой.
QA-UI-001, MPT-001/009/011/014 остаются частичными/не проверенными по прежним
runtime/performance критериям. Изменены только затронутые QA-контракты; общий roadmap
и фазовые статусы не повышены.

## Удалённые файлы и зависимости

Прежние файлы ниже удалены; общая platform-часть SettingsFile/Texts перемещена,
а не выброшена. В strings.xml удалены недостижимые UI-only определения; общие
сообщения файлов/ошибок/системных действий и RU/EN остались.

- `app-tv/src/androidTest/java/app/iptvplayer/`: `CatalogPerformanceUiTest.kt`, `EpgInteractionUiTest.kt`, `HomeResumeUiTest.kt`, `LibrarySearchHistoryUiTest.kt`, `LiveGuideUiTest.kt`, `LiveRefreshUiTest.kt`, `NavigationUiTest.kt`, `P0ImportFrameUiTest.kt`, `PlayerFilesUiTest.kt`, `PlayerInteractionUiTest.kt`, `RemoteAcceptanceUiTest.kt`, `SettingsUiTest.kt`, `SourcesUiTest.kt`.
- `app-tv/src/main/java/app/iptvplayer/ui/`: `ChannelLogo.kt`, `Components.kt`, `EpgBinding.kt`, `EpgSettings.kt`, `GuideGrid.kt`, `HomeScreen.kt`, `LibraryScreen.kt`, `LiveManagementScreen.kt`, `LiveParts.kt`, `LiveScreen.kt`, `MoreScreen.kt`, `PlaybackOverlay.kt`, `PlayerScreen.kt`, `PlayerTools.kt`, `ReorderMode.kt`, `SearchScreen.kt`, `Sections.kt`, `SettingHelp.kt`, `SettingsFile.kt`, `SettingsScreen.kt`, `SetupScreen.kt`, `Sheet.kt`, `SourceSelector.kt`, `SourcesScreen.kt`, `SubtitleOverlay.kt`, `Texts.kt`, `Theme.kt`, `VideoPanels.kt`, `VodPages.kt`, `VodParts.kt`, `VodPlayer.kt`.
- `app-tv/src/main/res/drawable/*.xml` — все 57 прежних UI-иконок; launcher/banner находятся в других каталогах и сохранены.
- `app-tv/src/main/res/values-ru/` — те же удалённые UI-only XML, что в `values/`.
- `app-tv/src/main/res/values/`: `background_status.xml`, `display_policy.xml`, `epg_binding.xml`, `epg_settings.xml`, `library_management.xml`, `live_badges.xml`, `live_management.xml`, `log_export.xml`, `player_actions.xml`, `settings_help.xml`, `source_strings.xml`, `subtitle_offset.xml`.
- `app-tv/src/test/java/app/iptvplayer/`: `SectionNavigationTest.kt`.
- `app-tv/src/testDebug/java/app/iptvplayer/`: `ActivityGuideClockTest.kt`, `BackgroundStatusUiTest.kt`, `BrokenLogoCacheTest.kt`, `ChangelogUiTest.kt`, `DesignInteractionUiTest.kt`, `EpgBindingUiTest.kt`, `EpgSettingsUiTest.kt`, `ExternalPlayerTest.kt`, `LandscapeNavigationUiTest.kt`, `LibraryManagementUiTest.kt`, `LiveBadgesUiTest.kt`, `LiveManagementTest.kt`, `LiveNavigationTest.kt`, `LogExportUiTest.kt`, `PlaybackOverlayUiTest.kt`, `PlayerFocusUiTest.kt`, `PlayerSettingsUiTest.kt`, `RadioPlaybackUiTest.kt`, `RemoteInputModeRule.kt`, `ReorderModeTest.kt`, `SettingHelpUiTest.kt`, `SourceScopeUiTest.kt`, `SourcesManagementUiTest.kt`, `StreamDetailsUiTest.kt`, `SubtitlePickerUiTest.kt`, `VodControlsTest.kt`.
- `tools/web-ui-perf/androidTest/`: `NativeInputPerfTest.kt`, `PerfPairTest.kt`.
- `tools/web-ui-perf/`: `profile.gradle`.
- `tools/web-ui-upgrade/`: `ProfileUpgradeUiTest.kt`.

Удалены Kotlin Compose plugin (root/app), Compose BOM, material3, activity-compose,
lifecycle-runtime-compose, coil-compose, paging-compose, ui-test-junit4 и
ui-test-manifest (debug/uiTest/androidTest). Явные activity-ktx/lifecycle-runtime-ktx
сохраняют native lifecycle; WebKit нужен для origin-scoped minimum transport.

## Адресные проверки текущего диффа

| Проверка | Фактический результат | Локальный evidence |
|---|---|---|
| assembleDebug, итоговый код | exit0 / 92.368s | `.gradle/scoped-check/run-6l7nb9ai/result.json` |
| assembleRelease, итоговый код | exit0 / 236.705s | `.gradle/scoped-check/run-i4wkt0bp/result.json` |
| compileUiTestAndroidTestKotlin, перенесённые проверки | exit0 / 130.249s | `.gradle/scoped-check/run-vcim61g5/result.json` |
| dependencyInsight: androidx.compose / releaseRuntimeClasspath | exit0 / 33.512s; Compose не найден | `.gradle/scoped-check/run-vf78rxl1/result.json` |
| Compose imports/plugins/route flags в Android source sets/builds | 0 совпадений | app-tv/src, app-tv/build.gradle.kts, build.gradle.kts |
| Оба APK | minSdk21; index/startup/app/styles присутствуют; app.js совпадает с исходником | aapt badging и чтение ZIP assets |
| Изменённые JS | node --check; 4 адресных Node/headless PASS (включая оба формата транспорта и файловые actions) | `.gradle/scoped-check/run-5f280mz0/` |
| check_profile.py --self-test | PASS, 76 assert | тот же run-5f280mz0 |
| Kotlin host | 17 PASS в двух классах; отдельно 1 PASS файловой блокировки и 1 PASS языка SDK34 | run-7h6bdcoh, run-zahlec_w, run-vhrig9b2 |

Тесты host используют Robolectric/модели портов и browser mocks; это не Android
WebView provider/live acceptance. Точный фильтр языкового метода исключил `[25]`:
SDK25 не выполнен, PASS ему не присвоен. Полный suite не запускался.

Первый JS запуск остановился до browser case из-за NODE_PATH, после указания уже
установленного Playwright адресные 4 кейса и checker прошли. Первый Kotlin запуск
не дошёл до assertions: Test JVM пыталась создать lock в readonly user.home
(run-9xq9hjj6). После локального Test.systemProperty 17 кейсов прошли, а новая
проверка блокировки увидела старый class без busy (run-7h6bdcoh). После пересборки
она потребовала дождаться queued cancel callback в тесте (run-nqrmlph6); с idle
только этот метод прошёл (run-zahlec_w). Языковая правка отдельно проверена на SDK34
(run-vhrig9b2). Ранние debug/release PASS до последних правок сохранены в
run-5iwovty2/run-b7ikw18m; итоговыми считаются строки таблицы выше.

Сборки использовали tools/web-ui-acceptance/profile.gradle и тестовую подпись.
APK на телефон не устанавливались. У завершённых прогонов cleanup_errors=[] и
live_descendants=[]; собственных фоновых команд не оставлено.


Только TASK.md и адресные проверки изменённого кода; полного suite, новых device
прогонов, магазинов и повторной сверки Projects нет. Старый общий
`run-ekg_7mzv` завершился exit124/720.942s; его частичный .uitest APK не использовать.
Новые операции идут раздельно, без повышения лимитов и оставленных процессов.

## Доработка по обоим AI-ревью после 61fc761

Три кодовых замечания исправлены; приёмка minimum/live/Go-No-Go не повышена.
- Native live фокусирует видимый `#player` с tabindex=-1; стрелки/Enter и возврат из панелей используют этот контейнер. Обычный demo-video сохраняет прежний фокус.
- После восстановления channels `home()` существует, но `home().history` ещё undefined. До ответа отображается пустой массив; запрос начинается, поздний отказ не открывает закрытую панель, повторное открытие получает данные.
- Автопереход заменяет фрейм текущего плеера и убирает диалоги над ним. Закрытые browser entries ссылаются на обновлённый frame; Back пропускает их, Forward возвращает новую серию. Та же семантика сохранена без History API.

В существующем player-controls.test.js переиспользован platform API fixture:
6 уникальных адресных browser-кейсов PASS (4 основных, fallback Back, demo digits),
JS syntax PASS, checker76 PASS. До исправления четыре проверки воспроизвели дефекты
(run-2tlkh8td). В промежуточном run-fg3fn5r2 ошибочными были тестовый selector
`.screen-show` и ожидание видимости пустого div; исправлены на карточку с эпизодами
и видимый диалог с attached-контейнером. Адресные итоговые проверки:

| Проверка | Результат | .gradle/scoped-check/ |
|---|---|---|
| mobile/TV autoplay с audio dialog, Back/Forward; native focus/keys; restored history + late failure | exit0 / 9.413s | run-i6ds4xi3 |
| Back после autoplay без History API | exit0 / 3.291s | run-4yxt_yvt |
| Demo: уникальный номер/неоднозначный номер | exit0 / 3.203s | run-8xy_5myt |
| assembleDebug с тестовой конфигурацией | exit0 / 92.002s | run-i_r7v4_5 |
| assembleRelease с тестовой конфигурацией | exit0 / 116.252s | run-ee1ymxq2 |
| dependencyInsight androidx.compose / releaseRuntimeClasspath: NONE | exit0 / 29.042s | run-7xjdux3m |

Source scan Android imports/plugins/route flags: 0. Все завершённые проверки имеют
cleanup_errors=[]/live_descendants=[]. Это headless DOM/keyboard и mock platform API,
а не реальный Android provider или аппаратный TV. Установленный release не менялся,
device/F76/полный suite не запускались. QA-UI-001 и MPT-009/014 остаются частичными;
прежние HUMAN minimum/update/SET/наблюдение действуют, разрешения на main/release нет.


## Подключённый телефон: адресная проверка TASK, 14.12.2026

**Итог: обязательный функциональный поднабор API33 PASS; общая приёмка частично.**
Физический TECNO CH6i, Android13/API33, firmware CH6i-H6921A-T-RU-240619V2327,
WebView com.google.android.webview 158.0.8127.92. Phone и phone-forced-TV с
программными клавишами — функциональная проверка телефона, не аппаратного TV.
Пользовательский release и ранее установленный базовый `.uitest` не менялись.

Использованы существующие fixtures/media и тесты; публичные runner/стенд не расширены.
Профиль `.uitest.f79` проверил оба launcher → эфир с продвижением Media3 → Back,
settings write/restart и системный file-picker cancel/focus. После отсутствующего
пакетного документа проверены native Retry, новая Activity и подключённый WebView.

| Проверка | Результат | .gradle/scoped-check/ |
|---|---|---|
| WebLiveUiTest#navigatesWithTheDeviceInputMode, phone | exit0 / 19.217s | run-_jed5vwb |
| Тот же метод, phone-forced-tv | exit0 / 17.582s | run-2n1_fmvb |
| missingPackagedDocumentShowsRetryWithoutStartingAnotherActivity, phone | exit0 / 9.696s | run-hk9q63i5 |
| WebSettingsUiTest#webWriteRestartAndCancelFileChoice, phone | exit0 / 15.593s | run-6vltl5n2 |
| WebColdResumeUiTest#seedAndSeek → APK update → #resumeAfterProcessStop, phone | exit0 / 29.614s | run-24of_gzn |
| Те же два отдельных instrumentation-вызова, phone-forced-tv | exit0 / 27.919s | run-_4zw9sg0 |

Для update использована разовая локальная конфигурация существующего
`run_cold_resume.py`: установка архивного baseline `.uitest.upgrade74`, seed/seek,
force-stop, `install -r -t` текущего APK, затем второй метод в новом процессе.
Clear-data отсутствует. ID/подписи проверены до установки, оба versionCode=7:
это замена APK на тестовом профиле, не новая production-версия и не downgrade.
Baseline SHA256 `d03e8f35988d72ee1e0613e24b2a576858b2fcb3ea3dfd11b698f4b306a74283`,
candidate SHA256 `c2e27ef173590c06c5b77d003d49c6593f3f721e7c91b9e5438393e51a764c24`.
В обоих режимах PID сменился, sourceId сохранился, favorite=true, volume=40,
positionMs=25000 до/после; resumedPositionMs=25160/25117 и дальнейшее продвижение
проверены тестом. Снимки, APK identity и результаты — в существующем
[checks.json](evidence/FERVOTV-79/implementation/checks.json), `connectedAcceptance`.

Две первичные ошибки тестовой связки сохранены: run-7ye6t5kd (exit1/21.980s,
потерянный evaluateJavascript callback при reload) и run-sq9u07jj (exit1/69.479s,
ActivityScenario.close оставался PAUSED после Intent router). Исправлены bounded
ожидание перезагрузки и explicit Intent без action как у router: launch(Class)
добавлял ACTION_MAIN, после onNewIntent lifecycle matching переставал совпадать.
Успех сценария до ошибки cleanup не засчитывался как JUnit PASS. Повторы выполнены
только после этих адресных исправлений; production Kotlin в этом ходе не менялся.
UItest app/test собраны отдельно, последний test build exit0/80.078s;
upgrade app/test — exit0/93.790s и exit0/80.382s. Предыдущие debug/release,
Compose NONE/source scan и JS/checker результаты e55b91e выше остаются актуальны.

Каждый instrumentation-вызов ограничен одним Class#method и deadline300, с serial
lock. Все завершённые проверки: cleanup_errors=[]/live_descendants=[]. После
прогонов оба новых профиля и их test APK удалены (Success), reverse пуст;
собственные media supervisors остановлены SIGTERM (exit143, без timeout и детей).
Исторический ADB failure выше сохранён; нового transport failure не было.

MPT-001 — подтверждён этот синтетический API33 update, общая матрица остаётся
частичной. MPT-009/011/014 и QA-UI-001 не повышены до полной приёмки: minimum
API21–22, расширенный SET-паритет, наблюдение/допуски и Android Go/No-Go открыты.
Полный suite, F76/F86 повтор, perf, магазины и hardware TV не запускались.

## Восстановление SET по сверке прежнего кода

14.12.2026, продолжение после `0842ea8`. **Технический остаток прежнего SET
восстановлен; общая приёмка остаётся частичной.** Сопоставлены `main@dbb1603` и
`61fc761^`: blob SettingsScreen одинаковый `a95f342a5ec77dab978bb0a58b6d801a13341026`.

| ID / сценарий | Реальный прежний контракт | Изменение F79 |
|---|---|---|
| SET-007, закрепление | В спецификации план P6/⬜; в SettingsScreen, Settings/Repository и профиле реализации не было | Не вводится новая функция. Прежняя квалификация HUMAN как потери при удалении Compose исправлена |
| SET-008, DNS/прокси | План P6/⬜; UI, полей Settings и собственного DNS/proxy-хранилища не было | Не меняются сеть, секреты и профиль; статус ⬜ сохранён |
| SET-009, сбросы PlayerMemory | SettingsScreen:556–568,660–666: восемь действий, счётчики, подтверждение, отдельные live-only ENGINE/FORMAT | settings.get.playerMemory, settings.action с confirmed=true, счётчики/диалог в группе плеера; только выбранный Kind/liveOnly |
| SET-010, параметры источника | SourcesScreen:282–297,327–336: User-Agent, Referer, Xtream HLS; полная будущая матрица override не была реализована | source.update.options по sourceId без подключения, HLS и явная очистка/замена заголовков в существующей форме; статус общей матрицы ⬜ сохранён |

Все действия SET-009 доступны: reset-engine, reset-live-engine, reset-live-format,
reset-scale, reset-volume, reset-audio-delay, reset-audio-track, reset-subtitle-track.
Форматный счётчик теперь считает только live, как и действие. Нет подтверждения,
неверные типы и лишние поля — INVALID без сброса. UI блокирует дубли, отмена не
отправляет запрос, отказ сохраняет счётчики, успешный Back обновляет страницу и
возвращает фокус. Кнопки имеют разные доступные имена с видом сброса.

Source options разрешают только hls (boolean/Xtream), userAgent/referer (строки,
без control characters); пустая строка удаляет заголовок, пропуск сохраняет.
options и connection взаимоисключающие. Изменения проходят прежний
Repository.updateSource/loadSource; sourceId/selection/primary и чужой кэш
сохраняются, credentials и заголовки не выдаются обратно в JS. Платформы без
editableOptions/playerMemory сохраняют прежний UI. Схемы БД, миграции, ключи
PlayerMemory и хранилища профиля не менялись; liveFormat — только новый счётчик.

Адресные результаты в существующем [checks.json](evidence/FERVOTV-79/implementation/checks.json), setParity:
- Native API: 3/3 PASS, run-qfxv0tr4, exit0/73.893s — все восемь сбросов и live/VOD-граница, invalid patch/mute, options/clear/HLS, атомарность, новый Repository и приватность wire.
- Browser: 8 уникальных адресных кейсов PASS — phone/TV reset/cancel/error/focus, phone/TV source options, два прежних settings persist, webOS writable subset и preview-setting regression. run-h3b5v883 дал 5 PASS и 2 сбоя счётчика; исправленные reset и fixture — run-mvkj98pf, 3 PASS/3.032s.
- JS syntax PASS; checker self-test 76 PASS (run-guh_0kvm, exit0/2.585s).
- assembleDebug/assembleRelease с проектной тестовой конфигурацией и dependencyInsight releaseRuntimeClasspath: exit0/297.500s, run-r18t3b1u. Compose-зависимостей NONE; Android imports/flags scan=0. Первичная debug-сборка — run-i7gec20a, exit0/184.936s.

Первичные ошибки сохранены: run-h30a0e1a — отсутствовал ожидаемый Playwright browser
revision, использован установленный headless_shell без загрузки; run-h3b5v883 —
счётчик после Back не обновлялся (исправлен refresh); run-z511w_fz — тест освобождал
предыдущий host callback вместо нового (bounded ожидание pending callback);
run-39sghzk8 — синтаксическая ошибка добавленного теста, исправлена до JUnit PASS.
Все supervisors завершены с cleanup_errors=[]/live_descendants=[].

Новых device/стенда/runner нет. F76/F86 и phone live/update `0842ea8` не повторялись:
launcher, lifecycle, bridge и player media-код этого evidence не менялись.
Сохраняются minSdk21 и два условия владельца: доступ/приёмка API21–22 provider
и Android Go/No-Go по выпуску/наблюдению/порогам. До них main/release запрещены;
ID/частичные статусы и полные будущие SET-критерии сохранены. Полный suite не запускался.


## Повторная доступность minimum после слияния в main

14.12.2026 17:35 UTC: `cd7f1d5` уже входит в `main@b62ca09` (проверено по
Git ancestry). Это факт слияния кода, не приёмка minimum и не Android Go/No-Go.
Read-only проверка доступности `run-vq682uc5`: exit0/0.234s, deadline60,
cleanup_errors=[]/live_descendants=[]. Этот exit0 относится только к инвентаризации.

ADB видит одно готовое устройство — TECNO CH6i/API33. В проверенном SDK
`/home/divarion_d/Android/Sdk` отсутствуют emulator binary и установленные system
images; в `/home/divarion_d/.android/avd` и task-local `.gradle/test-home/.android/avd`
нет настроенных AVD. Доступный minimum-стенд/готовый образ не найден;
фактический provider на API21–22 поэтому также не проверен.

**Результат: BLOCKED, minimum runtime не проверен.** Request/reply/events,
origin/main-frame/URL/document guards, reload/stale replies, media и ошибочный
старт/Retry/Exit не запускались. Никаких сборок, установок, нового стенда/эмулятора,
нагрузок API33, повторов F76/F86/live/update/SET или полного suite не было.
Код и пользовательский release не менялись, minSdk21 сохранён.

Вопрос доступа владельцу: предоставить существующий API21–22 стенд либо готовый
образ, фактический WebView provider/version и способ доступа к нему. До доступа
техническая minimum-приёмка заблокирована. Отдельное решение владельца Android
Go/No-Go по наблюдению, input/performance и порогам остаётся открытым.
ID и частичные статусы сохранены. Evidence — существующий
[checks.minimumApi21_22.availabilityRecheck](evidence/FERVOTV-79/implementation/checks.json).
