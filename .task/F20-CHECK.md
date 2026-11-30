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
