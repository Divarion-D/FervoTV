# P0–P3: реализация, evidence и открытый остаток

**Актуализация P1 FERVOTV-43 на 03.12.2026:** [новые проверки и остатки](#итог-fervotv-43--03122026), P1 **частично**.

**Историческая сверка FERVOTV-34 на 02.12.2026, HEAD `2a97740`:** P1–P3 частично; свежего общего PASS нет.
[Итог четырёх эпик, evidence и блокеры](#итог-fervotv-34--02122026).

**Приёмка P0 на 30.11.2026:** все шесть функциональных остатков P0 приняты на телефоне/forced-TV.
Кадровый критерий SRC-006 принят для non-debuggable профиля; ранние debug-FAIL сохранены.
Функциональный P0 scope закрыт; полная CI/release-проверка и физический TV этим прогоном не заявляются.
[Итог, исправления и новые проверки](#закрытие-функциональных-остатков-p0-на-телефоне).

Сверка FERVOTV-7, 29.11.2026. База: main и исходный HEAD задачи
`cc03288b08f6ebfb874885d97583e6187bd2f824`. Только чтение кода/старых worktree и правка документации.
Roadmap содержит 128 уникальных функций: P0 — 28, P1 — 39, P2 — 33, P3 — 28.

Уточнение P0 от 30.11.2026 после проверки `main` на `bb37d06`: шесть открытых на начало проверки
пунктов и границы фаз перечислены в [roadmap](spec/90-roadmap.md).
Панель PLR-007 реализована; архивная часть LIVE-004 принимается в P4.
UI-003 согласован с компактной горизонтальной раскладкой. Исправление META-003
разделяет срок блокировки URL и сервера; результат его проверки указан в карточке.
Это дополнение к историческому срезу, а не повторная приёмка всех 128 функций.

## Итог FERVOTV-43 — 03.12.2026

**P1 частично: 39 ID = 12 закрыты в согласованном объёме ранее / 27 частично / 0 не реализовано.**
Статусы не повышены: новая проверка отдельного маршрута не закрывает весь ID.
База финализации — `54064631257a2a7591a38e9b4b723b5c38087b9e` после объединения W1/W2;
последующие документационные изменения не меняют проверенный production-код.
[Все 39 ID: фактические проверки, evidence и открытый остаток](#p1--39-функций).

| Отчёт | Подтверждённый объём и граница |
| --- | --- |
| [F44: Live focus](P1_LIVE_FOCUS.md) | Host 39 PASS на предыдущем варианте, затем отдельный короткий экран 1 PASS на финальной геометрии; не новый общий прогон. Возврат к дубликату/reload/timeout и видимость «Нет программы». |
| [F45: EPG host](P1_EPG_HOST.md) | 33 точечных host PASS; device 3 PASS/1 forced-TV FAIL на прежней базе; история сохранена, адресное закрытие FAIL в F49. XMLTV root-check сохраняет прежний гид при HTML/пустом ответе. |
| [F46: background](P1_BACKGROUND_CHECK.md) | 8 host PASS через App и штатный refresh, синтетический сигнал сети. Не проверка системной сети телефона. |
| [F47: phone Live](P1_PHONE_LIVE.md) | Один метод phone forced-TV PASS, шесть checkpoints; preview/fullscreen, Recall/CH±/цифра, seeded recent, фокус/подсказки. В финализации не повторялся. |
| [F48: phone management](P1_PHONE_MANAGEMENT.md) | F43 A1: сборка PASS, один phone touch метод FAIL до переноса/refresh/reset; добавлена прокрутка категорий. Исправление не запускалось на устройстве; SHA APK/source/cleanup в отчёте. |
| [F49: phone EPG](P1_PHONE_EPG.md) | Два phone forced-TV метода PASS: компонентная привязка/shift/guide и short EPG/cooldown/HTTP503. Не вход из настроек/меню целого приложения; в финализации не повторялись. |

Это сведение шести отчётов, а не сумма PASS текущего HEAD. Сохранены точные source/blob/APK,
run IDs, exit/skip/cleanup и ранние FAIL/BLOCKED в исходных отчётах. Их raw-логи локальны;
worktree подзадач уже удалены, независимый повтор старых запусков здесь не заявляется.
Телефон TECNO CH6i/API33 с forced-TV и программными клавишами не является аппаратным TV.
**Не проверено:** physical TV/пульт/читаемость, разрешённый реальный Xtream, целевая нагрузка
XMLTV 300 МБ после распаковки (~30 МБ gzip)/50 тыс. каналов, кадровые и ресурсные критерии.
Прежний F21 FAIL не отменён; нагрузочный остаток ведётся через F32. Поздние зависимости
SRC-013–015, EPG-015, CU-002/003, CU-009, DL-009, MV-001, PROF-001/006, UI-013 остаются в P4–P6.
Итоговый CI проверяется отдельно по SHA перед повторной приёмкой конвейером;
успех отдельных тестов или закрытие карточек не означает готовность фазы/мержа.

## Итог FERVOTV-34 — 02.12.2026

База сверки: `2a97740dc7e78231d19f35a21f3057e9a9af2590`, ветка `feature/FERVOTV-34`.
Это документальная сверка результатов четырёх эпик, **0 новых запусков приложения/тестов**.
Слияние/закрытие задачи не является приёмкой фазы. Строки реестра ниже обновлены по текущему коду
и результатам задач; последующая таблица старых worktree остаётся историей 29.11, не списком нынешних блокеров.

| Фаза / задача | Итог | Подтверждённый объём и открытый остаток |
| --- | --- | --- |
| P0 / [FERVOTV-5](https://github.com/Divarion-D/FervoTV/issues/5) | **Закрыто: функциональный phone scope** | 28 ID ✅, разрешённая phone/forced-TV приёмка и non-debuggable SRC-006 из раздела ниже. Ранние debug-FAIL сохранены. Физический TV и полный release gate не заявлены. |
| P1 / [FERVOTV-10](https://github.com/Divarion-D/FervoTV/issues/10) | **Частично** | Management/ranges/reorder, EPG settings/review/shift, short EPG и badges реализованы. Отчёт не подтвердил сквозную приёмку clock/Day/Now, обновления, фокуса и управления; 300 МБ XMLTV / ресурсные критерии не приняты. |
| P2 / [FERVOTV-17](https://github.com/Divarion-D/FervoTV/issues/17) | **Частично** | F18 management, F19 help, F20 28 последних применимых device PASS и F31 status реализованы. F17/F21 small phone кадровый FAIL; 150k VOD, 50k каналов и 300 МБ XMLTV целевой успешный прогон не подтверждены. |
| P3 / [FERVOTV-22](https://github.com/Divarion-D/FervoTV/issues/22) | **Частично** | Decoder policy, SAF export/runtime subtitles, radio/corner, display/audio settings и end-EPG timer реализованы; остаются host focus FAIL, системные SAF/PiP, tunneling, второй backend и manual hardware gates. |

**Не проверено:** новый общий CI/release gate, TV emulator, новая физическая TV-приёмка и человеческая
визуальная проверка. Наличие `.uitest`/CI job/PNG не заменяет эти результаты. Отсутствие телевизора
не блокирует уже подтверждённое программное remote-управление на телефоне.

Сводные статусы реестра: **55 ✅ / 71 🟡 / 2 ⬜**. PLR-014 уточнён с ⬜ до 🟡:
Auto/Stereo и безопасная PCM policy уже реализованы и имеют узкие host-результаты W3;
Отдельный режим «Многоканальный», переключатель passthrough и полный fallback при тишине/underrun
не реализованы: сначала разработка PLR-014 (назначение арбитра в HUMAN.md), затем F32 hardware.
Аппаратный surround/passthrough не принят. Остальные статусы не повышены.

### Сверка готовых отчётов и доступности артефактов

Результаты ниже принадлежат исходным задачам и ревизиям. Они не складываются в число тестов
текущего HEAD. «По отчёту» означает, что исходные `.gradle`/JUnit артефакты в этом worktree не сохранены:
независимая сверка этих raw-логов **не проверена**, новый PASS не выставляется.

| Источник | Выполнено / exit / skip | Артефакты, cleanup и предел вывода |
| --- | --- | --- |
| [P0, принятый phone scope](#закрытие-функциональных-остатков-p0-на-телефоне) | По отчёту: 16 PASS = 1 host + 8 phone touch + 7 phone forced-TV, skip0, exit0 | Run IDs/APK hashes/frames и чистый cleanup описаны ниже; локальные `.gradle` raw-файлы здесь отсутствуют. Это ранее принятая функциональность, не повтор F34. |
| [F10, архив отчёта](https://github.com/Divarion-D/FervoTV/blob/198db439cf7fa65bff4d932e5d81848e42a1a92d/.task/REPORT.md) | По отчёту: историческая device-матрица 20 вызовов, 7 PASS/13 FAIL/skip0; для EpgInteraction 3 PASS/7 FAIL. Последний handoff: 0 запусков, exit/skip N/A | Сквозной clock и передача исправленной базы оставались открытыми. Сборка androidTest exit0 не равна выполнению; cleanup указан в отчёте. Исходных device raw-логов в F34 нет. [F11](https://github.com/Divarion-D/FervoTV/issues/11)/[F12](https://github.com/Divarion-D/FervoTV/issues/12) не считать новым clean gate. |
| [F18, архив отчёта F17](https://github.com/Divarion-D/FervoTV/blob/40005b523492de3a7efff6ada33711e79247cf9c/.task/REPORT.md) | Последний назначенный Save/Back: по отчёту 1 host PASS/skip0, exit0/59.380s; не единый финальный 5/5 | run-l9cj1597/JUnit/events и пустой cleanup описаны в архиве; raw здесь отсутствует. Управление не считается отсутствующим, но весь device management не принят. |
| [F19 help](https://github.com/Divarion-D/FervoTV/blob/40005b523492de3a7efff6ada33711e79247cf9c/.task/F19-CHECK.md), [F31 status](https://github.com/Divarion-D/FervoTV/blob/40005b523492de3a7efff6ada33711e79247cf9c/.task/F31-CHECK.md) | По отчётам: F19 host5 PASS, exit0/574.152s; F31 итог7 PASS, exit0 run-ofoh27ee; skip0 | F31 ранние5 PASS не складываются с итоговыми7; подтверждение отзыва PAT остаётся владельцу по архивному отчёту, текущее состояние токена не проверялось. Run/JUnit/cleanup описаны, raw здесь отсутствует; системный offline и большой device-импорт не проверены. |
| [F20 phone](https://github.com/Divarion-D/FervoTV/blob/40005b523492de3a7efff6ada33711e79247cf9c/.task/F20-PHONE-CHECK.md), [индекс 51 запусков](https://github.com/Divarion-D/FervoTV/blob/40005b523492de3a7efff6ada33711e79247cf9c/.task/F20-PHONE-RESULTS.jsonl) | 14 методов × два режима: последние 28 PASS/skip0; история51 = 33 PASS/18 FAIL/skip0 | TECNO CH6i/API33; готовые APK, каждый метод отдельно. Native runner без JUnit; по отчёту cleanup пустой. Индекс сохранён в Git, exit-коды можно сверить по нему; raw output.log здесь отсутствует; это результаты разных heads, не один финальный прогон. |
| [F17 frame analysis](https://github.com/Divarion-D/FervoTV/blob/40005b523492de3a7efff6ada33711e79247cf9c/.task/F17-FRAME-ANALYSIS.md) | По отчёту: run-12b4ybie exit1/27.257s, 1 phone small FAIL/skip0; max4698.340ms под sampling | Ранний unprofiled max824.016/913ms также FAIL. Sampling диагностический, его нельзя вычесть и объявить PASS. Medium/large/XMLTV и forced-TV после отказа не запускались. Trace/metrics/cleanup описаны, raw здесь отсутствует. Это не опровержение отдельного принятого SRC-006 non-debuggable профиля. |
| [F24 SAF](https://github.com/Divarion-D/FervoTV/blob/6fff232f11f62e9c88419917798fae0ee07bddc2/.task-conveyor/task/F24-CHECK.md), [F22 W1](https://github.com/Divarion-D/FervoTV/blob/6fff232f11f62e9c88419917798fae0ee07bddc2/.task-conveyor/task/F22-W1-CHECK.md) | По отчётам: compile + 3 host PASS/skip0 exit0; F23 compile + 8 host PASS | MIME/permissions contracts и decoder policy; cleanup пустой по отчётам. Не системный picker/device или слышимый DTS. |
| [F22 W3](https://github.com/Divarion-D/FervoTV/blob/6fff232f11f62e9c88419917798fae0ee07bddc2/.task-conveyor/task/F22-W3-CHECK.md) | По отчёту: API25 case1 PASS/skip0 при общем exit1 (UI dependency failure, 0 UI tests); последующий UI case1 PASS/skip0 exit0/175.129s | Два разных запуска, не прежний общий PASS. После восстановления cache оба назначенных case закрыты; аппаратный display/HDMI не принят. Raw/JUnit в этом worktree отсутствуют. |
| [F26 export](https://github.com/Divarion-D/FervoTV/blob/6fff232f11f62e9c88419917798fae0ee07bddc2/.task-conveyor/task/F26-CHECK.md), [F28 timer](https://github.com/Divarion-D/FervoTV/blob/6fff232f11f62e9c88419917798fae0ee07bddc2/.task-conveyor/task/F28-CHECK.md), [F39 radio](https://github.com/Divarion-D/FervoTV/blob/6fff232f11f62e9c88419917798fae0ee07bddc2/.task-conveyor/task/F39-CHECK.md) | По отчётам: F26 latest host3 PASS/skip0 exit0/93.760s; F28 reused programmeObservation3 PASS/skip0 exit0/161.960s; F39 host4 PASS/skip0 exit0/255.530s | F28 переиспользован только с доказанным равенством patch/blob в [JSON](https://github.com/Divarion-D/FervoTV/blob/6fff232f11f62e9c88419917798fae0ee07bddc2/.task-conveyor/task/F28-APPLIED-EVIDENCE.json), не новый запуск. F39 Room9 экспортирован. Cleanup пустой по отчётам; старые ошибки не стёрты. |
| [F29](https://github.com/Divarion-D/FervoTV/blob/6fff232f11f62e9c88419917798fae0ee07bddc2/.task-conveyor/task/F29-CHECK.md) | По отчёту: новый host1 PASS; device этого назначения8 PASS/2 FAIL/skip0; 14 последних исходных PASS включают6 старых | SRT/WebVTT cue/offset приняты на телефоне в двух режимах. Системные picker/reopen и OS PiP FAIL; cleanup описан, raw локальные .gradle отсутствуют. |
| [F22 remote](https://github.com/Divarion-D/FervoTV/blob/6fff232f11f62e9c88419917798fae0ee07bddc2/.task-conveyor/task/F22-REMOTE-CHECK.md) | Проверены сохранённые outcome/result/JUnit: 30 executed = 13 PASS/17 FAIL/skip0 + 1 setup-only; последние14 методов13 PASS/1 OS PiP FAIL | 31 device runner result: exit0×13/exit1×18, cleanup пустой. Setup-only не testcase. Последние результаты с разных incremental APK; ограничения ранних SHA/device metadata сохранены в отчёте. Phone forced-TV, не hardware. |
| [F22 A1](https://github.com/Divarion-D/FervoTV/blob/6fff232f11f62e9c88419917798fae0ee07bddc2/.task-conveyor/task/F22-A1-CHECK.md), [summary/JUnit](https://github.com/Divarion-D/FervoTV/blob/6fff232f11f62e9c88419917798fae0ee07bddc2/.task-conveyor/task/F22-A1-evidence/summary.json) | Проверены сохранённые runner/JUnit: runtime18 = 10 PASS/8 FAIL/skip0; compilation-error0 tests. Последние9:8 PASS/1 FAIL | 4 runner exit1, cleanup пустой. Design6 PASS; Player2 PASS/1 TV focus FAIL. Финальный Player совпадает с fixture-regression; эксперимент clock откатан. Это host API34, не device и не чистый CI. |

### Конкретный открытый остаток

- [FERVOTV-40](https://github.com/Divarion-D/FervoTV/issues/40): системный SAF — создание/write прошли, первый OpenDocument не нашёл файл; read grant/reopen не проверены. PLR-011 остаётся частично.
- [FERVOTV-41](https://github.com/Divarion-D/FervoTV/issues/41): OS PiP вошёл и играл, fullscreen/RESUMED при возврате не достигнут. Host surface/corner PASS этот FAIL не закрывает.
- F30/F22 A1: один текущий `PlayerFocusUiTest.televisionPlayerControlsAfterOkMenuAndBack` FAIL: после OK Play есть, фокус на Back10s. Причина app/harness не установлена; меню/Back этим TV-методом не приняты. Исторические 3+2 FAIL не выдаются за нынешнее число.
- F17/F21: кадровый FAIL каталога, не пройдены большие ступени 150k VOD/50k каналов/XMLTV300МБ. F10: сквозной EPG clock/Day/Now и полный device management не подтверждены.
- [FERVOTV-37](https://github.com/Divarion-D/FervoTV/issues/37): tunneling сейчас явно выключен; нужен безопасный capability/conflict/text/fallback pipeline. PLR-017/018: второй backend отсутствует, выбор ABI/DRM/лицензий остаётся отдельной задачей, не «готово» по интерфейсу PlaybackEngine.
- PLR-014: Не реализованы отдельный режим «Многоканальный», переключатель Dolby/DTS passthrough и полный fallback при тишине/повторных underrun; Stereo выбирает существующую дорожку до 2 каналов и не гарантирует downmix. Сначала отдельная разработка PLR-014 по назначению арбитра, затем аппаратная приёмка F32. [Поручение арбитру](https://github.com/Divarion-D/FervoTV/blob/6fff232f11f62e9c88419917798fae0ee07bddc2/.task-conveyor/task/HUMAN.md).
- [FERVOTV-32](https://github.com/Divarion-D/FervoTV/issues/32) **manual gate** (для полного PLR-014 — после разработки): HDMI/ARC/passthrough, Bluetooth/delay, HDR/display modes, слышимый DTS/TrueHD/AC3, аппаратный пульт и OEM PiP. PNG/JUnit не human visual; просмотр дизайна и непринятых corner геометрий остаётся ручным.
- F31: подтверждение владельцем отзыва ранее отмеченного PAT остаётся открытым по архивному отчёту; актуальность/отзыв токена в F34 не проверены, секреты не читались.
- SRC-009 source headers, избранное и SET-009 реализованы: не заводить их повторную реализацию. SET-006 — поиск настроек (P6), остаётся ⬜. LIVE-004 архив — CU-001/P4, запись/загрузки/профили — P5, TMDB — P6; ни один из этих объёмов не принят ради закрытия P0–P3.


## Первичная проверка жёлтых пунктов P0 — 30.11.2026

Проверено рабочее дерево с HEAD `bb37d067182f64e7a102d0f68b0b0ec05e672852`,
включая незакоммиченное исправление META-003. Новых изменений production/test-кода
в этом прогоне нет. Состав и SHA-256 232 исходных/сборочных файлов сохранены в
`.gradle/p0-yellow-check/sources.json`; до и после сборки/прогонов проверена неизменность.
Итог, SHA-256 двух тестовых APK и результаты уборки — в `summary.json` того же каталога.

**Результат:** 6 core + 13 host UI + 3 phone touch + 3 phone forced-TV = **25 PASS**,
без FAIL и пропусков. TECNO CH6i, Android API 33; физический TV не использовался.
Проверены только выбранные сценарии, а не полная приёмка шести требований.

| ID | Подтверждено этим прогоном | Открытый остаток; статус сохраняется 🟡 |
| --- | --- | --- |
| SRC-005 | 5 тестов расписания; host-восстановление фокуса после обновления/перестановки/дубликатов/дальней страницы и ввод во время обновления; на телефоне в двух режимах — обновление из настроек, сохранение позиции/фокуса и прежнего списка при HTTP 503 | Отдельно проверить сохранение выбранной категории вместе с непустым поисковым запросом при обновлении. Текущие refresh-сценарии не подтверждают эту комбинацию |
| SRC-006 | Настоящий потоковый импорт в Room: 100 000 записей, тестовая JVM 256 МБ, 9534 мс с 10 принудительными GC; измеренный рост heap между пробами 0 КБ | Это не измерение пикового RSS или UI-кадров. Предел 100 мс и плавность 50 000 каналов на целевом TV остаются непроверенными; прежний F17 small FAIL новым PASS не заменяется |
| LIVE-002 | Host: вход в поиск только по явному действию, Back, сохранение запроса после плеера. Phone и forced-TV: ввод поиска, отфильтрованный результат, Back очищает фильтр и возвращает список/фокус | Категориальный поиск при большом числе категорий и полный маршрут на физическом TV/пульте в этом прогоне не проверялись |
| LIVE-004 | Host: MediaPrevious между двумя открытыми каналами. Phone forced-TV: экранный маршрут первого канала, кнопки следующего/предыдущего в панели плеера | Полная матрица аппаратных CH±/PageUp/PageDown/медиаклавиш, кольцевые границы, переключение во время запуска потока и при открытой панели этим набором не приняты. Архив остаётся P4 |
| UI-005 | Host: первый канал, возврат из плеера/расписания, фокус при обновлении. Phone forced-TV: начальный фокус без прямого RequestFocus, переход на соседний канал, возврат из поиска | Все подстраницы настроек, диалоги, возврат из бокового меню и физический TV этим набором не покрыты |
| UI-006 | Host: длинное нажатие открывает меню; phone: реальные касания разделов, поиска и обновления | Не проверялись все жесты плеера/свайпы от края, весь landscape-маршрут и геометрия зон касания не менее 48 dp |

### Evidence и воспроизведение

Все команды и вывод сохранены в `.gradle/scoped-check/<run>/`; во всех девяти
прогонах exit 0, `live_descendants=[]`, `cleanup_errors=[]`.

| Прогон | Run | Результат |
| --- | --- | --- |
| `PlaylistRefreshTest` + `PlaylistStoreTest.hundredThousandChannelsWithoutMemoryGrowth` | `run-e4ava6y2` | 6 PASS, 81.167 с |
| 13 выбранных методов `LiveNavigationTest` — поиск/фокус/refresh/long press/MediaPrevious/расписание | `run-8q9kr_zi` | 13 PASS, 59.930 с |
| `assembleUiTest` + `assembleUiTestAndroidTest` | `run-7xezqvfx` | оба APK собраны, 183.671 с |
| `LiveRefreshUiTest#screenRefreshKeepsScrollFocusAndCachedListOnFailure`, phone / forced-TV | `run-d8svose_` / `run-btexm__z` | 1 PASS в каждом режиме, 24.115 / 26.154 с |
| `NavigationUiTest#searchBackRestoresTheLiveList`, phone / forced-TV | `run-3_4r3xgz` / `run-rp81ovol` | 1 PASS в каждом режиме, 12.761 / 13.417 с |
| `NavigationUiTest#navigatesWithTheDeviceInputMode`, phone / forced-TV | `run-5rxnz_j6` / `run-f76cqi3x` | 1 PASS в каждом режиме, 11.011 / 12.915 с |

JUnit host-прогонов скопирован в `.gradle/p0-yellow-check/core/` и `app-tv/`.
Полные фильтры и лимиты находятся в `result.json`. Host/сборка выполнялись через
scoped runner, один worker/in-process, без повышения heap; device — один метод,
deadline 300 с, явный serial и отдельный lock. Установлены только `.uitest` и
`.uitest.test`; пользовательские release/debug не изменялись. Fixture использует
синтетические данные, восстанавливает настройки и режим приложения; глобальный
TV-режим/DPI/сеть не менялись. Перед первым прогоном разбужен незаблокированный
дисплей. После последнего прогона под serial-lock подтверждено отсутствие обоих
тестовых процессов. Внешний медиасервер и ADB reverse не использовались.

Полный suite, release gate, повтор старого кадрового FAIL, эмулятор и аппаратная
TV-приёмка не запускались. **Все шесть статусов остаются 🟡**, P0 не закрыта.

## Закрытие функциональных остатков P0 на телефоне

Владелец 30.11.2026 разрешил приёмку логики P0 на телефоне, включая программные клавиши
в forced-TV; проблемы конкретного TV проверяются и исправляются отдельно. Это разрешение
не отменяет кадровый предел 100 мс и не означает аппаратную приёмку телевизора.
База — `bb37d067182f64e7a102d0f68b0b0ec05e672852` плюс локальные исправления, без коммита.

**Текущий итог:** 6 из 6 прежних 🟡 приняты: SRC-005, SRC-006, LIVE-002, LIVE-004, UI-005, UI-006.
SRC-006 принят в non-debuggable benchmark-профиле с неизменным порогом 100 мс.
**Функциональная приёмка P0 на телефоне закрыта:** 28 требований ✅.
Итоговый набор — **16 PASS** (15 device: 8 phone, 7 phone forced-TV; 1 host), 0 skip.
Это не полный CI/release gate. Обычная debug-сборка в ранних замерах нарушала 100 мс;
исправление её просадок этим PASS не заявляется. Первичный прогон выше — отдельный исторический этап;
его 25 PASS не заменяют приведённые ниже новые результаты и FAIL.

Исправлены четыре обнаруженных дефекта:

- экранный Previous использовал Recall: после 3→2 повторно возвращал 3; теперь идёт 3→2→1;
- список групп настроек не получал начального/восстановленного фокуса;
- в компактном горизонтальном picker категорий отсутствовал поиск; используется существующий SearchField;
- горизонтальный свайп одновременно срабатывал как tap: после открытия панели Back закрывал управление;
  распознанный drag теперь поглощается, один Back закрывает именно панель.

Исходный RED Previous — `run-xawoiisc`, GREEN — `run-cynkhxke`.
Начальный фокус Settings RED — `run-0ebehvfo`, GREEN — `run-s9yfke4c`.
Жесты до исправления — `run-p6n5av7f` / `run-selhmjl3`, после — в таблице ниже.
Ошибки ожидания debounce/редактора и выбора merged semantics были ошибками тестовых маршрутов;
они исправлены без удаления проверяемых условий. Native MediaPrevious сохраняет Recall по LIVE-018.
Архивная часть LIVE-004 остаётся в CU-001/P4.

### Итоговые device-проверки

Реальный телефон TECNO CH6i / API 33. В каждом запуске ровно один тест, skip нет;
`exit_code=0`, `live_descendants=[]`, `cleanup_errors=[]`. Пакеты только `.uitest` / `.uitest.test`;
пользовательские debug/release и данные провайдера не изменялись. Pending-media сервер удерживает
локальные запросы без ответа: проверка клавиш действительно выполняется во время загрузки.

| Сценарий | Режим | PASS evidence |
| --- | --- | --- |
| категории / Back | phone | `run-mfe81lhh`, 11.614 с |
| категории / Back | phone forced-TV | `run-b2_mrlsz`, 13.481 с |
| refresh: категория + непустой запрос | phone | `run-q121raai`, 15.792 с |
| refresh: категория + непустой запрос | phone forced-TV | `run-t7hw0gov`, 17.763 с |
| настройки / возврат | phone | `run-30lgyojr`, 10.602 с |
| настройки / редактор / возврат фокуса | phone forced-TV | `run-s9yfke4c`, 14.332 с |
| CH± / Page / arrows / media / кольцо / загрузка | phone forced-TV | `run-sf1dgpci`, 12.274 с |
| экранный Previous: 3→2→1 | phone forced-TV | `run-cynkhxke`, 11.258 с |
| возврат rail→категория→тот же канал | phone forced-TV | `run-oesnuds7`, 11.323 с |
| жесты / панели / один Back / ≥48 dp | phone portrait | `run-wxxl6n4d`, 13.603 с |
| жесты / панели / один Back / ≥48 dp | phone landscape | `run-djmouweg`, 13.107 с |
| picker: поиск / Back / выбор категории | phone landscape | `run-0mxvriv0`, 13.438 с |
| refresh / scroll / cached list при HTTP 503 | phone | `run-tkptn8bj`, 18.801 с |
| refresh / scroll / focus / HTTP 503 | phone forced-TV | `run-s3q0s_mq`, 24.67 с |

Измерены границы кнопок предыдущего/следующего канала ≥48 dp в двух ориентациях.
Полный аудит геометрии всех экранов, визуальная сверка и сценарии P1–P3 остаются в QA-UI-001;
эти device-тесты закрывают функциональный P0 scope. Физический TV и его IR/Bluetooth-пульт не использовались.

Дополнительный host regression: `SettingHelpUiTest.englishRemoteHelpClosesWithBackAndRestoresFocus`
— **1 PASS**, 0 skip/fail/error; Player и EPG help открываются, Back закрывает диалог,
фокус возвращается на строку справки, настройки не меняются. Evidence `run-hdttl4bw`,
224.565 с со сборкой; JUnit `.gradle/p0-close/settings-dialog.junit.xml`. Cleanup чистый.

### Кадровая приёмка SRC-006

[P0ImportFrameUiTest](../app-tv/src/androidTest/java/app/iptvplayer/P0ImportFrameUiTest.kt) использует настоящий MainActivity, Window.FrameMetrics и Choreographer,
без ComposeTestRule/test clock. Локальный сервер потоково отдаёт M3U на 100 000 каналов.
Измеряются обновление из настроек и шесть настоящих свайпов большого списка; потеря callbacks
и любой кадр >100 мс приводят к FAIL. Счётчики импорта и просмотра сохраняются раздельно.

| Профиль / evidence | Импорт | Кадры импорта | Прокрутка | Итог |
| --- | --- | --- | --- | --- |
| debug, `run-en9fup4j` | 100 000, 29 881 мс | 1740, max 243.35 мс, 3 >100 мс, lost=0 | не запускалась после FAIL импорта | FAIL |
| debug, `run-e58hmdlc` | 100 000, 30 432 мс | 1789, max 185.51 мс, 2 >100 мс, lost=0 | не запускалась после FAIL импорта | FAIL |
| debug, `run-nfa_6m8j` | 100 000, 31 822 мс | 1868, max 158.96 мс, 1 >100 мс, lost=0 | 85 кадров после ввода свайпов, max 150.16 мс, 2 >100 мс, lost=0; перемещение списка не подтверждено | FAIL |
| non-debuggable, `run-fkesw_p1` | 100 000, 16 642 мс | 970, max 81.046 мс, 0 >100 мс, lost=0 | 135 кадров, max 75.489 мс, 0 >100 мс, lost=0; видимые 0–5 → 16–23 | **PASS** |

Первый non-debuggable прогон `run-a2izv2c1`: импорт 100 000 за 12 231 мс,
706 кадров, max 70.998 мс, 0 >100 мс, lost=0. После ввода свайпов — 143 кадра,
max 61.747 мс, 0 >100 мс, lost=0, но проверка перемещения списка упала: **общий FAIL**.
Результат не принят как успешная прокрутка. Повтор с native bounds списка (`run-1t4soejr`):
импорт 11 779 мс / max 69.326 мс; после ввода 101 кадр / max 70.607 мс, lost=0,
но видимые наборы 0…5 не изменились — общий FAIL. Диагностический `run-fz2b11g9`
завершился до замера (0 кадров): clearCache отсутствует на API 33; этот вызов удалён,
используются refresh() и явно типизированные FINGER-события. Порог FPS не изменялся. Тест уточнён: native bounds scrollable-предка
строки канала, видимые наборы строк до/после; центр всего окна и исчезновение одного
элемента не используются как доказательство движения.

Отдельная диагностика с method tracing (`run-dezb7rdt`) достигла дедлайна 300 с, exit 124;
лимитатор остановил собственные процессы, cleanup чистый. Это не PASS и не результат обычного импорта.
Прогоны с внешним sampling profiler также не принимаются как кадровый benchmark.
Попытка ART `compile -m speed` (`run-pv6k3d5d`) остановилась до замера на ожидании Settings,
0 измеренных кадров; кадровый PASS ей не присваивается. Перед навигацией теперь ожидается начальный список.
Benchmark-сборка `run-7kid__6n` остановлена deadline 426 с на DEX (exit 124, cleanup чистый);
компиляция и lintVital завершены. Отдельная цель packageUiTest `run-rmk7qgq1` — PASS,
111.879 с. Manifest проверен: `.uitest`, без debug-флага; на устройстве DEBUGGABLE отсутствует,
ART status=verify, reason=install; принудительная AOT-компиляция для этого профиля не выполнялась.

Финальный прогон `run-fkesw_p1` — **PASS**, exit 0, 53.478 с со setup/cleanup:
100 000 каналов, обе кадровые границы <100 мс, callbacks не потеряны, реальные FINGER-свайпы
изменили видимые каналы с 0–5 на 16–23. Native bounds списка `[48,324,1032,2100]`;
видимость читается через refresh() узлов accessibility. Основной APK между non-debuggable
попытками не менялся: исправлены ввод и наблюдение тестового стенда. Это телефонная
раскладка плиток по умолчанию UiFixtures, источник вдвое больше 50 000 из roadmap.
Финальный JSON — `.gradle/p0-close/frames-nondebug-finger.json`, source/APK hashes —
`nondebug-input-hashes.json`; runtime flags и ART verify/install перепроверены после теста.
Готовый тестовый APK — `run-v62wpscf` (86.769 с); предшествующие сборки и FAIL остаются в логах.

Кадровый критерий принят именно для non-debuggable профиля. Используется тот же app/core код,
изолированный `.uitest`, отключена автоматическая проверка обновлений, сохранён тестовый override режима.
BuildConfig.DEBUG=false, флаг DEBUGGABLE отсутствует в manifest и на устройстве; принудительного
ART compile для принятого результата нет. Профиль подготовлен локальным init-script без изменения Gradle
проекта. Причина debug-просадок отдельно не доказана; комментарий об ART verifier в LiveScreen — гипотеза,
а не результат профилирования. Прежние debug-FAIL не переименованы в PASS.

Полный release gate, Android 5.0, слабый TV/приставка с 2 ГБ, аппаратные декодеры/выходы
и физический пульт не проверены. TV-специфические дефекты исправляются отдельно по решению владельца.

Локальные артефакты: `.gradle/scoped-check/run-*/{result.json,output.log}`,
`.gradle/p0-close/accepted-device-results.json`, `gesture-build-hashes.json`,
`frames-original-failure.json`, `frames-diagnostic.json`, `frames-cold-full.json`.
Сборка окончательных debug APK — `run-r8izcm_4`, PASS, 250.128 с; перед параллельной
сборкой benchmark-профиля они сохранены в `.gradle/p0-close/debug-apks/`.
После всех проверок исходники main и SHA APK повторно сверены с манифестами сборок;
собственных test/Gradle/server-процессов не осталось. В build output и на телефоне восстановлен
обычный debug-профиль только `.uitest`, без запуска Activity; пользовательский `.debug`/release
не заменялся. Benchmark APK и последний test APK сохранены отдельно в `nondebug-apks/`.
Доказательство cleanup — `.gradle/p0-close/final-device-cleanup.json`.
Runner для device неизменён по ограничениям/cleanup; его локальная копия заменяет только пути к этим APK.
Команды: `tools/run-scoped-check.sh --kind device --deadline 300 --filter app.iptvplayer.Class#method --mode phone|phone-forced-tv`
с явным ANDROID_SERIAL; сборка — отдельная ограниченная операция по `docs/TESTING.md`.

## Как читать evidence

Статусы согласованы с [roadmap](spec/90-roadmap.md) и карточками; реализация и приёмка разделены.
Исторические результаты относятся только к указанной ревизии/профилю, не к новому HEAD. У каждой строки есть конкретный код, тестовый артефакт, остаток и задача.
Ссылка на тест означает **файл существует**, а не host PASS этого HEAD. Тест может покрывать лишь
часть контракта, например PCM-тест не доказывает passthrough, а parser-тест — успешную DRM-лицензию.
«Нет открытого остатка» относится к текущему согласованному объёму карточки; новую приёмку не означает.
Функциональный ID в колонке «Задача остатка» обозначает остаток требования. Ссылки FERVOTV-* ведут
на существующие задачи с реализацией/результатами либо назначенные продолжения. Они не означают новое
поручение, переоткрытие завершённой карточки или текущую проверку её GitHub-статуса.

| Уровень | Что подтверждено / граница |
| --- | --- |
| main | Реализация на базе FERVOTV-34 `2a97740`; два модуля core/app-tv, один APK, app-mobile удалён 22a2151. |
| Незавершённый worktree | Отдельная таблица ниже: committed HEAD, ancestry, staged/unstaged; это не main и не принятая функция. |
| Host | В этом аудите 0 тестов, 0 skip; исторические PASS только с датой/ревизией отчёта. Host television не device. |
| Phone touch | Исторические phone-результаты P0/P1/P2 записаны в спецификациях; сами P0_P1_DEVICE_CHECKS.md и P2_DEVICE_CHECKS.md в main отсутствуют. [P3](P3_PLAYER_DEVICE_CHECKS.md) доступен; не свежий прогон. |
| Phone forced-TV | F20: 14 последних PASS; F22 remote: 13 PASS/1 OS PiP FAIL. Это разные наборы и ревизии, не единый прогон. Не TV codecs/display/HDMI/ARC/пульт. |
| TV emulator | Свежего выполнения нет; наличие CI job и host television не означает emulator PASS. |
| Physical TV | [03.11, 7e3bebf](P3_TV_DEVICE_CHECKS.md): конкретные наблюдения, ADB-ввод. Исправления после отчёта не перепроверены на TV. |

## Реестр функций

### P0 — 28 функций

| ID / статус | Функция и реализация в main | Evidence: код; тестовый артефакт | Открытый остаток | Задача остатка |
| --- | --- | --- | --- | --- |
| SRC-001 ✅ | [M3U/M3U8 по ссылке](spec/10-sources.md): HTTP M3U, атрибуты, группы, логотипы | [M3uParser.kt](../core/src/main/java/app/iptvplayer/core/source/m3u/M3uParser.kt); [M3uParserTest.kt](../core/src/test/java/app/iptvplayer/core/source/m3u/M3uParserTest.kt) | Нет открытого остатка по текущей карточке | — (согласованный объём закрыт) |
| SRC-002 ✅ | [M3U из локального файла](spec/10-sources.md): SAF-файл, сохранение URI, обработка потери доступа | [Repository.kt](../core/src/main/java/app/iptvplayer/core/Repository.kt); [PlaylistStoreTest.kt](../core/src/test/java/app/iptvplayer/core/db/PlaylistStoreTest.kt) | Нет открытого остатка по текущей карточке; историческая phone-проверка в спецификации | — (согласованный объём закрыт) |
| SRC-003 ✅ | [Xtream Codes: прямой эфир](spec/10-sources.md): Xtream live, категории, auth errors | [Xtream.kt](../core/src/main/java/app/iptvplayer/core/source/xtream/Xtream.kt); [XtreamTest.kt](../core/src/test/java/app/iptvplayer/core/source/xtream/XtreamTest.kt) | Нет открытого остатка по текущей карточке | — (согласованный объём закрыт) |
| SRC-004 ✅ | [Сохранённый список и работа без сети](spec/10-sources.md): Кэш/БД и перенос TSV без затирания при ошибке | [PlaylistCache.kt](../core/src/main/java/app/iptvplayer/core/source/PlaylistCache.kt); [PlaylistCacheTest.kt](../core/src/test/java/app/iptvplayer/core/source/PlaylistCacheTest.kt) | Нет открытого остатка по текущей карточке | — (согласованный объём закрыт) |
| SRC-005 ✅ | [Автообновление источника](spec/10-sources.md): Расписание, ручное обновление, сохранение фокуса | [Repository.kt](../core/src/main/java/app/iptvplayer/core/Repository.kt); [LiveNavigationTest.kt](../app-tv/src/testDebug/java/app/iptvplayer/LiveNavigationTest.kt) | Функциональная P0-приёмка на телефоне/forced-TV — PASS; физический TV отдельно | — (согласованный P0 scope закрыт) |
| SRC-006 ✅ | [Потоковый импорт больших источников](spec/10-sources.md): Потоковый parser и batch import в Room | [PlaylistStore.kt](../core/src/main/java/app/iptvplayer/core/db/PlaylistStore.kt); [M3uStreamTest.kt](../core/src/test/java/app/iptvplayer/core/source/m3u/M3uStreamTest.kt) | JVM 256 МБ + phone non-debuggable 100 000 и кадровый критерий — PASS; debug-FAIL сохранены, physical TV отдельно | — (принятый P0 scope закрыт) |
| SRC-007 ✅ | [Первый запуск и ошибки загрузки](spec/10-sources.md): Setup и понятные ошибки | [SetupScreen.kt](../app-tv/src/main/java/app/iptvplayer/ui/SetupScreen.kt); [XtreamTest.kt](../core/src/test/java/app/iptvplayer/core/source/xtream/XtreamTest.kt) | Нет открытого остатка по текущей карточке | — (согласованный объём закрыт) |
| LIVE-001 ✅ | [Категории со счётчиками](spec/11-live-tv.md): Категории и счётчики из БД | [PlaylistStore.kt](../core/src/main/java/app/iptvplayer/core/db/PlaylistStore.kt); [UserStoreTest.kt](../core/src/test/java/app/iptvplayer/core/db/UserStoreTest.kt) | Нет открытого остатка по текущей карточке | — (согласованный объём закрыт) |
| LIVE-002 ✅ | [Поиск по каналам раздела](spec/11-live-tv.md): Поиск каналов/категорий и возврат в поле | [LiveScreen.kt](../app-tv/src/main/java/app/iptvplayer/ui/LiveScreen.kt); [LiveNavigationTest.kt](../app-tv/src/testDebug/java/app/iptvplayer/LiveNavigationTest.kt) | Функциональная P0-приёмка на телефоне/forced-TV — PASS; физический TV отдельно | — (согласованный P0 scope закрыт) |
| LIVE-003 ✅ | [Каналы плитками](spec/11-live-tv.md): Сетка каналов и логотипы | [LiveParts.kt](../app-tv/src/main/java/app/iptvplayer/ui/LiveParts.kt); [LiveNavigationTest.kt](../app-tv/src/testDebug/java/app/iptvplayer/LiveNavigationTest.kt) | Нет открытого остатка по текущей карточке | — (согласованный объём закрыт) |
| LIVE-004 ✅ | [Переключение каналов](spec/11-live-tv.md): Кольцевой zap, swipe, transport-панель | [PlayerScreen.kt](../app-tv/src/main/java/app/iptvplayer/ui/PlayerScreen.kt); [KeyActionTest.kt](../core/src/test/java/app/iptvplayer/core/input/KeyActionTest.kt) | Функциональная P0-приёмка на телефоне/forced-TV — PASS; физический TV отдельно | — (согласованный P0 scope закрыт) |
| PLR-001 ✅ | [Базовое воспроизведение](spec/15-player.md): Media3 HLS/TS/MP4/MKV/DASH и stall timeout | [ExoEngine.kt](../core/src/main/java/app/iptvplayer/core/player/ExoEngine.kt); [PlayerSessionTest.kt](../core/src/test/java/app/iptvplayer/core/player/PlayerSessionTest.kt) | Нет открытого остатка базового видео; DTS-звук отдельно PLR-012 | — (согласованный объём закрыт) |
| PLR-002 ✅ | [Жизненный цикл](spec/15-player.md): Lifecycle, PiP/rotation/background policy | [MainActivity.kt](../app-tv/src/main/java/app/iptvplayer/MainActivity.kt); [PlayerSessionTest.kt](../core/src/test/java/app/iptvplayer/core/player/PlayerSessionTest.kt) | Нет открытого остатка принятого phone-сценария; TV не переносится из phone | — (согласованный объём закрыт) |
| PLR-003 ✅ | [Инфо-плашка](spec/15-player.md): Инфо-плашка канала/потока | [PlayerScreen.kt](../app-tv/src/main/java/app/iptvplayer/ui/PlayerScreen.kt); [PlayerSessionTest.kt](../core/src/test/java/app/iptvplayer/core/player/PlayerSessionTest.kt) | Нет открытого остатка текущей карточки; полнота EPG — EPG-006 | — (согласованный объём закрыт) |
| PLR-004 ✅ | [Интерфейс движка воспроизведения](spec/15-player.md): PlaybackEngine/PlayerSession и ленивый engine | [Playback.kt](../core/src/main/java/app/iptvplayer/core/player/Playback.kt); [PlayerSessionTest.kt](../core/src/test/java/app/iptvplayer/core/player/PlayerSessionTest.kt) | Нет открытого остатка контракта | — (согласованный объём закрыт) |
| META-001 ✅ | [Автоподбор логотипов](spec/20-metadata.md): Индекс, нормализация и подбор логотипов | [LogoIndex.kt](../core/src/main/java/app/iptvplayer/core/logos/LogoIndex.kt); [LogoIndexTest.kt](../core/src/test/java/app/iptvplayer/core/logos/LogoIndexTest.kt) | Нет открытого остатка по текущей карточке | — (согласованный объём закрыт) |
| META-002 ✅ | [Подложка логотипа](spec/20-metadata.md): Подложка логотипа | [Backdrop.kt](../core/src/main/java/app/iptvplayer/core/logos/Backdrop.kt); [BackdropTest.kt](../core/src/test/java/app/iptvplayer/core/logos/BackdropTest.kt) | Нет открытого остатка по текущей карточке | — (согласованный объём закрыт) |
| META-003 ✅ | [Битые логотипы](spec/20-metadata.md): URL блокируется на 7 дней, сервер — только до конца запуска; старые host-блокировки удаляются | [ChannelLogo.kt](../app-tv/src/main/java/app/iptvplayer/ui/ChannelLogo.kt); [BrokenLogoCacheTest.kt](../app-tv/src/testDebug/java/app/iptvplayer/BrokenLogoCacheTest.kt) | Результат точечной проверки исправления — в карточке META-003 | — (новая device-приёмка не заявляется) |
| UI-001 ✅ | [Единый слой команд ввода](spec/30-ui-navigation.md): Общий Action/remote/touch input | [Action.kt](../core/src/main/java/app/iptvplayer/core/input/Action.kt); [KeyActionTest.kt](../core/src/test/java/app/iptvplayer/core/input/KeyActionTest.kt) | Нет открытого остатка контракта | — (согласованный объём закрыт) |
| UI-002 ✅ | [Видимый фокус](spec/30-ui-navigation.md): State fill и видимый focus | [Components.kt](../app-tv/src/main/java/app/iptvplayer/ui/Components.kt); [LiveNavigationTest.kt](../app-tv/src/testDebug/java/app/iptvplayer/LiveNavigationTest.kt) | Нет открытого остатка текущей карточки; полный дизайн — QA-UI-001 | — (согласованный объём закрыт) |
| UI-003 ✅ | [Раскладка по ширине экрана](spec/30-ui-navigation.md): Раскладка по ширине | [Sections.kt](../app-tv/src/main/java/app/iptvplayer/ui/Sections.kt); [VodControlsTest.kt](../app-tv/src/testDebug/java/app/iptvplayer/VodControlsTest.kt) | Нет открытого остатка принятого phone-сценария | — (согласованный объём закрыт) |
| UI-004 ✅ | [Текстовые поля без случайной клавиатуры](spec/30-ui-navigation.md): Редактирование поля только по явному действию | [Components.kt](../app-tv/src/main/java/app/iptvplayer/ui/Components.kt); [LiveNavigationTest.kt](../app-tv/src/testDebug/java/app/iptvplayer/LiveNavigationTest.kt) | Нет открытого остатка текущей карточки | — (согласованный объём закрыт) |
| UI-005 ✅ | [Начальный фокус и возврат фокуса](spec/30-ui-navigation.md): Начальный/возвращаемый focus и refresh restore | [LiveScreen.kt](../app-tv/src/main/java/app/iptvplayer/ui/LiveScreen.kt); [LiveNavigationTest.kt](../app-tv/src/testDebug/java/app/iptvplayer/LiveNavigationTest.kt) | Функциональная P0-приёмка на телефоне/forced-TV — PASS; физический TV отдельно | — (согласованный P0 scope закрыт) |
| UI-006 ✅ | [Сенсорное управление](spec/30-ui-navigation.md): Tap/swipe/long press и touch targets | [LiveParts.kt](../app-tv/src/main/java/app/iptvplayer/ui/LiveParts.kt); [LiveNavigationTest.kt](../app-tv/src/testDebug/java/app/iptvplayer/LiveNavigationTest.kt) | Функциональная P0-приёмка на телефоне/forced-TV — PASS; физический TV отдельно | — (согласованный P0 scope закрыт) |
| SET-001 ✅ | [Экран «Настройки»](spec/31-settings.md): Settings persistence и source/refresh/logo UI | [SettingsScreen.kt](../app-tv/src/main/java/app/iptvplayer/ui/SettingsScreen.kt); [SettingsPersistenceTest.kt](../core/src/test/java/app/iptvplayer/core/SettingsPersistenceTest.kt) | Нет открытого остатка текущей карточки | — (согласованный объём закрыт) |
| SET-002 ✅ | [Значения по умолчанию в одном месте](spec/31-settings.md): Единый Defaults ядра | [Defaults.kt](../core/src/main/java/app/iptvplayer/core/Defaults.kt); [MiscTest.kt](../core/src/test/java/app/iptvplayer/core/MiscTest.kt) | Нет открытого остатка текущей карточки | — (согласованный объём закрыт) |
| SET-003 ✅ | [О приложении](spec/31-settings.md): Версия пакета/ссылка/лицензии без QR | [SettingsScreen.kt](../app-tv/src/main/java/app/iptvplayer/ui/SettingsScreen.kt); [PlayerSettingsUiTest.kt](../app-tv/src/testDebug/java/app/iptvplayer/PlayerSettingsUiTest.kt) | Нет открытого остатка согласованных критериев | — (согласованный объём закрыт) |
| SET-004 ✅ | [Что нового](spec/31-settings.md): Общий changelog и update prompt | [MainActivity.kt](../app-tv/src/main/java/app/iptvplayer/MainActivity.kt); [ChangelogUiTest.kt](../app-tv/src/testDebug/java/app/iptvplayer/ChangelogUiTest.kt) | Нет открытого остатка принятого phone/host объёма | — (согласованный объём закрыт) |

### P1 — 39 функций

| ID / статус | Функция и реализация в main | Evidence: код; тестовый артефакт | Открытый остаток | Задача остатка |
| --- | --- | --- | --- | --- |
| SRC-008 ✅ | [Номера каналов и адрес телегида из M3U](spec/10-sources.md): tvg-chno и XMLTV URL из M3U | [M3uParser.kt](../core/src/main/java/app/iptvplayer/core/source/m3u/M3uParser.kt); [M3uParserTest.kt](../core/src/test/java/app/iptvplayer/core/source/m3u/M3uParserTest.kt); [прежняя приёмка, без повторного запуска](#итог-fervotv-34--02122026) | Нет открытого остатка по текущей карточке | — (согласованный объём закрыт) |
| LIVE-005 🟡 | [Список каналов строками](spec/11-live-tv.md): Строки, EPG, прогресс, значки; quality/country из явных M3U-тегов проходят модель и БД | [LiveParts.kt](../app-tv/src/main/java/app/iptvplayer/ui/LiveParts.kt); [PlaylistStoreTest.kt](../core/src/test/java/app/iptvplayer/core/db/PlaylistStoreTest.kt) ; [LiveBadgesUiTest.kt](../app-tv/src/testDebug/java/app/iptvplayer/LiveBadgesUiTest.kt); [P1_PHONE_LIVE](P1_PHONE_LIVE.md) | F47 phone forced-TV: фокус строк, CH± 1→11→1 и открытие плеера PASS. Остаток: Значки/EPG и минутное обновление этим методом не приняты; SRC-013–015/P4; читаемость physical TV | [FERVOTV-14](https://github.com/Divarion-D/FervoTV/issues/14) — только указанный остаток |
| LIVE-006 🟡 | [Окно предпросмотра](spec/11-live-tv.md): Delayed preview и fullscreen handoff без нового play | [LiveScreen.kt](../app-tv/src/main/java/app/iptvplayer/ui/LiveScreen.kt); [LiveNavigationTest.kt](../app-tv/src/testDebug/java/app/iptvplayer/LiveNavigationTest.kt); [P1_PHONE_LIVE](P1_PHONE_LIVE.md); [P1_LIVE_FOCUS](P1_LIVE_FOCUS.md) | F47 phone forced-TV: preview→fullscreen→Back с той же сессией/timeline и растущей позицией PASS; F44 host: текст на коротком экране PASS. Остаток: Звук/картинка человеком, быстрый scroll, toggle preview/sound, DL-009/P5 и physical TV не проверены | LIVE-006 — только указанный остаток |
| LIVE-007 🟡 | [Расписание канала рядом с превью](spec/11-live-tv.md): Расписание рядом с превью, меню, возврат фокуса в LiveScreen | [LiveScreen.kt](../app-tv/src/main/java/app/iptvplayer/ui/LiveScreen.kt); [GuideTest.kt](../core/src/test/java/app/iptvplayer/core/epg/GuideTest.kt); [P1_LIVE_FOCUS](P1_LIVE_FOCUS.md); [P1_PHONE_EPG](P1_PHONE_EPG.md) | F44 host: возврат к дубликату после reload и выход при timeout PASS; F49 phone forced-TV: Right→передача→Left на тот же канал PASS. Остаток: Все варианты меню/поверхностей, EPG-015/P4, CU-009/P5 и hardware не приняты | [FERVOTV-10](https://github.com/Divarion-D/FervoTV/issues/10) — только указанный остаток |
| LIVE-008 🟡 | [Избранные каналы](spec/11-live-tv.md): Избранное в строках/плитках, поиске/гиде/плеере; устойчивые ключи; общий reorder | [UserStore.kt](../core/src/main/java/app/iptvplayer/core/db/UserStore.kt); [LiveNavigationTest.kt](../app-tv/src/testDebug/java/app/iptvplayer/LiveNavigationTest.kt); [P1_PHONE_MANAGEMENT](P1_PHONE_MANAGEMENT.md) | F43 A1 phone touch: добавление избранного достигнуто; затем метод FAIL до refresh/reset. Остаток: Сохранность после refresh/reset не проверена; исправленный тест не запускался. Перенос между источниками, порядок избранного и physical TV отдельно | [FERVOTV-11](https://github.com/Divarion-D/FervoTV/issues/11) — только указанный остаток |
| LIVE-009 🟡 | [Номера каналов и набор цифрами](spec/11-live-tv.md): Номера и набор с OK/таймаутом/Back, интегрированные live-доработки | [PlayerScreen.kt](../app-tv/src/main/java/app/iptvplayer/ui/PlayerScreen.kt); [RemoteTest.kt](../core/src/test/java/app/iptvplayer/core/input/RemoteTest.kt); [P1_PHONE_LIVE](P1_PHONE_LIVE.md) | F47 phone forced-TV: цифра 3 + OK переключает канал PASS. Остаток: Таймаут/Back/многозначный набор не проверены; UI-013/P6 и аппаратный пульт отдельно | [FERVOTV-10](https://github.com/Divarion-D/FervoTV/issues/10) — только указанный остаток |
| LIVE-010 ✅ | [Служебные категории](spec/11-live-tv.md): Служебные категории и порог недавних | [UserStore.kt](../core/src/main/java/app/iptvplayer/core/db/UserStore.kt); [UserStoreTest.kt](../core/src/test/java/app/iptvplayer/core/db/UserStoreTest.kt); [прежняя приёмка, без повторного запуска](#итог-fervotv-34--02122026) | Нет открытого остатка по текущей карточке | — (согласованный объём закрыт) |
| LIVE-011 🟡 | [Контекстное меню канала](spec/11-live-tv.md): Меню канала, long press, избранное, подборки, управление и внешний плеер | [LiveScreen.kt](../app-tv/src/main/java/app/iptvplayer/ui/LiveScreen.kt); [LiveNavigationTest.kt](../app-tv/src/testDebug/java/app/iptvplayer/LiveNavigationTest.kt); [P1_PHONE_MANAGEMENT](P1_PHONE_MANAGEMENT.md) | F43 A1 phone touch: long press, Back и действия меню достигнуты; затем метод FAIL на обращении к Formats. Остаток: Полный management-маршрут не принят; архив/напоминания/запись/MV в P4–P5; physical TV отдельно | [FERVOTV-11](https://github.com/Divarion-D/FervoTV/issues/11) — только указанный остаток |
| LIVE-012 🟡 | [Скрытие и переименование](spec/11-live-tv.md): LiveManagementScreen: скрытие/переименование и атомарные диапазоны, вход из настроек | [UserStore.kt](../core/src/main/java/app/iptvplayer/core/db/UserStore.kt); [UserStoreTest.kt](../core/src/test/java/app/iptvplayer/core/db/UserStoreTest.kt) ; [LiveManagementScreen.kt](../app-tv/src/main/java/app/iptvplayer/ui/LiveManagementScreen.kt); [P1_PHONE_MANAGEMENT](P1_PHONE_MANAGEMENT.md) | F43 A1 phone touch: переименование/скрытие и исчезновение строки достигнуты; метод FAIL до refresh. Остаток: Сохранность после refresh/reset не проверена; категории/диапазоны целиком, PIN PROF-006/P5 и physical TV отдельно; прежний F11 host FAIL не переименован в PASS | [FERVOTV-11](https://github.com/Divarion-D/FervoTV/issues/11) — только указанный остаток |
| LIVE-013 🟡 | [Ручной порядок](spec/11-live-tv.md): Общий ReorderMode подключён к LiveScreen/Settings; черновик/Save/Back | [UserStore.kt](../core/src/main/java/app/iptvplayer/core/db/UserStore.kt); [UserStoreTest.kt](../core/src/test/java/app/iptvplayer/core/db/UserStoreTest.kt) ; [ReorderMode.kt](../app-tv/src/main/java/app/iptvplayer/ui/ReorderMode.kt); [P1_PHONE_MANAGEMENT](P1_PHONE_MANAGEMENT.md) | F43 A1 phone touch: метод FAIL при поиске Formats перед переносом; добавлена прокрутка к категории, без повторного device. Остаток: Перенос/Save/refresh/Back изменённого черновика на исправленном тесте не проверены; перестановка каналов/избранного и аппаратный пульт отдельно | [FERVOTV-11](https://github.com/Divarion-D/FervoTV/issues/11) — только указанный остаток |
| LIVE-014 🟡 | [Подборки пользователя](spec/11-live-tv.md): CRUD подборок, VideoPanels и ReorderMode | [LiveScreen.kt](../app-tv/src/main/java/app/iptvplayer/ui/LiveScreen.kt); [UserStoreTest.kt](../core/src/test/java/app/iptvplayer/core/db/UserStoreTest.kt); [P1_PHONE_MANAGEMENT](P1_PHONE_MANAGEMENT.md) | F43 A1 phone touch: создание именованной подборки достигнуто; затем метод FAIL до проверки состава после refresh/reset. Остаток: Сохранность состава не проверена; удаление из подборки, скрытие исходной категории, панель плеера и MV-001/P5 отдельно | [FERVOTV-11](https://github.com/Divarion-D/FervoTV/issues/11) — только указанный остаток |
| LIVE-015 🟡 | [Вернуть как в плейлисте](spec/11-live-tv.md): Transactional reset и список изменений, интегрированное управление | [UserStore.kt](../core/src/main/java/app/iptvplayer/core/db/UserStore.kt); [UserStoreTest.kt](../core/src/test/java/app/iptvplayer/core/db/UserStoreTest.kt); [P1_PHONE_MANAGEMENT](P1_PHONE_MANAGEMENT.md) | F43 A1 phone touch: метод FAIL до reset; добавлена прокрутка категорий, без повторного device. Остаток: Сквозной reset и сохранность правок на исправленном тесте не проверены; изоляция другого источника, перемещённые наружу элементы и hardware отдельно | [FERVOTV-11](https://github.com/Divarion-D/FervoTV/issues/11) — только указанный остаток |
| LIVE-016 ✅ | [Сортировка списка](spec/11-live-tv.md): Сортировка списка и сохранение выбора | [PlaylistStore.kt](../core/src/main/java/app/iptvplayer/core/db/PlaylistStore.kt); [UserStoreTest.kt](../core/src/test/java/app/iptvplayer/core/db/UserStoreTest.kt); [прежняя приёмка, без повторного запуска](#итог-fervotv-34--02122026) | Нет открытого остатка по текущей карточке | — (согласованный объём закрыт) |
| LIVE-017 ✅ | [Возврат туда, где был](spec/11-live-tv.md): Возврат списка/позиции/канала | [LiveScreen.kt](../app-tv/src/main/java/app/iptvplayer/ui/LiveScreen.kt); [LiveNavigationTest.kt](../app-tv/src/testDebug/java/app/iptvplayer/LiveNavigationTest.kt); [прежняя приёмка, без повторного запуска](#итог-fervotv-34--02122026) | Нет открытого остатка по текущей карточке | — (согласованный объём закрыт) |
| LIVE-018 🟡 | [Предыдущий канал](spec/11-live-tv.md): Recall и медиаклавиши в общей модели live/input; старые worktree не текущий остаток | [PlayerScreen.kt](../app-tv/src/main/java/app/iptvplayer/ui/PlayerScreen.kt); [RemoteTest.kt](../core/src/test/java/app/iptvplayer/core/input/RemoteTest.kt); [P1_PHONE_LIVE](P1_PHONE_LIVE.md) | F47 phone forced-TV: Recall 3→1→3 отличен от соседнего CH− PASS. Остаток: Межисточниковый Recall SRC-013–015/P4, native MediaPrevious и аппаратный пульт не проверены | [FERVOTV-10](https://github.com/Divarion-D/FervoTV/issues/10) — только указанный остаток |
| LIVE-019 ✅ | [Каналы и категории поверх видео](spec/11-live-tv.md): Панели каналов/категорий поверх видео | [VideoPanels.kt](../app-tv/src/main/java/app/iptvplayer/ui/VideoPanels.kt); [KeyActionTest.kt](../core/src/test/java/app/iptvplayer/core/input/KeyActionTest.kt); [прежняя приёмка, без повторного запуска](#итог-fervotv-34--02122026) | Нет открытого остатка по принятому phone-сценарию; physical TV не заявлен | — (согласованный объём закрыт) |
| LIVE-020 🟡 | [Недавние каналы поверх видео](spec/11-live-tv.md): Панель 30 недавних и время просмотра | [VideoPanels.kt](../app-tv/src/main/java/app/iptvplayer/ui/VideoPanels.kt); [GuideTest.kt](../core/src/test/java/app/iptvplayer/core/epg/GuideTest.kt); [P1_PHONE_LIVE](P1_PHONE_LIVE.md) | F47 phone forced-TV: seeded recent, D-pad по строкам, OK 2→1 и Back закрывает панель PASS. Остаток: Минутный порог, лимит 30, давность, удержание OK не проверены этим методом; CU-003/P4 и physical TV отдельно | LIVE-020 — только указанный остаток |
| LIVE-021 🟡 | [Листание страницами](spec/11-live-tv.md): Paging списков/групп/гида и общий экран управления | [LiveScreen.kt](../app-tv/src/main/java/app/iptvplayer/ui/LiveScreen.kt); [LiveNavigationTest.kt](../app-tv/src/testDebug/java/app/iptvplayer/LiveNavigationTest.kt); [P1_LIVE_FOCUS](P1_LIVE_FOCUS.md); [P1_PHONE_LIVE](P1_PHONE_LIVE.md); [P1_PHONE_MANAGEMENT](P1_PHONE_MANAGEMENT.md) | F44 host CH± PASS; F47 phone forced-TV: страницы списка 1→11→1, CH± плеера и Back к последнему каналу PASS. Остаток: Paging категорий/гида/управления целиком и длинные списки не приняты; MV-001/P5 и hardware отдельно | [FERVOTV-11](https://github.com/Divarion-D/FervoTV/issues/11) — только указанный остаток |
| LIVE-022 ✅ | [Сетка программы внутри раздела](spec/11-live-tv.md): Сетка гида внутри live с сохранением категории | [LiveScreen.kt](../app-tv/src/main/java/app/iptvplayer/ui/LiveScreen.kt); [GuideTest.kt](../core/src/test/java/app/iptvplayer/core/epg/GuideTest.kt); [прежняя приёмка, без повторного запуска](#итог-fervotv-34--02122026) | Нет открытого остатка по принятому phone-сценарию | — (согласованный объём закрыт) |
| EPG-001 🟡 | [Источники телегида XMLTV](spec/12-epg.md): EpgSettings: CRUD XMLTV, UA/расписание/сдвиг, статусы и атомарное сохранение | [EpgStore.kt](../core/src/main/java/app/iptvplayer/core/db/EpgStore.kt); [EpgStoreTest.kt](../core/src/test/java/app/iptvplayer/core/db/EpgStoreTest.kt) ; [EpgSettings.kt](../app-tv/src/main/java/app/iptvplayer/ui/EpgSettings.kt); [P1_EPG_HOST](P1_EPG_HOST.md); [P1_PHONE_EPG](P1_PHONE_EPG.md) | F45 host: CRUD/UA/расписание, gzip refresh и HTML-ошибка с сохранением старого гида PASS; F49 phone forced-TV: повторный импорт fixture PASS. Остаток: CRUD/UA/расписание и кнопка refresh через настройки на устройстве не проверены; F49 монтирует компоненты напрямую | [FERVOTV-12](https://github.com/Divarion-D/FervoTV/issues/12) — только указанный остаток |
| EPG-002 🟡 | [Телегид Xtream](spec/12-epg.md): LiveScreen запрашивает short EPG; Xtream XMLTV, cache/base64 | [Xtream.kt](../core/src/main/java/app/iptvplayer/core/source/xtream/Xtream.kt); [XtreamTest.kt](../core/src/test/java/app/iptvplayer/core/source/xtream/XtreamTest.kt); [P1_EPG_HOST](P1_EPG_HOST.md); [P1_PHONE_EPG](P1_PHONE_EPG.md) | F45 host и phone touch: synthetic short EPG PASS; F49 phone forced-TV: непустой/пустой/HTTP503, «Нет программы», base64/cooldown PASS; прежний F45 FAIL закрыт адресно. Остаток: Реальный разрешённый Xtream с непустым short EPG не проверен; physical TV отдельно | [FERVOTV-16](https://github.com/Divarion-D/FervoTV/issues/16) — только указанный остаток |
| EPG-003 🟡 | [Загрузка и хранение программы](spec/12-epg.md): Streaming XMLTV/gzip/Room и ограниченный performance harness | [Xmltv.kt](../core/src/main/java/app/iptvplayer/core/epg/Xmltv.kt); [XmltvTest.kt](../core/src/test/java/app/iptvplayer/core/epg/XmltvTest.kt); [P1_EPG_HOST](P1_EPG_HOST.md); [P1_PHONE_EPG](P1_PHONE_EPG.md) | F45 host: малая gzip fixture, фильтр каналов/1–14 дней, битая дата, атомарная замена и отклонение HTML/пустого ответа PASS; F49 малая device fixture PASS. Остаток: 300 МБ после распаковки (~30 МБ gzip)/50 тыс. каналов и кадры не приняты; F21 прежний FAIL сохранён, нагрузка через F32. Текущее хранение прошлого max(6 ч, архив) не подтверждает требуемое хранение прошлого только для архивных каналов; произвольное повреждение XML не равно битой дате | [FERVOTV-32](https://github.com/Divarion-D/FervoTV/issues/32) — нагрузка; [FERVOTV-21](https://github.com/Divarion-D/FervoTV/issues/21) — история FAIL |
| EPG-004 🟡 | [Привязка каналов к телегиду](spec/12-epg.md): EpgBindingDialog, автоматическая/ручная привязка и сохранность после refresh | [EpgStore.kt](../core/src/main/java/app/iptvplayer/core/db/EpgStore.kt); [EpgStoreTest.kt](../core/src/test/java/app/iptvplayer/core/db/EpgStoreTest.kt); [P1_EPG_HOST](P1_EPG_HOST.md); [P1_PHONE_EPG](P1_PHONE_EPG.md) | F45 host и компонентный phone touch/forced-TV: ручной приоритет/refresh/сброс PASS; F49 повторно проверил диалог, отмену и логотип. Остаток: Вход из меню целого приложения и все варианты нормализации/ID не приняты F49; профили PROF-001/P5 отдельно | [FERVOTV-13](https://github.com/Divarion-D/FervoTV/issues/13) — только указанный остаток |
| EPG-005 🟡 | [Автосопоставление и ручная привязка](spec/12-epg.md): EpgPendingReview: сомнительные пары, кандидаты, отмена/сброс и ручной выбор | [EpgMatch.kt](../core/src/main/java/app/iptvplayer/core/epg/EpgMatch.kt); [EpgMatchTest.kt](../core/src/test/java/app/iptvplayer/core/epg/EpgMatchTest.kt) ; [EpgBinding.kt](../app-tv/src/main/java/app/iptvplayer/ui/EpgBinding.kt); [P1_EPG_HOST](P1_EPG_HOST.md); [P1_PHONE_EPG](P1_PHONE_EPG.md) | F45 host: явный выбор/отмена, review/remount/refetch и актуализация кандидатов PASS; F49 phone forced-TV: ручной кандидат и логотип PASS. Остаток: Массовый подбор и возврат к review на устройстве не проверены; прежний host gate 400/5 с не повторялся и не является TV-замером | [FERVOTV-13](https://github.com/Divarion-D/FervoTV/issues/13) — только указанный остаток |
| EPG-006 🟡 | [Сейчас и далее](spec/12-epg.md): Текущая/следующая и детали на live/guide/player, Repository.airing | [LiveParts.kt](../app-tv/src/main/java/app/iptvplayer/ui/LiveParts.kt); [GuideTest.kt](../core/src/test/java/app/iptvplayer/core/epg/GuideTest.kt); [P1_LIVE_FOCUS](P1_LIVE_FOCUS.md); [P1_PHONE_EPG](P1_PHONE_EPG.md) | F44 host clock/tick PASS; F49 phone forced-TV: название/описание текущей передачи после refresh и synthetic short EPG PASS. Остаток: Все поверхности плеера и автоматическая смена передачи на устройстве не проверены | [FERVOTV-16](https://github.com/Divarion-D/FervoTV/issues/16) — только указанный остаток |
| EPG-007 🟡 | [Сдвиг времени телегида](spec/12-epg.md): Общий, источника и канала shift; EpgSettings и меню/диалог привязки | [EpgStore.kt](../core/src/main/java/app/iptvplayer/core/db/EpgStore.kt); [EpgStoreTest.kt](../core/src/test/java/app/iptvplayer/core/db/EpgStoreTest.kt) ; [EpgSettings.kt](../app-tv/src/main/java/app/iptvplayer/ui/EpgSettings.kt); [P1_EPG_HOST](P1_EPG_HOST.md); [P1_PHONE_EPG](P1_PHONE_EPG.md) | F45 host: приоритет канал→источник→общий, явный 0/наследование, шаг 15 и ±840 PASS; F49 phone forced-TV: +15 важнее общего +60, refresh/сброс PASS. Остаток: Общий/источника через UI, ±14 часов и наследование на устройстве не проверены; physical TV отдельно | [FERVOTV-12](https://github.com/Divarion-D/FervoTV/issues/12) — только указанный остаток |
| EPG-008 🟡 | [Сетка программы](spec/12-epg.md): Оконная сетка, сейчас, preview, нет данных | [GuideGrid.kt](../app-tv/src/main/java/app/iptvplayer/ui/GuideGrid.kt); [GuideTest.kt](../core/src/test/java/app/iptvplayer/core/epg/GuideTest.kt); [P1_LIVE_FOCUS](P1_LIVE_FOCUS.md); [P1_PHONE_EPG](P1_PHONE_EPG.md) | F44 host ActivityGuideClockTest PASS; F49 phone forced-TV: guide и детали, День/Завтра/Сейчас PASS. Остаток: Геометрия линии времени/видео, перекрытия и плавность на 1000 каналах не измерялись; physical TV отдельно | EPG-008 — только указанный остаток |
| EPG-009 🟡 | [Перемещение по сетке](spec/12-epg.md): DPAD/touch навигация и меню гида | [GuideGrid.kt](../app-tv/src/main/java/app/iptvplayer/ui/GuideGrid.kt); [GuideTest.kt](../core/src/test/java/app/iptvplayer/core/epg/GuideTest.kt); [P1_PHONE_EPG](P1_PHONE_EPG.md) | F49 phone forced-TV: Right в передачи сетки, Back к каналам PASS. Остаток: Долгий OK, touch-прокрутка/меню и проход разрыва не проверены; EPG-015/CU-002/P4, CU-009/P5 и hardware отдельно | EPG-009 — только указанный остаток |
| EPG-010 ✅ | [Инструменты сетки](spec/12-epg.md): День/сейчас/поиск/категории/match | [GuideGrid.kt](../app-tv/src/main/java/app/iptvplayer/ui/GuideGrid.kt); [EpgStoreTest.kt](../core/src/test/java/app/iptvplayer/core/db/EpgStoreTest.kt); [прежняя приёмка, без повторного запуска](#итог-fervotv-34--02122026); [F49: регрессия День/Завтра/Сейчас PASS](P1_PHONE_EPG.md) | Нет открытого остатка по принятому phone-сценарию | — (согласованный объём закрыт) |
| EPG-011 ✅ | [Окно видео в сетке](spec/12-epg.md): Тот же сеанс preview/fullscreen из гида | [LiveScreen.kt](../app-tv/src/main/java/app/iptvplayer/ui/LiveScreen.kt); [PlayerSessionTest.kt](../core/src/test/java/app/iptvplayer/core/player/PlayerSessionTest.kt); [прежняя приёмка, без повторного запуска](#итог-fervotv-34--02122026) | Нет открытого остатка по принятому phone-сценарию | — (согласованный объём закрыт) |
| UI-007 🟡 | [Боковое меню разделов](spec/30-ui-navigation.md): Rail и возврат в разделы; remote маршруты F22 phone forced-TV | [Sections.kt](../app-tv/src/main/java/app/iptvplayer/ui/Sections.kt); [LiveNavigationTest.kt](../app-tv/src/testDebug/java/app/iptvplayer/LiveNavigationTest.kt); [P1_PHONE_LIVE](P1_PHONE_LIVE.md) | F47 phone forced-TV: список→категории→rail→категории→та же строка PASS. Остаток: Остальные разделы и physical TV не приняты; прежний PlayerFocusUiTest FAIL относится к отдельному P3, а не новому Live PASS | [FERVOTV-30](https://github.com/Divarion-D/FervoTV/issues/30) — только указанный остаток |
| UI-009 ✅ | [Часы и дата](spec/30-ui-navigation.md): Часы/дата в шапке разделов | [LiveParts.kt](../app-tv/src/main/java/app/iptvplayer/ui/LiveParts.kt); [GuideTest.kt](../core/src/test/java/app/iptvplayer/core/epg/GuideTest.kt); [прежняя приёмка, без повторного запуска](#итог-fervotv-34--02122026) | Нет открытого остатка; в fullscreen часов нет по решению владельца | — (согласованный объём закрыт) |
| UI-010 🟡 | [Подсказки кнопок](spec/30-ui-navigation.md): Видимые подсказки кнопок по области фокуса | [LiveScreen.kt](../app-tv/src/main/java/app/iptvplayer/ui/LiveScreen.kt); [LiveNavigationTest.kt](../app-tv/src/testDebug/java/app/iptvplayer/LiveNavigationTest.kt); [P1_PHONE_LIVE](P1_PHONE_LIVE.md); [P1_PHONE_EPG](P1_PHONE_EPG.md) | F47 phone forced-TV: четыре пары клавиша/подсказка PASS; F49 вход/выход из передач PASS. Остаток: Полнота всех поверхностей и читаемость с TV-дистанции не приняты | [FERVOTV-16](https://github.com/Divarion-D/FervoTV/issues/16) — только указанный остаток |
| UI-011 🟡 | [Контекстные меню](spec/30-ui-navigation.md): Контекстные меню и доступные действия разделов | [Sheet.kt](../app-tv/src/main/java/app/iptvplayer/ui/Sheet.kt); [LiveNavigationTest.kt](../app-tv/src/testDebug/java/app/iptvplayer/LiveNavigationTest.kt); [P1_LIVE_FOCUS](P1_LIVE_FOCUS.md); [P1_PHONE_MANAGEMENT](P1_PHONE_MANAGEMENT.md) | F44 host: меню и focus PASS; F43 A1 phone touch: меню/Back достигнуты, затем FAIL до reset. Остаток: Полный management-маршрут не принят, исправленный тест не запускался; другие разделы, UI-013/P6 и physical TV отдельно | [FERVOTV-30](https://github.com/Divarion-D/FervoTV/issues/30) — только указанный остаток |
| UI-015 🟡 | [Индикатор фоновых задач](spec/30-ui-navigation.md): Общий статус фонового импорта, счётчик/indeterminate и итог | [LiveParts.kt](../app-tv/src/main/java/app/iptvplayer/ui/LiveParts.kt); [PlaylistStoreTest.kt](../core/src/test/java/app/iptvplayer/core/db/PlaylistStoreTest.kt); [P1_BACKGROUND_CHECK](P1_BACKGROUND_CHECK.md) | F46 host App→штатный refresh: Running(0), indeterminate без процентов, Done и итоговая плашка PASS. Остаток: Длительность итоговой плашки и большие импорты/кадры не измерялись; прежний нагрузочный FAIL сохранён | [FERVOTV-31](https://github.com/Divarion-D/FervoTV/issues/31) — только указанный остаток |
| UI-016 🟡 | [Состояние сети](spec/30-ui-navigation.md): Ожидание сети без busy, ручной/плановый refresh и сохранение каталога | [Online.kt](../core/src/main/java/app/iptvplayer/core/net/Online.kt); [PlaylistRefreshTest.kt](../core/src/test/java/app/iptvplayer/core/model/PlaylistRefreshTest.kt); [P1_BACKGROUND_CHECK](P1_BACKGROUND_CHECK.md) | F46 host App с синтетическим connectivity: offline без busy, HTTP503 сохраняет каталог, reconnect делает один refresh PASS. Остаток: Системный ConnectivityManager/offline на устройстве и сообщение при запуске потока без сети не проверены | [FERVOTV-31](https://github.com/Divarion-D/FervoTV/issues/31) — только указанный остаток |
| SET-011 ✅ | [Списки и навигация](spec/31-settings.md): Запоминание разделов/категорий/элементов | [LiveScreen.kt](../app-tv/src/main/java/app/iptvplayer/ui/LiveScreen.kt); [LiveNavigationTest.kt](../app-tv/src/testDebug/java/app/iptvplayer/LiveNavigationTest.kt); [прежняя приёмка, без повторного запуска](#итог-fervotv-34--02122026) | Нет открытого остатка реализации; VOD использует LibraryScreen | — (согласованный объём закрыт) |
| BAK-011 ✅ | [Файл настроек (ранняя копия)](spec/32-backup-sync-updates.md): Валидированный settings backup/restore | [SettingsFile.kt](../core/src/main/java/app/iptvplayer/core/backup/SettingsFile.kt); [SettingsFileTest.kt](../core/src/test/java/app/iptvplayer/core/backup/SettingsFileTest.kt); [прежняя приёмка, без повторного запуска](#итог-fervotv-34--02122026) | Нет открытого остатка текущей карточки; не полная backup-функция P5 | — (согласованный объём закрыт) |
| UI-022 ✅ | [Языки интерфейса](spec/30-ui-navigation.md): RU/EN и смена языка | [Language.kt](../app-tv/src/main/java/app/iptvplayer/Language.kt); [StreamDetailsUiTest.kt](../app-tv/src/testDebug/java/app/iptvplayer/StreamDetailsUiTest.kt); [прежняя приёмка, без повторного запуска](#итог-fervotv-34--02122026) | Нет открытого остатка согласованного объёма; pre-13/RTL не заявлены принятыми | — (согласованный объём закрыт) |

### P2 — 33 функций

| ID / статус | Функция и реализация в main | Evidence: код; тестовый артефакт | Открытый остаток | Задача остатка |
| --- | --- | --- | --- | --- |
| SRC-010 ✅ | [Фильмы и сериалы из M3U](spec/10-sources.md): Разделение M3U live/movie/series | [M3uParser.kt](../core/src/main/java/app/iptvplayer/core/source/m3u/M3uParser.kt); [LibraryStoreTest.kt](../core/src/test/java/app/iptvplayer/core/db/LibraryStoreTest.kt) | Нет открытого остатка по текущей карточке | — (согласованный объём закрыт) |
| SRC-011 🟡 | [Фильмы и сериалы Xtream](spec/10-sources.md): Xtream library/info/episodes | [XtreamLibrary.kt](../core/src/main/java/app/iptvplayer/core/source/xtream/XtreamLibrary.kt); [XtreamLibraryTest.kt](../core/src/test/java/app/iptvplayer/core/source/xtream/XtreamLibraryTest.kt) | Совместимый реальный VOD и продолжение, device-маршрут | SRC-011 — только указанный остаток |
| SRC-012 🟡 | [Распознавание Xtream в M3U-ссылке](spec/10-sources.md): Распознавание get.php с fallback M3U | [Repository.kt](../core/src/main/java/app/iptvplayer/core/Repository.kt); [XtreamTest.kt](../core/src/test/java/app/iptvplayer/core/source/xtream/XtreamTest.kt) | Реальная ссылка провайдера | SRC-012 — только указанный остаток |
| SRC-016 🟡 | [Импорт в фоне](spec/10-sources.md): Фоновая library и счётчики импорта | [Repository.kt](../core/src/main/java/app/iptvplayer/core/Repository.kt); [LibraryStoreTest.kt](../core/src/test/java/app/iptvplayer/core/db/LibraryStoreTest.kt) | Большой первый импорт и «Продолжить в фоне» на устройстве | SRC-016 — только указанный остаток |
| VOD-001 🟡 | [Разделы «Фильмы» и «Сериалы»](spec/14-vod-series.md): LibraryScreen: grid/list, paging, категории и управление | [LibraryScreen.kt](../app-tv/src/main/java/app/iptvplayer/ui/LibraryScreen.kt); [LibraryStoreTest.kt](../core/src/test/java/app/iptvplayer/core/db/LibraryStoreTest.kt) | 150k VOD на устройстве не приняты: F17 small кадровый FAIL; hardware отдельно | [FERVOTV-21](https://github.com/Divarion-D/FervoTV/issues/21) — только указанный остаток |
| VOD-002 🟡 | [Постеры сеткой или списком](spec/14-vod-series.md): Постеры/список и сохранение вида | [VodParts.kt](../app-tv/src/main/java/app/iptvplayer/ui/VodParts.kt); [LibraryStoreTest.kt](../core/src/test/java/app/iptvplayer/core/db/LibraryStoreTest.kt) | Длительность до начала просмотра при отсутствии данных провайдера | VOD-002 — только указанный остаток |
| VOD-003 ✅ | [Сортировка каталога](spec/14-vod-series.md): Provider/name/date/year/rating сортировка | [LibraryStore.kt](../core/src/main/java/app/iptvplayer/core/db/LibraryStore.kt); [LibraryStoreTest.kt](../core/src/test/java/app/iptvplayer/core/db/LibraryStoreTest.kt) | Нет открытого остатка по текущей карточке | — (согласованный объём закрыт) |
| VOD-004 🟡 | [Карточка фильма](spec/14-vod-series.md): Карточка, provider details, resume, favorite | [VodPages.kt](../app-tv/src/main/java/app/iptvplayer/ui/VodPages.kt); [LibraryStoreTest.kt](../core/src/test/java/app/iptvplayer/core/db/LibraryStoreTest.kt) | Download DL-001/P5; TMDB/trailer META-004–005/P6 | VOD-004 — только указанный остаток |
| VOD-005 🟡 | [Страница сериала](spec/14-vod-series.md): Сезоны/эпизоды, меню, grid/list и сохранение сезона; reorder | [VodPages.kt](../app-tv/src/main/java/app/iptvplayer/ui/VodPages.kt); [XtreamLibraryTest.kt](../core/src/test/java/app/iptvplayer/core/source/xtream/XtreamLibraryTest.kt) | F18/F20 подтверждают выбранные маршруты; загрузка DL-001/P5 и physical TV не приняты | [FERVOTV-18](https://github.com/Divarion-D/FervoTV/issues/18) — только указанный остаток |
| VOD-006 ✅ | [Порядок эпизодов и скрытие просмотренных](spec/14-vod-series.md): Порядок и скрытие просмотренных эпизодов | [LibraryUser.kt](../core/src/main/java/app/iptvplayer/core/db/LibraryUser.kt); [LibraryStoreTest.kt](../core/src/test/java/app/iptvplayer/core/db/LibraryStoreTest.kt) | Нет открытого остатка по текущей карточке; профили PROF-001/P5 отдельно | — (согласованный объём закрыт) |
| VOD-007 🟡 | [Чистые названия](spec/14-vod-series.md): Очистка названий и fallback эпизода | [Titles.kt](../core/src/main/java/app/iptvplayer/core/source/Titles.kt); [TitlesTest.kt](../core/src/test/java/app/iptvplayer/core/source/TitlesTest.kt) | Названия TMDB META-004/P6 | VOD-007 — только указанный остаток |
| VOD-008 ✅ | [Отметки просмотра](spec/14-vod-series.md): Отметки, прогресс и ручная смена watched | [LibraryUser.kt](../core/src/main/java/app/iptvplayer/core/db/LibraryUser.kt); [LibraryStoreTest.kt](../core/src/test/java/app/iptvplayer/core/db/LibraryStoreTest.kt) | Нет открытого остатка по текущей карточке | — (согласованный объём закрыт) |
| VOD-009 ✅ | [Автопродолжение следующей серии](spec/14-vod-series.md): Auto-next/countdown через сезоны и specials | [VodPlayer.kt](../app-tv/src/main/java/app/iptvplayer/ui/VodPlayer.kt); [WatchingTest.kt](../core/src/test/java/app/iptvplayer/core/model/WatchingTest.kt) | Нет открытого остатка VOD; CU-006/P4 расширяет на архив | — (согласованный объём закрыт) |
| VOD-010 ✅ | [Продолжение с места](spec/14-vod-series.md): Resume policy, периодическое сохранение | [VodPlayer.kt](../app-tv/src/main/java/app/iptvplayer/ui/VodPlayer.kt); [WatchingTest.kt](../core/src/test/java/app/iptvplayer/core/model/WatchingTest.kt) | Нет открытого остатка по текущей карточке | — (согласованный объём закрыт) |
| VOD-011 🟡 | [Избранное и скрытие в видеотеке](spec/14-vod-series.md): LibraryUser: избранное/скрытие, служебные категории, Home/Search | [LibraryScreen.kt](../app-tv/src/main/java/app/iptvplayer/ui/LibraryScreen.kt); [HomeTest.kt](../core/src/test/java/app/iptvplayer/core/home/HomeTest.kt) | F20 phone/forced-TV hide/search/home и удаление favorite PASS; полнота всех поверхностей и TV не приняты | [FERVOTV-20](https://github.com/Divarion-D/FervoTV/issues/20) — только указанный остаток |
| VOD-012 🟡 | [Управление категориями видеотеки](spec/14-vod-series.md): Управление LibraryScreen, категории/подборки, общий ReorderMode; черновик до 2000 | [LibraryScreen.kt](../app-tv/src/main/java/app/iptvplayer/ui/LibraryScreen.kt); [LibraryStoreTest.kt](../core/src/test/java/app/iptvplayer/core/db/LibraryStoreTest.kt) ; [LibraryManagementUiTest.kt](../app-tv/src/testDebug/java/app/iptvplayer/LibraryManagementUiTest.kt) | host F18 назначенный Save/Back PASS; полный device management и TV не приняты | [FERVOTV-18](https://github.com/Divarion-D/FervoTV/issues/18) — только указанный остаток |
| VOD-013 🟡 | [Меню фильма и сериала](spec/14-vod-series.md): Контекстное меню, управление, grid/list и reorder | [LibraryScreen.kt](../app-tv/src/main/java/app/iptvplayer/ui/LibraryScreen.kt); [LibraryStoreTest.kt](../core/src/test/java/app/iptvplayer/core/db/LibraryStoreTest.kt) | F20 часть device меню PASS; download DL-001/P5, metadata META-005/P6, полный TV не принят | [FERVOTV-18](https://github.com/Divarion-D/FervoTV/issues/18) — только указанный остаток |
| HOME-001 🟡 | [Главный экран](spec/16-home-search-history.md): Lazy Home и текущий source, сохранение возврата | [HomeScreen.kt](../app-tv/src/main/java/app/iptvplayer/ui/HomeScreen.kt); [HomeTest.kt](../core/src/test/java/app/iptvplayer/core/home/HomeTest.kt) | F20 выбранные phone/forced-TV переходы PASS; все layouts/focus и hardware не приняты | [FERVOTV-20](https://github.com/Divarion-D/FervoTV/issues/20) — только указанный остаток |
| HOME-002 🟡 | [Недосмотренное](spec/16-home-search-history.md): Continue из Home/карточки/истории с настоящим синтетическим VOD | [Home.kt](../core/src/main/java/app/iptvplayer/core/home/Home.kt); [HomeTest.kt](../core/src/test/java/app/iptvplayer/core/home/HomeTest.kt) | F20 resume PASS в обоих режимах; реальный provider VOD и physical TV отдельно | [FERVOTV-20](https://github.com/Divarion-D/FervoTV/issues/20) — только указанный остаток |
| HOME-003 🟡 | [Ряды избранного](spec/16-home-search-history.md): Ряды избранного, переходы и мини-гид | [HomeScreen.kt](../app-tv/src/main/java/app/iptvplayer/ui/HomeScreen.kt); [HomeTest.kt](../core/src/test/java/app/iptvplayer/core/home/HomeTest.kt) | F20 удаление/переходы частично PASS; полный маршрут всех рядов/пульт hardware не принят | [FERVOTV-20](https://github.com/Divarion-D/FervoTV/issues/20) — только указанный остаток |
| HOME-004 🟡 | [Недавние каналы](spec/16-home-search-history.md): Настраиваемый ряд недавних | [Home.kt](../core/src/main/java/app/iptvplayer/core/home/Home.kt); [HomeTest.kt](../core/src/test/java/app/iptvplayer/core/home/HomeTest.kt) | Device-проверка начальной видимости | HOME-004 — только указанный остаток |
| HOME-005 🟡 | [Настройка главной](spec/16-home-search-history.md): Порядок/видимость и settings-file текущего source | [SettingsScreen.kt](../app-tv/src/main/java/app/iptvplayer/ui/SettingsScreen.kt); [HomeTest.kt](../core/src/test/java/app/iptvplayer/core/home/HomeTest.kt) | F20 synthetic settings restore PASS; полный UI/hardware и профили PROF-001/P5 отдельно | [FERVOTV-20](https://github.com/Divarion-D/FervoTV/issues/20) — только указанный остаток |
| HOME-006 🟡 | [Быстрое продолжение](spec/16-home-search-history.md): Прямое продолжение с позиции и сохранение сессии | [Home.kt](../core/src/main/java/app/iptvplayer/core/home/Home.kt); [HomeTest.kt](../core/src/test/java/app/iptvplayer/core/home/HomeTest.kt) | F20 synthetic resume/background/rotation PASS; реальный provider и hardware отдельно | [FERVOTV-20](https://github.com/Divarion-D/FervoTV/issues/20) — только указанный остаток |
| HOME-007 🟡 | [Общий поиск](spec/16-home-search-history.md): FTS каналов/VOD/EPG и фильтры | [Search.kt](../core/src/main/java/app/iptvplayer/core/search/Search.kt); [SearchTest.kt](../core/src/test/java/app/iptvplayer/core/search/SearchTest.kt) | F20 три типа/Back PASS обоих режимов; F17 small кадровый FAIL; масштаб/широкий экран не приняты | [FERVOTV-20](https://github.com/Divarion-D/FervoTV/issues/20) — только указанный остаток |
| HOME-008 🟡 | [Фильтры результатов](spec/16-home-search-history.md): Мультивыбор типов/счётчики и пустой выбор | [SearchScreen.kt](../app-tv/src/main/java/app/iptvplayer/ui/SearchScreen.kt); [SearchTest.kt](../core/src/test/java/app/iptvplayer/core/search/SearchTest.kt) | F20 три типа PASS; лимит EPG 500 и полнота device-матрицы остаются | [FERVOTV-20](https://github.com/Divarion-D/FervoTV/issues/20) — только указанный остаток |
| HOME-009 🟡 | [Поиск по программе передач](spec/16-home-search-history.md): FTS EPG, время, переход к передаче | [EpgStore.kt](../core/src/main/java/app/iptvplayer/core/db/EpgStore.kt); [EpgStoreTest.kt](../core/src/test/java/app/iptvplayer/core/db/EpgStoreTest.kt) | F20 synthetic поиск программ PASS; полный реальный EPG-маршрут не принят F10 | [FERVOTV-20](https://github.com/Divarion-D/FervoTV/issues/20) — только указанный остаток |
| HOME-010 🟡 | [Правила совпадения](spec/16-home-search-history.md): Общая нормализация и префиксы слов | [Search.kt](../core/src/main/java/app/iptvplayer/core/search/Search.kt); [SearchTest.kt](../core/src/test/java/app/iptvplayer/core/search/SearchTest.kt) | F20 проверил выбранные поисковые запросы; полная матрица совпадений UI/device не подтверждена | [FERVOTV-20](https://github.com/Divarion-D/FervoTV/issues/20) — только указанный остаток |
| HOME-011 🟡 | [Пустой поиск](spec/16-home-search-history.md): Запросы/очистка и продолжение текущего source | [SearchScreen.kt](../app-tv/src/main/java/app/iptvplayer/ui/SearchScreen.kt); [SearchTest.kt](../core/src/test/java/app/iptvplayer/core/search/SearchTest.kt) | F20 Back очищает запрос; полный delete/clear сохранённых запросов не подтверждён; профили PROF-001/P5 | [FERVOTV-20](https://github.com/Divarion-D/FervoTV/issues/20) — только указанный остаток |
| HOME-012 🟡 | [Переход к найденному](spec/16-home-search-history.md): Переходы/возврат в Search с сохранением контекста | [SearchScreen.kt](../app-tv/src/main/java/app/iptvplayer/ui/SearchScreen.kt); [LiveNavigationTest.kt](../app-tv/src/testDebug/java/app/iptvplayer/LiveNavigationTest.kt) | F20 выбранные переходы PASS, F22 library/search remote PASS; все типы/focus не приняты | [FERVOTV-20](https://github.com/Divarion-D/FervoTV/issues/20) — только указанный остаток |
| HOME-013 🟡 | [История просмотра](spec/16-home-search-history.md): История VOD/каналов, resume/remove/clear | [MoreScreen.kt](../app-tv/src/main/java/app/iptvplayer/ui/MoreScreen.kt); [HomeTest.kt](../core/src/test/java/app/iptvplayer/core/home/HomeTest.kt) | F20 resume/remove PASS обоих режимов; clear/all types не подтверждены; лимит VOD 500, профили P5 | [FERVOTV-20](https://github.com/Divarion-D/FervoTV/issues/20) — только указанный остаток |
| HOME-014 🟡 | [Экран избранного](spec/16-home-search-history.md): Общий экран favorite, фильтры, удаление и перемещение | [MoreScreen.kt](../app-tv/src/main/java/app/iptvplayer/ui/MoreScreen.kt); [HomeTest.kt](../core/src/test/java/app/iptvplayer/core/home/HomeTest.kt) | F20 удаление favorite PASS обоих режимов; все типы/order/TV не приняты | [FERVOTV-20](https://github.com/Divarion-D/FervoTV/issues/20) — только указанный остаток |
| UI-012 🟡 | [Экран «Ещё»](spec/30-ui-navigation.md): More и возврат; remoteKeys без перехвата обычного OK | [MoreScreen.kt](../app-tv/src/main/java/app/iptvplayer/ui/MoreScreen.kt); [HomeTest.kt](../core/src/test/java/app/iptvplayer/core/home/HomeTest.kt) | F22 Design More host PASS, phone remote PASS; human visual/physical TV и будущие DL/MV/BAK открыты | [FERVOTV-30](https://github.com/Divarion-D/FervoTV/issues/30) — только указанный остаток |
| SET-005 🟡 | [Группы настроек с пояснениями](spec/31-settings.md): Группы и страницы справки RU/EN для существующих настроек, D-pad scroll/Back | [SettingsScreen.kt](../app-tv/src/main/java/app/iptvplayer/ui/SettingsScreen.kt); [PlayerSettingsUiTest.kt](../app-tv/src/testDebug/java/app/iptvplayer/PlayerSettingsUiTest.kt) | F19 host5 PASS; полнота двухпанельных inline choices и human visual не приняты | [FERVOTV-19](https://github.com/Divarion-D/FervoTV/issues/19) — только указанный остаток |

### P3 — 28 функций

| ID / статус | Функция и реализация в main | Evidence: код; тестовый артефакт | Открытый остаток | Задача остатка |
| --- | --- | --- | --- | --- |
| SRC-009 🟡 | [Заголовки запросов для потоков](spec/10-sources.md): SetupScreen/Source/Repository: item → source → default UA/Referer; ExoHeadersTest | [Repository.kt](../core/src/main/java/app/iptvplayer/core/Repository.kt); [ExoHeadersTest.kt](../core/src/test/java/app/iptvplayer/core/player/ExoHeadersTest.kt) | полный source-import→403 endpoint device не подтверждён; hardware отдельно | [FERVOTV-23](https://github.com/Divarion-D/FervoTV/issues/23) — только указанный остаток |
| PLR-005 🟡 | [Запасные варианты и время отказа](spec/15-player.md): Deadline/backoff/formats и память live format | [ExoEngine.kt](../core/src/main/java/app/iptvplayer/core/player/ExoEngine.kt); [ExoRecoveryTest.kt](../core/src/test/java/app/iptvplayer/core/player/ExoRecoveryTest.kt) | Второй engine PLR-017/018, предложение сменить при dropped frames | PLR-005 — только указанный остаток |
| PLR-006 🟡 | [Восстановление при обрыве](spec/15-player.md): Retry-After, reconnect, bounded stall | [ExoEngine.kt](../core/src/main/java/app/iptvplayer/core/player/ExoEngine.kt); [ExoRecoveryTest.kt](../core/src/test/java/app/iptvplayer/core/player/ExoRecoveryTest.kt) | Последний кадр/индикация/полная сеть на hardware | PLR-006 — только указанный остаток |
| PLR-007 ✅ | [Панель управления](spec/15-player.md): Live/VOD panel, tracks/quality/favorite/transport | [PlayerTools.kt](../app-tv/src/main/java/app/iptvplayer/ui/PlayerTools.kt); [VodControlsTest.kt](../app-tv/src/testDebug/java/app/iptvplayer/VodControlsTest.kt) | Физический пульт и все переходы; host artifact не полная приёмка | PLR-007 — только указанный остаток |
| PLR-008 ✅ | [Аудиодорожки](spec/15-player.md): Выбор аудиодорожек и сведения | [ExoEngine.kt](../core/src/main/java/app/iptvplayer/core/player/ExoEngine.kt); [PlayerSessionTest.kt](../core/src/test/java/app/iptvplayer/core/player/PlayerSessionTest.kt) | Нет открытого остатка AAC ru/en, physical TV принят 03.11; DTS отдельно | — (согласованный объём закрыт) |
| PLR-009 🟡 | [Встроенные субтитры](spec/15-player.md): SubtitleView, track selection/Off | [SubtitleOverlay.kt](../app-tv/src/main/java/app/iptvplayer/ui/SubtitleOverlay.kt); [SubtitlePickerUiTest.kt](../app-tv/src/testDebug/java/app/iptvplayer/SubtitlePickerUiTest.kt) | Реальный текст, PGS/VobSub/DVB/CEA и TV | PLR-009 — только указанный остаток |
| PLR-010 ✅ | [Оформление субтитров](spec/15-player.md): Appearance, live example, сохранение | [SettingsScreen.kt](../app-tv/src/main/java/app/iptvplayer/ui/SettingsScreen.kt); [PlayerSettingsUiTest.kt](../app-tv/src/testDebug/java/app/iptvplayer/PlayerSettingsUiTest.kt) | Нет открытого остатка реализации Exo; другой engine после PLR-017 | — (согласованный объём закрыт) |
| PLR-011 🟡 | [Субтитры из файла и синхронизация](spec/15-player.md): SAF MIME и runtime SRT/WebVTT offset без play/prepare/seek; меню ±500/reset | [PlayerTools.kt](../app-tv/src/main/java/app/iptvplayer/ui/PlayerTools.kt); [SubtitlePickerUiTest.kt](../app-tv/src/testDebug/java/app/iptvplayer/SubtitlePickerUiTest.kt) | F29 cue и F22 remote offset PASS; системный grant/reopen F40 FAIL, USB/TV/embedded formats не приняты | [FERVOTV-40](https://github.com/Divarion-D/FervoTV/issues/40) — только указанный остаток |
| PLR-012 🟡 | [FFmpeg-аудио для ExoPlayer](spec/15-player.md): Bundled FFmpeg audio, сохранённый toggle | [ExoEngine.kt](../core/src/main/java/app/iptvplayer/core/player/ExoEngine.kt); [ExoRecoveryTest.kt](../core/src/test/java/app/iptvplayer/core/player/ExoRecoveryTest.kt) | TV audible DTS/TrueHD/AC3 и матрица маршрутов; phone PCM не acoustic PASS | PLR-012 — только указанный остаток |
| PLR-013 🟡 | [Предпочитаемые языки](spec/15-player.md): Preferred languages и per-item manual/Off memory | [Playback.kt](../core/src/main/java/app/iptvplayer/core/player/Playback.kt); [PlayerMemoryTest.kt](../core/src/test/java/app/iptvplayer/core/player/PlayerMemoryTest.kt) | Original language по TMDB META-004/P6 | PLR-013 — только указанный остаток |
| PLR-014 🟡 | [Объёмный звук](spec/15-player.md): Auto/Stereo в settings/engine, stereo-track policy и безопасные PCM-ограничения | [ExoEngine.kt](../core/src/main/java/app/iptvplayer/core/player/ExoEngine.kt); [AudioEffectsProcessorTest.kt](../core/src/test/java/app/iptvplayer/core/player/AudioEffectsProcessorTest.kt) ; [DisplayPolicyTest.kt](../core/src/test/java/app/iptvplayer/core/player/DisplayPolicyTest.kt) | Не реализованы отдельный режим «Многоканальный», переключатель Dolby/DTS passthrough и полный fallback при тишине/повторных underrun; Stereo выбирает существующую дорожку до 2 каналов и не гарантирует downmix. Сначала отдельная разработка PLR-014 по назначению арбитра, затем аппаратная приёмка F32 | Разработка PLR-014 — назначение арбитра в [HUMAN.md](https://github.com/Divarion-D/FervoTV/blob/6fff232f11f62e9c88419917798fae0ee07bddc2/.task-conveyor/task/HUMAN.md); затем [FERVOTV-32](https://github.com/Divarion-D/FervoTV/issues/32) manual |
| PLR-015 ✅ | [Громкость и обработка звука](spec/15-player.md): PCM gain/limiter/night normalization | [AudioEffectsProcessor.kt](../core/src/main/java/app/iptvplayer/core/player/AudioEffectsProcessor.kt); [AudioEffectsProcessorTest.kt](../core/src/test/java/app/iptvplayer/core/player/AudioEffectsProcessorTest.kt) | Нет открытого остатка PCM; encoded passthrough не принимается | — (согласованный объём закрыт) |
| PLR-016 🟡 | [Синхронизация звука](spec/15-player.md): PCM AudioProcessor delay и per-item memory | [AudioDelayProcessor.kt](../core/src/main/java/app/iptvplayer/core/player/AudioDelayProcessor.kt); [AudioDelayProcessorTest.kt](../core/src/test/java/app/iptvplayer/core/player/AudioDelayProcessorTest.kt) | Реальные output routes, Bluetooth/HDMI, passthrough | PLR-016 — только указанный остаток |
| PLR-017 ⬜ | [Смена движка для элемента](spec/15-player.md): Есть интерфейс, реализации второго engine нет | [Playback.kt](../core/src/main/java/app/iptvplayer/core/player/Playback.kt); [PlayerSessionTest.kt](../core/src/test/java/app/iptvplayer/core/player/PlayerSessionTest.kt) | Решение о backend/ABI/лицензиях/DRM и реализация; тест интерфейса не второй engine | PLR-017 — только указанный остаток |
| PLR-018 ⬜ | [Порядок движков](spec/15-player.md): Список исполнимых engines ограничен Exo | [Playback.kt](../core/src/main/java/app/iptvplayer/core/player/Playback.kt); [PlayerMemoryTest.kt](../core/src/test/java/app/iptvplayer/core/player/PlayerMemoryTest.kt) | Второй backend PLR-017 и порядок/ограничения; хранилище выбора не backend | PLR-018 — только указанный остаток |
| PLR-019 ✅ | [Защищённые потоки (DRM)](spec/15-player.md): Widevine/ClearKey/inline, запрет external для DRM | [ExoEngine.kt](../core/src/main/java/app/iptvplayer/core/player/ExoEngine.kt); [M3uParserTest.kt](../core/src/test/java/app/iptvplayer/core/source/m3u/M3uParserTest.kt) | Реальная license/Widevine level на hardware; статус реализации сохранён | PLR-019 — только указанный остаток |
| PLR-020 ✅ | [Определение контейнера по ответу](spec/15-player.md): Content-Type и bounded format fallback | [ExoEngine.kt](../core/src/main/java/app/iptvplayer/core/player/ExoEngine.kt); [ExoRecoveryTest.kt](../core/src/test/java/app/iptvplayer/core/player/ExoRecoveryTest.kt) | Повтор реального DASH без расширения на TV; статус реализации сохранён | PLR-020 — только указанный остаток |
| PLR-021 🟡 | [Буферизация и сеть](spec/15-player.md): Buffer/timeouts/retries persisted | [Repository.kt](../core/src/main/java/app/iptvplayer/core/Repository.kt); [SettingsPersistenceTest.kt](../core/src/test/java/app/iptvplayer/core/SettingsPersistenceTest.kt) | Per-source override SET-010/P4 | PLR-021 — только указанный остаток |
| PLR-022 🟡 | [Качество и декодирование](spec/15-player.md): Decoder capability/software-audio retry, UHD software guard и quality; tunneling off | [ExoEngine.kt](../core/src/main/java/app/iptvplayer/core/player/ExoEngine.kt); [PlayerSessionTest.kt](../core/src/test/java/app/iptvplayer/core/player/PlayerSessionTest.kt) ; [DecoderPolicy.kt](../core/src/main/java/app/iptvplayer/core/player/DecoderPolicy.kt) | безопасный tunneling pipeline F37 и hardware manual F32 открыты | [FERVOTV-37](https://github.com/Divarion-D/FervoTV/issues/37) — только указанный остаток |
| PLR-023 🟡 | [Частота кадров и разрешение экрана](spec/15-player.md): Выбор supportedModes API23+, bounded pause default off, restore при detach | [ExoEngine.kt](../core/src/main/java/app/iptvplayer/core/player/ExoEngine.kt); [VideoDetailsTest.kt](../core/src/test/java/app/iptvplayer/core/player/VideoDetailsTest.kt) | API25 и UI cases PASS F22-W3; автоматическое совпадение разрешения и реальная смена TV mode не приняты F32 | [FERVOTV-32](https://github.com/Divarion-D/FervoTV/issues/32) — только указанный остаток |
| PLR-024 ✅ | [Сведения о потоке](spec/15-player.md): Metrics/decoder/HDR input/buffer/safe URL | [PlayerTools.kt](../app-tv/src/main/java/app/iptvplayer/ui/PlayerTools.kt); [StreamDetailsUiTest.kt](../app-tv/src/testDebug/java/app/iptvplayer/StreamDetailsUiTest.kt) | Реальный HDR/display output; статус реализации не аппаратный PASS | PLR-024 — только указанный остаток |
| PLR-025 🟡 | [Журнал ошибок](spec/15-player.md): SAF CreateDocument export с redaction URL/headers/JSON и feedback | [PlaybackLog.kt](../core/src/main/java/app/iptvplayer/core/player/PlaybackLog.kt); [PlaybackLogTest.kt](../core/src/test/java/app/iptvplayer/core/player/PlaybackLogTest.kt) ; [LogExportUiTest.kt](../app-tv/src/testDebug/java/app/iptvplayer/LogExportUiTest.kt) | F26 host3 PASS; live last-crash/verbose и реальный DocumentsProvider export не проверены | [FERVOTV-26](https://github.com/Divarion-D/FervoTV/issues/26) — только указанный остаток |
| PLR-026 🟡 | [Картинка в картинке и плеер в углу](spec/15-player.md): Общий corner/PiP; размер/угол и backup; восстановление живой видеоповерхности | [NowPlaying.kt](../app-tv/src/main/java/app/iptvplayer/ui/NowPlaying.kt); [PlayerSessionTest.kt](../core/src/test/java/app/iptvplayer/core/player/PlayerSessionTest.kt) | F22 corner remote PASS; OS PiP return F41 FAIL; неподтверждённые геометрии, OEM и human visual открыты | [FERVOTV-41](https://github.com/Divarion-D/FervoTV/issues/41) — только указанный остаток |
| PLR-027 🟡 | [Только звук](spec/15-player.md): Radio metadata → Room9 → PlayItem, audio-only label и единая сессия/Stop | [NowPlaying.kt](../app-tv/src/main/java/app/iptvplayer/ui/NowPlaying.kt); [PlayerSessionTest.kt](../core/src/test/java/app/iptvplayer/core/player/PlayerSessionTest.kt) | F39 host4 и F22 remote radio PASS; акустика DTS/маршруты и hardware не приняты F32 | [FERVOTV-39](https://github.com/Divarion-D/FervoTV/issues/39) — только указанный остаток |
| PLR-028 🟡 | [Таймер сна](spec/15-player.md): Presets/end-item/end-EPG, reactive shift и подписка после ухода со screen | [Playback.kt](../core/src/main/java/app/iptvplayer/core/player/Playback.kt); [PlayerSessionTest.kt](../core/src/test/java/app/iptvplayer/core/player/PlayerSessionTest.kt) | F28 host и F22 synthetic EPG→menu→90s остановка PASS; реальный provider/standby policy не приняты | [FERVOTV-28](https://github.com/Divarion-D/FervoTV/issues/28) — только указанный остаток |
| PLR-029 ✅ | [Медиаклавиши и системная интеграция](spec/15-player.md): MediaSession/idempotent commands; phone remote VOD pause/menu/Back | [ExoEngine.kt](../core/src/main/java/app/iptvplayer/core/player/ExoEngine.kt); [VodControlsTest.kt](../app-tv/src/testDebug/java/app/iptvplayer/VodControlsTest.kt) | F22 текущий host TV focus FAIL (Play→Back10s), причина не установлена; hardware/headset/ducking/screensaver отдельно | [FERVOTV-30](https://github.com/Divarion-D/FervoTV/issues/30) — только указанный остаток |
| PLR-030 🟡 | [Внешний плеер](spec/15-player.md): ACTION_VIEW, per-kind external, best-effort position; пункт live menu | [PlayerTools.kt](../app-tv/src/main/java/app/iptvplayer/ui/PlayerTools.kt); [ExternalPlayerTest.kt](../app-tv/src/testDebug/java/app/iptvplayer/ExternalPlayerTest.kt) | Реальный external player/позиция и полная матрица menu/download не приняты | [FERVOTV-28](https://github.com/Divarion-D/FervoTV/issues/28) — только указанный остаток |
| SET-009 ✅ | [Сброс запомненного плеером](spec/31-settings.md): Счётчики и раздельный reset памяти | [PlayerMemory.kt](../core/src/main/java/app/iptvplayer/core/player/PlayerMemory.kt); [PlayerSettingsUiTest.kt](../app-tv/src/testDebug/java/app/iptvplayer/PlayerSettingsUiTest.kt) | Нет открытого остатка реализации; это SET-009, не поиск SET-006 | — (согласованный объём закрыт) |

## Старые TASK/LIVE-006…018: read-only snapshot

Прочитаны `.task/TASK.md`, доступные `.task/HUMAN.md`, committed diff к базе и локальные
staged/unstaged diff. Пути относительно `/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER/TASK/`.
HEAD ancestry проверено `git merge-base --is-ancestor <old-head> cc03288`; сравнение финальных деревьев —
`git diff cc03288 <old-head> -- core app-tv`; собственные коммиты ветки — `git log cc03288..<old-head>`.
Локальные изменения — `git diff HEAD` плюс `git status --short` (включая index/untracked).
Отсутствие ancestry само по себе не означает отсутствие функциональности: старые ветки могут отстать
от main или иметь служебный хвост. Поэтому проверены финальные деревья/история, а не только three-dot diff.

| Worktree | HEAD | В ancestry main | Доступная работа и её положение |
| --- | --- | --- | --- |
| LIVE-006 | `74a6a56168d9b505ff3dc6b544abb243affb7591` | нет | Preview regression 4bd66f0/0a91141 уже в main через 48b7277; отдельный служебный хвост HEAD не повышает приёмку. Состояние: чисто. |
| LIVE-007 | `907ab627b2787a753c9c6f95a9ce2334d927c4fe` | нет | 907ab62: вход/возврат фокуса расписания вне main; рабочий diff меняет ScheduleList target, ticks и тесты. Не переносился. Состояние: `M PLAN.md`; `M app-tv/src/main/java/app/iptvplayer/ui/LiveParts.kt`; `M app-tv/src/main/java/app/iptvplayer/ui/LiveScreen.kt`; `M app-tv/src/testDebug/java/app/iptvplayer/LiveNavigationTest.kt`. |
| LIVE-008 | `3122e523328eb06ec9bf45feec072a088e897aae` | да | 2845fc5/fd4f84f уже в main через 5d202b6; локальные UI-тесты и PLAN отличаются, не применялись. Состояние: `MM PLAN.md`; `MM app-tv/src/testDebug/java/app/iptvplayer/LiveNavigationTest.kt`. |
| LIVE-009 | `7a7d3dac86435df973e4b9112407beaff7aade16` | нет | 9c442e5/7a7d3da: сохранение provider numbers/запрос по номеру вне main. Состояние: чисто. |
| LIVE-010 | — | — | Worktree отсутствует; прочитана карточка спецификации, отдельные изменения проверить нельзя. |
| LIVE-011 | `7d21c404d217ebc6d1a9bb07a6b79bf99c9465a5` | нет | af3076d/7d21c40: regression реального long press вне main; production menu уже есть в main. Состояние: чисто. |
| LIVE-012 | `20c0c7ba7a104ca79fda40e6615f96258669e65c` | нет ; [LiveManagementScreen.kt](../app-tv/src/main/java/app/iptvplayer/ui/LiveManagementScreen.kt) | 3c4d595…20c0c7b: management screen/ranges/atomic operations и remote fixes вне main. Состояние: чисто. |
| LIVE-013 | `f2d6a92e80915fe0fecfee959d5835bdc3dffc2e` | нет ; [ReorderMode.kt](../app-tv/src/main/java/app/iptvplayer/ui/ReorderMode.kt) | 5f31130/f2d6a92: общий ReorderMode вне main; дополнительные staged/unstaged ReorderMode/Test не приняты. Состояние: `MM app-tv/src/main/java/app/iptvplayer/ui/ReorderMode.kt`; `MM app-tv/src/testDebug/java/app/iptvplayer/ReorderModeTest.kt`. |
| LIVE-014 | — | — | Worktree отсутствует; прочитана карточка спецификации, отдельные изменения проверить нельзя. |
| LIVE-015 | `c98ce990b74ab31a888f2a2e820e7b8777e5c196` | да | 72443e8 и a9c8480 включены через cc03288; committed core/app-tv дерево совпадает. Локальные index/worktree откаты favorite-кода не применялись. Состояние: `MM PLAN.md`; `M  app-tv/src/main/java/app/iptvplayer/ui/LiveParts.kt`; `M  app-tv/src/main/java/app/iptvplayer/ui/SearchScreen.kt`; `M  app-tv/src/testDebug/java/app/iptvplayer/LiveNavigationTest.kt`. |
| LIVE-016 | — | — | Worktree отсутствует; прочитана карточка спецификации, отдельные изменения проверить нельзя. |
| LIVE-017 | — | — | Worktree отсутствует; прочитана карточка спецификации, отдельные изменения проверить нельзя. |
| LIVE-018 | `4aa31011482d5fb17616392467a83d91f618d782` | нет | 69c0b34…4aa3101: recall button/native media changes вне main; межисточниковый recall остаётся P4. Состояние: чисто. |

Ни merge/cherry-pick/checkout, ни изменение Git metadata старых worktree не выполнялись. Их HUMAN
содержит прежние проблемы доступа/ревью; это исторические записи, не разрешение действовать в тех задачах.
Статусы GitHub соседних карточек не запрашивались и не менялись.

## Зависимости P4–P6 отдельно от остатка P0–P3

| Поздняя часть | Затронутый ранний остаток | Что уже есть / что нельзя закрыть раньше |
| --- | --- | --- |
| P4 SRC-013–015, SET-010 | SRC-005, LIVE-005/018, PLR-021 | Один source и общие settings есть; per-source расписание/буфер и межисточниковый recall не готовы. UA/Referer источника уже есть без полного SET-010. |
| P4 CU-001–007, EPG-015 | LIVE-004/007/011/020, EPG-009, VOD-009 | Обычный live, panel и VOD auto-next есть; catch-up/перемотка архива/reminders не реализуются этой сверкой. |
| P5 CU-009–015, DL-001/009, MV-001 | LIVE-006/007/011/014/021, EPG-009, VOD-004/005/013, UI-012 | Preview/меню/карточки есть; recording/download lock/multiscreen остаются зависимостями, не повод повторно писать базовую функцию. |
| P5 PROF-001/006, BAK-001–004/006–008 | LIVE-012, EPG-004, HOME-005/011/013, VOD-006 | Локальное состояние и settings-file BAK-011 есть; профили/PIN/full backup отдельно. Ошибочное «P7» исправлено на P5. |
| P6 META-004–008, UI-008/013/019, SET-006–008 | VOD-004/007/013, PLR-013, LIVE-009, UI-011/012 | Provider metadata/языки и фиксированные меню есть; TMDB/original language, переназначение и поиск settings ещё нет. SET-006 не подменять готовым SET-009. |

Второй playback backend PLR-017/018 остаётся отдельным решением в P3, а не переносится произвольно
в P4–P6. HDMI/ARC, Bluetooth, HDR/display и audible codec acceptance — аппаратные остатки, не поздние фазы.
Частичность ранних функций сохраняется до закрытия своего остатка.

## Контракт и недоступное evidence

`docs/TESTING.md` прочитан в FERVOTV-34; отсутствие файла относилось к базе FERVOTV-7.
Текущий контракт — `.task-conveyor/task/TASK.md`: только сверка 128 ID, готовых отчётов, ссылок и diff check.
Gradle/ADB и проверки приложения не запускаются. Старые `.task/` пути в исторических разделах
сохранены как история; удалённые отчёты F10/F17 доступны по закреплённым Git-ревизиям ниже.
В main нет P0_P1_DEVICE_CHECKS.md/P2_DEVICE_CHECKS.md: заявления спецификаций об исторических phone
проверках сохранены как записанное свидетельство, а не независимое подтверждение исходных логов.
Временный `/tmp` исторических device-отчётов не считается сохранённым/доступным evidence этого аудита.

## Проверки FERVOTV-7

Исходный HEAD: `cc03288b08f6ebfb874885d97583e6187bd2f824`.
Команда: `timeout 60s python3 /tmp/fervotv7-check.py` (одноразовый локальный валидатор, не новый инструмент проекта).
Фильтр: списки **Функции** только разделов P0–P3 roadmap против строк ID реестра;
локальные Markdown-ссылки изменённых документов; `git diff --check`.
Результат: **PASS**, P0=28, P1=39, P2=33, P3=28; 128 уникальных ID с обеих сторон,
множества равны, потерь/дубликатов нет. Все локальные ссылки существуют, diff-check exit 0.
Итоговый запуск: exit 0, elapsed 0.778 с (deadline 60 с). Evidence — этот раздел и таблицы выше.
Предыдущий запуск до уточнения текста также exit 0, 0.837 с; это не повторный тестовый прогон.
Тесты/Gradle/ADB не запускались: выполнений 0, skip 0; отсутствие запуска не является test PASS.
Собственные серверы, ffmpeg, instrumentation и фоновые тестовые процессы не создавались; cleanup не требуется.

## Проверки FERVOTV-34

02.12.2026; только обязательная статическая сверка из `.task-conveyor/task/TASK.md`.
`docs/TESTING.md` прочитан. Одноразовый валидатор `python3 /tmp/f34-check.py` завершился exit0:

- Ровно **128 уникальных ID**: P0=28, P1=39, P2=33, P3=28; множества и статусы совпадают
  между реестром, roadmap и карточками спецификации. Все прежние частичные функции сохранены;
  единственное уточнение статуса — PLR-014 ⬜→🟡 по реализованной части и W3 host evidence.
- **525 локальных Markdown-ссылок/якорей**, 7 закреплённых Git-артефактов и ссылки на 23 существующих
  FERVOTV-задачи проверены статически. GitHub-статусы всей доски не перепроверялись.
- Индекс F20: 51 запись, exit0×33/exit1×18, последние28 — exit0. Сохранённые F22 remote:
  30 выполнений + 1 setup-only, exit0×13/exit1×18; cleanup пустой. F22 A1 runner/JUnit сверены:
  18 runtime methods, 10 PASS/8 FAIL/skip0; последние8 PASS/1 FAIL. Отсутствующие raw-логи
  прочих отчётов отмечены выше как независимо не проверенные.
- `git diff --check` — exit0. Два старых битых локальных пути исправлены: PLAN ведёт в Git-архив F15,
  PLR-026 ссылается на доступную сводку и явно отмечает отсутствие F22-DEVICE-CHECK/raw evidence.

Пропущены Gradle/ADB/unit/UI/эмуляторы, приложение, полный suite/release gate, CI rerun и повторная
сверка доски согласно TASK. Новых тестовых PASS нет. Production/тесты/конфигурация не менялись;
собственные тестовые/серверные процессы не создавались, уборка нагрузки не требуется.
Открытые поручения добавлены в HUMAN.md без удаления унаследованной истории; 1 новый урок записан
в LESSONS-NEW.md. Передача в In Review означает документальную сверку, не закрытие P1–P3.

## Доработка архитектурного ревью FERVOTV-34

Обычное ревью: замечаний нет. A2 архитектурного ревью исправлено: PLR-014 сохраняет 🟡,
но отделяет реализованный Auto/Stereo и узкий AudioTrack-error retry от отсутствующих режимов
2.0/5.1/7.1, пользовательского passthrough и полного fallback при тишине/underrun.
DefaultAudioSink не доказывает наличие этих пользовательских контрактов. Сначала требуется отдельная
разработка по назначению арбитра в HUMAN.md, затем manual F32. Синхронизированы карточка,
матрица, roadmap, PLAN и актуальные дополнения обоих P3-отчётов; старые прогоны не переписаны.
Код/callers Settings.playerStereo → SettingsScreen → PlaybackConfig.stereo → ExoEngine,
requiresPcm/shouldRetryStereo и прежний W3-отчёт сверены статически. Прежние host PASS/skip/exit/cleanup
не изменены, новых runtime-результатов нет. Приложение/Gradle/ADB не запускались по TASK.

Обязательная статическая сверка доработки: 128 уникальных ID, соответствие статусов roadmap/карточкам,
сохранность всех частичных функций, локальные ссылки/якоря и закреплённые Git-артефакты — PASS.
Коды выхода/числа выполненных и skip/cleanup проверены по сохранённому F20/F22 evidence;
отсутствующие raw-логи остаются «не проверено». Валидатор `/tmp/f34-rework-check.py` — exit0;
`git diff --check` — exit0. Исходные изменения HUMAN.md и удаление LESSONS-NEW.md конвейером сохранены
отдельно от этой доработки; нового урока для добавления нет.
