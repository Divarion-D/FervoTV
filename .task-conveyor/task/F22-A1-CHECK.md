# FERVOTV-22: A1 host CI после phone acceptance

## Результат и границы

**A1 остаётся технически BLOCKED: один текущий host TV focus FAIL.** Последние относящиеся результаты девяти методов: **8 PASS / 1 FAIL / 0 skip**; это объединение адресных результатов, не девять повторённых методов на одном финальном дереве. Четыре неизменённых touch-метода взяты из первого прогона; final Player соответствует варианту fixture-regression, Design More — последнему прогону. Удалённый CI pipeline/full suite не запускались, clean/GO нет.

Прямое назначение владельца разрешило этот цикл без нового согласования F30. База `8114db999f062b0e2ef894934d138b3f0f8ff33f`, ветка epic/FERVOTV-22. Изменены только host fixtures/host route и документы, production/androidTest не менялись. Поэтому phone suite и APK не пересобирались/не устанавливались. Существующее **phone forced-TV 13 PASS / 1 system PiP FAIL** на TECNO CH6i, Android13/API33 с программными клавишами остаётся отдельным device evidence в [матрице](F22-REMOTE-CHECK.md), не новым результатом этого цикла.

## Матрица требование → метод → текущие assertions/остатки

- UI-005/007/012, QA-UI-001: DesignInteractionUiTest — реальные Settings/More компоненты, in-memory Room, UiModeManager television/normal, первоначальный/возвратный фокус, rail Right, Back; сохранены измерения touch target≥48dp, границы viewport и отсутствие overlap. Четыре phone-layout метода остаются host touch, не device.
- PLR-004/029, F30: PlayerFocusUiTest — настоящий VodPlayer/PlayerSession с fake PlaybackEngine, native Activity.dispatchKeyEvent DOWN/UP, OK → pause, D-pad → controls, More/dialog focus, Back/повторный Menu, ноль seeks/close. Portrait/landscape PASS; television блокируется на Play.assertIsFocused после OK/Down, до проверки меню/Back. Старый FAIL «Play отсутствует» исправлен, но это не PASS всего TV-метода.
- Device соответствия: RemoteAcceptanceUiTest.vodPlayPauseMenuAndBack, settingsScrollAndMoreReturnFocus и остальные 13 PASS из F22-REMOTE-CHECK подтверждают реальные MainActivity/ExoEngine/клавиши на телефоне. Они не заменяют оставшийся host FAIL и не устанавливают его причину. OS PiP/SAF — отдельные F40/F41, сейчас не исследовались.

| Метод | HEAD 8114db9 | Текущий результат / evidence |
| --- | --- | --- |
| `DesignInteractionUiTest#televisionMoreAfterRailOkAndBack` | FAIL | PASS — [settled-clock-regression](F22-A1-evidence/settled-clock-regression/TEST-app.iptvplayer.DesignInteractionUiTest.xml) |
| `DesignInteractionUiTest#portraitMoreAfterTouchAndBack` | PASS | PASS — [baseline](F22-A1-evidence/baseline/TEST-app.iptvplayer.DesignInteractionUiTest.xml) |
| `DesignInteractionUiTest#landscapeSettingsAfterTouchAndBack` | PASS | PASS — [baseline](F22-A1-evidence/baseline/TEST-app.iptvplayer.DesignInteractionUiTest.xml) |
| `DesignInteractionUiTest#landscapeMoreAfterTouchAndBack` | PASS | PASS — [baseline](F22-A1-evidence/baseline/TEST-app.iptvplayer.DesignInteractionUiTest.xml) |
| `DesignInteractionUiTest#televisionSettingsAfterOkAndBack` | FAIL | PASS — [fixture-regression](F22-A1-evidence/fixture-regression/TEST-app.iptvplayer.DesignInteractionUiTest.xml) |
| `DesignInteractionUiTest#portraitSettingsAfterTouchAndBack` | PASS | PASS — [baseline](F22-A1-evidence/baseline/TEST-app.iptvplayer.DesignInteractionUiTest.xml) |
| `PlayerFocusUiTest#portraitPlayerControlsAfterOkMenuAndBack` | FAIL | PASS — [fixture-regression](F22-A1-evidence/fixture-regression/TEST-app.iptvplayer.PlayerFocusUiTest.xml) |
| `PlayerFocusUiTest#televisionPlayerControlsAfterOkMenuAndBack` | FAIL | FAIL — [fixture-regression](F22-A1-evidence/fixture-regression/TEST-app.iptvplayer.PlayerFocusUiTest.xml) |
| `PlayerFocusUiTest#landscapePlayerControlsAfterOkMenuAndBack` | FAIL | PASS — [fixture-regression](F22-A1-evidence/fixture-regression/TEST-app.iptvplayer.PlayerFocusUiTest.xml) |

