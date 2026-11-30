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
