# FERVOTV-28 — архитектурный A1: граница владения Repository

**BLOCKED по контракту волны, A1 не снят. Production-код текущей ветки не менялся в этом ходе.** Подготовлен и проверен конкретный patch для владельца Repository/арбитра; он сохранён в F28-REPOSITORY-EPG.patch и НЕ применён в итоговом HEAD. Существующее рабочее поведение таймера и shift updates предыдущего раунда сохранено, но PlayerSession пока знает формат настроек.

## Основание
Прочитаны новые REWORK.md обоих ревьюеров, TASK.md, git log и diff ветки от epic/FERVOTV-22. Обычное ревью: 0 проблем. Архитектурный A1: PlayerSession читает ключ epgShift мимо Repository; требуется перенести реакцию на сдвиг к владельцу настроек. До работы HEAD aaaf024bc905964ab90ce725e8693e3e43aa7690, merge-base 3901370ff3d9d94381b604830a45de185f2a0f7b.

В Repository нет готового реактивного settings/epgShift-контракта. Проверен scope соседней FERVOTV-27 (TASK.md:10–21): Repository.kt принадлежит ей в той же волне. TASK F28 прямо говорит: «Не менять файлы соседних задач той же волны. Если общий контракт отсутствует, записать конкретный блокер; не обходить очередь». Поэтому готовая правка Repository не включена в production ветки F28. Оставить собственную половину diff без Repository означало бы вернуть уже исправленный stale-shift дефект; весь согласованный кандидат сохранён patch-файлом, а временные изменения четырёх исходников возвращены к HEAD.

## Конкретное исправление для владельца
F28-REPOSITORY-EPG.patch — zero-context patch (для применения нужен git apply --unidiff-zero); содержит только Repository.kt, Playback.kt, LiveScreen.kt и PlayerSessionTest.kt:
- Repository.airing сам наблюдает settingsPrefs и epgShift, distinctUntilChanged/flatMapLatest заново открывают store.airing; до новых данных выдаётся unknown EPG, при отмене снимается listener.
- PlayerSession получает только Flow<Programme?> и продолжает собирать его в собственном scope после ухода экрана. Ни SharedPreferences, ни имя файла settings, ни epgShift плееру больше не нужны.
- LiveScreen передаёт один поток Repository.airing; доступа к storage там нет.
- Regression использует настоящие Repository + in-memory Room + короткий EPG. Один поток создаётся заранее, экранный scope отменяется, затем меняется repo.settings.epgShift. Проверяются новая передача, её stop, сохранение уже включённого deadline и повторное включение таймера по новому stop. Настройки восстанавливаются, собственная БД закрывается.
- Два прежних programmeObservation-теста адаптированы к Flow-контракту и подтверждают screen exit/channel change/close/release.

## Проверка кандидата (не итогового HEAD без patch)
Один bounded runner, deadline720, общий /tmp/fervotv-p0p3-host.lock. Команда:
```sh
bash tools/run-scoped-check.sh --kind host --deadline 720 --filter 'app.iptvplayer.core.player.PlayerSessionTest.programmeObservation*' -- bash /tmp/fervotv28-check.sh :core:compileDebugKotlin :app-tv:compileDebugKotlin :core:testDebugUnitTest --tests 'app.iptvplayer.core.player.PlayerSessionTest.programmeObservation*'
```

/tmp/fervotv28-check.sh: Gradle --offline --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain -I /tmp/fervo-robolectric-offline.init.gradle. JAVA_HOME=/home/divarion_d/.local/share/jdk-17, ANDROID_HOME=/home/divarion_d/Android/Sdk, GRADLE_USER_HOME=$PWD/.gradle/user-home, JAVA_TOOL_OPTIONS=-Duser.home=$PWD/.gradle/java-home. Init использует готовые SDK основного checkout build/robolectric-sdk. Heap Gradle1g/core256m и один fork сохранены.

- Runner HEAD `aaaf024bc905964ab90ce725e8693e3e43aa7690` + кандидат из F28-REPOSITORY-EPG.patch.
- Exit **0**, elapsed **161.96s**. Kotlin core/app-tv кандидата PASS.
- JUnit кандидата: **3 PASS, 0 skip**, failures0, errors0; 5.884s.
- JUnit: core/build/test-results/testDebugUnitTest/TEST-app.iptvplayer.core.player.PlayerSessionTest.xml.
- Evidence: .gradle/scoped-check/run-m7meuvf7/result.json, output.log.
- Cleanup: live_descendants=[], cleanup_errors=[]; exit получен, собственных Gradle/test/серверов/instrumentation нет.
- После целевого PASS дополнительных тестов нет. Приёмка итогового production HEAD не повышается результатом неприменённого patch.

