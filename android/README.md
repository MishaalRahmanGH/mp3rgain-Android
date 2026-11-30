# MP3RGain for Android & Googlebooks (Material 3 Expressive)

Adaptive **Material 3 Expressive** Jetpack Compose edition of `mp3rgain` tailored for **Googlebooks** and Android desktop windowing, while adapting seamlessly across tablets, foldables (including **Tabletop** posture), and phones on both **ARM64 (`arm64-v8a`)** and **x86-64 (`x86_64`)**.

## Architecture

- **Material 3 Expressive Jetpack Compose UI (`android/app`)**:
  - Built with `MaterialExpressiveTheme` + `MotionScheme.expressive()`, Material You dynamic color, `SplitButtonLayout` workflow actions, `ToggleButton`, `LinearWavyProgressIndicator`, and `LoadingIndicator`.
  - **Adaptive Navigation & Multi-Pane Workspace**: `NavigationSuiteScaffold` (`NavigationRail` on Googlebooks/tablets/foldables, `NavigationBar` on phones) paired with Jetpack **Navigation 3** (`NavDisplay` + `ListDetailSceneStrategy`) for simultaneous side-by-side Track Table + Loudness Inspector on desktop and expanded windows, plus **Predictive Back** (`NavigationBackHandler`).
  - **Foldable Tabletop Posture**: Uses Compose `mediaQuery` (`UiMediaScope.Posture.Tabletop`) + `currentWindowAdaptiveInfoV2()` hinge bounds to place the loudness gauge & metadata above the physical hinge and A/B playback & gain controls flat below the hinge.
  - **Media3 A/B Audio Preview**: Live `ExoPlayer` preview with `Normalized (After)` vs. `Original (Before)` ReplayGain toggle and full playback state preservation across configuration changes.
- **Googlebook Desktop & Adaptive Tier 1 Optimizations**:
  - Custom `GooglebookCaptionBar` honoring `WindowInsetsCompat.Type.captionBar()` and `getBoundingRects()`, enforcing a `>= 144 dp` window-controls (`-`, `□`, `×`) reserve during narrow `360 dp` freeform resizes and clamping oversized rects (`> 45%`) when maximized.
  - Full hardware keyboard shortcuts (`Ctrl+O`, `Ctrl+Shift+O`, `Ctrl+F`, `Ctrl+A`, `Delete`, `Esc`, `Ctrl+R`, `Ctrl+Shift+R`, `Ctrl+G`, `Ctrl+Shift+G`, `Ctrl+Z`, `Ctrl+1..3`, `Ctrl+/`) matched 1:1 with `MainActivity.onProvideKeyboardShortcuts`, visible `2 dp` focus rings, `TooltipBox` hover labels, contextual `PointerIcon`s (`Hand`, horizontal resize splitter, grab/grabbing, busy), mouse/trackpad-scrubbable scrollbars, right-click + stationary touch long-press context menu parity, and bidirectional cross-app drag-and-drop (`FileProvider` + `requestDragAndDropPermissions`).
- **Headless Panic-Safe Rust JNI Engine (`android/rust`)**:
  - Drives the shared `mp3rgain` + headless `mp3rgui` multi-core worker engine without OpenGL overhead.
  - Compiles `libmp3rgui_android.so` for both `aarch64-linux-android` and `x86_64-linux-android` with 16 KB ELF page alignment (`-Wl,-z,max-page-size=16384`) required on Android 15+ / Googlebook OS.
- **Storage Access Framework & Drag-and-Drop (`DocumentBridge`)**:
  - `Add Files` (`ACTION_OPEN_DOCUMENT`), `Add Folder` (`ACTION_OPEN_DOCUMENT_TREE`), cross-window drag-and-drop from Googlebook Files, and `Open with` / `Share` audio intents, syncing lossless frame edits back to original `content://` URIs while preserving timestamps via `futimens`.

## Prerequisites

- Rust 1.85+ with Android targets:
  ```bash
  rustup target add aarch64-linux-android x86_64-linux-android
  ```
- Android SDK (`android-37.1` compileSdk, `targetSdk 36`, Build-Tools `37.0.0`) and Android NDK r28+ (e.g. `28.2.13676358`)
- JDK 17 or 21

## Building & Testing

From the repository root:

```bash
cd android

# Run the Adaptive Tier 1 Robolectric Compose certification suite:
./gradlew :app:testDebugUnitTest -PskipRustBuild

# Build Debug or R8-optimized Release APKs (automatically compiles arm64-v8a & x86_64 Rust JNI libs):
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
```

To build the Rust native libraries standalone:

```bash
./android/build-rust.sh --release                # Both arm64-v8a and x86_64
./android/build-rust.sh --debug --abi x86_64     # x86-64 only
./android/build-rust.sh --debug --abi arm64-v8a  # ARM64 only
```

## Installing on a Googlebook or Android Device

```bash
adb install -r android/app/build/outputs/apk/release/app-release.apk
```
