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
