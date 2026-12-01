# FERVOTV-29 — подготовленные сценарии и блокер запуска

Дата: 2026-12-01. База: `43151e3f7bb9a556853fb2f30fdb69558b8b1422`, ветка `feature/FERVOTV-29`.

## Итог

**BLOCKED, приёмка реальных потоков не выполнена.** Новые instrumentation-тесты подготовлены, но не скомпилированы и не запускались: единственная разрешённая сборка не получила общий host-lock. Это не ошибка Gradle/Kotlin и не PASS. После exit 124 нагрузка остановлена без автоматического повтора.

Телефон обнаружен: TECNO CH6i, Android 13 / API 33, ADB `device`. Экран Awake проверен под отдельным serial-lock. Serial хранится только в локальном `.gradle/f29/device-private.json`. Android 15 отсутствует; repo issue #1 о звуке не закрывался. APK не устанавливались; release/debug данные не менялись.

## Реализация

Только новые `app-tv/src/androidTest/java/app/iptvplayer/PlayerInteractionUiTest.kt` и `PlayerFilesUiTest.kt`. Общий тестовый harness находится в первом файле: существующий BoundedDeviceRule, настоящий ExoEngine/PlayerSession, SurfaceView/SubtitleView и production PlayerTools/NowPlaying. Production-код, соседние тесты, зависимости и конфигурация проекта не изменены.

Подготовлены семь методов (ни один не подтверждён запуском):

| Метод | Что проверяет при будущем успешном запуске |
| --- | --- |
| formatsAdvanceWithRealEngine | Короткие существующие MP4, AVC TS, HLS, MKV-DTS, DASH и extensionless; рост позиции, выбранный audio track, размеры video |
| headersAreRequiredAndSourceAndStreamHeadersReachEndpoint | Отказ защищённого endpoint без headers; затем source/per-stream User-Agent/Referer через playbackHeaders/playItem и настоящий движок |
| controlsTracksAndSoftwareTogglePreservePausedState | Touch либо focused D-pad OK в PlayerTools; pause/seek/play, audio/text tracks; reconfigure FFmpeg policy в обе стороны с сохранением key/позиции/paused/speed/audio delay |
| reconnectRecoversBeforeDeadlineAndStopsAfterDeadline | Собственный HTTP endpoint 503→307, восстановление до deadline и RECONNECT_TIMEOUT; socket/thread cleanup в finally |
| radioCornerAndProgrammeTimerKeepRealSession | Corner/PiP layout, radio без video surface, session background/foreground и двухсекундный programme-end timer |
| contentSrtAndVttOffsetsChangeVisibleCuesWithoutRestart | Синтетические content URI SRT/VTT, наблюдение фактических cue в SubtitleView при ±offset/сбросе, paused/play, позиция и идентичность media timeline |
| logExportsToContentUriAndRedactsSyntheticCredentials | Экспорт PlaybackLog в созданный content URI, чтение результата, redaction синтетических URL/headers |

SRT/VTT и журнал используют собственные MediaStore Downloads URI и удаляют их в finally; на API<29 методы имеют явный assume/skip, который нельзя считать PASS. Системные SAF OpenDocument/CreateDocument и выдача grants этими методами **не покрыты**. Phone touch и forced-TV требуют раздельного запуска. PiP layout/session вызовы не доказывают OS PiP/Activity lifecycle. Наличие audio track не доказывает слышимый звук.

Существующий локальный медиастенд: `tools/media-test-server.py --bind 127.0.0.1 --port 8765 --directory /mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER/build/media-fixtures`. Массовая генерация не выполнялась. Сервер не запускался; будущему прогону нужен собственный сервер и `--reverse 8765` с cleanup между методами.

## Единственная выполненная проверка

Объявленная команда:

```sh
tools/run-scoped-check.sh --kind build --deadline 720 --filter PlayerInteractionUiTest,PlayerFilesUiTest -- bash /tmp/fervotv29-check.sh :app-tv:assembleUiTest :app-tv:assembleUiTestAndroidTest
```

Wrapper задаёт JDK17, SDK, существующий cache эпики, writable Java home, `--no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain`; временный init-script перенаправляет debug signing на локальную копию существующего keystore. Лимиты Gradle 1g/core 256m не менялись. Эти временные файлы лежат в `/tmp`/`.gradle`, в коммит не включены.

Evidence: `.gradle/scoped-check/run-n3fpszo7/result.json` и `output.log` (пустой, команда Gradle не запускалась).

```json
{
  "head": "43151e3f7bb9a556853fb2f30fdb69558b8b1422",
  "command": [
    "bash",
    "/tmp/fervotv29-check.sh",
    ":app-tv:assembleUiTest",
    ":app-tv:assembleUiTestAndroidTest"
  ],
  "filter": "PlayerInteractionUiTest,PlayerFilesUiTest",
  "kind": "build",
  "deadline": 720,
  "exit_code": 124,
  "elapsed_seconds": 30.088,
  "live_descendants": [],
  "cleanup_errors": []
}
```

Сборка: exit 124, 30.088s ожидания `/tmp/fervotv-p0p3-host.lock`, live_descendants=[], cleanup_errors=[]. После отказа не запускались ни Gradle, ни тесты. Предполагаемая device-команда после разрешения блокера (по одному методу, явный serial из приватного лога):

```sh
ANDROID_SERIAL=<explicit-device-serial> tools/run-scoped-check.sh --kind device --deadline 300 --filter 'app.iptvplayer.PlayerInteractionUiTest#formatsAdvanceWithRealEngine' --mode phone --reverse 8765
```

Для остальных методов меняется только Class#method; forced-TV запускается отдельно с `--mode phone-forced-tv`. Это план команды, не выполненная проверка.

## Числа и границы доказательства

- Compile androidTest: BLOCKED, нет результата компилятора.
- Host tests: не назначались и не выполнялись.
- Phone touch: 0 выполнено, 0 PASS, 0 FAIL, 0 skip; 7 NOT RUN.
- Phone forced-TV: 0 выполнено, 0 PASS, 0 FAIL, 0 skip; 7 NOT RUN.
- Playback states/позиции/cue: нет device evidence; таблица описывает намерения тестов.
- Physical TV, USB audio, HDMI/ARC/HDR, второй backend: BLOCKED/не проверено; оборудование отсутствует.
- Слышимый звук, Android15 issue #1, реальный SAF picker/grants и OS PiP/Activity lifecycle: NOT VERIFIED.

Cleanup: runner подтвердил отсутствие собственных потомков и ошибок cleanup. Собственные HTTP/FFmpeg/instrumentation, APK installs и reverse mappings не создавались. Serial-lock metadata-проверки освобождён. Полные тесты, release gate, FFmpeg rebuild, эмуляторы, deploy/merge не запускались.
