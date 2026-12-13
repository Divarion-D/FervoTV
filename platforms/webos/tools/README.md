# LG webOS package (FERVOTV-67)

Experimental shared UI with local source import and IndexedDB, **not an accepted TV release**.
FERVOTV-59 connects the data/bootstrap and player adapter; store publication is not accepted.
The shared `web-ui/` remains the source of every screen, stylesheet and demo asset.

## Build and scoped checks

Use Node 22+ on Linux with `ar` and `tar` available:

```sh
npm ci --prefix platforms/webos/tools
node platforms/webos/tools/build.cjs
node --test platforms/webos/tests/player/adapter.test.js
```

Install the pinned test browser if none is present:
`platforms/webos/tools/node_modules/.bin/playwright install chromium`.
Alternatively pass `CHROMIUM_EXECUTABLE=/absolute/path/to/chrome` to the scoped
Node test. The browser must decode the H.264/AAC demo; a Chromium build without
proprietary codecs will fail this playback assertion, even if its MIME probe passes. The browser always runs headless. No full test suite is needed.

`build.cjs` removes only `platforms/webos/build/`, copies the shared UI and platform
files listed in `tools/resources.json` plus local scripts explicitly referenced by
`web-ui/index.html`, adds the adapter/license and
runs pinned `ares-package --no-minify`. The only shared resource transformation
is insertion of the platform/data classic script tags in the packaged `index.html`, immediately
before the unchanged `startup.js`. All other shared resources are byte-identical.
No external server, CDN, font, API or service worker is needed for startup.
Files outside the allowlist and entry script references (including local playlists
and unrelated files inside `assets/` or platform `app/`) are never copied. Entry
scripts use quoted relative `.js` paths; `./`, query strings and fragments are
normalized. This includes a sibling feature adding `api/sources.js` to the entry
without copying arbitrary files from its directory. Other new runtime assets must
be added to the allowlist. Missing files, paths outside the source root and symlinks
are rejected, including the fixed `LICENSE` and `player/adapter.js`. Both staging
and the extracted IPK are checked against the declared inventory; both sides of
the inventory comparison sort full relative paths with the same ordering.

Outputs, intentionally ignored by Git:

- `platforms/webos/build/app.fervo.tv_0.1.0_all.ipk`
- `platforms/webos/build/package-report.json`: source/package SHA-256 per resource,
  package size/hash, comparison of every extracted IPK app file, ES5 parse of
  **all final JS** (including unreferenced API files), entry script inventory,
  CSS parse/fallback inventory.
- `platforms/webos/build/runtime-report.json`: actual host playback/input result.

CLI metadata uses `build/cli-data/` through `APPDATA`; build does not replace
`HOME` or modify the developer's configured TVs. The application version and ID
are independent from Android. `requiredACG` is empty: no Luna service is called.
`app/icon.png` is an 80px raster of the shared `assets/favicon.svg` (FFmpeg).
The repository license and bundled Manrope license are included in the IPK.
Pinned build dependencies and their licenses/integrity are recorded in the lockfile;
none of the toolchain's Node modules are bundled into the application.

## Compatibility and controls

