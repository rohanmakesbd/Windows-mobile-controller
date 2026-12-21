//! Virtual-gamepad backend for Universal Gamepad.
//!
//! **There is no real virtual-controller backend yet.** See
//! `docs/architecture/gamepad.md` for the research behind that: in short,
//! every Windows path to "games see an emulated Xbox controller" needs a
//! signed kernel-mode driver, and as of this writing there is no
//! maintained, safely-shippable, redistributable one (ViGEmBus is
//! retired and is deliberately not used here; its would-be successor is
//! proprietary and its license forbids redistributing the installer; the
//! open vJoy forks are inconsistently signed/maintained for Windows 11
//! and emulate a generic joystick, not an XInput/Xbox-shaped device).
//!
//! What *is* here is the backend-agnostic shape a real integration would
//! plug into: an XInput-like [`GamepadReport`] (so callers can be written
//! once, against this type, regardless of which backend eventually reads
//! it), a [`GamepadBackend`] trait, and [`NullBackend`], the only backend
//! that ships today — it always reports [`GamepadStatus::Unavailable`]
//! and refuses to do anything else. This lets the rest of the agent
//! (profile/binding plumbing, the dashboard UI) be written against a
//! stable interface now, without pretending a driver exists.

/// One frame of XInput-shaped controller state. Field ranges deliberately
/// mirror the real XInput `XINPUT_GAMEPAD` struct so a future real backend
/// can pass these straight through with no rescaling:
/// - stick axes: signed 16-bit, `i16::MIN..=i16::MAX`
/// - triggers: unsigned 8-bit, `0..=255`
#[derive(Debug, Clone, Copy, PartialEq, Eq, Default)]
pub struct GamepadReport {
    pub buttons: GamepadButtons,
    pub left_trigger: u8,
    pub right_trigger: u8,
    pub left_stick_x: i16,
    pub left_stick_y: i16,
    pub right_stick_x: i16,
    pub right_stick_y: i16,
}

impl GamepadReport {
    /// A report with every button released, every trigger at rest, and
    /// every stick centered — what `release_all()` should always restore.
    pub const fn neutral() -> Self {
        Self {
            buttons: GamepadButtons::empty(),
            left_trigger: 0,
            right_trigger: 0,
            left_stick_x: 0,
            left_stick_y: 0,
            right_stick_x: 0,
            right_stick_y: 0,
        }
    }

    /// Builds a report from float inputs in the ranges a touchscreen
    /// control naturally produces (`-1.0..=1.0` for sticks, `0.0..=1.0`
    /// for triggers), clamping and rescaling into the XInput-shaped
    /// integer ranges above. Out-of-range input is clamped rather than
    /// rejected, since a touch control's math can overshoot slightly by
    /// construction (e.g. a diagonal drag past the edge of a stick base).
    pub fn from_normalized(
        buttons: GamepadButtons,
        left_trigger: f32,
        right_trigger: f32,
        left_stick: (f32, f32),
        right_stick: (f32, f32),
    ) -> Self {
        Self {
            buttons,
            left_trigger: normalized_trigger(left_trigger),
            right_trigger: normalized_trigger(right_trigger),
            left_stick_x: normalized_axis(left_stick.0),
            left_stick_y: normalized_axis(left_stick.1),
            right_stick_x: normalized_axis(right_stick.0),
            right_stick_y: normalized_axis(right_stick.1),
        }
    }
}

fn normalized_trigger(value: f32) -> u8 {
    (value.clamp(0.0, 1.0) * u8::MAX as f32).round() as u8
}

fn normalized_axis(value: f32) -> i16 {
    let clamped = value.clamp(-1.0, 1.0);
    // i16::MIN and i16::MAX aren't symmetric (-32768 vs 32767); scaling by
    // MAX and clamping again keeps -1.0 from producing an out-of-range value.
    (clamped * i16::MAX as f32)
        .round()
        .clamp(i16::MIN as f32, i16::MAX as f32) as i16
}

/// Which face/shoulder/stick/d-pad buttons are currently held, as a
/// bitflag set. Named after the Xbox layout since that's the shape every
/// backend (ViGEm-like or otherwise) ultimately has to emulate; Universal
/// Gamepad's own action names are mapped onto these elsewhere.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Default)]
pub struct GamepadButtons(u16);

impl GamepadButtons {
    pub const DPAD_UP: Self = Self(1 << 0);
    pub const DPAD_DOWN: Self = Self(1 << 1);
    pub const DPAD_LEFT: Self = Self(1 << 2);
    pub const DPAD_RIGHT: Self = Self(1 << 3);
    pub const START: Self = Self(1 << 4);
    pub const BACK: Self = Self(1 << 5);
    pub const LEFT_THUMB: Self = Self(1 << 6);
    pub const RIGHT_THUMB: Self = Self(1 << 7);
    pub const LEFT_SHOULDER: Self = Self(1 << 8);
    pub const RIGHT_SHOULDER: Self = Self(1 << 9);
    pub const A: Self = Self(1 << 12);
    pub const B: Self = Self(1 << 13);
    pub const X: Self = Self(1 << 14);
    pub const Y: Self = Self(1 << 15);

    pub const fn empty() -> Self {
        Self(0)
    }

