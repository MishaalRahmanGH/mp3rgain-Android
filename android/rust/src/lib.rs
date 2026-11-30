//! Android desktop (Googlebook) JNI entry point for `mp3rgui`.
//!
//! Each Android `Activity` instance creates its own [`AndroidAppHost`] so
//! multi-instance desktop windows run independently. Rendering runs on Android's
//! `GLSurfaceView` GL thread via OpenGL ES 3.0 + [`egui_glow::Painter`]; input
//! events from mouse, trackpad, keyboard, touch, and cross-window drag-and-drop
//! arrive on the UI thread into a lock-light queue and trigger on-demand renders.

mod bridge;
mod gl;
mod keys;
mod storage;

use bridge::AndroidBridge;
use egui::{
    Color32, CursorIcon, Event, HoveredFile, Modifiers, MouseWheelUnit, OutputCommand,
    PointerButton, Pos2, RawInput, Rect, Theme, TouchDeviceId, TouchId, TouchPhase, Vec2,
    ViewportCommand, ViewportId, ViewportInfo,
};
use gl::TextureMirror;
use jni::objects::{JClass, JObject, JObjectArray, JString};
use jni::sys::{jboolean, jfloat, jint, jlong, JNI_TRUE};
use jni::JNIEnv;
use mp3rgui::app::Mp3rgainApp;
use std::path::PathBuf;
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, Mutex, Once};
use std::time::{Duration, Instant};

static LOGGER_INIT: Once = Once::new();

const AUTO_SAVE_INTERVAL: Duration = Duration::from_secs(30);

struct PendingInput {
    events: Vec<Event>,
    modifiers: Modifiers,
    focused: bool,
    system_theme: Theme,
    drag_hovering: bool,
    pending_staged_files: Vec<(PathBuf, String)>,
    pending_status_message: Option<String>,
    locale_changed: bool,
    screen_size_px: [u32; 2],
    density: f32,
    pointer_pos_points: Option<Pos2>,
    active_touch_id: Option<u64>,
}

impl PendingInput {
    fn new(dark_mode: bool, density: f32) -> Self {
        Self {
            events: Vec::new(),
            modifiers: Modifiers::default(),
            focused: true,
            system_theme: if dark_mode { Theme::Dark } else { Theme::Light },
            drag_hovering: false,
            pending_staged_files: Vec::new(),
            pending_status_message: None,
            locale_changed: false,
            screen_size_px: [1100, 700],
            density: density.max(0.5),
            pointer_pos_points: None,
            active_touch_id: None,
        }
    }

    fn px_to_points(&self, x_px: f32, y_px: f32) -> Pos2 {
        let ppp = self.density.max(0.5);
        Pos2::new(x_px / ppp, y_px / ppp)
    }
}

struct RenderState {
    app: Mp3rgainApp,
    painter: Option<egui_glow::Painter>,
    texture_mirror: TextureMirror,
    last_cursor: CursorIcon,
    last_ime_visible: bool,
    last_save: Instant,
}

struct AndroidAppHost {
    egui_ctx: egui::Context,
    bridge: Arc<AndroidBridge>,
    files_dir: PathBuf,
    start_time: Instant,
    input: Mutex<PendingInput>,
    render: Mutex<RenderState>,
    destroyed: AtomicBool,
}

impl AndroidAppHost {
    fn save_now(&self) {
        if let Ok(state) = self.render.lock() {
            let settings = state.app.settings_snapshot();
            storage::save_settings(&self.files_dir, &settings);
            storage::save_egui_memory(&self.files_dir, &self.egui_ctx);
        }
    }
}

unsafe fn host_from_handle<'a>(handle: jlong) -> Option<&'a Arc<AndroidAppHost>> {
    if handle == 0 {
        return None;
    }
    let ptr = handle as *const Arc<AndroidAppHost>;
    let host = &*ptr;
    if host.destroyed.load(Ordering::Acquire) {
        None
    } else {
        Some(host)
    }
}

fn jstring_to_string(env: &mut JNIEnv<'_>, s: &JString<'_>) -> String {
    env.get_string(s).map(|js| js.into()).unwrap_or_default()
}

