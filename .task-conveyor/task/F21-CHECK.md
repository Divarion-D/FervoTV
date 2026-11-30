## F21: назначенный per-frame/phase/sampling запуск завершён — A1 не принят

Scoped instrumentation APK run-drqr6u4j PASS,exit0/46.693с,deadline720с/1worker/in-process/heap1g; target APK не пересобран, SHA256 прежний. В тесте добавлена только opt-in diagnostics small/phone; старые100/200мс/guards/assertions и все кадры сохранены. MainActivity/A2/A3/production не менялись, fixture tests не запускались.

Ровно один small/phone/device/Awake/serial-lock/Perfetto run-12b4ybie: exit1/27.257с,deadline300с,1 FAIL/0skip,5/6 кадров>100мс,max4698.339758мс,dropped0. Все6 callback-записей со всеми стадиями и20 фазовых событий сохранены, aggregates проверены против raw. Private sampling2,330,850байт остановлен в finally, overflow=false. Этот intrusive probe не принимается за количественный production benchmark и не отменяет прежние FAIL824/913мс.

Кадр №2 (intended vsync19282412046237ns) в first_screen_ms: UNKNOWN_DELAY4354.765373мс;4050.894мс в нём заняты measureAndLayoutForTest под Compose–Espresso/test frame clock. Sampling подтверждает путь к LazyGrid/text; импорт уже завершён5.76с назад на JUnit-потоке, main SQLite samples в этой очереди отсутствуют. Привязка через сохранённый boottime↔uptime offset и Choreographer#doFrame6888700. Таблица всех6 кадров, sampling/SQL, ограничения trace и следующий предмет отдельного назначения — F17-FRAME-ANALYSIS.md. Production/драйвер не исправлялись без назначения; больше small, большие ступени/XMLTV/forced-TV после единственного FAIL не запускались.

Результаты и полная воспроизводимая build/device command evidence в `.gradle/f17-frame-stages/`; runner live_descendants=[],cleanup_errors=[]. После сбора удалены private sample/input/DB/sidecars/каталог и remote trace, восстановлен override побайтно/Asleep, own test/Perfetto процессы завершены. PAT/hardware/приёмка FAIL не закрыты. Далее история предыдущих назначений.

---

## F21: диагностический small на прежнем APK — FAIL остаётся открытым

Новое назначение разрешило один диагностический run; выполнен run-x6xcy4om на daef150 (APK SHA256 неизменны), small/phone/API33/device/Awake/serial-lock, deadline300с. Exit1/14.980с, instrumentation1 FAIL/0skip; FrameMetrics3/6>100мс,max913.271786мс,dropped0; search15.084385/12.916мс. Пороги/кадры/assertions не менялись. A2/A3/compile/APK, большие ступени и forced-TV не повторялись.

Внешняя Perfetto подтверждает длительные UI CPU-участки: Recomposer459.096мс, VerifyClass214.649мс внутри него, layout351.871мс внутри idler512.946мс, последующий layout372.419мс. Main SQLite lock11.519мс сохранён как отдельный факт. Стоимость UI и эффект autoAdvance/idler не разделены причинно для конкретного медленного FrameMetrics кадра: нет per-frame timestamps/стадий и фазовых меток; у trace3 отброшенных отрицательных timestamp, gfxinfo после завершения пуст. Аппаратная причина не установлена; speculative fix/новый PASS не заявляются. Старые824мс и диагностические913мс остаются FAIL, диагностический overhead не выдаётся за количественную регрессию.

Полный разбор и воспроизводимый следующий узкий шаг — [F17-FRAME-ANALYSIS.md](F17-FRAME-ANALYSIS.md), evidence `.gradle/f17-frame-diagnostic/` и `.gradle/scoped-check/run-x6xcy4om/`. После отдельного назначения нужен один small с временными метками всех FrameMetrics/фаз и private sampling UI, при прежних100/200мс и всех assertions. Текущее разрешение исчерпано, следующий probe не внесён/не скомпилирован/не запущен. Owned cleanup, byte-for-byte override и Asleep подтверждены; Perfetto PID завершён, remote trace/private input/DB/evidence каталог удалены после сбора. История ниже сохранена; A1/PAT/hardware не закрыты.

---

## FERVOTV-21: актуальный итог после нового назначения владельца

