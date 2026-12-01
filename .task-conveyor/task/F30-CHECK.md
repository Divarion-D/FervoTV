# FERVOTV-30 — host geometry and focus

Последняя техническая доработка описана в разделе «Rework 2»; актуальная поправка whitespace и статус назначений — в конце. Исторические FAIL сохранены как FAIL.

## Initial delivery (historical)

Base/tested HEAD: `43151e3f7bb9a556853fb2f30fdb69558b8b1422`, branch `feature/FERVOTV-30`.
The two new test files are working-tree additions on that head. Production files, dependencies and shared fixtures are unchanged.

## Implementation and boundaries

- `DesignInteractionUiTest`: real `SettingsScreen` and `MoreScreen` (including its production `SectionFrame`/navigation), portrait 360×800, landscape 800×360, television 1280×720, API 34/mdpi/en. Settings: touch or natural D-pad traversal/OK, subpage, Back to original row. More: list, favorites, Back; TV rail left/right return. Private in-memory Room database, no network/ADB/user database.
- `PlayerFocusUiTest`: real `VodPlayer`/`PlayerTools`, the same three configurations, synthetic VOD with a fake PlaybackEngine. OK pauses, D-pad enters controls, More opens a real menu, Back returns to its launcher, another Back hides controls, Menu/Down enters controls again; arrows must not seek or close the player.
- Assertions: selected targets are displayed, both dimensions >=48dp, within the full unclipped viewport, mutually non-overlapping; expected focus after interactions. No RequestFocus action in the tests. These assertions do not prove focus-ring contrast or human visual acceptance.
- Fixed PNG and semantics checkpoints are separate from assertions. Native Robolectric graphics draws the actual window decor View onto an Android Bitmap. No goldens, no new dependencies. Only a bounded representative set is committed; generated checkpoints remain under `app-tv/build/f30-checkpoints`.
- This is a sample of three real screens, not full QA-UI-001 coverage. Live/Guide/catalog routes and gestures are outside this run. Empty favorites exercises layout/navigation, not populated-list acceptance.

## Commands and environment

Each class runs separately:

```sh
bash tools/run-scoped-check.sh --kind host --deadline 720 \
  --filter app.iptvplayer.DesignInteractionUiTest -- \
  bash /tmp/fervotv39-check.sh :app-tv:testDebugUnitTest \
  --tests app.iptvplayer.DesignInteractionUiTest --rerun

bash tools/run-scoped-check.sh --kind host --deadline 720 \
  --filter app.iptvplayer.PlayerFocusUiTest -- \
  bash /tmp/fervotv39-check.sh :app-tv:testDebugUnitTest \
  --tests app.iptvplayer.PlayerFocusUiTest --rerun
```

Existing wrapper `/tmp/fervotv39-check.sh`:

```sh
export GRADLE_USER_HOME=/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER-TASKS/FERVOTV-22/.gradle/user-home
export JAVA_TOOL_OPTIONS=-Duser.home=/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER-TASKS/FERVOTV-22/.gradle/java-home
export JAVA_HOME=/home/divarion_d/.local/share/jdk-17
export ANDROID_HOME=/home/divarion_d/Android/Sdk
exec ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain -I /tmp/fervo-robolectric-offline.init.gradle "$@"
```

The existing init-script sets `robolectric.offline=true` and `robolectric.dependency.dir=/mnt/FILES/Programming/Video-and-Downloaders/IPTV_PLAYER/build/robolectric-sdk` for Test tasks. Gradle 1g, app test 512m/core 256m and one fork remain unchanged. The bounded runner takes `/tmp/fervotv-p0p3-host.lock`, owns/subreaps its children and performs TERM/KILL cleanup.

## Setup failures (not product defects)

1. `.gradle/scoped-check/run-474c5fxe`: exit 1, 248.535s, 0 tests. Test compile error from using width/height on DpRect; fixed to right-left/bottom-top. Cleanup: no descendants/errors.
2. `.gradle/scoped-check/run-5oxjaadt`: exit 1, 172.073s, 6 tests/6 failures/0 errors/0 skip. Every case stopped at `captureToImage` WindowCapture.forceRedraw's internal 2000ms wait, before assertions. The runner's deadline was not reached. Replaced that unsupported host capture path with native View.draw, preserving assertions. No resource-timeout/OOM restart. Metadata preserved in F30-evidence/design-capture-attempt.json.

