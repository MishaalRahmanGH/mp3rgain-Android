//! OpenGL ES 3.0 symbol loader and texture mirror for EGL context recreation.
//!
//! Android's `GLSurfaceView` manages the EGL display, context, surface, and
//! swap chain. Whenever `onSurfaceCreated` runs, a GLES 3.0 context is current
//! on the calling thread. We resolve core GLES functions via `dlsym` on
//! `libGLESv3.so` (falling back to `libGLESv2.so` and `eglGetProcAddress`) so
//! both hardware drivers and ANGLE/emulator stacks work reliably on ARM64 and
//! x86-64.
//!
//! Because Android may destroy and recreate the EGL context (e.g. when moving
//! the window across displays or resuming after memory pressure),
//! [`TextureMirror`] keeps a CPU-side copy of egui's live textures (principally
//! the font atlas) and replays them into any newly created [`egui_glow::Painter`].

use egui::epaint::{ImageData, ImageDelta, TextureId};
use egui::{ColorImage, TextureOptions, TexturesDelta};
use std::collections::HashMap;
use std::ffi::{c_char, c_void, CStr};
use std::sync::{Arc, OnceLock};

type EglGetProcAddressFn = unsafe extern "C" fn(*const c_char) -> *const c_void;

struct GlLibs {
    gles: *mut c_void,
    egl_get_proc: Option<EglGetProcAddressFn>,
}

// SAFETY: dlopen handles and the eglGetProcAddress function pointer are
// process-global and thread-safe to query with dlsym / call from GL threads.
unsafe impl Send for GlLibs {}
unsafe impl Sync for GlLibs {}

static GL_LIBS: OnceLock<GlLibs> = OnceLock::new();

fn gl_libs() -> &'static GlLibs {
    GL_LIBS.get_or_init(|| unsafe {
        let gles = {
            let h = libc::dlopen(c"libGLESv3.so".as_ptr(), libc::RTLD_NOW | libc::RTLD_LOCAL);
            if !h.is_null() {
                h
            } else {
                libc::dlopen(c"libGLESv2.so".as_ptr(), libc::RTLD_NOW | libc::RTLD_LOCAL)
            }
        };
        let egl = libc::dlopen(c"libEGL.so".as_ptr(), libc::RTLD_NOW | libc::RTLD_LOCAL);
        let egl_get_proc = if !egl.is_null() {
            let sym = libc::dlsym(egl, c"eglGetProcAddress".as_ptr());
            if !sym.is_null() {
                Some(std::mem::transmute::<*mut c_void, EglGetProcAddressFn>(sym))
            } else {
                None
            }
        } else {
            None
        };
        GlLibs { gles, egl_get_proc }
    })
}

/// Create a [`glow::Context`] bound to the current Android EGL/GLES context.
pub fn create_glow_context() -> Arc<glow::Context> {
    let libs = gl_libs();
    let gl = unsafe {
        glow::Context::from_loader_function_cstr(|name: &CStr| {
            if !libs.gles.is_null() {
                let sym = libc::dlsym(libs.gles, name.as_ptr());
                if !sym.is_null() {
                    return sym as *const c_void;
                }
            }
            if let Some(get_proc) = libs.egl_get_proc {
                let sym = get_proc(name.as_ptr());
                if !sym.is_null() {
                    return sym;
                }
            }
            std::ptr::null()
        })
    };
    Arc::new(gl)
}

/// Mirrors `egui`'s texture delta stream so a recreated GL context gets every
/// active texture (especially the font atlas) uploaded immediately.
#[derive(Default)]
pub struct TextureMirror {
    textures: HashMap<TextureId, (ColorImage, TextureOptions)>,
}

impl TextureMirror {
    pub fn apply_delta(&mut self, delta: &TexturesDelta) {
        for (id, image_delta) in &delta.set {
            let incoming = image_data_to_color_image(&image_delta.image);
            if let Some(pos) = image_delta.pos {
                if let Some((existing, options)) = self.textures.get_mut(id) {
                    *options = image_delta.options;
                    let [dst_w, dst_h] = existing.size;
                    let [src_w, src_h] = incoming.size;
                    for y in 0..src_h {
                        let dy = pos[1] + y;
                        if dy >= dst_h {
                            break;
                        }
                        for x in 0..src_w {
                            let dx = pos[0] + x;
                            if dx >= dst_w {
                                break;
                            }
                            existing.pixels[dy * dst_w + dx] = incoming.pixels[y * src_w + x];
                        }
                    }
                } else {
                    self.textures.insert(*id, (incoming, image_delta.options));
                }
            } else {
                self.textures.insert(*id, (incoming, image_delta.options));
            }
        }
        for id in &delta.free {
            self.textures.remove(id);
        }
    }

    pub fn replay_into(&self, painter: &mut egui_glow::Painter) {
        for (id, (image, options)) in &self.textures {
            let delta = ImageDelta::full(ImageData::Color(Arc::new(image.clone())), *options);
            painter.set_texture(*id, &delta);
        }
    }
}

fn image_data_to_color_image(data: &ImageData) -> ColorImage {
    match data {
        ImageData::Color(c) => (**c).clone(),
        ImageData::Font(f) => ColorImage {
            size: f.size,
            pixels: f.srgba_pixels(None).collect(),
        },
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use egui::Color32;

    #[test]
    fn texture_mirror_applies_full_partial_and_free_deltas() {
        let mut mirror = TextureMirror::default();
        let id = TextureId::Managed(0);

        let base = ColorImage::new([4, 4], Color32::BLACK);
        let full_delta = TexturesDelta {
            set: vec![(
                id,
                ImageDelta::full(ImageData::Color(Arc::new(base)), TextureOptions::LINEAR),
            )],
            free: vec![],
        };
        mirror.apply_delta(&full_delta);
        assert_eq!(mirror.textures.len(), 1);
        assert_eq!(mirror.textures[&id].0.pixels[5], Color32::BLACK);

        let patch = ColorImage::new([2, 2], Color32::WHITE);
        let partial_delta = TexturesDelta {
            set: vec![(
                id,
                ImageDelta::partial(
                    [1, 1],
                    ImageData::Color(Arc::new(patch)),
                    TextureOptions::LINEAR,
                ),
            )],
            free: vec![],
        };
        mirror.apply_delta(&partial_delta);
        assert_eq!(mirror.textures[&id].0.pixels[0], Color32::BLACK);
        assert_eq!(mirror.textures[&id].0.pixels[1 * 4 + 1], Color32::WHITE);
        assert_eq!(mirror.textures[&id].0.pixels[2 * 4 + 2], Color32::WHITE);

        let free_delta = TexturesDelta {
            set: vec![],
            free: vec![id],
        };
        mirror.apply_delta(&free_delta);
        assert!(mirror.textures.is_empty());
    }
}
