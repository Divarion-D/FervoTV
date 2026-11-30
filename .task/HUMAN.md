## FERVOTV-21: текущая передача

- Арбитру: назначить свободное host-окно и запустить `python3 tools/tests/test_catalog_fixtures.py` (deadline 60 с), затем compile нового `CatalogPerformanceUiTest.kt` с необходимыми sharedUiTest helpers (deadline 720 с; без остальных тестов). Первый runner run-441recgi завершился exit124 на host-lock за 30.053 с, до запуска Python; compile не запускалась, повторов нет. Финальный код не проверен компилятором. Команды и evidence: `.task/F21-CHECK.md`.
- Арбитру: назначить явный ANDROID_SERIAL со статусом device и единственного владельца serial-lock; подтвердить малую ступень, затем medium, затем large (отдельно каждую), XMLTV — отдельно после small. Нужны import/search/page/frame metrics телефона; ни phone touch, ни phone forced-TV сейчас не проверены. Исходный порог поиска <200 мс сохранён.
- Арбитру: для больших device-методов нужен bounded запуск до600 с с TERM/KILL20, serial-lock и cleanup; существующий tools/run-scoped-check.sh допускает максимум300 с и не передаёт catalogRunId/вход. Не менял общий runner вне scope. Команды передачи входа, аргументы и cleanup указаны в `.task/F21-CHECK.md`.
- Арбитру спецификации: согласовать противоречие EPG-003 (`docs/spec/12-epg.md`: XML300МБ, gzip30МБ) и roadmap (`docs/spec/90-roadmap.md`: gzip300МБ). Реализована более конкретная цель EPG-003: >=300000000 байт распакованного XML; оба размера записываются. Многогигабайтный вариант не запускался.

## Сохранённые передачи из базы FERVOTV-21

## FERVOTV-19: текущая передача

- Арбитру: выделить свободное окно host-lock и выполнить `:app-tv:compileDebugKotlin` и `:app-tv:testDebugUnitTest --tests app.iptvplayer.SettingHelpUiTest` через bounded runner, deadline 720 с. Rework: production-компиляция PASS до последнего исправления прокрутки; 3/5 теста PASS, 2/5 FAIL на начальном фокусе из-за UiModeManager fixture. Fixture исправлен, затем run-g_so7d9m завершился exit 124 при ожидании lock за 30.053 с, Gradle не запускался; дальнейшие прогоны запрещены TASK.md. После этого добавлен D-pad scroll handler по анализу установленного ScrollableNode (обрабатывает только PageUp/PageDown). Нужно подтвердить финальную компиляцию и 5 тестов, включая RU/EN прокрутку до конца, обратную прокрутку, Back и отсутствие записи настроек. Evidence: `/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER-TASKS/FERVOTV-19/.gradle/scoped-check/run-g_so7d9m/result.json`; подробности в `.task/REPORT.md`. Не останавливать чужой процесс, использующий lock.
- Арбитру: при интеграции сверить актуальность восстановленных передач ниже; владельцу GitHub подтвердить отзыв и замену ранее раскрытого PAT, если это ещё не сделано. Подтверждения закрытия в назначении F19 нет. Значение токена в чат, отчёт или commit не вставлять.

## Сохранённые передачи из базы FERVOTV-19

Ниже восстановлен исходный файл из 198db439cf7fa65bff4d932e5d81848e42a1a92d без изменения содержания. Исторические статусы относятся к указанным в них ходам; актуальность и закрытие сверяет арбитр при интеграции. Подтверждения замены ранее раскрытого PAT в назначении F19 нет; этот пункт остаётся открытым до подтверждения владельцем. Значения секретов не читать и не копировать.

## FERVOTV-12: текущая передача

Открытых пунктов FERVOTV-18 нет.

Последний остаток закрыт полным PASS `collectionAndCategoryOrderSaveWhileBackDiscardsItemDraft` на HEAD `f2911255e45386c9084d93f6b5e0c68c0c4b0c96`: compile PASS;1 test PASS/0 skipped, exit0/59.380s; финальный порядок `[beta,alpha]` проверен. Runner завершён, cleanup чистый. Дополнительного назначения/запуска не требуется.

## Сохранённые передачи эпики

Ниже без изменения содержания восстановлены записи из базы epic/FERVOTV-10@2a958537. Это история и открытые передачи уже назначенным владельцам F10/последующих волн, а не новые требования владельцу от F12. Их актуализация при интеграции остаётся за F10; восстановление не заявляет проверок или устранения этих остатков.