## Acceptance status

Implementation: new tests and artifacts only. Host: see final results below. Phone touch: NOT RUN. Phone forced-TV: NOT RUN. TV emulator: NOT RUN. Physical TV: NOT RUN. Human visual review: PENDING. No overall UI/P3 acceptance is claimed.

Skipped as TASK requires: full suite, release gate, FFmpeg rebuild, emulator, ADB/device, hardware acceptance, all-project screenshot comparison, massive media fixtures and repeated Projects verification. No agent/review/merge/deploy was launched.

## DesignInteractionUiTest final result

Run `.gradle/scoped-check/run-6cgqxg3c`: exit 1, elapsed 131.648s; 6 tests, 3 passed, 3 failures, 0 errors, 0 skipped. Source/test Kotlin compiled successfully. Cleanup: live_descendants=[], cleanup_errors=[]. The runner finished and exit was collected.

| Scenario | Result and last reached checkpoint |
| --- | --- |
| portrait More | PASS: touch Favorites, Back, target bounds/non-overlap |
| landscape More | PASS: touch Favorites, Back, target bounds/non-overlap |
| portrait Settings | PASS: touch Player group, Back, original row visible/in viewport |
| television More | FAIL at initial geometry: More rail target is DpRect(12,656,68,696), 56×40dp, below 48dp height; rail/OK/Back steps were not reached |
| landscape Settings | FAIL after Back: Player row is no longer displayed; before opening it was scrolled into view. SettingsGroupList recreates its scroll state when returned to |
| television Settings | FAIL before OK: no focused group after 13 Down presses; Player remains Focused=false. SettingsGroupList supplies neither initial nor return-row focus requester. Subpage/return focus assertions not reached |

Evidence: `F30-evidence/design-{result.json,output.log,junit.xml}`. No assertions were weakened and production files remain unchanged. The failing host scenarios and unreachable downstream checks are explicit residuals; UI-005/006/007/010/011/012 and QA-UI-001 are not marked accepted.

## PlayerFocusUiTest result and final blocker

Run `.gradle/scoped-check/run-9iolu9dl`: exit 1, elapsed 63.950s; 3 tests, 0 passed, 3 failures, 0 errors, 0 skipped. Each case reaches `player-<layout>-after-ok`: the root retains focus and Pause remains present, but the expected Play control is absent after OK/Down. The first focus assertion fails; later menu/Back/geometry/seek assertions are NOT executed. This is a host reproduction, not proof of a physical-player defect. The cause (input delivery versus application handling) is unresolved; tests do not force focus or change engine state to bypass it.

A diagnostic switch to Activity.dispatchKeyEvent was prepared, but its single permitted attempt `.gradle/scoped-check/run-pbt15313` exited 124 after 30.069s waiting for the common host lock. Gradle did not start (empty output.log), 0 tests executed, cleanup live_descendants=[], cleanup_errors=[]. No timeout/OOM retry or subsequent test workload was started. That uncompiled diagnostic code was removed, restoring the tested Compose-input version in both files. The final Kotlin code is the version exercised by design run-6cgqxg3c and player run-9iolu9dl. A new authorized scoped run is required to resolve the input-path question; it is recorded in HUMAN.md.

Player evidence: `F30-evidence/player-{result.json,output.log,junit.xml}` and `player-lock-result.json`. All runner sessions have exited; all report live_descendants=[]/cleanup_errors=[]. No own tests, server, ffmpeg or instrumentation remain.

Final host total for the final test implementation: **9 tests, 3 passed, 6 failures, 0 errors, 0 skipped**. Host acceptance is FAIL/partial, not PASS; downstream unexecuted assertions remain unverified. Device checks were deliberately not run, as required by TASK, not inferred from ADB availability.

Committed screenshots/semantics: six named checkpoints in `F30-evidence/checkpoints`: portrait More after Back; television More list; landscape Settings before touch and after Back; television Settings before OK; television Player after OK. PNGs are native-rendered real windows, with no pixel comparison or automated claim of visual approval. Other bounded generated checkpoints remain local under `app-tv/build/f30-checkpoints`.

## Final source fingerprints

