# FERVOTV-22: phone forced-TV, программный пульт

## Назначение и исходная матрица

Прямое решение владельца после `1f6706e` разрешает необходимые isolated APK, последовательные bounded device-прогоны и минимальные исправления воспроизводимых input/focus дефектов. Отсутствие телевизора не блокирует эту phone-приёмку. До исполнения все новые строки ниже NOT RUN; исходные host FAIL не стираются.

Устройство при подготовке: ADB видит TECNO CH6i; API и параметры фиксируются в evidence до запуска. Режим `phone-forced-tv`; программные Android KeyEvent, без touch, RequestFocus, performScrollTo и подмены playback/state/paused. Fixture-данные задаются до запуска Activity в isolated `.uitest`; пользовательский package не меняется.

| Требования | Instrumentation метод | Assertions / открытый остаток |
| --- | --- | --- |
| UI-005/007, LIVE navigation | NavigationUiTest#sideRailReturnsToTheSameChannel | Back: канал → категория → rail; Right возвращает категорию/тот же канал |
| PLR-029, LIVE player | NavigationUiTest#channelKeysWrapDuringLoadingAndControlsReturnFocus | программные Up/Down/Center/Back, соседние каналы/циклический переход, возврат фокуса; buffering fixture, не playback PASS |
| UI-007/012, Library/Search/History | LibrarySearchHistoryUiTest#opensLibrarySearchAndHistoryWithTheDeviceInputMode | существующая remote-ветка без принудительного focus: разделы/категории/Search/More/History |
| UI-007, Guide | LiveGuideUiTest#switchesBetweenLiveAndGuideWithTheDeviceInputMode | natural remote-ветка переключения Live/Guide |
| UI-005/012, Settings/More | SettingsUiTest#opensSettingsAndReturnsWithTheDeviceInputMode | natural remote-ветка, source editor и возврат к launcher |
| F30 Settings scroll/More focus | RemoteAcceptanceUiTest#settingsScrollAndMoreReturnFocus | новый device-эквивалент: Settings Player после прокрутки, Back сохраняет видимость/фокус; More Favorites → History → Back |
| PLR-002/029, F30 Play/menu/Back | RemoteAcceptanceUiTest#vodPlayPauseMenuAndBack | настоящий MainActivity/ExoEngine; старт из каталога, программные Center/Enter, пауза/рост позиции, меню/Back и возврат фокуса |
| PLR-011 | RemoteAcceptanceUiTest#subtitleOffsetMenuUsesRemoteAndPreservesPlayback | внешний fixture content URI через перехваченный внешний picker; настоящий launcher/меню ±500/сброс, observable offset/позиция/pause; системный SAF отдельно, F40 открыт |
| PLR-026/027, radio/corner | RemoteAcceptanceUiTest#radioCornerAndReturnUseRemote | настоящий импорт fixture radio → DB → UI; навигация в More, audio-only/Stop/return через клавиши; без утверждения акустического PASS |
| PLR-028 | RemoteAcceptanceUiTest#programmeTimerArmsFromEpgThroughRemoteMenu | fixture EPG до Activity → Repository flow → меню → фиксированный deadline → фактическая остановка; не реальный провайдер/standby |
| PLR-026, системный PiP | RemoteAcceptanceUiTest#systemPipReturnsUsingRecentAppsKeys | отдельный OS-сценарий HOME → APP_SWITCH → Center, та же Activity/session и рост позиции; F41 автоматически не закрывается |

Дополнения к исходной матрице для полноты маршрутов:

| Требования | Instrumentation метод | Assertions / открытый остаток |
| --- | --- | --- |
| HOME/UI-005/007, Series | RemoteAcceptanceUiTest#homeAndSeriesReturnToTheirFocusedContent | Home card → rail → Series page → каталог/категория/rail → та же Home card, только keys |
| PLR-026, video corner | RemoteAcceptanceUiTest#videoCornerExpandsAndReturnsWithoutRestart | Live → More → video corner → expanded → Back на launcher → Stop; та же сессия/позиция, без рестарта |
| UI-004/005, локальный поиск | NavigationUiTest#searchBackRestoresTheLiveList | natural remote вход в поле, программные буквенные клавиши, Back/возврат списка и фокуса; без touch/RequestFocus |

