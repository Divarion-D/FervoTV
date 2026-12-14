# TV UI on a phone (debug / uiTest only)

The default is `auto`: `Context.isTv()` follows `UiModeManager.currentModeType`.
The extra `app.iptvplayer.TV_MODE` accepts `tv` or `auto`. It persists in the
app's private `tv-mode-override` preferences (`forcedTv` boolean), separately
from provider settings/backups. Missing or unknown extras keep the current choice.
Release ignores both the extra and preferences, including any stale stored value.
No system uiMode, DPI, leanback feature or production setting changes.

For an already installed isolated UI-test APK, with an explicitly selected device
and its serial lock held:

```sh
adb -s "$ANDROID_SERIAL" shell am start -S -n io.github.divarion_d.fervotv.uitest/app.iptvplayer.MainActivity --es app.iptvplayer.TV_MODE tv
adb -s "$ANDROID_SERIAL" shell am start -S -n io.github.divarion_d.fervotv.uitest/app.iptvplayer.MainActivity --es app.iptvplayer.TV_MODE auto
```

`-S` restarts only that package; it does not clear data. For intentional manual
debug use, the package is `io.github.divarion_d.fervotv.debug`. Automated device
checks must use only `.uitest` / `.uitest.test`, never the user's debug/release APK.

The launch choice is applied before Composition. If Android delivers a new intent
to an existing Activity, changing the choice recreates it, rebuilding `remember`,
`initialFocus()` and `isWideLayout()` consumers. Switching can interrupt playback.
Activity and instrumentation `targetContext` read the same preferences. Instrumentation
uses `BoundedDeviceRule` to apply `expectedMode` before Activity launch and restore the
previous override after Activity teardown. Do not mutate it under an active Composition.
The fixture selects touch/keyboard input before launch and keeps only its Activity
window awake. On a forced-TV phone only the test Activity requests landscape so TV
columns have usable width; global rotation settings are untouched. The Activity
closes and input mode is restored after teardown. This does not simulate
a physical television.

Debug/uiTest startup logs under tag `TvMode` contain `realDeviceMode` (Android's
numeric type, phone=1, television=4) and `effectiveAppMode` (`phone` / `tv`). A
forced-TV phone remains a phone: this covers app UI only, not physical-TV,
HDMI/ARC, codecs, display behavior or a hardware remote.

## Run one instrumentation scenario

Build the isolated app and test APKs first. Replace `SERIAL` with the selected phone's
serial from `make devices`, then run one `Class#method`:

```sh
make test-ui-build
make test-ui-device ANDROID_SERIAL=SERIAL DEVICE_MODE=phone-forced-tv TEST_FILTER=app.iptvplayer.NavigationUiTest#navigatesWithTheDeviceInputMode
```

Make forwards `DEVICE_MODE` to the scoped runner's `--mode`, which sends the
`expectedMode` instrumentation argument. `BoundedDeviceRule` / `requireUiDeviceMode`
validate the raw Android mode separately from the effective app mode:

| DEVICE_MODE | Required device | App UI and input scenario |
| --- | --- | --- |
| `phone` | Phone uiMode | Phone UI, touch; forced-TV disabled for the test |
| `tv` | Television uiMode and Leanback | TV UI, remote; automatic device mode |
| `phone-forced-tv` | Phone uiMode; Leanback not required | TV UI, remote; forced-TV enabled for the test |

Do not use `tv` as a phone override. If the mode is omitted, the test infers native
phone/TV from Android and validates the effective mode; an existing forced-TV
preference on a phone requires explicit `phone-forced-tv`.
The runner installs prebuilt isolated APKs, holds the serial lock and stops its test
packages on exit. `NavigationUiTest` selects touch or remote navigation using the
validated effective mode. Host regression:
`UiTestPackageTest.distinguishesNativeTvFromPhoneForcedTv`.
