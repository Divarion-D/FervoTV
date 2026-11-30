# Fervo TV: аудит мультиплатформенности

Дата проверки: **30.11.2026**. Срез исходников: `6bba66981067df726414d968b5ae59080a4b6bbe` и существующая рабочая копия. Статус: **предложение для утверждения; реализация не начата**.

Это исследование развивает [существующую архитектуру](spec/01-architecture.md), а не заменяет её второй спецификацией. Нормативные новые требования — [34-multiplatform.md](spec/34-multiplatform.md); все они пока ⬜. P0–P6 и прежняя приёмка сохранены.

Подробные доказательства: [код и переносимость](MULTIPLATFORM_CODE_AUDIT.md), [LG](MULTIPLATFORM_WEBOS.md), [Samsung](MULTIPLATFORM_TIZEN.md), [карточки и зависимости](MULTIPLATFORM_TASKS.md). Ссылки на официальные документы проверены в указанную дату; утверждения о работе Fervo TV на Smart TV не подтверждены устройствами.

## 1. Текущее состояние и основные проблемы

В `settings.gradle.kts` два модуля: Android library `core` и универсальный Android application `app-tv`. Kotlin 2.1.0, AGP 8.7.3, compile/target 35, min 21, JVM bytecode 17; Compose BOM 2024.12.01, Room 2.6.1, Paging 3.3.5, Media3 1.5.1. JVM target 17 не означает требование Android 17: нижнюю границу определяют minSdk, доступность API и зависимости.

`Repository` связывает импорт, БД, настройки, поиск, EPG и библиотеку; это действующая точка входа Android, не готовый common API. `core` не зависит от Compose, но зависит от Context/SharedPreferences, Room/Paging, View/Media3, Java IO/net/time, Android JSON/XML и Handler. Удаление Android plugin из `core` не создаст переносимое ядро. Подробная пофайловая матрица — в аудите кода.

Существующие потоковые импорты, поколения каталога, стабильные ключи и Room migrations — ценные работающие механизмы. Их нельзя менять ради одинакового хранилища. Публичные контракты Android сохраняются через фасад; данные и схема Android не переезжают в IndexedDB. EpgStore.import допускает публикацию прочитанной части XMLTV с damaged=true после parse error, если уже были записи; fatal/cancel очищают staging. Сохранить эту семантику явно, не заменять незаметно общим all-or-nothing.

Ключевые риски: отсутствие потокового Fetch на ранних TV; CORS и запрещённые заголовки; TLS старых прошивок; regex Unicode/lookbehind в `Titles`/`LogoIndex`; недоступность web-аналога FTS4; ограничения video plane и аудиокодеков; неопределённая доступность новых публикаций на старые model groups. Отдельно есть Android store gaps, описанные ниже.

Обнаружен security gap: backup/SettingsFile.kt sourceJson/channelsJson/guideJson сохраняют M3U URL/ckey/XMLTV URL с возможными credentials даже при withPassword=false; MP-018 требует безопасного формата без потери привязок. Нынешний ZIP не шифруется, Repository.restore меняет DB и prefs раздельно — cross-store atomicity не доказана. Guide.floorTo вызывает Java Math.floorMod без явно объявленного coreLibraryDesugaring: API21 runtime требует проверки, это не доказанный crash.

Наличие функций в проектной спецификации не означает реализацию: WorkManager, DataStore, шифрованные полные копии, второй backend и P4–P6 проверять по коду/статусу. Текущие ограничения Android нельзя незаметно объявить исправленными архитектурным документом.

## 2. Сравнение архитектур

Оценки качественные: сопоставимого бенчмарка пяти приложений нет. Размер, RSS, startup и switch latency должны измеряться в PoC, числа ниже являются критериями, не результатами.

| Вариант | Старые TV | Переиспользование и рефакторинг | Быстродействие, память, размер, запуск | Сборка, тесты, сопровождение, магазины | Решение |
|---|---|---|---|---|---|
| KMP JVM/JS + Android Compose + DOM | ES5 кандидат, runtime/regex требуют проверки | Выделение чистых правил; парсеры/IO нуждаются в адаптации; Android UI/DB/engine сохраняются | DOM виртуализируется; Kotlin runtime и bridge добавляют цену; switch определяет движок/сеть | Gradle+Node, два UI, три engine/storage adapters; общие fixtures; store независим от языка | **Основной условный кандидат** |
| Compose Multiplatform JS/Wasm | Современный Wasm не покрывает старый baseline; JS fallback сам по себе не доказывает отсутствие Wasm renderer | Больше шансов reuse UI, но большой перенос Compose Android interop | Canvas/renderer/runtime нужно измерять; overlay и RAM старых TV рискованны | Сложнее remote/accessibility/video plane; store всё равно требует платформенного пакета | Не выбирать для первой TV-версии |
| Нативный Android + общий TS DOM для LG/Samsung | Проще контролировать ES5, но API/сеть те же | Дублирование части правил между Kotlin и TS; общий корпус тестов уменьшает дрейф | Без Kotlin runtime потенциально легче, **не измерено** | Обычный Node build + сохранённый Gradle; два UI/языка; зрелые DOM инструменты | **Запасной вариант при No-Go Kotlin/JS** |
| Один web UI + Android WebView shell | Зависимость от версии WebView/API21; телевизионные сети/декодеры остаются | Переписать существующий UI; нужен Android video/network bridge | Возможны лишние копии и startup; отсутствует доказанный выигрыш | Существенные риски Android регрессий и store bridge/security | Отклонить: не сохраняет инвестицию Android |
| Kotlin DOM без TS/Preact | Те же JS API gates | Меньше языкового bridge; меньше экосистемы UI для команды | Сравнить одинаковый маленький список с Preact | Приемлемая альтернатива UI только если PoC проще | Не отдельная обязательная ветка |
| Flutter/Rust/Wasm/C++ TV | Нужны официально доступные runtime/API на каждом retail TV | Максимальный новый перенос, слабое reuse | Нет данных; native retail privileges не гарантированы | Новые toolchains, магазины не решаются выбором языка | Нет объективного преимущества для baseline |

