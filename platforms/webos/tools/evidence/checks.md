# FERVOTV-67: second review follow-up, 2026-12-12

- `node --check platforms/webos/tools/build.cjs` — PASS (exit 0).
- `node --check platforms/webos/tests/player/adapter.test.js` — PASS (exit 0).
- `node platforms/webos/tools/build.cjs` — PASS (exit 0): clean staging,
  pinned ares-package 3.2.6; every extracted IPK app file compared with staging;
  inventory matches `tools/resources.json` plus local entry scripts; all final
  JS parsed as ES5 and CSS parsed with fallback inventory.
- `CHROMIUM_EXECUTABLE=/opt/google/chrome/chrome node --test platforms/webos/tests/player/adapter.test.js`
  — PASS (exit 0), 9/9. Linux headless Chrome 159.0.8154.58, offline file://.

New build regression runs entirely inside its own `mkdtemp` fixture, copying only
approved inputs. It does not modify or delete files in the real checkout:

- Replacing fixture `LICENSE`, then fixture `player/adapter.js`, with a symlink to
  a synthetic sentinel makes each build exit 1 with
  `Packaged resources must not use symlinks` (expected refusal).
- Fixture `index.html` references `./api/sources.js?v=fixture#dependency`, outside
  the static allowlist. Fixture startup calls `FervoSources.create()` before the
  shared startup. The added script is copied byte-identically through `resource()`;
  fixture ares-package and extracted-IPK verification exit 0. Headless offline
  startup executes the added script and opens the Movies menu without page errors.
- Unreferenced fixture `private.m3u` and `assets/private.js` do not enter the app
  inventory or the verified IPK. Fixture cleanup removes only the owned temp tree.

This is a synthetic dependency regression, not a merge or API acceptance of the
sibling task. Read-only inspection of feature/FERVOTV-65 at 6861083 confirmed the
actual contract: `web-ui/index.html` references `api/sources.js`, and startup calls
`FervoSources.create()`. The old static allowlist omitted it. No common UI/source
API/storage file is changed by this fix.

Existing player checks also pass: finite VOD boundary clamp, seekable gap refusal,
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
