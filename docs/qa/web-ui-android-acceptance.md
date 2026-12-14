# FERVOTV-79 — подготовка единственного Android WebView UI

Продолжение реализации после статического аудита `c4db560`, 13–14.12.2026.
Итог пока **частично**. Compose-вход, fallback, minSdk21, Room/Repository и
Media3 сохранены. Два clean-ревью `c4db560` относились только к документации;
они не принимают ни этот код, ни удаление Compose.

## Подтверждённое первое включение

Владелец передал signed Fervo TV 1.0.3 из `f7ce0bf`, собранный с
`-PfervoWebUi=true`, SHA-256 APK
`ef1bfcd65aed58bc9d55aaab064c28a371a89b504c6beb2fa5851d31106e971c`.
Устройство: физический TECNO CH6i, Android13/API33, прошивка
`CH6i-H6921A-T-RU-240619V2327`, Android System WebView `158.0.8127.92`.
Обновление поверх release прошло без clear-data; подпись и установленные байты
совпали, foreground DesignActivity и узел WebView подтверждены владельцем.

В этом продолжении прочитаны исходные логи:
`/mnt/FILES/Programming/Video-and-Downloaders/FervoTV/.gradle/scoped-check/run-vw4et9ha/result.json`
(assembleRelease exit0/659.582s, cleanup_errors=[], live_descendants=[]) и
`/tmp/fervo-web-release.p3ALm2Rh/install.log` (Success, SHA-256, launch Status: ok).
Это test release и подтверждение запуска. Период наблюдения, медиаприёмка и
performance-допуски из этих логов не следуют. Установленный пользовательский
release в F79 не обновляется, не очищается и не останавливается.

## Перенос контрактов

Названные в TASK.md Compose-тесты сохранены до окончательной приёмки. Новые
проверки работают через настоящий Android WebView, существующий API и native
PlayerSession. BoundedDeviceRule/UiFixtures владеют синтетическими данными;
WebUiSession разделяет только DOM/input helpers. Отдельный профиль `.uitest.f79`
оставляет занятый базовый `.uitest` без изменений. В touch используются Android
pointer events, в phone-forced-TV — программные KeyEvent, а не аппаратный пульт.

| Исходный метод | WebView-метод в androidTest | Контракт |
|---|---|---|
| NavigationUiTest.navigatesWithTheDeviceInputMode | WebLiveUiTest.navigatesWithTheDeviceInputMode + remotePreviewDigitsRecallAndRecentKeepSession | Оба launcher intent, live → player → Back; remote paging, preview/full с тем же timeline/session, цифры/Recall, recent-панель |
| channelKeysWrapDuringLoadingAndControlsReturnFocus | WebLiveUiTest.channelKeysWrapDuringLoadingAndControlsReturnFocus | Pending HTTP, CHANNEL/PAGE/DPAD/MEDIA keycodes, wrap и возврат focus |
| previousControlWalksAdjacentChannelsInsteadOfRecalling | WebLiveUiTest.previousControlWalksAdjacentChannelsInsteadOfRecalling | Previous 3 → 2 → 1 без recall |
| sideRailReturnsToTheSameChannel | WebLiveUiTest.sideRailReturnsToTheSameChannel | Rail → тот же канал |
| phonePortraitGesturesAndTouchTargets / phoneLandscapeGesturesAndTouchTargets | Одноимённые WebLiveUiTest | Long press, свайпы каналов/панелей, цели ≥48 CSS px в обеих ориентациях |
| searchBackRestoresTheLiveList | WebLiveUiTest.searchBackRestoresTheLiveList | Реальный ввод, IME/Back, live-список |
| HomeResumeUiTest.homeContinueStartsAtSavedPosition | WebPlayerControlsUiTest.homeContinueStartsAtSavedPosition | Home Continue, позиция и продвижение native player |
| filmCardContinuesAtSavedPosition | WebPlayerControlsUiTest.filmCardContinuesAtSavedPosition | Карточка фильма → продолжение |
| historyContinuesAtSavedPosition | WebPlayerControlsUiTest.historyContinuesAtSavedPosition | История → продолжение |
| resumedVodSurvivesBackgroundAndRotation | WebPlayerControlsUiTest.resumedVodSurvivesBackgroundAndRotation | Активное VOD, background/foreground и rotation |
| playbackErrorCanReturnToFilmCard | WebPlayerControlsUiTest.playbackErrorCanReturnToFilmCard | Недоступный media URL, Retry и Back к карточке |
| cancellingNextEpisodeKeepsCurrentEpisode | WebPlayerControlsUiTest.cancellingNextEpisodeKeepsCurrentEpisode | Отмена auto-next, завершение текущего без записи следующего |
| nextEpisodeCrossesSeasonBoundary | WebPlayerControlsUiTest.nextEpisodeCrossesSeasonBoundary | MEDIA_NEXT через границу сезонов, start=0 |

