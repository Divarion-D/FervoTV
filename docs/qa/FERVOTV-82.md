# FERVOTV-82: браузерный API и очистка деморежима

Реализация: **закрыто**. Приёмка платформ и фаз: **частично / не проверено**. Рабочий UI использует платформенный API и пустую стартовую
модель. Функциональная проверка **A2: закрыто (PASS)**, см. native evidence ниже. Браузерный стенд автономен; аппаратная приёмка платформ этим отчётом не закрывается.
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

На этапе `e2b9cab` native-проверка оставалась **не проверено** из-за прежнего
ограничения TASK.md. Исторический Node/release-срез сохранён без переписывания:
[evidence этапа A2](evidence/FERVOTV-82/rework-A2/checks.json).

После прямого разрешения владельца раздел «Проверки» локального TASK.md дополнен
двумя адресными методами. Текущий статус **A2: закрыто (PASS)**:

| Проверка | Фактический результат |
|---|---|
| `SettingsDataTest.nativeFileActionsDoNotOverlapAndCancelUnlocksTheNextAction` | **1/1 PASS**, 0 skipped; Android ActivityResultRegistry, RESULT_CANCELED, native requestFocus, JS callback, разблокировка следующего действия |
| `WebSettingsUiTest#webWriteRestartAndCancelFileChoice` | **1/1 PASS**, TECNO CH6i, физический телефон, touch, Android 13 / API 33, Google WebView 158.0.8127.92 |
| Настоящий Android OpenDocument | Дважды открыт `com.google.android.documentsui`, оба раза отменён системным Back |
| Native и DOM callback/focus | Счётчик настоящих callback проверен как 1, затем 2; после каждой отмены подтверждены WebView.hasWindowFocus/hasFocus и `document.activeElement.id === settings-source-file` после предварительного blur |
| Следующее действие | Второе открытие и отмена пикера после первого возврата; значение playerVolume=40 сохранилось |
| SHA / подпись | SHA-256 установленных target/test APK совпали с собранными; сертификат прежней и новой `.uitest` пары одинаков |
| Cleanup | Все scoped runner exit 0 без потомков/cleanup errors; остановлены только `.uitest`/`.uitest.test`; preferences и registry `.uitest` восстановлены, ADB reverse без изменений |

Первый адресный host-прогон выявил некорректное ожидание `WebView.hasFocus()` от
Robolectric-провайдера без Chromium. Исправлена только host-фикстура: штатный
WebMessagePort ready-handshake и per-method shadow, считающий вызов requestFocus.
Сам запрос фокуса и JS callback проверяются на host; настоящий native/DOM-фокус
подтверждён отдельно на TECNO. Промежуточные диагностические повторы выполняли
только этот метод. Device-тест не вызывает callback вручную: wrapper считает
вызовы от native-кода и делегирует исходному обработчику. Production-код e2b9cab
повторно не менялся; он уже входит в `main@b62ca09`.

[Итоговые evidence A2](evidence/FERVOTV-82/a2-native/checks.json),
[JUnit](evidence/FERVOTV-82/a2-native/host-junit.xml),
[device transcript](evidence/FERVOTV-82/a2-native/device-instrumentation.txt),
[команды и окружение](evidence/FERVOTV-82/a2-native/commands.md),
[SHA APK](evidence/FERVOTV-82/a2-native/apk-sha256.json),
[cleanup](evidence/FERVOTV-82/a2-native/cleanup.json).
В публичном transcript serial заменён на `<ANDROID_SERIAL>`; полный локальный
лог находится в `.gradle/a2-validation/`. Полный suite, остальные тесты, новые
медиастенды, реальные IPTV и пользовательский release не использовались.

Остаток только операционный: после подтверждения обоих тестов выполнен
`conveyor-cli.js act human-done FERVOTV-82 --note …`, но мост вернул exit 1:
«Действия выключены: нужен тумблер арбитра». Настройки не менялись; пункт о
разрешении/проверке фактически выполнен, закрытие HUMAN в конвейере требует
доступного действия моста или кнопки на карточке. Повторное согласование тестов
не требуется. Ограничение записано локально в HUMAN.md и в итоговом checks.json.
Это не снижает подтверждённый функциональный результат A2 и не повышает
статусы аппаратной/фазовой приёмки Android TV/LG/Samsung.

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
