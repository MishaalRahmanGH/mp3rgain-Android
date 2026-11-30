//! Platform hooks bridging the shared egui UI to desktop or Android hosts.
//!
//! On desktop (`feature = "desktop"`), file pickers use `rfd`, file manager
//! reveal spawns the platform file manager, and file writes already target the
//! user's real filesystem paths directly.
//!
//! On Android (Googlebook / Android desktop), the host installs a per-window
//! [`PlatformBridge`] on its [`egui::Context`]: pickers launch Storage Access
//! Framework intents asynchronously, staged files map back to clean display
//! paths, and after any mutating worker writes to a staged file, the bridge
//! flushes the modified bytes back to the original `content://` URI.

use std::path::{Path, PathBuf};
use std::sync::{Arc, RwLock};

/// Per-window host bridge installed on an [`egui::Context`].
pub trait PlatformBridge: Send + Sync + 'static {
    /// Open a file picker for supported audio files.
    ///
    /// Synchronous desktop hosts return `Some(paths)`. Asynchronous hosts
    /// (Android SAF) start the picker intent and return `None`, delivering the
    /// picked files back into the app once staged.
    fn pick_files(&self) -> Option<Vec<PathBuf>> {
        None
    }

    /// Open a folder picker. `recursive` indicates whether subfolders should be
    /// traversed once the user picks a folder.
    fn pick_folder(&self, _recursive: bool) -> Option<PathBuf> {
        None
    }

    /// Reveal `path` (or its parent directory) in the platform file manager.
    fn open_in_file_manager(&self, path: &Path) -> Result<(), String>;

    /// Persist a modified file back to its backing store (no-op on desktop;
    /// SAF `content://` write-back on Android).
    fn sync_modified_file(&self, _path: &Path, _preserve_timestamp: bool) -> Result<(), String> {
        Ok(())
    }

    /// Clean human-readable path to show in the Path/File column and tooltips
    /// instead of a local staging path. `None` uses `path.to_string_lossy()`.
    fn display_path(&self, _path: &Path) -> Option<String> {
        None
    }

    /// Clean human-readable folder name for `AlbumLabel::Directory` tooltips.
    fn display_dir(&self, _dir: &Path) -> Option<String> {
        None
    }

    /// Notify the host that rows were removed from the table so any staged
    /// copies and temporary URI grants can be released.
    fn on_files_removed(&self, _paths: &[PathBuf]) {}
}

#[derive(Clone)]
struct BridgeHolder(Arc<dyn PlatformBridge>);

const BRIDGE_KEY: &str = "mp3rgui_platform_bridge";

/// Install a per-window [`PlatformBridge`] on `ctx`.
pub fn install_bridge(ctx: &egui::Context, bridge: Arc<dyn PlatformBridge>) {
    ctx.data_mut(|d| {
        d.insert_temp(egui::Id::new(BRIDGE_KEY), BridgeHolder(bridge));
    });
}

/// Look up the per-window [`PlatformBridge`] installed on `ctx`, if any.
pub fn bridge_of(ctx: &egui::Context) -> Option<Arc<dyn PlatformBridge>> {
    ctx.data(|d| {
        d.get_temp::<BridgeHolder>(egui::Id::new(BRIDGE_KEY))
            .map(|h| h.0)
    })
}

/// Ask the platform to pick audio files.
pub fn pick_files(ctx: &egui::Context) -> Option<Vec<PathBuf>> {
    if let Some(bridge) = bridge_of(ctx) {
        return bridge.pick_files();
    }
    #[cfg(feature = "desktop")]
    {
        rfd::FileDialog::new()
            .add_filter(tr!("Audio files"), mp3rgain::SUPPORTED_EXTENSIONS)
            .pick_files()
    }
    #[cfg(not(feature = "desktop"))]
    {
        None
    }
}

/// Ask the platform to pick a folder.
pub fn pick_folder(ctx: &egui::Context, recursive: bool) -> Option<PathBuf> {
    if let Some(bridge) = bridge_of(ctx) {
        return bridge.pick_folder(recursive);
    }
    #[cfg(feature = "desktop")]
    {
        let _ = recursive;
        rfd::FileDialog::new().pick_folder()
    }
    #[cfg(not(feature = "desktop"))]
    {
        let _ = recursive;
        None
    }
}

/// Flush a modified file back to its backing store, if the platform stages files.
pub fn sync_modified_file(
    ctx: &egui::Context,
    path: &Path,
    preserve_timestamp: bool,
) -> Result<(), String> {
    if let Some(bridge) = bridge_of(ctx) {
        bridge.sync_modified_file(path, preserve_timestamp)
    } else {
        Ok(())
    }
}

/// Clean human-readable folder name for `AlbumLabel::Directory` tooltips.
pub fn display_dir(ctx: &egui::Context, dir: &Path) -> Option<String> {
    bridge_of(ctx).and_then(|bridge| bridge.display_dir(dir))
}

static LOCALE_OVERRIDE: RwLock<Option<String>> = RwLock::new(None);

/// Override the detected system locale (used on Android where the JVM's
/// `Locale.getDefault()` reflects per-app and system locale settings more
/// accurately than Android system properties).
pub fn set_system_locale_override(locale: String) {
    if let Ok(mut guard) = LOCALE_OVERRIDE.write() {
        *guard = if locale.is_empty() {
            None
        } else {
            Some(locale)
        };
    }
}

/// Return the overridden system locale if the host provided one.
pub fn system_locale_override() -> Option<String> {
    LOCALE_OVERRIDE.read().ok().and_then(|guard| guard.clone())
}