Существующие F29 controls/radio методы принудительно RequestFocus или вызывают команды сессии и потому не заменяют новую remote-приёмку. Host DesignInteractionUiTest/PlayerFocusUiTest остаются отдельными CI-результатами. SAF старый picker FAIL не повторяется без новой причины; обычный fixture picker не выдаётся за системный SAF PASS. При конкретном новом риске допускается только относящийся targeted метод, не полный suite.

## Проверки и evidence

Сборка: bounded host-lock, deadline720, isolated uiTest APK + instrumentation APK. Device: один Class#method за вызов штатного runner, deadline280, serial-lock, `--mode phone-forced-tv`; сервер synthetic fixtures и reverse8765 принадлежат runner. Совместимость публичного сертификата проверяется до установки; только install -r, без uninstall/clear data. Каждый результат сохраняет method/head/APK SHA256, JUnit или raw instrumentation status, logs, screenshots/semantics, setup/timeout/cleanup. Повтор одинакового timeout без новой причины запрещён.

Общий GO не заявляется при незакрытых CI host FAIL. Физический TV/OEM/HDMI/ARC/HDR, аппаратный пульт, акустика и кадровые пороги этой приёмкой не закрываются. Final-review/merge/deploy/операции конвейера не запускаются.

## Фактические условия и изменения

- Устройство подтверждено ADB: **TECNO CH6i, Android13/API33**, реальная landscape-развёртка 2460×1080 px; app UI `phone-forced-tv`, не Android TV и не аппаратный пульт. Новый класс использует Instrumentation.sendKeyDownUpSync; выбранные старые remote-ветки также передают программные keys через Compose onRoot.performKeyInput. В выбранных маршрутах нет touch, RequestFocus/performScrollTo, прямых команд pause/play/seek/timer из теста и подмены PlaybackState. Чтение Activity-owned PlayerSession через reflection используется только для assertions/evidence.
- Штатный BoundedDeviceRule до Activity задаёт forced-TV/input mode и возвращает prefs/input mode после неё. Добавлена программная WAKEUP: первые два метода стартовали при `mWakefulness=Asleep`/`SCREEN_STATE_OFF`, keyguard showing=false и упали с No compose hierarchies до действий UI. Это не input-дефект приложения. После пробуждения те же обязательные assertions выполнены на устройстве; жёсткие таймауты не увеличены.
- Fixtures изолированы в `.uitest`: отдельный Channel с radio=true, EpgStore до Activity и finite multi.mp4. Для corner-сценариев preview включён **до запуска Activity**: при выключенном preview обычный Back из fullscreen по контракту closeFullscreen останавливает сессию. Home включён только для Home-сценария. Video/audio streams для новых маршрутов заменены finite fixture URL, без проверки codec/performance. Пользовательские пакеты и данные не очищались; fixture DB очищает только штатный isolated harness.
- Исходный multi.mp4 длится12s, а UiFixtures.resume=30s/120s: первый VOD-вызов закономерно заканчивался сразу. Создан отдельный `.gradle/f22-remote-media/multi.mp4`, 120.192031s, remux повторов исходных синтетических потоков без перекодирования; оригинал не менялся. Команда: `ffmpeg -hide_banner -loglevel error -nostdin -n -stream_loop 9 -i <original>/multi.mp4 -t 120 -map 0 -c copy -movflags +faststart .gradle/f22-remote-media/multi.mp4`, bounded media deadline120, run-g80qn3jq exit0/0.528s, cleanup пуст. Остальные fixtures в этом каталоге — ссылки на штатные файлы.
- Library/Search-ожидание исправлено по наблюдаемому коду/semantics: Search, открытый rail-выбором, не имеет return-to-Movies jump; Back использует root exit guard. Название фильма также есть в Search quick-continue и не доказывает возврат. Новый маршрут Left → rail, Up до Search, Down до Movies, Center проверяет выбранный раздел, фокус карточки, категории и History. Left из содержимого выбирает геометрически ближайший rail-пункт, поэтому выбор нужного пункта выполняется Up/Down. Assertions фокуса не заменены его назначением.
- Новые F30 device-сценарии проверяют реальные Settings/More, Home/Series, VOD, файл субтитров, EPG и corner. Собственные ошибки первоначальных fixture/маршрутов и все FAIL сохранены в истории; они не выданы за production-дефекты. Меню PLR-011 проверено программными клавишами с перехватом только внешнего OpenDocument; реальный системный DocumentsUI/grant/reopen этим не принимается.
- **Production-дефект 1, red→green на телефоне:** после закрытия expanded NowPlaying кнопка «Во весь экран» создавалась заново, фокус уходил на Search. Старый run-4zirtp3h FAIL после реального открытия/Back, тот же radio-тест после общего fix — run-duu4fyyb PASS. NowPlaying восстанавливает focus на своей кнопке только после collapse в TV UI; начальное появление overlay не назначает фокус.
- **Production-дефект 2, отдельная регрессия:** video corner имел focusable/clickable Column, окружающий кнопки; D-pad Down застревал на ancestor (run-rcqegny8 FAIL, semantics cornerPlayer Focused=true). TV-ветка убирает эту лишнюю focus-цель, оставляя action buttons; обычный touch UI сохраняет прежний clickable corner. Результат исходного video-сценария после fix приведён в итоговой таблице, не предполагается по сборке.

