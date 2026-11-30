# FERVOTV-17: per-frame/phase/sampling диагностика — текущий итог

## Что установлено

Для конкретного кадра №2 установлен причинный путь диагностической задержки: queued vsync ждёт, пока main thread выполняет `measureAndLayoutForTest` через Compose test clock; внутри идёт реальная subcomposition/измерение LazyGrid и текста. Это не blocking import на main и не доказанная аппаратная проблема. Нельзя вычесть этот участок как «накладные расходы» и принять FAIL: это реальная недоступность main в данном инструментированном маршруте.

Сам sampling увеличивает время исполнения. Ниже объясняется этот диагностический кадр, а не приписываются все4698мс исходным824/913мс. Единственность причины исходного unprofiled FAIL и производственный эффект будущего исправления этим одним запуском не доказаны; A1 остаётся непринятым. Production исправления не разрешены текущим назначением и не вносились.

## Изменение и проверки по назначению

Изменён только `CatalogPerformanceUiTest.kt`: opt-in `-e catalogDiagnostics true` ограничен small/phone/API>=26, сохраняет все12 перечисленных метрик для каждого callback, обе базы времени callback/фаз, thread/tid/is_main, регистрацию/удаление listener и timed() в Trace. Sampling16MiB/1000мкс начинается перед loaded=true и останавливается в finally после first-screen/deep-page; есть резервная остановка в общем cleanup. У обычного запуска sampling/JSON диагностика выключены. Прежние100мс/200мс, guards, frame counts, semantics/assertions и границы listener/timed не менялись; кадры не фильтруются, включая first-draw.

Scoped build: `run-drqr6u4j`, `:app-tv:assembleUiTestAndroidTest` с прежним source init (только CatalogPerformance/UiFixtures/UiTestPackage),1worker/in-process/heap1g/deadline720с; PASS,exit0/46.693с,cleanup чистый. Production target APK не пересобран, SHA256 до/после совпадает. A2/A3/fixture tests/full suite/production APK build не повторялись.

Единственный device run: `run-12b4ybie`, small/phone, прежний явный serial, device/Awake/serial-lock, unchanged runner deadline300с, Perfetto. Exit1/27.257с, instrumentation1 FAIL/0skip. Import541.600615мс, live/VOD search16.136923/12.478154мс, first-screen10741.680846мс, deep-page1840.342154мс. Сохранены6/6 callback-записей и20 фазовых событий; все исходные aggregates (frames/max/slow/dropped) точно восстанавливаются из raw записей. Sampling2,330,850байт, stopped=true, `data-file-overflow=false`. Итого5/6>100мс,max4698.339758мс,dropped0; FAIL сохранён. После этого запуска больше не было ни small, ни остальных ступеней.

## Все кадры, без отбора

| Frame | Intended vsync (ns) | First draw | Total ms | Unknown ms | Layout ms | Draw ms | Phase at intended vsync |
|---|---:|---:|---:|---:|---:|---:|---|
| 1 | 19278481025938 | 0 | 3744.800133 | 3111.348672 | 10.232307 | 449.737000 | first_screen_ms |
| 2 | 19282412046237 | 0 | 4698.339758 | 4354.765373 | 1.549231 | 314.561231 | first_screen_ms |
| 3 | 19286809326162 | 0 | 328.813371 | 290.819910 | 0.461308 | 20.373231 | first_screen_ms |
| 4 | 19287508487873 | 0 | 8.361583 | 1.572583 | 0.204307 | 0.209308 | between timed phases |
| 5 | 19287591765233 | 0 | 1507.914069 | 1407.288839 | 0.247616 | 92.037230 | deep_page_ui_ms |
| 6 | 19289191667369 | 0 | 129.612164 | 118.413164 | 0.275384 | 3.795000 | deep_page_ui_ms |

Полный набор стадий, включая input/animation/sync/command/swap и сырые ns, находится в `small/metrics.json`. Таблица лишь сокращает колонки; все шесть кадров оставлены, включая здоровый кадр №4. first_draw=0 у всех шести, но фильтра по этому признаку нет.

## Кадр №2: точная привязка

