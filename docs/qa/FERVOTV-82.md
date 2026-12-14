# FERVOTV-82: браузерный API и очистка деморежима

Реализация: **закрыто**. Приёмка платформ и фаз: **частично / не проверено**. Рабочий UI использует платформенный API и пустую стартовую
модель. Остаток проверки **A2: не проверено** (см. ниже). Браузерный стенд автономен; аппаратная приёмка платформ этим отчётом не закрывается.
Спецификация: [карта архитектуры](../spec/01-architecture.md#запуск-и-упаковка-web-ui-fervotv-82).
ID требований и прежние статусы сохранены, roadmap изменён только для ссылок на инструкции.

## Проверки и границы

Точечная команда из TASK.md:
`node --test tools/web-ui-test/server.test.cjs web-ui/tests/api/contract.test.js web-ui/tests/player-controls.test.js`.
Playwright headless, Linux Google Chrome; Node runtime и stdlib-сервер,
без Android SDK/ADB/провайдера для браузерного сценария.
Сценарии mobile/TV на одном origin: пустой профиль, ошибочный импорт и Retry,
эфир с декодированными кадрами, локализованные badges без смены video/ref/generation,
Back с фокусом на канале, EPG, карточка/Back/Forward, безопасный reset недоступной
карточки после reload, избранное, поиск, язык, VOD +10, продолжение через карточку
и Home, reload с сохранённой позицией, ошибка media/Retry и повреждённая навигация.
Результат: **41/41 PASS**, синтаксис **17 JS/CJS PASS**, release APK и LG IPK inventory **PASS**, LG host source setup **PASS**, локальные ссылки **PASS**. Полные прогоны не выполняются.

[Результаты исходной проверки](evidence/FERVOTV-82/checks.json) фиксируют команды,
окружение, исходы, состав пакетов и открытый остаток. Синтетические события и
локальный H.264/AAC подтверждают UI и browser DOM-video; это не Android Media3
и не native HLS/кодеки физического LG. TV viewport — браузер, не phone forced-TV.

## Доработка A1 после AI-ревью

Кнопка «Из файла» в настройках получила `id="settings-source-file"`; мастер
сохраняет `id="source-file"`. Callback отмены теперь находит видимую кнопку настроек.
Дополнительно исправлен перехват `source-file` диспетчером `source-*`: действие
передаётся существующему обработчику app.js, который запоминает инициатора и вызывает
`settings.action`. Блокировка действий во время импорта сохранена.
Связанные browser/Android-селекторы обновлены.

В разрешённый `tools/web-ui-test/server.test.cjs` добавлен сценарий для mobile/TV:
мастер остаётся скрытым, id кнопок различаются, клик отправляет `settings.action`
с `action: source-file`, затем после потери фокуса callback отмены возвращает его
на `settings-source-file`. Эмулируется только ответ native-действия; браузерный API
по-прежнему объявляет его неподдержанным. Настоящий системный пикер Android
и связанные отдельные browser/device suites вне списка TASK.md не запускались.

Повторный разрешённый набор: **41/41 PASS**. Синтаксис изменённых JS/CJS, повторная
упаковка и инвентарь APK/IPK, host-вход LG и изменённые ссылки фиксируются в
[evidence доработки A1](evidence/FERVOTV-82/rework-A1/checks.json).
ID требований и статусы аппаратной/фазовой приёмки сохранены.

## Доработка A2: native callback отмены

В Android `SettingsFile.sourceFile` при отмене или непригодном URI теперь
сначала освобождает `busy`, затем вызывает переданный `choiceDone`.
`DesignActivity` передаёт существующий `restoreFileFocus`: он возвращает native-фокус
WebView и вызывает `window.fervoFileChoiceDone()` с прежними lifecycle-проверками.
Сценарий успешного импорта и форматы пользовательских данных не менялись.

Подготовлены две проверки: существующий host-метод
`SettingsDataTest.nativeFileActionsDoNotOverlapAndCancelUnlocksTheNextAction`
дополнен доставкой `RESULT_CANCELED` для настоящего ActivityResultRegistry источника,
проверкой native-фокуса/JS-callback и следующего действия; device-сценарий
`WebSettingsUiTest#webWriteRestartAndCancelFileChoice` перед отменой внешнего окна
снимает DOM-фокус, чтобы сохранённый браузером фокус не маскировал отсутствие callback.

Статус проверки **A2: не проверено**. Текущий раздел «Проверки» TASK.md не включает
ни host-, ни device-метод; пользователь требует запускать только его список.
В `.task-conveyor/task/HUMAN.md` оставлен пункт арбитру о расширении разрешённых
точечных проверок. Native-сценарии не запускались, их компиляция/выполнение не заявляются;
проверка release компилирует производственные Kotlin-файлы. Node/browser-прогон
не считается доказательством реального Android OpenDocument/cancel.

Разрешённый Node/browser-набор: **41/41 PASS**. Release с производственными
Kotlin-файлами собран, инвентарь 20 runtime-файлов APK совпал с web-ui.
Для неизменного LG повторно сверены хеши IPK и общих исходников; host-вход
использует сохранённое evidence A1. Подробности и границы текущего хода:
[evidence A2](evidence/FERVOTV-82/rework-A2/checks.json).
Статусы требований и аппаратной/фазовой приёмки не повышены.

## Инвентарь проверок после FERVOTV-79/80

| Путь/сценарий | Что проверял | Решение и действующая замена |
|---|---|---|
| `tools/web-design-check/capture.cjs` | Побайтовое/визуальное соответствие демо-прототипу, DOM/theme/settings snapshots | Удалён: текущий UI получает данные через API. API-вход/настройки/язык — `tools/web-ui-test/server.test.cjs`; пиксельная идентичность снятому прототипу больше не критерий |
| `tools/web-design-check/test_capture.cjs` | Совпадение DOM/styles/PNG при capture | Удалён вместе с неподдерживаемым prototype capture; актуальное поведение и фокус проверяет серверный сценарий |
| `tools/web-design-check/test_capture_io.cjs` | Ошибки IO, выходы за root и недоступные файлы capture | Удалён вместе с capture; изоляция runtime/путей и запрет чужого origin проверяются `server.test.cjs`, symlink allowlist IPK сохранён в LG adapter.test.js |
| `tools/web-design-check/test_capture_modes.cjs` | Пути исходного сайта, варианты вызова capture | Удалён: внешнего prototype-root/capture CLI теперь нет |
| `tools/web-design-check/test_capture_modes_safety.cjs` | Некорректный UTF-8 исходного пути, сохранение чужого evidence при ошибке child | Удалён вместе с capture; новый сервер не принимает filesystem-root/пути evidence от пользователя |
| `tools/web-design-check/navigation/navigation.test.js` | Навигация/focus/history старого демокаталога, в том числе demo↔playlist | Удалён: переключение режимов снято. API mobile/TV Back/focus, Back/Forward, reload/reset и повреждённое состояние — server.test.cjs; панели, fallback History API, ref/generation/late events — `web-ui/tests/player-controls.test.js` и `web-ui/tests/api/live.test.js`. Старое prototype scroll/clip сравнение не объявляется повторно пройденным |
| `tools/web-design-check/compare.py`, `test_compare.py` | Сверка исходного прототипа с закреплённым manifest | Сохранены только как offline-анализ исторического комплекта; `demo-data.js` в его старом manifest ожидаем, это не ресурс продукта и не текущая команда проверки UI |
| `tools/web-ui-perf/run_pair.py` | Compose/Web cold/input/perf пара и восстановление временного профиля | Удалён: Compose и вызываемые instrumentation/profile уже удалены FERVOTV-79. Новые browser сценарии не являются perf-замером. Отчётный `compare.py` и его тесты сохранены |
| `tools/web-ui-perf/test_run_pair.py` | Cleanup, конфиденциальный backup/restore и валидация старого pair runner | Удалён с runner; операции backup/restore пользовательского профиля браузерный сервер не выполняет. Активные проверки сохранности — core backup и cold-resume harness, прежний evidence сохранён |
| `tools/web-ui-upgrade/run_profile.py` | Compose→Web→Compose по пяти снимкам | Удалён: обратного Compose-маршрута в текущем продукте нет. `check_profile.py` сохранён для старых снимков и действующего cold VOD resume |
| `tools/web-ui-upgrade/run_cold_resume.py`, `WebColdResumeUiTest.kt`, `profile.gradle` | Позиция VOD после process-cold restart | Сохранены без изменений; browser reload их не заменяет |
| `poc/webview/` | Изолированный ранний мост/пиксели, generation handoff | Сохранён opt-in по условию FERVOTV-80: нет эквивалентного аппаратного evidence для удаления. В основной APK не входит |
| `tools/tests/` | Медиастенд, source registry/import, scoped supervisor, privacy/cleanup | Сохранены; из source-import.test.js убрана только metadata-only демоформа, cache+pending/retry сценарий сохранён |
| `web-ui/tests/api/live.test.js` | Race позднего ответа после кнопки демо | Убрана только невозможная кнопка/race; остальные startup/ref/filter/category/history регрессии сохранены, VM использует data.js с одним каналом |
| `web-ui/tests/i18n.test.js` | Перевод live/demo badge в локальном плеере | Только устаревший demo-тест удалён; смена языка открытого API-плеера без reopen — server.test.cjs; остальные RU/EN/RTL и настройки сохранены |
| `web-ui/tests/api/settings-data.test.js` | Локальные demo-settings и cancel filechooser | Перенесён на настоящий API `source-file` с возвратом фокуса; отказ чтения по-прежнему оставляет Retry |
| Android `WebSettingsUiTest` | Settings persist, перезапуск, переход в demo и cancel HTML picker | Demo-часть заменена native source-file: тот же callback SettingsFile, проверка окна/отмены/фокуса и сохранности настройки; device-прогон в этой задаче не выполнялся |
| LG `tests/player/adapter.test.js` | Packaged demo кадры/перемотка/Retry и pointer/Back | Сохранены unit-команды/кодеки/состояние/дорожки и symlink/package проверки; package runtime теперь пустой мастер. Кадры/перемотка/Retry/Back перенесены на сервер с тем же адаптером. Физический Magic Remote не проверен |

## Ресурсы и инструкции

Удалены `web-ui/demo-data.js`, demo/sessionStorage входы, демонстрационные MP4/VTT,
hero/still/poster JPG. Сохранены Manrope/OFL, favicon и DOM-заглушки для отсутствующей
обложки. Android тест, читавший assets/live.mp4, теперь читает собственный
`src/androidTest/assets/fixtures/live.mp4`. LG HLS перенесён из app/fixtures в tests/fixtures.
Браузерный `clip.mp4` с testsrc2/sine находится в tools/web-ui-test/fixtures.
Производственные Android/LG ресурсы исключают tests, fixtures и тестовый транспорт.
Tizen/WGT в дереве не реализован: сборочного пути для проверки нет (MPT-003).

В Makefile/Gradle/CI не было вызовов удалённых prototype/perf/upgrade launcher;
действующие scoped runner, API/источники/плеер/cold-resume не отключены.
Инструкции из корня и платформ собраны в [docs/README.md](../README.md),
[BUILD.md](../BUILD.md), [TESTING.md](../TESTING.md); старые входы ведут туда.

## Исторические подтверждения

Каталоги сохранены без переписывания результатов:
[web-design evidence](../../tools/web-design-check/evidence/),
[navigation evidence](../../tools/web-design-check/navigation/),
[perf evidence](../../tools/web-ui-perf/evidence/),
[upgrade evidence](../../tools/web-ui-upgrade/evidence/),
[LG package/runtime evidence](../../platforms/webos/tools/evidence/),
[FERVOTV-79](evidence/FERVOTV-79/checks.json), [FERVOTV-80](evidence/FERVOTV-80/checks.json).
Удалённые исполняемые исходники доступны в git на исходном `ed3f19ec18c7fd611a8fc964efa73021f0ff57eb`.
Статусы MPT/VOD/UI, прежние аппаратные FAIL и непроверенные кадровые критерии
не повышаются от запуска, сборки, browser теста или изменения структуры документации.