Предварительный Preact10 выбран ради контролируемого DOM/legacy output, не как доказанная совместимость: [официальная страница browser support](https://preactjs.com/about/browser-support/) в поисковом индексе рекомендует 10.x для старых браузеров, но прямое открытие вернуло 404; [ответ maintainer в upstream](https://github.com/preactjs/preact/discussions/3744) подтверждает историческую IE11 цель. Конкретный актуальный patch/support/security status и конечный bundle требуют MP-002; при проблеме выбрать минимальный DOM вариант без смены Android.

Официальные основания: [Kotlin JS setup](https://kotlinlang.org/docs/js-project-setup.html) описывает ES5; [Kotlin web overview](https://kotlinlang.org/docs/web-overview.html) различает общий domain и UI; [Wasm browser requirements](https://kotlinlang.org/docs/wasm-configuration.html) требует современных движков (в частности Chrome 119+, Safari 18.2+). [JetBrains о compatibility mode](https://blog.jetbrains.com/kotlin/2025/05/present-and-future-kotlin-for-web/) отдельно указывает зависимость renderer от Wasm. Это достаточное основание не обещать baseline 2016, но не измерение Fervo TV.

## 3. ADR-MP-001: условное архитектурное решение

**Контекст:** сохранить Android 5+, прямые провайдерские подключения и старые LG/Samsung, без обязательного сервера.

**Рекомендация:** оставить `app-tv`/`core` действующими Android-модулями; постепенно выделить один маленький `shared` KMP domain JVM/JS. Для LG/Samsung — один DOM UI на TypeScript + Preact 10.x либо столь же маленький DOM вариант по результату PoC; системные video/network/storage возможности подключать адаптерами. Не вводить DI framework, event bus, microservices, универсальный UI renderer или общий SQL engine.

**Статус:** proposed, решение владельца и gates G1–G5 обязательны. Сейчас разрешено только исследование. Переход к масштабной реализации не авторизован.

**Альтернатива:** если Kotlin/JS не проходит конечный ES5 runtime/regex/RSS gate, сохранить Android Kotlin и делать общий TS domain для двух TV с одинаковыми fixtures/backup schema. Не повышать baseline устройств незаметно, не подключать обязательный proxy.

**Последствия:** два UI, три видеореализации неизбежны из-за SDK; Android Room остаётся; общий код содержит правила, а не платформенные сущности. Это минимальное обоснованное количество реализаций. Доля reuse не оценивалась процентами.

**Go/No-Go:** G1 конечный bundle; G2 прямые запросы/headers/TLS; G3 100k+большой EPG без OOM/потери базы; G4 video+overlay+remote+preview continuity; G5 письменные store/model-group/региональные подтверждения. Неуспех G5 блокирует обещание официального выпуска данного поколения; успешный sideload его не заменяет. Android развивается и выпускается независимо.

## 4. Границы общего ядра и контракты

Все записи ниже — **проектируемые контракты**, не новая версия действующего API. Сначала fixture contract, потом один потребитель, затем адаптация. Не экспортировать Flow, suspend, Kotlin Long и Kotlin collections в TS автоматически: на JS-границе использовать небольшие DTO/обёртки с проверяемыми `.d.ts`; внутри JVM/common Flow возможен при доказанной JS-совместимости. Миллисекунды/байты на границе — целые Number в безопасном диапазоне, ID всегда строки. Проверять Unicode, часовые пояса, overflow.

| Контракт | Общая ответственность | Android адаптер | LG/Samsung адаптер и ограничения |
|---|---|---|---|
| Domain DTO, CoreError, Settings defaults | Источник/Channel/Category/Epg/Vod/Episode, устойчивые ID, коды ошибок, сортировки/поиск/нормализация, дефолты | Преобразование Room DTO/SharedPreferences на краю | JS DTO без android/java/DOM; одинаковый корпус Unicode/time |
| CatalogReader / ImportWriter | `page(query,cursor,limit)`, `beginGeneration`, `append(batch)`, `commit`, `abort` | PlaylistStore/LibraryStore/FTS/PagingData остаются наружу у Android facade | IndexedDB cursor/index; in-flight txn не переживает await произвольной сети; manifest pointer переключается лишь после окончания импорта |
| EpgReader / EpgWriter | `window(channelIds,from,to)`, поколения, привязки, приоритеты, срок хранения | EpgStore, существующие SQL/Room | IDB indexes channel/time, обрезка окна при записи, окно UI; не читать всю EPG |
| UserStateStore | favorites, collections, history/resume, edits, source IDs; транзакционное изменение | UserStore/LibraryUser, прежние ключи/миграции | Отдельные stores от provider cache; импорт/квота не очищает пользовательские данные |
| SettingsStore / SecretStore | Типизированные значения, notification изменений, unavailable secrets | Существующий persistence, отдельно future Keystore gate | IDB/local settings; не обещать аппаратное защищённое хранилище там, где его нет; пароль в памяти без сохранения — допустимый явный режим |
| HttpTransport / ByteSource | Request URL/method/headers/timeout; response status/safe metadata; `read(maxBytes)` / `cancel` / `close`, bounded buffer и backpressure | java HTTP/streams скрыты внутри адаптера | Fetch/XHR либо официальный сервис; возможности `streaming`, `headers`, `cancel`, `crossOrigin` раздельны; запрет заголовка — typed error |
| Parser sink | `accept(chunk)`, `finish`, bounded records/batch, ошибки записи/документа отдельно | Reader/JsonReader/XmlPullParser остаются, пока common parser не доказан | Incremental tokenizer/decoder; Worker на поддержанных устройствах; нет замены на DOMParser/JSON.parse большого файла |
| PlaybackController | Item identity, selection, resume/retry policy, timers, reconnect budget, watch history, команды | PlayerSession facade; lifecycle events из Activity | События platform engine; один owner, stale callback generation guards |
| PlaybackEngine / SurfaceHost | Engine: open/play/pause/seek/tracks/events/release; SurfaceHost отдельно attach/rect/detach | ExoEngine + View/Compose interop только Android | HTML5/LG API и AVPlay; HTMLVideoElement/AVPlay object не выходят в shared |
| PlaybackCapabilities | Форматы и операции: supported / unsupported / unknown, reason; model/firmware/engine scope | MediaCodec/DRM/route probe + runtime errors | SDK version+model lookup+probe; invalid state/codec error уточняет возможности, не меняет глобальные обещания |
| Clock / Scheduler | monotonic now, wall clock, schedule/cancel, lifecycle active/suspended | Handler/coroutines через явный adapter | timers/visibility events; suspended TV не гарантирует фоновые напоминания/запись |
| BackupCodec / BackupIO | Совместимый manifest/parts/versions, validation до мутации, целевой режим без secret по умолчанию (нынешний gap MP-018) | Существующий ZIP SettingsFile и SAF остаются | Byte transport/file picker/platform filesystem; ZIP bounded unpack, crypto feasibility отдельно; SQLite dump не переносной формат |
| AdProvider / EntitlementProvider | `availability`, `load(slot, consent)`, `show`, `cancel/dispose`; `NoFill/Unavailable/Error`; purchase entitlement read | Optional Android SDK, billing отдельно | Optional certified TV/direct placements; no-provider — нормальное состояние; UI playback не ждёт рекламного ответа |

Никакого `expect/actual` на каждую модель. Инъекция объектов нужна для clocks/IO/store/engine; `expect/actual` только для малого platform primitive, если обычного параметра недостаточно. Source management/multi-provider, catch-up и профили остаются P4/P5, а не скрытым объёмом первого `shared`.

## 5. Сеть и большие данные

Подробные различия packaged apps/обычного browser — в LG/Samsung документах. Ktor/Fetch/XHR — способ вызвать API; они не отменяют origin policy, mixed content, TLS и browser forbidden headers. Отдельно проверять data-plane (Xtream/M3U/XMLTV/logos) и media-plane (manifest/segments/DRM/license): успешный JSON не означает успешного HLS с теми же заголовками.

| Сценарий | Проверка/решение |
|---|---|
| HTTP/HTTPS и redirects | HTTP→HTTPS/обратно, relative Location, redirect loop/budget; origin/host change не пересылает Authorization/cookies/секретные headers без правила; downgrade сообщается пользователю |
| User-Agent/Referer/custom headers | Echo server с проверкой фактически пришедших headers, XHR preflight и media segment запросы; невозможное значение не игнорировать тихо |
| Auth и TLS | Query/userinfo credentials redact; 401/403/expired token; SNI, цепочки CA/clock/cipher на каждой firmware; никаких глобальных trust-all/отключений TLS |
| timeout/cancel/offline | connect/body/idle deadlines, bounded retries и отмена при смене источника; старое поколение каталога сохраняется |
| large/gzip | Лимиты compressed bytes, expanded bytes, ratio, строк/токенов/depth, число записей, дисковый бюджет; Content-Encoding и `.gz` magic раздельны, без двойной распаковки |
| ранний XHR без byte streaming | `responseText` целиком не подходит для произвольных 300 MB XMLTV; text progress не доказывает bounded memory, ArrayBuffer тоже буферизуется. Worker выносит CPU, но не устраняет полную загрузку |
| альтернатива без сервера | официальный LG JS service поток→парсер→batch store (IPC не весь документ); Tizen официальные download/file APIs только после проверки доступа/чтения; локальный файл/уменьшенный EPG у провайдера; явно ограниченный размер с отказом ДО OOM |
| если native local service недоступен retail | Ограниченный источник или повышение поколения по решению владельца; Tizen mobile/native пример не доказывает доступность TV seller. Опциональный пользовательский локальный gateway исследовать отдельно; не обязательный сторонний proxy |

Для non-stream платформ нельзя обещать полный паритет 100k/большого XMLTV по одной лишь установке UI. Отдельный статус поддерживаемой функции и размер источника обязателен. Без безопасного пути большой импорт получает No-Go для данного поколения.

## 6. Хранение и безопасность миграций

Android: `AppDb`, schema JSON 1–7 и тесты миграций остаются неизменяемой историей; не включать destructive migration. Перенос чистого правила не должен менять key/hash/order/search behavior. Проверять обновление установленной старой версии без clear-data. Paging остаётся Android API: общий контракт — страницы/окна, не `PagingData`.

TV: IndexedDB — основной кандидат; LocalStorage только для малого bootstrap, не каналов/EPG. У официальных браузерных API нет универсально гарантированной квоты в MB для всех firmware. Не обещать SQLite retail Web API. IDB schema migrations через versionchange, индексы channel/time/source/stable ID, пакетные commit, сохранение user stores при очистке cache. Квота/eviction/corruption/upgrade с прерванным импортом — отдельные fault fixtures. Строить переносимый токенный индекс постепенно, сопоставив FTS4 корпус; prefix index не означает произвольный substring. Копия провайдера/каталога — кеш, избранное и история — пользовательские данные; recovery не стирает последние молча.

Backup interop: повторить manifest/parts действующего формата и поведение неизвестных полей/частей. Android→TV→Android fixture roundtrip до выпуска; пароли только по явному включению. Шифрованная копия P5 отдельно от текущего ZIP: не называть текущий архив шифрованным. Проверка размера/zip-bomb/path traversal/JSON schema делается до writes; восстановление atomic либо журнал с откатом.

## 7. Матрица функций приложения и плеера

Обозначения: **К** код Android существует (не новая аппаратная приёмка), **П** проектируется, **У** зависит от model/codec/SDK, **?** исследование, **—** нет переносимого эквивалента. Детали по поколениям/форматам — платформенные матрицы. Возможности TV здесь не реализация Fervo TV.

| Функция | Android текущий | webOS кандидат | Tizen кандидат |
|---|---|---|---|
| M3U/Xtream/XMLTV, categories/search/favorites/history/resume | К | П; сеть/квота/большие данные gate | П; сеть/квота/большие данные gate |
| UI Live/Guide/Home/VOD/Search/Settings | К, Compose | П, общий DOM | П, тот же DOM |
| HLS, TS, DASH, MP4 | К Media3, codec У | У HTML5/platform codecs | У AVPlay/model |
| MKV | К platform/extractor/codec У | У; не гарантировать по контейнеру | У; не гарантировать по контейнеру |
| HW decoding | У MediaCodec | У firmware/SoC | У firmware/SoC |
| FFmpeg audio DTS/TrueHD/AC3 | К optional audio AAR | — Android AAR; только platform codecs | — Android AAR; только platform codecs |
| DRM | К Widevine/ClearKey, license У | У generation/DRM/license | У AVPlay generation/DRM/license |
| audio/subtitle tracks | К | У; API+manifest-specific | У AVPlay state/stream type |
| external text/bitmap subtitles | К; формат У | ? особенно bitmap/offset | У; external API/version/format |
| audio delay/effects | К processors, output-route У | ? не обещать WebAudio к защищённому video | ? общего PCM доступа нет |
| subtitle offset | К параметры/overlay | ? sidecar DOM возможно; embedded отдельно | У API/version; проверить на pause/seek |
| speed, scale, aspect | К | У video/playbackRate/rect | У AVPlay state/model/rect |
| seek/VOD/catch-up | К seek; catch-up P4 | П/У provider URLs, seek window | П/У provider URLs, seek window |
| preview→fullscreen | К session reuse | П: один video instance, меняется rect | П: один AVPlay session, setDisplayRect |
| fullscreen | К | П TV viewport, не требовать browser Fullscreen API | П video rect+UI shell |
| OS Picture-in-Picture | К API/device У | — переносимой гарантии; corner in-app отдельно | — Android-style guarantee; in-app У |
| multistream | P5, не реализованный паритет | У hardware decoder limit, не baseline | У model/API decoder limit, не baseline |
| reconnect/lifecycle | К PlayerSession/recovery | П, controller+platform suspend | П, controller+AVPlay state |
| timers/background recording/downloads | таймер К, P4/P5 backlog | П/У foreground suspension; фоновый паритет не обещать | П/У privileges/lifecycle; фон отдельно |
| input digits/colors/CH/media/Back | К mappings/device У | П Magic Remote pointer+DPAD+IME | П Smart Remote minimal+registered keys |
| settings backup/update | К ZIP/GitHub APK | П compatible backup, store update | П compatible backup, store update |
| metadata/sport/profiles/multi-source | P4–P6 различный статус | будущие capability-gated требования P4–P6 | то же |
| ads/ad-free entitlement | П, SDK нет | П optional provider/store gate | П optional provider/store gate |

При preview handoff нельзя вызывать `open`/`prepare`/`load`/новый engine. Тест: счётчик запросов origin, engine identity, playback position, start events до/после; непрерывность картинки/звука подтверждает человек, отсутствие дополнительного HTTP open — автоматика. Surface detach должен сохранять session; на AVPlay DOM/video plane не переносить в новый объект.

## 8. UI и общий стиль

Android Compose сохранить. Карта экранов из `MainActivity`/`ui/Sections.kt`, `LiveScreen`, `GuideGrid`, `LibraryScreen`, `VodPages`, `SearchScreen`, `SettingsScreen`, `PlayerTools` становится корпусом сценариев, а не переносом View. Из `res/values`, `values-ru`, theme/иконок выделять только утверждённые цвета/типографику/spacing/action labels как versioned data после инвентаризации. Не заводить второй набор переводов ручным копированием: export/import validation ключей и plurals. Лицензии иконок/шрифтов проверить перед упаковкой.

DOM: один видимый focus ID, route+stable item key+scroll anchor; виртуализация списка и EPG window, focus restoration после data-generation update; offscreen item сначала подгружается, затем фокус. Back: overlay→route→exit confirmation; нельзя требовать Menu/color/digits, которых нет на минимальном пульте. Долгий Back и platform exit обработать отдельно. Pointer Magic Remote и IME не должны ломать DPAD; поддержать key-repeat debounce и CH±/media registration. Реклама получает предсказуемый возврат фокуса.

Baseline CSS — простая layout-модель с проверкой старого flex; без обязательных Grid/custom properties/backdrop-filter/тяжёлых blur. Разрешения 720/1080/2160 проверять по logical viewport, video rect переводится в координаты платформы; safe area не задаётся произвольным универсальным процентом. Видимые focus ring/contrast/scaling и проверка на расстоянии сохраняются.

## 9. Предлагаемая структура и независимая сборка

**Только проект**, текущие каталоги не перемещались:

```text
core/                         существующий Android facade, Room/Media3/IO
app-tv/                       существующий Compose Android UI
shared/src/commonMain/        только доказанно переносимые правила
shared/src/commonTest/        golden/contract fixtures
shared/src/jvmMain/            лишь необходимые JVM bindings
shared/src/jsMain/             маленький JS export boundary
web/                          один DOM UI, domain bridge, IDB/network adapters
platforms/webos/               appinfo/package/service/remote/video integration
platforms/tizen/               config.xml/cert profile references/AVPlay/keys
poc/multiplatform/             конечный disposable PoC с lockfiles и report
```

Не создавать все папки пустыми заранее. `core` остаётся Android adapter module; разделять его ещё на 5 модулей не нужно. Имена `shared`/`web` утверждаются вместе с ADR. TS fallback заменяет только shared JS bridge, сохраняет platform/ui контракты.

Существующий `make bundle` уже формирует AAB; расширять его channel argument, а не вводить вторую конкурирующую команду. Следующие команды — **проектируемый интерфейс**, не готовые цели (кроме существующих `bundle`, `check`, `test`, `ci-release` и device commands):

| Назначение | Предложение |
|---|---|
| Окружение | `make setup-android`, `make setup-web`, `make doctor-tv` — проверка pinned SDK/CLI, без автоматической регистрации |
| Android APK/AAB | `make apk CHANNEL=github`, `make bundle CHANNEL=play`; channel separation согласовать с текущим release/verify |
| Web compatibility | `make web`, `make test-shared`, `make test-web`, `make check-js-compat` |
| LG | `make ipk`, `make install-webos DEVICE=<alias>`, `make run-webos DEVICE=<alias>` |
| Samsung | `make wgt CERT_PROFILE=<name>`, `make install-tizen DEVICE=<alias>`, `make run-tizen DEVICE=<alias>` |
| Общие | `make test-contracts`, `make release-platform PLATFORM=...`, `make packages` |

Одна SemVer продукта, отдельные build counters (Android monotonic versionCode, store-compatible IPK/WGT version), platform tag/release manifest с исходным SHA и совместимостью; релиз одной платформы не ждёт сертификата другой. Сохранить старый `vX.Y.Z` Android release workflow; изменение trigger только отдельной задачей с dry-run.

Lock Gradle/Node dependencies, SDK/CLI/container versions и checksums; signing отдельно от reproducible unsigned payload. Ключи/пароли — secret store/CI environments, protected manual release, не node/npm logs. Android upload key и app signing key различать; смена подписи может сломать обновление GitHub installations. LG/Samsung identity/certificate rotation/expiry/device DUID проверять до обещания update. SBOM, лицензии LGPL source/relink obligations, Media3 Apache и assets audit обязательны; web не переносит FFmpeg AAR.

## 10. Android и Google Play

Все источники в этой секции проверены 30.11.2026.

| Вопрос | Подтверждение / последствие |
|---|---|
| Android 5.0 | minSdk 21 в обоих модулях, API guards проверяются отдельно; нет основания повышать минимум для KMP JVM domain. Новые dependencies сначала dependency/minSdk audit |
| Target SDK | [Google policy](https://support.google.com/googleplay/android-developer/answer/11926878?hl=en): с 31.08.2026 mobile new/update API36, TV exception API34. Универсальный mobile+TV `targetSdk=35` не готов к новой mobile submission; план target36+совместимый AGP/SDK отдельно, не в этом аудите |
| AAB и signing | [Android TV distribution](https://developer.android.com/training/tv/publishing/distribute), [Play App Signing](https://developer.android.com/studio/publish/app-signing): новый Play выпуск AAB/upload signature+Play signing, GitHub остаётся signed universal APK |
| 64-bit/16KB | TV distribution требует оба с 01.08.2026. [Общая страница 16KB](https://developer.android.com/guide/practices/page-sizes) сейчас указывает запрет неготовых updates с 01.02.2027. Разные области/даты: не откладывать TV gate до общей даты, проверить actual Console eligibility |
| FFmpeg AAR | Локально SHA256 `e7c1feda07ae6ee3f00e881daceb5952a8a577e9a5cdddfa0e153aa42e72394a`, четыре ABI, PT_LOAD всех 4 `.so` align `0x4000` подтверждены `readelf -lW`. AGP8.7.3 выше рекомендуемого 8.5.1; это **не** проверка конечного ZIP/AAB/dependency closure или исполнения на 16KB. Нужны bundletool/zipalign всех lib и runtime |
| Автообновление | [REQUEST_INSTALL_PACKAGES policy](https://support.google.com/googleplay/android-developer/answer/12085295?hl=en-GB): текущий updater и install permission нельзя переносить в Play channel. Play flavor исключает permission, GitHub polling/APK installation и UI entry; GitHub сохраняет. Не только runtime flag |
| Пульт/качество | [TV quality](https://developer.android.com/develop/adaptive-apps/quality-guidelines/tv-app-quality): DPAD и Back, видимый фокус, без обязательного Menu; рекламный non-video fullscreen должен сразу закрываться DPAD. Текущий manifest leanback/touch optional — необходимая часть, не сертификат качества |
| Аккаунт | [Registration](https://support.google.com/googleplay/android-developer/answer/6112435?hl=en): personal/organization, 18+, one-time $25, identity/contact verification; юрлицо не обязательно для personal. Для организации отдельная проверка/D-U-N-S согласно Console; оплату российской картой не обещать |
| Personal tests | [Testing requirements](https://support.google.com/googleplay/android-developer/answer/14151465?hl=en): для новых personal accounts закрытый тест минимум 12 opted-in testers 14 непрерывных дней и запрос production access; не равно автоматическому одобрению |
| Россия | [Locations](https://support.google.com/googleplay/android-developer/answer/9306917?hl=en) включает Russia; [seller suspension](https://support.google.com/googleplay/android-developer/answer/15685001?hl=ru) разрешает новые/обновления бесплатных apps, но с 26.12.2024 монетизация с disbursement bank Russia недоступна. Регистрация, оплата fee и выплаты — разные проверки |
| Listing/privacy/IPTV | [User Data](https://support.google.com/googleplay/android-developer/answer/10144311?hl=en): privacy policy в Console и приложении, точная Data safety включая SDK. TV screenshot/banner/description по distribution guide; content rating, ads declaration, app access и право на demo content. Самостоятельный IPTV player не получает гарантированного исключения из review |

Нативный FFmpeg — audio fallback, не переносимый web decoder. Не заменять его ради 16KB, пока доказанные ELF alignment и конечный release gate не выявят проблему.

## 11. Монетизация без обязательного провайдера

[AdMob regional policy](https://support.google.com/publisherpolicies/answer/15766875?hl=en-GB) приостанавливает монетизацию Russia-based publishers; изменения mediation serving в России не означают возобновление их аккаунтов. [Текущий GMA Android setup](https://developers.google.com/admob/android/quick-start) требует minSdk24 (SDK25.5.0); это конфликтует с общим min21. Не использовать overrideLibrary и не поднимать минимальный API всего приложения ради рекламы. Android5/6 работают без SDK; отдельный distribution вариант лишь при одобренной выгоде, старый SDK — только после проверки поддержки/security/policy.

[Yandex CTV](https://ads.yandex.com/helpcenter/ru/dev/android/ctv) документирует Android TV; [quick start](https://ads.yandex.com/helpcenter/ru/quick-start) указывает min21 и поддержанные app stores. Это кандидат, не подтверждение приёма конкретного аккаунта/договора или webOS/Tizen. [SDK FAQ](https://ads.yandex.com/helpcenter/ru/support/faq/sdk-integration) сообщает об обязательной AppMetrica — включить в consent/privacy/Data safety и оценку минимальной телеметрии. VK/другие сети — отдельное коммерческое исследование, не обещанный универсальный TV SDK.

Для webOS/Tizen проверить CTV/VAST/direct contracts и разрешённые creative formats, third-party tags, advertiser domain/CSP, remote dismissal и права на размещение рядом с пользовательским видео. Нельзя превращать плеер в замену рекламы провайдера или внедрять ad segments в чужой stream без прав. Прямые небольшие placement assets могут быть опциональными, приложение работает offline/no-fill. Собственный ad server не обязательный компонент; если понадобится — отдельное согласование. Секреты IPTV не отправляются рекламной сети.

Ad-free purchase — store-specific billing/entitlement, отдельно от ad provider; восстановление покупки и смена региона/аккаунта, refund/revocation, offline grace. Удаление рекламы не должно отключать просмотр при недоступном billing. Для российского payout требуется подтверждённая законная схема продавца; обходить региональные ограничения не предлагается.

Consent: собирать только необходимое, до запуска tracking SDK; отказ не блокирует IPTV. Для применимых регионов проверить требования store/provider к consent и детям, описать purposes/storage/withdrawal; это gate юридического/коммерческого владельца, не реализованная CMP.

## 12. Безопасность

| Граница | Обязательное правило и тест |
|---|---|
| IPTV credentials | По умолчанию local/in-memory; URL path/query/userinfo/header redaction на всех error/export/telemetry путях; sentinel password в fixture не встречается ни в logs, ни в artifacts |
| HTTP/redirects | localhost/private сети — легитимные пользовательские источники, не blanket ban; никакого удалённого proxy по умолчанию. Нельзя превращать LG service в общедоступный proxy; IPC только своему app ID, allowlisted commands/схемы, input limits |
| Web content | Названия/описания только textContent/escaped templates; без innerHTML provider payload, eval и удалённого executable JS. CSP для scripts local; connect/img/media exceptions минимальны, динамические provider URLs проверяются отдельно; broad connect-src не означает broad script-src |
| XML/JSON/M3U | DTD/external entity network disabled, token/depth/line/string/item/expanded limits; fatal/empty/unsafe input abort generation; нынешняя XMLTV partial/damaged семантика сохраняется явно; oversized line и zip/gzip bomb tests |
| Images/subtitles | Размер encoded/decoded pixel budget, bounded concurrent downloads/cache, MIME/protocol validation; subtitles escaping/format constraints; не загружать произвольный SVG script в DOM |
| Backup | Secret opt-in, warning plaintext current ZIP, authenticated encryption проектируется отдельно; bounded unpack, path normalization, no partial mutation |
| Links/update | Только разрешённые schemes, external app failure handled; signatures/version monotonic/store channel constraints; без credentials в QR/export по умолчанию |
| Supply chain | Lock/checksum/SBOM/license notices, review transitive minSdk/JS syntax/native libs, signing keys вне Git, logs masked; pin Actions commits в отдельной задаче после review |

Демо: существующие `tools/media-fixtures.py`/`media-test-server.py`, синтетическая картинка/тон/EPG и dummy Xtream credentials. Для store review подготовить стабильно доступный HTTPS fixture с принадлежащими проекту/разрешёнными ассетами и инструкцией ревьюеру; local localhost CI не доступен внешнему reviewer. Хост demo не нужен для работы пользователей. Не включать чужие коммерческие каналы/плейлисты.

## 13. План PoC и методика измерений

PoC **не выполнялся**. Один disposable `poc/multiplatform`, один экран и один input/engine/storage adapter на платформу, реальные compiler/runtime/locked deps и конечный минифицированный bundle. Никакого production migration или полного приложения. Каждая карточка MP-001…MP-010 ограничена проверяемым результатом.

1. Зафиксировать физические model/year/firmware/RAM/free storage, API report, CLI/certs, app hash и локальный synthetic origin без credentials. webOS3/Tizen2.4 как самые старые кандидаты + webOS современный/Tizen современный, Android21 и современный Android. Если TV нет — поле hardware BLOCKED, emulator отдельно.
2. Конечный KMP ES5+UI bundle: синтаксический ES5 parse всех JS включая npm/runtime/worker, без ESM/dynamic import/Wasm requirement. Runtime запускает serialization, coroutines cancellation/timer/Promise bridge, Unicode names/regex, epoch IDs/Long boundaries и UI focus. Выключить неявные CDN polyfills.
3. Echo HTTP endpoints: CORS yes/no/preflight, HTTP/HTTPS/SNI/CA, UA/Referer/auth/redirect, abort/slow/offline; отдельно HLS manifest/segment headers. Сохранить redacted server trace и client results.
4. Generated M3U ступени 1k/10k/100k; XMLTV ступени 10/100/≥300 MB **expanded**, отдельно compressed bytes, каналов/программ/окно. Совпадение records/hash с Android fixtures, bounded queue и память. Сначала preflight место/квота, остановка при OOM/deadline — без repeat-to-green.
5. IDB generation commit+abort/quota/killed-app/migration; прежний каталог и favorites сохраняются. Search/page/EPG window не перебирают всю DB в UI.
6. HLS и direct MPEG-TS, channel switching, UI overlay, audio/subtitles capability probing. Preview→fullscreen сохраняет engine и stream request count; remote DPAD/Back/CH/digits/colors и pointer отдельно от injected keys.
7. IPK/WGT packaging, WGT sign и install/launch через Developer Mode; повторный update той же identity без потери IDB. Демо/эмулятор не доказывают decoder/store.
8. Записать 5 cold starts, 20 switches и 100 focus moves на устройстве; median/p95 и max, не только среднее. TV без публичного RSS API: inspector heap/OS tooling доступное производителем + watchdog/OOM; не называть JS heap общим RSS. Измерение heap profiler влияет на результат, фиксировать режим.

Предлагаемые **неизмеренные бюджеты** для согласования: UI cold ready ≤5s p95; focus response ≤100ms p95 и отсутствие пауз >250ms; visible page ≤300ms p95; search ≤200ms на fixture150k как текущий Android ориентир; ≤300 mounted list rows и ≤800 EPG cells при фиксированном viewport (не общее число всех DOM nodes); initial JS+CSS gzip ≤2 MiB, cold JS heap до video ≤64 MiB. Размер измерять raw+gzip+installed; предел final package согласовать по store, не использовать 2 MiB как store лимит.

Импорт: Android сохранить действующие <8 MiB heap-growth тесты под 256 MiB test JVM и текущие скорости/критерии; web предложить delta JS heap ≤32 MiB между 10k и100k, отсутствие полной input string и UI responsiveness, total working set в фактически измеренном device budget. Это **не эквивалент** доказательству Android<8MiB и не разрешение ослабить SRC-006. Большой XMLTV безопасно отклоняется до OOM, если generation не может обеспечить streaming. Channel first-frame p95 ≤3s только для локального fixture origin одинакового encoding/GOP; provider latency фиксируется отдельно. Ноль новых open при preview handoff. Каждому прогоны — log/hash/config/timings/exit/cleanup и PASS/FAIL/BLOCKED, без виртуальных результатов.

## 14. Тесты и CI/CD

Сохранить JUnit/Robolectric, Room MigrationTest+schema history, Android Compose host и `.uitest` device routes, Python fixture/runner tests, lint/release verification. CI сейчас Android; Kotlin/JS/Node jobs пока нет. Текущий аудит их не запускает и не меняет.

| Слой | Проверка и gate |
|---|---|
| Общий unit | models/keys/errors/sort/EPG matching/time/timers golden корпус JVM+JS, реально одинаковые входы/выходы |
| Platform unit | Android прежние API adapters; browser IDB/network; AVPlay fake state machine — не decoder proof |
| Contract | pages/cursor/generation/import abort, backup roundtrip, engine commands/capabilities и privacy fixtures |
| Integration | real local HTTP + redirects/gzip/quota, full pipeline без фиктивной parser реализации |
| Android UI | existing host tests + phone touch/forcedTV/TV emulator раздельно; physical remote/video отдельно |
| Smart TV UI | DOM routes, focus restoration, virtualization/IME/pointer/overlay в browser runner; hardware sign/install затем |
| JS compatibility | ES5 AST всех release assets; API absence sandbox и **старый engine**; no ESM/async dynamic imports/Wasm assets. Syntax parse не доказывает runtime |
| Perf | fixture100k/150k/XMLTV, JS/DOM/RSS/start/switch budgets; сравнение одного model/fw/build baseline |
| Release | signed APK/AAB all libs alignment+16KB runtime; IPK manifest/ACG; signed WGT privileges/cert; update identity/data-preservation |

Playwright с современным Chromium не запускает Chromium38/WebKit538 автоматически. Совместимость старого engine требует архивированного безопасного vendor emulator/tooling либо физического TV; контейнер со старым chromium — ранний runtime smoke, не firmware/AVPlay. Старое окружение изолировать от интернета, только synthetic LAN fixtures, фиксировать hash; наличие SDK image/лицензии и security host compatibility — задача MP-001/002. Если воспроизводимый CI runtime недоступен, AST+API smoke остаются CI, а legacy hardware manual gate обязательным.

Предлагаемые jobs: existing android checks без ослабления → shared JVM+JS/golden → web typecheck/unit/integration → legacy asset AST/API audit+size → optional accessible old-engine runner → unsigned IPK/WGT validation → isolated protected signing/release per platform. Test jobs не получают signing/publisher secrets; fork PR без secrets; SBOM/license/dependency advisory+secret scan, artifact raw/gzip/hash budgets. Отчёты junit, source SHA, fixture version и hardware checklist сохраняются независимо от результата. `paths` filters должны учитывать common/fixtures изменение для Android и обеих TV. Не скрывать отказ dependency/security job через continue-on-error.

## 15. Миграция, критический путь и риски

Исследование M0 не закрывает P0–P6. После утверждения: M1 отдельный shared контракт/одна чистая функция, Android facade без нового поведения → M2 parsers/network/storage incremental→ M3 controller/UI/adapters небольшими срезами → M4 hardware/release/store. Подготовлено **67 карточек**: M0 11, M1 8, M2 17, M3 14, M4 17; приоритеты P0 18, P1 46, P2 3. Все planned; Issues не опубликованы. Полная карточная декомпозиция — [план задач](MULTIPLATFORM_TASKS.md).

Каждое изменение: baseline fixtures → новый общий код с differential tests → подключить Android одним consumer → прежние tests+targeted build → проверить DB keys/backup → откат code без потери DB. До доказанного равенства старый путь остаётся reference; не поддерживать два production implementation бессрочно. После switch удалить только заменённую чистую реализацию отдельным review. Rollback миграции схемы не требовать, потому что извлечение domain не должно менять Android DB.

| Риск | Вероятность / влияние / платформы | Проверка | Устранение / альтернатива / решение |
|---|---|---|---|
| R1 Kotlin runtime/regex ES5 | высокая / критическое / старые LG,Samsung | MP-002 final bundle+fixtures, G1 | common regex subset/минимальные polyfills; TS fallback при нарушении бюджета |
| R2 CORS/headers/HTTP | высокая / критическое / TV | MP-003 echo+media, G2 | официальный local adapter; ограничить сценарий явно; без обязательного proxy No-Go если основная функция невозможна |
| R3 TLS/SNI/CA | высокая / высокое / старые TV | MP-003 model firmware | supported provider endpoint/firmware; смена baseline владельцем, не trust-all |
| R4 large XMLTV/CPU/memory | высокая / критическое / старые TV | MP-004/005, G3 | streaming service/download path, bounded tokenizer; уменьшенный EPG/исключение поколения при no safe path |
| R5 IDB quota/FTS/migrations | средняя / высокое / TV | MP-005 killed/quota/search | generations, user-data isolation; cache eviction только явно; ограничения dataset если нет места |
| R6 codec/TS/DRM/tracks | высокая / высокое / TV model-specific | MP-006 real fixtures, G4 | capability UI, supported stream variant; отдельные невозможные функции, не software FFmpeg promise |
| R7 UI/video plane/preview | средняя / высокое / TV | MP-006/007 same-session+rect | один engine, transparent overlay/простая DOM; no-go на потере core playback |
| R8 old store submissions/updates | высокая неопределённость / критическое / LG,Samsung | MP-001 ответы/Console groups, G5 | исключить official claim, более новый минимальный store baseline; sideload отдельно |
| R9 Samsung international Partner | высокая неопределённость / критическое / Samsung | MP-001 owner contract | одобрение Partner либо US-only release по решению; не обещать international |
| R10 Россия/account/payout | высокая / высокое / все stores/ad networks | owner country/bank и письменные ответы | free/no-provider release; подтверждённый законный договор, не фиктивная юрисдикция |
| R11 Android regression/data loss | средняя / критическое / Android | migration/differential/upgrade tests каждый срез | facade+unchanged Room schemas, rollback code; stop при несовпадении keys/backup |
| R12 архитектурное усложнение | средняя / высокое / все | review diff/module/deps на gate | один shared, один web, adapters only; TS fallback вместо сложной JS совместимости |
| R13 secret/XSS/zip bomb | средняя / критическое / все/web | sentinel/fuzz/oversize fixtures | trust-boundary limits, text escaping, redaction; выпуск блокируется утечкой |
| R14 ad SDK minAPI/privacy/absence | высокая / среднее-высокое / все | MP-036/057/058 provider gate | no-provider baseline, optional integration, не повышать min21 |
| R15 ключи/подпись/обновления | средняя / критическое / все | signed update-data-preservation | backup identity/rotation plan, protected jobs; переустановка с потерей данных не acceptance |

Критический путь: owner approves → MP-001…MP-010 с G1–G5 → MP-011 (архитектурный gate) → models/contracts → import/storage/controller → TV UI/engines → real devices → release/store dossier. Административную и аппаратную очередь исследовать одновременно с PoC, но текущая доска допускает только одну активную execution-задачу. Возможность параллельности в DAG не изменяет это правило автоматически.

## 16. Публикация, открытые вопросы и результаты аудита

LG/Samsung требования, old groups, registration, certificates, screenshots/privacy/монетизация и точные вопросы производителям — в платформенных документах. Нельзя регистрировать аккаунты/подавать заявки без разрешения владельца. Официальная поддержка устройств устанавливается пересечением технического PASS, права публикации новой app и возможности доставлять её updates. Baseline исследования: **Android21+, webOS3+ и Tizen2.4+**; это не список уже поддерживаемых продуктов. webOS1/2, Tizen2.3 — дополнительные исследования без обязательств; до-Tizen Samsung вне scope.

Владелец должен решить: (1) одобрить условный ADR и TS fallback; (2) дать model/fw/доступ к самым старым TV либо выбрать более новый initial release baseline; (3) подтвердить юридический статус/страну/банк и целевые регионы без публикации секретов; (4) разрешить отдельно запросы LG/Samsung о Partner/old groups/fees; (5) выбрать допустимые ограничения больших XMLTV и provider headers при No-Go; (6) утвердить бюджеты и приоритет бесплатного выпуска без рекламы; (7) согласовать product demo hosting и права на ассеты; (8) отдельно разрешить реализацию/публикацию Issues.

Проверено: исходники/config/history schemas/test definitions/документация; read-only GitHub open issues (22) и Project5 (228/228 cards); FFmpeg AAR checksum и ELF align. Пользовательские файлы не перезаписывались; PLAN дополнен задачей и решением аудита. Во время работы внешний процесс менял AGENTS/CLAUDE и индекс Git, некоторые прежние untracked документы исчезли из списка. Аудит не выполнял staging/commit/restore и не отменял чужие изменения. Аудит меняет только документацию и добавляет запись в living plan.

Не выполнялось: Gradle/unit/UI/device/release builds, installs, Kotlin/JS PoC, playback на LG/Samsung/Android, измерения runtime/performance, проверка Console account eligibility и запросы производителей. Документные проверки выполнены: 9 документов, 164 локальные ссылки без отсутствующих файлов; 67 уникальных task IDs, полный DAG без циклов, 14 последовательных MPT IDs со статусом ⬜, 7 файлов schema history на месте. git diff --check и git diff --cached --check прошли; проверка staged diff была read-only, индекс аудит не менял. Это не тесты приложения. Никаких commits/PR/Issues/Projects mutations нет.

**Первая задача после утверждения — MP-001:** подтвердить доступность публикации/обновлений для выбранных model groups и условия seller/регионов; параллельно подготовить перечень доступного оборудования. Следующая техническая — MP-002, минимальный конечный Kotlin/JS ES5 bundle. Большой перенос до этих gates не начинать.

Созданы: MULTIPLATFORM_AUDIT.md, MULTIPLATFORM_CODE_AUDIT.md, MULTIPLATFORM_WEBOS.md, MULTIPLATFORM_TIZEN.md, MULTIPLATFORM_TASKS.md, spec/34-multiplatform.md. Дополнены: spec/00-overview.md, spec/01-architecture.md, spec/90-roadmap.md и корневой PLAN.md. В каждом внешнем источнике дата проверки 30.11.2026, неизвестное помечено. По завершении аудита работа останавливается до утверждения архитектуры/плана.
