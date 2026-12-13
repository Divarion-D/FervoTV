# FERVOTV-73 — настройки готовой HTML-страницы

13.12.2026. **Частично на уровне спецификации SET; адаптер реализован.**
Фаза и аппаратная TV-приёмка этим отчётом не закрываются.

## Контракт и хранение

- `settings.get {}` → `{values, about}`; `settings.set {values: patch}` → актуальный снимок.
  Изменяется только явный список ключей, весь patch проверяется до записи. Неверные типы,
  диапазоны, неизвестные поля и некратный 15 минутам сдвиг отклоняются с `INVALID`.
- Общие ключи `preview`, `previewSound`, `rememberLive`, `guideEmpty`, `autoLogos`,
  `autoNext`, `epgDays`, `epgShift`, `playlistRefresh`, `refreshDays`, `playerVolume`
  используют тот же `Repository.settings`, что Compose. Остальные параметры Repository
  сохраняются. Источники и их секреты через settings API не выдаются и не меняются.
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
- `settings.action {action: "repository" | "classic"}` открывает официальный репозиторий
  либо существующий Compose-интерфейс с остальными настройками и импортом/экспортом
  файла настроек. Произвольный URL/Intent через API передать нельзя. Операции источников
  остались в FERVOTV-65; новой реализации импорта/экспорта нет.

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

**Phone: не проверено итоговым сценарием.** Доступный при подготовке TECNO CH6i,
Android 13 / API 33, — настоящий телефон в режиме phone, не forced-TV и не аппаратный TV.
Два начальных прогона завершились ошибкой lifecycle тестового harness: singleTask-хост
уничтожал Activity, которую держало правило Compose. Harness заменён на последовательные
WebView → отдельная Compose Activity → новая WebView Activity, оба APK успешно
пересобраны (`run-r8kak767`, код 0). Перед финальным запуском устройство отключилось:
`adb get-state` → `device not found`, `adb devices -l` → пусто (`run-r5dg4ytj`).
Финального device PASS нет; при доработке AI-ревью `adb devices -l` также пуст.
Повтор одного сценария передан в локальный HUMAN.md. Перед новым device-прогоном
оба `.uitest` APK нужно пересобрать с исправлениями ревью по приведённому профилю.
Лог: `.gradle/scoped-check/settings-device.log`. Пользовательский пакет не менялся;
использовался только `.uitest`, fixture восстанавливала настройки после попыток.

## Открытый остаток

Приняты только две host-проверки границы JS/Android, а не единый прогон реального WebView
на устройстве с остановкой процесса. Итоговый phone-сценарий остаётся открытым;
forced-TV и аппаратный TV не проверялись. Проверка железа остаётся в FERVOTV-76 по плану эпики.
Не измерялись кадры/масштаб на аппаратном декодере. Полный suite, визуальная сверка
с эталоном и публикация пакетов не запускались.

Тема/тени HTML не меняют палитру Compose. Сбросы PlayerMemory, настройки DNS/прокси,
закрепление, отдельные параметры источников не добавлены; существующие операции доступны
через обычный интерфейс там, где они уже реализованы. Новые API-поля сохраняют общие
параметры, но не закрывают отсутствовавшие реализации HTML-восстановления категории,
автоперехода серий, планировщика фонового обновления или предложения changelog при обновлении.
Длинные списки остаются диалогами; SET-005 и SET-011 сохраняют 🟡.
