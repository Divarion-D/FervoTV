- Арбитру назначить compileDebugKotlin и LibraryManagementUiTest (5 сценариев) через bounded runner после освобождения общего `/tmp/fervotv-p0p3-host.lock`. Rework-попытка на HEAD 171835be854233a1970e5d8b0a459f0414a69a13 + исправление A0/P1 завершилась exit 124 через 30.034 s ожидания lock: Gradle не запускался, 0 тестов, cleanup чистый. Evidence: `/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER-TASKS/FERVOTV-18/.gradle/scoped-check/run-2j56et0x/result.json`. Повтор нагрузки после таймаута запрещён; compile/host PASS пока не подтверждены, включая новый пультовый тест. Предыдущая попытка run-q2s_438c также не запускала Gradle.

- Арбитру выделить отдельный scope на общий paged reorder API, если требуется перемещение более 2000 элементов: существующий ReorderMode держит полный черновик, Repository предоставляет только firstVod/reorderVod с полным списком. FERVOTV-18 ограничивает чтение 2001 строкой и отклоняет такой reorder целиком; каталог продолжает работать через Paging. Shared core/ReorderMode здесь менять запрещено.

## Актуальный остаток после первой доработки четырёх FAIL

Результат run-ilwl5b6f на23405a9 + test-only diff: compile PASS;4 tests:2 PASS/2 FAIL/0 skip, exit1/118.602s, cleanup чистый. Прежнее общее ожидание проверки заменено фактическими результатами ниже.

- Закрыты только episodeGridKeepsSeasonProgressHiddenAndBackAcrossReopen и oversizedOrderIsRejectedWithoutSavingAPartialList: оба полностью PASS. Narrow remote исторически PASS, не повторялся.
- Арбитру назначить разбор остатка hiddenMovie...:224/helper71 — после успешно проверенных Hide/исчезновения/поиска/коллекции не найден UI-пункт Show hidden. Отсутствие lazy-узла не объявляется дефектом product; восстановление не подтверждено. Повтор нагрузки без нового назначения не выполняется.
- Арбитру назначить разбор остатка collectionAndCategoryOrder...:182 — Save подборок/категорий проверены, после вызова Activity.onBackPressedDispatcher reorder Dialog остался открыт5s. Проверить доставку Back именно в окно Dialog; отмена черновика/итоговый Save элементов ещё не подтверждены. Product-код без доказанной причины не менялся.

Evidence: `/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER-TASKS/FERVOTV-18/.gradle/scoped-check/run-ilwl5b6f/TEST-app.iptvplayer.LibraryManagementUiTest.xml`; подробности в REPORT.md. Предел2000 не расширялся, paged reorder API не назначен.

## Актуальный остаток после повторного ревью P2/A2

Оба пункта остаются открыты: run-jjvmq3j1, HEAD b7b838a + test-only diff, compile PASS,2 tests:0 PASS/2 FAIL/0 skip, exit1/476.703s, cleanup чистый.

- Арбитру назначить диагностику открытия overlay меню Shelf после Hide: helper ждёт Rename collection5000ms, но узел не появляется; performScrollToNode до Show hidden ещё не достигнут. Прямыми Repository-вызовами UI-действия не заменять; отсутствие узла не объявлять дефектом хранения.
- Арбитру назначить отдельную ограниченную диагностику OOM сценария порядка: ShadowTrace.endSection/ArrayDeque.grow в Compose Recomposer/TestMonotonicFrameClock. Новая доставка KEYCODE_BACK в открытый Dialog не дала подтверждённой отмены; строка возникновения OOM в тесте неизвестна. После OOM новых запусков нет, heap не повышался.

Evidence: `/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER-TASKS/FERVOTV-18/.gradle/scoped-check/run-jjvmq3j1/TEST-app.iptvplayer.LibraryManagementUiTest.xml`; точная команда/остатки в REPORT.md. Это заменяет прежние точки отказа после первой доработки; восстановление и отмена всё ещё не приняты.