- W1: в epic/FERVOTV-10 влиты только feature/FERVOTV-11@52ce3e68f2f01794c4e886f15e1340e06e0979ba (merge1ac9784) и feature/FERVOTV-12@132685be65122173a4ad408abff1e0c05cb2191d (mergec4169ae), по одной --no-ff. Конфликты только PLAN.md, объединены записи обеих задач. Остальные refs не изменены. Проверены ancestry, все ID плана, точное совпадение входящих файлов с ветками (кроме объединённого PLAN), XML, diff --check и отсутствие маркеров.
- Незакоммиченные изменения F11 из предыдущего хода сохранены побайтно и НЕ входят в указанный head F11/мерж. Его core regression PASS (run-xpt4qa2c) подтверждает committed core; UI run-04p5t43g: 6PASS/2FAIL относится к dirty LiveNavigationTest. Финальные правки focus/Menu и ожидания Paging после этого прогона не проверены и тоже не вошли в эпическую ветку. Для завершения тестовой приёмки нужен отдельный перенос/коммит этих правок и назначенные проверки, не считать merge или review clean их подтверждением.
- F12: по новому назначению один запуск на epic/FERVOTV-10@ebc182792e8409e49d6832de22b4017247459c5e, compileDebugKotlin PASS + два scheduler-метода EpgSettingsUiTest PASS2/2, failures/errors/skipped0, exit0/258.866s. Evidence .gradle/scoped-check/run-aegt7b1i/ (result.json, output.log, JUnit, source hashes); live_descendants=[], cleanup_errors=[]. Точная команда/источник восстановления/границы в .task/F12-CHECK.md; повторов не было.
- Вход в управление из настроек остаётся интеграционной работой финализатора F10. В этом merge-only шаге приложение дополнительно не менялось. Gradle/ADB/CI/accept-wave не запускались; пользователь повторит приёмку в конвейере.

- Актуализация F11: последний отдельный цикл run-i0_w84ya дал 1PASS (диапазон каналов)/1FAIL (категории: Move не найден после focus+Menu, строка419); остаток эскалирован, нового фикса или прогона здесь не было. F11/F12 worktree уже отсутствовали до начала текущего назначения; существующий dirty patch F11 сохранён дополнительной копией в evidence текущего F12-прогона, к эпике не применён. W2/F13/F14/accept-wave/dispatch-wave не трогались.

- W2 по прямому назначению: feature/FERVOTV-14@217e97c8af96621a1569ffb1f93e2dfd8756e5aa влита merge1db87bb, feature/FERVOTV-13@3e96b1e237feedcd711f8b4b5f8e829763063f65 влита merged3b4c64; оба --no-ff, конфликт только PLAN.md. Все ID плана/записи F12 сохранены; содержимое всех входящих product/test/schema файлов побайтно совпадает с соответствующей веткой; XML/JSON валидны; markers/unmerged/diff --check чисто. Другие branch refs, F13/F14 worktree не изменены; F15/F16 не трогались.
- F13 остаётся host BLOCKED: compile core/app и два targeted EpgStoreTest + EpgBindingUiTest не подтверждены после lock timeout run-aedu53uf. Мгновенный disconnect синхронного Xtream HTTP не гарантирован, вопрос scope остаётся арбитру. В этом merge-only шаге новые Gradle/device/accept-wave/dispatch-wave не запускались; пользователь повторяет приёмку. F11 и вход из настроек остаются прежними остатками.

- Новое назначение F13 на aa0ced5: compile core/app-tv PASS (один запуск run-nrx1j6pb, exit0/146.987s, live_descendants=[], cleanup_errors=[]). Перед первым core-методом nonblocking preflight обнаружил занятый /tmp/fervotv-p0p3-host.lock, exit75. Тестовый Gradle/runner НЕ запускался, цикл остановлен без ожидания/повторов. EpgStoreTest.bindingAndShiftCommitOrRollbackTogether, EpgStoreTest.reviewDoesNotBindAmbiguousShortGuideAndManualSurvivesRefresh и EpgBindingUiTest остаются BLOCKED; фактически0 тестов, JUnit counts неприменимы. Evidence .gradle/scoped-check/run-nrx1j6pb/{result.json,output.log,remaining-checks-blocked.json,lock-preflight.jsonl}; точные команды/границы .task/F13-CHECK.md. Чужие процессы/lock не трогались. Product/F11/W3/accept/dispatch/finalize не менялись; HTTP disconnect и вход из настроек остаются прежними остатками.

- Назначение владельца clock-контракта: интегратор/финализатор FERVOTV-10 отвечает за контролируемое время через реальный Activity/LiveScreen и пользовательские Day/Now. F16 владеет только EpgInteractionUiTest, production/общие fixtures не меняет. Компонентный now в DetailsPanel и компонентные сценарии не дают сквозной phone PASS. Device F16 уже эскалирован (ADB пуст по сообщению арбитра); приёмка открыта. Сейчас только зафиксированы owner/границы в PLAN.md и .task/REPORT.md; production/W3/проверки/волны не запускались.


