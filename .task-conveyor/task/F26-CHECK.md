# FERVOTV-26: A2 — исправлен Toast, host UI принят

Проверен pre-commit HEAD `274446a584fe2af1fa82d0129da8310c1484ea7a` + финальный diff: `PlayerTools.kt` явно запускает coroutine экспорта с `Dispatchers.Main.immediate`; `LogExportUiTest` обрабатывает очередь Main Looper при ожидании ShadowToast. Код после успешного прогона не менялся.

## Исправление и приёмка

- Общий PlayerTools используется в live, NowPlaying и VOD. В coroutine выбран явный Main dispatcher, чтобы показ результата после IO всегда выполнялся с UI Looper. Запись файла остаётся на Dispatchers.IO, lifecycle scope сохраняется.
- A2/P2: **LogExportUiTest 3 PASS / 0 failure/error/skip**. Подтверждены ACTION_CREATE_DOCUMENT/MIME/имя файла, сохранение и truncation выбранного content URI, отсутствие sentinel-секретов (URL, заголовки, JSON), crash stack, сообщения успеха/реального отказа provider.openFile, тихая отмена с повторным открытием picker, неизменные позиция/playCalls/interruptions.
- В host harness ожидание опрашивало ShadowToast без обработки Main Looper. После исправления dispatcher первый прогон получил 2 ComposeTimeoutException по 5-секундному assertion (не runner deadline); Main queue теперь явно обрабатывается через shadowOf(Looper.getMainLooper()).idle(). Assertions и 5-секундный лимит сохранены.
- Маскировщик/core-контракт не менялись; P0/A0 остаётся подтверждён прежним новым core7/7 из run-f5sw4egh на HEAD2630923. Принятые core-тесты не повторялись по TASK → Пропустить.

## Проверки / evidence

Один preflight `flock -w 600 /tmp/fervotv-p0p3-host.lock true`: exit0,elapsed45.197s,lock отпущен перед runner. Evidence: `.gradle/scoped-check/f26-toast-preflight-by_e6loo/result.json`. Чужие lock/PID не трогались.

Окружение: JAVA_HOME=/home/divarion_d/.local/share/jdk-17; ANDROID_HOME=/home/divarion_d/Android/Sdk; GRADLE_USER_HOME=/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER-RECOVERY/legacy-live-20261129T131439Z/gradle-user-home. Init/cache и heaps неизменны: Gradle1g/core256m/UI512m,worker1/fork1/no-daemon/Kotlin in-process. Deadline720 на каждый runner.

Промежуточный прогон после production fix, до обработки Main Looper в harness: 3 tests, 1 PASS/2 FAIL/0 skip. Ошибок Toast NPE уже нет; тесты остановились на ожидании результата. Kotlin app-tv скомпилирован, core UP-TO-DATE.
exit=1;elapsed=165.903s;head=274446a584fe2af1fa82d0129da8310c1484ea7a;live_descendants=[];cleanup_errors=[]
Evidence: `/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER-TASKS/FERVOTV-26/.gradle/scoped-check/run-elg29fm1` — output.log,result.json,JUnit snapshot `TEST-app.iptvplayer.LogExportUiTest.xml`.
```bash
tools/run-scoped-check.sh --kind host --deadline 720 --filter app.iptvplayer.LogExportUiTest -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain -I /tmp/fervo-robolectric-offline.init.gradle -I /tmp/fervotv-legacy-limits.init.gradle :app-tv:testDebugUnitTest --rerun --tests app.iptvplayer.LogExportUiTest
```

