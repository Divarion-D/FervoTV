# FERVOTV-19

Реализация: строка справки в каждой из 10 существующих групп, прокручиваемый штатный AlertDialog, RU/EN ресурсы; смысл, варианты, рекомендуемые значения из Settings(). Видимый фокус текста и кнопки, начальный фокус и возврат на строку справки. Ни одного вызова onChange или действий загрузки/сброса из справки.

Файлы: SettingsScreen.kt, новый SettingHelp.kt, values/settings_help.xml, values-en/settings_help.xml, новый SettingHelpUiTest.kt; PLAN.md и метаданные задачи.

## Ограниченная проверка

Head до изменений: 198db439cf7fa65bff4d932e5d81848e42a1a92d.

Команда (из корня worktree):
```bash
JAVA_HOME=/home/divarion_d/.local/share/jdk-17 ANDROID_HOME=/home/divarion_d/Android/Sdk GRADLE_USER_HOME=/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER-RECOVERY/legacy-live-20261129T131439Z/gradle-user-home tools/run-scoped-check.sh --deadline 720 --filter app.iptvplayer.SettingHelpUiTest -- ./gradlew --offline --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain -I /tmp/fervotv-legacy-limits.init.gradle :app-tv:compileDebugKotlin :app-tv:testDebugUnitTest --tests app.iptvplayer.SettingHelpUiTest
```

Результат: BLOCKED, exit 124, elapsed 30.048 с. Runner не дождался `/tmp/fervotv-p0p3-host.lock`, Gradle не запускался. Фактически выполнено 0 тестов, skip не вычислялся (JUnit не запускался). Подготовлено 5 методов: RU/EN touch по всем группам, RU/EN D-pad + Android Back + возврат фокуса для player/EPG, значения из свежей модели. Повтор не выполнялся согласно TASK.md.

Evidence: `.gradle/scoped-check/run-zjcr_60y/result.json`, `.gradle/scoped-check/run-zjcr_60y/output.log`. Cleanup подтверждён runner: `live_descendants: []`, `cleanup_errors: []`; процесс завершился с exit 124. Фоновых проверок не осталось.

Host PASS не заявлен. Phone touch, phone forced-TV и physical TV не проверялись; ADB/device, полный suite и hardware acceptance исключены задачей. `docs/TESTING.md` в текущей ветке отсутствует, использованы ограничения TASK.md и действующий tools/run-scoped-check.sh. `.task/HUMAN.md` содержит назначение оставшейся проверки арбитру.

## Rework по двум AI-ревью, 2026-11-30

База подтверждена: `git merge-base epic/FERVOTV-17 HEAD` = `198db439cf7fa65bff4d932e5d81848e42a1a92d`. Изучены log и diff всей своей реализации от этой базы. Head запусков: `3d2194a55c0167a088a8cc3803bdcdc2d3a2ae73` с локальными изменениями rework.

- P2/A2 прокрутка: проверен установленный `foundation-android:1.7.6` (ScrollableNode.onKeyEvent через javap): стандартный обработчик принимает PageUp/PageDown, не DirectionUp/DirectionDown. В SettingHelp добавлена локальная обработка D-pad ↑/↓ с прокруткой на половину видимой области; события перехватываются до смены фокуса. На границах возвращается false для обычного перехода к кнопке Back. `verticalScroll` расположен перед `focusable`, кольцо фокуса осталось снаружи.
- RU/EN remote-методы теперь проверяют реальное переполнение, движение вниз, достижение `VerticalScrollAxisRange.maxValue`, движение вверх, Back/возврат фокуса и отсутствие onChange/других действий. Программный ScrollTo в этой проверке не используется.
- Устранены обнаруженные при запусках дефекты теста: добавлен ExperimentalTestApi OptIn; TV-режим задаётся через ShadowUiModeManager по qualifier и восстанавливается после каждого метода, как в существующем EpgSettingsUiTest.
- Для двух статических текстов с процентами добавлен `formatted="false"`, устранено предупреждение AAPT.
- A2 передачи: полный исходный HUMAN.md восстановлен из базы 198db43 под отдельным историческим разделом; F19 расположен перед ним. Закрытие прежних передач и замена PAT не объявлялись: их подтверждение оставлено арбитру/владельцу. Секреты не читались и не копировались.
- `docs/TESTING.md` прочитан в основном checkout `/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER/docs/TESTING.md` согласно новому уроку проекта.

Повторные запуски разрешены новым назначением rework. Команда всех трёх запусков та же, что выше: bounded runner, deadline720, фильтр только app.iptvplayer.SettingHelpUiTest, compileDebugKotlin + testDebugUnitTest, offline, один worker/fork, Gradle1g/core256m/app512m, без ADB.

| Evidence в .gradle/scoped-check/ | Exit | Время | Реальный результат |
| --- | --- | --- | --- |
| run-w6uf7lsy | 1 | 173.367 с | compileDebugKotlin PASS; compileDebugUnitTestKotlin FAIL из-за отсутствовавшего OptIn; 0 тестов, skipped неприменим |
| run-30_0tzz3 | 1 | 76.710 с | 5 тестов: 3 PASS / 2 FAIL / 0 skipped / 0 errors; оба FAIL до открытия справки на начальном фокусе, UiModeManager fixture ещё не был настроен |
| run-g_so7d9m | 124 | 30.053 с | Ожидание общего host-lock; Gradle не запускался, 0 тестов, skipped неприменим |

JUnit неуспешного прогона сохранён в `.gradle/scoped-check/run-30_0tzz3/SettingHelpUiTest.xml`; в каждом run есть result.json/output.log. Все три runner завершились, везде live_descendants=[], cleanup_errors=[]. После последнего таймаута проверок не запускалось.

**Финальная проверка BLOCKED.** Исправленный UiModeManager fixture и финальный D-pad handler не были скомпилированы/проверены после занятого lock. Предыдущая успешная production-компиляция не выдаётся за проверку последнего кода. Арбитру оставлено точное назначение в HUMAN.md. Phone touch / phone forced-TV / physical TV не запускались, hardware acceptance не подтверждена; собственных работающих проверок не осталось.
