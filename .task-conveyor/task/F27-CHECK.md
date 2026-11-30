# FERVOTV-27: назначенная parser-проверка PASS; A0 переданы FERVOTV-38/39

Решение арбитра из TASK.md 30.11.2026: в FERVOTV-27 принимаются существующие corner/preferences/PiP и parser metadata. Backup размера/угла (PLR-026) остаётся открытым в FERVOTV-38 wave5; сквозной radio (PLR-027) — в FERVOTV-39 wave5 после объединения FERVOTV-28. Это назначение продолжений, не исправление A0 и не полная приёмка P3. Финализатор обязан сверить оба A0 и evidence перед приёмкой фазы. Связи добавлены в docs/spec/15-player.md, оба статуса остались частичными.

Новое явное назначение host-слота после lock-only exit124: preflight `flock -n /tmp/fervotv-p0p3-host.lock true` завершился exit0; затем ровно один bounded runner720 с прежними env/init scripts и штатными heap/worker limits. Проверен production HEAD `4045ad9559def85b736556253b00683c13382bf9`; новый diff только отчётный/спецификация.

```bash
env JAVA_HOME=/home/divarion_d/.local/share/jdk-17 \
GRADLE_USER_HOME=/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER-RECOVERY/legacy-live-20261129T131439Z/gradle-user-home \
ANDROID_HOME=/home/divarion_d/Android/Sdk \
bash tools/run-scoped-check.sh --kind host --deadline 720 \
--filter app.iptvplayer.core.source.m3u.M3uParserTest.explicitRadioMetadataPreservesIdentity -- \
./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain \
-I /tmp/fervo-robolectric-offline.init.gradle -I /tmp/fervotv-legacy-limits.init.gradle \
:core:testDebugUnitTest --tests app.iptvplayer.core.source.m3u.M3uParserTest.explicitRadioMetadataPreservesIdentity
```

- Результат **1 PASS/0 skip**, failures=0, errors=0, только `explicitRadioMetadataPreservesIdentity`; compile core и core test Kotlin успешно выполнены.
- Runner `run-k4kfmg_u`: exit0/110.386s; `live_descendants=[]`, `cleanup_errors=[]`; runner завершён, собственных Gradle/Kotlin/test/fixture процессов нет.
- Evidence: `.gradle/scoped-check/run-k4kfmg_u/{output.log,result.json}`; JUnit `core/build/test-results/testDebugUnitTest/TEST-app.iptvplayer.core.source.m3u.M3uParserTest.xml`, count и case сверены.
- CornerPlayerUiTest ранее 4 PASS/0 skip на production f0b40cd; UI-код не менялся, по новому решению арбитра этот класс не повторялся. app-tv также не пересобирался: текущий кодовый rework затрагивал только core parser/test.
- W3/API25, ADB, phone touch/forced-TV, physical TV/OEM PiP, полный suite/release gate пропущены по scope. Pre-existing удаление LESSONS-NEW.md не менялось и в commit не включается.

---

## История до решения арбитра и подтверждения parser-проверки

# FERVOTV-27: REWORK — parser исправлен, новая проверка BLOCKED, два A0 открыты

База ветки `epic/FERVOTV-22`: merge-base `3901370ff3d9d94381b604830a45de185f2a0f7b`. Прочитаны git log и diff ветки от базы. HEAD до rework `0416c3b2c7668d04652a9aec701487f18f76d70b` + текущий diff.

Исправлено общее замечание обоих ревьюеров: radio независимо проверяет type и tvg-type; при type=live/tvg-type=radio явный флаг больше не теряется. Обновлён только существующий explicitRadioMetadataPreservesIdentity: конфликт обоих атрибутов в двух направлениях и пустой type; дополнительно подтверждается неизменность M3uEntry.type (приоритет каталогизации), Channel и стабильных ключей.

