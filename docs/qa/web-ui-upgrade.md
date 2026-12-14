> FERVOTV-79: the Compose → Web → Compose harness below is historical (`8223097`).
> Its Compose instrumentation is removed from the WebView-only branch. Current status:
> [Android transition](web-ui-android-acceptance.md). The profile checker and cold-resume WebView scenario remain available.

# FERVOTV-74 — обновление профиля и возврат из полного сайта в Compose

## Граница проверки

Требование **MPT-001** (`docs/spec/34-multiplatform.md`): обновление без clear-data
сохраняет источники, ключи, избранное, настройки и историю/позиции. Связанные
функциональные требования: LIVE-013/015 (порядок), VOD-010/011 (позиции/избранное),
HOME-002/013 (продолжение/история). «Профиль» здесь означает синтетические данные
одной установки; пользовательские профили P5 этим сценарием не реализуются.

Инструмент и сценарий находятся в `tools/web-ui-upgrade/`. Статус этого
синтетического phone-сценария: **закрыто**, живой прогон 13.12.2026 — PASS.
**MPT-001 в целом: частично**; открытый остаток указан ниже.

Проверяется пара APK **одной ревизии** с Room schema 13 / versionName 1.0.3;
тестовый init-script задаёт versionCode **6 → 7** для настоящего обновления:
первый запускает Compose, второй — весь текущий `web-ui/` и настоящие Android API.
APK заменяется через `adb install -r -t`, без uninstall/clear-data между фазами.
Одинаковые applicationId, SHA-256 сертификата, UID, dataDir и путь/версия БД
проверяются по установленному приложению в каждой фазе. Новый файл-маркер
подтверждает сохранность private files при установке.

Пакет `io.github.divarion_d.fervotv.uitest.upgrade74` отделён от release, debug и
прежнего `.uitest`. Runner откажется работать с уже установленным пакетом и с APK
другого applicationId. Общая device-блокировка совпадает с `run-scoped-check.py`.
После сценария удаляются только два созданных им пакета `.upgrade74` и `.upgrade74.test`.

## Единственный сценарий

1. `seedCompose`: свежая установка Compose APK. Два источника M3U, три канала,
   фильм, сериал и одна серия без настоящих адресов/учётных данных. Сохранены:
   канал A и фильм в избранном; порядок B → A внутри категории;
   громкость 65%; фильм на 30 s, серия на 15 s из 120 s. Предпросмотр,
   автоматическое обновление и логотипы выключены. Настоящий MainActivity
   показывает канал B. Снимок `before.json`.
2. Установка Web APK поверх. `upgraded.json` снимается **до** открытия сайта:
   требуется полное совпадение проверяемых данных с `before.json`.
3. `editWebAndReturn`: обычный launcher открывает настоящий DesignActivity и
   весь сайт с `FervoData.connected`. Через его существующий `FervoData.api.call`
   (настоящий MessagePort, без мока) меняются название/метка первого источника,
   избранное A → B, позиции фильма 55 s и серии 25 s. Громкость 40% выбирается
   DOM-кнопками настроек. Снимок `web-edited.json`.
4. Через `settings-home` тест возвращается к карточкам настроек и ждёт окончания
   асинхронного `history.back()`, затем открывает About. DOM-кнопка
   `settings-classic` запускает существующий
   `settings.action {action: classic}`. Ожидается **MainActivity** с `compose=true`,
   видимый канал B и новый Repository, читающий все новые значения.
   Снимок `compose.json`. Это переход в прежний клиент внутри Web APK.
5. Процесс останавливается; отдельный instrumentation-запуск открывает launcher
   с `compose=true`. Проверяются видимый Compose и новое чтение данных с диска,
   снимок `restarted.json`. Обычный launcher Web APK без этого extra по-прежнему
   выбирает сайт: переключение не объявляется постоянной настройкой.

`check_profile.py` сравнивает десять разделов, включая неизменённый второй
источник, ID/адреса источников, каталоги, эпизоды, VOD-избранное, порядок и
остальные preferences. Ожидаемые изменения выводятся из **исходного** снимка,
а не из результата сайта. Потеря данных или старые значения после возврата — FAIL.
`watchedAt` и весь бинарный файл БД не сравниваются: запись новой позиции штатно
меняет время истории, Room/WAL не обязаны быть побайтово одинаковыми.

## Воспроизведение

Только проверки из TASK.md: этот checker и этот один сценарий. Команды выполнять
в фоне с перенаправлением логов; окна на ПК не открываются. JDK/SDK ниже — пути
данного хоста; Gradle cache заранее полностью копируется в writable каталог.

