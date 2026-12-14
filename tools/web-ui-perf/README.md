> FERVOTV-79: Compose comparison harness retired. Historical commands below require
> revision `8223097`; its evidence and arithmetic remain historical, not acceptance of the WebView-only APK.

# Compose / whole-site comparison (FERVOTV-75)

The production client is unchanged. `profile.gradle` adds the complete website and
the benchmark sources only to the isolated `.uitest` / `.uitest.test` APKs.
No new dependency is required. `compare.py` reports samples, median, min/max,
sample standard deviation and web delta relative to Compose. Empty samples remain
`NOT_MEASURED`; an absent product maximum remains `OPEN_THRESHOLD`. One observation
has no standard deviation. Even three samples within a supplied diagnostic maximum
do not establish product/hardware acceptance (`acceptance: NOT_ACCEPTED`).

## The two arithmetic examples

```sh
python3 tools/run-scoped-check.py --kind host --deadline 30 --filter web-ui-perf.TwoExamples -- \
  python3 tools/web-ui-perf/test_compare.py
python3 tools/web-ui-perf/compare.py tools/web-ui-perf/examples/measured.json
python3 tools/web-ui-perf/compare.py tools/web-ui-perf/examples/incomplete.json
```

These are explicitly synthetic, not device results. The first example exercises
spread, delta, insufficient repeats and both sides of a maximum; the second
preserves absent evidence. The two tests also reject invalid samples/missing context.

## Historical paired capture (do not repeat during the current rework)

Use the repository's [limits](../../docs/TESTING.md). The input timestamps require
API 26+. Select an explicit serial
in `device` state; do not start an emulator or change system TV/DPI/network settings.
The Gradle cache must already contain the pinned dependencies for offline builds.
On this host the writable cache was copied from `~/.gradle/{caches,wrapper}` into
`.gradle/web-ui-perf/`. Copy the existing debug signing key there as well so
`install -r` works; AGP requires its parent directory to be writable.

```sh
JAVA_HOME=/home/divarion_d/.local/share/jdk-17 \
ANDROID_HOME=/home/divarion_d/Android/Sdk \
GRADLE_USER_HOME="$PWD/.gradle/web-ui-perf" \
FERVO_PERF_KEYSTORE="$PWD/.gradle/web-ui-perf/debug.keystore" \
python3 tools/run-scoped-check.py --kind build --deadline 720 --filter PerfPairTest -- \
  ./gradlew -I tools/web-ui-perf/profile.gradle --offline --no-daemon --no-watch-fs \
  -Dorg.gradle.native=false --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process \
  --console=plain :app-tv:assembleUiTest :app-tv:assembleUiTestAndroidTest

python3 tools/run-scoped-check.py --kind host --deadline 300 --filter PerfPairTest.pair -- \
  python3 tools/web-ui-perf/run_pair.py \
  --serial <explicit-serial> --adb /home/divarion_d/Android/Sdk/platform-tools/adb \
  --media-dir <synthetic-media-directory> --out .gradle/web-ui-perf/phone-pair

python3 tools/web-ui-perf/compare.py .gradle/web-ui-perf/phone-pair/capture.json
```

If the standard runner exits 124 **before launching its command** because a
neighbouring worktree holds the host lock, wait for that same lock explicitly;
do not restart a timed-out device workload. The recorded pair used this form:

```sh
flock -w 180 /tmp/fervotv-p0p3-host.lock \
  timeout --signal=TERM --kill-after=20s 300s \
  python3 tools/web-ui-perf/run_pair.py \
  --serial <explicit-serial> --adb /home/divarion_d/Android/Sdk/platform-tools/adb \
  --media-dir .gradle/web-ui-perf/media --out .gradle/web-ui-perf/phone-pair
```

