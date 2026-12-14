# Fervo TV: подготовленные задачи мультиплатформенности

> Исторический план: ссылки на Android-код закреплены за срезом аудита `6bba66981067df726414d968b5ae59080a4b6bbe`. Текущее дерево — в [карте компонентов](spec/01-architecture.md).

Дата: **30.11.2026**. **Для утверждения; Issues не опубликованы, Projects не изменены.** Основание — [аудит](MULTIPLATFORM_AUDIT.md), требования [MP](spec/34-multiplatform.md). M0–M4 — технические дорожки внутри сохранённых P0–P6, не замена продуктовых фаз. Все карточки ⬜: документный аудит не закрывает будущую реализацию или hardware PoC.

## Сверка с GitHub

GitHub connector получил **22 открытых Issue**; gh project item-list получил **228/228 cards** [Project5](https://github.com/users/Divarion-D/projects/5). В названиях нет Tizen/webOS/Kotlin-JS/multiplatform задач; сверены тела открытых Issues и существующие feature IDs доски. Raw snapshot был сохранён только в /tmp/fervo-project5-audit.json. Перед публикацией повторить поиск конкретного scope: срез не доказывает отсутствие будущих дублей.

Существующие **#1, #5, #10, #17–#34** не клонировать. #10 — P1/EPG; #17–21 — P2/search/perf/backup acceptance; #22–29 — P3/audio/subtitles/screen/log/player controls; #30 — geometry/focus; #31 — offline/progress; #32 — Android physical TV; #33 — решение второго Android backend; #34 — сверка P0–P3. Пример ссылки: [#32](https://github.com/Divarion-D/FervoTV/issues/32). TV adapters и common controller не закрывают их acceptance автоматически. MP-018 — новый no-secret backup gap, #20 — проверка нынешнего backup. MP-046/047 — store/release требования сверх feature checks.

## Объём и выходы

| Дорожка | Задач | Связь с P0–P6 | Проверяемый результат |
|---|---:|---|---|
| M0 Исследование и PoC | 11 | P0 подготовка/P3 video | G1–G5, owner ADR |
| M1 Контракты и фундамент | 8 | P0/P5 backup security | reference corpus/common contracts без смены API |
| M2 Импорт и хранение | 17 | P0–P2 SRC/EPG/VOD/BAK | bounded imports, rollback, pages/search |
| M3 Контроллер и TV UI | 14 | P1–P3/P6 style | UI/engines/capabilities |
| M4 Проверка и выпуск | 17 | сквозная P0–P6 применимость | signed packages/hardware evidence/store dossiers |

Всего **67 задач**. Приоритеты: **P0: 18**, **P1: 46**, **P2: 3**. P0 в карточке — приоритет blocker, не продуктовая фаза P0. Сложность M — несколько связанных файлов; L — существенный adapter/исследование; это не оценка сроков.

## Условия исполнения и публикации

Пока владелец не утвердил архитектуру/план — **реализацию не начинать**. PoC тоже не запускался автоматически. MP-001/002 — рекомендуемые следующие действия после выбора владельца. Массовая реализация блокируется MP-011. MP-018/046 могут быть отдельно согласованы как Android security/store work без ожидания KMP.

В каждой карточке «существующие файлы» — evidence/read-only reference, **не совместное владение**. «Область изменений» — предлагаемые owned paths, ещё не созданные. Уточнить имена перед назначением. Запрещено менять соседние файлы, Room history, user data, тестовые thresholds. MP-031,060,061,062,063 последовательно подключают небольшие Android consumers; никакой задачи «перенести весь core» нет.

Обязательные проверки ниже — точечный минимум, а не полный suite. Следовать docs/TESTING.md: фильтр, hard deadline, один worker, существующие heap limits, locks/owned PID cleanup; после OOM/deadline не повторять до зелёного. Интеграционный release gate при необходимости назначает человек финальному ревью. Existing CI не ослабляется. Manual hardware требует реальный model/fw/serial и разрешение install; нет TV/account — BLOCKED. Документный отчёт spike может закончиться аргументированным FAIL/No-Go; реализация требует фактического PASS.

После отдельного разрешения публикация **только TaskHarbor task-source-cli bridge** по AGENTS.md: epic create с child @N, точные bodies через issue describe -f; manual карточки с manual, arbiter самовольно не ставить. Здесь локальные MP ID, реальные FERVOTV keys связать таблицей после создания. Команды сейчас не выполнять. Labels: platform:android/webos/tizen, type:spike/refactor/feature/test/build/ci/security/docs, priority:P0/P1/P2, manual и только wave<N>. Milestones M0–M4 предложены, существующие не переименовывать. Каждая публикуемая карточка наследует эти ограничения; полное тело включает критерии/обязательно/пропустить.

## Граф зависимостей и критический путь

Полный DAG ниже. По техническим зависимостям длинная обязательная цепь: MP-002→003→004→010→011→012→013→014→019→imports/storage→064→039→048/049→053→055/056→059. Без календарных оценок нельзя математически назвать единственный самый длинный путь; административный MP-001/Partner и аппаратные MP-010/053/065 способны доминировать. Android channel46/47 независим от KMP после reference12; монетизация не блокирует бесплатный выпуск.

~~~mermaid
graph TD
  MP001["MP-001"]
  MP002["MP-002"]
  MP002 --> MP003
  MP002 --> MP004
  MP003 --> MP004
  MP002 --> MP005
  MP003 --> MP006
  MP002 --> MP007
  MP002 --> MP008
  MP002 --> MP009
  MP004 --> MP010
  MP005 --> MP010
  MP006 --> MP010
  MP007 --> MP010
  MP008 --> MP010
  MP009 --> MP010
  MP001 --> MP011
  MP010 --> MP011
  MP011 --> MP012
  MP012 --> MP013
  MP013 --> MP014
  MP014 --> MP015
  MP014 --> MP016
  MP015 --> MP016
  MP014 --> MP017
  MP012 --> MP018
  MP014 --> MP019
  MP017 --> MP019
  MP018 --> MP019
  MP015 --> MP020
  MP019 --> MP020
  MP019 --> MP021
  MP016 --> MP022
  MP019 --> MP022
  MP019 --> MP023
  MP003 --> MP024
  MP019 --> MP024
  MP004 --> MP025
  MP024 --> MP025
  MP005 --> MP026
  MP019 --> MP026
  MP026 --> MP027
  MP016 --> MP027
  MP026 --> MP028
  MP017 --> MP028
  MP015 --> MP029
  MP026 --> MP029
  MP018 --> MP030
  MP019 --> MP030
  MP028 --> MP030
  MP020 --> MP031
  MP021 --> MP031
  MP022 --> MP031
  MP023 --> MP031
  MP016 --> MP031
  MP017 --> MP031
  MP019 --> MP031
  MP017 --> MP032
  MP019 --> MP032
  MP032 --> MP033
  MP006 --> MP034
  MP032 --> MP034
  MP006 --> MP035
  MP032 --> MP035
  MP019 --> MP036
  MP014 --> MP037
  MP007 --> MP038
  MP019 --> MP038
  MP037 --> MP038
  MP024 --> MP039
  MP028 --> MP039
  MP030 --> MP039
  MP038 --> MP039
  MP064 --> MP039
  MP026 --> MP040
  MP028 --> MP040
  MP038 --> MP040
  MP032 --> MP040
  MP027 --> MP041
  MP038 --> MP041
  MP026 --> MP042
  MP028 --> MP042
  MP038 --> MP042
  MP032 --> MP042
  MP028 --> MP043
  MP029 --> MP043
  MP038 --> MP043
  MP032 --> MP044
  MP038 --> MP044
  MP034 --> MP045
  MP035 --> MP045
  MP038 --> MP045
  MP012 --> MP046
  MP046 --> MP047
  MP008 --> MP048
  MP025 --> MP048
  MP034 --> MP048
  MP045 --> MP048
  MP039 --> MP048
  MP040 --> MP048
  MP041 --> MP048
  MP042 --> MP048
  MP043 --> MP048
  MP044 --> MP048
  MP009 --> MP049
  MP035 --> MP049
  MP045 --> MP049
  MP039 --> MP049
  MP040 --> MP049
  MP041 --> MP049
  MP042 --> MP049
  MP043 --> MP049
  MP044 --> MP049
  MP063 --> MP050
  MP033 --> MP050
  MP037 --> MP050
  MP038 --> MP050
  MP064 --> MP050
  MP047 --> MP051
  MP050 --> MP051
  MP020 --> MP052
  MP021 --> MP052
  MP022 --> MP052
  MP024 --> MP052
  MP025 --> MP052
  MP030 --> MP052
  MP039 --> MP052
  MP044 --> MP052
  MP048 --> MP053
  MP052 --> MP053
  MP040 --> MP053
  MP041 --> MP053
  MP042 --> MP053
  MP043 --> MP053
  MP044 --> MP053
  MP045 --> MP053
  MP001 --> MP054
  MP047 --> MP054
  MP018 --> MP054
  MP001 --> MP055
  MP048 --> MP055
  MP053 --> MP055
  MP001 --> MP056
  MP049 --> MP056
  MP065 --> MP056
  MP036 --> MP057
  MP046 --> MP057
  MP054 --> MP057
  MP036 --> MP058
  MP054 --> MP058
  MP055 --> MP058
  MP056 --> MP058
  MP051 --> MP059
  MP066 --> MP059
  MP067 --> MP059
  MP053 --> MP059
  MP065 --> MP059
  MP054 --> MP059
  MP055 --> MP059
  MP056 --> MP059
  MP020 --> MP060
  MP031 --> MP060
  MP021 --> MP061
  MP060 --> MP061
  MP022 --> MP062
  MP061 --> MP062
  MP016 --> MP063
  MP029 --> MP063
  MP062 --> MP063
  MP020 --> MP064
  MP021 --> MP064
  MP022 --> MP064
  MP024 --> MP064
  MP025 --> MP064
  MP026 --> MP064
  MP027 --> MP064
  MP028 --> MP064
  MP049 --> MP065
  MP052 --> MP065
  MP040 --> MP065
  MP041 --> MP065
  MP042 --> MP065
  MP043 --> MP065
  MP044 --> MP065
  MP045 --> MP065
  MP048 --> MP066
  MP050 --> MP066
  MP049 --> MP067
  MP050 --> MP067
~~~

Предложение упаковки для TaskHarbor: небольшие эпики, 2–5 независимых children в волне; одиночные фундаментальные/manual gates — отдельные задачи. Межэпиковый predecessor должен войти в master, затем after-<реальный ключ>. Не ставить всем wave1 и не запускать агентов из корня.

| Эпика / gate | Волны внутри эпики |
|---|---|
| По отдельности | MP-001 manual; MP-002 spike; MP-010/011 manual после зависимостей; MP-012→013→014 фундамент |
| PoC после002 | wave1:003,005,007,008,009 (5 отдельных dirs); wave2:004,006; затем manual010 |
| Чистые правила после014 | wave1:015,017; wave2:016,018; затем019 contract gate; 018 можно ускорить отдельно после012 |
| Импорт после019 | wave1:020,021,022,023,024; wave2:025,026; wave3:027,028,029; затем030 и064 отдельно по DAG |
| Android bindings | 031→060→061→062→063 последовательные задачи, только свой consumer |
| Playback после019/017 | wave1:032,036; wave2:033,034,035 (Android/LG/Samsung файлы раздельны) |
| UI | 037→038 фундамент; wave1:040,041,042,043,044 после их storage/controller; 039 и045 отдельно после prerequisites |
| Android store | 046→047 отдельно; не ждут Smart TV реализации |
| Выпуск | wave1:048,049,050 после своих prerequisites; 052 отдельно после imports/UI; 053 LG manual и065 Samsung manual; 051 common/Android release gate;066 и067 независимые TV workflows; wave2:054,055,056 manual после своих prerequisites;059 final docs |
| Монетизация | 057 implementation только после одобрения сети;058 manual commercial/billing decision |

Параллельность в таблице — предложение на утверждение, не изменение нынешней одной активной очереди Project5. Конфликтующий owned path разделить на волны **до** назначения. Manual child не поручать агенту вместо человека.

## Карточки

### MP-001 Подтвердить магазины, регионы и доступные TV

- **Тип / приоритет / платформа:** manual / P0 / все. **Фаза:** M0 Исследование и PoC. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Закрытые Console и отсутствие оборудования. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Подтвердить магазины, регионы и доступные TV; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** docs/MULTIPLATFORM_AUDIT.md. **Связанные компоненты:** owner gate, документация, выпуск.
- **Существующие файлы / evidence:** [docs/MULTIPLATFORM_WEBOS.md](../docs/MULTIPLATFORM_WEBOS.md); [docs/MULTIPLATFORM_TIZEN.md](../docs/MULTIPLATFORM_TIZEN.md).
- **Зависимости:** нет; требуется отдельная авторизация начала. **Требования спецификации:** MPT-001, MPT-002, MPT-010 (это IDs требований, не задач).
- **Критерии приёмки:** Письменные new/update model groups, Partner/РФ/fees и model/fw доступного hardware; неизвестное BLOCKED.
- **Проверки — обязательно:** Сверка ответов и официальных правил, без аккаунтов/заявок. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Закрытые Console и отсутствие оборудования; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-002 Запустить конечный Kotlin/JS ES5 bundle

- **Тип / приоритет / платформа:** spike / P0 / LG/Samsung. **Фаза:** M0 Исследование и PoC. **Сложность:** L. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Полифилы не исправляют Regex semantics. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Запустить конечный Kotlin/JS ES5 bundle; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** poc/multiplatform/runtime/**. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [core/src/main/java/app/iptvplayer/core/source/Titles.kt](../core/src/main/java/app/iptvplayer/core/source/Titles.kt).
- **Зависимости:** нет; требуется отдельная авторизация начала. **Требования спецификации:** MPT-003, MPT-004 (это IDs требований, не задач).
- **Критерии приёмки:** Compiler/runtime/deps pinned; весь final bundle ES5, coroutine cancel/timer/serialization/Unicode/Long/UI без ESM/dynamic import/Wasm, raw/gzip sizes.
- **Проверки — обязательно:** AST всех assets, golden runtime на legacy engine; hardware отдельно. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Полифилы не исправляют Regex semantics; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-003 Проверить прямую сеть API и video

- **Тип / приоритет / платформа:** spike / P0 / LG/Samsung. **Фаза:** M0 Исследование и PoC. **Сложность:** L. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Browser forbidden headers, старый TLS. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Проверить прямую сеть API и video; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** poc/multiplatform/network/**. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [core/src/main/java/app/iptvplayer/core/net/Http.kt](../core/src/main/java/app/iptvplayer/core/net/Http.kt).
- **Зависимости:** MP-002. **Требования спецификации:** MPT-005 (это IDs требований, не задач).
- **Критерии приёмки:** Echo видит UA/Referer/custom/auth отдельно у API/HLS segments; packaged vs hosted CORS/TLS/SNI/HTTP/redirect/cancel записаны.
- **Проверки — обязательно:** Synthetic endpoints и redacted server trace. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Browser forbidden headers, старый TLS; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-004 Проверить большой потоковый импорт

- **Тип / приоритет / платформа:** spike / P0 / LG/Samsung. **Фаза:** M0 Исследование и PoC. **Сложность:** L. **Статус:** ⬜.
- **Проблема / техническое обоснование:** XHR и Worker сами не дают streaming. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Проверить большой потоковый импорт; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** poc/multiplatform/import/**. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [core/src/main/java/app/iptvplayer/core/source/xtream/Xtream.kt](../core/src/main/java/app/iptvplayer/core/source/xtream/Xtream.kt).
- **Зависимости:** MP-002, MP-003. **Требования спецификации:** MPT-006 (это IDs требований, не задач).
- **Критерии приёмки:** 100k M3U/Xtream и >=300MB expanded XMLTV имеют bounded путь; gzip sizes и records совпадают, без полной input string; аргументированный No-Go допустим.
- **Проверки — обязательно:** 1k/10k/100k ступени, chunk/truncated/gzip bomb/peak/cancel. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** XHR и Worker сами не дают streaming; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-005 Проверить IndexedDB на quota и crash

- **Тип / приоритет / платформа:** spike / P0 / LG/Samsung. **Фаза:** M0 Исследование и PoC. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Firmware IDB и eviction. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Проверить IndexedDB на quota и crash; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** poc/multiplatform/storage/**. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [core/src/main/java/app/iptvplayer/core/db/PlaylistStore.kt](../core/src/main/java/app/iptvplayer/core/db/PlaylistStore.kt).
- **Зависимости:** MP-002. **Требования спецификации:** MPT-007 (это IDs требований, не задач).
- **Критерии приёмки:** Indexes/pages/batches работают; versionchange/quota/abort/restart не стирают catalog/user data.
- **Проверки — обязательно:** Quota fault, kill at batch/commit, reopen/search. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Firmware IDB и eviction; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-006 Проверить HLS, TS и непрерывное preview

- **Тип / приоритет / платформа:** spike / P0 / LG/Samsung. **Фаза:** M0 Исследование и PoC. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Video plane/кодеки/DRM/model. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Проверить HLS, TS и непрерывное preview; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** poc/multiplatform/video/**. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [app-tv/src/main/java/app/iptvplayer/ui/LiveScreen.kt](https://github.com/Divarion-D/FervoTV/blob/6bba66981067df726414d968b5ae59080a4b6bbe/app-tv/src/main/java/app/iptvplayer/ui/LiveScreen.kt).
- **Зависимости:** MP-003. **Требования спецификации:** MPT-008 (это IDs требований, не задач).
- **Критерии приёмки:** HLS/direct TS/switches/tracks/overlay и preview-fullscreen на одном engine/open, capabilities по model.
- **Проверки — обязательно:** Server request counter/timeline + реальные synthetic codecs. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Video plane/кодеки/DRM/model; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-007 Проверить лёгкий DOM UI и пульт

- **Тип / приоритет / платформа:** spike / P0 / LG/Samsung. **Фаза:** M0 Исследование и PoC. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Старый CSS/Smart Remote без цифр. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Проверить лёгкий DOM UI и пульт; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** poc/multiplatform/ui/**. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [app-tv/src/main/java/app/iptvplayer/Input.kt](https://github.com/Divarion-D/FervoTV/blob/6bba66981067df726414d968b5ae59080a4b6bbe/app-tv/src/main/java/app/iptvplayer/Input.kt).
- **Зависимости:** MP-002. **Требования спецификации:** MPT-009 (это IDs требований, не задач).
- **Критерии приёмки:** List/EPG/popup с focus restore, DPAD/Back/IME/CH/Magic pointer; bounded DOM; overlay вместе с MP-006.
- **Проверки — обязательно:** Focus/virtualization assertions и physical vs injected input. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Старый CSS/Smart Remote без цифр; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-008 Упаковать и обновить PoC IPK

- **Тип / приоритет / платформа:** spike / P0 / LG. **Фаза:** M0 Исследование и PoC. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Developer Mode expiry/Node0.12/ACG. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Упаковать и обновить PoC IPK; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** poc/multiplatform/webos/**. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [docs/MULTIPLATFORM_WEBOS.md](../docs/MULTIPLATFORM_WEBOS.md).
- **Зависимости:** MP-002. **Требования спецификации:** MPT-010 (это IDs требований, не задач).
- **Критерии приёмки:** Pinned CLI, appinfo/ACG, install/launch/update той же identity сохраняет IDB.
- **Проверки — обязательно:** Manifest/package checks и developer TV update. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Developer Mode expiry/Node0.12/ACG; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-009 Подписать и обновить PoC WGT

- **Тип / приоритет / платформа:** spike / P0 / Samsung. **Фаза:** M0 Исследование и PoC. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Старые extensions и сертификаты. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Подписать и обновить PoC WGT; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** poc/multiplatform/tizen/**. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [docs/MULTIPLATFORM_TIZEN.md](../docs/MULTIPLATFORM_TIZEN.md).
- **Зависимости:** MP-002. **Требования спецификации:** MPT-010 (это IDs требований, не задач).
- **Критерии приёмки:** Author/distributor/DUID вне Git; sign/install/launch/update сохраняет IDB и identity.
- **Проверки — обязательно:** Package/signature/privileges и TV update. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Старые extensions и сертификаты; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-010 Измерить PoC на старых телевизорах

- **Тип / приоритет / платформа:** manual / P0 / LG/Samsung. **Фаза:** M0 Исследование и PoC. **Сложность:** L. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Нет TV/доступа к RSS, OOM stop. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Измерить PoC на старых телевизорах; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** poc/multiplatform/reports/**. **Связанные компоненты:** owner gate, документация, выпуск.
- **Существующие файлы / evidence:** [docs/MULTIPLATFORM_AUDIT.md](../docs/MULTIPLATFORM_AUDIT.md).
- **Зависимости:** MP-004, MP-005, MP-006, MP-007, MP-008, MP-009. **Требования спецификации:** MPT-006, MPT-008, MPT-009, MPT-014 (это IDs требований, не задач).
- **Критерии приёмки:** Per model/fw cold/focus/import/heap/RSS/switch/size p95 и G1-G4 PASS/FAIL/BLOCKED; emulator отдельно.
- **Проверки — обязательно:** Bounded hardware методика из аудита, raw logs/hash. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Нет TV/доступа к RSS, OOM stop; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-011 Утвердить ADR и границы выпуска

- **Тип / приоритет / платформа:** manual / P0 / все. **Фаза:** M0 Исследование и PoC. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Раннее дорогое решение до доказательств. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Утвердить ADR и границы выпуска; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** docs/MULTIPLATFORM_AUDIT.md. **Связанные компоненты:** owner gate, документация, выпуск.
- **Существующие файлы / evidence:** [docs/spec/01-architecture.md](../docs/spec/01-architecture.md).
- **Зависимости:** MP-001, MP-010. **Требования спецификации:** MPT-001, MPT-002, MPT-004 (это IDs требований, не задач).
- **Критерии приёмки:** Владелец выбрал KMP или TS fallback, baseline, budgets/headers/XMLTV limits; G1-G5; массовый перенос разрешён отдельно.
- **Проверки — обязательно:** Сверка PoC/ответов, протокол решения. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Раннее дорогое решение до доказательств; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-012 Зафиксировать Android reference corpus

- **Тип / приоритет / платформа:** test / P0 / Android. **Фаза:** M1 Контракты и фундамент. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Dirty baseline и исторический PASS. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Зафиксировать Android reference corpus; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** core/src/test/resources/multiplatform-reference/**. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [core/src/test/java/app/iptvplayer/core/db/MigrationTest.kt](../core/src/test/java/app/iptvplayer/core/db/MigrationTest.kt).
- **Зависимости:** MP-011. **Требования спецификации:** MPT-001, MPT-014 (это IDs требований, не задач).
- **Критерии приёмки:** Keys/order/search/backup/schema fixtures привязаны к SHA, без повышения текущих статусов.
- **Проверки — обязательно:** Только затронутые fixture-producing tests. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Dirty baseline и исторический PASS; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-013 Добавить минимальный shared JVM/JS build

- **Тип / приоритет / платформа:** build / P1 / все. **Фаза:** M1 Контракты и фундамент. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Kotlin/AGP/minSdk/dependency compatibility. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Добавить минимальный shared JVM/JS build; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** shared/build.gradle.kts; settings.gradle.kts; build.gradle.kts. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [settings.gradle.kts](../settings.gradle.kts); [build.gradle.kts](../build.gradle.kts).
- **Зависимости:** MP-012. **Требования спецификации:** MPT-003, MPT-011 (это IDs требований, не задач).
- **Критерии приёмки:** Один shared JVM/JS target, pinned deps, pure fixture обоих targets; min21/core facade сохранены.
- **Проверки — обязательно:** Один common fixture и compile Android callers. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Kotlin/AGP/minSdk/dependency compatibility; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-014 Выделить модели и коды ошибок

- **Тип / приоритет / платформа:** refactor / P1 / все. **Фаза:** M1 Контракты и фундамент. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Long/nullability/collections bridge. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Выделить модели и коды ошибок; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** shared/src/commonMain/kotlin/model/**; shared/src/jsMain/kotlin/Exports.kt. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** core/src/main/java/app/iptvplayer/core/model; [core/src/main/java/app/iptvplayer/core/CoreException.kt](../core/src/main/java/app/iptvplayer/core/CoreException.kt).
- **Зависимости:** MP-013. **Требования спецификации:** MPT-003 (это IDs требований, не задач).
- **Критерии приёмки:** Plain DTO, stable string IDs, safe Number boundary и проверяемые d.ts, без платформенных типов/смены ключей.
- **Проверки — обязательно:** DTO/key JVM+JS golden + TS compile exports. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Long/nullability/collections bridge; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-015 Перенести правила названий и поиска

- **Тип / приоритет / платформа:** refactor / P1 / все. **Фаза:** M1 Контракты и фундамент. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Разные Regex dialects. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Перенести правила названий и поиска; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** shared/src/commonMain/kotlin/titles/**. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [core/src/main/java/app/iptvplayer/core/source/Titles.kt](../core/src/main/java/app/iptvplayer/core/source/Titles.kt).
- **Зависимости:** MP-014. **Требования спецификации:** MPT-003, MPT-004 (это IDs требований, не задач).
- **Критерии приёмки:** Regex/Unicode/lookbehind эквивалентны corpus, ё/е/числа/эпизоды не изменены.
- **Проверки — обязательно:** Titles golden JVM+JS+legacy runtime. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Разные Regex dialects; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-016 Перенести EPG и logo matching

- **Тип / приоритет / платформа:** refactor / P1 / все. **Фаза:** M1 Контракты и фундамент. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Смена приоритетов и stable IDs. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Перенести EPG и logo matching; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** shared/src/commonMain/kotlin/matching/**. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [core/src/main/java/app/iptvplayer/core/logos/LogoIndex.kt](../core/src/main/java/app/iptvplayer/core/logos/LogoIndex.kt); core/src/main/java/app/iptvplayer/core/epg.
- **Зависимости:** MP-014, MP-015. **Требования спецификации:** MPT-003 (это IDs требований, не задач).
- **Критерии приёмки:** Без Room DTO/Android image IO; tvg-id/name приоритет и time windows сохранены.
- **Проверки — обязательно:** EpgMatch/Logo golden/timezones. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Смена приоритетов и stable IDs; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-017 Выделить настройки, команды и часы

- **Тип / приоритет / платформа:** refactor / P1 / все. **Фаза:** M1 Контракты и фундамент. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Wall clock vs monotonic и suspend. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Выделить настройки, команды и часы; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** shared/src/commonMain/kotlin/policy/**. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [core/src/main/java/app/iptvplayer/core/Defaults.kt](../core/src/main/java/app/iptvplayer/core/Defaults.kt); core/src/main/java/app/iptvplayer/core/input.
- **Зависимости:** MP-014. **Требования спецификации:** MPT-003, MPT-009 (это IDs требований, не задач).
- **Критерии приёмки:** Defaults/actions/refresh/watch/resume rules без SharedPreferences/KeyEvent; injected monotonic clock.
- **Проверки — обязательно:** Refresh/WatchTimer/Watching/Remote golden/cancel. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Wall clock vs monotonic и suspend; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-018 Исключить секреты из копии без пароля

- **Тип / приоритет / платформа:** security / P0 / Android/формат. **Фаза:** M1 Контракты и фундамент. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Нельзя redact ключ и потерять favorites; #20 это acceptance старого backup. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Исключить секреты из копии без пароля; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** core/src/main/java/app/iptvplayer/core/backup/SettingsFile.kt; core/src/test/java/app/iptvplayer/core/backup/SettingsFileTest.kt. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [core/src/main/java/app/iptvplayer/core/backup/SettingsFile.kt](../core/src/main/java/app/iptvplayer/core/backup/SettingsFile.kt).
- **Зависимости:** MP-012. **Требования спецификации:** MPT-012 (это IDs требований, не задач).
- **Критерии приёмки:** M3U URL/ckey/XMLTV sentinel не попадают в no-secret copy, links сохраняются либо явный rebind, старые копии читаются.
- **Проверки — обязательно:** Adversarial URL/path/query/passwordMissing и roundtrip. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Нельзя redact ключ и потерять favorites; #20 это acceptance старого backup; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-019 Закрепить общие контракты и fixtures

- **Тип / приоритет / платформа:** test / P1 / все. **Фаза:** M1 Контракты и фундамент. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Избыточные интерфейсы и leaking types. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Закрепить общие контракты и fixtures; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** shared/src/commonTest/resources/contracts/**; shared/src/commonMain/kotlin/contracts/**. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [core/src/test/java/app/iptvplayer/core/backup/SettingsFileTest.kt](../core/src/test/java/app/iptvplayer/core/backup/SettingsFileTest.kt); [tools/media-test-server.py](../tools/media-test-server.py).
- **Зависимости:** MP-014, MP-017, MP-018. **Требования спецификации:** MPT-003, MPT-007, MPT-012, MPT-014 (это IDs требований, не задач).
- **Критерии приёмки:** Page/cursor/generation/ByteSource/backup/capabilities по реальным consumers, error taxonomy общая.
- **Проверки — обязательно:** Schema + JVM/JS contract corpus. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Избыточные интерфейсы и leaking types; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-020 Перенести M3U с bounded chunk input

- **Тип / приоритет / платформа:** refactor / P1 / все. **Фаза:** M2 Импорт и хранение. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Split UTF8/огромная строка. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Перенести M3U с bounded chunk input; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** shared/src/commonMain/kotlin/m3u/**. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [core/src/main/java/app/iptvplayer/core/source/m3u/M3uParser.kt](../core/src/main/java/app/iptvplayer/core/source/m3u/M3uParser.kt).
- **Зависимости:** MP-015, MP-019. **Требования спецификации:** MPT-003, MPT-006 (это IDs требований, не задач).
- **Критерии приёмки:** BOM/CRLF/quoted attrs/headers/relative URL сохранены, запись sink, лимит строки и cancel.
- **Проверки — обязательно:** M3uParser/M3uStream golden/chunk100k. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Split UTF8/огромная строка; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-021 Перенести Xtream JSON потоковыми записями

- **Тип / приоритет / платформа:** refactor / P1 / все. **Фаза:** M2 Импорт и хранение. **Сложность:** L. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Serialization DOM API не streaming. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Перенести Xtream JSON потоковыми записями; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** shared/src/commonMain/kotlin/xtream/**. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [core/src/main/java/app/iptvplayer/core/source/xtream/Xtream.kt](../core/src/main/java/app/iptvplayer/core/source/xtream/Xtream.kt); [core/src/main/java/app/iptvplayer/core/source/xtream/XtreamLibrary.kt](../core/src/main/java/app/iptvplayer/core/source/xtream/XtreamLibrary.kt).
- **Зависимости:** MP-019. **Требования спецификации:** MPT-003, MPT-005, MPT-006 (это IDs требований, не задач).
- **Критерии приёмки:** Live/VOD/episodes auth/malformed/schema outputs сохранены без полного дерева; limits/depth.
- **Проверки — обязательно:** Xtream golden/truncated/deep/chunk boundaries. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Serialization DOM API не streaming; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-022 Перенести bounded XMLTV и gzip adapter

- **Тип / приоритет / платформа:** refactor / P1 / все. **Фаза:** M2 Импорт и хранение. **Сложность:** L. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Legacy streaming/gzip implementation. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Перенести bounded XMLTV и gzip adapter; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** shared/src/commonMain/kotlin/xmltv/**. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** core/src/main/java/app/iptvplayer/core/epg/Xmltv.kt.
- **Зависимости:** MP-016, MP-019. **Требования спецификации:** MPT-003, MPT-006 (это IDs требований, не задач).
- **Критерии приёмки:** Только нужные каналы/окно, incremental XML без DTD/внешних entities; bounded gzip, нет двойной распаковки; нынешняя partial/damaged семантика EpgStore сохранена с fixtures.
- **Проверки — обязательно:** XMLTV/timezone/gzip/truncated/entity/oversize corpus. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Legacy streaming/gzip implementation; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-023 Сохранить Android HTTP за adapter

- **Тип / приоритет / платформа:** refactor / P1 / Android. **Фаза:** M2 Импорт и хранение. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Redirect secrets и blocking cancel. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Сохранить Android HTTP за adapter; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** core/src/main/java/app/iptvplayer/core/net/Http.kt; core/src/test/java/app/iptvplayer/core/net/HttpTest.kt. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [core/src/main/java/app/iptvplayer/core/net/Http.kt](../core/src/main/java/app/iptvplayer/core/net/Http.kt).
- **Зависимости:** MP-019. **Требования спецификации:** MPT-001, MPT-005 (это IDs требований, не задач).
- **Критерии приёмки:** IO hidden, timeout/cancel/redirect/auth/headers совместимы с callers.
- **Проверки — обязательно:** Focused HttpTest echo/redirect/abort+compile. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Redirect secrets и blocking cancel; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-024 Реализовать web transport capabilities

- **Тип / приоритет / платформа:** feature / P1 / LG/Samsung. **Фаза:** M2 Импорт и хранение. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Packaged origin не desktop origin. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Реализовать web transport capabilities; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** web/src/adapters/transport/**. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [core/src/main/java/app/iptvplayer/core/net/Http.kt](../core/src/main/java/app/iptvplayer/core/net/Http.kt).
- **Зависимости:** MP-003, MP-019. **Требования спецификации:** MPT-005, MPT-006 (это IDs требований, не задач).
- **Критерии приёмки:** Fetch/XHR по фактическим возможностям, невозможный header typed error; no full-XMLTV fallback; backpressure.
- **Проверки — обязательно:** CORS/mixed-content/header/cancel controlled tests. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Packaged origin не desktop origin; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-025 Добавить LG service только при необходимости

- **Тип / приоритет / платформа:** feature / P1 / LG. **Фаза:** M2 Импорт и хранение. **Сложность:** L. **Статус:** ⬜.
- **Проблема / техническое обоснование:** ACG/store/TLS, нет native addons или внешнего proxy. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Добавить LG service только при необходимости; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** platforms/webos/service/**. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [docs/MULTIPLATFORM_WEBOS.md](../docs/MULTIPLATFORM_WEBOS.md).
- **Зависимости:** MP-004, MP-024. **Требования спецификации:** MPT-005, MPT-006 (это IDs требований, не задач).
- **Критерии приёмки:** Если G2/G3 требует: official Node stream import/bounded IPC/lifetime; иначе документированное отсутствие service.
- **Проверки — обязательно:** Node0.12 compatibility/large import/IPC fault. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** ACG/store/TLS, нет native addons или внешнего proxy; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-026 Хранить каталоги IndexedDB поколениями

- **Тип / приоритет / платформа:** feature / P1 / LG/Samsung. **Фаза:** M2 Импорт и хранение. **Сложность:** L. **Статус:** ⬜.
- **Проблема / техническое обоснование:** IDB auto-close через async gap. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Хранить каталоги IndexedDB поколениями; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** web/src/storage/catalog/**. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [core/src/main/java/app/iptvplayer/core/db/PlaylistStore.kt](../core/src/main/java/app/iptvplayer/core/db/PlaylistStore.kt); [core/src/main/java/app/iptvplayer/core/db/LibraryStore.kt](../core/src/main/java/app/iptvplayer/core/db/LibraryStore.kt).
- **Зависимости:** MP-005, MP-019. **Требования спецификации:** MPT-007 (это IDs требований, не задач).
- **Критерии приёмки:** Channels/categories/VOD/series indexes/pages/batch txn/commit pointer, quota/abort не меняют active generation.
- **Проверки — обязательно:** Catalog contracts/100k/quota/reopen. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** IDB auto-close через async gap; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-027 Хранить EPG окнами и индексами

- **Тип / приоритет / платформа:** feature / P1 / LG/Samsung. **Фаза:** M2 Импорт и хранение. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Объём/долгий upgrade. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Хранить EPG окнами и индексами; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** web/src/storage/epg/**. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [core/src/main/java/app/iptvplayer/core/db/EpgStore.kt](../core/src/main/java/app/iptvplayer/core/db/EpgStore.kt).
- **Зависимости:** MP-026, MP-016. **Требования спецификации:** MPT-007 (это IDs требований, не задач).
- **Критерии приёмки:** Airing/schedule/window/shift/priority по channel/time без full scan, bounded expiry.
- **Проверки — обязательно:** EpgStore contracts/timezones/quota/window. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Объём/долгий upgrade; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-028 Отделить пользовательские данные от кеша TV

- **Тип / приоритет / платформа:** feature / P1 / LG/Samsung. **Фаза:** M2 Импорт и хранение. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Source identity/защита credentials. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Отделить пользовательские данные от кеша TV; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** web/src/storage/user/**. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [core/src/main/java/app/iptvplayer/core/db/UserStore.kt](../core/src/main/java/app/iptvplayer/core/db/UserStore.kt); [core/src/main/java/app/iptvplayer/core/db/LibraryUser.kt](../core/src/main/java/app/iptvplayer/core/db/LibraryUser.kt).
- **Зависимости:** MP-026, MP-017. **Требования спецификации:** MPT-007 (это IDs требований, не задач).
- **Критерии приёмки:** Favorites/collections/history/resume/edits/settings/sources переживают refresh/restart; in-memory secret mode; versioned migrations.
- **Проверки — обязательно:** UserStore/LibraryUser contracts и cache deletion. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Source identity/защита credentials; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-029 Добавить переносимый поисковый индекс

- **Тип / приоритет / платформа:** feature / P1 / LG/Samsung. **Фаза:** M2 Импорт и хранение. **Сложность:** L. **Статус:** ⬜.
- **Проблема / техническое обоснование:** IDB не FTS4; full scan не проходит. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Добавить переносимый поисковый индекс; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** web/src/storage/search/**. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** core/src/main/java/app/iptvplayer/core/search.
- **Зависимости:** MP-015, MP-026. **Требования спецификации:** MPT-007, MPT-014 (это IDs требований, не задач).
- **Критерии приёмки:** Incremental token/prefix index, paged query совпадает Android corpus;150k measured gate.
- **Проверки — обязательно:** ё/е/multiword/prefix/filter+150k. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** IDB не FTS4; full scan не проходит; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-030 Переносить копии Android-TV-Android

- **Тип / приоритет / платформа:** feature / P1 / все. **Фаза:** M2 Импорт и хранение. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Legacy crypto, текущий ZIP не encrypted P5 backup. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Переносить копии Android-TV-Android; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** web/src/backup/**; shared/src/commonMain/kotlin/backup/**. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [core/src/main/java/app/iptvplayer/core/backup/SettingsFile.kt](../core/src/main/java/app/iptvplayer/core/backup/SettingsFile.kt).
- **Зависимости:** MP-018, MP-019, MP-028. **Требования спецификации:** MPT-012 (это IDs требований, не задач).
- **Критерии приёмки:** Manifest/parts/versions/unknown fields совместимы, prevalidate+journal/recovery; roundtrip сохраняет выбранные данные.
- **Проверки — обязательно:** Bad ZIP/missing part/size/secret opt-in/cross-platform roundtrip. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Legacy crypto, текущий ZIP не encrypted P5 backup; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-031 Подключать common правила к Android по consumer

- **Тип / приоритет / платформа:** refactor / P1 / Android. **Фаза:** M2 Импорт и хранение. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Не массовый перенос Repository; отдельные PR-sized срезы. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Подключать common правила к Android по consumer; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** core/src/main/java/app/iptvplayer/core/Repository.kt (один consumer за изменение). **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [core/src/main/java/app/iptvplayer/core/Repository.kt](../core/src/main/java/app/iptvplayer/core/Repository.kt); core/schemas.
- **Зависимости:** MP-020, MP-021, MP-022, MP-023, MP-016, MP-017, MP-019. **Требования спецификации:** MPT-001, MPT-003 (это IDs требований, не задач).
- **Критерии приёмки:** Существующий facade/Room/Paging/схемы неизменны; только Defaults/refresh-policy consumer переключён, parser consumers остаются MP-060/061/062.
- **Проверки — обязательно:** Затронутые parser/repository cases+compile; MigrationTest при mapping change. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Не массовый перенос Repository; отдельные PR-sized срезы; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-032 Выделить общий playback controller

- **Тип / приоритет / платформа:** refactor / P1 / все. **Фаза:** M3 Контроллер и TV UI. **Сложность:** L. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Backend recovery остаётся engine. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Выделить общий playback controller; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** shared/src/commonMain/kotlin/playback/**. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [core/src/main/java/app/iptvplayer/core/player/Playback.kt](../core/src/main/java/app/iptvplayer/core/player/Playback.kt); [core/src/main/java/app/iptvplayer/core/player/PlayerMemory.kt](../core/src/main/java/app/iptvplayer/core/player/PlayerMemory.kt).
- **Зависимости:** MP-017, MP-019. **Требования спецификации:** MPT-003, MPT-008 (это IDs требований, не задач).
- **Критерии приёмки:** Intent/state/resume/retry/watch timers без View/Context, memory/scheduler injected, stale callbacks guarded.
- **Проверки — обязательно:** PlayerSession fake engine/lifecycle/time golden. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Backend recovery остаётся engine; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-033 Сохранить Media3 под общим controller

- **Тип / приоритет / платформа:** refactor / P1 / Android. **Фаза:** M3 Контроллер и TV UI. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Не дублировать gaps #23-29. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Сохранить Media3 под общим controller; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** core/src/main/java/app/iptvplayer/core/player Android bindings; app-tv/src/main/java/app/iptvplayer/ui/VideoPanels.kt. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [core/src/main/java/app/iptvplayer/core/player/ExoEngine.kt](../core/src/main/java/app/iptvplayer/core/player/ExoEngine.kt); [app-tv/src/main/java/app/iptvplayer/ui/VideoPanels.kt](https://github.com/Divarion-D/FervoTV/blob/6bba66981067df726414d968b5ae59080a4b6bbe/app-tv/src/main/java/app/iptvplayer/ui/VideoPanels.kt).
- **Зависимости:** MP-032. **Требования спецификации:** MPT-001, MPT-008 (это IDs требований, не задач).
- **Критерии приёмки:** Surface отдельно, preview/fullscreen same session; FFmpeg/DRM/tracks/delays/session поведение сохранено.
- **Проверки — обязательно:** Focused ExoRecovery/Headers/PlayerSession+LiveNavigation handoff. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Не дублировать gaps #23-29; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-034 Подключить LG видеодвижок

- **Тип / приоритет / платформа:** feature / P1 / LG. **Фаза:** M3 Контроллер и TV UI. **Сложность:** L. **Статус:** ⬜.
- **Проблема / техническое обоснование:** EXT-X-MEDIA/speed/multivideo limits. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Подключить LG видеодвижок; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** platforms/webos/video/**. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [docs/MULTIPLATFORM_WEBOS.md](../docs/MULTIPLATFORM_WEBOS.md).
- **Зависимости:** MP-006, MP-032. **Требования спецификации:** MPT-008 (это IDs требований, не задач).
- **Критерии приёмки:** Один HTMLVideo/platform binding, rect/events/lifecycle/capabilities; HLS/TS scope по G4.
- **Проверки — обязательно:** Engine contract+реальный HLS/TS/track/preview. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** EXT-X-MEDIA/speed/multivideo limits; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-035 Подключить Samsung AVPlay

- **Тип / приоритет / платформа:** feature / P1 / Samsung. **Фаза:** M3 Контроллер и TV UI. **Сложность:** L. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Model/DRM/header/state limits. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Подключить Samsung AVPlay; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** platforms/tizen/video/**. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [docs/MULTIPLATFORM_TIZEN.md](../docs/MULTIPLATFORM_TIZEN.md).
- **Зависимости:** MP-006, MP-032. **Требования спецификации:** MPT-008 (это IDs требований, не задач).
- **Критерии приёмки:** AVPlay valid states/prepare/cancel/errors/rect/tracks/DRM, resize без open, transparent overlay.
- **Проверки — обязательно:** State contract+реальный video/overlay. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Model/DRM/header/state limits; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-036 Добавить необязательный рекламный контракт

- **Тип / приоритет / платформа:** feature / P2 / все. **Фаза:** M3 Контроллер и TV UI. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** IPTV URL/history/credentials не передаются. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Добавить необязательный рекламный контракт; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** shared/src/commonMain/kotlin/monetization/**. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [core/src/main/java/app/iptvplayer/core/Defaults.kt](../core/src/main/java/app/iptvplayer/core/Defaults.kt).
- **Зависимости:** MP-019. **Требования спецификации:** MPT-013 (это IDs требований, не задач).
- **Критерии приёмки:** Availability/load/show/cancel/consent/slot/result, no-provider/no-fill не блокирует playback, SDK не добавлен.
- **Проверки — обязательно:** No-provider/offline/timeout/cancel/no-consent unit. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** IPTV URL/history/credentials не передаются; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-037 Экспортировать дизайн-токены и сообщения

- **Тип / приоритет / платформа:** build / P1 / все. **Фаза:** M3 Контроллер и TV UI. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Лицензии, не второй ручной источник переводов. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Экспортировать дизайн-токены и сообщения; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** web/src/generated/design/**; tools/export-tv-resources.*. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [app-tv/src/main/java/app/iptvplayer/ui/Theme.kt](https://github.com/Divarion-D/FervoTV/blob/6bba66981067df726414d968b5ae59080a4b6bbe/app-tv/src/main/java/app/iptvplayer/ui/Theme.kt); [app-tv/src/main/res/values/strings.xml](https://github.com/Divarion-D/FervoTV/blob/6bba66981067df726414d968b5ae59080a4b6bbe/app-tv/src/main/res/values/strings.xml).
- **Зависимости:** MP-014. **Требования спецификации:** MPT-009 (это IDs требований, не задач).
- **Критерии приёмки:** Colors/type/spacing/action messages из Android, plurals/placeholders/keys validated, PNG/SVG выбираются legacy probe.
- **Проверки — обязательно:** Deterministic export self-check/localization formats. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Лицензии, не второй ручной источник переводов; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-038 Сделать web shell и устойчивый фокус

- **Тип / приоритет / платформа:** feature / P1 / LG/Samsung. **Фаза:** M3 Контроллер и TV UI. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Platform exit/старый CSS/IME. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Сделать web shell и устойчивый фокус; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** web/src/shell/**; web/src/input/**. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [app-tv/src/main/java/app/iptvplayer/ui/Sections.kt](https://github.com/Divarion-D/FervoTV/blob/6bba66981067df726414d968b5ae59080a4b6bbe/app-tv/src/main/java/app/iptvplayer/ui/Sections.kt); [app-tv/src/main/java/app/iptvplayer/Input.kt](https://github.com/Divarion-D/FervoTV/blob/6bba66981067df726414d968b5ae59080a4b6bbe/app-tv/src/main/java/app/iptvplayer/Input.kt).
- **Зависимости:** MP-007, MP-019, MP-037. **Требования спецификации:** MPT-009 (это IDs требований, не задач).
- **Критерии приёмки:** Routes/Back/IME/pointer/DPAD, stable key+occurrence focus restore, virtual item loading, no Menu dependency.
- **Проверки — обязательно:** Route/back/repeat/unmount tests+minimal remote. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Platform exit/старый CSS/IME; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-039 Сделать ввод источника и настройки web

- **Тип / приоритет / платформа:** feature / P1 / LG/Samsung. **Фаза:** M3 Контроллер и TV UI. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** CORS не равен bad credentials. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Сделать ввод источника и настройки web; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** web/src/screens/setup/**; web/src/screens/settings/**. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [app-tv/src/main/java/app/iptvplayer/ui/SetupScreen.kt](https://github.com/Divarion-D/FervoTV/blob/6bba66981067df726414d968b5ae59080a4b6bbe/app-tv/src/main/java/app/iptvplayer/ui/SetupScreen.kt); [app-tv/src/main/java/app/iptvplayer/ui/SettingsScreen.kt](https://github.com/Divarion-D/FervoTV/blob/6bba66981067df726414d968b5ae59080a4b6bbe/app-tv/src/main/java/app/iptvplayer/ui/SettingsScreen.kt).
- **Зависимости:** MP-024, MP-028, MP-030, MP-038, MP-064. **Требования спецификации:** MPT-005, MPT-007, MPT-009, MPT-012 (это IDs требований, не задач).
- **Критерии приёмки:** M3U/Xtream auth/headers/passwordMissing/settings/backup/cancel/error без credentials в debug DOM.
- **Проверки — обязательно:** Setup/error/restore/settings routes. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** CORS не равен bad credentials; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-040 Сделать Live web с virtual list и preview

- **Тип / приоритет / платформа:** feature / P1 / LG/Samsung. **Фаза:** M3 Контроллер и TV UI. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Duplicate keys/occurrence. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Сделать Live web с virtual list и preview; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** web/src/screens/live/**. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [app-tv/src/main/java/app/iptvplayer/ui/LiveScreen.kt](https://github.com/Divarion-D/FervoTV/blob/6bba66981067df726414d968b5ae59080a4b6bbe/app-tv/src/main/java/app/iptvplayer/ui/LiveScreen.kt).
- **Зависимости:** MP-026, MP-028, MP-038, MP-032. **Требования спецификации:** MPT-008, MPT-009, MPT-014 (это IDs требований, не задач).
- **Критерии приёмки:** Categories/favorites/filter/order/menu/digits/delayed preview/session reuse,100k без full DOM.
- **Проверки — обязательно:** Live scenario corpus/bounded rows/focus refresh. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Duplicate keys/occurrence; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-041 Сделать виртуальную EPG-сетку web

- **Тип / приоритет / платформа:** feature / P1 / LG/Samsung. **Фаза:** M3 Контроллер и TV UI. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** DST и две оси виртуализации. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Сделать виртуальную EPG-сетку web; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** web/src/screens/guide/**. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [app-tv/src/main/java/app/iptvplayer/ui/GuideGrid.kt](https://github.com/Divarion-D/FervoTV/blob/6bba66981067df726414d968b5ae59080a4b6bbe/app-tv/src/main/java/app/iptvplayer/ui/GuideGrid.kt).
- **Зависимости:** MP-027, MP-038. **Требования спецификации:** MPT-007, MPT-009, MPT-014 (это IDs требований, не задач).
- **Критерии приёмки:** Windowed rows/cells/current marker/focus/timezones без full EPG mount.
- **Проверки — обязательно:** Guide corpus/DOM navigation/resize/empty gaps. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** DST и две оси виртуализации; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-042 Сделать видеотеку и эпизоды web

- **Тип / приоритет / платформа:** feature / P1 / LG/Samsung. **Фаза:** M3 Контроллер и TV UI. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Decoded poster RAM; P6 TMDB не добавлять заранее. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Сделать видеотеку и эпизоды web; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** web/src/screens/library/**. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [app-tv/src/main/java/app/iptvplayer/ui/LibraryScreen.kt](https://github.com/Divarion-D/FervoTV/blob/6bba66981067df726414d968b5ae59080a4b6bbe/app-tv/src/main/java/app/iptvplayer/ui/LibraryScreen.kt); [app-tv/src/main/java/app/iptvplayer/ui/VodPages.kt](https://github.com/Divarion-D/FervoTV/blob/6bba66981067df726414d968b5ae59080a4b6bbe/app-tv/src/main/java/app/iptvplayer/ui/VodPages.kt).
- **Зависимости:** MP-026, MP-028, MP-038, MP-032. **Требования спецификации:** MPT-007, MPT-009 (это IDs требований, не задач).
- **Критерии приёмки:** Paged posters/details/episodes/resume/next/edit/order, bounded image cache.
- **Проверки — обязательно:** VOD routes/focus/back/resume. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Decoded poster RAM; P6 TMDB не добавлять заранее; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-043 Сделать Home, поиск и историю web

- **Тип / приоритет / платформа:** feature / P1 / LG/Samsung. **Фаза:** M3 Контроллер и TV UI. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Room DTO отделены до этого. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Сделать Home, поиск и историю web; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** web/src/screens/discovery/**. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [app-tv/src/main/java/app/iptvplayer/ui/HomeScreen.kt](https://github.com/Divarion-D/FervoTV/blob/6bba66981067df726414d968b5ae59080a4b6bbe/app-tv/src/main/java/app/iptvplayer/ui/HomeScreen.kt); [app-tv/src/main/java/app/iptvplayer/ui/SearchScreen.kt](https://github.com/Divarion-D/FervoTV/blob/6bba66981067df726414d968b5ae59080a4b6bbe/app-tv/src/main/java/app/iptvplayer/ui/SearchScreen.kt).
- **Зависимости:** MP-028, MP-029, MP-038. **Требования спецификации:** MPT-007, MPT-009 (это IDs требований, не задач).
- **Критерии приёмки:** Common projections/search/history/unfinished одинаковы, не читается весь store в UI.
- **Проверки — обязательно:** Home/Search/Watching routes/empty/offline. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Room DTO отделены до этого; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-044 Сделать controls по playback capabilities

- **Тип / приоритет / платформа:** feature / P1 / LG/Samsung. **Фаза:** M3 Контроллер и TV UI. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Недоступные аудиоэффекты и valid-state API. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Сделать controls по playback capabilities; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** web/src/screens/player/**. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [app-tv/src/main/java/app/iptvplayer/ui/PlayerTools.kt](https://github.com/Divarion-D/FervoTV/blob/6bba66981067df726414d968b5ae59080a4b6bbe/app-tv/src/main/java/app/iptvplayer/ui/PlayerTools.kt); [app-tv/src/main/java/app/iptvplayer/ui/SubtitleOverlay.kt](https://github.com/Divarion-D/FervoTV/blob/6bba66981067df726414d968b5ae59080a4b6bbe/app-tv/src/main/java/app/iptvplayer/ui/SubtitleOverlay.kt).
- **Зависимости:** MP-032, MP-038. **Требования спецификации:** MPT-008, MPT-009 (это IDs требований, не задач).
- **Критерии приёмки:** Tracks/subtitles/speed/scale/seek/delay/timer только supported, unknown объясняется, escaped subtitle, overlay без restart.
- **Проверки — обязательно:** Capability combos/Back/play/overlay/XSS subtitle. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Недоступные аудиоэффекты и valid-state API; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-045 Подключить TV lifecycle и дополнительные клавиши

- **Тип / приоритет / платформа:** feature / P1 / LG/Samsung. **Фаза:** M3 Контроллер и TV UI. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Suspended timers не фоновые recording/reminders. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Подключить TV lifecycle и дополнительные клавиши; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** platforms/webos/lifecycle/**; platforms/tizen/lifecycle/**. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [app-tv/src/main/java/app/iptvplayer/MainActivity.kt](https://github.com/Divarion-D/FervoTV/blob/6bba66981067df726414d968b5ae59080a4b6bbe/app-tv/src/main/java/app/iptvplayer/MainActivity.kt).
- **Зависимости:** MP-034, MP-035, MP-038. **Требования спецификации:** MPT-008, MPT-009 (это IDs требований, не задач).
- **Критерии приёмки:** Home/standby/resume/exit сохраняют intent/focus, resources release; keys register по getSupportedKeys.
- **Проверки — обязательно:** Fake lifecycle и один real standby/resume per platform. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Suspended timers не фоновые recording/reminders; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-046 Разделить Android Play и GitHub каналы

- **Тип / приоритет / платформа:** build / P0 / Android. **Фаза:** M4 Проверка и выпуск. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Подпись/package continuity/SDK behavior, независимо KMP. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Разделить Android Play и GitHub каналы; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** app-tv/build.gradle.kts; app-tv/src/play/**; build.gradle.kts; Makefile. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [app-tv/build.gradle.kts](https://github.com/Divarion-D/FervoTV/blob/6bba66981067df726414d968b5ae59080a4b6bbe/app-tv/build.gradle.kts); [app-tv/src/main/AndroidManifest.xml](https://github.com/Divarion-D/FervoTV/blob/6bba66981067df726414d968b5ae59080a4b6bbe/app-tv/src/main/AndroidManifest.xml); [Makefile](../Makefile).
- **Зависимости:** MP-012. **Требования спецификации:** MPT-001, MPT-010, MPT-011 (это IDs требований, не задач).
- **Критерии приёмки:** Target36+compatible toolchain,min21; Play без install permission/updater/polling/UI; GitHub сохранён, existing bundle расширен.
- **Проверки — обязательно:** Merged manifest/artifact audit, focused updater tests/channel builds/API21. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Подпись/package continuity/SDK behavior, независимо KMP; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-047 Проверить конечные APK/AAB и API21/16KB

- **Тип / приоритет / платформа:** test / P0 / Android. **Фаза:** M4 Проверка и выпуск. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** ELF не runtime; #32 physical TV остаётся. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Проверить конечные APK/AAB и API21/16KB; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** tools/check-android-release.*; docs/PRE_RELEASE.md. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [third_party/media3-ffmpeg/README.md](../third_party/media3-ffmpeg/README.md); [core/src/main/java/app/iptvplayer/core/epg/Guide.kt](../core/src/main/java/app/iptvplayer/core/epg/Guide.kt).
- **Зависимости:** MP-046. **Требования спецификации:** MPT-001, MPT-010, MPT-014 (это IDs требований, не задач).
- **Критерии приёмки:** All libs ELF+ZIP/bundletool/ABIs, actual16KB runtime, API21 Java floorTo guards и upgrade без clear.
- **Проверки — обязательно:** Targeted artifact checks/API21/16KB сценарии. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** ELF не runtime; #32 physical TV остаётся; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-048 Собрать production IPK и проверить ACG

- **Тип / приоритет / платформа:** build / P1 / LG. **Фаза:** M4 Проверка и выпуск. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Developer access/ACG2027. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Собрать production IPK и проверить ACG; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** platforms/webos/package/**; tools/package-webos.*. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [Makefile](../Makefile); [docs/MULTIPLATFORM_WEBOS.md](../docs/MULTIPLATFORM_WEBOS.md).
- **Зависимости:** MP-008, MP-025, MP-034, MP-045, MP-039, MP-040, MP-041, MP-042, MP-043, MP-044. **Требования спецификации:** MPT-010, MPT-011 (это IDs требований, не задач).
- **Критерии приёмки:** Pinned CLI/appinfo/version/icons/requiredACG/service rights, hash; store signing отдельно от dev install.
- **Проверки — обязательно:** Manifest/content/TV update с data preservation. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Developer access/ACG2027; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-049 Собрать production WGT с сохранением подписи

- **Тип / приоритет / платформа:** build / P1 / Samsung. **Фаза:** M4 Проверка и выпуск. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Cert expiry/DUID/headless tooling. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Собрать production WGT с сохранением подписи; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** platforms/tizen/package/**; tools/package-tizen.*. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [Makefile](../Makefile); [docs/MULTIPLATFORM_TIZEN.md](../docs/MULTIPLATFORM_TIZEN.md).
- **Зависимости:** MP-009, MP-035, MP-045, MP-039, MP-040, MP-041, MP-042, MP-043, MP-044. **Требования спецификации:** MPT-010, MPT-011 (это IDs требований, не задач).
- **Критерии приёмки:** Config/network/CSP/privileges/author/version; unsigned reproducibility и protected signing/update.
- **Проверки — обязательно:** Content/signature/privilege validation/TV update. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Cert expiry/DUID/headless tooling; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-050 Добавить CI shared/web и Legacy audit

- **Тип / приоритет / платформа:** ci / P1 / все. **Фаза:** M4 Проверка и выпуск. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Playwright modern не Chromium38; fork без secrets. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Добавить CI shared/web и Legacy audit; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** .github/workflows/multiplatform.yml; tools/check-js-compat.*. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [.github/workflows/ci.yml](../.github/workflows/ci.yml); [.github/workflows/ui-tests.yml](../.github/workflows/ui-tests.yml).
- **Зависимости:** MP-063, MP-033, MP-037, MP-038, MP-064. **Требования спецификации:** MPT-004, MPT-011, MPT-014 (это IDs требований, не задач).
- **Критерии приёмки:** JVM/JS golden,typecheck,web tests,all-assets ES5/API/size/SBOM; Android gates сохранены; old engine если доступен.
- **Проверки — обязательно:** Workflow syntax/checker self-test с modern dependency. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Playwright modern не Chromium38; fork без secrets; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-051 Подготовить release manifest и независимый Android выпуск

- **Тип / приоритет / платформа:** ci / P1 / все. **Фаза:** M4 Проверка и выпуск. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Sign changes bytes, key continuity. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Подготовить release manifest и независимый Android выпуск; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** .github/workflows/release-platform.yml (common/Android); tools/release-manifest.*. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [.github/workflows/release.yml](../.github/workflows/release.yml); [build.gradle.kts](../build.gradle.kts).
- **Зависимости:** MP-047, MP-050. **Требования спецификации:** MPT-010, MPT-011 (это IDs требований, не задач).
- **Критерии приёмки:** SemVer/platform counters/hash/independent selectors/protected secrets, Android release не ждёт IPK/WGT; existing v tags сохранены; без auto store publish.
- **Проверки — обязательно:** Dry-run каждого package/tag/no-secret refusal. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Sign changes bytes, key continuity; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-052 Проверить trust boundaries импорта и web

- **Тип / приоритет / платформа:** security / P0 / все. **Фаза:** M4 Проверка и выпуск. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Не выдавать гипотезу за vulnerability; history scan отдельно. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Проверить trust boundaries импорта и web; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** web/tests/security/**; shared/src/commonTest/resources/security/**. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [core/src/main/java/app/iptvplayer/core/backup/SettingsFile.kt](../core/src/main/java/app/iptvplayer/core/backup/SettingsFile.kt); [core/src/test/java/app/iptvplayer/core/player/PlaybackLogTest.kt](../core/src/test/java/app/iptvplayer/core/player/PlaybackLogTest.kt).
- **Зависимости:** MP-020, MP-021, MP-022, MP-024, MP-025, MP-030, MP-039, MP-044. **Требования спецификации:** MPT-005, MPT-006, MPT-012 (это IDs требований, не задач).
- **Критерии приёмки:** XSS/scheme/DTD/deep JSON/zip+gzip bomb/image caps/redirect exfil/CSP, sentinel отсутствует в artifacts/logs; #26 log export не клонировать.
- **Проверки — обязательно:** Малый adversarial corpus через реальные code paths. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Не выдавать гипотезу за vulnerability; history scan отдельно; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-053 Принять функции и ресурсы на LG TV

- **Тип / приоритет / платформа:** manual / P0 / LG. **Фаза:** M4 Проверка и выпуск. **Сложность:** L. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Нет TV = BLOCKED, не browser PASS. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Принять функции и ресурсы на LG TV; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** docs/MULTIPLATFORM_DEVICE_CHECKS.md (только LG раздел). **Связанные компоненты:** owner gate, документация, выпуск.
- **Существующие файлы / evidence:** [проверка на физическом TV](spec/91-verification.md#физический-tv-03112026); [docs/MULTIPLATFORM_AUDIT.md](../docs/MULTIPLATFORM_AUDIT.md).
- **Зависимости:** MP-048, MP-052, MP-040, MP-041, MP-042, MP-043, MP-044, MP-045. **Требования спецификации:** MPT-002, MPT-006, MPT-008, MPT-009, MPT-014 (это IDs требований, не задач).
- **Критерии приёмки:** LG per-generation fw/model remote/pointer/IME/codec/DRM/100k/EPG/quota/update/preview/budgets; no Android #32 duplication.
- **Проверки — обязательно:** Один bounded hardware сценарий, raw data/hash/audio human. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Нет TV = BLOCKED, не browser PASS; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-054 Подготовить Google Play dossier

- **Тип / приоритет / платформа:** manual / P1 / Android. **Фаза:** M4 Проверка и выпуск. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Russia payout/store review. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Подготовить Google Play dossier; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** docs/release/google-play/**. **Связанные компоненты:** owner gate, документация, выпуск.
- **Существующие файлы / evidence:** [docs/PRE_RELEASE.md](../docs/PRE_RELEASE.md); app-tv/src/main/res.
- **Зависимости:** MP-001, MP-047, MP-018. **Требования спецификации:** MPT-010, MPT-012, MPT-013 (это IDs требований, не задач).
- **Критерии приёмки:** Identity/fee/personal tests,AAB/signing/Data safety/privacy/rating/ads/banner/screens/demo/reviewer готово, submit отдельно.
- **Проверки — обязательно:** Сверка official checklist/Console фактов. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Russia payout/store review; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-055 Подготовить LG Content Store dossier

- **Тип / приоритет / платформа:** manual / P1 / LG. **Фаза:** M4 Проверка и выпуск. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Закрытые fees/old-group rules. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Подготовить LG Content Store dossier; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** docs/release/lg/**. **Связанные компоненты:** owner gate, документация, выпуск.
- **Существующие файлы / evidence:** [docs/MULTIPLATFORM_WEBOS.md](../docs/MULTIPLATFORM_WEBOS.md).
- **Зависимости:** MP-001, MP-048, MP-053. **Требования спецификации:** MPT-002, MPT-010, MPT-012, MPT-013 (это IDs требований, не задач).
- **Критерии приёмки:** New/update groups/Russia подтверждены, IPK/UX/self-checklist/screens/privacy/demo/ACG, submit отдельно.
- **Проверки — обязательно:** LG checklist с actual hardware evidence. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Закрытые fees/old-group rules; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-056 Подготовить Samsung dossier и Partner gate

- **Тип / приоритет / платформа:** manual / P1 / Samsung. **Фаза:** M4 Проверка и выпуск. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Partner для user-content player не гарантирован. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Подготовить Samsung dossier и Partner gate; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** docs/release/samsung/**. **Связанные компоненты:** owner gate, документация, выпуск.
- **Существующие файлы / evidence:** [docs/MULTIPLATFORM_TIZEN.md](../docs/MULTIPLATFORM_TIZEN.md).
- **Зависимости:** MP-001, MP-049, MP-065. **Требования спецификации:** MPT-002, MPT-010, MPT-012, MPT-013 (это IDs требований, не задач).
- **Критерии приёмки:** Public/Partner страны/Content Manager/сертификат/package/screens/privacy/demo готовы, international unknown blocker.
- **Проверки — обязательно:** Seller group/model approval checklist. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Partner для user-content player не гарантирован; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-057 Подключить одобренную Android рекламу

- **Тип / приоритет / платформа:** feature / P2 / Android. **Фаза:** M4 Проверка и выпуск. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** AdMob Russia/min24 и SDK telemetry. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Подключить одобренную Android рекламу; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** app-tv/src ads adapter (точный путь после выбора). **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [app-tv/build.gradle.kts](https://github.com/Divarion-D/FervoTV/blob/6bba66981067df726414d968b5ae59080a4b6bbe/app-tv/build.gradle.kts).
- **Зависимости:** MP-036, MP-046, MP-054. **Требования спецификации:** MPT-001, MPT-013 (это IDs требований, не задач).
- **Критерии приёмки:** Approved SDK/country/payout/consent/minSdk/native audit, no-provider API21 работает, remote dismiss, playback не ждёт ads.
- **Проверки — обязательно:** Fake/no-fill/offline/consent revoke/focus/API21 artifact. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** AdMob Russia/min24 и SDK telemetry; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-058 Выбрать CTV рекламу и платное отключение

- **Тип / приоритет / платформа:** manual / P2 / все. **Фаза:** M4 Проверка и выпуск. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Нет универсального CTV SDK/региональной оплаты. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Выбрать CTV рекламу и платное отключение; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** docs/release/monetization-decision.md. **Связанные компоненты:** owner gate, документация, выпуск.
- **Существующие файлы / evidence:** [docs/MULTIPLATFORM_AUDIT.md](../docs/MULTIPLATFORM_AUDIT.md); [docs/MULTIPLATFORM_WEBOS.md](../docs/MULTIPLATFORM_WEBOS.md); [docs/MULTIPLATFORM_TIZEN.md](../docs/MULTIPLATFORM_TIZEN.md).
- **Зависимости:** MP-036, MP-054, MP-055, MP-056. **Требования спецификации:** MPT-013 (это IDs требований, не задач).
- **Критерии приёмки:** Provider/formats/direct contracts/consent/billing/restore/refund/regions либо NoAds; отдельные implementation карточки только после решения.
- **Проверки — обязательно:** Коммерческий/contract checklist, без автоматического SDK. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Нет универсального CTV SDK/региональной оплаты; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-059 Сверить evidence и порядок выпуска платформ

- **Тип / приоритет / платформа:** docs / P1 / все. **Фаза:** M4 Проверка и выпуск. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Артефакт не store/hardware acceptance. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Сверить evidence и порядок выпуска платформ; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** docs/spec/34-multiplatform.md; docs/spec/90-roadmap.md; docs/MULTIPLATFORM_AUDIT.md. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [docs/spec/90-roadmap.md](../docs/spec/90-roadmap.md); [docs/spec/34-multiplatform.md](../docs/spec/34-multiplatform.md); [PLAN.md](../PLAN.md).
- **Зависимости:** MP-051, MP-066, MP-067, MP-053, MP-065, MP-054, MP-055, MP-056. **Требования спецификации:** MPT-001, MPT-002, MPT-011, MPT-014 (это IDs требований, не задач).
- **Критерии приёмки:** Статусы по evidence, platform baseline/known limits/rollback/changelog, Android independent; публикация отдельным разрешением.
- **Проверки — обязательно:** Links/IDs/DAG/evidence/schema history без repeat suite. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Артефакт не store/hardware acceptance; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-060 Подключить common M3U к Android importer

- **Тип / приоритет / платформа:** refactor / P1 / Android. **Фаза:** M2 Импорт и хранение. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Не менять соседние Xtream/XMLTV пути. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Подключить common M3U к Android importer; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** core/src/main/java/app/iptvplayer/core/source/m3u/M3uParser.kt; core/src/main/java/app/iptvplayer/core/Repository.kt (только M3U caller). **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [core/src/main/java/app/iptvplayer/core/Repository.kt](../core/src/main/java/app/iptvplayer/core/Repository.kt); [core/src/main/java/app/iptvplayer/core/source/m3u/M3uParser.kt](../core/src/main/java/app/iptvplayer/core/source/m3u/M3uParser.kt).
- **Зависимости:** MP-020, MP-031. **Требования спецификации:** MPT-001, MPT-003, MPT-006 (это IDs требований, не задач).
- **Критерии приёмки:** Один M3U consumer switched, Room batch/generation/keys не изменены; old duplicate pure parser удаляется после сравнения.
- **Проверки — обязательно:** Focused M3U/PlaylistStore fixtures и compile. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Не менять соседние Xtream/XMLTV пути; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-061 Подключить common Xtream к Android importer

- **Тип / приоритет / платформа:** refactor / P1 / Android. **Фаза:** M2 Импорт и хранение. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Auth/cancel/episode cache regressions. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Подключить common Xtream к Android importer; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** core/src/main/java/app/iptvplayer/core/source/xtream adapters; core/src/main/java/app/iptvplayer/core/Repository.kt (только Xtream caller). **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [core/src/main/java/app/iptvplayer/core/source/xtream/Xtream.kt](../core/src/main/java/app/iptvplayer/core/source/xtream/Xtream.kt); [core/src/main/java/app/iptvplayer/core/source/xtream/XtreamLibrary.kt](../core/src/main/java/app/iptvplayer/core/source/xtream/XtreamLibrary.kt).
- **Зависимости:** MP-021, MP-060. **Требования спецификации:** MPT-001, MPT-003, MPT-006 (это IDs требований, не задач).
- **Критерии приёмки:** Live/VOD/episodes adapters используют общий parser, потоковые sink и current DB сохраняются.
- **Проверки — обязательно:** Focused Xtream/XtreamLibrary/LibraryStore cases и compile. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Auth/cancel/episode cache regressions; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-062 Подключить common XMLTV к Android importer

- **Тип / приоритет / платформа:** refactor / P1 / Android. **Фаза:** M2 Импорт и хранение. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Нельзя ослаблять memory gate ради JS. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Подключить common XMLTV к Android importer; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** core/src/main/java/app/iptvplayer/core/epg/Xmltv.kt adapters; core/src/main/java/app/iptvplayer/core/db/EpgStore.kt (только parser binding). **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [core/src/main/java/app/iptvplayer/core/db/EpgStore.kt](../core/src/main/java/app/iptvplayer/core/db/EpgStore.kt); core/src/main/java/app/iptvplayer/core/epg/Xmltv.kt.
- **Зависимости:** MP-022, MP-061. **Требования спецификации:** MPT-001, MPT-003, MPT-006 (это IDs требований, не задач).
- **Критерии приёмки:** Common parse+Android gzip/IO adapter сохраняют окно/привязки/поколения/limits.
- **Проверки — обязательно:** Focused Xmltv/EpgStore cases, один bounded большой import при новом logic. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Нельзя ослаблять memory gate ради JS; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-063 Отделить Android projections от common правил

- **Тип / приоритет / платформа:** refactor / P1 / Android. **Фаза:** M2 Импорт и хранение. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** No schema or key changes. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Отделить Android projections от common правил; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** core/src/main/java/app/iptvplayer/core/home; core/src/main/java/app/iptvplayer/core/search. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** core/src/main/java/app/iptvplayer/core/home; core/src/main/java/app/iptvplayer/core/search; core/src/main/java/app/iptvplayer/core/epg.
- **Зависимости:** MP-016, MP-029, MP-062. **Требования спецификации:** MPT-001, MPT-003, MPT-007 (это IDs требований, не задач).
- **Критерии приёмки:** Room DTO mapping у края, общий search/home/matching не импортирует db; Paging наружу Android не меняется.
- **Проверки — обязательно:** Focused Home/Search/EpgMatch golden и compile/MigrationTest если mapping меняется. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** No schema or key changes; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-064 Связать web import с поколениями хранилища

- **Тип / приоритет / платформа:** feature / P1 / LG/Samsung. **Фаза:** M2 Импорт и хранение. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Асинхронный backpressure и stale callbacks; не писать второй Repository целиком. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Связать web import с поколениями хранилища; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** web/src/import/coordinator/**. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [core/src/main/java/app/iptvplayer/core/Repository.kt](../core/src/main/java/app/iptvplayer/core/Repository.kt).
- **Зависимости:** MP-020, MP-021, MP-022, MP-024, MP-025, MP-026, MP-027, MP-028. **Требования спецификации:** MPT-005, MPT-006, MPT-007 (это IDs требований, не задач).
- **Критерии приёмки:** Source refresh orchestrator передаёт byte chunks parser sinks→batch writer, progress/cancel/abort/commit, один refresh на source, прежняя база при error.
- **Проверки — обязательно:** Integration synthetic M3U/Xtream/XMLTV, cancel/quota/truncated/offline и no-secret logs. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Асинхронный backpressure и stale callbacks; не писать второй Repository целиком; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-065 Принять функции и ресурсы на Samsung TV

- **Тип / приоритет / платформа:** manual / P0 / Samsung. **Фаза:** M4 Проверка и выпуск. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Нет TV = BLOCKED, не browser PASS. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Принять функции и ресурсы на Samsung TV; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** docs/MULTIPLATFORM_DEVICE_CHECKS.md (только Samsung раздел). **Связанные компоненты:** owner gate, документация, выпуск.
- **Существующие файлы / evidence:** [проверка на физическом TV](spec/91-verification.md#физический-tv-03112026); [docs/MULTIPLATFORM_TIZEN.md](../docs/MULTIPLATFORM_TIZEN.md).
- **Зависимости:** MP-049, MP-052, MP-040, MP-041, MP-042, MP-043, MP-044, MP-045. **Требования спецификации:** MPT-002, MPT-006, MPT-008, MPT-009, MPT-014 (это IDs требований, не задач).
- **Критерии приёмки:** Samsung model/fw matrix remote/IME/codec/DRM/100k/EPG/quota/update/preview/budgets; LG и Android релизы не блокируются.
- **Проверки — обязательно:** Один bounded hardware сценарий с raw data/hash/audio human. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Нет TV = BLOCKED, не browser PASS; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-066 Добавить независимый LG release workflow

- **Тип / приоритет / платформа:** ci / P1 / LG. **Фаза:** M4 Проверка и выпуск. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Store signing отличается от Samsung, ключи не в fork jobs. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Добавить независимый LG release workflow; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** .github/workflows/release-webos.yml. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [.github/workflows/release.yml](../.github/workflows/release.yml); [docs/MULTIPLATFORM_WEBOS.md](../docs/MULTIPLATFORM_WEBOS.md).
- **Зависимости:** MP-048, MP-050. **Требования спецификации:** MPT-010, MPT-011 (это IDs требований, не задач).
- **Критерии приёмки:** IPK artifact/manifest/hash и защищённая подготовка store package, собственный trigger, Android/Samsung не prerequisites; публикация только отдельно.
- **Проверки — обязательно:** Workflow syntax/platform dry-run/no-secret refusal. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Store signing отличается от Samsung, ключи не в fork jobs; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.

### MP-067 Добавить независимый Samsung release workflow

- **Тип / приоритет / платформа:** ci / P1 / Samsung. **Фаза:** M4 Проверка и выпуск. **Сложность:** M. **Статус:** ⬜.
- **Проблема / техническое обоснование:** Certificate expiry/headless signing, сохранить author. Перенос проверяется по reference поведению, не названию технологии.
- **Цель / ожидаемый результат:** Добавить независимый Samsung release workflow; законченный отчёт или один проверяемый срез по критериям ниже.
- **Область изменений / владение:** .github/workflows/release-tizen.yml. **Связанные компоненты:** соответствующий domain/UI/платформенный adapter в указанных owned paths.
- **Существующие файлы / evidence:** [.github/workflows/release.yml](../.github/workflows/release.yml); [docs/MULTIPLATFORM_TIZEN.md](../docs/MULTIPLATFORM_TIZEN.md).
- **Зависимости:** MP-049, MP-050. **Требования спецификации:** MPT-010, MPT-011 (это IDs требований, не задач).
- **Критерии приёмки:** WGT signature/cert identity/hash с отдельным trigger и protected secrets, LG/Android не prerequisites; без auto submission.
- **Проверки — обязательно:** Workflow syntax/sign-profile absence/dry-run. Для запуска записать SHA/среду/filter/deadline/exit/report и cleanup; для документации только evidence/links/согласованность.
- **Проверки — пропустить:** полный suite, повтор ранее принятого, несвязанные Gradle/эмулятор/ADB/hardware; внешнюю отправку/Issues/Projects/релиз/deploy. Если выше нужен конкретный build/device сценарий, выполняется только он, остальные пропустить.
- **Риски / ограничения:** Certificate expiry/headless signing, сохранить author; no destructive migration/clear-data, секреты вне Git, no mandatory external server. Нет оборудования/ответа продавца — BLOCKED.


MP-059 — общая документная сверка после всех платформ, **не блокер независимого релиза**. MP-053 принимает только LG, MP-065 только Samsung; MP-054/055/056 и workflows MP-051/066/067 независимы по платформам. После smoke каждой платформы её можно выпускать отдельно по разрешению владельца, не ожидая готовности остальных.
