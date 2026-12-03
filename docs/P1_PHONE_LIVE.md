# FERVOTV-47 — P1: эфир и пультовые маршруты на телефоне

## Объём и статус

**Итог F47: закрыто в назначенном объёме phone forced-TV.** Исправленный
instrumentation скомпилирован; один назначенный метод в новом ходе прошёл **PASS**,
все шесть контрольных точек достигнуты. Старый FAIL селектора сохранён ниже как история.
Статусы полных требований остаются частичными: непроверенные критерии перечислены
в таблице. Полная приёмка P1, физического TV и кадровых критериев этим не заявляется.

Настоящий `MainActivity`, `PlayerSession` и Media3; изолированные пакеты `.uitest` /
`.uitest.test`, 24 синтетических канала с разными ключами, существующий `multi.mp4`.
Устройство — **телефон TECNO CH6i, Android 13 / API 33**, эффективный режим приложения
**phone-forced-tv**, программные Android KeyEvent. `BoundedDeviceRule` проверил
обычный Android UI mode и forced-TV override до выполнения assertions.
Это не аппаратная TV-приёмка. Touch-ветка метода в F47 не запускалась.

| ID | Статус | Факт F47 и открытый остаток |
| --- | --- | --- |
| LIVE-005 | частично | PASS: видимый фокус строк Test MP4 и Channel 11, paging и открытие плеера. EPG/значки/минутное обновление здесь не приняты; метка источника — SRC-013–015/P4; читаемость TV — FERVOTV-32. |
| LIVE-006 | частично | PASS: декодируемый preview → fullscreen с той же сессией и подготовленным Media3 timeline, позиция растёт; Back → preview с продолжающимся воспроизведением. Звук/картинка человеком, быстрый scroll, toggle preview/sound не проверены; DL-009/P5 и physical TV отдельно. |
| LIVE-009 | частично | PASS: цифра 3 + OK → канал 3. Таймаут/отмена/многозначный набор не проверены; UI-013/P6 и аппаратный пульт отдельно. |
| LIVE-018 | частично | PASS: Recall 3→1→3; соседний CH− 3→2→1 отличается от Recall. Межисточниковый Recall — SRC-013–015/P4; native MediaPrevious и hardware здесь не проверены. |
| LIVE-020 | частично | PASS: открытие вправо, D-pad первая→вторая→первая строка, OK переключает 2→1; повторное открытие и Back закрывают только панель. Две записи заданы fixture: минутный порог, лимит 30, давность, удержание OK и архивная перемотка не проверяются; CU-003/P4, TV отдельно. |
| LIVE-021 | частично | PASS: CH± в fullscreen, страница списка 1→11→1 и Back на последний просмотренный канал. Paging категорий/гида, длинный список и экран управления целиком не принимаются; MV-001/P5 и hardware отдельно. |
| UI-007 | частично | PASS: список → категории → rail → категории → та же строка. Остальные разделы и физический TV не принимаются. |
| UI-010 | частично | PASS: четыре проверки подсказок и их клавиш — Смотреть/Категории в списке, Каналы в категориях, Открыть в rail. Полнота остальных поверхностей и читаемость с TV-дистанции не принимаются. |

Общие `docs/spec/*` и `docs/P0_P3_BACKLOG.md` принадлежат финализатору эпики;
назначенная этой подзадаче спецификация и evidence синхронизированы здесь.
Слияние задачи не означает закрытие P1.

## Проверки

База эпики: `574a2993ceb96af6f6a7f1e714a560d543574207`.
Первый неуспешный device-прогон использовал APK с `b9e0d9c33148dfd3c42a536735ef6786116f8d88`,
instrumentation blob `9326147c85186418125cc766f9354a3bea99b2fe`.
После device FAIL изменён только тестовый селектор, production-код не менялся.
Успешный прогон использовал код `dfefdeb28983d78453cd18383b96873e5ddd1dde`,
итоговый blob теста `52fbdb908f7c7ec7458db8eba441470a8232d27c`: компиляция и runtime **PASS**.
После этого прогона изменён только данный отчёт; повторная сборка не требуется.

### Сборки

Команда успешной сборки (host-lock, максимум 720 с):

