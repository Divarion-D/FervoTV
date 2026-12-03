# FERVOTV-48 — избранное, порядок и правки после refresh

## Итог: частично, device-приёмка не проверена

Подготовлен расширенный `LiveGuideUiTest#channelMenuFavoritesHiddenResetAndReorderCancel`.
Выполненного device-сценария нет, новых PASS нет. Production-код не изменён.
База: `574a2993ceb96af6f6a7f1e714a560d543574207`, ветка `feature/FERVOTV-48`.
Точный blob instrumentation после доработки: `eff5172b87d3cd8abe791293c35d661d6a53b034`.

Сценарий предназначен для **phone touch**. Подключён TECNO CH6i, но API и эффективный
режим не зафиксированы запуском: телефон не занимался, instrumentation не выполнялся.
Serial остаётся в приватном локальном контексте. Это не physical-TV приёмка.

## Подготовленный маршрут и границы

Только назначенный метод получает свой loopback HTTP-сервер с пятью синтетическими
каналами в четырёх категориях. Сервер закрывается и его поток join-проверяется в finally;
внешний медиастенд и ADB reverse не нужны. `BoundedDeviceRule` сохраняет и восстанавливает
настройки изолированного `.uitest`, очищает fixture после закрытия Activity.
Пользовательские release/debug пакеты не используются.

Правки выполняются через существующие меню: Back из меню → избранное → переименование
→ новая подборка с каналом → скрытие → сенсорный перенос категории и Save. Затем через
«Ещё → Настройки → Плейлист → Обновить» сервер отдаёт изменённое название провайдера.
Проверяются успешный статус обновления, скрытие строки, пользовательское имя, избранное,
порядок категорий и состав подборки. Далее «Все → Показать скрытые → Вернуть как в плейлисте»:
проверяются имя из обновлённого плейлиста, видимость, исходный порядок, сохранность избранного,
подборки, индивидуального EPG-сдвига и настроек. Последний перенос реально меняет черновик;
Back должен отменить его и вернуть исходный порядок и видимую строку канала.

Это описание assertions, **не evidence успешного выполнения**.

| ID | Статус требования | Подготовленная проверка | Открытый остаток |
| --- | --- | --- | --- |
| LIVE-008 | частично | Добавление через меню; сохранность после refresh/reset | Весь новый device-маршрут не проверен; перенос между источниками и порядок избранного не входят в этот метод |
| LIVE-011 | частично | Long press, Back, доступные действия канала | Device не выполнен; поздние архив/запись/MV остаются в P4–P5 |
| LIVE-012 | частично | Переименование и скрытие канала переживают refresh | Device не выполнен; управление категориями/диапазонами и PIN здесь не принимаются |
| LIVE-013 | частично | Сенсорный перенос категории, Save, refresh, изменённый черновик и Back | Device не выполнен; перестановка каналов/избранного и аппаратный пульт отдельно |
| LIVE-014 | частично | Создание подборки из меню, сохранность состава после refresh/reset | Device не выполнен; удаление из подборки, скрытие исходной категории, панель плеера и MV отдельно |
| LIVE-015 | частично | Сквозной reset, сохранность избранного/подборки/EPG-сдвига/настроек | Device не выполнен; изоляция другого источника и перемещённые наружу элементы здесь не принимаются |
| LIVE-021 | частично | Нового paging evidence нет | Нагрузочный paging явно пропущен TASK; этот метод не закрывает критерий |
| UI-011 | частично | Меню канала/категории, подтверждение reset | Device не выполнен; другие разделы и physical TV не принимаются |

Общая спецификация `docs/spec/*`, реестр и итог P1 не менялись: ими владеет финализатор
эпики после объединения волн. Назначенный этой подзадаче документ сохраняет ID, фактический
статус, проверки и открытые остатки; статусы требований без evidence не повышены.

## Выполненные проверки и блокер

Первичная попытка сборки пары APK (до замечаний ревью):

```bash
make test-ui-build
```

Makefile вызывает `tools/run-scoped-check.sh --deadline 720 --filter all --`
и `./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process
--console=plain :app-tv:assembleUiTest :app-tv:assembleUiTestAndroidTest`.
Это **сборка APK, не запуск полного suite**; `all` — штатная метка Makefile для сборки.

Результат 03.12.2026: **BLOCKED**, runner exit **124**, make exit **2**,
30.091 с ожидания `/tmp/fervotv-p0p3-host.lock`. Строки `+ ./gradlew` нет:
Gradle не запускался, на первичной сдаче компиляция Kotlin и сборка APK не проверены. Повтор в первичной сдаче не выполнялся; результаты доработки ниже.
Метаданные: `.gradle/scoped-check/run-7rud_i3d/result.json`,
лог: `.gradle/scoped-check/run-7rud_i3d/output.log`,
локальный make-лог: `/tmp/fervotv48-build.log`.
Cleanup runner: `live_descendants=[]`, `cleanup_errors=[]`; собственных процессов не осталось.
Телефон, приложения и reverse mappings не изменялись, HTTP fixture не запускалась.

При первичной сдаче передачи serial после FERVOTV-47 не было; его соседний
`docs/P1_PHONE_LIVE.md` ещё содержит «Результаты: ожидаются».
Назначенный device-метод: **0 выполнено, 0 PASS, 0 FAIL**, запуск заблокирован.
После освобождения host-lock, сборки изменённого instrumentation и передачи телефона
арбитру передан остаток в локальном `.task-conveyor/task/HUMAN.md`.
Команда для единственного разрешённого прогона после передачи:

```bash
ANDROID_SERIAL=<serial-из-приватного-handoff> \
ADB=/home/divarion_d/Android/Sdk/platform-tools/adb \
tools/run-scoped-check.sh --kind device --deadline 300 \
  --filter 'app.iptvplayer.LiveGuideUiTest#channelMenuFavoritesHiddenResetAndReorderCancel' \
  --mode phone
```

Runner берёт serial-lock, устанавливает только `.uitest`/`.uitest.test`, требует ровно
`OK (1 test)` и останавливает свои тестовые пакеты при завершении. API, фактический режим,
хеши APK, результат метода и cleanup должны быть добавлены по реальному запуску.

`git diff --check`: PASS. Пропущены согласно TASK: другие методы, полный suite,
physical TV, нагрузочный paging, системные настройки и повторная сверка Projects.


## Доработка по архитектурному ревью

- A1: расстояние сенсорного свайпа теперь равно системному touch slop + 36dp,
  независимо от размеров semantics-узла значка. После поглощения slop остаётся
  больше порога 28dp и меньше двух порогов. Проверки фактического изменения черновика,
  сохранённого порядка и отмены изменённого черновика сохранены в назначенном методе.
- A2: до refresh снимается `repo.savedAt(source)`. После нового HTTP-запроса тест ждёт
  более новое время сохранения **и** новое имя второго, не переименованного пользователем
  канала — `Provider TS refreshed`. Эти данные становятся доступны после транзакции импорта.
  Только затем проверяется статус UI и сохранность правок; старый «Обновлён» сам по себе
  больше не может подтвердить новый refresh.

Повторная сборка после исправлений выполняется отдельно, с лимитом 720 с:

```bash
JAVA_HOME=/home/divarion_d/.local/share/jdk-17 \
ANDROID_HOME=/home/divarion_d/Android/Sdk \
GRADLE_USER_HOME=/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER-TASKS/FERVOTV-47/.gradle/user-home \
tools/run-scoped-check.sh --kind build --deadline 720 \
  --filter 'LiveGuideUiTest#channelMenuFavoritesHiddenResetAndReorderCancel:rework-apks' -- \
  ./gradlew --init-script .gradle/f48/signing.init.gradle \
  --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process \
  --console=plain :app-tv:assembleUiTest :app-tv:assembleUiTestAndroidTest
```

Используется существующий Gradle cache под общим host-lock; локальный init-script
направляет debug signing на копию штатного ключа в `.gradle/f48/debug.keystore`.
Release signing не изменён. Результат доработки и device-прогона фиксируется ниже.


### Результаты доработки

| Проверка | Результат | Evidence и cleanup |
| --- | --- | --- |
| Сборка приложения и изменённого instrumentation | FAIL, exit 1, 252.750 с | `.gradle/scoped-check/run-590v35s_/result.json` и `output.log`; `live_descendants=[]`, `cleanup_errors=[]` |
| Сборка после исправления типов | BLOCKED, exit 124, 30.219 с ожидания host-lock; Gradle не запускался | `.gradle/scoped-check/run-9fezdh9b/result.json` и `output.log`; `live_descendants=[]`, `cleanup_errors=[]` |
| Назначенный device-метод, phone touch / 300 с | 0 выполнено, 0 PASS, 0 FAIL; не запускался без новой пары APK | Установок, reverse mappings и изменений телефона F48 не делал |
| `git diff --check` | PASS | Только тест и назначенный отчёт |

Первая сборка дошла до `:app-tv:compileUiTestAndroidTestKotlin` и выявила три
`Unresolved reference 'name'`: `repo.channel()` возвращает `ChannelItem`, а имя
доступно через его `channel.name`. Все три обращения исправлены. Вторая попытка с
фильтром `LiveGuideUiTest#channelMenuFavoritesHiddenResetAndReorderCancel:fixed-types-apks`
не получила общий host-lock; дальнейших повторов или тестов не выполнялось.
Локальные launcher-логи: `.gradle/f48/build.log` и `.gradle/f48/build-fixed-types.log`.
В `result.json` HEAD — база до коммита доработки `48a4425210d2216ecbf89d1b3313295c881111ec`;
точный финальный instrumentation закреплён blob в начале документа. Первая попытка
компилировала промежуточную версию до исправления обращений к имени.

Синтаксис/типы финальной версии и runtime-маршрут пока **не подтверждены**.
A1/A2 исправлены в коде; успешная приёмка по ним не заявляется. Статусы требований
остаются частичными, итог device-приёмки — **не проверено**.

В ходе доработки F47 выдал `ready=true` после cleanup. F48 телефон не занимал;
очередь передана F49 через приватный `/tmp/fervotv48-device-handoff.json`, локальный
`FERVOTV-49/.task-conveyor/task/F48-HANDOFF.md` и состояние волны
`FERVOTV-43/.gradle/p1-wave2/handoff.json`. Повторный запуск F48 требует отдельного
возврата очереди от арбитра; одновременно с F49 устройство не используется.
Остаток сборки и одного device-прогона обновлён в локальном `.task-conveyor/task/HUMAN.md`.
