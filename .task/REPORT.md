# Отчёт интегратора/финализатора FERVOTV-10

## Сквозной clock-контракт: остаток финализатору (назначение арбитра 2026-11-29)

Владелец — интегратор/финализатор FERVOTV-10. Контролируемое время должно пройти через реальный Activity/LiveScreen и пользовательские действия Day/Now. Передача now только в DetailsPanel и компонентные сценарии F16 не закрывают сквозной критерий.

F16 владеет только EpgInteractionUiTest; production и общие fixtures не входят в его scope. Нужный сквозной контракт остаётся обязательной работой финализатора, без переноса ответственности на F16.

Device F16 уже эскалирован: по назначению арбитра ADB пуст. В этом шаге ADB не вызывался. Эпика не может объявлять сквозной phone PASS по компонентным сценариям; сквозная приёмка остаётся открытой до отдельного фактического подтверждения через Activity/LiveScreen и Day/Now. Host, компоненты и phone/device acceptance фиксируются раздельно.

Этот шаг меняет только план/отчёт/handoff. Production, общие fixtures и W3 не менялись; проверки, волны, accept/dispatch/finalize не запускались. Коммит/push не выполнялись. Остальные остатки, включая вход в управление из настроек, сохраняются.


## Переданные записи FERVOTV-16

Следующий текст сохранён из ветки F16; позднейшее назначение арбитра выше уже определило владельца clock-контракта: интегратор/финализатор FERVOTV-10. Компонентные сценарии не подтверждают сквозной phone PASS.

# FERVOTV-16

Исходный HEAD: aa0ced5fc12007c33441bb77c74c8bdd2eda8c38; ветка feature/FERVOTV-16.
Изменение: app-tv/src/androidTest/java/app/iptvplayer/EpgInteractionUiTest.kt (5 методов), PLAN.md, этот отчёт, HUMAN.md и LESSONS-NEW.md. Production, общие fixtures и классы Navigation/LiveGuide не изменены.

## Реализованные assertions (не результат выполнения)

- currentNextAndControlledProgrammeChange: XMLTV → Repository.schedule → DetailsPanel; текущая/следующая, описание, смена now на границе и отсутствие программы в разрыве.
- gridNowGapAndNextDay: GuideGrid/GuideDetails, положение now на трети ширины; touch callback передачи/пустого промежутка или реальный DPAD с проверкой cursor/результата; следующий день и возврат now через общий GuideCursor.
- guideHintsFollowRemoteAreaAndStayHiddenOnTouch: настоящий LiveScreen, подсказки области сетки, переход DPAD/Back, отсутствие TV-подсказок в touch.
- manualBindingCancelLogoAndShiftSurviveRefresh: настоящий EpgBindingDialog, выбор/отмена без записи, ручная привязка и логотип/15 минут в UserStore; сдвиг канала важнее общего 60 минут; повторный XMLTV import сохраняет выбор; сброс возвращает пустую программу.
- shortEpgEmptyAndErrorKeepNoProgrammeAndRespectCooldown (rework A1): выбор каналов в настоящем LiveScreen через touch либо focus, экран сам инициирует fake Xtream запросы. Успешный контроль появляется в строке канала; []/503 не создают ложной привязки/программы, экран остаётся доступен, в TV-панели No programme. Проверка cooldown выполняется после запросов экрана: ровно по одному запросу для трёх каналов.

Синтетический HTTP ServerSocket работает внутри instrumented процесса на Android loopback с динамическим портом; короткий XMLTV, 3 передачи, фиксированный epoch NOW=1800000000000, UTC в XMLTV. Реального интернета/аккаунтов/медиапотоков нет; ADB reverse не нужен и не создаётся. После сценария сервер закрывается, worker join ≤5 с с assert; Compose снимается, player release на UI-потоке, Activity завершается. BoundedDeviceRule отвечает за дедлайн и восстановление preferences/очистку .uitest после закрытия Activity. Singleton AppDb не закрывается.

## Проверки

Прочитаны EPIC, LESSONS, TASK, REQUIREMENTS. docs/TESTING.md отсутствует в этой ветке; прочитана существующая версия из основного checkout /mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER/docs/TESTING.md.

Единственная host-проверка (сборка, не выполнение тестов):

