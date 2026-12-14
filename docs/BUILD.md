# Сборка и установка

Команды ниже выполняются из корня чистого checkout. Зависимости устанавливаются отдельно;
пользовательские источники и ключ подписи не входят в git. Сборка не означает аппаратную приёмку.

## Браузер

Нужен Node.js 22+ и браузер с H.264/AAC. npm-зависимости для сервера не нужны:

```sh
node tools/web-ui-test/server.cjs
```

Откройте `http://127.0.0.1:8766/__test/reset?profile=empty&mode=mobile`.
Чистый профиль открывает «Главную». Плейлист добавляется через «Настройки → Источники»;
ошибка и «Повторить импорт» отображаются там же.
TV: тот же адрес с `mode=tv`; заполненный профиль: `profile=seeded`.
`PORT=18766 node tools/web-ui-test/server.cjs` меняет порт. Ctrl+C останавливает сервер.
Это стенд UI, а не дистрибутив: APK/IPK его не содержат. Встроенный MP4 синтетический,
30 секунд H.264/AAC, создан по рецепту `tools/media-fixtures.py` (testsrc2 + sine).

## Android


Нужны JDK 17 и Android SDK (platform 35, build-tools 35). Gradle ставить не надо — в проекте есть wrapper.
Удобнее всего через `make` (без аргументов покажет все цели):

```bash
make check        # то же, что CI на каждый коммит: тесты + lint + debug-сборка
make test         # unit-тесты и debug UI-регрессии; make test-fast — только ядро
make test-ui-host   # быстрые WebView/Robolectric UI-тесты без устройства
make test-ui-build  # собрать изолированное .uitest-приложение и его tests APK
make release      # один подписанный универсальный APK для TV, телефона и планшета → dist/
make install run  # собрать release, поставить по adb и запустить (данные сохраняются)
make install-debug run-debug  # debug — отдельным приложением «Fervo TV debug» рядом с release
make dist         # подписанные dist/FervoTV-<версия>.apk и .aab + проверка подписи
make ci-release   # как release.yml: тесты и lint release, затем dist
make media-fixtures  # постоянный локальный набор поддерживаемых медиформатов
make media-serve     # запустить медиастенд по HTTP с Range/206 на порту 8765
make test-media-fixtures  # проверить генерацию, форматы и HTTP-поведение стенда
```

Host UI-регрессии выполняются через WebView/Robolectric. Сборка изолированного APK,
выбор режима, фильтр метода, медиастенд и сбор артефактов описаны в
[ADB-чеклисте](ANDROID-TESTING.md). Правила ограниченных запусков находятся в
[TESTING.md](TESTING.md).

### Медиастенд совместимости

Этот постоянный локальный стенд нужен для повторяемой проверки контейнеров, кодеков, потоковых
манифестов, дорожек и субтитров при изменениях плеера. [Генератор](../tools/media-fixtures.py) использует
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
Для HTTP-плейлиста базовый адрес можно задать переменной `MEDIA_BASE_URL` или параметром `--base-url`.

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
[`third_party/media3-ffmpeg`](../third_party/media3-ffmpeg/README.md).



```bash
export JAVA_HOME=~/.local/share/jdk-17     # или системный JDK 17+
export ANDROID_HOME=~/Android/Sdk
echo "sdk.dir=$ANDROID_HOME" > local.properties   # один раз

./gradlew testDebugUnitTest lintDebug   # то же, что CI на каждый коммит
./gradlew :app-tv:assembleDebug         # platforms/android/build/outputs/apk/debug/app-tv-debug.apk
./gradlew :app-tv:assembleRelease       # platforms/android/build/outputs/apk/release/app-tv-release.apk (R8)
./gradlew :app-tv:bundleRelease         # platforms/android/build/outputs/bundle/release/app-tv-release.aab — для Google Play
```

Без ключа подписи получится `app-tv-release-unsigned.apk`.


### Один APK и архитектуры

`make release` по умолчанию собирает только выпускаемый модуль `app-tv` и намеренно кладёт в `dist/` **один
универсальный APK** `FervoTV-<версия>.apk`. Это не неполная сборка: разбиение APK по ABI не включено.
Внутри этого APK есть нативные библиотеки для `arm64-v8a`, `armeabi-v7a`, `x86` и `x86_64`; поэтому он
подходит для 32- и 64-битных ARM-устройств, а также для x86-эмуляторов и устройств. Минимальная версия
Android — 5.0 (API 21). Для магазина используется `make bundle`, который создаёт один `.aab`.

