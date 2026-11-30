//! Per-ViewModel JNI bridge implementing [`mp3rgui::platform::PlatformBridge`].
//!
//! Kotlin owns SAF intents (`ACTION_OPEN_DOCUMENT`, `ACTION_OPEN_DOCUMENT_TREE`),
//! drag-and-drop permission tokens, `FileProvider` sharing, and `ContentResolver`
//! write-back. Rust caches the staged-path -> display-path map in memory and
//! notifies Kotlin via `onEngineDirty` whenever worker threads emit progress.

use jni::objects::{GlobalRef, JObject, JString, JValue};
use jni::JavaVM;
use mp3rgui::platform::PlatformBridge;
use std::collections::HashMap;
use std::path::{Path, PathBuf};
use std::sync::{Mutex, RwLock};

pub struct AndroidBridge {
    vm: JavaVM,
    callback: Mutex<Option<GlobalRef>>,
    staged_root: PathBuf,
    display_paths: RwLock<HashMap<PathBuf, String>>,
    display_dirs: RwLock<HashMap<PathBuf, String>>,
}

impl AndroidBridge {
    pub fn new(vm: JavaVM, callback: GlobalRef, staged_root: PathBuf) -> Self {
        Self {
            vm,
            callback: Mutex::new(Some(callback)),
            staged_root,
            display_paths: RwLock::new(HashMap::new()),
            display_dirs: RwLock::new(HashMap::new()),
        }
    }

    /// Release the GlobalRef to the Kotlin callback so it can be garbage-collected
    /// immediately on teardown without leaking across threads.
    pub fn clear_callback(&self) {
        if let Ok(mut guard) = self.callback.lock() {
            let _ = guard.take();
        }
    }

    fn clone_callback(&self) -> Option<GlobalRef> {
        self.callback
            .lock()
            .ok()
            .and_then(|guard| guard.as_ref().cloned())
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

    pub fn notify_dirty(&self) {
        let Some(cb) = self.clone_callback() else {
            return;
        };
        let Ok(mut env) = self.vm.attach_current_thread() else {
            return;
        };
        let _ = env.with_local_frame(8, |env| {
            let _ = env.call_method(cb.as_obj(), "onEngineDirty", "()V", &[]);
            clear_if_exception(env, "onEngineDirty");
            Ok::<_, jni::errors::Error>(())
        });
    }
}

impl PlatformBridge for AndroidBridge {
    fn open_in_file_manager(&self, path: &Path) -> Result<(), String> {
        let cb = self
            .clone_callback()
            .ok_or_else(|| "Engine is shutting down".to_string())?;
        let mut env = self
            .vm
            .attach_current_thread()
            .map_err(|e| format!("JNI attach failed: {e}"))?;
        env.with_local_frame(16, |env| -> Result<Result<(), String>, jni::errors::Error> {
            let Ok(jpath) = env.new_string(path.to_string_lossy().as_ref()) else {
                clear_if_exception(env, "open_in_file_manager.new_string");
                return Ok(Err("JNI string allocation failed".to_string()));
            };
            let res = env.call_method(
                cb.as_obj(),
                "onRevealInFileManager",
                "(Ljava/lang/String;)Ljava/lang/String;",
                &[JValue::Object(&jpath)],
            );
            if clear_if_exception(env, "onRevealInFileManager") {
                return Ok(Err("Failed to open Files app".to_string()));
            }
            let Ok(val) = res else {
                return Ok(Err("JNI call failed".to_string()));
            };
            let Ok(obj) = val.l() else {
                return Ok(Err("JNI return conversion failed".to_string()));
            };
            if obj.is_null() {
                Ok(Ok(()))
            } else {
                let jstr = JString::from(obj);
                let msg: String = env
                    .get_string(&jstr)
                    .map(|s| s.into())
                    .unwrap_or_else(|_| "Could not open location".to_string());
                clear_if_exception(env, "onRevealInFileManager.get_string");
                Ok(Err(msg))
            }
        })
        .map_err(|e| format!("JNI local frame failed: {e}"))?
    }

    fn sync_modified_file(&self, path: &Path, preserve_timestamp: bool) -> Result<(), String> {
        let cb = self
            .clone_callback()
            .ok_or_else(|| "Engine is shutting down".to_string())?;
        let mut env = self
            .vm
            .attach_current_thread()
            .map_err(|e| format!("JNI attach failed: {e}"))?;
        env.with_local_frame(16, |env| -> Result<Result<(), String>, jni::errors::Error> {
            let Ok(jpath) = env.new_string(path.to_string_lossy().as_ref()) else {
                clear_if_exception(env, "sync_modified_file.new_string");
                return Ok(Err("JNI string allocation failed".to_string()));
            };
            let res = env.call_method(
                cb.as_obj(),
                "onSyncModifiedFile",
                "(Ljava/lang/String;Z)Ljava/lang/String;",
                &[
                    JValue::Object(&jpath),
                    JValue::Bool(u8::from(preserve_timestamp)),
                ],
            );
            if clear_if_exception(env, "onSyncModifiedFile") {
                return Ok(Err(
                    "Failed to write changes back to the original document".to_string(),
                ));
            }
            let Ok(val) = res else {
                return Ok(Err("JNI call failed".to_string()));
            };
            let Ok(obj) = val.l() else {
                return Ok(Err("JNI return conversion failed".to_string()));
            };
            if obj.is_null() {
                Ok(Ok(()))
            } else {
                let jstr = JString::from(obj);
                let msg: String = env
                    .get_string(&jstr)
                    .map(|s| s.into())
                    .unwrap_or_else(|_| "Failed to write changes back to file".to_string());
                clear_if_exception(env, "onSyncModifiedFile.get_string");
                Ok(Err(msg))
            }
        })
        .map_err(|e| format!("JNI local frame failed: {e}"))?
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
        let Some(cb) = self.clone_callback() else {
            return;
        };
        let Ok(mut env) = self.vm.attach_current_thread() else {
            return;
        };
        let _ = env.with_local_frame(32, |env| {
            let Ok(string_class) = env.find_class("java/lang/String") else {
                clear_if_exception(env, "onFilesRemoved.find_class");
                return Ok::<_, jni::errors::Error>(());
            };
            let Ok(array) = env.new_object_array(paths.len() as i32, string_class, JObject::null())
            else {
                clear_if_exception(env, "onFilesRemoved.new_object_array");
                return Ok(());
            };
            for (i, p) in paths.iter().enumerate() {
                if let Ok(js) = env.new_string(p.to_string_lossy().as_ref()) {
                    let _ = env.set_object_array_element(&array, i as i32, &js);
                    let _ = env.delete_local_ref(js);
                }
                if clear_if_exception(env, "onFilesRemoved.set_element") {
                    return Ok(());
                }
            }
            let _ = env.call_method(
                cb.as_obj(),
                "onFilesRemoved",
                "([Ljava/lang/String;)V",
                &[JValue::Object(&array)],
            );
            clear_if_exception(env, "onFilesRemoved");
            Ok(())
        });
    }
}

fn clear_if_exception(env: &mut jni::JNIEnv<'_>, method: &str) -> bool {
    if env.exception_check().unwrap_or(false) {
        log::error!("Java exception thrown in Mp3rguiCallback.{method}");
        let _ = env.exception_describe();
        let _ = env.exception_clear();
        true
    } else {
        false
    }
}