Финальный scoped compile и оба APK подтверждены: run-tfz1hz47 exit0/419.658с, затем run-qi5173nv exit0/285.292с после добавления ui-test-manifest в uiTestImplementation. Общий host-lock, deadline720с,1worker/in-process/heap1g; cleanup чистый. Прежний compile BLOCKED и ошибочная настройка signing run-_j0usrki exit1/35.738с остаются историей. Fixture tests не повторялись. MainActivity A2 отдельно подтверждён одним host-методом (run-53kz_z69,1/1 PASS).

**Device small/phone — FAIL, не PASS.** TECNO CH6i/API33, реальный режим phone/raw_tv=false, 100 live/150 movies. Итоговый run-b8aogvd4: exit1,12.836с, deadline300с; instrumentation1 FAIL/0skip. Импорт564.983385мс, live/VOD search14.938154/12.639384мс (<200), first page16.168мс, first screen1235.080077мс, deep page459.372мс. Кадры:6 всего,3 post-import,3>100мс,max824.015527мс,dropped0. Input26598байт, DB776624байт. Отказ именно по неизменённому исходному критерию кадров100мс; причинность не установлена. После него вся следующая нагрузка остановлена: medium/large/XMLTV и forced-TV не запускались, warming/ослабления порогов нет.

Предшествующие попытки сохранены отдельно: run-t8sh93m2 exit1/8.674с — ActivityRule не нашёл ComponentActivity до measure(); исправлена одна variant dependency в app-tv/build.gradle.kts, release не менялся. Его cleanup_errors=["1"] вызван отсутствующим JSON в локальном adapter; отдельная recovery под serial-lock выполнена, исходный result не переписан. Run-4eq3d18f exit1/22.361с — импорт/поиск выполнены, дисплей Asleep, Compose hierarchies/frames отсутствуют. Read-only проверка установила sleeping display без показываемого keyguard; последний small выполнен после wakeup под тем же serial-lock. Это три отдельных FAIL, а не успешная device-матрица.

На всём пути применяется существующий bounded device runner с исходным serial-lock/deadline300/TERM-KILL20 и локальным ADB adapter только для input/catalogRunId/сохранения private override. Сам runner, production и CatalogPerformance исходник не менялись; APK собраны отдельно до устройства. Команда, исходники adapter и init scripts, result/metrics в `.gradle/f17-finish/` и `.gradle/scoped-check/`. Малый input сгенерирован один раз, run-covxcpmf exit0/0.179с; прошлые3 fixture tests не повторялись.

Итоговая cleanup проверена отдельно: test-процессов нет, собственные input/DB/sidecars удалены, private metrics собраны локально и каталог удалён, tv override восстановлен побайтно, экран возвращён в Asleep; release/debug и серверы/reverse не тронуты. Evidence `.gradle/f17-finish/{cleanup.json,validation.json,source-final.json,device-command.txt,input.json,phone-small-awake/metrics.json}`. HEAD запусков fcb18582a63846b807b4cc91891638f24882b88c плюс сохранённый рабочий патч; исходники A2/BackgroundStatus/CatalogPerformance не изменялись после проверки. Дальнейшая device-приёмка требует разбора кадров и нового назначения. Передача In Review не закрывает A1/PAT/hardware. Ниже исторические записи.

---

# FERVOTV-21

Реализация завершена; fixtures PASS3/3, scoped compile прошлой версии PASS; compile нового REWORK P2/A2 BLOCKED до host-окна после F20, device acceptance BLOCKED. Подробности нового REWORK в конце; ранние BLOCKED ниже сохранены как история. База HEAD при проверке: `5728f0761470692823d82d66ec81fe8b81ab26e8`. Production не менялся.

## Что добавлено

