- Арбитру назначить compileDebugKotlin и LibraryManagementUiTest (5 сценариев) через bounded runner после освобождения общего `/tmp/fervotv-p0p3-host.lock`. Rework-попытка на HEAD 171835be854233a1970e5d8b0a459f0414a69a13 + исправление A0/P1 завершилась exit 124 через 30.034 s ожидания lock: Gradle не запускался, 0 тестов, cleanup чистый. Evidence: `/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER-TASKS/FERVOTV-18/.gradle/scoped-check/run-2j56et0x/result.json`. Повтор нагрузки после таймаута запрещён; compile/host PASS пока не подтверждены, включая новый пультовый тест. Предыдущая попытка run-q2s_438c также не запускала Gradle.

- Арбитру выделить отдельный scope на общий paged reorder API, если требуется перемещение более 2000 элементов: существующий ReorderMode держит полный черновик, Repository предоставляет только firstVod/reorderVod с полным списком. FERVOTV-18 ограничивает чтение 2001 строкой и отклоняет такой reorder целиком; каталог продолжает работать через Paging. Shared core/ReorderMode здесь менять запрещено.

## Актуальный остаток после первой доработки четырёх FAIL

Результат run-ilwl5b6f на23405a9 + test-only diff: compile PASS;4 tests:2 PASS/2 FAIL/0 skip, exit1/118.602s, cleanup чистый. Прежнее общее ожидание проверки заменено фактическими результатами ниже.

- Закрыты только episodeGridKeepsSeasonProgressHiddenAndBackAcrossReopen и oversizedOrderIsRejectedWithoutSavingAPartialList: оба полностью PASS. Narrow remote исторически PASS, не повторялся.
- Арбитру назначить разбор остатка hiddenMovie...:224/helper71 — после успешно проверенных Hide/исчезновения/поиска/коллекции не найден UI-пункт Show hidden. Отсутствие lazy-узла не объявляется дефектом product; восстановление не подтверждено. Повтор нагрузки без нового назначения не выполняется.
- Арбитру назначить разбор остатка collectionAndCategoryOrder...:182 — Save подборок/категорий проверены, после вызова Activity.onBackPressedDispatcher reorder Dialog остался открыт5s. Проверить доставку Back именно в окно Dialog; отмена черновика/итоговый Save элементов ещё не подтверждены. Product-код без доказанной причины не менялся.

Evidence: `/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER-TASKS/FERVOTV-18/.gradle/scoped-check/run-ilwl5b6f/TEST-app.iptvplayer.LibraryManagementUiTest.xml`; подробности в REPORT.md. Предел2000 не расширялся, paged reorder API не назначен.
