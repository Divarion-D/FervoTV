# FERVOTV-44: фокус Live и расписания

03.12.2026. **Итог: частично.** Исходный CI-сценарий проходит на базе задачи;
правка возврата после reload и новый тест ещё не скомпилированы и не выполнены:
общий host-lock заблокировал запуск, в том числе повторное назначение после ревью.
Устройство не использовалось.

## База и причина

База задачи/эпики: `6fff232f11f62e9c88419917798fae0ee07bddc2`.
Исторический FAIL: [CI 46935116327](https://github.com/Divarion-D/FervoTV/actions/runs/46935116327),
SHA `356d94185ee355e8d06aaaf06e5c6deb9764b387`, job `143654540280`, artifact
`reports` (`15636378490`). Полный job log и JUnit прочитаны и сохранены локально.
Единственный FAIL — `LiveNavigationTest.rightOpensScheduleAndLeftReturnsToTheSameChannel`,
`ComposeTimeoutException` на строке 566: ожидание фокуса текущей передачи после Right.
Ошибки импорта fixture или Room в этом результате нет. Дерево semantics исторический
JUnit не содержал, поэтому точный порядок кадров того запуска восстановить нельзя.

В историческом приложении запрос `scheduleFocus.requestFocus()` шёл из родительского
`enterSchedule`, ошибки скрывались через `runCatching`; запрос мог опередить размещение
lazy-строк. В базе задачи уже есть `62b0673`: запрос перенесён в `ScheduleList` после
прокрутки и кадра размещения. `7366052` добавляет ожидание idle в harness, `6fff232`
сохраняет ранний Right до загрузки расписания. Эти изменения уже входят в эпику,
не перенесены из незакоммиченных изменений основного checkout.
Обязательный baseline на базе задачи: **1 PASS**, 0 skipped, exit 0. Старый CI FAIL
здесь не воспроизведён. Признаки гонки есть в коде приложения; изменение harness само
по себе не доказывает её устранение на всех устройствах/в CI.

## Изменение

`leaveSchedule` был общим обработчиком Left/Back и возвращал фокус по `focusedRow[0]`.
Пока фокус в расписании, замена Room-строк не обновляет этот индекс: он может указывать
на другой канал после вставки/перестановки. Теперь перед возвратом вызывается существующий
`repo.indexOf(currentFilter, key, occurrence)`. Номер дубликата сохраняет именно выбранную
строку при одинаковых URL. Новое пользовательское действие отменяет результат поиска.
Для удалённого канала используется прежний индекс, если строка в БД ещё существует.
После замечания A2 получаем актуальный ID через `repo.channelAt` и ждём в Paging
эту строку с `LoadState.NotLoading` до вызова `focusRow`. Ожидание ограничено 5 с;
при таймауте, отсутствии строки или отмене новым вводом расписание остаётся открытым.
Оно закрывается только после перехода фокуса в `Area.List`.

В `LiveNavigationTest` добавлен сценарий для Channel 4 с URL Channel 1: открытие расписания,
два reload с переименованием и вставкой строки, сохранение фокуса передачи, возврат Left,
затем Back к тому же дубликату. После A2 удалено ожидание появления переименованной
строки перед Left/Back: возврат запрашивается сразу после reload, пока Paging может
ещё показывать прежние строки. В исходном сценарии сохранены все assertions и добавлен
semantics dump при таймауте ожидания фокуса. Новый сценарий **не выполнен**.
`LiveParts`, `GuideGrid`, `Sections`, MainActivity, EPG и общий runner не изменялись.

## Проверки и evidence

Окружение: host Linux, Robolectric API 34, native graphics / television qualifier.
Это не телефон forced-TV и не аппаратная TV-приёмка. Перед командами задавались:

```bash
export GRADLE_USER_HOME="$PWD/.gradle/user-home"
export JAVA_HOME=/home/divarion_d/.local/share/jdk-17
export ANDROID_HOME=/home/divarion_d/Android/Sdk
export JAVA_TOOL_OPTIONS="-Duser.home=$PWD/.gradle/test-home -Dmaven.repo.local=/home/divarion_d/.m2/repository"
```

Оба запуска использовали `tools/run-scoped-check.sh --deadline 720 --filter <фильтр> --`
и `./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process
--console=plain :app-tv:testDebugUnitTest --tests <фильтр>`.

| Фильтр | Результат |
| --- | --- |
| `app.iptvplayer.LiveNavigationTest.rightOpensScheduleAndLeftReturnsToTheSameChannel` | baseline: exit 0, 228.213 с, 1 тест / 0 failures / 0 errors / 0 skipped; транзитивная Kotlin-компиляция базы PASS. Runner `run-iagcjn3x`. |
| `app.iptvplayer.LiveNavigationTest.scheduleReturnsToTheSameDuplicateAfterReloadWithLeftAndBack` | до изменения приложения: BLOCKED, exit 124 через 30.046 с ожидания lock. Runner `run-2of2g9g2`: output.log пуст, Gradle не запущен, JUnit не создан. |

Оба runner: `live_descendants=[]`, `cleanup_errors=[]`. По docs/TESTING.md после
таймаута повтор и следующие тесты остановлены. Это не FAIL приложения и не подтверждение
red/green нового сценария. `git diff --check` и `git diff --cached --check`: PASS.

При доработке после ревью выполнена попытка обязательного запуска обоих классов:

```bash
tools/run-scoped-check.sh --deadline 720 --filter 'app.iptvplayer.LiveNavigationTest,app.iptvplayer.ActivityGuideClockTest' -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain :app-tv:testDebugUnitTest --tests app.iptvplayer.LiveNavigationTest --tests app.iptvplayer.ActivityGuideClockTest
```

Runner `run-747kcaul`, база `c1568fc024ad0426b33439bcdf1a083f3385286f` с рабочими
изменениями: **BLOCKED**, exit 124, 30.100 с; `output.log` пустой, Gradle не запущен,
0 выполненных тестов, JUnit отсутствует, `live_descendants=[]`, `cleanup_errors=[]`.
После этого добавлено условие закрытия только при `Area.List`; оно также не проверено.
Повторов после таймаута не было. Остаток прежний: транзитивная компиляция итоговых
исходников, JUnit обоих классов и успешный cleanup после освобождения lock.
Локальные evidence (вся `.task-conveyor` исключена из Git по указанию владельца):

- `.task-conveyor/task/F44-evidence/ci-job.log` и `ci-reports/app-tv/build/test-results/testDebugUnitTest/TEST-app.iptvplayer.LiveNavigationTest.xml`;
- `.task-conveyor/task/F44-evidence/baseline/{output.log,result.json,TEST-app.iptvplayer.LiveNavigationTest.xml}`;
- `.task-conveyor/task/F44-evidence/lock-blocked/{output.log,result.json}`.
- `.task-conveyor/task/F44-evidence/rework/{output.log,result.json}`.

Хеши изменённых исходников, к которым относится непроверенный остаток:

- `LiveScreen.kt`: `680bc1314f48aa64e19fe20a5392a9b5a0fa90028283c4cd977afceca129d1ed`;
- `LiveNavigationTest.kt`: `df70bb5d2014dc8d8f93cfe986722895bc19f335c69acae8595d623154ffc866`.

## Сохранность исторических evidence (P2/A2)

Папка `.task-conveyor` остаётся локальной по прямому указанию владельца. Старые
материалы не исчезли из истории Git: все markdown-ссылки на них в `P0_P3_BACKLOG.md`,
`spec/15-player.md` и `spec/30-ui-navigation.md` заменены на неизменяемые blob-ссылки
коммита `6fff232f11f62e9c88419917798fae0ee07bddc2`. Наличие каждого целевого blob
проверено через `git cat-file -e`. Внутренние относительные ссылки архивных отчётов
открываются в том же сохранённом дереве, включая
[A1 baseline/result.json](https://github.com/Divarion-D/FervoTV/blob/6fff232f11f62e9c88419917798fae0ee07bddc2/.task-conveyor/task/F22-A1-evidence/baseline/result.json).
В этих трёх документах изменены только адреса ссылок; ID, статусы и результаты не менялись.

## Требования и границы приёмки

| ID | Статус этой итерации | Доказательство и остаток |
| --- | --- | --- |
| LIVE-007 | частично | Baseline Right → текущая передача → tick → Left: host PASS на базе. Reload/Back/дубликаты на новом коде не проверены. |
| LIVE-021 | частично | Новый код не меняет CH±; целевой класс целиком не выполнен. |
| EPG-006 | частично | Меню будущей передачи этой итерацией не проверено; напоминания/запись остаются за поздними фазами. |
| EPG-008/009 | частично | GuideGrid не изменён; ActivityGuideClockTest не выполнен. Нет новой приёмки сетки и Day/Now. |
| UI-007/010/011 | частично | В baseline проверены hint и фокус Live; полный возврат после reload и остальные поверхности ещё не проверены. |

Общие статусы спецификации и roadmap не повышены: подзадача владеет этим отчётом;
финализатор синхронизирует фазу после объединения волн. ADB отложен до волны 2;
physical TV, большие EPG, кадровые критерии, полный suite и повторная сверка Projects
пропущены согласно TASK. Повторный CI итогового SHA остаётся за ревью конвейера.