```sh
export JAVA_HOME=/home/divarion_d/.local/share/jdk-17
export ANDROID_HOME=/home/divarion_d/Android/Sdk
export GRADLE_USER_HOME="$PWD/.gradle/user-home"
export UPGRADE_KEYSTORE=/home/divarion_d/.android/debug.keystore
mkdir -p .gradle/upgrade74 .gradle/runtime-home

python3 tools/web-ui-upgrade/check_profile.py --self-test

# Для обеих сборок: тот же init-script/ключ, меняется только upgradeWeb.
python3 tools/run-scoped-check.py --kind build --deadline 720 --filter ProfileUpgradeUiTest -- \
  ./gradlew --no-daemon --no-watch-fs --max-workers=1 -Dorg.gradle.native=false \
  -Duser.home="$PWD/.gradle/runtime-home" -Pkotlin.compiler.execution.strategy=in-process \
  --console=plain -I tools/web-ui-upgrade/profile.gradle -PupgradeWeb=false \
  :app-tv:assembleUiTest :app-tv:assembleUiTestAndroidTest
cp app-tv/build/outputs/apk/uiTest/app-tv-uiTest.apk .gradle/upgrade74/compose.apk
cp app-tv/build/outputs/apk/androidTest/uiTest/app-tv-uiTest-androidTest.apk .gradle/upgrade74/tests.apk

python3 tools/run-scoped-check.py --kind build --deadline 720 --filter ProfileUpgradeUiTest -- \
  ./gradlew --no-daemon --no-watch-fs --max-workers=1 -Dorg.gradle.native=false \
  -Duser.home="$PWD/.gradle/runtime-home" -Pkotlin.compiler.execution.strategy=in-process \
  --console=plain -I tools/web-ui-upgrade/profile.gradle -PupgradeWeb=true :app-tv:assembleUiTest
cp app-tv/build/outputs/apk/uiTest/app-tv-uiTest.apk .gradle/upgrade74/web.apk

# output должен быть новым каталогом. Один выбранный телефон, три фазы одной установки.
timeout --signal=TERM --kill-after=15s 240s python3 tools/web-ui-upgrade/run_profile.py \
  --adb "$ANDROID_HOME/platform-tools/adb" --aapt "$ANDROID_HOME/build-tools/35.0.0/aapt" \
  --serial 083572527Q002382 --compose-apk .gradle/upgrade74/compose.apk \
  --web-apk .gradle/upgrade74/web.apk --test-apk .gradle/upgrade74/tests.apk \
  --output .gradle/upgrade74/phone-result
python3 tools/web-ui-upgrade/check_profile.py .gradle/upgrade74/phone-result
```

## Результат и открытый остаток

**PASS — один сценарий, три instrumentation-фазы, пять снимков.** Устройство:
физический **TECNO CH6i, Android 13 / API 33**, phone (`realMode=1`,
`leanback=false`). Это не forced-TV и не аппаратная TV-приёмка.

| Проверка | Фактический результат | Evidence |
| --- | --- | --- |
| Checker: 68 assert-проверок, включая потерю разделов, смену идентичности/версии и старые правки | PASS | [checker-self-test.json](../../tools/web-ui-upgrade/evidence/2026-12-13/checker-self-test.json) |
| Compose APK + test APK, компиляция Kotlin/Gradle | exit 0, 305.752 s | [compose-build.json](../../tools/web-ui-upgrade/evidence/2026-12-13/compose-build.json) |
| Web APK | exit 0, 166.168 s | [web-build.json](../../tools/web-ui-upgrade/evidence/2026-12-13/web-build.json) |
| Финальный test APK после исправления навигации harness | exit 0, 79.859 s | [test-build.json](../../tools/web-ui-upgrade/evidence/2026-12-13/test-build.json) |
| `seedCompose` | 1 test / PASS, 3.377 s | [seedCompose.txt](../../tools/web-ui-upgrade/evidence/2026-12-13/seedCompose.txt) |
| `editWebAndReturn` | 1 test / PASS, 7.193 s; `web-edit-real-port`, `classic-main-activity` | [editWebAndReturn.txt](../../tools/web-ui-upgrade/evidence/2026-12-13/editWebAndReturn.txt) |
| `restartCompose` | 1 test / PASS, 3.019 s; `cold-compose-read` | [restartCompose.txt](../../tools/web-ui-upgrade/evidence/2026-12-13/restartCompose.txt) |
| `check_profile.py` на сохранённых снимках | PASS, `errors=[]` | [check.json](../../tools/web-ui-upgrade/evidence/2026-12-13/check.json) |
| Сценарий целиком и удаление двух временных пакетов | PASS, 30.021 s; оба uninstall — Success | [result.json](../../tools/web-ui-upgrade/evidence/2026-12-13/result.json) |

