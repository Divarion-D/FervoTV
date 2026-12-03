# FERVOTV-49 — телефон: телегид, привязки и сдвиги

Дата: 03.12.2026. **Назначенные проверки закрыты: 2 device-метода PASS. Итог P1 — частично**:
реальный провайдер, нагрузка, аппаратный TV и остальные непроверенные критерии остаются открытыми.

## Фундамент и границы

База ветки — `574a2993ceb96af6f6a7f1e714a560d543574207`, общий фундамент W1,
с F44 `2dd83923ab56ac3db0e529bc3d7e1a15ef6b825c` и F45 через merge `4069007`.
Сборка и оба device-прогона выполнены на `aee23aad0fa9c72812bb0f4993e1d3004bb18c9b`.
После них меняется только настоящий отчёт. SHA-256 EpgInteractionUiTest.kt:
`2d152689e04a3954cdea49ef62ae4967d1d59d780fa7cca9f5d0cfcdf436be97`.
Production-код не изменён. Общий roadmap, реестр и спецификации соседей обновляет
финализатор эпики после объединения волн; подзадача синхронизирует ID и evidence здесь.

Устройство: **телефон TECNO CH6i, Android 13 / API 33**, приложение в **phone forced-TV**,
landscape. Режим проверяет BoundedDeviceRule. Программные D-pad/Back и touch внутри одного
метода не являются отдельной приёмкой phone touch или аппаратного TV/пульта.
Serial и подтверждение отсутствия процессов — локальный `F49-evidence/resume-device-private.json`.
Владелец явно сообщил о свободном телефоне и поручил продолжить после прежнего таймаута.

## Проверенный маршрут

Синтетический HTTP XMLTV: два канала, три передачи. Production-диалог EpgBindingDialog
и LiveScreen работают на настоящей MainActivity. Источник, начальный/повторный импорт XMLTV
и общий сдвиг +60 задаёт fixture напрямую. Экран настроек источника, кнопка refresh
и запуск из бокового меню приложения не проверены. Для LiveScreen используется существующий
Repository.clock с фиксированным NOW; системные часы и настройки Android не меняются.

`manualBindingCancelLogoAndShiftSurviveRefresh` — **PASS**:
отмена без записи → явная привязка Bulletin → взять логотип → +15 → применить →
приоритет над общим +60 → повторный импорт → сохранность сдвига/привязки →
Right в текущую передачу расписания → Left на ту же строку → переход к гиду →
название/описание текущей передачи → Right в передачи сетки → Back к каналам →
День/Завтра/Сейчас → сброс привязки и пустое расписание.
В диалоге выбор/применение/сброс — RequestFocus + программный D-pad Center.
Переход эфир → гид, выбор дня и «Сейчас» — touch-события; Right/Left/Back — программные клавиши.

`shortEpgEmptyAndErrorKeepNoProgrammeAndRespectCooldown` — **PASS**:
непустой контроль Short bulletin → пустой ответ → HTTP 503 → видимое «Нет программы» →
отсутствие XMLTV binding/расписания → cooldown: по одному запросу stream 42/43/44 →
новый Repository повторяет 43 и передаёт вызывающему коду именно HTTP 503
(итого два запроса 43). Каналы выбираются D-pad Up/Down с проверкой фокуса.
Все исходные assertions сохранены. При FAIL тест сохраняет screenshot, semantics и запросы;
в этом прогоне ветка FAIL не выполнялась.

Адресный device PASS на общем W1 подтверждает устранение наблюдавшегося синтетического
forced-TV сбоя F45 `run-u_jgsp94`: достигнуты и видимость «Нет программы», и финальный cooldown.
Исторический FAIL сохранён в [F45](P1_EPG_HOST.md); причина всех его деталей здесь не устанавливается.
Реальный непустой Xtream остаётся открытым. [F44 host evidence](P1_LIVE_FOCUS.md) сам по себе
не использовался как основание device PASS.

## Команды и evidence

Сборка APK — отдельная операция, общий host-lock, deadline 720 с:

```sh
JAVA_HOME=/home/divarion_d/.local/share/jdk-17 \
ANDROID_HOME=/home/divarion_d/Android/Sdk \
GRADLE_USER_HOME="$PWD/.gradle/user-home" \
JAVA_TOOL_OPTIONS="-Duser.home=$PWD/.gradle/java-home" \
tools/run-scoped-check.sh --kind build --deadline 720 \
  --filter 'FERVOTV-49 resumed uiTest APK pair' -- \
  ./gradlew --init-script .gradle/f49/signing.init.gradle \
  --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process \
  --console=plain :app-tv:assembleUiTest :app-tv:assembleUiTestAndroidTest
```

Локальный signing init-script использует копию штатного debug-keystore; release не меняется.
SHA-256 APK:

- app-tv-uiTest.apk: `8044bba955c08652239b217504751b08d5615b7ce9a5ebe90944200fcac9c975`.
- app-tv-uiTest-androidTest.apk: `5255fdb58324726158aa7024ee8756a733412211396e8c551c92eb9e0cc32252`.

