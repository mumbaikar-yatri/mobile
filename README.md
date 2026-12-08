# Mumbaikar Yatri - native app (Capacitor)

This wraps the existing web app at `../pwa` in a real Android/iOS shell via
Capacitor. `webDir` in `capacitor.config.json` points straight at `../pwa` -
there is **no bundler and no separate build step**. The web app is still
plain `<script type="module">` JS loaded directly by the browser (and by
the Capacitor WebView); editing `../pwa/app.js` and running `npx cap sync`
is the entire workflow.

## What's here vs. what I could actually verify

I built and edited this entirely on a Windows machine with no Java/Android
SDK and no Xcode installed (Xcode is Mac-only - that's not a missing
install, it's not possible on Windows at all). So:

- **`npm install` and `npx cap add android` really ran** - the `android/`
  folder is a genuine, CLI-generated Capacitor project, not hand-typed.
  `npx cap sync android` also ran successfully (resolved all 9 plugins).
- **`npx cap add ios` ran too**, and the Xcode project skeleton
  (`App.xcodeproj`, `AppDelegate.swift`, `Info.plist`, etc.) was generated
  for real. But the final step - linking plugins into the new Swift Package
  Manager integration - failed with `EPERM: operation not permitted,
  symlink ...`. **This is a Windows-only limitation**: Capacitor's iOS SPM
  integration creates symlinks, and Windows blocks unprivileged symlink
  creation unless Developer Mode is on. **Before opening the iOS project on
  your Mac**, run this once there:
  ```
  cd mobile && npx cap sync ios
  ```
  This will not have this problem on macOS.
- Everything I could not compile or run (the Java `RailOneLauncherPlugin`,
  the `AndroidManifest.xml`/`Info.plist` additions, the plugin wiring in
  `native-bridge.js`) is written as correctly as I can without a typechecker
  or a device - but it is **unverified by running it**. Treat it as a strong
  first draft to build and test, not as proven-working code, the way every
  other change in this project has been verified in an actual browser.

## One-time setup

```
cd mobile
npm install
npx cap sync          # copies ../pwa into android/ios and wires plugins
npx cap open android  # opens Android Studio
npx cap open ios      # opens Xcode (macOS only)
```

Re-run `npx cap sync` any time you change anything under `../pwa` - it is
not auto-watched.

## Getting a debug APK without installing Android Studio

`.github/workflows/android-build.yml` builds a debug APK on every push to
`main` (and via "Run workflow" on the Actions tab for any branch). It
checks out this repo and the `pwa` repo side by side (matching
`capacitor.config.json`'s `../pwa` webDir), runs `npx cap sync android`,
then `./gradlew assembleDebug`. Download the result from the workflow
run's **Artifacts** section (`mumbaikar-yatri-debug-apk`), transfer the
`.apk` to an Android phone, and install it directly (enable "install from
unknown sources" if prompted) - no SDK or Android Studio needed just to
test it.

This only produces an unsigned debug build for sideloading - publishing
to the Play Console (once you're ready) needs a separate signed release
build, which is a later step once the debug APK has been tested.

## What I deliberately did NOT change, and why

- **Language/favorites/recent-searches/disclaimer storage stays on
  `localStorage`** (`mitra_lang`, `mitra_favorites`, `mitra_recent`,
  `mitra_disclaimer_accepted` in `../pwa/app.js`), not
  `@capacitor/preferences`. `localStorage` already persists correctly
  inside a Capacitor WebView on both platforms - it's the same storage a
  normal website gets. Preferences' API is async; `app.js` currently reads
  `mitra_lang` *synchronously* at module load, before the very first
  render. Switching that one read to Preferences would mean awaiting it
  before the app can draw anything, which touches the app's whole startup
  sequence for zero actual benefit (no feature gets more reliable - both
  stores die on uninstall same as a web page's storage dies on "Clear site
  data"). I only used `@capacitor/preferences` for the **new** offline
  write-queue (crowd check-ins / exit reports submitted while offline),
  where the code was being written async from scratch anyway.
- **The existing DeviceOrientationEvent-based compass code
  (`startCompassWatch` etc.) was left untouched.** Capacitor's WebView on
  both Android and iOS still fires real `deviceorientation` events - this
  is standard, documented Capacitor/WebView behaviour, not a guess. I
  installed `@capacitor/motion` per the spec and it's available via
  `window.Capacitor.Plugins.Motion` if you want to add it as a fallback
  path later, but I didn't rewrite already-working, already-tested compass
  logic to use it when the web implementation already works unmodified
  inside the native shell.
- **`railone://` (module 5's iOS custom URL scheme) is unverified.** Unlike
  the package name `org.cris.aikyam` and App Store id `6473384334` (both
  independently confirmed earlier in this project via live store links),
  I have no way to confirm RailONE actually registers a `railone://`
  scheme. It's wired into `Info.plist` (`LSApplicationQueriesSchemes`) and
  the existing web `railOneLinkUrl()` already tries it as a plain link on
  iOS - if the scheme is wrong, iOS just silently does nothing and the
  commuter still has the Play Store/App Store buttons right below it. Test
  this specifically on a real iPhone with RailONE installed.
- **The Android "launch RailONE directly if installed" feature needed real
  native code** - there's no Capacitor-core or plain-JS way to open another
  installed app by package name. That's `android/app/.../RailOneLauncherPlugin.java`,
  registered in `MainActivity.java`. It's small and follows the standard,
  stable Capacitor custom-plugin pattern, but again: written, not compiled.
- **Firebase App Check uses `ReCaptchaEnterpriseProvider`**, which is a
  *web* attestation provider. It's very unlikely to work correctly inside
  a native WebView the way it does on the real github.io site (reCAPTCHA
  Enterprise expects a real web origin). This means Firestore writes
  (crowd check-ins, exit reports, door-position reports) may fail inside
  the native app even with a correct build, independent of anything in
  this `mobile/` folder - the offline write-queue in `native-bridge.js`
  will catch and retry those failures, but the retries will keep failing
  too until App Check is reconfigured. The real fix is a native App Check
  provider (Play Integrity on Android, App Attest on iOS, via
  `@capacitor-firebase/app-check` or similar) set up in the Firebase
  Console - that's a Firebase project change, not something fixable from
  this codebase alone, and out of scope for this conversion.

## Module -> file map

| Spec module | Where |
|---|---|
| 1. Capacitor init, status bar, splash, back button, orientation | `capacitor.config.json`, `../pwa/native-bridge.js` (`nativeBootstrap`), `../pwa/app.js` (`handleHardwareBackButton`), `android/.../AndroidManifest.xml` (`android:screenOrientation="portrait"`), `ios/.../Info.plist` (`UISupportedInterfaceOrientations`) |
| 2. Background geolocation, local notifications, haptics | `native-bridge.js` (`startLocationWatch`/`stopLocationWatch`/`vibratePattern`/`notifyNative`), wired into `../pwa/app.js`'s `startArrivalAlert`/`triggerArrivalAlert`/`startLiveJourney`; permissions in `AndroidManifest.xml` and `Info.plist` |
| 3. Compass/orientation HUD | Unchanged - see "deliberately did NOT change" above |
| 4. Fast/Slow + Up/Down filters | Unchanged - pure data/DOM logic, already platform-agnostic |
| 5. RailONE native launch + QR scanner | `RailOneLauncherPlugin.java` + `native-bridge.js` (`tryLaunchRailOneNative`, `scanBarcode`) + `../pwa/app.js` (`wireRailOneCta`, `renderRailOneGuide`) |
| 6. Interchange/exits/narrow-platform safety | Unchanged - pure data/DOM logic |
| 7. Crowd check-in offline queue | `native-bridge.js` (`queueWrite`/`drainQueue`) + `../pwa/app.js` (`submitCrowdCheckin`, `submitStationInfo`, `drainNativeWriteQueue`) |
| 8. Multilingual persistence, touch targets | Language persistence unchanged (see above); touch targets bumped to 48px in `../pwa/style.css` (`.lang-switch button`, `.back`, `.coach-toggle-btn`, `.journey-here`) |

## Testing checklist once you can build

- [ ] Android: cold launch shows the navy status bar + splash, then the app
- [ ] Android: press hardware back on a sub-screen -> goes back; on home
      screen -> toast, then exits on second press within 2s
- [ ] Android: start Journey Mode, lock the phone, confirm the sticky
      notification keeps showing and the arrival alert still fires
- [ ] Android: tap "Book Ticket via RailONE" with RailONE installed -> opens
      RailONE directly, not the Play Store
- [ ] Android: "Scan ATVM QR code" in the RailONE guide opens the camera
      and returns a value
- [ ] iOS: run `npx cap sync ios` on the Mac first, then open in Xcode
- [ ] iOS: location permission prompts show the right usage strings
- [ ] Both: submit a crowd check-in with the phone in airplane mode, confirm
      it shows "thanks" immediately, then turn connectivity back on and
      confirm it actually lands in Firestore (check the App Check caveat
      above if it doesn't)
