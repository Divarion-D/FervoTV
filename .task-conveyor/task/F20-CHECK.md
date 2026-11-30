## FERVOTV-20: телефонная проверка — актуальный итог

Телефон TECNO CH6i/API33: последние применимые ячейки **28/28 PASS,0 FAIL,0 skip** (14 новых методов × phone/phone-forced-tv). Неизменённые принятые ветки не повторялись. История51 запуска:33PASS/18FAIL, с точными головами/командами/elapsed/exit/evidence в `.task-conveyor/task/F20-PHONE-CHECK.md` и `.task-conveyor/task/F20-PHONE-RESULTS.jsonl`. Финальный compile+оба APK PASS на2e56f16, run-_ke2281c,exit0/53.355s. Все собственные процессы/серверы/reverse очищены; `.gradle/f20-cleanup.json` это подтверждает. Пользовательские APK/backup/настройки не менялись. Активных новых блокеров F20 нет; HUMAN был удалён конвейером до начала и это удаление фиксируется без восстановления старых поручений. Архив HUMAN и централизованное поручение PAT/F31 не менялись.

Внешний системный picker, перенос между установками и physical TV не проверены. URI import подтверждает настоящий экран/reader/Replace с синтетическим FileProvider URI и подставленным внешним OpenDocument result. Ниже сохранена история предыдущих ходов, не текущие блокеры.

# FERVOTV-20 — REWORK-2: актуальный результат

P2/A2 обоих ревьюеров исправлен в importsSyntheticDocumentThroughSettingsWithCancelAndError: waitUntil теперь ждёт history/library, settings, источник Xtream с пустым паролем и passwordMissing. Финальные assertions остаются после полного ожидания. Это соответствует порядку Repository.restore (DB → настройки → источник → passwordMissing); production и остальные device-методы не менялись.

Проверенный запуск: HEAD23931f8e9a99966063d9b23cb1622246d355bef8 + текущая правка SettingsUiTest. Команда compile из REWORK-1 ниже, filter `:app-tv:compileUiTestAndroidTestKotlin`, deadline720. Результат: host-lock BLOCKED, exit124/30.055s, Gradle не запускался (output.log пуст), 0 executed tests, skips неприменимы, JUnit отсутствует. Cleanup: live_descendants=[],cleanup_errors=[]. Evidence: `.gradle/scoped-check/run-a13yw1or/{result.json,output.log}`. Повторов после timeout нет. Текущая правка НЕ скомпилирована; прежний compile PASS относится к REWORK-1 и не подтверждает этот diff.

SHA256 SettingsUiTest.kt: `f07de4f61df2c8e94d0c5e2133b5a9a54b62f79c9c34ad2fccd71e039b672f35`.

ADB в этом ходе: `/home/divarion_d/Android/Sdk/platform-tools/adb devices -l` вернул только заголовок, exit0. Phone touch/forced-TV BLOCKED; APK/install/reverse/instrumentation/server/ffmpeg не запускались. Physical TV, полные тесты и release gate пропущены по TASK.

Новые активные назначения: один compile финальной правки в свободное host-окно, затем изменённый метод SettingsUiTest#importsSyntheticDocumentThroughSettingsWithCancelAndError по одному в phone и phone-forced-tv, deadline300/serial lock/готовые .uitest APK. Прочие13 методов в этом REWORK не менялись и дополнительно не запускались; их прежний незакрытый device-остаток сохранён в истории и HUMAN.

## Архив REWORK-1 — не результат текущей правки

# FERVOTV-20 — REWORK: актуальный результат

Замечания .task/REWORK.md (два ревьюера):

