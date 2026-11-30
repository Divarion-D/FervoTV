# FERVOTV-20 — телефон подключён: итог проверки

Проверено на физическом телефоне TECNO CH6i, Android API33. Serial — только в приватных локальных логах `.gradle/f20-device-private.json` и runner; в этот отчёт не перенесён. База ветки: epic/FERVOTV-17@5728f0761470692823d82d66ec81fe8b81ab26e8. Финальный Kotlin head: `2e56f1681f2c30eb4f4c3b2f7b8e396047ca1fea`.

Последние применимые проверки: **28 PASS / 0 FAIL / 0 skip** = 14 методов × phone/phone-forced-tv. Это не один повторный прогон всех методов на последней голове: в соответствии с TASK неизменённые уже принятые ветки не повторялись. Ниже указаны фактические головы и evidence каждой ячейки. Все production-файлы и общие fixtures неизменны; изменены только три разрешённых androidTest-файла.

Всего выполнено 51 instrumentation-запуск:33 PASS/18 FAIL/0 skip. Исторические FAIL сохранены, а не объявлены PASS. Каждый запуск — отдельный метод, deadline300, явный ANDROID_SERIAL, serial lock, готовые APK. Runner каждого завершён: live_descendants=[],cleanup_errors=[]. JUnit XML runner не генерирует; сырые instrumentation verdict/stack — в output.log и command-*.log каждого evidence. Полный индекс51 запусков: `.task-conveyor/task/F20-PHONE-RESULTS.jsonl` (`latest=true` — принятые ячейки).

## Циклы

| Kotlin head | Запусков | PASS | FAIL |
| --- | ---: | ---: | ---: |
| `6fc7097391a9d7e4873f277217d10781393b9f33` | 28 | 15 | 13 |
| `9f3c5138ae13cb75db4b667a5c3958fbe1aa5f85` | 17 | 12 | 5 |
| `2e56f1681f2c30eb4f4c3b2f7b8e396047ca1fea` | 6 | 6 | 0 |

- 6fc7097: первая полноценная device-матрица. Подтверждены ложные маршруты: rail-фокус ещё не установлен; заголовок фильма совпадает с верхним Continue shortcut; EPG/VOD search hit ниже viewport; клавиатура поглощает Back; ActivityScenario CREATED останавливается на PAUSED.
- 9f3c513: bounded ожидание реального фокуса, OnLongClick для каталога/истории, прокрутка LazyColumn, явная кнопка возврата из истории. URI forced-TV, карточки, меню и переходы проходят. Остатки: TV-поле поиска закрыто до OK, а возврат через startActivitySync уничтожает отслеживаемую Activity.
- 2e56f16: явный вход в TV SearchField и IME Search до Back; возврат task через context.startActivity с копией исходного intent и NEW_TASK/REORDER_TO_FRONT/SINGLE_TOP. Фон проверяет pause, возобновление позиции, тот же экземпляр Activity и настоящий поворот. Все шесть затронутых ячеек PASS. Промежуточный c6348ca не запускался на телефоне: compile выявил попытку цепочки после Unit-returning performTextReplacement, исправлено отдельным performImeAction.

## Последние применимые ячейки