`--media-dir` needs the existing media-test-server fixtures, including `playlist.m3u`
and `multi.mp4`; it must contain only synthetic media. The recorded fixture used
`.gradle/web-ui-perf/media`: the existing synthetic MP4 from
`FervoTV/.gradle/dec1-acceptance/media` was copied with a fresh local M3U because
that older directory's `playlist.m3u` was a stale symlink.
Do not replace it with a provider playlist.
The runner owns the serial lock and one loopback media server/reverse on 8765;
an occupied package/lock/port is a blocker. It takes a private tar backup of
`.uitest` files/preferences/DB/WebView state before seeding, and restores it in
`finally`, including failure/cancellation. Backups and serial-bearing logs stay
under `.gradle/`; publish only the sanitized capture, instrumentation and supervisor
result. On a failed restore keep `profile-backup.tar` and stop; never clear a user
release/debug package. The driver waits for its server and synchronous ADB
children; the outer supervisor/timeout provides the final process bound.

One run contains fixture preparation and one Compose → web comparison, without
automatic retries. `prepare` and `pair` are separately filtered instrumentation
methods, not a test suite. An unsuccessful assertion retains partial evidence.
The same APK/profile/source/EPG is used for both routes. There is no demo-data timing.

## What the numbers mean

| Metric | Measurement boundary | Remaining limitation |
|---|---|---|
| `cold_start_ms` | `am force-stop`, absence of app process, `am start -W` reports COLD / TotalTime | First Android draw, not populated DOM or catalogue readiness; OS/disk/WebView service caches are not cleared |
| `first_frame_ms` | Native finger DOWN on first channel → Media3 `Player.Listener.onRenderedFirstFrame` | One observation per route, includes UI dispatch and common engine; no inference from position/buffering alone |
| `input_frame_ms` | Native DPAD_DOWN dispatch → first subsequent Window frame end (intended vsync + TOTAL_DURATION), six keys | Frame response proxy, not final focus/pixel acceptance or hardware remote latency |
| `epg_frame_ms` | Real Window `FrameMetrics.TOTAL_DURATION` during six native finger swipes of production guide | Frame counts are correlated samples, not independent pair repeats; visible rows/scrollTop must change; dropped callbacks are reported |
| `app_pss_kib` | Three `Debug.getMemoryInfo` PSS samples after guide scroll | App process only; isolated WebView renderer/GPU/decoder total and peak memory are not measured |

The profile has 400 channels and 57,600 programmes (144 half-hours per channel).
EPG time origin is written to the capture. Preview, automatic refresh and logos
are disabled through the existing fixture. TV override affects only `.uitest`.
Process-cold launches and the subsequent in-process activity measurements are
separate phases: the latter cannot establish process-cold playback time.
The fixed route order and debuggable build are diagnostic limits. Thresholds belong
to the product owner; [the route matrix](../../docs/qa/web-ui-route-matrix.md)
records the decision and the hardware remainder.

## Recorded outcome, 2026-12-13

The [saved capture](evidence/2026-12-13/capture.json) is **partial**: fixture
preparation passed, cold launches were 1868/2140 ms (Compose/web, one observation
each). The paired instrumentation failed after 23.845 s at the first DPAD frame
wait. It did not reach decoded video, EPG swipes or PSS, and has no completed input
series. The cause of the missing suitable callback is not established by this
capture; do not infer a product regression or locked phone. Data restoration and
server/reverse cleanup succeeded. No device retry was made after the timeout.
Clock/window-focus/callback diagnostics and the four unfinished measurements are
an explicit remainder for the arbiter, not an accepted benchmark. Arithmetic
examples and Kotlin/Python compilation passed; they do not replace device evidence.

## Review regression checks and the single readiness probe

`run_pair.py` removes the old device `perf-pair.json` **before** starting
instrumentation. If startup fails before the test body executes, no old metric is
read; a newly written partial result is still retained. Cold samples also require
the exact expected Activity: MainActivity for Compose, web.DesignActivity for web.
Fallback to Compose is an error before recording a web sample. These fixes do not
invalidate the saved cold values, whose logs already name the correct Activity.

```sh
python3 tools/run-scoped-check.py --kind host --deadline 30 --filter web-ui-perf.DriverRegression -- \
  python3 tools/web-ui-perf/test_run_pair.py
```

The two host regressions fake ADB and the server; they never connect to a phone.
They cover failed instrumentation startup (including nonzero ADB exit) with stale
metrics present, and web fallback to MainActivity. The unchanged arithmetic
examples do not need another run.

