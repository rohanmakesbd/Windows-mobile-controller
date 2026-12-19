//! Profile validation and schema migration.

use crate::keys::is_valid_key;
use crate::model::*;
use std::collections::HashSet;

#[derive(Debug, thiserror::Error, PartialEq, Eq)]
pub enum ValidationError {
    #[error("profile_id is empty")]
    EmptyId,
    #[error("game_name is empty")]
    EmptyName,
    #[error("duplicate action id: {0}")]
    DuplicateAction(String),
    #[error("binding refers to unknown action: {0}")]
    UnknownAction(String),
    #[error("invalid key name '{key}' in binding for {action}")]
    InvalidKey { action: String, key: String },
    #[error("value out of range: {0}")]
    OutOfRange(&'static str),
    #[error("schema version {0} is newer than this build supports")]
    SchemaTooNew(u32),
    #[error("action id '{0}' must be UPPER_SNAKE_CASE")]
    BadActionId(String),
    #[error("gamepad output used while input_mode is keyboard_mouse (action {0})")]
    ModeMismatch(String),
}

fn valid_action_id(id: &str) -> bool {
    !id.is_empty()
        && id
            .chars()
            .all(|c| c.is_ascii_uppercase() || c.is_ascii_digit() || c == '_')
}

pub fn validate_profile(p: &Profile) -> Result<(), ValidationError> {
    if p.schema_version > PROFILE_SCHEMA_VERSION {
        return Err(ValidationError::SchemaTooNew(p.schema_version));
    }
    if p.profile_id.trim().is_empty() {
        return Err(ValidationError::EmptyId);
    }
    if p.game_name.trim().is_empty() {
        return Err(ValidationError::EmptyName);
    }
    if !(0.0..=1.0).contains(&p.deadzone) {
        return Err(ValidationError::OutOfRange("deadzone"));
    }
    if !(0.01..=20.0).contains(&p.sensitivity) {
        return Err(ValidationError::OutOfRange("sensitivity"));
    }
    let mut seen = HashSet::new();
    for a in &p.actions {
        if !valid_action_id(&a.id) {
            return Err(ValidationError::BadActionId(a.id.clone()));
        }
        if !seen.insert(a.id.as_str()) {
            return Err(ValidationError::DuplicateAction(a.id.clone()));
        }
    }
    for b in &p.bindings {
        if !seen.contains(b.action.as_str()) {
            return Err(ValidationError::UnknownAction(b.action.clone()));
        }
        if b.repeat_ms < 10 || b.repeat_ms > 5000 {
            return Err(ValidationError::OutOfRange("repeat_ms"));
        }
        for o in &b.outputs {
            let bad = |k: &str| ValidationError::InvalidKey {
                action: b.action.clone(),
                key: k.to_string(),
            };
            match o {
                Output::Key { key, modifiers } => {
                    if !is_valid_key(key) {
                        return Err(bad(key));
                    }
                    for m in modifiers {
                        if !is_valid_key(m) {
                            return Err(bad(m));
                        }
                    }
                }
                Output::StickKeys {
                    up,
                    down,
                    left,
                    right,
                    threshold,
                } => {
                    for k in [up, down, left, right] {
                        if !is_valid_key(k) {
                            return Err(bad(k));
                        }
                    }
                    if !(0.05..=0.95).contains(threshold) {
                        return Err(ValidationError::OutOfRange("threshold"));
                    }
                }
                Output::MouseMove { sensitivity } => {
                    if !(0.01..=20.0).contains(sensitivity) {
                        return Err(ValidationError::OutOfRange("mouse sensitivity"));
                    }
                }
                Output::PadButton { .. } | Output::PadStick { .. } => {
                    if p.input_mode == InputMode::KeyboardMouse {
                        return Err(ValidationError::ModeMismatch(b.action.clone()));
                    }
                }
                Output::Mouse { .. } => {}
            }
        }
    }
    Ok(())
}

/// Upgrade an older profile JSON value to the current schema.
/// Version 1 is the first schema, so this only stamps/validates for now;
/// future versions add `if v < 2 { ... }` steps here.
pub fn migrate_profile_json(mut v: serde_json::Value) -> Result<Profile, String> {
    let ver = v
        .get("schema_version")
        .and_then(|x| x.as_u64())
        .unwrap_or(1) as u32;
    if ver > PROFILE_SCHEMA_VERSION {
        return Err(ValidationError::SchemaTooNew(ver).to_string());
    }
    if let Some(obj) = v.as_object_mut() {
        obj.insert("schema_version".into(), PROFILE_SCHEMA_VERSION.into());
    }
    let p: Profile = serde_json::from_value(v).map_err(|e| e.to_string())?;
    validate_profile(&p).map_err(|e| e.to_string())?;
    Ok(p)
}

#[cfg(test)]
mod tests {
    use super::*;

    fn base() -> Profile {
        let mut p = Profile::new("g1", "Game 1");
        p.actions.push(Action {
            id: "JUMP".into(),
            display_name: "Jump".into(),
            control_type: ControlType::Button,
            user_editable: true,
        });
        p.bindings.push(Binding {
            action: "JUMP".into(),
            outputs: vec![Output::Key {
                key: "SPACE".into(),
                modifiers: vec![],
            }],
            mode: PressMode::Hold,
            source: DetectionSource::UserConfirmed,
            confidence: Confidence::Verified,
            repeat_ms: 80,
        });
        p
    }

    #[test]
    fn valid_profile_passes() {
        assert_eq!(validate_profile(&base()), Ok(()));
    }

    #[test]
    fn rejects_unknown_action_and_bad_key() {
        let mut p = base();
        p.bindings[0].action = "FLY".into();
        assert_eq!(
            validate_profile(&p),
            Err(ValidationError::UnknownAction("FLY".into()))
        );
        let mut p = base();
        p.bindings[0].outputs = vec![Output::Key {
            key: "BOGUS".into(),
            modifiers: vec![],
        }];
        assert!(matches!(
            validate_profile(&p),
            Err(ValidationError::InvalidKey { .. })
        ));
    }

    #[test]
    fn rejects_duplicates_bad_ids_and_mode_mismatch() {
        let mut p = base();
        p.actions.push(p.actions[0].clone());
        assert!(matches!(
            validate_profile(&p),
            Err(ValidationError::DuplicateAction(_))
        ));
        let mut p = base();
        p.actions[0].id = "jump".into();
        assert!(matches!(
            validate_profile(&p),
            Err(ValidationError::BadActionId(_))
        ));
        let mut p = base();
        p.bindings[0].outputs = vec![Output::PadButton {
            button: GamepadButton::A,
        }];
        assert!(matches!(
            validate_profile(&p),
            Err(ValidationError::ModeMismatch(_))
        ));
        p.input_mode = InputMode::Hybrid;
        assert_eq!(validate_profile(&p), Ok(()));
    }

    #[test]
    fn roundtrip_and_migrate() {
        let p = base();
        let json = serde_json::to_value(&p).unwrap();
        assert_eq!(migrate_profile_json(json).unwrap(), p);
        let mut newer = serde_json::to_value(&p).unwrap();
        newer["schema_version"] = 99.into();
        assert!(migrate_profile_json(newer).is_err());
    }
}