## Системные результаты и границы

`systemPipReturnsUsingRecentAppsKeys`: **FAIL**, run-r_9ok5s1, runner34.95s, native28.579s. MainActivity вошла в OS PiP после HOME; затем APP_SWITCH/Center не вернули fullscreen/RESUMED за10s. Конечный lifecycle STARTED/windowFocus=false; key trace и playback observations сохранены. Повтора этого timeout нет. FERVOTV-41 остаётся открыт, причина маршрута возврата/OEM отдельно не доказана. Raw screenshot Recent Apps сохранён локально с SHA256 в `.gradle/f22-remote-private/`: он содержит карточку другого приложения и не публикуется; исходный результат и диагностические строки не удалены.

Системный SAF повторно не назначался без новой причины: последний F29/F22 device результат остаётся FAIL/BLOCKED, FERVOTV-40 открыт. Fixture picker PASS не заменяет этот результат. Акустического PASS, аппаратных HDMI/ARC/HDR/display/TV/OEM/пульта и кадрового PASS нет. Отсутствие TV не блокирует именно принятую владельцем проверку программного управления на телефоне.

## Воспроизведение и формат evidence

Сборки выполнялись `tools/run-scoped-check.sh --kind build --deadline 720 --filter '<причина>' -- /tmp/fervotv25-check.sh :app-tv:assembleUiTest :app-tv:assembleUiTestAndroidTest`. Wrapper задаёт GRADLE_USER_HOME=$PWD/.gradle/user-home, JAVA_TOOL_OPTIONS=-Duser.home=$PWD/.gradle/java-home, JAVA_HOME=/home/divarion_d/.local/share/jdk-17, ANDROID_HOME=/home/divarion_d/Android/Sdk и `./gradlew --offline --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain -I /tmp/fervo-robolectric-offline.init.gradle`. Это компиляция/isolated APK, не запуск host suite и не release.

Один device-метод: `ANDROID_SERIAL=<serial> tools/run-scoped-check.sh --kind server --deadline 360 --filter '<цель>' -- python3 <run-remote.py> app.iptvplayer.Class#method`. Driver запускает owned media-test-server/filtered logcat, затем `--kind device --deadline 280 --mode phone-forced-tv --reverse 8765`; test body ограничен штатными240s. Внешний runner держит media-server lock, внутренний — serial lock. Вызовы последовательные; чужие lock/процессы не менялись.

