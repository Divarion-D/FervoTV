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
  · <a href="#быстрый-запуск">Быстрый запуск</a>
  · <a href="docs/spec/00-overview.md">Требования</a>
  · <a href="docs/spec/90-roadmap.md">Статусы</a>
  · <a href="ADB_TEST_CHECKLIST.md">Автотесты ADB</a>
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
| LG webOS | Экспериментальная IPK-сборка | [Сборка](docs/BUILD.md#lg-webos); аппаратная приёмка отдельно |

Поддерживаемые поколения LG и Samsung будут определены после проверки на устройствах.
План перехода описан в [мультиплатформенном аудите](docs/MULTIPLATFORM_AUDIT.md).

## Установка

1. Скачайте APK из [последнего релиза](https://github.com/Divarion-D/FervoTV/releases/latest).
2. Откройте файл на Android-устройстве и при необходимости разрешите установку из этого источника.
3. Запустите Fervo TV. Выберите **M3U / M3U8** — ссылку или локальный файл — либо **Xtream Codes** — сервер, логин и пароль.
4. Нажмите «Загрузить». Для XMLTV можно использовать адрес телегида из плейлиста.

На Android TV APK можно перенести на устройство и открыть файловым менеджером.
Установка из исходников и по ADB описана в [BUILD.md](docs/BUILD.md).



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

## Запуск из исходников

[Браузерный стенд, Android, LG и Samsung](docs/README.md).

## Что дальше

[Спецификация](docs/spec/00-overview.md) содержит требования и критерии. [Roadmap](docs/spec/90-roadmap.md)
показывает готовность каждого требования. Связи с рабочими карточками находятся в
[реестре задач](docs/spec/92-task-traceability.md). Для проверок на телефоне и TV используйте
[ADB-чеклист](docs/ANDROID-TESTING.md).

## Сборка и проверки

Все действующие инструкции: [документация](docs/README.md), [сборка](docs/BUILD.md), [проверки](docs/TESTING.md).

## Стек

| Что | Чем | Версия |
|---|---|---|
| Язык | Kotlin, корутины | 2.1 · 1.8 |
| Интерфейс | общий DOM/CSS/JavaScript, Android WebView | — |
| Плеер | Media3 ExoPlayer (HLS, DASH), FFmpeg audio renderer | 1.5 |
| Данные | Room (SQLite, полнотекстовый поиск FTS4), Paging | 2.6 · 3.3 |
| QR-коды | ZXing core | 3.5 |
| Сеть и JSON | средства платформы, без сторонних библиотек | — |
| Тесты | JUnit 4, Robolectric | 4.13 · 4.14 |
| Сборка | Gradle, Android Gradle Plugin, KSP | AGP 8.7 |
| Android | minSdk 21 (Android 5.0), targetSdk 35 | — |

Журнал изменений — [CHANGELOG.md](core/src/main/assets/CHANGELOG.md).

## Лицензия

Собственный код и материалы Fervo TV принадлежат Divarion-D и распространяются
на условиях [проприетарной лицензии](LICENSE). Официальные версии можно скачивать,
устанавливать и использовать на условиях их выпуска. Публикация и монетизация
сторонних сборок, распространение изменённых версий и использование собственного
кода Fervo TV в других продуктах требуют предварительного письменного разрешения
правообладателя.

Просмотр и fork публичного репозитория разрешены в рамках правил GitHub;
это само по себе не даёт разрешения публиковать сборки приложения.
Права по закону и [лицензиям сторонних компонентов](core/src/main/assets/LICENSES.md),
включая FFmpeg под LGPL-2.1-or-later, сохраняются.


## Документация

| Раздел | Ссылка |
|---|---|
| Устройство проекта | [Архитектура](docs/spec/01-architecture.md) |
| Функции и критерии приёмки | [Спецификация](docs/spec/00-overview.md) |
| Статусы требований и задачи | [План по фазам](docs/spec/90-roadmap.md) · [Связи с задачами](docs/spec/92-task-traceability.md) |
| LG webOS и Samsung Tizen | [Аудит и план перехода](docs/MULTIPLATFORM_AUDIT.md) |
| Проверки и подготовка релиза | [Автотесты ADB](docs/ANDROID-TESTING.md) · [Политика тестов](docs/TESTING.md) · [Чеклист выпуска](docs/PRE_RELEASE.md) |
| Оформление приложения | [Дизайн-система](docs/spec/33-design.md) |

## Обратная связь

Сообщить об ошибке или предложить улучшение можно в [GitHub Issues](https://github.com/Divarion-D/FervoTV/issues).
Для ошибки укажите модель устройства, версию Android и Fervo TV, шаги воспроизведения.
Не прикладывайте логины, пароли или ссылки на плейлисты с токенами.
