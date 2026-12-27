//! Input engine: turns logical phone actions into key / mouse / pad commands.
//!
//! UI controls never send Windows keys directly. They send a logical action
//! (`JUMP`); the active [`Profile`] decides which outputs that produces.
//! Every pressed output is reference-counted so that two actions sharing a key
//! never release it early, and [`Engine::release_all`] (called on disconnect,
//! profile switch, emergency stop and drop) guarantees nothing stays stuck.

use std::collections::{HashMap, HashSet};
use ug_core::keys::{is_valid_key, vk_for};
use ug_core::model::*;

#[cfg(windows)]
pub mod win;

#[derive(Debug, Clone, PartialEq)]
pub enum Cmd {
    KeyDown {
        vk: u16,
        extended: bool,
    },
    KeyUp {
        vk: u16,
        extended: bool,
    },
    MouseDown(MouseButton),
    MouseUp(MouseButton),
    MouseMove {
        dx: i32,
        dy: i32,
    },
    /// Pointer position on the primary monitor, 0..=65535 from the top left.
    MouseTo {
        x: u16,
        y: u16,
    },
    /// Wheel movement; 120 is one notch. Positive is up, or right.
    MouseWheel {
        delta: i32,
        horizontal: bool,
    },
    /// One UTF-16 unit of typed text.
    Char(u16),
    Power(PowerAction),
    PadButton {
        button: GamepadButton,
        pressed: bool,
    },
    PadStick {
        stick: GamepadStick,
        x: f32,
        y: f32,
    },
    PadTrigger {
        right: bool,
        value: f32,
    },
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum PowerAction {
    Lock,
    Sleep,
    Shutdown,
    Restart,
    /// Call off a pending shutdown or restart.
    Cancel,
}

fn power_of(action: &str) -> Option<PowerAction> {
    Some(match action {
        "SYS_POWER_LOCK" => PowerAction::Lock,
        "SYS_POWER_SLEEP" => PowerAction::Sleep,
        "SYS_POWER_SHUTDOWN" => PowerAction::Shutdown,
        "SYS_POWER_RESTART" => PowerAction::Restart,
        "SYS_POWER_CANCEL" => PowerAction::Cancel,
        _ => return None,
    })
}

/// The fixed list of key combinations the phone may ask for. This is the only
/// way it can reach the Windows key.
fn shortcut_of(action: &str) -> Option<Output> {
    let (modifiers, key): (&[&str], &str) = match action.strip_prefix("SYS_SC_")? {
        "COPY" => (&["LCTRL"], "C"),
        "PASTE" => (&["LCTRL"], "V"),
        "CUT" => (&["LCTRL"], "X"),
        "UNDO" => (&["LCTRL"], "Z"),
        "REDO" => (&["LCTRL"], "Y"),
        "SELECT_ALL" => (&["LCTRL"], "A"),
        "SAVE" => (&["LCTRL"], "S"),
        "FIND" => (&["LCTRL"], "F"),
        "NEW_TAB" => (&["LCTRL"], "T"),
        "CLOSE_TAB" => (&["LCTRL"], "W"),
        "REFRESH" => (&[], "F5"),
        "SWITCH_APP" => (&["LALT"], "TAB"),
        "CLOSE_APP" => (&["LALT"], "F4"),
        "TASK_MANAGER" => (&["LCTRL", "LSHIFT"], "ESC"),
        "DESKTOP" => (&["LWIN"], "D"),
        "TASK_VIEW" => (&["LWIN"], "TAB"),
        "EXPLORER" => (&["LWIN"], "E"),
        "SCREENSHOT" => (&["LWIN", "LSHIFT"], "S"),
        _ => return None,
    };
    Some(Output::Key {
        key: key.into(),
        modifiers: modifiers.iter().map(|m| m.to_string()).collect(),
    })
}

/// Longest text accepted in one message, in characters.
const MAX_TEXT_CHARS: usize = 2000;

/// Something that can deliver [`Cmd`]s to the OS (or a test log).
pub trait Backend: Send {
    fn send(&mut self, cmd: Cmd);
}

/// Records commands; used by tests and by the agent in `--dry-run` mode.
#[derive(Default, Debug)]
pub struct MockBackend {
    pub log: Vec<Cmd>,
}

impl Backend for MockBackend {
    fn send(&mut self, cmd: Cmd) {
        self.log.push(cmd);
    }
}

/// Backend that does nothing (non-Windows hosts / unsupported gamepad).
#[derive(Default)]
pub struct NullBackend;
impl Backend for NullBackend {
    fn send(&mut self, _cmd: Cmd) {}
}

pub const TAP_MS: u64 = 30;
/// One notch of a mouse wheel, as Windows counts it.
const WHEEL_NOTCH: i32 = 120;
/// Wheel units per pixel of finger travel: 40 px of swiping is one notch.
const WHEEL_PER_PX: f32 = 3.0;
/// Mouse pixels per second at full stick deflection and sensitivity 1.0.
pub const MOUSE_PX_PER_SEC: f32 = 1200.0;

struct Repeat {
    down: bool,
    next: u64,
    half: u64,
}

pub struct Engine<B: Backend> {
    backend: B,
    profile: Option<Profile>,
    enabled: bool,
    keys: HashMap<(u16, bool), u32>,
    mouse: HashMap<MouseButton, u32>,
    pad: HashMap<GamepadButton, u32>,
    pad_sticks: HashSet<GamepadStick>,
    active: HashSet<String>,
    toggled: HashSet<String>,
    taps: Vec<(u64, String)>,
    repeats: HashMap<String, Repeat>,
    stick_keys: HashMap<String, [bool; 4]>,
    mouse_vec: HashMap<String, (f32, f32)>,
    acc: (f32, f32),
    wheel_acc: (f32, f32),
    /// When each held keyboard key / click went down, and releases still waiting.
    pressed_at: HashMap<String, u64>,
    pending_release: Vec<(u64, String)>,
    last_tick: Option<u64>,
}

fn apply_deadzone(x: f32, y: f32, dz: f32) -> (f32, f32) {
    let (x, y) = (x.clamp(-1.0, 1.0), y.clamp(-1.0, 1.0));
    let mag = (x * x + y * y).sqrt();
    if mag <= dz || mag == 0.0 {
        return (0.0, 0.0);
    }
    let scaled = ((mag - dz) / (1.0 - dz)).min(1.0);
    (x / mag * scaled, y / mag * scaled)
}

impl<B: Backend> Engine<B> {
    pub fn new(backend: B) -> Self {
        Engine {
            backend,
            profile: None,
            enabled: true,
            keys: HashMap::new(),
            mouse: HashMap::new(),
            pad: HashMap::new(),
            pad_sticks: HashSet::new(),
            active: HashSet::new(),
            toggled: HashSet::new(),
            taps: vec![],
            repeats: HashMap::new(),
            stick_keys: HashMap::new(),
            mouse_vec: HashMap::new(),
            acc: (0.0, 0.0),
            wheel_acc: (0.0, 0.0),
            pressed_at: HashMap::new(),
            pending_release: vec![],
            last_tick: None,
        }
    }