After the scoped Kotlin build above, the only device check for this rework is:

```sh
ANDROID_SERIAL=<explicit-serial> ADB=/home/divarion_d/Android/Sdk/platform-tools/adb \
python3 tools/run-scoped-check.py --kind device --deadline 60 \
  --filter app.iptvplayer.PerfPairTest#diagnoseFirstInput --mode phone-forced-tv
```

The probe uses BoundedDeviceRule's minimal 24-channel fixture, ActivityScenario,
UiAutomation and real Window FrameMetrics. No EPG import, media server, decoded
video, six swipes or PSS collection is performed. It saves lifecycle/window/key
focus, real clocks, virtual clock state and at most 64 raw callbacks in
`files/perf-input-diagnostic.json`, including failure and listener/thread cleanup.
Fixture preferences/mode restoration belongs to BoundedDeviceRule; the outer
device runner stops both test packages and reports descendant cleanup.

The old Compose rule is deliberately retained **for diagnosis**: readiness is
synchronized before the interval, then one DPAD is injected and native callbacks
are awaited for at most 1500 ms without advancing Compose time. A separate marked
`compose.waitForIdle` control runs after that interval, with no second key or
forced redraw. A frozen virtual clock followed by clock progress/new native
callbacks and changed focus during that control identifies a harness clock stall.
A background frame without changed input focus cannot pass as an input response.
This control never creates a performance sample or changes NOT_MEASURED gates.
Do not repeat the probe automatically after timeout. A future benchmark must use
production clocks without a Compose test rule in its measured path.

The [single saved readiness probe](evidence/2026-12-13-rework/diagnostic.json)
returned `REAL_INPUT_FRAME_OBSERVED`: focus changed and a native input frame
arrived while Compose time stayed at 192 ms. The out-of-interval control advanced
it to 256 ms. Thus the clock-stall hypothesis was not confirmed in this smaller
landscape profile. The historical portrait/400-channel timeout remains unexplained;
its FAIL and missing metrics are unchanged. See the route matrix for the separate
bounded measurement plan; no full benchmark or arithmetic-example rerun was made.

## Portrait native input only (FERVOTV-81)

`NativeInputPerfTest#portraitComposeWeb` is a separate harness with no Compose test
rule or virtual clock. `profile.gradle` already includes its directory; production
sources and the historical `PerfPairTest` remain unchanged. Build the isolated APK
pair with the build command above, filter `NativeInputPerfTest.portraitComposeWeb`,
the existing signing key/cache, one worker and the unchanged 1 GiB heap. Then run
exactly once (both locks are required):

```sh
python3 tools/run-scoped-check.py --kind host --deadline 300 \
  --filter app.iptvplayer.NativeInputPerfTest#portraitComposeWeb -- \
  python3 tools/web-ui-perf/run_pair.py --input-only \
  --serial <explicit-serial> --adb /home/divarion_d/Android/Sdk/platform-tools/adb \
  --out tools/web-ui-perf/build/portrait-input
```

This uses one instrumentation method, including one ≤120 s preparation of 400
channels / 57,600 programmes, followed by Compose → web, ≤60 s each. Only Activity
orientation is changed to portrait and restored before closing it. No device DPI,
system TV/network setting, media server/reverse, cold launch, playback, EPG swipe
or memory measurement is involved. The driver installs with `-r -t`, snapshots
the isolated files/preferences/DB/WebView profile, deletes the old input JSON
before instrumentation, and retrieves a newly written partial JSON even on failure.
It restores the private snapshot in `finally`, stops its packages and records any
remaining package processes and cleanup errors. The outer supervisor records host
descendants and exit code. Keep backup/logs/APKs private in ignored `build/`.

The 300 s outer deadline includes up to 30 s waiting for the host lock. The input
driver therefore has 260 s total: at most 190 s for preflight/install/backup and
instrumentation, then a shared absolute deadline with 70 s reserved for cleanup;
10 s remain for exit/reporting before supervisor TERM. Cleanup allows 5 s for
the JSON pull, each of two package stops, profile removal and process check,
and 30 s for tar restore. Restoring/verifying the screen setting takes two more
5 s commands (65 s total plus 5 s overhead). Every command is also
capped by the remaining shared budget. The native 120/60/60 s phase caps are
upper limits within this overall budget, not additive time allowances. A timed
out restore records an error and retains the private backup for recovery.