```sh
JAVA_HOME=/home/divarion_d/.local/share/jdk-17 ANDROID_HOME=/home/divarion_d/Android/Sdk GRADLE_USER_HOME="$PWD/.gradle/user-home" tools/run-scoped-check.sh --kind build --deadline 720 --filter app.iptvplayer.EpgInteractionUiTest -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain :app-tv:compileUiTestAndroidTestKotlin
```

Compile androidTest: PASS, exit code 0, elapsed 253.905 с (Gradle BUILD SUCCESSFUL in 3m 55s). Выполненных тестов 0, skipped tests 0: это только компиляция. Runner live_descendants=[], cleanup_errors=[]; сессия завершилась, собственных фоновых проверок/серверов/instrumentation не осталось. Evidence: .gradle/scoped-check/run-cbdhig6t/output.log и result.json. Лимиты 1 ГБ/один worker не менялись; полный прогон, host UI tests, APK assembly, FFmpeg, release gate и эмуляторы не запускались.

Phone touch: BLOCKED. Phone forced-TV: BLOCKED. SDK adb devices -l вернул пустой список; ANDROID_SERIAL не задан. Device-тестов выполнено 0, skip не вычисляется (instrumentation не запускалась); API/serial/фактический режим устройства недоступны. Чужие APK, пользовательские данные и ADB reverse не затрагивались. Physical TV: не проверялся по scope.

После предоставления телефона: отдельный bounded make test-ui-build (720 с), затем каждый из пяти Class#method выше отдельно через tools/run-scoped-check.sh --kind device --deadline 300 --filter app.iptvplayer.EpgInteractionUiTest#METHOD --mode phone, повторить в phone-forced-tv с явным ANDROID_SERIAL и ADB=/home/divarion_d/Android/Sdk/platform-tools/adb. Runner держит serial lock, проверяет ровно 1 PASS и завершает только свои .uitest пакеты.

## Остаток приёмки

Наличие исходного класса/компиляция не равны phone PASS. Управляемый now проверяется на production-компонентах; у LiveScreen отсутствует внедрение часов для сквозного ticker. Toolbar выбора дня/Now и все поверхности плеера EPG-006 не покрыты этими компонентными сценариями. Rework A1 добавляет проверку автоматического запроса short EPG при выборе в LiveScreen и успешный контроль доставки до UI; её выполнение на телефоне ещё не подтверждено. Требуемое аппаратное выполнение и отсутствующий общий clock-контракт переданы арбитру в HUMAN.md; задача направляется только In Review.

## Rework по двум ревью

A1 исправлен в исходнике: удалён вызов DetailsPanel с подготовленным emptyList; запросы []/503 и успешного контроля запускает LiveScreen. Native touch использует строки с preview, forced-TV — фокус строки с отключённым playback. Прямые вызовы repo.loadShortEpg проверяют cooldown после запросов экрана; последующее ревью добавило отдельный контроль исключения 503 на новом Repository. Источник successful control содержит фиксированный интервал 1970–2100, исключающий смену передачи во время сценария; ограничение подписано в коде.

A2 остаётся BLOCKED: повторный SDK adb devices -l дал пустой список, десять device-прогонов не запускались. Действие для арбитра уже записано в HUMAN.md. Предсуществующие изменения конвейера (дополненный HUMAN.md и удалённый LESSONS-NEW.md) сохранены вне нового коммита.

Проверка rework: та же единственная compile-команда выше, исходный HEAD 9994eeb8862b42bc8198a077785426e491defa08. Compile androidTest PASS, exit 0, elapsed 46.239 с; BUILD SUCCESSFUL in 45s (1 task executed, 40 up-to-date). Evidence: .gradle/scoped-check/run-tbx3vz86/output.log и result.json. Выполнено тестов 0, skipped tests 0 (компиляция без instrumentation). Runner live_descendants=[], cleanup_errors=[]; процесс завершён. Остальные принятые тесты не повторялись.

## Повторный rework: контракт HTTP 503

Замечания обоих ревью подтверждены: предыдущие повторные вызовы не доходили до HTTP из-за cooldown. После проверки исходных трёх запросов добавлен новый Repository с той же БД и fixture; отдельный запрос проверяет HttpException и code=503, затем подтверждает второй фактический HTTP-запрос stream_id=43. Проверка выбора канала через LiveScreen сохранена. Production не изменён.

Повторный SDK adb devices -l: пустой список. Phone touch/forced-TV BLOCKED, device tests выполнено 0; нужное действие уже записано в HUMAN.md. Предсуществующие изменения HUMAN.md и удаление LESSONS-NEW.md не включаются в коммит. Новых уроков нет.