    pub fn backend(&self) -> &B {
        &self.backend
    }
    pub fn backend_mut(&mut self) -> &mut B {
        &mut self.backend
    }
    pub fn profile(&self) -> Option<&Profile> {
        self.profile.as_ref()
    }
    pub fn enabled(&self) -> bool {
        self.enabled
    }

    /// Number of outputs currently held down (keys + mouse + pad buttons).
    pub fn held_count(&self) -> usize {
        self.keys.len() + self.mouse.len() + self.pad.len()
    }

    pub fn set_profile(&mut self, p: Option<Profile>) {
        self.release_all();
        self.profile = p;
    }

    /// Emergency stop / resume. Disabling releases everything immediately.
    pub fn set_enabled(&mut self, on: bool) {
        if !on {
            self.release_all();
        }
        self.enabled = on;
    }

    // ---- low level, refcounted -------------------------------------------------

    fn key_down(&mut self, name: &str) {
        let Some((vk, ext)) = vk_for(name) else {
            return;
        };
        let c = self.keys.entry((vk, ext)).or_insert(0);
        *c += 1;
        if *c == 1 {
            self.backend.send(Cmd::KeyDown { vk, extended: ext });
        }
    }

    fn key_up(&mut self, name: &str) {
        let Some((vk, ext)) = vk_for(name) else {
            return;
        };
        if let Some(c) = self.keys.get_mut(&(vk, ext)) {
            *c -= 1;
            if *c == 0 {
                self.keys.remove(&(vk, ext));
                self.backend.send(Cmd::KeyUp { vk, extended: ext });
            }
        }
    }

