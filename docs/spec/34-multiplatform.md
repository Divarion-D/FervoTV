# 34. Мультиплатформенность

Срез: **13.12.2026**, интеграция FERVOTV-59 на базе `145daf1`. Итог этапа — **частично**: общий сайт, Android API и экспериментальный LG bundle реализованы, аппаратная/производительная приёмка не закрыта. Продолжение существующей спецификации, не отмена P0–P6. MPT — требования, MP — задачи, номера независимы; аудит и proposed ADR сами по себе не являются реализацией.

Evidence/матрицы/ограничения: [аудит](../MULTIPLATFORM_AUDIT.md), [код](../MULTIPLATFORM_CODE_AUDIT.md), [LG](../MULTIPLATFORM_WEBOS.md), [Samsung](../MULTIPLATFORM_TIZEN.md). Матрицы являются приложениями к этому разделу, а не конкурирующей спецификацией.

Цели: Android/TV/Google TV min21 при сохранении совместимости; webOS3+ и Tizen2.4+ — **неподтверждённые нижние цели PoC**. Samsung3.0+ — практический кандидат первого выпуска из-за TLS/streaming, тоже не принят. webOS1/2 и Tizen2.3 дополнительно; до-Tizen Samsung вне основного плана. Linux остаётся прежним будущим направлением.

Категории: existing Android; planned TV; experimental PoC; unknown; unsupported с причиной. Прежние пульт/сенсор сценарии сохраняются, Magic pointer/Samsung virtual keys добавляются где применимо.

### MPT-001 Сохранить Android и пользовательские данные

