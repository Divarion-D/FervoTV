# FERVOTV-67: checks after both reviews, 2026-12-12

- `node --check platforms/webos/player/adapter.js` — PASS (exit 0).
- `node --check platforms/webos/tools/build.cjs` — PASS (exit 0).
- `node --check platforms/webos/tests/player/adapter.test.js` — PASS (exit 0).
- `node platforms/webos/tools/build.cjs` — PASS (exit 0); clean staging,
  pinned ares-package 3.2.6, extracted IPK verified against staging and explicit
  `tools/resources.json`, final JS ES5 and CSS parsed.
- Exclusion check in 284d07b (same allowlist/build logic): build exited 0 with
  three temporary, unlisted synthetic sentinels:
  `web-ui/f67-review-private.m3u`, `web-ui/assets/f67-review-private.js`,
  `platforms/webos/app/f67-review-private.json`. None entered staging or the IPK;
  all three were removed after the build. No real playlist/credential was used.
- `CHROMIUM_EXECUTABLE=/opt/google/chrome/chrome node --test platforms/webos/tests/player/adapter.test.js`
  — PASS (exit 0), 8/8. Linux headless Chrome 159.0.8154.58, offline file:// staging.
- Regressions: seek below zero / above duration clamps to the film boundary;
  a genuine unseekable gap remains blocked; a live entry without a VOD key cannot
  seek even with a finite duration and available ranges; malformed open followed by audio
  selection does not throw or reload; packaged inventory matches the allowlist.
- Browser player regression: paused at 6 seconds, clicked −10, confirmed 0:00.
  Injected repeated media error 4, confirmed the same retry button remains focused,
  pressed Enter and observed a new load. Back restored the original launch button.
  The injected error waits for seek completion to avoid unrelated late canplay.
- MP4 H.264/AAC — advancing time and decoded frames confirmed; exact measurements
  in `runtime-report.json`. Pointer focus and root platform exit passed.
- HLS v3 / TS / H.264/AAC — host MIME probe positive but file:// media load returned
  error 4, correctly mapped to UNSUPPORTED. **Native LG HLS playback is NOT TESTED.**

**Slice status: частично.** Packaging and host checks passed; installation, actual
Magic Remote, native LG video/audio/tracks, Chromium 38 execution and old CSS layout
remain unverified for FERVOTV-76. No accepted hardware or store status is assigned.
The static CSS inventory is not a full compatibility or visual acceptance report.

Skipped as TASK.md requires: full test suites, store release, other routes,
repeat GitHub Projects state reads. Kotlin/Android sources are untouched.
Common specification/roadmap files are outside this task's ownership; the scoped
MPT-002/004/008–011 report is in `../README.md` for the epic finalizer.
