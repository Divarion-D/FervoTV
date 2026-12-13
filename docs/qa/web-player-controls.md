# FERVOTV-71: готовая панель и платформенное воспроизведение

13.12.2026: **закрыто по обязательным проверкам FERVOTV-71** — JS-контракт и
один полный device-сценарий на телефоне. Общая фаза эпики и аппаратная LG/TV-приёмка
этим не закрываются. Исходная HTML-геометрия сохранена.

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

- `web-ui/tests/player-controls.test.js`: **14 PASS, 0 FAIL, 0 skipped**, включая
  headless mobile/TV. Это сохранённый результат на неизменённом после 21aba2b JS;
  локальный лог `.gradle/fervotv71/round3-player-controls.log`.
- Изменённый `WebPlayerControlsUiTest#panelTracksSeekRetryAndTwoEpisodes`:
  **1 test / 1 PASS**, instrumentation 15.973 s, runner 23.634 s, exit 0.
  Устройство — **TECNO CH6i, Android API 33, физический телефон, phone forced-TV**.
- Адресная сборка test APK с новым драйвером: BUILD SUCCESSFUL, exit 0.
  Код Android runtime не менялся. Хеш test APK **4b9c09bd…** отличается от обоих
  прежних APK. Полные SHA-256 и результаты сборок — [checks.json](evidence/FERVOTV-71/checks.json).

Команда единственного изменённого device-прогона (serial выбран явно из `device`):

```sh
ANDROID_SERIAL=<serial> ADB=/home/divarion_d/Android/Sdk/platform-tools/adb \
  python3 tools/run-scoped-check.py --kind device --deadline 300 \
  --filter app.iptvplayer.WebPlayerControlsUiTest#panelTracksSeekRetryAndTwoEpisodes \
  --mode phone-forced-tv --reverse 8765
```

Использованы только .uitest/.uitest.test и локальный multi.mp4 с Range на 8765.
Профиль сборки — локальный `.gradle/fervotv71/device.init.gradle`: Web UI включён
только у изолированного test APK, без изменения пользовательского приложения.

## Device evidence и фоновый критерий

[Итоговый JSON метода](evidence/FERVOTV-71/phone-result.json),
[instrumentation](evidence/FERVOTV-71/phone-instrumentation.txt),
[runner](evidence/FERVOTV-71/phone-runner-result.json) и
[композитный экран](evidence/FERVOTV-71/phone-screen.png) сохранены.
На снимке просмотрены реальный test pattern Media3 и существующая HTML-панель;
в тесте дополнительно проверены isShown и цветной bitmap TextureView.

Полный метод подтверждает кадр, pause/seek, две реальные AAC-дорожки и встроенные
субтитры, выбор дорожек без нового generation, ручной mute при повторном open,
Retry через playback API, следующую серию, раздельные позиции двух эпизодов
**25002 ms / 45000 ms** и возобновление первого с сохранённой позиции.

Фон проверен через реальный Android task: moveTaskToBack и возврат существующей
Activity явным Intent NEW_TASK | REORDER_TO_FRONT | SINGLE_TOP — тот же подход,
что уже применяется в HomeResumeUiTest. Зафиксирован lifecycle той же Activity:
**PAUSED → STOPPED → RESTARTED → STARTED → RESUMED**. В фоне проверена native пауза;
после возврата — тот же ref и generation **7**, paused=true, без нового сеанса.
Позиция до фона / в фоне / после — **25144 / 25144 / 25144 ms**.

Проверки кадра, seek, дорожек и двух позиций сохранены. Фоновая проверка усилена
реальными lifecycle callbacks, идентичностью Activity, ref/generation и позицией.
Окно тестовой Activity держит экран включённым; перед возвратом применяется
KEYCODE_WAKEUP по существующему шаблону BoundedDeviceRule. Глобальные настройки
сна не меняются. Отчёт phase/status/lifecycle пишется в finally, включая FAIL;
PASS выставляется только после всех assertions.

## Разбор переданного FAIL арбитра

Физический пункт выполнен владельцем и закрыт; повторное подключение не требуется.
Арбитр выполнил **1 test / 1 FAIL**, 114.852 s, exit 1, STOPPED→RESUMED timeout.
Итогового JSON того метода нет. Сохранились исходные
[instrumentation](evidence/FERVOTV-71/arbiter-instrumentation-21aba2b.txt) и
[runner result](evidence/FERVOTV-71/arbiter-runner-result.json).
Пройденные до него assertions не превращены в PASS всего старого сценария.