Назначенная проверка: та же env/runner/Gradle-команда parser-прогона ниже, deadline720, фильтр `app.iptvplayer.core.source.m3u.M3uParserTest.explicitRadioMetadataPreservesIdentity`. **BLOCKED**: `run-eqgiv_1j`, exit124/30.048s на общем host-lock до запуска Gradle; выполнено 0 тестов, JUnit/skip нет, compile нового diff не подтверждён. Evidence `.gradle/scoped-check/run-eqgiv_1j/{output.log,result.json}`; `live_descendants=[]`, `cleanup_errors=[]`. Процесс завершён; повторов/других Gradle-прогонов после timeout нет. UI-код не менялся — ранее принятый CornerPlayerUiTest не повторялся по TASK.md.

Два других A0 архитектурного ревью остаются открытыми: radio→Channel/DB/PlayItem/UI и backup новых настроек. Замечания признаны корректными, но требуют правок файлов, прямо запрещённых TASK.md для этой W4. В HUMAN.md уточнено конкретное решение арбитра: расширить ownership с согласованием соседей и точечных тестов либо назначить следующую волну. Наличие записи HUMAN не означает исправление A0; Architecture BLOCK не снят.

Pre-existing удаление LESSONS-NEW.md обнаружено до правок и не включается в commit. ADB/hardware/full suite и унаследованные W3 проверки не запускались.

---

## Ранее подтверждённые результаты до rework (не PASS нового parser diff)

# FERVOTV-27: host PASS после нового назначения арбитра; функциональные остатки открыты

Продолжение по новому явному назначению арбитра (не автоматический retry): HEAD production-кода `f0b40cde6b8a1e6fe08243959b5ba32150f59dac`, только отчётные изменения в рабочем diff.

- CornerPlayerUiTest: **4 PASS/0 skip**, failures=0, errors=0; runner `run-dfomhq8_`, exit0/297.825s. Compile core и app-tv, включая новый тестовый код, успешно выполнен этим запуском.
- Отдельно M3uParserTest.explicitRadioMetadataPreservesIdentity: **1 PASS/0 skip**, failures=0, errors=0; runner `run-v4lhcxqp`, exit0/80.481s. Другие методы M3uParserTest не запускались.
- Оба запуска: deadline720, прежние env/init scripts и штатные heap/worker limits; `live_descendants=[]`, `cleanup_errors=[]`. Собственных фоновых процессов нет.
- Evidence: `.gradle/scoped-check/run-dfomhq8_/{output.log,result.json}` и `.gradle/scoped-check/run-v4lhcxqp/{output.log,result.json}`.
- JUnit: `app-tv/build/test-results/testDebugUnitTest/TEST-app.iptvplayer.CornerPlayerUiTest.xml` и `core/build/test-results/testDebugUnitTest/TEST-app.iptvplayer.core.source.m3u.M3uParserTest.xml`; имена cases сверены: только 4 новых UI-метода и один назначенный parser-метод.

Команда UI-прогона — как в историческом разделе ниже; parser-прогон — те же env/Gradle flags и init scripts, `--filter app.iptvplayer.core.source.m3u.M3uParserTest.explicitRadioMetadataPreservesIdentity`, после `--`: `./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain -I /tmp/fervo-robolectric-offline.init.gradle -I /tmp/fervotv-legacy-limits.init.gradle :core:testDebugUnitTest --tests app.iptvplayer.core.source.m3u.M3uParserTest.explicitRadioMetadataPreservesIdentity`.

Удалён точный унаследованный HUMAN-пункт W3 о PlayerSettingsUiTest.displayAndAudioOutputControlsKeepSafeDefaults: открытый UI-остаток ведёт FERVOTV-22, evidence/статус в [F22-W3-CHECK.md](F22-W3-CHECK.md). Его метод не запускался и не объявляется PASS. API25 (уже 1 PASS/0 skip у эпики) не повторялся. Компиляция файла PlayerSettingsUiTest в общей test-задаче не означает выполнение его тестов.

Backup новых настроек и radio→DB→PlayItem→UI остаются за текущим ownership и перечислены в HUMAN.md; функциональная приёмка неполная. Phone touch/forced-TV/physical TV/OEM PiP, ADB, полный suite и release gate пропущены по TASK.md.

---

## История предыдущего назначения (состояние BLOCKED ниже заменено результатами выше)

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
