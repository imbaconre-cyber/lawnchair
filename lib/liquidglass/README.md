# :lib:liquidglass (Kyant Backdrop, Android port)

Android library port of the `backdrop` module from
<https://github.com/Kyant0/AndroidLiquidGlass> (branch `kmp`, library
version 2.0.2), used by the `ios` product flavor of this launcher.

## What was merged

Upstream is a Kotlin Multiplatform Compose library. This module merges
`backdrop/src/commonMain` and `backdrop/src/androidMain` into a plain
Android library (`src/main/java/com/kyant/backdrop`):

- `expect` declarations (`Platform.kt`, `internal/Paint.kt`,
  `internal/RenderEffect.kt`) were dropped; the Android `actual`
  implementations are used as-is with the `actual` keyword removed.
- `RuntimeShader.kt` was merged by hand: the common `RuntimeShader`
  interface plus the Android actual factory backed by
  `android.graphics.RuntimeShader` (API 33+).
- All effects are runtime-guarded: `blur` requires API 31+
  (`RenderEffect`), `lens` requires API 33+ (`RuntimeShader`). On older
  Android the modifiers degrade to drawing only their `onDrawSurface`
  tint — the documented fallback for pre-Android 12 devices.

Upstream desktop/JS/Wasm/iOS targets and the demo app are intentionally
not included; they are not needed on Android and would bloat the repo.

The SDF shapes library (`io.github.kyant0:shapes`, used by the `lens`
effects and by the iOS flavor's `Capsule`/`RoundedRectangle` shapes) is
vendored the same way from its 1.2.1 sources jar into
`src/main/java/com/kyant/shapes` (11 pure-common files, no expect/actual).
Vendoring avoids the published AAR, which declares compileSdk 37 while
this project compiles against 36 (AGP 9.0.1).

## License

Apache License 2.0 — see `LICENSE` in this directory (copied verbatim
from upstream) and `LICENSE-shapes.txt` for the vendored Kyant Shapes
sources (https://github.com/Kyant0/Shapes). Copyright Kyant
(https://github.com/Kyant0).

This module is consumed only by the `ios` flavor
(`iosImplementation project(':lib:liquidglass')`); stock Lawnchair
variants remain buildable without it.
