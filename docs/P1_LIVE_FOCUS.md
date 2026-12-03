# FERVOTV-44: фокус Live и расписания

03.12.2026. **Итог задачи: закрыто в пределах обязательных host-проверок. P1 частично.**
Итоговые LiveNavigationTest и ActivityGuideClockTest: 39 PASS, 0 FAIL, 0 skipped;
Kotlin-компиляция и cleanup PASS. Устройство не использовалось; повторный CI и
приёмка на телефоне/TV остаются отдельными этапами.

Дополнительная передача F45 ниже проверяется отдельно: прежние 39 PASS не закрывают
её device FAIL и недостигнутые проверки cooldown.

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
эту строку с `LoadState.NotLoading` до вызова `focusRow`. Ожидание ограничено 5 с.
В следующем раунде P1/A0 снята блокировка выхода: при `LoadState.Error`, таймауте
или отсутствии строки расписание закрывается, а фокус переводится на доступное поле
поиска, если не удалось вернуться в список. Успешная загрузка сохраняет возврат
к исходному каналу; новый ввод отменяет старый асинхронный запрос. Лимит охватывает
также поиск позиции и чтение строки в БД.

В `LiveNavigationTest` добавлен сценарий для Channel 4 с URL Channel 1: открытие расписания,
два reload с переименованием и вставкой строки, сохранение фокуса передачи, возврат Left,
затем Back к тому же дубликату. После A2 удалено ожидание появления переименованной
строки перед Left/Back: возврат запрашивается сразу после reload, пока Paging может
ещё показывать прежние строки. В исходном сценарии сохранены все assertions и добавлен
semantics dump при таймауте ожидания фокуса. Сценарий reload/Left/Back **PASS** в итоговом прогоне.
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
На том назначении проверки после таймаута остановлены. Блокер host-lock снят на
следующем назначении; итоговый успешный прогон приведён ниже. Эти ранние результаты
сохранены как история, а не как текущий статус проверки.
Локальные evidence (вся `.task-conveyor` исключена из Git по указанию владельца):

- `.task-conveyor/task/F44-evidence/ci-job.log` и `ci-reports/app-tv/build/test-results/testDebugUnitTest/TEST-app.iptvplayer.LiveNavigationTest.xml`;
- `.task-conveyor/task/F44-evidence/baseline/{output.log,result.json,TEST-app.iptvplayer.LiveNavigationTest.xml}`;
- `.task-conveyor/task/F44-evidence/lock-blocked/{output.log,result.json}`.
- `.task-conveyor/task/F44-evidence/rework/{output.log,result.json}`.

SHA-256 итоговых исходников, проверенных runner `run-cdclme4f`:

- `LiveScreen.kt`: `c91ba51ec7eb09444aeee4cb60e1b7311f9d40c232d1b28c4fc5f554a163c20c`;
- `LiveNavigationTest.kt`: `786ad867bab7a74b585c3a502e1516329993c2550395490dee71f82fd2b23df4`.

## Сохранность исторических evidence (P2/A2)