#[no_mangle]
pub extern "system" fn Java_ninja_tyna_mp3rgain_NativeEngine_nativeCreate(
    mut env: JNIEnv<'_>,
    _class: JClass<'_>,
    callback: JObject<'_>,
    files_dir: JString<'_>,
    staged_root: JString<'_>,
    locale_tag: JString<'_>,
    dark_mode: jboolean,
    density: jfloat,
) -> jlong {
    LOGGER_INIT.call_once(|| {
        android_logger::init_once(
            android_logger::Config::default()
                .with_max_level(log::LevelFilter::Info)
                .with_tag("mp3rgui"),
        );
    });

    let files_dir_path = PathBuf::from(jstring_to_string(&mut env, &files_dir));
    let staged_root_path = PathBuf::from(jstring_to_string(&mut env, &staged_root));
    let locale = jstring_to_string(&mut env, &locale_tag);

    storage::install_panic_hook(&files_dir_path);
    if !locale.is_empty() {
        mp3rgui::platform::set_system_locale_override(locale);
    }

    let Ok(vm) = env.get_java_vm() else {
        log::error!("Failed to get JavaVM");
        return 0;
    };
    let Ok(callback_ref) = env.new_global_ref(callback) else {
        log::error!("Failed to create global ref for Mp3rguiBridge");
        return 0;
    };

    let bridge = Arc::new(AndroidBridge::new(vm, callback_ref, staged_root_path));
    let egui_ctx = egui::Context::default();
    egui_ctx.set_os(egui::os::OperatingSystem::Android);

    let bridge_for_repaint = Arc::clone(&bridge);
    egui_ctx.set_request_repaint_callback(move |info| {
        let delay_ms = if info.delay.is_zero() {
            0
        } else {
            info.delay.as_millis().min(i64::MAX as u128) as i64
        };
        bridge_for_repaint.request_repaint(delay_ms);
    });

    mp3rgui::platform::install_bridge(
        &egui_ctx,
        Arc::clone(&bridge) as Arc<dyn mp3rgui::platform::PlatformBridge>,
    );

    storage::load_egui_memory(&files_dir_path, &egui_ctx);
    let settings = storage::load_settings(&files_dir_path);
    let app = Mp3rgainApp::new_with_settings(&egui_ctx, settings);

    let host = Arc::new(AndroidAppHost {
        egui_ctx,
        bridge,
        files_dir: files_dir_path,
        start_time: Instant::now(),
        input: Mutex::new(PendingInput::new(dark_mode == JNI_TRUE, density)),
        render: Mutex::new(RenderState {
            app,
            painter: None,
            texture_mirror: TextureMirror::default(),
            last_cursor: CursorIcon::Default,
            last_ime_visible: false,
            last_save: Instant::now(),
        }),
        destroyed: AtomicBool::new(false),
    });

    Box::into_raw(Box::new(host)) as jlong
}

