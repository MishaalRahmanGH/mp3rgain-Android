//! Persistence of `mp3rgui` settings and `egui::Memory` in Android's internal
//! `filesDir`, plus panic logging to logcat and `panic.log`.

use mp3rgui::app::PersistedSettings;
use std::io::Write as _;
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::OnceLock;

const SETTINGS_FILE: &str = "mp3rgui_settings.ron";
const MEMORY_FILE: &str = "egui_memory.ron";
const PANIC_LOG_FILE: &str = "panic.log";
const MAX_PANIC_LOG_BYTES: u64 = 64 * 1024;

static PANIC_DIR: OnceLock<PathBuf> = OnceLock::new();
static PANIC_HOOK_INSTALLED: AtomicBool = AtomicBool::new(false);

pub fn install_panic_hook(files_dir: &Path) {
    let _ = PANIC_DIR.set(files_dir.to_path_buf());
    if PANIC_HOOK_INSTALLED.swap(true, Ordering::SeqCst) {
        return;
    }
    let default_hook = std::panic::take_hook();
    std::panic::set_hook(Box::new(move |info| {
        default_hook(info);
        let payload = info.payload();
        let msg = payload
            .downcast_ref::<&str>()
            .copied()
            .or_else(|| payload.downcast_ref::<String>().map(String::as_str))
            .unwrap_or("<non-string panic payload>");
        let location = info
            .location()
            .map(|l| l.to_string())
            .unwrap_or_else(|| "<unknown location>".to_string());
        let text = format!(
            "mp3rgui-android {} panicked at {location}: {msg}",
            env!("CARGO_PKG_VERSION")
        );
        log::error!("{text}");
        if let Some(dir) = PANIC_DIR.get() {
            let path = dir.join(PANIC_LOG_FILE);
            let _ = std::fs::create_dir_all(dir);
            let truncate = std::fs::metadata(&path).is_ok_and(|m| m.len() > MAX_PANIC_LOG_BYTES);
            if let Ok(mut file) = std::fs::OpenOptions::new()
                .create(true)
                .write(true)
                .append(!truncate)
                .truncate(truncate)
                .open(&path)
            {
                let _ = writeln!(file, "{text}");
            }
        }
    }));
}

pub fn load_settings(files_dir: &Path) -> PersistedSettings {
    let path = files_dir.join(SETTINGS_FILE);
    std::fs::read_to_string(&path)
        .ok()
        .and_then(|text| ron::from_str(&text).ok())
        .unwrap_or_default()
}

pub fn save_settings(files_dir: &Path, settings: &PersistedSettings) {
    if let Ok(text) = ron::to_string(settings) {
        atomic_write(&files_dir.join(SETTINGS_FILE), text.as_bytes());
    }
}

pub fn load_egui_memory(files_dir: &Path, ctx: &egui::Context) {
    let path = files_dir.join(MEMORY_FILE);
    if let Ok(text) = std::fs::read_to_string(&path) {
        if let Ok(mem) = ron::from_str::<egui::Memory>(&text) {
            ctx.memory_mut(|m| *m = mem);
        }
    }
}

pub fn save_egui_memory(files_dir: &Path, ctx: &egui::Context) {
    let serialized = ctx.memory(|m| ron::to_string(m).ok());
    if let Some(text) = serialized {
        atomic_write(&files_dir.join(MEMORY_FILE), text.as_bytes());
    }
}

fn atomic_write(path: &Path, bytes: &[u8]) {
    if let Some(parent) = path.parent() {
        let _ = std::fs::create_dir_all(parent);
    }
    let tmp = path.with_extension("ron.tmp");
    if std::fs::write(&tmp, bytes).is_ok() {
        let _ = std::fs::rename(&tmp, path);
    }
}
