# FERVOTV-22 — ограниченная доработка финального ревью

> Текущий результат: main интегрирован обычным merge-коммитом `3829cde8e2527e637f7ffe0f43e6a41002ceea76`. Все13 служебных файлов сохранены побайтно и сняты с Git-учёта. Host5/5 PASS и device11 PASS/5 FAIL сохранены отдельно; P3 остаётся частично. Ниже сохранена история предыдущих остановок.

База: `9afc21dff4de93e2b795252507b8987c5c863483`. Актуальный main подтверждён fetch: `2877df1fecfed4900bc6f60c1e8fa62885f91455`; ветка и корневой worktree не переключались. Сначала сохранён коммит доработки; последующая разрешённая интеграция main остановлена на новых конфликтах, результат ниже.

## Подготовленные изменения

- SettingsScreen.kt: в трёх конфликтующих участках совмещены main lastGroupName/initialFocus и сохранённый эпикой groupScroll. Другие F30 Settings/More и Play/OK контракты не менялись. Подготовлено содержимое разрешения; Git merge и обновление merge-base не выполнялись.
- CornerPlayerUiTest.kt: постоянная регрессия использует настоящие VideoWindow/NowPlaying: два входа/выхода из PiP-ветки, восстановление исходного TextureView, сохранение одного play, отсутствие stop и невозможность вернуть уже уничтоженную исходную поверхность. Это host lifecycle, не OS PiP PASS.
- PLR-026/027: отражены объединённые backup/radio, сохранены ID, структура и частичный статус P3. Evidence прежних host/device проверок отделены от непринятых ручных gates.
- HUMAN.md: полный исходный текст открытых пунктов сохранён; добавлены FERVOTV-40/41 after-FERVOTV-22, прежний finalize x2 помечен исторически разрешённым. Ручные gates, FAIL/BLOCKED и evidence сохранены; human-done не вызывался.

## Причина и исправление общего lifecycle

Общий attach/detach живёт в `core/src/main/java/app/iptvplayer/core/player/Playback.kt`. Все callers просмотрены: LiveParts, PlayerScreen, VodPlayer, HomeScreen, NowPlaying и SubtitleOverlay. PlayerSession хранит только последний video View; снятие PiP обнуляет его, пока исходный View остаётся в композиции. Подтверждённая исходная диагностика: `.gradle/scoped-check/run-rcltzuco/TEST-app.iptvplayer.CornerPlayerUiTest.xml`, один FAIL, ожидался исходный TextureView, получен null.

Арбитр явно разрешил минимальную правку Playback.kt и обычную интеграцию main в epic/FERVOTV-22. PlayerSession теперь хранит только ещё не освобождённые callers видеоповерхности: новый View получает картинку, release удаляет любой View из списка, а снятие активного PiP возвращает последний оставшийся View или null. Повторный attach того же View не дублирует запись. Play/stop/session и обработка ошибок не менялись; callers, NowPlaying и subtitle lifecycle не изменялись. Единственный назначенный bounded scoped CornerPlayerUiTest пока не запускался; он будет выполнен после интеграции main.

## Проверки и остатки

- `git diff --check`: PASS; в изменённых разрешённых файлах нет конфликт-маркеров; проверено сохранение полного исходного текста всех committed пунктов HUMAN.
- Host-прогон и транзитивная компиляция: NOT RUN до интеграции main; retry не выполнялся.
- Полный suite, SAF/OS PiP phone, F30 Design/Player, замеры, стенд, hardware и повторная сверка Projects пропущены.
- Подготовленные изменения сохраняются отдельным непустым коммитом перед разрешённой интеграцией main в эпическую ветку. После интеграции — один scoped host-прогон и отчётный коммит/push только epic/FERVOTV-22. Финализация, final-review, merge эпики в master/main, deploy, общий GO и human-done не назначены.

## Фактический результат интеграции — BLOCKED

Подготовленные изменения сохранены непустым коммитом `88fbc2d704c82a4e51b78f1c147892ba71561869` (`fix(player): restore live source surface after PiP`). Он включает общий video attach/detach, постоянную регрессию, совмещение initialFocus/lastGroupName/groupScroll, спецификацию, полный HUMAN и исходный отчёт. `git show --format= --check HEAD` PASS.

