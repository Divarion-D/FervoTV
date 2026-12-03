# FERVOTV-45 — XMLTV, привязки, сдвиги и short Xtream EPG

Дата: 03.12.2026. Ветка: `feature/FERVOTV-45`.
База: `6fff232f11f62e9c88419917798fae0ee07bddc2`.
Режим: только host (Robolectric), синтетические loopback HTTP-источники.
Итог P1: **частично**. Этот отчёт не означает device/TV или provider-приёмку.

## Изменение

`parseXmltv` проверяет корень `<tv>` до передачи каналов в импорт. Ранее HTML/XML-страница
ошибки с HTTP 200 могла успешно завершить импорт с нулём передач и удалить прошлую программу.
Теперь неподходящий корень/пустой ответ даёт `XmlPullParserException`; `EpgStore` очищает staging,
а Repository сохраняет статус ошибки без замены последнего успешного телегида.
`<tv/>` остаётся допустимым пустым XMLTV. Потоковое чтение, gzip-sniffing и обработка повреждений
внутри XMLTV сохранены. Схема БД, алгоритм подбора, сетка и Live/Activity не изменены.

## Требования и evidence

| ID | Проверяемый контракт | Точечные тесты | Статус / открытый остаток |
| --- | --- | --- | --- |
| EPG-001 | Add/edit/UA/расписание, ручной HTTP refresh, ошибка с сохранением прошлой программы | `EpgSettingsUiTest.touchCrudScheduleAndCancelledDeletion`, `manualGzipRefreshRejectsHtmlAndKeepsGuide`, `displaysUnmatchedAndFailedRefreshKeepsPreviousGuide` | Частично: host-результат ниже; сквозной экранный маршрут — волна 2 |
| EPG-002 | Реальный контракт `get_short_epg`, stream_id/limit=10, base64, запись и чтение программы, немедленные повторы подавляются после непустого/пустого ответа и HTTP 503 | `EpgBindingUiTest.nonemptyShortEpgIsDecodedStoredAndThrottled`, `emptyShortEpgIsThrottled`, `failedShortEpgIsThrottled`, `cancelledShortEpgDoesNotWriteOrRequestAgain` | Частично: синтетический сервер; реальный разрешённый Xtream и экранное отображение не проверены |
| EPG-003 | gzip по содержимому, отбор передач нужных каналов, диапазон 1/14 дней, пропуск передачи с битой датой, старые данные до конца импорта; отклонение не-XMLTV | `EpgStoreTest.smallGzipSkipsBrokenProgrammeAndFiltersChannelsAndDays`, `nonXmltvResponseKeepsPreviousGuide`, `oldGuideStaysUntilTheImportEnds`, `importBindsChannelsAndShowsNowAndNext`; `XmltvTest` | Частично: малая fixture; 300 МБ/50 тыс. каналов и ресурсы приставки — FERVOTV-32. Прежний нагрузочный FAIL FERVOTV-21 не отменён |
| EPG-004 | Ручная привязка важнее автоматической, logo, сохранность после refresh, сброс к автоматической | `EpgBindingUiTest.manualLogoShiftAndReset`; `EpgStoreTest.userBindingSurvivesRefresh`, `reviewDoesNotBindAmbiguousShortGuideAndManualSurvivesRefresh` | Частично: device-маршрут — волна 2; изоляция профилей PROF-001 — поздняя фаза |
| EPG-005 | Сомнительная пара требует явного выбора; отмена, актуализация кандидатов, review после remount, успешного/ошибочного refetch | `EpgBindingUiTest.reviewRequiresExplicitChoiceAndCancelKeepsUnbound`, `successfulXmltvReplacementInvalidatesReviewCandidates`, `autoMatchKeepsFreshReviewAfterSuccessfulRefetch`, `resetDuringRefetchDoesNotRestoreHandledChannel`, `autoMatchKeepsReviewAfterRefreshFailureAndRemount` | Частично: сквозной маршрут — волна 2. Подбор не менялся, повторный замер 400 / 5 с не назначался |
| EPG-007 | Канал > источник (включая явный 0) > общий, сохранность после refresh, шаг 15 минут, ±840 и возврат к наследованию | `EpgStoreTest.timeShift`; `EpgSettingsUiTest.globalSettingsWorkBeforeRepositoryIntegration`, `remoteChangesGlobalShiftAndSourceCanInheritAgain`; `EpgBindingUiTest.channelShiftLowerBoundaryAndInheritance`, `channelShiftUpperBoundaryAndInheritance` | Частично: полный device-маршрут — волна 2 |

Текущая политика прошлого в ядре: `max(6 часов, глубина архива)` (`Defaults.EPG_PAST_MS`).
Это не подтверждает более строгую формулировку EPG-003 «прошедшие передачи только у каналов с архивом».
Пропуск передачи с невалидной датой не доказывает восстановление после произвольного разрушения XML:
фатальная ошибка после прочитанного префикса сохраняет префикс согласно существующей политике импорта.

## Проверки

### Доработка по замечаниям P2 и A2

Проверен коммит `8c066b813acb8c6f538c4a1565e2f158dd6acaef` без изменений кода.
Замечание обоих ревьюеров о невыполненных компиляции и host-тестах **закрыто**:
**33 теста PASS, 0 failures, 0 errors, 0 skipped**. После проверки изменён только этот отчёт;
производственный код и тесты остались теми же.

| Scoped run | Результат | Время | JUnit |
| --- | --- | --- | --- |
| `run-aj_1s35m` | Прерван SIGTERM, exit 143; до тестов не дошёл | 284.323 с | 0 выполнено; не PASS, причина сигнала не установлена |
| `run-4gqlhuo8` | PASS, exit 0 | 118.251 с | `EpgStoreTest`: 7; `XmltvTest`: 5; ошибок и пропусков нет |
| `run-gu9zmpwo` | PASS, exit 0 | 240.328 с | `EpgBindingUiTest`: 12; `EpgSettingsUiTest`: 9; ошибок и пропусков нет |