- `tools/catalog-fixtures.py`: один выбранный потоковый вход small (100 live/150 VOD), medium (1000/1500), large (100000/150000) либо отдельный gzip XMLTV. Нет списков входа в RAM, новых зависимостей или генерации media. Exclusive output, byte/storage/time budget, удаление частичного файла при исключении/TERM/INT.
- `tools/tests/test_catalog_fixtures.py`: 3 малых теста — counts/no-overwrite, gzip/XML/оба размера, byte/time/storage и удаление частичного результата.
- `CatalogPerformanceUiTest`: отдельная Room `catalog-performance.db`; потоковый parser/import; до каждой ступени свободные RAM/storage, DB/input/deadline budgets; RAM/storage/DB проверяются каждые250мс, deadline/байты при чтении. SQLite main ограничена половиной DB budget, остальное зарезервировано WAL; остановка за8МиБ до полного бюджета. Точные ресурсные пределы: RAM>=256MiB, storage preflight>=2*DBcap+256MiB, runtime reserve256MiB; input<=320000000 байт; DBcap512MiB или768MiB для EPG. Время240с для small/medium,540с для large/epg плюс внешняя уборка. После провала маркеры всех ступеней удаляются.
- Импорт идёт вне UI; во время него отображается анимированный индикатор, после него настоящий `LibraryScreen` с отдельным Repository/БД. Замеры live/VOD search, first page, first screen, deep page UI, FrameMetrics total/max/>100ms/dropped, sampled heap, free RAM/storage, DB/input sizes. Поиск строго <200мс без прогрева/ослабления. Frame PASS требует наличия кадров, нуля потерянных отчётов и нуля кадров>100мс; причинность медленного кадра остаётся для разбора. Это не тест всего маршрута MainActivity и не TV acceptance.
- Данные `.uitest` и `.uitest.test` проверяются до доступа к файлам; существующая пользовательская БД и настройки источника не меняются. TV override сохраняется/восстанавливается штатным helper. БД, input, frame thread и player удаляются/закрываются после результата. JSON и небольшие pass-маркеры остаются как evidence. Stale benchmark DB блокирует следующий запуск вместо удаления неизвестных данных.

## Фактическая проверка

Команда (deadline60с, только малый fixture):

```sh
tools/run-scoped-check.sh --kind host --deadline 60 --filter tools/tests/test_catalog_fixtures.py -- python3 tools/tests/test_catalog_fixtures.py
```

Runner: `.gradle/scoped-check/run-441recgi/{result.json,output.log}`. Exit124, elapsed30.053с — ожидание занятого `/tmp/fervotv-p0p3-host.lock`, команда Python не стартовала. Выполнено0, skipped0; PASS не заявлен. `live_descendants=[]`, `cleanup_errors=[]`. Повторов нет. После timeout следующая нагрузка остановлена по TASK.md; compile не запускалась. Для будущей компиляции: `:app-tv:compileUiTestAndroidTestKotlin`, one worker/no-daemon/in-process/Gradle1g под общим lock, deadline720с; сузить source нового instrumentation-класса и необходимых sharedUiTest helpers через локальный init script, без изменения общего build contract. Writable Gradle cache скопирован в `.gradle/user-home`, копирование завершено; это не compile PASS.

`ANDROID_SERIAL` не задан; ADB не вызывался, APK не собирались/не устанавливались. Phone touch BLOCKED, phone forced-TV BLOCKED; physical TV пропущен по заданию. Входы больших ступеней не генерировались; phone import/search/page/frame evidence пока отсутствует.

## Воспроизводимый device протокол для назначенного владельца

Выполнять отдельно по одному методу под serial-lock и bounded supervisor; не начинать следующую ступень после BLOCKED/FAIL/OOM/timeout. Сначала собрать .uitest APK в отдельном host-окне. Требуется explicit serial со статусом device. Общий runner сейчас не поддерживает передачу input/catalogRunId и600с, поэтому это передано арбитру, обхода locks нет.

1. Выбрать уникальный `catalogRunId` и mode (`phone` либо `phone-forced-tv`). Для второго режима начать новую small-сессию. Малый и medium методы <=300с, большие <=600с; TERM, через20с KILL только своих процессов. Взять serial-lock по существующему SHA256(serial) convention до push/launch/cleanup.
2. Сгенерировать только выбранный вход: `python3 tools/catalog-fixtures.py small /tmp/f21-input --seconds 120 --max-bytes 320000000` (потом medium, large или epg). Путь должен отсутствовать. Сохранить JSON stdout: stored_bytes/unpacked_bytes. Не копировать/генерировать все ступени заранее. EPG-003 относится к распакованным300000000 байт; gzip-размер синтетики измеряется,30МБ не обещается.
3. Внутри serial-lock создать private directory и передать поток через run-as (пакет только `.uitest`):