После чистого pre-merge status выполнен ровно один `git merge --no-ff --no-commit main` в worktree epic/FERVOTV-22, main `2877df1fecfed4900bc6f60c1e8fa62885f91455`. Git выявил 13 новых rename/delete или modify/delete конфликтов отчётных файлов: main удаляет старые служебные пути, а эпика переносит/дополняет их. Это за пределами трёх согласованных SettingsScreen участков. По явному условию арбитра интеграция остановлена без разрешения любых конфликтов, abort/reset/stash и без пробного повторного merge.

Неразрешённые пути:

- `.task-conveyor/deploy-merged-tickets`
- `.task-conveyor/task/F12-ATOMIC-CREATE.md`
- `.task-conveyor/task/F17-FRAME-ANALYSIS.md`
- `.task-conveyor/task/F17-HUMAN-HISTORY.md`
- `.task-conveyor/task/F19-CHECK.md`
- `.task-conveyor/task/F20-CHECK.md`
- `.task-conveyor/task/F20-PHONE-CHECK.md`
- `.task-conveyor/task/F20-PHONE-RESULTS.jsonl`
- `.task-conveyor/task/F21-CHECK.md`
- `.task-conveyor/task/F21-INHERITED-HUMAN.md`
- `.task-conveyor/task/F31-CHECK.md`
- `.task-conveyor/task/HUMAN-ARCHIVE.md`
- `.task-conveyor/task/REPORT.md`
- `app-tv/src/main/java/app/iptvplayer/ui/SettingsScreen.kt`

Требуется решение арбитра о сохранении перенесённых файлов в Git против удаления их из main; исходные файлы и отчёты оставлены на месте. SettingsScreen имеет два оставшихся текстовых конфликта (вызов списка и сигнатура); подготовленный в 88fbc2d вариант с initialFocus/lastGroupName/groupScroll сохранён в истории и не заменён выбором одной стороны.

Проверки: единственный назначенный CornerPlayerUiTest НЕ ЗАПУСКАЛСЯ (NOT RUN), как и его транзитивная компиляция; тестовая попытка не израсходована. Рабочий `git diff --check` exit2: оставлены шесть ожидаемых конфликт-маркеров в SettingsScreen.kt, отсутствие конфликт-маркеров не подтверждено. Это остановленный merge, не FAIL регрессии и не PASS. Код не публикуется как проверенный.

FERVOTV-40/41 after-FERVOTV-22, F30 FAIL/BLOCKED/лимит и все ручные gates сохранены. Эпика В main/master не вливалась, финализация/повторная приёмка волн/final-review/deploy/human-done не запускались. После остановленного merge обновления этого отчёта и результата в PLR-026 остаются в рабочем дереве: частичный commit во время unresolved merge не выполняется.

Публикация: обычный `git push origin HEAD:refs/heads/epic/FERVOTV-22` PASS (9afc21d → 88fbc2d), без force. Последующая read-only `git ls-remote --heads origin refs/heads/epic/FERVOTV-22` подтвердила `88fbc2d704c82a4e51b78f1c147892ba71561869`. Отправлен только сохранённый pre-merge коммит; unresolved merge и локальное дополнение отчёта/спецификации не отправлены. Рабочее дерево не чистое: merge остановлен, 14 unmerged paths.

## Назначенный host-прогон по прямому разрешению пользователя — PASS

После явного «Проганяй тест как нужно я разрешаю» выполнен ровно один оставшийся bounded scoped host-прогон. Для компиляции разрешены только два оставшихся известных текстовых конфликта SettingsScreen.kt: выбран ранее согласованный и закоммиченный вариант с initialFocus, lastGroupName и поднятым groupScroll. Побайтовое равенство SettingsScreen сохранённому 88fbc2d проверено, executable bit восстановлен к исходному 100644, файл отмечен resolved. Остальные 13 служебных конфликтов не разрешались; каждый файл существует и побайтно совпадает с версией 88fbc2d (см. preserved-artifacts.json). Слияние не завершалось, индекс содержит обычные автоматически объединённые изменения main и 13 unmerged entries.

Команда:

```bash
tools/run-scoped-check.sh --kind host --deadline 720 \
  --filter app.iptvplayer.CornerPlayerUiTest -- \
  /tmp/fervotv25-check.sh :app-tv:testDebugUnitTest \
  --tests app.iptvplayer.CornerPlayerUiTest --rerun
```

Launcher сохраняет локальные .gradle/user-home и .gradle/java-home, JDK17, offline Robolectric SDK, --no-daemon, worker1 и Kotlin in-process. Штатные лимиты: Gradle heap1g, app test heap512m/fork1; wrapper, init и runner не менялись. Host-lock получен штатным runner, чужие процессы/lock не изменялись. Повторов и дополнительных test tasks не было.

Результат `run-m4vm9scl`: **exit0 / 324.617s / deadline720s**, JUnit **5 tests / 5 PASS / 0 failure / 0 error / 0 skipped**, JUnit time28.292s. `core:kspDebugKotlin`, `core:compileDebugKotlin`, `app-tv:compileDebugKotlin` и `app-tv:compileDebugUnitTestKotlin` прошли транзитивно в том же вызове. Ранее падающая временная диагностика на 9afc21d остаётся историческим FAIL, не переписана.

Пройденные методы:

- pipReturnRestoresExistingTextureViewWithoutRestartOrStaleOwner: два входа/выхода через реальные VideoWindow/NowPlaying, возврат того же TextureView, сохранение одного play и отсутствие stop; удалённый исходный View не возвращается после последующего снятия PiP.
- cornerMovesResizesAndKeepsOneSessionUntilStop.
- audioOnlyDetachesSurfaceAndPipKeepsSession.
- cornerSettingsPersistAndInvalidValuesUseDefaults.
- settingsControlsCycleSizesAndCorners.

Evidence: [JUnit](F22-rework-evidence/corner-junit.xml), [runner result](F22-rework-evidence/corner-result.json), [summary](F22-rework-evidence/corner-summary.json), [контекст проверенного worktree](F22-rework-evidence/corner-context.json), [сохранность 13 файлов](F22-rework-evidence/preserved-artifacts.json). Исходный runner log и копия JUnit: `.gradle/scoped-check/run-m4vm9scl/`. SHA256 всех пяти записанных source/test файлов не изменились во время прогона. Это проверка фактического рабочего дерева с автоматически объединёнными production-изменениями main и разрешённым SettingsScreen, а не утверждение о завершённом merge-коммите.

Cleanup **live_descendants=[] / cleanup_errors=[]**, runner/Gradle завершены. `git diff --check` и `git diff --cached --check` PASS; в изменённых Kotlin нет конфликт-маркеров. Однако Git merge всё ещё BLOCKED: 13 unmerged служебных путей, рабочее дерево НЕ чистое. Следующий шаг — решение о судьбе этих артефактов и завершение разрешённой интеграции, а не повтор CornerPlayerUiTest.

Host-приёмка передачи видеоповерхности закрыта данным узким результатом; OS PiP/reopen/SAF, F30 FAIL/BLOCKED/лимит, прослушивание и hardware/manual gates остаются открытыми. Полный suite, F30 Design/Player, phone/device, стенд, замеры, Projects и эмуляторы не запускались. PLR-026 и P3 остаются частичными. Merge эпики в master/main, accept-wave, final-review, finalize, deploy и human-done не запускались.

Нового коммита/push нет: незавершённый merge содержит 13 конфликтов, частичный коммит не выполняется. Опубликованная ветка по-прежнему указывает на `88fbc2d704c82a4e51b78f1c147892ba71561869`; новые отчёт/spec/evidence остаются локально до разрешения конфликтов. Пустых коммитов и правок ради коммита нет.

## Дополнительное разрешение: устройство

По запросу пользователя собраны актуальные isolated APK и выполнены16 реальных device-методов:11 PASS/5 FAIL/skip0. Phone4/7, phone-forced-TV7/7, системные SAF/PiP0/2. Установка сначала была BLOCKED до instrumentation из-за debug-подписи; устранена переподписанием тем же существующим ключом без удаления данных. Подробные результаты, ошибки, отдельный учёт setup attempts и cleanup — [F22-DEVICE-CHECK](F22-DEVICE-CHECK.md). Последний OS PiP timeout не повторялся. Host5/5, OS/device FAIL и незавершённый merge — отдельные статусы; общего GO нет.