APK обновлялись только `install -r -t`. Публичный certificate SHA256 установленного isolated APK сверялся с обоими кандидатами; при необходимости они переподписывались прежним debug-ключом, приватный ключ не копировался. Один вызов radio остановился до instrumentation из-за перезаписи APK параллельной сборкой и signature mismatch: это **setup error, 0 выполненных методов**. После этого сборки/подпись/установка разделены последовательно. Два ранних запуска apksigner не нашли java в PATH; исправлено явным Java binary, это не результаты тестов.

В каждой папке метода: result/outcome JSON, native instrumentation status/stack, server/device logs, checkpoint PNG/semantics/keys и cleanup. `junit.xml` — нормализация реально выполненного native результата для просмотра, не host JUnit; time взят из native Time, runner_seconds отдельно включает setup/cleanup. Setup-only ошибка исключена из счётчика тестов и JUnit. Нерелевантный process inventory не публикуется; полный raw вывод остаётся в указанных `.gradle/scoped-check/run-*`. Снимки других методов, дублированные старой версией driver, удалены только из повторных копий; оригиналы каждого метода сохранены.

## Итог выполненного целевого набора

Последние результаты 14 различных методов: **13 PASS / 1 FAIL / 0 skip**. Вся история этой проверки: **30 выполненных вызовов = 13 PASS / 17 FAIL / 0 skip**, плюс **1 setup error без запуска теста**. Первичные ошибки fixture/маршрутов, найденные production-дефекты и OS timeout сохранены; последние PASS не стирают их. Таблица объединяет относящиеся результаты последовательных incremental builds, это не полный повтор всех методов на одном финальном APK. Финальный исходник/APK SHA — `F22-remote-evidence/final-build-context.json`; APK SHA записаны по вызовам, кроме двух ранних падений до UI (см. ограничение metadata ниже).

