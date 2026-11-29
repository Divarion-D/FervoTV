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


## A1: исполнено явное расширение scope арбитром

Решение и задача [~] с by: codex сохранены в PLAN.md до диагностики и правок. Диагностированы все обращения к matchReviews/epgMatchReviews: start/autoMatch/dismiss/accept, refreshEpg и его callers refreshDueEpg/refreshBoundEpg/EpgSettings, LiveScreen.autoMatch/эффект сообщений и EpgPendingReview. Новых Repository/lock/зависимостей нет.

После успешного refreshEpg очищаются result/error всех обзоров: XMLTV используется всеми плейлистами, поэтому результаты любого из них могут устареть. running сохраняется до завершения текущего задания, чтобы не допустить повторное сопоставление поверх выполняющегося refetch. При HTTP/import error очистки нет: результат доступен до refetch и после его сетевого провала. Публикация результата autoMatch перенесена внутрь существующего epgLock, чтобы успешное обновление гида не могло предшествовать публикации рассчитанных по старым данным кандидатов. Завершение autoMatch только обновляет running/error текущего состояния и не восстанавливает очищенный result. LiveScreen.autoMatch читает актуальный StateFlow при действии, а не снимок последней Composition.

Изменены только Repository (кэш/refreshEpg и публикация кэша), LiveScreen.autoMatch, EpgBindingUiTest, PLAN.md и этот отчёт. Удаление .task/HUMAN.md присутствует вне наших правок; файл не восстанавливался и удаление не включается в коммит. Исторические требования F10/следующих волн не копировались. Новый человеческий блокер отсутствует; прежнее назначение владельца A1 исполнено.

Проверка: один scoped run-3il1qnz1 на head 7b8038190f22eaf14f7e0dc0a10c59faf47f9760 с tested.patch, deadline720s, общий host-lock, no-daemon/max-workers1/Kotlin in-process, прежние heap/fork. Локальные writable Android/Gradle/Java user.home, HOME не менялся. Команда:

```sh
JAVA_HOME=/home/divarion_d/.local/share/jdk-17 ANDROID_HOME=/home/divarion_d/Android/Sdk ANDROID_USER_HOME="$PWD/.gradle/android-user-home" GRADLE_USER_HOME="$PWD/.gradle/user-home" JAVA_TOOL_OPTIONS="-Duser.home=$PWD/.gradle/java-home" tools/run-scoped-check.sh --kind host --deadline 720 --filter 'EpgBindingUiTest.successfulXmltvReplacementInvalidatesReviewCandidates + autoMatchKeepsReviewAfterRefreshFailureAndRemount' -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain :app-tv:compileDebugKotlin :app-tv:testDebugUnitTest --tests app.iptvplayer.EpgBindingUiTest.successfulXmltvReplacementInvalidatesReviewCandidates --tests app.iptvplayer.EpgBindingUiTest.autoMatchKeepsReviewAfterRefreshFailureAndRemount
```

Результат: compileDebugKotlin PASS, ровно2 теста/failures0/errors0/skipped0, exit0/234.855s. successfulXmltvReplacementInvalidatesReviewCandidates подтверждает замену one/two на three/four через реальный синтетический HTTP refresh, инвалидирование кэша, отсутствие старого диалога и только новых кандидатов при повторном сопоставлении. autoMatchKeepsReviewAfterRefreshFailureAndRemount подтверждает публикацию до ответа503, сохранение всего результата и dismissed, доступность после remount. A1 закрыт по этим host-проверкам; device PASS не заявлен.

Evidence: .gradle/scoped-check/run-3il1qnz1/{result.json,output.log,TEST-app.iptvplayer.EpgBindingUiTest.xml,source-snapshot.json,tested.patch}. SHA256 исходников после проверки совпадает; git diff --check PASS. live_descendants=[], cleanup_errors=[]. Без retry/ADB/массовых тестов/агентов/нового ревью/мержей/force/accept-wave. Далее только обычный commit/push feature/FERVOTV-12 и In Review.


## Rework P1/A0: ручной выбор после успешного refetch

Замечания обоих ревьюеров подтверждены: предыдущая инвалидация устраняла устаревшие кандидаты, но успешный refetch внутри autoMatchEpg оставлял result=null и закрывал ручной выбор. Прочитаны актуальные REWORK.md/TASK.md, log/diff F12 от базы эпики 2a958537. Повторно проверены callers кэша и autoMatchEpg; решение и задача [~] с by записаны до изменения.