- `DesignInteractionUiTest.kt` SHA256 `d5b399b1b255c0873672b75b42481e9b9f598bfb90a4dfa1d1ee582735732986`
- `PlayerFocusUiTest.kt` SHA256 `5c4f16d96c151ee9ccf338969e42bb1cbe24a5b27db7187a7d432dd4da01b8cd`

## Rework 01.12.2026 — current handoff

Review: P1/A0 require green DesignInteractionUiTest and PlayerFocusUiTest without bypassing geometry/focus. Base remains `43151e3f7bb9a556853fb2f30fdb69558b8b1422` (`epic/FERVOTV-22` merge-base); inspected branch log/diff. Rework tested HEAD: `575c21caf0a888d38e07fae97286382ac32ee9c1` with the source diff described below. Initial delivery/results above are historical.

Changes: SettingsScreen hoists group scroll state above the conditional group list; remembers the opened group; SettingsGroupList requests initial/return focus on that group on TV, after a frame. All group contents, callbacks and public signatures stay unchanged. One internal caller of SettingsGroupList was updated; SettingsScreen callers (MainActivity and existing owned test surfaces) inspected. No RequestFocus action was added in a test.

Player diagnostic changes only PlayerFocusUiTest: ordinary keys use Activity.dispatchKeyEvent with down/up; focus/geometry assertions, fake engine, real VodPlayer/PlayerTools and all three existing methods are retained. The bounded log records handling, window focus and current Android View. It does not call pause/resume directly to manufacture a state or assign focus. No core/player production change.

Scope mismatch, still BLOCKED: SectionRail in Sections.kt delegates to Rail/RailItem in **app-tv/src/main/java/app/iptvplayer/ui/LiveParts.kt**. Actual 40dp height is `.height(if (tv) 40.dp else 48.dp)` in RailItem. Current arbiter decision names only SettingsScreen.kt/Sections.kt for production fixes; it does not name LiveParts.kt. No duplicate Rail/semantics shim/density workaround was introduced in Sections.kt. Minimal next fix: authorize LiveParts.kt RailItem height 48dp (one line), keeping all other geometry and callbacks. TV More remains FAIL until that fix and its assigned scoped check. Sections.kt itself is unchanged.

### Assigned Design check (single attempt)

```sh
bash tools/run-scoped-check.sh --kind host --deadline 720 \
  --filter 'DesignInteractionUiTest.landscapeSettingsAfterTouchAndBack;televisionSettingsAfterOkAndBack;televisionMoreAfterRailOkAndBack' -- \
  bash /tmp/fervotv39-check.sh :app-tv:testDebugUnitTest \
  --tests app.iptvplayer.DesignInteractionUiTest.landscapeSettingsAfterTouchAndBack \
  --tests app.iptvplayer.DesignInteractionUiTest.televisionSettingsAfterOkAndBack \
  --tests app.iptvplayer.DesignInteractionUiTest.televisionMoreAfterRailOkAndBack --rerun
```

Run `.gradle/scoped-check/run-pf85d2d2`: exit 1, elapsed 158.947s. 0 tests executed, no new JUnit/skip count; stopped in compileDebugUnitTestKotlin because diagnostic helper incorrectly used vararg Key (Kotlin value class). Production compileDebugKotlin passed. Corrected helper to one Key argument and separate ordinary calls; no test assertions removed. No repeat of this assigned one Design runner. The subsequent assigned Player runner compiles the final test Kotlin transitively; its outcome is below. Settings runtime checks remain unverified in this assignment. Evidence: F30-evidence/rework/design-{result.json,output.log}. Cleanup live_descendants=[], cleanup_errors=[]; runner exited and was awaited.

### Assigned Player diagnostic

```sh
bash tools/run-scoped-check.sh --kind host --deadline 720 \
  --filter app.iptvplayer.PlayerFocusUiTest -- \
  bash /tmp/fervotv39-check.sh :app-tv:testDebugUnitTest \
  --tests app.iptvplayer.PlayerFocusUiTest --rerun
```

Same wrapper/env/init, /tmp/fervotv-p0p3-host.lock, worker/fork/heap and TERM/KILL policy as initial runs above. Only the two assigned runner attempts are made; no full classes for Design, no previous PASS Design cases, no outside tests or device work.

