//! Game config scanner: finds `Action = Key` pairs in config files inside a
//! folder the user selected. Everything found is only a *suggestion*; it never
//! becomes an active binding until the user confirms it.
//!
//! Supported: INI / CFG / CONF / TXT (`name = value`, `name: value`,
//! `name "value"`) and JSON (string leaves). Not supported yet: XML and game
//! specific binary formats.

use std::collections::HashSet;
use std::path::{Path, PathBuf};
use ug_core::keys::normalize_key;
use ug_core::model::*;

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Suggestion {
    /// Sanitised UPPER_SNAKE action id taken from the config's own name.
    pub action: String,
    /// Original name as written in the file.
    pub raw_name: String,
    /// Canonical key name.
    pub key: String,
    pub file: String,
}

const MAX_FILES: usize = 200;
const MAX_BYTES: u64 = 1024 * 1024;
const MAX_DEPTH: usize = 3;
const EXTS: &[&str] = &["ini", "cfg", "conf", "txt", "json"];

fn sanitize_action(name: &str) -> String {
    let mut out = String::new();
    let mut last_us = true;
    for c in name.chars() {
        if c.is_ascii_alphanumeric() {
            out.push(c.to_ascii_uppercase());
            last_us = false;
        } else if !last_us {
            out.push('_');
            last_us = true;
        }
    }
    while out.ends_with('_') {
        out.pop();
    }
    out
}

fn name_hints_binding(name: &str) -> bool {
    let n = name.to_ascii_lowercase();
    n.contains("key") || n.contains("bind")
}

/// Accept `value` as a key for `name`, avoiding false positives such as `volume = 5`.
fn key_from(name: &str, value: &str) -> Option<String> {
    let v = value
        .trim()
        .trim_matches(|c| c == '"' || c == '\'' || c == ',' || c == ';');
    let key = normalize_key(v)?;
    let numeric = key.len() == 1 && key.chars().all(|c| c.is_ascii_digit());
    if numeric && !name_hints_binding(name) {
        return None;
    }
    Some(key)
}

fn split_pair(line: &str) -> Option<(&str, &str)> {
    let line = line.trim();
    if line.is_empty()
        || line.starts_with('#')
        || line.starts_with(';')
        || line.starts_with("//")
        || line.starts_with('[')
    {
        return None;
    }
    if let Some(i) = line.find(['=', ':']) {
        return Some((line[..i].trim(), line[i + 1..].trim()));
    }
    // `bind "space" "jump"` style is intentionally not guessed.
    None
}

fn parse_text(text: &str, file: &str, out: &mut Vec<Suggestion>) {
    for line in text.lines() {
        let Some((name, value)) = split_pair(line) else {
            continue;
        };
        let name = name.trim_matches(|c| c == '"' || c == '\'');
        let action = sanitize_action(name);
        if action.is_empty() || action.len() > 48 {
            continue;
        }
        if let Some(key) = key_from(name, value) {
            out.push(Suggestion {
                action,
                raw_name: name.to_string(),
                key,
                file: file.to_string(),
            });
        }
    }
}

fn walk_json(
    v: &serde_json::Value,
    name: &str,
    file: &str,
    out: &mut Vec<Suggestion>,
    depth: usize,
) {
    if depth > 12 {
        return;
    }
    match v {
        serde_json::Value::Object(m) => {
            for (k, child) in m {
                walk_json(child, k, file, out, depth + 1);
            }
        }
        serde_json::Value::Array(a) => {
            for child in a {
                walk_json(child, name, file, out, depth + 1);
            }
        }
        serde_json::Value::String(s) => {
            let action = sanitize_action(name);
            if action.is_empty() || action.len() > 48 {
                return;
            }
            if let Some(key) = key_from(name, s) {
                out.push(Suggestion {
                    action,
                    raw_name: name.to_string(),
                    key,
                    file: file.to_string(),
                });
            }
        }
        _ => {}
    }
}

/// Parse one file's text. `file` is only used as a label.
pub fn parse_config(text: &str, file: &str) -> Vec<Suggestion> {
    let mut out = vec![];
    if file.to_ascii_lowercase().ends_with(".json") {
        if let Ok(v) = serde_json::from_str::<serde_json::Value>(text) {
            walk_json(&v, "", file, &mut out, 0);
        }
    } else {
        parse_text(text, file, &mut out);
    }
    out
}

#[derive(Debug, Default)]
pub struct ScanReport {
    pub suggestions: Vec<Suggestion>,
    pub files_read: usize,
    pub files_skipped: Vec<String>,
}

