# FERVOTV-39

Base head: a00ea31c4c1164dc787b8e22098c9fcb000b2666 (feature/FERVOTV-39).

Реализация: явный M3uEntry.radio копируется в Channel до маршрутизации импорта (явное radio всегда live), хранится в channel.radio, читается обеими SQL-проекциями и передаётся в PlayItem. Миграция 8→9 добавляет INTEGER NOT NULL DEFAULT 0, не пересоздаёт таблицы и не меняет stable key. PlayerSession скрывает прежний View синхронно и отсоединяет surface; radio не включает видео даже при команде «включить видео». После engine.play audio-only применяется повторно: ExoEngine сбрасывает videoEnabled при открытии. Переключение обратно на video восстанавливает изображение в том же сеансе. Stop использует существующий close. Внешнему radio передаётся audio/*.

Сохранены таймер передачи, внешний плеер, remembered choices и общий сеанс. M3uParser.kt и SettingsFile.kt не менялись. Спецификация не менялась: это доведение уже заявленного PLR-027, не новое требование. PLR-026 принадлежит FERVOTV-38; P3, PLR-026/027 не объявляются принятыми без проверок.

Минимальные связанные файлы сверх перечисленного ownership: LiveParts.kt (реальное тело исходного VideoWindow находится здесь; LiveScreen.kt только вызывает его), MigrationTest.kt (добавлена новая миграция в существующий builder; чужие методы не запускались). Новый экспорт схемы Room 9.json пока НЕ получен: KSP не стартовал из-за занятого lock, нужен разрешённый прогон и commit этого артефакта до приёмки.

## Проверки

Команда (объявлена до запуска), deadline 720s:

```sh
bash tools/run-scoped-check.sh --kind host --deadline 720 \
  --filter 'PlaylistStoreTest.radio*;RadioImportTest.explicitRadio*;RadioPlaybackUiTest.importedRadio*' \
  -- bash /tmp/fervotv39-check.sh \
  :core:compileDebugKotlin :app-tv:compileDebugKotlin \
  :core:testDebugUnitTest \
  --tests 'app.iptvplayer.core.db.PlaylistStoreTest.radio*' \
  --tests 'app.iptvplayer.core.RadioImportTest.explicitRadio*' \
  :app-tv:testDebugUnitTest \
  --tests 'app.iptvplayer.RadioPlaybackUiTest.importedRadio*'
```

Wrapper /tmp/fervotv39-check.sh задаёт:
- GRADLE_USER_HOME=/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER-TASKS/FERVOTV-22/.gradle/user-home
- JAVA_TOOL_OPTIONS=-Duser.home=/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER-TASKS/FERVOTV-22/.gradle/java-home
- JAVA_HOME=/home/divarion_d/.local/share/jdk-17; ANDROID_HOME=/home/divarion_d/Android/Sdk
- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain -I /tmp/fervo-robolectric-offline.init.gradle
- Init-script задаёт robolectric.offline=true и dependency.dir=/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER/build/robolectric-sdk для Test; Gradle heap 1g, core test heap 256m и один fork штатные.

Результат: BLOCKED, exit 124, elapsed 30.047s. Ожидание общего /tmp/fervotv-p0p3-host.lock; Gradle не был запущен (output.log пуст). Выполнено тестов 0; JUnit отсутствует; компиляция не выполнена. Дедлайн самой нагрузки не был достигнут, нагрузка не начиналась. Автоматического повтора нет согласно TASK.md. После этого исправлена статически найденная ошибка сравнения Sequence в новом RadioImportTest: результаты allChannels материализуются toList до обновления источника; новых прогонов не было.

Evidence: .gradle/scoped-check/run-51_d9zq5/{result.json,output.log}. result.json: live_descendants=[], cleanup_errors=[]. Все собственные процессы завершены runner; exit получен через write_stdin. Блокер добавлен в HUMAN.md, унаследованные записи сохранены.

Новые проверки: PlaylistStoreTest.radioRoundtripUsesBothQueriesAndRefreshKeepsUserData; PlaylistStoreTest.radioMigrationPreservesVersion8RowsAndDefaultsToVideo; RadioImportTest.explicitRadioSurvivesRepositoryRefreshAndStableIdentity; RadioPlaybackUiTest.importedRadioHidesSourceAndCornerVideoWithOneSessionAndStop. Покрывают настоящий Repository/content:// → Room → перечитывание → PlayItem → VideoWindow/NowPlaying и Stop на fake engine без сети/оборудования.

Пропущены полный suite, release gate, FFmpeg, эмуляторы, ADB/device/TV, массовые fixtures, чужие тесты. Аппаратное воспроизведение и P3 не подтверждены.

## История F27/W4 (не запрос владельцу и не блокер старта F39)

По разбору арбитра три унаследованных пункта перенесены из HUMAN.md без изменения текста. F39 выполняет radio, F38 — backup; оба A0 открыты до evidence. Новый блокер целевого прогона F39 сохранён в HUMAN.md. Повторный старт агента и human-done не выполнялись.

- Открытый A0 / PLR-026: backup размера и угла corner назначен FERVOTV-38, wave5. Здесь не исправлен; PLR-026 остаётся частичным, аппаратная PiP/OEM-приёмка также не подтверждена.
- Открытый A0 / PLR-027: сквозной radio через Channel/БД/PlayItem до UI назначен FERVOTV-39, wave5 после слияния W4/FERVOTV-28. Здесь не исправлен; PLR-027 и P3 не объявляются закрытыми. Финализатор FERVOTV-22 сверяет оба A0 и evidence FERVOTV-38/39 перед приёмкой фазы.
- 30.11, 22:29 Арбитр не справился (пункты «нужен человек» у арбитра FERVOTV-27; одно и то же действие 2 раза подряд), пробовал: сообщение агенту ×2. FERVOTV-27: пункты «нужен человек» (от агента) — твои, разбери сам: «Открытый A0 / PLR-026: backup размера и угла corner назначен FERVOTV-38, wave5. Здесь не исправлен; PLR-026 остаётся час»; «Открыты. Разберись и нажми «сделано» — арбитр снова возьмётся за ключ