| Метод | Phone touch | Phone forced-TV |
| --- | --- | --- |
| `HomeResumeUiTest#cancellingNextEpisodeKeepsCurrentEpisode` | PASS `run-wr_u5_zz` (6fc7097) | PASS `run-omm_mc4j` (9f3c513) |
| `HomeResumeUiTest#filmCardContinuesAtSavedPosition` | PASS `run-t7npwm_n` (9f3c513) | PASS `run-2bq4a2a7` (9f3c513) |
| `HomeResumeUiTest#historyContinuesAtSavedPosition` | PASS `run-d_xq9g42` (9f3c513) | PASS `run-cxiak4km` (9f3c513) |
| `HomeResumeUiTest#homeContinueStartsAtSavedPosition` | PASS `run-or3lvtgq` (6fc7097) | PASS `run-xarfeiyn` (9f3c513) |
| `HomeResumeUiTest#nextEpisodeCrossesSeasonBoundary` | PASS `run-k8x937a3` (6fc7097) | PASS `run-lhxubnin` (9f3c513) |
| `HomeResumeUiTest#playbackErrorCanReturnToFilmCard` | PASS `run-tn98to7p` (9f3c513) | PASS `run-u4owlmgz` (9f3c513) |
| `HomeResumeUiTest#resumedVodSurvivesBackgroundAndRotation` | PASS `run-qn_k6v4n` (2e56f16) | PASS `run-r4be3s22` (2e56f16) |
| `LibrarySearchHistoryUiTest#hiddenVodCategoryStaysOutOfSearchAndHome` | PASS `run-wftikg3b` (2e56f16) | PASS `run-a_35u8la` (2e56f16) |
| `LibrarySearchHistoryUiTest#removesHistoryEntryAndFavoriteThroughTheirMenus` | PASS `run-tpluyh5r` (9f3c513) | PASS `run-u7ea2maj` (9f3c513) |
| `LibrarySearchHistoryUiTest#searchFiltersChannelsProgrammesAndVodThenBackClearsQuery` | PASS `run-eu4_qicl` (2e56f16) | PASS `run-c2nvr4xu` (2e56f16) |
| `LibrarySearchHistoryUiTest#smallXtreamImportKeepsLiveUsableAndSearchScopedToSource` | PASS `run-1ql73d_3` (6fc7097) | PASS `run-clcqkl_x` (6fc7097) |
| `SettingsUiTest#cancellingSettingsSaveDialogChangesNothing` | PASS `run-fagijpbd` (6fc7097) | PASS `run-bkurim7y` (6fc7097) |
| `SettingsUiTest#importsSyntheticDocumentThroughSettingsWithCancelAndError` | PASS `run-yvbki4ke` (6fc7097) | PASS `run-lm_q69v8` (9f3c513) |
| `SettingsUiTest#syntheticSettingsFileRestoresHistoryFavoritesAndHidesXtreamPassword` | PASS `run-u5301ra8` (6fc7097) | PASS `run-7_jig0bp` (6fc7097) |

## Команды и сборки

```sh
env JAVA_HOME=/home/divarion_d/.local/share/jdk-17 ANDROID_HOME=/home/divarion_d/Android/Sdk GRADLE_USER_HOME="$PWD/.gradle/user-home" tools/run-scoped-check.sh --kind build --deadline 720 --filter ':app-tv:compileUiTestAndroidTestKotlin+assembleUiTest+assembleUiTestAndroidTest' -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain --init-script .gradle/f20-signing.init.gradle :app-tv:compileUiTestAndroidTestKotlin :app-tv:assembleUiTest :app-tv:assembleUiTestAndroidTest
ANDROID_SERIAL=<выбранный serial> tools/run-scoped-check.sh --kind device --deadline 300 --filter 'app.iptvplayer.Class#method' --mode phone
# Для второго режима: --mode phone-forced-tv. Только для HomeResume: --reverse 8765.
```

Сборки под общим host-lock, heap/worker limits не повышались:

| Evidence | Head | Итог | Exit | Seconds |
| --- | --- | --- | ---: | ---: |
| run-p13mxgg1 | 6fc7097 | compile PASS; APK signing FAIL (read-only home) | 1 | 93.062 |
| run-mj76qq9d | 6fc7097 | оба APK PASS | 0 | 45.607 |
| run-h3d8lbta | 9f3c513 | compile + оба APK PASS | 0 | 51.657 |
| run-64ztsqfo | c6348ca | compile FAIL (Unit chain) | 1 | 40.674 |
| run-_ke2281c | 2e56f16 | compile + оба APK PASS | 0 | 53.355 |

