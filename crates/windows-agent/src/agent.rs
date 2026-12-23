//! Shared agent state: input engine, profiles, paired devices, pairing token.

use crate::devices::DeviceStore;
use crate::util::{ct_eq, random_hex};
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::Mutex;
use std::time::{Duration, Instant};
use ug_core::model::*;
use ug_core::validate_profile;
use ug_input_keyboard::{Backend, Engine};
use ug_protocol::{ActionSummary, ProfileSummary, ServerMsg, PROTOCOL_VERSION};

const PAIRING_TTL: Duration = Duration::from_secs(10 * 60);

/// Base delay for the pairing-attempt backoff; doubles per consecutive
/// failure (1s, 2s, 4s, ...) up to `MAX_PAIRING_BACKOFF`.
const BASE_PAIRING_BACKOFF: Duration = Duration::from_secs(1);
const MAX_PAIRING_BACKOFF: Duration = Duration::from_secs(30);
/// Cap how many consecutive failures count towards the backoff, so the
/// shift below can never overflow.
const MAX_TRACKED_FAILURES: u32 = 8;

struct State {
    profiles: Vec<Profile>,
    active: Option<String>,
    active_game: Option<String>,
    pairing: Option<(String, Instant)>,
    last_foreground: Option<String>,
    /// True when `active` was switched in automatically by the foreground
    /// poller, as opposed to a profile the user picked themselves
    /// (`SelectProfile` / a manual `activate` call).
    auto_activated: bool,
    /// Consecutive failed pairing/auth attempts (any device id), reset on
    /// the next successful `Hello`.
    failed_attempts: u32,
    /// If set and still in the future, new pairing/auth attempts with
    /// invalid credentials are rejected without checking them further.
    locked_until: Option<Instant>,
}

pub struct Agent<B: Backend + 'static> {
    pub engine: Mutex<Engine<B>>,
    state: Mutex<State>,
    devices: Mutex<DeviceStore>,
    start: Instant,
    pub server_name: String,
    busy: AtomicBool,
    /// Latest picture the phone sent of its own screen (base64 JPEG).
    phone_screen: Mutex<Option<String>>,
}

