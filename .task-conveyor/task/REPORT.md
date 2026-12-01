# FERVOTV-27: rework подтверждён; два A0 назначены FERVOTV-38/39

Конфликт type/tvg-type уже исправлен в 4045ad9559def85b736556253b00683c13382bf9. Назначенная арбитром проверка после свободного lock: M3uParserTest.explicitRadioMetadataPreservesIdentity — **1 PASS/0 skip**, compile core PASS, run-k4kfmg_u exit0/110.386s, cleanup чистый. UI 4 PASS не повторялись, UI production не менялся. Точная команда/HEAD/evidence: [F27-CHECK.md](F27-CHECK.md).

По решению арбитра в TASK.md backup размера/угла (PLR-026) назначен FERVOTV-38 wave5, сквозной radio (PLR-027) — FERVOTV-39 wave5 после объединения FERVOTV-28. A0 не объявляются исправленными; их закрытие и evidence проверит финализатор перед приёмкой фазы. docs/spec/15-player.md явно связывает частичные PLR-026/027 с F38/F39; статус P3 не повышен. В HUMAN.md отражено решение, прежние запросы scope/host-слота закрыты. Передача только In Review, не тестирование. Ниже сохранена история предыдущих решений и запусков.

---

# FERVOTV-27: REWORK — исправлен конфликт type/tvg-type, два A0 требуют решения арбитра

Оба radio-атрибута проверяются независимо; дополнен M3uParserTest.explicitRadioMetadataPreservesIdentity без изменения приоритета M3uEntry.type и ключей Channel. Новый bounded runner run-eqgiv_1j: exit124/30.048s на host-lock до Gradle, 0 тестов, новый compile/test BLOCKED; cleanup чистый, повторов нет. Предыдущие PASS ниже не относятся к этой правке.

Backup настроек и radio→DB→PlayItem→UI не исправлены: необходимые файлы вне текущего ownership и часть прямо запрещена TASK.md в W4. Конфликт требований REWORK/TASK и конкретные следующие действия переданы арбитру в HUMAN.md; архитектурный BLOCK остаётся. Команда/evidence/границы: [F27-CHECK.md](F27-CHECK.md). Передача In Review, не тестирование. W3/API25 не повторялись.

---

# FERVOTV-27: corner settings / явные radio metadata; host PASS

Разрешённая часть реализована; backup и radio→DB→PlayItem→UI требуют расширения scope (HUMAN.md). По новому назначению арбитра: CornerPlayerUiTest — 4 PASS/0 skip (run-dfomhq8_, exit0/297.825s), отдельно новый M3uParserTest.explicitRadioMetadataPreservesIdentity — 1 PASS/0 skip (run-v4lhcxqp, exit0/80.481s); compile core/app-tv PASS. Оба cleanup чистые. Предыдущий lock-timeout сохранён как история в F27-CHECK.md. Команды, файлы и границы результата: [F27-CHECK.md](F27-CHECK.md). Полная приёмка не заявлена; передача в In Review. История эпики ниже сохранена.

Уточнение арбитра W4: из HUMAN.md удалён только унаследованный пункт о `PlayerSettingsUiTest.displayAndAudioOutputControlsKeepSafeDefaults`. Этот UI-остаток открыт у FERVOTV-22 и назначен агенту эпики; evidence и статус — [F22-W3-CHECK.md](F22-W3-CHECK.md). Он не блокер FERVOTV-27 и не объявлен PASS. API25 уже 1 PASS/0 skip; здесь не повторялся. Собственные пункты FERVOTV-27 сохранены.

---

# FERVOTV-28

Реализация завершена в scope задачи; host-приёмка BLOCKED.

## Поведение
- Конец текущей EPG-передачи поступает из существующего Repository.airing для играющего канала.
- Неизвестная, будущая или уже закончившаяся передача не позволяет включить таймер. Проверка повторяется при выборе.
- Дедлайн фиксируется по EPG в момент включения и отсчитывается монотонными часами; последующие изменения EPG его не переносят.
- Новая передача не перевключает таймер. Смена канала отменяет таймер передачи; обычный таймер минут продолжает действовать между каналами.
- Выбор минут, конца VOD или выключения заменяет текущий режим. Пересоздание движка сохраняет таймер. close/release снимают callbacks.
- Конец VOD/эпизода по-прежнему одноразово подавляет auto-next. При смене элемента этот режим сбрасывается.
- В меню канала и каталога добавлен ручной внешний плеер. Для сериала выбирается continueEpisode; позиция берётся только у выбранного эпизода.
- Ручной пункт не меняет раздельные настройки LIVE/фильмов/сериалов и не закрывает внутреннюю сессию: отмена системного выбора не теряет её.
- ACTION_VIEW остаётся общим путём. DRM с license URL или scheme блокируется также в helper, включая вызовы из настроек. Ошибки handler/security возвращают false и показывают существующий Toast.
- Для content URI выдаётся только read grant через flags и ClipData основного видео; внешние субтитры не передаются. LIVE не получает позицию; для VOD поддержка позиции честно обозначена как зависимая от внешнего плеера.
- Новые ресурсы — values/player_actions.xml и values-en/player_actions.xml; существующие strings.xml не менялись.

## Проверки
Обязательная команда (дедлайн 720s, один worker, общий host lock):

```sh
bash tools/run-scoped-check.sh --kind host --deadline 720 --filter 'PlayerSessionTest.programmeTimer*|sleep*|closingTheSession*|reconfigureKeepsVod*;ExternalPlayerTest' -- bash /tmp/fervotv28-check.sh :core:compileDebugKotlin :app-tv:compileDebugKotlin :core:testDebugUnitTest --tests 'app.iptvplayer.core.player.PlayerSessionTest.programmeTimer*' --tests 'app.iptvplayer.core.player.PlayerSessionTest.sleep*' --tests 'app.iptvplayer.core.player.PlayerSessionTest.closingTheSession*' --tests 'app.iptvplayer.core.player.PlayerSessionTest.reconfigureKeepsVod*' :app-tv:testDebugUnitTest --tests 'app.iptvplayer.ExternalPlayerTest'
```

/tmp/fervotv28-check.sh: Gradle --offline --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain; JAVA_HOME=/home/divarion_d/.local/share/jdk-17, ANDROID_HOME=/home/divarion_d/Android/Sdk. Gradle cache скопирован в .gradle/user-home; JAVA_TOOL_OPTIONS направляет user.home в .gradle/java-home. Init /tmp/fervo-robolectric-offline.init.gradle использует готовые SDK в основном checkout build/robolectric-sdk. Лимиты heap не менялись.

- HEAD перед проверкой: `3901370ff3d9d94381b604830a45de185f2a0f7b`.
- Exit code: 124; elapsed: 30.063s.
- Занят общий host-lock: команда Gradle НЕ стартовала (output.log пуст). Это не таймаут компиляции и не падение тестов.
- JUnit фактически выполнено: 0; JUnit skip: 0. Все запланированные проверки (9 core, 5 app) BLOCKED до запуска.
- Evidence: `.gradle/scoped-check/run-pxaf5iup/result.json`, `output.log`.
- Cleanup: live_descendants=[], cleanup_errors=[]; exit получен, собственных Gradle/test процессов нет.
- Повтора после lock timeout не было, согласно ограничениям задачи. Финальные правки после попытки также не компилировались.
- git diff --check: PASS.
- Phone touch, phone forced-TV, physical TV: НЕ ПРОВЕРЯЛИСЬ. ADB, ожидание реальных таймеров, полный suite, release gate, FFmpeg и эмуляторы пропущены по TASK.md.

## Остаток
Арбитру: после освобождения общего lock выполнить указанную ограниченную компиляцию и фильтры. Пункт записан в HUMAN.md. Реальные внешние приложения могут игнорировать position extra; standby TV не реализован и не обещается.

---

Унаследованный контекст эпики (сохранён без изменений):

# FERVOTV-22: W3 — оба назначенных остатка F25 подтверждены

Новое назначение на HEAD `3901370ff3d9d94381b604830a45de185f2a0f7b`: после read-only копирования штатного cache в самостоятельный локальный cache эпики ровно PlayerSettingsUiTest.displayAndAudioOutputControlsKeepSafeDefaults — 1 PASS/0 skip, новый JUnit. Runner run-1gujnsmd exit0/175.129s, live_descendants=[],cleanup_errors=[]. Предыдущий точный DisplayPolicyTest engine-case `[25]` на HEAD18c9bdc — 1 PASS/0 skip — не повторялся. Ранее UI не стартовал из-за отсутствовавшего concurrent-futures-1.1.0.jar; эта причина и UI-остаток закрыты новым результатом. HUMAN закрыт по evidence. Фаза, весь класс, hardware и tunneling не объявляются принятыми; W4 не трогалась. Команды, cache repair, JUnit, evidence и PLR-023/014: [F22-W3-CHECK.md](F22-W3-CHECK.md). Исторические результаты ниже сохранены.

---

# FERVOTV-25: назначенный арбитром комплект после A0

Новое явное назначение пользователя после lock-timeout, не автоматический retry прежней нагрузки. HEAD проверок d7f7c7fc892ac35c9e78d4368a07ba5c75c97438 + diff переноса backup regression в SettingsFileTest. Production A0 уже исправлен в HEAD; SettingsPersistenceTest оставлен только для preference persistence. Два новых метода SettingsFileTest используют существующие save/restore/rezip, проверяют реальный backup/Repository round-trip, defaults старого backup и границы паузы. Остальной backup не менялся. P2 reattach снят архитектурным ревью, гипотетическая правка не вносилась.