    fn mouse_down(&mut self, b: MouseButton) {
        let c = self.mouse.entry(b).or_insert(0);
        *c += 1;
        if *c == 1 {
            self.backend.send(Cmd::MouseDown(b));
        }
    }

    fn mouse_up(&mut self, b: MouseButton) {
        if let Some(c) = self.mouse.get_mut(&b) {
            *c -= 1;
            if *c == 0 {
                self.mouse.remove(&b);
                self.backend.send(Cmd::MouseUp(b));
            }
        }
    }

    fn pad_down(&mut self, b: GamepadButton) {
        let c = self.pad.entry(b).or_insert(0);
        *c += 1;
        if *c == 1 {
            self.backend.send(Cmd::PadButton {
                button: b,
                pressed: true,
            });
        }
    }

    fn pad_up(&mut self, b: GamepadButton) {
        if let Some(c) = self.pad.get_mut(&b) {
            *c -= 1;
            if *c == 0 {
                self.pad.remove(&b);
                self.backend.send(Cmd::PadButton {
                    button: b,
                    pressed: false,
                });
            }
        }
    }

    fn outputs_of(&self, action: &str) -> Option<(Vec<Output>, PressMode, u32)> {
        // Reserved actions: the phone's touchpad, keyboard keys and joystick
        // presets work with any profile, or none.
        let stick = |up: &str, down: &str, left: &str, right: &str| Output::StickKeys {
            up: up.into(),
            down: down.into(),
            left: left.into(),
            right: right.into(),
            threshold: 0.35,
        };
        let system = match action {
            "SYS_WASD" => Some(stick("W", "S", "A", "D")),
            "SYS_ARROWS" => Some(stick("UP", "DOWN", "LEFT", "RIGHT")),
            "SYS_MOUSE" => Some(Output::MouseMove { sensitivity: 1.5 }),
            "SYS_CLICK_LEFT" => Some(Output::Mouse {
                button: MouseButton::Left,
            }),
            "SYS_CLICK_RIGHT" => Some(Output::Mouse {
                button: MouseButton::Right,
            }),
            // "KEY_<NAME>" presses that key. The Windows key is left out so the
            // phone cannot open the Start menu or Run box with one tap.
            _ => action
                .strip_prefix("KEY_")
                .filter(|key| *key != "LWIN" && is_valid_key(key))
                .map(|key| Output::Key {
                    key: key.into(),
                    modifiers: vec![],
                })
                .or_else(|| shortcut_of(action)),
        };
        if let Some(out) = system {
            return Some((vec![out], PressMode::Hold, 80));
        }
        let b = self.profile.as_ref()?.binding_for(action)?;
        Some((b.outputs.clone(), b.mode, b.repeat_ms))
    }

    fn press_outputs(&mut self, outs: &[Output]) {
        for o in outs {
            match o {
                Output::Key { key, modifiers } => {
                    for m in modifiers {
                        self.key_down(m);
                    }
                    self.key_down(key);
                }
                Output::Mouse { button } => self.mouse_down(*button),
                Output::PadButton { button } => self.pad_down(*button),
                _ => {}
            }
        }
    }

    fn release_outputs(&mut self, outs: &[Output]) {
        for o in outs {
            match o {
                Output::Key { key, modifiers } => {
                    self.key_up(key);
                    for m in modifiers.iter().rev() {
                        self.key_up(m);
                    }
                }
                Output::Mouse { button } => self.mouse_up(*button),
                Output::PadButton { button } => self.pad_up(*button),
                _ => {}
            }
        }
    }

    // ---- events from the phone -------------------------------------------------

