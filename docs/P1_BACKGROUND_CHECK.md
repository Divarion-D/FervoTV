# FERVOTV-46 — фоновые обновления и восстановление сети

Дата: 03.12.2026. База эпики: `6fff232f11f62e9c88419917798fae0ee07bddc2`.
Ветка: `feature/FERVOTV-46`. Среда: host/Robolectric API 34, phone layout;
физическое устройство не использовалось. Итог UI-015/016: **частично**;
описанный ниже функциональный host-сценарий **закрыт**.

Текущий код: `54fb52e7c3c99370188cc52e696c80b9fdcf9ac8`. Результаты для
исходного `baa8f94` и последующей доработки разделены ниже. Таблица относится
к доработанному коду, а не к прогону арбитра на исходном коммите.

## Требования и фактическое поведение

| ID | Проверяемый контракт | Evidence | Статус и остаток |
| --- | --- | --- | --- |
| UI-015 | Ход настоящего небольшого refresh, неизвестный total, конечный UI-статус | `BackgroundStatusUiTest.realRefreshAfterReconnectShowsProgressAndReplacesPreservedCatalogOnce`: HTTP M3U → корневой `App` из MainActivity → штатный refresh → `BackgroundStatusFrame` и `TaskPill`. Проверены Running(0), indeterminate без процентов, Done, видимая плашка «Playlist updated», отсутствие «Updating the playlist» и снятие busy | Host PASS. Общий ID остаётся частичным: большие импорты/кадровые критерии не приняты. Длительность показа итоговой плашки новым тестом не измерялась |
| UI-016 | Сохранение каталога при ошибке, ожидание сети без busy, один отложенный refresh | Тот же сценарий: прямой `Repository.load` получает HTTP 503, сохраняет две прежние записи и savedAt. Затем App с ON_START и `MutableStateFlow(false)` показывает прежний каталог и offline без busy; reconnect запускает один HTTP 200 и замену каталога одной записью. Повторное переключение не добавляет запросов | Host PASS. Сигнал сети синтетический; системный offline/ConnectivityManager, сообщение при запуске потока без сети и устройство этим сценарием не проверены |

## Исправления по ревью

- A1: успешный refresh больше не вызывается тестом напрямую через Repository
  или отдельный планировщик. Тест монтирует тот же корневой `App`, который
  вызывает MainActivity, и проверяет настоящий итоговый `BgTask` через UI.
  Host-контейнер — ComponentActivity; жизненный цикл самой MainActivity не
  является предметом этой проверки. App имеет internal-доступ и необязательный
  параметр потока connectivity; обычный запуск продолжает использовать `onlineFlow`.
- P2/A2: сервер ждёт разрешения от UI-проверок до 60 секунд вместо пяти.
  В finally latch освобождается, сокет закрывается, поток join; Activity
  закрывается до БД, настройки и источник восстанавливаются.

Правила планирования, `Online.kt`, Repository, ресурсы и зависимости не менялись.
По условию TASK отдельный `PlaylistRefreshTest` не нужен. Общие roadmap/реестр и
`docs/spec/30-ui-navigation.md` оставлены финализатору эпики; этот назначенный
отчёт синхронизирует UI-015/016 без повышения общих статусов и изменения ID.

## Разрешённые проверки

```bash
env JAVA_HOME=/home/divarion_d/.local/share/jdk-17 \
  ANDROID_HOME=/home/divarion_d/Android/Sdk \
  GRADLE_USER_HOME="$PWD/.gradle/user-home" \
  JAVA_TOOL_OPTIONS="-Duser.home=$PWD/.gradle/java-home" \
  tools/run-scoped-check.sh --deadline 720 \
  --filter app.iptvplayer.BackgroundStatusUiTest -- \
  ./gradlew --no-daemon --max-workers=1 \
  -Pkotlin.compiler.execution.strategy=in-process --console=plain \
  :app-tv:testDebugUnitTest --tests app.iptvplayer.BackgroundStatusUiTest
```

### Прогон арбитра на исходном baa8f94

Арбитр выполнил назначенный host-прогон на точном коммите
`baa8f94a811e76cf9ac8418b14c69f841e390794`:
`.gradle/scoped-check/run-zvf9ixbm/result.json`, exit 0, 236.983 с,
`live_descendants: []`, `cleanup_errors: []`. Kotlin core/app/test PASS.
По переданному арбитром JUnit результату — 8 tests, failures 0, errors 0,
skipped 0, включая `realRefreshAfterReconnectShowsProgressAndReplacesPreservedCatalogOnce`.
JUnit сохранялся в
`app-tv/build/test-results/testDebugUnitTest/TEST-app.iptvplayer.BackgroundStatusUiTest.xml`;
этот путь перезаписывается последующими прогонами и сейчас содержит результат
доработанного сценария ниже. Результат runner арбитра прочитан из отдельного
`run-zvf9ixbm/result.json`; прогон в этом ходе не повторялся.

На `baa8f94` успешный refresh вызывался тестом напрямую через Repository и
планировщик, проверялись состояния импорта и `BackgroundStatusFrame`.
Этот PASS подтверждает только исходный host-контракт; итоговый `BgTask` через
корневой App, полный MainActivity и более поздние изменения он не доказывает.
Назначенный пункт host-прогона выполнен; в HUMAN.md он уже не числится открытым.

### Прогон доработанного сценария по ревью

Повторный ход по ревью: **PASS**, exit 0, 182.62 с, 8 тестов, 0 failures,
0 errors, 0 skipped. Kotlin-компиляция приложения и тестов PASS.
`git diff --check`: PASS. Runner: `live_descendants: []`, `cleanup_errors: []`.
Локальные артефакты:

- `.gradle/scoped-check/run-wwutun4h/output.log` и `result.json`;
- `app-tv/build/test-results/testDebugUnitTest/TEST-app.iptvplayer.BackgroundStatusUiTest.xml`.

Этот отдельный прогон выполнен на HEAD `baa8f94a811e76cf9ac8418b14c69f841e390794`
с исправлениями рабочего дерева, затем включёнными в коммит
`54fb52e7c3c99370188cc52e696c80b9fdcf9ac8`. Он проверяет доработанный корневой App
в ComponentActivity, не полный жизненный цикл MainActivity. Проверенные Git blob SHA:

- MainActivity.kt: `e467b960def3b6e1014971c8483af023d12cfb71`;
- BackgroundStatusUiTest.kt: `47d60fe50977f019cf60070d8e16c9b79882086c`.

Первая попытка до ревью: **BLOCKED**, exit 124 через 30.055 с ожидания общего
`/tmp/fervotv-p0p3-host.lock`, 0 тестов, Gradle не запускался. Evidence:
`.gradle/scoped-check/run-lpzavn05/result.json`; descendants [], cleanup_errors [].
Успешные host-прогоны сняли этот блокер; первая попытка не объявляется PASS.
Текущая синхронизация отчёта меняет только документацию, без повторного запуска тестов.

Пропущены полный suite, ADB, системные переключатели, TV, большие импорты,
тайминги и повторная сверка Projects. Локальная `.task-conveyor` не входит в коммит.