## Действие арбитра
Назначить владельцу FERVOTV-27 введение реактивного EPG-контракта Repository либо явно передать владение для этой доработки; затем применить согласованный patch через правильную очередь. A1 остаётся открытым до такого назначения/применения. Нужен контракт волны, не решение владельца аккаунта и не повторный UI-прогон эпики22. Новый пункт добавлен в HUMAN.md отдельно от старых закрытых запросов.

HUMAN.md уже был dirty после разбора арбитра до начала этого хода. Его прежний текст сохранён; добавлен только новый блокер. Файл не включается в этот коммит, чтобы не коммитить чужую baseline-правку; новый запрос также целиком отражён в этом версионируемом отчёте. Старые W3/API25 и PlayerSettingsUiTest не менялись и не запускались.

ExternalPlayerTest/прочие принятые таймерные методы не повторялись: код/контракт внешнего плеера не менялся. Полный suite, release gate, FFmpeg, эмуляторы, ADB, ожидание реальных таймеров, phone touch/forced-TV и physical TV пропущены по TASK.md.

---

История предыдущего раунда сохранена без изменений:

# FERVOTV-28 — повторное архитектурное ревью: изменение сдвига EPG

Результат: A2 исправлен. Kotlin core/app-tv PASS; три затронутых programmeObservation-теста PASS, 0 skip. Это host-проверка, не физический TV и не UI-прогон эпики22.

## Основание и изменение
- Прочитаны новые REWORK.md обоих ревьюеров, TASK.md, git log и дифф epic/FERVOTV-22...HEAD. База 3901370ff3d9d94381b604830a45de185f2a0f7b; HEAD перед доработкой 42af2092db306bc87587249444e6694ae2d7ebc8. Обычное ревью сняло прежние замечания; остался только архитектурный A2 про смену epgShift вне LiveScreen.
- Подтверждена причина: Repository.airing создаёт поток с текущим settings.epgShift; переживающая экран подписка продолжала читать старый поток. Settings в Repository хранятся в SharedPreferences settings; общей реактивной settings-flow нет.
- PlayerSession.observeProgramme теперь получает SharedPreferences и фабрику EPG-потока. В scope сессии callbackFlow слушает только epgShift/сброс preferences, distinctUntilChanged отсекает прежний сдвиг, collectLatest отменяет старую подписку и заново вызывает Repository.airing через фабрику. Перед переключением состояние EPG очищается. Уже включённый таймер сохраняет свой зафиксированный deadline.
- LiveScreen передаёт applicationContext settings preferences и фабрику. settings.epgShift убран из ключей его LaunchedEffect: обновление принадлежит сессии и работает при закрытом экране. Repository/MainActivity/SettingsScreen и файлы соседних задач не менялись.
- При смене канала, close и release отменяется общий programmeJob; awaitClose снимает preference listener. Никаких новых зависимостей или общего settings-инфраструктурного слоя не добавлено.

## Регрессия
programmeObservationReopensSourceOnShiftChangeAfterScreenExit:
- Реальные SharedPreferences с тестовым отдельным именем, фабрика потока читает текущий epgShift, как Repository.airing.
- Экранный scope отменяется, затем shift меняется с 0 на 60. Проверены новый вызов фабрики, замена передачи и отмена старой подписки.
- Уже включённый deadline остаётся 4000ms; после явной замены новый таймер использует 8000ms и закрывает сессию по виртуальному времени.
- Посторонняя настройка preview не вызывает переподписку; после закрытия ноль listener и подписчиков.
- Два прежних programmeObservation-теста адаптированы к новому контракту и проверяют уход с экрана, смену канала, wrong-key guard, close/release.

## Проверки
Один bounded runner, deadline720, общий /tmp/fervotv-p0p3-host.lock. Команда:
```sh
bash tools/run-scoped-check.sh --kind host --deadline 720 --filter 'app.iptvplayer.core.player.PlayerSessionTest.programmeObservation*' -- bash /tmp/fervotv28-check.sh :core:compileDebugKotlin :app-tv:compileDebugKotlin :core:testDebugUnitTest --tests 'app.iptvplayer.core.player.PlayerSessionTest.programmeObservation*'
```