Run `.gradle/scoped-check/run-pluft52o`: exit 1, elapsed 120.673s; 3 tests, 0 pass, 3 failures, 0 errors, 0 skipped. Final production/test Kotlin compilation PASS transitively. Every method still fails at expected Play focus: Play is absent after OK/Down, Pause remains visible. Raw delivery log for each layout: key23 (OK) and key20 (Down) action0 handled=true, action1 handled=false, windowFocus=true, Activity.currentFocus=null. This establishes that Activity receives/processes the ordinary down events; its return value does not establish that VodPlayer's specific handler or PlayerSession.togglePause ran. Production input defect is NOT proven. No direct engine pause/resume, RequestFocus or application focus repair was used to bypass it.

Menu/Back/restored launcher/geometry/seek assertions in PlayerFocusUiTest remain NOT REACHED in all three configurations. No change was made to VodPlayer.kt/PlayerTools.kt/core/player because evidence does not justify a production fix yet. Next bounded diagnostic plan (requires new assignment): count/observe the fake engine's play/pause/resume calls, record PlayerSession current/state and focused semantics before/after the first dispatched key, and distinguish initialization/collection timing from the focused-handler route. Do not assign focus or call pause to make the test pass. Only after a proven handler defect consider the smallest fix to the authorized VodPlayer/PlayerTools path.

Evidence: F30-evidence/rework/player-{result.json,output.log,junit.xml,key-delivery.txt}. Cleanup for both assigned runners: live_descendants=[], cleanup_errors=[]; exit codes collected, no owned Gradle/test descendants, fixture server, ffmpeg or instrumentation remain. No automatic follow-up load was started.

### Current review/acceptance ledger

- P1/A0 Design: **OPEN**. Settings fix implemented/compiled, its runtime checks not executed after the compile failure. Rail 40dp remains unchanged pending the actual file's ownership. New assignment must authorize LiveParts.kt and one targeted Design runner for the same three methods; previous three PASS methods remain skipped.
- P1/A0 Player: **OPEN**. Native Activity input delivered but expected Play absent; specific handler cause unresolved. One assigned diagnostic completed, no trial loop. Needs the next diagnostic assignment above.
- UI-005/006/007/010/011/012 and QA-UI-001: **not accepted**. Historical initial FAIL, the current 0-test Design attempt and current 3 Player failures are kept separately; no green aggregate is claimed.
- Phone touch, phone forced-TV, TV emulator and physical TV/pульт: NOT RUN. Human visual review: PENDING. Host or image inspection does not replace these.
- Screenshots: only the reached television Player after-OK checkpoint/semantics were refreshed from the new diagnostic; the other five committed images remain historical (Design never reached them in this assignment). No new menu/Back image was invented. The six-file PNG set remains bounded.
- Human reviewer: open [six checkpoints](F30-evidence/checkpoints/) alongside their semantics and the ledger above. Review focus visibility/contrast, clipping and layout visually. Physical TV separately must exercise the actual remote/focus/Back/menu and TV layout. No human/TV PASS recorded.
- Skipped: three already PASS Design methods, full Design class/full suite, other tests, ADB/device/TV, release/FFmpeg and massive screenshots/fixtures, repeat Projects verification. No agent/review/merge/deployment started.

### Rework source fingerprints

- `app-tv/src/main/java/app/iptvplayer/ui/SettingsScreen.kt` SHA256 `f835051d876eeb20c26e0adc8c5829d90430e0f85fd6022e4092f016544add8d`
- `app-tv/src/testDebug/java/app/iptvplayer/PlayerFocusUiTest.kt` SHA256 `777c75f9f90c708ecd5d08ae1ebec414e9ab7db5717f2b18979b6a0c79553fec`
- `app-tv/src/testDebug/java/app/iptvplayer/DesignInteractionUiTest.kt` SHA256 `d5b399b1b255c0873672b75b42481e9b9f598bfb90a4dfa1d1ee582735732986`

### Previous HUMAN requests (history; arbiter assignment above supersedes run/scope requests)


- FERVOTV-30: назначить исправление production UI вне ownership задачи: TV More имеет цель 56×40dp; landscape Settings после Back теряет видимость Player; TV Settings не даёт фокус группам после D-pad Down. Воспроизведения и JUnit: .task-conveyor/task/F30-CHECK.md. После исправления нужен точечный прогон этих сценариев, недостигнутые проверки не приняты.
- FERVOTV-30: выполнить человеческий визуальный просмотр сохранённых checkpoints и отдельную физическую TV-приёмку; host assertions не подтверждают контраст фокуса, аппаратный пульт и весь QA-UI-001. ADB/device в этой задаче запрещены разделом «Пропустить».
- FERVOTV-30: разрешить новый scoped-прогон для диагностики ввода плеера: Play отсутствует после OK/Down в 3 host-конфигурациях; попытка Activity.dispatchKeyEvent не стартовала из-за host-lock (exit124, 30.069s). Проверенный вариант тестов восстановлен; причина и menu/Back остаются не проверены. См. F30-CHECK.md.

