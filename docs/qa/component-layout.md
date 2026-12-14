# FERVOTV-80: дерево по компонентам

## Исходный срез

База итогового main после FERVOTV-79: `1a3e2342b494c13a2068deffc352a8aa1d5095b2`. Рабочее дерево на старте чистое.
Только отслеживаемые файлы; локальные данные, signing и .task-conveyor исключены.

```text
.github/ (3 файлов)
app-tv/ (49 файлов)
core/ (111 файлов)
docs/ (182 файлов)
gradle/ (2 файлов)
platforms/ (28 файлов)
poc/ (11 файлов)
third_party/ (2 файлов)
tools/ (152 файлов)
web-ui/ (51 файлов)
```

## Карта переноса и потребители

| Текущий путь | Целевой путь | Кто использует |
|---|---|---|
| app-tv/ | platforms/android/ | :app-tv через projectDir; Makefile, CI/release/UI workflows, scoped runner, perf runner и их фикстуры; web-ui API tests; обход source sets в check-hardcoded-text.py и его fixture; ADB-чеклист и рабочие ссылки |
| core/ | core/ | :app-tv, opt-in :webview-pilot; Room schemas и JVM-тесты |
| web-ui/ | web-ui/ | Android assets sourceSet и webOS allowlist/entry scripts; браузерные тесты |
| platforms/webos/ | platforms/webos/ | LG adapter, data backend, IPK packager; собственные тесты |
| tools/tests/webview-rework.test.cjs (2 PoC-теста) | poc/webview/tests/bridge.test.cjs | node --test; только изолированные мосты пилота |
| tools/tests/webview-rework.test.cjs (6 startup-тестов) | web-ui/tests/api/startup-retry.test.cjs | node --test; рабочий web-ui/startup.js |
| tools/ | tools/ | сборка, fixtures, ограниченные проверки и их тесты |
| docs/qa/evidence/, tools/web-ui-perf/evidence/ | без переноса | зафиксированные свидетельства и отчёты |

## Исторические пути