- **Суть:** Android5+ остаётся целевым минимумом; ядро/Room/Paging/Media3 и история миграций сохраняются.
- **Сценарий:** пользователь открывает свои источники на поддержанном устройстве и видит доступные функции и понятные ограничения.
- **Критерии приёмки:** Upgrade без clear-data сохраняет keys/favorites/history/backup; прежние targeted tests и API21 checks проходят; зависимости не повышают minSdk молча.
- **Фаза:** P0; техническая дорожка M0–M4.
- **Статус:** 🟡
- **Сведения:** F79 с удалением Compose и SET-кодом `cd7f1d5` уже в `main@b62ca09`; сохранены minSdk21, Room и миграции. Синтетический API33 upgrade/сохранность и два процесса подтверждены [evidence F79](../qa/web-ui-android-acceptance.md); исторические [пять снимков](../qa/web-ui-upgrade.md) сохранены. Проверка доступности minimum 14.12.2026: только TECNO CH6i/API33, в проверенных SDK/AVD-каталогах готового API21–22 образа нет. LegacyBridge runtime **не проверен**, нужен доступ владельца; слияние не означает minimum PASS или Go/No-Go. MPT остаётся 🟡, все старые Android/OEM не приняты. [Результат проверки доступа](../qa/web-ui-android-acceptance.md#повторная-доступность-minimum-после-слияния-в-main).
- **Задачи:** MP-001, MP-012, MP-018, MP-046, MP-047 в [реестре](../MULTIPLATFORM_TASKS.md).

### MPT-002 Разделять совместимость, установку и публикацию

- **Суть:** Для каждого поколения отдельно technical/dev/new listing/update/features и источник.
- **Сценарий:** пользователь открывает свои источники на поддержанном устройстве и видит доступные функции и понятные ограничения.
- **Критерии приёмки:** Android21+,webOS3+,Tizen2.4+ — цели PoC; webOS1/2,Tizen2.3 дополнительные; поддержка только после hardware/store evidence.
- **Фаза:** P0; техническая дорожка M0–M4.
- **Статус:** 🟡
- **Сведения:** [Матрица маршрутов и поколений](../qa/web-ui-route-matrix.md) разделяет host, phone, package и hardware/store. Android реализован, LG IPK экспериментальный, Samsung отдельно; установка и публикация на целевых TV не проверены.
- **Задачи:** MP-001, MP-010, MP-053, MP-065, MP-055, MP-056 в [реестре](../MULTIPLATFORM_TASKS.md).

### MPT-003 Выделять общие правила без SDK типов

- **Суть:** Модели/ключи/ошибки/matching/search/settings/timers/controllers общие, IO/SDK адаптеры.
- **Сценарий:** пользователь открывает свои источники на поддержанном устройстве и видит доступные функции и понятные ограничения.
- **Критерии приёмки:** Common signatures без Context/View/InputStream/Room/DOM/AVPlay; JVM+JS golden совпадают; Android facade сохранён.
- **Фаза:** P0; техническая дорожка M0–M4.
- **Статус:** ⬜
- **Сведения:** нет; документация подготовлена, реализация и hardware acceptance не выполнены
- **Задачи:** MP-013, MP-014, MP-015, MP-016, MP-017, MP-019, MP-031, MP-032, MP-060, MP-061, MP-062, MP-063 в [реестре](../MULTIPLATFORM_TASKS.md).

### MPT-004 Проверять конечный JS на старом runtime

- **Суть:** ES5 target не доказывает runtime/Regex/deps; Legacy/Modern только при измеренной необходимости.
- **Сценарий:** пользователь открывает свои источники на поддержанном устройстве и видит доступные функции и понятные ограничения.
- **Критерии приёмки:** Release bundle/UI/workers/polyfills AST+runtime/coroutines/serialization/Unicode/Long на baseline, без обязательных ESM/dynamic import/Wasm; размер известен; при No-Go утверждён TS fallback.
- **Фаза:** P0; техническая дорожка M0–M4.
- **Статус:** 🟡
- **Сведения:** Конечные JS-файлы IPK проходят ES5 AST, инвентарь и распаковку. [Пакет и ограничения](../../platforms/webos/tools/README.md). Запуск Chromium 38/старых WebKit, polyfills и итоговая legacy-вёрстка не проверены; AST не означает runtime PASS.
- **Задачи:** MP-002, MP-011, MP-050 в [реестре](../MULTIPLATFORM_TASKS.md).

### MPT-005 Сохранять прямую сеть и честные ограничения

- **Суть:** Data/media plane отдельно, без обязательного proxy и передачи IPTV credentials третьим лицам.
- **Сценарий:** пользователь открывает свои источники на поддержанном устройстве и видит доступные функции и понятные ограничения.
- **Критерии приёмки:** Echo trace CORS/headers/redirect/auth/HTTP/TLS/timeout/cancel/gzip packaged app; невозможные UA/Referer сообщаются; local service только официальный.
- **Фаза:** P0; техническая дорожка M0–M4.
- **Статус:** 🟡
- **Сведения:** Android использует native сеть Repository; webOS — прямые streaming fetch/CORS с явным отказом неподдерживаемых заголовков. [Сетевые проверки и ограничения](../../platforms/webos/data/README.md). CORS/TLS/redirect/headers на физических LG/Samsung не проверены.
- **Задачи:** MP-003, MP-023, MP-024, MP-025, MP-064 в [реестре](../MULTIPLATFORM_TASKS.md).

### MPT-006 Импортировать большие источники с bounded памятью

- **Суть:** 100k каналов,150k VOD и большой XMLTV остаются; streaming не заменяется полной загрузкой.
- **Сценарий:** пользователь открывает свои источники на поддержанном устройстве и видит доступные функции и понятные ограничения.
- **Критерии приёмки:** Compressed/expanded размеры отдельно; bounded parse/gzip/batch/backpressure/cancel/rollback; Android <8MiB growth/256MiB tests не ослаблены; TV budgets измерены; unsafe import отказ до OOM.
- **Фаза:** P0; техническая дорожка M0–M4.
- **Статус:** 🟡
- **Сведения:** [webOS импорт](../../platforms/webos/data/README.md) ограничивает запись/ответ, ждёт IDB batches и сохраняет старое поколение при сбое. Большие целевые каталоги, compressed/expanded бюджеты и память TV не измерены; прежняя Android-приёмка не переносится на DOM/IPK.
- **Задачи:** MP-004, MP-020, MP-021, MP-022, MP-064 в [реестре](../MULTIPLATFORM_TASKS.md).

### MPT-007 Хранить каталоги, EPG и правки безопасно

- **Суть:** Android Room сохраняется; TV IDB после PoC; pages/windows вместо full scan.
- **Сценарий:** пользователь открывает свои источники на поддержанном устройстве и видит доступные функции и понятные ограничения.
- **Критерии приёмки:** Quota/crash/versionchange не стирают active generation/favorites/history; IDs/search совпадают corpus; SQLite не предполагается без official API.
- **Фаза:** P0; техническая дорожка M0–M4.
- **Статус:** 🟡
- **Сведения:** Room остаётся Android-хранилищем; [webOS IDB](../../platforms/webos/data/README.md) разделяет staging, active generation и пользовательские данные. Host rollback/quota-fault/migration проверки частичные; реальные квоты/падение процесса на LG и Android–TV–Android перенос не приняты.
- **Задачи:** MP-005, MP-026, MP-027, MP-028, MP-029, MP-063 в [реестре](../MULTIPLATFORM_TASKS.md).

### MPT-008 Управлять playback через capabilities

- **Суть:** Common intent/recovery/timers отдельно от engine/surface/tracks/lifecycle; недоступные функции объясняются.
- **Сценарий:** пользователь открывает свои источники на поддержанном устройстве и видит доступные функции и понятные ограничения.
- **Критерии приёмки:** Android/HTML5-LG/AVPlay adapters; HLS/TS/codec/DRM/tracks/offset/speed/seek/scaling/PiP/multistream матрица device/content; preview-fullscreen без нового open/prepare.
- **Фаза:** P3; техническая дорожка M0–M4.
- **Статус:** 🟡
- **Сведения:** [Общий player API](../qa/web-player-controls.md) связан с Android PlayerSession/Media3 и HTML5-LG adapter. Есть ограниченное phone evidence треков/позиции/lifecycle. Физические TV/кодеки/пульты и Samsung AVPlay не проверены; аппаратного паритета не заявлено.
- **Задачи:** MP-006, MP-032, MP-033, MP-034, MP-035, MP-044, MP-045 в [реестре](../MULTIPLATFORM_TASKS.md).

### MPT-009 Сохранить стиль и управление пультом

- **Суть:** Android UI остаётся; один DOM UI повторяет стиль и semantic actions.
- **Сценарий:** пользователь открывает свои источники на поддержанном устройстве и видит доступные функции и понятные ограничения.
- **Критерии приёмки:** Tokens/messages/icons без дрейфа, visible/restored focus,DPAD/Back/CH/IME/pointer,virtual lists/EPG/overlay/safe viewport; нет обязательных Menu/color/digits.
- **Фаза:** P1; техническая дорожка M0–M4.
- **Статус:** 🟡
- **Сведения:** [Пакет/навигация](../qa/web-design-parity.md), Live/EPG и восстановление фокуса имеют host evidence; DOM-расхождения с эталоном остаются открыты. [F75](../qa/web-ui-route-matrix.md): 24-channel landscape input-frame наблюдался, старый portrait/400 timeout не объяснён. Скорость ввода/EPG, process death и физический пульт не приняты. [F84: частично](../qa/web-ui-route-matrix.md#fervotv-84-compose-accessibility-до-input--частично): каталог 400/57 600 и Perf 001 в БД подтверждены; root приложения/45 узлов категорий получены, узла Perf 001 и element focus нет. Ограничение ширины forced-TV portrait согласуется с кодом; runtime ширина/фокус и native input не проверены. FERVOTV-85 (13.12.2026): [F85: частично](../qa/web-ui-route-matrix.md#fervotv-85-runtime-геометрия-compose-portrait--частично): runtime channelArea имеет constraints ширины 0 px и размер 0×1824 px; Perf 001 измерен/размещён 0×168 px, Compose isFocused=true при пустых visible bounds и отсутствии accessibility-узла. Вытеснение списка подтверждено на том же phone forced-TV portrait (360 dp); видимый input BLOCKED, DPAD/web 0. Production layout не исправлялся; input/EPG/пороги и hardware TV не приняты. FERVOTV-86 (13.12.2026): [portrait layout — частично, проверки заблокированы](../qa/web-ui-route-matrix.md#fervotv-86-portrait-layout--частично-проверки-заблокированы): LiveScreen использует существующую phone-раскладку при ширине менее 600 dp, сохраняя forced-TV, строки по умолчанию и chooser категорий/remote Back/поиск. Адресная регрессия 360 dp NORMAL + forced-TV добавлена, но host остановлен deadline 300 s до тестов (exit 124, 300.928 s). Новые bounds/visibility/focus и навигация не подтверждены; build/device не запускались после timeout. Статус не повышен; input/EPG/пороги/physical TV открыты. F86-V2, P1/A0: [доработка меню коллекций и проверка](../qa/web-ui-route-matrix.md#доработка-p1a0-и-назначение-f86-v2) вернула groupMenu выбранной группы по Menu/долгому OK. Компиляция PASS; три исходных host-метода PASS, включая narrow visible bounds/DPAD. Новый collection-метод проверил оба меню и Back, но завершился FAIL на возврате к каналу из-за неверного ключа в fixture. Fixture исправлен на фактический channel.key, без повторного запуска после stop; весь метод не принят. Device не запускался, реальные bounds/focus и input/EPG/пороги/hardware TV открыты; статус частично сохранён. F86-V3: [геометрический дефект подтверждён исправленным](../qa/web-ui-route-matrix.md#назначение-f86-v3-геометрия-подтверждена-итог-частично): четыре актуальных host-метода PASS по разрешённому сопоставлению 3+1 (одна коррекция прокрутки меню, production/общая fixture неизменны). На TECNO CH6i/API33/WebView158, portrait 360 dp forced-TV: channelArea 984×1320 px, Perf 001 984×216 px, оба видимы; Compose input focus и accessibility node input focus=true. Readiness COMPLETE без DPAD/web пары. Device попытка в целом PARTIAL из-за первичного restore MISMATCH; native input latency/EPG/пороги/hardware TV остаются открыты, статус частично сохранён.
- **Задачи:** MP-007, MP-037, MP-038, MP-039, MP-040, MP-041, MP-042, MP-043, MP-044, MP-045 в [реестре](../MULTIPLATFORM_TASKS.md).

### MPT-010 Выпускать платформы независимо по правилам магазинов

- **Суть:** Один repo,APK/AAB/IPK/WGT,signing/version/policies; аккаунты/заявки только с владельцем.
- **Сценарий:** пользователь открывает свои источники на поддержанном устройстве и видит доступные функции и понятные ограничения.
- **Критерии приёмки:** Play без sideload updater/permission; актуальный target,ABI/16KB; LG ACG/QA,Samsung author/privileges/Partner/groups; privacy/legal demo/reviewer instructions.
- **Фаза:** P0; техническая дорожка M0–M4.
- **Статус:** 🟡
- **Сведения:** Есть локальные независимые APK/IPK tooling и [проверенный инвентарь IPK](../../platforms/webos/tools/README.md). WGT, signing/store QA, кабинеты/публикация, ACG/privileges и политики платформ остаются не проверены; действия владельца отдельно.
- **Задачи:** MP-008, MP-009, MP-046, MP-047, MP-048, MP-049, MP-054, MP-055, MP-056 в [реестре](../MULTIPLATFORM_TASKS.md).

### MPT-011 Собирать и тестировать воспроизводимо

- **Суть:** Существующие unit/Room/Compose/device/Python/CI сохраняются; common/JS/contracts/release проверки добавляются.
- **Сценарий:** пользователь открывает свои источники на поддержанном устройстве и видит доступные функции и понятные ограничения.
- **Критерии приёмки:** Pinned deps/SDK,independent release manifest,secrets вне Git,SBOM/license,all-assets ES5/size/types; hardware/emulator/host evidence отдельно; old schemas/phases не удалены.
- **Фаза:** P0; техническая дорожка M0–M4.
- **Статус:** 🟡
- **Сведения:** Pinned tooling, ограниченные JS/Android проверки, инвентарь/хеши и [итог интеграции](../qa/web-ui-finalization.md) добавлены. [Upgrade evidence](../qa/web-ui-upgrade.md) и [F75 evidence](../qa/web-ui-route-matrix.md) сохраняются раздельно. Полный suite, release/hardware и статистически принятые perf-gates этим этапом не закрыты. [F84: частично](../qa/web-ui-route-matrix.md#fervotv-84-compose-accessibility-до-input--частично): одна сборка, 9 адресных host tests, один свежий Compose-only partial JSON с hashes/деревом/clocks; readiness FAIL, пары нет. После исходного restore mismatch отдельное чтение подтвердило совпадение файлов/содержимого/прав; причина первого расхождения открыта. Доработка A1 вернула прежнюю проекцию input-фокуса отдельно от diagnostic metadata; оба APK пересобраны (exit 0), новых device-попыток не было. Статус и runtime/input остатки не повышены. FERVOTV-85 (13.12.2026): [F85: частично](../qa/web-ui-route-matrix.md#fervotv-85-runtime-геометрия-compose-portrait--частично): 11 адресных host tests PASS, одна сборка пары APK exit 0 и одна Compose-only попытка (55.404 s, exit 1), source/APK/artifact hashes и fresh partial JSON сохранены. Первый reread при restore mismatch сохранён приватно byte-for-byte до diff/error; missing=59, hash=1, остальные различия=0, backup не менялся. Причина исторического F84 mismatch неизвестна; новый короткий префикс БД согласуется с гонкой restore/read, но механизм и окончательный профиль не подтверждены. Дополнительных device reads/restore не было; read-only сверка передана арбитру. Статус не повышен. После ревью P2/A2 первый reread сохраняется до разбора tar; при parse error остаются архив 0600, безопасный статус UNVERIFIED и cleanup error. [12 адресных host tests PASS](../qa/evidence/web-ui-input/2026-12-13-compose-geometry/rework-a2/checks.json) покрывают усечённые header/payload. Kotlin/APK и device не перепроверялись; прежние runtime/profile остатки и статус частично сохранены. FERVOTV-86 (13.12.2026): [ограниченная host-проверка — BLOCKED](../qa/web-ui-route-matrix.md#fervotv-86-portrait-layout--частично-проверки-заблокированы): сохранены hashes исходников, три точных --tests, init-script/лог и supervisor exit 124 / 300.928 s, cleanup_errors=[], live_descendants=[]. Выполнено 0 тестов, компиляция изменённого Kotlin не подтверждена; APK/device не запускались, повтор передан арбитру отдельным назначением. Предшествующая read-only F85-R1 сверка подтвердила 74/74 записей полного профиля (все различия=0, supervisor exit 0 / 0.77 s); это отдельное последующее чтение, первичный F85 missing=59/hash=1 и неизвестная причина остаются FAIL. Статус частично сохранён. F86-V2: [evidence](../qa/web-ui-route-matrix.md#доработка-p1a0-и-назначение-f86-v2) фиксирует отдельную компиляцию exit 0 / 269.696 s, один host exit 1 / 113.3 s с JUnit 4 выполнено: 3 PASS / 1 FAIL, cleanup_errors=[], live_descendants=[]. Прежний timeout остаётся 0 тестов. Хеши различают проверенный source и коррекцию fixture после FAIL: test source не перекомпилирован/не повторялся, production source неизменен. V2 остановлен на nonzero, build/device не запускались; новый остаток передан арбитру отдельно. Статус частично, прежний F85-R1 и первичный mismatch не переписаны. F86-V3: [новое evidence](../qa/web-ui-route-matrix.md#назначение-f86-v3-геометрия-подтверждена-итог-частично): incremental compile exit0/109.613s, первый host 3PASS/1FAIL exit1/79.779s, разрешённая адресная коррекция только collection-метода PASS exit0/124.215s; hashes трёх неизменных методов/общей fixture/production связывают четыре актуальных PASS. Одна сборка пары APK exit0/330.607s, подпись соответствует F85; одна Compose-only попытка supervisor exit1/38.075s при instrumentation OK и readiness COMPLETE. Первичный restore missing59/hash1 сохранён с собственным snapshot и первым reread 0600; окончательный профиль не подтверждён, новых чтений/restore нет. Истории V1/V2/F85/F85-R1 не переписаны; статус частично.
- **Задачи:** MP-013, MP-050, MP-051, MP-066, MP-067, MP-059 в [реестре](../MULTIPLATFORM_TASKS.md).

### MPT-012 Защищать секреты и переносить копии

- **Суть:** URL/logs/backup/DOM/JSON/XML/images — trust boundaries, backup совместим.
- **Сценарий:** пользователь открывает свои источники на поддержанном устройстве и видит доступные функции и понятные ограничения.
- **Критерии приёмки:** No-secret copy без sentinel даже в M3U/ckey/XMLTV; Android-TV-Android roundtrip/prevalidate/recovery; текущий ZIP не encrypted; XSS/DTD/size/bomb/CSP/redirect tests.
- **Фаза:** P5; техническая дорожка M0–M4.
- **Статус:** 🟡
- **Сведения:** [API источников](../qa/web-sources-api.md) выдаёт безопасные DTO, [webOS data](../../platforms/webos/data/README.md) изолирует аккаунты/историю и отказывает DTD/неподдерживаемой сети. [Upgrade](../qa/web-ui-upgrade.md) сохраняет синтетический профиль Android. Общий Android–TV–Android backup/security corpus не принят.
- **Задачи:** MP-018, MP-030, MP-052 в [реестре](../MULTIPLATFORM_TASKS.md).

### MPT-013 Работать без рекламного провайдера

- **Суть:** Optional монетизация,AdProvider intent/result; SDK/billing/consent отдельно.
- **Сценарий:** пользователь открывает свои источники на поддержанном устройстве и видит доступные функции и понятные ограничения.
- **Критерии приёмки:** No-provider/no-fill/offline/отказ consent не блокирует video;min21 сохранён,IPTV данные не передаются;store/country/payout/entitlement restore подтверждены до SDK.
- **Фаза:** P6; техническая дорожка M0–M4.
- **Статус:** ⬜
- **Сведения:** нет; документация подготовлена, реализация и hardware acceptance не выполнены
- **Задачи:** MP-036, MP-057, MP-058 в [реестре](../MULTIPLATFORM_TASKS.md).

### MPT-014 Не мигрировать до Go/No-Go

- **Суть:** Критические предположения изолированным PoC; owner утверждает решение и scope.
- **Сценарий:** пользователь открывает свои источники на поддержанном устройстве и видит доступные функции и понятные ограничения.
- **Критерии приёмки:** G1 runtime,G2 network,G3 memory/storage,G4 playback/remote,G5 store имеют evidence; план не реализация; каждый slice сохраняет Android с конкретными проверками/rollback.
- **Фаза:** P0; техническая дорожка M0–M4.
- **Статус:** 🟡
- **Сведения:** Go/No-Go не принят: [G1–G5 и остатки F75](../qa/web-ui-route-matrix.md) частичные/не проверены. F81 после F59 проверяет только input; input/decoded-first-frame/EPG/total-memory производительность не принята. Пороги и physical TV — manual F76 владельца; F79 сохраняет after-76/78/81. Merge и диагностическая PASS не включают сайт по умолчанию. [F84: частично](../qa/web-ui-route-matrix.md#fervotv-84-compose-accessibility-до-input--частично) отличает готовое окно/непустой каталог/root приложения от отсутствующего channel/focus accessibility; DPAD/web 0. Перед F79 остаётся подтвердить ширину/доступность списка и element focus, затем native input; Go/No-Go, G1–G5 и QA-UI-001 этим не закрыты. FERVOTV-85 (13.12.2026): [F85: частично](../qa/web-ui-route-matrix.md#fervotv-85-runtime-геометрия-compose-portrait--частично): нулевая runtime ширина channelArea и невидимый Perf 001 с реальным Compose focus подтверждены; visible channel readiness FAIL. Первый restore reread сохранён, mismatch не скрыт; stay-on/shared_prefs совпали, окончательное состояние полного профиля не проверено. Перед F79 остаются отдельная read-only сверка и назначение на portrait layout, затем разрешённый native input. G1–G5, QA-UI-001, пороги и hardware TV не закрыты. FERVOTV-86 (13.12.2026): [narrow layout — частично/не проверено](../qa/web-ui-route-matrix.md#fervotv-86-portrait-layout--частично-проверки-заблокированы): исправление и host-регрессия добавлены, проверка остановлена до тестов по deadline 300 s; build/device не запускались. F85-R1 отдельно подтвердил полный профиль на момент read-only сверки, не отменяя первого mismatch. После исправления ещё нужны положительные runtime bounds/видимый element focus, затем отдельно разрешённый native input. G1–G5, QA-UI-001, пороги, hardware TV, Go/No-Go и F79 этим не закрыты. F86-V2: [частично](../qa/web-ui-route-matrix.md#доработка-p1a0-и-назначение-f86-v2): компиляция и три host-регрессии PASS подтверждают narrow geometry/focus только на host; collection-метод FAIL, последующая коррекция fixture не проверена. Gate четырёх PASS не выполнен; APK/device не запускались, runtime bounds/видимый focus ещё не подтверждены. G1–G5, QA-UI-001, native input/performance, Go/No-Go, physical TV и F79 этим не закрыты. F86-V3: [частично](../qa/web-ui-route-matrix.md#назначение-f86-v3-геометрия-подтверждена-итог-частично): на реальном phone forced-TV подтверждены положительные bounds и видимый исходный element input focus, host четыре актуальных PASS и APK build PASS. Это закрывает узкий геометрический дефект, но не G1–G5/QA-UI-001 целиком: web/minimum TV, input/performance/пороги и hardware TV не приняты. Новый restore MISMATCH оставляет полный профиль после cleanup непроверенным; stay-on0→7→0 и остановка ресурсов подтверждены, отдельная read-only сверка передана арбитру. Фаза, Go/No-Go и F79 остаются открыты.
- **Задачи:** MP-010, MP-011, MP-012, MP-047, MP-050, MP-053, MP-059 в [реестре](../MULTIPLATFORM_TASKS.md).

## Итог интеграции FERVOTV-59

**Частично.** [Проверки объединённого изменения и открытый остаток](../qa/web-ui-finalization.md) дополняют evidence подзадач; merge не означает приёмку фазы. Release сохраняет `ENABLE_WEB_UI=false`; существующее debug/явное включение не расширяет опубликованную поддержку. Исходные F75 probe/pair не повторяются, диагностическая PASS малого landscape-профиля не объясняет portrait/400 timeout. F81 — отдельный input-only этап после F59; Compose-база F79 сохраняет after-76/78/81. Пороги, физические TV и Go/No-Go manual F76 остаются за владельцем.

## Применимость прежних требований

| Область | Android | LG/Samsung и будущая работа |
|---|---|---|
| SRC/LIVE/EPG/HOME/VOD P0–P2 | Статусы неизменны | Те же правила/fixtures, отдельные network/storage/UI; большой импорт только G3 |
| PLR P3 | Media3/FFmpeg и прежняя приёмка | Capabilities по model/content, нет обещания Android PCM/HDMI/PiP/multistream паритета |
| P4 источники/catch-up/reminders | Прежний backlog | Common DTO/provider windows; background reminders TV отдельно |
| P5 profiles/record/download/multiview/backup | Прежний backlog/schema history | Capabilities диска/lifecycle/decoder count; encrypted backup отдельно от нынешнего ZIP |
| P6 metadata/style/phone setup/update | Прежний backlog | Tokens/localization/правила общие; store updates вместо APK installer |
| QA-UI-001/physical TV | Старые phone/forcedTV/TV статусы | DOM/hardware сценарии добавляются, старая приёмка не переименовывается в web PASS |

14 MPT — сквозные технические требования. Исторические 220 функциональных P0–P6 не перенумерованы и не объявлены выполненными. Optional монетизация — planned scope; конкретные billing/provider implementations после коммерческого решения.