```sh
adb -s "$ANDROID_SERIAL" shell run-as io.github.divarion_d.fervotv.uitest mkdir -p files/catalog-performance
adb -s "$ANDROID_SERIAL" shell run-as io.github.divarion_d.fervotv.uitest sh -c '"cat > files/catalog-performance/input"' < /tmp/f21-input
```

4. Под bounded supervisor выполнить один метод (`small`, `medium`, `large`, `xmltv`); аргументы:

```sh
adb -s "$ANDROID_SERIAL" shell am instrument -w -r \
  -e class app.iptvplayer.CatalogPerformanceUiTest#small \
  -e expectedMode phone -e catalogRunId F21_UNIQUE_SESSION \
  io.github.divarion_d.fervotv.uitest.test/androidx.test.runner.AndroidJUnitRunner
```

5. Дождаться exit, проверить instrumentation FAIL/OK (код adb сам по себе недостаточен), сохранить stdout и private `files/catalog-performance/{small,medium,large,epg}.json` через run-as. При штатном окончании тест удаляет input и свою БД; marker PASS разрешает ровно требуемый следующий метод в той же сессии/режиме. Сохранить оба input размера и DB/frame/search/page metrics даже при отказе.
6. На любом исходе завершить только свои `.uitest/.uitest.test`, дождаться owned descendants; собрать evidence до удаления. При аварийном kill удалить только принадлежащие запуску `catalog-performance.db`/`-wal`/`-shm`/`-journal`, private input и pass-маркеры; восстановить прежний override, если процесс был убит до finally. Не закрывать AppDb singleton, не чистить release/debug. Удалить `/tmp/f21-input`; после переноса evidence удалить private `catalog-performance` directory. HTTP/ffmpeg/reverse mappings здесь не нужны.

## Остатки

См. текущую передачу FERVOTV-21 в `.task/HUMAN.md`: host-lock, явный serial и bounded600с/input контракт. Разница EPG-003/roadmap сохранена как известное расхождение; конкретная цель XML300МБ уже выбрана и не требует нового решения для продолжения F21. Отсутствие device не выдаётся за PASS; успешного TV-прогона нет.


## Уточнение арбитра: история отделена от F21

Унаследованная часть HUMAN перенесена побайтно в `.task/F21-INHERITED-HUMAN.md` и совпадает с `5728f0761470692823d82d66ec81fe8b81ab26e8:.task/HUMAN.md`. SHA256: `34ad49a6c69c96125970ebad6f7cf9afc747d1c080399289559f82fa3530fc07`. Текущий HUMAN содержит только два новых блокера F21 (host-проверки и назначение device-контракта/serial). Старые поручения F19/F10/F11–F16 не исполнялись и не объявляются PASS. Отзыв PAT остаётся открытым в F31; секреты и настройки не читались и не менялись. Текущий путь архива: `.task-conveyor/task/F21-INHERITED-HUMAN.md`.

Это документальное уточнение: product/test/generator код не менялся, новых Gradle/fixture-test/ADB прогонов нет. Прежние exit124/0 tests и device BLOCKED остаются в силе. Отказ human-done из-за agent_running не означает закрытие поручения PAT или успешную проверку F21; human-done не вызывался.


## REWORK P2/A1: XMLTV экран и штатный gzip

На базе ветки `epic/FERVOTV-17` (merge-base `5728f0761470692823d82d66ec81fe8b81ab26e8`) изучены log и branch diff. Исправлены оба замечания `.task/REWORK.md` в `CatalogPerformanceUiTest.kt`:

- XMLTV проходит через production `unpacked()` вместо прямого GZIPInputStream; распакованные байты по-прежнему считает bounded stream, stored size снимается до чтения. Остальные лимиты не менялись.
- После XMLTV открывается настоящий `LiveScreen` с импортированными400 каналами и `preview=false`, после VOD — прежний `LibraryScreen`. Общий first_screen_ms теперь выполняется для всех ступеней. Assertions требуют видимую строку live0/movie0 и хотя бы один FrameMetrics callback после её появления/завершения композиции/запроса перерисовки. Поле `post_import_screen_frames` сохраняется в JSON; одного индикатора для PASS недостаточно. Порог100мс применяется ко всему измерению, включая кадры экрана после импорта. Live/VOD search остаётся <200мс, исходный порядок API search/page перед открытием UI сохранён.

Назначенный rework host-проход (HEAD до изменений `382b0a3bdd07dffb3e7f1b81b85ec5b509ffd7bf`):