/tmp/fervotv28-check.sh: Gradle --offline --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain -I /tmp/fervo-robolectric-offline.init.gradle. JAVA_HOME=/home/divarion_d/.local/share/jdk-17, ANDROID_HOME=/home/divarion_d/Android/Sdk, GRADLE_USER_HOME=$PWD/.gradle/user-home, JAVA_TOOL_OPTIONS=-Duser.home=$PWD/.gradle/java-home. Init использует готовые Robolectric SDK из основного checkout build/robolectric-sdk. Лимиты Gradle1g/core256m, один fork не менялись.

- Runner HEAD `42af2092db306bc87587249444e6694ae2d7ebc8` + текущий diff исправления.
- Exit **0**, elapsed **152.852s**. Kotlin core/app-tv скомпилирован.
- JUnit: **3 PASS, 0 skip**, failures0, errors0; 3.885s.
- Методы: programmeObservationReopensSourceOnShiftChangeAfterScreenExit, programmeObservationSurvivesScreenExitAndEnablesNextProgrammeTimer, programmeObservationCancelsOnChannelChangeCloseAndRelease.
- JUnit: core/build/test-results/testDebugUnitTest/TEST-app.iptvplayer.core.player.PlayerSessionTest.xml.
- Evidence: .gradle/scoped-check/run-eo4cmlok/result.json, output.log.
- Cleanup: live_descendants=[], cleanup_errors=[]; exit получен, собственных Gradle/test/серверов/instrumentation нет.
- git diff --check PASS; после успешного целевого прогона дополнительных тестов нет.

## Пропущено по TASK.md
ExternalPlayerTest/прочие принятые таймерные методы не повторялись: код и их контракты в этом раунде не менялись, отдельной регрессии нет. Их прежние результаты остаются историческими в отчёте ниже. Полный suite, release gate, FFmpeg, эмуляторы, ADB, ожидание реальных таймеров, phone touch/forced-TV и physical TV не запускались. UI-навигация в настройки не заявляется как проверенная: регрессия проверяет lifecycle сессии, реальные preferences callbacks и перепривязку фабрики на host.

Новых блокеров для человека нет. Общие HUMAN.md/REPORT.md не менялись; унаследованный PlayerSettingsUiTest остаётся у эпики22, API25 не повторялся.

---

История предыдущего раунда сохранена без изменений:

# FERVOTV-28 — исправления обоих ревью

Результат: замечания A1/A2/P3 исправлены; compile core/app-tv Kotlin PASS; 11 core + 6 app host-тестов PASS, 0 skip. Это unit/Robolectric host-проверки, не phone/TV acceptance и не UI-прогон эпики22.

## Дифф и исправления
- Прочитаны REWORK.md обоих ревьюеров, TASK.md, git log и дифф epic/FERVOTV-22...HEAD. База: 3901370ff3d9d94381b604830a45de185f2a0f7b; HEAD до доработки: 87822a92906d9e4f3b0e2348c8987a39b9481ccb. Проверки ниже выполнены на этом HEAD + текущий diff исправлений.
- A1: LiveScreen передаёт поток Repository.airing в PlayerSession.observeProgramme. Подпиской владеет scope сессии, поэтому уход с экрана не останавливает обновление передачи в угловом плеере. Подписка заменяется при новой привязке и отменяется при смене канала, close/release; ошибки источника дают unknown EPG. Ранее включённый таймер сохраняет зафиксированный deadline.
- A1 regression: programmeObservationSurvivesScreenExitAndEnablesNextProgrammeTimer отменяет экранный scope, получает следующую передачу и проверяет её таймер с виртуальным временем. programmeObservationCancelsOnChannelChangeCloseAndRelease проверяет число живых подписчиков и отказ привязки чужого канала.
- A2 меню: внешний плеер перенесён из poster-only itemMenu в общий itemLines. Его вызывают меню постера, onMenu страницы фильма и itemMenu страницы сериала; обработчик externalItem общий и поведение запуска не менялось. Повторного пункта на постере нет.
- P3/A2 локализация: добавлен values-ru/player_actions.xml. Это прямое исправление по REWORK.md за пределами исходного списка двух resource-файлов; файлы соседних задач не менялись. newPlayerActionsUseRussianAndEnglishResources проверяет обе строки в ru/en через Android Resources.
- Общие HUMAN.md/REPORT.md в этом ходе не менялись. Старые host-lock блокировки FERVOTV-28 из истории ниже сняты текущим прогоном; новых человеческих блокеров нет. PlayerSettingsUiTest остаётся у эпики22, API25 и унаследованный UI не запускались, повторного назначения не запрашиваем.

