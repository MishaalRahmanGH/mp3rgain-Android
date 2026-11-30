//! Translation between Android input constants (KeyEvent, MotionEvent meta
//! state, PointerIcon) and egui types.

use egui::{CursorIcon, Key, Modifiers};

// Android KeyEvent.META_* bitmasks
const META_SHIFT_ON: i32 = 0x00000001;
const META_ALT_ON: i32 = 0x00000002;
const META_CTRL_ON: i32 = 0x00001000;

/// Convert Android `KeyEvent.getMetaState()` / `MotionEvent.getMetaState()`
/// into [`egui::Modifiers`]. On Android desktop (Googlebook), Ctrl is the
/// standard command modifier (`Ctrl+O`, `Ctrl+A`, `Ctrl+C`, `Ctrl+V`,
/// `Ctrl+Click`).
pub fn modifiers_from_meta_state(meta_state: i32) -> Modifiers {
    let shift = (meta_state & META_SHIFT_ON) != 0;
    let alt = (meta_state & META_ALT_ON) != 0;
    let ctrl = (meta_state & META_CTRL_ON) != 0;
    Modifiers {
        alt,
        ctrl,
        shift,
        mac_cmd: false,
        command: ctrl,
    }
}

/// Convert an Android `KeyEvent.KEYCODE_*` constant into an [`egui::Key`].
pub fn key_from_android_keycode(keycode: i32) -> Option<Key> {
    Some(match keycode {
        // Digits 0..=9 (KEYCODE_0 = 7 .. KEYCODE_9 = 16)
        7 => Key::Num0,
        8 => Key::Num1,
        9 => Key::Num2,
        10 => Key::Num3,
        11 => Key::Num4,
        12 => Key::Num5,
        13 => Key::Num6,
        14 => Key::Num7,
        15 => Key::Num8,
        16 => Key::Num9,

        // D-pad / Arrow keys
        19 => Key::ArrowUp,
        20 => Key::ArrowDown,
        21 => Key::ArrowLeft,
        22 => Key::ArrowRight,

        // Letters A..=Z (KEYCODE_A = 29 .. KEYCODE_Z = 54)
        29 => Key::A,
        30 => Key::B,
        31 => Key::C,
        32 => Key::D,
        33 => Key::E,
        34 => Key::F,
        35 => Key::G,
        36 => Key::H,
        37 => Key::I,
        38 => Key::J,
        39 => Key::K,
        40 => Key::L,
        41 => Key::M,
        42 => Key::N,
        43 => Key::O,
        44 => Key::P,
        45 => Key::Q,
        46 => Key::R,
        47 => Key::S,
        48 => Key::T,
        49 => Key::U,
        50 => Key::V,
        51 => Key::W,
        52 => Key::X,
        53 => Key::Y,
        54 => Key::Z,

        // Punctuation & editing
        55 => Key::Comma,        // KEYCODE_COMMA
        56 => Key::Period,       // KEYCODE_PERIOD
        61 => Key::Tab,          // KEYCODE_TAB
        62 => Key::Space,        // KEYCODE_SPACE
        66 => Key::Enter,        // KEYCODE_ENTER
        67 => Key::Backspace,    // KEYCODE_DEL (Backspace on Android)
        68 => Key::Backtick,     // KEYCODE_GRAVE
        69 => Key::Minus,        // KEYCODE_MINUS
        70 => Key::Equals,       // KEYCODE_EQUALS
        71 => Key::OpenBracket,  // KEYCODE_LEFT_BRACKET
        72 => Key::CloseBracket, // KEYCODE_RIGHT_BRACKET
        73 => Key::Backslash,    // KEYCODE_BACKSLASH
        74 => Key::Semicolon,    // KEYCODE_SEMICOLON
        75 => Key::Quote,        // KEYCODE_APOSTROPHE
        76 => Key::Slash,        // KEYCODE_SLASH
        81 => Key::Plus,         // KEYCODE_PLUS

        // Navigation & desktop keys
        92 => Key::PageUp,   // KEYCODE_PAGE_UP
        93 => Key::PageDown, // KEYCODE_PAGE_DOWN
        111 => Key::Escape,  // KEYCODE_ESCAPE
        112 => Key::Delete,  // KEYCODE_FORWARD_DEL
        122 => Key::Home,    // KEYCODE_MOVE_HOME
        123 => Key::End,     // KEYCODE_MOVE_END
        124 => Key::Insert,  // KEYCODE_INSERT

        // Function keys F1..=F12 (KEYCODE_F1 = 131 .. KEYCODE_F12 = 142)
        131 => Key::F1,
        132 => Key::F2,
        133 => Key::F3,
        134 => Key::F4,
        135 => Key::F5,
        136 => Key::F6,
        137 => Key::F7,
        138 => Key::F8,
        139 => Key::F9,
        140 => Key::F10,
        141 => Key::F11,
        142 => Key::F12,

        // Numpad
        144 => Key::Num0,
        145 => Key::Num1,
        146 => Key::Num2,
        147 => Key::Num3,
        148 => Key::Num4,
        149 => Key::Num5,
        150 => Key::Num6,
        151 => Key::Num7,
        152 => Key::Num8,
        153 => Key::Num9,
        154 => Key::Slash,
        156 => Key::Minus,
        157 => Key::Plus,
        158 => Key::Period,
        159 => Key::Comma,
        160 => Key::Enter, // KEYCODE_NUMPAD_ENTER
        161 => Key::Equals,

        // Hardware clipboard keys
        277 => Key::Cut,   // KEYCODE_CUT
        278 => Key::Copy,  // KEYCODE_COPY
        279 => Key::Paste, // KEYCODE_PASTE

        _ => return None,
    })
}