```sh
tools/run-scoped-check.sh --kind host --deadline 720 --filter 'CatalogFixturesTest + CatalogPerformanceUiTest compile' -- env ANDROID_HOME=/home/divarion_d/Android/Sdk GRADLE_USER_HOME=/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER-TASKS/FERVOTV-21/.gradle/user-home bash .gradle/scoped-check/f21-check.sh
```

`f21-check.sh`: `set -euo pipefail`, `python3 tools/tests/test_catalog_fixtures.py`, затем `./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain -I .gradle/scoped-check/f21-compile.init.gradle :app-tv:compileUiTestAndroidTestKotlin`. Локальный init script задаёт setSource только для `CatalogPerformanceUiTest.kt`, `sharedUiTest/UiFixtures.kt` и `sharedUiTest/UiTestPackage.kt`; production dependencies компилируются по необходимости, другие instrumentation-классы не назначены.

Результат: BLOCKED, exit124, elapsed30.056с на общем host-lock до старта shell/Python/Gradle; фактически0 tests/0 skip, compile не выполнялась. Evidence: `.gradle/scoped-check/run-8gskb3aq/{result.json,output.log}`; `live_descendants=[]`, `cleanup_errors=[]`. Runner завершился, owned cleanup чистый, после timeout повторов/дальнейшей нагрузки нет. Финальная правка порядка замеров также не скомпилирована. ANDROID_SERIAL не задан: ADB не вызывался, phone touch и phone forced-TV BLOCKED, physical TV пропущен. Fixture generation/большие ступени не запускались.

На входе rework обнаружено уже удалённое `.task/LESSONS-NEW.md` (урок перенесён конвейером в LESSONS.md); удаление не включается в этот commit. Новых уроков нет. Чужие исторические поручения/PAT/секреты/настройки не затрагивались.


## Второй REWORK P2/A1: телегид и название импортированной передачи

Сверены REWORK/TASK/log/diff от merge-base epic/FERVOTV-17 `5728f0761470692823d82d66ec81fe8b81ab26e8` до HEAD `246912c19f190d1ad9971b7d141ec3ab5c15e78e`. Исправлен только CatalogPerformanceUiTest: XMLTV открывает `guide=true`; после видимой строки live0 требуется видимое импортированное название по шаблону `Show [0-9]+`, оно сохраняется в JSON как `visible_programme_title`. На forced-TV название показывает GuideDetails; на phone canvas названий не имеет text semantics, поэтому тест долгим нажатием в области ячейки первой строки открывает меню попавшей под нажатие передачи и проверяет его заголовок. Долгое нажатие использует фактические bounds строки/корня, не фиксированные координаты; playback не вызывается. Если ячейка не содержит передачу, проверка названия не пройдёт. После этой проверки по-прежнему обязательны post-import кадры и прежние пороги. Production/генератор/ресурсные лимиты не менялись.

Назначение арбитра из dirty HUMAN на входе сохранено; оно разрешило один host-проход после nonblocking preflight и запретило device. `flock -n /tmp/fervotv-p0p3-host.lock true` exit0, затем runner самостоятельно взял lock.

Первый этап (deadline720с):

```sh
tools/run-scoped-check.sh --kind host --deadline 720 --filter 'CatalogFixturesTest + CatalogPerformanceUiTest compile' -- env ANDROID_HOME=/home/divarion_d/Android/Sdk GRADLE_USER_HOME=/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER-TASKS/FERVOTV-21/.gradle/user-home bash .gradle/scoped-check/f21-check.sh
```

Evidence `.gradle/scoped-check/run-tjz8gm_x/{result.json,output.log}`: fixtures PASS3/3, failures0/skipped0, unittest elapsed0.006с. Общий exit1/0.170с: JAVA_HOME не задан и java отсутствует в PATH, Gradle не стартовал. Это ошибка окружения команды; существующий JDK17 найден по Makefile, установки/изменения настроек не требовалось. Python unittest XML/JUnit не генерирует: счётчики сохранены в output.log.

Выполнена только оставшаяся компиляция (не повтор тестов), deadline600с, суммарно далеко ниже720с:

