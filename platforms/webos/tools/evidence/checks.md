# FERVOTV-67: fourth review follow-up, 2026-12-13

Only the test assertion changed: it now independently requires
`api/f67-entry.js` in `report.entryScripts`, in addition to checking packaged bytes.

- `node --check platforms/webos/tests/player/adapter.test.js` — PASS (exit 0).
- `CHROMIUM_EXECUTABLE=/opt/google/chrome/chrome node --test --test-name-pattern '^entry script dependencies' platforms/webos/tests/player/adapter.test.js`
  — PASS (exit 0), **1/1**, runner duration **7271.015943 ms** (test body 5685.338736 ms).
  Full output: `entry-script-results.txt`.
- Separately, that selected scenario performs ares-package 3.2.6 and verification
  of every extracted IPK file in its own temporary fixture — PASS (child exit 0).
  Symlink refusals remain expected exit 1; unrelated files remain excluded; the
  headless offline fixture menu opens without page errors.

No production JavaScript, build logic or resource list changed. The previous
9/9 scoped result, primary IPK resource report and MP4 playback evidence below
remain applicable to the unchanged production sources; those passed checks were
not repeated. No new hardware claim is made. MPT-002/004/008–011 remain частично
as documented in `../README.md`; the test-only assertion does not change the scoped
specification or FERVOTV-76 remainder.

## Prior verification at 95fa9a1, 2026-12-12

- `node --check platforms/webos/tools/build.cjs` — PASS (exit 0).
- `node --check platforms/webos/tests/player/adapter.test.js` — PASS (exit 0).
- `node platforms/webos/tools/build.cjs` — PASS (exit 0): clean staging,
  pinned ares-package 3.2.6; every extracted IPK app file compared with staging;
  inventory matches `tools/resources.json` plus local entry scripts; all final
  JS parsed as ES5 and CSS parsed with fallback inventory.
- `CHROMIUM_EXECUTABLE=/opt/google/chrome/chrome node --test platforms/webos/tests/player/adapter.test.js`
  — PASS (exit 0), 9/9. Linux headless Chrome 159.0.8154.58, offline file://.

The build compares both full relative-path inventories using the same `.sort()`.
The existing safe temporary build regression now includes root `api.js` alongside
`api/client.js` and a synthetic `api/f67-entry.js?v=fixture#dependency`. All are
copied byte-identically and survive ares-package/extracted-IPK verification; the
headless fixture startup consumes the new module and opens the Movies menu.
This reproduces the previously failing root-file/directory ordering case.

Fixture inputs now include `report.entryScripts` as well as `allowlist.shared`.
The synthetic module uses its own namespace and does not replace a real sources
module that may arrive from a sibling branch. Symlink rejection for LICENSE and
player/adapter.js, and exclusion of unrelated private.m3u/assets/private.js,
continue to pass inside owned mkdtemp trees only.

Additional targeted integration for the second review finding:

- Create an isolated temp repository from the approved task inputs; overlay only
  `web-ui/index.html` and `web-ui/api/live.js` read from FERVOTV-66 revision
  `6017660b0898cc1b9e7d50f58e83a18a45a0aaa6`. No working branch is switched or merged.
- In that temp repository, `node platforms/webos/tools/build.cjs` — exit 0,
  ares-package and extracted-IPK inventory/resource checks pass, api/live.js present.
- In that same temp repository,
  `CHROMIUM_EXECUTABLE=/opt/google/chrome/chrome node --test --test-name-pattern '^entry script dependencies' platforms/webos/tests/player/adapter.test.js`
  — PASS (exit 0), 1/1. The test inherits api/live.js before negative symlink checks,
  builds its nested fixture, and opens its offline menu without page errors.
- The owned temp repository is removed afterwards. Results are saved in
  `sibling-entry-report.json` and `sibling-entry-results.txt`. This checks packaging
  and fixture inputs, not foreign API behavior or merged-wave acceptance.

Existing player checks pass: finite VOD boundary clamp, seekable gap refusal,
no live-seek even with finite duration, invalid-source audio safety, retained Retry
node/focus and Enter action after codec errors, pointer and Back restoration.
MP4 H.264/AAC advances and produces decoded frames; actual measurements are in
`runtime-report.json`. Host file:// HLS/TS reports media error 4 / UNSUPPORTED;
**native LG HLS playback is NOT TESTED**.

**Slice status: частично.** MPT-002/004/008–011 remain scoped in `../README.md`.
TV installation, physical Magic Remote, native LG video/audio/tracks, Chromium 38
execution and old CSS layout remain unverified for FERVOTV-76. No accepted hardware
or store status is assigned. Static CSS checks do not certify old-runtime layout.

Skipped per TASK.md: full test suites, store release, other routes/APIs/storage,
repeat GitHub Projects state reads. Common specification/roadmap files are owned
by the epic finalizer and are unchanged.
