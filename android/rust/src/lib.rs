//! Android desktop (Googlebook) JNI engine for MP3RGain.
//!
//! Drives [`mp3rgui::app::Mp3rgainApp`] headlessly and exposes structured JSON
//! snapshots + typed command entry points to the Jetpack Compose Material 3
//! Expressive UI via `Mp3rgainViewModel`.

mod bridge;
mod storage;

use bridge::AndroidBridge;
use jni::objects::{JClass, JIntArray, JObject, JObjectArray, JString};
use jni::sys::{jboolean, jint, jlong, jstring, JNI_FALSE, JNI_TRUE};
use jni::JNIEnv;
use mp3rgain::replaygain::{AnalysisMode, AudioFileType};
use mp3rgain::{read_album_tags, AlbumLabel, Channel, TagLayout};
use mp3rgui::app::{AlbumGrouping, ClickMode, FileEntry, FileStatus, Mp3rgainApp, SortColumn};
use mp3rgui::platform::PlatformBridge;
use serde::{Deserialize, Serialize};
use std::collections::HashMap;
use std::panic::{catch_unwind, AssertUnwindSafe};
use std::path::PathBuf;
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, Mutex, Once, RwLock};

static LOGGER_INIT: Once = Once::new();

const MAX_IMPORT_BATCH: i32 = 100_000;

#[derive(Debug, Default, Clone, Serialize)]
#[serde(rename_all = "camelCase")]
struct CachedAudioMeta {
    album: Option<String>,
    album_artist: Option<String>,
    artist: Option<String>,
    musicbrainz_album_id: Option<String>,
    disc: Option<u64>,
    track: Option<u64>,
    size_bytes: u64,
    container: &'static str,
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct StoredTagPairDto<'a> {
    key: &'a str,
    value: &'a str,
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct FileRowDto<'a> {
    index: usize,
    staged_path: String,
    filename: &'a str,
    display_path: String,
    directory: String,
    selected: bool,
    status_kind: &'static str,
    status_label: String,
    status_detail: Option<String>,
    volume: Option<f64>,
    clipping: bool,
    track_gain: Option<f64>,
    track_clip: bool,
    album_volume: Option<f64>,
    album_gain: Option<f64>,
    album_clip: bool,
    album_label: Option<&'a str>,
    bitrate_kbps: Option<f64>,
    bitrate_mode: &'static str,
    stored_tag_format: Option<&'static str>,
    stored_track_gain: Option<&'a str>,
    stored_tags: Vec<StoredTagPairDto<'a>>,
    applied_db: f64,
    analyzed: bool,
    meta: Option<CachedAudioMeta>,
}

#[derive(Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
struct SettingsDto {
    target_volume: f64,
    analysis_mode: String,
    album_grouping: String,
    prevent_clipping: bool,
    preserve_timestamp: bool,
    wrap: bool,
    dry_run: bool,
    use_stored_tags: bool,
    tag_layout: String,
    show_filename_only: bool,
    ui_language: Option<String>,
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct LanguageOptionDto<'a> {
    code: &'a str,
    native_name: String,
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct EngineSnapshotDto<'a> {
    version: &'static str,
    files: Vec<FileRowDto<'a>>,
    total_files: usize,
    selected_count: usize,
    is_processing: bool,
    active_worker: Option<&'static str>,
    progress: f32,
    status_message: &'a str,
    sort_column: Option<&'static str>,
    sort_descending: bool,
    volume_header: String,
    album_volume_header: String,
    unit_label: &'static str,
    reference_db: f64,
    settings: SettingsDto,
    languages: Vec<LanguageOptionDto<'a>>,
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct AlbumGroupDto {
    label: String,
    merged_releases: bool,
    track_count: usize,
    analyzed_count: usize,
    clipping_count: usize,
    album_gain_db: Option<f64>,
    album_volume: Option<f64>,
    file_indices: Vec<usize>,
    sample_tracks: Vec<String>,
}

struct AndroidEngineHost {
    egui_ctx: egui::Context,
    bridge: Arc<AndroidBridge>,
    files_dir: PathBuf,
    app: Mutex<Mp3rgainApp>,
    meta_cache: Arc<RwLock<HashMap<PathBuf, CachedAudioMeta>>>,
    destroyed: AtomicBool,
}

impl AndroidEngineHost {
    fn save_now(&self, app: &Mp3rgainApp) {
        let settings = app.settings_snapshot();
        storage::save_settings(&self.files_dir, &settings);
    }