Tunneling остаётся выключенным по умолчанию; это допустимая граница FERVOTV-25, НЕ полный tunneling PASS. Безопасный capability/conflict/text/fallback pipeline назначен отдельно: FERVOTV-37, after-FERVOTV-22. Hardware acceptance — FERVOTV-32 manual, здесь не запускается. Spec docs/spec/15-player.md сохраняет частичный статус; roadmap оставлен финализатору.
Конкретные ограничения: закреплённая Media3 1.5.1, [DefaultAudioSink](https://github.com/androidx/media/blob/1.5.1/libraries/exoplayer/src/main/java/androidx/media3/exoplayer/audio/DefaultAudioSink.java), Javadoc/writeBuffer/enableTunnelingV21 требуют неизменной длительности и немедленного выхода AudioProcessors. Локальный AudioDelayProcessor.queueInput добавляет/удаляет PCM; speed !=1 несовместим. Для DSP/PCM, audio runtime offset и ExternalSubtitleRenderer отсутствует проверенный общий tunneled clock/capability/fallback контракт. Эти ограничения не обходятся скрытым выключением пользовательских настроек. Остаток назначен в [FERVOTV-37](https://github.com/Divarion-D/FervoTV/issues/37).

Для каждого выбранного запуска /tmp/f25-assigned-run.sh выполняет foreground flock -w600 /tmp/fervotv-p0p3-host.lock true, записывает exit/elapsed, отпускает preflight; штатный runner самостоятельно берёт lock. Каждый runner deadline720. Wrapper /tmp/fervotv25-check.sh прежний: writable env/cache, JDK17, offline Robolectric init, --offline --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain, heap Gradle1g/core256m, fork1. Чужие lock/PID не снимались.

Первый прогон f25-core: preflight exit0/57с; runner .gradle/scoped-check/run-gur5ph9m exit0/352.868с. Compile core/app-tv Kotlin выполнены, не UP-TO-DATE. JUnit: SettingsFileTest2, PlayerSessionTest2, SettingsPersistenceTest1 — ровно5 PASS/0 failures/0 errors/0 skip. Точные filters: SettingsFileTest.displayAndAudioOutputRoundTrip, .displayAndAudioOutputLegacyDefaultsAndPauseBounds; PlayerSessionTest.reconfigureKeepsVodPositionPauseAndSessionControls, .reconfigureKeepsPlayingAndBothOffsetsForOutputPolicy; SettingsPersistenceTest.displayAndAudioOutputDefaultsAndPersistence. Команда/HEAD/deadline — result.json, лог output.log, снимки TEST-*.xml и junit-summary.json в runner evidence. Cleanup live_descendants=[],cleanup_errors=[].

DisplayPolicyTest: preflight exit0/413с; runner .gradle/scoped-check/run-ms2fwlqf exit1/55.219с, 8 tests/6 PASS/2 failures/0 errors/0 skip. TEST-app.iptvplayer.core.player.DisplayPolicyTest.xml сохранён в evidence. Обе ошибки engineReceivesStereoAndBoundedPauseHonorsUserPauseAndDetach (API25/34) воспроизведены: fixture заменял supportedModes на ID1/2, удаляя активный ID0. При создании DefaultTrackSelector Media3 читает display.mode и падает Unable to locate mode0 ещё до проверяемого поведения. Минимальная правка только fixture сохраняет текущий display.mode в advertised modes, production-код не менялся. Повторяется только этот изменённый метод; остальные6 PASS не повторяются. Cleanup первого display runner: live_descendants=[],cleanup_errors=[].

Исправленный engine-метод: preflight exit0/78с; runner .gradle/scoped-check/run-393726si exit0/103.843с, JUnit ровно1 PASS/0 failures/0 errors/0 skip — только основной SDK34. Exact method filter не выбирает Robolectric case с суффиксом [25]; это замечено по XML, утверждение «2 PASS» исправлено. Evidence: output.log/result.json, снимок TEST-*.xml/junit-summary.json. Cleanup live_descendants=[],cleanup_errors=[]. Для API25 назначен только точный case engineReceivesStereoAndBoundedPauseHonorsUserPauseAndDetach[25], без повторения SDK34.

HUMAN: удалены только решённые запросы назначения отдельного tunneling и комплекта host-проверок. Ограничения tunneling и ссылка FERVOTV-37 сохранены выше и в spec. Новые фактические блокеры, если возникнут в оставшихся проверках, будут записаны отдельно.

UI-проверка BLOCKED: preflight exit0/209с, затем .gradle/scoped-check/run-v281tovr exit124/30.046с на ожидании lock. Output.log пуст, Gradle не запускался, JUnit/skip отсутствуют, фактически0 тестов; cleanup live_descendants=[],cleanup_errors=[]. После неполучения lock весь комплект остановлен согласно назначению, без циклов/повтора/повышения heap. Запланированный точный API25 case не запускался после этой остановки. Новое открытое HUMAN содержит только API25 и UI; разрешение назначения уже не запрашивается повторно, требуется последовательный слот выполнения этих остатков.

Итог проверки: compile core/app-tv PASS; core 5/5 PASS; первый DisplayPolicyTest6 PASS/2 fixture FAIL; после минимальной правки fixture engine-case API34 ровно1/1 PASS. API25 на исправленной fixture и UI остаются НЕ ПОДТВЕРЖДЕНЫ. Это НЕ единый финальный8/8 или полный host PASS. Исходные FAIL сохранены, hardware/tunneling не повышены до PASS.

Все четыре runner завершены: run-gur5ph9m, run-ms2fwlqf, run-393726si, run-v281tovr; в каждом result.json live_descendants=[],cleanup_errors=[]. Все preflight завершены, foreground flock отпущены. Своих фоновых процессов, Gradle/test JVM/серверов/ffmpeg/instrumentation не осталось. Точные команды/фильтры/HEAD/elapsed/exit — в result.json каждого runner, JUnit snapshots сохранены до перезаписи следующих тестовых результатов. Сводка: .gradle/scoped-check/f25-assigned/summary.json, логи preflight там же. Копии env/launcher: fervotv25-check.sh и f25-assigned-run.sh в том же evidence.

Передача результата: commit/push → In Review, не тестирование. Изменены только разрешённые тесты (перенос backup regression и исправление display fixture), отчёт/HUMAN и затронутые PLR spec; production A0 уже в d7f7c7f, новых production-правок в этом назначении нет. Полный suite, неизменённые ExoRecoveryTest/DecoderPolicyTest, FFmpeg/fixtures/ADB/device/TV не запускаются.

---

# FERVOTV-25: доработка AI-ревью

База ветки: epic/FERVOTV-22, 7442026f1e0ea1579552b4ec912743668a2e2174. До доработки HEAD 69dff5c5c2b683337fc06cdd7a4ff52675d6861d, рабочее дерево чистое. TASK/REWORK, git log и diff ветки от базы прочитаны.

A0 исправлен в коде: SettingsFile.kt записывает и читает playerDisplayMode/playerDisplayPauseMs/playerStereo, отсутствующие поля используют defaults, пауза при импорте ограничена 0–2000 мс. Формат архива совместим: поля необязательные, FORMAT_VERSION не менялся. Явный запрос пользователя устранить A0 распространяет доработку на SettingsFile.kt; остальные production-файлы в этом ходе не менялись.

В разрешённый SettingsPersistenceTest добавлен метод displayAndAudioOutputBackupRestoresSettingsAndReadsLegacyDefaults: реальные writeBackup/readBackup, восстановление в Repository и его повторное создание, старый архив без новых полей, отрицательная/слишком большая пауза. Существующие readSettings/settingsJson и callers writeBackup/readBackup просмотрены, исправление в общей точке сериализации.

P2 обычного ревью уже снят архитектурным ревью и не требует изменения: PlayerSession.setVideoEnabled(true) повторно вызывает engine.setVideoView(view), который вызывает attachDisplay; это проверено чтением текущего пути, НЕ runtime PASS.

Проверки BLOCKED на HEAD 69dff5c5c2b683337fc06cdd7a4ff52675d6861d + diff A0:
- Readiness flock -n и flock -w55: exit1, Gradle не запускался. Затем preflight flock -w300 /tmp/fervotv-p0p3-host.lock true: exit0,157.926с; evidence .gradle/scoped-check/f25-rework/preflight.json. Это не резервирование слота.
- Единственный новый bounded runner: deadline720, filter SettingsPersistenceTest.displayAndAudioOutput*,PlayerSessionTest.reconfigureKeeps*. Команда:
```
tools/run-scoped-check.sh --kind host --deadline 720 --filter 'SettingsPersistenceTest.displayAndAudioOutput*,PlayerSessionTest.reconfigureKeeps*' -- /tmp/fervotv25-check.sh :core:testDebugUnitTest --tests app.iptvplayer.core.SettingsPersistenceTest.displayAndAudioOutputDefaultsAndPersistence --tests app.iptvplayer.core.SettingsPersistenceTest.displayAndAudioOutputBackupRestoresSettingsAndReadsLegacyDefaults --tests app.iptvplayer.core.player.PlayerSessionTest.reconfigureKeepsVodPositionPauseAndSessionControls --tests app.iptvplayer.core.player.PlayerSessionTest.reconfigureKeepsPlayingAndBothOffsetsForOutputPolicy :app-tv:compileDebugKotlin
```
- Exit124/30.101с: другой процесс захватил host-lock после preflight, Gradle не запущен. Фактическое количество тестов0, JUnit/skip отсутствуют; компиляция НЕ ПОДТВЕРЖДЕНА. Evidence .gradle/scoped-check/run-8a693o7e/{output.log,result.json}, output.log пуст.
- Cleanup live_descendants=[],cleanup_errors=[]. Preflight и runner завершены, фоновой нагрузки/серверов/ffmpeg/instrumentation нет. После timeout никаких повторов/следующих тестов не было; выделение слота и непроверенные фильтры перечислены в HUMAN.md.
- DisplayPolicyTest и UI-метод не запускались после timeout. Полный suite, ADB/device/physical TV не запускались по scope. Tunneling остаётся явно выключенным и не объявлен реализованным.

Передача: commit/push в feature/FERVOTV-25 → In Review, не тестирование. История предыдущих задач и первой реализации сохранена ниже.

---

# FERVOTV-25

База: 7442026f1e0ea1579552b4ec912743668a2e2174, feature/FERVOTV-25.

Реализация:
- DisplayPolicy получает только supportedModes окна (API >=23), хранит размеры/Hz вместо нестабильного mode ID; неподдерживаемый выбор не применяется. API21/22 и отсутствие альтернатив не предлагают переключение.
- Запрос через preferredDisplayModeId, без global settings. Auto ничего не форсирует. Detach/stop/release/radio восстанавливают прежний preferred mode и не перезаписывают более нового владельца.
- Пауза 0–2000 мс только при изменении запроса режима. Отложенное возобновление отменяется пользовательской паузой/stop/release; detach снимает временную паузу. Выбор явного режима имеет приоритет над seamless AFR hint.
- Auto/Stereo: существующий track selector получает предпочтение <=2 каналов; downmix не обещается, ошибки не скрываются. Настройки доставлены Settings → PlaybackConfig → ExoEngine; PlayerSession.reconfigure сохраняет audio offset, subtitle offset, позицию, paused/play и decoder preference. Проверены все source callers изменённого контракта; необязательный Window сохраняет старых callers.
- UI в существующей player-группе, RU/EN. Tunneling явно выключен, фиктивного переключателя нет; конкретный остаток в HUMAN.md. Это НЕ PASS tunneling.

Область: Model/Repository, Playback/ExoEngine/DisplayPolicy, MainActivity/SettingsScreen, RU/EN display_policy.xml и целевые host-тесты. PlayerTools/PlaybackLog и файлы соседних задач не изменены.

Проверки (BLOCKED):
Команда: tools/run-scoped-check.sh --kind host --deadline 720 --filter app.iptvplayer.core.player.DisplayPolicyTest -- /tmp/fervotv25-check.sh :core:testDebugUnitTest --tests app.iptvplayer.core.player.DisplayPolicyTest :app-tv:compileDebugKotlin
/tmp/fervotv25-check.sh задаёт writable GRADLE_USER_HOME/JAVA user.home, JDK17, Android SDK, --offline --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain и существующий Robolectric offline init-script. Heap не повышался.
Head запуска: 7442026f1e0ea1579552b4ec912743668a2e2174.
Exit 124, 30.107 с: host-lock занят, до запуска Gradle. Фактически выполнено 0 тестов, skip runner-ом не зарегистрирован (JUnit отсутствует). Лог пуст, result.json фиксирует итог.
Evidence: .gradle/scoped-check/run-e0jttuh1/output.log и result.json.
Cleanup: live_descendants=[], cleanup_errors=[]. Подготовительное копирование Gradle cache завершилось exit 0. Собственных фоновых процессов не осталось.
После lock timeout проверки не повторялись, следующие не запускались согласно TASK.md. Нужные фильтры перечислены в HUMAN.md; неизменённые ExoRecoveryTest/DecoderPolicyTest не запускались: fallback и capability policy не менялись, tunneling не реализован.

Host: компиляция и тесты НЕ ПОДТВЕРЖДЕНЫ. Phone touch / forced-TV / physical TV: не запускались по scope. Реальная смена режимов и HDMI/ARC/codec efficiency остаются manual gate FERVOTV-32; host-тесты не заменяют аппаратную приёмку.


---

# FERVOTV-36: сверка назначения арбитра с выполненным rework

Назначение после исходного `run-5mau46bb` уже исполнено единственным новым compile/host прогоном `run-2niiezrn`, описанным ниже. Сохранённый JUnit повторно прочитан: ровно два назначенных метода, 2 PASS / 0 failures / 0 errors / 0 skipped. Runner exit0, elapsed531.416s, deadline720, cleanup чистый. В этом ходе новые Gradle/test нагрузки не запускались.

Исправления и проверенный рабочий diff из предыдущего хода сохранены коммитом `e8e6f8fff83544ae23fee0a2b6229b6707e76047` (push выполнен); после него product/test изменений нет. Поле HEAD в runner metadata содержит исходный `2da154c`, поскольку проверка выполнена до коммита исправлений; это не прогон старой реализации. Рабочее дерево перед текущей документальной сверкой чистое. Последний подтверждённый статус: In Review, ответ `issue to-review FERVOTV-36` exit0. HUMAN уже пуст: решённый запрос отдельного назначения удалён в e8e6f8f.

PLR-009/011: host fake-engine проверки подтверждают UI runtime offset и сохранение состояния. Изменение spec не требуется: требования, формат субтитров и контракт runtime API не менялись; исправлены выполнение IO и локализация. Полная аппаратная приёмка этих ID не объявляется: живой SRT/WebVTT +/-/reset сценарий остаётся FERVOTV-29. Roadmap оставлен финализатору. Новый diff этого хода — только REPORT.md.

---

# FERVOTV-36: исправления обоих ревью — PASS

Прочитаны REWORK/TASK, docs/TESTING.md, git log и полный product/test diff `epic/FERVOTV-22...HEAD`. База `7442026f1e0ea1579552b4ec912743668a2e2174`; HEAD перед исправлениями `2da154c6a0673089c5566dd8815c06fdd555a68c`, исходное рабочее дерево чистое. Проверен текущий product/test diff поверх этого HEAD, затем меняются только отчёт/HUMAN.

- P2 / A1 (ContentProvider): новое чтение displayName вынесено из композиции в LaunchedEffect → withContext(Dispatchers.IO). Состояние имени привязано к context/subtitleUrl, отмена эффекта не позволяет вернуть имя предыдущего файла. Не менялись SAF-обработчик и runtime API.
- A1 (локализация): английские строки перенесены в `values/subtitle_offset.xml`, русский перевод — в `values-ru/subtitle_offset.xml`. Избыточный `values-en/subtitle_offset.xml` удалён: EN и прочие языки получают английский fallback по правилу проекта. Этот дополнительный путь RU прямо требуется REWORK.
- Два существующих runtimeOffsetPreserves* теста дополнены ожиданием асинхронного имени и проверкой, что query провайдера выполнен вне main Looper. Сохранены проверки −/+/reset, наблюдаемого состояния, имени/переоткрытия, paused/позиции, отсутствия повторного addSubtitle/play/seek/transport.

## Единственный compile/host прогон в этом назначении

Preflight `flock -n /tmp/fervotv-p0p3-host.lock true` показал занятость. Затем `flock -w 600 /tmp/fervotv-p0p3-host.lock true` завершился exit0 и отпустил lock; штатный runner получил его сам. Это ожидание до запуска, без повторения нагрузки. Предыдущий timeout до Gradle относится к прошлому ходу и сохранён ниже.

```bash
env JAVA_HOME=/home/divarion_d/.local/share/jdk-17 ANDROID_HOME=/home/divarion_d/Android/Sdk GRADLE_USER_HOME="$PWD/.gradle/user-home" JAVA_TOOL_OPTIONS="-Duser.home=$PWD/.gradle/java-home" tools/run-scoped-check.sh --kind host --deadline 720 --filter 'app.iptvplayer.SubtitlePickerUiTest.runtimeOffsetPreserves*' -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain :app-tv:compileDebugKotlin :app-tv:testDebugUnitTest --tests 'app.iptvplayer.SubtitlePickerUiTest.runtimeOffsetPreserves*' > .gradle/f36-rework-host.log 2>&1
```

**PASS:** compileDebugKotlin, compileDebugUnitTestKotlin; ровно **2 tests / 2 PASS / 0 failures / 0 errors / 0 skipped**. RuntimeOffsetPreservesPausedAndReopensWithObservedState и runtimeOffsetPreservesPlayingAndReopensWithObservedState. Runner exit0, elapsed531.416s, deadline720. Gradle1g, worker1/fork1, core heap256m, app host heap512m, no-daemon/Kotlin in-process; исходные лимиты не повышались.

Отдельная проверка ресурсов PASS: XML parse, четыре ключа/ссылки PlayerTools, совпадение format placeholders EN/RU, английский default и русский values-ru. Полного suite и принятых SAF-методов не было: их product-путь не менялся, в fake-провайдер добавлено только наблюдение потока.

Evidence: `.gradle/scoped-check/run-2niiezrn/{result.json,output.log,TEST-app.iptvplayer.SubtitlePickerUiTest.xml}`, `.gradle/f36-rework-host.log`, `.gradle/f36-rework-lock.log`. Оригинальный JUnit: `app-tv/build/test-results/testDebugUnitTest/TEST-app.iptvplayer.SubtitlePickerUiTest.xml`. Runner завершён, exit получен, **live_descendants=[] / cleanup_errors=[]**, своих фоновых процессов нет.

HUMAN очищен: оставшийся compile/host пункт закрыт этим прогоном. Все замечания REWORK обработаны; новых владельческих решений не требуется. Пропущены полный suite/release, core regression, ADB/device/TV, эмуляторы, FFmpeg и живой файловый менеджер по TASK. Host PASS не равен аппаратной приёмке; живой SRT/WebVTT сценарий остаётся FERVOTV-29. Новых уроков для LESSONS-NEW нет.

---

# FERVOTV-36: UI runtime subtitle offset

База / проверяемый HEAD: `7442026f1e0ea1579552b4ec912743668a2e2174`, ветка `feature/FERVOTV-36`; проверки относятся к рабочему diff поверх этого HEAD. Исходное дерево было чистым. Прочитаны EPIC, LESSONS, TASK, REQUIREMENTS, docs/TESTING.md и отчёт принятой W2 из commit ba3f3e5.

## Изменения

- PlayerTools наблюдает PlayerSession.currentItem. Для выбранного внешнего файла в меню «Ещё» доступно окно смещения с названием файла, актуальным значением, −500/+500 мс, сбросом и закрытием.
- Все изменения смещения вызывают только PlayerSession.setSubtitleOffset. Повторного addSubtitle, play, seek, pause/resume нет. Смещение не хранится в локальном UI state; смена subtitleUrl закрывает окно.
- Добавлены четыре согласованные RU/EN строки в subtitle_offset.xml. Core, SubtitleOverlay, MainActivity, SettingsScreen и обработчик SAF не менялись; принятые SAF-тесты не повторялись.
- В SubtitlePickerUiTest добавлены два метода runtimeOffsetPreservesPlayingAndReopensWithObservedState / runtimeOffsetPreservesPausedAndReopensWithObservedState: −/+/reset, внешнее обновление runtime, имя файла, повторное открытие, команды engine, сохранение paused/позиции и отсутствие повторного прикрепления/перезапуска. Это host fake-engine сценарии, не аппаратная приёмка.

## Проверки

PASS: XML parse, совпадение четырёх RU/EN ключей, ссылок из PlayerTools и форматных аргументов `%1$+d` (локальный Python ElementTree/assert check).

Назначенный compile/host запуск в фоне через bounded runner, deadline720, общий host-lock, Gradle1g, worker1/fork1, no-daemon/in-process:
```bash
env JAVA_HOME=/home/divarion_d/.local/share/jdk-17 ANDROID_HOME=/home/divarion_d/Android/Sdk GRADLE_USER_HOME="$PWD/.gradle/user-home" JAVA_TOOL_OPTIONS="-Duser.home=$PWD/.gradle/java-home" tools/run-scoped-check.sh --kind host --deadline 720 --filter 'app.iptvplayer.SubtitlePickerUiTest.runtimeOffsetPreserves*' -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain :app-tv:compileDebugKotlin :app-tv:testDebugUnitTest --tests 'app.iptvplayer.SubtitlePickerUiTest.runtimeOffsetPreserves*' > .gradle/f36-host.log 2>&1
```

BLOCKED до запуска Gradle: общий host-lock был занят, runner завершил ожидание через 30.033s, exit124. В output.log нет строки `+ ./gradlew`. Kotlin compile и оба теста **не выполнены**; выполнено 0 tests, 0 PASS/0 FAIL, JUnit отсутствует; это не результат skip от JUnit. После timeout повторов и новых нагрузок не было. Чужие процессы/lock не трогались. Готовый cache скопирован полностью до запуска в локальный writable GRADLE_USER_HOME; исходный cache не изменён.

Evidence: `.gradle/scoped-check/run-5mau46bb/result.json`, `output.log`, `.gradle/f36-host.log`. Cleanup подтверждён runner: `live_descendants=[]`, `cleanup_errors=[]`; runner exit получен, своих фоновых Gradle/test процессов нет. Оставшаяся проверка передана в HUMAN.md.

Пропущены полный suite/release, core regression, ADB/device/TV/эмуляторы/FFmpeg/файловый менеджер по TASK. Живой SRT/WebVTT сценарий — FERVOTV-29. Риск: компиляция Kotlin и два новых host-теста пока не подтверждены из-за host-lock. Новых уроков сверх существующего LESSONS о lock-timeout нет.

---

# FERVOTV-26: A2 исправлен, UI host 3/3 PASS

Экспортная coroutine в PlayerTools явно использует Dispatchers.Main.immediate: запись остаётся на IO, Toast показывается на UI. Host harness обрабатывает Main Looper при ожидании ShadowToast. **LogExportUiTest 3 PASS/0 skip**, exit0/93.760s, runner `run-zr_f7bjk`; проверены выбранный файл без секретов, успех/отказ/тихая отмена и сохранение playback. A2/P2 закрыто по host evidence; HUMAN по Toast очищен. P0/A0 core7/7 из `run-f5sw4egh` остаётся действующим: logger/core не менялись и не перезапускались.

Проверка: HEAD `274446a584fe2af1fa82d0129da8310c1484ea7a` + финальный diff PlayerTools/LogExportUiTest. Команды, JUnit, промежуточный harness FAIL и cleanup: [F26-CHECK.md](F26-CHECK.md). Собственных живых потомков нет. Spec PLR-025 синхронизирована; hardware/реальный DocumentsProvider/live last-crash/verbose не объявлены принятыми, roadmap оставлен финализатору.

---

# FERVOTV-26: результат назначенной проверки

HEAD `2630923d1d2542910857dd5d1115b653a88cc9f7`: P0/A0 JSON-маскирование подтверждено новым **PlaybackLogTest 7 PASS/0 skip** (exit0,47.499s). P2/A2 остаётся **FAIL**: на актуальном HEAD все3 LogExportUiTest выполнены,1 PASS/2 FAIL/0 skip (exit1,135.258s); оба FAIL — Toast без Looper в PlayerTools.kt:97 после IO. Успешное сохранение и сообщение об отказе не приняты. Прежний HUMAN об ожидании lock решён: preflight exit0/109.629s; вместо него записан новый конкретный дефект.

Команды, JUnit snapshots, runner evidence, cleanup и границы приёмки: [F26-CHECK.md](F26-CHECK.md). Оба runner завершены, live_descendants=[], cleanup_errors=[]. Spec PLR-025 обновлена; roadmap оставлен финализатору. Это назначенная проверка фиксированного HEAD; production/test код в этом ходе не менялся, UI повторно не запускался. Подробности остающегося дефекта — HUMAN.md.

---

# FERVOTV-35: разрешённый арбитром host-прогон — PASS

Проверен HEAD 8a5872e8e88c243535b9598993869e29fce2bdd4 (исправление A0 уже в нём). Production и тесты в этом ходе не менялись. Новое явное назначение арбитра разрешило один прогон после A0; это не автоматический retry прежних timeout.

## Результат и замечания ревью

- :core:compileDebugKotlin PASS (UP-TO-DATE для этого HEAD), :core:compileDebugUnitTestKotlin PASS.
- Ровно 7 tests / 7 PASS / 0 failures / 0 errors / 0 skipped: 6 методов SubtitleOffsetTest и один PlayerSessionTest.externalSubtitleCommandsAndStateSurviveReopenAndClearOnMediaChange.
- P1 / A0 закрыт по host evidence: srtDelayedCueCannotHoldPlaybackPastMediaEnd и webvttDelayedCueCannotHoldPlaybackPastMediaEnd PASS. Renderer завершает выдачу на границе фильма несмотря на поздний cue и последующую смену offset; seek назад и обновление duration проверены этими же методами.
- P2 / A2 закрыт: фактически скомпилированы fixtures и проверена выдача cue SRT/WebVTT при положительном/отрицательном offset и reset, включая паузу. Проверены отсутствие команд перезапуска, сохранение media/позиции/paused и наблюдаемое состояние PlayerSession.

## Команда, время и evidence

Foreground preflight: `flock -w 600 /tmp/fervotv-p0p3-host.lock true`, exit 0, elapsed 0.00s. Preflight завершился и отпустил lock; штатный runner затем взял его сам. Чужие lock/PID не снимались.

Один штатный host-прогон, deadline720, worker1/fork1, no-daemon, Kotlin in-process, Gradle heap1g/core tests256m; прежние env/init/cache:
```bash
GRADLE_USER_HOME="$PWD/.gradle/user-home" JAVA_TOOL_OPTIONS="-Duser.home=$PWD/.gradle/java-home" JAVA_HOME=/home/divarion_d/.local/share/jdk-17 ANDROID_HOME=/home/divarion_d/Android/Sdk tools/run-scoped-check.sh --kind host --deadline 720 --filter 'SubtitleOffsetTest.*,PlayerSessionTest.externalSubtitleCommandsAndStateSurviveReopenAndClearOnMediaChange' -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain -I /tmp/fervo-robolectric-offline.init.gradle :core:compileDebugKotlin :core:testDebugUnitTest --tests 'app.iptvplayer.core.player.SubtitleOffsetTest.*' --tests 'app.iptvplayer.core.player.PlayerSessionTest.externalSubtitleCommandsAndStateSurviveReopenAndClearOnMediaChange'
```

Runner exit 0, elapsed 111.328s. Evidence: `.gradle/scoped-check/run-n23b13yr/`: output.log, result.json (HEAD/command/filter/deadline/exit/elapsed/cleanup), preflight.log, junit-summary.json, TEST-app.iptvplayer.core.player.SubtitleOffsetTest.xml и TEST-app.iptvplayer.core.player.PlayerSessionTest.xml. Оригиналы JUnit: core/build/test-results/testDebugUnitTest/; HTML: core/build/reports/tests/testDebugUnitTest/index.html. Внешний лог: .gradle/subtitle-authorized-check.log.

Полная owned cleanup штатным subreaper runner завершена: live_descendants=[], cleanup_errors=[]. Single-use Gradle daemon и test JVM завершены; своих незавершённых потомков нет. Нагрузку запускали ровно один раз в этом назначении; retry, рост heap, фоновых нагрузок после завершения не было.

## Статус, spec IDs и остаток

HUMAN: удалён только решённый пункт о выделении отдельного разрешённого хода проверки; других пунктов в файле не было. Замечания REWORK.md сохранены как исходный отзыв; их фактическое закрытие обосновано выше. Изменены только HUMAN.md и REPORT.md. Маршрут передачи: commit/push → issue to-review FERVOTV-35 (In Review), не тестирование.

PLR-009/011: подтверждена только core-часть FERVOTV-35. Отдельный API runtime offset и состояние файла/offset готовы для FERVOTV-36 (UI); живой сценарий cue остаётся FERVOTV-29. Полная приёмка PLR-009/011 не объявляется. Spec менять не требуется: критерии и согласованное разделение core/UI/device не изменились (см. F24-CHECK.md); runtime и regression evidence теперь приведены здесь. Общий roadmap оставлен финализатору.

Пропущены полный suite, app-tv, device/ADB/TV, эмуляторы, FFmpeg и сетевые media-fixtures по назначению. Host PASS не означает phone/TV acceptance. Whole-file SRT/WebVTT scope и ограничения SingleSampleMediaSource остаются прежними. Исторические BLOCKED/FAIL результаты ниже сохранены и не относятся к текущему PASS.

---

# FERVOTV-35: исправление замечаний P1 / A0 и состояние P2 / A2

База ветки: epic/FERVOTV-22, merge-base aa4ecfcb982d49c415729e2a870f77c3e8c3897d. HEAD до rework: dbe7bee8f7657fbe72f17c7e5e54599c6bef61b0 + текущий diff.

P1 / A0: ExternalSubtitleRenderer ограничивает isEnded и выдачу cue концом текущего финального медиапериода. Длительность берётся из актуального Media3 Timeline по periodUid, в периодных координатах (renderer position минус stream offset). Поздний cue и изменение offset после конца фильма не удерживают renderer и не возвращают текст. Seek использует новую позицию, смена stream/disable сбрасывает periodUid; обновление timeline учитывается при следующей проверке. Неизвестная длительность остаётся без искусственного лимита, как в исходном механизме; streaming/multi-period sidecars не входят в поддержанный whole-file scope.

Дополнительно исправлено чтение format из BaseRenderer: getter formatHolder очищает holder при каждом обращении, поэтому один holder сохраняется до readSource и используется для чтения результата. Это необходимо для реального SRT/WebVTT parser path.

Добавлены два регрессионных метода SubtitleOffsetTest: SRT и WebVTT с cue до 20s при фильме 5s и положительном offset; clear/isEnded на границе фильма, запрет возобновления cue последующими offset-командами, seek назад и обновление длительности до 8s. Исправлены fixtures под Media3 1.5.1: обязательный TextOutput.onCues и существующий конструктор SinglePeriodTimeline. Playback API/UI/decoder policy не менялись.

P2 / A2: снято требование ручного освобождения lock; runtime-проверка остаётся BLOCKED. Не объявлять её PASS.

Разрешённая команда обоих запусков (один worker/fork, Gradle 1g, core tests 256m, deadline 720s):
```bash
GRADLE_USER_HOME="$PWD/.gradle/user-home" JAVA_TOOL_OPTIONS="-Duser.home=$PWD/.gradle/java-home" JAVA_HOME=/home/divarion_d/.local/share/jdk-17 ANDROID_HOME=/home/divarion_d/Android/Sdk tools/run-scoped-check.sh --kind host --deadline 720 --filter 'SubtitleOffsetTest.*,PlayerSessionTest.externalSubtitleCommandsAndStateSurviveReopenAndClearOnMediaChange' -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain -I /tmp/fervo-robolectric-offline.init.gradle :core:compileDebugKotlin :core:testDebugUnitTest --tests 'app.iptvplayer.core.player.SubtitleOffsetTest.*' --tests 'app.iptvplayer.core.player.PlayerSessionTest.externalSubtitleCommandsAndStateSurviveReopenAndClearOnMediaChange'
```

- run-jsyl85os: exit 1, elapsed 232.638s. :core:compileDebugKotlin PASS для итогового production diff. :core:compileDebugUnitTestKotlin FAILED на fixtures (SinglePeriodTimeline/TextOutput), после этого fixtures исправлены. Тесты не стартовали: PASS=0/FAIL=0/skip=0, 7 выбранных методов не выполнены.
- run-queisqy8: запуск после исправления fixtures, exit 124, elapsed 30.071s. Общий host-lock занят, Gradle не стартовал; output.log пуст. PASS=0/FAIL=0/skip=0, 7 выбранных методов не выполнены. Компиляция исправленных fixtures и runtime cue не подтверждены.
- Evidence: .gradle/scoped-check/run-jsyl85os/{output.log,result.json}, .gradle/scoped-check/run-queisqy8/{output.log,result.json}; внешние логи .gradle/subtitle-rework-check.log и .gradle/subtitle-rework-fixtures-check.log.
- Оба runner завершились: live_descendants=[], cleanup_errors=[]. Своих Gradle/test/Kotlin процессов не оставлено. Повторов после timeout не было. Текущий остаток записан в HUMAN.md для следующего хода арбитра; останавливать чужие процессы не требуется.

Пропущены полный suite, release gate, FFmpeg rebuild, ADB/device/TV, эмуляторы и сетевые media-fixtures по TASK.md. Host compile PASS не подтверждает runtime/phone/TV acceptance. Исторические результаты ниже сохранены.

---

FERVOTV-35

Исходный HEAD: aa4ecfcb982d49c415729e2a870f77c3e8c3897d

Изменения:
- PlaybackEngine/PlayerSession.setSubtitleOffset(ms): + задерживает cue, - показывает раньше, 0 сбрасывает; offset-команда не вызывает setMediaItem/prepare/play/seek.
- PlayerSession.currentItem наблюдает URI/MIME/offset, сохраняет их при повторном открытии того же элемента, очищает при смене media/close. Новые поля URI в журналы/идентификаторы renderer не добавлены.
- ExoEngine использует отдельный текстовый renderer Media3 только для помеченных внешних SRT/WebVTT. Полный sidecar загружается SingleSampleMediaSource, штатные парсеры Media3 дают cue. Renderer сохраняет шкалу для повторного выбора cue при любом знаке offset, обновляет выход и в паузе. Встроенные/прочие форматы остаются на штатном TextRenderer.
- Прикрепление файла по-прежнему может переподготовить media, но сохраняет playWhenReady и позицию. Изменение offset отправляет только PlayerMessage.
- Добавлены SubtitleOffsetTest (4 метода: реальный BaseRenderer.readSource → SRT/WebVTT parser → TextOutput, оба знака/reset/пауза/конец/seek/сброс, изоляция форматов, отсутствие команд перезапуска) и один метод PlayerSessionTest на команду/наблюдаемое состояние.

Ограничения: один полный внешний текстовый файл в памяти; стоимость памяти пропорциональна файлу. SingleSampleMediaSource deprecated в Media3 1.5.1: при его удалении потребуется перенос загрузки целого sidecar. Многопериодные/streaming/встроенные субтитры не входят в новый механизм. Телефон/TV не проверялись.

Проверки:
Команда (из корня worktree):
GRADLE_USER_HOME="$PWD/.gradle/user-home" JAVA_TOOL_OPTIONS="-Duser.home=$PWD/.gradle/java-home" JAVA_HOME=/home/divarion_d/.local/share/jdk-17 ANDROID_HOME=/home/divarion_d/Android/Sdk tools/run-scoped-check.sh --kind host --deadline 720 --filter 'SubtitleOffsetTest.*,PlayerSessionTest.externalSubtitleCommandsAndStateSurviveReopenAndClearOnMediaChange' -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain -I /tmp/fervo-robolectric-offline.init.gradle :core:compileDebugKotlin :core:testDebugUnitTest --tests 'app.iptvplayer.core.player.SubtitleOffsetTest.*' --tests 'app.iptvplayer.core.player.PlayerSessionTest.externalSubtitleCommandsAndStateSurviveReopenAndClearOnMediaChange'

Результат: BLOCKED; exit 124, elapsed 30.053 s; общий host-lock не получен, Gradle не стартовал. PASS=0, FAIL=0, JUnit skip=0; все 5 выбранных методов не запущены. Компиляция и фактическая выдача cue тестами НЕ подтверждены. Без автоматического повтора по TASK.md.
Evidence: .gradle/scoped-check/run-h74vlo80/result.json и output.log (пустой, запуск команды не начался), .gradle/subtitle-check.log.
Cleanup: live_descendants=[], cleanup_errors=[]; runner завершился, своих Gradle/test/Kotlin процессов не запускали и не оставили. Копирование writable Gradle cache завершилось.
Блокер передан в HUMAN.md. Полные тесты, ADB, device/TV, FFmpeg rebuild, release gate не запускались.

---

# FERVOTV-23: P2 / A2 — ссылки после миграции

Действующие ссылки на перенесённые tracked-документы исправлены в F20-CHECK, F20-PHONE-CHECK, REPORT и PLAN. У исторических записей о переносе в F21-CHECK/PLAN добавлен текущий путь архива без изменения прежнего пути, SHA256 или факта выполненного действия. Архивы HUMAN, JSONL evidence, команды и цитаты прежних ревью сохранены без правок. Старые ссылки в этих цитатах описывают прежнюю структуру, а не текущий маршрут чтения.

Проверки этого хода: поиск действующих ссылок через rg, наличие и tracked-статус всех новых целей, git diff --check, просмотр staged diff (только документы). Gradle/compile/host/device/fixtures не запускались. Auto/Stereo/tunneling не расширялись; остаток назначен FERVOTV-25 W3. Предыдущие результаты ниже остаются историческими.

---

# FERVOTV-23: исправление замечаний P2 / A2 о передаче оставшихся действий

Все три пункта из удалённого конвейером файла перенесены в постоянный раздел ниже; ссылки FERVOTV-23 обновлены. Это исправление документации: production и тесты не менялись, Gradle/ADB не запускались согласно «Пропустить → тесты неизменённой функции». Последний host-результат остаётся 8 PASS / 0 skip с compile core, evidence приведены далее. Аппаратная приёмка остаётся открытой.

## Оставшиеся действия FERVOTV-23

- Расширить file ownership следующей задачи на `core/src/main/java/app/iptvplayer/core/player/Playback.kt` и `app-tv/src/main/java/app/iptvplayer/MainActivity.kt`: текущий PlaybackConfig не содержит audio-output/tunneling policy, а менять эти файлы FERVOTV-23 запрещено. Нужна передача явного выбора Auto/Stereo из settings в engine; сейчас действует безопасная автоматическая policy без нового переключателя.
- Отдельно согласовать tunneling API и его конфликт с PCM AudioProcessors, runtime offset, speed и DSP; сейчас tunneling оставлен выключенным. Media3 умеет capability gating, но переключатель без общего контракта и однократного runtime fallback был бы фиктивным.
- На manual gate проверить реальные HDMI/ARC/Bluetooth маршруты, passthrough и задержки на TV/ресивере. Host-тесты этого не подтверждают; устройство/DRM обходы не добавлены. Если нет поддерживаемой стереодорожки, автоматического downmix нет: сохраняется ошибка вывода.

---

# FERVOTV-23: исправление AI-ревью A1

A1 исправлен: Media3 supportsFormat использует внутренний static query и не вызывает переопределённый getDecoderInfos. PolicyVideoRenderer теперь передаёт один format-aware policySelector в оба пути. Фильтр применяется также к альтернативным MIME и secure/tunneling queries без изменения их флагов. canReuseCodec guard сохранён.

Production: ExoEngine.kt использует PolicyVideoRenderer из DecoderPolicy.kt. DecoderPolicyTest проверяет реальные renderer capabilities и init candidates на software HD/UHD/unknown и mixed hardware/software fixtures, а также secure query. В fixtures hardware CodecCapabilities не заданы: проверяется наличие аппаратного кандидата/флаг hardware acceleration, а не реальная поддержка UHD устройством. Обычное ревью не содержало других кодовых замечаний.

## Разрешённые проверки — PASS

HEAD при прогонах: 8c002ac9ed13228248673ad66ad9771284c517c2 + текущий rework diff (после проверок production и тесты не менялись).

Каждый запуск: `tools/run-scoped-check.sh --kind host --deadline 720 --filter FILTER -- /tmp/fervotv23-check.sh TASKS --tests FILTER`.
Обёртка:
```
export GRADLE_USER_HOME="$PWD/.gradle/user-home"
export JAVA_TOOL_OPTIONS="-Duser.home=$PWD/.gradle/java-home"
export JAVA_HOME=/home/divarion_d/.local/share/jdk-17
export ANDROID_HOME=/home/divarion_d/Android/Sdk
./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain -I /tmp/fervo-robolectric-offline.init.gradle "$@"
```
Init-script оставляет Robolectric offline с dependency.dir=/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER/build/robolectric-sdk. Gradle dependencies разрешены из штатных repositories. Heap Gradle 1g, core tests 256m, один fork; общий host-lock.

| Фильтр | Gradle tasks | Тесты / skip | exit | elapsed | evidence |
| --- | --- | --- | --- | --- | --- |
| app.iptvplayer.core.player.DecoderPolicyTest | :core:compileDebugKotlin :core:testDebugUnitTest | 6 / 0 | 0 | 67.867s | .gradle/scoped-check/run-v3v7_1xu/ |
| app.iptvplayer.core.player.ExoRecoveryTest.hardwareDecoderInitFailureRetriesSoftwareOnlyOnce | :core:testDebugUnitTest | 1 / 0 | 0 | 28.147s | .gradle/scoped-check/run-f9xoi_89/ |
| app.iptvplayer.core.SettingsPersistenceTest.playerNetworkAndQualitySettingsSurviveRepositoryRecreation | :core:testDebugUnitTest | 1 / 0 | 0 | 31.955s | .gradle/scoped-check/run-6a78bkqh/ |

Итого 8 PASS / 0 fail / 0 skip, core Kotlin compiled. В каждой evidence-папке output.log, result.json и сохранённый TEST-*.xml. На всех исходах live_descendants=[], cleanup_errors=[]; все runner завершены. Собственных Gradle/test/instrumentation/серверов не осталось.

Первый rework-запуск run-77bmdmma: core compile PASS, затем offline dependency resolution FAILED до тестов, exit1/81.995s/0tests; недостающие штатные AAR загружены при следующем запуске без --offline. Это не timeout/OOM; лимиты памяти не менялись. Прежний lock timeout предыдущего хода остаётся в историческом отчёте ниже, текущий host blocker снят; подтверждённые результаты приведены выше.

Остатки прежнего scope перечислены в разделе «Оставшиеся действия FERVOTV-23» этого отчёта: явный выбор Auto/Stereo и tunneling требуют контракта в файлах вне ownership. Phone touch/forced-TV, physical TV, HDMI/ARC/Bluetooth/passthrough/реальные задержки: NOT VERIFIED, device-прогоны пропущены по TASK. Full suite, release gate, FFmpeg rebuild, реальные DRM серверы не запускались.

---

# FERVOTV-23

Реализован core scope, host acceptance BLOCKED.

Изменения:
- ExoEngine.kt: capability-based video codec filtering, HD-only software, запрет software UHD при adaptive codec reuse; аппаратный и secure выбор остаётся Media3.
- PCM при DSP/усилении/offset; по умолчанию auto-surround через native DefaultAudioSink capabilities. Runtime переход на PCM сохраняет текущий media item/позицию, playWhenReady, speed/mute и offset. PCM остаётся до следующего play, чтобы не переключать вывод туда-сюда.
- Media3 получает allowInvalidateSelectionsOnRendererCapabilitiesChange для смены capabilities маршрута.
- FFmpeg decoder-init retry только один раз, только для ошибочного hardware audio renderer, при наличии FFmpeg с FORMAT_HANDLED, без DRM и принудительного play(). Retry-флаг сбрасывается только на новом play, не на READY/retry.
- При AUDIO_TRACK_INIT/WRITE_FAILED один возврат на существующую supported mono/stereo track с PCM. Нет такой дорожки — штатная ошибка; фиктивного downmix и обхода DRM нет.
- DecoderPolicy.kt, DecoderPolicyTest.kt: fixtures HD/UHD/unknown dimensions, PCM/DSP/default, output retry/DRM и host сценарий сохранения VOD позиции/паузы/speed/offset при PCM reprepare.
- ExoRecoveryTest.hardwareDecoderInitFailureRetriesSoftwareOnlyOnce: guards отсутствующего FFmpeg и DRM.

Остаток перечислен в разделе «Оставшиеся действия FERVOTV-23» этого отчёта: общий PlaybackConfig в Playback.kt и MainActivity вне file ownership; явный выбор Auto/Stereo из settings и tunneling не подключены. Model/Repository/persistence не менялись. Tunneling выключен, нового switch нет. Другие video extensions здесь не добавляются (используется MediaCodecVideoRenderer); FFmpeg audio mode сохраняется.

## Проверки

Исходный HEAD: 40005b523492de3a7efff6ada33711e79247cf9c.
Команда:
`tools/run-scoped-check.sh --kind host --deadline 720 --filter app.iptvplayer.core.player.DecoderPolicyTest -- /tmp/fervotv23-check.sh :core:compileDebugKotlin :core:testDebugUnitTest --tests app.iptvplayer.core.player.DecoderPolicyTest`

Обёртка /tmp/fervotv23-check.sh:
```
export GRADLE_USER_HOME="$PWD/.gradle/user-home"
export JAVA_TOOL_OPTIONS="-Duser.home=$PWD/.gradle/java-home"
export ANDROID_HOME=/home/divarion_d/Android/Sdk
./gradlew --offline --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain -I /tmp/fervo-robolectric-offline.init.gradle "$@"
```
Init-script задаёт robolectric.offline=true и robolectric.dependency.dir=/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER/build/robolectric-sdk.

Результат: exit 124, elapsed 30.015s, host-lock timeout ДО запуска Gradle. 0 tests executed, JUnit skip count недоступен (runner не стартовал). Compile также НЕ выполнен. Повтор не запускался согласно TASK.md; последующие проверки остановлены. Оставшиеся обязательные отдельные фильтры:
- app.iptvplayer.core.player.ExoRecoveryTest.hardwareDecoderInitFailureRetriesSoftwareOnlyOnce
- app.iptvplayer.core.SettingsPersistenceTest.playerNetworkAndQualitySettingsSurviveRepositoryRecreation

Evidence: `.gradle/scoped-check/run-ot7a2cu9/result.json`, `output.log` (пустой — команда не стартовала), `/tmp/fervotv23-policy.log`. Cleanup: live_descendants=[], cleanup_errors=[]; runner завершён exit 124. Копирование собственного Gradle cache также завершено exit 0. Работающих собственных тестов/Gradle/серверов/instrumentation нет.

Host: BLOCKED. Phone touch/forced-TV: NOT RUN (пропущены по TASK). Physical TV, HDMI/ARC/passthrough/реальные задержки: NOT VERIFIED. FFmpeg AAR, release gate, full suite, ADB и реальные DRM серверы не запускались. Реализация не выдаётся за принятую или скомпилированную.

---

## FERVOTV-17: назначенный per-frame/phase/sampling probe выполнен

Внесена только opt-in диагностика `catalogDiagnostics=true` в CatalogPerformanceUiTest: каждый callback и все перечисленные стадии/timestamps, оба clock-domain, Trace-фазы/потоки listener/timed(), private sampling16MiB/1000мкс на first-screen/deep-page с finally. Обычный режим без sampling. Все прежние кадры, guards,100мс/200мс и assertions сохранены. Production не менялся.

Scoped instrumentation APK: run-drqr6u4j PASS,exit0/46.693с,deadline720с,1worker/in-process/heap1g; target production APK SHA256 неизменен, не пересобирался. Единственный small/phone run-12b4ybie: device/Awake/прежний serial-lock,deadline300с,Perfetto; exit1/27.257с,1 FAIL/0skip. Итог5/6>100мс,max4698.339758мс,dropped0. Search16.136923/12.478154мс. Получены6/6 per-frame записей и20 фазовых событий; aggregates точно восстановлены из raw. Sampling остановлен,2,330,850байт,overflow=false. После FAIL все повторные/большие/forced-TV запуски остановлены.

**Сопоставлен конкретный кадр №2:** intended_vsync19282412046237ns, фаза first_screen_ms. UNKNOWN_DELAY4354.765373мс из TOTAL4698.339758мс. Импорт закончился на JUnit tid4857/is_main=false за5.762765474с до этого intended-vsync. Вся очередь находится в Compose–Espresso idler;4050.894мс пересекаются с measureAndLayout. Sampling даёт вызов ComposeIdlingResource → MainTestClock.advanceTimeByFrame → TestMonotonicFrameClock.performFrame → measureAndLayoutForTest → LazyGrid/text. В очереди нет sampled main SQLite frames. Это доказывает механизм диагностической задержки — тестовый clock вызывает реальную UI-работу перед обработкой vsync; не аппаратную причину и не blocking import на main. Влияние самого sampling существенно, поэтому4698мс не выдаются за измеренное ухудшение прежних824/913мс или за основание принять/отменить FAIL.

Полная привязка часов/vsync/стека, все6 кадров, ограничения Perfetto (один negative timestamp и4.75MiB ring overwrite) в [F17-FRAME-ANALYSIS.md](F17-FRAME-ANALYSIS.md). Все10 нужных phase spans, рассматриваемая очередь и независимые ART/per-frame данные присутствуют; полная startup/system история не считается полной. Следующее исправление performance-драйвера/production требует отдельного назначения; никаких исправлений production/clock или новых запусков здесь нет. A1 остаётся непринятым.

Evidence `.gradle/f17-frame-stages/`, результаты `.gradle/scoped-check/run-drqr6u4j/` и `run-12b4ybie/`: live_descendants=[],cleanup_errors=[]. Owned cleanup проверена отдельно: private sample/input/DB/sidecars и каталог удалены после сбора, override восстановлен побайтно, .uitest и собственный Perfetto остановлены, remote trace удалён, Asleep восстановлен. Сохранены исходные dirty записи предыдущего разбора. A2/A3/fixture tests/full suite/production APK, accept-wave/final-review/merge/deploy не повторялись; PAT не затронут. Подготовлена публикация commit/push epic и issue to-review по прямому назначению владельца; In Review не означает принятую производительность.

---

## FERVOTV-17: единственная диагностика кадров — A1 остаётся FAIL

По новому назначению выполнен ровно один small/phone на неизменённых APK daef150 под прежним serial-lock/device/Awake/deadline300с, с внешней Perfetto. Принятые A2/A3/compile/APK и fixture tests не повторялись. run-x6xcy4om exit1/14.980с,1 FAIL/0skip; снова3/6 кадров>100мс,max913.271786мс,dropped0,post-import3. Live/VOD search15.084385/12.916мс. Пороги100/200 не менялись, прогрева/исключения кадров нет, следующие ступени/forced-TV остановлены.

Трасса показывает CPU-работу main: Recomposer459.096мс (из них214.649мс в573 VerifyClass), layout351.871мс внутри Compose–Espresso idler512.946мс, последующий layout372.419мс. Idler содержит реальную UI-работу и не считается чистым overhead. Единственное найденное main SQLite lock-ожидание11.519мс не объясняет эти сотни миллисекунд. По коду blocking import вызывается из JUnit worker; аппаратная причина не доказана. Корневой изменяемый вызов и точная привязка каждого FrameMetrics кадра к фазам не установлены: отсутствуют per-frame timestamps/стадии;3 отрицательных timestamp отброшены Trace Processor, gfxinfo после завершения не нашёл процесс. Исправление по предположению не вносилось; FAIL824мс не принят и не переписан.

Подробные факты, ограничения, ссылки на SQL/trace и узкий следующий probe в [F17-FRAME-ANALYSIS.md](F17-FRAME-ANALYSIS.md). Следующий шаг после отдельного назначения — тот же small с фазовыми Trace-метками, всеми per-frame FrameMetrics и private Java/Kotlin sampling на first-screen/deep-page, без изменения границ/assertions/порогов. Нового разрешения на этот запуск здесь нет, текущий единственный диагностический run использован.

Evidence `.gradle/f17-frame-diagnostic/` и `.gradle/scoped-check/run-x6xcy4om/`. Owned cleanup проверена: .uitest процессов нет, input/DB/sidecars удалены, override восстановлен побайтно, JSON/trace собраны, private каталог и remote trace удалены, собственный Perfetto PID завершён, экран Asleep. Runner live_descendants=[],cleanup_errors=[]. Product/test/build sources и SHA256 обоих APK не изменились. PAT/accept-wave/final-review/merge/deploy не затронуты; commit/push и повторная смена статуса задачи не выполнялись.

---

## FERVOTV-17: доработка подготовлена к In Review

Новое прямое назначение владельца: перечитать TASK/LESSONS и дифф эпики от общей базы198db43, выполнить только целевые проверки, commit/push epic и `issue to-review`. Базовый HEAD `fcb18582a63846b807b4cc91891638f24882b88c` плюс текущий патч; проверенные SHA256 исходников в `.gradle/f17-finish/source-final.json`. Исходные dirty записи сохранены в `.gradle/f17-finish/baseline.patch`. Удалённый конвейером HUMAN.md не восстановлен; удаление не означает PASS A1 или подтверждение PAT.

- **A2 подтверждено host-тестом:** compileDebugKotlin и единственный новый `BackgroundStatusUiTest.settingsHeaderAndFocusedLastRowStayAboveStatusAndKeepFocus` PASS1/1,0skip; run-53kz_z69 exit0/218.235с, deadline720с, cleanup чистый. После этой проверки MainActivity и BackgroundStatusUiTest не менялись. Проверяется настоящий SettingsScreen внутри общего production-контейнера; подробности исправления ниже.
- **A3 выполнено:** VOD-005/012/013 и backlog отражают сетку/список, сохранение сезона и reorder; предел2000 и неподтверждённая physical-TV acceptance сохранены.
- **A1 host закрыт:** scoped compile финального CatalogPerformance и оба .uitest APK PASS, run-tfz1hz47 exit0/419.658с. Последующая сборка с исправленным test manifest PASS, run-qi5173nv exit0/285.292с. Оба deadline720с,1worker/in-process/heap1g, cleanup чистый; fixture tests не повторялись. Ранняя ошибка локального signing init-script run-_j0usrki exit1/35.738с сохранена: storeFile нужно задавать в plugins.withId внутри beforeProject, а не projectsEvaluated. Использован существующий debug-keystore, release signing не менялся.
- **A1 device НЕ принят:** small/phone на TECNO CH6i/API33 после включения дисплея завершился FAIL по исходному критерию кадров100мс: 3/6 кадров медленнее100мс, max824.015527мс, post-import3, dropped0. Импорт564.983385мс, live search14.938154мс, VOD search12.639384мс, first page16.168мс, first screen1235.080077мс, deep page459.372мс. Размеры input26598/DB776624байт. run-b8aogvd4 exit1/12.836с, deadline300с, тест1 FAIL/0skip, runner cleanup чистый. Это фактический отказ критерия; причина медленных кадров не установлена. Medium/large/XMLTV и phone-forced-tv после отказа не запускались, пороги/прогрев/heap не менялись.

Первый phone small (run-t8sh93m2, exit1/8.674с) упал до measure(): ComponentActivity отсутствовала в uiTest manifest, поскольку initWith(debug) не наследует debugImplementation. Добавлена одна строка uiTestImplementation уже используемого ui-test-manifest; release и тестовая логика не менялись. Это исправление build configuration, не новая библиотека. В локальном ADB adapter также исправлена уборка при отсутствии JSON после раннего отказа; исходный cleanup_errors=["1"] не переписан, отдельная recovery под serial-lock восстановила private override и удалила свой input/DB.

Повтор после manifest fix (run-4eq3d18f, exit1/22.361с) выполнил импорт/поиск, но не получил Compose hierarchies/кадров. Read-only dumpsys power подтвердил mWakefulness=Asleep при showing=false keyguard. Последний small повторён только после KEYCODE_WAKEUP под serial-lock; это запуск на видимом экране, не ослабление метрик. Metrics и ошибки всех запусков сохранены. Общий runner не изменён: локальный `.gradle/f17-finish/catalog-adb.py` передаёт input/catalogRunId и делает уборку внутри его serial-lock; deadline/TERM-KILL20 и проверки instrumentation остаются штатными. Малый input сгенерирован один раз (run-covxcpmf exit0/0.179с), старые fixture tests не повторялись.

Полная scoped уборка подтверждена `.gradle/f17-finish/cleanup.json`: собственных test-процессов нет, input/benchmark DB и sidecars удалены, override восстановлен побайтно, metrics собраны локально и private каталог удалён; исходное состояние дисплея Asleep восстановлено. Серверов/reverse mappings не создавалось; пользовательские release/debug данные не затронуты. Первый cleanup error остаётся историей, итоговая recovery/уборка проверена отдельно.

Evidence: `.gradle/scoped-check/run-{53kz_z69,_j0usrki,tfz1hz47,t8sh93m2,qi5173nv,4eq3d18f,b8aogvd4}/{result.json,output.log}`; JUnit нового host-метода, исходные/итоговые SHA256, baseline.patch, validation.json, input.json, cleanup.json, device-command.txt и три phone-small каталога в `.gradle/f17-finish/`. Serial хранится только в приватных локальных логах. Точная host-команда в `.gradle/f17-status-rework/command.sh`; scoped source init ограничен CatalogPerformance/UiFixtures/UiTestPackage, временный signing init в `.gradle/f17-finish/`. Ни ключи, ни локальные адаптеры/keystore в commit не включаются.

Остаток A1 — разбор медленных кадров до нового назначения device-замеров. PAT остаётся неподтверждённым в F31-CHECK.md; секреты не читались/не менялись. Physical TV, полный suite, release gate, accept-wave, финальное ревью и merge/deploy не запускались. Отправка в In Review по прямому назначению владельца не означает принятую производительность или готовность к merge. Ниже сохранена история предыдущих ходов.

---

## FERVOTV-17: интеграционная доработка A2/A3 после финального вердикта

Прямое назначение арбитра: worktree F31 удалён, исправление выполняется в существующей эпике. HEAD `fcb18582a63846b807b4cc91891638f24882b88c` с незакоммиченными изменениями; исходные dirty F21-CHECK/HUMAN/PLAN, включая записи финального ревью, сохранены до правок в `.gradle/f17-status-rework/baseline.patch`. Старое host-назначение F21 исчерпано; A1/PAT не закрывались.

**A2 реализовано, выполнение проверки BLOCKED.** Изучены callers BackgroundStatus и реальная композиция MainActivity: settingsOpen содержит SettingsScreen и PhoneNav на телефоне; Live/Library/SectionFrame имеют свои шапки и нижнюю навигацию. Простой перенос overlay вниз перекрывал бы нижний фокус. Вместо него BackgroundStatusFrame выделяет измеренное место под содержимым экрана в Column; footer учитывает нижние/горизонтальные safeDrawing insets, а экран потребляет нижний inset, чтобы не резервировать его повторно. Когда статуса нет, экран получает прежнюю полную высоту. Статус не получает focus/click handlers. Условия показа, счётчик, итог/ошибка, сеть и расписания не менялись.

Добавлен ровно один метод `BackgroundStatusUiTest.settingsHeaderAndFocusedLastRowStayAboveStatusAndKeepFocus`. Он использует настоящий SettingsScreen внутри того же production-контейнера: открывает группу плеера, фокусирует последнюю прокрученную строку и переключает normal→offline→Running→normal. Проверяет границы всего экрана относительно статуса, видимую шапку/Back и нижнюю строку, сохранение фокуса, возврат полной высоты и отсутствие вызовов изменения настроек. Это совместная композиция экрана и плашки, а не изолированный индикатор; UiModeManager восстанавливается в finally. Новый метод не исполнялся и не скомпилирован; аппаратная приёмка из него не следует.

**A3 выполнено.** VOD-005/012/013 в `docs/spec/14-vod-series.md` и соответствующие строки `docs/P0_P3_BACKLOG.md` описывают реализованные сетку/список эпизодов, локальное сохранение вида/сезона, возврат к сезону просмотренного эпизода, перемещение категорий/подборок/элементов с сохранением и отменой. Ограничение черновика элементов2000 и отказ целиком без усечения явно сохранены. Отдельный экран управления, загрузки/TMDB и physical-TV acceptance не объявлены выполненными.

Подготовлена одна bounded проверка изменённого Kotlin, без полного suite и без повторения F21/fixtures:

```sh
JAVA_HOME=/home/divarion_d/.local/share/jdk-17 ANDROID_HOME=/home/divarion_d/Android/Sdk GRADLE_USER_HOME="$PWD/.gradle/user-home" ANDROID_USER_HOME="$PWD/.gradle/android-user-home" JAVA_TOOL_OPTIONS="-Duser.home=$PWD/.gradle/java-home" tools/run-scoped-check.sh --kind host --deadline 720 --filter 'app.iptvplayer.BackgroundStatusUiTest.settingsHeaderAndFocusedLastRowStayAboveStatusAndKeepFocus' -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain :app-tv:compileDebugKotlin :app-tv:testDebugUnitTest --tests app.iptvplayer.BackgroundStatusUiTest.settingsHeaderAndFocusedLastRowStayAboveStatusAndKeepFocus
```

Preflight30.11.2026 13:41UTC: `flock -n /tmp/fervotv-p0p3-host.lock true` exit1, stdout/stderr пусты. По назначению при занятом lock runner/Gradle не запускались:0 runner invocations,0 выполненных тестов, компиляция BLOCKED; runner exit/elapsed/JUnit/skip неприменимы. Новых рабочих процессов нет, cleanup нагрузки не требовался; чужие процессы не тронуты. Слепого ожидания/повторов, изменения heap/порогов и ADB нет.

Evidence: `.gradle/f17-status-rework/{baseline.patch,head.txt,command.sh,preflight.json,result.json,source-before.json,source-after.json}`. Итоговые SHA256 подготовленных файлов сохранены отдельно в `source-final.json`. `git diff --check` PASS; это проверка патча, не Kotlin compile/test PASS. A2 требует назначенного свободного host-окна для единственного нового метода; A1 compile CatalogPerformance и phone-замеры остаются открытыми отдельно. PAT/секреты, accept-wave/final-review/merge/deploy не затронуты; commit/push не выполнялись.

---

## FERVOTV-20: телефонная проверка — актуальный итог

Телефон TECNO CH6i/API33: последние применимые ячейки **28/28 PASS,0 FAIL,0 skip** (14 новых методов × phone/phone-forced-tv). Неизменённые принятые ветки не повторялись. История51 запуска:33PASS/18FAIL, с точными головами/командами/elapsed/exit/evidence в `.task-conveyor/task/F20-PHONE-CHECK.md` и `.task-conveyor/task/F20-PHONE-RESULTS.jsonl`. Финальный compile+оба APK PASS на2e56f16, run-_ke2281c,exit0/53.355s. Все собственные процессы/серверы/reverse очищены; `.gradle/f20-cleanup.json` это подтверждает. Пользовательские APK/backup/настройки не менялись. Активных новых блокеров F20 нет; HUMAN был удалён конвейером до начала и это удаление фиксируется без восстановления старых поручений. Архив HUMAN и централизованное поручение PAT/F31 не менялись.

Внешний системный picker, перенос между установками и physical TV не проверены. URI import подтверждает настоящий экран/reader/Replace с синтетическим FileProvider URI и подставленным внешним OpenDocument result. Ниже сохранена история предыдущих ходов, не текущие блокеры.

## FERVOTV-20: REWORK-2 — актуальный результат

P2/A2: ожидание URI import дополнено settings/source/passwordMissing, чтобы не завершаться после одной DB-транзакции. Один compile BLOCKED до Gradle: host-lock, run-a13yw1or, exit124/30.055s,0 tests, cleanup чистый; финальный diff не скомпилирован. ADB пуст, device-проверки не запускались. Прежний compile PASS остаётся результатом REWORK-1. Команда, SHA256 и остатки: .task-conveyor/task/F20-CHECK.md; текущие поручения — HUMAN.md. Архив HUMAN и PAT не менялись.

## FERVOTV-20: REWORK — актуальный результат

Два A1 исправлены в HomeResumeUiTest: TV Back отменяет auto-next и закрывает плеер после скрытия панели. A2 URI реализован новым SettingsUiTest через реальный экран и существующий FileProvider + intercepted OpenDocument result; внешний picker/межустановочный перенос не проверены. P2/A2 compile PASS: run-s7vwv2xj, exit0,183.596s,0 tests, cleanup чистый, финальный Kotlin diff скомпилирован. ADB пуст; phone touch/forced-TV BLOCKED. HUMAN оставляет только назначение phone-приёмки; архив старых задач/PAT не менялся. Полные команды, SHA256 исходников и границы: .task-conveyor/task/F20-CHECK.md.

Ниже — сохранённая история предыдущих ходов, не новые результаты.

## FERVOTV-20: текущий результат

Уточнение арбитра: активные пункты F20 отделены в HUMAN.md; унаследованный HUMAN из базы 5728f076 сохранён побайтно в HUMAN-ARCHIVE.md (SHA256 34ad49a6c69c96125970ebad6f7cf9afc747d1c080399289559f82fa3530fc07). Архив не назначает старые проверки F20 и не подтверждает новый PASS. PAT остаётся централизованным открытым поручением F31; настройки/секреты и human-done не затронуты. Новых сборок/ADB/тестов не выполнялось.

13 device-методов подготовлены; compile BLOCKED на host-lock (exit124,30.035s,0 tests, cleanup чистый), ADB пуст. Phone touch/forced-TV не приняты. Подробности и команды: `.task-conveyor/task/F20-CHECK.md`.

# FERVOTV-21: результат

Текущий третий REWORK P2/A2: first_screen_ms заканчивается сразу после видимой первой строки; меню/название передачи и ожидание кадров проверяются отдельно после таймера. Новая compile BLOCKED: host-окно передано F20, обратного назначения нет; новых процессов/проверок нет. Прежние3/3 fixture PASS и compile PASS относятся к предыдущей версии и не подтверждают новый HEAD. Требуется только scoped compile после F20; device-очередь F20 → F21 сохранена. Подробности в конце F21-CHECK.md и HUMAN.md.

Host-окно F21 передано: run-hqj28zn3 уже завершился exit0/168.5с, потомков/ошибок cleanup нет, flock F21 освобождён штатным выходом runner. Новых host-нагрузок F21 не начинать; следующее окно — один compileUiTestAndroidTestKotlin финального HEAD F20. Device-очередь F20 → F21 не меняется. Факт и evidence сохранены в HUMAN.md/F21-CHECK.md; чужие процессы не трогались.

Очередь телефона уточнена арбитром: SDK devices пуст; подключение ведётся через F20 без дублирующего запроса от F21. Serial-lock F20 → F21, F21 ждёт явной передачи свободного телефона. Host уже PASS3/3 + scoped compile, код не менялся и проверки не повторялись; phone/forced-TV BLOCKED. Текущая передача в HUMAN.md, подробности в конце F21-CHECK.md.

Текущий второй REWORK P2/A1: XMLTV открывает guide=true и требует видимое название импортированной передачи Show N (forced-TV GuideDetails, phone long-press ячейки canvas→меню передачи), название сохраняется в JSON. Fixtures3/3 PASS; compile нового класса+helpers PASS exit0/168.5с (run-hqj28zn3); cleanup чистый. Предварительный run-tjz8gm_x выполнил тесты, затем остановился до Gradle без JAVA_HOME; только compiler запущен с JDK из Makefile, тесты не повторялись. Host-блокер снят. Device не назначен: phone touch/forced-TV BLOCKED, physical TV не проверялся. Команды/evidence — в конце F21-CHECK.md; прежние результаты ниже исторические.

REWORK P2/A1: исправлены XMLTV post-import экран/кадры и штатный unpacked(). После XMLTV показывается LiveScreen без preview; PASS требует видимой строки и post_import_screen_frames>0. Новый scoped run-8gskb3aq: BLOCKED на host-lock до Python/Gradle, exit124/30.056с,0 tests/0 skip, compile не запущена, cleanup чистый. Повторов нет; phone touch/forced-TV по-прежнему BLOCKED без явного serial. Подробности и команда в конце F21-CHECK.md. Это текущий результат; предыдущие записи ниже — история.

Уточнение арбитра: исторический HUMAN из базы5728f07 сохранён побайтно в [F21-INHERITED-HUMAN.md](F21-INHERITED-HUMAN.md); текущий HUMAN содержит только host/device блокеры F21. Поручение PAT остаётся открытым в F31. Старые проверки не назначались повторно и не являются новым PASS. Код и результаты проверок не менялись.

Подробный текущий отчёт: [F21-CHECK.md](F21-CHECK.md). Реализованы streaming fixtures и bounded device-сценарий; host run-441recgi остановился на lock до запуска тестов (exit124/30.053с, 0 tests, cleanup чистый). Компиляция не запускалась после timeout; ANDROID_SERIAL не задан, phone/forced-TV BLOCKED. Production и физический TV не проверялись. Открытые действия арбитру в начале HUMAN.md.

---

Сохранённый отчёт из базы (не результат FERVOTV-21):

# FERVOTV-19

Реализация: строка справки в каждой из 10 существующих групп, прокручиваемый штатный AlertDialog, RU/EN ресурсы; смысл, варианты, рекомендуемые значения из Settings(). Видимый фокус текста и кнопки, начальный фокус и возврат на строку справки. Ни одного вызова onChange или действий загрузки/сброса из справки.

Файлы: SettingsScreen.kt, новый SettingHelp.kt, values/settings_help.xml, values-en/settings_help.xml, новый SettingHelpUiTest.kt; PLAN.md и метаданные задачи.

## Ограниченная проверка

Head до изменений: 198db439cf7fa65bff4d932e5d81848e42a1a92d.

Команда (из корня worktree):
```bash
JAVA_HOME=/home/divarion_d/.local/share/jdk-17 ANDROID_HOME=/home/divarion_d/Android/Sdk GRADLE_USER_HOME=/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER-RECOVERY/legacy-live-20261129T131439Z/gradle-user-home tools/run-scoped-check.sh --deadline 720 --filter app.iptvplayer.SettingHelpUiTest -- ./gradlew --offline --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain -I /tmp/fervotv-legacy-limits.init.gradle :app-tv:compileDebugKotlin :app-tv:testDebugUnitTest --tests app.iptvplayer.SettingHelpUiTest
```

Результат: BLOCKED, exit 124, elapsed 30.048 с. Runner не дождался `/tmp/fervotv-p0p3-host.lock`, Gradle не запускался. Фактически выполнено 0 тестов, skip не вычислялся (JUnit не запускался). Подготовлено 5 методов: RU/EN touch по всем группам, RU/EN D-pad + Android Back + возврат фокуса для player/EPG, значения из свежей модели. Повтор не выполнялся согласно TASK.md.

Evidence: `.gradle/scoped-check/run-zjcr_60y/result.json`, `.gradle/scoped-check/run-zjcr_60y/output.log`. Cleanup подтверждён runner: `live_descendants: []`, `cleanup_errors: []`; процесс завершился с exit 124. Фоновых проверок не осталось.

Host PASS не заявлен. Phone touch, phone forced-TV и physical TV не проверялись; ADB/device, полный suite и hardware acceptance исключены задачей. `docs/TESTING.md` в текущей ветке отсутствует, использованы ограничения TASK.md и действующий tools/run-scoped-check.sh. `.task/HUMAN.md` содержит назначение оставшейся проверки арбитру.

## Rework по двум AI-ревью, 2026-11-30

База подтверждена: `git merge-base epic/FERVOTV-17 HEAD` = `198db439cf7fa65bff4d932e5d81848e42a1a92d`. Изучены log и diff всей своей реализации от этой базы. Head запусков: `3d2194a55c0167a088a8cc3803bdcdc2d3a2ae73` с локальными изменениями rework.

- P2/A2 прокрутка: проверен установленный `foundation-android:1.7.6` (ScrollableNode.onKeyEvent через javap): стандартный обработчик принимает PageUp/PageDown, не DirectionUp/DirectionDown. В SettingHelp добавлена локальная обработка D-pad ↑/↓ с прокруткой на половину видимой области; события перехватываются до смены фокуса. На границах возвращается false для обычного перехода к кнопке Back. `verticalScroll` расположен перед `focusable`, кольцо фокуса осталось снаружи.
- RU/EN remote-методы теперь проверяют реальное переполнение, движение вниз, достижение `VerticalScrollAxisRange.maxValue`, движение вверх, Back/возврат фокуса и отсутствие onChange/других действий. Программный ScrollTo в этой проверке не используется.
- Устранены обнаруженные при запусках дефекты теста: добавлен ExperimentalTestApi OptIn; TV-режим задаётся через ShadowUiModeManager по qualifier и восстанавливается после каждого метода, как в существующем EpgSettingsUiTest.
- Для двух статических текстов с процентами добавлен `formatted="false"`, устранено предупреждение AAPT.
- A2 передачи: полный исходный HUMAN.md восстановлен из базы 198db43 под отдельным историческим разделом; F19 расположен перед ним. Закрытие прежних передач и замена PAT не объявлялись: их подтверждение оставлено арбитру/владельцу. Секреты не читались и не копировались.
- `docs/TESTING.md` прочитан в основном checkout `/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER/docs/TESTING.md` согласно новому уроку проекта.

Повторные запуски разрешены новым назначением rework. Команда всех трёх запусков та же, что выше: bounded runner, deadline720, фильтр только app.iptvplayer.SettingHelpUiTest, compileDebugKotlin + testDebugUnitTest, offline, один worker/fork, Gradle1g/core256m/app512m, без ADB.

| Evidence в .gradle/scoped-check/ | Exit | Время | Реальный результат |
| --- | --- | --- | --- |
| run-w6uf7lsy | 1 | 173.367 с | compileDebugKotlin PASS; compileDebugUnitTestKotlin FAIL из-за отсутствовавшего OptIn; 0 тестов, skipped неприменим |
| run-30_0tzz3 | 1 | 76.710 с | 5 тестов: 3 PASS / 2 FAIL / 0 skipped / 0 errors; оба FAIL до открытия справки на начальном фокусе, UiModeManager fixture ещё не был настроен |
| run-g_so7d9m | 124 | 30.053 с | Ожидание общего host-lock; Gradle не запускался, 0 тестов, skipped неприменим |

JUnit неуспешного прогона сохранён в `.gradle/scoped-check/run-30_0tzz3/SettingHelpUiTest.xml`; в каждом run есть result.json/output.log. Все три runner завершились, везде live_descendants=[], cleanup_errors=[]. После последнего таймаута проверок не запускалось.

**Финальная проверка BLOCKED.** Исправленный UiModeManager fixture и финальный D-pad handler не были скомпилированы/проверены после занятого lock. Предыдущая успешная production-компиляция не выдаётся за проверку последнего кода. Арбитру оставлено точное назначение в HUMAN.md. Phone touch / phone forced-TV / physical TV не запускались, hardware acceptance не подтверждена; собственных работающих проверок не осталось.

# FERVOTV-18

Реализация: LibraryScreen.kt, VodPages.kt, LibraryManagementUiTest.kt, values/library_management.xml и values-en/library_management.xml. PLAN.md обновлён.

- Подборки теперь перемещаются через общий ReorderMode, как категории и элементы. Черновик показывается в модальном окне; Save синхронно блокирует повторный Save/Back/отмену, ошибка сохраняет черновик и выводит сообщение.
- Убрано чтение всего каталога для reorder: не более MAX_REORDER_CHANNELS + 1 строк; превышение отклоняется без сохранения частичного порядка. Стабильные ключи сохранены, обычный каталог остаётся Paging. Ограничение общего API передано арбитру.
- Эпизоды используют lazy grid с одной колонкой для списка и несколькими для сетки. Оба вида показывают кадр, номер/название, дату, длительность, описание, прогресс/просмотр. Выбранные вид и сезон сохраняются для сериала в существующих settings preferences; SeriesView продолжает хранить порядок/hidden, данные просмотра не меняются. Возврат из плеера выбирает сезон возвращённого эпизода. Фокус покинутого эпизода очищается, чтобы OK на других кнопках не запускал его.
- Четыре новых host-сценария: grid/list + сезон + прогресс/hidden + Back/reopen; сохранение порядка подборок/категорий и отмена/сохранение порядка элементов; отказ большого черновика; скрытие/возврат фильма через UI с проверкой коллекции и поиска.

Сверка критериев: VOD-001/002 — существующие Paging, категории, каталог и сохранение вида раздела переиспользованы; VOD-004/007 — карточка, get_vod_info и очистка названий уже реализованы; VOD-005 — добавлен недостающий вид сеткой; VOD-011 — API hidden/favorites не изменялись, новый сценарий проверяет скрытие в коллекции/поиске; VOD-012/013 — общий move-mode и порядок подборок дополнены. Будущие Download/trailer/TMDB/multi-version не добавлялись и в меню не показываются. Живые SRC-011/012/016 относятся к следующей волне.

## Проверки

Base HEAD: `198db439cf7fa65bff4d932e5d81848e42a1a92d`. Проверяемая реализация — коммит с этим отчётом; проверки не стартовали до компиляции и после попытки добавлен четвёртый тест на ограничение черновика.

Команда: `tools/run-scoped-check.sh --kind host --deadline 720 --filter app.iptvplayer.LibraryManagementUiTest -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain :app-tv:compileDebugKotlin :app-tv:testDebugUnitTest --tests app.iptvplayer.LibraryManagementUiTest`.

Среда: JAVA_HOME=/home/divarion_d/.local/share/jdk-17, ANDROID_HOME=/home/divarion_d/Android/Sdk, GRADLE_USER_HOME=$PWD/.gradle/user-home, JAVA_TOOL_OPTIONS=-Duser.home=$PWD/.gradle/java-home. Существующий cache скопирован перед попыткой запуска, heaps/forks не повышались.

Результат: **BLOCKED**, общий host lock занят. Exit **124**, elapsed **30.051 s**, Gradle не запускался (output.log пуст). Выполнено **0 тестов**, skip не определён (JUnit не создан). Compile Kotlin также **BLOCKED**. Повторной нагрузки не было.

Evidence: `.gradle/scoped-check/run-q2s_438c/result.json` и `output.log` (локальные артефакты, не коммитятся). Runner завершён; live_descendants=[], cleanup_errors=[]. Серверы, ffmpeg и instrumentation не запускались.

Phone touch, phone forced-TV, physical TV, ADB, release gate и полный прогон: **не запускались по заданию**; host-проверка не означает device acceptance. Проверки переданы арбитру в HUMAN.md.

## Rework A0/P1

Оба ревью указали один дефект: remoteKeys с handleOk=true на узкой странице перехватывал OK кнопок шапки до их clickable. В VodPages.kt передан handleOk=false: обычный OK обрабатывают кнопки и EpisodeRow, Menu/долгий OK эпизода остаются у обработчика страницы. Общий Input.kt не изменён.

LibraryManagementUiTest дополнен методом narrowSeriesRemoteActivatesHeaderControlsAndEpisodeOnce: узкий TV layout, RequestFocus + реальный Key.DirectionCenter для избранного, переключения grid/list, сезона и меню; эпизод запускается ровно один раз. Всего в классе 5 сценариев. Новый сценарий проверяет именно узкую ветку SeriesPage (wide=false), а не отдельный remoteKeys.

Перед изменением прочитаны REWORK.md/TASK.md/LESSONS.md и docs/TESTING.md основного checkout; просмотрены git log и diff epic/FERVOTV-17...HEAD. Base 198db439cf7fa65bff4d932e5d81848e42a1a92d, HEAD до rework 171835be854233a1970e5d8b0a459f0414a69a13.

Команда/среда те же, что выше, deadline 720 s, фильтр app.iptvplayer.LibraryManagementUiTest, задачи :app-tv:compileDebugKotlin :app-tv:testDebugUnitTest. Результат rework: **BLOCKED**, exit **124**, elapsed **30.034 s** — ожидание общего host lock; Gradle не запускался, output.log пуст, выполнено **0 тестов**, skipped не определён (JUnit не создан). Compile также BLOCKED; автоматического повторного запуска не было.

Evidence: `.gradle/scoped-check/run-2j56et0x/result.json` и `output.log`. Процесс runner завершён, live_descendants=[], cleanup_errors=[]. Серверы/ffmpeg/instrumentation не запускались. ADB, phone touch/forced-TV, physical TV и полный прогон пропущены по задаче. Блокер проверки обновлён в HUMAN.md; реализация A0/P1 исправлена, host PASS не заявляется.

## Единственный дополнительный host-проход по назначению арбитра

Назначение: ждать свободного окна лёгким nonblocking preflight до720s, затем один штатный bounded runner. Product/test/shared core/ReorderMode не менять, нагрузку после ошибки не повторять; без ADB, полного suite, commit/push/merge/review.

Проверенный HEAD: `23405a925545e56768f7ee022b35a550b7b92145`. Исходная dirty-правка — удаление `.task/LESSONS-NEW.md`; сохранена без изменений, не относится к этой проверке. Снимки до правок отчёта: `.gradle/scoped-check/arbiter-f18-host/initial-status.txt`, `initial-dirty.patch`, `head.txt`. Product/test diff относительно HEAD пуст, HEAD неизменён.

Preflight: каждые5s краткий LOCK_EX|LOCK_NB на существующем `/tmp/fervotv-p0p3-host.lock`, немедленное освобождение и закрытие fd. Свободное окно найдено на попытке3 через **10.002s**; чужие процессы/lock не менялись, Gradle в preflight не запускался. Evidence: `.gradle/scoped-check/arbiter-f18-host/preflight.json`. Штатный runner вызван после освобождения lock; он самостоятельно получил общий lock.

Exact command (cwd — FERVOTV-18):
```bash
env JAVA_HOME=/home/divarion_d/.local/share/jdk-17 ANDROID_HOME=/home/divarion_d/Android/Sdk GRADLE_USER_HOME="$PWD/.gradle/user-home" JAVA_TOOL_OPTIONS="-Duser.home=$PWD/.gradle/java-home" tools/run-scoped-check.sh --kind host --deadline 720 --filter app.iptvplayer.LibraryManagementUiTest -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain :app-tv:compileDebugKotlin :app-tv:testDebugUnitTest --tests app.iptvplayer.LibraryManagementUiTest
```

Фильтр — ровно **app.iptvplayer.LibraryManagementUiTest**, deadline **720s**. Heap/worker/fork не повышались. **compileDebugKotlin PASS**, compileDebugUnitTestKotlin также завершилась без ошибок. Исполнено **5 тестов: 1 PASS, 4 FAIL, 0 errors, 0 skipped**. Время JUnit класса **29.1s**; общий runner **318.556s**, exit **1**. Это фактический тестовый FAIL, прежний lock-only BLOCKED больше не описывает результат текущего прохода. После ошибки повторной нагрузки не было.

- PASS: `narrowSeriesRemoteActivatesHeaderControlsAndEpisodeOnce` — узкая страница, кнопки/сезон/grid/list/меню и однократный запуск эпизода пультом.
- FAIL: `hiddenMovieLeavesCollectionAndSearchAndCanBeRestored`, строка198 — после Hide узел Alpha не исчез за5000ms; последующие проверки поиска/коллекции не достигнуты.
- FAIL: `episodeGridKeepsSeasonProgressHiddenAndBackAcrossReopen`, строка102 — после Hide watched остался узел `2. Finale` с ContentDescription Watched; дальнейшее Back/reopen этим проходом не подтверждено.
- FAIL: `oversizedOrderIsRejectedWithoutSavingAPartialList`, строка181 — не найден clickable узел Drama; отказ большого reorder этим тестом не достигнут и не подтверждён.
- FAIL: `collectionAndCategoryOrderSaveWhileBackDiscardsItemDraft`, строка152 — после Move не найден IsDialog; дальнейшее сохранение/Back не достигнуты.

Это наблюдаемые точки отказа, не установленная причина в product-коде. Разбор/исправления не выполнялись: текущий scope допускает только один проход и отчёт.

Evidence: `.gradle/scoped-check/run-7u2r77ec/result.json`, `output.log`, сохранённый `TEST-app.iptvplayer.LibraryManagementUiTest.xml`; оригинал JUnit — `app-tv/build/test-results/testDebugUnitTest/TEST-app.iptvplayer.LibraryManagementUiTest.xml`, HTML — `app-tv/build/reports/tests/testDebugUnitTest/index.html`. Итоговая сводка — `.gradle/scoped-check/arbiter-f18-host/summary.json`.

Cleanup: runner завершился с exit1, **live_descendants=[]**, **cleanup_errors=[]**. Серверы/ffmpeg/instrumentation не запускались. HUMAN о проверке **не закрыт**, вместо ожидания lock переданы четыре фактических FAIL для оценки арбитром. PLAN обновлён.

Предел reorder2000 и отказ операции целиком при превышении остаются документированным ограничением, а не поддержкой больших списков. Отдельный paged reorder API сейчас не назначен и не добавлялся; условный HUMAN-пункт о выделении scope убран из списка действий. В прочитанном TASK нет явного обязательного критерия reorder >2000; массовый каталог и его Paging не равны массовому черновику reorder.

Phone touch/phone forced-TV/physical TV, ADB и полный suite не выполнялись. Commit/push/merge/review не выполнялись.

## Первая доработка четырёх FAIL run-7u2r77ec

Назначение арбитра: минимально разобрать четыре FAIL, сохранить реальные UI-действия/assertions; один compile + четыре точных метода. Пройденный narrowSeriesRemoteActivatesHeaderControlsAndEpisodeOnce не повторять. Shared core/ReorderMode, соседний scope и предел2000 не менять.

Исходный HEAD `23405a925545e56768f7ee022b35a550b7b92145`; проверено это дерево плюс test-only diff `run-ilwl5b6f/tested.patch`. Baseline dirty REPORT/HUMAN/PLAN и удаление LESSONS-NEW сохранены в `.gradle/scoped-check/f18-four-fail-rework/baseline.patch` и отдельных исходных файлах; в новый коммит не включаются. Product/test baseline был чист. Production не изменён.

Прочитаны TASK/REPORT/HUMAN, сохранённые JUnit и output.log run-7u2r77ec. Сверены callers helper click/menu/back, SeriesPage/EpisodeRow, ActionSheet/SheetLine, startItemOrder/startCollectionOrder и Repo/seasonEpisodes без изменения общих контрактов.

Причины и минимальные изменения по исходным точкам отказа:

- hiddenMovie: исходное наблюдение Alpha после Hide не доказывало дефект хранения. Test helper нажимал пункт lazy-меню без прокрутки/гарантированного фокуса. Теперь прокрутка + RequestFocus + assertIsFocused + реальный DPAD_CENTER, без прямого вызова Repository для действия. В новом проходе Hide, исчезновение Alpha, исключение из поиска и коллекции PASS. Весь метод всё ещё FAIL при последующем Show hidden: нужного lazy-узла нет до performScrollTo (строка224 → helper71). Причина отсутствия именно этого узла не установлена; возможна неполная композиция lazy-меню, а не product-дефект. Возврат фильма не подтверждён.
- episodeGrid: немедленный assert после меню без ожидания UI, тот же helper активации lazy-строк. Добавлены ожидания исчезновения Finale с прежними assertDoesNotExist; helper выполняет реальный UI OK. Весь метод PASS: grid/list, сохранение сезона/вида/hidden после Back/reopen и позиции30000, отсутствие запуска playback. Отдельно причинность прежнего touch-события и задержки не изолировалась; product hidden-дефект не подтверждён.
- oversizedOrder: test ждал Alpha из Paging, но категории приходят отдельным Flow. Добавлено ожидание Drama и прокрутка к ней перед исходным UI-выбором. Весь метод PASS, включая предупреждение лимита, отсутствие диалога, неизменное число2001. Предел остаётся2000, поддержка больших reorder не заявляется.
- collectionAndCategoryOrder: после Move coroutine читает collections/categories/items на IO, тест немедленно искал IsDialog. Добавлено ожидание диалога; после Save — ожидание закрытия до следующего UI-действия. В новом проходе оба Save и порядок подборок/категорий PASS. Метод всё ещё FAIL после Back: прямой вызов Activity.onBackPressedDispatcher не закрыл reorder Dialog (строка182, ожидание5s). Это драйвер Activity, а не доказательство доставки Back в отдельное окно Dialog; причина в product не установлена. Отмена черновика и последнее сохранение элементов не достигнуты. Требуется отдельное назначение арбитра; после фактического FAIL дополнительных правок/нагрузки нет.

Preflight: nonblocking flock каждые5s, свободен на попытке21 через100.030s; fd освобождён/закрыт до runner. Evidence `.gradle/scoped-check/f18-four-fail-rework/preflight.json`. Штатный runner самостоятельно взял общий lock; чужие процессы не менялись.

Exact command:
```bash
env JAVA_HOME=/home/divarion_d/.local/share/jdk-17 ANDROID_HOME=/home/divarion_d/Android/Sdk GRADLE_USER_HOME="$PWD/.gradle/user-home" JAVA_TOOL_OPTIONS="-Duser.home=$PWD/.gradle/java-home" tools/run-scoped-check.sh --kind host --deadline 720 --filter 'app.iptvplayer.LibraryManagementUiTest: four prior failures' -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain :app-tv:compileDebugKotlin :app-tv:testDebugUnitTest --tests app.iptvplayer.LibraryManagementUiTest.hiddenMovieLeavesCollectionAndSearchAndCanBeRestored --tests app.iptvplayer.LibraryManagementUiTest.episodeGridKeepsSeasonProgressHiddenAndBackAcrossReopen --tests app.iptvplayer.LibraryManagementUiTest.oversizedOrderIsRejectedWithoutSavingAPartialList --tests app.iptvplayer.LibraryManagementUiTest.collectionAndCategoryOrderSaveWhileBackDiscardsItemDraft
```

Результат: compileDebugKotlin PASS (UP-TO-DATE), compileDebugUnitTestKotlin PASS. **4 tests:2 PASS/2 FAIL/0 errors/0 skipped**; JUnit29.288s, runner exit**1**, elapsed**118.602s**, deadline720. Единственный проход, повторов после FAIL нет. Narrow remote не запускался. Исходные heap/cache/worker/fork не повышались.

Evidence: `.gradle/scoped-check/run-ilwl5b6f/result.json`, `output.log`, `TEST-app.iptvplayer.LibraryManagementUiTest.xml`, `tested.patch`; оригинальный HTML `app-tv/build/reports/tests/testDebugUnitTest/index.html`. Runner завершён; **live_descendants=[]**, **cleanup_errors=[]**. Серверов/ffmpeg/instrumentation не было. HUMAN закрывается только по двум полным PASS; два остатка остаются у арбитра. ADB/полный suite/merge/review/deploy не выполнялись.

## Повторное ревью P2/A2: lazy-меню и Back Dialog

Прочитаны REWORK/TASK/HUMAN/REPORT, git log и diff epic/FERVOTV-17...HEAD. Подтверждены тестовые причины старых точек отказа: performScrollTo требует существующего семантического узла и не создаёт ещё не скомпонованный элемент lazy-меню; Activity.onBackPressedDispatcher адресует Activity вместо Dialog.

Изменения только в LibraryManagementUiTest: перед Show hidden ожидается пункт Rename collection для выбора контейнера lazy-меню, затем performScrollToNode до Show hidden; отмена reorder отправляет реальные KEYCODE_BACK DOWN/UP через dispatchKeyEvent открытого Dialog (ShadowDialog.getLatestDialog, проверяется isShowing). Существующие проверки исчезновения, поиска/коллекции, сохранения, отмены и порядка не ослаблены. Product/core/ReorderMode/лимит2000 не менялись. Предыдущие PASS не повторялись. Новая реализация тестового управления **не подтверждена PASS**.

Проверенный HEAD `b7b838a991342cb278bc48b3f3f8b9e4a85458ff` плюс `.gradle/scoped-check/run-jjvmq3j1/tested.patch`. Baseline dirty REPORT/HUMAN/PLAN и удаление LESSONS-NEW сохранены отдельно в `.gradle/scoped-check/f18-two-rework/baseline.patch`; в новый коммит не включаются.

Preflight без Gradle: штатный lock свободен на попытке13 через60.014s; сразу отпущен, runner самостоятельно взял lock. Evidence `.gradle/scoped-check/f18-two-rework/preflight.json`.

Команда:
```bash
env JAVA_HOME=/home/divarion_d/.local/share/jdk-17 ANDROID_HOME=/home/divarion_d/Android/Sdk GRADLE_USER_HOME="$PWD/.gradle/user-home" JAVA_TOOL_OPTIONS="-Duser.home=$PWD/.gradle/java-home" tools/run-scoped-check.sh --kind host --deadline 720 --filter 'LibraryManagementUiTest: two remaining failures' -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain :app-tv:compileDebugKotlin :app-tv:testDebugUnitTest --tests app.iptvplayer.LibraryManagementUiTest.hiddenMovieLeavesCollectionAndSearchAndCanBeRestored --tests app.iptvplayer.LibraryManagementUiTest.collectionAndCategoryOrderSaveWhileBackDiscardsItemDraft
```

Результат: compileDebugKotlin PASS (UP-TO-DATE), compileDebugUnitTestKotlin PASS. **2 tests:0 PASS/2 FAIL/0 errors/0 skipped** (JUnit считает OOM как failure); JUnit415.396s, runner exit**1**, elapsed**476.703s**, deadline720. Полного suite/ADB не было, исходные cache/heaps/worker/fork не изменены.

- hiddenMovie...:229 → waitFor:81: после menu(Shelf) не появился clickable Rename collection за5000ms. Прокрутка до Show hidden не достигнута. Наличие пункта в данных groupMenu не доказывает, что предыдущий touch longClick открыл нужный overlay. Истинная причина потери меню остаётся не установлена; product-дефект не заявляется.
- collectionAndCategoryOrder...: `OutOfMemoryError: Java heap space`, `Arrays.copyOf → ArrayDeque.grow → org.robolectric.shadows.ShadowTrace.endSection → Compose Recomposer/TestMonotonicFrameClock`. JUnit не указывает точную строку теста для OOM. Доставка Back изменена на Dialog, но результат отмены/последнего Save не подтверждён. Нельзя приписать OOM конкретному product-handler без отдельного исследования.

Evidence: `.gradle/scoped-check/run-jjvmq3j1/result.json`, `output.log`, `TEST-app.iptvplayer.LibraryManagementUiTest.xml`, `tested.patch`; HTML `app-tv/build/reports/tests/testDebugUnitTest/index.html`. Runner завершён, **live_descendants=[]**, **cleanup_errors=[]**. После OOM вся нагрузка остановлена, повторов/увеличения heap нет; серверов/ffmpeg/instrumentation не было. Оба замечания P2/A2 остаются открытыми в HUMAN; нужен отдельный scope арбитра. Ранее PASS трёх других методов не превращается в PASS всего класса на новом head.

## Новое ревью: ограниченная диагностика меню и Back

HEAD до изменений: `9519741063c620e3d0b7e4f53585cfed030a483d`. Прочитаны REWORK/TASK/HUMAN/REPORT, git log и diff epic/FERVOTV-17...HEAD; callers menu/back/click, categoryKeys/groupMenu, ReorderMode BackHandler, Dialog и restoreFocus. Product/core/ReorderMode не менялись. Baseline dirty отчётов/PLAN и удаление LESSONS-NEW сохранены в `.gradle/scoped-check/f18-stage-rework/baseline.patch`, не относятся к новому коммиту.

Проверены версии: (1) touch longClick не открыл Shelf; (2) нативный Back в Robolectric отличается от dispatcher ComponentDialog; (3) остановка позже при восстановлении/повторном reorder. В скрытии только открытие Shelf заменено на RequestFocus/assertIsFocused + реальную Key.Menu. Back адресован onBackPressedDispatcher открытого ComponentDialog, вместо native dispatchKeyEvent. Assert результата отмены, восстановление/поиск/коллекции/порядок сохранены. Эти изменения **не получили подтверждения PASS**: первый FAIL повторился, второй метод не завершился. Следовательно, root cause обоих замечаний остаётся не установлен.

Временные отметки этапов через System.err не дали локализацию: Gradle буферизовал вывод, output.bin остался0 bytes при принудительном завершении. Отметки удалены после прогона; это единственное отличие финального теста от `.gradle/scoped-check/run-1qr46pqz/tested.patch`. Для дальнейшей диагностики нужен checkpoint с немедленной записью в файл и ограниченное число кадров; простое увеличение timeout/heap не обосновано.

Preflight: lock свободен сразу, немедленно отпущен перед штатным runner; `.gradle/scoped-check/f18-stage-rework/preflight.json`.

Команда (исходные cache/heap/worker):
```bash
env JAVA_HOME=/home/divarion_d/.local/share/jdk-17 ANDROID_HOME=/home/divarion_d/Android/Sdk GRADLE_USER_HOME="$PWD/.gradle/user-home" JAVA_TOOL_OPTIONS="-Duser.home=$PWD/.gradle/java-home" tools/run-scoped-check.sh --kind host --deadline 240 --filter 'LibraryManagementUiTest: menu and dialog Back diagnosis' -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain :app-tv:compileDebugKotlin :app-tv:testDebugUnitTest --tests app.iptvplayer.LibraryManagementUiTest.hiddenMovieLeavesCollectionAndSearchAndCanBeRestored --tests app.iptvplayer.LibraryManagementUiTest.collectionAndCategoryOrderSaveWhileBackDiscardsItemDraft
```

**Compile PASS** (app Kotlin UP-TO-DATE, test Kotlin завершён). **Timeout/BLOCKED**, exit**124**, elapsed**241.017s**, deadline240. В текущем output.log подтверждён один завершённый FAIL hiddenMovie на waitFor:81; второй метод не вернул verdict. Точные итоговые counts/skips не определены: новый JUnit не создан, лежащий в build JUnit от прошлого прогона НЕ используется как новый результат. Ни одного текущего PASS не подтверждено. Ранее PASS методы не запускались.

Evidence `.gradle/scoped-check/run-1qr46pqz/result.json`, `output.log`, `tested.patch`. Runner завершён, **live_descendants=[]**, **cleanup_errors=[]**. После таймаута нагрузка остановлена, повторов и повышения heap нет. ADB/полный suite/самостоятельный review/merge/deploy не запускались. Оба замечания остаются открытыми в HUMAN, требуется новое диагностическое назначение арбитра.

## Файловая диагностика по новому REWORK

HEAD до правок `58e7f8ba6da99838cb4789f154b470745c091e71`. Прочитаны новый REWORK/TASK/HUMAN, история и diff epic/FERVOTV-17...HEAD; использовано назначение из HUMAN на отдельный запуск каждого метода с файловыми checkpoints. Baseline dirty REPORT/HUMAN/PLAN/удаления LESSONS сохранён отдельно в `.gradle/scoped-check/f18-file-diag/baseline.patch`, не включается в новый коммит. Product/core/ReorderMode/лимит2000 не менялись.

Файловые checkpoints через appendText с закрытием файла после каждой записи выдержали принудительное завершение. Снимки semantics до/после Menu также записаны напрямую, без буфера Gradle. Диагностика минимизирована после получения evidence: snapshots/лишние отметки убраны, ключевые checkpoints порядка оставлены для единственного ещё открытого остатка. Отличие финального теста от tested.patch — только удаление диагностических snapshot/лишних записей, без изменения действий/assertions.

**Меню/восстановление.** Диагностический отдельный запуск `run-3oyf14k9`: compile PASS,1 test/1 FAIL/0 skip, exit1/77.548s, cleanup чистый. Снимок `diagnostics/shelf-after.txt` показывает сфокусированный Shelf, нулевое число видимых элементов коллекции и отсутствие overlay после Menu. Следовательно, предыдущие тесты не доходили до lazy-меню, а не доказывали отсутствие Show hidden в модели меню. В существующем LiveNavigationTest для host-меню используется SemanticsActions.OnLongClick. Применён этот UI-драйвер для Shelf (не Repository-вызов); он открыл меню, прокрутка и все исходные проверки отработали.

Проверочный отдельный запуск `run-kmt_ur0z`: **compile PASS;1 test/1 PASS/0 failures/0 errors/0 skipped, exit0/73.428s**. HiddenMovie полностью проверил Hide, исчезновение Alpha, отсутствие в search/collection, Show hidden, Show и возврат в поиск. P2/A2 о восстановлении закрыт. Это host UI semantics, не аппаратная проверка Menu/пульта.

**Порядок.** Отдельный диагностический запуск `run-wllzsmck`: compile PASS (UP-TO-DATE), deadline180, **timeout exit124/180.934s**, итогового JUnit нет; count/skip текущего прогона неизвестны, PASS всего метода не заявляется. Файловый events.txt подтвердил последовательно: сохранение порядка подборок и категорий; открытие reorder элементов; Back before/after; wait closed after; assert cancelled draft after. Диалог **закрылся**, исходный порядок `[alpha,beta]` **проверен после отмены**. Последняя запись `order item menu before` относится к повторному menu("Alpha") перед финальным reorder/Save; `order item menu after` для этого вызова отсутствует. Это точка остановки, а не Back. Внутри menu остаются waitFor, performScrollTo и touch longClick; какая именно стадия не завершилась и почему — пока не установлено. Связь старого OOM с доставкой Back не подтверждена. Последний Save элементов не принят; HUMAN оставлен только по этому остатку.

Все запуски раздельные и под штатным host-lock. Перед ними nonblocking preflight отпустил lock до runner. Исходные JAVA_HOME=/home/divarion_d/.local/share/jdk-17, ANDROID_HOME=/home/divarion_d/Android/Sdk, GRADLE_USER_HOME=$PWD/.gradle/user-home, JAVA_TOOL_OPTIONS=-Duser.home=$PWD/.gradle/java-home; heap/fork/worker не повышались. Общий шаблон точных команд:
```bash
env JAVA_HOME=/home/divarion_d/.local/share/jdk-17 ANDROID_HOME=/home/divarion_d/Android/Sdk GRADLE_USER_HOME="$PWD/.gradle/user-home" JAVA_TOOL_OPTIONS="-Duser.home=$PWD/.gradle/java-home" tools/run-scoped-check.sh --kind host --deadline 180 --filter app.iptvplayer.LibraryManagementUiTest.<method> -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain :app-tv:compileDebugKotlin :app-tv:testDebugUnitTest --tests app.iptvplayer.LibraryManagementUiTest.<method>
```
`<method>`: hiddenMovieLeavesCollectionAndSearchAndCanBeRestored в первых двух запусках (второй после конкретного исправления драйвера); collectionAndCategoryOrderSaveWhileBackDiscardsItemDraft в последнем. Полные argv/HEAD/deadline/exit/elapsed сохранены в result.json каждого run. После последнего timeout вся нагрузка остановлена, новых прогонов/повышения heap нет.

Evidence: `.gradle/scoped-check/run-3oyf14k9/diagnostics/`, сохранённый JUnit; `.gradle/scoped-check/run-kmt_ur0z/diagnostics/` и `TEST-app.iptvplayer.LibraryManagementUiTest.xml`; `.gradle/scoped-check/run-wllzsmck/diagnostics/events.txt` и tested.patch; result.json/output.log во всех трёх. Все runner завершены, **live_descendants=[]**, **cleanup_errors=[]**. Старый JUnit не подменяет результат timeout. АDB/полный suite/ранее PASS методы/самостоятельный review/merge/deploy не запускались.

## Новое ревью: изолировать повторное меню и журнал прогона

Прочитаны REWORK/TASK/HUMAN, git log и diff epic/FERVOTV-17...HEAD; просмотрены callers menu/waitFor/checkpoint, возврат фокуса LibraryScreen и семантический host-драйвер OnLongClick. Исходный HEAD `4b93cba2db2527cad74f893cfc4dacdcf2aa298d`. Baseline dirty отчётов/PLAN/удаления LESSONS сохранён в `.gradle/scoped-check/f18-final-save/baseline.patch` и отдельных файлах, вне нового коммита.

**Замечание о журнале исправлено:** в начале диагностируемого теста events.txt очищается через writeText перед первой записью. Сохранённый events.txt текущего run начинается с единственного order start и не содержит hidden/старых прогонов. Файлы прошлых run не очищаются.

**Точка остановки установлена:** повторное меню разбито на waitFor, scroll и OnLongClick. После успешного Back/закрытия Dialog/assert исходного порядка журнал содержит `order reopen wait before`, затем `order reopen wait after; scroll before`; следующей записи нет. Значит, waitFor завершился, завис именно `group("Alpha").performScrollTo()`, до открытия меню тест не дошёл. Это воспроизведённая проблема драйвера прокрутки после возврата фокуса; более глубокая причина внутри Compose ScrollTo этим проходом не устанавливалась.

После остановки диагностического прогона лишняя прокрутка уже видимого возвращённого элемента заменена на assertIsDisplayed; далее используется UI OnLongClick по проверенному в соседнем сценарии host-паттерну. Assert видимости усиливает предпосылку UI-действия, исходные проверки отмены/порядка/Save сохранены. Product/shared core/ReorderMode/предел2000 не менялись. **Финальный diff с assertIsDisplayed не перепроверен**: после timeout новые нагрузки запрещены TASK. Следовательно, весь сценарий и последний Save всё ещё не приняты; необходим только проверочный запуск оставшегося метода по назначению арбитра.

Диагностическая команда:
```bash
env JAVA_HOME=/home/divarion_d/.local/share/jdk-17 ANDROID_HOME=/home/divarion_d/Android/Sdk GRADLE_USER_HOME="$PWD/.gradle/user-home" JAVA_TOOL_OPTIONS="-Duser.home=$PWD/.gradle/java-home" tools/run-scoped-check.sh --kind host --deadline 180 --filter app.iptvplayer.LibraryManagementUiTest.collectionAndCategoryOrderSaveWhileBackDiscardsItemDraft -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain :app-tv:compileDebugKotlin :app-tv:testDebugUnitTest --tests app.iptvplayer.LibraryManagementUiTest.collectionAndCategoryOrderSaveWhileBackDiscardsItemDraft
```

Preflight nonblocking свободен, lock отпущен перед runner. Исходные cache/heaps/worker/fork не повышались. Compile Kotlin PASS (app UP-TO-DATE, test Kotlin успешно завершён для diagnostic diff). **Timeout exit124/180.994s**, deadline180; новый JUnit не создан, итоговые test/skip counts неизвестны, ни одного завершённого текущего PASS не заявляется. Ранее принятые методы не запускались.

Evidence `.gradle/scoped-check/run-y7usyx6m/result.json`, `output.log`, `diagnostics/events.txt`, `tested.patch`. tested.patch соответствует диагностическому запуску; после него изменены только описанные scroll→assertIsDisplayed и подписи checkpoints. Runner завершён, **live_descendants=[]**, **cleanup_errors=[]**. После timeout вся нагрузка остановлена; серверов/ffmpeg/instrumentation не было, ADB/полного suite/самостоятельного review/merge/deploy нет. HUMAN сужен до проверки этого финального исправления, старый диагноз Back/неизвестное menu более не актуален.

## Уточнение арбитра для будущего отчёта

problems: второе уведомление process-slow FERVOTV-18 в текущей серии (обычное и архитектурное ревью). Это уведомления процесса, **не доказательство двух новых таймаутов**. Причины замечаний: незавершённое повторное меню и смешение диагностических запусков. Точка остановки уже локализована в performScrollTo, журнал уже очищается перед тестом; открыто только подтверждение финального Save после исправления.

advice: доработка уже запущена; второго запуска арбитр не назначает. Старые поручения HUMAN не должны требовать нового назначения. При проверке следовать существующему scope: только оставшийся сценарий через scoped runner/host-lock, без повторения PASS сценариев и без увеличения heap/timeout без доказанной причины. В этом ходе новых запусков нет. Спринт пуст; отчёт сейчас наружу не отправлять.

HUMAN сведён к одному фактически открытому результату без запроса второго запуска. Его прежний текст сохранён локально в `.gradle/scoped-check/f18-arbiter-note/HUMAN.md`; предыдущие результаты и коммиты остаются историей. В этом ходе product/test-код, HEAD и исходное удаление LESSONS-NEW не менялись; compile/tests/commit/push/смена статуса/внешняя отправка отчёта не выполнялись.

## Финальная проверка единственного остатка по новому REWORK

Новое REWORK требует только подтверждения уже внесённого assertIsDisplayed/OnLongClick перед финальным Save. Прочитаны TASK/REWORK/HUMAN/REPORT, git log/diff epic/FERVOTV-17...HEAD, сохранённые evidence и текущий test driver. Проверен **точный HEAD `f2911255e45386c9084d93f6b5e0c68c0c4b0c96`**, без изменений product/test/core. Предыдущие runner завершены; это один проверочный запуск по текущему запросу, не параллельный/автоматический повтор предыдущего хода. Baseline dirty отчётов/PLAN/удаления LESSONS сохранён в `.gradle/scoped-check/f18-verification/baseline.patch` и отдельных исходных файлах, не приписывается проверке.

Preflight `flock -n /tmp/fervotv-p0p3-host.lock true` успешен, fd отпущен перед runner, штатный runner сам взял общий lock. Exact command:
```bash
env JAVA_HOME=/home/divarion_d/.local/share/jdk-17 ANDROID_HOME=/home/divarion_d/Android/Sdk GRADLE_USER_HOME="$PWD/.gradle/user-home" JAVA_TOOL_OPTIONS="-Duser.home=$PWD/.gradle/java-home" tools/run-scoped-check.sh --kind host --deadline 180 --filter app.iptvplayer.LibraryManagementUiTest.collectionAndCategoryOrderSaveWhileBackDiscardsItemDraft -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain :app-tv:compileDebugKotlin :app-tv:testDebugUnitTest --tests app.iptvplayer.LibraryManagementUiTest.collectionAndCategoryOrderSaveWhileBackDiscardsItemDraft
```

**PASS: compileDebugKotlin (UP-TO-DATE), compileDebugUnitTestKotlin, ровно1 test/1 PASS/0 failures/0 errors/0 skipped.** Runner exit**0**, elapsed**59.380s**, deadline180. JUnit и очищенный events.txt относятся к текущему запуску. Журнал заканчивается order complete: Save подборок/категорий, Back/отмена черновика, assert исходного порядка, видимость Alpha, UI OnLongClick повторного меню и финальный Save `[beta,alpha]` подтверждены одним полным тестом.

Root cause остатка: тест пытался performScrollTo для уже показанного и возвращённого в фокус элемента; прошлый запуск остановился внутри этой операции, до открытия меню. Существующий assertIsDisplayed вместо лишней прокрутки и UI OnLongClick завершили сценарий; замечание о видимости/финальном Save снято текущим PASS. Очистка журнала выполнена до order start, записи старых запусков не смешаны. Более глубокий дефект Compose ScrollTo не объявляется дефектом приложения.

Evidence: `.gradle/scoped-check/run-l9cj1597/result.json`, `output.log`, `TEST-app.iptvplayer.LibraryManagementUiTest.xml`, `diagnostics/events.txt`. Оригиналы JUnit/HTML: `app-tv/build/test-results/testDebugUnitTest/TEST-app.iptvplayer.LibraryManagementUiTest.xml`, `app-tv/build/reports/tests/testDebugUnitTest/index.html`. Runner завершён; **live_descendants=[]**, **cleanup_errors=[]**. Heap/cache/worker/fork не повышались; серверов/ffmpeg/instrumentation не было.

HUMAN закрыт: фактически открытых остатков F18 больше нет. Исторические FAIL/OOM/timeout и уведомления process-slow сохраняются в отчёте; уведомления ревью не считаются новыми таймаутами. Новый код/полный класс/ранее PASS методы/ADB/hardware acceptance/полный suite не запускались. Это **1 targeted host PASS**, а не единый финальный5/5 прогон и не device acceptance.
