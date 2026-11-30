# FERVOTV-31

Актуальный итог после явного поручения арбитра: compile core/app-tv PASS, targeted host 7/7 PASS, exit0, run-ofoh27ee. Пункты о назначении/выполнении host-прогона закрыты; отзыв PAT остаётся открытым до подтверждения владельца.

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

## Rework обоих ревью

База `epic/FERVOTV-17` — `198db439cf7fa65bff4d932e5d81848e42a1a92d`; перед исправлением HEAD `817401f70647455b7cc90115e0b4870eb8b9bc40`. Сверены git log и полный production diff ветки от базы.

- P1/A0: библиотечные запросы получают Job через Xtream helpers в общий HTTP-код. Отдельный дочерний Job закрывает активное соединение при отмене родителя, даже когда coroutine ещё находится внутри синхронного чтения. Это позволяет cancelAndJoin дождаться завершения без ожидания полного read timeout. Отмена не маскируется как необязательная ошибка категорий. Redirect, timeout, заголовки и cleanup сохранены. Для этого необходимы изменения Http.kt/Xtream.kt/XtreamLibrary.kt за пределами исходного списка файлов, как непосредственное исправление блокера обоих ревью; соседние UI-экраны не затронуты.
- A0: SourceRefreshQueue сериализует refresh вместо early-return по busy. Новый источник дожидается прежнего запроса; устаревшие queued requests и результаты прежнего источника не применяются к новому экрану.
- P2/A2: offline-текст нейтрален: «Нет сети. Проверьте подключение.» Он не обещает автоматический refresh в MANUAL и не требует подменять настройки EPG.
- Добавлены сценарии BackgroundStatusUiTest для очереди A→B с устаревшим запросом и смены источника при зависшем HTTP (заголовки категорий и тело VOD). Обновлён тест offline-текста. Новая HTTP fixture закрывает socket/server и join-ит свой поток. Эти новые сценарии пока НЕ выполнялись.

Попытка проверки:

```bash
JAVA_HOME=/home/divarion_d/.local/share/jdk-17 ANDROID_HOME=/home/divarion_d/Android/Sdk ANDROID_USER_HOME="$PWD/.gradle/android-user-home" GRADLE_USER_HOME="$PWD/.gradle/user-home" JAVA_TOOL_OPTIONS="-Duser.home=$PWD/.gradle/java-home" tools/run-scoped-check.sh --kind host --deadline 720 --filter app.iptvplayer.BackgroundStatusUiTest -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain :core:compileDebugKotlin :app-tv:compileDebugKotlin :app-tv:testDebugUnitTest --tests app.iptvplayer.BackgroundStatusUiTest
```

BLOCKED: `.gradle/scoped-check/run-bx6wmb49/result.json`, exit124, 30.071s, ожидание общего host-lock. `output.log` пуст: Gradle не запускался, новых выполненных тестов 0; компиляция rework не подтверждена. `live_descendants=[]`, `cleanup_errors=[]`: своих работающих процессов нет. Автоматического повтора/повышения лимитов не было. Назначение прогона передано арбитру в HUMAN.md. Предыдущий PASS 5/5 выше относится только к исходному коммиту, не к этому rework.

APK, ADB, устройство, полный набор и повторная сверка Projects не запускались.

## Повторное ревью: сохранить поручение по PAT

P2/A2 исправлено: в HUMAN.md восстановлено поручение владельцу GitHub проверить отзыв ранее засвеченного PAT активного профиля TaskConveyor и при необходимости отозвать/заменить его. Поручение сохраняется до подтверждения владельца; фактический отзыв не подтверждён. Значение токена не читалось и не копировалось. Пункт ограниченного host-прогона сохранён.

Изменены только документы (HUMAN.md, PLAN.md, этот отчёт). Production-код и тесты неизменны относительно 7318af9. Новых проверок/процессов не запускалось; прежние compile/test rework остаются BLOCKED после lock timeout run-bx6wmb49, новых выполненных тестов 0.

## Следующее ревью: внешние действия остаются открыты

На HEAD 28b7632e87cda005c9b0898f70c5de6815fbb71f прочитаны новые REWORK.md/TASK.md, git log и diff ветки от epic/FERVOTV-17. Обычное ревью: 0 новых проблем; замечание об удалённом поручении снято. Архитектурные A2 относятся к неподтверждённому отзыву PAT и неназначенному повтору host-проверки.