## Актуальный остаток: новое ревью, run-1qr46pqz

Оба замечания остаются открыты. На HEAD9519741 + test-only изменения меню Shelf переведено на подтверждённый фокус+Menu, Back — на dispatcher ComponentDialog; product не менялся. Compile PASS, runner exit124/241.017s по дедлайну240, cleanup чистый. HiddenMovie снова FAIL ожидания Rename collection; второй метод не завершён, текущего JUnit нет, итоговые counts/skips неизвестны. Прежний OOM здесь не повторился до дедлайна, это не PASS и не исправление OOM.

- Арбитру назначить дальнейшую диагностику открытия Shelf: отсутствие Rename collection сохраняется при обоих драйверах (touch и Menu); причина не доказана. Нужен снимок semantics сразу после открытия, с немедленной записью в файл.
- Арбитру назначить ограниченную диагностику точки остановки порядка с файловыми checkpoints до/после Back, закрытия Dialog, восстановления фокуса и последнего Save. System.err в Gradle буферизовался и был потерян при timeout; эти временные логи удалены. Без нового назначения повтор нагрузки после timeout не выполняется, heap повышать не требуется.

Evidence: `/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER-TASKS/FERVOTV-18/.gradle/scoped-check/run-1qr46pqz/result.json`; подробности и точная команда в REPORT.md. Более ранние пункты истории не закрывают эти два остатка.

## Актуальный остаток после файловой диагностики

- **Закрыто:** восстановление фильма (Rename collection/Show hidden). run-kmt_ur0z: compile PASS,1 test PASS/0 skipped, exit0/73.428s, cleanup чистый. Snapshot доказал, что инъекция Menu не открывала overlay; UI-семантика OnLongClick по существующему host-паттерну открыла меню, полный исходный сценарий прошёл. Аппаратный Menu не проверялся.
- **Открыто, арбитру:** назначить разбор повторного menu("Alpha") после успешной отмены reorder, не повторять диагноз Back. run-wllzsmck остановлен по deadline180: exit124/180.934s, cleanup чистый. events.txt содержит Back after, wait closed after, assert cancelled draft after и затем последнюю запись order item menu before; после этого нет завершения menu. Нужно различить waitFor/performScrollTo/touch longClick в этом вызове и завершить финальный Save. Причина product/OOM пока не доказана. После timeout повторной нагрузки нет; новые запуски требуют назначения.

Evidence: `/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER-TASKS/FERVOTV-18/.gradle/scoped-check/run-wllzsmck/diagnostics/events.txt`; PASS JUnit: `/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER-TASKS/FERVOTV-18/.gradle/scoped-check/run-kmt_ur0z/TEST-app.iptvplayer.LibraryManagementUiTest.xml`. Предыдущие записи HUMAN — история, актуален один остаток выше.

## Актуальный остаток: проверка устранённой лишней прокрутки

- Замечание о смешивании events.txt устранено и подтверждено артефактом run-y7usyx6m: файл очищается в начале теста и содержит только текущий order start/этапы.
- Арбитру назначить **проверочный** compile + только collectionAndCategoryOrderSaveWhileBackDiscardsItemDraft после текущего исправления. Диагностика установила точку: после успешной отмены и waitFor Alpha зависает performScrollTo; до OnLongClick тест не доходит. Прокрутка заменена на assertIsDisplayed, UI OnLongClick и все проверки Save/порядка сохранены. Финальное изменение не запускалось: diagnostic run завершился timeout180, exit124/180.994s; TASK запрещает автоматическую повторную нагрузку. Cleanup чистый. Root point установлен; новый общий разбор Back/поддержка >2000 не нужны. Весь метод и финальный Save до PASS не закрывать.

Evidence: `/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER-TASKS/FERVOTV-18/.gradle/scoped-check/run-y7usyx6m/diagnostics/events.txt`, диагностический diff в tested.patch. Старые HUMAN-пункты про неизвестное меню и Back — история; актуален только проверочный шаг выше.