Теперь autoMatchEpg после refetch под существующим epgLock возвращает текущий результат, а при его инвалидации пересчитывает только unsure через существующий EpgStore.suggestions, с прежними лимитом/порогом кандидатов. Уже привязанные к XMLTV каналы исключаются; привязка к короткому EPG сама по себе не убирает их из ручного выбора. sure и dismissed сохраняются. Новых автопривязок и сетевых циклов пересчёт не запускает. HTTP/import failure без успешного обновления сохраняет исходный результат полностью. Расчёт и публикация защищены тем же epgLock от конкурирующей замены XMLTV. Внешний refresh по-прежнему инвалидирует кэш; он не восстанавливает старые кандидаты.

Изменены Repository.autoMatchEpg, только локальный стенд/методы EpgBindingUiTest, PLAN.md и этот отчёт. Общие fixtures/LiveScreen/Activity/чужой production не менялись. Имеющаяся до хода правка .task/HUMAN.md не включается в коммит; новых требований владельцу нет.

Один scoped run-u8vpdwaq на head510ea33ba78e4103debb486b7da3205241500ad5 + tested.patch, общий host-lock, deadline720s, прежние heap/fork, no-daemon/max-workers1/in-process. Локальные writable Android/Gradle/Java homes как выше; HOME не менялся. Точная команда:

```sh
JAVA_HOME=/home/divarion_d/.local/share/jdk-17 ANDROID_HOME=/home/divarion_d/Android/Sdk ANDROID_USER_HOME="$PWD/.gradle/android-user-home" GRADLE_USER_HOME="$PWD/.gradle/user-home" JAVA_TOOL_OPTIONS="-Duser.home=$PWD/.gradle/java-home" tools/run-scoped-check.sh --kind host --deadline 720 --filter 'EpgBindingUiTest: successful refetch + external replacement + failed refetch' -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain :app-tv:compileDebugKotlin :app-tv:testDebugUnitTest --tests app.iptvplayer.EpgBindingUiTest.autoMatchKeepsFreshReviewAfterSuccessfulRefetch --tests app.iptvplayer.EpgBindingUiTest.successfulXmltvReplacementInvalidatesReviewCandidates --tests app.iptvplayer.EpgBindingUiTest.autoMatchKeepsReviewAfterRefreshFailureAndRemount
```

compileDebugKotlin PASS. Ровно3 теста PASS, failures0/errors0/skipped0:
- autoMatchKeepsFreshReviewAfterSuccessfulRefetch: опубликованы sure+unsure до HTTP; после успешного refetch сохранены sure и видимый ручной выбор, кандидаты one/two заменены на three/four.
- successfulXmltvReplacementInvalidatesReviewCandidates: внешний refresh инвалидирует старый обзор, повторное сопоставление предлагает только текущие каналы.
- autoMatchKeepsReviewAfterRefreshFailureAndRemount: весь результат доступен до refetch и после503, dismissed/remount сохранены.

Runner exit0/216.131s, live_descendants=[], cleanup_errors=[]. Evidence .gradle/scoped-check/run-u8vpdwaq/{result.json,output.log,TEST-app.iptvplayer.EpgBindingUiTest.xml,source-snapshot.json,tested.patch}. SHA256 проверенных исходников после завершения совпадает, git diff --check PASS. Повторов/ADB/полного набора/новых ревью/агентов/мержей не было. P1/A0 закрыт по host; device не заявлен. Далее обычный commit/push feature/FERVOTV-12 и In Review, не тестирование.


## Rework P1/A0: обработанный сброс во время refetch

Прочитаны новые REWORK.md/TASK.md, git log и diff от эпики 2a958537. До правок дерево содержало стороннее изменение .task/HUMAN.md; оно сохранено вне коммита. Решение и задача [~] с by сохранены до изменения. Проверены все обращения к кэшу/acceptEpgReview: callback EpgBindingDialog из LiveScreen, start/autoMatch/dismiss/refresh и потребитель EpgPendingReview.

EpgMatchReview хранит handled — ключи каналов, обработанных пользователем в данном сопоставлении. acceptEpgReview сохраняет ключ даже при result=null. Инвалидация после успешного импорта оставляет handled, пересчёт пропускает такие каналы. Окончательная публикация через StateFlow.updateAndGet повторно фильтрует по последнему handled: принятие во время расчёта/CAS не может вернуть обработанный канал. startEpgMatch создаёт новый обзор с пустым handled; новая явная проверка может снова предложить канал. Сохранены прежние ограничения кандидатов, sure/dismissed и результат при HTTP failure. Новых lock/Repository/схем/зависимостей нет.