    pub fn handle_button(&mut self, action: &str, pressed: bool, now: u64) {
        if !self.enabled {
            return;
        }
        if let Some(power) = power_of(action) {
            if pressed {
                self.backend.send(Cmd::Power(power));
            }
            return;
        }
        if let "SYS_SCROLL_UP" | "SYS_SCROLL_DOWN" = action {
            if pressed {
                let delta = if action == "SYS_SCROLL_UP" {
                    WHEEL_NOTCH
                } else {
                    -WHEEL_NOTCH
                };
                self.backend.send(Cmd::MouseWheel {
                    delta,
                    horizontal: false,
                });
            }
            return;
        }
        let Some((outs, mode, repeat_ms)) = self.outputs_of(action) else {
            return;
        };
        match mode {
            PressMode::Hold => {
                // Games read the keyboard once per frame, so a press and release
                // arriving together (quick tap, Wi-Fi burst) would be missed.
                let quick = ["KEY_", "SYS_CLICK", "SYS_SC_"]
                    .iter()
                    .any(|p| action.starts_with(p));
                if pressed {
                    let waiting = self.pending_release.len();
                    self.pending_release.retain(|(_, a)| a != action);
                    if self.pending_release.len() != waiting && self.active.remove(action) {
                        self.release_outputs(&outs);
                    }
                    if self.active.insert(action.to_string()) {
                        self.press_outputs(&outs);
                        self.pressed_at.insert(action.to_string(), now);
                    }
                } else if self.active.contains(action) {
                    let due = self.pressed_at.get(action).map_or(now, |t| t + TAP_MS);
                    if quick && now < due {
                        self.pending_release.push((due, action.to_string()));
                    } else {
                        self.active.remove(action);
                        self.release_outputs(&outs);
                    }
                }
            }
            PressMode::Toggle => {
                if pressed {
                    if self.toggled.remove(action) {
                        self.release_outputs(&outs);
                    } else {
                        self.toggled.insert(action.to_string());
                        self.press_outputs(&outs);
                    }
                }
            }
            PressMode::Tap => {
                if pressed {
                    self.press_outputs(&outs);
                    self.taps.push((now + TAP_MS, action.to_string()));
                }
            }
            PressMode::Repeat => {
                if pressed {
                    if !self.repeats.contains_key(action) {
                        let half = (repeat_ms as u64 / 2).max(5);
                        self.press_outputs(&outs);
                        self.repeats.insert(
                            action.to_string(),
                            Repeat {
                                down: true,
                                next: now + half,
                                half,
                            },
                        );
                    }
                } else if let Some(r) = self.repeats.remove(action) {
                    if r.down {
                        self.release_outputs(&outs);
                    }
                }
            }
        }
    }

    /// Analog 2-axis (stick). `y` is +1.0 for up/forward.
    pub fn handle_axis(&mut self, action: &str, x: f32, y: f32) {
        if !self.enabled {
            return;
        }
        let Some((outs, _, _)) = self.outputs_of(action) else {
            return;
        };
        let dz = self.profile.as_ref().map(|p| p.deadzone).unwrap_or(0.12);
        let (x, y) = apply_deadzone(x, y, dz);
        for o in outs {
            match o {
                Output::StickKeys {
                    up,
                    down,
                    left,
                    right,
                    threshold,
                } => {
                    let want = [y > threshold, y < -threshold, x < -threshold, x > threshold];
                    let have = self.stick_keys.get(action).copied().unwrap_or([false; 4]);
                    let names = [&up, &down, &left, &right];
                    for i in 0..4 {
                        if want[i] && !have[i] {
                            self.key_down(names[i]);
                        } else if !want[i] && have[i] {
                            self.key_up(names[i]);
                        }
                    }
                    if want == [false; 4] {
                        self.stick_keys.remove(action);
                    } else {
                        self.stick_keys.insert(action.to_string(), want);
                    }
                }
                Output::MouseMove { .. } => {
                    if x == 0.0 && y == 0.0 {
                        self.mouse_vec.remove(action);
                    } else {
                        self.mouse_vec.insert(action.to_string(), (x, y));
                    }
                }
                Output::PadStick { stick } => {
                    self.backend.send(Cmd::PadStick { stick, x, y });
                    if x == 0.0 && y == 0.0 {
                        self.pad_sticks.remove(&stick);
                    } else {
                        self.pad_sticks.insert(stick);
                    }
                }
                _ => {}
            }
        }
    }