## Свежий исходный прогон и диагностика

Первый и единственный исходный scoped прогон двух полных классов **на HEAD 8114db9**: run-h035348e, deadline720, exit1/114.608s; **9 методов = 4 PASS / 5 FAIL / 0 error / 0 skip**. Player3 FAIL (Play отсутствует), Design2 TV focus FAIL. Это свежие результаты, а не переименованные исторические 3+2. История F30 и старые артефакты не очищены. Транзитивные Kotlin tasks core/app присутствуют в log (core UP-TO-DATE, app и unit Kotlin скомпилированы); полный suite не выполнялся.

Подтверждённые причины и минимальные изменения:

1. Fake engine в PlayerFocusUiTest.play() возвращал `PlaybackState()` с **paused=true**, несмотря на ложную диагностическую надпись resetPaused=false. Baseline lifecycle показывает: play → before-ok paused=true → **resume** → after-ok paused=false. ExoEngine.play() реально вызывает prepare/play, а onPlayWhenReadyChanged публикует paused=false; phone VOD evidence тоже начинает с играющей сессии. Исправлен ответ fake engine **в его play() callback**, а не тестовое присваивание состояния сессии/paused перед assertion. Добавлены assertions начального playing и паузы именно после OK. Последующий trace подтверждает play afterPaused=false → pause beforePaused=false → after-ok paused=true. Ни player.setPaused, ни прямых вызовов pause/resume из test body не добавлено; все переходы после play идут через native keys и обработчики приложения.
2. Native-graphics Robolectric4.14.1 создаёт WindowSessionDelegate.inTouchMode из ShadowView.useRealGraphics(), то есть true и с television qualifier. UiModeManager меняет UI-ветку, а не тип ввода. В baseline Design TV все focus targets false. Общий RemoteInputModeRule до запуска Activity устанавливает клавиатурный режим через Instrumentation.setInTouchMode(false), после закрытия Activity возвращает прежний. Это системная input/lifecycle fixture, без RequestFocus/назначения элемента. Journal подтверждает **previousTouch=true → configuredTouch=false → restoredTouch=true** для каждого remote-метода. Touch-методы режима не меняют. Тот же принцип уже используется реальным BoundedDeviceRule. После этого TV Settings PASS и первоначальный Favorites focus PASS.
3. После исправления input mode у More открылся следующий отдельный сбой: тест ожидал нижний выбранный More сразу после Left из верхней строки Favorites. Продукт UI-005 требует Right вернуть прежний контент; Left использует геометрический поиск. Новый checkpoint `more-television-after-left` показывает реальный **Home Focused=true**, More Selected=true/Focused=false (пункт закреплён внизу). Добавлены assertion видимого focused rail-элемента и bounded Down до More. Исходные nav.assertIsFocused, Right→Favorites, OK, Back, возвратный Favorites focus и все geometry assertions сохранены. Это исправление неверного тестового маршрута, без изменения production или фокуса через API. More теперь PASS.

## Последовательность проверок и отвергнутая гипотеза

| Этап | Runner | Результат | Cleanup |
| --- | --- | --- | --- |
| baseline, два полных класса | run-h035348e | exit1, 114.608s, 4 PASS / 5 FAIL | live_descendants=[], cleanup_errors=[] |
| компиляция новой rule | run-v7asv8p4 | exit1, 40.166s, **0 запущенных тестов**: public property exposes internal type; видимость test-only rule исправлена | пустой |
| fixture regression, Player3 + DesignTV2 | run-fmmp3yyl | exit1, 67.69s, **3 PASS / 2 FAIL**; новые этапы — More rail и TV Play focus | пустой |
| новый маршрут More + гипотеза часов Player3 | run-6hm3mfmc | exit1, 67.182s, **3 PASS / 1 FAIL**; More PASS, TV Player тот же focus FAIL | пустой |

