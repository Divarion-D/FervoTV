<p align="center">
  <img src="docs/images/logo.png" width="400" alt="Fervo TV">
</p>

<h1 align="center">Fervo TV</h1>

<p align="center">
  IPTV-плеер для Android TV, Google TV, телефонов и планшетов.<br>
  Ваши M3U-плейлисты и Xtream Codes — с пультом или сенсорным управлением.
</p>

<p align="center">
  <a href="https://github.com/Divarion-D/FervoTV/releases/latest"><img src="https://img.shields.io/github/v/release/Divarion-D/FervoTV?style=flat-square&amp;label=release" alt="Последний релиз"></a>
  <a href="https://github.com/Divarion-D/FervoTV/actions/workflows/ci.yml"><img src="https://img.shields.io/github/actions/workflow/status/Divarion-D/FervoTV/ci.yml?style=flat-square&amp;label=CI" alt="Статус CI"></a>
  <a href="https://github.com/Divarion-D/FervoTV/releases"><img src="https://img.shields.io/github/downloads/Divarion-D/FervoTV/total?style=flat-square&amp;label=downloads" alt="Загрузки релизов"></a>
</p>

<p align="center">
  <a href="#платформы"><img src="https://img.shields.io/badge/Android-5.0%2B-3DDC84?style=flat-square&amp;logo=android&amp;logoColor=white" alt="Android 5.0 и выше"></a>
  <a href="docs/MULTIPLATFORM_TIZEN.md"><img src="https://img.shields.io/badge/Samsung%20Tizen-%D0%BF%D0%BB%D0%B0%D0%BD%D0%B8%D1%80%D1%83%D0%B5%D1%82%D1%81%D1%8F-1428A0?style=flat-square" alt="Samsung Tizen — планируется"></a>
  <a href="docs/MULTIPLATFORM_WEBOS.md"><img src="https://img.shields.io/badge/LG%20webOS-%D0%BF%D0%BB%D0%B0%D0%BD%D0%B8%D1%80%D1%83%D0%B5%D1%82%D1%81%D1%8F-A50034?style=flat-square" alt="LG webOS — планируется"></a>
</p>

<p align="center">
  <a href="https://github.com/Divarion-D/FervoTV/releases/latest"><strong>Скачать APK</strong></a>
  · <a href="#что-умеет">Возможности</a>
  · <a href="#скриншоты">Скриншоты</a>
  · <a href="#установка">Установка</a>
  · <a href="#сборка">Сборка</a>
  · <a href="docs/spec/90-roadmap.md">Roadmap</a>
</p>

<p align="center">
  <img src="docs/images/wide-guide.jpg" width="800" alt="Телегид Fervo TV на большом экране">
</p>

Fervo TV воспроизводит источники пользователя. Приложение не предоставляет каналы, подписки или IPTV-аккаунты.

## Платформы

