//! Per-connection protocol logic. Pure (no sockets) so it is unit-testable.

use crate::agent::Agent;
use crate::audio::{self, SoundQueue};
use crate::util::random_hex;
use std::sync::Arc;
use ug_input_keyboard::Backend;
use ug_protocol::*;

pub struct Outcome {
    pub replies: Vec<ServerMsg>,
    pub close: bool,
}

impl Outcome {
    fn none() -> Self {
        Outcome {
            replies: vec![],
            close: false,
        }
    }
    fn reply(m: ServerMsg) -> Self {
        Outcome {
            replies: vec![m],
            close: false,
        }
    }
    fn close_with(m: ServerMsg) -> Self {
        Outcome {
            replies: vec![m],
            close: true,
        }
    }
}

fn err(code: &str, message: &str) -> ServerMsg {
    ServerMsg::Error {
        code: code.into(),
        message: message.into(),
    }
}

pub struct Session<B: Backend + 'static> {
    agent: Arc<Agent<B>>,
    authed: bool,
    holds_slot: bool,
    guard: SeqGuard,
    /// PC sound waiting to go to the phone.
    pub sound: Arc<SoundQueue>,
    recording: Option<audio::Running>,
    player: Option<audio::Player>,
}

impl<B: Backend + 'static> Session<B> {
    pub fn new(agent: Arc<Agent<B>>) -> Self {
        Session {
            agent,
            authed: false,
            holds_slot: false,
            guard: SeqGuard::default(),
            sound: Arc::default(),
            recording: None,
            player: None,
        }
    }

    pub fn authed(&self) -> bool {
        self.authed
    }

    /// Whether this is the one phone being served.
    pub fn holds_slot(&self) -> bool {
        self.holds_slot
    }

    pub fn handle(&mut self, msg: ClientMsg) -> Outcome {
        if let ClientMsg::Hello {
            protocol_version,
            device_id,
            device_name,
            secret,
        } = msg
        {
            return self.hello(protocol_version, &device_id, &device_name, &secret);
        }
        if !self.authed {
            return Outcome::close_with(err("not_authenticated", "send hello first"));
        }
        if let Some(seq) = msg.seq() {
            if !self.guard.accept(seq) {
                return Outcome::none(); // stale or replayed: drop silently
            }
        }
        let now = self.agent.now_ms();
        match msg {
            ClientMsg::Button { action, state, .. } => {
                self.agent.engine.lock().unwrap().handle_button(
                    &action,
                    state == ButtonState::Press,
                    now,
                );
                Outcome::none()
            }
            ClientMsg::Axis { action, x, y, .. } => {
                if x.is_finite() && y.is_finite() {
                    self.agent.engine.lock().unwrap().handle_axis(&action, x, y);
                }
                Outcome::none()
            }
            ClientMsg::Motion { action, dx, dy, .. } => {
                if dx.is_finite() && dy.is_finite() {
                    // Clamp a single delta so a glitchy phone cannot fling the cursor.
                    let (dx, dy) = (dx.clamp(-500.0, 500.0), dy.clamp(-500.0, 500.0));
                    self.agent
                        .engine
                        .lock()
                        .unwrap()
                        .handle_motion(&action, dx, dy);
                }
                Outcome::none()
            }
            ClientMsg::Trigger { action, value, .. } => {
                if value.is_finite() {
                    self.agent
                        .engine
                        .lock()
                        .unwrap()
                        .handle_trigger(&action, value, now);
                }
                Outcome::none()
            }
            ClientMsg::Text { text, .. } => {
                self.agent.engine.lock().unwrap().handle_text(&text);
                Outcome::none()
            }
            ClientMsg::Ping { seq, ts } => Outcome::reply(ServerMsg::Pong { seq, ts }),
            ClientMsg::SelectProfile { profile_id, .. } => {
                if self.agent.activate(&profile_id, None) {
                    Outcome::reply(self.agent.status())
                } else {
                    Outcome::reply(err("unknown_profile", "no such profile"))
                }
            }
            ClientMsg::GetStatus { .. } => Outcome::reply(self.agent.status()),
            ClientMsg::GetScreen { seq } => {
                // The emergency stop also stops the phone from watching the screen.
                if !self.agent.engine.lock().unwrap().enabled() {
                    return Outcome::reply(err("screen_unavailable", "emergency stop is on"));
                }
                match crate::screen::capture() {
                    Some((jpeg, width, height)) => Outcome::reply(ServerMsg::Screen {
                        seq,
                        width,
                        height,
                        jpeg,
                        control: true,
                    }),
                    None => Outcome::reply(err("screen_unavailable", "cannot read the screen")),
                }
            }
            ClientMsg::Pointer { x, y, .. } => {
                self.agent.engine.lock().unwrap().handle_pointer(x, y);
                Outcome::none()
            }
            ClientMsg::PhoneScreen { jpeg, .. } => {
                let mut screen = self.agent.phone_screen.lock().unwrap();
                if jpeg.is_empty() {
                    screen.stop();
                } else if !screen.frame(jpeg) {
                    return Outcome::reply(err("phone_screen_denied", "the PC said no"));
                }
                Outcome::none()
            }
            ClientMsg::PcSound { on, .. } => {
                self.recording = None;
                self.sound.take();
                if !on {
                    return Outcome::none();
                }
                if self.agent.engine.lock().unwrap().enabled() {
                    self.recording = audio::capture(self.sound.clone());
                }
                if self.recording.is_none() {
                    return Outcome::reply(err("sound_unavailable", "cannot record PC sound"));
                }
                Outcome::none()
            }
            ClientMsg::Mic { pcm, .. } => {
                if pcm.is_empty() || !self.agent.engine.lock().unwrap().enabled() {
                    self.player = None;
                    return Outcome::none();
                }
                if self.player.is_none() {
                    self.player = audio::Player::new();
                }
                match self.player.as_mut() {
                    Some(player) => {
                        player.play(&pcm);
                        Outcome::none()
                    }
                    None => Outcome::reply(err("mic_unavailable", "cannot play on this PC")),
                }
            }
            ClientMsg::ReleaseAll { .. } => {
                self.agent.release_all();
                Outcome::none()
            }
            ClientMsg::Bye => {
                self.agent.release_all();
                Outcome {
                    replies: vec![],
                    close: true,
                }
            }
            ClientMsg::Hello { .. } => unreachable!("handled above"),
        }
    }

    fn hello(&mut self, ver: u32, device_id: &str, device_name: &str, secret: &str) -> Outcome {
        if self.authed {
            return Outcome::reply(err("already_authenticated", "hello sent twice"));
        }
        if check_version(ver).is_err() {
            return Outcome::close_with(
                self.agent
                    .hello_ack_rejected("unsupported_protocol_version"),
            );
        }
        if device_id.is_empty() || device_id.len() > 64 || device_name.len() > 64 {
            return Outcome::close_with(self.agent.hello_ack_rejected("bad_device_info"));
        }
        // Decide the credential first so a wrong secret never reveals "busy".
        let mut new_secret = None;
        if self.agent.take_pairing_token(secret) {
            new_secret = Some(self.agent.pair_device(device_id, device_name));
            self.agent.record_successful_pairing_attempt();
        } else if self.agent.verify_device(device_id, secret) {
            self.agent.record_successful_pairing_attempt();
        } else {
            // Wrong token/secret: a repeat offender gets throttled instead of
            // being told anything new about *why* it failed. Correct
            // credentials above are never delayed by this, even right after
            // someone else's failed guess.
            if let Some(remaining) = self.agent.pairing_throttled() {
                return Outcome::close_with(ServerMsg::HelloAck {
                    accepted: false,
                    protocol_version: PROTOCOL_VERSION,
                    reason: Some(format!("rate_limited:{}s", remaining.as_secs().max(1))),
                    session_id: None,
                    server_name: self.agent.server_name.clone(),
                    device_secret: None,
                });
            }
            self.agent.record_failed_pairing_attempt();
            return Outcome::close_with(self.agent.hello_ack_rejected("not_paired"));
        }
        if !self.agent.try_acquire() {
            return Outcome::close_with(self.agent.hello_ack_rejected("busy"));
        }
        self.holds_slot = true;
        self.authed = true;
        Outcome::reply(ServerMsg::HelloAck {
            accepted: true,
            protocol_version: PROTOCOL_VERSION,
            reason: None,
            session_id: Some(random_hex(8)),
            server_name: self.agent.server_name.clone(),
            device_secret: new_secret,
        })
    }
}

