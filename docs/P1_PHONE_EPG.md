# FERVOTV-49 — телефон: телегид, привязки и сдвиги

Дата: 03.12.2026. Итог P1: **частично**. Этот отчёт относится только к назначенному
маршруту; закрытие карточки и мерж не означают приёмку всей фазы.

## Объём и фундамент

База: `574a2993ceb96af6f6a7f1e714a560d543574207` (общий фундамент W1,
включает F44 `2dd83923ab56ac3db0e529bc3d7e1a15ef6b825c`, F45 через merge `4069007`).
Изменён только `app-tv/src/androidTest/java/app/iptvplayer/EpgInteractionUiTest.kt`
и настоящий отчёт. Production-код, общий roadmap, реестр и документы соседей не изменяются:
их итог после объединения волн принадлежит финализатору эпики.

Синтетический HTTP XMLTV с двумя каналами и тремя передачами. Диалог привязки
и LiveScreen монтируются на настоящей MainActivity, но старт через боковое меню приложения,
настройки XMLTV и пользовательская кнопка refresh в этом harness не проверяются.
Импорт/повторный импорт и общий сдвиг +60 задаются fixture напрямую; ручной сдвиг
+15, выбор/отмена, логотип и сброс — через production-диалог.
LiveScreen использует существующий Repository.clock с фиксированным NOW;
системные часы устройства не меняются.

## Два назначенных метода

1. `manualBindingCancelLogoAndShiftSurviveRefresh`: отмена без записи → ручная
   привязка Bulletin → взять логотип → +15 → применить → приоритет над общим +60 →
   повторный XMLTV import → сохранность привязки/сдвига → эфир, Right в текущую
   передачу и Left на исходную строку → кнопка перехода к гиду → детали программы →
   Right/Back в сетке → День/Завтра/Сейчас → сброс привязки.
2. `shortEpgEmptyAndErrorKeepNoProgrammeAndRespectCooldown`: непустой контроль
   Short bulletin → пустой ответ → HTTP 503 → видимое «Нет программы» → отсутствие
   XMLTV binding → cooldown (ровно по одному запросу stream 42/43/44) → новый Repository
   повторяет 43 и передаёт вызывающему коду именно HTTP 503 (итого два запроса 43).
   Все исходные assertions сохранены. При FAIL сохраняются screenshot
   `files/epg-short-failure.png`, semantics/запросы/ответы `files/epg-short-failure.txt`
   внутри изолированного `.uitest`; запросы также входят в AssertionError.

Режим: phone forced-TV, программные клавиши, без аппаратного пульта.
В методе 1 выбор/применение/сброс диалога используют RequestFocus + D-pad Center;
переход эфир → гид, выбор дня и «Сейчас» — настоящие touch-события.
Right/Left в расписании, Right/Back в сетке — программные клавиши.
В методе 2 каналы выбираются программными D-pad Up/Down с проверкой фокуса.
Это смешанный ввод внутри forced-TV, а не отдельный прогон phone touch.

## Evidence и ограничения

**Device-приёмка: не проверено.** Оба назначенных метода: 0 выполнено, 0 PASS, 0 FAIL,
запуск заблокирован незавершённой сборкой новой пары APK. Прежний device FAIL
F45 `run-u_jgsp94` остаётся открытым, host red/green F44 его не закрывает.
Начальный build runner `run-k5jj_leo`: BLOCKED, exit 124 через 30.062 с ожидания
общего host-lock; Gradle не запущен, output.log пуст, `live_descendants=[]`,
`cleanup_errors=[]`. В это время F47 собирал общую пару APK. Это ожидание ресурса,
не таймаут компиляции/тестовой нагрузки; device-прогоны ещё не начинались.

После освобождения host-lock сборка `run-auc7yr7m` действительно стартовала:
**exit 124 / 540.800 с**, установленный агентом deadline 540 с. Приложение собрано,
`:app-tv:compileUiTestAndroidTestKotlin` завершён, ошибок Kotlin нет; runner прервал
упаковку AndroidTest на `mergeLibDexUiTestAndroidTest`. Полной новой пары APK нет.
Это **не PASS сборки**, не runtime-проверка assertions и не device evidence.
Выбранный лимит ниже максимальных 720 с из docs/TESTING.md; повтор после фактического
таймаута в этом назначении не выполнялся. Продолжение передано арбитру в локальный HUMAN.md.
`live_descendants=[]`, `cleanup_errors=[]`; оба runner завершены.

Команда фактической сборки (отдельно от устройства):

```sh
JAVA_HOME=/home/divarion_d/.local/share/jdk-17 \
ANDROID_HOME=/home/divarion_d/Android/Sdk \
GRADLE_USER_HOME="$PWD/.gradle/user-home" \
JAVA_TOOL_OPTIONS="-Duser.home=$PWD/.gradle/java-home" \
tools/run-scoped-check.sh --kind build --deadline 540 \
  --filter 'FERVOTV-49 uiTest APK pair' -- \
  ./gradlew --init-script .gradle/f49/signing.init.gradle \
  --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process \
  --console=plain :app-tv:assembleUiTest :app-tv:assembleUiTestAndroidTest
```

