//! Key name <-> Windows virtual-key code table.
//!
//! Profiles store keys as portable names ("SPACE", "LSHIFT", "W"); the Windows
//! backend converts them to VK codes. Keeping the table here (pure data) makes
//! it testable on any OS.

/// (name, windows virtual-key code, is_extended_key)
const TABLE: &[(&str, u16, bool)] = &[
    ("BACKSPACE", 0x08, false),
    ("TAB", 0x09, false),
    ("ENTER", 0x0D, false),
    ("PAUSE", 0x13, false),
    ("CAPSLOCK", 0x14, false),
    ("ESC", 0x1B, false),
    ("SPACE", 0x20, false),
    ("PAGEUP", 0x21, true),
    ("PAGEDOWN", 0x22, true),
    ("END", 0x23, true),
    ("HOME", 0x24, true),
    ("LEFT", 0x25, true),
    ("UP", 0x26, true),
    ("RIGHT", 0x27, true),
    ("DOWN", 0x28, true),
    ("INSERT", 0x2D, true),
    ("DELETE", 0x2E, true),
    ("LSHIFT", 0xA0, false),
    ("RSHIFT", 0xA1, false),
    ("LCTRL", 0xA2, false),
    ("RCTRL", 0xA3, true),
    ("LALT", 0xA4, false),
    ("RALT", 0xA5, true),
    ("LWIN", 0x5B, true),
    ("NUMPAD0", 0x60, false),
    ("NUMPAD1", 0x61, false),
    ("NUMPAD2", 0x62, false),
    ("NUMPAD3", 0x63, false),
    ("NUMPAD4", 0x64, false),
    ("NUMPAD5", 0x65, false),
    ("NUMPAD6", 0x66, false),
    ("NUMPAD7", 0x67, false),
    ("NUMPAD8", 0x68, false),
    ("NUMPAD9", 0x69, false),
    ("VOLUMEMUTE", 0xAD, true),
    ("VOLUMEDOWN", 0xAE, true),
    ("VOLUMEUP", 0xAF, true),
    ("MEDIANEXT", 0xB0, true),
    ("MEDIAPREV", 0xB1, true),
    ("MEDIASTOP", 0xB2, true),
    ("PLAYPAUSE", 0xB3, true),
    ("F1", 0x70, false),
    ("F2", 0x71, false),
    ("F3", 0x72, false),
    ("F4", 0x73, false),
    ("F5", 0x74, false),
    ("F6", 0x75, false),
    ("F7", 0x76, false),
    ("F8", 0x77, false),
    ("F9", 0x78, false),
    ("F10", 0x79, false),
    ("F11", 0x7A, false),
    ("F12", 0x7B, false),
    ("SEMICOLON", 0xBA, false),
    ("EQUALS", 0xBB, false),
    ("COMMA", 0xBC, false),
    ("MINUS", 0xBD, false),
    ("PERIOD", 0xBE, false),
    ("SLASH", 0xBF, false),
    ("GRAVE", 0xC0, false),
    ("LBRACKET", 0xDB, false),
    ("BACKSLASH", 0xDC, false),
    ("RBRACKET", 0xDD, false),
    ("QUOTE", 0xDE, false),
];

/// Normalise user/config text into the canonical key name used in profiles.
/// Returns `None` when the text is not a key we know.
pub fn normalize_key(raw: &str) -> Option<String> {
    let s = raw.trim().to_ascii_uppercase().replace([' ', '_', '-'], "");
    if s.is_empty() {
        return None;
    }
    // Aliases commonly found in game configs.
    let aliased = match s.as_str() {
        "SPACEBAR" => "SPACE",
        "RETURN" => "ENTER",
        "ESCAPE" => "ESC",
        "SHIFT" | "LEFTSHIFT" | "LSHIFTKEY" => "LSHIFT",
        "RIGHTSHIFT" => "RSHIFT",
        "CTRL" | "CONTROL" | "LEFTCTRL" | "LEFTCONTROL" | "LCONTROL" => "LCTRL",
        "RIGHTCTRL" | "RIGHTCONTROL" | "RCONTROL" => "RCTRL",
        "ALT" | "LEFTALT" | "LMENU" => "LALT",
        "RIGHTALT" | "RMENU" => "RALT",
        "PGUP" => "PAGEUP",
        "PGDN" | "PGDOWN" => "PAGEDOWN",
        "DEL" => "DELETE",
        "INS" => "INSERT",
        "LEFTARROW" => "LEFT",
        "RIGHTARROW" => "RIGHT",
        "UPARROW" => "UP",
        "DOWNARROW" => "DOWN",
        "TILDE" | "BACKQUOTE" => "GRAVE",
        "APOSTROPHE" => "QUOTE",
        other => other,
    };
    if is_single_alnum(aliased) {
        return Some(aliased.to_string());
    }
    // "KEYW" / "KEY_W" style, "DIGIT1"
    if let Some(rest) = aliased.strip_prefix("KEY") {
        if is_single_alnum(rest) {
            return Some(rest.to_string());
        }
    }
    if let Some(rest) = aliased.strip_prefix("DIGIT") {
        if is_single_alnum(rest) {
            return Some(rest.to_string());
        }
    }
    if TABLE.iter().any(|(n, _, _)| *n == aliased) {
        return Some(aliased.to_string());
    }
    None
}

fn is_single_alnum(s: &str) -> bool {
    let mut c = s.chars();
    matches!((c.next(), c.next()), (Some(ch), None) if ch.is_ascii_alphanumeric())
}

/// Windows virtual-key code and "extended key" flag for a canonical key name.
pub fn vk_for(name: &str) -> Option<(u16, bool)> {
    let n = name.trim().to_ascii_uppercase();
    if is_single_alnum(&n) {
        // VK codes for '0'-'9' and 'A'-'Z' equal their ASCII codes.
        return Some((n.as_bytes()[0] as u16, false));
    }
    TABLE
        .iter()
        .find(|(k, _, _)| *k == n)
        .map(|(_, vk, ext)| (*vk, *ext))
}

/// True if `name` is a key this build can send.
pub fn is_valid_key(name: &str) -> bool {
    vk_for(name).is_some()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn vk_letters_digits_named() {
        assert_eq!(vk_for("W"), Some((0x57, false)));
        assert_eq!(vk_for("1"), Some((0x31, false)));
        assert_eq!(vk_for("space"), Some((0x20, false)));
        assert_eq!(vk_for("LEFT"), Some((0x25, true)));
        assert_eq!(vk_for("NOPE"), None);
    }

    #[test]
    fn normalize_aliases() {
        assert_eq!(normalize_key("Space Bar").as_deref(), Some("SPACE"));
        assert_eq!(normalize_key("SpaceBar").as_deref(), Some("SPACE"));
        assert_eq!(normalize_key("Left Shift").as_deref(), Some("LSHIFT"));
        assert_eq!(normalize_key("KeyE").as_deref(), Some("E"));
        assert_eq!(normalize_key("Key_E").as_deref(), Some("E"));
        assert_eq!(normalize_key("Digit3").as_deref(), Some("3"));
        assert_eq!(normalize_key("Escape").as_deref(), Some("ESC"));
        assert_eq!(normalize_key("garbage!"), None);
        assert_eq!(normalize_key(""), None);
    }
}