Узкая регрессия resetDuringRefetchDoesNotRestoreHandledChannel детерминированно воспроизводит сигнал onBound сброса: после публикации результата слушатель Unconfined ждёт инвалидирования result=null на успешном HTTP refetch и вызывает тот же acceptEpgReview, проверяя, что канал остаётся непривязанным. После завершения канал не возвращается в unsure/диалог, handled содержит ключ; новый явный startEpgMatch очищает handled. Это host-проверка границы callback/кэша, не device-нажатие кнопки. Собственная coroutine слушателя завершается/cancelAndJoin в finally. Другие production/общие fixtures не менялись; локальный успешный стенд EpgBindingUiTest переиспользован двумя методами.

Один scoped run-z8mu4xfa на head12a9c9d49d998d3f3b939101086a66bd53c3ad37 + tested.patch, общий host-lock, deadline720s, прежние heap/fork, no-daemon/max-workers1/in-process. Writable Android/Gradle/Java user.home, HOME не менялся. Точная команда:

```sh
JAVA_HOME=/home/divarion_d/.local/share/jdk-17 ANDROID_HOME=/home/divarion_d/Android/Sdk ANDROID_USER_HOME="$PWD/.gradle/android-user-home" GRADLE_USER_HOME="$PWD/.gradle/user-home" JAVA_TOOL_OPTIONS="-Duser.home=$PWD/.gradle/java-home" tools/run-scoped-check.sh --kind host --deadline 720 --filter 'EpgBindingUiTest: reset during refetch + successful refetch + failed refetch' -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain :app-tv:compileDebugKotlin :app-tv:testDebugUnitTest --tests app.iptvplayer.EpgBindingUiTest.resetDuringRefetchDoesNotRestoreHandledChannel --tests app.iptvplayer.EpgBindingUiTest.autoMatchKeepsFreshReviewAfterSuccessfulRefetch --tests app.iptvplayer.EpgBindingUiTest.autoMatchKeepsReviewAfterRefreshFailureAndRemount
```

compileDebugKotlin PASS. Ровно3 теста PASS, failures0/errors0/skipped0: resetDuringRefetchDoesNotRestoreHandledChannel; autoMatchKeepsFreshReviewAfterSuccessfulRefetch; autoMatchKeepsReviewAfterRefreshFailureAndRemount. Runner exit0/243.612s, live_descendants=[], cleanup_errors=[]. Evidence .gradle/scoped-check/run-z8mu4xfa/{result.json,output.log,TEST-app.iptvplayer.EpgBindingUiTest.xml,source-snapshot.json,tested.patch}. SHA256 проверенных исходников совпадает после завершения; git diff --check PASS. P1/A0 закрыт по этим host-проверкам; device не заявлен. Без retry/ADB/полного набора/ревью/агентов/мержей. Далее commit/push feature/FERVOTV-12 и In Review.


## Rework A1/P2: сохранность передач HUMAN

Прочитаны новые REWORK.md/TASK.md, git log и diff от базы epic/FERVOTV-10@2a958537. Начальный head355c37bff6ca205a79567aa28001f5a52a59d1e7, дерево чистое. Коммит конвейера 355c37b включил ранее оставленную вне наших коммитов правку HUMAN: удалены записи эпики, оставлены два устаревших запроса о доработках F12. Оба замечания ревью приняты.

В .task/HUMAN.md восстановлен весь базовый текст из 2a958537, без изменения содержания, под заголовком сохранённых передач эпики. Префикс явно сохраняет владельцев F10/следующих волн и отличает историю от новых требований. Устаревшие блокеры F12 о refetch/сбросе удалены, вместо них указан актуальный статус с коммитами и host-evidence; device PASS не заявлен. Никакие старые задачи других владельцев не объявлены выполненными. PLAN содержит решение и запись [~]/by до изменения, затем [x].

Проверки: утверждение точного совпадения восстановленного раздела с git show 2a958537:.task/HUMAN.md PASS; git diff --check PASS. Изменены только HUMAN, PLAN и собственный отчёт; production/tests не менялись. Новых Gradle/JUnit/ADB запусков 0, counts/elapsed/cleanup тестового runner в этом ходе неприменимы. Принятые host-тесты не повторялись по разделу «Проверки» TASK.md. Дальше только обычный commit/push feature/FERVOTV-12 и In Review; новые агенты/ревью/мержи/accept-wave не запускались.