WebPlayerControlsUiTest.vodSeekSurvivesActivityRestart отдельно проверяет
seek/save и свежую Activity; это не process death. Для настоящего cold restart
добавлены две фазы WebColdResumeUiTest и run_cold_resume.py в существующем
изолированном F74-профиле `.uitest.upgrade74`: свежая установка, seek реального
media, Back/save, force-stop, новая instrumentation с другим PID и чтение тех же
sourceId/favorite/volume/position, затем продолжение. Runner отказывается от
существующих пакетов и удаляет только созданные им пакет/тест и reverse.

Дополнительно WebLiveUiTest.missingPackagedDocumentFallsBackOnceAndCanBeRelaunched
проверяет отказ отсутствующего локального top-document (HTTP403), возврат с
compose=true без цикла и последующий успешный WebView launch. Ошибки всё ещё
возвращают в Compose: retry/exit для клиента без Compose предстоят после gate.

В web-ui реализованы обнаруженные при переносе отсутствовавшие действия: шаг/циклическое переключение
каналов аппаратными клавишами, live-свайпы и панели, long press, touch targets,
Media Next и отменяемое auto-next. DesignActivity передаёт ограниченный набор
клавиш текущему fullscreen player; новый native bridge не добавляется.
Цифровой выбор ограничен загруженной страницей и отказывается от неоднозначного
номера. Для полного паритета вне загруженной страницы нужен отдельный API lookup;
это известный технический остаток, а не принятый сценарий большого каталога.

## Минимальный API и транспорт

minSdk21 остаётся контрактом. На этом хосте доступен только TECNO/API33;
подготовленных SDK system-images и AVD нет. В имеющемся Robolectric Maven cache
нет Android21/22; host shadow также не доказывает настоящий WebView engine.
Установленной зависимости androidx.webkit в проверенном Gradle cache нет.