Каждый метод запускался отдельно на этой паре, один раз / 300 с, с явным serial и serial-lock:

```sh
ANDROID_SERIAL=<serial-из-приватного-handoff> ADB=/home/divarion_d/Android/Sdk/platform-tools/adb \
  tools/run-scoped-check.sh --kind device --deadline 300 \
  --filter 'app.iptvplayer.EpgInteractionUiTest#manualBindingCancelLogoAndShiftSurviveRefresh' --mode phone-forced-tv
ANDROID_SERIAL=<serial-из-приватного-handoff> ADB=/home/divarion_d/Android/Sdk/platform-tools/adb \
  tools/run-scoped-check.sh --kind device --deadline 300 \
  --filter 'app.iptvplayer.EpgInteractionUiTest#shortEpgEmptyAndErrorKeepNoProgrammeAndRespectCooldown' --mode phone-forced-tv
```

| Runner | Проверка | Exit / время | Результат |
| --- | --- | --- | --- |
| run-6vy2v_v4 | Отдельная сборка пары APK | 0 / 56.531 с | BUILD SUCCESSFUL, 86 задач, 76 up-to-date |
| run-tl6kqabu | manualBindingCancelLogoAndShiftSurviveRefresh | 0 / 23.040 с | OK (1 test), 0 failures / errors / skipped |
| run-n8f0_wxh | shortEpgEmptyAndErrorKeepNoProgrammeAndRespectCooldown | 0 / 12.336 с | OK (1 test), 0 failures / errors / skipped |

Metadata/result.json, output.log и instrumentation command-log каждого прогона скопированы
в `.task-conveyor/task/F49-evidence/<runner>/`; хеши — `resume-hashes.json` там же.
Вся папка `.task-conveyor` остаётся локальной и в git не включается.
У всех трёх runner `live_descendants=[]`, `cleanup_errors=[]`. После последнего метода
`pidof` обоих изолированных пакетов `.uitest` / `.uitest.test` вернул пустой вывод / exit 1.
Тест закрывает локальный HTTP server и join worker, освобождает player/Activity;
BoundedDeviceRule восстанавливает preferences/override и очищает только fixture-таблицы.
Reverse mappings не создавались; release/debug пользователя не очищались.
`git diff --check`: PASS. Другие проверки не запускались.

Предыдущий ход: `run-k5jj_leo` — exit 124 / 30.062 с ожидания host-lock, Gradle не запускался;
`run-auc7yr7m` — exit 124 / 540.800 с при упаковке AndroidTest, оба cleanup чистые,
device-методы тогда не запускались. История сохранена локально; успешное продолжение выше
выполнено по новому прямому поручению владельца. Текущего build/device-блокера нет.

## Требования и остаток

| ID | Статус | Подтверждено / открытый остаток |
| --- | --- | --- |
| LIVE-007 | частично | Right в текущую передачу и Left на ту же строку PASS; меню будущей передачи, напоминания/запись и hardware не проверялись. |
| EPG-001 | частично | Малый XMLTV и повторный импорт fixture PASS; CRUD/UA/расписание источника через настройки не проверялись. |
| EPG-002 | частично | Синтетический short EPG, видимость пустого/error, base64 и cooldown PASS; реальный непустой провайдер открыт. |
| EPG-003 | частично | Малая fixture PASS; 300 МБ/50 тыс. каналов и прежний нагрузочный FAIL остаются за FERVOTV-32/21. |
| EPG-004 | частично | Явная привязка, отмена, refresh и сброс PASS; все варианты нормализации/ID и будущие профили не принимаются этим маршрутом. |
| EPG-005 | частично | Ручной кандидат и логотип PASS; массовый подбор, возврат к review и 400 каналов / 5 с здесь не проверялись. |
| EPG-006 | частично | Детали текущей передачи после refresh и short EPG PASS; все поверхности плеера и автоматическая смена передачи не проверялись. |
| EPG-007 | частично | +15 канала, приоритет над общим +60, сохранность после refresh PASS; общий/источника через UI, ±14 часов и наследование открыты. |
| EPG-008 | частично | LiveScreen guide/детали PASS; геометрия линии времени, видео, перекрытия и плавность на 1000 каналах не измерялись. |
| EPG-009 | частично | Right в передачи и Back к каналам PASS; длинный OK, touch-прокрутка/меню и проход разрыва не проверялись. Поздние функции остаются в своих фазах. |
| EPG-010 | закрыто в согласованном объёме ранее | Адресная регрессия День/Завтра/Сейчас PASS; остальные прежние PASS не повторялись. |
| UI-010 | частично | Подсказки входа/выхода из передач PASS; все экраны и читаемость с TV-дистанции не принимаются. |

Пропущены согласно TASK: полный EPG suite, большой XMLTV, эмуляторы, physical TV,
реальный Xtream без разрешённого источника, нагрузочные/кадровые замеры и повторная сверка Projects.
