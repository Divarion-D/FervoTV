# FERVOTV-29 — итог третьей доработки

Дата: 2026-12-01. Ветка `feature/FERVOTV-29`, база эпики `43151e3f7bb9a556853fb2f30fdb69558b8b1422`.
HEAD при проверках: `60f9ae65fded5d3d856e458faae0de48f3c05fe5` + diff этой доработки. Исходные файлы после сборки и device-проверок не менялись.

## Результат

Причина отказа внешних SRT/VTT исправлена и подтверждена реальными cue на телефоне. Замечание обоих ревьюеров о SAF-ожидании исправлено: ожидания дорожек и cue завершаются при state.error с явным assertNull/фактическим PlaybackState, ошибка не подавляется.

**Общая приёмка остаётся BLOCKED:** системный SAF не завершил выбор созданного файла; OS PiP вошёл и играл, но полный возврат не подтверждён. Акустическая проверка остаётся человеку.

| Проверки | PASS | FAIL | skip | NOT RUN |
| --- | ---: | ---: | ---: | ---: |
| Новый targeted host-метод | 1 | 0 | 0 | 0 |
| Device этого назначения: 10 отдельных вызовов | 8 | 2 | 0 | 0 |
| 7 исходных методов × phone/phone-forced-tv, последние применимые результаты | 14 | 0 | 0 | 0 |
| Два системных phone-метода (входят в 10 выше) | 0 | 2 | 0 | 0 |

14 исходных PASS = восемь новых PASS + шесть ранее полученных и не повторявшихся. Это не 14 новых запусков и не полный suite. Системные FAIL не считаются PASS по частично достигнутым шагам.

Устройство перед каждым запуском сверено под serial-lock: TECNO CH6i, Android13/API33, ADB device, Awake. Serial хранится только в приватном `.gradle/f29/device-private.json` и локальных runner-логах. Никаких release/debug install/clear или реальных credentials.

## Причина и минимальный production fix

Проверены callers addSubtitle в PlayerSession/PlayerTools и тестах, сборка sidecar media source, renderer factory/order и supportsFormat. Production ownership расширен арбитром только на ExoEngine/sidecar. UI/MainActivity/decoder/DRM/radio и зависимости не менялись.

MergingMediaPeriod Media3 1.5.1 превращает ID дочернего Format из `fervotv-external-text` в `1:fervotv-external-text`. Старое точное равенство в ExternalSubtitleRenderer.supportsFormat возвращало unsupported для реально merged дорожки. Track selector мог выбрать стандартный TextRenderer; у него raw SRT/VTT требуют legacy decoding и срабатывает runtime check. Минимальный fix: сравнивать маркер после последнего `:`; проверка двух разрешённых MIME сохранена. Обычные embedded tracks остаются стандартному renderer.