## Решение арбитра по служебным конфликтам — интеграция завершена

Арбитр подтвердил намеренное снятие operational/task state с учёта в main (34c221d, bb37d06). Принято удаление из индекса **ровно13 ранее unmerged путей**, без удаления локальных файлов: `git rm --cached -- <точный список13>`. Дополнительные .task-conveyor файлы с учёта не снимались, ignored evidence не добавлялись принудительно. Operational `.task-conveyor/deploy-merged-tickets` теперь не отслеживается Git.

SHA256 каждого из13 файлов вычислен до операции и после, значения полностью совпали; повторная проверка после merge также сохранена. `git ls-files -u` пуст. [Список и SHA256 до/после](F22-rework-evidence/merge-artifact-preservation.json). Прежние ignored F22 host/device evidence и отчёты сохранены локально; HUMAN, полный текст открытых пунктов, результаты FAIL/BLOCKED и FERVOTV-40/41 after-FERVOTV-22 не удалялись и не закрывались.

Обычный merge-коммит `3829cde8e2527e637f7ffe0f43e6a41002ceea76` имеет родителей `88fbc2d704c82a4e51b78f1c147892ba71561869` и `2877df1fecfed4900bc6f60c1e8fa62885f91455`. `git merge-base --is-ancestor main HEAD` PASS, MERGE_HEAD после commit отсутствует. Объединённые production и SettingsScreen сохранены: SHA256 всех264 source/test/schema файлов совпали со снимком перед разрешением служебных конфликтов. Существующий main в корневом worktree не переключался и не изменялся.

Проверки `git diff --check` и `git diff --cached --check` PASS; конфликт-маркеров в production нет. Оба коммита — merge и последующий отчётный — допускаются только с непустым staged diff. Никаких reset/abort/force/stash и новых production-правок.

CornerPlayerUiTest не повторялся: прежний run-m4vm9scl остаётся5/5 PASS, неизменность source проверена SHA256. Device run остаётся11 PASS/5 FAIL; OS PiP/SAF, три phone-остатка, F30 лимит/FAIL и все ручные gates открыты. Полный suite, hardware, Projects и прочие проверки повторно не назначались.

После этой записи сохраняется отдельный непустой отчётный коммит с накопленными HUMAN/spec результатами и выполняется обычный push только epic/FERVOTV-22. Фактические commit/upstream/tracked-status после push записываются локально в [merge-completion.json](F22-rework-evidence/merge-completion.json); ignored operational artifacts не возвращаются в Git. Отчёт не является final-review или общим GO: следующий финальный review назначает арбитр. Accept-wave/finalize/final-review/merge В master/deploy/human-done не запускались.

## Исправление двух замечаний повторного финального ревью — 01.12.2026

По прямому запросу владельца «исправь» исправлены A1 (субтитры после PiP) и A2 (пауза при смене display mode). База — `719aae620f0f7a969221f26031642b34dee8e509`; коммит, push и операции конвейера не назначались.

- PlayerSession хранит живые SubtitleView тем же способом, что video View: повторное прикрепление не дублирует запись, освобождение фонового экрана удаляет его из списка, снятие PiP возвращает последний живой overlay либо null. Все UI callers используют общий SubtitleOverlay; менять их не потребовалось. В ExoEngine.setSubtitleView восстановленному overlay сразу передаются currentCues.
- ExoEngine.attachDisplay пропускает idle-плеер: поверхность может прикрепиться до play, а режим должен применяться после prepare/play, когда можно поставить заданную паузу. Существующие user pause/detach/stop/release сохраняются. Новая DisplayPolicyTest проверяет первый запуск и reconfigure в играющем/приостановленном состоянии на API25 и API34.
- CornerPlayerUiTest расширен проверкой идентичности реальных subtitle overlays через VideoWindow/NowPlaying: два входа/выхода из PiP-ветки, один play, отсутствие stop, удалённый исходный экран не восстанавливается. PlayerSessionTest дополнительно проверяет повторный attach, освобождение фонового владельца и явное обнуление.
- В 17 старых точных ожиданиях PlayerSessionTest учтён существовавший до этой доработки `view null` перед `play`. Сравнения не ослаблялись и вызовы не фильтровались. Исходная реализация из `git show 719aae6:core/src/main/java/app/iptvplayer/core/player/Playback.kt` воспроизводится временным BaselinePlayerSession; отдельный BaselineSessionCallTest подтвердил ту же последовательность вызовов. Эта временная диагностика не включается в исходники проекта.