    fn spawn_metadata_probe(&self, paths: Vec<PathBuf>) {
        if paths.is_empty() {
            return;
        }
        let cache = Arc::clone(&self.meta_cache);
        let bridge = Arc::clone(&self.bridge);
        std::thread::spawn(move || {
            let mut inserted_any = false;
            for path in paths {
                let already_cached = cache
                    .read()
                    .ok()
                    .is_some_and(|map| map.contains_key(&path));
                if already_cached {
                    continue;
                }
                let tags = read_album_tags(&path).unwrap_or_default();
                let size_bytes = std::fs::metadata(&path).map(|m| m.len()).unwrap_or(0);
                let container = match AudioFileType::from_path(&path) {
                    AudioFileType::Mp3 => "MP3",
                    AudioFileType::Aac => "MP4/AAC",
                    AudioFileType::Adts => "AAC (ADTS)",
                    _ => "Audio",
                };
                let entry = CachedAudioMeta {
                    album: tags.album,
                    album_artist: tags.album_artist,
                    artist: tags.artist,
                    musicbrainz_album_id: tags.musicbrainz_album_id,
                    disc: tags.disc,
                    track: tags.track,
                    size_bytes,
                    container,
                };
                if let Ok(mut map) = cache.write() {
                    map.insert(path, entry);
                    inserted_any = true;
                }
            }
            if inserted_any {
                bridge.notify_dirty();
            }
        });
    }
}

unsafe fn host_from_handle<'a>(handle: jlong) -> Option<&'a Arc<AndroidEngineHost>> {
    if handle == 0 {
        return None;
    }
    let ptr = handle as *const Arc<AndroidEngineHost>;
    let host = &*ptr;
    if host.destroyed.load(Ordering::Acquire) {
        None
    } else {
        Some(host)
    }
}

fn jstring_to_string(env: &mut JNIEnv<'_>, s: &JString<'_>) -> Option<String> {
    if s.is_null() {
        return None;
    }
    let res = env.get_string(s).ok().map(|js| js.into());
    if env.exception_check().unwrap_or(false) {
        let _ = env.exception_describe();
        let _ = env.exception_clear();
        return None;
    }
    res
}

fn throw_illegal_arg(env: &mut JNIEnv<'_>, msg: &str) {
    if env.exception_check().unwrap_or(false) {
        return;
    }
    let _ = env.throw_new("java/lang/IllegalArgumentException", msg);
}

fn analysis_mode_to_id(mode: AnalysisMode) -> &'static str {
    match mode {
        AnalysisMode::Rg1 => "rg1",
        AnalysisMode::Rg2 => "rg2",
        AnalysisMode::R128 => "r128",
        _ => "rg1",
    }
}

fn analysis_mode_from_id(id: &str) -> AnalysisMode {
    match id {
        "rg2" => AnalysisMode::Rg2,
        "r128" => AnalysisMode::R128,
        _ => AnalysisMode::Rg1,
    }
}

fn album_grouping_to_id(g: AlbumGrouping) -> &'static str {
    match g {
        AlbumGrouping::Folder => "folder",
        AlbumGrouping::Tag => "tag",
        AlbumGrouping::Single => "single",
    }
}

fn album_grouping_from_id(id: &str) -> AlbumGrouping {
    match id {
        "tag" => AlbumGrouping::Tag,
        "single" => AlbumGrouping::Single,
        _ => AlbumGrouping::Folder,
    }
}

fn tag_layout_to_id(layout: TagLayout) -> &'static str {
    match layout {
        TagLayout::Split => "split",
        TagLayout::Ape => "ape",
        TagLayout::Id3v2 => "id3v2",
    }
}

fn tag_layout_from_id(id: &str) -> TagLayout {
    match id {
        "ape" => TagLayout::Ape,
        "id3v2" => TagLayout::Id3v2,
        _ => TagLayout::Split,
    }
}

fn sort_column_to_id(col: SortColumn) -> &'static str {
    match col {
        SortColumn::Filename => "filename",
        SortColumn::Volume => "volume",
        SortColumn::TrackGain => "track_gain",
        SortColumn::AlbumVolume => "album_volume",
        SortColumn::AlbumGain => "album_gain",
        SortColumn::Bitrate => "bitrate",
        SortColumn::BitrateMode => "bitrate_mode",
        SortColumn::Status => "status",
    }
}