## Ограниченные проверки
Все три запуска: tools/run-scoped-check.sh, host deadline720, общий /tmp/fervotv-p0p3-host.lock. Gradle --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain. Gradle 1g/core tests256m, app tests512m и один test fork сохранены; heap не повышался. JAVA_HOME=/home/divarion_d/.local/share/jdk-17, ANDROID_HOME=/home/divarion_d/Android/Sdk, GRADLE_USER_HOME=$PWD/.gradle/user-home, JAVA_TOOL_OPTIONS=-Duser.home=$PWD/.gradle/java-home. Init /tmp/fervo-robolectric-offline.init.gradle использует готовые SDK из основного checkout build/robolectric-sdk.

### run-xg112fos

Компиляция production PASS; PlayerSessionTest 11 PASS/0 skip. App-тесты не стартовали: ошибочная generic-форма RuntimeEnvironment.getApplication в новом тесте. Исправлена до следующего запуска.

```sh
bash tools/run-scoped-check.sh --kind host --deadline 720 --filter 'PlayerSessionTest.programme*|sleep*|closingTheSession*|reconfigureKeepsVod*;ExternalPlayerTest' -- bash /tmp/fervotv28-check.sh :core:compileDebugKotlin :app-tv:compileDebugKotlin :core:testDebugUnitTest --tests 'app.iptvplayer.core.player.PlayerSessionTest.programme*' --tests 'app.iptvplayer.core.player.PlayerSessionTest.sleep*' --tests 'app.iptvplayer.core.player.PlayerSessionTest.closingTheSession*' --tests 'app.iptvplayer.core.player.PlayerSessionTest.reconfigureKeepsVod*' :app-tv:testDebugUnitTest --tests app.iptvplayer.ExternalPlayerTest
```

Exit 1; elapsed 213.459s; HEAD `87822a92906d9e4f3b0e2348c8987a39b9481ccb` + diff. Cleanup live_descendants=[], cleanup_errors=[]. Evidence: `.gradle/scoped-check/run-xg112fos/result.json`, `output.log`. Runner завершён, exit получен.

### run-jhkt5oa1

После исправления app unit-test Kotlin compilation PASS. JUnit 0: offline runtime dependency collection-ktx-1.4.4.jar отсутствовала в cache; это не падение теста.

```sh
bash tools/run-scoped-check.sh --kind host --deadline 720 --filter app.iptvplayer.ExternalPlayerTest -- bash /tmp/fervotv28-check.sh :app-tv:testDebugUnitTest --tests app.iptvplayer.ExternalPlayerTest
```

Exit 1; elapsed 67.482s; HEAD `87822a92906d9e4f3b0e2348c8987a39b9481ccb` + diff. Cleanup live_descendants=[], cleanup_errors=[]. Evidence: `.gradle/scoped-check/run-jhkt5oa1/result.json`, `output.log`. Runner завершён, exit получен.

### run-_rwayy7p

Тот же ExternalPlayerTest с обычным доступом Gradle к репозиториям загрузил штатную зависимость: 6 PASS/0 skip, failures0/errors0. Core не повторялся.

```sh
bash tools/run-scoped-check.sh --kind host --deadline 720 --filter app.iptvplayer.ExternalPlayerTest -- bash /tmp/fervotv28-online-check.sh :app-tv:testDebugUnitTest --tests app.iptvplayer.ExternalPlayerTest
```

Exit 0; elapsed 43.933s; HEAD `87822a92906d9e4f3b0e2348c8987a39b9481ccb` + diff. Cleanup live_descendants=[], cleanup_errors=[]. Evidence: `.gradle/scoped-check/run-_rwayy7p/result.json`, `output.log`. Runner завершён, exit получен.

JUnit evidence:
- core/build/test-results/testDebugUnitTest/TEST-app.iptvplayer.core.player.PlayerSessionTest.xml — tests11, failures0, errors0, skipped0; 3.678s.
- app-tv/build/test-results/testDebugUnitTest/TEST-app.iptvplayer.ExternalPlayerTest.xml — tests6, failures0, errors0, skipped0.
- После PASS дополнительных тестов не запускалось. Собственных фоновых Gradle/test/серверов/ffmpeg/instrumentation нет.

## Не проверялось
Полный suite, release gate, FFmpeg, эмуляторы, ADB, ожидание реальных таймеров, phone touch, phone forced-TV и physical TV пропущены по TASK.md. UI-навигация не прогонялась: включение общего пункта подтверждено просмотром callers itemLines, не выдаётся за UI PASS. Standby TV не обещается; внешний плеер может игнорировать best-effort position.