- intended_vsync_ns=`19282412046237`, vsync_ns=`19286758615740`; callback_tid4908, target main PID4826. TOTAL=`4698339758ns`, UNKNOWN_DELAY=`4354765373ns`; layout stage1.549231мс, draw314.561231мс, animation2.601231мс, input0.010692мс, sync0.878153мс, command17.265154мс, swap6.056693мс. Стадии не вычитались и не нормализовались.
- Фаза `first_screen_ms`: uptime `[19276748921994,19287490448764]`, вызвана JUnit-потоком tid4857/is_main=false. Регистрация/удаление listener: main tid4826/is_main=true. Импорт шёл на tid4857/is_main=false и закончился `19276649280763`, за5.762765474с до intended-vsync кадра №2.
- В фазовых событиях сохранены System.nanoTime (uptime) и elapsedRealtimeNanos (boottime). Median offset=`8652276813761ns`, min/max=`8652276782222/8652276819376ns`; разброс37.154мкс меньше шага sampling1мс. Поэтому очередь кадра переводится в Perfetto `[27934688859998,27939043625371]ns`.
- Она целиком пересекает `IdleResource.Compose-Espresso link`;4050.894мс из4354.765мс (около93%) пересекаются с `AndroidOwner:measureAndLayout`, slice105647. Обработка реального vsync соответствует `Choreographer#doFrame 6888700`, slice124273: ts27939042713755ns,dur321490385ns. Погрешность границы около1мс согласуется с sampling; это не повод выбирать другие кадры.

ART trace version3/clock=dual импортирован Trace Processor напрямую. Его main tid=3 — trace-local ID, а header pid=4826 связывает его с Android main, не с OS tid3. В середине UNKNOWN_DELAY активна цепочка:

```text
Espresso UiController.loopMainThreadUntilIdle
  → ComposeIdlingResource.isIdleNow
  → AbstractMainTestClock.advanceTimeByFrame
  → TestMonotonicFrameClock.performFrame
  → AndroidComposeUiTestEnvironment
  → AndroidComposeView.measureAndLayoutForTest
  → LazyGridMeasure / LazyGridMeasuredItemProvider
  → TextStringSimpleNode.measure / ParagraphLayoutCache
```

В method trace `measureAndLayoutForTest` занимает примерно4051.529мс; совпадает с Perfetto4050.894мс с точностью sampling. В рассматриваемой очереди нет sampled main SQLite frames. Это устанавливает механизм задержки: принудительный test-frame вызывает реальную долгую UI-работу перед обработкой физического vsync. Данные не доказывают, что эта работа была бы быстрой при естественном Android frame clock; менять assertions или принимать FAIL нельзя. Для количественной оценки production нужна отдельная назначенная проверка после выбранной доработки драйвера/интерфейса.

## Ограничения и следующий предмет назначения

Perfetto сообщил1 отрицательный timestamp и4,751,360bytes/145chunks overwritten в общем ring buffer. Поэтому полная startup/system история не считается полной. Все10 F21 phase spans и конкретные события рассматриваемой очереди в trace присутствуют; соответствие подтверждено независимыми per-frame clocks и ART trace без overflow. Отсутствие отдельных остальных системных событий не превращается в оправдание/приёмку FAIL. `gfxinfo` после завершения снова не нашёл процесс и не используется как per-frame evidence.

Текущее назначение полностью использовано. Следующий предмет для арбитра — отдельная ограниченная доработка performance-драйвера: устранить управление измеряемым UI через synthetic MainTestClock, сохранив проверки реального экрана, полный FrameMetrics интервал, все кадры и100/200мс. Это предложение по установленному пути вызова, не уже проверенное исправление и не гарантия ускорения UI. Production изменения — только по отдельному назначению; новая малая приёмка после исправления тоже требует назначения. Большие ступени/forced-TV до принятого small не запускать.

## Evidence и cleanup