fn sort_column_from_code(code: jint) -> Option<SortColumn> {
    match code {
        0 => Some(SortColumn::Filename),
        1 => Some(SortColumn::Volume),
        2 => Some(SortColumn::TrackGain),
        3 => Some(SortColumn::AlbumVolume),
        4 => Some(SortColumn::AlbumGain),
        5 => Some(SortColumn::Bitrate),
        6 => Some(SortColumn::BitrateMode),
        7 => Some(SortColumn::Status),
        _ => None,
    }
}

fn status_kind_and_detail(status: &FileStatus) -> (&'static str, Option<String>) {
    match status {
        FileStatus::Pending => ("pending", None),
        FileStatus::Analyzing => ("analyzing", None),
        FileStatus::Analyzed => ("analyzed", None),
        FileStatus::Applying => ("applying", None),
        FileStatus::Undoing => ("undoing", None),
        FileStatus::Done => ("done", None),
        FileStatus::DoneFromTags => ("done_from_tags", None),
        FileStatus::DoneWithUnparsed(n) => (
            "warning",
            Some(format!(
                "{n} AAC frame(s) could not be parsed and kept their original gain."
            )),
        ),
        FileStatus::NoChangesToUndo => ("no_changes", None),
        FileStatus::DryRunPredicted { .. } => ("dry_run", None),
        FileStatus::Error(msg) => ("error", Some(msg.clone())),
    }
}

fn build_file_row<'a>(
    idx: usize,
    file: &'a FileEntry,
    selected: bool,
    target_volume: f64,
    mode: AnalysisMode,
    meta_map: &HashMap<PathBuf, CachedAudioMeta>,
) -> FileRowDto<'a> {
    let display_path_cow = file.display_path();
    let display_path = display_path_cow.into_owned();
    let directory = display_path
        .rsplit_once('/')
        .map(|(dir, _)| dir.to_string())
        .unwrap_or_default();
    let d = file.display(target_volume, mode);
    let (status_kind, status_detail) = status_kind_and_detail(&file.status);

    let (stored_tag_format, stored_track_gain, stored_tags) = match file.stored_tags.as_ref() {
        None => (None, None, Vec::new()),
        Some(view) if view.is_empty() => (Some(view.format()), None, Vec::new()),
        Some(view) => {
            let tags = &view.tags;
            let (undo_key, minmax_key) = tags.source.undo_minmax_keys();
            let mut pairs = Vec::new();
            for (k, val) in [
                (mp3rgain::TAG_REPLAYGAIN_TRACK_GAIN, tags.track_gain.as_deref()),
                (mp3rgain::TAG_REPLAYGAIN_TRACK_PEAK, tags.track_peak.as_deref()),
                (mp3rgain::TAG_REPLAYGAIN_ALBUM_GAIN, tags.album_gain.as_deref()),
                (mp3rgain::TAG_REPLAYGAIN_ALBUM_PEAK, tags.album_peak.as_deref()),
                (mp3rgain::TAG_REPLAYGAIN_ALGORITHM, tags.algorithm.as_deref()),
                (undo_key, tags.undo.as_deref()),
                (minmax_key, tags.minmax.as_deref()),
                (mp3rgain::TAG_MP3GAIN_ALBUM_MINMAX, tags.album_minmax.as_deref()),
            ] {
                if let Some(v) = val {
                    pairs.push(StoredTagPairDto { key: k, value: v });
                }
            }
            (Some(view.format()), tags.track_gain.as_deref(), pairs)
        }
    };

    FileRowDto {
        index: idx,
        staged_path: file.path.to_string_lossy().into_owned(),
        filename: &file.filename,
        display_path,
        directory,
        selected,
        status_kind,
        status_label: file.status.label(),
        status_detail,
        volume: d.volume,
        clipping: d.clipping,
        track_gain: d.track_gain,
        track_clip: d.track_clip,
        album_volume: d.album_volume,
        album_gain: d.album_gain,
        album_clip: d.album_clip,
        album_label: file.album_label.as_deref(),
        bitrate_kbps: file.bitrate.map(|b| b.kbps),
        bitrate_mode: file.bitrate_mode_label(),
        stored_tag_format,
        stored_track_gain,
        stored_tags,
        applied_db: file.applied_db,
        analyzed: file.is_analyzed(),
        meta: meta_map.get(&file.path).cloned(),
    }
}

