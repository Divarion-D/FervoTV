# FERVOTV-10: передача базы main/clock

Назначение: шаг 2 `.task/F10-REWORK-OWNERS.md`, после F12. Исходная эпика `af3452f37c420cccc6b0759ed89ee93c1f15f7c2`, main `6bba66981067df726414d968b5ae59080a4b6bbe`. Main вливается в epic; main и feature-ветки не изменяются.

## Объединённые контракты

- Один `LiveManagementScreen`/`rangeBetween` в отдельном файле. Вход из Settings сохранён; меню Live использует тот же компонент в диалоге с изоляцией фокуса.
- Сохранены ручной порядок Live и его защита записи/ограничение черновика; общий ReorderMode из main остаётся также у Library/Favorites/Home.
- Сохранены номера каналов, Recall/MediaPrevious/MediaSession и переход вправо в расписание с возвратом фокуса. Расписание хранит ключ канала, чтобы данные предыдущего выбора не попадали в новый.
- Сохранены исправления F12: атомарное создание XMLTV, актуальные review-кандидаты после refetch и исключение уже обработанных каналов. Диапазоны записываются порциями внутри одной транзакции.

## Общие часы для сквозного сценария

`Repository(context, db, clock)` принимает необязательный `StateFlow<Long>`. Без него используется системное время, пользовательских настроек/другого режима приложения нет. Один поток задаёт начальное время и обновление Paging; `MainActivity.showApp(repo)` использует тот же production shell, что `onCreate`, и передаёт часы в LiveScreen. Начальное окно, программа сейчас, расписание и действия Day/Now читают эти часы. Замена repository пересоздаёт его Composition и корректно освобождает старый player.

Для F16: создать `MutableStateFlow` с временем синтетического XMLTV; передать его в Repository, подготовить сохранённый плейлист и MANUAL XMLTV, затем на UI-потоке вызвать `activity.showApp(repo)`. При проверке не подменять App отдельными DetailsPanel/GuideCursor. Изменять `clock.value`, нажимать реальные кнопки Day/Now. Пример host-сценария: `ActivityGuideClockTest.activityClockDrivesProgrammeAndDayNowButtons`. Для очистки снять Composition, дождаться освобождения Activity/player/коллекторов, затем закрыть fixture DB. Часы не заменяют реальное время таймеров сетевого обновления/выхода.

## Проверки

Все запуски выполнялись последовательно через `tools/run-scoped-check.sh --kind host` под общим host-lock, `--no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process`. Лимиты 360/720 секунд, heap/forks проекта не менялись. Полные команды, exit/elapsed и cleanup — в `result.json` соответствующих каталогов `.gradle/scoped-check/`.

| Evidence | Результат |
| --- | --- |
| run-o9apc6vv, run-crl3j1ht | Компиляция core/app debug и uiTest, включая AndroidTest, успешна; весь run exit1 из-за offline runtime dependency resolution, тестов0. |
| run-0g68kfo9 | core: 2 PASS/0 FAIL/0 skip; номера каналов и импорт/фильтр, диапазон1001/общий rollback; exit0,49.271s. JUnit сохранён в `.gradle/f10-main-clock/20261129T165745Z/run-0g68kfo9/`. |
| run-4_4t6e7e | LiveNavigation4 и ReorderMode2: 6 PASS/0 FAIL/0 skip; schedule/возврат фокуса, MediaPrevious, MediaSession, remote-цель управления, блокировка записи и доступность Save. Весь run exit1,207.948s: два новых Activity-теста сначала ожидали текст программы в phone Canvas. Их ошибки сохранены отдельно. |
| run-mf6k5azd | Реальный phone Settings → Live → управление: 1 PASS. Clock-метод FAIL на выборе дня; весь run exit1,119.842s. |
| run-qsn970t5 | Реальный MainActivity/LiveScreen с общими часами: «Завтра» → «Сейчас» → Current/Next при clock+1h, 1 PASS/0 FAIL/0 skip; exit0,116.604s. Native graphics; последующее усиление отдельно проверяет закрытие меню. |

