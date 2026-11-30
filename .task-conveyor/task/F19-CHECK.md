# Проверка F19 на эпике F17

HEAD: `5728f0761470692823d82d66ec81fe8b81ab26e8`; база epic/FERVOTV-17. Одно прямое назначение арбитра; повторов при timeout/OOM нет. Product/tests не менять.

Команда (один запуск):

```bash
JAVA_HOME=/home/divarion_d/.local/share/jdk-17 ANDROID_HOME=/home/divarion_d/Android/Sdk ANDROID_USER_HOME="$PWD/.gradle/android-user-home" GRADLE_USER_HOME="$PWD/.gradle/user-home" JAVA_TOOL_OPTIONS="-Duser.home=$PWD/.gradle/java-home" tools/run-scoped-check.sh --kind host --deadline 720 --filter app.iptvplayer.SettingHelpUiTest -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain :app-tv:compileDebugKotlin :app-tv:testDebugUnitTest --tests app.iptvplayer.SettingHelpUiTest
```

Runner: общий `/tmp/fervotv-p0p3-host.lock`, ожидание до30с входит в deadline720. Чужие процессы не останавливать. Состояние: завершён, PASS.

## Фактический результат 2026-11-30

Единственный назначенный run-ffofluj5: exit0,574.152s, deadline720s. Общий lock получен в пределах30с; Gradle выполнился (BUILD SUCCESSFUL in9m33s). `:app-tv:compileDebugKotlin` PASS; `:app-tv:testDebugUnitTest --tests app.iptvplayer.SettingHelpUiTest` PASS. JUnit: tests5/failures0/errors0/skipped0, время тестов67.329s, timestamp2026-11-30T12:26:59.

- englishRemoteHelpClosesWithBackAndRestoresFocus — PASS.
- russianRemoteHelpClosesWithBackAndRestoresFocus — PASS.
- russianTouchHelpCoversEveryExistingGroupWithoutChanges — PASS.
- recommendationsUseFreshModelValuesInsteadOfCurrentSettings — PASS.
- englishTouchHelpCoversEveryExistingGroupWithoutChanges — PASS.

Remote-методы включают D-pad Down до нижней границы и Up, Back/возврат фокуса; touch-методы покрывают все группы RU/EN. Assertions проверяют неизменность настроек/действий. Это host-проверка существующих тестов, не аппаратная приёмка.

Cleanup runner: live_descendants=[], cleanup_errors=[]. Timeout/OOM/повторов нет. Чужие процессы не останавливались. Один worker, no-daemon, Kotlin in-process; существующие heap1g/app512m/core256m и fork1 не менялись. Изолированные Gradle/JVM/Android каталоги локальны worktree; кэш в этом worktree наполнялся в рамках единственного запуска.

Evidence в `.gradle/scoped-check/run-ffofluj5/`: `result.json` (HEAD, command, deadline, exit, elapsed, cleanup), `output.log`, копия `TEST-app.iptvplayer.SettingHelpUiTest.xml`, `junit-summary.json`. Исходный XML: `app-tv/build/test-results/testDebugUnitTest/TEST-app.iptvplayer.SettingHelpUiTest.xml`. Команда и HEAD выше сохранены; SHA256 исходников до/после — `.gradle/f17-human-triage/source-before.json` и `source-after.json`. Старый run-g_so7d9m (lock-timeout,0 тестов) остаётся историей в архиве HUMAN/REPORT; новый PASS не переписывает его.

Закрыт только host-пункт F19. Product/tests/build/runner не менялись. PAT открыт за владельцем в F31-CHECK.md. F20/F21 не вливались; финализация ждёт завершения и чистых ревью обеих задач W2. ADB/device/accept-wave/final-review/master не запускались; commit/push в этом ходе не выполнялись.