    /// Relative motion (touchpad drag, gyro delta).
    pub fn handle_motion(&mut self, action: &str, dx: f32, dy: f32) {
        if !self.enabled {
            return;
        }
        if action == "SYS_SCROLL" {
            self.scroll(dx, dy);
            return;
        }
        let Some((outs, _, _)) = self.outputs_of(action) else {
            return;
        };
        let psens = self.profile.as_ref().map(|p| p.sensitivity).unwrap_or(1.0);
        for o in outs {
            if let Output::MouseMove { sensitivity } = o {
                self.acc.0 += dx * sensitivity * psens;
                self.acc.1 += dy * sensitivity * psens;
                self.flush_acc();
            }
        }
    }

    /// Put the pointer at a share (0..=1) of the primary monitor's width and height.
    pub fn handle_pointer(&mut self, x: f32, y: f32) {
        if !self.enabled || !x.is_finite() || !y.is_finite() {
            return;
        }
        let unit = |v: f32| (v.clamp(0.0, 1.0) * f32::from(u16::MAX)).round() as u16;
        self.backend.send(Cmd::MouseTo {
            x: unit(x),
            y: unit(y),
        });
    }

    /// Type text as it is, whatever keyboard layout the PC uses.
    pub fn handle_text(&mut self, text: &str) {
        if !self.enabled {
            return;
        }
        for c in text.chars().take(MAX_TEXT_CHARS) {
            match c {
                '\n' => self.tap_key("ENTER"),
                '\t' => self.tap_key("TAB"),
                c if c.is_control() => {}
                c => {
                    for unit in c.encode_utf16(&mut [0; 2]) {
                        self.backend.send(Cmd::Char(*unit));
                    }
                }
            }
        }
    }

    fn tap_key(&mut self, name: &str) {
        self.key_down(name);
        self.key_up(name);
    }

    /// Finger travel in pixels. The page follows the finger, as on a phone.
    fn scroll(&mut self, dx: f32, dy: f32) {
        self.wheel_acc.0 -= dx * WHEEL_PER_PX;
        self.wheel_acc.1 += dy * WHEEL_PER_PX;
        let (x, y) = (
            self.wheel_acc.0.trunc() as i32,
            self.wheel_acc.1.trunc() as i32,
        );
        self.wheel_acc.0 -= x as f32;
        self.wheel_acc.1 -= y as f32;
        for (delta, horizontal) in [(y, false), (x, true)] {
            if delta != 0 {
                self.backend.send(Cmd::MouseWheel { delta, horizontal });
            }
        }
    }

    /// Analog trigger 0..1. Keyboard outputs fire past 50 %.
    pub fn handle_trigger(&mut self, action: &str, value: f32, now: u64) {
        if !self.enabled {
            return;
        }
        let Some((outs, _, _)) = self.outputs_of(action) else {
            return;
        };
        let v = value.clamp(0.0, 1.0);
        let mut digital = false;
        for o in &outs {
            match o {
                Output::PadButton {
                    button: GamepadButton::Lt,
                } => self.backend.send(Cmd::PadTrigger {
                    right: false,
                    value: v,
                }),
                Output::PadButton {
                    button: GamepadButton::Rt,
                } => self.backend.send(Cmd::PadTrigger {
                    right: true,
                    value: v,
                }),
                _ => digital = true,
            }
        }
        if digital {
            self.handle_button(action, v > 0.5, now);
        }
    }

    fn flush_acc(&mut self) {
        let (ix, iy) = (self.acc.0.trunc() as i32, self.acc.1.trunc() as i32);
        if ix != 0 || iy != 0 {
            self.acc.0 -= ix as f32;
            self.acc.1 -= iy as f32;
            self.backend.send(Cmd::MouseMove { dx: ix, dy: iy });
        }
    }