Локальный signing init-script использует копию штатного debug-keystore, без изменения
release. Из-за отказа exec_command создавать процессы финальная сборка запущена через
context-mode shell в фоне, с тем же штатным scoped runner, host-lock и контролем потомков.
SHA-256 проверенного компилятором EpgInteractionUiTest.kt: `2d152689e04a3954cdea49ef62ae4967d1d59d780fa7cca9f5d0cfcdf436be97`.
Локальные metadata/output.log скопированы в `.task-conveyor/task/F49-evidence/`;
эта папка целиком остаётся вне git. `git diff --check`: PASS.

Телефон **TECNO CH6i, Android 13 / API 33**, фактический тип — phone; это подтверждено
только read-only `getprop`, а не запуском приложения в forced-TV. Serial сохранён приватно
в `F49-evidence/device-private.json` и `handoff-private.json`. F47 передал очередь
F48 → F49 локальным F47-HANDOFF.md; оба предшественника закончили с build-блокерами
и без device runner. Здесь телефон также не занимался: пакеты не устанавливались,
instrumentation/HTTP fixture не запускались, reverse mappings и настройки не менялись.

После нового назначения и завершённой сборки требуются ровно две команды, последовательно,
с приватным serial из локального handoff:

```sh
ANDROID_SERIAL=<serial-из-приватного-handoff> ADB=/home/divarion_d/Android/Sdk/platform-tools/adb \
  tools/run-scoped-check.sh --kind device --deadline 300 \
  --filter 'app.iptvplayer.EpgInteractionUiTest#manualBindingCancelLogoAndShiftSurviveRefresh' --mode phone-forced-tv
ANDROID_SERIAL=<serial-из-приватного-handoff> ADB=/home/divarion_d/Android/Sdk/platform-tools/adb \
  tools/run-scoped-check.sh --kind device --deadline 300 \
  --filter 'app.iptvplayer.EpgInteractionUiTest#shortEpgEmptyAndErrorKeepNoProgrammeAndRespectCooldown' --mode phone-forced-tv
```

При FAIL short EPG до следующей установки собрать файлы из `.uitest/files`, сохранить
счётчики запросов из AssertionError и завершённый result.json/cleanup. После timeout/OOM
следующий метод не запускать. Никакой device PASS в этом отчёте не заявлен.

## Требования

Ни один статус не повышается: device-колонка ниже описывает назначенный, но **не выполненный**
маршрут. Прежние подтверждения принадлежат [F45](P1_EPG_HOST.md) и [F44](P1_LIVE_FOCUS.md).

| ID | Статус | Проверяемая часть / открытый остаток |
| --- | --- | --- |
| LIVE-007 | частично | Назначены Right в расписание и Left на тот же канал; меню будущей передачи, напоминания/запись и hardware остаются открытыми. |
| EPG-001 | частично | Малый XMLTV и повторный импорт fixture; CRUD/UA/расписание источника через настройки не входят в этот метод. |
| EPG-002 | частично | Назначен отдельный синтетический short EPG; реальный непустой провайдер остаётся за блокером эпики. |
| EPG-003 | частично | Только малая fixture; 300 МБ/50 тыс. каналов и прежний нагрузочный FAIL не закрываются (FERVOTV-32/21). |
| EPG-004 | частично | Назначены явная привязка, отмена, refresh и сброс; нормализация/все варианты ID и будущие профили не принимаются этим маршрутом. |
| EPG-005 | частично | Назначены ручной кандидат и логотип; массовое автосопоставление/возврат к review и 400 каналов за 5 с здесь не проверяются. |
| EPG-006 | частично | Назначены детали текущей передачи после refresh; все поверхности плеера и автоматическая смена передачи не проверяются. |
| EPG-007 | частично | Назначены +15 канала, приоритет над общим +60 и refresh; общий/источника через UI, ±14 часов и наследование остаются вне маршрута. |
| EPG-008 | частично | Назначены LiveScreen guide/детали; геометрия линии времени, видео, перекрытия и плавность на 1000 каналах не измеряются. |
| EPG-009 | частично | Назначены Right в передачи и Back к каналам; длинный OK, touch-прокрутка/меню и проход разрыва не проверяются. Поздние функции остаются в своих фазах. |
| EPG-010 | закрыто в согласованном объёме ранее | Адресная регрессия День/Завтра/Сейчас не выполнена; остальные прежние PASS не повторяются. |
| UI-010 | частично | Назначены контекстные подсказки входа/выхода из передач; полнота всех экранов и читаемость с TV-дистанции не принимаются. |

Пропущены полный suite, большой XMLTV, эмуляторы, physical TV, реальный Xtream без
разрешённого источника, нагрузочные/кадровые замеры и повторная сверка Projects.