Первичная цепочка подтверждается кодом установленной версии Media3: [MergingMediaPeriod.onPrepared](https://github.com/androidx/media/blob/1.5.1/libraries/exoplayer/src/main/java/androidx/media3/exoplayer/source/MergingMediaPeriod.java#L277), [MappingTrackSelector](https://github.com/androidx/media/blob/1.5.1/libraries/exoplayer/src/main/java/androidx/media3/exoplayer/trackselection/MappingTrackSelector.java#L437), [TextRenderer runtime check](https://github.com/androidx/media/blob/1.5.1/libraries/exoplayer/src/main/java/androidx/media3/exoplayer/text/TextRenderer.java#L572).

Старое device evidence run-8e0h9_4p содержит ERROR_CODE_FAILED_RUNTIME_CHECK при attach content SRT. Его полный Throwable stack в сохранённых логах отсутствует; повторное чтение логов старого PID не дало ExoPlayer stack, и он не выдаётся за восстановленный. Причина установлена по точному несовпадению ID/контракту библиотеки и новой регрессии реальных merged groups/production track selector, затем подтверждена PASS исходного failing device-метода на обеих MIME в phone и forced-TV. Дополнительного диагностического цикла APK/повтора до fix не было.

В SubtitleOffsetTest добавлен только `mergedSidecarAttachSelectsExternalRenderer`: настоящий MergingMediaSource (SilenceMediaSource + SingleSampleMediaSource), реальные prepared track groups, проверка фактического ID `1:<marker>` и выбора ExternalSubtitleRenderer настоящим инициализированным track selector из ExoEngine, отдельно SRT/VTT. Это host-проверка negotiation, не native decode/звук. Основная playback/cue регрессия — device-метод ниже.

В owned PlayerFilesUiTest внешняя дорожка теперь выбирается по MIME вместо lastIndex: реальные группы внешнего и embedded текста могут менять порядок. Для системного создания SRT/VTT задан соответствующий MIME. SAF и offset-ожидания учитывают ошибки до выбора дорожки/ожидания cue. Ранее исправленное короткое окно cue не возвращалось: offset проверяется на фиксированной paused позиции, resume отдельно.

## Команды и host/build evidence

После занятого preflight дождались свободного общего host-lock, не удаляя lock и не завершая чужие процессы. Ни одна нагрузка во время ожидания не запускалась.

```sh
tools/run-scoped-check.sh --kind host --deadline 720 --filter app.iptvplayer.core.player.SubtitleOffsetTest.mergedSidecarAttachSelectsExternalRenderer -- bash /tmp/fervotv29-check.sh -I /tmp/fervo-robolectric-offline.init.gradle :core:testDebugUnitTest --tests app.iptvplayer.core.player.SubtitleOffsetTest.mergedSidecarAttachSelectsExternalRenderer

tools/run-scoped-check.sh --kind build --deadline 720 --filter PlayerInteractionUiTest,PlayerFilesUiTest -- bash /tmp/fervotv29-check.sh :app-tv:assembleUiTest :app-tv:assembleUiTestAndroidTest
```

Сохранены прежние env/init: JDK17, SDK ~/Android/Sdk, GRADLE_USER_HOME/writable Java home эпики FERVOTV-22, signing init с локальной копией прежнего debug keystore. `--no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain`, Gradle1g/core256m без увеличения. Временные wrapper/init/ключ в /tmp и .gradle, в коммит не включены.

- Host: exit0, 203.285s; `.gradle/scoped-check/run-r3e5j1h9/{output.log,result.json}`. JUnit `core/build/test-results/testDebugUnitTest/TEST-app.iptvplayer.core.player.SubtitleOffsetTest.xml`: ровно1 test, 0 failures/errors/skipped (test8.014s).
- Единственный новый build: exit0, 320.572s; `.gradle/scoped-check/run-6_kfunf2/{output.log,result.json}`. Оба .uitest APK собраны. Полный suite не выполнялся.
- В обоих runner result: live_descendants=[], cleanup_errors=[]. Предупреждения о deprecated SingleSampleMediaSource и reflective cue type не означают ошибку сборки; зависимости не обновлялись.

## Device этого назначения

Каждый вызов — отдельно, готовые APK, явный ANDROID_SERIAL из приватного лога, режим/deadline и filter объявлены до старта. Own server запускался заново для каждого метода и завершался до следующего:

```sh
python3 tools/media-test-server.py --bind 127.0.0.1 --port 8765 --directory /mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER/build/media-fixtures
ANDROID_SERIAL=<explicit-serial> ADB=/home/divarion_d/Android/Sdk/platform-tools/adb tools/run-scoped-check.sh --kind device --deadline 300 --filter 'app.iptvplayer.<Class>#<method>' --mode <mode> --reverse 8765
```

Локальная оболочка `.gradle/f29/run-r3-device.py <Class> <method> <mode>` запускает ровно один переданный метод; автоматического пакета следующих тестов нет. Filter/mode и фактические показатели:

| Class#method | mode | exit | runner elapsed, s | runner evidence |
| --- | --- | ---: | ---: | --- |
| `PlayerFilesUiTest#contentSrtAndVttOffsetsChangeVisibleCuesWithoutRestart` | phone | 0 | 12.574 | `.gradle/scoped-check/run-a5sjnsp5/` |
| `PlayerFilesUiTest#logExportsToContentUriAndRedactsSyntheticCredentials` | phone | 0 | 8.768 | `.gradle/scoped-check/run-9n526hpa/` |
| `PlayerInteractionUiTest#headersAreRequiredAndSourceAndStreamHeadersReachEndpoint` | phone-forced-tv | 0 | 13.029 | `.gradle/scoped-check/run-cfc8qc_r/` |
| `PlayerInteractionUiTest#controlsTracksAndSoftwareTogglePreservePausedState` | phone-forced-tv | 0 | 11.424 | `.gradle/scoped-check/run-5xf42mvl/` |
| `PlayerInteractionUiTest#reconnectRecoversBeforeDeadlineAndStopsAfterDeadline` | phone-forced-tv | 0 | 23.206 | `.gradle/scoped-check/run-a03a7zrt/` |
| `PlayerInteractionUiTest#radioCornerAndProgrammeTimerKeepRealSession` | phone-forced-tv | 0 | 12.825 | `.gradle/scoped-check/run-t0zez7lo/` |
| `PlayerFilesUiTest#contentSrtAndVttOffsetsChangeVisibleCuesWithoutRestart` | phone-forced-tv | 0 | 11.631 | `.gradle/scoped-check/run-jhjavk_6/` |
| `PlayerFilesUiTest#logExportsToContentUriAndRedactsSyntheticCredentials` | phone-forced-tv | 0 | 8.91 | `.gradle/scoped-check/run-5j0wdshh/` |
| `PlayerFilesUiTest#systemSafCreatesOpensAndReopensSyntheticSubtitles` | phone | 1 | 20.596 | `.gradle/scoped-check/run-or7hyopw/` |
| `PlayerInteractionUiTest#systemPipReturnsToSameActivityAndPlayingSession` | phone | 1 | 20.494 | `.gradle/scoped-check/run-cukqfemu/` |

Каждый вызов выполнил ровно один test; skip0. Все новые private logs: `.gradle/f29/r3-<mode>-<method>-{runner,server,F29}.log`, метаданные `.gradle/f29/r3-results.json`. Raw runner/ADB logs содержат serial и не коммитятся.

Прежние шесть PASS не повторялись: phone formats/run-i0w0va1z, headers/run-7wtdpswb, controls/run-dm8ya0_3, reconnect/run-qk05_5b5, radio/run-wmna34qe; phone-forced-tv formats/run-xo007a04. Их код/контракт не менялся; fix ограничен маркированной sidecar дорожкой. Отчёт предыдущего назначения доступен в commit60f9ae6.

## Наблюдаемые cue и остатки

В обоих новых SRT/VTT offset-вызовах PASS: main media position5000ms, paused=true. Для каждого формата: offset0→пусто, +2000→F29-EARLY, -2000→F29-LATE, reset0→пусто. Проверены отсутствие state.error/buffering и неизменная идентичность media timeline. После resume paused=false и position>5200ms. Это данные SubtitleView, не значение меню. Playback state для выбранного внешнего трека содержит соответствующий raw SRT/VTT MIME; в обоих режимах настоящий ExoEngine.

1. SAF `run-or7hyopw`: CreateDocument действительно вернул RESULT_OK и URI с write grant; запись собственного синтетического файла прошла. Первый OpenDocument запущен, но helper не нашёл собственный filename в DocumentsUI, строка88 собранной версии: IllegalStateException `BLOCKED: system DocumentsUI picker/control unavailable`. До addSubtitle/cue и read grant/reopen этот метод не дошёл. Точная причина недоступности элемента не установлена; не объявляется дефектом production SAF. Файл перед finally был собственным; deleteDocument вызван в finally. Следует отдельно уточнить отображаемое имя/расположение и доступность собственного элемента picker. Дополнительного запуска/пересборки нет.
2. OS PiP `run-cukqfemu`: настоящий HOME перевёл MainActivity в OS PiP, текущая сессия осталась той же, позиция росла до828ms, paused=false/error=null. После startActivity с REORDER_TO_FRONT/SINGLE_TOP условие `!isInPictureInPictureMode && lifecycle RESUMED` не достигнуто за10s (ComposeTimeoutException, строка148). Возврат в ту же полноэкранную Activity/session не подтверждён. Причина (метод возврата/OEM/production lifecycle) не установлена; MainActivity вне расширенного production ownership не менялась. Это FAIL/неполная системная приёмка, не PASS по одному входу в PiP.

PiP — последний из назначенных вызовов. После его TimeoutException новых тестов/сборок/повторов не запускалось. Ошибка SAF была явным BLOCKED IllegalStateException, не TimeoutException/runner124/OOM; после её cleanup выполнен только заранее назначенный независимый PiP-метод.

## Cleanup и границы

Все10 device result.json: live_descendants=[], cleanup_errors=[]. После каждого сервер и tag-filtered logcat завершены и reaped, reverse8765 удалён runner, force-stop только .uitest/.uitest.test. Временный сервер использовал готовые short fixtures, ffmpeg/массовая генерация не запускались. Native ActivityScenario и own PlayerSession закрыты finally/@After, UiFixtures/режим восстановлены штатной rule. Финальная проверка под serial-lock: оба тестовых пакета без PID, reverse8765 отсутствует; `.gradle/f29/r3-cleanup.json`.

Проверено: реализация fix, один targeted host PASS, phone/forced-TV исходные сценарии. Не подтверждено: весь системный SAF/reopen и полный PiP возврат; только перечисленные частичные этапы наблюдались.

Слышимый звук остаётся ручным gate: audio track/AudioTrack/позиция и codec name не заменяют прослушивание MKV-DTS и остальных fixtures. API33 не закрывает repo issue#1 Android15. Android15, USB audio, physical TV/HDMI/ARC/HDR и второй backend — отдельные equipment/manual gates. A0/P3 не объявлены закрытыми.

Полный suite, старые PASS, release/FFmpeg build, эмуляторы, deploy/merge, повторные Projects сверки и sprint-report не выполнялись.

Проверенные исходные SHA256 (после сборки код не менялся):

- `core/src/main/java/app/iptvplayer/core/player/ExoEngine.kt`: `e865cd1401dcef25162dd76919989e6fbc37b4fae9899dac8def2c1ab5dd60f7`
- `core/src/test/java/app/iptvplayer/core/player/SubtitleOffsetTest.kt`: `823b94a7afbf21026e512a1e50cdd9715a2e642360b43f490c621238d844fde2`
- `app-tv/src/androidTest/java/app/iptvplayer/PlayerFilesUiTest.kt`: `b7ea5d8291abaaf96c4cb19ceb39beeec54c2242d73619626296f35e18d555cd`
- `app-tv/src/androidTest/java/app/iptvplayer/PlayerInteractionUiTest.kt`: `4d28e5e2be6c5bbfb02ea8f1b9bf5ad3a5916cffd65ff3e4476ae6dbc8bd7969`