- A1 Cancel: TV-сценарий дожидается карточки auto-next, отправляет аппаратный Back и дожидается исчезновения карточки. Touch сохраняет нажатие Cancel. Фокус нефокусируемой Pill больше не запрашивается.
- A1 Back после ошибки: TV отправляет первый Back для скрытия панели, дожидается исчезновения Retry, затем второй Back закрывает плеер. Touch сохраняет видимую кнопку Back.
- P2/A2 compile: compileUiTestAndroidTestKotlin PASS для финального diff Kotlin этого REWORK. Последующих правок Kotlin после компиляции нет.
- A2 URI: добавлен importsSyntheticDocumentThroughSettingsWithCancelAndError. Настоящий экран Settings → файл → Load вызывает настоящий OpenDocument launcher. ActivityMonitor возвращает content URI синтетического файла из существующего FileProvider .uitest/cache/updates, блокируя внешний picker. Проверяются отмена picker, Cancel в Replace, повреждённый файл без записи, Replace с восстановлением history/favorites/settings. Синтетический Xtream восстанавливается без пароля; passwordMissing предотвращает обращение к провайдеру. Monitor снимается в finally, созданный файл удаляется в finally. Production/provider/manifest и общие fixtures не менялись.

URI-сценарий проверяет экран и контракт результата выбора документа, но НЕ внешний системный picker, перенос между установками или runtime без телефона. Итого подготовлено 14 новых device-методов (7 HomeResume,4 LibrarySearchHistory,3 Settings); phone touch/forced-TV всё ещё BLOCKED.

## Фактически выполненная проверка REWORK

Команда — та же ограниченная compile-команда из исторического отчёта ниже; filter `:app-tv:compileUiTestAndroidTestKotlin`, deadline720, no-daemon, max-workers1, Kotlin in-process, heap не повышался, общий host-lock получен. Запуск разрешён новым назначением REWORK после прежнего lock-timeout; автоматических повторов нет.

Runner HEAD: `c96f685746ad112e05b570dc0abbc5c4f9ce1a98` + текущий test diff. `BUILD SUCCESSFUL`, exit0, elapsed183.596s, 0 executed tests, skips неприменимы (это compile, JUnit не создавался). Cleanup: live_descendants=[], cleanup_errors=[]. Evidence: `.gradle/scoped-check/run-s7vwv2xj/{result.json,output.log}`. Предупреждения: SDK analytics home read-only и deprecated Media3 API; ошибок компиляции нет.

Исходники проверенного diff (SHA256):

- `app-tv/src/androidTest/java/app/iptvplayer/HomeResumeUiTest.kt`: `971810f4eb5b7cd28c7d996416f9fa0613d804fa9e43898c67c3fbc70b202a10`
- `app-tv/src/androidTest/java/app/iptvplayer/SettingsUiTest.kt`: `d140544221a18667bc688b318d6d9db0027de77a9159b188ffa1ffe4fcdb6b14`
- `app-tv/src/androidTest/java/app/iptvplayer/LibrarySearchHistoryUiTest.kt`: `2b14bbf0c3c51d84b2cb1cfa6a3ce9bed1802c299203b6971696931dc7c36bcd`

ADB в этом REWORK: `/home/divarion_d/Android/Sdk/platform-tools/adb devices -l`, exit0, только заголовок, устройств нет. Serial не выбирался; APK не собирались и не устанавливались, device-методы не запускались, reverse mappings/системные настройки не менялись. Серверы/ffmpeg/instrumentation не запускались. Полный test/check/release, эмуляторы и генерация media пропущены по TASK. Physical TV вне scope.

Остаток арбитру: телефон со статусом device и явный ANDROID_SERIAL; собрать оба .uitest APK один раз для опубликованной головы, выполнить 14 новых методов по одному (deadline300, serial lock), по очереди phone и phone-forced-tv. Если ограничивать проверку именно исправлениями REWORK, затронуты playbackErrorCanReturnToFilmCard, cancellingNextEpisodeKeepsCurrentEpisode и importsSyntheticDocumentThroughSettingsWithCancelAndError; остальные11 ещё не имели device-приёмки и остаются открытыми. Для HomeResume использовать переиспользуемые H264/AAC clips >=60s и собственный reverse8765. URI-сценарий не требует медиасервера, потому что восстановленный источник просит пароль.

## Архив первого хода — не текущий результат

# FERVOTV-20 — передача на ревью

Реализация: 13 новых device-методов в трёх разрешённых androidTest-файлах; production, общие fixtures, пользовательские APK и данные не менялись. Это подготовленные сценарии, не подтверждённая приёмка.