---

История предыдущего назначения, сохранена без изменений:

# FERVOTV-28 — собственные проверки после уточнения арбитра

## Scope
Реализация уже опубликована: 780ac0f7f08affaf5287cc1f138034093ce56163, отчёт предыдущего хода: 784de608baa5ac2b56778b71781e94e84baea5cb. В этом ходе production-код не менялся.

PlayerSettingsUiTest.displayAndAudioOutputControlsKeepSafeDefaults — унаследованный остаток W3/FERVOTV-22. Его единственный UI-прогон после подготовки cache принадлежит агенту эпики22. API25 уже 1 PASS/0 skip по сообщению арбитра; в этом ходе не запускался и заново не подтверждался. Нового запроса этого назначения нет. Общий HUMAN.md в этом ходе не менялся; очистка унаследованного пункта в W4 принадлежит FERVOTV-27.

## Собственный прогон
После явного сообщения «Продолжай только свою задачу/проверки» выполнена одна новая попытка собственных обязательных проверок. Предыдущий lock-timeout сохранён в REPORT.md и .gradle/scoped-check/run-pxaf5iup; автоматических повторов внутри нового назначения нет.

Команда:
```sh
bash tools/run-scoped-check.sh --kind host --deadline 720 --filter 'PlayerSessionTest.programmeTimer*|sleep*|closingTheSession*|reconfigureKeepsVod*;ExternalPlayerTest' -- bash /tmp/fervotv28-check.sh :core:compileDebugKotlin :app-tv:compileDebugKotlin :core:testDebugUnitTest --tests 'app.iptvplayer.core.player.PlayerSessionTest.programmeTimer*' --tests 'app.iptvplayer.core.player.PlayerSessionTest.sleep*' --tests 'app.iptvplayer.core.player.PlayerSessionTest.closingTheSession*' --tests 'app.iptvplayer.core.player.PlayerSessionTest.reconfigureKeepsVod*' :app-tv:testDebugUnitTest --tests 'app.iptvplayer.ExternalPlayerTest'
```

Runner: общий `/tmp/fervotv-p0p3-host.lock`, дедлайн 720s. Обёртка `/tmp/fervotv28-check.sh`: `GRADLE_USER_HOME=$PWD/.gradle/user-home`, `JAVA_TOOL_OPTIONS=-Duser.home=$PWD/.gradle/java-home`, `JAVA_HOME=/home/divarion_d/.local/share/jdk-17`, `ANDROID_HOME=/home/divarion_d/Android/Sdk`; Gradle `--offline --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain -I /tmp/fervo-robolectric-offline.init.gradle`. Init использует готовые Robolectric SDK из основного checkout `build/robolectric-sdk`. Лимиты Gradle 1g/core 256m и один test fork сохранены. Нужный concurrent-futures-1.1.0.jar есть в локальном cache этой задачи; отдельный UI-прогон эпики22 этим не заменяется.

Результат:
- HEAD: `784de608baa5ac2b56778b71781e94e84baea5cb`.
- Exit code: **124**, elapsed: **30.077s**.
- Общий host-lock не получен за штатные 30s. `output.log` пуст: **Gradle НЕ запускался**.
- Фактически выполнено JUnit: **0**, JUnit skip: **0**; JUnit XML не создан. Запланированы 9 core-методов и 5 ExternalPlayerTest, все остаются BLOCKED до исполнения.
- Compile core/app-tv Kotlin: **BLOCKED**, не PASS и не падение компиляции.
- Evidence: `.gradle/scoped-check/run-b3mydkwv/result.json`, `.gradle/scoped-check/run-b3mydkwv/output.log`.
- Cleanup: `live_descendants=[]`, `cleanup_errors=[]`. Runner завершён, exit получен, собственных Gradle/test/серверов/instrumentation нет.
- После timeout новых проверок не запускалось.

## Остаток FERVOTV-28
Только собственные compile/filter-проверки выше требуют доступного общего host-lock и нового назначения после двух зафиксированных lock-timeout. Это отдельный технический блокер FERVOTV-28, не дубликат UI-остатка эпики22. Нового запроса PlayerSettingsUiTest/API25 нет.

Полный suite, release gate, FFmpeg, эмуляторы, ADB, ожидание реальных таймеров и hardware acceptance пропущены по TASK.md. Host PASS, phone touch, phone forced-TV и physical TV PASS не заявлены.