Снимки: [до](../../tools/web-ui-upgrade/evidence/2026-12-13/before.json),
[после установки](../../tools/web-ui-upgrade/evidence/2026-12-13/upgraded.json),
[после правок сайта](../../tools/web-ui-upgrade/evidence/2026-12-13/web-edited.json),
[Compose](../../tools/web-ui-upgrade/evidence/2026-12-13/compose.json),
[новый процесс](../../tools/web-ui-upgrade/evidence/2026-12-13/restarted.json).
Во всех фазах совпали UID **10430**, сертификат
`682cad6e71f2639b8beac89833f9170b36568ec1419b34166064c2279171a6bb`,
applicationId, dataDir, файл/версия БД. До/после установки данные равны полностью
в проверяемых разделах. После сайта и обоих входов в Compose одинаково прочитаны:
название/метка `After source` / `WEB`, избранный B вместо A, громкость 40%,
позиции фильма 55 s и серии 25 s. Второй источник, VOD-избранное, каталоги и
порядок B → A сохранены. Base revision — `67fd254cccd0cd6cdc9545d938bc7cea814d5900`;
SHA-256 APK и исходников harness записаны в `result.json`.

Два подготовительных запуска завершились FAIL при навигации самого harness:
карточка About искалась внутри detail-страницы, затем до завершения `history.back()`.
Итоговый PASS относится к исправленному harness с SHA-256
`577d5773f3ef696516271e9bc18c5a957413e7ea8bffdd8360138f893485b6a1`.
Данные предыдущих попыток и их логи оставлены локально в
`.gradle/upgrade74/phone-result/` и `.gradle/upgrade74/phone-final/`.

Общий `docs/spec/34-multiplatform.md` и `docs/spec/90-roadmap.md` принадлежат
финализатору эпики и здесь не меняются. Текущий документ синхронизирует evidence
и границы MPT-001 только в scope FERVOTV-74; фазу целиком задача не принимает.

Не проверяются: полный набор тестов, старые версии схем Room и реальный downgrade
APK, release applicationId/сертификат владельца, API21/старый WebView, аппаратные
TV/LG/Samsung, сетевой импорт и декодирование кадров. Публикация APK, смена
продуктового интерфейса и удаление экранов остаются решением владельца.

## FERVOTV-79: граница повторной проверки

13.12.2026 на `dbb1603` повторно исполнен `check_profile.py --self-test`:
68 assert-проверок PASS. Проверка сохранённого каталога
`tools/web-ui-upgrade/evidence/2026-12-13` также PASS, пять фаз, `errors=[]`.
[Команды и результат F79](evidence/FERVOTV-79/checks.json) относятся к прежним
снимкам; новая установка/обновление APK и новый device-сценарий не выполнялись.

Harness всё ещё требует Compose для `seedCompose`, `editWebAndReturn` и
`restartCompose`; он не доказывает upgrade до APK без Compose. После выполнения
[предварительных условий F79](web-ui-route-matrix.md#fervotv-79-условия-удаления-compose--не-подтверждены)
его нужно адаптировать к WebView-only: сохранить сравнение identity/данных,
проверить новые чтения после правок/перезапуска, заменить classic-return на новый
launcher и совместимый способ восстановления. Старые снимки оставить историей.
MPT-001 остаётся **частично**; удаление Compose и его upgrade ещё не проверены.

## FERVOTV-79: продолжение реализации, 14.12.2026

Добавлены WebColdResumeUiTest и run_cold_resume.py для того же свежего
изолированного `.uitest.upgrade74`: реальный VOD seek, Back/save, force-stop,
новый PID и проверка sourceId/избранного/громкости/позиции до продолжения.
Пять исторических снимков трёхфазной проверки сохранены; её Compose instrumentation удалена.
Новый checker холодного продолжения включён в `--self-test`: теперь 76 assert
PASS, старые снимки по-прежнему PASS. Это адресная проверка checker, не новый
Android device PASS.

14.12.2026 на TECNO CH6i/API33 выполнено изолированное обновление архивного
baseline до актуального WebView-only APK без clear-data: phone и phone-forced-TV
PASS. Два отдельных WebColdResumeUiTest-вызова подтвердили смену PID, сохранение
sourceId, favorite=true, volume=40, positionMs=25000 и продвижение после resume.
Это синтетический update с versionCode7/той же подписью; minimum API21–22,
расширенный SET и release Go/No-Go не приняты. Результаты — в существующем отчёте.
Единственный отчёт о потере ADB и последующей cleanup — Android acceptance ниже.
История и остаток — [Android acceptance](web-ui-android-acceptance.md),
[checks](evidence/FERVOTV-79/implementation/checks.json).
Пользовательский release не менялся. MPT-001 и общая фаза остаются **частично**.
