# FERVOTV-71: готовая панель и платформенное воспроизведение

Результат 13.12.2026: **частично**. Связаны существующие playerControls и
Android Media3/LG DOM adapter. Новая HTML-геометрия не добавлялась.

## Поведение и требования

- PLR-001/004/007: открытие и закрытие, pause, seek в миллисекундах API (секунды
  только в панели), mute, Retry, события состояния/ошибки и очереди команд.
  Preview/full используют одну сессию; изменение представления не делает prepare.
- PLR-008/009: меню готовой панели заполняются фактическими audio/subtitle tracks;
  выбор передаётся Media3 или нативным audioTracks/textTracks LG. Индекс -1 выключает
  субтитры. При отсутствии дорожек кнопка скрыта. Android выводит subtitle view движка.
- PLR-002: Android сохраняет существующий lifecycle PlayerSession; LG сохраняет VOD
  перед паузой, возобновляет только ранее игравшее, live останавливает и открывает заново.
- VOD-позиции: следующий эпизод и выход сначала сохраняют предыдущий; у каждого
  ref собственная позиция. Сохранение LG использует существующий position.set/IndexedDB.
- MPT-008: общий контроллер получает DTO состояния без URL. Все track/state/error
  события несут subscription, sequence, ref и generation. Чужая подписка, повтор
  sequence, старое поколение и ref не меняют текущую панель. Команды выбора дорожек,
  mute, Retry и seek сверяют ref/generation перед исполнением.

Расширение v1: `player.retry`, `player.setMuted`; ранее зарезервированные
`player.tracks/selectTrack/subscribe/unsubscribe` реализованы. `player.subscribe`
возвращает `{subscription,state}`, события содержат полный state. Дорожки —
`audioTracks/subtitleTracks: [{index,label,selected}]`; state также содержит
`ref,generation,positionMs,durationMs,paused,buffering,seekable,muted,ended,error`.
`player.unsubscribe` завершает только названную подписку.

Точки интеграции вне основного файла playback.js необходимы для законченного вызова:
app.js, api/live.js и contract.js; Android LivePlayer/DesignActivity; LG adapter/data API/bootstrap.
Для LG сначала загружается существующий player/adapter.js, затем data/bootstrap.js.
Data/bootstrap устанавливает доверенный player adapter, который разрешает ref приватно
через data.media; URL не возвращается в API-ответах. Без адаптера capabilities
сохраняет UNSUPPORTED. Включение data/* в IPK остаётся финализатору FERVOTV-59,
как уже передано FERVOTV-70; исходный demo-пакет работает с прежним create().

Общие docs/spec/15-player.md, 34-multiplatform.md и roadmap не менялись:
задаче эпики не назначены эти общие документы. Эта запись содержит привязку к ID,
фактическое поведение, проверки и остаток для синхронизации финализатором;
существующие статусы PLR/MPT и приёмка фазы не повышаются.

## Выполненные проверки

`web-ui/tests/player-controls.test.js`: **6 PASS, 0 FAIL, 0 skipped**.

```sh
NODE_PATH=/home/divarion_d/.npm/_npx/9833c18b2d85bc59/node_modules \
  node --test web-ui/tests/player-controls.test.js
```

NODE_PATH здесь указывает на уже установленный Playwright; для другого окружения
нужен его обычный локальный пакет. Новые зависимости в проект не добавлены.

Четыре адресных теста проверяют команды, track/error события, последовательности,
устаревшее поколение и LG DOM adapter, включая раздельные позиции двух эпизодов
и паузу/возврат из фона. Ещё два запускают настоящий index/startup/app/playback
headless, с MessageChannel и синтетическим платформенным ответчиком: mobile и TV.
Проверены клики по готовой панели, seek, аудио/субтитры, mute, error → Retry,
следующая серия, сохранение двух позиций, возврат к первой серии, старое событие
и отсутствие JS pageerror. Это host-проверка контракта, не Media3/device evidence.
Лог текущего прогона: `.gradle/fervotv71/player-controls.log` (локально).
Синтаксис изменённых JS-файлов проверен `node --check`.

## Не выполнено / остаток

Сборка тестовой пары APK остановлена **до запуска Gradle**: runner не получил
общий `/tmp/fervotv-p0p3-host.lock` за 30 секунд. Exit 124, elapsed 30.065 s,
live_descendants=[], cleanup_errors=[]. Evidence локально:
`.gradle/scoped-check/run-sban5j6x/result.json` и `.gradle/fervotv71/build.log`.
Повторная сборка автоматически не запускалась. Kotlin-компиляция и тест на телефоне
**не проверены**; доступный TECNO CH6i — телефон, не аппаратный TV.

Подготовлен один device-сценарий
`WebPlayerControlsUiTest#panelTracksSeekRetryAndTwoEpisodes`: настоящий DesignActivity,
TextureView bitmap, Media3, две AAC-дорожки и mov_text, seek, mute, Retry,
следующая серия, независимые позиции двух эпизодов и сохранённая пауза после фона.
Он ещё **не выполнялся**. Команды и причина блокировки переданы арбитру в локальном
`.task-conveyor/task/HUMAN.md`. Device test не является evidence до фактического PASS.

LG hardware/native codecs/реальное переключение audioTracks, аппаратный пульт,
Chromium 38, Tizen и полная фаза не приняты. Общая упаковка LG — работа финализатора.
Полный прогон тестов, публикация пакетов и замеры вёрстки не выполнялись.
