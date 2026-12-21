//! Guided Key Capture Wizard state machine (spec 5.5, third source).
//!
//! The agent feeds raw key presses (captured only while the wizard is running
//! and only from the dashboard window) into this state machine. Nothing is
//! active until the user confirms.

use crate::keys::normalize_key;
use crate::model::*;

/// Default action list offered by the wizard.
pub const DEFAULT_WIZARD_ACTIONS: &[(&str, &str, ControlType)] = &[
    ("MOVE", "Move (WASD)", ControlType::Stick),
    ("JUMP", "Jump", ControlType::Button),
    ("SPRINT", "Sprint", ControlType::Button),
    ("CROUCH", "Crouch", ControlType::Button),
    ("INTERACT", "Interact", ControlType::Button),
    ("RELOAD", "Reload", ControlType::Button),
    ("INVENTORY", "Inventory", ControlType::Button),
    ("MAP", "Map", ControlType::Button),
    ("PAUSE", "Pause / Menu", ControlType::Button),
];

#[derive(Debug, Clone, PartialEq, Eq)]
pub enum WizardStep {
    /// Waiting for the user to press the key for `action`.
    AwaitKey {
        action: String,
    },
    /// A key arrived; user must confirm or retry.
    Confirm {
        action: String,
        key: String,
    },
    Done,
}

#[derive(Debug, Clone)]
pub struct KeyCaptureWizard {
    profile: Profile,
    queue: Vec<(String, String, ControlType)>,
    idx: usize,
    pending: Option<String>,
}

impl KeyCaptureWizard {
    pub fn new(profile_id: &str, game_name: &str, process_name: Option<&str>) -> Self {
        let mut profile = Profile::new(profile_id, game_name);
        if let Some(p) = process_name {
            profile.process_names.push(p.to_string());
        }
        profile.detection_source = DetectionSource::UserConfirmed;
        let queue = DEFAULT_WIZARD_ACTIONS
            .iter()
            .map(|(i, n, c)| (i.to_string(), n.to_string(), *c))
            .collect();
        KeyCaptureWizard {
            profile,
            queue,
            idx: 0,
            pending: None,
        }
    }

    pub fn step(&self) -> WizardStep {
        match self.queue.get(self.idx) {
            None => WizardStep::Done,
            Some((id, _, _)) => match &self.pending {
                Some(k) => WizardStep::Confirm {
                    action: id.clone(),
                    key: k.clone(),
                },
                None => WizardStep::AwaitKey { action: id.clone() },
            },
        }
    }

    /// `(actions already confirmed or skipped, total actions in the wizard)`,
    /// for a UI progress indicator (e.g. "4 / 9"). Added for the Windows
    /// dashboard's Key Capture Wizard screen; does not change the state
    /// machine itself.
    pub fn progress(&self) -> (usize, usize) {
        (self.idx.min(self.queue.len()), self.queue.len())
    }

    /// Feed a captured key name. Returns false if the key is unrecognised or
    /// the wizard is not waiting for a key.
    pub fn on_key(&mut self, raw: &str) -> bool {
        if self.pending.is_some() || self.idx >= self.queue.len() {
            return false;
        }
        match normalize_key(raw) {
            Some(k) => {
                self.pending = Some(k);
                true
            }
            None => false,
        }
    }

    /// User rejected the captured key; ask again.
    pub fn retry(&mut self) {
        self.pending = None;
    }

    /// Skip this action (game does not have it).
    pub fn skip(&mut self) {
        self.pending = None;
        if self.idx < self.queue.len() {
            self.idx += 1;
        }
    }

    /// User confirmed. Only now is the binding created.
    pub fn confirm(&mut self) {
        let Some(key) = self.pending.take() else {
            return;
        };
        let Some((id, name, ctype)) = self.queue.get(self.idx).cloned() else {
            return;
        };
        self.profile.actions.push(Action {
            id: id.clone(),
            display_name: name,
            control_type: ctype,
            user_editable: true,
        });
        self.profile.bindings.push(Binding {
            action: id,
            outputs: vec![Output::Key {
                key,
                modifiers: vec![],
            }],
            mode: PressMode::Hold,
            source: DetectionSource::UserConfirmed,
            confidence: Confidence::Verified,
            repeat_ms: 80,
        });
        self.idx += 1;
    }

    /// Special handling for the MOVE stick: user confirms WASD (or arrows) in one go.
    pub fn confirm_move_keys(&mut self, up: &str, down: &str, left: &str, right: &str) -> bool {
        let Some((id, name, ctype)) = self.queue.get(self.idx).cloned() else {
            return false;
        };
        if id != "MOVE" {
            return false;
        }
        let (Some(u), Some(d), Some(l), Some(r)) = (
            normalize_key(up),
            normalize_key(down),
            normalize_key(left),
            normalize_key(right),
        ) else {
            return false;
        };
        self.profile.actions.push(Action {
            id: id.clone(),
            display_name: name,
            control_type: ctype,
            user_editable: true,
        });
        self.profile.bindings.push(Binding {
            action: id,
            outputs: vec![Output::StickKeys {
                up: u,
                down: d,
                left: l,
                right: r,
                threshold: 0.4,
            }],
            mode: PressMode::Hold,
            source: DetectionSource::UserConfirmed,
            confidence: Confidence::Verified,
            repeat_ms: 80,
        });
        self.pending = None;
        self.idx += 1;
        true
    }

    pub fn finish(self) -> Profile {
        self.profile
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::validate::validate_profile;

    #[test]
    fn wizard_flow() {
        let mut w = KeyCaptureWizard::new("demo", "Demo", Some("demo.exe"));
        assert_eq!(
            w.step(),
            WizardStep::AwaitKey {
                action: "MOVE".into()
            }
        );
        assert!(w.confirm_move_keys("w", "s", "a", "d"));
        assert_eq!(
            w.step(),
            WizardStep::AwaitKey {
                action: "JUMP".into()
            }
        );
        assert!(!w.on_key("???")); // unknown key rejected
        assert!(w.on_key("space"));
        assert_eq!(
            w.step(),
            WizardStep::Confirm {
                action: "JUMP".into(),
                key: "SPACE".into()
            }
        );
        w.retry();
        assert!(w.on_key("Spacebar"));
        w.confirm();
        // skip the rest
        while w.step() != WizardStep::Done {
            w.skip();
        }
        let p = w.finish();
        assert_eq!(p.bindings.len(), 2);
        assert_eq!(validate_profile(&p), Ok(()));
        assert!(p.matches_process("DEMO.EXE"));
    }

    #[test]
    fn progress_tracks_index_and_total() {
        let mut w = KeyCaptureWizard::new("demo", "Demo", None);
        let total = DEFAULT_WIZARD_ACTIONS.len();
        assert_eq!(w.progress(), (0, total));
        assert!(w.confirm_move_keys("w", "s", "a", "d"));
        assert_eq!(w.progress(), (1, total));
        while w.step() != WizardStep::Done {
            w.skip();
        }
        assert_eq!(w.progress(), (total, total));
    }

    #[test]
    fn nothing_is_bound_before_confirm() {
        let mut w = KeyCaptureWizard::new("demo", "Demo", None);
        w.skip(); // MOVE
        assert!(w.on_key("e"));
        let p = w.clone().finish();
        assert!(p.bindings.is_empty());
    }
}
