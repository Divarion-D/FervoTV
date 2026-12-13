# FERVOTV-78 — общая локализация сайта (UI-022)

13.12.2026. **Частично на уровне UI-022; общий web-механизм реализован.**
Приёмка всей фазы и аппаратная TV-приёмка этим отчётом не закрываются.

## Поведение и хранение

- Android/WebView и LG получают одинаковые `web-ui/locales.js` и `i18n.js`.
  RU/EN включают навигацию, настройки, формы добавления источника, ошибки,
  пустые состояния, доступные подписи и панель плеера. `playback.js` не менялся:
  при переключении обновляются подписи, существующий video/сеанс сохраняется.
- Первый элемент мастера — язык интерфейса: системный, Русский, English.
  Этот же выбор доступен в настройках оформления. Переключение обновляет текущую
  страницу и диалог без reload; значения формы, маршрут и фокус сохраняются.
- Android использует существующий `Repository.settings.language`, Android 13+
  синхронизируется с `LocaleManager`; `systemLanguageTag()` учитывает API 23.
  Поле уже включено в `.fervo`: нового формата копии и миграции нет.
  Чтение настроек предшествует показу мастера, поэтому browser-кэш не заменяет
  сохранённый выбор приложения. Неверный язык отклоняется до записи patch.
- LG хранит язык в существующей записи `meta/settings`, со значением `""`
  для старых записей без языка. Demo хранит выбор в `fervo-tv.language`.
  Эта запись также служит начальным кэшем; подключённый host имеет приоритет.
- Английский используется при отсутствии перевода; `Intl.PluralRules`,
  `NumberFormat`, `DateTimeFormat` задают формы и форматы. Для системного RTL
  включается `dir=rtl`, навигация отражается, временная шкала и seek остаются LTR.
- Названия IPTV, категории провайдера, описания и подписи/язык дорожек сохраняются
  как данные источника. Документы changelog/licenses показываются в оригинале
  с локализованным пояснением; это не переводы юридических текстов и истории версий.

## Ограниченные проверки

Выполнялись только проверки TASK.md и сборка для обязательного phone-сценария.

- `node --check` всех изменённых JS — PASS; [вывод Node](evidence/web-localization/node.txt).
- `node --test web-ui/tests/i18n.test.js` — 6/6 PASS: ключи/плейсхолдеры RU/EN,
  fallback, русские формы 11–14/21/22/111, форматы/RTL, browser-перезапуск,
  отложенные подписи settings и сохранение/валидация языка LG.
- Сборка изолированных `.uitest` и AndroidTest APK — PASS. Использован локальный
  Gradle-профиль: `uiTest.ENABLE_WEB_UI=true`, assets из `web-ui`, копия существующего
  debug-keystore в writable `.gradle`. Release/debug пользователя не заменялись.
- Телефон TECNO CH6i, Android 13 / API 33, сенсорная компоновка — **1/1 PASS**.
  Сохранённый RU → EN в мастере → проверка ошибки длинного адреса → реальный импорт
  синтетического M3U → ошибка `INVALID` настоящего settings API с английским
  уведомлением и сохранением выбора → RU в настройках без reload → неизменное
  название IPTV → запись/чтение/восстановление `.fervo` → новая Activity/WebView с RU.
  [Evidence](evidence/web-localization/phone.txt).
- **TV-компоновка на том же телефоне — 1/1 PASS**, режим `phone-forced-tv`.
  Повторён тот же сценарий; проверено наличие `mode-tv`. Действия — программные
  DOM-клики в настоящем WebView. Это не проверка физического TV, пульта или D-pad.
  [Evidence](evidence/web-localization/phone-forced-tv.txt).
- Оба device-runner завершились с `exit_code=0`, без живых потомков и ошибок
  очистки; локальный server закрыт, тестовые пакеты остановлены, исходный
  app-locale/override восстановлен. Serial и полные device-логи оставлены локально.

Команды сборки и device-проверок (serial задаётся только локально):

```sh
GRADLE_USER_HOME="$PWD/.gradle/user-home" make test-ui-build \
  TEST_ARGS='--init-script .gradle/language-profile.gradle --no-watch-fs -Dorg.gradle.native=false'
make test-ui-device ANDROID_SERIAL="$ANDROID_SERIAL" \
  TEST_FILTER='app.iptvplayer.WebLocalizationUiTest#wizardEnglishSettingsRussianAndRestart' DEVICE_MODE=phone
make test-ui-device ANDROID_SERIAL="$ANDROID_SERIAL" \
  TEST_FILTER='app.iptvplayer.WebLocalizationUiTest#wizardEnglishSettingsRussianAndRestart' DEVICE_MODE=phone-forced-tv
```

Первый phone-прогон выявил ошибку фикстуры: старый экземпляр Repository после
web-импорта экспортировал пустой source snapshot. Тест использует свежий Repository
и проверяет непустой реестр перед backup; оба итоговых прогона выше выполнены после
этого исправления. Один промежуточный запуск не начался из-за занятого `.uitest`;
после освобождения пакета сценарий прошёл. Подпись первоначально требовала writable
каталог ключа; использована локальная копия прежнего ключа.

Старые browser-фикстуры явно выбирают `locale: 'ru-RU'`; VM-фикстуры получили
i18n и selector языка. Их полные suite не запускались: TASK.md разрешает
только `i18n.test.js` и указанный phone-сценарий.

## Остаток

Android до 13, RTL на устройстве и физические LG/Android TV не проверены.
LG-публикация, полный прогон тестов и измерения кадров пропущены по TASK.md.
Подтверждён restart Activity/WebView; отдельное принудительное уничтожение процесса
и установка поверх старой версии APK в этом сценарии не выполнялись.
