# MP3RGain for Android Desktop (Googlebooks)

Native Android desktop port of `mp3rgui` built for Googlebooks and Android desktop windowing environments on both **ARM64 (`arm64-v8a`)** and **x86-64 (`x86_64`)**.

## Architecture

- **Unmodified `mp3rgui` UI**: Reuses the shared `mp3rgui` library (`egui` + `mp3rgain` core) with zero visual or layout changes.
- **Native OpenGL ES 3.0 Host (`android/rust`)**: Compiles `libmp3rgui_android.so` for both `aarch64-linux-android` and `x86_64-linux-android` with 16 KB ELF page alignment (`-Wl,-z,max-page-size=16384`) required on Android 15+ / Googlebook OS.
- **Desktop Input & Windowing (`Mp3rguiSurfaceView`, `MainActivity`)**:
  - Freeform resizable window (`1100×700 dp` default, `700×500 dp` minimum) with multi-instance support (`PROPERTY_SUPPORTS_MULTI_INSTANCE_SYSTEM_UI`).
  - Desktop caption bar and system bar insets handling so the menu bar is never obscured, with light/dark caption bar styling matching the system theme.
  - Mouse hover tooltips, left/right/middle click (right-click context menu on table rows), `Ctrl+Click` / `Shift+Click` / `Shift+Ctrl+Click` multi-selection, mouse wheel and trackpad scrolling, contextual system cursors (`PointerIcon`), physical keyboard shortcuts (`Ctrl+O`, `Ctrl+A`, `Delete`/`Backspace`, `Esc`, `Ctrl+C`/`X`/`V`) registered in the Keyboard Shortcuts Helper, and touchscreen support.
- **Storage Access Framework & Drag-and-Drop (`DocumentBridge`)**:
  - `Add Files` (`ACTION_OPEN_DOCUMENT` with multi-select), `Add Folder` / `Add Folder (with subfolders)` (`ACTION_OPEN_DOCUMENT_TREE`), cross-window drag-and-drop from the Googlebook Files app (`requestDragAndDropPermissions`), and `Open with` / `Share` audio intents.
  - Files are staged into a folder-preserving per-window cache directory so `mp3rgain`'s lossless atomic rewrite, album folder grouping, undo, and tag handling work identically to desktop, then synced back to the original `content://` documents (preserving last-modified timestamps via `futimens` where supported).

## Prerequisites

- Rust 1.85+ with Android targets:
  ```bash
  rustup target add aarch64-linux-android x86_64-linux-android
  ```
- Android SDK (API 36, Build-Tools 36.0.0) and Android NDK r27c+ (r28+ recommended, e.g. `28.2.13676358`)
- JDK 17 or 21

## Building

From the repository root:

```bash
# Build a release APK containing both arm64-v8a and x86_64 native libraries:
cd android
./gradlew assembleRelease

# Or build a debug APK:
./gradlew assembleDebug
```

Gradle automatically invokes `android/build-rust.sh` to cross-compile `libmp3rgui_android.so` for both `arm64-v8a` and `x86_64`.

To build the Rust native libraries standalone (or for a single ABI during local iteration):

```bash
./android/build-rust.sh --release                # Both arm64-v8a and x86_64
./android/build-rust.sh --debug --abi x86_64     # x86-64 only
./android/build-rust.sh --debug --abi arm64-v8a  # ARM64 only
```

And to package an APK using pre-built `.so` files without re-invoking Cargo:

```bash
cd android
./gradlew assembleRelease -PskipRustBuild
```

## Installing on a Googlebook or Android Desktop Emulator

```bash
adb install -r android/app/build/outputs/apk/release/app-release.apk
```