Проверка повторного rework: та же compile-команда и фильтр app.iptvplayer.EpgInteractionUiTest, deadline 720 с. HEAD f1add681b6c5c626b0b27f921454ef45e9428a18. Compile androidTest PASS, exit 0, elapsed 48.024 с; BUILD SUCCESSFUL in 47s (1 task executed, 40 up-to-date). Evidence: .gradle/scoped-check/run-esw0vm6i/output.log и result.json. Тестов выполнено 0, skipped tests 0 (только компиляция); runner live_descendants=[], cleanup_errors=[]. Проверка завершена, фоновых тестов не осталось.


## W3: результат интеграции

По прямому назначению владельца влиты только feature/FERVOTV-16@6759bc2252bdfd5960ae851d02701a8edca3ff4d (merge8951731) и feature/FERVOTV-15@f45081316409fbfff397a8f4cfe658469252dbb6 (merge990149b), по одной --no-ff. Конфликты PLAN.md/.task/HUMAN.md/.task/REPORT.md разрешены объединением записей. Все входящие тестовые файлы побайтно совпадают с соответствующими ветками; ID планов и местные записи финализатора сохранены. Ancestry, отсутствие маркеров/неразрешённых файлов и diff --check подтверждены; другие refs и dirty sibling worktree не изменены.

Новые Gradle/device/accept/dispatch/finalize не запускались. F15/F16 phone touch/forced-TV остаются BLOCKED по сохранённым отчётам: ADB пуст; наличие instrumentation-классов и compile не считается phone PASS. Сквозной Activity/LiveScreen clock с пользовательскими Day/Now остаётся за финализатором F10; F16 владеет только своим тестом, компонентный now не закрывает этот критерий. F11, оставшиеся F13 tests/HTTP disconnect и вход в управление из настроек сохраняются как прежние остатки. Публикация этой ветки не объявляет итоговую приёмку завершённой; пользователь повторит приёмку в конвейере.


## F15: повторное AI-rework, 2026-11-29

Прочитаны REWORK.md/TASK.md и docs/TESTING.md основного checkout (в F15 документ отсутствует). A1 снято обоими ревью: 0c0ae1a запускает refresh через More → Settings → Playlist → Update; f450813 фиксировал открытый A2. История и diff epic/FERVOTV-10...HEAD проверены: новых уникальных коммитов F15 нет, прежняя реализация уже в эпике. Текущие изменения — план и собственные отчёты.

ADB снова проверен явным ANDROID_SERIAL (значение в локальном evidence) и ADB=/home/divarion_d/Android/Sdk/platform-tools/adb: get-state=device, exit0. Предыдущая проверка с временем и логом: .gradle/scoped-check/f15-adb-handoff-20261129/{result.json,output.log}, exit0/0.019s.

HEAD F15: 2a958537067b2297cabd51133fa680947774f02a. Теперь epic/F10: af3452f37c420cccc6b0759ed89ee93c1f15f7c2, принят rework F12; F10 dirty PLAN/HUMAN. Передача чистой базы после интеграции main/clock не подтверждена. Поэтому по назначению владельца сборка и instrumentation не запускались. Фактически в этом ходе: сборок0, методов0, PASS0/FAIL0/skipped0. A2 BLOCKED интеграцией, а не ADB. Исторические 20 методов/7PASS/13FAIL/0skip на 2a95853 не являются проверкой исправлений.

Своих фоновых процессов, fixture server, ffmpeg или instrumentation нет: они не запускались; телефон и его настройки не менялись. Compile повторно не выполнялся: код не менялся, действующий гейт требует дождаться новой базы. Нужные действия арбитра записаны в HUMAN.md. Commit/push и In Review разрешены текущим назначением несмотря на внешний блокер; In Testing не использовать.


## F15: исправление ссылки по обоим ревью, 2026-11-29

Замечание P2/A2 о недоступном доказательстве исправлено: PLAN.md теперь ссылается на этот отслеживаемый REPORT.md. Никакие локальные ignored-файлы не требуются для чтения итога ADB: предыдущий get-state=device, exit0/0.019s; это историческая проверка доступности, а не device PASS. Подробные runner-логи остаются локальным evidence.

