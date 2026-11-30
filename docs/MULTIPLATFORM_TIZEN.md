# Fervo TV: Samsung Tizen — исследование платформы

Дата проверки публичной официальной документации: **30.11.2026**. Статус: исследование, не реализация и не аппаратная приёмка. Дополняет [аудит](MULTIPLATFORM_AUDIT.md); нормативные требования остаются в `docs/spec/`. Все предложения ниже требуют утверждения общей архитектуры. В Seller Office не входили, аккаунты/заявки не создавали.

## 1. Вывод и граница поддержки

Tizen 2.4 (2016) оставить **экспериментальным нижним ориентиром**, а не обещанием выпуска. Он требует проверки сети, сертификатов, итогового JS и импорта на реальном телевизоре. Практический кандидат первого выпуска — Tizen 3.0+ (2017), если проходят проверки и доступны группы публикации. Даже 3.0 требует ES5-сборки и полифилов. Окончательный минимум определяют PoC и ответ Samsung. До этого ни одно поколение не объявляется поддержанным Fervo TV.

Нативное Android-приложение сохраняется. Для Samsung предлагается общий с LG лёгкий DOM-клиент с небольшим адаптером AVPlay, ввода, жизненного цикла, хранения и упаковки. Не переносить Media3, FFmpeg AAR или Compose Android в WGT. Не включать Samsung Legacy Platform до 2015: новые legacy-подачи не принимаются ([Application Registration Q&A](https://developer.samsung.com/tv-seller-office/faq/application-registration.html)).

## 2. Поколения и браузерные возможности

Данные таблицы — возможности платформы из [Web Engine Specifications](https://developer.samsung.com/smarttv/develop/specifications/web-engine-specifications.html), не результаты Fervo TV. В HTML источника есть объединённые ячейки: Promise для Tizen 3.0 указан **No**, хотя Chromium 47 обычно ассоциируется с Promise; для продукта ориентироваться на Samsung и проверять probe, не выводить возможности только из номера Chromium.

| Tizen | Год | Движок | Fetch / ReadableStream | Promise | TypedArray | IndexedDB / SharedWorker |
|---|---:|---|---|---|---|---|
| 2.3 | 2015 | WebKit r152340 | нет / нет | нет | нет | да / да |
| 2.4 | 2016 | WebKit r152340 | нет / нет | нет | да | да / да |
| 3.0 | 2017 | Chromium 47 | да / да | нет | да | да / да |
| 4.0 | 2018 | Chromium 56 | да / да | да | да | да / да |
| 5.0 | 2019 | Chromium 63 | да / да | да | да | да / да |
| 5.5 | 2020 | Chromium 69 | да / да | да | да | да / да |
| 6.0 | 2021 | Chromium 76 | да / да | да | да | да / да |
| 6.5 | 2022 | Chromium 85 | да / да | да | да | да / да |
| 7.0 | 2023 | Chromium 94 | да / да | да | да | да / да |
| 8.0 | 2024 | Chromium 108 | да / да | да | да | да / да |
| 9.0 | 2025 | Chromium 120 | да / да | да | да | да / да |
| 10.0 | 2026 | Chromium 130 | да / да | да | да | да / да |

ES6 поддерживается частями; обозначение «CSS3» не гарантирует одинаковую раскладку. Предложение для общей сборки: ES5 script/IIFE, без ESM, dynamic import и обязательного Wasm; простые block/absolute/Flex с проверенным fallback. Grid, gap, CSS variables, filter/backdrop-filter не являются базовыми требованиями. XHR — fallback, который нужно проверить в установленном WGT; наличие Fetch не доказывает потоковый ответ конкретного сервера. Dedicated Worker проверить отдельно от SharedWorker; парсер/IndexedDB внутри worker проверить комбинацией, не отдельными `typeof`.

[WebAssembly overview](https://developer.samsung.com/smarttv/develop/extension-libraries/webassembly/overview.html) заявляет Wasm с **Tizen 5.5/2020**. Этого недостаточно для Compose/Wasm: отдельно нужны конкретные расширения runtime, включая Wasm GC. Для нижней границы 2.4 Wasm исключается из обязательного пути.

[General Specifications](https://developer.samsung.com/smarttv/develop/specifications/general-specifications.html) указывает UI 1920×1080; с линейки 2023 есть обновления ОС, поэтому год телевизора не заменяет проверку текущего firmware/API. Фиксированного публичного бюджета RAM для всех моделей нет: измерить худшую model group, учитывать память браузера, декодера и изображений вместе.

## 3. Запуск, установка, магазин и обновления — разные статусы

| Группа | Технический запуск | Developer install | Новая публикация | Обновление опубликованного |
|---|---|---|---|---|
| 2015 / 2.3 | исследование сверх основного плана | исторический workflow; текущая работоспособность не проверена | не подтверждена | не подтверждено |
| 2016 / 2.4 | кандидат PoC ES5 | нужен TV, firmware, сертификат и актуальный SDK | не подтверждена | не подтверждено |
| 2017–2019 / 3.0–5.0 | кандидат основного PoC | документирован общий TV workflow; не проверен на устройстве | уточнить доступные model groups | уточнить отдельно от новой подачи |
| 2020–2022 / 5.5–6.5 | кандидат PoC | тот же статус | требуются Seller Office и QA | только для одобренных групп/стран |
| 2023–2026 / 7–10 | кандидат PoC с учётом upgrade | тот же статус | требуются Seller Office и QA | сохранять совместимый app ID/подпись |

[TV Model Groups](https://developer.samsung.com/smarttv/develop/specifications/tv-model-groups.html) сохраняет старые группы, но это **не свидетельство**, что сейчас принимаются новые приложения для них. Там же сказано: TV Extension 1.0/2.0 для Tizen 2.3/2.4 больше не поддерживаются из-за проблем безопасности. Снятие старого инструмента не равно запрету запуска или магазина; нужно выяснить совместимый современный инструмент.

[TV Device](https://developer.samsung.com/smarttv/develop/getting-started/using-sdk/tv-device.html) описывает Developer Mode, подключение компьютера и запуск с TV SDK. USB-установка не поддерживается. Поведение simulator, emulator и TV различается. Для старых TV заранее проверить firmware, открытие Developer Mode, связь, DUID, разрешение установки, подпись и Inspector. Developer install не использовать как способ доставки пользователям или как проверку store updates.

## 4. Видеоплеер и матрица функций

Выбор кандидата — AVPlay. [Playback Using AVPlay](https://developer.samsung.com/smarttv/develop/guides/multimedia/media-playback/using-avplay.html) описывает состояния NONE → IDLE → READY → PLAYING/PAUSED; методы допустимы только в определённых состояниях. `object type="application/avplayer"` и видеопрямоугольник принадлежат платформенному адаптеру. `setDisplayRect` считает координаты в **1920×1080**, независимо от viewport. Привилегия `avplay` с 2015 не используется; DRM проверяется отдельно.

**Предложение Fervo TV:** один владелец сессии и видеоповерхности на время preview/fullscreen. Менять прямоугольник и DOM-слои, не делать `close/open/prepare`. Проверка: журнал вызовов, непрерывность playback time, отсутствие нового запроса открытия источника/переподключения на контролируемом сервере, видимость кадров и звук. Это архитектурная цель, пока не доказанная на TV. DOM `z-index` не превращает аппаратный видеослой в обычный DOM: проверить прозрачность фона, перекрытие меню/субтитрами, popup, compositor и возврат фокуса. CSS transform/canvas snapshot видео не требовать.

| Функция | Samsung-кандидат | Ограничение/проверка |
|---|---|---|
| HLS, DASH | AVPlay adaptive streaming | версии manifest, сегменты, codecs и DRM проверять раздельно |
| Прямой HTTP MPEG-TS | AVPlay, исследование | наличие контейнера TS в спецификации не доказывает бесконечный live HTTP TS |
| MP4 / MKV | нативный декодер | профиль, bitrate, fps, индекс и audio зависят от model group |
| Аппаратное видео | платформенный путь | разрешение/профили не определять по Tizen version |
| Audio tracks | API есть | DASH AUDIO с Tizen 5.0; проверить переключение и состояние |
| Встроенные субтитры | AVPlay/собственный текстовый слой | `TEXT` в `setSelectTrack` не поддержан для DASH |
| Внешние субтитры | `setExternalSubtitlePath` | загрузка/локальный путь, формат и charset — platform adapter |
| Задержка субтитров | `setSubtitlePosition` | внешний subtitle, миллисекунды; тест ± |
| Задержка аудио / эквалайзер | не обещать | общего аналога Android AudioProcessor не подтверждено |
| Скорость | `setSpeed` | дискретные коэффициенты/протокол; не обещать Android 0.5×/1.25× |
| Aspect/scale | `setDisplayMethod` | Letterbox/fullscreen/auto; произвольный zoom отдельно |
| Seek / catch-up | API + правило URL провайдера | seekability/live window, серверный архив не создаётся клиентом |
| Preview → fullscreen | одна AVPlay-сессия | обязательный аппаратный gate |
| PiP / несколько IPTV | отключено по умолчанию | TVWindow broadcast PiP не равно второму IPTV-декодеру |
| MultiView | исследование | `IN_APP_MULTIVIEW` с Tizen 7; B2B mixer не переносить на retail TV |
| DRM | отдельная capabilities-матрица | лицензия, сертификаты, устройства и легальный test stream |
| Восстановление сети | общий контроллер + адаптер | ограниченные retry, cancel, generation ID против поздних callbacks |

Методы/ограничения этой таблицы сверены с [AVPlay API](https://developer.samsung.com/smarttv/develop/api-references/samsung-product-api-references/avplay-api.html). Наличие метода не означает, что комбинация протокола и файла воспроизводится на каждом TV.

[Adaptive Streaming](https://developer.samsung.com/smarttv/develop/guides/multimedia/adaptive-streaming.html) — исходная точка протокольных fixtures; [Subtitles](https://developer.samsung.com/smarttv/develop/guides/multimedia/subtitles.html) — отдельной матрицы текстовых форматов; [Media Specifications](https://developer.samsung.com/smarttv/develop/specifications/media-specifications.html) — DRM/MSE/EME. Widevine Modular заявлен с 2.4, но старый EME 0.1b отличается от современных браузеров: не подключать современный JS DRM-player без проверки.

[2018 Video Specifications](https://developer.samsung.com/smarttv/develop/specifications/media-specifications/2018-tv-video-specifications.html) прямо исключает DTS на 2018 TV и показывает разные пределы для PREMIUM/STANDARD. Android FFmpeg-аудио не закрывает этот пробел Samsung. Минимальный проверочный поток — H.264/AAC; HEVC, AC3/EAC3, DTS, TrueHD и 4K проверять отдельно, недоступность показывать до/после ошибки понятным сообщением. Для остальных годов выбирать таблицу именно данного model year из Media Specifications, не экстраполировать данные 2018.

## 5. Сеть: два разных пути

**Каталоги/EPG** идут через Fetch/XHR или подтверждённый платформенный download. **Видеопоток** идёт через AVPlay и имеет отдельные cookies/заголовки/TLS/redirect. Успех одного пути не доказывает другой.

[Configuring Web Applications](https://developer.samsung.com/smarttv/develop/guides/fundamentals/configuring-tv-applications.html) требует `config.xml`, WARP network access policy и соответствующих privileges. По умолчанию внешняя сеть запрещена. Для произвольных пользовательских IPTV-hosts потребуется обоснованная политика внешнего доступа и CSP. `access origin="*"` не считать доказательством отмены CORS. Минимум прав: internet по API, tv.inputdevice для дополнительных клавиш, filesystem только при использовании, DRM privilege только для DRM. Не запрашивать partner APIs заранее.

[Security Q&A](https://developer.samsung.com/smarttv/develop/faq/security.html) документирует TLS 1.0/1.1/1.2, SNI с **2017**, WebCrypto с **2017** и запрет вручную устанавливать `Origin`. Поэтому 2016/2.4 может не соединиться с HTTPS endpoint на shared hosting; не лечить это отключением TLS-проверки. Публичная страница не доказывает, что все современные шифры/root CA присутствуют в старом firmware.

AVPlay предоставляет `USER_AGENT` и `COOKIE`; это не универсальный `Map<String,String>` для всех запросов. Произвольные Referer/Authorization/X-* и передача заголовков на сегменты/редиректы **не подтверждены**. Fetch/XHR не обходят forbidden headers. Кандидат интерфейса `HttpCapabilities`: customHeaderNames, userAgentOverride, refererOverride, streamingBody, cancellation, responseHeaders, localDownload. Значения подтверждаются устройством и известным путём запроса.

Нужен стенд со следующими endpoint: Xtream JSON; M3U/XMLTV; HTTP→HTTPS и HTTPS→HTTP redirects; cookies/auth; CORS разрешён/нет/preflight denied; UA/Referer/X-test echo; gzip по HTTP Content-Encoding и `.gz` как файл; плохой TLS/chain/SNI; timeout/abort/обрыв. Лог сервера — только synthetic учётные данные. Проверять установленный WGT и hosted HTTPS страницу отдельно. Протоколировать origin/preflight/status/полученные сервером headers, а не только console `success`.

**Ограничения импорта 2.4:** XHR может буферизовать весь ответ; `onprogress`/worker не делает его потоковым. Большой XMLTV запрещено молча переводить в `responseText` + DOMParser. Исследовать Download API → локальный файл → кусочное чтение/распаковка/парсер → batch IndexedDB; подтвердить границы памяти. Если такой путь не проходит: отключить большой импорт с объяснением/лимитом, предложить короткий EPG провайдера, меньший источник или поднять минимум устройств решением владельца. Не добавлять обязательный внешний proxy.

[Application Testing Q&A](https://developer.samsung.com/smarttv/develop/faq/application-testing.html) не даёт основания считать обычный native `.tpk` сервис доступным для TV Web приложений. Старые NaCl/PPAPI нельзя брать фундаментом: [Product Compatibility Matrix](https://developer.samsung.com/smarttv/develop/api-references/pepper-api-references/product-compatibility-matrix.html) сообщает окончание поддержки NaCl после продуктов 2021. Нативный локальный HTTP-мост исключить из базового решения до письменного подтверждения Samsung о retail TV, privilege и store approval. Сокеты/Wasm-расширения новых моделей не решают baseline 2.4.

## 6. Хранение, большие данные и безопасность

[Using Web Storage](https://developer.samsung.com/smarttv/develop/guides/data-handling/using-web-storage.html): localStorage ограничен **5 MB**; использовать только для небольших настроек, не каталога/EPG. IndexedDB — кандидат для каталогов, пользовательских данных и поколений импорта. Поддержка API не доказывает свободную квоту, стойкость и скорость. Общую фиксированную квоту IndexedDB/RAM для всех лет публичная документация не подтверждает. `unlimitedstorage` не означает бесконечный flash.

[Managing File Operations](https://developer.samsung.com/smarttv/develop/guides/data-handling/managing-file-operations.html) даёт официальный файловый путь, но не готовую SQL-базу. WebSQL встречается в API/privileges, однако не назначается общей технологией: сначала IDB и bounded queries. Не переносить Room/FTS4 SQL напрямую. Тестовый набор: 100k channels, 150k VOD, большой XMLTV с ненужными программами, индексы source/category/order/channel/time; поиск с единым ё/е и token-prefix поведением; миграция versionchange; прерванная batch-запись; quota failure; cold reopen; update и удаление приложения.

Предлагаемый commit импорта: записи нового generation → проверка итогов → переключение active generation → отложенная очистка старого. Индекс/миграции имеют версию; user edits и favorites не удаляются при обновлении каталога. Это предложение, не текущая реализация. Квота должна учитывать временное соседство двух поколений; измерить и отказать до разрушения старого каталога. Длинный поиск/парсер выполнять вне UI, если worker API пригоден; иначе ограниченные порции с yield, без копирования всего каталога через postMessage.

Не хранить пароли в DOM/логах/telemetry. JS-хранилище и доступный WebCrypto не равны Android Keystore: локальное шифрование с ключом рядом с ciphertext не даёт полноценной защиты устройства. Для 2.4 особенно нужен отдельный выбор политики сохранения секретов/зашифрованной копии. CSP минимален для собственного кода, provider URL используется только сетевым/медиа адаптером; названия/EPG выводятся текстом, изображения с ограничениями; не выполнять HTML/JS из плейлиста. [Application Security](https://developer.samsung.com/smarttv/develop/guides/fundamentals/application-security.html) — проверочный список vendor security guidance.

## 7. Пульт и жизненный цикл

[Remote Control](https://developer.samsung.com/smarttv/develop/guides/user-interaction/remote-control.html): стрелки/Enter/Back доступны без регистрации; дополнительные клавиши получать через `getSupportedKeys` и регистрировать по имени. Batch registration с 2016. Smart Remote имеет виртуальные дополнительные кнопки; каждое действие должно оставаться доступно без физической цифры/цвета. Системный Exit не перехватывать.

[Terminating Applications](https://developer.samsung.com/smarttv/develop/guides/fundamentals/terminating-applications.html): Back возвращает с detail, с home — подтверждение выхода; долгий Return/Exit завершает приложение. [Multitasking](https://developer.samsung.com/smarttv/develop/guides/fundamentals/multitasking.html): правильно сохранять/восстанавливать состояние, учитывать приостановку JS; малопамятные model groups имеют исключения. По `visibilitychange` платформенный адаптер освобождает/приостанавливает видео и сохраняет необходимые данные; не рассчитывать на фоновые JS timers, запись и reminders после выключения TV. Проверить возвращение текущего канала, фокуса и позиции VOD после Home/standby/другого приложения.

UI PoC: вертикальные каналы + EPG window + popup над видео + IME. Предлагаемые собственные критерии, не обещания Samsung: ≤300 смонтированных строк live-списка и ≤800 ячеек EPG при фиксированном viewport (не лимит всех DOM nodes), p95 реакции фокуса ≤100 ms, отсутствие полного DOM для 100k элементов, анимации только transform/opacity по измерениям. Без SVG-иконок по умолчанию на старых TV: [Feature Support Q&A](https://developer.samsung.com/smarttv/develop/faq/specifications-and-feature-support.html) рекомендует PNG/JPG; проверить реальное отображение выбранных общих иконок.

## 8. Подпись, сборка и обновления

[Creating Certificates](https://developer.samsung.com/smarttv/develop/getting-started/setting-up-sdk/creating-certificates.html): профиль содержит author и distributor certificates; тестовый DUID добавляется в distributor. Для обновлений сохранить исходный author certificate. `.p12`, пароли и generated profile не коммитить; encrypted backup вне repo, CI secrets/environment с ручным разрешением release. На CI закрепить версию TV SDK/Certificate Extension и доказать работу без интерактивного логина; автоматизация certificate issuance пока не подтверждена.

Предлагаемый WGT pipeline: общий JS/CSS bundle → Samsung `config.xml`/иконки → TV SDK build → signature через отдельный security profile → проверка содержимого, версии и подписи → immutable artifact + sha256. В [Registering Applications](https://developer.samsung.com/tv-seller-office/guides/applications/registering-application.html) WGT указан для Tizen Web, TPK — для .NET; это не разрешение произвольного native сервиса. Предлагаемые Make цели: `web-build`, `tizen-build`, `tizen-sign`, `tizen-install`, `tizen-run`, `tizen-check`. Они ещё не существуют; точные CLI options закрепить в задаче по выбранному SDK.

Версия продукта едина, выпуски независимы. WGT version `major.minor.patch` ограничен vendor диапазонами (0–255/0–255/0–65535); хранить отображение release metadata, не переключать platform version импровизированно. Store update проверять с сохранёнными sources/favorites/history; developer reinstall отдельно и не считать гарантией сохранения данных.

## 9. Магазин, география и монетизация

| Вопрос | Проверенный статус / следующий шаг |
|---|---|
| Аккаунт | Samsung Account → TV Seller Office Public Seller ([Membership](https://developer.samsung.com/tv-seller-office/guides/membership/becoming-seller-office-member.html)) |
| Public / Partner | Public — US; вне US необходим Partner, Content Manager approval; группа и company information ([Becoming Partners](https://developer.samsung.com/tv-seller-office/guides/membership/becoming-partner.html)) |
| Юрлицо | [Managing Seller Groups](https://developer.samsung.com/tv-seller-office/guides/membership/managing-seller-group.html) различает Individual и Company/Business; требование юрлица именно для международного Partner данного владельца уточнить |
| Россия / идентификация / fee | публичные материалы не дают достаточного подтверждения допуска российского нового продавца, необходимых документов, текущих платежей и payout. Административный блокер; не утверждать ни запрет, ни разрешение |
| Бесплатное приложение | всё равно регистрация, package, metadata, model groups/countries и QA; бесплатность не даёт международное распространение |
| Новые приложения на старые TV | перечень поддержанных групп в account и письменное подтверждение Samsung; публичной гарантии 2015/16 нет |
| Updates старых TV | спросить отдельно от новых submissions: продолжает ли магазин выдавать новые версии существующих app IDs |
| QA | [Registration Q&A](https://developer.samsung.com/tv-seller-office/faq/application-registration.html): certification, исправления и повторная подача; дать легальный demo и синтетический provider account без личных данных |
| Материалы | title/description, icons/screenshots, support, service countries, age rating, тестовая инструкция; точные размеры брать в актуальной форме/гайде при подаче |
| Privacy | при сборе данных требуется URL policy на английском, для Korea также корейский; сам факт доступа рекламы/SDK проверяется как data collection |
| IPTV | нет найденного blanket approval. Уточнить general IPTV player, arbitrary user URLs, adult-source boundaries, права demo и регионы. Не включать коммерческие каналы без лицензии |
| Реклама | внешний SDK отдельно оценивается на старом engine и store policy; Samsung Ads не считать автоматически доступной сетью/payout для российского разработчика |
| Платное отключение | кандидат entitlement от Samsung Checkout; eligibility, страны, банки, налоги и правила digital goods подтвердить до реализации |

[Tizen ID for Advertising](https://developer.samsung.com/smarttv/develop/guides/unique-identifiers-for-smarttv/tizen-id-for-advertising.html) и [AdInfo API](https://developer.samsung.com/smarttv/develop/api-references/samsung-product-api-references/adinfo-api.html): уважать Limit Ad Tracking/согласие, reset TIFA, HTTPS, не связывать идентификатор с DUID/MAC и прежним TIFA. Это не основание делать идентификатор обязательным для просмотра. Рекламный провайдер должен возвращать `unavailable` без поломки плеера, не получать IPTV URL/пароль. Контракт общего ядра — рекламная возможность и результат, SDK/consent UI/платежи остаются адаптером.

Старые таблицы Checkout с Россией в списке потребительских валют не подтверждают регистрацию/выплаты разработчику из РФ сейчас. Не смешивать Samsung Galaxy Store с Samsung Apps TV.

## 10. Samsung Go/No-Go и методика PoC

| Gate | Условие Go | No-Go / альтернатива |
|---|---|---|
| S1: 2.4 executable | полный production Kotlin/JS + выбранный UI, polyfills, boot и unit vectors в signed WGT на 2016 TV | сравнить TS-only shared web; поднять минимум до 3.0+ после решения владельца |
| S2: direct provider | каталоги, EPG и media доступны без внешнего обязательного proxy; известны headers/TLS ограничения | capabilities + ограниченный сценарий или поднятие minimum; не отправлять секреты посреднику |
| S3: импорт | 100k channels и большой XMLTV без OOM, контроль пиков/отмены/атомарности | file/chunk path; ограниченная функция; исключение группы только явно |
| S4: playback | HLS + live TS, overlay/remote, ошибки и preview→fullscreen без reopen на выбранной model group | ограничить протоколы/группы; не заявлять full parity |
| S5: store | Samsung письменно подтверждает новые submissions/updates для model groups и регистрацию владельца | запуск исследования без обещания публикации; пересмотр рынков/минимума |
| S6: international | Partner approval и подтверждение стран | US-only не отвечает цели мирового релиза; решение владельца до масштабной разработки |

Каждый run сохраняет: модель/model group, serial/DUID только локально с редактированием перед публикацией, firmware, Tizen version, SDK, git SHA, bundle sha256, подпись, privacy settings, видео/скрин, тестовые входы и server log с synthetic credentials. Минимум: 2016/2.4; 2017/3.0; одна 2018/4.0; слабая 2020+ и современная 2023+ (для SNI/DRM/codec различий). Нет устройства — подготовленный сценарий остаётся `not run`.

Последовательность: включить Developer Mode вручную → добавить test DUID → собрать/подписать WGT → установить → сохранить API probe → выполнить сетевую матрицу → импорт/IDB/migration/quota → HLS/TS/tracks/subtitles/overlay/fullscreen → 100 переключений и 30 минут playback → Home/standby/resume → обновление пакета → собрать доступные профили/тайминги. `performance.memory` может отсутствовать; отсутствие API не считается нулевой памятью. При недоступном process RSS фиксировать Inspector heap/trace плюс crash/kill и запросить vendor методику полной памяти.

Предлагаемые измерения: cold launch p50/p95 (20), focus latency p95 (200 key events), tune-to-first-frame p50/p95 (100), peak JS heap и доступная process memory до/после импорта, размер WGT/raw/gzip bundle, IDB size, p95 поиска/первой страницы, 100 preview/fullscreen переходов без reopen, отсутствие утечки после GC и 100 tune cycles. Числа являются планом проверки, фактических результатов нет.

## 11. Вопросы Samsung для отправки владельцем после отдельного разрешения

1. Принимаются ли в ноябре 2026 новые general IPTV player WGT для 2015/2.3, 2016/2.4, 2017/3.0? Какие конкретные model groups/страны закрыты? Отличаются ли правила для updates существующих app IDs?
2. Может ли физлицо/ИП/юрлицо РФ зарегистрировать TV Seller, пройти верификацию и получить Partner для международного распространения? Какие документы, сборы, регионы и банковские ограничения действуют?
3. Кто Content Manager для Fervo TV, возможно ли согласование Partner без договора на собственный медиакаталог, если приложение лишь играет источники пользователя?
4. Какая версия актуального TV SDK/Certificate Extension поддерживает signed developer install на 2016 при снятых Extensions 1/2? Как восстановить author certificate/обновлять distributor?
5. Какие прямые XHR/Fetch cross-origin/HTTP/HTTPS/headers разрешены в packaged WGT? Отличия от hosted HTTPS; произвольные IPTV domains и CSP; AVPlay Referer/Authorization/custom headers для manifest/segments/redirect?
6. Есть ли официальный retail TV сервис для bounded HTTP download/decompression/chunking на 2.4, допустимый в магазине? Какие RAM/IDB/file quotas и гарантии сохранения при update/eviction?
7. Подтвердите поддержку бесконечного HTTP MPEG-TS, Audio/DASH track switch, внешних subtitle offsets и preview/fullscreen без повторного open по нужным model groups.
8. Каковы требования к демонстрационному контенту, provider account и moderation для general IPTV player? Допускаются ли пользовательские источники потенциально с ограниченным контентом?
9. Какие CTV ad SDK и Checkout доступны для данного seller/рынков и старых TV? Возможны ли выплаты в РФ? Нужны ли дополнительные согласия/контракты для TIFA/paid ad removal?

**Проверки в этом аудите:** прочитаны публичные официальные страницы и их таблицы; составлены проверяемые hypotheses и gates. Аппаратных запусков, WGT-сборки/подписи, регистрации Seller и подтверждения Samsung не было. Риск: технический запуск старого JS сам по себе не обеспечивает сеть, плеер или официальный выпуск.