## Rework 2 — arbiter clarification after 7c771b9

Current assignment supersedes the older scope/run blockers above. Base: `43151e3f7bb9a556853fb2f30fdb69558b8b1422`; tested HEAD: `7c771b986449b3be79059f0910a90026e0256316` plus this working diff. Reviewed REWORK, TASK, branch log and base diff. Pre-existing deletion of LESSONS-NEW.md is left outside this change.

Production change is exactly RailItem height 48dp in LiveParts.kt, now explicitly authorized by TASK. RailItem's top/bottom callers in Rail and SectionRail's Live/Library/SectionFrame consumers were read. No VideoWindow/radio code, theme, dependency, core or F29 file changed. Earlier SettingsScreen hoisted scroll/remembered group/initial-return focus remains unchanged in this assignment.

PlayerFocusUiTest adds observation only: each fake engine play/pause/resume and its existing reset, composition session/engine state, and state plus semantics before OK/after OK/after Down. Real VodPlayer caller and its LaunchedEffect(play), save/close/end handling, LifecycleStartEffect and DisposableEffect initialization/disposal paths were read. `VodPlay` is a data class and LaunchedEffect uses its structural equality; no static evidence justified a production change or manually pausing/resetting state. Every existing assertion remains. Test diagnostic does not assert Android currentFocus (not a Compose-focus contract). Native ordinary keys still go through Activity.dispatchKeyEvent, no focus repair.

Assigned checks only, same wrapper/env/init and worker/fork/heap/common-lock/cleanup as earlier sections:

```sh
bash tools/run-scoped-check.sh --kind host --deadline 720 \
  --filter 'DesignInteractionUiTest.landscapeSettingsAfterTouchAndBack;televisionSettingsAfterOkAndBack;televisionMoreAfterRailOkAndBack' -- \
  bash /tmp/fervotv39-check.sh :app-tv:testDebugUnitTest \
  --tests app.iptvplayer.DesignInteractionUiTest.landscapeSettingsAfterTouchAndBack \
  --tests app.iptvplayer.DesignInteractionUiTest.televisionSettingsAfterOkAndBack \
  --tests app.iptvplayer.DesignInteractionUiTest.televisionMoreAfterRailOkAndBack --rerun

bash tools/run-scoped-check.sh --kind host --deadline 720 \
  --filter app.iptvplayer.PlayerFocusUiTest -- \
  bash /tmp/fervotv39-check.sh :app-tv:testDebugUnitTest \
  --tests app.iptvplayer.PlayerFocusUiTest --rerun
```

No repeats of previous three PASS Design cases, full suite, other tests, ADB/TV, release/FFmpeg, mass fixtures/checkpoints or Projects verification. `git diff --check` is required for this assignment. Human visual review and physical TV remain separate manual criteria, not host PASS.

### Rework 2 — Design result

Run `.gradle/scoped-check/run-m30j3ggp`: exit 1, elapsed 211.240s; 3 tests, 1 PASS, 2 failures, 0 errors, 0 skipped. Source/test Kotlin compiled transitively. Cleanup live_descendants=[], cleanup_errors=[]; exit collected.

| Method | Actual reached outcome |
| --- | --- |
| landscapeSettingsAfterTouchAndBack | PASS: Player settings row remains displayed and within viewport after Back; scroll restoration now verified |
| televisionMoreAfterRailOkAndBack | Rail 48dp target/viewport/non-overlap assertions PASS; then FAIL at initial Favorites focus (Focused=false), before Left/Right/OK/Back steps |
| televisionSettingsAfterOkAndBack | FAIL before OK: Player group Focused=false after natural Down traversal; subpage/return focus assertions not reached |

