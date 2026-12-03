# FERVOTV-47 — P1: эфир и пультовые маршруты на телефоне

## Объём и статус

**Итог F47: не проверено / BLOCKED.** Сборка остановлена по дедлайну;
на устройстве выполнено 0 тестов, 1 запланированный сценарий не запущен.
Таблица ниже описывает подготовленные assertions, а не наблюдавшийся PASS.
Прежние частичные статусы требований сохранены; новых принятых критериев нет.

Проверяемый метод: `NavigationUiTest#navigatesWithTheDeviceInputMode`.
Настоящий `MainActivity`, `PlayerSession` и Media3; изолированные пакеты `.uitest` /
`.uitest.test`, 24 синтетических канала с разными ключами, существующий `multi.mp4`.
Это phone forced-TV с программными Android KeyEvent, не аппаратная TV-приёмка.
Touch-ветка метода сохраняется, в этой задаче не запускается.

| ID | Статус требования | Контракт этого сценария | Открытый остаток |
| --- | --- | --- | --- |
| LIVE-005 | частично | Строки без EPG: название, фокус, переход к плееру | EPG/значки/минутное обновление здесь не проверяются; метка источника — SRC-013–015/P4; читаемость TV — FERVOTV-32 |
| LIVE-006 | частично | Декодируемое preview → fullscreen → preview; та же сессия и prepared Media3 timeline, позиция продолжает расти | Непрерывность звука/картинки человеком не оценена; быстрый scroll, toggle preview/sound вне этого сценария; DL-009/P5 и physical TV отдельно |
| LIVE-009 | частично | Цифра 3 + OK → канал 3 | Автоподтверждение по таймауту, отмена набора Back, многозначный номер здесь не проверяются; UI-013/P6 и аппаратный пульт отдельно |
| LIVE-018 | частично | Recall 3→1→3; соседний CH− 3→2→1 отличается от Recall | Межисточниковый Recall — SRC-013–015/P4; native MediaPrevious и аппаратный пульт здесь не проверяются |
| LIVE-020 | частично | Открытие недавних вправо, фокус первой строки, D-pad ко второй и обратно, выбор первой OK (2→1), повторное открытие и закрытие Back | История из двух заранее заданных записей: минутный порог, лимит 30, давность, удержание OK и архивная перемотка не проверяются; CU-003/P4, TV отдельно |
| LIVE-021 | частично | CH−/CH+ в fullscreen; страница списка 1→11→1, возврат на последний просмотренный канал | Paging категорий/гида, длинный список и экран управления целиком не принимаются; MV-001/P5 и hardware отдельно |
| UI-007 | частично | Список → категории → rail → категории → исходная строка | Остальные разделы и физический TV не принимаются |
| UI-010 | частично | Видимость подсказок в списке, категориях и rail в проверенном маршруте | Остальные поверхности и читаемость с TV-дистанции не проверяются |

Статусы всей фазы не повышаются этим отчётом. Общие `docs/spec/*` и
`docs/P0_P3_BACKLOG.md` принадлежат финализатору эпики; назначенная этой подзадаче
спецификация и evidence синхронизируются здесь.

## Проверки

База приложения: `574a2993ceb96af6f6a7f1e714a560d543574207` (ветка `feature/FERVOTV-47`).
Изменение только instrumentation и этого документа; production-код не меняется.
Instrumentation git blob: `9326147c85186418125cc766f9354a3bea99b2fe`. SHA-256 APK отсутствуют: пара не получена.

Сборка пары APK под `/tmp/fervotv-p0p3-host.lock`, дедлайн 720 с:

```bash
JAVA_HOME=/home/divarion_d/.local/share/jdk-17 \
ANDROID_HOME=/home/divarion_d/Android/Sdk \
GRADLE_USER_HOME="$PWD/.gradle/user-home" \
tools/run-scoped-check.sh --kind build --deadline 720 \
  --filter 'NavigationUiTest#navigatesWithTheDeviceInputMode:wave2-apks' -- \
  ./gradlew --init-script .gradle/f47/signing.init.gradle \
  --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process \
  --console=plain :app-tv:assembleUiTest :app-tv:assembleUiTestAndroidTest
```

Локальный init-script использует копию штатного debug-keystore; release signing не меняется.
Device runner берёт serial-lock и выполняет ровно один метод, дедлайн 300 с:

```bash
ANDROID_SERIAL=<serial-из-приватного-handoff> \
ADB=/home/divarion_d/Android/Sdk/platform-tools/adb \
tools/run-scoped-check.sh --kind device --deadline 300 \
  --filter 'app.iptvplayer.NavigationUiTest#navigatesWithTheDeviceInputMode' \
  --mode phone-forced-tv --reverse 8765
```

Медиастенд: `tools/media-test-server.py --bind 127.0.0.1 --port 8765 --directory
/mnt/FILES/Programming/Video-and-Downloaders/FervoTV/.gradle/dec1-acceptance/media`,
через отдельный bounded server runner. В отчёт не включаются serial и полный `ps -A`.

### Результат 03.12.2026

- Build runner `run-kkhtlu37`: **BLOCKED**, exit **124**, **720.780 с** (дедлайн 720 с).
- `:core:compileDebugKotlin` и `:app-tv:compileUiTestKotlin` завершились; сборка дошла
  до `:app-tv:writeUiTestSigningConfigVersions`. Пара APK не получена,
  `compileUiTestAndroidTestKotlin` не выполнялся. Изменённый instrumentation **не скомпилирован**.
- `live_descendants=[]`, `cleanup_errors=[]`: собственные процессы убраны, host-lock освобождён.
- Device runner **не запускался**, результатов JUnit/инструментации нет: 0 выполнено,
  1 запланированный сценарий пропущен из-за сборки. Не получены runtime API/режим,
  screenshots, доказательства playback/focus/hints или cleanup Android-сценария.
- Read-only ADB discovery до сборки видело **TECNO CH6i**, состояние `device`.
  Это только обнаружение телефона, не подтверждение маршрута. Serial остаётся в приватном handoff.
- После timeout повтор сборки и следующий тест не запускались по `docs/TESTING.md`.
  Не установлена причина превышения времени; это не подтверждённый производственный дефект.
- Обычный terminal tool затем перестал создавать процессы (`No such file or directory`);
  результат runner и файловые операции получены через доступный context-mode executor.
- `git diff --check`: PASS. Полный suite не запускался.

Локальное evidence (сохраняется для ревью конвейера, не входит в коммит):
`.task-conveyor/task/F47-evidence/build/{output.log,result.json,source.json}`;
исходный runner — `.gradle/scoped-check/run-kkhtlu37/`, launcher — `.gradle/f47/build.log`.
Полный source blob закреплён в коммите этой задачи; `source.json` содержит также SHA-256 файла.

### Передача волны

Телефон не занимался device runner; приложений и ADB reverse этот запуск не создавал.
Очередь передана **FERVOTV-48 → FERVOTV-49** через локальный
`FERVOTV-43/.gradle/p1-wave2/handoff.json` и их `.task-conveyor/task/F47-HANDOFF.md`.
Готовой общей пары APK нет: использовать старые APK как evidence текущего instrumentation нельзя.
Следующий владелец собирает свою пару под host-lock согласно своему TASK.
Возобновление F47 (сборка, затем один метод / 300 с) записано арбитру в локальный `HUMAN.md`.

Пропущены согласно TASK: полный suite/instrumentation, эмуляторы, physical TV,
кадровый замер, второй плеер, системный PiP/SAF и повторная сверка Projects.
