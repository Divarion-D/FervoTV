# FERVOTV-73 — настройки готовой HTML-страницы

13.12.2026. **Частично на уровне спецификации SET; адаптер реализован.**
Фаза и аппаратная TV-приёмка этим отчётом не закрываются.

## Контракт и хранение

- `settings.get {}` → `{values, about, systemLanguage, playerMemory}`; `settings.set {values: patch}` → актуальный снимок.
  Изменяется только явный список ключей, весь patch проверяется до записи. Неверные типы,
  диапазоны, неизвестные поля и некратный 15 минутам сдвиг отклоняются с `INVALID`.
- Общие ключи `preview`, `previewSound`, `rememberLive`, `guideEmpty`, `autoLogos`,
  `autoNext`, `epgDays`, `epgShift`, `playlistRefresh`, `refreshDays`, `playerVolume`, `language`
  используют прежний `Repository.settings`; Compose удалён в F79. Остальные параметры Repository
  сохраняются. Источники и их секреты через settings API не выдаются и не меняются.
  `language`: `""`, `ru`, `en`; Android 13+ отражает системный per-app выбор.
  Смена приходит в общий web-i18n без reload; [UI-022 и проверки FERVOTV-78](web-localization.md).
- `muted` соответствует нулевой громкости; выключение возвращает предыдущую ненулевую
  громкость. Тема, тени, заполнение кадра и предыдущая громкость лежат в приватном
  Android `web-settings`. Заполнение применяется к TextureView с сохранением пропорций
  и обрезкой краёв, громкость — к конфигурации нативного движка. Превью и его звук
  учитывают соответствующие общие флаги; изменение сдвига/дней сбрасывает HTML EPG-кэш.
- Подключённый сайт загружает settings до запуска `app.js`; ошибка оставляет форму
  повтора, демодефолты вместо ошибки не принимаются. UI меняется после подтверждения
  записи; ошибка оставляет прежнее значение. Только demo использует browser settings.
- `settings.get {document: "changelog" | "licenses"}` читает общие assets;
  произвольные пути недопустимы, HTML из документов не исполняется.
- `settings.action {action: "repository" | "save-file" | "load-file" | "source-file"}`:
  официальный репозиторий либо прежние BAK-011/SRC файловые операции через native
  системные диалоги. Подтверждение замены/экспорта паролей, проверка полного файла
  до restore и Downloads fallback сохранены; URI/произвольный Intent из JS не принимаются.
  `classic`/`app.classic` в F79 удалены; неизвестный action даёт `INVALID`.
  Актуальная граница проверок — [F79](web-ui-android-acceptance.md).
  Нижеследующие F73 Compose-read/device результаты — исторические, до удаления UI.

## Адресные проверки

Только проверки из TASK.md. На ПК браузер запускался headless.

```sh
NODE_PATH=/home/divarion_d/.npm/_npx/9833c18b2d85bc59/node_modules \
CHROMIUM_EXECUTABLE=/home/divarion_d/.cache/ms-playwright/chromium-1194/chrome-linux/chrome \
node --test web-ui/tests/api/settings-data.test.js
```

Результат после повторного AI-ревью: **17/17 PASS**, настоящий headless Chromium, упакованные `index.html`,
`startup.js`, `app.js`, API-модули и стили. Проверены запись общего параметра,
чтение после новой загрузки документа, изоляция demo, ошибка чтения/записи,
тема и возврат фокуса в mobile/TV viewport, документы и фиксированные системные действия.
Android transport в браузерной части заменён MessagePort-фикстурой.

Регрессии обоих ревьюеров исправлены в общих точках вызова:

- `presentLive` проверяет выключенное превью внутри RAF, включая вызов после resize;
  полноэкранный запуск остаётся доступен.
- При любом переходе ненулевой громкости в ноль запоминается прежнее значение.
  Android-тест дополнен цепочкой 40% → 0% → повторный 0% → новый API → выключить mute → 40%.
- Все элементы записи получают `disabled` и видимое приглушение, пока запрос не завершён;
  `aria-busy` сообщает ожидание. Успех и ошибка возвращают доступность и фокус инициатору.
- Учитывается `writable`; неподдерживаемые параметры не предлагаются, а отсутствие `about`
  (контракт webOS) даёт обычное описание приложения без Android-действий и без падения.