Каждая сборка завершена с пустыми live_descendants/cleanup_errors. Повторов после OOM/137/runner timeout не было. Повторы только после конкретной ошибки подписи/кода на исправленной конфигурации или новой Kotlin-голове; один комплект APK на каждую проверяемую голову. UiTest app APK production неизменен; менялся instrumentation APK.

Для debug signing использовалась собственная копия существующего `/home/divarion_d/.android/debug.keystore` в `.gradle/f20-debug.keystore` и временный init-script, задающий только debug signing storeFile. Оригинал, release key и настройки проекта не изменялись; копия ключа после проверок удалена. Перед воспроизведением нужно снова скопировать существующий debug key в этот writable путь; секретные значения в команды/отчёты не передавались.

Медиа: 12s multi.mp4 из существующего стенда повторён stream_loop5 до72s с `-c copy` (без перекодирования/генерации форматов); episode1/episode2 — hardlinks этого файла. Измеренная duration72.106641s. Remux run-aqsa9zey exit0/0.269s. Остальные исходные fixtures переиспользованы read-only symlinks. Сервер: `tools/run-scoped-check.sh --kind server --deadline 720 --filter <f20-vod-http[-2/-3]> -- python3 tools/media-test-server.py --directory .gradle/f20-phone-media --bind 127.0.0.1 --port 8765`.

## Cleanup и границы

Все три собственных server-supervisor завершены адресным TERM, exit143 (запрошенная остановка, не timeout), каждый runner записал пустые live_descendants/cleanup_errors. Первый PTY Ctrl-C не завершил supervisor, поэтому он отдельно найден по точному filter/cwd и завершён TERM; незавершённых серверов не оставлено. Итоговая отдельная сверка под serial lock: active_test_processes=[],owned_reverse_present=false,server_port_closed=true (`.gradle/f20-cleanup.json`). Свои remux/Gradle/server/instrumentation процессы завершены. Fixtures восстанавливают preferences/forcedTv/touch mode в finally; orientation менялась только у тестовой Activity и восстановлена тестом. Отдельного исходного byte snapshot всех настроек не делалось.

Только .uitest/.uitest.test; release/debug пользователя, реальные backups и учётные данные не затронуты. URI import использует настоящий экран и FileProvider synthetic content URI, с подстановкой только внешнего OpenDocument result. Внешний системный picker, перенос между установками, physical TV/HDMI/ARC/HDR/аппаратный пульт не проверены. Forced-TV helpers подготавливают фокус через semantics и затем проверяют реальный OK/Menu/Back; самостоятельная достижимость каждого элемента стрелками не доказана.

Полные тесты, release gates, эмуляторы, пересборка FFmpeg и массовая генерация fixtures не запускались. Новых активных блокеров F20 нет; исходное удаление HUMAN конвейером фиксируется, архив HUMAN не меняется. Поручение PAT остаётся централизованно в F31 и не объявляется выполненным. Задача передаётся только в In Review.

## SHA256 финальных исходников и APK

- `app-tv/src/androidTest/java/app/iptvplayer/HomeResumeUiTest.kt`: `321b62c08bdff26eb0db5edca7ef3c086279de51f8966dffb56dbf5d7193ac9f`
- `app-tv/src/androidTest/java/app/iptvplayer/LibrarySearchHistoryUiTest.kt`: `e129e0a3e8ce054e8c54e0cca6fd53c7c5339df0d93d36846985165c92a8b15e`
- `app-tv/src/androidTest/java/app/iptvplayer/SettingsUiTest.kt`: `2f883da4c3437dfe4e569414b9ad5d75b559b16de909c4079197ce0013c1f01e`
- `app-tv/build/outputs/apk/uiTest/app-tv-uiTest.apk`: `88a6fd75c915233e1567249fd6ef77c0415d086f6937ccb6a249e5eea9e9214e`
- `app-tv/build/outputs/apk/androidTest/uiTest/app-tv-uiTest-androidTest.apk`: `8069a154eb43ebd6002c1bfacaa87210ac2390af15755cc2d86061f25afa6d89`