Уточнён ответственный за host-прогон: арбитр. Существующий `.human-done.json` содержит dismiss исторических F10/F11–F16 передач, не подтверждение текущих двух действий. Поручения сохранены в HUMAN.md до явного подтверждения. Ключ не читался; отзыв/замена не выполнялись.

Код и тесты не менялись; новых запусков 0, своих запущенных процессов нет. Автоматический повтор после run-bx6wmb49 не выполнялся по TASK.md и прямому указанию ревью о назначении через арбитра. Compile/test rework остаются BLOCKED; прежний PASS исходной реализации не распространяется на rework. Изменены только документы передачи и PLAN.md.

## Назначенный арбитром ограниченный host-прогон

Проверен production HEAD `f7c41fa5cff64beb904c9ff62bb07e3b865005e6` (включает HTTP/queue rework 7318af9); код/тесты в этом ходе не менялись. Повтор разрешён прямым поручением арбитра в диалоге, а не автоматическим retry. docs/TESTING.md прочитан из основного checkout.

Точная команда:

```bash
JAVA_HOME=/home/divarion_d/.local/share/jdk-17 ANDROID_HOME=/home/divarion_d/Android/Sdk ANDROID_USER_HOME="$PWD/.gradle/android-user-home" GRADLE_USER_HOME="$PWD/.gradle/user-home" JAVA_TOOL_OPTIONS="-Duser.home=$PWD/.gradle/java-home" tools/run-scoped-check.sh --kind host --deadline 720 --filter 'BackgroundStatusUiTest + PlaylistRefreshTest.offlineWaitDoesNotConsumeAttemptAndReconnectHonorsManualRefresh' -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain :core:compileDebugKotlin :app-tv:compileDebugKotlin :core:testDebugUnitTest --tests app.iptvplayer.core.model.PlaylistRefreshTest.offlineWaitDoesNotConsumeAttemptAndReconnectHonorsManualRefresh :app-tv:testDebugUnitTest --tests app.iptvplayer.BackgroundStatusUiTest
```

Результат: PASS, exit0, 276.717s при deadline720s (ожидание общего lock ограничено runner до30s). Общий lock получен, Gradle запущен; таймаута/занятого lock в этом прогоне не было. Снимок доступных kernel lock records до запуска — `lock-before.json`, пустой список. Чужие процессы не останавливались. Один worker/fork, no-daemon, Kotlin in-process, исходные heap1g/core256m сохранены.

- Kotlin core/app-tv: PASS.
- PlaylistRefreshTest.offlineWaitDoesNotConsumeAttemptAndReconnectHonorsManualRefresh: 1/1 PASS.
- BackgroundStatusUiTest: 6/6 PASS, включая очередь смены источника и прерывание зависших HTTP-заголовков/тела библиотечного импорта.
- Итого JUnit: 7 выполнено, failures0/errors0/skipped0.
- Runner cleanup: live_descendants=[], cleanup_errors=[]; своих работающих процессов нет.

Evidence: `.gradle/scoped-check/run-ofoh27ee/output.log`, `result.json`, `lock-before.json` и копии обоих JUnit XML (`TEST-app.iptvplayer.core.model.PlaylistRefreshTest.xml`, `TEST-app.iptvplayer.BackgroundStatusUiTest.xml`) в том же каталоге.

Прежний BLOCKED run-bx6wmb49 остаётся историей; текущая host-проверка rework подтверждена новым успешным запуском. В HUMAN.md закрыты только поручения арбитру о назначении/выполнении host-прогона. Поручение владельцу по PAT, включая добавленную до начала этого хода строку, оставлено открытым без изменения; секреты не читались и не выводились.

Полный набор, APK, ADB, эмуляторы и живой прогон на устройстве не выполнялись.

## PAT owner action

Единое текущее поручение для F17: владельцу GitHub подтвердить отзыв ранее раскрытого PAT активного профиля TaskConveyor. Если не отозван — отозвать, выпустить замену и обновить через настройки профиля. **Открыто: подтверждения отзыва/замены нет.** Значение ключа не читать и не копировать. Старые дубли поручения в архиве HUMAN являются историей, не новыми действиями. Разбор HUMAN и host-прогон F19 не подтверждают отзыв. Секреты в этом ходе не читались.