| Метод | Итог | Runner, с | Evidence |
| --- | --- | ---: | --- |
| `RemoteAcceptanceUiTest#settingsScrollAndMoreReturnFocus` | PASS | 23.702 | [RemoteAcceptanceUiTest-settingsScrollAndMoreReturnFocus-1796146176](F22-remote-evidence/RemoteAcceptanceUiTest-settingsScrollAndMoreReturnFocus-1796146176/outcome.json) |
| `NavigationUiTest#sideRailReturnsToTheSameChannel` | PASS | 11.725 | [NavigationUiTest-sideRailReturnsToTheSameChannel-1796146271](F22-remote-evidence/NavigationUiTest-sideRailReturnsToTheSameChannel-1796146271/outcome.json) |
| `RemoteAcceptanceUiTest#vodPlayPauseMenuAndBack` | PASS | 20.9 | [RemoteAcceptanceUiTest-vodPlayPauseMenuAndBack-1796147034](F22-remote-evidence/RemoteAcceptanceUiTest-vodPlayPauseMenuAndBack-1796147034/outcome.json) |
| `RemoteAcceptanceUiTest#subtitleOffsetMenuUsesRemoteAndPreservesPlayback` | PASS | 21.238 | [RemoteAcceptanceUiTest-subtitleOffsetMenuUsesRemoteAndPreservesPlayback-1796146365](F22-remote-evidence/RemoteAcceptanceUiTest-subtitleOffsetMenuUsesRemoteAndPreservesPlayback-1796146365/outcome.json) |
| `SettingsUiTest#opensSettingsAndReturnsWithTheDeviceInputMode` | PASS | 15.484 | [SettingsUiTest-opensSettingsAndReturnsWithTheDeviceInputMode-1796146527](F22-remote-evidence/SettingsUiTest-opensSettingsAndReturnsWithTheDeviceInputMode-1796146527/outcome.json) |
| `LibrarySearchHistoryUiTest#opensLibrarySearchAndHistoryWithTheDeviceInputMode` | PASS | 16.085 | [LibrarySearchHistoryUiTest-opensLibrarySearchAndHistoryWithTheDeviceInputMode-1796147946](F22-remote-evidence/LibrarySearchHistoryUiTest-opensLibrarySearchAndHistoryWithTheDeviceInputMode-1796147946/outcome.json) |
| `LiveGuideUiTest#switchesBetweenLiveAndGuideWithTheDeviceInputMode` | PASS | 13.584 | [LiveGuideUiTest-switchesBetweenLiveAndGuideWithTheDeviceInputMode-1796146582](F22-remote-evidence/LiveGuideUiTest-switchesBetweenLiveAndGuideWithTheDeviceInputMode-1796146582/outcome.json) |
| `RemoteAcceptanceUiTest#radioCornerAndReturnUseRemote` | PASS | 24.06 | [RemoteAcceptanceUiTest-radioCornerAndReturnUseRemote-1796147858](F22-remote-evidence/RemoteAcceptanceUiTest-radioCornerAndReturnUseRemote-1796147858/outcome.json) |
| `NavigationUiTest#channelKeysWrapDuringLoadingAndControlsReturnFocus` | PASS | 13.725 | [NavigationUiTest-channelKeysWrapDuringLoadingAndControlsReturnFocus-1796146870](F22-remote-evidence/NavigationUiTest-channelKeysWrapDuringLoadingAndControlsReturnFocus-1796146870/outcome.json) |
| `RemoteAcceptanceUiTest#homeAndSeriesReturnToTheirFocusedContent` | PASS | 15.438 | [RemoteAcceptanceUiTest-homeAndSeriesReturnToTheirFocusedContent-1796147347](F22-remote-evidence/RemoteAcceptanceUiTest-homeAndSeriesReturnToTheirFocusedContent-1796147347/outcome.json) |
| `RemoteAcceptanceUiTest#programmeTimerArmsFromEpgThroughRemoteMenu` | PASS | 97.921 | [RemoteAcceptanceUiTest-programmeTimerArmsFromEpgThroughRemoteMenu-1796147095](F22-remote-evidence/RemoteAcceptanceUiTest-programmeTimerArmsFromEpgThroughRemoteMenu-1796147095/outcome.json) |
| `RemoteAcceptanceUiTest#systemPipReturnsUsingRecentAppsKeys` | FAIL | 34.95 | [RemoteAcceptanceUiTest-systemPipReturnsUsingRecentAppsKeys-1796147432](F22-remote-evidence/RemoteAcceptanceUiTest-systemPipReturnsUsingRecentAppsKeys-1796147432/outcome.json) |
| `NavigationUiTest#searchBackRestoresTheLiveList` | PASS | 13.23 | [NavigationUiTest-searchBackRestoresTheLiveList-1796147535](F22-remote-evidence/NavigationUiTest-searchBackRestoresTheLiveList-1796147535/outcome.json) |
| `RemoteAcceptanceUiTest#videoCornerExpandsAndReturnsWithoutRestart` | PASS | 21.701 | [RemoteAcceptanceUiTest-videoCornerExpandsAndReturnsWithoutRestart-1796148499](F22-remote-evidence/RemoteAcceptanceUiTest-videoCornerExpandsAndReturnsWithoutRestart-1796148499/outcome.json) |

Video corner завершён run-hv7fooeq: PASS21.701s после удаления focusable ancestor и входа Right из соседней строки More/Settings. Предыдущий Down-маршрут после fix уходил по внутренним строкам More и не доказывал недоступность кнопки; FAIL также сохранён. Actual checkpoints показывают video surface, expanded, возвращённый launcher и Stop; финальный снимок — уже после Stop. Это не доказательство всех геометрий/настроек corner.

Все 30 runtime runner result.json: live_descendants=[], cleanup_errors=[]; драйвер проверил пустые uitest pids и удаление собственного reverse. Сборки в `F22-remote-evidence/builds/` завершились exit0 без дочерних процессов/cleanup errors; последняя run-e55xbm4n54.709s. После неё изменены только документы/evidence. В опубликованных build logs убраны только хвостовые пробелы; байтовые оригиналы остаются в .gradle/scoped-check. Полный suite и повтор host CI не выполнялись. Старые PlayerFocusUiTest3 FAIL / DesignInteractionUiTest2 FAIL остаются CI BLOCK, **clean/GO нет**.

