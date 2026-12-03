# FERVOTV-47 — P1: эфир и пультовые маршруты на телефоне

## Объём и статус

**Итог: частично.** Исходный instrumentation скомпилирован, выполнен ровно один
назначенный device-метод. Результат **FAIL** из-за неоднозначного селектора подсказки
«Категории». Селектор исправлен; компиляция исправления заблокирована ожиданием
host-lock, повторного device-прогона нет. Функциональный маршрут целиком не принят.
Прежние частичные статусы требований сохранены; новых закрытых критериев нет.

Настоящий `MainActivity`, `PlayerSession` и Media3; изолированные пакеты `.uitest` /
`.uitest.test`, 24 синтетических канала с разными ключами, существующий `multi.mp4`.
Устройство — **телефон TECNO CH6i, Android 13 / API 33**, эффективный режим приложения
**phone-forced-tv**, программные Android KeyEvent. `BoundedDeviceRule` проверил
обычный Android UI mode и forced-TV override до выполнения assertions.
Это не аппаратная TV-приёмка. Touch-ветка метода в F47 не запускалась.

| ID | Статус | Факт F47 и открытый остаток |
| --- | --- | --- |
| LIVE-005 | частично | Начальная строка Test MP4 получила видимый фокус. Полный маршрут списка, EPG/значки/минутное обновление здесь не приняты; метка источника — SRC-013–015/P4; читаемость TV — FERVOTV-32. |
| LIVE-006 | частично | Assertions декодируемого preview → fullscreen → preview, общей сессии/timeline и роста позиции не достигнуты. Звук/картинка, быстрый scroll, toggle preview/sound не проверены; DL-009/P5 и physical TV отдельно. |
| LIVE-009 | частично | Цифра 3 + OK → канал 3 не достигнута. Таймаут/отмена/многозначный набор не проверены; UI-013/P6 и аппаратный пульт отдельно. |
| LIVE-018 | частично | Recall 3→1→3 и соседний CH− 3→2→1 не достигнуты. Межисточниковый Recall — SRC-013–015/P4; native MediaPrevious и hardware здесь не проверены. |
| LIVE-020 | частично | Панель не достигнута. Подготовлены две синтетические записи и проверки D-pad/OK/Back. Минутный порог, лимит 30, давность, удержание OK и архивная перемотка не проверяются этим методом; CU-003/P4, TV отдельно. |
| LIVE-021 | частично | CH±, страница списка 1→11→1 и возврат на последний канал не достигнуты. Paging категорий/гида, длинный список и экран управления целиком не принимаются; MV-001/P5 и hardware отдельно. |
| UI-007 | частично | Список → категории → rail → категории → строка не достигнут. Остальные разделы и физический TV не принимаются. |
| UI-010 | частично | Видимость «Смотреть» подтверждена assertion. Проверка «Категории» упала: текст одновременно есть в заголовке и footer. Подсказки категорий/rail далее не проверены. Полнота поверхностей и читаемость с TV-дистанции не принимаются. |

Общие `docs/spec/*` и `docs/P0_P3_BACKLOG.md` принадлежат финализатору эпики;
назначенная этой подзадаче спецификация и evidence синхронизированы здесь.
Слияние задачи не означает закрытие P1.

## Проверки

База эпики: `574a2993ceb96af6f6a7f1e714a560d543574207`.
Проверенный APK собран на `b9e0d9c33148dfd3c42a536735ef6786116f8d88`,
instrumentation blob `9326147c85186418125cc766f9354a3bea99b2fe`.
После device FAIL изменён только тестовый селектор, production-код не менялся.
Итоговый blob теста: `52fbdb908f7c7ec7458db8eba441470a8232d27c`; его компиляция/runtime не подтверждены.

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

Эта пара содержит исходный селектор, а не исправление. Метаданные — локальный `apks.json`.

### Один device-метод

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
- Второго device-прогона нет: назначение разрешило строго один. Для исправленного
  селектора требуются компиляция и новый назначенный запуск; остаток передан арбитру.

Локальное evidence, целиком вне Git:
`.task-conveyor/task/F47-evidence/rework/` — копии runner `output.log`, `result.json`,
instrumentation `command-*.log`, `apks.json`, `device-info.json`, `remote-cleanup.json`,
`device-orchestrator.json`, `p1-live-failure.txt` и `p1-live-failure.png`.
Исходные логи — `.gradle/scoped-check/<runner>/`; launcher — `.gradle/f47/`.
Serial остаётся в приватном handoff; общий logcat не собирался.

### Передача волны

После cleanup приватный `/tmp/fervotv47-device-handoff.json` передаёт очередь
**FERVOTV-48 → FERVOTV-49**: serial, API, реальный тип устройства, завершённые
run/evidence, SHA готовой пары и освобождение serial-lock. F48 выполняет только
`LiveGuideUiTest#channelMenuFavoritesHiddenResetAndReorderCancel` в phone touch,
максимум 300 с; одновременно с F47/F49 не запускается. Если её instrumentation
изменён, она собирает свою пару под host-lock согласно своему TASK.
Исходная общая пара APK передана локально; она не доказывает проверку исправления F47.
Открытый остаток находится в `.task-conveyor/task/HUMAN.md`.

`git diff --check`: PASS. Пропущены согласно TASK: полный suite/instrumentation,
эмуляторы, physical TV, кадровый замер, второй плеер, системный PiP/SAF и
повторная сверка Projects. Физический TV и кадровые критерии остаются непроверенными.