- `.gradle/f17-frame-stages/small/{metrics.json,small.perfetto-trace,small-methods.trace,display-preflight.json,trace-owner.json,trace-cleanup.json,adapter-cleanup.json}`.
- `.gradle/f17-frame-stages/{all-frames.md,data-check.json,sampling-header.txt,frame2-correlation.json,correlate-frame2.sql,correlate-frame2.csv,max-frame-methods.sql,max-frame-methods.csv,method-focus.sql,method-focus.csv,perfetto-main.csv,phase-vsync.csv,method-main.csv,method-overview.csv}`. SQL воспроизводится `trace_processor_shell <trace> -q <sql>`; ART sampling открывается тем же процессором как отдельный trace. Часы ART/FrameMetrics — uptime, Perfetto — boottime; offset сохранён, нельзя совмещать их без пересчёта.
- HEAD до публикации `daef1506d701f3020ea5332fbf847561865e8134` плюс патч diagnostic test; точный SHA256 test-source/production target APK, baseline dirty, build/device команды, input/artifact SHA256 и result/cleanup в той же папке. Serial только в приватной command/log evidence. Shared runner и production не менялись; локальный adapter передаёт catalogDiagnostics/input/catalogRunId и собирает sample перед удалением private файлов.
- Build/device result `.gradle/scoped-check/run-drqr6u4j/` и `run-12b4ybie/`: live_descendants=[],cleanup_errors=[]. Проверено отдельно: процессов .uitest нет; input,DB,sidecars,private sample и каталог удалены после сбора; override восстановлен побайтно; собственный Perfetto PID завершён и remote trace удалён; исходный Asleep восстановлен.

A1 не принят. Production fix, повтор small, A2/A3, большие ступени/XMLTV/forced-TV, полный suite, accept-wave/final-review/merge/deploy и действия с PAT не выполнялись. Далее сохранён прежний разбор как история до назначения этого probe.

---

# FERVOTV-17: разбор медленных кадров F21

## Итог и граница вывода

Подтверждена длительная работа CPU на main thread при композиции и измерении Compose. В том же интервале тестовый Compose–Espresso idler выполняет реальную UI-работу. Разделить стоимость продукта и влияние синтетических кадров драйвера, а также однозначно связать конкретный FrameMetrics TOTAL с этими участками пока нельзя. Причина уровня конкретного изменяемого вызова не установлена. Аппаратная причина не доказана; исправление production или изменение замера по предположению не вносились. Исходный FAIL 824мс остаётся FAIL; диагностический FAIL 913мс его не отменяет.

## Что проверено без повторения принятых гейтов

HEAD `daef1506d701f3020ea5332fbf847561865e8134`. MainActivity/A2, документация A3, CatalogPerformance и APK не изменялись и не пересобирались. Проверены сохранённые metrics, полный код listener/timed/import, blocking PlaylistStore/LibraryStore API и production LibraryScreen.

Проведён ровно один разрешённый small/phone на прежнем явном serial, TECNO CH6i/API33; перед instrumentation runner проверил device, adapter подтвердил Awake. Использованы штатный serial-lock, неизменённый runner deadline300с и те же APK (SHA256 в `.gradle/f17-frame-diagnostic/apk-sha256.json`). Фикстура26598байт,100live/150movies; fixture tests не повторялись. Внешняя Perfetto с буфером32MiB и пределом45с запущена перед instrumentation и остановлена по собственному записанному PID; снималась UI/ART/scheduler/FrameTimeline трасса. Исходники теста, набор кадров и критерии не менялись; прогрева нет.

`run-x6xcy4om`: exit1,14.980с, instrumentation1 FAIL/0skip. Метрики: import612.817538мс; live search15.084385мс; VOD search12.916мс; first page15.586077мс; first screen1334.648385мс; deep page478.677538мс. FrameMetrics:6 кадров,3 post-import,3>100мс,max913.271786мс,dropped0. Диагностическая трассировка имеет собственную стоимость; количественное увеличение824→913мс не выдаётся за регрессию продукта. FAIL воспроизведён при прежних100мс/200мс. Medium/large/XMLTV/forced-TV и остальные тесты не запускались.

## Границы существующего измерения

