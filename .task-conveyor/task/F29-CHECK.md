# FERVOTV-29 — доработка после двух AI-ревью

Дата: 2026-12-01. База эпики: `43151e3f7bb9a556853fb2f30fdb69558b8b1422`.
Ветка: `feature/FERVOTV-29`; HEAD на момент сборки/запусков: `cd3ec82a17039bc3716ac63200ec829e243bb812` + незакоммиченные правки двух owned тестовых файлов.

## Итог

**Частично проверено, общая приёмка BLOCKED.** Сборка обоих APK прошла. Восемь отдельных device-вызовов: 6 PASS / 2 FAIL / 0 skip. Ещё восемь назначенных вызовов NOT RUN. Слышимый звук и Android15 не подтверждены.

| Группа | Выполнено | PASS | FAIL | skip | NOT RUN |
| --- | ---: | ---: | ---: | ---: | ---: |
| 7 исходных методов, phone | 7 | 5 | 2 | 0 | 0 |
| 7 исходных методов, phone-forced-tv | 1 | 1 | 0 | 0 | 6 |
| 2 новых системных метода, phone | 0 | 0 | 0 | 0 | 2 |

Телефон: TECNO CH6i, Android 13 / API33. ADB `device` и Awake сверялись под serial-lock перед каждым вызовом. Serial только в приватном `.gradle/f29/device-private.json` и локальных runner-логах, не в этом отчёте. Телефон не является physical TV; forced-TV меняет только UI приложения.

## Что исправлено по ревью

- P2/A2 (короткое окно cue): удалены наблюдения cue после resume. Знак offset `+2000/-2000` и сброс проверяются при paused позиции 5000ms; затем отдельно проверяется продвижение воспроизведения. Изменение скомпилировано, но cue-часть не достигнута из-за runtime-ошибки attach subtitle.
- A1 SAF: добавлен один метод `systemSafCreatesOpensAndReopensSyntheticSubtitles`. Настоящий DocumentsUI CreateDocument/OpenDocument, синтетические SRT/VTT, возвращённые write/read grants, checkUriPermission, два повторных открытия/чтения и фактический cue через ExoEngine. Созданные документы удаляются в finally. Использует platform intents через ActivityResultRegistry, без mock picker; это не автоматизация всего меню PlayerTools. Метод скомпилирован, NOT RUN.
- A1 PiP: добавлен один метод `systemPipReturnsToSameActivityAndPlayingSession`. Настоящая MainActivity, HOME через UiAutomation, наблюдение OS isInPictureInPictureMode, рост позиции в PiP и возврат в ту же Activity/PlayerSession без ошибки/паузы. Нет поддержки PiP — явное assumption/BLOCKED, не PASS. Метод скомпилирован, NOT RUN. Старый pipLayout остаётся только проверкой layout.
- A2 звук: по назначению арбитра акустическая приёмка остаётся человеку. Выбранный audio track, streamInfo и продвижение позиции не заменяют прослушивание. Issue #1 об Android15 не закрывался.

Production-код, соседние файлы волны, зависимости, heap, настройки Android/release/debug не изменены. Все новые/исправленные методы находятся в двух owned файлах `app-tv/src/androidTest/java/app/iptvplayer/PlayerInteractionUiTest.kt` и `PlayerFilesUiTest.kt`.

## Сборка (единственное новое назначение арбитра)

Непосредственный preflight `/tmp/fervotv-p0p3-host.lock`: FREE, lock отпущен и затем получен bounded runner.

```sh
tools/run-scoped-check.sh --kind build --deadline 720 --filter PlayerInteractionUiTest,PlayerFilesUiTest -- bash /tmp/fervotv29-check.sh :app-tv:assembleUiTest :app-tv:assembleUiTestAndroidTest
```

Сохранены прежние env/init: JDK17, SDK `~/Android/Sdk`, GRADLE_USER_HOME и writable Java home эпики FERVOTV-22, локальная копия debug keystore в `.gradle/f29/`, временный signing init-script. Gradle `--no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain`, heap 1g/core256m без увеличения.

**BUILD SUCCESSFUL**, runner exit0 / 449.225s. Evidence `.gradle/scoped-check/run-5d9h4kq5/{output.log,result.json}`. Оба APK в `app-tv/build/outputs/apk/`. Cleanup: live_descendants=[], cleanup_errors=[]. Host-тесты не назначались и не выполнялись.

## Device-команды и evidence

Каждый метод запускался отдельно из готовых APK, со своим сервером:

```sh
python3 tools/media-test-server.py --bind 127.0.0.1 --port 8765 --directory /mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER/build/media-fixtures
ANDROID_SERIAL=<serial-from-private-log> ADB=/home/divarion_d/Android/Sdk/platform-tools/adb tools/run-scoped-check.sh --kind device --deadline 300 --filter 'app.iptvplayer.<Class>#<method>' --mode <mode> --reverse 8765
```

Точная подстановка фильтров/режимов:

| Class#method | mode | exit | elapsed runner, s | runner evidence |
| --- | --- | ---: | ---: | --- |
| `PlayerInteractionUiTest#formatsAdvanceWithRealEngine` | phone | 0 | 14.881 | `.gradle/scoped-check/run-i0w0va1z/` |
| `PlayerInteractionUiTest#headersAreRequiredAndSourceAndStreamHeadersReachEndpoint` | phone | 0 | 13.142 | `.gradle/scoped-check/run-7wtdpswb/` |
| `PlayerInteractionUiTest#controlsTracksAndSoftwareTogglePreservePausedState` | phone | 0 | 10.364 | `.gradle/scoped-check/run-dm8ya0_3/` |
| `PlayerInteractionUiTest#reconnectRecoversBeforeDeadlineAndStopsAfterDeadline` | phone | 0 | 22.595 | `.gradle/scoped-check/run-qk05_5b5/` |
| `PlayerInteractionUiTest#radioCornerAndProgrammeTimerKeepRealSession` | phone | 0 | 13.099 | `.gradle/scoped-check/run-wmna34qe/` |
| `PlayerFilesUiTest#contentSrtAndVttOffsetsChangeVisibleCuesWithoutRestart` | phone | 1 | 28.904 | `.gradle/scoped-check/run-8e0h9_4p/` |
| `PlayerFilesUiTest#logExportsToContentUriAndRedactsSyntheticCredentials` | phone | 1 | 8.991 | `.gradle/scoped-check/run-poaxca9m/` |
| `PlayerInteractionUiTest#formatsAdvanceWithRealEngine` | phone-forced-tv | 0 | 12.658 | `.gradle/scoped-check/run-xo007a04/` |

Каждый вызов сообщил один выполненный JUnit test, пропусков нет. Локальные `.gradle/f29/<mode>-<method>-{runner,server,F29}.log` содержат точные логи, HTTP status и только tag F29 для наблюдений. Метаданные/cleanup дополнительно в `.gradle/f29/rework-results.json`. Эти локальные файлы могут содержать serial и в коммит не включены.

PASS подтверждает реальные short fixtures, headers/403, паузу/seek/tracks/reconfigure FFmpeg policy, reconnect и programme timer/radio/corner в phone. Forced-TV подтверждён только методом formatsAdvanceWithRealEngine. Это не decoder certification и не акустическая/HDMI приёмка.

## Два падения и исправления после прогона

1. `contentSrtAndVttOffsetsChangeVisibleCuesWithoutRestart`: после реального `player.addSubtitle(contentUri, application/x-subrip)` сработал ComposeTimeoutException ожидания subtitleTracks/!buffering (строка152 собранной версии). Локальный PlaybackLog содержит `2026-12-01 17:45:27 error:ERROR_CODE_FAILED_RUNTIME_CHECK` для этого синтетического media endpoint. Сервер получил повторное чтение multi.mp4. Точная причина runtime check не установлена; это отдельный воспроизводимый остаток вне production ownership, не PASS. Ни paused cue timing, ни offset, ни SRT/VTT в этом запуске не доказаны. После прогона ожидание в owned тесте дополнено ранним выходом по state.error и assertNull с фактическим state вместо ожидания 20s; production не менялся.
2. `logExportsToContentUriAndRedactsSyntheticCredentials`: export(uri) и чтение прошли; assertion строки198 ожидал URL в строке с User-Agent. `PlaybackLog.read()` повторно redacts строку, а header-regex скрывает весь хвост строки вместе с соседним URL. Это ошибка ожидания теста, не доказанный дефект экспорта. После прогона URL и header записываются отдельно, уникальный marker выбирает именно свою строку. Скрытие синтетических secrets по-прежнему проверяется.

Последние изменения (ранняя диагностика subtitle error, разделение log-записей, non-null assertion отражённого ExoPlayer) сделаны ПОСЛЕ единственной успешной сборки; **не пересобирались и не перепроверялись**. Весь текущий PlayerFilesUiTest нельзя объявлять компиляционно/device принятым. PlayerInteractionUiTest после сборки не менялся.

Остановка: временный orchestration первоначально останавливался только по runner124/137/OOM и пропустил внутренний ComposeTimeoutException (runnerexit1). До обнаружения успели завершиться ещё два отдельных вызова: phone log export и forced-TV formats; их результаты честно включены в таблицу. Следующие старты остановлены на границе owned-server cleanup. Условие остановки временного скрипта исправлено и на TimeoutException; повторов тестов и сборки не было. Это нарушение требуемой немедленной остановки задокументировано, дальнейшей нагрузки нет.

Отдельно первый переход между методами прервался до теста из-за TIME_WAIT на проверке bind порта8765. Временная проверка порта исправлена SO_REUSEADDR; уже пройденный метод не повторялся. Ни чужой сервер, ни чужие locks/процессы не трогались.

## Cleanup и оставшиеся границы

Все восемь runner result.json: live_descendants=[], cleanup_errors=[]. После каждого завершены/ожидались собственные сервер и tag-filtered logcat, удалён собственный reverse8765, остановлены только .uitest/.uitest.test. Финально под serial-lock: `pidof` обоих тестовых пакетов пуст, reverse8765 отсутствует. Own servers/logcat завершены и reaped. Fixtures не генерировались; использованы существующие короткие clips (multi.mp4 фактически12000ms). Синтетические MediaStore URI удалены test finally.

NOT RUN: ещё шесть forced-TV методов, оба системных метода. После нового разрешённого build потребуются также два исправленных phone-file метода. Уже полученные PASS повторять не нужно. Нужен разбор subtitle runtime check в соответствующем production scope. Слышимый MKV-DTS/остальные форматы — ручной результат человека; Android15, USB audio и physical TV/HDMI/ARC/HDR — отдельные equipment/manual gates.

Полный suite, release gate, FFmpeg rebuild, эмуляторы, deploy/merge не выполнялись. Новых технических PASS по непройденным сценариям нет.

## История первой попытки

Предыдущий `run-n3fpszo7` на базе43151e3: build runnerexit124 /30.088s до Gradle из-за host-lock, tests0, cleanup чисто. Его блокер ресурса снят новым назначением арбитра; приведённая выше сборка прошла. Этот исторический timeout не является текущим результатом компиляции.