Старые пути в evidence, хешах артефактов и отчётах не переписываются.
Исходник соответствующей ревизии открывается через `git show <revision>:<old-path>`
или `https://github.com/Divarion-D/FervoTV/blob/<revision>/<old-path>`.
Для последнего среза до переноса: [дерево main](https://github.com/Divarion-D/FervoTV/tree/1a3e2342b494c13a2068deffc352a8aa1d5095b2).
Удалённые в FERVOTV-79 Compose-исходники открываются по указанным в их отчётах ревизиям.
Текущая карта: [архитектура](../spec/01-architecture.md).

## Сверка пилота и результатов

Проверены все отслеживаемые вызовы `webviewPilot`, `webview-pilot`, `check_phone.py`
и старого `webview-rework.test.cjs`. У пилота нет вызова из Makefile/CI, opt-in
подключение и команды из `WEBVIEW_PILOT_API.md` сохранены. Сравнение владельцев:

| Проверка | Владелец после переноса | Остаток |
|---|---|---|
| Поздний порт после startup timeout | poc/webview/tests/bridge.test.cjs | Работает с изолированным Pilot-протоколом; рабочий transport иной |
| Повтор player.open после autoplay rejection | poc/webview/tests/bridge.test.cjs | Browser Pilot bridge; production browser adapter у webOS |
| Двойной отказ import/state, timeout/retry, URL/JSON limit, восстановление source.state/catalog.list, ожидание import | web-ui/tests/api/startup-retry.test.cjs | 6 сценариев на настоящем startup.js; fixture дополнена текущими i18n/language узлами |
| Видео HLS/TS/VOD: меняющиеся пиксели, generation preview/full/Back, seek/pause и cold VOD position | poc/webview/check_phone.py | Не переносится механической заменой API: нужны отдельные рабочие сценарии и device evidence; пилот остаётся до их появления |

Другой реализованный PoC — `platforms/webos/`: LG API/backend/упаковка общего UI.
Пустые Tizen/Linux/engine-mpv каталоги не создавались. Условия вывода перечислены
в архитектуре. Упаковочные входы LG не изменены: новый startup-тест не входит в
`resources.json` или entry scripts. Пересборка IPK по условию TASK не требуется.

Существующие evidence в docs/qa, tools/web-design-check, tools/web-ui-perf и
комплекты tools/web-ui-upgrade сохранены на месте: это не очередные результаты
нового запуска. Новые повторяемые логи и APK находятся только в игнорируемых
`.gradle/fervotv80/` и `platforms/android/build/`.

## Результат и проверки

**Структурный перенос: закрыто для передачи на ревью.** Продуктовая/фазовая приёмка
не переоценивалась; прежние «частично» и «не проверено» остаются без изменений.
Исходники 49 Android-файлов, включая Gradle/manifest, побайтно совпадают с базой;
схемы, package, applicationId и настройка release-подписи не редактировались.

[Evidence FERVOTV-80](evidence/FERVOTV-80/checks.json) содержит базовую ревизию,
команду/результат сборки, APK SHA-256, инвентарь общего UI и проверенные ссылки.
Локальные полные логи: `.gradle/fervotv80/`; build supervisor:
`.gradle/scoped-check/run-cjmg89_t/`. Изменённые пути и проверки:

| Проверка из TASK | Результат |
|---|---|
| git diff --check (рабочий дифф и индекс) | PASS |
| git grep старого физического пути | Живых вызовов 0; оставлены старые paths/hashes в evidence и исторических разделах, таблица исходных путей выше и ссылки на Git blobs |
| ./gradlew projects + :app-tv:assembleDebug | PASS, 237.6 с, exit 0; :core и :app-tv, новый путь APK; потомков/ошибок уборки нет |
| python3 tools/tests/test_scoped_check.py | PASS, 11/11, ограничение 90 с; fake processes, без устройства |
| make -n release | PASS: сохранён :app-tv:assembleRelease; источник APK platforms/android/build/outputs/apk/release/app-tv-release.apk → dist/FervoTV-1.0.3.apk |
| Manifest готового debug APK | io.github.divarion_d.fervotv.debug, versionCode 6 / 1.0.3, SDK 21/35; MainActivity, DesignActivity, LAUNCHER и LEANBACK_LAUNCHER, исходные permissions сохранены |
| Общий web-ui из APK | 52/52 исходных файла побайтно; дополнительно только CHANGELOG.md/LICENSES.md ядра |
| Перенесённые проверки пилота/старта | PASS, 2/2 PoC + 6/6 startup; production поведение не менялось |
| Изменённые ссылки документации | PASS: локальные пути существуют, pinned source-ссылки проверены через git cat-file; удалённые Compose-файлы открываются в исторической ревизии |
| Синтаксис изменённых Python/JS | PASS; дополнительные test suites не запускались |

Пропущены полный прогон тестов/lint, публикация, реальные IPTV-источники,
измерения плеера/TV и повторный опрос GitHub Projects. IPK не пересобирался:
входы упаковки LG не изменены. Установка и device-сценарии не входят в проверки
этой структурной задачи. Hardware и продуктовые gates здесь **не проверено**.

## Доработка по архитектурному ревью A2

В `.github/workflows/ci.yml` к существующим маскам отчётов добавлены явные
`platforms/android/build/reports/` и `platforms/android/build/test-results/`:
шаг `Test and lint reports` с `if: failure()` теперь охватывает перенесённый хост.
Маски первого уровня остаются для `core`; пути APK и логическое имя модуля сохранены.
Проверки доработки: `git diff --check`, разбор `git grep` по старому пути и путям
артефактов, `make -n release` — PASS. Остальные результаты выше относятся к
`247adac`; повтор сборки/APK и тестов не нужен: их исходники и входы не менялись.
Карта `01-architecture.md`, ID и статусы требований не меняются: исправлено только
сохранение диагностических артефактов CI. Продуктовая приёмка не повышается. Выгрузка CI проверена статически, workflow вручную не запускался.
