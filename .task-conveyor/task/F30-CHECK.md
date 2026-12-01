# FERVOTV-30 — host geometry and focus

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
