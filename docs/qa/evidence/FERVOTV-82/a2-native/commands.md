# A2: выполненные адресные команды

Рабочий каталог: worktree `IPTV_PLAYER-TASKS/FERVOTV-82`, ветка `feature/FERVOTV-82`.
`e2b9cab` уже является предком `main@b62ca09`; main/root worktree не переключался.
Полный serial хранится только в локальном TASK.md и `.gradle/a2-validation/`;
ниже и в device transcript используется переменная.

## Окружение

```sh
export JAVA_HOME=/home/divarion_d/.local/share/jdk-17
export ANDROID_HOME=/home/divarion_d/Android/Sdk
export GRADLE_USER_HOME=/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER-TASKS/FERVOTV-80/.gradle/user-home
export PATH="$JAVA_HOME/bin:$PATH"
export ADB="$ANDROID_HOME/platform-tools/adb"
export ANDROID_SERIAL='<TECNO serial из локального TASK.md>'
```

Gradle cache использован существующий, без повышения heap. Локальный init-script
[host-init.gradle](host-init.gradle) скопирован в `.gradle/a2-validation/checks.gradle`.
В `.gradle/a2-validation/debug.keystore` скопирован существующий
`/home/divarion_d/.android/debug.keystore`, чтобы обновить `.uitest` с прежней подписью.
Release signing не менялся. Для host Test JVM задан writable user.home и offline
Robolectric dependency.dir с symlink на существующие SDK34/35 JAR:

```sh
mkdir -p .gradle/a2-validation/home .gradle/a2-validation/robolectric-jars
cp docs/qa/evidence/FERVOTV-82/a2-native/host-init.gradle .gradle/a2-validation/checks.gradle
cp /home/divarion_d/.android/debug.keystore .gradle/a2-validation/debug.keystore
ln -s /home/divarion_d/.m2/repository/org/robolectric/android-all-instrumented/14-robolectric-10818077-i7/android-all-instrumented-14-robolectric-10818077-i7.jar .gradle/a2-validation/robolectric-jars/
ln -s /home/divarion_d/.m2/repository/org/robolectric/android-all-instrumented/15-robolectric-12650502-i7/android-all-instrumented-15-robolectric-12650502-i7.jar .gradle/a2-validation/robolectric-jars/
```

## Host: только один метод

```sh
python3 tools/run-scoped-check.py --deadline 720 \
  --filter 'app.iptvplayer.webapi.settings.SettingsDataTest.nativeFileActionsDoNotOverlapAndCancelUnlocksTheNextAction*' -- \
  ./gradlew --init-script .gradle/a2-validation/checks.gradle --no-daemon --max-workers=1 \
  -Pkotlin.compiler.execution.strategy=in-process -Duser.home="$PWD/.gradle/a2-validation/home" \
  --console=plain :app-tv:testDebugUnitTest \
  --tests 'app.iptvplayer.webapi.settings.SettingsDataTest.nativeFileActionsDoNotOverlapAndCancelUnlocksTheNextAction*' --rerun
```

Итог: 1 тест, 0 failures/errors/skipped. Фильтр `method*` не дал дополнительных
SDK-вариантов. Начальное падение неподдерживаемой host-проверки hasFocus и
адресные диагностические повторы перечислены в [host-attempts.json](host-attempts.json).
Убрано неверное ожидание состояния Chromium от Robolectric stub; вместо него
проверяется вызов native requestFocus плюс JS callback. Реальное состояние
фокуса проверено на телефоне. Производственный callback не менялся.

## Подготовка APK и preflight

```sh
python3 tools/run-scoped-check.py --kind build --deadline 720 --filter A2-isolated-apk-pair -- \
  ./gradlew --init-script .gradle/a2-validation/checks.gradle --no-daemon --max-workers=1 \
  -Pkotlin.compiler.execution.strategy=in-process -Duser.home="$PWD/.gradle/a2-validation/home" \
  --console=plain :app-tv:assembleUiTest :app-tv:assembleUiTestAndroidTest
```

Preflight выполнялся через scoped host runner (100/180 с) и тот же serial-lock,
который использует device runner: `/tmp/fervotv-p0p3-device-<sha256(serial)>.lock`,
`flock -w 30`. Проверены `get-state`, `getprop ro.product.model`,
`getprop ro.product.manufacturer`, `getprop ro.build.version.sdk`,
`getprop ro.build.version.release`, `dumpsys webviewupdate`, `pm path` только
двух `.uitest` пакетов. Точные metadata-команды/дедлайны — [runner-results.json](runner-results.json).

До установки прочитаны установленные `.uitest` APK через `adb pull`, их сертификаты
сверены с новыми через build-tools/35.0.0/apksigner verify --print-certs.
После теста SHA-256 установленных target/test APK равны собранным —
[apk-sha256.json](apk-sha256.json). Не использовались uninstall, pm clear,
замена release или доступ к его приватным данным.

## Device: только один метод, phone touch

```sh
python3 tools/run-scoped-check.py --kind device --deadline 300 \
  --filter 'app.iptvplayer.WebSettingsUiTest#webWriteRestartAndCancelFileChoice' --mode phone
```

Runner сам проверил applicationId обоих APK, выполнил install -r -t и адресный
am instrument. Существующий BoundedDeviceRule восстановил preference/registry
фикстуры. Новых HTTP-медиастендов и adb reverse не создавалось.

## Cleanup и evidence

Под serial-lock повторно прочитаны APK SHA, семантические SHA preferences `.uitest`,
SHA `sources.json`/`.bak`, список adb reverse и pidof только тестовых пакетов.
У всех scoped runner нет оставшихся потомков/cleanup errors. Settings/registry
сравниваются без экспорта содержимого — [isolated-profile-hashes.json](isolated-profile-hashes.json).
Release/пользовательский профиль не очищался. Metadata, JUnit и transcript сохранены рядом.

После обоих PASS и cleanup вызван мост:

```sh
TASK_CONVEYOR_HOME=/mnt/FILES/Programming/Video-and-Downloaders/FervoTV/.task-conveyor \
  node /mnt/FILES/Programming/TaskConveyor/engine/conveyor-cli.js act human-done FERVOTV-82 \
  --note '<оба теста, SHA и cleanup PASS; пункт разрешения выполнен>'
```

Мост вернул exit 1: «Действия выключены: нужен тумблер арбитра». Настройки не
менялись. Это операционный остаток закрытия HUMAN; разрешение и проверка A2
фактически выполнены. Деплой не выполнялся.
