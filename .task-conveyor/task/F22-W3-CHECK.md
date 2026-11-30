# FERVOTV-22: W3 и назначенный остаток FERVOTV-25

## Слияние и проверенный HEAD

Только FERVOTV-25/36: F25 уже входила через `7bc4c01`; F36 влита `--no-ff` коммитом `18c9bdc5aa4ef26c8e8da96627517b3880afea5f`. Единственный конфликт REPORT разрешён сохранением обоих блоков; production/test файлы F36 совпадают с её веткой, ручных изменений кода нет. Обе ветки являются предками HEAD. Другие ветки не сливались.

Проверен merged HEAD **18c9bdc5aa4ef26c8e8da96627517b3880afea5f**, без product/test diff. Это новое явное назначение арбитра после прежнего lock-timeout F25, не автоматический retry. Старые PASS отдельно не запускались.

## Команда и ограничения

Один foreground preflight `flock -w600 /tmp/fervotv-p0p3-host.lock true`: exit **0**, elapsed **22.215s**. Процесс завершился и отпустил lock до штатного runner; runner получил host-lock один раз. Чужие lock/PID не изменялись.

```bash
tools/run-scoped-check.sh --kind host --deadline 720 \
  --filter 'PlayerSettingsUiTest.displayAndAudioOutputControlsKeepSafeDefaults;DisplayPolicyTest.engineReceivesStereoAndBoundedPauseHonorsUserPauseAndDetach[25]' \
  -- /tmp/fervotv25-check.sh \
  :core:testDebugUnitTest --tests 'app.iptvplayer.core.player.DisplayPolicyTest.engineReceivesStereoAndBoundedPauseHonorsUserPauseAndDetach[25]' \
  :app-tv:testDebugUnitTest --tests 'app.iptvplayer.PlayerSettingsUiTest.displayAndAudioOutputControlsKeepSafeDefaults'
```

Прежний `/tmp/fervotv25-check.sh` без изменений: GRADLE_USER_HOME=$PWD/.gradle/user-home, JAVA_TOOL_OPTIONS=-Duser.home=$PWD/.gradle/java-home, JAVA_HOME=/home/divarion_d/.local/share/jdk-17, ANDROID_HOME=/home/divarion_d/Android/Sdk. Gradle: --offline --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain -I /tmp/fervo-robolectric-offline.init.gradle. Init сохраняет robolectric.offline=true и dependency.dir=/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER/build/robolectric-sdk. Для существующего кэша и java-home F25 созданы локальные симлинки .gradle/user-home и .gradle/java-home на соответствующие каталоги worktree FERVOTV-25; wrapper/init/runner не правились. Gradle heap1g, core256m/app512m, worker1/fork1, без повышения лимитов.

## Два результата

1. **API25 PASS:** JUnit содержит ровно один testcase `engineReceivesStereoAndBoundedPauseHonorsUserPauseAndDetach[25]`, classname `app.iptvplayer.core.player.DisplayPolicyTest`. **1 test / 1 PASS / 0 failures / 0 errors / 0 skipped**, JUnit time **9.687s**. Суффикс `[25]` проверен по XML, API34 отсутствует. Это подтверждает назначенный engine/window/stereo/pause/detach host-case на API25, не весь DisplayPolicyTest.
2. **UI BLOCKED до теста:** `PlayerSettingsUiTest.displayAndAudioOutputControlsKeepSafeDefaults` не стартовал. `:app-tv:compileDebugUnitTestKotlin` FAILED при разрешении debugUnitTestCompileClasspath: в прежнем offline cache отсутствует `androidx.concurrent:concurrent-futures:1.1.0` / `concurrent-futures-1.1.0.jar`. Сообщение: `No cached version available for offline mode`. **0 executed**, UI JUnit отсутствует; число skipped от JUnit недоступно. Это dependency failure, а не FAIL assertions UI. Production Kotlin core/app-tv и core test Kotlin скомпилированы транзитивно в том же вызове; отдельные compile/core5/display6/API34 проверки не запускались.

Общий runner `run-cobh4p4o`: **exit1 / elapsed365.335s / deadline720s**. После ошибки нагрузка остановлена, второго runner, retry и изменений production-scope нет. Полная owned cleanup: **live_descendants=[] / cleanup_errors=[]**. Runner и launcher завершены, фоновых тестов/Gradle потомков не оставлено.

## Evidence

В этом worktree:
- `.gradle/scoped-check/run-cobh4p4o/`: исходные result.json/output.log и сохранённый TEST-app.iptvplayer.core.player.DisplayPolicyTest.xml.
- `.gradle/scoped-check/w3-f25-remainder/`: preflight.json, command.json, launcher.log, launcher-exit.json, копии result.json/output.log/JUnit и summary.json с точным testcase и UI blocker.
- Исходный JUnit `core/build/test-results/testDebugUnitTest/TEST-app.iptvplayer.core.player.DisplayPolicyTest.xml`; HTML `core/build/reports/tests/testDebugUnitTest/index.html`. UI XML не создан.

## PLR, HUMAN и передача

PLR-023: подтверждён только назначенный host API25 case для supported display mode, ограниченной паузы, пользовательской паузы и detach. Проверка controls/default off UI остаётся BLOCKED. PLR-014: API25 case проверяет передачу Stereo в engine в host fixture; реальный surround/passthrough/downmix/HDMI/ARC не подтверждены. Полный DisplayPolicyTest, фаза P3 и W3 не объявляются принятыми этим отчётом.

HUMAN F25 в merged worktree сужен до отсутствующего UI результата и причины offline cache. Закрыт только API25 на основании JUnit, не факта мержа. Следующему назначению нужен доступный штатный JAR для UI classpath и только указанный UI-метод под прежними lock/runner/heap; API25 и старые PASS повторять не нужно. Никаких секретов или ручной правки конфигурации для этого не запрашивается.

Tunneling остаётся FERVOTV-37, аппаратный gate — FERVOTV-32 manual. Пропущены full suite, ADB/device/TV, FFmpeg, fixtures и отдельные повторы старых PASS. Приёмку W3 повторяет конвейер; другие ветки не трогались.
