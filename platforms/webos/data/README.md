# Данные webOS — FERVOTV-70

Статус MPT-005/006/007/012: **частично**, host-проверка синтетических источников.
Слой данных и модуль подключения реализованы. В текущий IPK они ещё не включены:
сборщик за пределами scope этой подзадачи; подключение передано финализатору FERVOTV-59.
Это не приёмка LG, целевых размеров каталога или всей фазы.

## Контракт и подключение

Скрипты ES5, без новых зависимостей времени исполнения. Порядок после
`api/contract.js` и до общего `startup.js`:

```html
<script src="webos/data/store.js"></script>
<script src="webos/data/transport.js"></script>
<script src="webos/data/parsers.js"></script>
<script src="webos/data/api.js"></script>
<script src="webos/data/bootstrap.js"></script>
```

Финализатор добавляет эти пять файлов из `platforms/webos/data/` в явный allowlist
`platforms/webos/tools/build.cjs` и его ожидаемый инвентарь IPK. README/тесты/данные
пользователя в пакет не включать. Порядок относительно LG player/adapter.js не важен;
bootstrap.js использует существующий host-протокол `startup.js`, поэтому выставляет
`?mode=tv&host=android`. Здесь `host=android` — имя существующего протокола,
не заявление о платформе. Кнопка Compose скрыта; демо и обычный возврат LG сохранены.

`FervoWebOSData.open(name?)` открывает IndexedDB;
`create(store).reply(raw)` обслуживает v1 envelope и MessageChannel.
`call(op,args)` — локальная граница для тестов/доверенных адаптеров.
`media(ref)` — приватная передача URL будущему playback API, **не UI DTO**.
LG-плеер не меняется. На этом этапе player-операции объявлены неподдержанными:
их связывает следующая волна. Скрипты не подменяют app.js и не создают новые страницы.

Поддерживаются:

- `source.state/list/select/add/update/remove/refresh/retry/primary/check`;
  вход подключения совпадает с `web-ui/api/sources.js`. Remove требует
  `confirmed:true`; `sourceId:null` в refresh означает все источники.
- `catalog.list/categories/episodes`, `search.list`, `favorite.list/set`,
  `history.list/remove`, `position.get/set`, `settings.get/set`, `epg.window/refresh`.
  Ответы используют DTO v1, limit 1–100, offset — неотрицательный safe integer.
  `hello/capabilities` перечисляет доступные операции; остальные дают UNSUPPORTED.
- Разрешены настройки `theme` (graphite/fjord/pine/plum), shadows/muted/cover
  (boolean). Запись проверяется целиком до изменения. Секретные preferences не экспортируются.
- M3U: HTTP(S), EXTINF, tvg-id, group-title, x-tvg-url/url-tvg. Дополнительный
  `connection.epgUrl` задаёт XMLTV явно. Xtream: live/VOD/series списки и
  порционная выдача сохранённых эпизодов после bounded get_series_info.

## Фактическое поведение и пределы