Все вызовы deadline720, последовательные, scoped `:app-tv:testDebugUnitTest --tests ...`; общая runtime история этого назначения: **18 выполненных методов = 10 PASS / 8 FAIL / 0 error / 0 skip**, плюс один compilation failure с нулём тестов. Kotlin-компиляция при последующих runtime-прогонах PASS, core/app production tasks UP-TO-DATE, изменённые unit Kotlin компилировались. Ни один вызов не закончился timeout; чужие locks/процессы не трогались.

Гипотеза, что TV Player теряет focus из-за замороженного initialFocus clock, проверена одним содержательным изменением: разрешить autoAdvance перед первыми native keys. TV FAIL воспроизвёлся без изменения места/семантики, гипотеза **не подтверждена**, две экспериментальные строки удалены. Final Player возвращён к уже проверенному run-fmmp3yyl варианту. Повтора одинакового результата без новой установленной причины нет; assertions и test coverage не отключены/не ослаблены.

## Конкретный технический BLOCKED и остаток арбитру

`PlayerFocusUiTest.televisionPlayerControlsAfterOkMenuAndBack`, Robolectric API34, native graphics, en/1280×720dp/land/television: before-ok Pause Focused=true; OK корректно вызывает pause и создаёт Play. Уже в after-ok **Back 10 seconds Focused=true**, Play Focused=false; после Down это сохраняется. Play находится примерно (522,631)..(586,695)px и существует. Assertion Play.assertIsFocused остаётся FAIL, дальнейшие TV menu/Back assertions этим методом не достигнуты. Оба последних JUnit/semantics/lifecycle/key logs это сохраняют. WindowFocus=true в key trace, native currentFocus=null; это наблюдения, не установленная причина.

Причина именно этого переноса фокуса **не доказана**: разделение host/native window fixture и app focus path остаётся открытым. Два исправленных harness дефекта не дают права назвать остаток harness failure; phone PASS не даёт права закрыть host CI. Production-fix без установленной причины не внесён. Следующий предмет адресного разбора — переход focus между native OK DOWN/UP и after-ok в этом одном TV-методе; новый цикл/финальное ревью этим отчётом не запускается. Открытый A1 теперь **1 текущий host FAIL**, исторические 3+2 сохраняются отдельно.

F40 системный SAF/read grant/reopen и F41 OS PiP return сохраняются без диагностики/закрытия; P3 **частично**. Отсутствие TV не блокирует уже подтверждённое phone remote управление; hardware/OEM/HDMI/ARC/HDR, акустика и кадровые критерии — отдельные будущие проверки. Старые manual/human visual gates не закрыты автоматически. HUMAN.md сохранён полным: изменена только ранее добавленная строка решения владельца, дополненная текущим прямым разрешением. human-done/Projects/accept-wave/finalize/final-review/merge/main/deploy не выполнялись.

## Evidence и воспроизведение

Артефакты по четырём этапам в [F22-A1-evidence](F22-A1-evidence/summary.json): runner result/output, исходный host JUnit, PNG/semantics, player lifecycle/key delivery и журнал input mode. Checkpoints — снимки диагностического каталога на момент этапа: файлы неисполнявшихся методов могут сохраняться из предыдущего этапа; свежесть/результат определяются только JUnit и method trace. Это не pixel golden/человеческая визуальная приёмка. Compile-error не содержит скопированного stale JUnit. В опубликованных текстовых logs удалены хвостовые пробелы, raw runner logs сохранены в .gradle/scoped-check/run-*/. Source SHA256 итоговых трёх host-файлов — в summary.json.

Команда baseline: `tools/run-scoped-check.sh --kind host --deadline 720 --filter 'A1 current HEAD PlayerFocusUiTest + DesignInteractionUiTest' -- /tmp/fervotv25-check.sh :app-tv:testDebugUnitTest --tests app.iptvplayer.PlayerFocusUiTest --tests app.iptvplayer.DesignInteractionUiTest`.

Wrapper использует offline Gradle, JDK17, max-workers1, Kotlin in-process, local Gradle/JVM home и прежний Robolectric offline init с API SDK fixtures. Точные filters/commands каждого этапа находятся в его result.json; копия wrapper/init приложена для воспроизводимости. `git diff --check` PASS. Остальной host suite, полный phone suite, новые APK/device, hardware/акустика/кадры и Projects пропущены.

Вердикт: **НУЖНЫ ДОРАБОТКИ** — один текущий A1 host focus FAIL; P3 частично, F40/F41 открыты.
