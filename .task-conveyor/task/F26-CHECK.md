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