- `guideEmpty=false` скрывает только подтверждённо пустые каналы выбранного дня, включая
  mobile-список выбора и TV-строки. На время загрузки/ошибки каналы сохраняются;
  после ответа список и выбранный канал пересчитываются. Даже пустой день позволяет сменить дату.
- Стрелки, календарь и восстановленный день ограничены общим диапазоном как в Compose:
  вчера (`-1`) … `epgDays-1`; при 14 днях доступен день `13`. Demo сохраняет ±3 дня.
- Android-фикстуры `guide-data.test.js` и `library-data.test.js` отвечают `{values, about}`
  на обязательный стартовый `settings.get`. Эти два suite не запускались: TASK.md разрешает
  только `settings-data.test.js` и сценарии общей записи/фокуса.

Повторный раунд ревью — исправлены четыре замечания о пустом телегиде:

- Для обновления расписания TV и пустого mobile-выбора используется исходный список
  каналов, независимо от `guideEmpty`. Проверка с виртуальным продвижением часов на
  61 секунду подтверждает появление новых передач в пустом mobile-телегиде без навигации.
- Открытый выбор каналов обновляется сразу после изменения состава; фокус переходит
  к допустимому пункту, а устаревший выбор отклоняется. Проверен ответ EPG при открытом диалоге.
- Допустимость маршрута проверяется по исходному списку: пустой день остаётся телегидом
  после открытия календаря и перезагрузки. Проверены mobile и TV viewport.
- При скрытии TV-канала удаляются только его строка и подпись; индексы оставшихся ячеек
  обновляются. При 100 последовательных пустых ответах MutationObserver зафиксировал
  **0 новых строк** после начальной отрисовки. Сохранилась идентичность DOM-узла и
  фокус оставшейся ячейки; ArrowUp после удаления первой строки выбрал правильный канал.

Сценарий с ответом контракта webOS (`writable`, без `about`) дополнен выбором темы
и её восстановлением после reload. Это проверка общего HTML-клиента с фикстурой API;
настоящая платформа webOS и её хранилище этим прогоном не проверялись.

```sh
JAVA_HOME=/home/divarion_d/.local/share/jdk-17 \
ANDROID_HOME=/home/divarion_d/Android/Sdk GRADLE_USER_HOME="$PWD/.gradle/user-home" \
tools/run-scoped-check.py --deadline 720 \
  --filter app.iptvplayer.webapi.settings.SettingsDataTest -- \
  ./gradlew --no-daemon --no-watch-fs --max-workers=1 -Dorg.gradle.native=false \
  -I .gradle/host-home.gradle \
  -Duser.home="$PWD/.gradle/runtime-home" -Pkotlin.compiler.execution.strategy=in-process \
  --console=plain :app-tv:testDebugUnitTest --tests app.iptvplayer.webapi.settings.SettingsDataTest
```

Для sandbox локальный `.gradle/host-home.gradle` передаёт `systemProperty 'user.home',
rootProject.file('.gradle/runtime-home').absolutePath` задачам `Test`; готовая `.m2`
скопирована в этот каталог. Одного `-Duser.home` у Gradle недостаточно: JVM тестов
иначе пытается создать `/home/divarion_d/.robolectric-download-lock`.

Предыдущий результат Android host: **3/3 PASS**, API 34, Robolectric. Во втором раунде
Kotlin и его тест не менялись, этот прогон не повторялся. `SettingsDataTest` проверяет настоящий
DesignActivity/WebMessagePort → запись громкости → новый Repository → отображение
`40%` в Compose SettingsScreen → чтение новым экземпляром API после пересоздания
Activity, а также обратную запись Compose, валидацию и отмену OpenDocument.
Отмена завершает callback `null` и вызывает JS-восстановление инициатора;
DOM-фокус кнопки проверяется браузерной частью. Window focus Robolectric не моделирует.

Локальный лог второго раунда: `.gradle/scoped-check/settings-rework2-js.log`.
Логи первого раунда: `.gradle/scoped-check/settings-rework-js.log`,
`.gradle/scoped-check/settings-rework-native.log`, отчёт JUnit в
`app-tv/build/test-results/testDebugUnitTest/TEST-app.iptvplayer.webapi.settings.SettingsDataTest.xml`.

Профиль для единственного phone-сценария — локальный `.gradle/web-profile.gradle`:

```groovy
gradle.beforeProject { p ->
    p.plugins.withId('com.android.application') {
        p.extensions.getByName('androidComponents').finalizeDsl { android ->
            android.signingConfigs.getByName('debug').storeFile = new File('/home/divarion_d/.android/debug.keystore')
            android.buildTypes.getByName('uiTest').buildConfigField('boolean', 'ENABLE_WEB_UI', 'true')
            android.sourceSets.getByName('uiTest').assets.srcDir(p.rootProject.file('web-ui'))
        }
    }
}
```

С теми же JAVA_HOME/ANDROID_HOME/GRADLE_USER_HOME, через bounded runner собираются
только `:app-tv:assembleUiTest :app-tv:assembleUiTestAndroidTest` с
`-I .gradle/web-profile.gradle`. Прежний debug.keystore нужен для совместимой подписи
установленного `.uitest`; удаление приложения для замены подписи не требуется.

```sh
ANDROID_SERIAL=083572527Q002382 ADB=/home/divarion_d/Android/Sdk/platform-tools/adb \
tools/run-scoped-check.py --kind device --deadline 300 \
  --filter 'app.iptvplayer.WebSettingsUiTest#webWriteComposeReadRestartAndCancelFileChoice' --mode phone
```

**Phone: два результата с разными версиями harness.** Старый прогон арбитра на
`b3b9b78` остаётся **1 тест / 1 FAIL**. Новый изменённый harness на базе `63ec772`
выполнил весь метод: **1 тест / 1 PASS, runner exit 0 / 19.297 s**, instrumentation
12.002 s (`run-gvmid_8r`). Физическое устройство — TECNO CH6i, Android 13 / API 33,
режим **phone**, не forced-TV и не аппаратный TV/LG.

В одном успешном прогоне зафиксированы шесть instrumentation-маркеров:

1. `web-write PASS` — 40% выбраны в HTML, Repository подтверждает запись.
2. `Compose-read PASS` — настоящий SettingsScreen показывает `40%`.
3. `Activity-restart PASS` — после закрытия/нового запуска WebView прочитаны те же 40%.
4. `demo-reload PASS` — новый документ действительно перешёл в demo и построил меню.
5. `file-picker-open (com.google.android.documentsui) PASS` — активное внешнее окно
   DocumentsUI, host потерял оконный фокус.
6. `cancel-file-focus PASS` — после системного Back результат отмены доставлен,
   `fileChoice == null`, WebView вернул оконный/View-фокус, DOM-фокус на
   `playlist-browse`; Repository по-прежнему хранит 40%.

Evidence нового прогона оставлено локально в
`.task-conveyor/task/checks/F73-picker-window-sync/`: `instrumentation.log`,
`device-result.json`, результаты сборок, snapshot `WebSettingsUiTest.kt` и хэши APK/source.
SHA-256 проверенного harness: `4ed168da055895afdd3df6bf260512abfa1c46b8fe0d5c8d63b8cb4e09979bfe`.
Приложение с актуальным сайтом собрано в `run-_7zidkom` (exit 0 / 74.703 s),
финальный изменённый test APK — `run-9c_rkvwt` (exit 0 / 90.135 s).
Cleanup: `live_descendants=[]`, `cleanup_errors=[]`, обе `.uitest` остановлены.
Сервер/reverse не создавались; пользовательский пакет не менялся.

**Предыдущий отказ арбитра не переобозначается как PASS.** На `b3b9b78` он собрал
оба APK (exit 0 / 179.555 s) и получил 1 FAIL, runner 32.434 s: `js:51 → waitFor:56 →
test:91`, после `open-demo`, до отмены файла. Порядок assertions до строки 88
подтверждал только первые три фазы. Точный исходный отчёт и snapshots сохранены в
`.task-conveyor/task/F73-ARBITER-DEVICE-FAIL.md` и `checks/F73-device-run-dkumns11/`.

Причины и исправления harness:

- Явный reload может уничтожить callback `evaluateJavascript` старого документа.
  Команда навигации отправляется без ожидания этого callback; только ожидание reload
  использует приём из WebLiveUiTest, прежний 20-секундный предел и тот же predicate.
  JS-timeout в стабильном документе остаётся ошибкой.
- Вложенная страница Настроек восстанавливается из browser storage. Начальный вход
  теперь проходит через Каналы к корню Настроек, без очистки сохранённых данных.