Evidence: F30-evidence/rework2/design-{result.json,output.log,junit.xml}. Updated only the four reached existing Design checkpoints: TV More list, landscape Settings before touch/after Back, TV Settings before OK (identical PNG bytes need no new diff). Three previous PASS scenarios remain intentionally unrun. Fixing RailItem geometry does not accept UI-005/006/007/010/011/012 or QA-UI-001.

The review's automatic downgrade confuses an absent UI semantics node (`ContentDescription=Play`) with existence of PlayerFocusUiTest.kt. The file exists; the broken contract is the missing expected control/focus after an interaction and the failing mandatory test. File existence does not establish a GO verdict.

### Rework 2 — Player diagnostic BLOCKED before Gradle

Run `.gradle/scoped-check/run-lpil99uc`: exit 124, elapsed 30.042s. Common host-lock remained busy; output.log is empty, Gradle did not start, 0 tests executed, no JUnit or skip count. Cleanup live_descendants=[], cleanup_errors=[]; runner exit collected. No retry, lock deletion, foreign-process termination, heap increase or subsequent workload.

The newly prepared engine lifecycle/state/semantics instrumentation was compiled transitively by the Design runner but never executed. It produces no new play/pause/resume evidence in this assignment. A two-line input-mode observation added after Design compilation was removed after the blocked attempt: final PlayerFocusUiTest source is the version already compiled by Design. No fabricated diagnostics/old logs are presented as new evidence. `player-key-delivery.txt` local preparation was cleared for the scheduled attempt; the previous real key log remains unchanged in F30-evidence/rework/player-key-delivery.txt.

Player source reset hypothesis is still unproven: all play resets are now instrumented for a permitted diagnostic, but the only executed native-input evidence remains the previous three failures at Play absence. No player production change, disabled test, direct engine pause or forced focus has been introduced. Menu/Back/restored launcher/geometry/seek remain NOT REACHED in the Player tests. The last assigned diagnostic attempt is spent; per TASK, no further automatic cycles and arbiter escalation is required. A lock-only run is not counted as a second completed runtime diagnostic or as PASS.

Evidence: F30-evidence/rework2/player-{lock-result.json,output.log}. Both assigned runner sessions finished, all own descendants are gone. No background Gradle/tests/server/ffmpeg/instrumentation left by this task.

### Rework 2 — current review ledger and handoff

- Rail 40dp defect: fixed to 48dp; TV More target/viewport/non-overlap assertions reached and PASS before the independent focus failure. Actual one-line diff is in RailItem only. Old ownership blocker resolved by TASK clarification.
- Landscape Settings scroll/return row: PASS in the assigned runtime test. Earlier source fix is now exercised.
- TV Settings initial/return focus: initial target still FAIL; later OK/subpage/return assertions not reached.
- TV More focus: new reachable FAIL on Favorites initial focus after geometry now passes; Left/Right/OK/Back not reached. MoreScreen/initial focus path is outside the newly permitted RailItem-only change; no expansion on assumption.
- Player A0: OPEN; last runner blocked before tests, previous Play absence persists as last runtime result. The ordinary Activity handled=true result does not prove a specific VodPlayer handler invocation. Root cause remains unresolved and the required lifecycle evidence has not run. Escalate to arbiter under the two-iteration limit, not another automatic trial.
- Current assignment counts: Design 3 tests/1 pass/2 failures/0 errors/0 skip, exit1; Player 0 tests (lock-only), exit124. The initial 3 PASS Design cases were not repeated and are not represented as a new full-class green result.
- UI-005/006/007/010/011/012 and QA-UI-001 are not accepted. Human visual review and physical TV/pульт remain PENDING/NOT RUN, separately from host checks. Phone touch/phone forced-TV/TV emulator were not run.
- Human reviewers: [six bounded PNG checkpoints and semantics](F30-evidence/checkpoints/) need manual focus contrast/visibility/clipping/layout review; TV hardware must independently exercise real remote and OK/menu/Back. Four reached Design checkpoints were refreshed; player/portrait More images remain historical. No claim that all six images were regenerated or that human review passed.
- `git diff --check`: PASS. Only the two authorized runner attempts; no full suite, old PASS cases, outside tests, ADB/device/TV, release/FFmpeg, mass fixtures/screenshots, repeated Projects verification or auto agents/review/merge/deployment.

### Rework 2 — final source fingerprints

