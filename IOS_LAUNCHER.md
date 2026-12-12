# iOS Launcher (Lawnchair fork)

Custom Lawnchair build preset to feel like an iPhone home screen.
Fork of LawnchairLauncher/lawnchair, branch `ios` (based on `15-beta`).

## iOS defaults applied
- Grid: 4 columns x 6 rows, dock of 4 (iPhone layout)
- Icon shape: `cupertino` (Lawnchair's iOS squircle) instead of system/Pixel circle
- Pixel At a Glance / Smartspace: off by default (clean top, like iOS)
- Icon labels: shown, sized at 0.85x (small iOS-style labels)
- Drawer top shadow: off
- App display name: "iOS Launcher", APK named `IOSLauncher.*.apk`

Everything is still changeable in Lawnchair Settings (icon shape, grid,
labels, Smartspace, dock search provider).

## Build
GitHub Actions workflow `Build iOS Launcher APK`
(`.github/workflows/build_ios.yml`) builds
`assembleLawnWithQuickstepGithubDebug` and uploads the APK as the
`IOSLauncher-APK` artifact on every push to `ios` / manual dispatch.

## Install
1. Download the APK artifact from the latest Actions run (or the copy
   provided alongside this repo).
2. Install it (`adb install IOSLauncher.*.apk` or open the APK).
3. Settings > Apps > Default apps > Home app > iOS Launcher.
   On first launch, add apps to the home screen / drag apps into the
   4-icon dock. Widgets can be added the iOS way: long-press an empty
   spot > Widgets (Android widgets in rounded containers).

## Known limits (Android cannot be a literal 1:1 iPhone)
- System status bar, recents/multitasking, notifications and the
  app drawer search are Android system UI.
- The dock search pill still exists (change/hide its provider in
  Lawnchair Settings > Dock). No iOS Lock Screen / Control Center.
- App icons keep their Android adaptive-icon artwork, re-masked to
  the Cupertino squircle.