The lower **PoC target** remains webOS TV 3.x / Chromium 38. See official
[LG engine versions](https://webostv.developer.lge.com/develop/specifications/web-api-and-web-engine).
ES5 parsing is a syntax check, not an old-runtime PASS. CSS parsing inventories
`var()`/`clamp()` fallbacks; shorthand/cascade/inherited colours and decorative
shadows need device review, so `literalBefore: false` is not a layout failure or a
compatibility PASS. No CSS compilation or unverified polyfill is added.
The original stylesheet already contains literal layout/flex/font/focus fallbacks.
Chromium 38 and the physical device remain separate acceptance work.

The packaged entry forces `mode=tv`. Native pointer movement focuses the existing
button/input in the active shared layer; click, wheel and keyboard input remain
DOM events. The shared UI consumes Back 461 first, preserving its history and
focus restoration. At the root, unconsumed Back invokes `webOS.platformBack()`
when available, otherwise `window.close()` as documented by
[LG Back handling](https://webostv.developer.lge.com/develop/guides/back-button).
`disableBackHistoryAPI: true` prevents a second platform history traversal.
There is no replacement menu, exit dialog or navigation stack.

The adapter wraps the shared `FervoPlayback` rather than implementing a second
player. `capabilities()` and each snapshot expose native MIME probes and explicit
limits: HLS/MP4 depend on `canPlayType`, seek requires the shared VOD resume key,
a finite duration and a reported seekable range; finite live clips cannot seek; audio is source alternatives, subtitles external WebVTT.
DRM, arbitrary HTTP headers, subtitle offsets, PiP and multistream are unsupported.
A successful MIME probe does **not** certify the stream's codec/model/firmware.
DOM media error 4 becomes `UNSUPPORTED`; other media errors stay retryable.
The existing status heading explains unsupported content without replacing its
retry button or the remote's focus. Seeking past either end clamps to the finite
film boundary before checking seekable ranges. Audio selection after an invalid
open is ignored safely. Hiding the app flushes the current position and pauses; returning does
not autoplay. Presentation/fullscreen keeps the same video element and source.
Channel preview in this shared UI is a still image, not a second video decoder.

## Synthetic HLS/VOD scenario

The ordinary demo film plays packaged `assets/demo.mp4` (H.264/AAC). The scoped
headless test requires advancing time and decoded frames, rewinds from six seconds
to zero, preserves the focused retry button through repeated codec errors and
activates it with Enter, then checks Back to the exact launch button. An offline
UI launch alone cannot pass playback.

`app/fixtures/live.m3u8` is a four-second finite HLS/TS fixture derived solely from
the shared synthetic `assets/live.mp4`, without external addresses. Regenerate:

```sh
ffmpeg -v error -i web-ui/assets/live.mp4 -t 4 -c copy -hls_time 4 \
  -hls_playlist_type vod -hls_segment_filename platforms/webos/app/fixtures/live-%d.ts \
  platforms/webos/app/fixtures/live.m3u8
```

On an installed IPK, a device tester can open the same native adapter from the
inspector (no credentials needed):

```js
var v = document.createElement('video');
v.style.cssText = 'position:fixed;top:0;left:0;width:960px;height:540px;z-index:10000';
document.body.appendChild(v);
var p = FervoPlayback.create(v, {get:function(){return null;},set:function(){}},
  function(state){console.log(state.state, state.error, v.currentTime);});
p.open({source:{src:'fixtures/live.m3u8'}});
// Record model, firmware, webOS/app engine, MIME probe, decoded frames/time and audio.
// Compare a VOD source and a deliberately unsupported format:
p.open({key:'synthetic-check',source:{src:'assets/demo.mp4'}});
p.open({source:{src:'fixtures/live.m3u8',mimeType:'video/x-fervo-unsupported'}});
p.stop(); v.parentNode.removeChild(v);
```

Installation, physical Magic Remote and native LG HLS/codec checks belong to the
separate hardware task FERVOTV-76. Store publication is not performed here.

## Requirements and evidence

Status of this slice: **частично**. See committed `evidence/` for the concrete
build, host runtime and scoped test results; regenerate build outputs to refresh
hashes after any source change.

| Requirement | Implemented/checked here | Open remainder |
|---|---|---|
| MPT-002 | IPK packaging and experimental compatibility identified separately | TV installation, accepted models and store delivery unverified |
| MPT-004 | All final JS ES5 AST; final CSS parse and fallback inventory | Chromium 38 runtime, CSS layout and firmware APIs unverified |
| MPT-008 | Shared DOM adapter, VOD boundary seek, codec-error retry/focus, native probes and synthetic HLS contract | Native LG HLS/TS, codec/audio/tracks and hardware matrix unverified |
| MPT-009 | Same shared UI; host pointer/Back and launch focus restore | Physical DPAD/Magic Remote/IME and frame criteria unverified |
| MPT-010 | Independent app metadata/IPK, no privileges or store action | Store QA/legal/signing/account acceptance unverified |
| MPT-011 | Pinned tooling, allowlist plus entry scripts, symlink rejection, verified IPK contents, offline host startup | Device/emulator acceptance unverified |

The task owns no documents under `docs/spec/`: the shared MPT/roadmap phase status
is intentionally unchanged for the epic finalizer. This scoped report preserves
the original requirement IDs and does not promote overall phase acceptance.