- Listener подключается после setContent/spinner и до timed(import_ms); отключается после UI/deep-page и waitForIdle. Он считает всё внутри этого окна, включая spinner, первый показ, работу драйвера и прокрутку. Нет временных меток подключения/отключения listener и фаз в отчёте.
- Сохраняются только суммарные frames/max/slow/dropped. Нет индивидуальных INTENDED_VSYNC/VSYNC timestamps, UNKNOWN_DELAY/LAYOUT_MEASURE/DRAW/SYNC/COMMAND/SWAP и FIRST_DRAW. Поэтому максимум913мс не имеет идентификатора кадра для точной привязки к трассе.
- screenReady читается на HandlerThread при доставке callback, а не по времени производства кадра; это не точная фазовая метка. Ничего не исключалось и не переименовывалось в PASS.
- first_screen_ms заканчивается на видимой semantics-строке; по текущей трассе нет самостоятельной метки момента физического представления именно этого кадра.

## Доказательства в трассе

Целевой PID1785/UPID751 установлен по main thread `.fervotv.uitest`, runner thread1925 и FrameTimeline layer `io.github.divarion_d.fervotv.uitest/androidx.activity.ComponentActivity`. Process.name остался zygote64: первоначальное сканирование process_stats было до запуска APK. Не путать с другим пользовательским debug-процессом; выводы ниже только по PID1785.

| Участок | Длительность | Что действительно видно |
|---|---:|---|
| Recomposer:recompose, slice74828 | 459.096мс | main Running457.187мс; ожидание scheduler<1мс |
| Вложенный Compose:recompose, slice74833 | 378.973мс | 573 непосредственных VerifyClass события,214.649мс; входят в378.973, а не прибавляются к нему |
| VerifyClass LiveScreenKt | 50.760мс | часть первой композиции; LibraryScreen вызывает общий isWideLayout из LiveScreen.kt |
| IdleResource.Compose-Espresso link, slice80732 | 512.946мс | main Running478.595мс; внутри находится реальный layout351.871мс, это не чистый overhead драйвера |
| Вложенный AndroidOwner:measureAndLayout, slice81521 | 351.871мс | 13 вложенных recomposition120.984мс и applyChanges52.544мс; оба включены в351.871 |
| Последующий AndroidOwner:measureAndLayout, slice83429 | 372.419мс | main Running371.602мс;12 вложенных recomposition113.433мс; нет отдельных меток фазы теста |
| Единственный найденный main SQLite monitor contention, slice80156 | 11.519мс | ожидание nativeOpen соединения arch_disk_io_2; не объясняет сотни миллисекунд CPU внутри Compose |
| RenderThread DrawFrames6251033 | 72.137мс | наблюдаемый участок render thread; это не доказательство аппаратной причины913мс |

Импорт в тесте — прямой blocking вызов из JUnit worker (в трассе tid1925); runOnUiThread вокруг него отсутствует. В коде Room запрещает обычные main-thread запросы по умолчанию. SQL-события для каждой операции импорта не были получены, поэтому абсолютное отсутствие любого main-thread обращения к БД этим trace не доказывается; найденное11.519мс ожидание явно сохранено.

Локальный javap фактически используемого Compose ui-test-android1.7.6 подтверждает: ComposeIdlingResource.isIdleNow при autoAdvance может вызвать MainTestClockImpl.advanceTimeByFrame до100 раз за один вызов. Это механизм тестового драйвера, а не100 доказанных вызовов в данном trace. Трасса показывает исполнение Compose внутри idler; без per-frame/фазовых меток нельзя объявить драйвер единственной причиной или вычесть этот участок из критерия.

## Чего не хватает

1. Соответствия каждого из шести FrameMetrics кадров конкретному vsync и фазе теста. В trace10 FrameTimeline строк (одна незакрытая), включая Activity launch/teardown за пределами listener; у них другое окно наблюдения. Нельзя выбирать удобные строки как замену исходным шести кадрам.
2. Разложения913мс на ожидание main и стадии конкретного кадра. Нынешние агрегаты его не сохраняют.
3. Sampling Java/Kotlin стека внутри двух длинных layout и оставшейся части recomposition, чтобы выбрать минимальный исправляемый вызов продукта либо подтвердить конкретную помеху драйвера. ART VerifyClass объясняет лишь часть времени.
4. Trace Processor сообщил3 отрицательных timestamp, отброшенных парсером; источник не определён. Ftrace overruns/buffer overwrite равны0. Это дополнительное ограничение точной временной привязки, а не разрешение принять FAIL.