    /// Drive time-based behaviour. Call every ~5-10 ms.
    pub fn tick(&mut self, now: u64) {
        if !self.enabled {
            self.last_tick = Some(now);
            return;
        }
        // taps
        let due: Vec<String> = self
            .taps
            .iter()
            .filter(|(t, _)| *t <= now)
            .map(|(_, a)| a.clone())
            .collect();
        self.taps.retain(|(t, _)| *t > now);
        for a in due {
            if let Some((outs, _, _)) = self.outputs_of(&a) {
                self.release_outputs(&outs);
            }
        }
        // releases held back so a quick tap stays visible
        let due: Vec<String> = self
            .pending_release
            .iter()
            .filter(|(t, _)| *t <= now)
            .map(|(_, a)| a.clone())
            .collect();
        self.pending_release.retain(|(t, _)| *t > now);
        for a in due {
            if self.active.remove(&a) {
                if let Some((outs, _, _)) = self.outputs_of(&a) {
                    self.release_outputs(&outs);
                }
            }
        }
        // repeats
        let names: Vec<String> = self.repeats.keys().cloned().collect();
        for a in names {
            let Some((outs, _, _)) = self.outputs_of(&a) else {
                continue;
            };
            let toggle = {
                let r = self.repeats.get_mut(&a).unwrap();
                if now >= r.next {
                    r.next = now + r.half;
                    r.down = !r.down;
                    Some(r.down)
                } else {
                    None
                }
            };
            match toggle {
                Some(true) => self.press_outputs(&outs),
                Some(false) => self.release_outputs(&outs),
                None => {}
            }
        }
        // stick -> mouse
        let dt = self
            .last_tick
            .map(|l| now.saturating_sub(l).min(100))
            .unwrap_or(0) as f32
            / 1000.0;
        self.last_tick = Some(now);
        if dt > 0.0 && !self.mouse_vec.is_empty() {
            let psens = self.profile.as_ref().map(|p| p.sensitivity).unwrap_or(1.0);
            let vecs: Vec<(String, (f32, f32))> = self
                .mouse_vec
                .iter()
                .map(|(k, v)| (k.clone(), *v))
                .collect();
            for (a, (x, y)) in vecs {
                let sens = self
                    .outputs_of(&a)
                    .and_then(|(o, _, _)| {
                        o.iter().find_map(|o| match o {
                            Output::MouseMove { sensitivity } => Some(*sensitivity),
                            _ => None,
                        })
                    })
                    .unwrap_or(1.0);
                let k = MOUSE_PX_PER_SEC * sens * psens * dt;
                self.acc.0 += x * k;
                self.acc.1 += -y * k; // phone +y is up, screen +y is down
            }
            self.flush_acc();
        }
    }

    /// Release every key, mouse button and pad control. Safe to call any time.
    pub fn release_all(&mut self) {
        let keys: Vec<(u16, bool)> = self.keys.keys().copied().collect();
        for (vk, ext) in keys {
            self.backend.send(Cmd::KeyUp { vk, extended: ext });
        }
        let mouse: Vec<MouseButton> = self.mouse.keys().copied().collect();
        for b in mouse {
            self.backend.send(Cmd::MouseUp(b));
        }
        let pad: Vec<GamepadButton> = self.pad.keys().copied().collect();
        for b in pad {
            self.backend.send(Cmd::PadButton {
                button: b,
                pressed: false,
            });
        }
        let sticks: Vec<GamepadStick> = self.pad_sticks.iter().copied().collect();
        for s in sticks {
            self.backend.send(Cmd::PadStick {
                stick: s,
                x: 0.0,
                y: 0.0,
            });
        }
        self.keys.clear();
        self.mouse.clear();
        self.pad.clear();
        self.pad_sticks.clear();
        self.active.clear();
        self.toggled.clear();
        self.taps.clear();
        self.repeats.clear();
        self.stick_keys.clear();
        self.mouse_vec.clear();
        self.acc = (0.0, 0.0);
        self.wheel_acc = (0.0, 0.0);
        self.pressed_at.clear();
        self.pending_release.clear();
    }
}

impl<B: Backend> Drop for Engine<B> {
    fn drop(&mut self) {
        self.release_all();
    }
}

#[cfg(test)]
mod tests;