## Переданные записи FERVOTV-16

Следующий текст сохранён из ветки F16; позднейшее назначение арбитра выше уже определило владельца clock-контракта: интегратор/финализатор FERVOTV-10. Компонентные сценарии не подтверждают сквозной phone PASS.

- Подключить доступный телефон со статусом ADB `device`, назначить явный ANDROID_SERIAL и выполнить 5 методов EpgInteractionUiTest по одному в режимах phone и phone-forced-tv через tools/run-scoped-check.sh (deadline 300, serial lock). Сейчас SDK ADB видит пустой список; phone PASS не подтверждён. APK заранее собрать отдельным bounded make test-ui-build (720 с), без пересборки FFmpeg.
- Арбитру определить владельца clock-контракта LiveScreen: он использует System.currentTimeMillis без внедрения часов. Новый класс проверяет смену передачи при управляемом now в DetailsPanel, не автоматическое обновление всего Activity. Production и общие fixtures вне scope FERVOTV-16; для сквозного детерминированного сценария нужен общий контракт. Assertions Day/Now добавлены через GuideCursor, не через toolbar; все поверхности плеера EPG-006 также остаются за пределами этих компонентных сценариев.
- Подключить и авторизовать ADB-телефон со статусом device и явным ANDROID_SERIAL для пяти методов EpgInteractionUiTest в phone и phone-forced-tv.


## W3: результат интеграции

По прямому назначению владельца влиты только feature/FERVOTV-16@6759bc2252bdfd5960ae851d02701a8edca3ff4d (merge8951731) и feature/FERVOTV-15@f45081316409fbfff397a8f4cfe658469252dbb6 (merge990149b), по одной --no-ff. Конфликты PLAN.md/.task/HUMAN.md/.task/REPORT.md разрешены объединением записей. Все входящие тестовые файлы побайтно совпадают с соответствующими ветками; ID планов и местные записи финализатора сохранены. Ancestry, отсутствие маркеров/неразрешённых файлов и diff --check подтверждены; другие refs и dirty sibling worktree не изменены.

Новые Gradle/device/accept/dispatch/finalize не запускались. F15/F16 phone touch/forced-TV остаются BLOCKED по сохранённым отчётам: ADB пуст; наличие instrumentation-классов и compile не считается phone PASS. Сквозной Activity/LiveScreen clock с пользовательскими Day/Now остаётся за финализатором F10; F16 владеет только своим тестом, компонентный now не закрывает этот критерий. F11, оставшиеся F13 tests/HTTP disconnect и вход в управление из настроек сохраняются как прежние остатки. Публикация этой ветки не объявляет итоговую приёмку завершённой; пользователь повторит приёмку в конвейере.
- 29.11, 18:29 Арбитр не справился (пункты «нужен человек» у арбитра FERVOTV-10; 4 пробуждения подряд), пробовал: запуск агента, запуск агента, сообщение агенту, финализация. FERVOTV-10: пункты «нужен человек» (от финального ревью) — твои, разбери сам: «W1: в epic/FERVOTV-10 влиты только feature/FERVOTV-11@52ce3e68f2f01794c4e886f15e1340e06e0979ba (merge1ac9784) и feature/». Разберись и нажми «сделано» — арбитр снова возьмётся за ключ


## Восстановление доработки после финального ревью, 2026-11-29

Старые записи о пустом ADB — исторические: устройство подключено, фактическая матрица .task/F10-DEVICE-CHECK.md содержит 7 PASS/13 FAIL. F12 восстановлена штатно (источник In Progress, новый worktree, rework-task; конвейер подтвердил running); F15/F16 возвращены в To Do, prepare-only окружения и REWORK.md подготовлены, агенты ещё не запущены. Владение и зависимости — .task/F10-REWORK-OWNERS.md. Исходные dirty PLAN/HUMAN и 238 файлов логов сохранены в .gradle/rework-recovery/20261129T154256Z/.

- Владельцу GitHub отозвать и заменить PAT активного профиля TaskConveyor: токен ошибочно попал в диагностический вывод этого хода при чтении конфигурации. Значение в отчёты не копировать.

Арбитру: после чистых scoped-проверок F12 последовательно передать F10 интеграцию main/clock, затем F15 и F16 устройство/тесты. В task-agent окружении нет CONVEYOR_API_URL/CONVEYOR_API_TOKEN/CONVEYOR_ACT_TOKEN, поэтому act accept-wave и act final-review выполняются из штатной сессии арбитра, строго после исправлений и чистой приёмки; прямой обход acceptance engine запрещён.