```sh
tools/run-scoped-check.sh --kind build --deadline 600 --filter 'CatalogPerformanceUiTest compile' -- env JAVA_HOME=/home/divarion_d/.local/share/jdk-17 ANDROID_HOME=/home/divarion_d/Android/Sdk GRADLE_USER_HOME=/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER-TASKS/FERVOTV-21/.gradle/user-home ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain -I .gradle/scoped-check/f21-compile.init.gradle :app-tv:compileUiTestAndroidTestKotlin
```

Evidence `.gradle/scoped-check/run-hqj28zn3/{result.json,output.log}`: compile PASS, BUILD SUCCESSFUL, exit0, elapsed168.5с; один реальный Gradle,41 необходимых build tasks. Source-filter прежний: только новый CatalogPerformanceUiTest + UiFixtures/UiTestPackage; core/app dependencies собраны по необходимости. Это compile-only, instrumentation-методы не исполнялись; JUnit/skip неприменимы. Kotlin warnings deprecation в ExoEngine и read-only analytics.settings не помешали compile; соседние файлы/настройки не менялись.

Оба result HEAD=`246912c19f190d1ad9971b7d141ec3ab5c15e78e` (до нового commit); оба runner завершены, `live_descendants=[]`, `cleanup_errors=[]`. Host принят в указанном объёме, тесты не повторялись. APK/ADB/device не запускались; phone touch, phone forced-TV остаются BLOCKED до отдельного назначения serial/контракта600с, physical TV пропущен. Большие входы не генерировались. Прежние lock-timeout не переписаны в PASS; исторический HUMAN архив не менялся. Исходное удаление LESSONS-NEW.md оставлено вне commit, новых уроков нет.


## Очередь телефона по назначению арбитра

Арбитр сообщил: SDK `adb devices -l` вернул пустой список; доступ к физическому телефону передан владельцу через F20. Это внешнее сообщение, не новый ADB-прогон F21. Повторного запроса подключения от F21 нет. После появления device очередь serial-lock — F20 → F21; F21 начнёт device-подготовку/нагрузку только после явной передачи свободного телефона после F20. Само появление устройства не разрешает занять serial.

Host scope уже закрыт3/3 fixture tests и scoped compile PASS (run-tjz8gm_x/run-hqj28zn3); код не изменился, повторных проверок/Gradle/ADB нет. Нужный F21 контракт bounded600с/input/catalogRunId остаётся открытым отдельно от подключения. Phone touch/forced-TV BLOCKED; фактических device-метрик и TV PASS нет.


## Передача host-окна F21 → F20

На момент нового назначения арбитра F21 уже завершил bounded `run-hqj28zn3`: exit0,168.5с, `live_descendants=[]`, `cleanup_errors=[]`; runner вернул конечный результат и завершился. При штатном выходе runner его fd/flock освобождены, F21 общую блокировку больше не удерживает. Evidence: `.gradle/scoped-check/run-hqj28zn3/result.json`. Это факт освобождения со стороны F21, не новая проверка текущего владельца lock.

Новых host-нагрузок F21 после этого не начинать. Следующее host-окно назначено арбитром F20: один `compileUiTestAndroidTestKotlin` финального HEAD F20; F21 не запускает его и не останавливает чужие процессы. Device-очередь сохраняется F20 → F21 с явной передачей свободного телефона. Новых тестов/Gradle/ADB в этом уточнении нет.


## Третий REWORK P2/A2: точная граница first_screen_ms

Сверены REWORK/TASK/log/diff ветки от базы epic/FERVOTV-17 `5728f0761470692823d82d66ec81fe8b81ab26e8`; HEAD до правки `b58deb4b6d1f1fd9733b27fce9d4ce0294504cea`. В CatalogPerformanceUiTest только граница timed-блока перенесена: `first_screen_ms` заканчивается после появления live0/movie0 и assertIsDisplayed. Долгое нажатие, ожидание/проверка названия импортированной передачи, сохранение visible_programme_title и ожидание post-import frame callback выполняются следом вне этого таймера. Они по-прежнему обязательны для PASS; guide=true, unpacked(), <200мс search,100мс frame и budgets не изменены. Новых зависимостей/тестовых сценариев нет.

Проверки текущего изменения:0 tests/0 skips, compile не запускалась, exit/elapsed нового runner неприменимы. Последнее назначение арбитра передало host-окно F21 → F20 и запретило новую host-нагрузку F21; передачи обратно нет. Поэтому scoped compile этого изменения BLOCKED по расписанию, а не FAIL компилятора. Повтор неизменённых малых fixture tests пропущен согласно TASK.md. Предыдущие3/3 PASS и compile exit0/168.5с run-hqj28zn3 остаются доказательствами предыдущей версии; на новый HEAD compile PASS не переносится. Новых процессов нет, F21 lock не захватывал/не удерживает; чужие процессы не тронуты.