/// Filter printable Unicode scalars for `egui::Event::Text` (excludes ASCII
/// control characters and C1 / private-use control codes).
pub fn is_printable_char(chr: char) -> bool {
    let is_in_private_use_area = ('\u{e000}'..='\u{f8ff}').contains(&chr)
        || ('\u{f0000}'..='\u{ffffd}').contains(&chr)
        || ('\u{100000}'..='\u{10fffd}').contains(&chr);
    !chr.is_control() && !is_in_private_use_area
}

/// Map [`egui::CursorIcon`] to `android.view.PointerIcon.TYPE_*` constants
/// (API 24+).
pub fn pointer_icon_type(icon: CursorIcon) -> i32 {
    match icon {
        CursorIcon::Default => 1000,                         // TYPE_ARROW
        CursorIcon::None => 0,                               // TYPE_NULL
        CursorIcon::ContextMenu => 1001,                     // TYPE_CONTEXT_MENU
        CursorIcon::Help => 1003,                            // TYPE_HELP
        CursorIcon::PointingHand => 1002,                    // TYPE_HAND
        CursorIcon::Progress | CursorIcon::Wait => 1004,     // TYPE_WAIT
        CursorIcon::Cell => 1006,                            // TYPE_CELL
        CursorIcon::Crosshair => 1007,                       // TYPE_CROSSHAIR
        CursorIcon::Text => 1008,                            // TYPE_TEXT
        CursorIcon::VerticalText => 1009,                    // TYPE_VERTICAL_TEXT
        CursorIcon::Alias => 1010,                           // TYPE_ALIAS
        CursorIcon::Copy => 1011,                            // TYPE_COPY
        CursorIcon::Move | CursorIcon::AllScroll => 1013,    // TYPE_ALL_SCROLL
        CursorIcon::NoDrop | CursorIcon::NotAllowed => 1012, // TYPE_NO_DROP
        CursorIcon::Grab => 1020,                            // TYPE_GRAB
        CursorIcon::Grabbing => 1021,                        // TYPE_GRABBING
        CursorIcon::ResizeHorizontal
        | CursorIcon::ResizeEast
        | CursorIcon::ResizeWest
        | CursorIcon::ResizeColumn => 1014, // TYPE_HORIZONTAL_DOUBLE_ARROW
        CursorIcon::ResizeVertical
        | CursorIcon::ResizeNorth
        | CursorIcon::ResizeSouth
        | CursorIcon::ResizeRow => 1015, // TYPE_VERTICAL_DOUBLE_ARROW
        CursorIcon::ResizeNeSw | CursorIcon::ResizeNorthEast | CursorIcon::ResizeSouthWest => 1016, // TYPE_TOP_RIGHT_DIAGONAL_DOUBLE_ARROW
        CursorIcon::ResizeNwSe | CursorIcon::ResizeNorthWest | CursorIcon::ResizeSouthEast => 1017, // TYPE_TOP_LEFT_DIAGONAL_DOUBLE_ARROW
        CursorIcon::ZoomIn => 1018,  // TYPE_ZOOM_IN
        CursorIcon::ZoomOut => 1019, // TYPE_ZOOM_OUT
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn meta_state_maps_ctrl_as_command_on_android_desktop() {
        let m = modifiers_from_meta_state(META_CTRL_ON | META_SHIFT_ON);
        assert!(m.ctrl);
        assert!(m.command);
        assert!(m.shift);
        assert!(!m.alt);
        assert!(!m.mac_cmd);

        let alt = modifiers_from_meta_state(META_ALT_ON);
        assert!(alt.alt);
        assert!(!alt.ctrl);
        assert!(!alt.command);
    }

    #[test]
    fn desktop_shortcuts_and_editing_keys_map_correctly() {
        assert_eq!(key_from_android_keycode(29), Some(Key::A));
        assert_eq!(key_from_android_keycode(43), Some(Key::O));
        assert_eq!(key_from_android_keycode(67), Some(Key::Backspace));
        assert_eq!(key_from_android_keycode(112), Some(Key::Delete));
        assert_eq!(key_from_android_keycode(111), Some(Key::Escape));
        assert_eq!(key_from_android_keycode(66), Some(Key::Enter));
        assert_eq!(key_from_android_keycode(160), Some(Key::Enter));
        assert_eq!(key_from_android_keycode(61), Some(Key::Tab));
        assert_eq!(key_from_android_keycode(131), Some(Key::F1));
        assert_eq!(key_from_android_keycode(142), Some(Key::F12));
    }

    #[test]
    fn printable_char_filters_controls_and_private_use() {
        assert!(is_printable_char('a'));
        assert!(is_printable_char('9'));
        assert!(is_printable_char('あ'));
        assert!(!is_printable_char('\n'));
        assert!(!is_printable_char('\x08'));
        assert!(!is_printable_char('\u{f728}'));
    }

    #[test]
    fn pointer_icons_match_android_system_constants() {
        assert_eq!(pointer_icon_type(CursorIcon::Default), 1000);
        assert_eq!(pointer_icon_type(CursorIcon::PointingHand), 1002);
        assert_eq!(pointer_icon_type(CursorIcon::Text), 1008);
        assert_eq!(pointer_icon_type(CursorIcon::ResizeHorizontal), 1014);
        assert_eq!(pointer_icon_type(CursorIcon::ResizeColumn), 1014);
        assert_eq!(pointer_icon_type(CursorIcon::NoDrop), 1012);
    }
}
