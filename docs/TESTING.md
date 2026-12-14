# Ограниченные проверки для агентов

Агент выполняет только раздел «Проверки → Обязательно» своей задачи. Полные `make test`,
`make check`, `make ci-release`, все instrumentation-тесты и локальные эмуляторы не являются
проверками по умолчанию. Отсутствие устройства или завершённого результата означает BLOCKED /
«не проверено», а не PASS. Начать тест и оставить его работающим перед завершением задачи нельзя.
Подготовка, параметры ADB и сценарии по требованиям — в [ADB-чеклисте](../ADB_TEST_CHECKLIST.md).

## Память и время

- Один Gradle/тестовый прогон на весь репозиторий, включая все worktree. Использовать общий
  `flock /tmp/fervotv-p0p3-host.lock`; не запускать проверки из разных задач одновременно.
- Через Makefile либо `./gradlew --no-daemon --max-workers=1
  -Pkotlin.compiler.execution.strategy=in-process --console=plain`; цели Make для проверок вызывают общий `tools/run-scoped-check.py`. Сохранить лимит Gradle 1 ГБ,
  тестовой JVM core 256 МБ, один test fork. Не увеличивать heap при OOM.
- Фильтровать конкретный класс/метод: `:core:testDebugUnitTest --tests 'полное.ИмяТеста'`
  или `:app-tv:testDebugUnitTest --tests 'полное.ИмяТеста'`. Сборка APK — отдельная операция.
- До запуска: команда, фильтр, лимит времени и ожидаемый артефакт. По умолчанию не более
  12 минут на один host-прогон/сборку, 5 минут на один device-сценарий. Для большого импорта
  явно задать отдельный лимит в задаче. TERM по дедлайну, затем KILL через 20 секунд.
- Владеть PID/группой процессов запуска. На успехе, ошибке, таймауте и отмене завершить и
  дождаться своих дочерних Gradle/test/Kotlin/ffmpeg/HTTP-процессов, проверить отсутствие
  оставшихся потомков и записать код выхода. `--no-daemon` сам по себе не доказывает уборку.
- Не применять глобальные `pkill java`, `killall`, `adb kill-server` и остановку чужих демонов.
  После OOM/137/таймаута не повторять ту же нагрузку и не запускать следующий тест: сохранить
  лог, освободить свои ресурсы, разбить проверку или записать блокер. Не ослаблять критерии.

## Телефон и ADB

- Только явный `ANDROID_SERIAL` со статусом `device`. Брать отдельный lock на serial:
  один телефон не может одновременно обслуживать несколько задач. ADB offline/unauthorized
  — блокер; не переключать устройство автоматически.
- Собирать APK до device-прогона, затем запускать один класс/метод через instrumentation
  с фильтром. Разделять время сборки и время теста. Не оставлять `am instrument` в фоне.
- Только пакеты `io.github.divarion_d.fervotv.uitest` и `.uitest.test`, синтетические данные
  и локальный медиастенд. Не очищать/удалять release и пользовательский debug, не менять
  системный TV-режим, DPI, глобальные настройки сети или разрешения без отдельной задачи.
- Для отдельного профиля FERVOTV-79 разрешены только фиксированные `.uitest.f79` и
  `.uitest.f79.test` через `tools/web-ui-acceptance/profile.gradle` и device `--profile f79`.
  Это сохраняет занятый базовый `.uitest`; произвольный package runner не принимает.
  Перед установкой runner проверяет applicationId обоих APK через SDK build-tools35 aapt:
  пара другого профиля или release отклоняется до install/force-stop.
  Cold-upgrade harness использует существующую свежую пару `.uitest.upgrade74`/`.test`
  через `tools/web-ui-upgrade/`, отказывается от установленных пакетов и удаляет только свои.
- После сценария остановить свои тестовые приложения и сервер, удалить только созданные
  этим прогоном ADB reverse mappings, вернуть изменённые тестом настройки/ориентацию.
- В отчёте: serial в приватном локальном логе, API, настоящий тип устройства, эффективный
  режим приложения, точная команда, exit code, количество выполненных/пропущенных тестов,
  путь к JUnit/логу и результат уборки. Не сохранять реквизиты провайдера или общий logcat.

## TV-интерфейс на телефоне

Для функциональных остатков P0 владелец 30.11.2026 разрешил приёмку на телефоне
с сенсорным вводом и программными клавишами в forced-TV. Результат может закрывать
проверенный контракт приложения; проверки конкретного TV фиксируются отдельно.
Это не заменяет измерение заявленных кадров/памяти и не означает аппаратную TV-приёмку.

Override реализован только для debug/uiTest через общую `Context.isTv()`. По умолчанию — auto;
для переключения допустим контролируемый перезапуск Activity/процесса, учитывающий `remember`.
Release игнорирует override. Это меняет режим приложения, а не тип Android-устройства.

Раздельно фиксировать: host, phone touch, phone с принудительным TV UI, TV emulator,
physical TV. Телефон с TV UI позволяет проверить D-pad/focus/Back и раскладки. Он не
подтверждает HDMI/ARC/passthrough, TV-декодеры/HDR, смену display mode, OEM PiP,
ресурсные критерии приставки и аппаратный IR/Bluetooth-пульт.

## Кадровый критерий импорта P0

`P0ImportFrameUiTest#import100kKeepsRealActivityFramesBelow100ms` запускается отдельно на API ≥24
через device runner (300 с): настоящий MainActivity, FrameMetrics, потоковый синтетический M3U,
100 000 записей и шесть свайпов списка. Compose test clock не используется. JSON сохраняется
в files/p0-import-frames.json тестового пакета и выводится как instrumentation status `p0_frames`.
Debug, ART-precompiled и non-debuggable результаты разделяются; profiling-прогон не является
приёмочным замером. Нулевое число кадров, потеря callbacks или кадр >100 мс дают FAIL.
Изменение профиля сборки не отменяет прежние FAIL и требует подтверждения manifest/debuggable
и хеша APK. Пользовательский release/debug не заменяется, используется только `.uitest`.

Для воспроизведения принятого non-debuggable профиля записать локальный init-script:

```groovy
gradle.beforeProject { p ->
    if (p.path == ':app-tv') {
        p.afterEvaluate {
            p.extensions.getByName('android').buildTypes.getByName('uiTest').debuggable = false
        }
    }
}
```

Собрать `.uitest` и AndroidTest отдельно через ограниченный build runner с
`gradle --init-script <файл> --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process
:app-tv:assembleUiTest :app-tv:assembleUiTestAndroidTest`; затем один device-метод в режиме phone.
Проверить package `.uitest`, отсутствие application-debuggable через aapt и DEBUGGABLE через
`dumpsys package` именно тестового пакета. В обычной сборке init-script не применяется.
В кадрах используются native FINGER-события в bounds scrollable-списка; после них набор видимых
строк должен измениться. Cache API новых Android не требуется: узлы обновляются refresh().