После SIGTERM общий пакет разделён на два последовательных запуска: `:core:testDebugUnitTest`
с теми же восемью фильтрами и `:app-tv:testDebugUnitTest` с теми же двумя фильтрами из команды ниже.
Оба — через штатный scoped runner с общим host-lock, deadline 720 с каждый, без увеличения heap
и без расширения набора тестов. Kotlin-компиляция `core`/`app-tv` и их unit-тестов **PASS**
(`compileDebugKotlin`, `compileDebugUnitTestKotlin`); прежние предупреждения в плеере/его тестах
не менялись. У всех трёх runner `live_descendants=[]`, `cleanup_errors=[]`.

Evidence: `.gradle/scoped-check/<run>/result.json` и `output.log`.
JUnit: `core/build/test-results/testDebugUnitTest/TEST-app.iptvplayer.core.{db.EpgStoreTest,epg.XmltvTest}.xml`
и `app-tv/build/test-results/testDebugUnitTest/TEST-app.iptvplayer.{EpgBindingUiTest,EpgSettingsUiTest}.xml`.
Копии metadata, логов и четырёх JUnit сохранены локально в
`.task-conveyor/task/F45-evidence/rework/<run>/`.

`git diff --check`: PASS. Host-остаток удалён из локального HUMAN.md; разрешённый реальный
Xtream остаётся отдельным provider-остатком. Общая приёмка P1 остаётся **частичной**.

### История первого хода

Первый запуск `EpgStoreTest.nonXmltvResponseKeepsPreviousGuide`:
`tools/run-scoped-check.sh --deadline 720 --filter EpgStoreTest.nonXmltvResponseKeepsPreviousGuide -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain :core:testDebugUnitTest --tests app.iptvplayer.core.db.EpgStoreTest.nonXmltvResponseKeepsPreviousGuide`.

**BLOCKED**: общий host-lock занят, exit 124 через 30.053 с; Gradle не запущен, выполнено 0 тестов.
Evidence: `.gradle/scoped-check/run-d191pck9/result.json`, `output.log`.
Cleanup: `live_descendants=[]`, `cleanup_errors=[]`. Это не падение теста и не red-before-fix evidence.

Итоговый пакет после отдельного ограниченного ожидания освобождения lock также **BLOCKED**:
exit 124 через 30.049 с, Gradle не запущен, выполнено 0 тестов.
Evidence: `.gradle/scoped-check/run-slx0qt3y/result.json`, `output.log`.
Cleanup: `live_descendants=[]`, `cleanup_errors=[]`. В первом ходе компиляция и host-тесты
не были проверены; это ограничение снято двумя успешными прогонами при доработке выше.
Новая регрессия до правки не запускалась.

### Команда проверенного набора

Общий пакет; при доработке выполнен двумя последовательными прогонами, разделёнными по модулю
на границе `:app-tv:testDebugUnitTest` (окружение: `JAVA_HOME=/home/divarion_d/.local/share/jdk-17`,
`ANDROID_HOME=/home/divarion_d/Android/Sdk`, `GRADLE_USER_HOME=$PWD/.gradle/user-home`,
`JAVA_TOOL_OPTIONS=-Duser.home=$PWD/.gradle/java-home`; локальная `.m2` указывает на готовый Robolectric cache):

```sh
tools/run-scoped-check.sh --deadline 720 \
  --filter 'XmltvTest;EpgStoreTest[7 small methods];EpgSettingsUiTest;EpgBindingUiTest' -- \
  ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain \
  :core:testDebugUnitTest \
  --tests app.iptvplayer.core.epg.XmltvTest \
  --tests app.iptvplayer.core.db.EpgStoreTest.nonXmltvResponseKeepsPreviousGuide \
  --tests app.iptvplayer.core.db.EpgStoreTest.smallGzipSkipsBrokenProgrammeAndFiltersChannelsAndDays \
  --tests app.iptvplayer.core.db.EpgStoreTest.importBindsChannelsAndShowsNowAndNext \
  --tests app.iptvplayer.core.db.EpgStoreTest.oldGuideStaysUntilTheImportEnds \
  --tests app.iptvplayer.core.db.EpgStoreTest.timeShift \
  --tests app.iptvplayer.core.db.EpgStoreTest.userBindingSurvivesRefresh \
  --tests app.iptvplayer.core.db.EpgStoreTest.reviewDoesNotBindAmbiguousShortGuideAndManualSurvivesRefresh \
  :app-tv:testDebugUnitTest \
  --tests app.iptvplayer.EpgSettingsUiTest --tests app.iptvplayer.EpgBindingUiTest
```

Сводка и metadata двух ранних BLOCKED-запусков сохранены локально в
`.task-conveyor/task/F45-evidence/`; они сохранены как история и не подменяют новые PASS.

Пропущены согласно TASK: ADB до волны 2, полный suite, большой XMLTV, эмуляторы, TV,
поздние функции, повторная сверка Projects. `XtreamTest` не назначался заново: Xtream-парсер не менялся;
новые short EPG сценарии используют его через настоящий Repository/HTTP/Room.

## Граница документации

Назначенный этой подзадаче документ — `docs/P1_EPG_HOST.md`; ID, поведение, результаты и остатки
синхронизированы здесь. Общая спецификация `docs/spec/12-epg.md`, roadmap и итог P1 оставлены
финализатору эпики по правилу ownership. Ни один общий статус не повышен.
