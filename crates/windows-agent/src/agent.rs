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

struct State {
    profiles: Vec<Profile>,
    active: Option<String>,
    active_game: Option<String>,
    pairing: Option<(String, Instant)>,
    last_foreground: Option<String>,
}

pub struct Agent<B: Backend + 'static> {
    pub engine: Mutex<Engine<B>>,
    state: Mutex<State>,
    devices: Mutex<DeviceStore>,
    start: Instant,
    pub server_name: String,
    busy: AtomicBool,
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
            }),
            devices: Mutex::new(devices),
            start: Instant::now(),
            server_name: server_name.to_string(),
            busy: AtomicBool::new(false),
        }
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

    /// Activate a profile by id (manual selection). Releases all held input first.
    pub fn activate(&self, profile_id: &str, game: Option<&str>) -> bool {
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
        }
        self.engine.lock().unwrap().set_profile(None);
    }

    /// Called by the foreground-window poller. Switches profile when a known
    /// game comes to the front. Returns the id of the newly activated profile.
    pub fn on_foreground(&self, process_name: Option<&str>) -> Option<String> {
        let id = {
            let mut st = self.state.lock().unwrap();
            let name = process_name?.to_string();
            if st.last_foreground.as_deref() == Some(name.as_str()) {
                return None;
            }
            st.last_foreground = Some(name.clone());
            let hit = st.profiles.iter().find(|p| p.matches_process(&name))?;
            if st.active.as_deref() == Some(hit.profile_id.as_str()) {
                return None;
            }
            hit.profile_id.clone()
        };
        self.activate(&id, None).then_some(id)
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