| Платформа | Статус | Дистрибутив |
|---|---|---|
| Android, Android TV и Google TV | Доступно для Android 5.0+ | Один универсальный [APK](https://github.com/Divarion-D/FervoTV/releases/latest) для телефонов, планшетов и TV |
| Samsung Tizen | Планируется | WGT пока не выпускается; [исследование совместимости](docs/MULTIPLATFORM_TIZEN.md) |
| LG webOS | Планируется | IPK пока не выпускается; [исследование совместимости](docs/MULTIPLATFORM_WEBOS.md) |

Поддерживаемые поколения LG и Samsung будут определены после проверки на устройствах.
План перехода описан в [мультиплатформенном аудите](docs/MULTIPLATFORM_AUDIT.md).

## Установка

1. Скачайте APK из [последнего релиза](https://github.com/Divarion-D/FervoTV/releases/latest).
2. Откройте файл на Android-устройстве и при необходимости разрешите установку из этого источника.
3. Запустите Fervo TV. Выберите **M3U / M3U8** — ссылку или локальный файл — либо **Xtream Codes** — сервер, логин и пароль.
4. Нажмите «Загрузить». Для XMLTV можно использовать адрес телегида из плейлиста.

На Android TV APK можно перенести на устройство и открыть файловым менеджером.
Установка из исходников и по ADB описана ниже.

<details>
<summary>Установка через ADB</summary>

Включите режим разработчика и отладку на устройстве. На Android TV с отладкой по сети используйте
команду adb connect с IP-адресом приставки и портом отладки; на телефоне — USB.
Если собираете приложение из исходников, выполните:

```bash
make install run
```

При обычном обновлении подписанного APK данные сохраняются. Debug устанавливается отдельно от release.

</details>

## Что умеет

| Возможность | Описание |
|---|---|
| Источники | M3U/M3U8 по ссылке или из файла, аккаунты Xtream Codes |
| Прямой эфир | Список или плитки каналов, логотипы, текущая передача, переключение цифрами и возврат к предыдущему каналу |
| Предпросмотр | Видео рядом со списком; переход во весь экран без перезапуска потока |
| Телегид | XMLTV, автоматическое сопоставление каналов, сетка программы, выбор дня и поиск передач |
| Видеотека | Фильмы и сериалы, история и продолжение просмотра |
| Порядок каналов | Избранное, скрытие, переименование, сортировка и пользовательские подборки |
| Плеер | HLS, MPEG-TS, MP4, MKV и DASH; дорожки, субтитры, масштаб, скорость, режим «только звук» и таймер сна |
| Навигация | Пульт на TV, жесты на телефоне, список каналов и недавние поверх видео |
| Настройки | Перенос источника, телегида, избранного и правок через файл настроек |
| Интерфейс | Адаптивная раскладка, русский и английский языки |

Каталог сохраняется локально и доступен без повторной загрузки; просмотр потоков требует соединения с провайдером.
При отсутствии логотипа приложение ищет его в базе [iptv-org](https://github.com/iptv-org/api)
и подбирает подложку под его цвета. Настройки каналов сохраняются при обновлении плейлиста.

Поддержка конкретных кодеков зависит от устройства и потока; для дополнительного аудиодекодирования
в сборку включён FFmpeg audio renderer. Наличие функции в коде и её аппаратная приёмка отмечены отдельно в
[спецификации](docs/spec/00-overview.md).

## Скриншоты

<p align="center">
  <img src="docs/images/phone-live.jpg" width="240" alt="Список каналов и предпросмотр на телефоне">
  &nbsp;
  <img src="docs/images/phone-guide.jpg" width="240" alt="Телегид на телефоне">
</p>

<p align="center">
  <img src="docs/images/wide-panel.jpg" width="800" alt="Список каналов поверх полноэкранного видео">
</p>

## Управление

В полноэкранном режиме:

| Что сделать | Пульт / клавиатура | Сенсор |
|---|---|---|
| Следующий / предыдущий канал | ▲ ▼, CH+ CH−, PageUp PageDown, ⏭ ⏮ | свайп вверх / вниз |
| Канал по номеру | цифры, затем OK или подождать 2 с | — |
| Вернуться к предыдущему каналу | Last / Recall | — |
| Список каналов поверх видео | ◀ | свайп от левого края |
| Недавние каналы | ▶ | свайп от правого края |
| Информация о канале | OK, Menu, Info, Guide | тап |
| Пауза | Play/Pause, пробел | — |
| Назад к списку | Back | жест «назад» |

Каналы переключаются по кругу внутри текущего списка. Чтобы выйти из приложения, нажмите «Назад» на главном экране два раза.

## Что дальше

Разработка и приёмка функций ведутся по фазам P0–P6. Актуальный статус и открытые проверки —
в [roadmap](docs/spec/90-roadmap.md); план мультиплатформенности дополняет эти фазы.

<details>
<summary>Фазы и границы приёмки</summary>

| Фаза | Что появится |
|---|---|
| 🟡 P0 | Фундамент реализован; импорт 100 000 каналов проверен на телефоне, полная приёмка продолжается |
| 🟡 P1 | Эфир и малый XMLTV проверены на телефоне; большой EPG, часть UI и TV-прогон ещё не приняты |
| 🟡 P2 | Фильмы и сериалы, главная с «продолжить просмотр», общий поиск, история; полная приёмка функций не завершена |
| 🟡 P3 | Плеер: основные контейнеры, дорожки, субтитры, картинка в картинке, DRM-метаданные; альтернативные движки и расширенная обработка звука ещё в работе |
| P4 | Несколько источников, архив передач, напоминания |
| P5 | Профили и PIN, резервные копии, запись, загрузки, несколько каналов на одном экране |
| P6 | Описания и постеры, спорт, темы оформления, настройка с телефона по QR-коду, обновления |

Подробно — в [спецификации](docs/spec/00-overview.md) и [плане по фазам](docs/spec/90-roadmap.md).
У каждой функции там есть строка «Статус»: ✅ есть · 🟡 частично · ⬜ нет.
Задачи и результаты проверки устройств — на [доске GitHub Projects](https://github.com/users/Divarion-D/projects/5).
Готовность функции отделена от очереди работ: 🟡 не означает «активно делается».
Одновременно в работе одна задача; текущая и следующая указаны в roadmap.


</details>

## Сборка

<details>
<summary>Окружение, команды сборки, тесты и выпуск</summary>

Нужны JDK 17 и Android SDK (platform 35, build-tools 35). Gradle ставить не надо — в проекте есть wrapper.
Удобнее всего через `make` (без аргументов покажет все цели):

```bash
make check        # то же, что CI на каждый коммит: тесты + lint + debug-сборка
make test         # unit-тесты и debug UI-регрессии; make test-fast — только ядро
make test-ui-host   # быстрые Compose/Robolectric UI-тесты без устройства
make test-ui-build  # собрать изолированное .uitest-приложение и его tests APK
make test-ui-device ANDROID_SERIAL=SERIAL DEVICE_MODE=phone TEST_FILTER=app.iptvplayer.NavigationUiTest#navigatesWithTheDeviceInputMode
make release      # один подписанный универсальный APK для TV, телефона и планшета → dist/
make install run  # собрать release, поставить по adb и запустить (данные сохраняются)
make install-debug run-debug  # debug — отдельным приложением «Fervo TV debug» рядом с release
make dist         # подписанные dist/FervoTV-<версия>.apk и .aab + проверка подписи
make ci-release   # как release.yml: тесты и lint release, затем dist
make media-fixtures  # постоянный локальный набор поддерживаемых медиформатов
make media-serve     # запустить медиастенд по HTTP с Range/206 на порту 8765
make test-media-fixtures  # проверить генерацию, форматы и HTTP-поведение стенда
```

Host UI-регрессии в `app-tv/src/testDebug` запускаются через Compose/Robolectric без
подключённого устройства. Instrumentation-маршруты ставят отдельное приложение
`io.github.divarion_d.fervotv.uitest` с синтетическими данными и не трогают debug/release-данные.
Перед `test-ui-device` выполните `make test-ui-build`; замените `SERIAL` на serial выбранного
устройства из `make devices`. Каждый вызов запускает один метод `Class#method` из `TEST_FILTER`.
`DEVICE_MODE=phone` выбирает сенсорный сценарий на телефоне, `tv` — пульт на Android TV,
`phone-forced-tv` — TV-интерфейс и события пульта на телефоне; override восстанавливается после теста.
Автоматические phone/TV-прогоны описаны в `.github/workflows/ui-tests.yml`; аппаратный пульт
и реальную видеоповерхность всё равно нужно принимать на физическом TV.

### Медиастенд совместимости

Этот постоянный локальный стенд нужен для повторяемой проверки контейнеров, кодеков, потоковых
манифестов, дорожек и субтитров при изменениях плеера. [Генератор](tools/media-fixtures.py) использует
только стандартную библиотеку Python 3 и установленные `ffmpeg`/`ffprobe` (нужны кодеры `libx264`,
AAC, MPEG2/MP2 и `dca`), ничего не скачивает. По умолчанию он создаёт 12-секундный набор в
`build/media-fixtures` независимо от текущего каталога. Для длительных ручных проверок можно задать
другую продолжительность.

```bash
python3 tools/media-fixtures.py --help
python3 tools/media-fixtures.py build/media-fixtures-long \
  --duration 240 --base-url http://192.168.1.10:8765
```

При прямом запуске выходной каталог должен отсутствовать: существующие данные не перезаписываются.
`make media-fixtures` безопасно повторяем: полный существующий набор заново проверяется и используется без
изменений, а незнакомый или неполный каталог оставляется нетронутым с ошибкой. Сначала новые файлы
генерируются во временном каталоге и проверяются ffprobe, затем публикуется готовый набор.
`playlist.m3u` содержит локальные `file://` URI с кодированием пробелов. Для другого устройства
запустите сервер и укажите приложению `http://<IP компьютера>:8765/playlist-http.m3u`:

```bash
make media-serve
```

HTTP-плейлист строится по адресу запроса, поэтому IP компьютера заранее задавать не нужно.
Сервер поддерживает `Range/206`, правильные Content-Type для потоков без расширения и требует
заголовки из `#EXTVLCOPT` для записи `Test headers`. Если порт 8765 занят, можно выбрать другой:

```bash
make media-serve MEDIA_PORT=18765
```

В наборе: MP4 H.264/AAC, TS MPEG2/MP2 и H.264/AAC, MKV/DTS, конечные HLS и DASH,
MP4/HLS/DASH без расширения, SRT/WebVTT, MP4 с ru/en AAC (тоны 880/440 Гц) и встроенными TX3G,
два эпизода. M3U явно разделяет эфир, фильм и сериал; отдельная запись содержит тестовые `#EXTVLCOPT`.
Обёртка `tools/media-fixtures.sh` вызывает тот же генератор, поддерживает выходной путь и переменную
`MEDIA_BASE_URL`.

Файлы в `build/media-fixtures` намеренно короткие и конечные: они нужны для VOD, перемотки, конца
воспроизведения и проверки форматов. В HTTP-плейлисте записи типа `live` указывают на другие endpoints:
при открытии сервер запускает FFmpeg с бесконечными `testsrc2` и звуковым тоном. Прямые MP4/TS/MKV
живут до отключения клиента; HLS/DASH обновляют манифест и сегменты, а простаивающая сессия завершается
автоматически. Старые live-URL (`/test.ts` и аналогичные) перенаправляются на новые бесконечные потоки;
исходный короткий файл по HTTP доступен с префиксом `/static`. Фильмы и эпизоды остаются конечными по смыслу.

Генерация и сервер не доказывают наличие DTS-декодера или корректность субтитров/DRM в приложении;
автоматизация устройства в них не входит.

JDK и SDK по умолчанию ищутся в `~/.local/share/jdk-17` и `~/Android/Sdk`; другие пути задаются через
`JAVA_HOME` и `ANDROID_HOME`.

FFmpeg audio AAR уже входит в репозиторий и обычная сборка не компилирует native-код заново. Для его
воспроизводимой пересборки из точных upstream-тегов используйте `make ffmpeg-audio`; нужны NDK r26b и
Android SDK CMake 3.22.1 с Ninja. Состав кодеков, SHA-256 и лицензии описаны в
[`third_party/media3-ffmpeg`](third_party/media3-ffmpeg/README.md).

<details>
<summary>То же самое через Gradle</summary>

```bash
export JAVA_HOME=~/.local/share/jdk-17     # или системный JDK 17+
export ANDROID_HOME=~/Android/Sdk
echo "sdk.dir=$ANDROID_HOME" > local.properties   # один раз

./gradlew testDebugUnitTest lintDebug   # то же, что CI на каждый коммит
./gradlew :app-tv:assembleDebug         # app-tv/build/outputs/apk/debug/app-tv-debug.apk
./gradlew :app-tv:assembleRelease       # app-tv/build/outputs/apk/release/app-tv-release.apk (R8)
./gradlew :app-tv:bundleRelease         # app-tv/build/outputs/bundle/release/app-tv-release.aab — для Google Play
```

Без ключа подписи получится `app-tv-release-unsigned.apk`.
</details>

### Один APK и архитектуры

`make release` по умолчанию собирает только выпускаемый модуль `app-tv` и намеренно кладёт в `dist/` **один
универсальный APK** `FervoTV-<версия>.apk`. Это не неполная сборка: разбиение APK по ABI не включено.
Внутри этого APK есть нативные библиотеки для `arm64-v8a`, `armeabi-v7a`, `x86` и `x86_64`; поэтому он
подходит для 32- и 64-битных ARM-устройств, а также для x86-эмуляторов и устройств. Минимальная версия
Android — 5.0 (API 21). Для магазина используется `make bundle`, который создаёт один `.aab`.

**О скорости судите по release-сборке.** Debug-сборка Compose идёт без оптимизаций и в разы медленнее:
запуск занимает 1,4–1,9 с против 0,6–0,7 с, логотипы появляются через 1,5–2,3 с против 0,35–0,4 с.
Debug ставится отдельным приложением со своими данными, так что плейлист в нём придётся указать заново.

### Как устроен проект

- `core` — всё, что не интерфейс: модели, разбор M3U и XMLTV, Xtream, база данных, логотипы, плеер, команды ввода.
  Все значения по умолчанию собраны в одном файле — [`Defaults.kt`](core/src/main/java/app/iptvplayer/core/Defaults.kt).
- `app-tv` — приложение, которое выпускается: одно и то же для TV, телефонов и планшетов, раскладка подстраивается под экран.

Подробнее — в [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md), облик и компоненты — в
[дизайн-системе](docs/spec/33-design.md) и [макете](docs/design/mockup.html) (открыть в браузере).

<details>
<summary>Выпуск новой версии</summary>

1. В корневом `build.gradle.kts` увеличить `versionCode` на 1 и поменять `versionName` в формате `major.minor.patch` (например, `0.2.0`).
2. В `core/src/main/assets/CHANGELOG.md` добавить сверху раздел `## 0.2.0 — ДД.ММ.ГГГГ` со строками `- …`.
   Этот файл показывается в приложении («Что нового») и становится описанием релиза на GitHub.
3. Обновить строки «Статус» в [`docs/spec/`](docs/spec/), закоммитить, запушить и поставить тег:
   ```bash
   git tag v0.2.0 && git push origin v0.2.0
   ```
   GitHub Actions (`release.yml`) проверит, что тег совпадает с `versionName`, прогонит тесты и lint, соберёт
   подписанный `FervoTV-0.2.0.apk` и создаст GitHub Release. AAB для магазина собирается только вручную через
   `make bundle` и в GitHub Release не публикуется.

</details>

Полный пошаговый чеклист перед выпуском: [docs/PRE_RELEASE.md](docs/PRE_RELEASE.md).

<details>
<summary>Ключ подписи</summary>

- Ключ и пароли лежат в папке `signing/` проекта: `fervotv-release.jks` (alias `fervotv`) и `signing.properties`
  (`keystore`, `keystorePassword`, `keyAlias`, `keyPassword`). Папка в `.gitignore` и в репозиторий не попадает;
  на новой машине её нужно перенести вручную. Свойства Gradle `fervo.*` по-прежнему работают и имеют приоритет.
- На CI те же значения лежат в секретах репозитория: `FERVO_KEYSTORE_BASE64` (файл .jks в base64),
  `FERVO_KEYSTORE_PASSWORD`, `FERVO_KEY_ALIAS`, `FERVO_KEY_PASSWORD`.
- **Сделайте резервную копию ключа и паролей**, например в менеджере паролей. Без ключа обновление
  не встанет поверх установленного приложения — только удаление и установка заново.
- Отпечаток сертификата (SHA-256): `A6:5F:7A:24:25:FA:8F:9F:83:0C:4D:AE:CC:DD:6A:C7:DB:A7:39:C9:5B:19:7A:5F:20:35:B5:DB:62:EA:D0:A2`.

</details>


</details>

## Стек

| Что | Чем | Версия |
|---|---|---|
| Язык | Kotlin, корутины | 2.1 · 1.8 |
| Интерфейс | Jetpack Compose, Material 3 | BOM 2024.12 |
| Плеер | Media3 ExoPlayer (HLS, DASH), FFmpeg audio renderer | 1.5 |
| Картинки | Coil | 2.7 |
| Данные | Room (SQLite, полнотекстовый поиск FTS4), Paging | 2.6 · 3.3 |
| QR-коды | ZXing core | 3.5 |
| Сеть и JSON | средства платформы, без сторонних библиотек | — |
| Тесты | JUnit 4, Robolectric | 4.13 · 4.14 |
| Сборка | Gradle, Android Gradle Plugin, KSP | AGP 8.7 |
| Android | minSdk 21 (Android 5.0), targetSdk 35 | — |

Журнал изменений — [CHANGELOG.md](core/src/main/assets/CHANGELOG.md).


## Документация

| Раздел | Ссылка |
|---|---|
| Устройство проекта | [Архитектура](docs/ARCHITECTURE.md) |
| Функции и критерии приёмки | [Спецификация](docs/spec/00-overview.md) |
| Очередь разработки | [План по фазам](docs/spec/90-roadmap.md) |
| LG webOS и Samsung Tizen | [Аудит и план перехода](docs/MULTIPLATFORM_AUDIT.md) |
| Проверки и подготовка релиза | [Тестирование](docs/TESTING.md) · [Чеклист выпуска](docs/PRE_RELEASE.md) |
| Оформление приложения | [Дизайн-система](docs/spec/33-design.md) |

## Обратная связь

Сообщить об ошибке или предложить улучшение можно в [GitHub Issues](https://github.com/Divarion-D/FervoTV/issues).
Для ошибки укажите модель устройства, версию Android и Fervo TV, шаги воспроизведения.
Не прикладывайте логины, пароли или ссылки на плейлисты с токенами.
