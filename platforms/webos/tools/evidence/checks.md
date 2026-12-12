# FERVOTV-67: checks, 2026-12-12

- `node --check platforms/webos/player/adapter.js` — PASS.
- `node --check platforms/webos/app/bootstrap.js` — PASS.
- `node --check platforms/webos/tests/player/adapter.test.js` — PASS.
- `node --check platforms/webos/tools/build.cjs` — PASS.
- `node platforms/webos/tools/build.cjs` — PASS; clean staging,
  pinned ares-package 3.2.6, extracted IPK verified, final JS ES5 and CSS parsed.
- `CHROMIUM_EXECUTABLE=/opt/google/chrome/chrome node --test platforms/webos/tests/player/adapter.test.js`
  — PASS, 5/5. Linux headless Chrome 159.0.8154.58, offline file:// staging.
- MP4 H.264/AAC — advancing time and decoded frames confirmed; exact measurements
  in `runtime-report.json`. Pointer focus and Back to the player launch control passed;
  root Back calls the platform exit path.
- HLS v3 / TS / H.264/AAC — host MIME probe positive but file:// media load returned
  error 4, correctly mapped to UNSUPPORTED. **Native LG HLS playback is NOT TESTED.**
- Initial bundled Chromium 141 run rejected the MP4 demo with media error 4 despite
  its positive generic MP4 MIME probe. The successful playback run used installed
  Google Chrome, with an isolated headless profile. No GUI was opened.

**Slice status: частично.** Packaging and host checks passed; installation, actual
Magic Remote, native LG video/audio/tracks, Chromium 38 execution and old CSS layout
remain unverified for FERVOTV-76. No accepted hardware or store status is assigned.
The static CSS inventory is not a full compatibility or visual acceptance report.

Skipped as TASK.md requires: full test suites, store release, other routes,
repeat GitHub Projects state reads. Kotlin/Android sources are untouched.
Common specification/roadmap files are outside this task's ownership; the scoped
MPT-002/004/008–011 report is in `../README.md` for the epic finalizer.
