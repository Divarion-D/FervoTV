# Fervo TV: исследование LG webOS TV

Дата проверки официальных источников: **30.11.2026**. Это приложение к [аудиту](MULTIPLATFORM_AUDIT.md), а не обещание поддержки устройств. Исследование выполнено по документации; установка IPK, запуск Kotlin/JS и аппаратные измерения **не выполнялись**.

Обозначения: **Д** — прямо документировано; **П** — предположение по версии движка, требует feature probe и запуска итогового пакета; **?** — не подтверждено. Возможность исполнения, Developer Mode, публикация нового приложения и доставка обновлений оцениваются отдельно.

## Поколения и граница поддержки

| webOS TV | Год | Движок приложений (Д) | Предлагаемый охват Fervo TV | Developer Mode | Новый листинг / обновления магазина |
|---|---:|---|---|---|---|
| 1.x | 2014 | WebKit 537.41 | дополнительное исследование, вне MVP | текущий официальный путь не подтверждён | ? / ? |
| 2.x | 2015 | WebKit 538.2 | дополнительное исследование, вне MVP | текущий официальный путь не подтверждён | ? / ? |
| 3.x | 2016–2017 | Chromium 38 | нижняя техническая цель PoC | документирован с 3.0, доступность приложения зависит от ТВ/региона | ? / ? |
| 4.x | 2018–2019 | Chromium 53 | основная цель PoC | тот же путь, нужен реальный ТВ | ? / ? |
| 5.x | 2020 | Chromium 68 | основная цель PoC | тот же путь | ? / ? |
| 6.x | 2021 | Chromium 79 | основная цель PoC | тот же путь | ? / ? |
| 22 | 2022 | Chromium 87 | основная цель PoC | тот же путь | ? / ? |
| 23 | 2023 | Chromium 94 | основная цель PoC | тот же путь | ? / ? |
| 24 | 2024 | Chromium 108 | основная цель PoC | тот же путь | ? / ? |
| 25 | 2025 | Chromium 120 | основная цель PoC | тот же путь | ? / ? |
| 26 | 2026 | Chromium 132 | основная цель PoC, проверить ACG | тот же путь | ? / ? |