Сверка артефактов: арбитр исполнял test APK **47f89dc…**, источник 21aba2b,
строка 137 — прежний moveToState(RESUMED). APK **a0e0a10…** содержал последующие
правки подготовки сна; его наличие не доказывает, что арбитр запускал эти правки.

Разобран bytecode **установленного androidx.test:core:1.5.0**: stopActivity
запускает EmptyActivity в NEW_TASK; resumeActivity лишь посылает
FINISH_EMPTY_ACTIVITIES broadcast и сам не запрашивает foreground target task.
DesignActivity объявлена singleTask. Версия AAR, его SHA-256 и выводы —
[lifecycle-analysis](evidence/FERVOTV-71/lifecycle-analysis.json).

Точная OS-причина старого timeout не установлена: в том запуске не сняты
power/keyguard/top-task и полный lifecycle. Asleep был замечен только в отдельном
прогоне агента после FAIL и сам по себе не доказывает причинную связь.
Ни приложение, ни OEM, ни сон телефона не объявляются установленной причиной.

Неизменённый прогон арбитра не повторялся. После разбора выполнен один изменённый
сценарий **4b9c09bd…** с явным возвратом task и более строгими проверками, получен
отдельный PASS. Это подтверждает пользовательский контракт фона; исторический
FAIL старого неявного драйвера остаётся сохранённым фактом.

## Доработки playback API и регрессии

- Ошибка position.set возвращается закрывающей команде; очередь восстановлена для
  следующего открытия. Дедупликация действует только после успешной записи и
  только в текущем сеансе. После внешнего удаления истории новая остановка на
  прежней отметке записывается заново; пауза не меняет историю каждым poll.
- Контекст request.cancel передаётся до очереди адаптера и проверяется до изменения
  плеера. При отказе media или position.get после подтверждённой отмены возвращается
  CANCELLED; без отмены сохраняется UNKNOWN_REF. Текущий плеер при этом сохранён.
- Android повторный open текущего ref сохраняет ручной mute и generation.
  Завершённый VOD повторяется с нуля; обычный Retry сохраняет позицию.
- Seek проверяет готовность и фактический seekable диапазон. Недоступная позиция
  возвращает UNSUPPORTED; доступные границы ограничиваются duration.
- Смена intent подавляет успех и ошибку старой команды до ответа следующего open.
  Регрессионный тест сверяет обновления между отклонением старой команды и новым ответом.
- Pagehide закрывает порт и IndexedDB при отклонении dispose и синхронном исключении;
  закрытие store находится в finally относительно порта.

14 host-тестов включают эти регрессии, общий UI/MessageChannel в двух режимах,
track/error события, последовательности, устаревшие ref/generation/subscription,
позиции двух эпизодов и LG adapter lifecycle. Они не заменяют аппаратную LG-приёмку.

## Очистка и остаток общей приёмки

Device runner остановил только .uitest/.uitest.test и удалил свой reverse:
live_descendants=[], cleanup_errors=[]. Извлечены и удалены только свои три
артефакта из .uitest. Свой media supervisor остановлен по SIGTERM (exit 143,
ожидаемая остановка сервера, не тестовый PASS); его потомков и ошибок cleanup нет,
порт 8765 закрыт — [server result](evidence/FERVOTV-71/server-runner-result.json).
Особенность старой уборки арбитра (interrupt без result.json и ручной SIGTERM child)
сохранена в [arbiter server cleanup](evidence/FERVOTV-71/arbiter-server-cleanup.json).

Обязательные проверки задачи **закрыты**. Открытых действий владельца нет.
Точная причина старого неявного возврата AndroidX остаётся неизвестной без того
системного trace; новый PASS не используется для выдумывания этой причины.
Общая фаза, физический LG/TV, его native codecs/audioTracks, аппаратный пульт,
Chromium 38 и Tizen **не проверены**. Упаковка LG и общий roadmap обновлены при
[финализации эпики](web-ui-finalization.md); статус фазы остаётся частичным.
Полный прогон тестов, публикация пакетов и замеры вёрстки не выполнялись.

При финализации Android TextureView удерживает экран только при видимом
воспроизведении без паузы, конца или ошибки. Host-тест проверяет эти переходы;
instrumentation больше не добавляет оконный флаг сама и проверяет production view.
Новый прогон на устройстве не выполнен: подключённых ADB-устройств нет.
Повтор с устаревшим ref из общей панели запускает существующее восстановление
каталога; проверены удаление эпизода и возврат назад в mobile/TV браузерных режимах.