Кадровые результаты записываются с профилем сборки. [Обоснование и замеры](spec/91-verification.md#кадры-src-006)

### Как устроен проект

- `core` — всё, что не интерфейс: модели, разбор M3U и XMLTV, Xtream, база данных, логотипы, плеер, команды ввода.
  Все значения по умолчанию собраны в одном файле — [`Defaults.kt`](../core/src/main/java/app/iptvplayer/core/Defaults.kt).
- `web-ui/` — общий DOM-интерфейс и его `tests/`; один источник веб-ресурсов для Android и LG.
- `platforms/android/` — выпускаемый универсальный Android-хост (Gradle `:app-tv`), WebView/API и native player.
- `platforms/webos/` — LG PoC, адаптер, backend, инструменты IPK и платформенные тесты.
- `tools/` — сборка, медиастенд, ограниченные проверки и их тесты; `poc/webview/` — изолированный opt-in пилот.
- `docs/` — спецификация и QA; карта дерева и условия вывода PoC — в [архитектуре](spec/01-architecture.md).

Подробнее — в [карте архитектуры](spec/01-architecture.md), облик и компоненты — в
[дизайн-системе](spec/33-design.md) и [макете](design/mockup.html) (открыть в браузере).

Порядок подписания, проверки и публикации — в [чеклисте выпуска](PRE_RELEASE.md).



- Ключ и пароли лежат в папке `signing/` проекта: `fervotv-release.jks` (alias `fervotv`) и `signing.properties`
  (`keystore`, `keystorePassword`, `keyAlias`, `keyPassword`). Папка в `.gitignore` и в репозиторий не попадает;
  на новой машине её нужно перенести вручную. Свойства Gradle `fervo.*` по-прежнему работают и имеют приоритет.
- На CI те же значения лежат в секретах репозитория: `FERVO_KEYSTORE_BASE64` (файл .jks в base64),
  `FERVO_KEYSTORE_PASSWORD`, `FERVO_KEY_ALIAS`, `FERVO_KEY_PASSWORD`.
- **Сделайте резервную копию ключа и паролей**, например в менеджере паролей. Без ключа обновление
  не встанет поверх установленного приложения — только удаление и установка заново.
- Отпечаток сертификата (SHA-256): `A6:5F:7A:24:25:FA:8F:9F:83:0C:4D:AE:CC:DD:6A:C7:DB:A7:39:C9:5B:19:7A:5F:20:35:B5:DB:62:EA:D0:A2`.







## Android-телефон и Android TV

Один `:app-tv` из `platforms/android` для обоих типов устройств. MainActivity запускает
рабочий WebView; Compose удалён в FERVOTV-79. Debug, release и uiTest имеют разные данные.
Для установки из чистого checkout: JDK 17, SDK 35, build-tools 35, platform-tools,
`make install-debug run-debug ANDROID_SERIAL=<serial>`. На физическом TV включите
ADB в настройках разработчика и выберите его serial явно. Эмулятор и forced-TV на
телефоне — отдельные виды проверки: [TESTING.md](TESTING.md).

## LG webOS

Нужны Node.js 22+, npm, `ar`, `tar`; Android SDK и глобальный ares CLI не требуются:

```sh
npm ci --ignore-scripts --prefix platforms/webos/tools
node platforms/webos/tools/build.cjs
```

Выход: `platforms/webos/build/app.fervo.tv_0.1.0_all.ipk`,
`platforms/webos/build/package-report.json`. Сборщик проверяет извлечённый IPK,
SHA-256 каждого файла, ES5-синтаксис JS и CSS. Сборочные npm-зависимости, тесты,
браузерный API и синтетические видео не упаковываются. Пустой профиль открывает мастер источника.
Свой app ID/version находятся в `platforms/webos/app/appinfo.json`; Android signing к IPK не применяется.
Для установки нужен доступный LG TV с Developer Mode и настроенным через ares-setup-device
устройством. После настройки: `platforms/webos/tools/node_modules/.bin/ares-install -d <device>
platforms/webos/build/app.fervo.tv_0.1.0_all.ipk`, затем `ares-launch -d <device> app.fervo.tv`
тем же локальным CLI. Конфигурация чужого TV и выпуск в магазин сборщиком не выполняются.
Аппаратная приёмка/модель/прошивка остаются FERVOTV-76, MPT-002/004/008/009/010/011 — частично.
Подробности backend: [WEBOS-DATA.md](WEBOS-DATA.md), ограничения: [WEBOS.md](WEBOS.md).

## Samsung Tizen

Рабочих `platforms/tizen`, WGT-сборки, сертификата Samsung и команды установки пока нет.
Tizen Studio и Samsung TV не нужны для браузерного стенда. WGT нельзя получить командами
Android/LG. Блокер — реализация оболочки, player/storage адаптеров и платформенная приёмка:
[MPT-003 и план Tizen](MULTIPLATFORM_TIZEN.md). Статус: **не проверено**.