Первый ограниченный прогон `run-evo_9nht`: exit1/241.526s, DisplayPolicyTest **4 PASS/0 skip**; PlayerSessionTest **19 PASS/17 FAIL/0 skip**, все 17 FAIL — отсутствовавший `view null` в старых ожидаемых списках. До обновления ожиданий сохранены `.gradle/scoped-check/run-evo_9nht/TEST-DisplayPolicyTest.xml` и `TEST-PlayerSessionTest-before-expectations.xml`. Cleanup: live_descendants=[], cleanup_errors=[]. UI-задача в этом прогоне не стартовала из-за core FAIL; эти результаты не обозначаются общим PASS.

После обновления точных ожиданий назначен один дополнительный bounded scoped run: PlayerSessionTest, временный BaselineSessionCallTest и ранее не стартовавший один метод CornerPlayerUiTest. Повторять принятые четыре display-проверки оснований нет: production и DisplayPolicyTest после первого прогона не менялись. Итог этого прогона приведён ниже.

Полный suite, остальные UI-тесты, сборка APK, device/SAF/OS PiP, physical TV, акустика и стенд не запускались. PLR-023/026 синхронизированы; P3 остаётся частично, прежние FERVOTV-40/41 и F30 FAIL/BLOCKED не закрывались. Это исправление двух замечаний, а не аппаратная приёмка и не новый запуск конвейерного ревью.

### Итог ограниченной проверки — PASS

`run-v7bns19b`: **exit0 / 397.307s / deadline720s**. PlayerSessionTest **36 PASS**, временный BaselineSessionCallTest **1 PASS**, CornerPlayerUiTest.pipReturnRestoresExistingTextureViewWithoutRestartOrStaleOwner **1 PASS**; failures/errors/skipped — **0**. Вместе с принятыми четырьмя display-результатами первого прогона: **41 постоянная профильная проверка PASS и одна временная baseline-диагностика PASS**. Это результаты рабочего дерева поверх 719aae6, не нового коммита.

Команда второго прогона:

```bash
tools/run-scoped-check.sh --kind host --deadline 720 \
  --filter 'PlayerSessionTest + baseline call + CornerPlayerUiTest PiP' -- \
  /tmp/fervotv25-check.sh -I /tmp/f22-baseline-check.init.gradle \
  :core:testDebugUnitTest --tests app.iptvplayer.core.player.PlayerSessionTest \
  --tests app.iptvplayer.core.player.BaselineSessionCallTest \
  :app-tv:testDebugUnitTest \
  --tests app.iptvplayer.CornerPlayerUiTest.pipReturnRestoresExistingTextureViewWithoutRestartOrStaleOwner
```

Компиляция core/app-tv и изменённых unit-тестов прошла в этих двух вызовах. В `.gradle/scoped-check/run-v7bns19b/` сохранены `output.log`, `result.json`, три JUnit XML и исходники временной baseline-диагностики. Четыре display-результата — `.gradle/scoped-check/run-evo_9nht/TEST-DisplayPolicyTest.xml`. Оба runner завершились: live_descendants=[], cleanup_errors=[]. После тестов менялись только отчётные документы. `git diff --check` PASS.

Оба замечания повторного финального ревью исправлены и подтверждены профильными host-проверками. Рецепт приёмки через браузер/мессенджер неприменим к Android UI. Системные SAF/OS PiP/F30 и аппаратные остатки остаются открытыми; статус P3 не повышается. Коммит, push, merge в main и запуск конвейерного ревью не выполнялись.

## Документальная доработка A2 финального ревью ae9d6f5 — 01.12.2026

