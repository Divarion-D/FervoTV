# FERVOTV-21: текущие блокеры

- Арбитру после host-окна F20: назначить только scoped compile `CatalogPerformanceUiTest.kt` с прежними UiFixtures/UiTestPackage (deadline<=720с, общий host-lock). Новый REWORK P2/A2 изменил границу first_screen_ms; прошлый compile PASS run-hqj28zn3 относится к предыдущей версии. Новая нагрузка F21 запрещена последним назначением host-окна F20, явной обратной передачи пока нет; поэтому compile текущего изменения BLOCKED, повтор неизменённых fixture tests не нужен. Команда и границы в конце `.task/F21-CHECK.md`.
- Арбитру после завершения F20: явно передать F21 свободный телефон и его ANDROID_SERIAL со статусом device в порядке serial-lock F20 → F21. По сообщению арбитра SDK `adb devices -l` пуст; подключение уже передано владельцу через F20, повторного запроса от F21 нет. До явной передачи F21 не запускает ADB/device-нагрузку, даже если устройство появится. Для F21 также остаётся назначить владельца bounded запуска с input/catalogRunId и deadline600с больших ступеней (TERM/KILL20, cleanup): общий runner допускает300с и не передаёт нужные аргументы, его изменение вне scope F21. Нужны последовательные small→medium→large и отдельно small→xmltv; после отказа следующую ступень не запускать. Phone touch/forced-TV и import/search/page/frame metrics BLOCKED; поиск <200мс сохранён. Протокол: `.task/F21-CHECK.md`.

Исторические поручения F19/F10/F11–F16 вынесены без изменения байтов в [архив](F21-INHERITED-HUMAN.md), источник — база `5728f0761470692823d82d66ec81fe8b81ab26e8`. Они не являются scope или новым PASS F21. Поручение владельцу об отзыве PAT не закрыто и остаётся в F31; действий с секретами/настройками F21 не выполняет.

Расхождение спецификации не является новым запросом владельцу: F21 использует конкретный EPG-003 (XML300000000 байт распакованного входа), сохраняет XML/gzip размеры и не запускает вариант300МБ gzip. Расхождение с roadmap описано в отчёте.

## Исполненное host-назначение арбитра 30.11, 15:35

Сейчас review running; nonblocking `flock -n /tmp/fervotv-p0p3-host.lock true` вернул exit1: свободного host-окна нет, Python/Gradle не запускались. После вердикта назначен один host-проход владельцу F21: сначала успешный nonblocking preflight общего lock, затем существующий scoped runner с единым deadline720с и `.gradle/scoped-check/f21-check.sh` из F21-CHECK.md (Python fixture tests, затем compile только CatalogPerformanceUiTest с необходимыми sharedUiTest helpers). Если preflight занят — нагрузку не запускать; при timeout/OOM не повторять. Сохранить HEAD/result/JUnit/cleanup. Назначение не разрешает device-прогон и не закрывает отдельный device-контракт/serial. Успешный preflight не резервирует lock: runner обязан самостоятельно взять общую блокировку.


Host-назначение выполнено в текущем REWORK: nonblocking preflight exit0; `run-tjz8gm_x` выполнил3 fixture tests PASS/0 skip за0.006с, затем wrapper остановился до Gradle из-за незаданного JAVA_HOME (общий exit1/0.170с). Подставлен существующий JDK из Makefile; только оставшаяся компиляция, без повтора тестов: `run-hqj28zn3` PASS, exit0/168.5с, deadline600с, один реальный Gradle. Оба runner завершены, `live_descendants=[]`, `cleanup_errors=[]`. Host-поручение закрыто; новых host-запусков не требуется. Device-поручение выше остаётся открытым; никакие historical/device/TV PASS из этого не следуют. Подробнее `.task/F21-CHECK.md`.


## Передача host-окна F21 → F20

На момент нового назначения арбитра F21 уже завершил bounded `run-hqj28zn3`: exit0,168.5с, `live_descendants=[]`, `cleanup_errors=[]`; runner вернул конечный результат и завершился. При штатном выходе runner его fd/flock освобождены, F21 общую блокировку больше не удерживает. Evidence: `.gradle/scoped-check/run-hqj28zn3/result.json`. Это факт освобождения со стороны F21, не новая проверка текущего владельца lock.

Новых host-нагрузок F21 после этого не начинать. Следующее host-окно назначено арбитром F20: один `compileUiTestAndroidTestKotlin` финального HEAD F20; F21 не запускает его и не останавливает чужие процессы. Device-очередь сохраняется F20 → F21 с явной передачей свободного телефона. Новых тестов/Gradle/ADB в этом уточнении нет.
- 30.11, 15:49 Арбитр не справился (пункты «нужен человек» у арбитра FERVOTV-21; одно и то же действие 2 раза подряд), пробовал: сообщение агенту ×3. FERVOTV-21: пункты «нужен человек» (от агента) — твои, разбери сам: «Арбитру после host-окна F20: назначить только scoped compile `CatalogPerformanceUiTest.kt` с прежними UiFixtures/UiTestP». Разберись и нажми «сделано» — арбитр снова возьмётся за ключ

## Интеграция W2 в F17

F20/F21 объединены по новому merge-only назначению; это не финализация и не закрытие текущих пунктов F21 выше. Входящий HUMAN F21 сохранён; исторический F19-host остаток уже закрыт отдельным run-ffofluj5 (5/5 PASS) в [F19-CHECK.md](F19-CHECK.md). История F10/F11–F16 отдельно в F17-HUMAN-HISTORY.md, HUMAN-ARCHIVE.md и F21-INHERITED-HUMAN.md. Единственное текущее поручение PAT открыто за владельцем в [F31-CHECK.md](F31-CHECK.md#pat-owner-action); подтверждения нет. Новые Gradle/ADB/device/accept-wave/final-review/master не запускались. Приёмку W2 повторит владелец из конвейера.
