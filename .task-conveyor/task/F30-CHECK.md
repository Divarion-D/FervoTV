# FERVOTV-30 — host geometry and focus

Текущая доработка по REWORK и решению арбитра описана в конце, в разделе «Rework 01.12.2026». Ниже сохранена история первоначальной сдачи; её FAIL не переименованы в PASS.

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