Версии и годы: [LG Web API and Web Engine](https://webostv.developer.lge.com/develop/specifications/web-api-and-web-engine). На 1/2 браузер пользователя и runtime приложений различаются; запуск сайта в браузере не проверяет приложение. [Текущий CLI guide](https://webostv.developer.lge.com/develop/tools/cli-dev-guide) указывает Developer Mode начиная с 3.0. Список SDK/движков не подтверждает приём новых приложений для этих лет. Для каждого года нужен ответ Seller Lounge о доступных model groups.

## JavaScript, CSS и данные

| Возможность | 1.x | 2.x | 3.x | 4.x | 5.x | 6.x | 22–26 |
|---|---|---|---|---|---|---|---|
| JavaScript | ES5 частично (Д) | ES5 частично (Д) | ES5 + часть ES6 (Д) | ES6 частично (Д) | проверять bundle (П) | проверять bundle (П) | проверять bundle (П) |
| Promise | нет (Д) | нет (Д) | частично (Д) | есть (Д) | П | П | П |
| TypedArray | частично (Д) | частично (Д) | частично (Д) | есть (Д) | П | П | П |
| CSS flex | Д для 1.2 | Д | Д | П | П | П | П |
| CSS Grid / custom properties | ? / ? | ? / ? | не закладывать | не закладывать | П / П | П / П | П / П |
| Fetch | не закладывать | не закладывать | не закладывать | П | П | П | П |
| XMLHttpRequest | проверить | проверить | проверить | проверить | проверить | проверить | проверить |
| LocalStorage | Д для 1.2 | Д | Д | П | П | П | П |
| IndexedDB | Д для 1.2 | Д | Д, API частичен | П | П | П | П |
| Web Workers | Д для 1.2 | Д | Д | П | П | П | П |
| HTTP response streaming в web runtime | не закладывать | не закладывать | не закладывать | ? | П | П | П |
| WebAssembly | не закладывать | не закладывать | не закладывать | не закладывать | П | П | П |
| ES Modules / dynamic import | не закладывать | не закладывать | не закладывать | не закладывать | не требовать | не требовать | не требовать |

Источники Д: [LG Supported Standard Web APIs, редакция 06.11.2019](https://webostv.developer.lge.com/assets/web-api/Supported_Standard_Web_APIs_2019.pdf), разделы HTML/CSS и ECMAScript. Проверен исходный PDF, включая визуальную разметку: пустая колонка HTML/CSS для webOS 4.0 не означает «не поддерживается», а Emulator 3.x — отдельная колонка. Старый документ остаётся размещён LG, но не доказывает поведение каждого firmware. Для 4+ LG предлагает ориентироваться на движок и предупреждает об отличиях платформенных API от настольного Chrome.

Практический вывод (проектное решение): сначала один ES5 classic-script bundle, без Wasm и обязательного ESM; транспилировать также Kotlin runtime и все зависимости. Включать только измеренно необходимые полифилы. Проверять наличие `XMLHttpRequest`, `Promise`, `Uint8Array`, IndexedDB, Worker и операции с ними, а не только имена глобальных объектов. Kotlin coroutine/serialization и UI runtime должны попасть в этот же проверяемый артефакт. Для 1/2 нужен отдельный результат исследования, а не автоматическое расширение обещания с 3.x. Legacy/Modern профили вводить только при доказанной выгоде Modern и неприемлемой цене единого bundle.

Для XHR недостаточно событий progress: удерживаемый `responseText` может расти до размера всего XMLTV. Нужен замер heap/RSS на 100 000 M3U и большом gzip XMLTV. Если bounded streaming не подтверждён, не разрешать большой импорт целиком в память: использовать официальный локальный service после отдельной проверки или честный лимит размера с сохранением прежней базы.

## Сеть, CORS и локальный сервис

[LG CORS FAQ](https://webostv.developer.lge.com/faq/how-to-solve-the-problem-if-cors-occurs) прямо требует серверную настройку CORS. Упаковка в IPK, Ktor/JS, Fetch и XHR не дают доказанного обхода origin policy. На устройстве проверить отдельно packaged `file:` и hosted `https:`; запросы к API, изображениям и native video могут идти разными стеками. Cookies в packaged приложениях не поддерживаются, поэтому нельзя проектировать вход как браузерную cookie-сессию без отдельного подтверждения [LG engine specification](https://webostv.developer.lge.com/develop/specifications/web-api-and-web-engine).

| Сценарий | Предварительная оценка | Обязательная проверка |
|---|---|---|
| Xtream GET с параметрами | возможен при разрешённом origin и TLS | CORS разрешён/запрещён, редиректы, 401/403, отмена |
| HTTP источник из HTTPS hosted приложения | риск Mixed Content | сравнить packaged/hosted, API/логотипы/video |
| Authorization / дополнительные заголовки | preflight и platform policy | проверить заголовок на контролируемом сервере и OPTIONS |
| User-Agent / Referer | универсальная установка не доказана | server-side echo, отдельно native HLS и XHR |
| gzip Content-Encoding | распаковка web stack требует проверки | передача compressed/decompressed byte count |
| `.xml.gz` как содержимое | отдельная распаковка | bounded decoder, zip/gzip bomb, отмена |
| TLS / сертификаты | зависит от firmware и сетевого стека | действующая/просроченная цепь, SNI, redirects между HTTP/HTTPS |

LG документирует TLS 1.2 для всех перечисленных поколений, TLS 1.3 с 5.x. ISRG Root X1 штатно с 5.0, а на 3/4 зависит от обновления. Это не обещание совместимости старого Node с тем же endpoint [TLS and Root Certificates](https://webostv.developer.lge.com/develop/specifications/tls).

Официальная альтернатива для больших импортов — JS service, поставляемый в одном IPK: низкоуровневая сеть, файлы, binary processing. Runtime: 1.x Node 0.10.15; 2.x 0.10.25; 3/4 0.12.2; 5/6 8.12.0; 22 12.21.0; 23 12.22.2; 24 16.19.1; 25 16.20.2; 26 20.12.2. Нативные C/C++ add-ons запрещены; загруженные сервисом файлы не становятся автоматически доступными web app [JS Service Basics](https://webostv.developer.lge.com/develop/guides/js-service-basics).

Проектное ограничение: service — кандидат адаптера импорта, не автоматически локальный proxy видеопотока. Проверить TLS, gzip, backpressure, lifetime, размер Luna-сообщений, квоты и допуск магазина. Передавать в UI небольшие страницы и прогресс; не сериализовать XMLTV целиком через Luna. Не слушать внешние интерфейсы, не принимать произвольные команды shell, не перенаправлять секреты стороннему сервису. В service проверять схемы URL, лимиты, редиректы и назначения; не превращать его в универсальный чужой HTTP proxy. Незавершённые операции/подписки определяют жизнь service, idle shutdown нужно учитывать [JS Service FAQ](https://webostv.developer.lge.com/develop/guides/js-service-faq).

## Хранилище и память

| Механизм | Применение | Граница / проверка |
|---|---|---|
| IndexedDB | кандидат общего web-хранилища каталогов и EPG | batch transactions, compound indexes, upgrade/abort, restart persistence, eviction; реальная quota неизвестна |
| LocalStorage | только небольшие несекретные настройки | синхронность и отсутствие общей транзакции; не каталог/EPG |
| DB8 | официальный LG JSON database с индексами | platform adapter только если IndexedDB не проходит; страницы до 500 объектов [DB8 Basics](https://webostv.developer.lge.com/develop/guides/db8-basic) |
| Media Database | исследовательская альтернатива большим наборам | доступность/права/квоты по поколениям [Media Database](https://webostv.developer.lge.com/develop/references/media-database) |
| SQLite | нет подтверждённого публичного SQL API для данного web app | не считать Node native sqlite допустимым |

Из открытых спецификаций не следует гарантированная одинаковая quota IndexedDB/DB8 и память приложения на всех LG. `requiredMemory` — заявленная минимальная потребность, а не резерв или лимит [appinfo.json](https://webostv.developer.lge.com/develop/references/appinfo-json). Нельзя приписывать всем моделям 250 МБ как аппаратный предел. Проверять на конкретном model/firmware, хранить отчёт процесса UI и service отдельно. Пакетная запись должна публиковать новую генерацию только после полного успеха; исчерпание quota не удаляет действующий каталог и пользовательские изменения. EPG хранить в ограниченном окне и очищать старые поколения после успешного переключения. Избранное/история не должны зависеть от существования кешированной программы.

## Видео: контейнер не равен протоколу

| Поколение | Файлы/кодеки по паспорту | HLS и прямой MPEG-TS | DASH | Аудио/субтитры |
|---|---|---|---|---|
| 1.x | MP4/MKV/TS, H.264 и перечисленные модельные варианты [паспорт](https://webostv.developer.lge.com/develop/specifications/video-audio-10) | HLS документирован; continuous TS ? | не обещать | конкретный профиль/внешние дорожки ? |
| 2.x | MP4/MKV/TS, H.264/HEVC по [паспорту](https://webostv.developer.lge.com/develop/specifications/video-audio-20) | HLS; continuous TS ? | не обещать | конкретный профиль ? |
| 3.x | H.264/HEVC, MKV с VP8/VP9, AAC/AC3/EAC3, WebVTT [паспорт 3.0](https://webostv.developer.lge.com/develop/specifications/video-audio-30) | HLS; EXT-X-MEDIA не поддержан до 3.5 включительно; continuous TS ? | через MSE/player, PoC | HLS multi-track нельзя обещать |
| 4.x | MP4/MKV/TS, H.264/HEVC, WebVTT [паспорт 4.0](https://webostv.developer.lge.com/develop/specifications/video-audio-40) | HLS с дополнительными ограничениями; TS ? | MSE/player, PoC | tracks по native API/формату, PoC |
| 5.x | те же контейнеры, AV1 с модельными пределами [паспорт](https://webostv.developer.lge.com/develop/specifications/video-audio-50) | HLS; TS ? | MSE/player, PoC | WebVTT, доступность tracks проверять |
| 6.x | модельные профили HEVC/AV1, MP4/MKV/TS [паспорт](https://webostv.developer.lge.com/develop/specifications/video-audio-60) | HLS; TS ? | MSE/player, PoC | WebVTT, tracks PoC |
| 22+ | брать паспорт конкретного выпуска, например [22](https://webostv.developer.lge.com/develop/specifications/video-audio-220) | HLS; TS ? | MSE/player, PoC | WebVTT; codec/DRM/model-dependent |

Общий источник протоколов: [Streaming Protocol and DRM](https://webostv.developer.lge.com/develop/specifications/streaming-protocol-drm). Native HTTP/HLS документированы; DASH не следует из наличия MSE. Live seek с 3.0; скорость, отличная от 1.0, не поддерживается по этой странице. HLS discontinuity ограничен, многоаудио/мультисубтитры требуют отдельной проверки формата и версии. Widevine Modular/PlayReady зависят от модели, версии, лицензии; L1 с 3.5. Не переносить Widevine Android API на LG. Прямой бесконечный TS, перемотка архива и неподписанные URL без расширения проверяются реальным сервером, а не `canPlayType`.

[LG FAQ о двух video](https://webostv.developer.lge.com/faq/can-i-use-two-video-tags-at-the-same-time) не поддерживает одновременные два `<video>` или `<video>`+`<audio>`. Поэтому `maxVideoStreams=1` по умолчанию; мультиэкран не обещать. Preview → fullscreen: сохранить один DOM `<video>`, источник и playback session, менять только прямоугольник; проверить по server connection id отсутствие нового запроса и по timeline отсутствие сброса позиции. Не монтировать второй player при смене экрана.

Задержка аудио, passthrough, внешние SRT/ASS, задержка subtitle, PiP вне приложения, multiview и software FFmpeg fallback не подтверждены для webOS-клиента. Скрывать контролы по capabilities. UI поверх аппаратного видео и fullscreen/screensaver проверять на ТВ; CSS transform/opacity на video может нарушить определение fullscreen [LG media FAQ](https://webostv.developer.lge.com/faq).

## Пульт и оформление

План UI: DOM, постоянный player element, виртуальные списки, ограниченная EPG-сетка, focus по стабильному ID. Команды DPAD/OK/Back, канальные/цифровые/цветные/media buttons свести в ту же модель действий, что Android; Magic Remote pointer и OK должны работать без отдельного сценария. Нельзя сделать интерфейс только для DPAD и пройти LG checklist [Self Checklist](https://webostv.developer.lge.com/distribute/app-self-checklist).

LG `Back` может обрабатываться History API либо событием 461 с `disableBackHistoryAPI`. [Back guide](https://webostv.developer.lge.com/develop/guides/back-button) и текущий Self Checklist различаются в формулировках выхода для новых версий (checklist отдельно называет 23–25). Вопрос для LG QA: какая комбинация системного выхода актуальна на выбранных группах. Не копировать Android double-Back без сверки. Resolution web UI — 720p/1080p, не 4K DOM; 4K video — отдельная возможность [appinfo](https://webostv.developer.lge.com/develop/references/appinfo-json).

## Магазин, регистрация и монетизация

| Предмет | Подтверждено / состояние на 30.11.2026 |
|---|---|
| Тип аккаунта | Individual и Corporate; юрлицо не универсальное условие для всех приложений [App Ecosystem](https://webostv.developer.lge.com/distribute/app-ecosystem) |
| Россия, идентификация, регистрационный платёж, вывод средств | публичной достаточной гарантии нет; административный blocker, запросить LG до обещания релиза |
| Новый листинг на 1/2/3/4/5/6/22+ | список открытых model groups не получен; подтвердить каждую группу отдельно |
| Обновление уже опубликованного приложения | требует отдельного одобрения; не равно праву нового листинга для той же старой группы |
| Пакет | IPK и изображения, UX scenario, заполненный актуальными фактическими результатами self-checklist; QA pretest/function/content [Approval Process](https://webostv.developer.lge.com/distribute/app-approval-process) |
| Подпись | review затем цифровая подпись и проверка при установке; не переносить Samsung author certificate workflow [Privacy Guideline](https://webostv.developer.lge.com/develop/guides/privacy-guideline) |
| Каталог/скриншоты | manifest id/title/type/main/icon/version; внешний store icon 400×400; точные актуальные размеры/количество screenshots и локали получить из Seller Lounge [appinfo](https://webostv.developer.lge.com/develop/references/appinfo-json) |
| Политика конфиденциальности | описать данные, хранение, получателей, управление согласием; сторонние SDK раскрывать; SDK для использования ТВ как residential proxy недопустим [Privacy Guideline](https://webostv.developer.lge.com/develop/guides/privacy-guideline) |
| Оплата отключения рекламы | LG Billing прекращён; LG рекомендует сторонний billing; иные решения могут требовать отдельного договора [In-App Purchase](https://webostv.developer.lge.com/develop/guides/in-app-purchase) |
| Реклама | наличие HTML SDK не подтверждает допуск/выплаты в России; сначала согласование сети, регионов, consent и LG QA; приложение полностью работает с NoAds |
| IPTV | специальное автоматическое разрешение для любого user-source player не найдено; дать легальные demo fixtures, права на изображения, объяснить отсутствие поставляемого IPTV-контента |

**ACG:** webOS 26 Re:New позволяет проверять declared access; для 27+ обязателен `requiredACG`, даже пустой массив при отсутствии Luna API. По опубликованному уведомлению LG CLI предупреждает с сентября 2026, блокировка упаковки/подачи без поля — с марта 2027. Это требование следует включить в план IPK и статическую проверку manifest [ACG Guide](https://webostv.developer.lge.com/develop/guides/acg-guide), [официальное уведомление](https://webostv.developer.lge.com/).

Seller Lounge главная доступна по [каноническому адресу](https://seller.lgappstv.com/seller/main/Main.lge); закрытые сведения аккаунта/заявок не проверялись. Регистрации и запросов поддержке не было.

## Воспроизводимая аппаратная приёмка PoC

Минимальные группы: физический 3.x, 4.x, один 5/6 и современный 22+; записать полный model, firmware, SDK, регион, UA. До их получения таблица возможностей — исследование. Браузер Chrome 38 на ПК полезен для syntax/runtime smoke, не заменяет media, storage, TLS или memory TV.

1. После разрешённой настройки владельцем Developer Mode добавить устройство `ares-setup-device`, получить ключ через `ares-novacom --device tv --getkey`; ключ вне Git.
2. Упаковать `ares-package <isolated-poc-dir> [<service-dir>]`, установить `ares-install --device tv <file.ipk>`, запустить `ares-launch --device tv <app-id>`; команды предполагают подготовленный SDK, пока не выполнялись.
3. Из одного финального bundle проверить Kotlin/JS runtime + coroutine/serialization + выбранный UI, отсутствие syntax/runtime ошибок и размер JS raw/gzip. Не оценивать успех по пустому Hello World.
4. Контролируемый HTTP fixture server отдаёт M3U 100k, Xtream JSON, XMLTV ≥300 МБ распакованного объёма, gzip, redirects, timeout/abort, 401/403/5xx, CORS allow/deny, header echo и HLS/direct TS/MP4/MKV/DASH. Использовать синтетический/разрешённый контент; не выгружать учётные данные провайдера в отчёт.
5. Измерить time-to-interactive, p95 key-to-focus, import duration, UI+service peak RSS, число DOM nodes, IDB размер, quota failure, повторный импорт, поиск и cold restart. Не смешивать JS heap с полной памятью процесса.
6. Во время HLS провести ≥100 переключений и ≥100 preview/fullscreen переходов; server-side счётчики и timeline показывают фактические соединения. UI поверх видео, pointer/DPAD, потеря сети, resume и screensaver — отдельные результаты.
7. Прервать импорт/миграцию/пакетную запись, заполнить quota, перезапустить ТВ. Действующий каталог, favorites/history/settings должны сохраниться; незавершённая генерация не становится активной.
8. Снять `ares-device -d tv -r -l` и периодический CSV; подписать отчёт build hash, model/firmware, fixture hash и метод измерения. Developer Mode временный: отключение удаляет dev-приложения [LG Developer Mode guide](https://webostv.developer.lge.com/develop/getting-started/developer-mode-app). Нельзя обещать его как постоянную доставку конечным пользователям.

Проектные Go/No-Go: нет bounded пути обработки большого XMLTV без внешнего сервера — не начинать массовый перенос; не запускается финальный Kotlin bundle на 3.x — сравнить TS реализацию с общими контрактами; не проходит даже DOM/TS/network/media — повысить техническую нижнюю границу с явным решением владельца. Неудача нового листинга для старого года меняет коммерческий охват отдельно от технического.

## Вопросы LG перед коммерческой реализацией

- Какие группы 2014–2026 принимают **новый** IPTV user-source player сейчас, какие принимают только обновления, когда прекращается доставка обновлений?
- Возможны ли Individual/Corporate регистрация и бесплатная публикация резидентом РФ; какие идентификация, документы, платежи, рынки и restrictions действуют? Отдельно: рекламные выплаты/платные функции.
- Разрешён ли bundled Node service для локального импорта произвольного пользовательского IPTV URL, custom headers, gzip и IndexedDB/DB8; какие требуются ACG и ограничения по старым группам?
- Есть ли публичный способ задать User-Agent/Referer native player для playlist/segments/subtitles и redirects; какие версии его поддерживают?
- Какие гарантии и квоты persistent storage/eviction, secure credential storage и device memory доступны стороннему приложению по model groups?
- Каков актуальный обязательный Back/exit flow для 23–27, состав screenshot/UX документов и требования к легальному demo source у IPTV player?
- Применим ли рекомендуемый billing к отключению рекламы и российскому продавцу; какие соглашения нужны при другом платёжном провайдере?

Ни один из этих административных ответов не подменяется наличием web API или успешным Developer Mode запуском.