## Остаток арбитру — состояние на 8114db9

- **A1 / CI BLOCK:** прежние PlayerFocusUiTest 3 FAIL (Play отсутствует) и DesignInteractionUiTest 2 TV focus FAIL не стирались и не закрыты новым host PASS. Телефонные проверки подтверждают конкретные реальные маршруты, а не исправность этих host-тестов. Нужен отдельный scoped разбор/решение по текущему host CI; clean/GO не объявлять по phone evidence.
- FERVOTV-40 — системный SAF/read grant/reopen, FERVOTV-41 — системный возврат PiP; новые частичные наблюдения не закрывают карточки автоматически.
- Реальный провайдер EPG/standby и hardware/акустика/кадровые критерии остаются отдельными проверками. PLR-011/026/027/028 и P3 остаются частичными; отсутствие физического TV не выставлено блокером phone remote acceptance.
- HUMAN.md с полным прежним evidence не изменён (включая исходное незакоммиченное дополнение); SHA256 сохранён. Final-review/accept-wave/finalize/merge/deploy/human-done и действия Projects не выполнялись.

Ограничение раннего evidence: первые два падения при спящем телефоне не снимали APK SHA/device.json; ещё семь ранних вызовов не содержат отдельного device.json (APK SHA сохранены). Они оставлены без выдуманного заполнения задним числом; устройство/режим фиксируются общим контекстом и последующими metadata. Все последние14 методов имеют APK SHA; отдельный device.json отсутствует у первых трёх PASS (Settings scroll, rail return, subtitles), тип телефона не менялся. Checkpoint-каталоги извлекались накопительно внутри метода: старые final-* и записи keys/lifecycle могут повторяться в следующих архивах; итог определяется native status/JUnit и соответствующим времени финальным checkpoint, а не наличием произвольного старого снимка.

Вердикт: **НУЖНЫ ДОРАБОТКИ** — открытый A1/CI и системные gates; phone-программное управление подтверждено только перечисленными PASS.

## Следующий адресный A1 host-разбор после 8114db9

По новому прямому разрешению владельца выполнен отдельный scoped baseline двух host-классов **на HEAD 8114db9: 4 PASS/5 FAIL**, затем только относящиеся регрессии. Исторические 3+2 FAIL выше не выданы за свежий baseline. Исправлены keyboard-before-Activity fixture, ложный idle-paused ответ fake engine.play() и ошибочное ожидание Left→нижний More вместо геометрической rail-навигации. Production/androidTest не менялись, phone suite/APK не повторялись.

| Проверка | Текущий результат | Граница |
| --- | --- | --- |
| DesignInteractionUiTest, 6 методов | 6 последних PASS: 4 touch из baseline, 2 TV после fix | host API34/native graphics, не device |
| PlayerFocusUiTest, 3 метода | 2 PASS / 1 TV focus FAIL | Play существует, после OK/Down фокус на Back10s; host/app причина не доказана |
| Phone forced-TV, 14 методов | прежние 13 PASS / 1 system PiP FAIL | TECNO CH6i/API33; в A1-цикле не повторялись |

**A1 всё ещё технически BLOCKED, теперь одним текущим FAIL**, а не историческим числом5. Assertions не ослаблены и не отключены. Гипотеза часов проверена без успеха и откатана; без новой установленной причины одинаковый сбой больше не повторялся. Все runner cleanup пустые. [Полный отчёт, текущая матрица/история, JUnit, PNG/semantics/input journal](F22-A1-CHECK.md). F40/F41, P3 частично и остальные manual/hardware gates сохраняются. Финальное ревью не запускалось; остаток предназначен арбитру.

Вердикт текущего состояния: **НУЖНЫ ДОРАБОТКИ**.