- `app-tv/src/main/java/app/iptvplayer/ui/LiveParts.kt` SHA256 `7e26105047de245e68837f8b44bf345f4005d4a88a50eb2ddfd76cbead268c00`
- `app-tv/src/main/java/app/iptvplayer/ui/SettingsScreen.kt` SHA256 `f835051d876eeb20c26e0adc8c5829d90430e0f85fd6022e4092f016544add8d`
- `app-tv/src/testDebug/java/app/iptvplayer/PlayerFocusUiTest.kt` SHA256 `b139bc794c951a66312e0e12f5a23f70bc1031f1c30177b510a705dc65c5a463`
- `app-tv/src/testDebug/java/app/iptvplayer/DesignInteractionUiTest.kt` SHA256 `d5b399b1b255c0873672b75b42481e9b9f598bfb90a4dfa1d1ee582735732986`

### Previous HUMAN requests before rework 2 (historical)

- FERVOTV-30: расширить ownership на фактический app-tv/src/main/java/app/iptvplayer/ui/LiveParts.kt (RailItem, строка .height(if (tv) 40.dp else 48.dp)); разрешить минимальную высоту 48dp и один runner720 для трёх Design-методов из TASK. Sections.kt только вызывает Rail: дублировать UI/обходить ownership нельзя. Settings scroll/initial-return focus уже исправлены и скомпилированы; Design runtime не проверен: единственный назначенный runner остановился до тестов на исправленной затем ошибке vararg Key. См. F30-CHECK.md, rework/design-result.json.
- FERVOTV-30: назначить следующий ограниченный диагностический PlayerFocusUiTest: Activity.dispatchKeyEvent получил handled=true на OK/Down при windowFocus=true, но Play отсутствует во всех 3 методах (3 failures); Activity.currentFocus=null. Нужны наблюдение play/pause/resume fake engine и state/focused semantics вокруг первого ключа, без принудительного focus/engine pause. Production-причина не доказана, меню/Back/геометрия не достигнуты. Назначенный единственный прогон завершён; повтор/правка core без назначения запрещены. Evidence: F30-evidence/rework/player-* и F30-CHECK.md.
- FERVOTV-30: человеческий визуальный просмотр шести PNG в .task-conveyor/task/F30-evidence/checkpoints/ вместе с F30-CHECK.md; пять Design/More изображений исторические, television Player after-OK обновлён. Проверить видимость/контраст фокуса, клиппинг и геометрию глазами; отдельно физический TV/аппаратный пульт, OK/menu/Back. Эти manual критерии не подтверждены host/JUnit, device в этой задаче запрещён.

## Review correction after 418635b — whitespace and run authorization

Reviewed current REWORK.md/TASK.md, branch log and epic-base diff. Review whitespace finding confirmed: the Gradle daemon notice had one trailing ASCII space in each of five committed logs (initial Design/Player, rework Design/Player and rework2 Design). Removed only that space. Committed copies are now whitespace-normalized transcripts; original raw runner output under `.gradle/scoped-check/run-*/output.log` is unchanged. No test result, command, failure, count, timing, metadata or screenshot changed.

Correction to earlier `git diff --check: PASS` statements: those checks covered then-uncommitted changes, not all committed branch evidence. They did not substantiate a clean whole-branch diff; review correctly found the missed committed log whitespace. The corrected check uses the complete staged diff against merge-base `43151e3f7bb9a556853fb2f30fdb69558b8b1422`, including the normalized logs and this report:

```sh
git diff --cached --check 43151e3f7bb9a556853fb2f30fdb69558b8b1422
```

Result: PASS, exit 0. No Java/Kotlin/source/test/config change in this correction, so no compilation or runtime workload. No new host assignment is present in TASK.md after the two spent runner attempts; its explicit two-iteration/escalation limit remains binding. Did not reuse old single-run authorization or rerun already PASS checks. The task's required escalation/remaining questions are still recorded in HUMAN.md; no new speculative UI/focus fix or weakened assertion.

Current acceptance remains unchanged: landscape Settings PASS and rail 48dp geometry PASS; two TV Design focus failures remain; latest executed Player evidence still three Play failures, last diagnostic blocked before Gradle with tests0. Menu/Back criteria remain unreached where recorded. UI-005/006/007/010/011/012 and QA-UI-001 are not accepted. Human visual review/physical TV are separate pending manual criteria. Full suite, device/ADB/TV and additional host cycles skipped. No background processes started by this correction.