```bash
JAVA_HOME=/home/divarion_d/.local/share/jdk-17 \
ANDROID_HOME=/home/divarion_d/Android/Sdk \
GRADLE_USER_HOME="$PWD/.gradle/user-home" \
tools/run-scoped-check.sh --kind build --deadline 720 \
  --filter 'NavigationUiTest#navigatesWithTheDeviceInputMode:rework-apks' -- \
  ./gradlew --init-script .gradle/f47/signing.init.gradle \
  --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process \
  --console=plain :app-tv:assembleUiTest :app-tv:assembleUiTestAndroidTest
```

Локальный init-script использует копию штатного debug-keystore; release signing не меняется.

| Runner | Результат |
| --- | --- |
| `run-kkhtlu37` | Историческая первая сборка: exit 124 / 720.780 с; androidTest не скомпилирован, device не запускался. Сохранена как история, не PASS. |
| `run-_ob66_22` | **PASS**, exit 0 / **209.670 с**, обе APK получены, `compileUiTestAndroidTestKotlin` завершён. Пользователь разрешил продолжить с готовой парой без пересборки. |
| `run-21z9ov45` | После исправления селектора: **BLOCKED**, exit 124 / **30.066 с ожидания host-lock**. Filter `NavigationUiTest#navigatesWithTheDeviceInputMode:hint-selector-fix`, остальная команда та же. `output.log` пуст: Gradle не запущен, исправление не скомпилировано. Повтора после timeout нет. |

У всех трёх runner: `live_descendants=[]`, `cleanup_errors=[]`.
SHA-256 готовой пары из `run-_ob66_22` (сверены перед device-прогоном):

- `app-tv-uiTest.apk`: `8044bba955c08652239b217504751b08d5615b7ce9a5ebe90944200fcac9c975`
- `app-tv-uiTest-androidTest.apk`: `2e60972f5b9f57fca328ecefa4c3ad4ef82e08a3e0309f84f4697cd2bec1f9f9`

Это историческая пара с исходным селектором. Актуальная проверенная пара приведена ниже;
метаданные старой пары сохранены в локальном `F47-evidence/rework/apks.json`.

### Первый device-прогон (история)

```bash
ANDROID_SERIAL=<serial-из-приватного-handoff> \
ADB=/home/divarion_d/Android/Sdk/platform-tools/adb \
tools/run-scoped-check.sh --kind device --deadline 300 \
  --filter 'app.iptvplayer.NavigationUiTest#navigatesWithTheDeviceInputMode' \
  --mode phone-forced-tv --reverse 8765
```

Медиастенд: `tools/media-test-server.py --bind 127.0.0.1 --port 8765
--directory "$PWD/.gradle/f47/media"`, через bounded server runner / 360 с.
Использован существующий `multi.mp4`, SHA-256
`43d3932aec3a598bf4295f0e7435ff0a63ad53300ab4b3b5ed072cead0d5c248`.
Первый старт стенда `run-b4jkhl9k` завершился exit 2 / 0.171 с до device:
`playlist.m3u` в прежней fixture был битой ссылкой на переименованный checkout IPTV_PLAYER.
В `.gradle/f47/media` локально подключены существующие media и действующий playlist;
файлы исходной fixture не менялись, кодирование и генерация новых медиа не запускались.

- Device `run-4lkmtq2o`: **FAIL**, exit **1**, **13.928 с**, **1 выполнен / 1 failure / 0 skipped**.
- Ошибка: `Expected at most 1 node but found 2 nodes` для текста «Категории»
  в `remoteMovesFocusBetweenLiveChannels`. До ошибки выполнены начальный focus и
  assertion видимой подсказки «Смотреть»; ни одной завершённой контрольной точки
  `navigation_step` нет. Это дефект селектора теста, не подтверждённый баг приложения.
- Screenshot и semantics сняты перед Activity/fixture teardown. Дерево содержит отдельно
  заголовок «Категории» и footer-пару «◀», «Категории». Исправленный matcher выбирает
  подпись непосредственно после semantic-узла соответствующей клавиши; аналогично
  уточнены остальные три проверки hints. Требования видимости/focus не ослаблялись.
- Device runner: `live_descendants=[]`, `cleanup_errors=[]`. Дополнительная проверка
  под serial-lock: `test_processes=[]`, `reverse_8765_present=false`.
- Рабочий медиастенд `run-648sp2mz` остановлен владельцем после сценария:
  ожидаемый exit **143**, **14.946 с**, `live_descendants=[]`, `cleanup_errors=[]`.
  Приложения остановлены, созданный reverse удалён; fixture/TV override и настройки
  возвращаются штатным `BoundedDeviceRule` после закрытия Activity.
