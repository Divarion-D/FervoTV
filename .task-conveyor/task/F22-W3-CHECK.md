# FERVOTV-22: W3 и назначенный остаток FERVOTV-25

## Новое назначение: локальный cache восстановлен, UI 1/1 PASS

Проверен HEAD **3901370ff3d9d94381b604830a45de185f2a0f7b**, без изменений product/test. Это новое явное назначение арбитра после dependency failure, а не автоматический retry. W4 не вливалась, агенты не запускались. До начала хода HUMAN.md уже был удалён из рабочего дерева конвейером; теперь закрытие единственного UI-пункта подтверждено результатом ниже, удаление включено в передачу.

Подготовка до Gradle: обе .gradle/user-home и .gradle/java-home оказались broken symlink на удалённый worktree25. Прежние ссылки сохранены в `.gradle/scoped-check/w3-ui-assigned/previous-links/`, вместо них созданы обычные локальные каталоги. Существующих данных по целям не было. Из `/home/divarion_d/.gradle` скопированы caches (artifacts/metadata), wrapper и native командой `rsync -aL --ignore-existing --exclude='*.lock' --exclude='*.lck' --stats`; источник только читался, cache/PID W4 не затронуты. Новых ссылок на другие worktree нет. Downloads, версии/settings/init/runner/heaps не менялись.

Локальный `caches/modules-2/files-2.1/androidx.concurrent/concurrent-futures/1.1.0/50b7fb98350d5f42a4e49704b03278542293ba48/concurrent-futures-1.1.0.jar` проверен: SHA1 равен имени hash-dir, SHA256 **0ce067c514a0d1049d1bebdf709e344ed3266fe9744275682937cdcb13334e9e**, ZIP CRC PASS. Metadata этой версии скопированы со штатным cache. Копирование полностью завершено до preflight.

Foreground preflight `flock -w600 /tmp/fervotv-p0p3-host.lock true`: **exit0 / 0.004s**, отпущен до runner. Один штатный runner затем получил host-lock:

```bash
tools/run-scoped-check.sh --kind host --deadline 720 \
  --filter 'app.iptvplayer.PlayerSettingsUiTest.displayAndAudioOutputControlsKeepSafeDefaults' \
  -- /tmp/fervotv25-check.sh \
  :app-tv:testDebugUnitTest --rerun \
  --tests 'app.iptvplayer.PlayerSettingsUiTest.displayAndAudioOutputControlsKeepSafeDefaults'
```

Прежний launcher/env/init без изменений, приведены в историческом разделе ниже; .gradle/user-home и java-home теперь самостоятельные каталоги эпики. Offline/no-daemon/Kotlin in-process, worker1/fork1, Gradle heap1g, app host512m/core256m. `--rerun` применён только к выбранной test-задаче для нового JUnit. Отдельных compile или core test tasks не было; production compile в зависимостях UI task остался UP-TO-DATE.

**PASS:** новый JUnit `TEST-app.iptvplayer.PlayerSettingsUiTest.xml` содержит ровно один testcase **displayAndAudioOutputControlsKeepSafeDefaults**, classname app.iptvplayer.PlayerSettingsUiTest: **1 test / 1 PASS / 0 failures / 0 errors / 0 skipped**, JUnit time **17.429s**. Runner **run-1gujnsmd / exit0 / elapsed175.129s / deadline720s**. Полная owned cleanup: **live_descendants=[] / cleanup_errors=[]**. Runner и launcher завершены, собственных Gradle/test потомков и фоновой нагрузки нет. Повторов не было.

Evidence этого worktree: `.gradle/scoped-check/run-1gujnsmd/{result.json,output.log,TEST-app.iptvplayer.PlayerSettingsUiTest.xml}`; `.gradle/scoped-check/w3-ui-assigned/` содержит их копии, summary.json, preflight.json, command.json, launcher.log/launcher-exit.json, cache-preparation.json, cache-copy.log и jar-verification.json. Исходный JUnit — `app-tv/build/test-results/testDebugUnitTest/TEST-app.iptvplayer.PlayerSettingsUiTest.xml`, HTML — `app-tv/build/reports/tests/testDebugUnitTest/index.html`.

PLR-023/014: UI host-case подтверждает безопасные defaults display/audio, отсутствие фиктивного выбора недоступного display mode, ограниченную настройку паузы и передачу выбора Stereo в settings. API25 engine-case уже закрыт предыдущим JUnit **1 PASS/0 skip** на HEAD18c9bdc и в этом назначении не повторялся. Оба назначенных остатка F25 закрыты двумя отдельными результатами; это не полный прогон класса, фазы или аппаратная приёмка. Статус PLR-023 остаётся частичным, PLR-014 — с внешним hardware blocker. Tunneling FERVOTV-37 и manual hardware FERVOTV-32 открыты. HUMAN больше не содержит открытых пунктов этой проверки.

Пропущены API25/API34/core5/display6, отдельная compile-проверка, full suite, ADB/device/TV, FFmpeg и fixtures. Никаких merge/finalize/deploy/W4 изменений. Передача: документальный commit/push epic/FERVOTV-22 → issue to-review FERVOTV-22, In Review без заявления приёмки фаз.

## История предыдущего назначения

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