Состояние на входе: F15 fa688a4a91e5ea8634e0d8b4ad9360334c6272c6; база 2a95853, epic/F10 af3452f. При read-only проверке у F10 незавершённая интеграция с конфликтами в PLAN, NavigationUiTest, LiveScreen, ReorderMode, SettingsScreen, LiveNavigationTest, ReorderModeTest, Repository и PlaylistStore. Чистая база не передана, чужие файлы не менялись. A2 device остаётся BLOCKED; арбитру передан конкретный остаток в HUMAN.md.

Изменены только PLAN и собственные отчёты. Проверено наличие целевого отчёта в Git и отсутствие ссылок на неотслеживаемый handoff в изменённых файлах; diff --check PASS. Сборок0, instrumentation0, методов0, PASS/FAIL/skipped0/0/0; собственные процессы не запускались, cleanup не требует действий. Compile и телефонные прогоны до передачи базы не выполнялись по действующему назначению.


## F15: повторный раунд — только внешний A2

Оба ревью сняли замечание о ссылке; новых дефектов диффа нет. На входе F15@273298ee5a140b893bd73018133dfda755331d26, epic/F10@af3452f37c420cccc6b0759ed89ee93c1f15f7c2. Теперь git diff --name-only --diff-filter=U в F10 пуст (exit0), но status показывает staged интеграционные изменения, включая clock-регрессию ActivityGuideClockTest. Передача чистой базы не подтверждена. Предыдущие записи о конфликтах — исторический снимок.

A2 остаётся BLOCKED передачей базы; HUMAN.md актуализирован для арбитра. Сборок0, instrumentation0, методов0, PASS/FAIL/skipped0/0/0; ADB повторно не опрашивался. Свои тестовые процессы не запускались, cleanup не требуется. Код и тесты не менялись; повторный compile и прогоны старых APK до передачи базы запрещены назначением. Проверка правки документации: git diff --check.


## FERVOTV-16: повторный запуск 2026-11-29 — зависимость не передана

Исходный HEAD: `2a958537067b2297cabd51133fa680947774f02a`, ветка `feature/FERVOTV-16`.
Прочитаны EPIC.md, LESSONS.md, TASK.md, REQUIREMENTS.md, REWORK.md и актуальные
F10-REWORK-OWNERS.md/F10-DEVICE-CHECK.md из worktree FERVOTV-10.
`docs/TESTING.md` в этой базе отсутствует; прочитана версия основного checkout.

REWORK запрещает код/Gradle/ADB до явной передачи обновлённой базы F10, затем телефона F15.
До обнаружения этого ограничения выполнен только SDK `adb devices -l`: USB-телефон имеет
статус device. Никаких приложений/настроек/данных телефона не меняли. Прежний вывод
«ADB отсутствует» больше не актуален. Другие ADB-команды не запускались.

Актуальная epic/FERVOTV-10: `af3452f` (merge F12); main ещё не является её предком.
F10-REWORK-OWNERS.md продолжает требовать интеграцию main/clock и последовательную передачу
F15, затем F16. Feature F15 остаётся на `2a95853`; worktree F10/F15 имеют собственные dirty
изменения, которые не затрагивались. Явной передачи базы/устройства в назначении нет.
Промежуточная epic не сливалась. Production/fixtures/тесты не менялись.

Проверки этого хода: compile androidTest НЕ ЗАПУСКАЛАСЬ; instrumentation НЕ ЗАПУСКАЛАСЬ.
Фильтр после снятия зависимости — только `app.iptvplayer.EpgInteractionUiTest`, по одному
методу в phone/phone-forced-tv; build deadline 720 s, device deadline 300 s.
Выполнено тестов 0; skip/exit code/elapsed для тестов N/A, runner-логов этого хода нет.
Результаты прежней матрицы F10: 20 выполнено, 7 PASS / 13 FAIL / 0 skip — исторические,
не результат этой доработки. Для EpgInteractionUiTest в ней 3 PASS / 7 FAIL.
Phone touch и phone forced-TV в этом ходе BLOCKED по зависимости; host не проверен;
physical TV вне scope. Своих Gradle/серверов/instrumentation/ADB reverse не создавали,
фоновых проверок и собственных дочерних процессов нет.

Изменения этого хода: только PLAN.md, данный отчёт и новая узкая запись HUMAN.md
вместо унаследованного удалённого HUMAN.md. Унаследованные пункты соседних задач не возвращались.
По прямому указанию пользователя эти записи коммитятся/публикуются, задача направляется
только In Review через issue to-review; это передача блокера арбитру, не приёмка EPG.