Оставшаяся проверка после назначения host-окна: команда scoped compile из второго REWORK (JAVA_HOME JDK17, source init script, --no-daemon/--max-workers=1/in-process, deadline<=720с). Нового запуска здесь нет. Device по-прежнему ждёт явной передачи F20 → F21; ADB/телефонные метрики/TV не запускались. Текущие блокеры в HUMAN, история сохранена, исходное удаление LESSONS-NEW.md остаётся вне commit; новых уроков нет.


## Возврат host-окна на объединённой эпике: один запуск

Новое прямое назначение арбитра разрешило только scoped compile финального CatalogPerformanceUiTest с прежними UiFixtures/UiTestPackage, без fixture tests и прочих тестов. Прежний запрет новой host-нагрузки снят только для этого запуска; device/PAT/финальное ревью/master/deploy не назначены. HEAD: `fcb18582a63846b807b4cc91891638f24882b88c`. Исходная незакоммиченная запись финального ревью в PLAN.md сохранена до правок: `.gradle/f21-final-host/baseline.patch`.

Preflight выполнялся короткими `flock -n /tmp/fervotv-p0p3-host.lock true`: exit1 на0.002с и10.006с, exit0 на20.013с (предел180с не достигнут). Preflight не резервирует блокировку. Затем выполнен ровно один существующий bounded runner:

```sh
JAVA_HOME=/home/divarion_d/.local/share/jdk-17 ANDROID_HOME=/home/divarion_d/Android/Sdk GRADLE_USER_HOME="$PWD/.gradle/user-home" ANDROID_USER_HOME="$PWD/.gradle/android-user-home" JAVA_TOOL_OPTIONS="-Duser.home=$PWD/.gradle/java-home" tools/run-scoped-check.sh --kind build --deadline 600 --filter 'CatalogPerformanceUiTest compile' -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain -I .gradle/scoped-check/f21-compile.init.gradle :app-tv:compileUiTestAndroidTestKotlin
```

Старый worktree F21 и его локальный init script/cache отсутствуют. Использованы существующие изолированные каталоги текущей эпики; локальный `.gradle/scoped-check/f21-compile.init.gradle` восстановлен по описанному прежнему setSource-контракту: только CatalogPerformanceUiTest.kt, sharedUiTest/UiFixtures.kt и UiTestPackage.kt. JDK17 взят из Makefile, heap1g не менялся. Product/test/build sources не редактировались; SHA256 трёх файлов до/после совпадает. Это подготовка команды, не подтверждение компиляции.

Результат **BLOCKED**, `run-yo1t5bpi`: exit124, elapsed30.034с, deadline600с. Runner после успешного preflight не получил общий lock за собственный предел30с; output.log пуст (0 байт), Gradle не стартовал. Выполнено0 тестов, компиляция не выполнена; JUnit/skip неприменимы. `live_descendants=[]`, `cleanup_errors=[]`; runner завершён, чужие процессы не останавливались, повторов нет.

Read-only диагностика до/после: `/tmp/fervotv-p0p3-host.lock`, device47/inode4911; доступный `/proc/locks` пуст, открыватели inode в видимых `/proc/*/fd` не найдены. Конкретный PID владельца из этого окружения установить нельзя; конкуренция за lock подтверждена отказом его захвата, источник блокировки не установлен. PID/причина чужой нагрузки не выдумываются.

Evidence: `.gradle/scoped-check/run-yo1t5bpi/{result.json,output.log}`; `.gradle/f21-final-host/{head.txt,command.sh,result.json,preflight.json,lock-owner.json,lock-owner-after.json,source-before.json,source-after.json,baseline.patch}`. Открытый host-пункт обновлён фактическим результатом, не закрыт: финальный Kotlin diff остаётся без compile PASS. Для новой попытки требуется новое назначение согласованного окна; данное назначение исчерпано. Device-остаток, PAT и прежние записи финального ревью сохранены. APK/ADB/fixture tests/большие входы/финальное ревью/merge/deploy не запускались.