- Ненулевой `fileChoice` означает запрос, ещё не показанное системное окно. Тест ждёт
  внешнее активное окно и потерю фокуса host перед Back, затем доставку отмены и
  возврат native-фокуса перед прежним DOM-assertion. `resolveActivity` не используется:
  он возвращал null, хотя logcat подтверждал запуск DocumentsUI.
- Фазовые подтверждения передаются через instrumentation stream вместо `println`.

Неизменённые сценарии после FAIL/timeout не повторялись: каждый следующий запуск
следовал за диагностикой и соответствующим изменением harness. Browser 17/17 и
Android host 3/3 в этом ходе не повторялись: код приложения не менялся.
Старый запрос физического подключения и технический остаток в HUMAN.md закрыты
новым отдельным успешным прогоном.

## Открытый остаток

Функциональный phone-сценарий закрыт новым прогоном 1/1; остановка процесса между
фазами не выполнялась, проверялся новый запуск Activity. Forced-TV, аппаратный TV/LG
и реальная webOS не проверялись. Приёмка железа остаётся в FERVOTV-76 по плану эпики.
Не измерялись кадры/масштаб на аппаратном декодере. Полный suite, визуальная сверка
с эталоном и публикация пакетов не запускались.

В F79 Compose удалён. Сбросы PlayerMemory, настройки DNS/прокси, закрепление и
отдельные параметры источников по-прежнему не экспонируются этим Web API; сохранённые
значения Repository не удалены. Прежнего обычного интерфейса для их изменения больше нет.
Полный SET-паритет этим удалением не принимается: остаток требует разбора до Go/No-Go. Новые API-поля сохраняют общие
параметры, но не закрывают отсутствовавшие реализации HTML-восстановления категории,
автоперехода серий, планировщика фонового обновления или предложения changelog при обновлении.
Длинные списки остаются диалогами; SET-005 и SET-011 сохраняют 🟡.

## Объединение W5 в epic/FERVOTV-59

После включения FERVOTV-71/72 сохранены поиск/история, события плеера и WatchTimer;
добавлены settings.js в allowlist/HTML и чтение настроек перед запуском страницы.
Четыре конфликта сведены сохранением обоих доменов. Три старые браузерные
фикстуры получили ответ settings.get, нужный общему bootstrap.

- **55/55 PASS**: settings-data.test.js, discovery.test.js, player-controls.test.js
  и source-import.test.js. Включены mobile/TV в headless Chromium; это не hardware TV.
  Evidence: `.gradle/scoped-check/run-aljel1rp/result.json`,
  `.gradle/scoped-check/run-wyz1_7wo/result.json`.
- **31/31 PASS**: SettingsDataTest (3) и WebApiContractTest (28),
  Robolectric API 34, без ошибок и пропусков. Подтверждены запись через WebMessage,
  чтение в Compose после пересоздания Repository/Activity и отмена системного
  выбора файла с восстановлением WebView-фокуса.
  Evidence: `.gradle/scoped-check/run-a_1d2rsg/result.json`,
  `app-tv/build/test-results/testDebugUnitTest/TEST-*.xml`.
- `:app-tv:assembleDebug` — PASS. Одиннадцать HTML/JS ресурсов APK побайтно
  совпадают с объединёнными исходниками, включая discovery.js и settings.js.

Статус спецификации остаётся **частично**, ID и статусы SET сохранены.
Финализация эпики, полный suite и проверка объединённого APK на устройстве
не выполнялись; прежнее phone-evidence выше относится к указанной там ветке/снимку.


## FERVOTV-79: прежние сбросы PlayerMemory
`playerMemory` содержит только восемь счётчиков по разрешённым action, без ключей
элементов и значений. `settings.action {action: "reset-…", confirmed: true}`
возвращает актуальный снимок settings.get. Допустимы reset-engine,
reset-live-engine, reset-live-format, reset-scale, reset-volume, reset-audio-delay,
reset-audio-track, reset-subtitle-track. Нет подтверждения/неверный тип/лишние поля —
INVALID до записи. Сброс касается только выбранного Kind и liveOnly, как раньше
в Compose. UI подтверждает действие, блокирует дубли и обновляет счётчик после ACK.
На платформах без playerMemory кнопки не появляются. SET-009 сохранён;
SET-007/008 не были реализованы до удаления Compose. Сопоставление и результаты —
[существующий Android acceptance](web-ui-android-acceptance.md#восстановление-set-по-сверке-прежнего-кода).
