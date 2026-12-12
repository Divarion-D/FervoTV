# SRC-013–015: несколько источников — проверки FERVOTV-50

[Roadmap](spec/90-roadmap.md#p4-несколько-источников-архив-напоминания) · [Требования](spec/10-sources.md#src-013-несколько-источников) · [Реестр](spec/91-verification.md#p4-multi-source)

Даты: 11–12.12.2026. Функциональная приёмка **частично**. Реализация и адресные исправления
не означают закрытие всего P4, кадровых/нагрузочных критериев или аппаратную TV-приёмку.

## Проверяемые исходники

Код исправлений — `233bd32b45457c115cb6872aa75de775b30fa3c9` в `epic/FERVOTV-50`,
основа — `f640519f34ad6748c829bdf0211ac7a4805da1d8`. Host и сборки выполнялись до коммита,
поэтому runner записывал базовый HEAD; финальные device-прогоны записали `233bd32`.
Один манифест ниже закрепляет проверенные исходники; последующее обновление отчёта меняет только документы.
Манифест 270 Kotlin/resource/build-файлов: `.gradle/epic-rework/source-manifest.sha256`,
SHA-256 `995d4fc80904e32f1c51aa353319eed28096c228b4d5c51f5c6c413c73077702`.
Локальные `.gradle`-артефакты доступны на проверявшем хосте; они не являются частью Git.

## Исправления финального ревью

| Замечание | Изменение | Адресное подтверждение |
| --- | --- | --- |
| Происхождение исчезнувшей истории терялось в файле | `watched.sourceId` сохраняется/читается; отсутствие в старых файлах допустимо, неверный UUID не принимается | `MultiSourceIntegrationTest.settingsCodecPreservesWatchOriginWhenTheCatalogueEntryIsGone` |
| Старый пароль оставался в URL эпизодов | Изменение Xtream ставит сохраняемый `episodesDirty:<id>`; перед выдачей сбрасываются episode URL и episodesAt только этого ID, Watch/позиции остаются | `changedXtreamConnectionDiscardsEpisodeUrlsButKeepsPositions`: CRUD, совместимый setter и restore, перезапуск, новый URL и прежняя позиция |
| Source-only копия с тем же подключением не запускала импорт | Изменение legacy-алиасов/режима ключей тоже ставит refreshRequired | `legacyFileOnSameConnectionRequestsImportAndAppliesOriginalKeys`; `SourceScopeUiTest.appReimportsLegacyFileOnUnchangedPrimaryConnection` |
| Поля сохранялись без маршрута редактора | App сохраняет открытый список, SourcesRoute — editing/ID, форма — свои поля через rememberSaveable | `SourceScopeUiTest.appKeepsNewAndEditedSourceDraftsAfterStateRestoration` вокруг настоящего App |
| Холодный запуск брал канал только из минутных «Недавних» | Сохраняется lastZapSource и читается последний zap текущего All/One, recent — fallback | `lastZapSurvivesRestartBeforeRecentThresholdAndRespectsScope`: два источника, быстрый zap, перезапуск, One, повторный zap и удаление |
| Тесты расходились с объединённым контрактом | passwordMissing проверяет все аккаунты; v1 Watch связывается с единственным восстановленным источником; фикстуры используют явные алиасы/ID и реальную версию формата, в том числе общая UiFixtures | `MultiSourceIntegrationTest`, `SettingsFileTest`, `LibraryStoreTest.xtreamLibraryInBackgroundAndEpisodesOnDemand`, `UiFixturesTest.contextFixtureOpensCachedCatalogueThroughRegistryWithoutImport` |
| Спецификация оставалась до реализации | Обновлены SRC-013/014/015, roadmap, verification, traceability, PLAN, архитектура и ADB-чеклист | ID и структура сохранены; статусы приёмки остаются частичными |

## Host

Все вызовы через `tools/run-scoped-check.py --kind host --deadline 720`, общий host lock,
Gradle offline / no-daemon / max-workers=1 / Kotlin in-process, Gradle heap 1 ГБ,
core test heap 256 МБ / UI 512 МБ, один fork. JDK 17; локальные Android SDK 35 и Robolectric SDK.
Init-script `.gradle/epic-rework/limits.init.gradle` не добавляет временные тесты из прежнего ревью.

| Набор | tests | PASS | FAIL / errors / skip | Evidence |
| --- | ---: | ---: | --- | --- |
| Core: MultiSourceIntegrationTest, MultiSourceRepositoryTest, MultiSourceSettingsFileTest, SettingsFileTest, один Xtream-метод LibraryStoreTest | 48 | 48 | 0 / 0 / 0 | `.gradle/scoped-check/run-wtqrwpoe/{output.log,result.json}`, JUnit `.gradle/epic-rework/core-junit/` |

Компиляция core и его тестов прошла; runner exit 0, 143.505 с, live_descendants=[], cleanup_errors=[].

| UI-набор | tests | PASS | FAIL / errors / skip | Evidence |
| --- | ---: | ---: | --- | --- |
| SourceScopeUiTest + SourcesManagementUiTest, первый прогон | 29 | 28 | 1 / 0 / 0 | `.gradle/scoped-check/run-05b9k4ty/`, `.gradle/epic-rework/ui-first-junit/` |
| Только appKeepsNewAndEditedSourceDraftsAfterStateRestoration после исправления проверки | 1 | 1 | 0 / 0 / 0 | `.gradle/scoped-check/run-68kf7gbl/`, `.gradle/epic-rework/ui-retry-junit/` |
| После исправления общей UiFixtures: UiFixturesTest + затронутый SourceScopeUiTest | 25 | 25 | 0 / 0 / 0 | `.gradle/scoped-check/run-zxxqro_6/`, `.gradle/epic-rework/ui-fixture-junit/` |

Первый новый тест ошибочно искал открытый пароль в masked semantics: форма правильно показывала точки.
Проверка исправлена на наблюдаемое поведение: после восстановления форму сохраняют, и Repository
получает именно введённый пароль с прежним ID. Производственный код между этими двумя прогонами не менялся.
Итого 38 разных UI/fixture-методов имеют PASS: SourceScopeUiTest 16, SourcesManagementUiTest 13,
UiFixturesTest 9. После изменения общей фикстуры повторены только затронутые классы;
неизменённые core и SourcesManagementUiTest повторно не запускались.
Первый UI exit 1 / 164.551 с, повтор exit 0 / 105.318 с; в обоих live_descendants=[], cleanup_errors=[].
Финальные 25 методов: exit 0 / 109.890 с, live_descendants=[], cleanup_errors=[].
Компиляция app и testDebug-кода, обработка debug-ресурсов прошли. Манифест до исправления только UI-теста
сохранён как `.gradle/epic-rework/source-manifest-before-ui-fix.sha256` (SHA-256
`dc32c01b93e4f25d68c789f5b5c821f4ef5903f3221ed95fbd54aa12b3fda2ab`); текущий — в начале отчёта.
Сборка `.uitest` и AndroidTest — PASS, exit 0 / 238.018 с,
`.gradle/scoped-check/run-7jxu7xhy/{output.log,result.json}`, live_descendants=[], cleanup_errors=[].
Финальная сборка после исправления общей фикстуры — PASS, exit 0 / 68.177 с,
`.gradle/scoped-check/run-1739nd6j/{output.log,result.json}`, live_descendants=[], cleanup_errors=[].
Встроенные FFmpeg-библиотеки взяты из существующего AAR; отдельной native/media-сборки не было.

## Комплект APK

Функциональный debuggable uiTest, версия 1.0.3 / versionCode 6. Пакеты проверены через aapt.
Финальный комплект после изменения общей UiFixtures закреплён в `.gradle/epic-rework/apks-final.json`.
Производственный APK не изменился; AndroidTest пересобран.

| APK | SHA-256 |
| --- | --- |
| `app-tv/build/outputs/apk/uiTest/app-tv-uiTest.apk` | `d4223a58bbd851b0f2536c0ad2fa75a16ec13a96b2e98cf37009a5ffe34037c9` |
| `app-tv/build/outputs/apk/androidTest/uiTest/app-tv-uiTest-androidTest.apk` | `75d9962e3520927748f511c448bfdcdf401c7068a2f3529ca58fc650aba54203` |

Исходная успешная матрица ниже использовала прежний AndroidTest с SHA-256
`9abdfd4bc387e196438cd8b278810e6af5d78465c72723840fb972b26e9bb196`, сохранённый в
`.gradle/epic-rework/matrix-apks/app-tv-uiTest-androidTest.apk`; хеши пары — в `apks.json`.

## Устройство и границы

Доступный стенд — телефон TECNO CH6i, Android 13 / API 33, сенсорный ввод и программные клавиши
в phone-forced-tv. Serial хранится только в локальном логе. Проверяются синтетические данные и пакеты
`io.github.divarion_d.fervotv.uitest` / `.uitest.test`; пользовательский release/debug не заменяется.
Для device используется согласованный комплект APK и отдельный serial-lock.


Каждый метод запускался отдельно через `tools/run-scoped-check.py --kind device --deadline 300
--mode <режим> --filter app.iptvplayer.SourcesUiTest#<метод>` с явным ANDROID_SERIAL и serial-lock.
Без внешнего медиастенда и reverse mappings. Один метод даёт ровно `OK (1 test)`; пропусков нет.

### Исходная успешная матрица, до исправления общей UiFixtures

| Метод | phone | phone forced-TV |
| --- | --- | --- |
| `manageSourcesPreservesOtherProvider` | PASS, exit 0, 25.934 с, `run-in9x9x6l` | PASS, exit 0, 25.773 с, `run-v_04yq0g` |
| `globalScopeSurvivesRestartWithoutImport` | PASS, exit 0, 12.489 с, `run-fquwvwka` | PASS, exit 0, 13.778 с, `run-opiuan62` |
| `accountCheckDoesNotImport` | PASS, exit 0, 10.871 с, `run-6q1emaye` | PASS, exit 0, 14.784 с, `run-z6eocqqa` |

Итого 6/6 PASS, 0 FAIL/errors/skip. В каждом `.gradle/scoped-check/<run>/` есть result.json,
output.log и сырой instrumentation output (command-5.log); сводка `.gradle/epic-rework/device-matrix.json`.
Везде live_descendants=[], cleanup_errors=[]; после последнего сценария отдельно подтверждено отсутствие
процессов тестовых пакетов. Настройки fixture восстановлены её finally; ориентация задавалась только тестовой Activity, которая закрыта; пакеты остановлены runner-ом.
SHA обоих APK и манифест исходников повторно сверены сразу после основной матрицы — не изменились.
Её манифест (`source-manifest-sources-matrix.sha256`) имеет SHA-256
`cdfff62449a142b9de1e459331fc46451c97107c310cc18ec34e9da1001c8e2f`.
### Дополнительные Settings-проверки и история исправления фикстуры

После исходной матрицы SettingsUiTest переведён с одиночного Backup.source на реестр. На промежуточном
AndroidTest `c576bcdc393e4bbdef92dfa43847a4bd6ee3b5c5971024ffb1380e7974704503`
метод `syntheticSettingsFileRestoresHistoryFavoritesAndHidesXtreamPassword` прошёл в phone:
1 PASS, exit 0 / 11.026 с, `.gradle/scoped-check/run-si2zxmk4/`.

`importsSyntheticDocumentThroughSettingsWithCancelAndError` дважды дал assertion FAIL до открытия
Settings: `run-2hphzi4m` (exit 1 / 17.794 с) и `run-xejstw9m` (exit 1 / 19.827 с; AndroidTest
`17f3d46069b020e4720b234a65c2f745967ba492d06d59d4cebc17bca10beadc`). Общая UiFixtures
создавала UUID без алиаса к своему legacy-каталогу, поэтому App не открывал готовые данные.
Расширение селектора навигации само по себе падение не устранило. Корневая фикстура исправлена;
её новый host-тест проверяет доступ через Repository к 24 каналам, фильму, сериалу, четырём эпизодам
и сохранённым позициям без импорта. Все перечисленные device-прогоны завершились с чистой уборкой.

Первая попытка повтора Settings UI на финальном комплекте была **BLOCKED**: `run-u9xw1ahy`, exit 1 / 0.081 с,
ADB `device not found`; `adb devices -l` пуст. Выполнено 0 тестов: это не PASS и не новый
assertion FAIL сценария. live_descendants=[], cleanup_errors=[]; установки и запуска приложения не было.
После подключения прежнего телефона все назначенные повторы завершены; временный блокер снят.

### Финальная матрица после исправления общей UiFixtures, 12.12.2026

Все восемь вызовов использовали финальную пару APK из таблицы выше и код `233bd32`.
Каждый метод запускался отдельно штатным runner-ом с deadline 300 и serial-lock.

| Класс / метод | phone | phone forced-TV |
| --- | --- | --- |
| `SettingsUiTest.importsSyntheticDocumentThroughSettingsWithCancelAndError` | PASS, exit 0, 18.357 с, `run-quwkd4zc` | Не назначено |
| `SettingsUiTest.syntheticSettingsFileRestoresHistoryFavoritesAndHidesXtreamPassword` | PASS, exit 0, 8.591 с, `run-rdotz9i5` | Не назначено |
| `SourcesUiTest.manageSourcesPreservesOtherProvider` | PASS, exit 0, 21.927 с, `run-n9974ptb` | PASS, exit 0, 26.183 с, `run-ssgnq4g4` |
| `SourcesUiTest.globalScopeSurvivesRestartWithoutImport` | PASS, exit 0, 12.224 с, `run-qrwo1aa0` | PASS, exit 0, 13.326 с, `run-egtdm3lu` |
| `SourcesUiTest.accountCheckDoesNotImport` | PASS, exit 0, 11.818 с, `run-paunc2zb` | PASS, exit 0, 14.065 с, `run-_bgfn16x` |

Итого 8/8 PASS, 0 FAIL/errors/skip. Evidence `.gradle/scoped-check/<run>/{output.log,result.json}`,
сводка `.gradle/epic-rework/device-final-matrix.json`. Для каждого лога сверены точный метод,
expectedMode и `OK (1 test)`; live_descendants=[], cleanup_errors=[]. После матрицы `pidof`
обоих тестовых пакетов пуст; SHA обоих APK и всех 270 исходников не изменились.
Settings-проверка проходит отмену picker, отмену подтверждения, ошибку повреждённого файла и успешное
восстановление с запросом отсутствующего пароля. Внешний picker перехвачен тестовым monitor;
это не проверка настоящего системного выбора файла или его поведения при пересоздании Activity.

Это телефон с программным вводом, не аппаратный TV и не кадровый замер.

Открыто: системный выбор локального M3U/SAF при пересоздании Activity, реальные панели/медиа,
физический TV и пульт, Recall между источниками из LIVE-018, целевые каталоги/300 МБ EPG,
кадровые и аппаратные критерии FERVOTV-32. Прежние статусы этих требований не повышались.
Полные make check/test/ci-release, эмуляторы, публикация, мерж и деплой не выполнялись.
Все семь замечаний имеют исправления в коде/документах и адресные подтверждения.
До повторного чистого финального ревью эпика не принята.

## История

Финальное ревью на исходном f640519 обнаружило 3 integration FAIL (6 PASS), два FAIL адресных
проверок стыков ядра и FAIL восстановления настоящего маршрута редактора. Они сохранены в локальном
`.task-conveyor/task/FINAL_REVIEW_REPORT.md` и `.gradle/final-review/`; последующие PASS не переписывают
их как результаты старой ревизии. Эти три бывших integration FAIL включены в текущие 48 PASS.
Состояние Projects/волн прочитано один раз через штатный мост; новые статусы карточкам не назначались.
