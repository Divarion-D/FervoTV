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