For an owner-authorized unlocked phone, input-only setup saves the exact global
`stay_on_while_plugged_in` value, temporarily enables staying awake while powered,
sends WAKEUP and dismisses the keyguard before any instrumentation. This keeps
the screen on during fixture preparation without changing screen timeout, DPI,
system TV or network settings. Cleanup restores the original value (including an
absent setting) and checks it, even on early failure. The capture records the
before/during setting and `screen_setting_restored`; this setup is outside the
measured intervals for both clients.

Readiness records Activity lifecycle, focus, decor bounds, resource metrics, insets,
touch/TV mode and baseline native callbacks. Each of up to six sequential native
DPAD_DOWN actions requires changed focus plus a positive, non-first-draw Window
frame whose intended-vsync timestamp follows dispatch. Raw FrameMetrics and three
real clocks are retained (up to 512 callbacks per route, with full count/drops).
The 1500 ms input wait has no redraw or clock-advance control. Stop on the first
error; do not retry this device workload. Data preparation and route navigation/
initial focus are outside the measured intervals. Web focus is read from the DOM;
Compose focus from UiAutomation accessibility, without Compose synchronization.

Both clients first open the shared seeded SQLite profile in the same process, in
fixed order; ART/SQLite are warm from preparation, WebView starts from a cleared
profile, and OS/disk/service caches are not reset. This is diagnostic n=1, with six
correlated actions per route. Differences in real geometry/mode are reported as
`NOT_COMPARABLE`; even matching geometry only gives `CONDITIONAL_N1`. Next frame
is a proxy, not final pixels/focus latency or hardware remote acceptance. No
product thresholds, spread or general performance acceptance follow from it.

The scoped `test_run_pair.py` checks input-only freshness after startup failure,
retention of a fresh partial result, exact expected Activity, profile restore and
the absence of cold/media/EPG/PSS operations, using fake ADB only. Run its existing
30 s host command after `python3 -m py_compile` on changed Python files.
Two additional fake-clock regressions cover the maximum host-lock wait, late
instrumentation success/timeout with slow cleanup, and a hung restore. All seven
host tests passed in the [A2 rework](../../docs/qa/evidence/web-ui-input/2026-12-13-rework/host-tests.txt);
the Android harness/profile and device evidence were not rerun or changed.

