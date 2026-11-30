# FERVOTV-18

Реализация: LibraryScreen.kt, VodPages.kt, LibraryManagementUiTest.kt, values/library_management.xml и values-en/library_management.xml. PLAN.md обновлён.

- Подборки теперь перемещаются через общий ReorderMode, как категории и элементы. Черновик показывается в модальном окне; Save синхронно блокирует повторный Save/Back/отмену, ошибка сохраняет черновик и выводит сообщение.
- Убрано чтение всего каталога для reorder: не более MAX_REORDER_CHANNELS + 1 строк; превышение отклоняется без сохранения частичного порядка. Стабильные ключи сохранены, обычный каталог остаётся Paging. Ограничение общего API передано арбитру.
- Эпизоды используют lazy grid с одной колонкой для списка и несколькими для сетки. Оба вида показывают кадр, номер/название, дату, длительность, описание, прогресс/просмотр. Выбранные вид и сезон сохраняются для сериала в существующих settings preferences; SeriesView продолжает хранить порядок/hidden, данные просмотра не меняются. Возврат из плеера выбирает сезон возвращённого эпизода. Фокус покинутого эпизода очищается, чтобы OK на других кнопках не запускал его.
- Четыре новых host-сценария: grid/list + сезон + прогресс/hidden + Back/reopen; сохранение порядка подборок/категорий и отмена/сохранение порядка элементов; отказ большого черновика; скрытие/возврат фильма через UI с проверкой коллекции и поиска.

Сверка критериев: VOD-001/002 — существующие Paging, категории, каталог и сохранение вида раздела переиспользованы; VOD-004/007 — карточка, get_vod_info и очистка названий уже реализованы; VOD-005 — добавлен недостающий вид сеткой; VOD-011 — API hidden/favorites не изменялись, новый сценарий проверяет скрытие в коллекции/поиске; VOD-012/013 — общий move-mode и порядок подборок дополнены. Будущие Download/trailer/TMDB/multi-version не добавлялись и в меню не показываются. Живые SRC-011/012/016 относятся к следующей волне.

## Проверки

Base HEAD: `198db439cf7fa65bff4d932e5d81848e42a1a92d`. Проверяемая реализация — коммит с этим отчётом; проверки не стартовали до компиляции и после попытки добавлен четвёртый тест на ограничение черновика.

Команда: `tools/run-scoped-check.sh --kind host --deadline 720 --filter app.iptvplayer.LibraryManagementUiTest -- ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain :app-tv:compileDebugKotlin :app-tv:testDebugUnitTest --tests app.iptvplayer.LibraryManagementUiTest`.

Среда: JAVA_HOME=/home/divarion_d/.local/share/jdk-17, ANDROID_HOME=/home/divarion_d/Android/Sdk, GRADLE_USER_HOME=$PWD/.gradle/user-home, JAVA_TOOL_OPTIONS=-Duser.home=$PWD/.gradle/java-home. Существующий cache скопирован перед попыткой запуска, heaps/forks не повышались.

Результат: **BLOCKED**, общий host lock занят. Exit **124**, elapsed **30.051 s**, Gradle не запускался (output.log пуст). Выполнено **0 тестов**, skip не определён (JUnit не создан). Compile Kotlin также **BLOCKED**. Повторной нагрузки не было.

Evidence: `.gradle/scoped-check/run-q2s_438c/result.json` и `output.log` (локальные артефакты, не коммитятся). Runner завершён; live_descendants=[], cleanup_errors=[]. Серверы, ffmpeg и instrumentation не запускались.

Phone touch, phone forced-TV, physical TV, ADB, release gate и полный прогон: **не запускались по заданию**; host-проверка не означает device acceptance. Проверки переданы арбитру в HUMAN.md.

## Rework A0/P1

Оба ревью указали один дефект: remoteKeys с handleOk=true на узкой странице перехватывал OK кнопок шапки до их clickable. В VodPages.kt передан handleOk=false: обычный OK обрабатывают кнопки и EpisodeRow, Menu/долгий OK эпизода остаются у обработчика страницы. Общий Input.kt не изменён.

LibraryManagementUiTest дополнен методом narrowSeriesRemoteActivatesHeaderControlsAndEpisodeOnce: узкий TV layout, RequestFocus + реальный Key.DirectionCenter для избранного, переключения grid/list, сезона и меню; эпизод запускается ровно один раз. Всего в классе 5 сценариев. Новый сценарий проверяет именно узкую ветку SeriesPage (wide=false), а не отдельный remoteKeys.

Перед изменением прочитаны REWORK.md/TASK.md/LESSONS.md и docs/TESTING.md основного checkout; просмотрены git log и diff epic/FERVOTV-17...HEAD. Base 198db439cf7fa65bff4d932e5d81848e42a1a92d, HEAD до rework 171835be854233a1970e5d8b0a459f0414a69a13.

Команда/среда те же, что выше, deadline 720 s, фильтр app.iptvplayer.LibraryManagementUiTest, задачи :app-tv:compileDebugKotlin :app-tv:testDebugUnitTest. Результат rework: **BLOCKED**, exit **124**, elapsed **30.034 s** — ожидание общего host lock; Gradle не запускался, output.log пуст, выполнено **0 тестов**, skipped не определён (JUnit не создан). Compile также BLOCKED; автоматического повторного запуска не было.

Evidence: `.gradle/scoped-check/run-2j56et0x/result.json` и `output.log`. Процесс runner завершён, live_descendants=[], cleanup_errors=[]. Серверы/ffmpeg/instrumentation не запускались. ADB, phone touch/forced-TV, physical TV и полный прогон пропущены по задаче. Блокер проверки обновлён в HUMAN.md; реализация A0/P1 исправлена, host PASS не заявляется.
