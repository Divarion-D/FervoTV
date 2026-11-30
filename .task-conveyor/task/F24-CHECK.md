# FERVOTV-24: SAF-часть внешних субтитров

Исходный HEAD: 40005b523492de3a7efff6ada33711e79247cf9c; ветка feature/FERVOTV-24.

## Актуальный scope после решения арбитра

По уточнению арбитра в источнике FERVOTV-24 ограничена SAF-частью коммита de604ad. Это уточнение имеет приоритет над прежним локальным TASK.md. Core и фиктивные offset-кнопки в эту задачу не входят.

Критерии runtime offset перенесены: FERVOTV-35 (wave2) — core; FERVOTV-36 (wave3) — UI управления и сброса; FERVOTV-29 (wave5) — живая проверка cue. Полный PLR-009/011 остаётся непринятым до выполнения 35/36/29. План эпики также обновлён: FERVOTV-25 — wave3, FERVOTV-27/28 — wave4, FERVOTV-29/30 — wave5.

Пункт HUMAN о согласовании runtime offset решён и удалён; других пунктов в HUMAN на момент правки не было. REWORK.md и остальные замечания ревью сохранены. Архитектурный A0 не считается технически исправленным: его реализация и приёмка перенесены в указанные задачи и больше не блокируют согласованный SAF-scope FERVOTV-24.

В текущей доработке изменены только документы. Новые проверки и агенты не запускались; результаты ниже относятся к исходному прогону de604ad.

## Реализация

Production-код не изменён. В SubtitlePickerUiTest добавлены три host-сценария:
- выбор SRT, отмена SAF и повторное открытие; выбранный файл сохраняется, нет дополнительных play/seek;
- отсутствуют MIME и display name: файл отклонён, нет addSubtitle/play/seek;
- display name отсутствует, известен MIME SRT: MIME передаётся корректно.

Это проверки UI с fake PlaybackEngine и фиксированной позицией 12000ms, не реального проигрывания или отсутствия сетевого перезапуска ExoPlayer.

## Исходный блокер offset (разрешён переносом критериев)

Существующий addSubtitle не подходит для runtime offset: ExoEngine заново задаёт media item, вызывает prepare/play. subtitleOffsetMs не читается движком. В PlayerSession нет отдельного setter/state offset. Подмена этого вызовом addSubtitle из UI нарушила бы критерий без перезапуска и не дала бы рабочего смещения. Core запрещено менять в этой волне. Продолжение назначено в FERVOTV-35/36/29 решением арбитра. Меню offset/сброс не входит в текущий scope; полная приёмка PLR-009/011 остаётся за этими задачами.

## Границы проверок

Только три новых метода SubtitlePickerUiTest и compileDebugKotlin через bounded runner, deadline 720s, общий host-lock, один worker/fork, --no-daemon, Kotlin in-process, Gradle heap 1g. Для writable sandbox использована локальная копия Gradle cache, JAVA_TOOL_OPTIONS с writable user.home, существующий offline Robolectric init-script. Полные suites, FFmpeg, APK, ADB, файловый менеджер и hardware acceptance пропущены согласно TASK.md. Phone touch, phone forced-TV и physical TV — не проверено.

## Результат host

PASS: compileDebugKotlin и 3 теста, failures=0, errors=0, skipped=0. Exit code 0; elapsed 213.536s. Cleanup: live_descendants=[], cleanup_errors=[]; runner завершился, собственных фоновых процессов нет.

Evidence: `.gradle/scoped-check/run-kcsyd8pw/output.log`, `.gradle/scoped-check/run-kcsyd8pw/result.json`, `app-tv/build/test-results/testDebugUnitTest/TEST-app.iptvplayer.SubtitlePickerUiTest.xml`.

Точная команда (env: JAVA_HOME=/home/divarion_d/.local/share/jdk-17, ANDROID_HOME=/home/divarion_d/Android/Sdk, GRADLE_USER_HOME=$PWD/.gradle/user-home, JAVA_TOOL_OPTIONS=-Duser.home=$PWD/.gradle/java-home):

```sh
tools/run-scoped-check.sh --kind host --deadline 720 --filter "SubtitlePickerUiTest.canceledPickerPreservesPlaybackAndCanReopen,missingMetadataLeavesPlaybackAndSubtitleUnchanged,knownMimeWithoutDisplayNameIsAccepted" -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain -I /tmp/fervo-robolectric-offline.init.gradle :app-tv:compileDebugKotlin :app-tv:testDebugUnitTest --tests app.iptvplayer.SubtitlePickerUiTest.canceledPickerPreservesPlaybackAndCanReopen --tests app.iptvplayer.SubtitlePickerUiTest.missingMetadataLeavesPlaybackAndSubtitleUnchanged --tests app.iptvplayer.SubtitlePickerUiTest.knownMimeWithoutDisplayNameIsAccepted
```

## История доработки после AI-ревью (до решения арбитра)

Повторно прочитаны REWORK.md и актуальный TASK.md. База ветки — epic/FERVOTV-22; `git log epic/FERVOTV-22..HEAD` содержит только de604ad. Дифф от базы содержит тесты SAF и документы, production-код отсутствует. Повторное чтение текущих ExoEngine.kt:447–454, 547–563 и поиск всех subtitleOffsetMs/addSubtitle в core подтверждают архитектурный A0: значение offset только сохраняется, runtime setter отсутствует, addSubtitle перезапускает media item. Замечание принято по существу, но НЕ исправлено.

Требование REWORK «реализовать runtime offset в core» противоречит действующим ограничениям TASK «Не редактировать core/ExoEngine этой волны» и «Если общий контракт отсутствует, записать конкретный блокер; не обходить очередь». На том ходе в HUMAN.md было вынесено необходимое решение арбитра: отдельный core-остаток либо явное изменение scope/проверок и согласование владения с соседней FERVOTV-23. На том ходе функциональная приёмка и A0 оставались открытыми. Теперь граница задачи согласована арбитром, см. актуальный scope выше.

В этой доработке изменены только HUMAN.md и этот отчёт. Kotlin и методы SubtitlePickerUiTest не менялись; повторный Gradle/тестовый прогон пропущен согласно запрету повторять проверки уже принятого неизменённого кода. Новых результатов PASS не заявляется; выше приведены результаты предыдущего прогона. Новые фоновые процессы, ADB и device-проверки не запускались. Уже существующее удаление LESSONS-NEW.md конвейером оставлено вне коммита; урок уже перенесён в LESSONS.md, новых уроков нет.