**MPT-005 — частично.** Только прямая сеть `fetch(mode:cors)`, без proxy,
cookies, подмены UA/Referer и обхода TLS. Обязательные заголовки отвергаются до
записи подключения/сети. Редиректы запрещены: реквизиты не пересылаются на другой
origin. CORS/TLS/сетевая ошибка имеют общий безопасный reason `NETWORK_CORS_TLS`:
браузер не предоставляет достоверного различения этих причин
([MDN Fetch](https://developer.mozilla.org/en-US/docs/Web/API/Fetch_API/Using_Fetch),
[MDN CORS errors](https://developer.mozilla.org/en-US/docs/Web/HTTP/Guides/CORS/Errors)).
Канал API возвращает error из общего контракта, а подробность — только кодом reason
(например UNSUPPORTED_HEADERS/UNSUPPORTED_STREAMING/QUOTA), без текста исключения.

**MPT-006 — частично.** Требуются streaming Fetch/ReadableStream/TextDecoder,
AbortController, URL/URLSearchParams. При их отсутствии источник явно unsupported;
нет загрузки полного большого ответа через responseText/JSON.parse. Это ограничивает
доступность на старых webOS; Chromium 38 и железо здесь не приняты. Транспорт передаёт
парсеру до 16 KiB, ждёт записи пачек по 100 строк; предел expanded body — 256 MiB,
строки/JSON-записи/XMLTV-элемента — 256 KiB, таймаут — 120 секунд. Account/series
detail ограничен целиком 256 KiB и 1000 эпизодами; более крупный ответ отклоняется.
HTTP Content-Encoding раскрывает браузер; raw gzip без поддержки HTTP не обходится
самодельной распаковкой. Compressed bytes/TV memory budget не измерены.

**MPT-007 — частично.** Новый импорт пишет невидимое поколение, последняя запись
источника атомарно переключает active. Ошибка сети, парсера, отмена или ошибка квоты
до этого оставляют последний целый каталог. Остатки staging удаляются при следующем
открытии. После публикации старое поколение удаляется; отказ этой очистки не отменяет
успешный импорт. Данные пользователя живут отдельно от поколений; удаление источника
чистит только его данные. All/One не удаляет каталоги. Предполагается один документ
приложения/писатель: параллельные вкладки не координируются.

Каталог/категории читаются курсором индекса, избранное и история — из отдельных
индексов пользовательских записей с разрешением текущей identity. Повторения имеют
разные ref и одну favoriteGroup; пересекающиеся provider ID разных источников и
типов не пересекаются. История сортируется по atMs; позиции в миллисекундах переживают
перезапуск. Query сейчас **префикс названия** (`capabilities.searchMode:title-prefix`),
общий word/ranking corpus остаётся следующей работе по поиску. Категории Xtream пока
показывают provider category_id. До 32 источников, 4096 категорий на импорт.

XMLTV хранится отдельным поколением и индексом source/generation/channel/time;
окно >0 и ≤24 часов, до 1000 программ, длительность программы ≤24 часов.
DTD/ENTITY отвергаются. EPG обновляется явным `epg.refresh`, автоматически не качается.
Очистка каталога не стирает EPG и пользовательские правки. Автоeviction, реальные
квоты/краши и versionchange на LG не проверены.

**MPT-012 — частично.** Ref/favoriteGroup — случайные значения без URL/hash пароля;
таблица документа ограничена 2048 refs. После смены поколения/удаления источника
старый ref даёт UNKNOWN_REF, после перезапуска refs читаются заново. Исходные адреса
находятся только в приватных записях IndexedDB и playback handoff. UI получает whitelist
полей; URL и известные значения реквизитов маскируются в текстах. Лого не выдаются,
исключения/подключения не логируются адаптером. IndexedDB не является шифрованным
хранилищем; DevTools/network inspector не скрывает сетевые реквизиты. Backup/шифрование
и Android–TV–Android roundtrip в этой задаче не реализуются и не объявлены доступными.

## Выполненные проверки — 13.12.2026

Только раздел «Проверки» TASK.md:

```sh
npm ci --ignore-scripts --no-audit --no-fund --prefix platforms/webos/tools
node --test platforms/webos/tests/data/recovery.test.js
for file in platforms/webos/data/*.js platforms/webos/tests/data/recovery.test.js; do node --check "$file" || exit; done
```

**11/11 PASS**, headless Google Chrome `/usr/bin/google-chrome`, настоящие
IndexedDB/Fetch/MessageChannel. В этом же файле Acorn проверяет ES5 каждого runtime JS.
Все данные синтетические; HTTP/CORS и недоверенный TLS обслуживают локальные фикстуры.
Подтверждены обрыв после первой пачки, staging cleanup, перекрывающиеся ID,
сохранение избранного/позиций/настроек при перезагрузке документа, порционные каталоги,
Xtream live/movie/series/episodes, XMLTV-окно, отмена, отказ DTD/заголовков/streaming,
подключение к неизменённому startup и отсутствие sentinel-реквизитов в DTO.

QuotaExceededError **внедряется в IDBObjectStore.put** при записи второй пачки и
финальной публикации. Это проверяет rollback/последнюю целую версию, не реальный объём
LG storage. Попытки вызвать настоящую квоту CDP override на host не вызвали отказ;
они не засчитаны как quota PASS. Логи текущей задачи остаются в
`.task-conveyor/task/F70-recovery.log` и `F70-quota.log` локально.

Общие `docs/spec/34-multiplatform.md` и `90-roadmap.md` не изменены: по EPIC.md
ими владеет финализатор, который перенесёт эти ID, evidence и открытый остаток после
объединения волн. Пропущены полный suite, чужие маршруты, сборка/публикация IPK,
проверки LG и повторная сверка GitHub Projects.
