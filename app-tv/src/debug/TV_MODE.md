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
For instrumentation, launch with the same extra before reading `targetContext.isTv()`;
both contexts read the same preferences. Alternatively, before launching any Activity,
set `targetContext.getSharedPreferences("tv-mode-override", Context.MODE_PRIVATE)`
key `forcedTv` to `true` or `false`. Restore its previous value during test cleanup,
and close/recreate any Activity when changing it. Do not mutate it under an active
Composition. There is no instrumentation argument wired into the shared runner.

Debug/uiTest startup logs under tag `TvMode` contain `realDeviceMode` (Android's
numeric type, phone=1, television=4) and `effectiveAppMode` (`phone` / `tv`). A
forced-TV phone remains a phone: this covers app UI only, not physical-TV,
HDMI/ARC, codecs, display behavior or a hardware remote.

## Navigation-test integration (FERVOTV-8 review A1)

The navigation test in the FERVOTV-8 base still checks Leanback whenever
`context.isTv()` is true, so it rejects a forced-TV phone before navigation.
That assertion is owned by the parallel FERVOTV-9 lifecycle task. Its commit
`862c1bfed12fb2165094f7a0f5b615c184663a54` moves mode validation into
`BoundedDeviceRule` / `requireUiDeviceMode`: native `tv` requires real television
uiMode and Leanback; `phone-forced-tv` requires real phone uiMode and effective
TV UI, without requiring Leanback. `NavigationUiTest` then selects touch or
remote navigation using the effective mode. Its host regression is
`UiTestPackageTest.distinguishesNativeTvFromPhoneForcedTv`.

Forced-TV navigation acceptance depends on integrating that task with this one.
Do not treat `expectedMode=tv` as a phone override or run the base navigation
test as proof of forced-TV support. The app override itself does not change
instrumentation arguments or the runner's supported `--mode` values.