Папка `.task-conveyor` остаётся локальной по прямому указанию владельца. Старые
материалы не исчезли из истории Git: все markdown-ссылки на них в `P0_P3_BACKLOG.md`,
`spec/15-player.md` и `spec/30-ui-navigation.md` заменены на неизменяемые blob-ссылки
коммита `6fff232f11f62e9c88419917798fae0ee07bddc2`. Наличие каждого целевого blob
проверено через `git cat-file -e`. Внутренние относительные ссылки архивных отчётов
открываются в том же сохранённом дереве, включая
[A1 baseline/result.json](https://github.com/Divarion-D/FervoTV/blob/6fff232f11f62e9c88419917798fae0ee07bddc2/.task-conveyor/task/F22-A1-evidence/baseline/result.json).
В этих трёх документах изменены только адреса ссылок; ID, статусы и результаты не менялись.

## Доработка P1/A0: выход при неготовом Paging

В `leaveSchedule` ошибка refresh прекращает ожидание; отсутствие выбранной строки
и таймаут также приводят к закрытию расписания и фокусу на поле поиска. Лимит 5 с
охватывает поиск позиции и чтение БД. При успешной загрузке расписание закрывается
перед переносом фокуса на строку: повторный Right уже создаёт новый `ScheduleList`,
а не оставляет пользователя в старом экземпляре без фокуса. Новый ввод отменяет
устаревший запрос; ошибки/таймаут не запускают новый цикл ожидания сами.

Первый запуск после этого ревью: `run-zsghpgpe`, база
`4a7e1ddef6b54372051eb95733b54c8c239b0f33` с рабочими изменениями, exit 1 / 400.155 с.
Kotlin-компиляция приложения и тестов PASS. JUnit: ActivityGuideClockTest 2 PASS;
LiveNavigationTest 35 PASS / 2 FAIL; всего 39, skip 0. Cleanup: потомков и ошибок нет.
FAIL reload/double-entry выявил гонку между уже полученным фокусом канала и ещё
открытым расписанием; исправлено закрытием до `focusRow`. Второй FAIL вызван
имитацией SQL-ошибки в fixture: текущий `ListSource` пробрасывает исключение,
не превращая его в `LoadState.Error`. Core не менялся. Вместо этой имитации добавлен
`backLeavesScheduleWhenPagingRefreshTimesOut`: блокировка чтения Room,
Back во время загрузки, явное продвижение Compose clock на 6 с, проверка доступного
фокуса поиска и отсутствия строк расписания. Отложенное освобождение latch отменяется
в finally; чтение разблокируется на всех исходах теста.
Прямой `LoadState.Error` этой fixture не проверяется; соответствующая ветка проверена
по коду. Первый неуспешный прогон сохранён в
`.task-conveyor/task/F44-evidence/rework-exit-first/` (JUnit обоих классов, output/result).

Второй прогон `run-32c0be5s`: exit 1 / 250.781 с, 38 PASS / 1 FAIL / skip 0,
cleanup чистый. Reload уже PASS; новый timeout-тест ещё смешивал реальное ожидание
с Compose clock. После явного продвижения часов его проверяемое условие осталось
прежним; порог ожидания не увеличен. Логи и JUnit сохранены в
`.task-conveyor/task/F44-evidence/rework-exit-second/`.

**Итоговый прогон `run-cdclme4f`: exit 0 / 161.324 с; LiveNavigationTest 37 PASS,
ActivityGuideClockTest 2 PASS, failures/errors/skipped 0.** Та же команда двух классов,
лимит 720 с, база `4a7e1ddef6b54372051eb95733b54c8c239b0f33` с изменениями,
идентифицированными хешами выше. Транзитивная компиляция PASS;
`live_descendants=[]`, `cleanup_errors=[]`. В частности, PASS исходный CI-метод,
reload/дубликаты/Left/Back и выход при timeout. Полный suite не запускался.
JUnit обоих классов, output.log и result.json сохранены локально в
`.task-conveyor/task/F44-evidence/rework-exit-final/`.

## Требования и границы приёмки

| ID | Статус этой итерации | Доказательство и остаток |
| --- | --- | --- |
| LIVE-007 | частично | Host PASS: Right → текущая передача → tick → Left; reload/Back/дубликаты; выход по timeout. Остаток: волна 2 и hardware. |
| LIVE-021 | частично | Целевой LiveNavigationTest целиком PASS, включая CH±. Приёмка на устройстве остаётся в волне 2. |
| EPG-006 | частично | Host PASS меню будущей передачи; напоминания/запись остаются за поздними фазами. |
| EPG-008/009 | частично | GuideGrid не изменён; ActivityGuideClockTest PASS, включая clock/Day/Now. Полная приёмка сетки и устройство остаются открытыми. |
| UI-007/010/011 | частично | Host PASS hint, фокус Live, возврат после reload и fallback на поиск. Остальные поверхности и устройство этим не принимаются. |

Общие статусы спецификации и roadmap не повышены: подзадача владеет этим отчётом;
финализатор синхронизирует фазу после объединения волн. ADB отложен до волны 2;
physical TV, большие EPG, кадровые критерии, полный suite и повторная сверка Projects
пропущены согласно TASK. Повторный CI итогового SHA остаётся за ревью конвейера.

## Техническая передача F45: видимость «Нет программы»

Источник: соседняя ветка `feature/FERVOTV-45`, её `docs/P1_EPG_HOST.md` и локальный
каталог `/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER-TASKS/FERVOTV-45/.task-conveyor/task/F45-evidence/device/run-u_jgsp94/`.
Сохранённый run: TECNO CH6i, Android 13 / API 33, **телефон с forced-TV**, не TV;
SHA `8a7840b265cf1c0e71e95539f4fa00a6a6cd6ed5`, exit 1 / 11.364 с.
`EpgInteractionUiTest.shortEpgEmptyAndErrorKeepNoProgrammeAndRespectCooldown`
падает на строке 360 (`no_programme.assertIsDisplayed`). Успешный контроль short EPG
выше прошёл; из лога нельзя определить, была ли это итерация empty или HTTP 503.
Финальные cooldown/HTTP assertions ниже отказа не выполнены.

В этом каталоге есть result и instrumentation/output logs, но **нет semantics dump,
скриншота или размеров дисплея**; не подменяем их старыми снимками F22 из worktree.
По одному сохранённому stack trace точный механизм того device FAIL не доказан.

Сверка веток: база F45 — `6fff232f11f62e9c88419917798fae0ee07bddc2`;
F45 не слита в эпическую ветку и здесь не переносилась. Production diff F45 затрагивает
только проверку корня XMLTV, а не short Xtream JSON или компоновку Live. `LiveParts.kt`
в проверенном F45 SHA и в базе этого исправления совпадает:
blob `a6380315485e891ade98913af612f768e2856915`. Компоновка правой колонки LiveScreen
также совпадала; наши дополнительные изменения возврата фокуса не участвуют в этом маршруте.

**Подтверждён самостоятельный дефект приложения в owned Live:** на коротком TV-экране
превью фиксированной ширины 272 dp сохраняло высоту 153 dp. После отступов, toolbar
и hints оставшаяся панель `DetailsPanel` получала слишком мало высоты; её padding
и заголовок канала вытесняли `no_programme` за обрезаемую границу. Это воспроизведено
на настоящем LiveScreen без HTTP/Xtream и device harness новым host-методом
`LiveNavigationTest.forcedTvLandscapeKeepsNoProgrammeVisible`:
Robolectric API 34 / native graphics, 800×360 dp landscape с TV input, preview off.
Это модель короткого экрана, не измеренные размеры телефона из F45.

До исправления: runner `run-61wvi5gm`, exit 1 / 159.642 с, JUnit 1 тест / 1 failure /
skip 0, тот же `Assert failed: The component is not displayed!`.
База — `7713fd5559478f84d96f9384678d95109291ba66` с новым host-тестом.
Транзитивная компиляция PASS, cleanup пустой. Evidence сохранены локально в
`.task-conveyor/task/F44-evidence/f45-live-short-height/red/`.

Исправление только в контейнере LiveScreen: `BoxWithConstraints` ограничивает ширину
превью из доступной половины высоты и его пропорции 16:9. На высоком экране прежняя
ширина остаётся ограничением, на коротком превью уменьшается и центрируется, освобождая
место для текста. `VideoWindow` и `DetailsPanel` в LiveParts не менялись; логика short
EPG, состояния, фокус и cooldown не менялись. Первая компиляция правки выявила обращение
к `maxHeight` через вложенный Compose scope; исправлено локальным расчётом перед Column.
Этот запуск `run-2e_80sqb`: exit 1 / 97.920 с, 0 тестов, cleanup пустой; evidence в
`.task-conveyor/task/F44-evidence/f45-live-short-height/compile-error/`.

Команда обоих тестовых запусков (окружение Gradle/JDK указано выше):

```bash
tools/run-scoped-check.sh --deadline 720 --filter app.iptvplayer.LiveNavigationTest.forcedTvLandscapeKeepsNoProgrammeVisible -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain :app-tv:testDebugUnitTest --tests app.iptvplayer.LiveNavigationTest.forcedTvLandscapeKeepsNoProgrammeVisible
```

После исправления: **runner `run-d0qc1to4`, exit 0 / 315.952 с; 1 PASS, 0 failures,
0 errors, 0 skipped. Kotlin-компиляция PASS, `live_descendants=[]`, `cleanup_errors=[]`.**
Проверялся только новый метод, не весь LiveNavigationTest и не прежний набор 39 тестов.
Логи, result и JUnit сохранены в
`.task-conveyor/task/F44-evidence/f45-live-short-height/green/`.
`git diff --check`: PASS. Таймаутов/OOM и повторов после них не было.
Проверенная база `7713fd5559478f84d96f9384678d95109291ba66` с этими исходниками:

- `LiveScreen.kt` SHA-256: `8f4d4dad3a48450df9c8b5d0b92294c89840897af2e85918edf7d70d43bf1f10`;
- `LiveNavigationTest.kt` SHA-256: `69fb9ed0bc8512022b8c4ebef53b6ba7c010afcb01e249fd39a8438c6b94cd6f`.

**Граница результата:** host-воспроизведение устанавливает дефект геометрии приложения
и обосновывает owned-исправление. Оно не доказывает, что только этот дефект вызвал
конкретный run F45 без dump/скриншота, и не принимает его сетевые/cooldown assertions.
LIVE-006 / EPG-002 остаются **частично**. Адресная device-проверка — W2 F49 на общем
фундаменте: тот же целый метод в phone forced-TV, включая финальный cooldown и HTTP 503.
Прежние 39 PASS относятся к предыдущему SHA и не закрывают этот FAIL.
Файлы/ветка F45, EpgInteractionUiTest и device runner не менялись; ADB и полный suite
не запускались. Конфликт dirty-фильтра TaskConveyor остаётся отдельно эскалированным;
ради него код, конфигурация и локальная `.task-conveyor` не менялись.