#[no_mangle]
pub extern "system" fn Java_ninja_tyna_mp3rgain_NativeEngine_nativeCreateInternal(
    mut env: JNIEnv<'_>,
    _class: JClass<'_>,
    callback: JObject<'_>,
    files_dir: JString<'_>,
    staged_root: JString<'_>,
    locale_tag: JString<'_>,
) -> jlong {
    let result = catch_unwind(AssertUnwindSafe(|| -> jlong {
        LOGGER_INIT.call_once(|| {
            android_logger::init_once(
                android_logger::Config::default()
                    .with_max_level(log::LevelFilter::Info)
                    .with_tag("mp3rgain"),
            );
        });

        let Some(files_dir_str) = jstring_to_string(&mut env, &files_dir) else {
            throw_illegal_arg(&mut env, "filesDir must not be null");
            return 0;
        };
        let Some(staged_root_str) = jstring_to_string(&mut env, &staged_root) else {
            throw_illegal_arg(&mut env, "stagedRoot must not be null");
            return 0;
        };
        let locale = jstring_to_string(&mut env, &locale_tag).unwrap_or_default();

        let files_dir_path = PathBuf::from(files_dir_str);
        let staged_root_path = PathBuf::from(staged_root_str);

        storage::install_panic_hook(&files_dir_path);
        if !locale.is_empty() {
            mp3rgui::platform::set_system_locale_override(locale);
        }

        let Ok(vm) = env.get_java_vm() else {
            log::error!("Failed to get JavaVM");
            return 0;
        };
        if callback.is_null() {
            throw_illegal_arg(&mut env, "callback must not be null");
            return 0;
        }
        let Ok(callback_ref) = env.new_global_ref(callback) else {
            log::error!("Failed to create global ref for Mp3rguiCallback");
            return 0;
        };

        let bridge = Arc::new(AndroidBridge::new(vm, callback_ref, staged_root_path));
        let egui_ctx = egui::Context::default();
        egui_ctx.set_os(egui::os::OperatingSystem::Android);

        let bridge_for_repaint = Arc::clone(&bridge);
        egui_ctx.set_request_repaint_callback(move |_info| {
            bridge_for_repaint.notify_dirty();
        });

        mp3rgui::platform::install_bridge(
            &egui_ctx,
            Arc::clone(&bridge) as Arc<dyn mp3rgui::platform::PlatformBridge>,
        );

        let settings = storage::load_settings(&files_dir_path);
        let app = Mp3rgainApp::new_headless(&egui_ctx, settings);

        let host = Arc::new(AndroidEngineHost {
            egui_ctx,
            bridge,
            files_dir: files_dir_path,
            app: Mutex::new(app),
            meta_cache: Arc::new(RwLock::new(HashMap::new())),
            destroyed: AtomicBool::new(false),
        });

        Box::into_raw(Box::new(host)) as jlong
    }));

    result.unwrap_or_else(|_| {
        log::error!("Panic caught in nativeCreateInternal");
        0
    })
}

