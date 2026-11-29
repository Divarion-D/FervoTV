## FERVOTV-12: текущая передача

Новых действий владельца для F12 нет. Прежние пункты о выборе владельца/лимите доработок устарели: scope расширен арбитром, исправления закоммичены и проверены. Устаревшие XMLTV-кандидаты и ручной выбор после успешного refetch исправлены в 510ea33/12a9c9d; обработанный сброс во время refetch — в 735874cc2bdc5d67e2c6744b43785139f5c6a34a. Последний scoped run-z8mu4xfa: compileDebugKotlin и три точных host-метода PASS3/3, failures/errors/skipped0, exit0/243.612s, cleanup чистый. Подробности и команды: .task/F12-ATOMIC-CREATE.md. Device-приёмка этими host-результатами не закрывается.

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



## F15: актуальные пункты для арбитра, 2026-11-29

Исторические записи выше сохранены; требование подключить ADB снято: явный get-state для авторизованного USB-телефона снова вернул device, exit0.

- Подтвердить завершение интеграции main/clock в F10 и штатно передать F15 чистую актуальную базу согласно F10-REWORK-OWNERS.md. Зачем: F15 остаётся на 2a958537067b2297cabd51133fa680947774f02a; epic/FERVOTV-10 уже af3452f37c420cccc6b0759ed89ee93c1f15f7c2 (принята F12), но worktree F10 dirty и передача не подтверждена. Самостоятельный merge/force запрещён назначением.
- После передачи базы подтвердить последовательное владение устройством F15 → F16. Затем F15 сможет отдельно собрать актуальные .uitest APK и выполнить затронутые методы по одному в phone и phone-forced-tv (deadline300, serial-lock). A2 остаётся открытым; старая матрица 7PASS/13FAIL не проверяет новые исправления.

Новых сборок/методов 0, cleanup не требует действий: свои instrumentation/Gradle/server не запускались. Код, общие fixtures и пользовательские пакеты/настройки не менялись. Задача направляется в In Review по прямому назначению, без объявления device PASS.


## Уточнение F15 после очередного ревью

- Арбитру дождаться завершения интеграции F10 и передать чистую актуальную базу F15. По последней read-only проверке F10@af3452f уже без unmerged-файлов, но интеграционные изменения ещё staged, чистая база не передана. После передачи остаются назначенные phone и phone-forced-tv методы последовательно с F16. Старые прогоны не подтверждают новые исправления.

Замечание о неотслеживаемом доказательстве устранено: PLAN ссылается на отслеживаемый REPORT.md; этот пункт участия человека не требует. ADB в этом ходе повторно не проверялся; прежний get-state=device не выдаётся за новый прогон.
