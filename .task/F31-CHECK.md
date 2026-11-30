# FERVOTV-31

Добавлен общий индикатор импорта в MainActivity: indeterminate и фактический счётчик LibraryState.Running, включая 0. Потоковые M3U/Xtream не сообщают total, поэтому процент не вычисляется. Итоги и ошибки используют существующий BgTask. Offline сообщает об ожидании сети без busy. Существующие экраны settings/library не менялись.

Ручной и плановый refresh защищены от одновременного запуска. После ожидания сети расписание проверяется повторно: выполненный вручную refresh не повторяется. Repository дожидается отмены старого библиотечного импорта под importLock до публикации состояния следующего источника; отмена ожидания libraryLock очищает Running. Транзакционные импорты и прежний каталог при ошибке сохранены.

Проверки ограничены TASK.md. docs/TESTING.md прочитан из основного checkout: в этом worktree его нет. Новый BackgroundStatusUiTest проверяет count/indeterminate, снятие busy, offline/reconnect, один отложенный запуск, ручное обновление во время offline, отмену ожидания и сохранение каталога после loopback HTTP 503. Один новый метод PlaylistRefreshTest проверяет отсутствие попытки при ожидании сети и соблюдение расписания после ручного обновления.

Команда (deadline720s, общий host-lock, один worker/fork, неизменённые heap, no-daemon, Kotlin in-process):

```bash
JAVA_HOME=/home/divarion_d/.local/share/jdk-17 ANDROID_HOME=/home/divarion_d/Android/Sdk ANDROID_USER_HOME="$PWD/.gradle/android-user-home" GRADLE_USER_HOME="$PWD/.gradle/user-home" JAVA_TOOL_OPTIONS="-Duser.home=$PWD/.gradle/java-home" tools/run-scoped-check.sh --kind host --deadline 720 --filter 'BackgroundStatusUiTest + PlaylistRefreshTest.offlineWaitDoesNotConsumeAttemptAndReconnectHonorsManualRefresh' -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain :core:compileDebugKotlin :app-tv:compileDebugKotlin :core:testDebugUnitTest --tests app.iptvplayer.core.model.PlaylistRefreshTest.offlineWaitDoesNotConsumeAttemptAndReconnectHonorsManualRefresh :app-tv:testDebugUnitTest --tests app.iptvplayer.BackgroundStatusUiTest
```

Evidence: `.gradle/scoped-check/run-mq0ofwvy/output.log` и `result.json`.

APK, ADB, эмуляторы, большой импорт и полный набор тестов не запускались по TASK.md. Живой прогон на телефоне/TV не выполнялся; host-тесты его не заменяют.

Результат: PASS, exit 0, 291.417s. compileDebugKotlin core/app-tv успешна. JUnit: core 1/1 и app-tv 4/4, failures/errors/skipped 0. Runner: live_descendants=[], cleanup_errors=[]; своих работающих процессов нет.

JUnit: `core/build/test-results/testDebugUnitTest/TEST-app.iptvplayer.core.model.PlaylistRefreshTest.xml`, `app-tv/build/test-results/testDebugUnitTest/TEST-app.iptvplayer.BackgroundStatusUiTest.xml`.
