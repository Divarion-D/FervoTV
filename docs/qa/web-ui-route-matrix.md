# FERVOTV-75 — скорость и готовность маршрутов

13.12.2026, база W5 `67fd254` эпики FERVOTV-59. Итог: **частично**.
Сравнение и API-привязка не означают разрешение массового включения сайта.
Ни один физический LG/Samsung и ни одна публикация здесь не приняты.

Документ — назначенное FERVOTV-75 приложение к
[MPT-009/011/014](../spec/34-multiplatform.md) и
[QA-UI-001](../spec/90-roadmap.md#сквозная-задача-qa-ui-001).
Общие `34-multiplatform.md`, roadmap и [итог интеграции](web-ui-finalization.md)
обновлены финализатором после W6 со статусом «частично». Существующие ID и исходное
performance-evidence F75 сохранены; probe/pair не повторяются. F81 после F59 — отдельный
input-only этап, F79 сохраняет after-76/78/81. Пороги и physical TV — manual F76 владельца.

Продолжение F79 после статического аудита: [реализация и Android-проверки](web-ui-android-acceptance.md).
Сведения владельца о signed WebView-release закрывают прежнюю неопределённость
факта выпуска/запуска; длительное наблюдение и минимальный API ими не приняты.
14.12.2026 адресный функциональный поднабор TASK прошёл на TECNO CH6i/API33:
оба launcher, эфир/Back, ошибка пакета/Retry, настройки и update/VOD resume
в phone и phone-forced-TV. Evidence — в отчёте по ссылке выше и
[checks.connectedAcceptance](evidence/FERVOTV-79/implementation/checks.json).
MPT-001 — частично по общей матрице; MPT-009/011/014 и QA-UI-001 не повышены:
performance, minimum API21–22, SET-паритет и Go/No-Go остаются открыты.

## FERVOTV-79: условия удаления Compose — не подтверждены

Историческая сверка коммита `c4db560` от 13.12.2026 на `dbb1603` выполнена **до удаления**. Итог того шага —
**частично**: проверены исходные условия и состав переноса тестов; Android-код,
зависимости и прежние тесты сохранены. Удаление Compose и переход обоих launcher
входов на единственный WebView **не выполнены**.

| Условие | Фактическое основание | Остаток перед удалением |
|---|---|---|
| Приёмка Android F76 | [Карточка #76](https://github.com/Divarion-D/FervoTV/issues/76) прочитана вместе с комментариями: closed/completed, closed_at `2026-12-13T18:02:55Z`, комментариев 0. Описание требует результат и решение по каждой платформе | Закрытие карточки не содержит модель/прошивку/WebView, touch/TV-input результаты, решение о первом включении и срок наблюдения. В проверенных материалах фактическая приёмка Android не подтверждена |
| Выпуск с WebView и наблюдение | В `app-tv/build.gradle.kts` release `ENABLE_WEB_UI=false` по умолчанию; `fervoWebUi` позволяет явный override. [Итог F59](web-ui-finalization.md) не разрешает включение по одному merge | Код не доказывает, какой APK выпущен. Нужны идентичность включённого выпуска, период и результат наблюдения/решение владельца; таких сведений в проверенных материалах нет |
| Обновление #74 / MPT-001 | [Пять сохранённых снимков](web-ui-upgrade.md) повторно проверены checker: PASS; self-test 68 PASS | Это прежний синтетический phone API33 сценарий с возвратом в Compose, не обновление до клиента без Compose и не приёмка всех старых API/OEM |
| Паритет и производительность #75 / MPT-009/011/014 | Исходное evidence этой матрицы остаётся частичным. F86-V3 подтверждает narrow portrait readiness; последующий F86-R1 отдельно подтверждает профиль на момент чтения | Native DPAD/web input-пара, latency/EPG/total-memory, пороги и Go/No-Go не подтверждены. Readiness и read-only MATCH не заменяют эти результаты |
| Минимальный Android и WebView / MPT-001/002/014 | `minSdk=21`; `DesignActivity.shouldLaunch` требует API ≥23, транспорт использует `createWebMessageChannel`/`postWebMessage`. API21–22 сейчас получают Compose | Сохранение min21 требует безопасного работающего транспорта и проверки на минимуме; повышение minSdk может решить только владелец. Матрица вышеописанной поддержки не повышается |

LG/Samsung и аппаратный TV не являются самостоятельным блокером согласованной
Android-приёмки на телефоне. Неподтверждёнными остаются именно условия Android
из F79. Первичный restore FAIL F86 и неизвестная причина сохранены; закрытая
read-only диагностика F86-R1 не повторялась. Решения переданы в локальный HUMAN.md.

### Перенос NavigationUiTest и HomeResumeUiTest

Это статическая сверка исходников, **не исполнение тестов и не готовые замены**.
Все методы ниже остаются в прежних файлах до переноса и проверки контрактов.
Пути относятся к `app-tv/src/androidTest/java/app/iptvplayer/`.

| Прежние методы | Существующее пересечение DOM/WebView | Что ещё нужно перенести перед удалением |
|---|---|---|
| `NavigationUiTest.navigatesWithTheDeviceInputMode` | `WebLiveUiTest.previewFullNeighbourBackKeepsRefAndScroll`: live preview/full, DPAD_CENTER, сосед и Back, ref/scroll/focus | Полный маршрут touch Live → More → Back и все remote-переходы исходного метода |
| `channelKeysWrapDuringLoadingAndControlsReturnFocus` | Тот же WebLive тест проверяет соседа и возврат из full | Все CHANNEL/PAGE/DPAD/MEDIA keycodes при loading, wrap, закрытие controls и возврат focus |
| `previousControlWalksAdjacentChannelsInsteadOfRecalling` | WebLive проверяет следующий канал | Последовательные Previous 3 → 2 → 1 без recall |
| `sideRailReturnsToTheSameChannel` | WebLive сохраняет ref/scroll/focus после full-player | Выход в rail и возврат через категорию на тот же канал |
| `phonePortraitGesturesAndTouchTargets`, `phoneLandscapeGesturesAndTouchTargets` | Полной замены в рассмотренных WebLive/WebPlayerControls методах нет | Long press, свайпы каналов/панелей и цели ≥48 dp в обеих ориентациях |
| `searchBackRestoresTheLiveList` | WebLive открывает DOM-поиск и проверяет результаты | Ввод через IME/пульт, Back из поиска и восстановление live-списка исходного сценария |
| `HomeResumeUiTest.homeContinueStartsAtSavedPosition`, `filmCardContinuesAtSavedPosition`, `historyContinuesAtSavedPosition` | `WebPlayerControlsUiTest.panelTracksSeekRetryAndTwoEpisodes`: seek/save/reopen эпизода | Три самостоятельных входа Home/карточка фильма/история, сохранённый start и продвижение реального плеера |
| `resumedVodSurvivesBackgroundAndRotation` | WebPlayerControls проверяет сохранение **явной паузы** при background/foreground | Активное VOD с auto-pause/resume и rotation с сохранением Activity/session/позиции |
| `playbackErrorCanReturnToFilmCard` | WebPlayerControls вызывает `player.retry` | Реальная ошибка недоступного media URL, видимый Retry и Back к карточке фильма |
| `cancellingNextEpisodeKeepsCurrentEpisode` | Полной замены в рассмотренном WebPlayerControls методе нет | Отмена auto-next через Back/Cancel, завершение текущего без записи следующего |
| `nextEpisodeCrossesSeasonBoundary` | WebPlayerControls нажимает DOM Next между двумя эпизодами | Граница сезонов и `KEYCODE_MEDIA_NEXT` с правильным start=0 |

Исходные файлы и upgrade-harness не удалялись. Весь набор прежних UI-тестов
по-прежнему требует переноса; таблица фиксирует только два явно названных в F79
файла. Наличие DOM-кнопки или API-проверки не считается заменой device-сценария.

### Выполненные проверки F79 и граница результата

[checks.json](evidence/FERVOTV-79/checks.json) содержит команды и результаты:
checker self-test — 68 PASS; checker прежних пяти снимков — PASS/errors=[];
статически сверены launcher/флаги/minSdk/transport и названные тесты.
Новых JS/Python/Kotlin изменений нет. Сборки debug/release, dependencyInsight
после удаления и живой upgrade/оба launcher/ошибка пакета/настройки/избранное/VOD
**не выполнены**: удаление остановлено на предварительных условиях задачи.
Полный набор тестов не запускался. Прежние PASS не переименованы в проверки F79.

ID, структура и статусы MPT-001/002/009/011/014 и QA-UI-001 сохраняются: реализация
Android не менялась, новых оснований повысить статус нет. Этот раздел и дополнение
к upgrade синхронизируют фактический остаток перед ревью; общая фаза не закрыта.

## База и воспроизведение

- Один универсальный Android `.uitest` APK: полный `web-ui/` и действующий Compose,
  одинаковый build profile и SHA-256 для обоих маршрутов. Release/debug пользователя
  не заменяется. Профиль сборки и instrumentation находятся только в
  [tools/web-ui-perf](../../tools/web-ui-perf/README.md).
- Общий синтетический источник loopback `multi.mp4` с одним SHA-256, 400 каналов,
  57 600 передач: 144 получасовые передачи на канал. Источник, время начала EPG,
  настройки и данные сохраняются между двумя измерениями. Демо-каталог не измеряется.
- Порядок Compose → web фиксирован; **один парный прогон**. Для холодного старта и
  первого кадра n=1 на маршрут: повторяемость и межпрогонный разброс не установлены.
  Шесть клавиш/свайпов и три снимка PSS — наблюдения внутри пары, не новые пары.
- Методика и границы каждой метрики — в README инструмента. `compare.py` сохраняет
  n/median/min/max/stdev и относительную разницу web к Compose. Для n=1 stdev=null;
  отсутствие метрики не превращается в ноль/PASS. Порог отсутствует → OPEN_THRESHOLD.

## Результат ограниченной phone-пары

Физический **TECNO CH6i, Android 13 / API 33**, приложение **phone forced-TV**,
WebView **com.google.android.webview 158.0.8127.92**. Зафиксированный viewport Compose
1080×2232 px: это TV-интерфейс на телефоне в портретной ориентации, не аппаратный TV
и не замер в TV-разрешении. Оба холодных запуска используют этот же override.
APK debuggable `.uitest`: `f5bfdd40…d85bc909`; test APK: `2f25fb56…4f248c0`.
Полные SHA-256 APK, исходного MP4, collector/Kotlin/profile, base HEAD и время EPG:
[capture.json](../../tools/web-ui-perf/evidence/2026-12-13/capture.json).

| Метрика | Compose | Web | n / разброс | Порог / вывод |
|---|---:|---:|---|---|
| Process-cold launch, Android TotalTime | 1868 ms | 2140 ms | По 1; min=median=max указанному значению, stdev=null; межпрогонный разброс не установлен | OPEN_THRESHOLD; web +14.56% в этой единственной паре, статистического вывода нет |
| Первый кадр Media3 после выбора канала | Не измерен | Не измерен | 0 / — | NOT_MEASURED |
| Клавиша → следующий Window frame | Не измерен | Не измерен | 0 завершённых серий / — | NOT_MEASURED; первый wait завершился таймаутом |
| Кадры при шести свайпах большого EPG | Не измерены | Не измерены | 0 / — | NOT_MEASURED |
| PSS процесса приложения | Не измерен | Не измерен | 0 / — | NOT_MEASURED; общий WebView RAM также не измерен |

Подготовка профиля: **1 test / PASS**. Холодные запуски: **2/2 COLD, Status ok**,
фактические Activity — MainActivity и DesignActivity соответственно:
[Compose](../../tools/web-ui-perf/evidence/2026-12-13/compose-cold.txt),
[web](../../tools/web-ui-perf/evidence/2026-12-13/web-cold.txt).
Затем `PerfPairTest#pair`: **1 test / 1 FAIL**, 23.845 s; `UI condition timeout`
на первом ожидании FrameMetrics после DPAD_DOWN, до первого кадра/EPG/PSS:
[instrumentation](../../tools/web-ui-perf/evidence/2026-12-13/pair-instrumentation.txt).
Причина отсутствия подходящего callback не установлена: в этом прогоне нет
достаточной диагностики clock/window focus/FrameMetrics. Это не доказанная
регрессия Compose, WebView, сбой телефона или заключение о его блокировке.

Повторная device-нагрузка после таймаута не запускалась согласно docs/TESTING.md.
Это один выполненный парный сценарий с частичным результатом, **не PASS всего
сравнения**. Четыре незавершённых измерения переданы арбитру в локальном HUMAN.md.
Итог `compare.py`:
[comparison.json](../../tools/web-ui-perf/evidence/2026-12-13/comparison.json),
`acceptance=NOT_ACCEPTED`. Уборка завершена без ошибок: .uitest data/preferences/DB/
WebView восстановлены из приватного backup; оба тестовых пакета остановлены,
собственный reverse удалён, собственный сервер остановлен. Пользовательские пакеты
не изменялись. Backup/serial/общий logcat не включены в evidence.

Выполнены только назначенные проверки: два примера `compare.py` **2/2 PASS**,
синтаксис трёх Python-файлов, адресная сборка `.uitest` и AndroidTest (включая
изменённый Kotlin), один phone-парный сценарий с FAIL выше.
[checks.json](../../tools/web-ui-perf/evidence/2026-12-13/checks.json) сохраняет коды,
ранний signing FAIL, ожидания общего lock без запуска нагрузки и итоговые сборки.
Полные тесты, чужие маршруты, магазины и повторная сверка Projects пропущены.

## Доработка после двух ревью: защищённый сбор и короткая диагностика

База доработки — `25afb7d`; исходные capture/comparison/FAIL выше сохранены
без изменений. Оба P1/A0 замечания исправлены в `run_pair.py`:

- Прежний `files/perf-pair.json` удаляется **host-драйвером до** `am instrument`.
  Если instrumentation не дошла до тела теста, старые значения не читаются под SHA
  нового APK; отсутствие свежего файла сохраняет исходную ошибку старта. Свежий
  частичный файл при FAIL по-прежнему может быть прочитан.
- До сохранения TotalTime проверяется точная Activity маршрута: MainActivity для
  Compose, web.DesignActivity для web. Возврат web в Compose отклоняется как ошибка.
  Старые два cold-лога уже содержат правильные Activity, поэтому эти потенциальные
  дефекты не объявлены доказанной порчей исходных 1868/2140 ms.

Адресные host-регрессии `test_run_pair.py` воспроизвели обе ошибки до правки
(два метода, три отказа с учётом двух вариантов старта instrumentation), после
правки **2/2 PASS**. ADB/server имитированы, устройство ими не использовалось.
Python-синтаксис проверен; изменённый Kotlin скомпилирован, изолированные APK собраны.
[Проверки, SHA исходников/APK и границы](../../tools/web-ui-perf/evidence/2026-12-13-rework/checks.json),
[host до](../../tools/web-ui-perf/evidence/2026-12-13-rework/host-before.txt),
[host после](../../tools/web-ui-perf/evidence/2026-12-13-rework/host-after.txt).
Неизменённые арифметические примеры и исходный полный pair не повторялись.

Назначенный `PerfPairTest#diagnoseFirstInput` выполнен **ровно один раз**:
**1/1 PASS**, runner exit 0 / 14.323 s, deadline 60 s. Тот же физический
TECNO CH6i/API33/WebView 158.0.8127.92, phone forced-TV; минимальный UiFixtures
профиль из 24 каналов, без EPG-импорта/медиасервера/видео/PSS. BoundedDeviceRule
включил landscape в тестовой Activity: viewport **2460×1080**, тогда как старый
400-канальный прогон был portrait 1080×2232. Это диагностика, не новая парная
оценка скорости и не приёмка физического TV.

| Наблюдение | До одного DPAD | После DPAD, до контроля | Отдельный контроль вне интервала |
|---|---|---|---|
| Lifecycle / оконный фокус | RESUMED / true | RESUMED / true | RESUMED / true |
| Decor | attached/shown/hardwareAccelerated=true, touch=false | То же | То же |
| Compose mainClock | 192 ms, autoAdvance=true | **192 ms** | 256 ms после `compose.waitForIdle` |
| Число native callbacks / drops на снимке | 4 / 0 | 7 / 0 | 8 / 0 |
| Bounds фокуса | [864,546][1452,714] | **[864,726][1452,894]** | [864,720][1452,888] |

После dispatch `383828814727415 ns` записан input-phase callback №7:
intended vsync `383828863561618 ns`, callback `383828888954800 ns`.
И intended vsync, и callback позже dispatch; это одна шкала с System.nanoTime /
uptime. elapsedRealtime имеет другую базу из-за учёта сна и не использовался
для вычитания этих timestamps. До контрольной синхронизации уже изменился фокус
и появился новый native frame; посторонний фоновый кадр без изменения фокуса
не считался бы достаточным результатом. Контроль не отправлял вторую клавишу и
не создаёт performance sample. Сохранены сырые callbacks и все clock snapshots:
[diagnostic.json](../../tools/web-ui-perf/evidence/2026-12-13-rework/diagnostic.json),
[instrumentation](../../tools/web-ui-perf/evidence/2026-12-13-rework/probe-instrumentation.txt).

**Вывод: REAL_INPUT_FRAME_OBSERVED.** В этой пробе остановка виртуального clock
сама по себе **не остановила** native input frame, поэтому гипотеза clock stall
не подтверждена. Ни отсутствие фокуса, ни несовместимость nano/vsync clocks здесь
не обнаружены. Причина старого timeout остаётся **не установлена**: в старом
capture нет этих признаков, а размер/ориентация нового профиля отличаются.
Успешная проба не превращает старый FAIL в PASS и не заполняет четыре
NOT_MEASURED метрики. MPT-009/011/014 и QA-UI-001 остаются частично/не проверено.

Уборка новой пробы: listener снят, ActivityScenario закрыт, HandlerThread завершён;
BoundedDeviceRule завершил восстановление preferences/forced-TV и очистку своего
синтетического fixture. Device runner остановил оба .uitest-пакета, живых потомков
и ошибок cleanup нет; reverse и сервер эта проба не создавала.
[Runner result](../../tools/web-ui-perf/evidence/2026-12-13-rework/probe-result.json).

## Следующий ограниченный измерительный этап — план, не выполнен

Сначала в отдельном назначении арбитра убрать Compose test rule из измеряемого
пути обоих маршрутов: readiness/поиск целей через ActivityScenario/UiAutomation,
только production Choreographer и Window FrameMetrics. Не лечить отсутствие кадра
увеличением timeout и не переносить диагностический redraw/clock-control в метрику.
Для сближения с прежним отказом первым ограниченным input-профилем вернуть
portrait 1080×2232 и 400 каналов, записывая readiness/focus/callbacks до ввода;
причину старого отказа не приписывать виртуальному clock без нового доказательства.

Для всех измерительных фаз закрепить одинаковые source/APK/profile/viewport для
Compose и web, фактическое состояние кэшей и последовательность; подготовку
400 каналов/57600 передач вынести из измеряемого интервала. Каждая фаза отдельно
владеет serial/host locks, сохраняет частичные данные в finally и останавливается
без автоматического повтора при timeout. Ниже предложены пределы **будущего**
назначения; в этой доработке эти команды/нагрузки не запускались.

| Фаза | Ограниченный сценарий | Предлагаемый предел | Доказательство и остаток |
|---|---|---|---|
| Input | Шесть одинаковых действий на каждом маршруте, dispatch → native frame при подтверждённом изменении фокуса/состояния | ≤60 s на маршрут | Raw timestamps/counts/drops; proxy отклика отдельно от конечных pixels и hardware remote |
| Decoded first-frame | Тот же loopback MP4/SHA, выбор → Media3 onRenderedFirstFrame, подтверждение видимого decoded surface | ≤60 s на маршрут | Не выводить кадр только из position/buffering; warm и process-cold playback разделить |
| EPG | Общие 400 каналов/57600 программ, шесть native свайпов production guide | ≤120 s на маршрут после отдельной подготовки | Изменившиеся видимые строки/scrollTop, Window frames и drops; без rAF/virtual-clock замены |
| Memory | App PSS отдельно; UID/PID/starttime и доказанная привязка WebView child/GPU/decoder процессов, затем их доступные counters | ≤60 s на маршрут | Общий budget не равен Debug.MemoryInfo app. Неатрибутируемую shared/GPU/decoder память оставить открытой, пока нет воспроизводимого состава |

Для разброса нужны отдельные независимые парные повторы; шесть действий/кадры/
три снимка PSS внутри одной пары не являются такими повторами. Их число и
общий бюджет следующего назначения задаёт арбитр; продуктовые пределы/допустимая
регрессия остаются за владельцем. Ни новая диагностика, ни этот план не включают
сайт по умолчанию и не принимают Go/No-Go, manual FERVOTV-76 или общий roadmap.

## FERVOTV-81: portrait input после FERVOTV-59 — частично, device blocked

**Итог: частично.** Отдельный production-clock harness подготовлен и собран;
реальный portrait input Compose/web **не проверен**. Исходная host/device-попытка
и новая отдельно разрешённая после сообщения об освобождении телефона попытка
остановились на `preflight`: `isolated package already in use`. В обеих проверках
обнаружен `io.github.divarion_d.fervotv.uitest`. По границе задачи чужой процесс
оставлен работающим; автоматических повторов и следующих нагрузок не было.
Затем владелец прямо разрешил остановку этих двух тестовых пакетов: блок снят,
один сценарий завершился FAIL на Compose window readiness. После отдельного
разрешения включить/разблокировать телефон следующий сценарий подтвердил готовое
окно и 16 callbacks, но завершился **FAIL на подтверждении channel/focus readiness**.
Текущий итог: instrumentation **2**, подготовок данных **2**, DPAD **0**,
завершённых пар **0**; web не запускался. Это отдельно разрешённые попытки с
изменёнными предусловиями, без завершённой серии n=1 или статистического сравнения.
Актуальные [capture](evidence/web-ui-input/2026-12-13-awake/capture.json) и
[supervisor](evidence/web-ui-input/2026-12-13-awake/device-result.json), подробности ниже.
Исторический preflight:
[Capture](evidence/web-ui-input/2026-12-13/capture.json),
[ошибка и команда](evidence/web-ui-input/2026-12-13/attempt.txt),
[результат supervisor](evidence/web-ui-input/2026-12-13/device-result.json).

Baseline — `f7ce0bf2f59813a5dabb4c180f8f741a4345f489`, ветка `feature/FERVOTV-81`.
Перед запуском подтверждены карточка FERVOTV-81 / `after-FERVOTV-59`, статус F59
`Done` и наличие merge `c3b36c8` в ancestry HEAD. Ветку корня и соседние задачи
не меняли. [Снимок источников и профиля](evidence/web-ui-input/2026-12-13/source-manifest.json)
содержит baseline/tree IDs и SHA-256; [patch harness](evidence/web-ui-input/2026-12-13/harness-source.patch)
восстанавливает измерительный код поверх этой базы. Общий roadmap и остальные
спецификации не менялись: это назначенный input-отчёт, evidence приёмки фазы нет.

Данные первой preflight-попытки: физический телефон **TECNO CH6i / API 33**,
WebView **com.google.android.webview 158.0.8127.92**, как в прежнем capture.
[Environment](evidence/web-ui-input/2026-12-13/environment.json) содержит хеши обоих
**собранных** APK и заданный профиль 400 каналов / 57 600 программ / preview off.
APK этой попыткой не устанавливались; профиль не подготавливался. Phone forced-TV
и portrait были только запрошены, эффективный режим/ориентация не наблюдались.
Decor bounds, resources.displayMetrics, insets, RESUMED/window focus/attached/shown/
hardware acceleration, исходный focus и native callback baseline **NOT_REACHED**.
Сопоставимость viewport/cache/runtime двух маршрутов **не проверена**. Исторический
input-timeout в этой попытке не воспроизведён: до input не дошли; его причина
по-прежнему неизвестна. Прежние portrait FAIL и малая landscape диагностическая
PASS выше остаются самостоятельными результатами.

`NativeInputPerfTest#portraitComposeWeb` использует ActivityScenario, UiAutomation
и Window FrameMetrics без Compose test rule. Подготовка ≤120 s выполняется один
раз вне интервалов ввода; Activity-only portrait, ≤60 s на маршрут, до шести
последовательных DPAD_DOWN с изменением focus и подходящим native frame. Есть
readiness/геометрия, три настоящих clock, raw FrameMetrics/count/drops, частичный
JSON в finally, stop stage и закрытие listener/Activity/thread. Host input-only
путь сохраняет прежние locks/backup/restore/fresh JSON и проверку ожидаемой Activity,
исключает cold/media/EPG-swipes/PSS. Детали и точная команда — в
[README инструмента](../../tools/web-ui-perf/README.md#portrait-native-input-only-fervotv-81).
При будущем запуске отличающаяся геометрия даст `NOT_COMPARABLE`; следующий кадр
остаётся proxy, без доказательства конечных pixels/focus latency/аппаратного пульта.
Шесть действий внутри одной серии не дают шесть независимых пар или разброс.

Выполнены только назначенные проверки:

- `py_compile` двух изменённых Python и адресный `test_run_pair.py`: **5 tests, PASS**,
  deadline 30 s, exit 0; fake ADB покрывает fresh/partial JSON при отказе,
  expected Activity, input-only exclusions и восстановление профиля.
  [Host log](evidence/web-ui-input/2026-12-13/host-tests.txt),
  [supervisor](evidence/web-ui-input/2026-12-13/host-result.json).
- Одна offline-сборка `:app-tv:assembleUiTest :app-tv:assembleUiTestAndroidTest` через
  scoped runner, deadline 720 s, один worker, прежние heap/key/cache: **exit 0,
  287.137 s**. [Build result](evidence/web-ui-input/2026-12-13/build-result.json).
- Одна input-only попытка с явным serial, deadline 300 s: **exit 1, 0.674 s**,
  stop stage `preflight`. Host live descendants `[]`, cleanup errors `[]`.
  Профиль/forced-TV/настройки/ориентация не менялись; backup не создавался,
  `restored_profile=false` означает отсутствие начатой изоляции, ошибок restore нет.
  Собственные device-процессы/сервер/reverse не запускались; найденный чужой пакет
  не относится к оставшимся процессам этого прогона. Raw logs/APK остаются в
  игнорируемом `tools/web-ui-perf/build/`; публичные файлы не содержат serial/backup.

| Требование / gate | Фактическое поведение и проверки F81 | Статус и открытый остаток |
|---|---|---|
| MPT-009, ввод/большой EPG | 400 каналов / 57 600 программ подготовлены; окно готово, channel/focus через accessibility не подтверждены, DPAD 0 | Не проверено: portrait input frame/скорость ввода; EPG отдельно |
| MPT-011, воспроизводимость | Сохранены source/profile/APK hashes, среда, lifecycle/clocks, raw 16 Window callbacks, stop stage и cleanup; 8 host tests | Частично: callbacks относятся к readiness, не input; завершённых пар/разброса нет |
| MPT-014 G1 runtime | В последней попытке MainActivity RESUMED, attached/shown/focused/hardwareAccelerated=true | Частично: window readiness подтверждена, channel/focus readiness FAIL; web не запускался |
| MPT-014 G2 network | Медиасервер/reverse не нужны и не создавались | Не проверено: прежний network остаток сохранён |
| MPT-014 G3 memory/storage | Device profile и временная настройка экрана восстановлены без ошибок runner; 8 host tests | Частично по изоляции теста; total memory/storage и бюджеты не проверены |
| MPT-014 G4 playback/remote | Native DPAD/frame collector собран; 0 device actions | Не проверено: input, decoded first-frame и physical TV/remote остаются открыты |
| MPT-014 G5 store | Публикация/установка на TV не выполнялись | Не проверено; прежние store блокеры сохранены |
| QA-UI-001 | Phone forced-TV/portrait, decor/resources/insets и готовое окно записаны; focused_nodes пусты, Perf 001 не подтверждён через accessibility | Частично: окно/геометрия подтверждены; визуальная приёмка, input focus/pixels и аппаратный TV не проверены |

Первоначальный пункт арбитру об освобождении `.uitest` закрыт прямым разрешением
владельца и выполненной остановкой пакетов. Текущий остаток — readiness MainActivity,
описан в последнем разделе ниже и локальном `HUMAN.md`. Продуктовые максимумы,
допустимая регрессия, аппаратные модели FERVOTV-76 и Go/No-Go остаются за владельцем;
этот blocked этап не добавляет gate и не повышает статус приёмки. Полный suite,
старые pair/diagnoseFirstInput, cold/decoded video/EPG/PSS, физические TV и деплой
пропущены согласно заданию.

### Исправление A2 после архитектурного ревью

Host-драйвер согласован с общим 300 s supervisor: максимум 30 s host-lock,
200 s основной работы (включая установку/backup/instrumentation), 60 s резерва
на **весь** cleanup и 10 s на выход/отчёт. JSON pull, две остановки пакетов,
удаление тестового профиля и проверка процессов получают по 5 s, tar restore —
30 s; сумма 55 s оставляет ещё 5 s на накладные расходы внутри cleanup.
Все команды ограничены общим абсолютным дедлайном драйвера. При исчерпании
основного бюджета дальнейшая нагрузка прекращается и начинается cleanup.
Native caps 120/60/60 s остаются верхними пределами внутри общего бюджета.

`py_compile` двух изменённых Python и **7 адресных host tests — PASS**, scoped
deadline 30 s, exit 0. Новые fake-clock случаи учитывают уже потраченные 30 s
ожидания host-lock, поздний успех/таймаут instrumentation, медленные команды
cleanup и таймаут tar restore. Проверены успешное восстановление либо явная
ошибка restore с сохранённым backup/capture до supervisor TERM; повторов
instrumentation нет. [Host log](evidence/web-ui-input/2026-12-13-rework/host-tests.txt),
[supervisor](evidence/web-ui-input/2026-12-13-rework/host-result.json),
[снимок исправления](evidence/web-ui-input/2026-12-13-rework/source-manifest.json).
Это fake ADB, не восстановление настоящего телефонного профиля.

Kotlin и `profile.gradle` не менялись, сборка APK и device-сценарий повторно
не запускались. Исходные evidence/hash/stop stage сохранены как исторический
снимок; новый host patch хранится отдельно. MPT-009/011/014 и QA-UI-001 остаются
частично выполненными / непроверенными по таблице выше; занятый `.uitest` и
пункт в локальном `HUMAN.md` остаются открытыми. Общий roadmap не менялся.

### Отдельно разрешённая попытка после освобождения телефона

После сообщения владельца об освобождении `.uitest` выполнена **одна** новая
попытка на HEAD `7471cd85f73d094ad000e2ffa12f1ea837907565` с исправленным бюджетом
cleanup A2, явным serial, общими host/serial locks и deadline 300 s.
Она завершилась **exit 1 за 0.785 s**, stage `preflight`, причина
`isolated package already in use`: снова обнаружен `.uitest`. Это новое
разрешение на попытку после прежнего блокера; автоматического повтора не было.
[Capture](evidence/web-ui-input/2026-12-13-authorized/capture.json),
[команда/ошибка](evidence/web-ui-input/2026-12-13-authorized/attempt.txt),
[supervisor](evidence/web-ui-input/2026-12-13-authorized/device-result.json).

Использовалась уже собранная пара: SHA-256 обоих APK совпали с исходной успешной
сборкой; Kotlin и `profile.gradle` не менялись. Пересборка, неизменённые host-тесты
и прочие проверки не повторялись. [Source manifest](evidence/web-ui-input/2026-12-13-authorized/source-manifest.json)
ссылается на прежние снимки исходников/профиля и сохраняет текущие хеши.
Read-only metadata после блокера снова подтверждает **TECNO CH6i / API 33 /
WebView com.google.android.webview 158.0.8127.92**.
[Environment и APK hashes](evidence/web-ui-input/2026-12-13-authorized/environment.json).

До установки APK, snapshot/подготовки данных, изменения forced-TV/ориентации,
readiness и instrumentation не дошли. Новых DPAD/кадров/пар **0**; общий итог
двух preflight-попыток также **0 instrumentation / 0 пар**. Decor/metrics/insets,
focus, callback baseline и сопоставимость маршрутов **NOT_REACHED**; исторический
input-timeout не воспроизведён, поскольку до ввода не дошли, причина неизвестна.
Собственные device-процессы/сервер/reverse не запускались, чужой процесс не
останавливался. Host `live_descendants=[]`, `cleanup_errors=[]`; профиль не менялся,
backup не создавался, `restored_profile=false` не означает ошибку восстановления.

MPT-009/011/014 и QA-UI-001 сохраняют статусы и остатки из таблицы; новая попытка
не повышает приёмку. **Итог по-прежнему частично**, portrait input не проверен.
В локальном `HUMAN.md` уточнено: требуется эксклюзивно освободить пакеты к моменту
запуска либо явно разрешить агенту остановить именно `.uitest` / `.uitest.test`
непосредственно перед отдельно назначенным сценарием. Текущий TASK запрещает
самостоятельно останавливать чужой процесс. Общий roadmap не менялся.

### Попытка после прямого разрешения остановить тестовые пакеты

По прямой команде владельца под общими host/serial locks выполнены `am force-stop`
только `.uitest.test` и `.uitest`; `ps` подтвердил отсутствие их процессов.
Данные не очищались, приложения не удалялись. [Остановка](evidence/web-ui-input/2026-12-13-released/package-release.json).
Затем на HEAD `e488aa97139da0fcac4e9cd2353bd634bff243e1` выполнен один input-only
сценарий с неизменёнными APK/source/profile hashes, без пересборки.
[Source manifest](evidence/web-ui-input/2026-12-13-released/source-manifest.json),
[capture](evidence/web-ui-input/2026-12-13-released/capture.json),
[instrumentation](evidence/web-ui-input/2026-12-13-released/instrumentation.txt),
[команда/ошибка](evidence/web-ui-input/2026-12-13-released/attempt.txt).

Реальный **TECNO CH6i / API 33 / WebView com.google.android.webview 158.0.8127.92**,
physical phone, effective TV=true, touch mode=false. Подготовка вне ввода заняла
**24.713 s**, БД подтвердила **400 каналов / 57 600 программ**, preview=false.
MainActivity запущена с `compose=true`; lifecycle содержит
`CREATED → STARTED → RESUMED → PAUSED → STOPPED`. Сценарий остановился на
**`compose.readiness` / `READINESS_OR_FOCUS_TIMEOUT`**, результат instrumentation
**1 test / 1 failure**, время instrumentation 52.569 s, Compose route 27.720 s.
Причина потери видимости/RESUMED не установлена; экран блокировки или дефект
приложения по одному этому lifecycle не объявляются причиной.

| Поле последнего readiness snapshot Compose | Фактическое значение |
|---|---|
| Orientation / requestedOrientation | portrait / portrait (1 / 1) |
| Decor bounds / size | `[0,0][1080,2460]` / 1080×2460 px |
| resources.displayMetrics | 1080×2232 px, densityDpi=480, density=3 |
| System bars + display cutout insets | left=0, top=108, right=0, bottom=120 px |
| RESUMED / window focus / attached / shown / hardware accelerated | false / false / true / false / true |
| Focused nodes / first channel visible | `[]` / false |
| Native callbacks / dropped callbacks / raw frames | 0 / 0 / `[]` |

System.nanoTime, uptime, elapsedRealtime и lifecycle/readiness timestamps сохранены
в частичном JSON. Нулевые callbacks не являются замером DPAD latency: до готового
baseline и dispatch не дошли. **DPAD 0, web 0, завершённых пар 0, NOT_COMPARABLE**.
Поле `pairs=1` в native JSON задаёт план серии, а не число завершённых пар.
Прежний input-timeout F75 не воспроизведён на dispatch: новый отказ произошёл
раньше него. Старая portrait FAIL и малая landscape PASS сохранены отдельно;
причина исторического отказа по-прежнему неизвестна.

Вся попытка через supervisor: **exit 1, 60.747 s, deadline 300 s**.
[Runner result](evidence/web-ui-input/2026-12-13-released/device-result.json).
После первого timeout новых нагрузок/повторов не было. Частичный JSON извлечён,
listener снят, ActivityScenario закрыт, Activity orientation восстановлена,
HandlerThread остановлен. Host snapshot восстановлен (`restored_profile=true`),
`remaining_package_processes=[]`, `live_descendants=[]`, `cleanup_errors=[]`.
Сервера/reverse не было; backup и raw serial-bearing logs остаются приватно в
`tools/web-ui-perf/build/portrait-input-released/`.

**Итог: частично.** Блок занятого процесса снят, настоящий сценарий выполнен с
FAIL readiness; критерии ввода и парного сравнения **не проверены**. В `HUMAN.md`
остался пункт об отдельной ограниченной readiness-диагностике и условиях видимого
телефона; автоматический повтор после timeout текущим TASK запрещён. MPT-009/011/014
и QA-UI-001 обновлены по фактическому результату выше; пороги/аппаратные модели,
decoded first-frame/EPG/memory и общий roadmap не закрываются этим прогоном.
Код/Kotlin/profile не менялись; неизменённые host-тесты и сборка не повторялись.

### Попытка с разрешённым включением и разблокировкой экрана

После подтверждения владельца об отсутствии пароля и разрешения включить экран
добавлена только host-подготовка input-only пути: сохранить
`stay_on_while_plugged_in`, временно включить stay-on на питании, отправить WAKEUP
и `wm dismiss-keyguard` до instrumentation. Это исключает засыпание во время
подготовки данных без redraw/clock-control в измеряемом интервале. В finally
исходное значение восстанавливается и проверяется, включая отсутствие ключа.
Snapshot/restore профиля и оба locks сохранены; общий бюджет теперь
**30 s host-lock + 190 s работа + 70 s cleanup + 10 s выход = 300 s**.
Cleanup включает 55 s прежних операций, 10 s restore/check экрана и 5 s overhead.

Изменены только `run_pair.py` и его адресный тест; **py_compile + 8 host tests PASS**,
scoped deadline 30 s, exit 0. Новый regression покрывает исходные stay-on 0/3/null,
успех и отказ WAKEUP до установки/изменения профиля, а старые случаи поздней
instrumentation и restore timeout учитывают увеличенный общий резерв.
[Host log](evidence/web-ui-input/2026-12-13-awake/host-tests.txt),
[host supervisor](evidence/web-ui-input/2026-12-13-awake/host-result.json),
[source/profile snapshot](evidence/web-ui-input/2026-12-13-awake/source-manifest.json).
Kotlin/profile/APK не менялись, исходная успешная сборка использована повторно.

Выполнена **одна** новая отдельно разрешённая попытка. Реальный TECNO CH6i / API33 /
WebView com.google.android.webview 158.0.8127.92, physical phone forced-TV,
touch mode=false, preview=false. Подготовка **24.980 s**, БД подтвердила 400 каналов
и 57 600 программ. Настройка stay-on **0 → 7 → 0** (restore проверен).
[Capture](evidence/web-ui-input/2026-12-13-awake/capture.json),
[instrumentation](evidence/web-ui-input/2026-12-13-awake/instrumentation.txt),
[команда/ошибка](evidence/web-ui-input/2026-12-13-awake/attempt.txt).

MainActivity теперь **RESUMED**, windowFocus/attached/shown/hardwareAccelerated
**true**. Portrait: decor 1080×2460, bounds `[0,0][1080,2460]`, resources 1080×2232,
densityDpi=480, density=3, insets 0/108/0/120. Получены **16 настоящих callbacks,
drops=0**, raw FrameMetrics и три clock сохранены. Однако последний snapshot
содержит `focused_view=AndroidComposeView`, `focused_nodes=[]`,
`first_channel_visible=false`. Это означает отсутствие подтверждения через
используемый accessibility collector; отсутствие канала на экране не доказано.
Причина не установлена: root/package/число посещённых узлов этот collector не
сохраняет. Условия наличия Perf 001 и focus не ослаблялись.

Результат **FAIL `compose.readiness` / `READINESS_OR_FOCUS_TIMEOUT`**, 1 test /
1 failure, instrumentation 48.517 s, Compose route 23.345 s, весь supervisor
**exit 1 за 58.084 s**. [Runner result](evidence/web-ui-input/2026-12-13-awake/device-result.json).
DPAD **0**, web **0**, завершённых пар **0**, `NOT_COMPARABLE`. Шестнадцать кадров
относятся к readiness, а не input/EPG; из них нельзя вывести скорость DPAD.
Исторический F75 timeout после dispatch этим новым отказом не воспроизведён и
не объяснён. Изменённые условия экрана также не доказывают причину прежнего
window-readiness FAIL. Все прежние FAIL/диагностическая PASS сохранены отдельно.

После первой ошибки новых нагрузок/повторов не было. Частичный JSON сохранён,
listener/Activity/thread убраны, Activity orientation восстановлена; host profile
`restored_profile=true`, `screen_setting_restored=true`,
`remaining_package_processes=[]`, `live_descendants=[]`, `cleanup_errors=[]`.
Сервера/reverse не было. Raw logs/backup остаются в игнорируемом
`tools/web-ui-perf/build/portrait-input-awake/`.

**Итог: частично.** Блоки занятого процесса и window readiness сняты; непроверенный
остаток — channel/focus readiness через accessibility и последующий ввод обоих
маршрутов. Владельцу больше не требуется освобождать пакеты или включать экран.
В `HUMAN.md` арбитру оставлен только пункт отдельной ограниченной диагностики
collector/каталога; текущий TASK запрещает повтор после timeout. MPT-009/011/014 и
QA-UI-001 синхронизированы выше без повышения непроверенных статусов. Остальные
измерительные этапы, продуктовые пороги, hardware TV и общий roadmap не закрыты.

## FERVOTV-84: Compose accessibility до input — частично

**Итог: частично.** Ровно одна Compose-only диагностика после merge F81, база
`8377271f8a97dc8ce2600d65b9e5c61840cc609e`. Production app-tv/core/web-ui, старый
PerfPairTest/evidence и roadmap не менялись. [Частичный JSON](evidence/web-ui-input/2026-12-13-compose-accessibility/capture.json),
[hashes исходников/APK](evidence/web-ui-input/2026-12-13-compose-accessibility/source-manifest.json),
[протокол](evidence/web-ui-input/2026-12-13-compose-accessibility/attempt.txt).
Исходники/patch/profile backup остаются только в игнорируемом build; публичное
еvidence не содержит serial, backup или исходных пользовательских настроек.

Новый `NativeInputPerfTest#diagnoseComposeAccessibility` / `--compose-diagnostic`
использует прежние подготовку, locks, ActivityScenario/UiAutomation, Window callbacks
и finally. До package filter сохраняет root/null/package/windowId/class; далее —
дерево ≤256 узлов с parent indices, text/description ≤160 символов, visited/stale,
truncation/error, совпадения Perf 001 по text/contentDescription, видимость,
input/accessibility focus и bounds. Начальный/последний snapshot разделяют focus
окна, Android View и accessibility; DB/Repository проверяются независимо до launch.
Readiness wait остаётся 20 s внутри route ≤60 s, preparation ≤120 s, часы не продвигаются.

**Проверки:** py_compile обоих изменённых Python PASS;
[9 адресных host tests PASS](evidence/web-ui-input/2026-12-13-compose-accessibility/host-tests.txt),
[exit 0 / 0.693 s](evidence/web-ui-input/2026-12-13-compose-accessibility/host-result.json).
Новый regression покрывает единственный diagnostic-only method, свежий partial JSON,
timeout, восстановление и бюджет. После уточнения сравнения профиля один host-запуск
[не получил общий lock сборки: exit 124 / 30.081 s](evidence/web-ui-input/2026-12-13-compose-accessibility/host-lock-result.json),
тесты не стартовали; после сборки выполнены последовательно. Это не device-попытка.
**Одна** сборка обоих uiTest APK: [exit 0 / 651.258 s](evidence/web-ui-input/2026-12-13-compose-accessibility/build-result.json),
штатный supervisor/deadline 720 s, один worker, прежние cache/key/profile и heap 1 GiB.
Оба APK готовы до обращения к телефону; установлены только `.uitest`/`.uitest.test`
через `-r -t`, совместимая подпись подтверждена установкой без удаления/очистки данных.

**Единственная device-попытка:** тот же физический TECNO CH6i / API33 / WebView
com.google.android.webview 158.0.8127.92, portrait, phone-forced-TV, touch mode=false,
preview off. Это телефон, не аппаратный TV. Подготовка **26.977 s**; DB/Repository:
**400 каналов, 57 600 программ, Perf 001 ровно один**, выбранный каталог 400,
его первый канал Perf 001. MainActivity запущена с Compose, RESUMED,
attached/shown/window-focused/hardwareAccelerated=true. Decor 1080×2460,
resources 1080×2232, density=3 / 480 dpi, insets 0/108/0/120. Получено **17 настоящих
Window callbacks**, drops=0; это readiness, не input latency.

Первый accessibility snapshot: **root=null**, visited=0, error=null. Последний:
**root получен**, package=`io.github.divarion_d.fervotv.uitest`, windowId=3243,
class=`android.widget.FrameLayout`; foreign package не отклонялся. Обойдены **45/256
узлов**, truncation=false, stale=0, error=null. Есть «Категории», «Все каналы» / «400»,
«Performance» / «400» и навигация «Эфир», но **Perf 001 нет в text/contentDescription**.
Его флаги/границы недоступны, а не измерены как false. Android View input focus у
AndroidComposeView (isFocused/hasFocus=true); accessibility input-focused и
accessibility-focused узлов нет. Focus окна/View не означает focus элемента Compose.

К концу сбора исключены null root, чужое окно и пустой/не тот каталог. Представление
accessibility работает для категорий; узел первого канала отсутствует. По коду
`LiveScreen.kt` forced-TV выбирает wide layout даже в portrait (`isWideLayout`,
`compact=!tv && …`). При 360 dp основной области остаётся 360−80 rail−16/48 padding =
**216 dp**, тогда как колонки категорий/preview и зазоры заданы как
**176+272+16+16 = 480 dp** до weighted channelArea. Это согласуется с вытеснением
канального списка и отсутствием его accessibility/focus. Это **вывод по коду и
данным дерева/экрана**, не замер runtime ширины channelArea или pixels: точное
состояние layout/фокуса и причина исторического F75 timeout после input открыты.
Приложение ради PASS не менялось, категории не выбирались и DPAD не отправлялся.

Результат: **PARTIAL / FAIL `compose.readiness` / READINESS_OR_FOCUS_TIMEOUT**,
route 23.464 s; [supervisor exit 1 / **61.574 s**](evidence/web-ui-input/2026-12-13-compose-accessibility/device-result.json),
[instrumentation output](evidence/web-ui-input/2026-12-13-compose-accessibility/instrumentation.txt).
DPAD **0**, web **0**, пар **0**, NOT_COMPARABLE. После первого timeout повторов не было.
Бюджет: host-lock ≤30 s + work ≤185 s + cleanup reserve 75 s + exit 10 s = 300 s;
добавлены 5 s на чтение восстановленного архива, serial-lock nonblocking. Playback,
EPG нагрузка, PSS/total memory, cold starts, смена DPI/TV/network не запускались.

**Cleanup:** listener/Activity/thread убраны, Activity orientation восстановлена,
stay-on **0→7→0**, owned packages=[], host descendants=[]. Tar restore завершился,
но немедленное сравнение профиля вернуло различие: исходный capture с
`restored_profile=false`/ошибкой сохранён. Затем **одна только read-only проверка**
под обоими locks, без повторного restore, установки, Activity/instrumentation/input,
[подтвердила 0 отсутствующих/добавленных файлов, 0 различий содержимого и прав](evidence/web-ui-input/2026-12-13-compose-accessibility/profile-verification.json);
публичные content digests совпадают. [Supervisor exit 0 / 0.401 s](evidence/web-ui-input/2026-12-13-compose-accessibility/profile-verification-result.json).
От начала device supervisor до конца проверки **118.198 s**, внутри 300 s. Исходный
профиль, включая forced-TV preference, подтверждён по файлам; stay-on отдельным
readback. Причина первого расхождения неизвестна: немедленный reread архив не был
сохранён. Private backup оставлен; исходный cleanup error не переименован в PASS.

| ID | Факт F84 | Статус и остаток |
|---|---|---|
| MPT-009 | Каталог верен; категории/400 представлены, Perf 001 и element focus отсутствуют, DPAD 0 | **Частично** по диагностике; input/EPG/пороги и hardware remote не проверены |
| MPT-011 | Hashes, build/host/device supervisor, fresh partial JSON, дерево, clocks/lifecycle/геометрия и read-only проверка восстановления | **Частично**; нет пары/разброса, первый restore mismatch не объяснён |
| MPT-014 G1 | MainActivity и root приложения получены; начальный null отличён от последующего дерева | **Частично**; channel/focus readiness FAIL, web/minimum TV runtime не проверены |
| MPT-014 G2/G3 | Media/network не запускались; профиль/stay-on восстановлены и проверены с оговоркой выше | Изоляция **частично**, network/total-memory/storage бюджеты **не проверены** |
| MPT-014 G4/G5 | Playback/remote/store не запускались | **Не проверено**, старые остатки сохранены |
| QA-UI-001 | Реальный phone forced-TV/portrait, геометрия/дерево и раздельный window/View/accessibility focus | **Частично**; pixels/визуальный паритет/input/hardware TV не проверены |

**До FERVOTV-79:** отдельным ограниченным назначением подтвердить ширину/доступность
channelArea и element focus в этом профиле, затем определить корректный стартовый
экран для native input обоих клиентов. Это не разрешение повторять input сейчас.
HUMAN оставляет этот шаг и первый restore mismatch арбитру; общий roadmap и manual
FERVOTV-76/77 не менялись. Merge/закрытие карточки не означают приёмку фазы.

### Доработка A1: контракт input-фокуса

`focused_nodes` снова содержит только прежние `text`/`description`/`bounds`, с полным
текстом и прежней обработкой null. Индекс/родитель обхода и accessibility-фокус
остаются в подробном дереве/диагностических массивах, поэтому их изменение само по
себе больше не считается переходом input-фокуса в `focus()`/DPAD collector.
Production и драйвер Python не менялись. Проверка изменённого Kotlin — **одна**
сборка обоих uiTest APK с теми же cache/key/heap и одним worker:
[exit 0 / 165.472 s](evidence/web-ui-input/2026-12-13-compose-accessibility/rework-a1/build-result.json),
deadline 720 s, live_descendants=[], cleanup_errors=[].
[Новые source/APK hashes](evidence/web-ui-input/2026-12-13-compose-accessibility/rework-a1/source-manifest.json)
отделены от единственной device-попытки версии `23a7b6d`; старые JSON/APK hashes не
переписаны. Python не менялся, host-тесты повторно не запускались. Новых device
обращений/установок/диагностик не было: разрешённая попытка F84 уже выполнена.
MPT-009/011/014 и QA-UI-001 остаются **частично/не проверено**; эта проверка сборки
не подтверждает runtime переход фокуса, native input, perf-пороги или hardware TV.

## FERVOTV-85: runtime геометрия Compose portrait — частично

**Итог: частично; видимый channel input BLOCKED, восстановление полного профиля не подтверждено.**
После merge F84 выполнены 11 адресных host tests, одна сборка пары APK и ровно одна
Compose-only попытка. [Проверки](evidence/web-ui-input/2026-12-13-compose-geometry/checks.json),
[исходники/APK/artifact SHA256](evidence/web-ui-input/2026-12-13-compose-geometry/source-manifest.json),
[протокол](evidence/web-ui-input/2026-12-13-compose-geometry/attempt.json),
[свежий partial JSON](evidence/web-ui-input/2026-12-13-compose-geometry/capture.json).
Старое evidence F84 и backup не изменялись. Рабочая база — `84aab42e75fcbe7867119e56735f6b58d0105c09`;
хеши выполненных файлов и приватного patch сохраняют точную версию до коммита.

**Среда:** тот же физический **TECNO CH6i, Android 13 / API 33,
com.google.android.webview 158.0.8127.92**, phone-forced-TV, portrait; 400 каналов /
57 600 программ, Perf 001 — первый выбранный канал, preview off. DPI, системный
TV mode и профиль ориентации не подгонялись. Активна ветка **wide**, compact/phone
не активны. Decor/root — **1080×2460 px (360×820 dp)**; resources display metrics —
1080×2232 px, density=3, 480 dpi; insets L/T/R/B = 0/108/0/120 px. Эти два viewport
сохранены отдельно. Window/View readiness true, focused View — AndroidComposeView.

Пассивные пробы в LiveScreen включаются только флагом диагностической Activity
из `.uitest`; в остальных запусках возвращают прежний Modifier. По диффу constraints
передаются дочернему элементу без изменений, размер копируется, размещение — (0,0);
новых focus requests, размеров, ветвления layout, навигации и тестовых часов нет.
Семантические метки дают диагностические resource IDs. Snapshot разделяет
composition/measure/placement/focus callbacks и отсутствие каждого из них.
Один [снимок синтетического экрана](evidence/web-ui-input/2026-12-13-compose-geometry/compose-synthetic.png)
проверен на отсутствие текста профиля; это evidence bounds, визуальная приёмка не выполнялась.

| Узел | Реальный размер px / dp | Placement и видимость | Focus / accessibility |
|---|---|---|---|
| wideRoot | 1080×2460 / 360×820 | placed, clipped bounds [0,0,1080,2460] | hasFocus=true; собственный isFocused=false |
| columns | 648×1824 / 216×608 | position [288,456], bounds [288,456,936,2280] | hasFocus=true; ресурсный узел доступен |
| categories | 528×1824 / 176×608 | видима, bounds [288,456,816,2280] | ресурсный узел доступен |
| channelArea | **0×1824 / 0×608** | **constraints [0,0,1824,1824]**, placed/attached=true, position [864,456], clipped bounds [0,0,0,0] | isFocused=false, hasFocus=true; accessibility matches=0 |
| Perf 001 | **0×168 / 0×56** | measured/placed=true, position [864,1278], clipped bounds пусты | **Compose isFocused=true**, hasFocus=true; accessibility matches=0 |
| previewColumn | 24×1824 / 8×608 | видима, bounds [912,456,936,2280] | ресурсный узел доступен |
| railSpace | 240×0 / 80×0 | это Spacer для rail, ширина выделена; собственная высота 0 | callback есть, focus=false |
| phoneRoot | не наблюдался | composition/measure/placement callbacks=false | focus callback=false, accessibility matches=0 |

Нулевая ширина channelArea подтверждена измерением, включая min/max constraints,
а не расчётом по Activity. Гипотеза вытеснения списка **подтверждена для этой среды**.
Perf 001 уже в начальном snapshot имеет Compose input focus; прежнее отсутствие
accessibility-фокуса не доказывало отсутствие Compose focus. Window focus, View focus,
Compose element input focus и accessibility focus теперь различены: дерево содержит
49 узлов, не обрезано, но Perf 001 / focused / accessibility-focused nodes пусты.
Readiness assertion сохранён: первый `READINESS_OR_FOCUS_TIMEOUT` завершил сбор.
17 Window callbacks относятся к readiness, DPAD=0, web=0, playback=0, пар=0,
результат **NOT_COMPARABLE / PARTIAL**.

Доступный стартовый экран — Live с видимыми категориями «Все каналы 400» /
«Performance 400», поиском и rail; видимого списка каналов нет. Для будущего
input-сравнения требуется отдельное разрешённое исправление/решение для списка
в той же portrait/360 dp среде: положительная ширина и видимые bounds channelArea
и Perf 001, доступный channel element, наблюдаемый input focus и исходная readiness
обоих клиентов. Window focus сам по себе этих условий не заменяет. Исправление
layout и новый input/device-прогон в F85 не разрешены; перед F79 этот остаток открыт.

**Восстановление — первичный FAIL сохранён.**
[Историческая сверка](evidence/web-ui-input/2026-12-13-compose-geometry/historical-restore-investigation.json)
подтвердила соответствие F84@23a7b6d source-manifest/capture/profile hashes;
исходный backup и переданная приватная копия совпадают побайтно. Код сравнивал
имена/type/mode/link/file SHA256, игнорировал порядок tar и mtime каталогов.
Исторического первого reread нет; причина F84 mismatch остаётся **неизвестной**.
Поздний read-only PASS F84 сохраняется отдельным результатом.

В новой попытке немедленный reread сохранён **до diff/исключения**, без нового
чтения или restore retry. [Безопасный diff](evidence/web-ui-input/2026-12-13-compose-geometry/profile-verification.json):
**missing=59, added=0, type/mode/link=0, hash=1**; backup 74 записи, reread 15.
[Офлайн-анализ](evidence/web-ui-input/2026-12-13-compose-geometry/offline-restore-analysis.json):
57 отсутствующих записей относятся к app_webview, 2 — databases; изменённый файл
БД содержит **61 440 из 323 584 байт**, совпадающих со строгим префиксом backup.
Это реальные различия данных в первом чтении, а не только метаданные tar.
Наблюдение согласуется с перекрытием восстановления и чтения; причинный механизм
и окончательное состояние телефона **не подтверждены**. Дополнительных device reads
и восстановлений не было. Свежий собственный snapshot F85 и первый reread остаются
в приватном Linux-каталоге 0700, tar — 0600; backup F84 на телефон не восстанавливался.
Публичны только счётчики/хеши/статус, без serial, tar, имён файлов и содержимого профиля.

[Supervisor](evidence/web-ui-input/2026-12-13-compose-geometry/device-result.json):
**55.404 s / 300 s, exit 1**, stop stage `compose.readiness` в native JSON;
подготовка 22.267 s, runtime route 24.610 s. Бюджет: host-lock ≤30 s,
work ≤180 s, cleanup reserve 80 s, exit margin 10 s; подготовка ≤120 s, runtime ≤60 s.
Primary readiness error и cleanup error сохранены раздельно. Listener/ActivityScenario/
handler закрыты, orientation/stay-on восстановлены; сохранённые shared_prefs совпали
по содержимому/правам (включая хранилище forced-TV). Процессы обоих собственных
пакетов и tar в сохранённом cleanup ps отсутствуют, host descendants=[]; server/reverse
не создавались. **Полный профиль после mismatch не помечен восстановленным**.
В локальном HUMAN.md арбитру назначена отдельная read-only сверка текущего профиля
и решение о следующем назначении для portrait layout до удаления Compose.

**Проверки:** [py_compile + 11 адресных host tests PASS](evidence/web-ui-input/2026-12-13-compose-geometry/host-tests.txt)
([supervisor 0.899 s / 30 s](evidence/web-ui-input/2026-12-13-compose-geometry/host-result.json));
первый reread сохраняется byte-for-byte до diff/error, backup не меняется, mismatch
не становится PASS, данные профиля не попадают в diff; tar order/mtime игнорируются,
изменения содержимого/mode/link/type/missing/added различаются.
[Одна сборка обоих APK exit 0 / 648.520 s](evidence/web-ui-input/2026-12-13-compose-geometry/build-result.json),
один worker, прежние heap/key/cache/profile;
[сертификаты обоих APK совпали с F84](evidence/web-ui-input/2026-12-13-compose-geometry/apk-signatures.json).
Новых зависимостей/Compose test rule нет. Полный suite, остальные UI suites,
дополнительные device/input/web/playback нагрузки, visual/design acceptance,
physical TV, performance thresholds, магазины/деплой и roadmap не проверялись.

| ID | Подтверждено F85 | Статус и открытый остаток |
|---|---|---|
| MPT-009 | Runtime channelArea 0 px; Perf 001 имеет Compose focus при пустых visible bounds | **Частично**; видимый input BLOCKED, DPAD/EPG/пороги/hardware remote не проверены |
| MPT-011 | Exact source/APK/artifact hashes; 11 host tests, один build/device; первый mismatch tar сохранён | **Частично**; окончательный профиль и причины двух mismatch открыты, пары/разброса нет |
| MPT-014 G1 | MainActivity/root/категории доступны, runtime branch/constraints/focus измерены | **Частично**; visible channel readiness FAIL, web/minimum TV runtime не проверены |
| MPT-014 G2/G3 | Media/network не запускались; stay-on/shared_prefs совпали, full-profile mismatch сохранён | Изоляция **частично**; полный профиль после restore не проверен, network/memory/storage бюджеты не проверены |
| MPT-014 G4/G5 | Новых playback/remote/store проверок нет | **Не проверено**, прежние остатки сохранены |
| QA-UI-001 | Реальный phone forced-TV portrait; channel/element геометрия и раздельный focus | **Частично**; pixels/визуальный паритет/input/hardware TV не приняты |

### Доработка после ревью: ошибка разбора reread (P2 / A2)

Оба ревьюера подтвердили потерю первого reread при усечённом tar: исключение
возникало до его записи. Host теперь сохраняет байты приватно **до разбора обоих
архивов**, выставляет `profile_archive_restored=false` и безопасные хеши/status
`UNVERIFIED`. Ошибка разбора по-прежнему приводит к cleanup error; diff отсутствует,
если сравнение выполнить нельзя. Только полностью проверенный MATCH удаляет
лишнюю копию reread; mismatch/parse error сохраняют первый архив без замены backup.

[py_compile и 12 адресных host tests PASS](evidence/web-ui-input/2026-12-13-compose-geometry/rework-a2/host-tests.txt),
[supervisor exit 0 / 0.476 s, deadline 30 s](evidence/web-ui-input/2026-12-13-compose-geometry/rework-a2/host-result.json),
[хеши исправленных файлов](evidence/web-ui-input/2026-12-13-compose-geometry/rework-a2/source-manifest.json),
[проверки](evidence/web-ui-input/2026-12-13-compose-geometry/rework-a2/checks.json).
Новый regression проверяет усечённые header и payload, наличие byte-for-byte архива
**до вызова parser**, mode 0600, неизменность backup, отсутствие PASS и данных
профиля в публичном результате. Kotlin/profile.gradle и APK не менялись, сборка
не повторялась. Единственная разрешённая device-попытка уже израсходована;
новых чтений/restore/input не было. Исходные evidence/hash manifest не изменены.
MPT-009/011/014 и QA-UI-001 сохраняют итог **частично/не проверено**: портретный
список остаётся невидимым, полное восстановление профиля не подтверждено.

## FERVOTV-86: portrait layout — частично, проверки заблокированы

Ниже сначала сохранён результат первого цикла `18b3ada`; последующие исправления
и фактические проверки приведены в подразделах F86-V2 и F86-V3 в конце раздела.

13.12.2026, база после слияния F85 — `2eb6a8d`. В `LiveScreen` узкая ширина
менее 600 dp выбирает существующую phone-раскладку вместо фиксированных TV-колонок.
Глобальные `isTv()` / `isWideLayout()` и другие экраны не менялись. Forced-TV
сохраняет remote input и строки по умолчанию; переключение строк/плиток учитывает
этот default. Категории используют существующий chooser: Left/Back из списка
переносят фокус на него, Right возвращает к каналу; поиск отмечает область Top.
При preview off в narrow TV не резервируется окно предпросмотра над списком.
Широкая TV-раскладка и touch/compact landscape сохраняют прежний выбор ветки.
Это описание реализации, **не подтверждение runtime-геометрии после исправления**.

Добавлен `portraitForcedTvKeepsChannelAreaVisibleAndRemoteFocus`: 360 dp portrait,
Android UI mode NORMAL с настоящим forced-TV override, положительные видимые bounds
списка/первого канала, DPAD Down к видимому второму каналу, категории/Back/поиск.
Предыдущее значение override, включая отсутствие ключа, восстанавливается в finally.
Television qualifier, назначение фокуса целевому каналу из теста и увеличение
readiness timeout не используются. Collector F85 и его assertions не менялись.

**Проверка не завершена.** [Host supervisor](evidence/web-ui-input/2026-12-13-portrait-layout/host-result.json)
с тремя назначенными `--tests`, общим host-lock, одним worker и deadline 300 s
завершился **exit 124 / 300.928 s** при холодной компиляции, до выполнения тестов.
[Лог](evidence/web-ui-input/2026-12-13-portrait-layout/host-output.txt)
заканчивается после `:core:javaPreCompileDebug`; компиляция изменённых Kotlin-файлов
не подтверждена, выполнено **0 тестов**, JUnit результата нет. Heap не увеличен;
[локальный init-script](evidence/web-ui-input/2026-12-13-portrait-layout/host-init.gradle)
задаёт writable test home и готовый Robolectric Maven cache. Cleanup supervisor:
`cleanup_errors=[]`, `live_descendants=[]`. По правилу остановки после timeout
из `docs/TESTING.md` повтор, сборка APK и device-диагностика **не запускались**.
Отдельное ограниченное назначение на завершение проверок передано арбитру в
локальном `.task-conveyor/task/HUMAN.md`; холодную компиляцию необходимо отделить
от выполнения тестов, сохранив лимиты heap/cache/locks. Новых APK hashes, model/API/
WebView, runtime bounds/visibility/focus, snapshot/restore и stay-on evidence нет.

**Историческое F85-R1 — отдельное подтверждение восстановления.** Перед F86 арбитр
выполнил только read-only сверку: [результат](evidence/web-ui-input/2026-12-13-portrait-layout/f85-r1-readonly.json),
[supervisor exit 0 / 0.77 s](evidence/web-ui-input/2026-12-13-portrait-layout/f85-r1-supervisor.json).
Свежий snapshot F85 и полный `.uitest`-профиль совпали по 74/74 записям:
missing/added/type/mode/link/hash=0, `cleanup_errors=[]`, `live_descendants=[]`.
Snapshot SHA256 `45eb75cd309aad8e26ee287bcfb1eb1061f8d5cbb529a12af8705644d7b05ccc`.
Это состояние на момент отдельного чтения; первичный F85 mismatch missing=59/hash=1
и его неизвестная причина сохранены как FAIL. Старые backup не восстанавливались;
F86 к телефону не обращался.

| Требование | Факт F86 | Итог и открытый остаток |
|---|---|---|
| MPT-009 | Адаптация LiveScreen и адресная host-регрессия добавлены; 0 выполненных тестов | **Частично**; новые bounds/видимый фокус/remote navigation ещё не проверены, input/EPG/пороги открыты |
| MPT-011 | [Хеши исходников и артефактов](evidence/web-ui-input/2026-12-13-portrait-layout/source-manifest.json), команда/лог/deadline/cleanup сохранены; F85-R1 отделён от первого FAIL | **Частично**; Kotlin/types, host PASS, APK и device evidence отсутствуют; пары/разброса нет |
| MPT-014 G1 | Исправление narrow branch пока только в коде | **Частично**; visible channel readiness после исправления, web/minimum TV runtime не проверены |
| MPT-014 G2/G3 | Новых network/memory/storage/device действий нет; F85-R1 подтвердил профиль только при отдельном чтении | **Частично/не проверено**; новый snapshot/restore и бюджеты не проверены |
| MPT-014 G4/G5 | Новых playback/device remote/store проверок нет | **Не проверено**, прежние остатки сохранены |
| QA-UI-001 | Новая регрессия различает phone override и television qualifier; реальная попытка не запускалась | **Частично**; геометрия после исправления, pixels/паритет/input/hardware TV не приняты |

[Итог проверок](evidence/web-ui-input/2026-12-13-portrait-layout/checks.json).
Прежние FAIL/NOT_COMPARABLE не заменены PASS. Native input latency, паритет
производительности, продуктовые пороги, physical TV, Go/No-Go и F79 остаются
открыты; общая фаза **частично/не проверено**, не закрыта.

### Доработка P1/A0 и назначение F86-V2

Оба ревью подтвердили потерю `groupMenu` в narrow forced-TV. Chooser теперь
обрабатывает Menu и длинное OK через существующее меню **выбранной группы**;
короткое OK открывает выбор категории, Right возвращает к каналу. Размеры и выбор
адаптивной ветки при этом не менялись. Добавлен отдельный
`portraitForcedTvCategoryMenuRemainsReachable`: реальный NORMAL + forced-TV,
portrait 360 dp, синтетическая коллекция; оба клавиатурных пути проверяют
доступность перемещения/переименования/удаления, Back и возврат видимого фокуса,
затем положительные bounds канальной области. Прямого вызова `groupMenu` из теста нет.

Технический HUMAN на разделение компиляции и тестов обработан арбитром.
Синхронизированное назначение F86-V2 разрешает один последовательный план:
отдельная компиляция (720 s), четыре host-метода (300 s), пара APK (720 s),
Compose-only диагностика (300 s). Каждый следующий этап разрешён только при
успехе предыдущего, nonzero/busy/OOM/timeout останавливает назначение без повтора.
Прежние init-script/heap/cache/worker и collector/readiness assertions сохранены.
Новые результаты отделены в
[validation-v2](evidence/web-ui-input/2026-12-13-portrait-layout/validation-v2/plan.json);
предыдущий timeout остаётся историческим результатом **0 выполненных тестов**.

**Результат V2: частично, остановка после host FAIL.**
[Отдельная компиляция](evidence/web-ui-input/2026-12-13-portrait-layout/validation-v2/compile-result.json)
завершилась **exit 0 / 269.696 s** при deadline 720 s;
[лог компиляции](evidence/web-ui-input/2026-12-13-portrait-layout/validation-v2/compile-output.txt)
подтверждает Kotlin/types production-изменения и test classes на проверенном исходнике.
`compileDebugUnitTestJavaWithJavac` — NO-SOURCE. Heap/cache/init-script не менялись.

[Единственный host-запуск](evidence/web-ui-input/2026-12-13-portrait-layout/validation-v2/host-result.json)
завершился **exit 1 / 113.3 s**, deadline 300 s.
[JUnit](evidence/web-ui-input/2026-12-13-portrait-layout/validation-v2/junit.xml):
**4 выполнено, 3 PASS, 1 FAIL, 0 errors/skipped**, test time 39.374 s.
В обоих supervisor `cleanup_errors=[]`, `live_descendants=[]`.

| Метод LiveNavigationTest | Фактический результат V2 |
|---|---|
| portraitForcedTvKeepsChannelAreaVisibleAndRemoteFocus | PASS: host NORMAL + forced-TV, видимые положительные bounds, исходный фокус и DPAD к следующему видимому каналу, категории/Back/поиск |
| opensOnFirstChannelAndRemoteMovesToNext | PASS: прежняя широкая TV-регрессия |
| compactLandscapeUsesCategoryChooserAndLeavesRoomForChannelNames | PASS: прежняя compact landscape-регрессия |
| portraitForcedTvCategoryMenuRemainsReachable | FAIL на финальном Right к Channel 1 после двух циклов Menu/долгое OK и Back |

Последний метод **до падения** проверил видимость действий перемещения,
переименования/удаления коллекции для Menu и долгого OK и дважды возврат видимого
фокуса после Back. Это промежуточные assertions, **не PASS всего метода**.
Сохранённое дерево показывает выбранную `Portrait collection`, category focus=true
и `Nothing found`. Fixture добавлял в коллекцию сырой URL, тогда как текущий
Repository использует source-scoped `channel.key`; `collection_channel` связывается
с каналом по точному ckey. Исправлен только fixture: ключ берётся из фактической
строки `repo.firstChannels(ChannelFilter(source.cacheKey()), 1)`.
После этой коррекции **нет повторной компиляции/тестов**: nonzero остановил V2.
[Исходники до проверок](evidence/web-ui-input/2026-12-13-portrait-layout/validation-v2/source-before-checks.json)
и [итоговые хеши](evidence/web-ui-input/2026-12-13-portrait-layout/validation-v2/source-manifest.json)
различают проверенный test source и последующее исправление fixture;
production-файл после компиляции/host не менялся.

Gate четырёх PASS не выполнен: APK и Compose-only device-диагностика **не запускались**,
новых APK hashes/model/API/WebView/runtime constraints/bounds/focus нет.
Новый собственный device snapshot/restore/stay-on не создавался и не проверялся;
профиль телефона не менялся. Повторов и input/performance-прогонов нет.
Новый фактический остаток передан арбитру в локальном `.task-conveyor/task/HUMAN.md`;
это отдельный FAIL после уже обработанного разрешения на разбивку, не повтор
старого запроса. Для продолжения нужен новый ограниченный план проверки fixture
и последующих этапов через те же gate-условия.

| ID | Текущий итог после V2 |
|---|---|
| MPT-009 | **Частично**: три host-регрессии PASS; Menu/долгое OK и Back дошли до assertions, весь collection-метод FAIL, исправленный fixture ещё не проверен; runtime input/EPG/пороги открыты |
| MPT-011 | **Частично**: компиляция PASS, фактический JUnit 3/4, source/проверенный source/артефакты и cleanup сохранены; нет APK/device/пар/разброса |
| MPT-014 G1 | **Частично**: narrow bounds/focus подтверждены только host; device readiness, web/minimum TV runtime не проверены |
| MPT-014 G2/G3/G4/G5 | Новых device/network/memory/storage/playback/remote/store проверок нет; прежние частичные/непроверенные остатки сохранены |
| QA-UI-001 | **Частично**: host-геометрия и remote focus подтверждены адресно, collection-регрессия не принята; реальные pixels/паритет/input/hardware TV не проверены |

[Итог V2](evidence/web-ui-input/2026-12-13-portrait-layout/validation-v2/checks.json).
Отдельный read-only F85-R1 MATCH 74/74 и первичный F85 mismatch остаются в истории
раздельно. Прежние FAIL/NOT_COMPARABLE не заменены PASS, общая фаза не закрыта;
native input latency, паритет производительности, продуктовые пороги, physical TV,
Go/No-Go и F79 остаются открыты.

### Назначение F86-V3: геометрия подтверждена, итог частично

13.12.2026, исходник `01e1db8`, исправленный fixture с фактическим `channel.key`.
Production и collector не менялись относительно V2; старый P1 снят ревью.
Исторический timeout (0 тестов) и V2 (3 PASS / 1 FAIL) сохранены раздельно.
План V3 и исходные hashes — в
[validation-v3](evidence/web-ui-input/2026-12-13-portrait-layout/validation-v3/plan.json).

[Incremental compile-only](evidence/web-ui-input/2026-12-13-portrait-layout/validation-v3/compile-result.json)
завершился **exit 0 / 109.613 s**, deadline 720 s, прежние init-script/heap/cache/
JDK/SDK и один worker; без clean/исключения production-зависимостей.
[Первый host](evidence/web-ui-input/2026-12-13-portrait-layout/validation-v3/host-initial-result.json):
**exit 1 / 79.779 s**, deadline 300 s;
[JUnit](evidence/web-ui-input/2026-12-13-portrait-layout/validation-v3/host-initial-junit.xml)
содержит 4 выполненных метода, 3 PASS / 1 FAIL, errors/skipped=0.
Обычный assertion в collection-методе: пункт меню найден, но не отображается.
Timeout/OOM/137/busy не было. V3 разрешает одну минимальную коррекцию такого FAIL.

Изменена только проверка меню в `portraitForcedTvCategoryMenuRemainsReachable`:
прокрутка существующего LazyColumn к каждому действию перед прежним
`assertIsDisplayed`. Проверки видимости/геометрии/исходного фокуса, Menu/долгого OK,
Back и возврата к каналу сохранены; таймауты и production не менялись.
[Единственный корректирующий host](evidence/web-ui-input/2026-12-13-portrait-layout/validation-v3/host-correction-result.json)
завершился **exit 0 / 124.215 s** (deadline 300 s),
[JUnit: 1 выполнен, PASS, failures/errors/skipped=0](evidence/web-ui-input/2026-12-13-portrait-layout/validation-v3/host-correction-junit.xml).
Во всех трёх supervisor `cleanup_errors=[]`, `live_descendants=[]`.

[Сопоставление четырёх актуальных PASS](evidence/web-ui-input/2026-12-13-portrait-layout/validation-v3/host-combined.json):
три исходных метода берутся из первого V3 JUnit, collection-метод — из адресного
корректирующего. [Хеши неизменённых методов и production](evidence/web-ui-input/2026-12-13-portrait-layout/validation-v3/host-correction.json)
и неизменность общей fixture сохранены; старый V2 PASS не переносился на изменённый
код. Gate всех четырёх методов выполнен по разрешённому плану, одной коррекцией.

[Одна сборка пары APK](evidence/web-ui-input/2026-12-13-portrait-layout/validation-v3/build-result.json)
завершилась **exit 0 / 330.607 s**, deadline 720 s, прежний
`tools/web-ui-perf/profile.gradle`, один worker и совместимая подпись.
[Сертификаты и SHA256](evidence/web-ui-input/2026-12-13-portrait-layout/validation-v3/apk-signatures.json)
обоих APK сохранены: certificate SHA256 совпал с F85
`682cad6e71f2639b8beac89833f9170b36568ec1419b34166064c2279171a6bb`.
Установка только `.uitest` / `.uitest.test` через `-r -t`, без uninstall/data clear.

**Реальный portrait phone forced-TV: геометрический дефект подтверждён исправленным.**
[Свежий Compose JSON](evidence/web-ui-input/2026-12-13-portrait-layout/validation-v3/compose-diagnostic.json),
[полный capture](evidence/web-ui-input/2026-12-13-portrait-layout/validation-v3/capture.json),
[сводка геометрии/фокуса/cleanup](evidence/web-ui-input/2026-12-13-portrait-layout/validation-v3/device-summary.json),
[синтетический screenshot](evidence/web-ui-input/2026-12-13-portrait-layout/validation-v3/compose-synthetic.png).
Та же физическая **TECNO CH6i**, API 33, WebView
`com.google.android.webview 158.0.8127.92`; это телефон с forced-TV, не аппаратный TV.
Portrait 360 dp, effective_tv=true, touch_mode=false, densityDpi 480 / density 3,
decor 1080×2460 px, display metrics 1080×2232 px, insets 0/108/0/120 — как у F85.
Каталог 400 каналов / 57 600 программ, selected first `Perf 001`, preview=false.

| Элемент | Runtime constraints / размер, px | Видимые bounds в окне, px | Фокус |
|---|---|---|---|
| phoneRoot | [1080,1080,2460,2460] / 1080×2460 | [0,0,1080,2460], visible=true | hasFocus=true |
| channelArea | **[0,984,1320,1320] / 984×1320** | **[48,780,1032,2100]**, visible=true | isFocused=false, hasFocus=true |
| Perf 001 | [0,984,0,2147483647] / **984×216** | **[48,1350,1032,1566]**, visible=true | **Compose isFocused=true**, accessibility node input focused=true |

Ветка `phone`; wideRoot/columns/categories/previewColumn не наблюдались.
Первый канал имеет положительные clipped bounds и доступен через accessibility:
68 узлов, tree truncated=false, first_channel_visible=true. Window focus=true;
AndroidComposeView имеет View input focus=true; Compose Perf 001 имеет element
input focus=true. `accessibility_focused_nodes=[]` и accessibilityFocused=false
сохранены отдельно: это не TalkBack/accessibility focus.

Исходный readiness assertion без ослабления выполнен: input status COMPLETE,
route status COMPLETE, stop stage `compose.readiness.collected`.
[Instrumentation OK (1 test)](evidence/web-ui-input/2026-12-13-portrait-layout/validation-v3/instrumentation.txt),
подготовка **24 044 ms** (<120 s), runtime route **4 716 ms** (<60 s).
DPAD-навигация/web/playback=0, pairs=0, actions=[]; 15 Window callbacks относятся
к readiness и не являются input latency/performance. Listener удалён, исходная
ориентация восстановлена, ActivityScenario закрыт, handler thread остановлен.
Новых попыток после этого прогона не было.

**Полная попытка — PARTIAL: первичная сверка restore завершилась FAIL.**
[Device supervisor](evidence/web-ui-input/2026-12-13-portrait-layout/validation-v3/device-result.json):
**exit 1 / 38.075 s**, deadline 300 s, `live_descendants=[]`,
`cleanup_errors=[]` на уровне supervisor. Внутренний driver cleanup содержит
`PROFILE RESTORE FAILED`: [первый reread MISMATCH](evidence/web-ui-input/2026-12-13-portrait-layout/validation-v3/profile-verification.json),
missing=59, hash=1, added/type/mode/link=0. Этот FAIL не переименован в PASS.

Свежий **собственный snapshot V3**, полученный этим запуском, сохранён приватно
0600, 1 057 792 bytes, SHA256
`45eb75cd309aad8e26ee287bcfb1eb1061f8d5cbb529a12af8705644d7b05ccc`.
Первый немедленный reread сохранён до сравнения, 0600, 70 716 bytes, SHA256
`ccb4c05379970d7e0a72017539de79be880c840b414d36ee2522acf6a54504db`.
Совпадение hash snapshot с F85 не означает использования старого backup:
driver заново прочитал текущий профиль в новый private output перед seeding.
Архивы/serial/сырые команды не публикуются; device-логи routed в приватный Linux
каталог, cache/locks не переносились. Причина первичного mismatch и окончательное
состояние полного профиля **не подтверждены**; отдельная read-only сверка передана
арбитру в локальном `.task-conveyor/task/HUMAN.md`. Дополнительных чтений профиля,
restore или input после завершения предусмотренного cleanup не выполнялось.

Stay-on **0→7→0** проверен, `screen_setting_restored=true`;
`remaining_package_processes=[]`. Сохранённый cleanup `ps -A` не содержит tar.
Это не заменяет проверку полного профиля. Старый F85-R1 MATCH 74/74 относится
только к прежнему отдельному чтению; ни он, ни новая геометрия не снимают этот FAIL.

| ID | Текущий итог после V3 |
|---|---|
| MPT-009 | **Частично**: четыре актуальных host-метода PASS; на реальном phone forced-TV положительные bounds, видимый первый канал и исходный input focus подтверждены. Native input latency/EPG/пороги/physical remote не проверены |
| MPT-011 | **Частично**: compile/APK PASS, JUnit 3+1 с привязкой hashes, одна Compose-only диагностика и первичный restore FAIL сохранены. Пары/разброса и подтверждённого полного профиля после cleanup нет |
| MPT-014 G1 | **Частично**: Compose visible channel readiness подтверждена на телефоне; web/minimum TV runtime не проверены |
| MPT-014 G2/G3 | Network/memory/storage бюджеты не проверены; stay-on/ресурсы сценария убраны, полная изоляция профиля остаётся непроверенной после mismatch |
| MPT-014 G4/G5 | Новых playback/device remote/store проверок нет; прежние непроверенные остатки сохранены |
| QA-UI-001 | **Частично**: phone portrait geometry/видимость/исходный focus подтверждены runtime и screenshot; полный визуальный паритет, input pixels/latency и hardware TV не приняты |

[Итог V3](evidence/web-ui-input/2026-12-13-portrait-layout/validation-v3/checks.json),
[source/APK/artifact hashes](evidence/web-ui-input/2026-12-13-portrait-layout/validation-v3/source-manifest.json).
Ширина списка исправлена; общая фаза **частично**, не закрыта. Прежние
FAIL/NOT_COMPARABLE, F79 after-F86, Go/No-Go, продуктовые пороги и физические TV
не закрываются этим функциональным результатом.

## Готовность API и включения целого сайта

| Маршрут | Основание API/ресурсов в W1–W5 | Фактический остаток | Решение о включении |
|---|---|---|---|
| Android Compose | В ветке F79 удалён; прежние сравнения относятся к `8223097` и более ранним ревизиям | Исторические результаты не принимают новый APK | Выпуск/мерж заблокирован до minimum runtime и Android Go/No-Go |
| Android полный сайт | `DesignActivity` локальный top-document/WebMessagePort; `api/contract.js` v1; sources/live/EPG/library/discovery/settings/player связаны с ядром. [Источники](web-sources-api.md), [настройки](web-settings-api.md), [поиск/история](web-discovery-api.md), [плеер](web-player-controls.md) | Полная матрица функций и perf-gates не приняты; один phone-прогон не проверяет все операции API и все страницы | В F79 сайт пакетируется для всех вариантов; реализация подготовлена к ревью, выпуск не принят |
| LG общий сайт + IPK | [F67 packaging](../../platforms/webos/tools/evidence/checks.md): общий `web-ui/`, allowlist/entry scripts, ES5-проверка и распакованный IPK; [F70 data](../../platforms/webos/data/README.md): IndexedDB/transport/API; F71: player adapter и общий контроллер | Финализатор включил `webos/data/*` и bootstrap в инвентарь IPK; [проверки интеграции](web-ui-finalization.md). Реальная webOS storage/network/HTML5-video/пульт и память не измерены | Экспериментальный пакет; пользовательское включение/поддержка не подтверждены |
| Samsung общий сайт + WGT | `web-ui/` — кандидат общего bundle. Android WebMessagePort и LG bootstrap не являются Samsung-адаптером | В базе нет `platforms/tizen`/WGT упаковки, Samsung data/storage/transport wiring, AVPlay adapter, привязки TVInputDevice/Return/Back, suspend/resume и store evidence | Не включать; отдельная работа FERVOTV-77 и аппаратная FERVOTV-76 |
| Linux host Chromium | [F64 пакет/навигация](web-design-parity.md), F67 host HTML5 playback, JS/API-тесты W2–W5 | Современный host не проверяет старый WebKit/Chromium, Android WebView, LG/Samsung decoder, sandbox/привилегии и аппаратный пульт | Только инструментальное evidence; платформенная поддержка из него не следует |

Прежняя пакетная сверка F64: missing=0, изменены `app.js/index.html/styles.css`,
20/20 DOM-пар различались при равных PNG/вычисленных стилях/фокусе на её базе.
Состояние «частично» и открытые DOM-расхождения не повышаются этим отчётом;
проверка чужого маршрута заново не выполнялась.

## Поколения и граница опубликованной поддержки

Поколения ниже взяты из существующих локальных исследований от 30.11.2026:
[LG](../MULTIPLATFORM_WEBOS.md), [Samsung](../MULTIPLATFORM_TIZEN.md).
Это исходные цели и ограничения проекта, не новая сверка SDK/магазинов.
Для каждого поколения launch / developer install / новая публикация / обновление
магазина — отдельные evidence. Наличие API или современного браузера их не заменяет.

| Android-маршрут | Runtime/устройство | API-привязка и целый сайт | Решение и остаток |
|---|---|---|---|
| API21–22 | minSdk21 сохранён; LegacyBridge через AndroidX WebKit `WEB_MESSAGE_LISTENER` | Exact origin, main-frame, URL и поколение документа; без `addJavascriptInterface` | Код подготовлен; реальный provider/устройство не проверены. Без feature — диагностика с Retry/Exit; обновление WebView обязательно |
| API≥23, несовместимый WebView | Прежний MessagePort изолирован в PortBridge | Ошибка/тайм-аут → native Retry/Exit, без перехода в другую Activity | Не обещать весь сайт по одному Android API; проверить конкретный provider |
| API ≥23, современный WebView | Реализация Android API есть | Кандидат полного сайта; фактическое phone-evidence указано выше | Общая поддержка всех API/OEM из одного телефона не следует |
| Физический Android/Google TV | Здесь недоступен | Та же Android-ветка, отдельные decoder/remote/lifecycle условия | Не проверено; FERVOTV-76 |

| LG webOS TV | Исходная runtime-граница | API/пакет в этой базе | Решение для поколения |
|---|---|---|---|
| 1.x | WebKit 537.41 | Только общий кандидат; целевая совместимость не доказана | Вне MVP; дополнительное исследование |
| 2.x | WebKit 538.2 | То же, legacy runtime/CSS/сеть открыты | Вне MVP; дополнительное исследование |
| 3.x | Chromium 38, нижняя цель PoC | IPK/ES5 host evidence; F70 wiring включён в F59; legacy runtime не принят | Экспериментально; hardware/память/сеть/пульт не проверены |
| 4.x | Chromium 53 | Общий IPK-кандидат; отдельных device результатов нет | Не проверено; FERVOTV-76 |
| 5.x | Chromium 68 | То же | Не проверено; FERVOTV-76 |
| 6.x | Chromium 79 | То же | Не проверено; FERVOTV-76 |
| 22 | Chromium 87 | То же | Не проверено; FERVOTV-76 |
| 23 | Chromium 94 | То же; учитывать обновлённый firmware | Не проверено; FERVOTV-76 |
| 24 | Chromium 108 | То же | Не проверено; FERVOTV-76 |
| 25 | Chromium 120 | То же | Не проверено; FERVOTV-76 |
| 26 | Chromium 132 | То же; ACG/публикация отдельно | Не проверено; FERVOTV-76 |

Для всех LG строк developer install и обе store-операции Fervo TV здесь
**не проверены**. Упаковка/распаковка IPK не равна установке на телевизор.

| Samsung | Исходная runtime-граница | Общий bundle / отдельные блокеры | Решение для поколения |
|---|---|---|---|
| Legacy до Tizen | Вне основного плана | Общая DOM-идея не добавляет legacy packaging/API | Не включать в заявленную поддержку |
| Tizen 2.3 | WebKit r152340 | ES5/polyfills/TLS плюс отсутствующие WGT/input/AVPlay/data adapter | Дополнительное исследование, вне основной нижней цели |
| Tizen 2.4 | WebKit r152340 | Нижняя цель PoC; тот же недостающий Samsung слой, старые инструменты требуют решения | Экспериментальная цель, не готово |
| Tizen 3.0 | Chromium 47 | Практический кандидат первого выпуска по исследованию; Promise/polyfills, TLS, WGT/input/AVPlay открыты | Не готово; FERVOTV-77/76 |
| Tizen 4.0 | Chromium 56 | Общий `web-ui/` кандидат; Samsung слой отсутствует | Не проверено; FERVOTV-77/76 |
| Tizen 5.0 | Chromium 63 | То же | Не проверено; FERVOTV-77/76 |
| Tizen 5.5 | Chromium 69 | То же; Wasm не требуется для DOM bundle | Не проверено; FERVOTV-77/76 |
| Tizen 6.0 | Chromium 76 | То же | Не проверено; FERVOTV-77/76 |
| Tizen 6.5 | Chromium 85 | То же | Не проверено; FERVOTV-77/76 |
| Tizen 7.0 | Chromium 94 | То же; фактический firmware записать при приёмке | Не проверено; FERVOTV-77/76 |
| Tizen 8.0 | Chromium 108 | То же | Не проверено; FERVOTV-77/76 |
| Tizen 9.0 | Chromium 120 | То же | Не проверено; FERVOTV-77/76 |
| Tizen 10.0 | Chromium 130 | То же | Не проверено; FERVOTV-77/76 |

Для всех Samsung строк нет Fervo TV evidence запуска WGT, developer install,
новой публикации или store update. Более новый Chromium не закрывает эти блокеры.
Сертификаты/DUID/author identity, model groups, privileges и Seller Office — отдельные
шаги владельца после конкретного пакета. В FERVOTV-75 они не создаются/не запрашиваются.

## Возврат и Go/No-Go
В F79 по уточнению владельца подготовлено удаление Compose до live-приёмки.
MainActivity сохраняет имя обоих launcher-входов и передаёт управление единственному
WebView-хосту DesignActivity. Пакетный сайт включён во все варианты; `compose=true`,
ENABLE_WEB_UI, fervoWebUi и classic action больше не переключают интерфейс.
Ошибки загрузки/renderer/тайм-аут показывают Retry/Exit; корневой Back завершает Activity.

Восстановление после выпуска — совместимый пакетный сайт/корректирующий APK с тем же
applicationId, подписью и совместимой БД. In-app Compose fallback удалён. Исторический
парный Compose/web collector и его команды требуют ревизии `8223097`.
Ветка готовится к code review, но **Go/No-Go на выпуск/мерж не подтверждён**:
нужны настоящий API21–22 provider, изолированное обновление без очистки профиля,
перенесённые Android-сценарии и согласованное наблюдение/допуски. Signed test release
`f7ce0bf` уже подтверждён владельцем и повторно не доказывается.
[Реальный дифф, проверки и остаток F79](web-ui-android-acceptance.md).

| Требование / gate | Фактический результат F75 | Статус и открытый остаток |
|---|---|---|
| MPT-009, ввод/большой EPG | Collector подготовлен; phone-сценарий остановился на первом ожидании кадра ввода | Не проверено по скорости ввода/EPG; не визуальная QA, hardware remote или legacy runtime |
| MPT-011, воспроизводимость | Сохранены общий профиль, APK/source hashes, методы/пределы, n/разброс, два арифметических примера | Частично: один диагностический профиль не заменяет hardware/release manifest/store evidence |
| MPT-014 G1 runtime | COLD/первый draw Android MainActivity и DesignActivity; остальные строки содержат базу/блокер | Частично: готовность DOM/API и минимальные LG/Tizen runtime/firmware не приняты |
| MPT-014 G2 network | Контролируемый MP4 подготовлен; до playback сценарий не дошёл | Не проверено этим прогоном: provider TLS/CORS/redirect/headers и native TV пути открыты |
| MPT-014 G3 memory/storage | Профиль подготовлен с одинаковым EPG; до PSS сценарий не дошёл | Не проверено: app/renderer/GPU/peak, quotas/storage и целевые размеры открыты |
| MPT-014 G4 playback/remote | Collector ждёт событие Media3, но сценарий остановился раньше него | Не проверено этим прогоном; прежнее F71 evidence сохранено отдельно; physical TV — FERVOTV-76 |
| MPT-014 G5 store | Только состояние локального пакета/адаптеров по базе | Не проверено; ни sideload, ни host не означают публикацию |
| QA-UI-001 | Прежние статусы сохранены, тип устройства явно указан | Частично; полная геометрия, screenshots/design acceptance, physical TV отдельно |

Открытое решение владельца: максимумы холодного запуска/первого кадра/отклика,
кадровый бюджет EPG и допустимая регрессия web к Compose, бюджет **всей** памяти,
целевые модели/каталоги и Go/No-Go включения. Порог 100 ms из другого сценария
импорта P0 не переносится автоматически на EPG. Пока нет решения/evidence,
`OPEN_THRESHOLD` и частичный результат не разрешают выпускать/мержить новый клиент по умолчанию.