    pub const fn contains(self, other: Self) -> bool {
        self.0 & other.0 == other.0
    }

    pub const fn with(self, other: Self) -> Self {
        Self(self.0 | other.0)
    }

    pub const fn without(self, other: Self) -> Self {
        Self(self.0 & !other.0)
    }
}

impl std::ops::BitOr for GamepadButtons {
    type Output = Self;
    fn bitor(self, rhs: Self) -> Self {
        self.with(rhs)
    }
}

/// Whether a backend can actually emulate a controller right now.
#[derive(Debug, Clone, PartialEq, Eq)]
pub enum GamepadStatus {
    /// No device is being emulated. `reason` is meant to be shown to the
    /// user (e.g. in the dashboard), so it's a plain sentence, not an
    /// error code.
    Unavailable { reason: String },
    /// A virtual controller exists and `update`/`release_all` will work.
    Connected,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub enum GamepadError {
    /// There is no backend capable of emulating a controller (see
    /// [`GamepadStatus::Unavailable`] for why).
    Unavailable,
}

impl std::fmt::Display for GamepadError {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        match self {
            GamepadError::Unavailable => {
                write!(f, "no virtual-gamepad backend is available")
            }
        }
    }
}

impl std::error::Error for GamepadError {}

/// What a real integration (a signed driver's client library, if/when one
/// is safe to depend on) would implement. Kept deliberately small: just
/// enough for the agent to report a single emulated controller's full
/// state, and to zero it out on disconnect/emergency-stop, mirroring how
/// `ug_input_keyboard`'s backend trait is shaped.
pub trait GamepadBackend: Send + Sync {
    fn status(&self) -> GamepadStatus;
    fn update(&self, report: &GamepadReport) -> Result<(), GamepadError>;
    fn release_all(&self) -> Result<(), GamepadError> {
        self.update(&GamepadReport::neutral())
    }
}

/// The only backend that ships today. Always unavailable; never touches
/// any OS API, installs anything, or depends on a driver. Exists so
/// callers can be written against [`GamepadBackend`] now instead of
/// waiting for a real one.
#[derive(Debug, Clone, Default)]
pub struct NullBackend;

impl GamepadBackend for NullBackend {
    fn status(&self) -> GamepadStatus {
        GamepadStatus::Unavailable {
            reason:
                "Native gamepad emulation isn't available yet — see docs/architecture/gamepad.md. \
                     Use Keyboard/Mouse mode instead."
                    .to_string(),
        }
    }

    fn update(&self, _report: &GamepadReport) -> Result<(), GamepadError> {
        Err(GamepadError::Unavailable)
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn neutral_report_has_every_field_at_rest() {
        let r = GamepadReport::neutral();
        assert_eq!(r.buttons, GamepadButtons::empty());
        assert_eq!(r.left_trigger, 0);
        assert_eq!(r.right_trigger, 0);
        assert_eq!(r.left_stick_x, 0);
        assert_eq!(r.left_stick_y, 0);
        assert_eq!(r.right_stick_x, 0);
        assert_eq!(r.right_stick_y, 0);
    }

    #[test]
    fn normalized_axis_clamps_to_i16_range_at_the_extremes() {
        let r = GamepadReport::from_normalized(
            GamepadButtons::empty(),
            0.0,
            0.0,
            (-1.0, 1.0),
            (-2.0, 2.0), // overshoot past +/-1.0, as a sloppy drag might
        );
        // Scaling by i16::MAX (not i16::MIN) keeps the math symmetric, so
        // -1.0 lands one short of i16::MIN rather than overflowing it.
        assert_eq!(r.left_stick_x, -(i16::MAX));
        assert_eq!(r.left_stick_y, i16::MAX);
        // An overshooting drag clamps to the same -1.0/1.0 extremes as an
        // exact one.
        assert_eq!(r.right_stick_x, -(i16::MAX));
        assert_eq!(r.right_stick_y, i16::MAX);
    }

    #[test]
    fn normalized_trigger_clamps_to_byte_range() {
        let r = GamepadReport::from_normalized(
            GamepadButtons::empty(),
            -5.0,
            5.0,
            (0.0, 0.0),
            (0.0, 0.0),
        );
        assert_eq!(r.left_trigger, 0);
        assert_eq!(r.right_trigger, 255);
    }

    #[test]
    fn button_flags_combine_and_split() {
        let pressed = GamepadButtons::A.with(GamepadButtons::DPAD_UP);
        assert!(pressed.contains(GamepadButtons::A));
        assert!(pressed.contains(GamepadButtons::DPAD_UP));
        assert!(!pressed.contains(GamepadButtons::B));

        let released_a = pressed.without(GamepadButtons::A);
        assert!(!released_a.contains(GamepadButtons::A));
        assert!(released_a.contains(GamepadButtons::DPAD_UP));
    }

    #[test]
    fn null_backend_is_always_unavailable() {
        let backend = NullBackend;
        assert!(matches!(
            backend.status(),
            GamepadStatus::Unavailable { .. }
        ));
        assert_eq!(
            backend.update(&GamepadReport::neutral()),
            Err(GamepadError::Unavailable)
        );
        assert_eq!(backend.release_all(), Err(GamepadError::Unavailable));
    }
}
