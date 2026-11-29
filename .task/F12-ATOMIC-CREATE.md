# FERVOTV-12: атомарное создание XMLTV, 2026-11-29

Прямое назначение владельца расширяет TASK.md только на исправление гонки создания.
Ветка: feature/FERVOTV-12. Исходный и проверяемый head: 2a958537067b2297cabd51133fa680947774f02a; до начала работы дерево чистое.

## Изменение

Все callers addSource/addEpgSource найдены до изменения (Repository, EpgSettings, LiveScreen, backup, core/UI/device tests). Строковый API совместим, его callers не менялись. Новый overload принимает EpgSource, сохраняет только редактируемые поля и назначает служебные поля новой строки сам. Дедупликация trim(URL) возвращает существующую строку целиком, не затирая настройки/результат импорта. INSERT и rebind выполняются в существующей транзакции до первого наблюдаемого состояния. EpgSettings использует один add для нового черновика; update существующего источника, валидация, ошибка дубликата, ошибки записи и CancellationException остаются прежними. Новых Repository/lock/схемы/зависимостей нет.

## Узкая проверка

Runner: .gradle/scoped-check/run-pnw0f1lc, общий host-lock, deadline 720s, один Gradle, no-daemon, max-workers=1, Kotlin in-process, существующие heap/fork. Локальные writable ANDROID_USER_HOME/GRADLE_USER_HOME, Java user.home локальный для Robolectric; HOME не менялся. Кэши скопированы read-only из домашнего каталога, исходные кэши не изменялись. docs/TESTING.md отсутствует в worktree, прочитан из основного checkout.

```sh
JAVA_HOME=/home/divarion_d/.local/share/jdk-17 ANDROID_HOME=/home/divarion_d/Android/Sdk ANDROID_USER_HOME="$PWD/.gradle/android-user-home" GRADLE_USER_HOME="$PWD/.gradle/user-home" JAVA_TOOL_OPTIONS="-Duser.home=$PWD/.gradle/java-home" tools/run-scoped-check.sh --kind host --deadline 720 --filter 'EpgStoreTest.addSourcePublishesSelectedSettingsAtomically + EpgSettingsUiTest.touchCrudScheduleAndCancelledDeletion' -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain :core:testDebugUnitTest --tests app.iptvplayer.core.db.EpgStoreTest.addSourcePublishesSelectedSettingsAtomically :app-tv:compileDebugKotlin :app-tv:testDebugUnitTest --tests app.iptvplayer.EpgSettingsUiTest.touchCrudScheduleAndCancelledDeletion
```

Результат: PASS, один запуск; exit 0, elapsed 324.166s (deadline720s). compileDebugKotlin выполнена успешно. JUnit: ровно 2 теста, failures0/errors0/skipped0:
- core EpgStoreTest.addSourcePublishesSelectedSettingsAtomically: 1/0/0/0.
- app-tv EpgSettingsUiTest.touchCrudScheduleAndCancelledDeletion: 1/0/0/0.

Runner cleanup: live_descendants=[], cleanup_errors=[]. Повторов не было. Оба JUnit XML скопированы в evidence рядом с result.json/output.log/tested.patch/source-snapshot.json; SHA256 исходников сверены после завершения. git diff --check PASS. Предупреждения deprecated в неизменённых ExoEngine/PlayerSettingsUiTest не являются ошибками.

Новая регрессия наблюдает первую непустую emission EpgStore.sources(): UA/refresh/refreshDays/shift заданы сразу, MANUAL.waitMs возвращает null. Также проверяет сброс служебных полей нового черновика и дедупликацию URL без потери существующих полей. Затронутый CRUD проверяет UA сразу после появления строки и Repository.epgWaitMs()==null для MANUAL, затем edit/отмену удаления/удаление.

## Граница приёмки

MainActivity/SettingsScreen/LiveScreen/LiveParts/ReorderMode и общие fixtures не менялись. Соседние F10 PLAN/HUMAN и логи не менялись. ADB, эмуляторы, FFmpeg, полный набор и старые тесты без изменения контракта не запускались. Device-приёмка F10 остаётся 20 запусков, 7 PASS/13 FAIL по назначению владельца; host-проверка не заменяет её. Интеграция main/clock принадлежит F10; затем F15/F16 проверяют устройство. accept-wave/final-review остаются арбитру.


## Rework по AI-ревью, 2026-11-29

