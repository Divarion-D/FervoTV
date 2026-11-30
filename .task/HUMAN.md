# FERVOTV-21: текущие блокеры

- Арбитру: назначить явный ANDROID_SERIAL со статусом device и владельца serial-lock, а также владельца bounded device-запуска с передачей input/catalogRunId и deadline600с для больших ступеней (TERM/KILL20, cleanup). Общий runner допускает только300с и не передаёт нужные аргументы; его изменение вне scope F21. Нужны последовательные small→medium→large и отдельно small→xmltv; после отказа следующую ступень не запускать. Phone touch/forced-TV и import/search/page/frame metrics пока BLOCKED; поиск <200мс сохранён. Протокол: `.task/F21-CHECK.md`.

Исторические поручения F19/F10/F11–F16 вынесены без изменения байтов в [архив](F21-INHERITED-HUMAN.md), источник — база `5728f0761470692823d82d66ec81fe8b81ab26e8`. Они не являются scope или новым PASS F21. Поручение владельцу об отзыве PAT не закрыто и остаётся в F31; действий с секретами/настройками F21 не выполняет.

Расхождение спецификации не является новым запросом владельцу: F21 использует конкретный EPG-003 (XML300000000 байт распакованного входа), сохраняет XML/gzip размеры и не запускает вариант300МБ gzip. Расхождение с roadmap описано в отчёте.

## Исполненное host-назначение арбитра 30.11, 15:35

Сейчас review running; nonblocking `flock -n /tmp/fervotv-p0p3-host.lock true` вернул exit1: свободного host-окна нет, Python/Gradle не запускались. После вердикта назначен один host-проход владельцу F21: сначала успешный nonblocking preflight общего lock, затем существующий scoped runner с единым deadline720с и `.gradle/scoped-check/f21-check.sh` из F21-CHECK.md (Python fixture tests, затем compile только CatalogPerformanceUiTest с необходимыми sharedUiTest helpers). Если preflight занят — нагрузку не запускать; при timeout/OOM не повторять. Сохранить HEAD/result/JUnit/cleanup. Назначение не разрешает device-прогон и не закрывает отдельный device-контракт/serial. Успешный preflight не резервирует lock: runner обязан самостоятельно взять общую блокировку.


Host-назначение выполнено в текущем REWORK: nonblocking preflight exit0; `run-tjz8gm_x` выполнил3 fixture tests PASS/0 skip за0.006с, затем wrapper остановился до Gradle из-за незаданного JAVA_HOME (общий exit1/0.170с). Подставлен существующий JDK из Makefile; только оставшаяся компиляция, без повтора тестов: `run-hqj28zn3` PASS, exit0/168.5с, deadline600с, один реальный Gradle. Оба runner завершены, `live_descendants=[]`, `cleanup_errors=[]`. Host-поручение закрыто; новых host-запусков не требуется. Device-поручение выше остаётся открытым; никакие historical/device/TV PASS из этого не следуют. Подробнее `.task/F21-CHECK.md`.