impl<B: Backend + 'static> Drop for Session<B> {
    fn drop(&mut self) {
        // Disconnect, timeout or crash: nothing may stay pressed.
        self.agent.release_all();
        if self.holds_slot {
            self.agent.phone_screen.lock().unwrap().stop();
            self.agent.release_slot();
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::devices::DeviceStore;
    use ug_core::model::*;
    use ug_input_keyboard::{Cmd, MockBackend};

    fn profile() -> Profile {
        let mut p = Profile::new("demo", "Demo");
        p.process_names.push("demo.exe".into());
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

    fn agent() -> Arc<Agent<MockBackend>> {
        let a = Arc::new(Agent::new(
            MockBackend::default(),
            DeviceStore::in_memory(),
            "Test PC",
        ));
        assert!(a.set_profiles(vec![profile()]).is_empty());
        a
    }

    fn hello(secret: &str) -> ClientMsg {
        ClientMsg::Hello {
            protocol_version: PROTOCOL_VERSION,
            device_id: "phone1".into(),
            device_name: "Phone".into(),
            secret: secret.into(),
        }
    }

    fn accepted(o: &Outcome) -> bool {
        matches!(
            o.replies.first(),
            Some(ServerMsg::HelloAck { accepted: true, .. })
        )
    }

    fn pair(a: &Arc<Agent<MockBackend>>) -> (Session<MockBackend>, String) {
        let tok = a.new_pairing_token();
        pair_with(a, &tok)
    }

    fn pair_with(a: &Arc<Agent<MockBackend>>, tok: &str) -> (Session<MockBackend>, String) {
        let mut s = Session::new(a.clone());
        let o = s.handle(hello(tok));
        assert!(accepted(&o));
        let Some(ServerMsg::HelloAck {
            device_secret: Some(sec),
            ..
        }) = o.replies.into_iter().next()
        else {
            panic!("no device secret")
        };
        (s, sec)
    }

    fn press(seq: u64, st: ButtonState) -> ClientMsg {
        ClientMsg::Button {
            seq,
            action: "JUMP".into(),
            state: st,
        }
    }

    #[test]
    fn pairing_token_is_one_time_and_reconnect_uses_device_secret() {
        let a = agent();
        let tok = a.new_pairing_token();
        let (s1, secret) = pair_with(&a, &tok);
        drop(s1);
        // old token no longer works
        let mut s = Session::new(a.clone());
        assert!(!accepted(&s.handle(hello(&tok))));
        // device secret works
        let mut s = Session::new(a.clone());
        assert!(accepted(&s.handle(hello(&secret))));
        // wrong secret rejected
        drop(s);
        let mut s = Session::new(a.clone());
        let o = s.handle(hello("nope"));
        assert!(!accepted(&o) && o.close);
    }

    #[test]
    fn input_before_hello_is_refused() {
        let a = agent();
        a.activate("demo", None);
        let mut s = Session::new(a.clone());
        let o = s.handle(press(1, ButtonState::Press));
        assert!(o.close);
        assert_eq!(a.engine.lock().unwrap().held_count(), 0);
    }

    #[test]
    fn button_press_reaches_backend_and_disconnect_releases() {
        let a = agent();
        a.activate("demo", None);
        let (mut s, _) = pair(&a);
        a.engine.lock().unwrap().backend_mut().log.clear();
        s.handle(press(1, ButtonState::Press));
        assert_eq!(a.engine.lock().unwrap().held_count(), 1);
        drop(s); // simulate disconnect
        let e = a.engine.lock().unwrap();
        assert_eq!(e.held_count(), 0);
        assert!(e.backend().log.contains(&Cmd::KeyUp {
            vk: 0x20,
            extended: false
        }));
    }

    #[test]
    fn replayed_sequence_numbers_are_dropped() {
        let a = agent();
        a.activate("demo", None);
        let (mut s, _) = pair(&a);
        s.handle(press(5, ButtonState::Press));
        s.handle(press(6, ButtonState::Release));
        s.handle(press(5, ButtonState::Press)); // replay
        assert_eq!(a.engine.lock().unwrap().held_count(), 0);
    }

    #[test]
    fn screen_is_refused_before_hello_and_during_emergency_stop() {
        let a = agent();
        let mut stranger = Session::new(a.clone());
        assert!(stranger.handle(ClientMsg::GetScreen { seq: 1 }).close);
        let (mut s, _) = pair(&a);
        assert!(!a.toggle_emergency_stop());
        let o = s.handle(ClientMsg::GetScreen { seq: 1 });
        assert!(matches!(o.replies.first(), Some(ServerMsg::Error { .. })));
    }

    #[test]
    fn phone_screen_needs_a_yes_and_ends_with_the_connection() {
        let a = agent();
        let (mut s, _) = pair(&a);
        let frame = |seq| ClientMsg::PhoneScreen {
            seq,
            jpeg: "abc".into(),
        };
        s.handle(frame(1));
        let request = a.phone_screen.lock().unwrap().take_question().unwrap();
        assert!(a.phone_screen.lock().unwrap().answer(request, true));
        s.handle(frame(2));
        assert!(a.phone_screen.lock().unwrap().picture().is_some());
        drop(s);
        assert!(a.phone_screen.lock().unwrap().picture().is_none());
    }

    #[test]
    fn only_one_phone_at_a_time() {
        let a = agent();
        let (_s1, secret) = pair(&a);
        let mut s2 = Session::new(a.clone());
        let o = s2.handle(hello(&secret));
        assert!(matches!(
            o.replies.first(),
            Some(ServerMsg::HelloAck { accepted: false, reason: Some(r), .. }) if r == "busy"
        ));
    }

    #[test]
    fn select_profile_and_status_and_emergency_stop() {
        let a = agent();
        let (mut s, _) = pair(&a);
        let o = s.handle(ClientMsg::SelectProfile {
            seq: 1,
            profile_id: "demo".into(),
        });
        assert!(matches!(
            o.replies.first(),
            Some(ServerMsg::Status { active_profile: Some(p), .. }) if p == "demo"
        ));
        let o = s.handle(ClientMsg::SelectProfile {
            seq: 2,
            profile_id: "zzz".into(),
        });
        assert!(matches!(o.replies.first(), Some(ServerMsg::Error { .. })));
        assert!(!a.toggle_emergency_stop());
        s.handle(press(3, ButtonState::Press));
        assert_eq!(
            a.engine.lock().unwrap().held_count(),
            0,
            "blocked by emergency stop"
        );
        let o = s.handle(ClientMsg::GetStatus { seq: 4 });
        assert!(matches!(
            o.replies.first(),
            Some(ServerMsg::Status {
                input_enabled: false,
                ..
            })
        ));
    }

    #[test]
    fn foreground_detection_switches_profile_once() {
        let a = agent();
        assert_eq!(a.on_foreground(Some("explorer.exe")), None);
        assert_eq!(a.on_foreground(Some("DEMO.EXE")), Some("demo".into()));
        assert_eq!(a.on_foreground(Some("DEMO.EXE")), None);
        assert_eq!(a.active_profile_id().as_deref(), Some("demo"));
    }

    #[test]
    fn foreground_detection_reverts_to_no_game_when_game_closes() {
        let a = agent();
        assert_eq!(a.on_foreground(Some("DEMO.EXE")), Some("demo".into()));
        assert_eq!(a.active_profile_id().as_deref(), Some("demo"));
        a.engine.lock().unwrap().handle_button("JUMP", true, 0);
        assert_eq!(a.engine.lock().unwrap().held_count(), 1);
        // The game process closed; some other window (could also be `None`,
        // no foreground window at all) is now in front.
        assert_eq!(a.on_foreground(Some("explorer.exe")), None);
        assert_eq!(a.active_profile_id(), None);
        // Held input must actually be released, not just the label cleared.
        assert_eq!(a.engine.lock().unwrap().held_count(), 0);
    }

    #[test]
    fn foreground_detection_reverts_on_no_foreground_window_too() {
        let a = agent();
        assert_eq!(a.on_foreground(Some("DEMO.EXE")), Some("demo".into()));
        // `None` means `GetForegroundWindow` found nothing at all.
        assert_eq!(a.on_foreground(None), None);
        assert_eq!(a.active_profile_id(), None);
    }

    #[test]
    fn foreground_detection_never_overrides_a_manual_profile_pick() {
        let a = agent();
        // The user (or `SelectProfile`) picked this profile by hand.
        assert!(a.activate("demo", None));
        assert_eq!(a.active_profile_id().as_deref(), Some("demo"));
        // A non-matching window comes to the front; the manual choice must stick.
        assert_eq!(a.on_foreground(Some("explorer.exe")), None);
        assert_eq!(a.active_profile_id().as_deref(), Some("demo"));
    }

    #[test]
    fn repeated_wrong_secret_is_throttled_but_a_correct_one_never_waits() {
        let a = agent();
        let mut s1 = Session::new(a.clone());
        let o1 = s1.handle(hello("nope"));
        assert!(o1.close && !accepted(&o1));
        assert!(matches!(
            o1.replies.first(),
            Some(ServerMsg::HelloAck { reason: Some(r), .. }) if r == "not_paired"
        ));
        // Immediately retrying with another wrong secret is throttled, not
        // given a fresh "not_paired" answer.
        let mut s2 = Session::new(a.clone());
        let o2 = s2.handle(hello("still-nope"));
        assert!(matches!(
            o2.replies.first(),
            Some(ServerMsg::HelloAck { accepted: false, reason: Some(r), .. })
                if r.starts_with("rate_limited")
        ));
        // The real device, with its real pairing token, is never delayed by
        // someone else's wrong guesses.
        let tok = a.new_pairing_token();
        let (s, _secret) = pair_with(&a, &tok);
        assert!(s.authed());
    }

    #[test]
    fn bad_version_and_ping() {
        let a = agent();
        let mut s = Session::new(a.clone());
        let o = s.handle(ClientMsg::Hello {
            protocol_version: 99,
            device_id: "x".into(),
            device_name: "x".into(),
            secret: "x".into(),
        });
        assert!(o.close);
        let (mut s, _) = pair(&a);
        let o = s.handle(ClientMsg::Ping { seq: 1, ts: 42 });
        assert_eq!(o.replies, vec![ServerMsg::Pong { seq: 1, ts: 42 }]);
    }
}