/// Scan only inside `root` (never follows links out of it, never reads
/// outside it). Limits: 200 files, 1 MiB per file, depth 3.
pub fn scan_folder(root: &Path) -> std::io::Result<ScanReport> {
    let mut report = ScanReport::default();
    let root = root.canonicalize()?;
    let mut stack: Vec<(PathBuf, usize)> = vec![(root.clone(), 0)];
    while let Some((dir, depth)) = stack.pop() {
        for entry in std::fs::read_dir(&dir)? {
            let Ok(entry) = entry else { continue };
            let Ok(path) = entry.path().canonicalize() else {
                continue;
            };
            if !path.starts_with(&root) {
                continue; // symlink escaping the chosen folder
            }
            let Ok(meta) = std::fs::metadata(&path) else {
                continue;
            };
            if meta.is_dir() {
                if depth < MAX_DEPTH {
                    stack.push((path, depth + 1));
                }
                continue;
            }
            let ext_ok = path
                .extension()
                .and_then(|e| e.to_str())
                .map(|e| EXTS.contains(&e.to_ascii_lowercase().as_str()))
                .unwrap_or(false);
            if !ext_ok {
                continue;
            }
            let label = path
                .strip_prefix(&root)
                .unwrap_or(&path)
                .display()
                .to_string();
            if report.files_read >= MAX_FILES || meta.len() > MAX_BYTES {
                report.files_skipped.push(label);
                continue;
            }
            match std::fs::read_to_string(&path) {
                Ok(text) => {
                    report.files_read += 1;
                    report.suggestions.extend(parse_config(&text, &label));
                }
                Err(_) => report.files_skipped.push(label), // binary / unreadable
            }
        }
    }
    report
        .suggestions
        .sort_by(|a, b| (&a.file, &a.action).cmp(&(&b.file, &b.action)));
    Ok(report)
}

/// Build a draft profile from suggestions. All bindings are `Suggested`
/// (never `Verified`) until the user confirms them in the app.
pub fn suggestions_to_profile(profile_id: &str, game_name: &str, s: &[Suggestion]) -> Profile {
    let mut p = Profile::new(profile_id, game_name);
    p.detection_source = DetectionSource::ConfigParser;
    let mut seen = HashSet::new();
    for sug in s {
        if !seen.insert(sug.action.clone()) {
            continue; // first occurrence wins
        }
        p.actions.push(Action {
            id: sug.action.clone(),
            display_name: sug.raw_name.clone(),
            control_type: ControlType::Button,
            user_editable: true,
        });
        p.bindings.push(Binding {
            action: sug.action.clone(),
            outputs: vec![Output::Key {
                key: sug.key.clone(),
                modifiers: vec![],
            }],
            mode: PressMode::Hold,
            source: DetectionSource::ConfigParser,
            confidence: Confidence::Suggested,
            repeat_ms: 80,
        });
    }
    p
}

#[cfg(test)]
mod tests {
    use super::*;
    use ug_core::validate_profile;

    fn keys(s: &[Suggestion]) -> Vec<(String, String)> {
        s.iter()
            .map(|x| (x.action.clone(), x.key.clone()))
            .collect()
    }

    #[test]
    fn parses_ini_like() {
        let t = "# controls\n[Input]\nJump = Space\nSprint=LeftShift\nInteract: E\nvolume = 5\nfullscreen = true\nreload_key = 1\n";
        let r = parse_config(t, "a.ini");
        assert_eq!(
            keys(&r),
            vec![
                ("JUMP".into(), "SPACE".into()),
                ("SPRINT".into(), "LSHIFT".into()),
                ("INTERACT".into(), "E".into()),
                ("RELOAD_KEY".into(), "1".into()),
            ]
        );
    }

    #[test]
    fn parses_json_nested() {
        let t = r#"{"controls":{"move forward":"W","Fire":"Mouse9","crouch":"Left Ctrl","sensitivity":0.5}}"#;
        let r = parse_config(t, "c.json");
        let mut got = keys(&r);
        got.sort();
        assert_eq!(
            got,
            vec![
                ("CROUCH".into(), "LCTRL".into()),
                ("MOVE_FORWARD".into(), "W".into())
            ]
        );
    }

    #[test]
    fn never_invents_actions_and_ignores_garbage() {
        assert!(parse_config("\u{0}\u{1}binary", "x.txt").is_empty());
        assert!(parse_config("= Space", "x.txt").is_empty());
        assert!(parse_config("{not json", "x.json").is_empty());
    }

    #[test]
    fn draft_profile_is_suggested_and_valid() {
        let r = parse_config("Jump = Space\nJump = X\nUse = E", "a.ini");
        let p = suggestions_to_profile("scan1", "Scanned", &r);
        assert_eq!(p.bindings.len(), 2, "duplicate action collapsed");
        assert!(p
            .bindings
            .iter()
            .all(|b| b.confidence == Confidence::Suggested));
        assert_eq!(validate_profile(&p), Ok(()));
    }

    #[test]
    fn scan_folder_stays_inside_and_respects_types() {
        let dir = std::env::temp_dir().join(format!("ug-scan-{}", crate::util::random_hex(6)));
        std::fs::create_dir_all(dir.join("sub")).unwrap();
        std::fs::write(dir.join("keys.ini"), "Jump = Space\n").unwrap();
        std::fs::write(dir.join("sub/more.cfg"), "Use = E\n").unwrap();
        std::fs::write(dir.join("image.png"), "Jump = Q\n").unwrap();
        let rep = scan_folder(&dir).unwrap();
        assert_eq!(rep.files_read, 2);
        assert_eq!(rep.suggestions.len(), 2);
        let _ = std::fs::remove_dir_all(dir);
    }
}
