# FERVOTV-48 — избранное, порядок и правки после refresh

## Итог: A1 phone touch PASS; P1 частично

03.12.2026 назначенный `LiveGuideUiTest#channelMenuFavoritesHiddenResetAndReorderCancel`
прошёл на телефоне TECNO CH6i/API33 в **phone touch**: **1 PASS / 0 failures / 0 skipped**.
После исправления обращения к невидимой категории и неоднозначных селекторов выполнен
весь маршрут: меню/Back → избранное/переименование/подборка/скрытие → перенос/Save →
refresh с новым savedAt/именем → сохранность правок → reset → изменённый черновик/Back.
Production-код не менялся. **Назначенная проверка A1 выполнена; это не финальный вердикт эпики.**
Все восемь ID таблицы остаются частичными в полном объёме; hardware и остальные остатки не приняты.
[Актуальные source/APK/run evidence и cleanup](#приёмка-a1-после-повторного-запуска--03122026).
Ранние FAIL/BLOCKED ниже сохранены как история, а не текущий результат.

## История F48 до финализации эпики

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


## Продолжение A1 в эпике — 03.12.2026

Workspace F48 удалён после слияния, поэтому продолжение выполнено в существующем
worktree F43, без изменения корневой ветки. **P1 и все восемь ID таблицы остаются частичными.**
Непроверенный маршрут не назван принятым. Ранние BLOCKED/compile FAIL выше — история,
не результаты новых APK. F47/F49 не повторялись.

### Сборка и точные исходники

База сборки и device — `54064631257a2a7591a38e9b4b723b5c38087b9e`;
проверенный blob LiveGuideUiTest.kt — `eff5172b87d3cd8abe791293c35d661d6a53b034`,
SHA-256 — `5f3d4d86a19fc906059177f3915b4431ea4f9d6da4b30193178d9d595050bceb`.
В production совпадают blobs W1: LiveScreen `3531880bd146a2765cc5eff90bbcea8299c4fe5f`,
MainActivity `e467b960def3b6e1014971c8483af023d12cfb71`, Xmltv `88a8b990ff7e9adfbe07716ffd71b2e776aa5cea`.
Исходники и хеши зафиксированы до сборки в `.gradle/f43-final/source.json`.

```bash
JAVA_HOME=/home/divarion_d/.local/share/jdk-17 \
ANDROID_HOME=/home/divarion_d/Android/Sdk \
GRADLE_USER_HOME="$PWD/.gradle/f43-final/user-home" \
JAVA_TOOL_OPTIONS="-Duser.home=$PWD/.gradle/f43-final/java-home" \
tools/run-scoped-check.sh --kind build --deadline 720 \
  --filter 'FERVOTV-43 A1 final APK pair LiveGuideUiTest#channelMenuFavoritesHiddenResetAndReorderCancel' -- \
  ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process \
  --console=plain :app-tv:assembleUiTest :app-tv:assembleUiTestAndroidTest
```

Штатный общий host-lock. Использована локальная копия существующего Gradle cache и
штатного debug-keystore в указанном user.home; зависимости, signing config и release не менялись.
`run-mug6a8gz`: **PASS**, exit 0 / 366.836 с, `BUILD SUCCESSFUL`, 86 задач;
Kotlin приложения и androidTest скомпилирован. `live_descendants=[]`, `cleanup_errors=[]`.
Проверены package names `.uitest` и `.uitest.test` через aapt.

SHA-256 пары, использованной в единственном device-запуске:

- app-tv-uiTest.apk: `8044bba955c08652239b217504751b08d5615b7ce9a5ebe90944200fcac9c975`.
- app-tv-uiTest-androidTest.apk: `fa86524bc4e6fecd07dcecaff399f5840bffd5d3828a78f62b6a5f6a6d1cce81`.

### Единственный device-метод

Устройство — **телефон TECNO CH6i, Android 13 / API 33**, эффективный режим **phone touch**,
проверяемый BoundedDeviceRule. Это не forced-TV и не аппаратный TV.
После прямого поручения владельца проверены приватный handoff F48→F49, удаление workspace F49,
состояние `device`, свободный serial-lock и отсутствие процессов тестовых пакетов.
Владение для одного метода зафиксировано в `.gradle/f43-final/device-private.json` и
приватном `/tmp/fervotv43-device-handoff.json`; serial не включён в git.

```bash
ANDROID_SERIAL=<serial-из-приватного-handoff> \
ADB=/home/divarion_d/Android/Sdk/platform-tools/adb \
tools/run-scoped-check.sh --kind device --deadline 300 \
  --filter 'app.iptvplayer.LiveGuideUiTest#channelMenuFavoritesHiddenResetAndReorderCancel' --mode phone
```

`run-uv70z6fp`: **FAIL**, exit 1 / 19.345 с; instrumentation: **1 выполнен / 1 failure / 0 skipped**.
Ошибка на `LiveGuideUiTest.kt:228`: `Failed to inject touch input`,
`Expected exactly '1' node but could not find any node` для `Formats` + `OnLongClick`.
Достигнуты меню/Back, добавление избранного, переименование, создание подборки, скрытие
и исчезновение строки; полный PASS этим префиксом не заявляется.
До переноса категории, refresh, проверок сохранности, reset и отмены изменённого черновика
выполнение не дошло. Это ошибка обращения теста к отсутствующему semantics-узлу,
не доказанная потеря правок или дефект production refresh/reset.

В phone-layout категории реализованы LazyRow: после добавления служебного избранного
и подборки нужный chip может находиться вне составленной области. В тесте добавлен
`revealCategory`: `performScrollToNode` горизонтального списка и assertion видимости
перед обращением к Formats/Все. Тот же приём прокрутки к невидимому узлу уже применяется
в других Compose-тестах проекта. Сам long press и drag остаются touch-событиями;
assertions реального переноса, нового savedAt/имени, сохранности и reset не ослаблены.
Скриншот/semantics дерева в момент FAIL этот метод не сохранял; полный контекст геометрии
по одному stack trace не восстановлен. Окончательный вывод о runtime после исправления
требует нового отдельного назначения, поэтому статус не повышен.

Финальный исправленный тест: blob `259685bce6b1b822bcf5d0e885044bbbcab8afef`,
SHA-256 `c38d4dd3e81204b9e38a736c7e06a9064b7e7cf084cb624ca3771a01e22eb829`.
Проверка типов исправления — отдельная сборка той же пары с тем же лимитом 720 с,
filter `FERVOTV-43 A1 category-reveal fix APK pair compilation only`; результат ниже.
**Повторного instrumentation нет: за назначение выполнен ровно один device-метод.**

### Проверка компиляции исправленного теста

`run-l1u02izb`: **PASS**, exit 0 / 124.495 с; `BUILD SUCCESSFUL`,
86 задач (4 выполнены / 82 up-to-date). `compileUiTestAndroidTestKotlin` выполнен;
`live_descendants=[]`, `cleanup_errors=[]`. Тот же scoped runner, host-lock и deadline 720 с.
Проверен исправленный blob `259685bce6b1b822bcf5d0e885044bbbcab8afef` поверх базы `5406463`.
Логи/metadata: `.gradle/scoped-check/run-l1u02izb/{output.log,result.json}`,
исходник и хеши — `.gradle/f43-final/{source-fixed.json,apks-fixed.json}`.

Финальная пара **после исправления**, на устройство не устанавливалась и не запускалась:

- app-tv-uiTest.apk: `8044bba955c08652239b217504751b08d5615b7ce9a5ebe90944200fcac9c975`.
- app-tv-uiTest-androidTest.apk: `1248882a2b2baab7a51f07804ec99b6de341bc7afc8931b36236d0814f2095a5`.

Компиляция финального теста подтверждена; runtime прокрутки, drag/Save/refresh/reset/cancel
не проверен. A1 не объявляется закрытой приёмкой. Для арбитра остаток — новое отдельное
назначение на один phone touch метод с этой парой, без повторов F47/F49.

### Cleanup и evidence

Device runner держал serial-lock до force-stop обоих изолированных пакетов;
`live_descendants=[]`, `cleanup_errors=[]`. Дополнительный read под тем же serial-lock:
`test_processes=[]`; затем lock освобождён, приватный handoff переведён в RELEASED.
Reverse mappings и внешний сервер не создавались. Локальный loopback server закрыт/join
штатным rule; ошибок teardown нет. Fixture/preferences/override восстанавливает
BoundedDeviceRule после закрытия Activity. Пользовательские release/debug не менялись.

Evidence остаются локально: `.gradle/scoped-check/run-mug6a8gz/{output.log,result.json}`,
`.gradle/scoped-check/run-uv70z6fp/{output.log,result.json,command-5.log}`;
`.gradle/f43-final/{source.json,apks.json,device.log,device-cleanup-private.json}`.
Нативный instrumentation даёт текстовый результат, отдельный JUnit не создавался.
Сводный реестр и спецификации обновлены финализатором в этой эпике; статусы 12 ✅ / 27 🟡 сохранены.
Полный suite, F47/F49, physical TV, кадры, нагрузка и Projects пропущены.

Финальная документальная проверка: `git diff --check` PASS; 39 ID и статусы совпадают
в реестре, roadmap и спецификациях (12 ✅ / 27 🟡); 26 новых локальных ссылок/якорей
проверены, недоступных нет. Исторический полный suite и новые device PASS этим не заявляются.


## Приёмка A1 после повторного запуска — 03.12.2026

### История повторного ADB и точечное исправление

По прямой просьбе владельца «Запусти еще раз проверку через adb» выполнен
`run-68i_p_wq` на `9f69ccfdb4e835a2ec250bac6b95c2cc9f1cb444` с парой из
`run-l1u02izb`: **FAIL**, exit 1 / 18.228 с, 1 тест / 1 failure / 0 skipped.
Прокрутка к категории прошла, отказ на `LiveGuideUiTest.kt:239`: matcher только по
тексту Formats нашёл два узла — chip фонового экрана и строку диалога перемещения.
До assertions Save/refresh/reset/cancel выполнение не дошло.
Метаданные/stack: `.gradle/scoped-check/run-68i_p_wq/{result.json,command-5.log}`;
cleanup чистый, дополнительный private read подтвердил отсутствие тестовых процессов.

Исправлены обе проверки изменения черновика и matcher ручки: они ограничены
`hasAnyAncestor(isDialog())`. Этот же приём используется существующими Compose-тестами.
Сравнение геометрии, реальный touch drag, проверка сохранённого порядка и отмены,
ожидание нового savedAt/Provider TS refreshed и все reset assertions сохранены.
Никакие production-файлы, фикстуры, ресурсы, зависимости или runner не менялись.

### Проверенные исходники и сборка

База — `9f69ccfdb4e835a2ec250bac6b95c2cc9f1cb444` с описанной правкой теста;
проверенный blob LiveGuideUiTest.kt: `be2aabd5cceb1869a4b7af09b6933d898ce4328a`,
SHA-256: `cd9ad9a456c9f7bf02440b94d69aa0dc7586333e4d4f484875e06563644b6c37`.
Проверенный source/blob не менялся после сборки и запуска; последующие изменения — документация.
Production APK совпадает с прежним W1, но PASS нового метода подтверждён именно новым запуском.

```bash
JAVA_HOME=/home/divarion_d/.local/share/jdk-17 \
ANDROID_HOME=/home/divarion_d/Android/Sdk \
GRADLE_USER_HOME="$PWD/.gradle/f43-final/user-home" \
JAVA_TOOL_OPTIONS="-Duser.home=$PWD/.gradle/f43-final/java-home" \
tools/run-scoped-check.sh --kind build --deadline 720 \
  --filter 'FERVOTV-43 A1 dialog-scoped reorder selectors APK pair' -- \
  ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process \
  --console=plain :app-tv:assembleUiTest :app-tv:assembleUiTestAndroidTest
```

Штатный общий host-lock; готовые local Gradle cache/debug-keystore из предыдущей сборки.
`run-h7ttntmi`: **PASS**, exit 0 / 61.436 с;
Kotlin androidTest и упаковка финальной пары выполнены, `BUILD SUCCESSFUL`.
`live_descendants=[]`, `cleanup_errors=[]`.

SHA-256 именно проверенной пары:

- app-tv-uiTest.apk: `8044bba955c08652239b217504751b08d5615b7ce9a5ebe90944200fcac9c975`.
- app-tv-uiTest-androidTest.apk: `76b84bb04a179f65b5a93b6f36ddf5c75025a80427fdd3f4148c0ea8a60e1f0f`.

### Device PASS и границы

Настоящее устройство: **телефон TECNO CH6i, Android 13 / API33**, эффективный режим
**phone touch**, проверяемый BoundedDeviceRule. Не forced-TV и не аппаратный TV.
Параллельного запуска нет: предыдущий метод уже завершился; под serial-lock подтверждены
состояние device и отсутствие процессов тестовых пакетов. Новое владение согласовано
прямым поручением владельца/арбитра и записано в приватный handoff; serial не включён в git.

```bash
ANDROID_SERIAL=<serial-из-приватного-handoff> \
ADB=/home/divarion_d/Android/Sdk/platform-tools/adb \
tools/run-scoped-check.sh --kind device --deadline 300 \
  --filter 'app.iptvplayer.LiveGuideUiTest#channelMenuFavoritesHiddenResetAndReorderCancel' --mode phone
```

`run-este_4vt`: **PASS**, exit 0 / 24.82 с;
instrumentation **OK (1 test), 1 выполнен / 0 failures / 0 errors / 0 skipped**.
С новой парой выполнен ровно один назначенный метод; F47/F49 не повторялись.
Достигнуты все assertions метода, включая две проверки фактически изменённого черновика,
сохранённый порядок после Save/refresh, новый savedAt/имя второго канала, сохранность
избранного/скрытия/пользовательского имени/порядка/состава подборки, reset имени/видимости/
порядка и сохранность избранного/подборки/EPG-сдвига/настроек, отмена изменённого черновика.
Точечный PASS закрывает назначенный A1 маршрут; полные LIVE/UI ID и P1 не повышены.
Остатки — межисточниковое избранное, порядок каналов/избранного, остальные действия подборок,
управление категориями/диапазонами целиком, изоляция другого источника, physical TV;
нагрузочный paging и кадровые критерии не измерялись. Массовое EPG/реальный Xtream отдельно.

### Evidence и cleanup

Локальные source/APK metadata: `.gradle/f43-dialog-scope/{source.json,apks.json}`;
логи/metadata сборки: `.gradle/scoped-check/run-h7ttntmi/{output.log,result.json}`;
device: `.gradle/scoped-check/run-este_4vt/{output.log,result.json,command-5.log}`.
Отдельный JUnit нативный runner не создавал; текстовый итог находится в command-5.log.
Приватное владение/cleanup: `.gradle/f43-dialog-scope/cleanup-private.json` и
`/tmp/fervotv43-device-handoff.json`, состояние RELEASED, ready=true.

Build/device: `live_descendants=[]`, `cleanup_errors=[]`. Дополнительный read под
serial-lock: `test_processes=[]`, lock освобождён после проверки. Runner остановил
обе `.uitest`/`.uitest.test`; reverse mappings и внешний сервер не создавались.
Loopback server закрыт/join в rule без teardown errors; BoundedDeviceRule восстановил
fixture/preferences/override после закрытия Activity. Release/debug пользователя не менялись.

Общие статусы обновлены только для достигнутых management-проверок, без повторной финализации A2:
все 39 P1 ID сохранены, **12 ✅ ранее / 27 🟡**, итог P1 **частично**.
Полный suite, F47/F49, physical TV, кадры, нагрузка и Projects пропущены.
CI итогового коммита и новый финальный вердикт остаются гейтами арбитра;
final-review, merge, force и deploy агент не запускает.

`git diff --check` PASS. Проверка структуры/статусов всех 39 ID, соответствия 27 строк
evidence/остаткам и нового локального якоря PASS; source/APK хеши совпадают с прогоном.
Метаданные сверки — `.gradle/f43-dialog-scope/docs-check.json`.