Технический кандидат для API21–22 — AndroidX WebViewCompat.addWebMessageListener
при поддержке WEB_MESSAGE_LISTENER конкретным runtime, с exact allowedOriginRules
`https://appassets.androidplatform.net` и проверками sourceOrigin/isMainFrame,
смены документа, лимитов/версии сообщений и очистки callbacks. Требуется выбрать
совместимую с min21 версию библиотеки и проверить настоящий WebView21/22.
Основание: [официальный API WebViewCompat](https://developer.android.com/reference/androidx/webkit/WebViewCompat)
и [риски native bridges](https://developer.android.com/privacy-and-security/risks/insecure-webview-native-bridges).
Неограниченный addJavascriptInterface не является заменой проверки origin.

Без минимального runtime этот путь не добавлен и не объявлен PASS. Текущий
API≥23 WebMessagePort, local-origin allowlist, CSP и API21–22 Compose fallback
сохраняются. Изменять нижнюю границу или переносить API33 PASS на API21 нельзя.

## Фактический результат device-попытки

Базовый `.uitest` уже был запущен: первый supervisor завершился до установки и
instrumentation, не останавливая чужой пакет. Создан отдельный `.uitest.f79`;
оба APK успешно установились, начат только
`WebLiveUiTest#navigatesWithTheDeviceInputMode`, mode=phone.
Во время `am instrument` ADB потерял устройство. Supervisor `run-tdnd8w0s`:
exit255, 84.849s, `live_descendants=[]`, исходные
`cleanup_errors=["1","124","124"]`; JUnit-результата нет. Нельзя считать ни
контракт PASS, ни саму потерю связи доказанно внешней причиной. Число фактически
начавшихся шагов неизвестно. Остальные device-методы и cold resume не запускались.

После возвращения ADB выполнена только отдельная очистка: остановлены и удалены
две созданные `.uitest.f79` установки, их процессов нет, errors=[]; reverse8765
к этому моменту отсутствовал. Занятый `.uitest` и пользовательский release не
останавливались и не очищались. Собственные media supervisors завершены,
`cleanup_errors=[]`, `live_descendants=[]`; первичные cleanup errors сохранены
отдельно и не переименованы в PASS. После тайм-аутов повторных device-прогонов нет.

Следующее назначение должно заново собрать нужный профиль, получить устойчивый
доступ к явно выбранному телефону и исполнить методы адресно под runner. Наличие
собранного APK и host DOM PASS не закрывает F76 или Android Go/No-Go.

## Проверки и evidence

Итоговые команды, все исходные exit codes (включая первые неуспехи), уборка и
source/APK hashes публикуются в [implementation/checks.json](evidence/FERVOTV-79/implementation/checks.json),
[supervisors.json](evidence/FERVOTV-79/implementation/supervisors.json) и
[source-apk-manifest.json](evidence/FERVOTV-79/implementation/source-apk-manifest.json).
Сырые `ps -A`, serial и журналы runner остаются локально в `.gradle/fervotv79/`.

| Проверка | Подтверждённая граница |
|---|---|
| Headless player-controls DOM mobile/TV | 2 адресных теста PASS; реальный общий сайт с контролируемым MessageChannel backend, не Android decoder/input evidence |
| Headless numeric live tuning | 1 адресный тест PASS: уникальный загруженный номер выбирается, неоднозначный номер разных providers не выбирается |
| UiTestPackageTest.acceptsOnlyUiTestPackage | 1 JUnit PASS: разрешены только базовый/f79 test IDs, release/debug/посторонние suffix отклоняются |
| Scoped runner profile/install boundary | 2 Python tests PASS: профиль только для device; APK другого applicationId отклоняется **до** install/force-stop |
| check_profile.py | 76 assert-проверок PASS; прежние пять снимков F74 — PASS/errors=[], новый device upgrade из этого не следует |
| Kotlin / APK cold harness | assembleUiTest + assembleUiTestAndroidTest PASS; `.upgrade74` не устанавливался и cold device-фазы не исполнялись |
| Device F79 | Первая базовая попытка остановлена до instrumentation; отдельная f79-попытка потеряла transport без JUnit-результата. Никаких новых device PASS |
| Cleanup после возвращения ADB | [device-cleanup.json](evidence/FERVOTV-79/implementation/device-cleanup.json): собственные f79-пакеты удалены, их процессов нет/errors=[]; это не подтверждение всех шагов теста |
| Compose inventory | [android-ui-inventory.json](evidence/FERVOTV-79/implementation/android-ui-inventory.json): Compose и flags намеренно сохранены; 34 main-файла/1454 import lines в app-tv. Zero-Compose не заявлен |

Первый compile instrumentation завершился exit1 из-за suspend-вызова вне
корутины; вызов исправлен, следующие сборки прошли. Первая offline release-сборка
завершилась на отсутствующих cached AAR/JAR для release lint model; версии
зависимостей не менялись. Эти исходные отказы сохраняются в supervisors.json.
Синтаксис затронутых JS/Python и `git diff --check` проверены. Итог release/debug
и dependencyInsight указан отдельно в итоговом checks.json; полный suite не выполнялся.

Финальная online-команда `run-ekg_7mzv` получила недостающие pinned artifacts без
изменения версий, завершила `:app-tv:assembleDebug` и `:app-tv:assembleRelease`,
но затем остановилась по общему deadline720 на обновлении uiTest-профиля:
**exit124 / 720.942s**, `cleanup_errors=[]`, `live_descendants=[]`.
Общий прогон **не зелёный**. Окончательная UI-пара и `dependencyInsight` остались
незавершёнными; после тайм-аута новых нагрузок не запускалось. Арбитру переданы
два отдельных ограниченных назначения. Compose inventory подтверждает сохранённые
импорты/flags, но не заменяет невыполненный dependencyInsight.

Последние debug/release APK и сохранённые ранее f79/cold пары перечислены с
**фактическим** applicationId и asset hashes в manifest. Старые пары не следует
считать окончательными APK финального web-ui: после них добавлены отказ от
неоднозначного номера и уточнения доступности. Перед device нужно собрать
нужный профиль заново. Runner теперь откажется от чужого applicationId до install.
Release подписан тестовым ключом, на телефон не устанавливался.

## Воспроизведение

Все команды выполняются в фоне; host/browser — headless, один Gradle/host
supervisor и один device method за раз, с правилами docs/TESTING.md.
JDK17/SDK35 и writable Gradle cache задаются окружением; ключ тестовый.

```sh
export JAVA_HOME=/home/divarion_d/.local/share/jdk-17
export ANDROID_HOME=/home/divarion_d/Android/Sdk
export GRADLE_USER_HOME="$PWD/.gradle/user-home"
export FERVO_TEST_KEYSTORE=/home/divarion_d/.android/debug.keystore
python3 tools/run-scoped-check.py --kind build --deadline 720 --filter 'F79 WebView' -- \
  ./gradlew --no-daemon --no-watch-fs --max-workers=1 -Dorg.gradle.native=false \
  -Duser.home="$PWD/.gradle/test-home" -Pkotlin.compiler.execution.strategy=in-process \
  --console=plain --offline -I tools/web-ui-acceptance/profile.gradle \
  :app-tv:assembleDebug :app-tv:assembleUiTest :app-tv:assembleUiTestAndroidTest
# Device: explicit serial, existing synthetic media server on loopback:8765.
ANDROID_SERIAL="$FERVO_TEST_SERIAL" ADB="$ANDROID_HOME/platform-tools/adb" \
  python3 tools/run-scoped-check.py --kind device --deadline 300 \
  --filter app.iptvplayer.WebLiveUiTest#navigatesWithTheDeviceInputMode --mode phone --reverse 8765 --profile f79
```

Acceptance profile подписывает release тестовым ключом **только для локальной сборки**;
он не включает WebView в release по умолчанию, его APK нельзя ставить вместо
owner-signed release. Cold resume использует `tools/web-ui-upgrade/profile.gradle`
с `UPGRADE_KEYSTORE` и `-PupgradeWeb=true`; обычную пару `.uitest` нужно скопировать
до смены профиля: Gradle переиспользует те же пути выходных APK.

## Граница приёмки

MPT-001/002/009/011/014, LIVE-013/015, VOD-010/011, HOME-002/013 и QA-UI-001
сохраняют прежние ID и частичные статусы. Этот документ синхронизирует реализацию
и проверки через QA-приложения; весь набор UI-тестов и общая фаза не приняты.
Окончательное удаление Compose требует технической приёмки API21–22 и
согласованного Android Go/No-Go по выпуску/наблюдению и открытым perf-критериям.
LG/Samsung и аппаратный TV не являются самостоятельным блокером согласованной
функциональной phone-приёмки. Полный suite, магазины и все платформы не прогоняются.

Артефакт после тайм-аута: стандартный uiTest APK неполон и отвергается aapt;
рядом сохранился instrumentation APK старого cold-профиля. Это не готовая пара
для device. Полные прошлые пары сохранены отдельно с hashes; перед приёмкой
нужна отдельная сборка актуального f79-профиля.