Финальный прогон после исправления harness: 3 tests, 3 PASS/0 failure/error/skip. UI test Kotlin compiled; app-tv/core production Kotlin UP-TO-DATE после успешной компиляции первого прогона.
exit=0;elapsed=93.76s;head=274446a584fe2af1fa82d0129da8310c1484ea7a;live_descendants=[];cleanup_errors=[]
Evidence: `/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER-TASKS/FERVOTV-26/.gradle/scoped-check/run-zr_f7bjk` — output.log,result.json,JUnit snapshot `TEST-app.iptvplayer.LogExportUiTest.xml`.
```bash
tools/run-scoped-check.sh --kind host --deadline 720 --filter app.iptvplayer.LogExportUiTest -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain -I /tmp/fervo-robolectric-offline.init.gradle -I /tmp/fervotv-legacy-limits.init.gradle :app-tv:testDebugUnitTest --rerun --tests app.iptvplayer.LogExportUiTest
```

Оба runner завершены; живых потомков/cleanup errors нет. Повторный прогон вызван изменением harness после test assertion failure, не OOM/137/runner timeout; heap/deadline не повышались.

HUMAN по Toast закрыт и очищен. REPORT и spec PLR-025 синхронизированы. Host export acceptance завершена; phone touch / phone forced-TV / physical TV / реальный DocumentsProvider не проверялись по scope. Live last-crash/verbose остаются отдельными gates PLR-025. Пропущены полный suite, отдельная повторная компиляция, core accepted tests, ADB, FFmpeg/fixtures/общая Downloads. Roadmap — финализатору.

---

Далее исторические результаты, включая прежний A2 FAIL; актуальный результат — 3 PASS выше.
# FERVOTV-26: назначенная арбитром проверка актуального HEAD

Проверен точный HEAD `2630923d1d2542910857dd5d1115b653a88cc9f7`. Код не менялся в этом ходе; новый коммит содержит только результаты и актуализацию статуса. Назначение: один LogExportUiTest после preflight, только PlaybackLogTest для JSON-регрессии. Это явное новое назначение после прежних lock timeout.

## Фактический статус

- P0/A0 (JSON credentials): подтверждено исправление — новый PlaybackLogTest 7 PASS, 0 failure/error/skip. Проверены raw crash log, read/export нового и legacy файла, quoted keys/values, пробелы, escaped quotes/backslashes; это новый результат, не старые core 6/6.
- P2/A2 (UI): НЕ ЗАКРЫТО. На текущем исправленном HEAD выполнены все 3 LogExportUiTest: 1 PASS (cancellationIsSilentAndPickerCanReopen), 2 FAIL (selectedDocumentReceivesMaskedLogAndSuccessMessage и deniedWriteGrantShowsSafeErrorAndKeepsPlayback), 0 skip/error.
- Оба UI FAIL: `NullPointerException: Can't toast on a thread that has not called Looper.prepare()` в `PlayerTools.kt:97`, stack через Compose ApplyingContinuationInterceptor и CoroutineScheduler worker после IO. Это подтверждённый host-дефект показа результата; поведение на реальном Android не проверялось. Ошибку не выдаём за доказанную утечку секрета или отказ SAF на устройстве.
- Исправление нового дефекта и UI acceptance остаются отдельным остатком в HUMAN.md. По TASK.md новый найденный дефект воспроизведён и оставлен остатком; разрешённый один UI-прогон не повторялся.

## Evidence / команды / cleanup

Preflight: `flock -w 600 /tmp/fervotv-p0p3-host.lock true`; exit 0, elapsed 109.629 s. Lock отпущен, затем штатный runner взял собственный общий lock. Evidence: `.gradle/scoped-check/f26-assigned-preflight/result.json`. Чужие lock/PID не менялись.

Окружение обоих runner:
```bash
JAVA_HOME=/home/divarion_d/.local/share/jdk-17
ANDROID_HOME=/home/divarion_d/Android/Sdk
GRADLE_USER_HOME=/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER-RECOVERY/legacy-live-20261129T131439Z/gradle-user-home
```
Init/cache/heap сохранены: Gradle 1g, core tests 256m, UI tests 512m, worker1/fork1/no-daemon/Kotlin in-process. Deadline720; TERM/KILL и cleanup — штатный runner.

