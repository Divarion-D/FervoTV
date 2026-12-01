# FERVOTV-22 — ограниченная доработка финального ревью

База: `9afc21dff4de93e2b795252507b8987c5c863483`. Актуальный main подтверждён fetch: `2877df1fecfed4900bc6f60c1e8fa62885f91455`; ветка и корневой worktree не переключались, merge не запускался.

## Подготовленные изменения

- SettingsScreen.kt: в трёх конфликтующих участках совмещены main lastGroupName/initialFocus и сохранённый эпикой groupScroll. Другие F30 Settings/More и Play/OK контракты не менялись. Подготовлено содержимое разрешения; Git merge и обновление merge-base не выполнялись.
- CornerPlayerUiTest.kt: постоянная регрессия использует настоящие VideoWindow/NowPlaying: два входа/выхода из PiP-ветки, восстановление исходного TextureView, сохранение одного play, отсутствие stop и невозможность вернуть уже уничтоженную исходную поверхность. Это host lifecycle, не OS PiP PASS.
- PLR-026/027: отражены объединённые backup/radio, сохранены ID, структура и частичный статус P3. Evidence прежних host/device проверок отделены от непринятых ручных gates.
- HUMAN.md: полный исходный текст открытых пунктов сохранён; добавлены FERVOTV-40/41 after-FERVOTV-22, прежний finalize x2 помечен исторически разрешённым. Ручные gates, FAIL/BLOCKED и evidence сохранены; human-done не вызывался.

## Причина и исправление общего lifecycle

Общий attach/detach живёт в `core/src/main/java/app/iptvplayer/core/player/Playback.kt`. Все callers просмотрены: LiveParts, PlayerScreen, VodPlayer, HomeScreen, NowPlaying и SubtitleOverlay. PlayerSession хранит только последний video View; снятие PiP обнуляет его, пока исходный View остаётся в композиции. Подтверждённая исходная диагностика: `.gradle/scoped-check/run-rcltzuco/TEST-app.iptvplayer.CornerPlayerUiTest.xml`, один FAIL, ожидался исходный TextureView, получен null.

Арбитр явно разрешил минимальную правку Playback.kt и обычную интеграцию main в epic/FERVOTV-22. PlayerSession теперь хранит только ещё не освобождённые callers видеоповерхности: новый View получает картинку, release удаляет любой View из списка, а снятие активного PiP возвращает последний оставшийся View или null. Повторный attach того же View не дублирует запись. Play/stop/session и обработка ошибок не менялись; callers, NowPlaying и subtitle lifecycle не изменялись. Единственный назначенный bounded scoped CornerPlayerUiTest пока не запускался; он будет выполнен после интеграции main.

## Проверки и остатки

- `git diff --check`: PASS; в изменённых разрешённых файлах нет конфликт-маркеров; проверено сохранение полного исходного текста всех committed пунктов HUMAN.
- Host-прогон и транзитивная компиляция: NOT RUN до интеграции main; retry не выполнялся.
- Полный suite, SAF/OS PiP phone, F30 Design/Player, замеры, стенд, hardware и повторная сверка Projects пропущены.
- Подготовленные изменения сохраняются отдельным непустым коммитом перед разрешённой интеграцией main в эпическую ветку. После интеграции — один scoped host-прогон и отчётный коммит/push только epic/FERVOTV-22. Финализация, final-review, merge эпики в master/main, deploy, общий GO и human-done не назначены.