Первый run-kqi50eab выявил compile-ошибки импортов semantics/contentDescription и вызова BackButton (exit1,200.301s); исправлены. Runtime offline не разрешил два существующих AndroidX JAR; обычное разрешение зависимостей прошло без изменения зависимостей/Gradle-конфигурации. Неудачные clock-попытки run-7enu5jsd, run-en3j792z, run-sshxmb7a, run-mf_1ce5_, run-6nbyflc1 сохранены. Диагностика последнего содержит дерево меню до/после touch: пункт измерен и видим, но legacy graphics закрывает меню без вызова выбора; тот же сценарий с native graphics проходит без изменения production/assertions. Native graphics оставлен для геометрического host-теста; device-проверку это не заменяет.

Последний усиленный run-2ai7w2d2: 1 PASS/0 FAIL/0 errors/0 skip, exit0/111.310s; проверено отсутствие заголовка меню Day после touch, затем заголовок Tomorrow, реальный Now, Today и переход Current→Next по clock+1h. `result.json` содержит точное elapsed; JUnit и source manifest сохранены рядом. Этапы fixture/action/cleanup записаны в JUnit stdout.

Предыдущий усиленный run-gp2_3x6k завершился exit1/119.120s с асинхронным Compose `node attached multiple times`; диагностический запуск с отметками этапов прошёл без изменения production и assertions. Причина единичного сбоя не установлена; не считать его исправленным или доказательством device-дефекта. Если повторится у F15/F16, сохранить фазу/дерево/stack и остановить передачу общих файлов для диагностики F10. Это известный риск host-стенда, а не скрытый PASS.

У всех завершённых scoped-попыток `live_descendants=[]`, `cleanup_errors=[]`. Production-хеши успешных шести регрессий и Settings совпадают с итоговым кодом; их не перезапускали после изменений только нового clock-теста. Все 238 исходных evidence-файлов сверены с сохранённым SHA256 manifest: без изменений/потерь.

## Последовательная device-приёмка

1. F15 запускается первым после передачи коммита и успешных host-проверок. Перед работой синхронизировать чистую feature/FERVOTV-15 с переданной epic обычным merge, без force. Собрать новые `.uitest` APK отдельно (deadline720s), затем NavigationUiTest/LiveGuideUiTest/LiveRefreshUiTest по одному методу и режиму под serial-lock, deadline300s. Синтетические данные, без очистки пользовательских пакетов. Проверять реальный экранный маршрут, не заменять его прямыми repo.load или обходом ввода.
2. Исходные сбои F15: phone — LiveRefresh; forced-TV — два Navigation, два LiveGuide и LiveRefresh. Старые PASS имеют другую ревизию, сверить влияние интеграции по `.task/F10-DEVICE-CHECK.md`. Для No compose hierarchies сначала установить причину, не объявлять её автоматически спящим экраном. Общие production/fixtures не менять без отдельной передачи владения от F10.
3. F16 не запускается, пока F15 не подтвердит завершение instrumentation/сервера и освобождение телефона. Затем синхронизировать feature/FERVOTV-16 с актуальной epic, использовать часы выше и исправить/проверить EpgInteractionUiTest на реальном shell. Исходные сбои: phone — grid/hints/binding; forced-TV — grid/hints/binding/short EPG. Компонентный PASS не закрывает Activity/Day/Now.
4. Каждый владелец сохраняет head, точные команды/режим, фактические counts/skip, exit/elapsed и cleanup; при OOM/timeout остановиться, не повторять нагрузку автоматически, не увеличивать heap и не ослаблять assertions. Один Gradle и один владелец ADB serial.

Исходная device-матрица остаётся 7 PASS/13 FAIL. Шаг 2 не запускает ADB, F15/F16, accept-wave, final-review или merge-master и не заявляет phone/physical-TV PASS. Эти действия остаются за соответствующим владельцем/арбитром после чистых ограниченных проверок.

## Исходные незакоммиченные записи

Dirty PLAN.md/HUMAN.md сохранены отдельно в `.gradle/f10-main-clock/20261129T165745Z/` (копии, patch, refs, hash manifest исходных логов) и stash `332e91c867a4c1317d6aa17434404c5f35f1361c`. Это исходные записи предыдущих ходов, не изменения реализации шага 2. Все прежние логи сохраняются.