Прочитаны REWORK.md/TASK.md, git log и полный diff реализации F12 от фактической базы эпики 2a958537067b2297cabd51133fa680947774f02a. Head перед этим ходом: 4a8391b3c08f7432979642ec640485b4272381df. Рабочее дерево до начала чистое. git merge-base HEAD epic/FERVOTV-10 подтверждает эту базу; diff F12 содержит 7 файлов. Приложенный обзор выполнен против main (32 файла, включает соседние задачи), поэтому его A1 отделён от атомарного создания.

Code review: замечаний нет. Architecture A1: подтверждён по коду путь повторного открытия старого result.unsure в LiveScreen.autoMatch после refreshEpg без инвалидирования matchReviews. LiveScreen побайтно не менялся относительно базы; последний его коммит F13@3e96b1e. Динамически этот дефект в текущем ходе не воспроизводился. A1 не объявляется исправленным.

Исправление требует владения LiveScreen/Repository за пределами API добавления, прямо запрещённого назначением F12 и TASK.md. По инструкции задачи конкретный остаток передан арбитру в .task/HUMAN.md: назначить владельца либо расширить scope с узкой регрессией. При исправлении учитывать, что F13 намеренно сохраняет результат при сбое refetch. Новый сброс на любом refresh без разграничения успешной замены и ошибки может нарушить этот контракт.

В этом ходе изменены только PLAN.md, собственный отчёт и .task/HUMAN.md. Production/tests не менялись. Проверка документов: git diff --check PASS. Новых Gradle/JUnit запусков 0, новых counts/skip/exit/elapsed/cleanup тестового runner нет; предыдущие PASS2/2 относятся только к run-pnw0f1lc выше и не подтверждают A1. Принятые тесты неизменённого контракта не повторялись согласно разделу «Проверки» TASK.md. ADB, полный набор, ревью/агенты/мержи не запускались. После commit/push только feature/FERVOTV-12 задача передаётся в In Review, не в тестирование; A1 остаётся арбитру.


## Rework A2: убрать обход каналов при создании пустого XMLTV

Прочитаны обновлённые REWORK.md/TASK.md, log и diff от базы эпики 2a958537. Code review текущего diff: дефектов нет. Architecture A2 принят: addSource вызывал полный rebind, хотя новая строка не содержит каналов и изменить соответствия не может. До изменения найдены все callers addSource/addEpgSource. Из production удалён только вызов rebind в addSource; транзакция/редактируемые поля/дедупликация сохранены. Вызовы rebind при update/import/remove и прочих изменениях не тронуты. Производительность на большом каталоге отдельно не измерялась.

Проверяемый head: 3069398a6fddffe399707482cbc9d4bb64a869fe с удалённой строкой (tested.patch). Один scoped-прогон run-_whbdnr5, deadline720s, exit0, elapsed314.071s, общий host-lock, один worker/fork, no-daemon/in-process, прежние heap. Локальные writable Gradle/Android/JVM homes как в первом прогоне; HOME не менялся.

Точная команда (с теми же JAVA_HOME/ANDROID_HOME/ANDROID_USER_HOME/GRADLE_USER_HOME/JAVA_TOOL_OPTIONS, что выше):

```sh
tools/run-scoped-check.sh --kind host --deadline 720 --filter 'EpgStoreTest.addSourcePublishesSelectedSettingsAtomically + EpgSettingsUiTest.touchCrudScheduleAndCancelledDeletion' -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain :core:testDebugUnitTest --tests app.iptvplayer.core.db.EpgStoreTest.addSourcePublishesSelectedSettingsAtomically :app-tv:compileDebugKotlin :app-tv:testDebugUnitTest --tests app.iptvplayer.EpgSettingsUiTest.touchCrudScheduleAndCancelledDeletion
```

compileDebugKotlin PASS. JUnit: core atomic-create 1 PASS, UI touchCrudScheduleAndCancelledDeletion 1 PASS; всего2/failures0/errors0/skipped0. live_descendants=[], cleanup_errors=[]. Оба XML скопированы в evidence .gradle/scoped-check/run-_whbdnr5 рядом с result.json/output.log/source-snapshot.json/tested.patch; SHA256 проверенных исходников сверены после завершения. git diff --check PASS. Автоматических повторов не было.

A2 устранён. Прежний A1 подтверждён ревью как дефект базы и остаётся переданным арбитру в .task/HUMAN.md; в этом ходе новых действий человека не требуется. ADB/device/полный набор/FFmpeg/агенты/ревью/мержи не запускались. Публикация только feature/FERVOTV-12, статус In Review (не тестирование).