The [F81 attempt](../../docs/qa/web-ui-route-matrix.md#fervotv-81-portrait-input-после-fervotv-59--частично-device-blocked)
on 2026-12-13 was blocked at preflight by an already running `.uitest` package.
Build and five host tests passed; instrumentation never started, no fixture was
seeded and neither route has input measurements. No package was stopped or APK
installed, no profile/orientation setting changed, and no retry was made. Source,
APK and environment hashes plus the failed attempt/cleanup are saved under
`docs/qa/evidence/web-ui-input/2026-12-13/`. The owner of that process must release
the package before a separately authorized bounded attempt. Historical F75
results and all unmeasured performance gates remain unchanged.

A separately authorized attempt after the owner reported releasing the phone
also stopped at the occupied-package preflight (exit 1, 0.785 s). It used the A2
driver and the unchanged, hash-verified APK pair; no instrumentation or install
started and no settings/profile changed. See
`docs/qa/evidence/web-ui-input/2026-12-13-authorized/`. No automatic retry was made.
The next assignment needs exclusive package access or explicit authorization to
stop those two isolated packages immediately before the scenario. Portrait input
and route comparability remain unmeasured.

The owner then explicitly authorized stopping the two isolated packages. Both
were force-stopped under host/serial locks and verified absent before one new
attempt using the same APKs. Preparation passed in 24.713 s (400 channels / 57,600
programmes, preview off); instrumentation failed at `compose.readiness` before
any DPAD. MainActivity briefly reached RESUMED, then PAUSED/STOPPED; last snapshot
had no window focus, shown=false and zero native callbacks. Decor was 1080×2460,
resources 1080×2232, densityDpi 480, insets 0/108/0/120. The cause of the readiness
failure is unresolved; this is not a DPAD latency result or explanation of F75.
The [saved partial result](../../docs/qa/evidence/web-ui-input/2026-12-13-released/capture.json)
and [supervisor](../../docs/qa/evidence/web-ui-input/2026-12-13-released/device-result.json)
record exit 1 / 60.747 s, profile restored, no remaining packages/host descendants
or cleanup errors. No retry or web route followed the timeout. The occupied
package blocker is resolved; readiness diagnosis requires a separate bounded
assignment. Input/viewport comparability and acceptance remain open.

After explicit permission to wake/unlock the password-free phone, input-only setup
now keeps the screen awake through preparation and restores the original stay-on
setting in cleanup. Eight scoped host tests passed, including original values
0/3/absent and an early wake failure. The
[new device result](../../docs/qa/evidence/web-ui-input/2026-12-13-awake/capture.json)
still failed at `compose.readiness`, but the window stayed RESUMED/focused/shown
and delivered 16 native callbacks. The collector did not confirm Perf 001 or an
element's key focus (`focused_nodes=[]`); it did not record root package/node count,
so this result does not establish that the channel was absent. DPAD/web were not
started. Profile and stay-on 0→7→0 were restored, with no remaining processes or
cleanup errors; supervisor exit 1 / 58.084 s. No retry followed the timeout.
The remaining diagnostic work concerns catalogue/accessibility readiness, with
screen/package access resolved. See the route matrix for the partial acceptance.


## Compose accessibility before input (FERVOTV-84)

`NativeInputPerfTest#diagnoseComposeAccessibility` reuses preparation, lifecycle,
Window callbacks and cleanup, then stops at Compose readiness. It never dispatches
DPAD, launches web or forms a measurement pair. The existing 20 s readiness wait
and 60 s route limit are unchanged; no Compose test clock is installed or advanced.
The report keeps the initial/latest window, View input focus and accessibility
focus separately. Before package filtering it records whether the active root
exists plus its package/window/class; foreign roots are rejected without reading
their content. The synthetic tree is bounded to 256 nodes and 160 characters per
text/description, with parent indices, visits, stale nodes, truncation and errors.
`focused_nodes` keeps the original untruncated text/description/bounds projection
used to compare input focus. Traversal indices and accessibility-focus flags stay
in the diagnostic tree and never participate in that comparison (review A1).
Perf 001 is matched by text or contentDescription, with visibility/focus/bounds.
Independent DB counts, selected catalogue count/first channel and preview state
are saved before Activity launch. This is diagnostic evidence, not visual acceptance.

Build both APKs once with the command above and the same key/cache. Only after
build exit 0 run **once**, with an explicit serial and the standard host supervisor:

```sh
python3 tools/run-scoped-check.py --kind host --deadline 300 \
  --filter app.iptvplayer.NativeInputPerfTest#diagnoseComposeAccessibility -- \
  python3 tools/web-ui-perf/run_pair.py --compose-diagnostic \
  --serial <explicit-serial> --adb /home/divarion_d/Android/Sdk/platform-tools/adb \
  --out tools/web-ui-perf/build/compose-accessibility
```

The serial lock is nonblocking. Budget: 30 s host-lock + 180 s work + 80 s cleanup
(including screenshot pull and re-reading the restored private profile archive) + 10 s exit margin.
Setup still wakes the phone and keeps it awake, restoring the original stay-on
setting; instrumentation uses the same non-touch-mode setup as F81 before reading
initial focus, with no navigation input. Only `.uitest`/`.uitest.test` are installed
with `-r -t`; signature mismatch fails without uninstall/data clear. The driver
removes its old diagnostic JSON before launch and reads only the new
`perf-compose-readiness.json` in finally. First busy/error/timeout ends this assignment;
never retry or run `portraitComposeWeb`/`diagnoseFirstInput` afterward. Keep raw logs,
source snapshots and the private profile archive in ignored build output; publish
sanitized capture/supervisor data and source/APK hashes only. Readiness success
still leaves DPAD/web input, comparative performance, thresholds and TV acceptance open.

The [single F84 attempt](../../docs/qa/web-ui-route-matrix.md#fervotv-84-compose-accessibility-до-input--частично)
on 2026-12-13 retained a readiness timeout: correct catalogue and target-package
root/45 category nodes, no Perf 001 node or element focus, 17 native callbacks,
0 DPAD/web. The 360 dp forced-TV wide layout is a plausible constraint on the
channel column; its runtime width remains unmeasured. Profile/stay-on were restored;
the initial profile comparison failed, but a separate read-only archive check found
no missing/extra files or content/permission differences. Both results are retained.
No device retry followed; input/performance/hardware acceptance stays open.

## Compose runtime geometry and immediate restore reread (FERVOTV-85)

The same Compose-only method opts into passive `LiveScreen` probes through an
Activity intent flag, restricted to `.uitest`. Other packages return the original
modifier. Probes forward the parent's constraints, child size and placement without
requesting focus or changing dimensions. The wide/compact/phone branch, root, rail,
columns, categories, channelArea, preview column and Perf 001 record composition,
measure/placement/focus callbacks separately. Measurements include raw px constraints,
size, position and clipped window bounds. Missing callbacks/nodes stay explicit;
a zero-width list must not be inferred from Activity bounds alone. Diagnostic-only
semantics tags are mapped to accessibility resource IDs; absent matches do not prove
that a Compose element has input focus. Window/View input, Compose element input and
accessibility focus remain separate. Existing input-focus comparison stays unchanged.

Fresh partial JSON is written during readiness as well as in finally. One screenshot
is retained only from the prepared synthetic Compose screen with a ready window;
a screenshot error is recorded separately and does not skip lifecycle cleanup.
The original channel-visible/focused readiness assertion remains in force: a geometry
capture can therefore finish as PARTIAL/BLOCKED. No follow-up input attempt is implied.

Budget for this diagnostic: 30 s host-lock + 180 s work + 80 s cleanup (including
fresh JSON, screenshot pull, profile restore and its immediate reread) + 10 s exit
margin = 300 s. Preparation is still bounded to 120 s and runtime to 60 s. Build the
isolated APK pair first with the same profile/key/cache, then use the existing
`--compose-diagnostic` command exactly once with a new private output directory.
On filesystems that ignore Unix permission bits, put the ignored `build/` root on
a private Linux filesystem (a local symlink to a 0700 temporary directory suffices).
Do not publish that symlink, raw logs, serial, profile paths or tar archives.

`verify_restored_profile` writes the **first** reread byte-for-byte as
`profile-immediate-reread.tar` (0600) before parsing either archive. A truncated or
unreadable tar leaves the original bytes intact, `profile_archive_restored=false`
and safe SHA256/status `UNVERIFIED`; the parse error still reaches cleanup. A valid
mismatch also retains the archive. Only a fully parsed MATCH removes the redundant
reread. The original `profile-backup.tar` is never overwritten.
Only MATCH/MISMATCH, tar SHA256 and counts of missing/added/type/mode/link/hash
changes enter public capture; neither filenames nor link targets/content are copied.
Tar order and directory mtimes remain ignored, content and permissions remain strict.
There is no automatic reread/restore retry and a mismatch never becomes PASS.
The historical F84 error remains unresolved because its immediate reread was not
retained; the later matching read is separate evidence.

The [F85 runtime evidence](../../docs/qa/web-ui-route-matrix.md#fervotv-85-runtime-геометрия-compose-portrait--частично)
confirms channelArea constraints width 0 px and Perf 001 size 0×168 px on the same
phone in portrait. Perf 001 has Compose input focus while remaining invisible and
absent from accessibility. The single attempt is PARTIAL/NOT_COMPARABLE. Its first
restore reread reports missing=59/hash=1 and is retained privately; a shorter matching
DB prefix is consistent with restore/read overlap, but the mechanism and final
profile state remain unverified. Stay-on/stored preferences match; no second device
read or restore was performed. The next read-only profile check and layout assignment
are handed to the conveyor arbiter; input/visual/hardware acceptance remains open.