impl<B: Backend + 'static> Agent<B> {
    pub fn new(backend: B, devices: DeviceStore, server_name: &str) -> Self {
        Agent {
            engine: Mutex::new(Engine::new(backend)),
            state: Mutex::new(State {
                profiles: vec![],
                active: None,
                active_game: None,
                pairing: None,
                last_foreground: None,
                auto_activated: false,
                failed_attempts: 0,
                locked_until: None,
            }),
            devices: Mutex::new(devices),
            start: Instant::now(),
            server_name: server_name.to_string(),
            busy: AtomicBool::new(false),
            phone_screen: Mutex::new(None),
        }
    }

    pub fn set_phone_screen(&self, jpeg: Option<String>) {
        *self.phone_screen.lock().unwrap() = jpeg;
    }

    pub fn phone_screen(&self) -> Option<String> {
        self.phone_screen.lock().unwrap().clone()
    }

    pub fn now_ms(&self) -> u64 {
        self.start.elapsed().as_millis() as u64
    }

    // ---- profiles ---------------------------------------------------------------

    /// Replace the profile list. Invalid profiles are skipped; returns skipped ids.
    pub fn set_profiles(&self, profiles: Vec<Profile>) -> Vec<String> {
        let mut bad = vec![];
        let ok: Vec<Profile> = profiles
            .into_iter()
            .filter(|p| match validate_profile(p) {
                Ok(()) => true,
                Err(_) => {
                    bad.push(p.profile_id.clone());
                    false
                }
            })
            .collect();
        self.state.lock().unwrap().profiles = ok;
        bad
    }

    pub fn add_profile(&self, p: Profile) -> Result<(), String> {
        validate_profile(&p).map_err(|e| e.to_string())?;
        let mut st = self.state.lock().unwrap();
        st.profiles.retain(|x| x.profile_id != p.profile_id);
        st.profiles.push(p);
        Ok(())
    }

    pub fn profile_ids(&self) -> Vec<String> {
        self.state
            .lock()
            .unwrap()
            .profiles
            .iter()
            .map(|p| p.profile_id.clone())
            .collect()
    }

    pub fn active_profile_id(&self) -> Option<String> {
        self.state.lock().unwrap().active.clone()
    }

    /// Activate a profile by id (manual selection, e.g. `SelectProfile` from
    /// the phone). Releases all held input first.
    pub fn activate(&self, profile_id: &str, game: Option<&str>) -> bool {
        self.activate_with(profile_id, game, false)
    }

    fn activate_with(&self, profile_id: &str, game: Option<&str>, auto: bool) -> bool {
        let prof = {
            let mut st = self.state.lock().unwrap();
            let Some(p) = st
                .profiles
                .iter()
                .find(|p| p.profile_id == profile_id)
                .cloned()
            else {
                return false;
            };
            st.active = Some(p.profile_id.clone());
            st.active_game = game.map(|g| g.to_string()).or(Some(p.game_name.clone()));
            st.auto_activated = auto;
            p
        };
        self.engine.lock().unwrap().set_profile(Some(prof));
        true
    }

    pub fn deactivate(&self) {
        {
            let mut st = self.state.lock().unwrap();
            st.active = None;
            st.active_game = None;
            st.auto_activated = false;
        }
        self.engine.lock().unwrap().set_profile(None);
    }

    /// Called by the foreground-window poller. Switches profile when a known
    /// game comes to the front, and returns to "no game" when the foreground
    /// stops being a known game at all (the game process closed, or some
    /// other window/the desktop is in front) -- but only for a profile that
    /// this same poller switched in; a profile the user picked by hand
    /// (`SelectProfile` / a direct `activate` call) is left alone so tabbing
    /// to another window can never silently undo the user's own choice.
    /// Returns the id of a newly auto-activated profile, or `None` (which
    /// covers both "nothing changed" and "went back to no game").
    pub fn on_foreground(&self, process_name: Option<&str>) -> Option<String> {
        let name = process_name.map(|s| s.to_string());
        let hit = {
            let mut st = self.state.lock().unwrap();
            if st.last_foreground == name {
                return None;
            }
            st.last_foreground = name.clone();
            match name.as_deref() {
                Some(n) => st.profiles.iter().find(|p| p.matches_process(n)).cloned(),
                None => None,
            }
        };
        if let Some(hit) = hit {
            let already_active = {
                let st = self.state.lock().unwrap();
                st.active.as_deref() == Some(hit.profile_id.as_str())
            };
            if already_active {
                return None;
            }
            let id = hit.profile_id.clone();
            return self.activate_with(&id, None, true).then_some(id);
        }
        // No known game is in the foreground any more. Only step back to
        // "no game" if the current profile was auto-activated by this same
        // poller; a manually-chosen profile stays active.
        let should_revert = {
            let st = self.state.lock().unwrap();
            st.auto_activated && st.active.is_some()
        };
        if should_revert {
            self.deactivate();
        }
        None
    }

    pub fn status(&self) -> ServerMsg {
        let st = self.state.lock().unwrap();
        let profiles = st
            .profiles
            .iter()
            .map(|p| {
                let all_verified = p
                    .bindings
                    .iter()
                    .all(|b| b.confidence == Confidence::Verified);
                let any_nv = p
                    .bindings
                    .iter()
                    .any(|b| b.confidence == Confidence::NeedsVerification);
                ProfileSummary {
                    profile_id: p.profile_id.clone(),
                    game_name: p.game_name.clone(),
                    input_mode: format!("{:?}", p.input_mode).to_ascii_lowercase(),
                    confidence: if any_nv {
                        "needs_verification"
                    } else if all_verified {
                        "verified"
                    } else {
                        "suggested"
                    }
                    .into(),
                    actions: p
                        .actions
                        .iter()
                        .map(|a| ActionSummary {
                            id: a.id.clone(),
                            display_name: a.display_name.clone(),
                            control_type: format!("{:?}", a.control_type).to_ascii_lowercase(),
                        })
                        .collect(),
                }
            })
            .collect();
        let active_game = st.active_game.clone();
        let active_profile = st.active.clone();
        drop(st);
        ServerMsg::Status {
            active_game,
            active_profile,
            profiles,
            input_enabled: self.engine.lock().unwrap().enabled(),
        }
    }

    // ---- pairing / auth ---------------------------------------------------------

    /// Create (and remember) a fresh one-time pairing token, valid 10 minutes.
    pub fn new_pairing_token(&self) -> String {
        let t = random_hex(16);
        self.state.lock().unwrap().pairing = Some((t.clone(), Instant::now()));
        t
    }

    /// Consume the pairing token if `secret` matches it and it has not expired.
    pub(crate) fn take_pairing_token(&self, secret: &str) -> bool {
        let mut st = self.state.lock().unwrap();
        match &st.pairing {
            Some((t, at)) if at.elapsed() < PAIRING_TTL && ct_eq(t, secret) => {
                st.pairing = None;
                true
            }
            _ => false,
        }
    }

    /// `Some(remaining)` if a prior run of failed pairing/auth attempts has
    /// armed a backoff window that has not yet elapsed; `None` if a new
    /// attempt's credentials should be checked normally.
    pub(crate) fn pairing_throttled(&self) -> Option<Duration> {
        let st = self.state.lock().unwrap();
        match st.locked_until {
            Some(until) => {
                let now = Instant::now();
                (until > now).then(|| until - now)
            }
            None => None,
        }
    }

    /// Record a failed pairing/auth attempt (bad one-time token and bad
    /// device secret) and arm/extend the backoff window: 1s, 2s, 4s, ...
    /// capped at `MAX_PAIRING_BACKOFF`. A correct secret always succeeds
    /// immediately regardless of this window; it only throttles further
    /// wrong guesses.
    pub(crate) fn record_failed_pairing_attempt(&self) {
        let mut st = self.state.lock().unwrap();
        st.failed_attempts = (st.failed_attempts + 1).min(MAX_TRACKED_FAILURES);
        let shift = st.failed_attempts - 1;
        let backoff = (BASE_PAIRING_BACKOFF * (1u32 << shift)).min(MAX_PAIRING_BACKOFF);
        st.locked_until = Some(Instant::now() + backoff);
    }

    /// Clear the backoff after a successful `Hello`.
    pub(crate) fn record_successful_pairing_attempt(&self) {
        let mut st = self.state.lock().unwrap();
        st.failed_attempts = 0;
        st.locked_until = None;
    }

    pub(crate) fn pair_device(&self, id: &str, name: &str) -> String {
        self.devices.lock().unwrap().pair(id, name)
    }

    pub(crate) fn verify_device(&self, id: &str, secret: &str) -> bool {
        self.devices.lock().unwrap().verify(id, secret)
    }

    pub fn revoke_device(&self, id: &str) -> bool {
        self.devices.lock().unwrap().revoke(id)
    }

    pub fn paired_devices(&self) -> Vec<(String, String)> {
        self.devices.lock().unwrap().list()
    }

    // ---- session slot (one phone at a time) -------------------------------------

    pub(crate) fn try_acquire(&self) -> bool {
        self.busy
            .compare_exchange(false, true, Ordering::SeqCst, Ordering::SeqCst)
            .is_ok()
    }

    pub(crate) fn release_slot(&self) {
        self.busy.store(false, Ordering::SeqCst);
    }

    // ---- safety -----------------------------------------------------------------

    pub fn release_all(&self) {
        self.engine.lock().unwrap().release_all();
    }

    /// Emergency stop toggle. Returns the new "input enabled" state.
    pub fn toggle_emergency_stop(&self) -> bool {
        let mut e = self.engine.lock().unwrap();
        let on = !e.enabled();
        e.set_enabled(on);
        on
    }

    pub fn hello_ack_rejected(&self, reason: &str) -> ServerMsg {
        ServerMsg::HelloAck {
            accepted: false,
            protocol_version: PROTOCOL_VERSION,
            reason: Some(reason.into()),
            session_id: None,
            server_name: self.server_name.clone(),
            device_secret: None,
        }
    }
}
