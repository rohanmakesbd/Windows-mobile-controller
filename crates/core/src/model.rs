//! Action / binding / profile data model (spec section 8).

use serde::{Deserialize, Serialize};

pub const PROFILE_SCHEMA_VERSION: u32 = 1;

/// How a binding reacts to the phone control state.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, Default)]
#[serde(rename_all = "snake_case")]
pub enum PressMode {
    /// Output is held while the control is held.
    #[default]
    Hold,
    /// Each press flips the output on/off.
    Toggle,
    /// A short press+release is emitted on each touch.
    Tap,
    /// Output is repeatedly tapped while the control is held (turbo).
    Repeat,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, Default)]
#[serde(rename_all = "snake_case")]
pub enum InputMode {
    #[default]
    KeyboardMouse,
    Gamepad,
    Hybrid,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum MouseButton {
    Left,
    Right,
    Middle,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum GamepadButton {
    A,
    B,
    X,
    Y,
    Lb,
    Rb,
    Lt,
    Rt,
    L3,
    R3,
    Start,
    Back,
    DpadUp,
    DpadDown,
    DpadLeft,
    DpadRight,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum GamepadStick {
    Left,
    Right,
}

/// A single concrete output produced by a binding.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(tag = "type", rename_all = "snake_case")]
pub enum Output {
    /// One keyboard key (canonical name) plus optional modifiers held with it.
    Key {
        key: String,
        #[serde(default)]
        modifiers: Vec<String>,
    },
    Mouse {
        button: MouseButton,
    },
    /// Analog 2-axis control drives four keys (classic WASD).
    StickKeys {
        up: String,
        down: String,
        left: String,
        right: String,
        #[serde(default = "default_threshold")]
        threshold: f32,
    },
    /// Analog 2-axis control moves the mouse (camera look / aim).
    MouseMove {
        #[serde(default = "default_sens")]
        sensitivity: f32,
    },
    /// Native gamepad button (needs a gamepad backend; see input-gamepad).
    PadButton {
        button: GamepadButton,
    },
    /// Native gamepad stick.
    PadStick {
        stick: GamepadStick,
    },
}

fn default_threshold() -> f32 {
    0.4
}
fn default_sens() -> f32 {
    1.0
}

impl Output {
    pub fn is_gamepad(&self) -> bool {
        matches!(self, Output::PadButton { .. } | Output::PadStick { .. })
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, Default)]
#[serde(rename_all = "snake_case")]
pub enum ControlType {
    #[default]
    Button,
    Stick,
    Dpad,
    Trigger,
}

/// A logical game action ("JUMP"), independent of the phone control or output.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct Action {
    /// Upper-snake id, e.g. `JUMP`.
    pub id: String,
    pub display_name: String,
    #[serde(default)]
    pub control_type: ControlType,
    #[serde(default = "yes")]
    pub user_editable: bool,
}

fn yes() -> bool {
    true
}

/// Where a binding came from. Anything not confirmed must never be shown as "Detected".
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, Default)]
#[serde(rename_all = "snake_case")]
pub enum DetectionSource {
    BuiltinDatabase,
    ConfigParser,
    Ocr,
    #[default]
    UserConfirmed,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, Default)]
#[serde(rename_all = "snake_case")]
pub enum Confidence {
    /// Verified (database entry verified, or user confirmed).
    Verified,
    /// Parsed/OCR'd, waiting for the user to confirm.
    #[default]
    Suggested,
    NeedsVerification,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct Binding {
    pub action: String,
    pub outputs: Vec<Output>,
    #[serde(default)]
    pub mode: PressMode,
    #[serde(default)]
    pub source: DetectionSource,
    #[serde(default)]
    pub confidence: Confidence,
    /// Turbo/repeat interval in ms (only for `PressMode::Repeat`).
    #[serde(default = "default_repeat_ms")]
    pub repeat_ms: u32,
}

fn default_repeat_ms() -> u32 {
    80
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct Profile {
    #[serde(default = "schema_v")]
    pub schema_version: u32,
    pub profile_id: String,
    pub game_name: String,
    #[serde(default)]
    pub process_names: Vec<String>,
    #[serde(default)]
    pub executable_paths: Vec<String>,
    #[serde(default)]
    pub window_title_pattern: Option<String>,
    #[serde(default = "one")]
    pub profile_version: u32,
    #[serde(default)]
    pub game_version: Option<String>,
    #[serde(default)]
    pub input_mode: InputMode,
    pub actions: Vec<Action>,
    pub bindings: Vec<Binding>,
    #[serde(default)]
    pub layout_id: Option<String>,
    #[serde(default = "default_sens")]
    pub sensitivity: f32,
    #[serde(default = "default_deadzone")]
    pub deadzone: f32,
    #[serde(default)]
    pub detection_source: DetectionSource,
    #[serde(default)]
    pub last_verified_at: Option<String>,
    #[serde(default)]
    pub created_at: Option<String>,
    #[serde(default)]
    pub updated_at: Option<String>,
}

fn schema_v() -> u32 {
    PROFILE_SCHEMA_VERSION
}
fn one() -> u32 {
    1
}
fn default_deadzone() -> f32 {
    0.12
}

impl Profile {
    pub fn new(profile_id: &str, game_name: &str) -> Self {
        Profile {
            schema_version: PROFILE_SCHEMA_VERSION,
            profile_id: profile_id.into(),
            game_name: game_name.into(),
            process_names: vec![],
            executable_paths: vec![],
            window_title_pattern: None,
            profile_version: 1,
            game_version: None,
            input_mode: InputMode::KeyboardMouse,
            actions: vec![],
            bindings: vec![],
            layout_id: None,
            sensitivity: 1.0,
            deadzone: default_deadzone(),
            detection_source: DetectionSource::UserConfirmed,
            last_verified_at: None,
            created_at: None,
            updated_at: None,
        }
    }

    pub fn binding_for(&self, action: &str) -> Option<&Binding> {
        self.bindings.iter().find(|b| b.action == action)
    }

    /// Insert or replace the binding for an action (used by the key capture wizard).
    pub fn set_binding(&mut self, binding: Binding) {
        if let Some(slot) = self
            .bindings
            .iter_mut()
            .find(|b| b.action == binding.action)
        {
            *slot = binding;
        } else {
            self.bindings.push(binding);
        }
    }

    pub fn matches_process(&self, process_name: &str) -> bool {
        self.process_names
            .iter()
            .any(|p| p.eq_ignore_ascii_case(process_name))
    }
}
