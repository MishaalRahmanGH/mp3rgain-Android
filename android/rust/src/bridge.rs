//! Per-Activity JNI bridge implementing [`mp3rgui::platform::PlatformBridge`].
//!
//! Kotlin owns SAF intents (`ACTION_OPEN_DOCUMENT`, `ACTION_OPEN_DOCUMENT_TREE`),
//! drag-and-drop permission tokens, clipboard, cursor icons, and `ContentResolver`
//! write-back. Rust caches the staged-path -> display-path map in memory so
//! rendering never crosses JNI per frame.

use jni::objects::{GlobalRef, JObject, JString, JValue};
use jni::JavaVM;
use mp3rgui::platform::PlatformBridge;
use std::collections::HashMap;
use std::path::{Path, PathBuf};
use std::sync::RwLock;

pub struct AndroidBridge {
    vm: JavaVM,
    callback: GlobalRef,
    staged_root: PathBuf,
    display_paths: RwLock<HashMap<PathBuf, String>>,
    display_dirs: RwLock<HashMap<PathBuf, String>>,
}

impl AndroidBridge {
    pub fn new(vm: JavaVM, callback: GlobalRef, staged_root: PathBuf) -> Self {
        Self {
            vm,
            callback,
            staged_root,
            display_paths: RwLock::new(HashMap::new()),
            display_dirs: RwLock::new(HashMap::new()),
        }
    }

    pub fn register_staged(&self, staged_path: &Path, display_path: String) {
        let canonical =
            std::fs::canonicalize(staged_path).unwrap_or_else(|_| staged_path.to_path_buf());
        if let Some((parent, display_parent)) = staged_path
            .parent()
            .zip(display_path.rsplit_once('/').map(|(d, _)| d.to_string()))
        {
            if let Ok(mut dirs) = self.display_dirs.write() {
                dirs.insert(parent.to_path_buf(), display_parent.clone());
                if let Some(canon_parent) = canonical.parent() {
                    dirs.insert(canon_parent.to_path_buf(), display_parent);
                }
            }
        }
        if let Ok(mut map) = self.display_paths.write() {
            map.insert(staged_path.to_path_buf(), display_path.clone());
            map.insert(canonical, display_path);
        }
    }

    pub fn request_repaint(&self, delay_ms: i64) {
        if let Ok(mut env) = self.vm.attach_current_thread() {
            let _ = env.call_method(
                self.callback.as_obj(),
                "onRequestRepaint",
                "(J)V",
                &[JValue::Long(delay_ms)],
            );
            clear_if_exception(&mut env, "onRequestRepaint");
        }
    }

    pub fn set_cursor_icon(&self, pointer_icon_type: i32) {
        if let Ok(mut env) = self.vm.attach_current_thread() {
            let _ = env.call_method(
                self.callback.as_obj(),
                "onSetCursorIcon",
                "(I)V",
                &[JValue::Int(pointer_icon_type)],
            );
            clear_if_exception(&mut env, "onSetCursorIcon");
        }
    }

    pub fn open_url(&self, url: &str) {
        if let Ok(mut env) = self.vm.attach_current_thread() {
            if let Ok(jurl) = env.new_string(url) {
                let _ = env.call_method(
                    self.callback.as_obj(),
                    "onOpenUrl",
                    "(Ljava/lang/String;)V",
                    &[JValue::Object(&jurl)],
                );
                clear_if_exception(&mut env, "onOpenUrl");
            }
        }
    }

    pub fn set_clipboard_text(&self, text: &str) {
        if let Ok(mut env) = self.vm.attach_current_thread() {
            if let Ok(jtext) = env.new_string(text) {
                let _ = env.call_method(
                    self.callback.as_obj(),
                    "onSetClipboardText",
                    "(Ljava/lang/String;)V",
                    &[JValue::Object(&jtext)],
                );
                clear_if_exception(&mut env, "onSetClipboardText");
            }
        }
    }

    pub fn close_window(&self) {
        if let Ok(mut env) = self.vm.attach_current_thread() {
            let _ = env.call_method(self.callback.as_obj(), "onCloseWindow", "()V", &[]);
            clear_if_exception(&mut env, "onCloseWindow");
        }
    }

    pub fn set_ime_visible(&self, visible: bool) {
        if let Ok(mut env) = self.vm.attach_current_thread() {
            let _ = env.call_method(
                self.callback.as_obj(),
                "onSetImeVisible",
                "(Z)V",
                &[JValue::Bool(u8::from(visible))],
            );
            clear_if_exception(&mut env, "onSetImeVisible");
        }
    }
}

impl PlatformBridge for AndroidBridge {
    fn pick_files(&self) -> Option<Vec<PathBuf>> {
        if let Ok(mut env) = self.vm.attach_current_thread() {
            let _ = env.call_method(self.callback.as_obj(), "onPickFiles", "()V", &[]);
            clear_if_exception(&mut env, "onPickFiles");
        }
        None
    }

