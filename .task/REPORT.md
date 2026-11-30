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
