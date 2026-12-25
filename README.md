# android-floating-overlay

Reusable Android floating overlay positioning and YouTube PiP-style edge-stash library with **zero `androidx.*` runtime dependencies**.

- Maven / JitPack coordinate: `com.github.KentLee86:android-floating-overlay:0.1.0`
- Compatibility: `minSdk 26`, `compileSdk 34`, JVM 17, Kotlin 1.9.22+ (works with Kotlin 1.9.x and 2.x consumers)

## Features

- **Pure Kotlin core (`io.github.kentlee86.floatingoverlay.core`)**
  - `OverlayBounds`, `OverlayEdge`, `StashStyle` (`PEEK` / `HANDLE`), `OverlayState`, `EdgeStashConfig`, `LocalRect`
  - `OverlayGeometry`: safe-area clamping, screen-shape buckets, free-position fractions, exact peek-width edge stashing with transparent margin compensation, overhang/fling stash resolution, stashed drag/unstash resolution, and visible gesture-exclusion rect calculation
- **Android layer (`io.github.kentlee86.floatingoverlay.android`)**
  - `OverlayWindowSupport`: `WindowMetrics` bounds reader (API 26–34+), `TYPE_APPLICATION_OVERLAY` `LayoutParams` helper (`FLAG_LAYOUT_NO_LIMITS` + `fitInsetsTypes = 0` on API 30+), and visible-only `systemGestureExclusionRects`
  - `EdgeStashContainer`: wraps any host view, renders either the peeking original content with a subtle scrim and `‹`/`›` chevron (`StashStyle.PEEK`) or a flush edge tab handle with host accent dot and chevron (`StashStyle.HANDLE`)
  - `EdgeStashAnimator`: cancellable slide animation honoring `ANIMATOR_DURATION_SCALE`
  - `EdgeStashTouchController`: complete drag, fling-to-stash, tap-to-unstash, edge vertical slide, and inward pull-to-unstash listener
  - `EdgeStashPrefs`: `SharedPreferences` helper with legacy edge-only migration

## Usage

```kotlin
dependencies {
    implementation("com.github.KentLee86:android-floating-overlay:0.1.0")
}
```

Ensure `https://jitpack.io` is listed in your Gradle repositories.

## Local Build & Test

```bash
./gradlew :floating-overlay:testReleaseUnitTest :floating-overlay:assembleRelease :floating-overlay:publishToMavenLocal
```