    fn pick_folder(&self, recursive: bool) -> Option<PathBuf> {
        if let Ok(mut env) = self.vm.attach_current_thread() {
            let _ = env.call_method(
                self.callback.as_obj(),
                "onPickFolder",
                "(Z)V",
                &[JValue::Bool(u8::from(recursive))],
            );
            clear_if_exception(&mut env, "onPickFolder");
        }
        None
    }

    fn open_in_file_manager(&self, path: &Path) -> Result<(), String> {
        let mut env = self
            .vm
            .attach_current_thread()
            .map_err(|e| format!("JNI attach failed: {e}"))?;
        let jpath = env
            .new_string(path.to_string_lossy().as_ref())
            .map_err(|e| format!("JNI string failed: {e}"))?;
        let res = env.call_method(
            self.callback.as_obj(),
            "onRevealInFileManager",
            "(Ljava/lang/String;)Ljava/lang/String;",
            &[JValue::Object(&jpath)],
        );
        if clear_if_exception(&mut env, "onRevealInFileManager") {
            return Err("Failed to open Files app".to_string());
        }
        let obj = res
            .map_err(|e| format!("JNI call failed: {e}"))?
            .l()
            .map_err(|e| format!("JNI return failed: {e}"))?;
        if obj.is_null() {
            Ok(())
        } else {
            let jstr = JString::from(obj);
            let msg: String = env
                .get_string(&jstr)
                .map(|s| s.into())
                .unwrap_or_else(|_| "Could not open location".to_string());
            Err(msg)
        }
    }

    fn sync_modified_file(&self, path: &Path, preserve_timestamp: bool) -> Result<(), String> {
        let mut env = self
            .vm
            .attach_current_thread()
            .map_err(|e| format!("JNI attach failed: {e}"))?;
        let jpath = env
            .new_string(path.to_string_lossy().as_ref())
            .map_err(|e| format!("JNI string failed: {e}"))?;
        let res = env.call_method(
            self.callback.as_obj(),
            "onSyncModifiedFile",
            "(Ljava/lang/String;Z)Ljava/lang/String;",
            &[
                JValue::Object(&jpath),
                JValue::Bool(u8::from(preserve_timestamp)),
            ],
        );
        if clear_if_exception(&mut env, "onSyncModifiedFile") {
            return Err("Failed to write changes back to the original document".to_string());
        }
        let obj = res
            .map_err(|e| format!("JNI call failed: {e}"))?
            .l()
            .map_err(|e| format!("JNI return failed: {e}"))?;
        if obj.is_null() {
            Ok(())
        } else {
            let jstr = JString::from(obj);
            let msg: String = env
                .get_string(&jstr)
                .map(|s| s.into())
                .unwrap_or_else(|_| "Failed to write changes back to file".to_string());
            Err(msg)
        }
    }

    fn display_path(&self, path: &Path) -> Option<String> {
        if let Ok(map) = self.display_paths.read() {
            if let Some(s) = map.get(path) {
                return Some(s.clone());
            }
            if let Ok(canon) = std::fs::canonicalize(path) {
                if let Some(s) = map.get(&canon) {
                    return Some(s.clone());
                }
            }
        }
        path.strip_prefix(&self.staged_root)
            .ok()
            .map(|rel| rel.to_string_lossy().into_owned())
    }

    fn display_dir(&self, dir: &Path) -> Option<String> {
        if let Ok(dirs) = self.display_dirs.read() {
            if let Some(s) = dirs.get(dir) {
                return Some(s.clone());
            }
            if let Ok(canon) = std::fs::canonicalize(dir) {
                if let Some(s) = dirs.get(&canon) {
                    return Some(s.clone());
                }
            }
        }
        dir.strip_prefix(&self.staged_root)
            .ok()
            .map(|rel| rel.to_string_lossy().into_owned())
    }

    fn on_files_removed(&self, paths: &[PathBuf]) {
        if paths.is_empty() {
            return;
        }
        if let Ok(mut map) = self.display_paths.write() {
            for p in paths {
                map.remove(p);
                if let Ok(canon) = std::fs::canonicalize(p) {
                    map.remove(&canon);
                }
            }
        }
        if let Ok(mut env) = self.vm.attach_current_thread() {
            let Ok(string_class) = env.find_class("java/lang/String") else {
                return;
            };
            let Ok(array) = env.new_object_array(paths.len() as i32, string_class, JObject::null())
            else {
                return;
            };
            for (i, p) in paths.iter().enumerate() {
                if let Ok(js) = env.new_string(p.to_string_lossy().as_ref()) {
                    let _ = env.set_object_array_element(&array, i as i32, js);
                }
            }
            let _ = env.call_method(
                self.callback.as_obj(),
                "onFilesRemoved",
                "([Ljava/lang/String;)V",
                &[JValue::Object(&array)],
            );
            clear_if_exception(&mut env, "onFilesRemoved");
        }
    }
}

fn clear_if_exception(env: &mut jni::JNIEnv<'_>, method: &str) -> bool {
    if env.exception_check().unwrap_or(false) {
        log::error!("Java exception thrown in Mp3rguiBridge.{method}");
        let _ = env.exception_describe();
        let _ = env.exception_clear();
        true
    } else {
        false
    }
}
