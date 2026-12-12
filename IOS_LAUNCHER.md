# iOS Launcher (Lawnchair fork + Liquid Glass)

A 1:1-style iPhone home screen experience on Android, built by merging
[Lawnchair Launcher](https://github.com/LawnchairLauncher/lawnchair)
(branch `ios`, based on `15-beta`) with Kyant's
[AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass)
`backdrop` library (the iOS 26 "Liquid Glass" blur + refraction effect).

Everything iOS is gated behind one product flavor, so stock Lawnchair
remains buildable from the same tree.

## Architecture

| Piece | Where | Notes |
|---|---|---|
| App (Lawnchair) | root `build.gradle`, `src/`, `lawnchair/src` | Unchanged upstream structure |
| Liquid Glass library | `:lib:liquidglass` (`lib/liquidglass/`) | Kyant `backdrop` v2.0.2: `commonMain` + `androidMain` merged into a plain Android library, `expect`/`actual` resolved (see `lib/liquidglass/README.md`). Apache-2.0, LICENSE preserved |
| iOS feature code | `ios/src/app/lawnchair/ios/` | Compiled **only** into the `ios` flavor (see "Flavors" below) |
| iOS gates in shared code | `BuildConfig.IOS_MODE` checks in `PreferenceManager`, `PreferenceManager2`, `LauncherOptionsPopup` | Shared code never references iOS classes; overlays are launched by class-name intent |

### Flavors

Variant names are `<app><recents><channel><edition><buildType>`:

- `assembleLawnWithQuickstepGithubIosDebug` → `IOSLauncher.*.apk`
  (links `:lib:liquidglass`, compiles `ios/`, `IOS_MODE=true`)
- `assembleLawnWithQuickstepGithubStockDebug` → `Lawnchair.*.apk`
  (upstream behavior, `IOS_MODE=false`, no iOS code linked)

The `edition` dimension was appended last so existing flavor logic
(channel-based APK naming and nightly signing) keeps working; those two
lookups now select the flavor by dimension instead of by list position.

## How to use the iOS experience

1. Build/install the `ios` variant APK (GitHub Actions workflow
   **Build iOS Launcher APK** on this branch uploads it as the
   `IOSLauncher-APK` artifact; the stock APK is in the same run).
2. Set it as the default Home app (Settings → Apps → Default apps).
3. Defaults in the ios flavor: 4×6 grid, 4-icon dock, Cupertino squircle
   icon mask, Smartspace off, translucent dock pill on.
4. Long-press an empty home-screen spot (iOS "edit" gesture): the popup
   gains **App Library**, **Spotlight Search** and **Control Center**
   entries, which open the Liquid Glass overlays:
   - **App Library** — searchable 4-column glass grid, glass dock,
     long-press any icon for jiggle edit mode (wiggle + Done), drag to
     reorder, drop onto an icon to create a folder (zoom-open glass
     folder; in edit mode tap a folder app to remove it).
   - **Spotlight Search** — blurred capsule search over all apps.
   - **Control Center** — connectivity cluster (airplane/cellular/Wi-Fi/
     Bluetooth), Focus, rotation lock, flashlight, dark mode, pill
     brightness/volume sliders, Calculator/Camera/Cast/Battery shortcuts.
     Tiles Android won't let apps toggle directly open the matching
     Settings page instead of failing silently.

All of these surfaces go through one modifier,
`Modifier.iosLiquidGlass` (`ios/.../IOSGlass.kt`), so blur radius,
refraction (`lens`) and tint stay consistent everywhere. It is the
single source of truth for dock, menus, Control Center, Spotlight and
App Library glass. On API < 31 the effects degrade to the tinted scrim
(the library no-ops its RenderEffects), so pre-Android-12 devices still
get the frosted look without the refraction. Wallpaper is sampled into
the backdrop layer (`IOSBackdropBox`), so glass refracts the actual
wallpaper like iOS.

## Milestones

- **M1 — repo merge, build passing, Liquid Glass wired in** ✅
  `:lib:liquidglass` merged from Kyant `backdrop` sources;
  `ios`/`stock` edition flavor; CI builds both variants.
- **M2 — home grid, dock, icons, page dots** ✅ (defaults)
  4×6 grid + 4-wide dock + Cupertino squircle (`IconShape.Cupertino`
  default in ios flavor) + translucent dock pill. Page dots are
  Lawnchair's existing indicator. A Compose `IOSGlassDock` is used in
  the overlay screens.
- **M3 — App Library, folders, jiggle, context menus** ✅ (overlays)
  App Library activity with jiggle/reorder/folders as described above;
  `IOSGlassMenu` provides the blurred context-menu surface. Note: the
  *workspace* itself keeps Lawnchair's native drag & drop and folders
  (long-press → drag off, drop onto an icon) with the squircle mask —
  the overlay versions mirror the same interactions over the wallpaper.
- **M4 — Control Center, Spotlight, shade, recents** 🟡 partially
  Control Center and Spotlight overlays ✅. Notification shade and
  Recents are Android SystemUI: a third-party launcher cannot restyle
  them on stock Android (needs SystemUI privileges / QuickSwitch-style
  gesture hijacking), so they intentionally remain system UI.
- **M5 — widgets, haptics, parallax, polish** 🟡 partially
  Haptics ✅ (`IOSHaptics` + Compose long-press/drag ticks).
  Widgets remain Android widgets hosted by Lawnchair (rounded by the
  widget host); parallax/wallpaper zoom and golden-image tests need a
  device/emulator pass and are left as follow-ups. Bundled font: Inter
  variable font (`ios/res/font/inter.ttf`, OFL) replaces the SF Pro role.

## Known limits (Android cannot be a literal 1:1 iPhone)

- Status bar, notification shade and Recents are SystemUI (see M4).
- The workspace is still Lawnchair's View-based Launcher3 workspace:
  page swipe physics, icon parallax and the on-workspace dock background
  use upstream rendering (dock pill tint) rather than a live backdrop
  refraction of the icons behind it. The full Liquid Glass dock exists
  as `IOSGlassDock` and is used in the overlays; swapping it into
  `Hotseat` needs on-device verification and is a follow-up.
- App Library folders are session-local overlay state (not persisted to
  the workspace database); home-screen folders are Lawnchair's native
  persistent ones.

## Build

GitHub Actions workflow `.github/workflows/build_ios.yml` builds both
variants on every push to `ios` (and on manual dispatch) and uploads
the APKs as the `IOSLauncher-APK` artifact:

```bash
./gradlew assembleLawnWithQuickstepGithubIosDebug \
          assembleLawnWithQuickstepGithubStockDebug
```

## Licenses

- Lawnchair: GPLv3 (see `LICENSE` at repo root).
- `:lib:liquidglass`: Apache-2.0, Copyright Kyant — see
  `lib/liquidglass/LICENSE` and `lib/liquidglass/README.md`.
- `io.github.kyant0:shapes`: Apache-2.0.
- Inter font: SIL Open Font License 1.1 (variable font from
  google/fonts, bundled in `ios/res/font/inter.ttf`).