Комбинированный запуск: core UP-TO-DATE (0 новых core executions); UI 3 executed, 2 FAIL, 0 skip. Kotlin app-tv/core UP-TO-DATE; UI test Kotlin compiled.
exit=1, elapsed=135.258 s, head=2630923d1d2542910857dd5d1115b653a88cc9f7, live_descendants=[], cleanup_errors=[]
Evidence: `/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER-TASKS/FERVOTV-26/.gradle/scoped-check/run-o0rykhm8` — output.log, result.json и JUnit snapshot соответствующего класса.
```bash
tools/run-scoped-check.sh --kind host --deadline 720 --filter PlaybackLogTest+LogExportUiTest -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain -I /tmp/fervo-robolectric-offline.init.gradle -I /tmp/fervotv-legacy-limits.init.gradle :core:testDebugUnitTest --tests app.iptvplayer.core.player.PlaybackLogTest :app-tv:testDebugUnitTest --tests app.iptvplayer.LogExportUiTest
```

Отдельно только назначенный core test с --rerun: 7 executed/PASS, 0 failure/error/skip. Единственная реально выполненная Gradle task — :core:testDebugUnitTest; повторной компиляции нет. UI не запускался.
exit=0, elapsed=47.499 s, head=2630923d1d2542910857dd5d1115b653a88cc9f7, live_descendants=[], cleanup_errors=[]
Evidence: `/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER-TASKS/FERVOTV-26/.gradle/scoped-check/run-f5sw4egh` — output.log, result.json и JUnit snapshot соответствующего класса.
```bash
tools/run-scoped-check.sh --kind host --deadline 720 --filter app.iptvplayer.core.player.PlaybackLogTest -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain -I /tmp/fervo-robolectric-offline.init.gradle -I /tmp/fervotv-legacy-limits.init.gradle :core:testDebugUnitTest --rerun --tests app.iptvplayer.core.player.PlaybackLogTest
```

Собственных живых потомков/cleanup errors нет. Новых автоматических повторов UI, preflight или lock не было; после UI FAIL (не timeout/OOM) отдельно выполнен только назначенный core, который в объединённом вызове не исполнялся.

Пропущены: полный suite, отдельные compile, ADB/phone touch/phone forced-TV/physical TV, FFmpeg/fixtures/Downloads. Аппаратная приёмка, live last-crash и verbose остаются открытыми. PLR-025 в docs/spec/15-player.md синхронизирован с FERVOTV-26 и этим фактическим статусом; roadmap не менялся — финализатору.

---

Далее — исторические результаты, не актуальная приёмка.
# FERVOTV-26: доработка после обоих AI-ревью

Base epic/FERVOTV-22 = aa4ecfcb982d49c415729e2a870f77c3e8c3897d; проверяемый pre-commit HEAD ff814bb6cd0f9ce8e3f5571146b246fcabf659a6 + рабочий diff этого хода.

P0/A0 исправлены в общем redactLogText: quoted JSON keys и целиком quoted values (пробелы, escaped quotes/backslashes) скрываются на записи и при чтении старого файла. Новый regression test проверяет recordCrash → исходный файл → read/export(File), включая точный пример {"password":"secret"}. UI success fixture дополнен JSON sentinel. Другие события, verbose scope и stack frames сохранены.

P2/A2: UI-фильтр запущен. Два сценария PASS (отмена/reopen, сообщение об ошибке), один FAIL (ожидался успех, получена ошибка). В fixture обнаружен ContentProvider без attachInfo: registerProviderInternal только помещает его в карту Robolectric. Добавлен attachInfo и assert deniedWrite, чтобы отрицательный сценарий подтверждал именно отказ provider.openFile, а не произвольный сбой до него. Этот final test diff НЕ ПРОВЕРЕН: повтор заблокирован занятым host-lock, Gradle не стартовал. Успех экспорта не объявляется подтверждённым; остаток в HUMAN.md.