Назначение владельца ограничено PLR-011, PLR-028 в docs/spec/15-player.md и этим отчётом. База: `ae9d6f53ade0ca22936a188d9b11b5b104e6f8c5`, ветка `epic/FERVOTV-22`, upstream `origin/epic/FERVOTV-22`. Исторические A1/A2 в предыдущих разделах относятся к прежним раундам; текущее A1 финального ревью остаётся BLOCK.

- PLR-011 сверено с PlayerTools (пункт меню после выбора файла, диалог имени/смещения, кнопки −500/+500 мс и сброс), PlayerSession.setSubtitleOffset и ExoEngine.setSubtitleOffset/sendSubtitleOffset. Убрано ошибочное описание ◀▶ по 100 мс; описан существующий runtime-путь без prepare/play/seek. Прочитаны runtimeOffset-тесты SubtitlePickerUiTest и существующий SubtitleOffsetTest. Прежний F29-CHECK подтверждает реальные SRT/WebVTT cue через runtime API на phone/phone-forced-TV при ±2000/0 мс; это не device-проверка кнопок ±500 мс, системного SAF или физического TV-пульта.
- PLR-028 сверено с LiveScreen.observeProgramme, Repository.airing и PlayerSession.observeProgramme/setSleepAtProgrammeEnd, а также условием доступности/вызовом пункта в PlayerTools. Описаны актуальность EPG, жизнь подписки после ухода с экрана, реакция на epgShift, фиксированный дедлайн и отмена при смене канала. Прочитаны programmeObservation/programmeTimer-тесты PlayerSessionTest; прежние 11 core PASS в F28-CHECK и 36 PlayerSessionTest PASS в run-v7bns19b выше остаются host evidence, не новым результатом и не сквозной приёмкой реального EPG через UI.
- ID и структура требований сохранены; оба статуса и P3 остаются «частично». Явно сохранены остатки: системный SAF/read grant/reopen (FERVOTV-40), OS PiP (FERVOTV-41), USB, физический TV/пульт, standby и сквозной таймер реальной передачи. Все прежние hardware/manual gates остаются открытыми.
- **A1 BLOCK:** последние выполненные PlayerFocusUiTest — 3 FAIL (Play отсутствует), DesignInteractionUiTest — 2 TV focus FAIL. Лимит F30 не расширен; новый цикл диагностики и новые прогоны без решения владельца не назначены. Чистого вердикта готовности к мержу нет.

Обязательные проверки этого назначения: статическая сверка обоих требований с перечисленными call sites, tests и существующим evidence выполнена; `git diff --check` выполнен без ошибок. Новых runtime PASS не заявляется. Production/tests не менялись. HUMAN.md уже имел незакоммиченные изменения при старте; его полный текст/evidence сохранён без правок и исключён из docs-коммита.

Пропущены любые сборки, тесты, device/full suite и GitHub Projects. Разрешены только обычный непустой docs-коммит этих двух файлов и push в epic/FERVOTV-22 с проверкой HEAD/upstream; accept-wave/finalize/final-review/merge/deploy/human-done не запускались и этим назначением не разрешены.

## Новое решение владельца: реальная phone forced-TV приёмка — 01.12.2026

Прежний запрет новых device-прогонов и лимит F30 отменены владельцем в части необходимой проверки управления. Выполнена матрица F29/F30 → реальные instrumentation методы → assertions/остатки; [полный отчёт и evidence](F22-REMOTE-CHECK.md). TECNO CH6i, Android13/API33, phone forced-TV, программные D-pad Up/Down/Left/Right, Center/Enter и Back; без touch/RequestFocus/подмены playback/state/paused. Это не физический TV/аппаратный пульт.

Последние14 методов: **13 PASS / 1 FAIL / 0 skip**. Полная история30 выполненных вызовов:13 PASS/17 FAIL/0 skip, плюс1 installation setup error с0 тестов; все исходные результаты сохранены. PASS покрывают основные экраны/категории/поиск/Guide/Home/Series/Movies, Settings/More и фокус/видимость после прокрутки, реальный VOD Play/Pause/menu/Back, субтитры ±500/reset, EPG→меню→90s остановка, radio/video corner→fullscreen→Back→Stop. Исправлены два воспроизводимых shared NowPlaying focus-дефекта с native red→green. Сборки isolated APK ограничены и последовательны с device; данные установленного пользовательского приложения не удалялись, `.uitest` обновлён install-r с совместимым сертификатом. Setup, таймауты, cleanup, screenshots/semantics, logs и нормализованный native JUnit приведены по вызовам; исходный raw сохранён локально.