## F15: актуальные пункты для арбитра, 2026-11-29

Исторические записи выше сохранены; требование подключить ADB снято: явный get-state для авторизованного USB-телефона снова вернул device, exit0.

- Подтвердить завершение интеграции main/clock в F10 и штатно передать F15 чистую актуальную базу согласно F10-REWORK-OWNERS.md. Зачем: F15 остаётся на 2a958537067b2297cabd51133fa680947774f02a; epic/FERVOTV-10 уже af3452f37c420cccc6b0759ed89ee93c1f15f7c2 (принята F12), но worktree F10 dirty и передача не подтверждена. Самостоятельный merge/force запрещён назначением.
- После передачи базы подтвердить последовательное владение устройством F15 → F16. Затем F15 сможет отдельно собрать актуальные .uitest APK и выполнить затронутые методы по одному в phone и phone-forced-tv (deadline300, serial-lock). A2 остаётся открытым; старая матрица 7PASS/13FAIL не проверяет новые исправления.

Новых сборок/методов 0, cleanup не требует действий: свои instrumentation/Gradle/server не запускались. Код, общие fixtures и пользовательские пакеты/настройки не менялись. Задача направляется в In Review по прямому назначению, без объявления device PASS.


## Уточнение F15 после очередного ревью

- Арбитру дождаться завершения интеграции F10 и передать чистую актуальную базу F15. По последней read-only проверке F10@af3452f уже без unmerged-файлов, но интеграционные изменения ещё staged, чистая база не передана. После передачи остаются назначенные phone и phone-forced-tv методы последовательно с F16. Старые прогоны не подтверждают новые исправления.

Замечание о неотслеживаемом доказательстве устранено: PLAN ссылается на отслеживаемый REPORT.md; этот пункт участия человека не требует. ADB в этом ходе повторно не проверялся; прежний get-state=device не выдаётся за новый прогон.


## F16: исторический запрос передачи базы

- Арбитру подтвердить завершение интеграции main/clock в F10 и передать F16 исправленную базу после освобождения телефона F15. Текущее назначение в `/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER-TASKS/FERVOTV-10/.task/F10-REWORK-OWNERS.md` и `/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER-TASKS/FERVOTV-16/.task/REWORK.md` запрещает запуск F16 до передачи; feature остаётся на 2a95853, epic af3452f содержит только очередное слияние F12. USB device доступен; повторно подключать телефон не требуется. Нужна именно передача базы/владения, чтобы исправить известные реальные FAIL и проверить Activity/LiveScreen → Day/Now без обхода очереди.


## Актуальный статус после текущего слияния W3

Main/clock уже интегрированы: source merge43d2549, чистая переданная база5940fb0; docs/F10_MAIN_CLOCK.md содержит результаты и границы. Запросы F15/F16 выше об ожидании main/clock на af3452f — исторические снимки, этот блокер базы закрыт. Текущим назначением владелец разрешил влить только новые docs-головы F15 7fda261 и F16 440d5de и опубликовать epic; их merge не подтверждает исправление device-сбоев. Приёмку волны повторит владелец из конвейера.

Device-доработки остаются последовательными: F15 первая, F16 только после подтверждённого освобождения телефона F15. В этом ходе Gradle/ADB/агенты/accept-wave/final-review/merge-master не запускались; старые 7 PASS/13 FAIL не становятся PASS после merge. Исходные PLAN/HUMAN/REPORT и refs сохранены в .gradle/f10-w3-merge/20261129T175512Z/.
- Владельцу GitHub подтвердить отзыв и замену ранее раскрытого PAT; значение токена не отправлять.

- Владельцу GitHub подтвердить отзыв ранее засвеченного PAT активного профиля TaskConveyor. Если отзыв ещё не выполнен — отозвать ключ, выпустить замену и обновить её через настройки активного профиля TaskConveyor, чтобы раскрытый ключ больше не давал доступ. Сохранять это поручение до подтверждения отзыва/замены. Значение токена в чат, отчёты и диагностический вывод не копировать.
- Владельцу GitHub подтвердить отзыв ранее раскрытого PAT и при необходимости его замену; значение ключа не присылать.

Evidence: `/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER-TASKS/FERVOTV-18/.gradle/scoped-check/run-l9cj1597/TEST-app.iptvplayer.LibraryManagementUiTest.xml` и `diagnostics/events.txt`. История старых поручений/прогонов — в REPORT и предыдущих коммитах; она не является открытым списком действий.
