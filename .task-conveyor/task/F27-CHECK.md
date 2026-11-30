# FERVOTV-27: реализация в разрешённом scope, host BLOCKED

Исходный HEAD: `3901370ff3d9d94381b604830a45de185f2a0f7b`, ветка `feature/FERVOTV-27`; проверки относятся к рабочему diff поверх него, не к опубликованному commit.

Реализация:
- Model/Repository/SettingsScreen: три размера и четыре угла corner; штатные preferences, безопасные defaults неизвестных enum, русские/английские ресурсы.
- NowPlaying: привязка к углу, ширина ограничена доступным окном, пропорция 16:9, существующий SubtitleOverlay, общий PlayerSession и Stop; в audio-only SurfaceView убирается и показывается «Только звук».
- MainActivity: активный сеанс при входе на главную блокирует независимый home preview до Stop; настройки HomeScreen подменяются только на время этого просмотра. PiP проверяет API/feature/videoEnabled, обрабатывает отказ OEM, показывает поверхность общего сеанса и не вызывает background во время PiP. Другие экраны остаются в композиции.
- M3uParser: M3uEntry.radio по явным radio=true/1, type/tvg-type=radio, без эвристик по имени/URL/первому кадру. Channel и стабильные ключи не менялись.
- CornerPlayerUiTest: 4 новых метода (перенос/размер/один сеанс/Stop, PiP-поверхность и audio-only, preference persistence/defaults, циклы SettingsScreen). M3uParserTest: только новый explicitRadioMetadataPreservesIdentity (метаданные не перетекают в следующую запись, identity не меняется).

Не закрыто из-за ownership: backup двух новых полей в core/backup/SettingsFile.kt; общий radio-контракт через БД/PlayItem до исходного/corner UI. Эти файлы вне списка задачи; миграций/обходного prefs-хранилища для радио нет. Полная задача не объявляется принятой. HUMAN.md содержит конкретные следующие действия, прежний блокер эпики сохранён.

## Фактические проверки

1. Первый runner `run-exx8zb1b`: exit1/0.078s, Gradle wrapper не нашёл JAVA_HOME/java. Тестов 0, skip/JUnit отсутствуют. Исправлен только env следующего запуска.
2. Следующий штатный bounded runner:

```bash
env JAVA_HOME=/home/divarion_d/.local/share/jdk-17 \
GRADLE_USER_HOME=/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER-RECOVERY/legacy-live-20261129T131439Z/gradle-user-home \
ANDROID_HOME=/home/divarion_d/Android/Sdk \
bash tools/run-scoped-check.sh --kind host --deadline 720 \
--filter app.iptvplayer.CornerPlayerUiTest -- \
./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain \
-I /tmp/fervo-robolectric-offline.init.gradle -I /tmp/fervotv-legacy-limits.init.gradle \
:app-tv:testDebugUnitTest --tests app.iptvplayer.CornerPlayerUiTest
```

Результат `run-zl5w7qv6`: **BLOCKED**, exit124/30.084s на общем host-lock до запуска команды. Deadline команды 720s, lock wait ограничен runner до 30s. Фактическое число тестов 0, skip/JUnit отсутствуют; компиляция Kotlin/core/app не подтверждена. После timeout повторов и следующих Gradle-проверок не было. Изменения после блокировки проверены только чтением diff; Kotlin syntax не подтверждён компилятором.

Evidence: `.gradle/scoped-check/run-exx8zb1b/{output.log,result.json}` и `.gradle/scoped-check/run-zl5w7qv6/{output.log,result.json}`. Оба result.json: `live_descendants=[]`, `cleanup_errors=[]`; оба процесса завершились, собственных Gradle/Kotlin/test/HTTP/ffmpeg/instrumentation процессов нет.

XML: оба corner_player.xml успешно разобраны стандартным ElementTree; git diff --check без замечаний.

Оставшаяся отдельная parser-проверка при новом назначении: та же env/runner/Gradle limits, `--filter app.iptvplayer.core.source.m3u.M3uParserTest.explicitRadioMetadataPreservesIdentity`, команда `:core:testDebugUnitTest --tests app.iptvplayer.core.source.m3u.M3uParserTest.explicitRadioMetadataPreservesIdentity`. **Не запускалась** вследствие stop-after-timeout. Compile изменённых модулей также BLOCKED; UI test task компилирует оба модуля до теста.

Host PASS нет. Phone touch, phone forced-TV, physical TV/OEM PiP не проверялись, ADB запрещён разделом проверок задачи. Полный suite/release/FFmpeg/emulators не запускались.