Окружение и лимиты прежние (см. исторический отчёт ниже): JDK17, общий flock, один worker/fork, Gradle 1g/core test 256m/UI test 512m, no-daemon, Kotlin in-process; deadline 720 s на каждый runner. Все команды выполнялись отдельно.

PASS: PlaybackLogTest 7 tests, 0 failures/errors/skips. Compile core Kotlin PASS.
exit=0; elapsed=168.869 s; live_descendants=[]; cleanup_errors=[]
Evidence: /mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER-TASKS/FERVOTV-26/.gradle/scoped-check/run-hyey20_p (output.log, result.json, JUnit snapshot)
Command: `tools/run-scoped-check.sh --kind host --deadline 720 --filter app.iptvplayer.core.player.PlaybackLogTest -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain -I /tmp/fervo-robolectric-offline.init.gradle -I /tmp/fervotv-legacy-limits.init.gradle :core:testDebugUnitTest --tests app.iptvplayer.core.player.PlaybackLogTest`

FAIL: LogExportUiTest 3 tests, 1 failure, 0 errors/skips. Kotlin app-tv/core UP-TO-DATE, изменённый UI test Kotlin скомпилирован. До attachInfo и deniedWrite assert.
exit=1; elapsed=121.792 s; live_descendants=[]; cleanup_errors=[]
Evidence: /mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER-TASKS/FERVOTV-26/.gradle/scoped-check/run-l2lnxn5l (output.log, result.json, JUnit snapshot)
Command: `tools/run-scoped-check.sh --kind host --deadline 720 --filter app.iptvplayer.LogExportUiTest -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain -I /tmp/fervo-robolectric-offline.init.gradle -I /tmp/fervotv-legacy-limits.init.gradle :app-tv:testDebugUnitTest --tests app.iptvplayer.LogExportUiTest`

BLOCKED: повтор final LogExportUiTest, 0 tests. Host-lock timeout; Gradle не запускался. После timeout новых нагрузок нет.
exit=124; elapsed=30.076 s; live_descendants=[]; cleanup_errors=[]
Evidence: /mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER-TASKS/FERVOTV-26/.gradle/scoped-check/run-8jfv5d90 (output.log, result.json)
Command: `tools/run-scoped-check.sh --kind host --deadline 720 --filter app.iptvplayer.LogExportUiTest -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain -I /tmp/fervo-robolectric-offline.init.gradle -I /tmp/fervotv-legacy-limits.init.gradle :app-tv:testDebugUnitTest --tests app.iptvplayer.LogExportUiTest`

Host: core PASS; final UI correction BLOCKED, нужна проверка. Phone touch/phone forced-TV/physical TV не запускались по scope. Полный suite, ADB, Downloads, release gate, FFmpeg пропущены. Собственные runner/потомки завершены по всем result.json.

---

Ниже — исторические результаты до AI-ревью (тогда core 6 PASS и UI не подтверждён).
# FERVOTV-26: отчёт

Реализовано: PlayerTools → сохранение журнала через SAF CreateDocument(text/plain), временный content URI grant, запись UTF-8 на IO, успех/ошибка локализованы; отмена молчит. Playback API при экспорте не вызывается. Новых permissions, зависимостей, telemetry нет.

PlaybackLog: тот же logger и verbose scope; маскирование URL, User-Agent, Referer, Authorization/Cookie и именованных credentials на записи и при чтении старого файла. Crash stack сохраняется (прежний лимит 32768). Добавлен export(Uri) с truncation и закрытием потока.

Изменены только 6 файлов task scope: PlaybackLog.kt, PlayerTools.kt, PlaybackLogTest.kt, LogExportUiTest.kt, values/log_export.xml, values-en/log_export.xml.

## Проверки

Base HEAD: aa4ecfcb982d49c415729e2a870f77c3e8c3897d; рабочая ветка feature/FERVOTV-26. Проверки выполнялись до task commit.

Окружение: JAVA_HOME=/home/divarion_d/.local/share/jdk-17 ANDROID_HOME=/home/divarion_d/Android/Sdk GRADLE_USER_HOME=/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER-RECOVERY/legacy-live-20261129T131439Z/gradle-user-home