- В том назначении второго device-прогона не было. Следующее назначение выполнило
  сборку исправленного селектора и один новый запуск; результат ниже.

Локальное evidence, целиком вне Git:
`.task-conveyor/task/F47-evidence/rework/` — копии runner `output.log`, `result.json`,
instrumentation `command-*.log`, `apks.json`, `device-info.json`, `remote-cleanup.json`,
`device-orchestrator.json`, `p1-live-failure.txt` и `p1-live-failure.png`.
Исходные логи — `.gradle/scoped-check/<runner>/`; launcher — `.gradle/f47/`.
Serial остаётся в приватном handoff; общий logcat не собирался.

### Проверка исправления в следующем назначении — 03.12.2026

- До запуска подтверждена доступность host-lock; сборка `run-kgc0vpdm`:
  **PASS**, exit **0**, **77.107 с**, `compileUiTestAndroidTestKotlin` завершён.
  Команда выше с filter `NavigationUiTest#navigatesWithTheDeviceInputMode:rework2-apks`.
- SHA сборки `dfefdeb28983d78453cd18383b96873e5ddd1dde`, source blob теста
  `52fbdb908f7c7ec7458db8eba441470a8232d27c`; перед запуском сверены HEAD, чистота
  app-tv/core и SHA-256 обеих готовых APK.
- Актуальный `app-tv-uiTest.apk`:
  `8044bba955c08652239b217504751b08d5615b7ce9a5ebe90944200fcac9c975`.
- Актуальный `app-tv-uiTest-androidTest.apk`:
  `ed4177d1dfe0844bc883a8af25b27fd6bd74cbf1454386fdfa03ed270ccd37a3`.
- Device `run-f676_qls`: **PASS**, exit **0**, **20.300 с**, instrumentation
  `OK (1 test)`, **1 выполнен / 0 failures / 0 skipped**. Фильтр и команда device
  те же, что выше, `phone-forced-tv`, максимум 300 с; других методов не запускали.
- Все шесть `navigation_step`: строки/hints; paging 1→11→1 и rail; декодируемый
  preview→fullscreen с общей сессией/timeline; цифра 3/Recall/CH±; seeded recent
  с переключением 2→1 и Back; Back к последнему каналу с растущей playback position.
  Это закрывает A2 по компиляции и запуску исправленного селектора.
- Медиастенд `run-ks482qar`: штатно остановлен владельцем после метода, exit **143**,
  **20.811 с**. Для build/device/server: `live_descendants=[]`, `cleanup_errors=[]`.
  Повторная проверка под serial-lock: `test_processes=[]`, `reverse_8765_present=false`;
  lock освобождён до handoff. Ориентация/TV override/fixture восстановлены штатным
  teardown `BoundedDeviceRule`; пользовательские пакеты и системные настройки не менялись.
- Evidence: `.task-conveyor/task/F47-evidence/rework2/` — `result.json` и `output.log`
  трёх runner, instrumentation `command-*.log`, `apks.json`, `device-info.json`,
  `device-orchestrator.json`, `remote-cleanup.json`. Serial в общий отчёт не включён.
  Старые failure screenshots остаются только в папке предыдущего назначения `rework/`.

### Передача волны

После cleanup приватный `/tmp/fervotv47-device-handoff.json` передаёт очередь
**FERVOTV-48 → FERVOTV-49**: serial, API, реальный тип устройства, завершённые
run/evidence, SHA готовой пары и освобождение serial-lock. F48 выполняет только
`LiveGuideUiTest#channelMenuFavoritesHiddenResetAndReorderCancel` в phone touch,
максимум 300 с; одновременно с F47/F49 не запускается. Если её instrumentation
изменён, она собирает свою пару под host-lock согласно своему TASK.
Актуальная проверенная пара APK передана локально с SHA и source blob.
Остаток прежнего HUMAN по компиляции/повтору F47 выполнен; функциональных блокеров
в назначенном маршруте больше нет. Вне этого объёма сохраняются остатки таблицы и FERVOTV-32.

`git diff --check`: PASS. Пропущены согласно TASK: полный suite/instrumentation,
эмуляторы, physical TV, кадровый замер, второй плеер, системный PiP/SAF и
повторная сверка Projects. Физический TV и кадровые критерии остаются непроверенными.