- HomeResumeUiTest (7): продолжение home/card/history с проверкой start, position, duration, play state и движения позиции; фон и настоящий поворот Activity (configChanges); ручной следующий эпизод через сезон; отмена auto-next до завершения текущего эпизода; выход после реальной ошибки HTTP-медиа.
- LibrarySearchHistoryUiTest (4): channel/EPG/movie фильтры и Back; небольшой fake Xtream с удержанным background import и доступным LIVE; распознавание get.php, источник поиска; скрытая категория в поиске/home; удаление истории и избранного через меню без удаления каталога.
- SettingsUiTest (2): отмена настоящего save-dialog; синтетический settings-file roundtrip через Repository, чтение без записи, повреждённый файл без изменения данных, история/избранное/скрытые категории и пароль Xtream с opt-in.

Границы: настройки копируются в памяти внутри .uitest; системный SAF picker/URI и межустановочный перенос НЕ покрыты. Новые forced-TV сценарии используют RequestFocus перед настоящим D-pad OK/Menu; они не доказывают самостоятельную достижимость каждого элемента стрелками. PlayerSession читается тестом через reflection private currentPlayer без нового production API. Неподтверждённых production-дефектов не объявляем.

## Проверки

Базовый HEAD: 5728f0761470692823d82d66ec81fe8b81ab26e8. Весь diff тестов остаётся НЕ скомпилирован: Gradle не был запущен; после lock-timeout выполнены только локальные правки тестов по чтению API, повторов нагрузки не было.

Команда (из task worktree):

```sh
env JAVA_HOME=/home/divarion_d/.local/share/jdk-17 ANDROID_HOME=/home/divarion_d/Android/Sdk GRADLE_USER_HOME="$PWD/.gradle/user-home" tools/run-scoped-check.sh --kind build --deadline 720 --filter ':app-tv:compileUiTestAndroidTestKotlin' -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain :app-tv:compileUiTestAndroidTestKotlin
```

Фактически: host-lock BLOCKED, exit124, elapsed30.035s; 0 tests executed, 0 reported skips (JUnit не создавался). В output.log нет строки `+ ./gradlew`: runner ждал lock и не запускал компилятор. Evidence: `.gradle/scoped-check/run-woag41ay/{result.json,output.log}` (локальные ignored артефакты). Cleanup: live_descendants=[], cleanup_errors=[]. SDK/cache только прочитан/скопирован в writable `.gradle/user-home`; собственных Gradle/HTTP/ffmpeg/instrumentation процессов после попытки нет.

ADB: `/home/divarion_d/Android/Sdk/platform-tools/adb devices -l` вернул только заголовок, exit0, устройств нет. ANDROID_SERIAL не выбран; APK не собирались/не устанавливались; reverse mappings и системные настройки не менялись. Phone touch BLOCKED, phone forced-TV BLOCKED; physical TV не проверялся согласно scope. Host PASS не заявлен. Полный test/check/release, эмуляторы, media generation не запускались.

## Переданный ограниченный прогон

Арбитру сначала назначить compile androidTest в свободном host-окне. Только после успеха один assembleUiTest + assembleUiTestAndroidTest для проверяемого head; затем каждый из 13 новых методов отдельно (`Class#method`) с deadline300 и serial lock в режимах phone, phone-forced-tv, строго последовательно, с очисткой runner. Имена методов — в diff трёх классов; старые opens* не запускать.

Медиастенд для HomeResumeUiTest: переиспользовать H264/AAC multi.mp4, episode1.mp4, episode2.mp4 длиной >=60s на http://127.0.0.1:8765 с принадлежащим прогону ADB reverse. Стандартные 12s clips не подходят: после позиции 2s остаётся END_MARGIN_MS=10s, и history помечается просмотренной. Тест явно требует duration>=60s; массовую генерацию не выполнять. Fake Xtream для отдельного метода работает на loopback самого .uitest, внешний сервер не нужен; thread/socket/latch и background-job ожидаются в finally.

Результаты 26 device-запусков и SAF остаток остаются за арбитром; задачу передать в In Review, не Testing.