#[no_mangle]
pub extern "system" fn Java_ninja_tyna_mp3rgain_NativeEngine_nativeOnSurfaceCreated(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
) {
    let Some(host) = (unsafe { host_from_handle(handle) }) else {
        return;
    };
    let Ok(mut state) = host.render.lock() else {
        return;
    };

    // Drop any previous painter from a lost EGL context before creating the new
    // one on the fresh GLES 3.0 context, then replay active textures so the
    // font atlas is immediately available.
    state.painter = None;
    let gl = gl::create_glow_context();
    match egui_glow::Painter::new(gl, "", None, true) {
        Ok(mut painter) => {
            state.texture_mirror.replay_into(&mut painter);
            state.painter = Some(painter);
            log::info!("egui_glow Painter initialized on Android GLES surface");
        }
        Err(err) => {
            log::error!("Failed to initialize egui_glow Painter: {err}");
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_ninja_tyna_mp3rgain_NativeEngine_nativeOnSurfaceChanged(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
    width: jint,
    height: jint,
    density: jfloat,
) {
    let Some(host) = (unsafe { host_from_handle(handle) }) else {
        return;
    };
    if let Ok(mut input) = host.input.lock() {
        input.screen_size_px = [width.max(1) as u32, height.max(1) as u32];
        if density > 0.0 {
            input.density = density;
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_ninja_tyna_mp3rgain_NativeEngine_nativeOnDrawFrame(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
) {
    let Some(host) = (unsafe { host_from_handle(handle) }) else {
        return;
    };
    let Ok(mut state) = host.render.lock() else {
        return;
    };

    let (
        events,
        modifiers,
        focused,
        system_theme,
        drag_hovering,
        staged_files,
        status_message,
        locale_changed,
        screen_size_px,
        density,
    ) = {
        let Ok(mut input) = host.input.lock() else {
            return;
        };
        (
            std::mem::take(&mut input.events),
            input.modifiers,
            input.focused,
            input.system_theme,
            input.drag_hovering,
            std::mem::take(&mut input.pending_staged_files),
            input.pending_status_message.take(),
            std::mem::take(&mut input.locale_changed),
            input.screen_size_px,
            input.density.max(0.5),
        )
    };

    if locale_changed {
        state.app.refresh_system_locale(&host.egui_ctx);
    }

    if let Some(msg) = status_message {
        state.app.status_message = msg;
    }

    if !staged_files.is_empty() {
        let mut paths = Vec::with_capacity(staged_files.len());
        for (staged, display) in staged_files {
            host.bridge.register_staged(&staged, display);
            paths.push(staged);
        }
        state.app.add_files(paths);
    }

    let max_texture_side = state.painter.as_ref().map(|p| p.max_texture_side());
    let screen_points = Vec2::new(
        screen_size_px[0] as f32 / density,
        screen_size_px[1] as f32 / density,
    );
    let screen_rect = Rect::from_min_size(Pos2::ZERO, screen_points);

    let mut raw_input = RawInput {
        viewport_id: ViewportId::ROOT,
        screen_rect: Some(screen_rect),
        max_texture_side,
        time: Some(host.start_time.elapsed().as_secs_f64()),
        modifiers,
        events,
        hovered_files: if drag_hovering {
            vec![HoveredFile::default()]
        } else {
            Vec::new()
        },
        dropped_files: Vec::new(),
        focused,
        system_theme: Some(system_theme),
        ..Default::default()
    };
    raw_input.viewports.insert(
        ViewportId::ROOT,
        ViewportInfo {
            native_pixels_per_point: Some(density),
            inner_rect: Some(screen_rect),
            focused: Some(focused),
            ..Default::default()
        },
    );

    let full_output = host.egui_ctx.run(raw_input, |ctx| {
        state.app.update_ui(ctx);
    });

    // Handle viewport commands (e.g. File > Exit) and scheduled repaints.
    if let Some(viewport) = full_output.viewport_output.get(&ViewportId::ROOT) {
        for cmd in &viewport.commands {
            if matches!(cmd, ViewportCommand::Close) {
                host.bridge.close_window();
            }
        }
        if viewport.repaint_delay < Duration::from_secs(3600) {
            let delay_ms = viewport.repaint_delay.as_millis().min(i64::MAX as u128) as i64;
            host.bridge.request_repaint(delay_ms);
        }
    }

    // Handle platform output: contextual cursors, links, clipboard, IME.
    #[allow(deprecated)]
    let egui::PlatformOutput {
        commands,
        cursor_icon,
        open_url,
        copied_text,
        ime,
        ..
    } = full_output.platform_output;

    for cmd in commands {
        match cmd {
            OutputCommand::CopyText(text) => host.bridge.set_clipboard_text(&text),
            OutputCommand::OpenUrl(open) => host.bridge.open_url(&open.url),
            OutputCommand::CopyImage(_) => {}
        }
    }
    if let Some(open) = open_url {
        host.bridge.open_url(&open.url);
    }
    if !copied_text.is_empty() {
        host.bridge.set_clipboard_text(&copied_text);
    }
    if cursor_icon != state.last_cursor {
        state.last_cursor = cursor_icon;
        host.bridge
            .set_cursor_icon(keys::pointer_icon_type(cursor_icon));
    }
    let ime_visible = ime.is_some();
    if ime_visible != state.last_ime_visible {
        state.last_ime_visible = ime_visible;
        host.bridge.set_ime_visible(ime_visible);
    }

    state
        .texture_mirror
        .apply_delta(&full_output.textures_delta);

    let clipped_primitives = host
        .egui_ctx
        .tessellate(full_output.shapes, full_output.pixels_per_point);

    let bg: Color32 = mp3rgui::ui::theme::palette_of(&host.egui_ctx).base;
    let clear_rgba = [
        bg.r() as f32 / 255.0,
        bg.g() as f32 / 255.0,
        bg.b() as f32 / 255.0,
        1.0,
    ];

    if let Some(painter) = state.painter.as_mut() {
        egui_glow::painter::clear(painter.gl(), screen_size_px, clear_rgba);
        painter.paint_and_update_textures(
            screen_size_px,
            full_output.pixels_per_point,
            &clipped_primitives,
            &full_output.textures_delta,
        );
    }

    if state.last_save.elapsed() >= AUTO_SAVE_INTERVAL {
        state.last_save = Instant::now();
        let settings = state.app.settings_snapshot();
        storage::save_settings(&host.files_dir, &settings);
        storage::save_egui_memory(&host.files_dir, &host.egui_ctx);
    }
}

#[no_mangle]
pub extern "system" fn Java_ninja_tyna_mp3rgain_NativeEngine_nativeOnPointerMove(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
    x_px: jfloat,
    y_px: jfloat,
    meta_state: jint,
) {
    let Some(host) = (unsafe { host_from_handle(handle) }) else {
        return;
    };
    if let Ok(mut input) = host.input.lock() {
        input.modifiers = keys::modifiers_from_meta_state(meta_state);
        let pos = input.px_to_points(x_px, y_px);
        input.pointer_pos_points = Some(pos);
        input.events.push(Event::PointerMoved(pos));
    }
}

#[no_mangle]
pub extern "system" fn Java_ninja_tyna_mp3rgain_NativeEngine_nativeOnPointerLeave(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
) {
    let Some(host) = (unsafe { host_from_handle(handle) }) else {
        return;
    };
    if let Ok(mut input) = host.input.lock() {
        input.pointer_pos_points = None;
        input.events.push(Event::PointerGone);
    }
}

#[no_mangle]
pub extern "system" fn Java_ninja_tyna_mp3rgain_NativeEngine_nativeOnPointerButton(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
    x_px: jfloat,
    y_px: jfloat,
    button_code: jint,
    pressed: jboolean,
    meta_state: jint,
) {
    let Some(host) = (unsafe { host_from_handle(handle) }) else {
        return;
    };
    let button = match button_code {
        0 => PointerButton::Primary,
        1 => PointerButton::Secondary,
        2 => PointerButton::Middle,
        3 => PointerButton::Extra1,
        4 => PointerButton::Extra2,
        _ => return,
    };
    if let Ok(mut input) = host.input.lock() {
        let modifiers = keys::modifiers_from_meta_state(meta_state);
        input.modifiers = modifiers;
        let pos = input.px_to_points(x_px, y_px);
        input.pointer_pos_points = Some(pos);
        input.events.push(Event::PointerMoved(pos));
        input.events.push(Event::PointerButton {
            pos,
            button,
            pressed: pressed == JNI_TRUE,
            modifiers,
        });
    }
}

#[no_mangle]
pub extern "system" fn Java_ninja_tyna_mp3rgain_NativeEngine_nativeOnScroll(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
    x_px: jfloat,
    y_px: jfloat,
    delta_x_px: jfloat,
    delta_y_px: jfloat,
    meta_state: jint,
) {
    let Some(host) = (unsafe { host_from_handle(handle) }) else {
        return;
    };
    if let Ok(mut input) = host.input.lock() {
        let modifiers = keys::modifiers_from_meta_state(meta_state);
        input.modifiers = modifiers;
        let pos = input.px_to_points(x_px, y_px);
        input.pointer_pos_points = Some(pos);
        let ppp = input.density.max(0.5);
        input.events.push(Event::PointerMoved(pos));
        input.events.push(Event::MouseWheel {
            unit: MouseWheelUnit::Point,
            delta: Vec2::new(delta_x_px / ppp, delta_y_px / ppp),
            modifiers,
        });
    }
}

#[no_mangle]
pub extern "system" fn Java_ninja_tyna_mp3rgain_NativeEngine_nativeOnTouch(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
    pointer_id: jint,
    phase_code: jint,
    x_px: jfloat,
    y_px: jfloat,
    pressure: jfloat,
    meta_state: jint,
) {
    let Some(host) = (unsafe { host_from_handle(handle) }) else {
        return;
    };
    let phase = match phase_code {
        0 => TouchPhase::Start,
        1 => TouchPhase::Move,
        2 => TouchPhase::End,
        3 => TouchPhase::Cancel,
        _ => return,
    };
    let touch_id = pointer_id as u64;
    if let Ok(mut input) = host.input.lock() {
        let modifiers = keys::modifiers_from_meta_state(meta_state);
        input.modifiers = modifiers;
        let pos = input.px_to_points(x_px, y_px);
        input.events.push(Event::Touch {
            device_id: TouchDeviceId(0),
            id: TouchId(touch_id),
            phase,
            pos,
            force: Some(pressure),
        });

        // Mirror egui-winit's touch -> primary pointer translation so single-tap
        // and drag on Googlebook touchscreens interact with buttons and tables.
        if input.active_touch_id.is_none() || input.active_touch_id == Some(touch_id) {
            match phase {
                TouchPhase::Start => {
                    input.active_touch_id = Some(touch_id);
                    input.pointer_pos_points = Some(pos);
                    input.events.push(Event::PointerMoved(pos));
                    input.events.push(Event::PointerButton {
                        pos,
                        button: PointerButton::Primary,
                        pressed: true,
                        modifiers,
                    });
                }
                TouchPhase::Move => {
                    input.pointer_pos_points = Some(pos);
                    input.events.push(Event::PointerMoved(pos));
                }
                TouchPhase::End => {
                    input.active_touch_id = None;
                    input.pointer_pos_points = None;
                    input.events.push(Event::PointerButton {
                        pos,
                        button: PointerButton::Primary,
                        pressed: false,
                        modifiers,
                    });
                    input.events.push(Event::PointerGone);
                }
                TouchPhase::Cancel => {
                    input.active_touch_id = None;
                    input.pointer_pos_points = None;
                    input.events.push(Event::PointerGone);
                }
            }
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_ninja_tyna_mp3rgain_NativeEngine_nativeOnKey(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
    keycode: jint,
    unicode_char: jint,
    pressed: jboolean,
    repeat: jboolean,
    meta_state: jint,
) {
    let Some(host) = (unsafe { host_from_handle(handle) }) else {
        return;
    };
    let is_pressed = pressed == JNI_TRUE;
    let is_repeat = repeat == JNI_TRUE;
    let modifiers = keys::modifiers_from_meta_state(meta_state);

    if let Ok(mut input) = host.input.lock() {
        input.modifiers = modifiers;

        if let Some(key) = keys::key_from_android_keycode(keycode) {
            if is_pressed {
                if (modifiers.command && key == egui::Key::X) || key == egui::Key::Cut {
                    input.events.push(Event::Cut);
                    return;
                }
                if (modifiers.command && key == egui::Key::C) || key == egui::Key::Copy {
                    input.events.push(Event::Copy);
                    return;
                }
            }
            input.events.push(Event::Key {
                key,
                physical_key: Some(key),
                pressed: is_pressed,
                repeat: is_repeat,
                modifiers,
            });
        }

        if is_pressed && !modifiers.ctrl && !modifiers.command && !modifiers.alt && unicode_char > 0
        {
            if let Some(ch) = char::from_u32(unicode_char as u32) {
                if keys::is_printable_char(ch) {
                    input.events.push(Event::Text(ch.to_string()));
                }
            }
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_ninja_tyna_mp3rgain_NativeEngine_nativeOnPaste(
    mut env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
    text: JString<'_>,
) {
    let Some(host) = (unsafe { host_from_handle(handle) }) else {
        return;
    };
    let content = jstring_to_string(&mut env, &text).replace("\r\n", "\n");
    if content.is_empty() {
        return;
    }
    if let Ok(mut input) = host.input.lock() {
        input.events.push(Event::Paste(content));
    }
}

#[no_mangle]
pub extern "system" fn Java_ninja_tyna_mp3rgain_NativeEngine_nativeOnCommitText(
    mut env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
    text: JString<'_>,
) {
    let Some(host) = (unsafe { host_from_handle(handle) }) else {
        return;
    };
    let content = jstring_to_string(&mut env, &text);
    if content.is_empty() {
        return;
    }
    if let Ok(mut input) = host.input.lock() {
        input.events.push(Event::Text(content));
    }
}

#[no_mangle]
pub extern "system" fn Java_ninja_tyna_mp3rgain_NativeEngine_nativeOnFocusChanged(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
    focused: jboolean,
) {
    let Some(host) = (unsafe { host_from_handle(handle) }) else {
        return;
    };
    let is_focused = focused == JNI_TRUE;
    if let Ok(mut input) = host.input.lock() {
        input.focused = is_focused;
        if !is_focused {
            input.modifiers = Modifiers::default();
        }
        input.events.push(Event::WindowFocused(is_focused));
    }
}

#[no_mangle]
pub extern "system" fn Java_ninja_tyna_mp3rgain_NativeEngine_nativeOnDragHover(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
    hovering: jboolean,
) {
    let Some(host) = (unsafe { host_from_handle(handle) }) else {
        return;
    };
    if let Ok(mut input) = host.input.lock() {
        input.drag_hovering = hovering == JNI_TRUE;
    }
}

#[no_mangle]
pub extern "system" fn Java_ninja_tyna_mp3rgain_NativeEngine_nativeOnThemeChanged(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
    dark_mode: jboolean,
) {
    let Some(host) = (unsafe { host_from_handle(handle) }) else {
        return;
    };
    if let Ok(mut input) = host.input.lock() {
        input.system_theme = if dark_mode == JNI_TRUE {
            Theme::Dark
        } else {
            Theme::Light
        };
    }
}

#[no_mangle]
pub extern "system" fn Java_ninja_tyna_mp3rgain_NativeEngine_nativeOnLocaleChanged(
    mut env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
    locale_tag: JString<'_>,
) {
    let Some(host) = (unsafe { host_from_handle(handle) }) else {
        return;
    };
    let locale = jstring_to_string(&mut env, &locale_tag);
    mp3rgui::platform::set_system_locale_override(locale);
    if let Ok(mut input) = host.input.lock() {
        input.locale_changed = true;
    }
}

#[no_mangle]
pub extern "system" fn Java_ninja_tyna_mp3rgain_NativeEngine_nativeSetStatusMessage(
    mut env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
    message: JString<'_>,
) {
    let Some(host) = (unsafe { host_from_handle(handle) }) else {
        return;
    };
    let msg = jstring_to_string(&mut env, &message);
    if let Ok(mut input) = host.input.lock() {
        input.pending_status_message = Some(msg);
    }
}

#[no_mangle]
pub extern "system" fn Java_ninja_tyna_mp3rgain_NativeEngine_nativeAddStagedFiles(
    mut env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
    staged_paths: JObjectArray<'_>,
    display_paths: JObjectArray<'_>,
) {
    let Some(host) = (unsafe { host_from_handle(handle) }) else {
        return;
    };
    let Ok(len) = env.get_array_length(&staged_paths) else {
        return;
    };
    let mut batch = Vec::with_capacity(len.max(0) as usize);
    for i in 0..len {
        let Ok(staged_obj) = env.get_object_array_element(&staged_paths, i) else {
            continue;
        };
        let Ok(display_obj) = env.get_object_array_element(&display_paths, i) else {
            continue;
        };
        if staged_obj.is_null() {
            continue;
        }
        let staged_jstr = JString::from(staged_obj);
        let staged = jstring_to_string(&mut env, &staged_jstr);
        let display = if display_obj.is_null() {
            staged.clone()
        } else {
            let display_jstr = JString::from(display_obj);
            jstring_to_string(&mut env, &display_jstr)
        };
        batch.push((PathBuf::from(staged), display));
    }
    if batch.is_empty() {
        return;
    }
    if let Ok(mut input) = host.input.lock() {
        input.pending_staged_files.extend(batch);
    }
}

#[no_mangle]
pub extern "system" fn Java_ninja_tyna_mp3rgain_NativeEngine_nativeSaveState(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
) {
    let Some(host) = (unsafe { host_from_handle(handle) }) else {
        return;
    };
    host.save_now();
}

#[no_mangle]
pub extern "system" fn Java_ninja_tyna_mp3rgain_NativeEngine_nativeDestroyGl(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
) {
    let Some(host) = (unsafe { host_from_handle(handle) }) else {
        return;
    };
    if let Ok(mut state) = host.render.lock() {
        if let Some(mut painter) = state.painter.take() {
            painter.destroy();
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_ninja_tyna_mp3rgain_NativeEngine_nativeDestroy(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
) {
    if handle == 0 {
        return;
    }
    let boxed: Box<Arc<AndroidAppHost>> =
        unsafe { Box::from_raw(handle as *mut Arc<AndroidAppHost>) };
    boxed.save_now();
    if let Ok(mut state) = boxed.render.lock() {
        state.app.cancel_current_work();
    }
    boxed.destroyed.store(true, Ordering::Release);
    drop(boxed);
}

/// Best-effort helper called by Kotlin's `DocumentBridge` to restore a file's
/// last-modified timestamp on a writable `ParcelFileDescriptor` (`futimens`).
#[no_mangle]
pub extern "system" fn Java_ninja_tyna_mp3rgain_NativeEngine_nativeSetFdMtime(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    fd: jint,
    epoch_millis: jlong,
) -> jboolean {
    if fd < 0 || epoch_millis <= 0 {
        return 0;
    }
    let secs = epoch_millis / 1000;
    let nanos = (epoch_millis % 1000) * 1_000_000;
    let ts = libc::timespec {
        tv_sec: secs as libc::time_t,
        tv_nsec: nanos as libc::c_long,
    };
    let times = [ts, ts];
    let rc = unsafe { libc::futimens(fd, times.as_ptr()) };
    if rc == 0 {
        JNI_TRUE
    } else {
        0
    }
}