#[no_mangle]
pub extern "system" fn Java_ninja_tyna_mp3rgain_NativeEngine_nativePollStateJsonInternal(
    env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
) -> jstring {
    let result = catch_unwind(AssertUnwindSafe(|| -> jstring {
        let Some(host) = (unsafe { host_from_handle(handle) }) else {
            return std::ptr::null_mut();
        };
        let Ok(mut app) = host.app.lock() else {
            return std::ptr::null_mut();
        };

        app.poll_workers(&host.egui_ctx);
        app.ensure_display_order();

        let meta_guard = host.meta_cache.read().ok();
        let empty_meta = HashMap::new();
        let meta_ref = meta_guard.as_deref().unwrap_or(&empty_meta);

        let order = app.display_order().to_vec();
        let target = app.target_volume;
        let mode = app.analysis_mode;
        let lufs = mode.target_lufs().is_some();
        let (volume_header, album_volume_header) = if lufs {
            ("Volume (LUFS)".to_string(), "Album (LUFS)".to_string())
        } else {
            ("Volume (dB)".to_string(), "Album Vol".to_string())
        };

        let files: Vec<FileRowDto<'_>> = order
            .iter()
            .filter_map(|&idx| {
                let file = app.files.get(idx)?;
                let selected = app.selected_indices.contains(&idx);
                Some(build_file_row(idx, file, selected, target, mode, meta_ref))
            })
            .collect();

        let mut languages = Vec::with_capacity(mp3rgui::i18n::CATALOGUES.len() + 1);
        languages.push(LanguageOptionDto {
            code: "en",
            native_name: "English".to_string(),
        });
        for &code in mp3rgui::i18n::CATALOGUES {
            languages.push(LanguageOptionDto {
                code,
                native_name: mp3rgui::i18n::native_name(code),
            });
        }

        let snapshot = EngineSnapshotDto {
            version: env!("CARGO_PKG_VERSION"),
            total_files: app.files.len(),
            selected_count: app.selected_indices.len(),
            is_processing: app.is_processing(),
            active_worker: app.active_worker_id(),
            progress: app.total_progress,
            status_message: &app.status_message,
            sort_column: app.sort_column.map(sort_column_to_id),
            sort_descending: app.sort_descending,
            volume_header,
            album_volume_header,
            unit_label: mode.unit(),
            reference_db: mode.reference_level(),
            settings: SettingsDto {
                target_volume: app.target_volume,
                analysis_mode: analysis_mode_to_id(app.analysis_mode).to_string(),
                album_grouping: album_grouping_to_id(app.album_grouping).to_string(),
                prevent_clipping: app.apply_options.prevent_clipping,
                preserve_timestamp: app.apply_options.preserve_timestamp,
                wrap: app.apply_options.wrap,
                dry_run: app.apply_options.dry_run,
                use_stored_tags: app.use_stored_tags,
                tag_layout: tag_layout_to_id(app.apply_options.tag_layout).to_string(),
                show_filename_only: app.show_filename_only,
                ui_language: app.ui_language.clone(),
            },
            languages,
            files,
        };

        let Ok(json) = serde_json::to_string(&snapshot) else {
            return std::ptr::null_mut();
        };
        env.new_string(json)
            .map(|s| s.into_raw())
            .unwrap_or(std::ptr::null_mut())
    }));

    result.unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_ninja_tyna_mp3rgain_NativeEngine_nativeGetAlbumGroupsJsonInternal(
    env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
) -> jstring {
    let result = catch_unwind(AssertUnwindSafe(|| -> jstring {
        let Some(host) = (unsafe { host_from_handle(handle) }) else {
            return std::ptr::null_mut();
        };
        let Ok(app) = host.app.lock() else {
            return std::ptr::null_mut();
        };
        let all_indices: Vec<usize> = (0..app.files.len()).collect();
        let groups = app.compute_album_groups(&all_indices);
        let target = app.target_volume;
        let mode = app.analysis_mode;

        let dtos: Vec<AlbumGroupDto> = groups
            .into_iter()
            .map(|g| {
                let label = match &g.label {
                    None => "Single Album (All Loaded Files)".to_string(),
                    Some(AlbumLabel::Directory(dir)) => host
                        .bridge
                        .display_dir(dir)
                        .unwrap_or_else(|| dir.to_string_lossy().into_owned()),
                    Some(other) => other.to_string(),
                };
                let mut analyzed_count = 0usize;
                let mut clipping_count = 0usize;
                let mut album_gain_db = None;
                let mut album_volume = None;
                let mut file_indices = Vec::with_capacity(g.rows.len());
                let mut sample_tracks = Vec::new();
                for (idx, _) in &g.rows {
                    file_indices.push(*idx);
                    if let Some(f) = app.files.get(*idx) {
                        if sample_tracks.len() < 4 {
                            sample_tracks.push(f.filename.clone());
                        }
                        let d = f.display(target, mode);
                        if d.volume.is_some() || d.track_gain.is_some() {
                            analyzed_count += 1;
                        }
                        if d.clipping || d.track_clip || d.album_clip {
                            clipping_count += 1;
                        }
                        if album_gain_db.is_none() {
                            album_gain_db = d.album_gain;
                            album_volume = d.album_volume;
                        }
                    }
                }
                AlbumGroupDto {
                    label,
                    merged_releases: g.merged_releases,
                    track_count: g.rows.len(),
                    analyzed_count,
                    clipping_count,
                    album_gain_db,
                    album_volume,
                    file_indices,
                    sample_tracks,
                }
            })
            .collect();

        let Ok(json) = serde_json::to_string(&dtos) else {
            return std::ptr::null_mut();
        };
        env.new_string(json)
            .map(|s| s.into_raw())
            .unwrap_or(std::ptr::null_mut())
    }));

    result.unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_ninja_tyna_mp3rgain_NativeEngine_nativeAddStagedFilesInternal(
    mut env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
    staged_paths: JObjectArray<'_>,
    display_paths: JObjectArray<'_>,
) {
    let _ = catch_unwind(AssertUnwindSafe(|| {
        let Some(host) = (unsafe { host_from_handle(handle) }) else {
            return;
        };
        if staged_paths.is_null() || display_paths.is_null() {
            throw_illegal_arg(&mut env, "File arrays must not be null");
            return;
        }
        let Ok(staged_len) = env.get_array_length(&staged_paths) else {
            return;
        };
        let Ok(display_len) = env.get_array_length(&display_paths) else {
            return;
        };
        if staged_len < 0
            || staged_len > MAX_IMPORT_BATCH
            || staged_len != display_len
        {
            throw_illegal_arg(&mut env, "Mismatched or invalid staged/display array lengths");
            return;
        }

        let mut paths_to_add = Vec::with_capacity(staged_len as usize);
        for i in 0..staged_len {
            let Ok(staged_obj) = env.get_object_array_element(&staged_paths, i) else {
                if env.exception_check().unwrap_or(false) {
                    return;
                }
                continue;
            };
            let Ok(display_obj) = env.get_object_array_element(&display_paths, i) else {
                let _ = env.delete_local_ref(staged_obj);
                if env.exception_check().unwrap_or(false) {
                    return;
                }
                continue;
            };
            let staged_jstr = JString::from(staged_obj);
            let display_jstr = JString::from(display_obj);
            let staged = jstring_to_string(&mut env, &staged_jstr).unwrap_or_default();
            let display = jstring_to_string(&mut env, &display_jstr).unwrap_or_default();
            let _ = env.delete_local_ref(staged_jstr);
            let _ = env.delete_local_ref(display_jstr);

            if !staged.is_empty() {
                let path = PathBuf::from(&staged);
                let shown = if display.is_empty() { staged } else { display };
                host.bridge.register_staged(&path, shown);
                paths_to_add.push(path);
            }
        }

        if paths_to_add.is_empty() {
            return;
        }
        let probe_paths = paths_to_add.clone();
        if let Ok(mut app) = host.app.lock() {
            app.add_files(paths_to_add);
            app.poll_workers(&host.egui_ctx);
        }
        host.spawn_metadata_probe(probe_paths);
        host.bridge.notify_dirty();
    }));
}

#[no_mangle]
pub extern "system" fn Java_ninja_tyna_mp3rgain_NativeEngine_nativeClickRowInternal(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
    file_index: jint,
    click_mode_code: jint,
) {
    let _ = catch_unwind(AssertUnwindSafe(|| {
        let Some(host) = (unsafe { host_from_handle(handle) }) else {
            return;
        };
        if file_index < 0 {
            return;
        }
        let mode = match click_mode_code {
            1 => ClickMode::Toggle,
            2 => ClickMode::Range,
            3 => ClickMode::RangeAdd,
            _ => ClickMode::Replace,
        };
        if let Ok(mut app) = host.app.lock() {
            app.click_row(file_index as usize, mode);
        }
    }));
}

#[no_mangle]
pub extern "system" fn Java_ninja_tyna_mp3rgain_NativeEngine_nativeSetSelectionInternal(
    mut env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
    indices: JIntArray<'_>,
) {
    let _ = catch_unwind(AssertUnwindSafe(|| {
        let Some(host) = (unsafe { host_from_handle(handle) }) else {
            return;
        };
        if indices.is_null() {
            throw_illegal_arg(&mut env, "indices array must not be null");
            return;
        }
        let Ok(len) = env.get_array_length(&indices) else {
            return;
        };
        if len < 0 || len > MAX_IMPORT_BATCH {
            throw_illegal_arg(&mut env, "Selection array length out of bounds");
            return;
        }
        let mut buf = vec![0i32; len as usize];
        if len > 0 && env.get_int_array_region(&indices, 0, &mut buf).is_err() {
            return;
        }
        if let Ok(mut app) = host.app.lock() {
            let max_len = app.files.len();
            app.selected_indices.clear();
            let mut first = None;
            for raw in buf {
                if raw >= 0 && (raw as usize) < max_len {
                    let idx = raw as usize;
                    if first.is_none() {
                        first = Some(idx);
                    }
                    app.selected_indices.insert(idx);
                }
            }
            app.selection_anchor = first;
        }
    }));
}

#[no_mangle]
pub extern "system" fn Java_ninja_tyna_mp3rgain_NativeEngine_nativeToggleSortInternal(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
    sort_column_code: jint,
) {
    let _ = catch_unwind(AssertUnwindSafe(|| {
        let Some(host) = (unsafe { host_from_handle(handle) }) else {
            return;
        };
        let Some(col) = sort_column_from_code(sort_column_code) else {
            return;
        };
        if let Ok(mut app) = host.app.lock() {
            app.toggle_sort(col);
        }
    }));
}

#[no_mangle]
pub extern "system" fn Java_ninja_tyna_mp3rgain_NativeEngine_nativeRunActionInternal(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
    action_code: jint,
    param1: jint,
    param2: jint,
) {
    let _ = catch_unwind(AssertUnwindSafe(|| {
        let Some(host) = (unsafe { host_from_handle(handle) }) else {
            return;
        };
        let Ok(mut app) = host.app.lock() else {
            return;
        };
        let ctx = &host.egui_ctx;
        match action_code {
            1 => app.start_analyze_tracks(ctx),
            2 => app.start_analyze_album(ctx),
            3 => app.start_apply_track_gain(ctx),
            4 => app.start_apply_album_gain(ctx),
            5 => app.start_apply_manual_gain(ctx, param1.clamp(-64, 64)),
            6 => {
                let channel = if param1 == 1 {
                    Channel::Right
                } else {
                    Channel::Left
                };
                app.start_apply_channel_gain(ctx, channel, param2.clamp(-64, 64));
            }
            7 => app.start_undo(ctx),
            8 => app.start_delete_tags(ctx),
            9 => app.start_find_max_amplitude(ctx),
            10 => app.start_check_stored_tags(ctx),
            11 => app.cancel_current_work(),
            12 => app.remove_selected(),
            13 => {
                app.clear_files();
                if let Ok(mut map) = host.meta_cache.write() {
                    map.clear();
                }
            }
            14 => app.select_all(),
            15 => app.clear_selection(),
            _ => {}
        }
    }));
}

#[no_mangle]
pub extern "system" fn Java_ninja_tyna_mp3rgain_NativeEngine_nativeRevealFileInternal(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
    file_index: jint,
) {
    let _ = catch_unwind(AssertUnwindSafe(|| {
        let Some(host) = (unsafe { host_from_handle(handle) }) else {
            return;
        };
        if file_index < 0 {
            return;
        }
        let Ok(mut app) = host.app.lock() else {
            return;
        };
        let Some(path) = app.files.get(file_index as usize).map(|f| f.path.clone()) else {
            return;
        };
        app.reveal_in_file_manager(&path);
    }));
}

#[no_mangle]
pub extern "system" fn Java_ninja_tyna_mp3rgain_NativeEngine_nativeUpdateSettingsInternal(
    mut env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
    settings_json: JString<'_>,
) {
    let _ = catch_unwind(AssertUnwindSafe(|| {
        let Some(host) = (unsafe { host_from_handle(handle) }) else {
            return;
        };
        let Some(raw) = jstring_to_string(&mut env, &settings_json) else {
            throw_illegal_arg(&mut env, "settingsJson must not be null");
            return;
        };
        let Ok(dto) = serde_json::from_str::<SettingsDto>(&raw) else {
            throw_illegal_arg(&mut env, "Malformed settingsJson payload");
            return;
        };
        let Ok(mut app) = host.app.lock() else {
            return;
        };

        let new_mode = analysis_mode_from_id(&dto.analysis_mode);
        if app.analysis_mode != new_mode {
            app.analysis_mode = new_mode;
            app.invalidate_analysis_results();
        }
        let clamped_target = dto.target_volume.clamp(75.0, 100.0);
        if (app.target_volume - clamped_target).abs() > 1e-6 {
            app.target_volume = clamped_target;
            app.mark_display_dirty();
        }
        app.album_grouping = album_grouping_from_id(&dto.album_grouping);
        app.apply_options.prevent_clipping = dto.prevent_clipping;
        app.apply_options.preserve_timestamp = dto.preserve_timestamp;
        app.apply_options.wrap = dto.wrap;
        app.apply_options.dry_run = dto.dry_run;
        app.apply_options.tag_layout = tag_layout_from_id(&dto.tag_layout);
        app.use_stored_tags = dto.use_stored_tags;
        app.show_filename_only = dto.show_filename_only;

        if app.ui_language != dto.ui_language {
            app.ui_language = dto.ui_language;
            mp3rgui::i18n::apply(app.ui_language.as_deref());
            app.mark_display_dirty();
        }

        host.save_now(&app);
    }));
}

#[no_mangle]
pub extern "system" fn Java_ninja_tyna_mp3rgain_NativeEngine_nativeOnLocaleChangedInternal(
    mut env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
    locale_tag: JString<'_>,
) {
    let _ = catch_unwind(AssertUnwindSafe(|| {
        let locale = jstring_to_string(&mut env, &locale_tag).unwrap_or_default();
        mp3rgui::platform::set_system_locale_override(locale);
        let Some(host) = (unsafe { host_from_handle(handle) }) else {
            return;
        };
        if let Ok(mut app) = host.app.lock() {
            if app.ui_language.is_none() {
                mp3rgui::i18n::apply(None);
                app.mark_display_dirty();
            }
        }
    }));
}

#[no_mangle]
pub extern "system" fn Java_ninja_tyna_mp3rgain_NativeEngine_nativeSetStatusMessageInternal(
    mut env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
    message: JString<'_>,
) {
    let _ = catch_unwind(AssertUnwindSafe(|| {
        let Some(host) = (unsafe { host_from_handle(handle) }) else {
            return;
        };
        let Some(msg) = jstring_to_string(&mut env, &message) else {
            return;
        };
        if let Ok(mut app) = host.app.lock() {
            app.status_message = msg;
        }
        host.bridge.notify_dirty();
    }));
}

#[no_mangle]
pub extern "system" fn Java_ninja_tyna_mp3rgain_NativeEngine_nativeSaveStateInternal(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
) {
    let _ = catch_unwind(AssertUnwindSafe(|| {
        let Some(host) = (unsafe { host_from_handle(handle) }) else {
            return;
        };
        if let Ok(app) = host.app.lock() {
            host.save_now(&app);
        }
    }));
}

#[no_mangle]
pub extern "system" fn Java_ninja_tyna_mp3rgain_NativeEngine_nativeDestroyInternal(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
) {
    let _ = catch_unwind(AssertUnwindSafe(|| {
        if handle == 0 {
            return;
        }
        let boxed: Box<Arc<AndroidEngineHost>> =
            unsafe { Box::from_raw(handle as *mut Arc<AndroidEngineHost>) };
        boxed.destroyed.store(true, Ordering::Release);
        if let Ok(mut app) = boxed.app.lock() {
            app.cancel_current_work();
            boxed.save_now(&app);
        }
        boxed.bridge.clear_callback();
        drop(boxed);
    }));
}

/// Set file modification time on a `ContentResolver` file descriptor via
/// POSIX `futimens` so "Preserve mtime" works across SAF write-back where
/// the underlying filesystem permits it. Never closes `fd` (owned by Kotlin's
/// `ParcelFileDescriptor`).
#[no_mangle]
pub extern "system" fn Java_ninja_tyna_mp3rgain_NativeEngine_nativeSetFdMtimeInternal(
    mut env: JNIEnv<'_>,
    _class: JClass<'_>,
    fd: jint,
    epoch_millis: jlong,
) -> jboolean {
    let result = catch_unwind(AssertUnwindSafe(|| -> jboolean {
        if fd < 0 {
            throw_illegal_arg(&mut env, "Invalid file descriptor");
            return JNI_FALSE;
        }
        if epoch_millis <= 0 {
            return JNI_FALSE;
        }
        let secs = (epoch_millis / 1000) as libc::time_t;
        let nsecs = ((epoch_millis % 1000) * 1_000_000) as libc::c_long;
        let times = [
            libc::timespec {
                tv_sec: 0,
                tv_nsec: libc::UTIME_OMIT,
            },
            libc::timespec {
                tv_sec: secs,
                tv_nsec: nsecs,
            },
        ];
        let rc = unsafe { libc::futimens(fd as libc::c_int, times.as_ptr()) };
        if rc == 0 {
            JNI_TRUE
        } else {
            JNI_FALSE
        }
    }));

    result.unwrap_or(JNI_FALSE)
}