PLR-011/028 сверены с реальными call sites и новым device evidence; сохранены ID/частичный статус. PLR-026/027 и UI-005 дополнены по затронутым общим callers и реальным маршрутам. Остатки явно перечислены: реальный провайдер EPG/standby, USB/SAF grant/reopen, OS PiP return, неподтверждённые corner геометрии, hardware/акустика/кадры. Отсутствие телевизора не блокирует подтверждённое управление на телефоне.

**A1 / CI BLOCK остаётся:** прежние PlayerFocusUiTest3 FAIL и DesignInteractionUiTest2 TV focus FAIL не стираются и не закрыты phone PASS; требуется отдельное решение/разбор host CI. OS PiP return — новый отдельный FAIL без повторения того же timeout, FERVOTV-41 открыт; системный SAF не повторялся без новой причины, FERVOTV-40 открыт. HUMAN.md с полным прежним evidence не изменён и не включён в коммиты. Остаток передан арбитру этим отчётом; clean/GO нет. Финальное ревью/accept-wave/finalize/merge/deploy/human-done/Projects не запускались.

`git diff --check` выполнен. Полный suite, физический TV, аппаратный пульт, акустическая и кадровая приёмка не проводились; P3 остаётся частично.

Вердикт текущего назначения: **НУЖНЫ ДОРАБОТКИ** — A1/CI BLOCK и системные остатки сохранены.

## Текущее назначение A1 host CI после phone acceptance 8114db9

Владелец прямо разрешил необходимые проверки/фиксы управления и отдельно назначил host A1 без повторного согласования лимита F30. Первый bounded baseline двух классов на **8114db9**: run-h035348e, exit1/114.608s/deadline720, **9 методов: 4 PASS/5 FAIL/skip0**. Это новый результат, исторические 3+2 сохранены отдельно. Затем выполнены только затронутые регрессии: одна compilation error rule visibility (0 тестов, исправлена), Player3+DesignTV2 — 3 PASS/2 FAIL, More+Player3 — 3 PASS/1 FAIL; все cleanup live_descendants=[]/cleanup_errors=[], timeout нет.

Исправлены только host harness/маршрут: клавиатурный ввод до Activity с восстановлением прежнего input mode, faithful fake engine.play() вместо paused idle default, естественный Left→Home rail→Down до More→Right возврат Favorites. Assertions исходных focus/viewport/targets/overlap/меню/Back/zero seeks/close сохранены, добавлены начальный playing и pause после реального OK; focus/state команды из test body не добавлялись. Предположение о mainClock не подтвердилось и эксперимент откатан, дальнейших повторов без новой причины нет. Production/androidTest не менялись: phone suite, сборки/установки APK не нужны и не повторялись.

Последние относящиеся результаты: **Design6 PASS; Player2 PASS/1 TV focus FAIL**, всего **8 PASS/1 FAIL/0 skip**, объединение адресных этапов. Текущий A1 **технически BLOCKED**: Play существует после OK, фокус на Back10s, после Down не возвращается; причина harness/app не доказана. Phone acceptance остаётся отдельно13 PASS/1 system PiP FAIL, не новым результатом этого цикла. [Полная матрица, фактические команды/время, JUnit, screenshots/semantics/lifecycle/input mode, отвергнутая гипотеза и остаток арбитру](F22-A1-CHECK.md).

Спецификация UI-005/PLR-029 дополнена текущими host результатами без повышения статусов, P3 частично. HUMAN.md сохранён полным: только прежняя добавленная строка решения владельца дополнена новым разрешением из переписки; история не очищена, human-done не вызывался. F40/F41 и hardware/manual/акустические/кадровые остатки открыты. Отсутствие телевизора не блокирует подтверждённое phone remote управление. Остальной host/full phone suite/Projects и действия accept-wave/finalize/final-review/merge/main/deploy пропущены.

`git diff --check` PASS. Вердикт: **НУЖНЫ ДОРАБОТКИ**, A1 один текущий host TV focus FAIL; чистый GO не заявляется.
