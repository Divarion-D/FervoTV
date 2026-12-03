# FERVOTV-46 — фоновые обновления и восстановление сети

Дата: 03.12.2026. База: `6fff232f11f62e9c88419917798fae0ee07bddc2`.
Ветка: `feature/FERVOTV-46`. Среда: host/Robolectric API 34, phone layout;
физическое устройство не использовалось. Итог задачи: **частично**.

## Требования и фактическое поведение

| ID | Проверяемый контракт | Изменение и evidence | Статус и остаток |
| --- | --- | --- | --- |
| UI-015 | Ход небольшого настоящего refresh, неизвестный total, конечное состояние | Новый `BackgroundStatusUiTest.realRefreshAfterReconnectShowsProgressAndReplacesPreservedCatalogOnce`: HTTP M3U → `Repository.load` → `libraryState` → `BackgroundStatusFrame`; проверяет Running(0), indeterminate без процентов, Done и снятие busy | Частично: сценарий добавлен, новый прогон **не выполнен**. Кратковременный итог `BgTask` в полном экране MainActivity этим сценарием не проверяется. Большой импорт/кадровые критерии не приняты |
| UI-016 | Сохранение каталога при ошибке, ожидание сети без busy, один отложенный refresh | Тот же сценарий: HTTP 503 сохраняет две прежние записи и savedAt; `MutableStateFlow(false)` удерживает настоящий `runPlaylistSchedule`; reconnect разрешает один HTTP 200 и замену каталога одной записью; повторное переключение не добавляет запросов | Частично: новый сценарий не выполнен. Это синтетический сигнал сети, не системный offline/ConnectivityManager; воспроизведение на устройстве остаётся открытым |

Продукционный код не менялся: `MainActivity.refresh` уже сохраняет готовый экран
при ошибке, публикует конечный `BgTask`; `runPlaylistSchedule` повторно проверяет
расписание после появления сети. Изменений `Online.kt`, Repository, правил
планирования, ресурсов, конфигурации и зависимостей нет. Соответственно,
`PlaylistRefreshTest` по условию TASK не требуется. Общие roadmap/реестр и
`docs/spec/30-ui-navigation.md` оставлены финализатору эпики; этот назначенный
отчёт синхронизирует UI-015/016 без повышения статусов и изменения ID.

## Разрешённые проверки

Запрошен только scoped `BackgroundStatusUiTest` с Kotlin-компиляцией:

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

Результат: **BLOCKED**, exit 124 через 30.055 с ожидания общего
`/tmp/fervotv-p0p3-host.lock`. Gradle не запущен (output.log пуст), выполнено
0 тестов; JUnit отсутствует, Kotlin-компиляция **не проверена**. Повтор после
таймаута не выполнялся согласно docs/TESTING.md. Runner подтвердил
`live_descendants: []`, `cleanup_errors: []`.

Локальное evidence:
`.gradle/scoped-check/run-lpzavn05/result.json`, рядом пустой `output.log`.
Долговечные ключевые поля результата: head `6fff232f11f62e9c88419917798fae0ee07bddc2`,
filter `app.iptvplayer.BackgroundStatusUiTest`, kind `host`, deadline 720,
exit_code 124, elapsed_seconds 30.055, live_descendants [], cleanup_errors [].
Блокер передан арбитру в локальном `.task-conveyor/task/HUMAN.md`.

`git diff --check`: PASS. Пропущены полный suite, ADB, системные переключатели,
TV, нагрузка/тайминги, повторная сверка Projects. Прежние PASS не повторялись
и новым evidence не объявляются. Локальная `.task-conveyor` не входит в коммит.
