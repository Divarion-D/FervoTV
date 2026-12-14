# Источники готового сайта — FERVOTV-65

Статус: **частично**, функциональная приёмка ограничена синтетическими фикстурами.
Общие статусы фаз, roadmap и hardware-приёмка здесь не повышаются.

## Требования и фактическое поведение

- **SRC-001, SRC-003, SRC-012:** стартовая форма принимает HTTP(S) M3U/M3U8 или
  Xtream (сервер, логин, пароль). M3U `get.php` проходит Repository.recognize;
  подтверждённый аккаунт становится Xtream. Локальный файл остаётся доступен через
  системный OpenDocument (`settings.action: source-file`, F79): persisted read grant,
  Repository.recognize/addSource/loadSource; содержимое/URI не возвращаются в JS.
  [Проверки F79](web-ui-android-acceptance.md); новая device-приёмка не заявлена.
- **SRC-004, SRC-007:** ошибка первого импорта оставляет сохранённую запись и предлагает
  повтор без повторного ввода секрета. Потеря ответа переводит форму в чтение
  состояния; `loading` опрашивается вне очереди изменения источников. Второй импорт
  во время активной операции отклоняется до очереди. Наличие кэша хотя бы одного
  источника открывает сайт, даже если другому требуется импорт.
- **SRC-009:** редактор передаёт необязательные User-Agent/Referer. При правке
  существующего подключения пустые поля сохраняют прежние значения. При смене
  схемы, хоста или эффективного порта Xtream логин и пароль вводятся заново;
  запрос без обоих полей отклоняется до сохранения и сетевого обращения. Если оба
  реквизита переданы явно, старый origin не разбирается: адрес с сохранённой
  невалидной DNS-меткой (например, длиннее 63 символов) можно исправить. Новые
  адрес и реквизиты всё равно проходят обычную валидацию до записи/сети.
  Новый HTTP(S)-host проходит asciiHost(uri) независимо от наличия реквизитов,
  поэтому синтаксически невалидная DNS-метка не заменяет рабочую запись и её кеш.
  Проверяется именно декодированный host: после IDN.toASCII запрещены управляющие
  символы, DEL/не-ASCII и зарезервированные символы Host по правилам HttpUrl, включая
  пробел и оставшийся знак процента. Поэтому tv%20box.invalid отклоняется до записи,
  как и кодированные tab/NUL/разделители и Unicode-пробел, нормализуемый в ASCII-пробел.
  IPv6-литералы проверяются отдельно через java.net.URI без DNS/сетевого обращения;
  корректный [::1] сохранён, malformed-литералы и зоны, не поддерживаемые HttpUrl,
  отклоняются. Встроенный IPv4 дополнительно проверяется на ведущие нули в каждом
  десятичном октете: URI допускает [::ffff:127.0.0.01], а HttpUrl отклоняет. Такой
  адрес не заменяет рабочий источник и его кеш. Допустимые HttpUrl имена с underscore
  не запрещаются STD3-политикой.
  Восстановление ранее сохранённого некорректного origin с новыми реквизитами
  по-прежнему разрешено. DNS-хосты
  сравниваются после вызова платформенного IDN.toASCII и приведения ASCII к нижнему регистру (Locale.US),
  как в [Android HttpUrl.domainToAscii](https://android.googlesource.com/platform/external/okhttp/+/master/okhttp/src/main/java/com/squareup/okhttp/HttpUrl.java).
  Unicode-сравнение ignoreCase не используется: i/ı и i/İ не считаются одним хостом. Заголовки
  валидируются от управляющих символов; при распознавании Xtream сохраняются ядром.
- **SRC-013:** существующие настройки/форма плейлиста подключены к реестру UUID:
  список, название/метка/тип/счётчики/время обновления, add/update/remove/primary.
  Удаление подтверждается существующим overlay сайта. Адреса и пароли не читаются
  обратно в редактор и не входят в DTO. Правка без подключения сохраняет его,
  правка подключения импортирует только выбранный источник. При ошибке старый
  снимок доступен, запись помечена как требующая импорта. Неизменённые название
  и метка не отправляются обратно: замаскированный DTO не заменяет исходный текст.
  Исходные отображаемые поля фиксируются в черновике при открытии; перечитывание
  реестра во время редактирования не меняет этот базовый снимок.
  Флажок «Использовать пустой пароль» явно отправляет pass="" при смене подключения;
  без флажка пустое поле по-прежнему сохраняет прежний пароль только для того же origin.
- **SRC-014:** All/One и основной источник сохраняются Repository. Выбор не
  импортирует и не удаляет каталоги. Обновление одного/всех использует существующие
  операции ядра; обновление всех продолжает обработку после ошибки одного.
  При каждой замене каталога избранное пересобирается из row.favorite.
  Перед изменением каталога или выбора старые строки сразу помечаются недоступными.
  Отказ source.state, catalog.list или favorite.list сохраняет этот статус до успешного
  повторного чтения; настройки источников остаются доступны. Пока запрос выполняется,
  сайт показывает «Обновляем каталог…»; сообщение об ошибке появляется после отказа.
- **SRC-015:** проверка сохранённого Xtream возвращает только nullable active,
  trial, expiry, active/max connections. Результат живёт в памяти документа.
  Каталог при проверке аккаунта не импортируется. source.check и source.primary
  не инвалидируют и не перечитывают live-каталог, не меняют выбранную категорию.

## Граница интеграции и контракт

После объединения W3 `DesignActivity` направляет все операции из карты
`webapi/sources/SourceOperations.kt` в адаптер источников, включая source.list/select.
Чтение state/list обходит очередь мутаций; защита от повторного импорта сохранена.
Остальные доменные операции идут через WebApi с LiveCatalog/LivePlayer;
В F79 `app.classic` удалён; файловый выбор вызывается явным native action. Старый catalog.channels удалён из хоста,
избранное и воспроизведение используют непрозрачный ref. api/sources.js работает
через переданную функцию call; реестр и правила FERVOTV-50 не меняются.
Штатный Android bootstrap создаёт data.live из FERVOTV-66. Callback перезагрузки сначала вызывает
live.invalidate() сразу после сохранения фильтра, до изменения источника или
чтения состояния. Это очищает категории/collections и отбрасывает запоздалые ответы,
даже если последующий source.state завершается ошибкой. Перед загрузкой каталог
инвалидируется ещё раз для запросов, начатых во время ожидания команды источника. Затем live.load('all') заполняет общий каталог для
Home/Guide, а при прежнем фильтре favorites выполняется live.load('favorites').
Категории прежнего источника сбрасываются на all. Состояние загрузки сохраняется
до завершения обоих шагов; ошибка второго шага не показывает промежуточный каталог,
повтор сохраняет намерение восстановить favorites. Затем обновляются общие строки/избранное.
Сборка страницы подключает contract/client/live/sources до startup.js; отдельный
объект реального каталога сохраняет изоляцию демо от запоздалого ответа.
W3-сценарии source-import.test.js теперь используют реальные объединённые файлы
web-ui/ без подстановки копии app.js или ручного создания live-адаптера.
Проверка отображения источников и JS-стыка остаётся синтетическим API;
она не доказывает аппаратную работу Android-порта и поверхности плеера.

Add/update используют согласованные схемы `title,label,connection?`:
M3U `{type:"M3U",url,userAgent?,referer?}`;
Xtream `{type:"XTREAM",server,user,pass,hls?,userAgent?,referer?}`.
Для стартовой формы оставлена совместимость с прежним `source.add:{url}`;
`startup:true` разрешает заменить единственную незагруженную запись с сохранением
UUID. Повтор одинакового подключения переиспользует запись.
Ответ add с connection и update — безопасная запись `{sourceId,title,label,type}`.
Прежний add без connection (`{url}`) возвращает число импортированных каналов.
При финализации add/update/retry на Android дожидаются фоновой видеотеки Xtream
до успешного ответа; ошибка её загрузки возвращается форме. Поэтому первое чтение
фильмов/сериалов после импорта не закрепляет промежуточный пустой каталог.
Регрессия с задержанным ответом провайдера — `SourceImportTest.xtreamAddWaitsForItsBackgroundLibrary`;
итог и границы проверки — [финализация эпики](web-ui-finalization.md).
Remove требует `{sourceId,confirmed:true}` и возвращает `{removed:true}`.
Refresh принимает UUID или `null` для всех и возвращает `{savedAtMs}`.
Select принимает UUID или `null` (All), возвращает состояние.
Primary/check/retry принимают sourceId; retry без ID использует основной.

State/list возвращают `{loading,configured,cached,pending,pendingSourceId,
primaryId,selected,items}`. Items дополняют безопасную запись nullable полями
`channels,movies,series,savedAt` и флагом pending. `savedAt` отражает настоящий кэш,
а pending учитывает refreshRequired. Пока выполняется операция, чтение состояния
отвечает `{loading:true}` без ожидания import lock. Таймаут не отменяет импорт.

В app.js добавлены только точки вызова адаптера в существующих настройках,
редакторе и overlay. Демо не подключается к API пользовательских данных;
переходы в демо/обычный интерфейс сохранены. Секреты черновика не записываются
в localStorage, sessionStorage или browser history.

Общие `WebApi.kt`, api/contract.js, docs/spec/34-multiplatform.md,
docs/spec/90-roadmap.md и сводный WEBVIEW_PILOT_API.md остаются финализатору эпики.
В W3 карта SourceOperations уже подключена перед маршрутизацией в WebApi;
обход очереди для state/list и защита от повторного импорта сохранены.

## Проверки и evidence

Объединение W3, 13.12.2026: конфликты FERVOTV-66 сведены с уже влитыми
FERVOTV-65/67. Статус остаётся **частично**.

- **69/69 PASS**: `webview-rework.test.cjs`, `live.test.js`, `contract.test.js`.
- **11/11 PASS**: `source-import.test.js` на реальных объединённых web-ui/,
  включая обе W3-регрессии без FERVO_W3_ROOT и подстановки страниц.
  Evidence: `.gradle/scoped-check/run-e78_yu9t/result.json`, exit 0.
- `:app-tv:assembleDebug` выполнен; все семь подключённых HTML/JS файлов
  в APK побайтно совпали с объединёнными исходниками. Kotlin и изменённые
  тесты скомпилированы. После добавления нативной поверхности тест получает
  WebView из поля хоста, а не предполагает, что это корневой View.
- Android: SourceImportTest **1/1 PASS**, WebApiContractTest **8/8 PASS**,
  WebRouteFallbackTest **11/13 PASS**. Два отказа oldAndroidUsesComposeWithoutCreatingWebView
  произошли до выполнения сценария: в offline-кэше нет Robolectric SDK API 21/22.
  Общий адресный Gradle-прогон имеет exit 1 и не считается полностью успешным.
  Evidence: `.gradle/scoped-check/run-sf9b9q57/result.json` и
  `app-tv/build/test-results/testDebugUnitTest/TEST-*.xml`.
  Подпись debug и user.home перенесены локальным init-script в writable `.gradle/`;
  первая попытка сборки остановилась на недоступном для записи ~/.android.

Результат не повышает статусы фаз. Общие docs/spec/34-multiplatform.md и
90-roadmap.md не менялись: это объединение доменов W3, итог всей эпики и
аппаратная приёмка остаются финализатору. Полный suite, физическое устройство/TV,
реальный провайдер и публикация пакетов не проверялись.

Шестой круг, 13.12.2026: **11/11 PASS** source-import.test.js с прежней W3
JS-фикстурой FERVOTV-66 39e8340; JS этого круга не менялся.
Лог `.gradle/f65/round6-source-import.log`.
**1/1 PASS** SourceImportTest, JUnit 8.066 с; Kotlin compile PASS.
Scoped run `.gradle/scoped-check/run-5gm56yc2/result.json`, exit 0, 76.965 с;
лог `.gradle/f65/round6-native-final.log`.
Регрессии ведущих нулей в каждом октете встроенного IPv4 покрывают сокращённую
и полную запись IPv6, включая [::ffff:127.0.0.01]. Для M3U → M3U и Xtream → Xtream
проверены отказ до сети/записи, неизменность реестра, метаданных и кеша, чтение
сохранённого реестра новым Repository. Допустимые встроенные IPv4 также проверены.
Положительные/отрицательные примеры сопоставлены с реальным платформенным
HttpUrl.Builder.decodeIpv6 через reflection только в тесте с SDK 34.
Первый прогон компилировался, но FAIL на прямом HttpUrl.parse допустимого mapped
IPv6: host InetAddress сворачивает его в IPv4 и canonicalizeHost выбрасывает
AssertionError (run-npe36s10, `.gradle/f65/round6-native.log`). В адресном повторе
сверка перенесена на декодер до канонизации; production-фикс не менялся.
Это ограничение host-фикстуры, а не приёмка IPv6-подключений на устройстве.
Статус SRC-009/SRC-013 и документа остаётся «частично»; аппаратная проверка и
общий Android bootstrap W3 остаются финализатору FERVOTV-59.

Пятый круг, 13.12.2026: **11/11 PASS** source-import.test.js с прежней W3 JS-фикстурой
FERVOTV-66 39e8340; клиентский код этого круга не менялся.
Лог `.gradle/f65/round5-source-import.log`.
В native-фикстуру добавлены адреса с %20/%09/%00/%7F, кодированными разделителями,
Unicode-пробелом и некорректными IPv6-литералами. M3U обновляет рабочий M3U,
Xtream — рабочий Xtream; проверяются неизменность реестра/метаданных/кеша,
отсутствие сети и чтение сохранённого реестра новым Repository.
**1/1 PASS** SourceImportTest, JUnit 7.819 с; Kotlin compile PASS.
Финальный scoped run: `.gradle/scoped-check/run-bygmm0ag/result.json`, exit 0,
77.424 с; лог `.gradle/f65/round5-native.log`. Предварительный прогон новой валидации
тоже PASS (run-8yojc90y); затем адресно уточнён M3U-target, без расширения suite.
Положительные IDN/default-port/IPv6/underscore/кодированная точка сохранены.
git diff --check — PASS. Новые зависимости и изменения сетевого клиента отсутствуют.

Четвёртый круг, 13.12.2026: **11/11 PASS** source-import.test.js с W3 JS-фикстурой
FERVOTV-66 39e8340. Новый сценарий задерживает старый catalog.list, меняет источник,
получает отказ source.state и выпускает старый ответ: available остаётся false,
общий каталог, Live.items, категории и избранное остаются пустыми до успешного повтора.
**1/1 PASS** SourceImportTest, JUnit 8.984 с; Kotlin compile PASS.
Новые невалидные адреса XTREAM/M3U с DNS-меткой 64 символа не изменили реестр,
метаданные и кеш; сетевых запросов не было. Исправление старого невалидного адреса,
IDN/default-port и IPv6-origin проверки сохранены.
Scoped run: `.gradle/scoped-check/run-fsvcmjx8/result.json`, exit 0, 149.765 с.
Логи `.gradle/f65/round4-source-import.log`, `.gradle/f65/round4-native.log`.
Синтаксис изменённого JS/теста,
локально объединённого app.js и git diff --check — PASS.

Третий круг, 13.12.2026: **10/10 PASS** source-import.test.js с W3 JS-фикстурой
актуального FERVOTV-66 e04bea0. Проверены сохранение категории при check/primary,
очистка прежних categories/collections.favorites, общий каталог при пустом избранном,
прогресс между all/favorites и ошибка второго шага с успешным повтором.
Ожидание source.select ограничено timeout=15000, W3-сценарий — timeout=20000.
**1/1 PASS** SourceImportTest, JUnit 8.206 с; Kotlin compile PASS.
Регрессия: сохранённый сервер с DNS-меткой длиной 64 символа заменяется валидным
адресом с явными новыми реквизитами; результат сохраняется в новом Repository.
Scoped run: `.gradle/scoped-check/run-wlqk90it/result.json`, exit 0, 137.853 с.
Логи `.gradle/f65/round3-source-import.log`, `.gradle/f65/round3-native.log`.
Синтаксис изменённого JS и git diff --check — PASS. Проверки полного suite и устройства
не выполнялись; Android/bootstrap реальной объединённой W3-базы остаются финализатору.

Уточнение второго круга: **10/10 PASS** source-import.test.js при включённой
W3 JS-фикстуре и **8/8 PASS** webview-rework.test.cjs.
**1/1 PASS** SourceImportTest, JUnit 7.862 с; Kotlin compile PASS.
Scoped run: `.gradle/scoped-check/run-1r4wbhio/result.json`, exit 0, 138.604 с.
Предыдущая попытка run-zd1yy86b завершилась через 30 с на занятом host-lock,
Gradle не запускался; новый прогон выполнен после наблюдаемого освобождения lock.
Логи:
`.gradle/f65/round2-extra-source-import.log`, `.gradle/f65/round2-extra-webview.log`,
`.gradle/f65/round2-extra-native.log`. Рецепт и точная граница W3-фикстуры —
`.gradle/f65/w3/README.md`; без FERVO_W3_ROOT дополнительный W3-сценарий пропускается.
В native-тест добавлены фактические ASCII-имена i.invalid / xn--cfa.invalid /
xn--i-9bb.invalid и равенство implicit/explicit default port 80 и 443 в обе стороны.
Существующее сравнение origin выделено для адресных проверок; платформенная IDN
нормализация не менялась и отдельный алгоритм преобразования хоста не вводился.

Второй круг ревью, 13.12.2026: **9/9 PASS** source-import.test.js и **1/1 PASS**
SourceImportTest (Robolectric SDK 34, 9.957 с внутри JUnit). Kotlin compile PASS.
Scoped run: exit 0, 153.115 с, `.gradle/scoped-check/run-nkbhnjph/result.json`.
Логи `.gradle/f65/round2-source-import.log` и `.gradle/f65/round2-native.log`.
Регрессии: i/ı и i/İ без реквизитов отклонены до сетевого вызова; регистр ASCII-хоста
сохраняет пароль; смена сервера с явным pass="" работает; браузер проверяет флажок,
прогресс до ответа и live.load с текущим фильтром без legacy-запроса.
Исходные проверки повторного импорта/пересоздания Repository с двумя источниками
сохранены. node --check изменённых JS и git diff --check — PASS.
Соседняя FERVOTV-66 прочитана только для контракта; её файлы не менялись.

После уточнения арбитра: **6/6 PASS** source-import.test.js, **8/8 PASS**
webview-rework.test.cjs, **1/1 PASS** SourceImportTest (Robolectric SDK 34,
8.440 с внутри JUnit). Scoped run: exit 0, 91.326 с;
`.gradle/scoped-check/run-1i33gwzn/result.json`. Проверены оба формата ответа add,
сбой source.state после смены выбора и обновление реестра при открытом редакторе.
Kotlin compile — UP-TO-DATE для неизменённого Android-кода, изменённый тест
скомпилирован; синтаксис изменённого JS и git diff --check — PASS.
Логи: `.gradle/f65/arbiter-source-import.log`,
`.gradle/f65/arbiter-webview-rework.log`, `.gradle/f65/arbiter-native.log`.

После замечаний обоих ревью, 12.12.2026: **6/6 PASS** в source-import.test.js
(headless Chromium), **1/1 PASS** в SourceImportTest (Robolectric SDK 34,
8.978 с внутри JUnit). Scoped Android-прогон: exit 0, 168.271 с, Kotlin compile PASS.
Evidence: `.gradle/f65/rework-source-import.log`, `.gradle/f65/rework-native.log`,
`.gradle/scoped-check/run-cw774urs/result.json` и JUnit XML ниже.
Добавлены проверки неизменённых маскированных полей, точных server/user/pass
из формы, избранного после переключения One/All, отказа чтения каталога и повтора.
Android-фикстура проверяет числовой ответ прежнего add({url}), сохранение iptv/tv,
отказ без сетевых обращений при смене схемы/хоста/порта с отсутствующими либо
частично введёнными реквизитами, а также успешную смену с новыми реквизитами.
`node --check` изменённых JS и `git diff --check` — PASS.

Первичная проверка 12.12.2026: **4/4 PASS** в source-import.test.js (headless Chromium),
**1/1 PASS** в SourceImportTest (Robolectric, SDK 34; 7.660 с внутри JUnit).
Scoped Android-прогон: exit 0, 80.583 с; Kotlin скомпилирован.
Evidence: `.gradle/scoped-check/run-ihqo7oyt/result.json`,
`app-tv/build/test-results/testDebugUnitTest/TEST-app.iptvplayer.webapi.sources.SourceImportTest.xml`.
`node --check` изменённых JS/CJS и `git diff --check` — PASS.

Обязательные проверки TASK: `tools/tests/source-import.test.js` (пустой профиль,
ошибка/повтор, восстановление, два источника, правка/перезапуск, scope, подтверждение
удаления, отделение демо, потеря ответа и ожидание окончания импорта) и `webapi/sources/SourceImportTest.kt` (настоящие
Repository/Room и loopback HTTP; пересоздание Repository/адаптера с сохранённым
реестром, правка одного источника и сохранность другого).

Команды:

```sh
NODE_PATH=/home/divarion_d/.npm/_npx/9833c18b2d85bc59/node_modules \
CHROMIUM_EXECUTABLE=/home/divarion_d/.cache/ms-playwright/chromium-1194/chrome-linux/chrome \
node --test tools/tests/source-import.test.js
# W3-сценарии входят в тот же файл и выполняются без FERVO_W3_ROOT.
node --test web-ui/tests/api/startup-retry.test.cjs
make test-ui-host TEST_FILTER=app.iptvplayer.webapi.sources.SourceImportTest
```

В ограниченном окружении Android использует локальный init-script для writable
user.home, debug-keystore и уже имеющихся Robolectric SDK; тест включает компиляцию
изменённого Kotlin. Локальные логи: `.gradle/f65/source-import.log`,
`.gradle/f65/native.log`, `.gradle/scoped-check/`.

Остаток: физическое устройство/TV, реальная панель провайдера и аппаратный
перезапуск процесса не проверялись. Показ каналов использует live.load и страницы
catalog.list; избранное — favorite.list/set. JS-стык проверяется на объединённых
ресурсах W3, аппаратная проверка общего Android/bootstrap после слияния W3 не выполнена.
Полный прогон тестов, сравнение вёрстки и публикация пакетов пропущены по TASK.

## FERVOTV-83 — раскладка действий, 13.12.2026

Статус исправления раскладки: **закрыто в браузерной фикстуре**. Общая приёмка
SRC-013/SRC-014/SRC-015 остаётся **частично**; аппаратный TV **не проверен**.

- **SRC-013:** каждый источник представлен отдельной строкой-карточкой: название
  и метка, тип, статистика, дата и состояние импорта находятся над группой действий.
  Добавление M3U/Xtream собрано после списка; служебные переходы — отдельной группой.
- **SRC-014:** общие действия идут первыми: «Все источники», «Обновить состояние»,
  «Обновить все». DOM-порядок соответствует группам; прежние sourceId, команды,
  выбранное состояние и блокировка на время операции сохранены.
- **SRC-015:** подробности аккаунта Xtream остаются в тексте карточки над всеми
  шестью доступными действиями, включая повтор импорта и проверку аккаунта.
  Новые команды, API и тексты локализации не добавлялись.

Кнопки переносятся flex-строками с зазором 12 CSS px. Используются существующие
setting-row, button и токены отступов; минимальные цели 44 px (mobile) / 48 px (TV)
и рамка фокуса сохранены. Длинные подписи и непрерывные названия переносятся.
Отрицательные внешние отступы группы компенсируют поля кнопок без flex-gap.

Среда: Linux, Node.js v24.15.0, headless Chromium из Playwright `chromium-1194`,
общий `web-ui/index.html?host=android` с тестовым MessageChannel-мостом из
[source-import.test.js](../../tools/tests/source-import.test.js). Это браузерная
TV-компоновка, не телефон forced-TV и не аппаратная TV-приёмка.

Выполнены только адресные проверки TASK:

```sh
node --check web-ui/api/sources.js
NODE_PATH=/home/divarion_d/.npm/_npx/9833c18b2d85bc59/node_modules \
CHROMIUM_EXECUTABLE=/home/divarion_d/.cache/ms-playwright/chromium-1194/chrome-linux/chrome \
node --test --test-name-pattern='existing source rows|source action layout|source TV focus' tools/tests/source-import.test.js
```

- Синтаксис — PASS. `existing source rows` — PASS: добавление Xtream, проверка,
  выбор, основной источник, правка, перезапуск, отмена/подтверждение удаления.
- Раскладка — **6/6 PASS**: RU и EN на 360 × 800 mobile, 844 × 390 mobile,
  1280 × 720 TV. Проверены длинное название без пробелов, метка, статистика,
  pending-импорт, сведения аккаунта и шесть действий Xtream. Пересечений,
  выхода кнопок за карточки и горизонтального переполнения нет; минимальный
  измеренный зазор 12 px, расстояние от подробностей до действий ≥18 px.
- TV-фокус — PASS. Финальный уточнённый сценарий отдельно повторён через
  `--test-name-pattern='source TV focus'`: от общей группы стрелками выбран
  Xtream, OK выбирает именно его UUID; стрелка вправо и OK открывают редактор,
  Escape (Back) возвращает фокус на «Редактировать». Отмена удаления возвращает
  фокус на исходное действие и сохраняет оба источника. Рамка фокуса проверена.
- Локальные логи: `.task-conveyor/task/checks/source-layout.log` (9/9 PASS),
  `.task-conveyor/task/checks/source-focus.log` (финальный сценарий 1/1 PASS).
  В фикстуре явно задан `locale: 'ru-RU'`; EN включён отдельно в проверках раскладки.

`docs/spec/10-sources.md` не изменён: требования и функциональные статусы
SRC-013–SRC-015 остаются прежними; уточнение фактической раскладки и evidence
собраны здесь. Остаток: реальные IPTV-провайдеры, физические TV и старые движки
webOS не проверялись. Полный прогон, плеер, сборки и повторная сверка Projects
пропущены по TASK.


## FERVOTV-79: прежние параметры подключения источника
Android source.state дополнительно выдаёт editableOptions=true и hls для Xtream.
source.update допускает options с userAgent/referer (строки, пустая очищает) и hls
(boolean, только Xtream), без connection. Эти формы взаимоисключающие. Неизвестные
поля/типы/control characters отклоняются до Repository.updateSource; пропущенные
значения и credentials сохраняются. Заголовки/подключение обратно не выдаются.
UI поддерживает HLS, замену и явную очистку заголовков существующего источника без
повторного ввода адреса/секретов. На платформах без editableOptions прежняя форма
не меняется. Это прежние SourcesScreen User-Agent/Referer/HLS, а не новые DNS/proxy
или полная будущая матрица SET-010. [Результаты F79](web-ui-android-acceptance.md#восстановление-set-по-сверке-прежнего-кода).