Общий host-lock, max-workers=1, no-daemon, Kotlin in-process, Gradle 1g, core test heap 256m, UI test heap 512m, один fork. Каждый deadline 720 s; TERM/KILL и cleanup выполняет runner.

Первый запуск: Java не найдена; Gradle не стартовал; затем задан JAVA_HOME.
exit=1; elapsed=0.067 s; live_descendants=[]; cleanup_errors=[]
Evidence: /mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER-TASKS/FERVOTV-26/.gradle/scoped-check/run-fbyw3ura
Command: `tools/run-scoped-check.sh --kind host --deadline 720 --filter app.iptvplayer.core.player.PlaybackLogTest -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain -I /tmp/fervo-robolectric-offline.init.gradle -I /tmp/fervotv-legacy-limits.init.gradle :core:testDebugUnitTest --tests app.iptvplayer.core.player.PlaybackLogTest`

PASS: PlaybackLogTest 6 tests, 0 failures, 0 skipped. Kotlin core скомпилирован.
exit=0; elapsed=233.501 s; live_descendants=[]; cleanup_errors=[]
Evidence: /mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER-TASKS/FERVOTV-26/.gradle/scoped-check/run-255awj_r
Command: `tools/run-scoped-check.sh --kind host --deadline 720 --filter app.iptvplayer.core.player.PlaybackLogTest -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain -I /tmp/fervo-robolectric-offline.init.gradle -I /tmp/fervotv-legacy-limits.init.gradle :core:testDebugUnitTest --tests app.iptvplayer.core.player.PlaybackLogTest`

FAIL: LogExportUiTest 3 tests, 3 failures, 0 skipped. Все остановились до dispatchResult на ошибочном ожидании CATEGORY_OPENABLE. Kotlin app-tv/core и тесты скомпилированы. Ожидание удалено.
exit=1; elapsed=357.282 s; live_descendants=[]; cleanup_errors=[]
Evidence: /mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER-TASKS/FERVOTV-26/.gradle/scoped-check/run-vvpyibwp
Command: `tools/run-scoped-check.sh --kind host --deadline 720 --filter app.iptvplayer.LogExportUiTest -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain -I /tmp/fervo-robolectric-offline.init.gradle -I /tmp/fervotv-legacy-limits.init.gradle :app-tv:testDebugUnitTest --tests app.iptvplayer.LogExportUiTest`

BLOCKED: исправленный LogExportUiTest; 0 tests, Gradle не стартовал из-за ожидания занятого host-lock. Повторную нагрузку после timeout не запускали.
exit=124; elapsed=30.069 s; live_descendants=[]; cleanup_errors=[]
Evidence: /mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER-TASKS/FERVOTV-26/.gradle/scoped-check/run-i22z5x84
Command: `tools/run-scoped-check.sh --kind host --deadline 720 --filter app.iptvplayer.LogExportUiTest -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain -I /tmp/fervo-robolectric-offline.init.gradle -I /tmp/fervotv-legacy-limits.init.gradle :app-tv:testDebugUnitTest --tests app.iptvplayer.LogExportUiTest`

JUnit: core/build/test-results/testDebugUnitTest/TEST-app.iptvplayer.core.player.PlaybackLogTest.xml; app-tv/build/test-results/testDebugUnitTest/TEST-app.iptvplayer.LogExportUiTest.xml (первый, неуспешный UI-прогон).

Host: core PASS, UI исправлен, повтор BLOCKED. Phone touch / phone forced-TV / physical TV: не выполнялись, исключены задачей. ADB, запись в общую Downloads, FFmpeg, полный suite, release gate не запускались. Собственных живых потомков нет по всем четырём result.json. Остаток в HUMAN.md.

Production commit: 632312e2fe1674bc08fef580b9c2017faaefacf0; запушен в origin/feature/FERVOTV-26.