`gfxinfo framestats` после завершения instrumentation вернул `No process found`: окно для этого снимка оказалось поздним. Это не per-frame evidence.

## Узкий следующий шаг — только после отдельного назначения

Текущее разрешение на один диагностический запуск использовано. Следующая проверка ограничивается тем же `CatalogPerformanceUiTest#small`, phone, тем же serial и теми же100/150 записями:

1. Только в этом тестовом файле добавить наблюдаемость: Trace begin/end с именами F21.import_ms/first_screen_ms/deep_page_ui_ms внутри timed(); записать время, имя потока и признак main у начала/конца фаз. Регистрацию/удаление FrameMetrics listener также пометить. Наблюдение не переносит границы и не меняет существующие timed/semantics/assertions.
2. В callback сохранить все per-frame INTENDED_VSYNC_TIMESTAMP/VSYNC_TIMESTAMP, FIRST_DRAW_FRAME, TOTAL_DURATION, UNKNOWN_DELAY_DURATION, INPUT_HANDLING_DURATION, ANIMATION_DURATION, LAYOUT_MEASURE_DURATION, DRAW_DURATION, SYNC_DURATION, COMMAND_ISSUE_DURATION, SWAP_BUFFERS_DURATION; не вычитать и не отбрасывать кадры. Сумма стадий не обязана совпадать с TOTAL из-за перекрытий стадий (официальная [FrameMetrics reference](https://developer.android.com/reference/android/view/FrameMetrics)).
3. Включить `Debug.startMethodTracingSampling` с private-файлом и буфером16MiB/интервалом1000мкс только на участке перед loaded=true → после deep-page; stop в finally. Это диагностическое sampling, не новый performance PASS. Сохранить trace до force-stop.
4. Пересобрать только изменённый instrumentation APK через существующий scoped source init, deadline<=720с/1worker/heap1g; production APK/A2/A3 и fixture tests не повторять. Затем один small/phone под прежним bounded device runner300с, serial-lock/device/Awake, Perfetto и теми же cleanup. Сопоставить конкретный медленный FrameMetrics vsync со sampling/Trace-метками. Пороги100/200 и все прежние assertions сохраняются; после FAIL остановиться.

Команда для ровно одного метода после подготовки probe: `tools/run-scoped-check.sh --kind device --deadline 300 --filter app.iptvplayer.CatalogPerformanceUiTest#small --mode phone`, с прежним явным ANDROID_SERIAL и локальным ADB adapter для input/catalogRunId. Полная фактически выполненная команда и env находятся в `.gradle/f17-frame-diagnostic/command.txt`; будущий probe ещё не внесён/не скомпилирован/не запускался. Исправлять isWideLayout/LibraryScreen или тестовый clock до такой привязки означало бы выбрать лишь вклад, а не доказанную причину исходного FAIL.

## Evidence и уборка

- `.gradle/f17-frame-diagnostic/small/{small.perfetto-trace,metrics.json,display-preflight.json,perfetto-start.txt,trace-owner.json,trace-cleanup.json,gfxinfo-framestats.txt,adapter-cleanup.json}`.
- `.gradle/f17-frame-diagnostic/{overview.csv,target-slices.csv,phase-costs.csv,bounded-summary.csv,main-sqlite-wait.csv,attribution-limits.csv,ComposeIdlingResource.javap.txt,apk-sha256.json,trace-sha256.json,processor-provenance.json,input.json,cleanup.json}`; Trace Processor v59.1 скачан из официального manifest и SHA256 проверен, trace наружу не отправлялся.
- `.gradle/scoped-check/run-x6xcy4om/{result.json,output.log}`: live_descendants=[],cleanup_errors=[]. Внешний collector остановлен по своему PID, remote trace удалён после pull; private input/DB/sidecars удалены, override восстановлен побайтно, собственные .uitest процессы остановлены, JSON собран и private каталог удалён. Начальный Asleep восстановлен. Пользовательские release/debug/PAT не затронуты.

Никакого исправления/нового regression PASS здесь не заявлено. A1 остаётся непринятым; код/пороги/артефакты APK не менялись. Повтор принятых тестов, большие ступени/forced-TV, accept-wave/final-review/merge/deploy не запускались.
