//! Per-connection protocol logic. Pure (no sockets) so it is unit-testable.

use crate::agent::Agent;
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
}

impl<B: Backend + 'static> Session<B> {
    pub fn new(agent: Arc<Agent<B>>) -> Self {
        Session {
            agent,
            authed: false,
            holds_slot: false,
            guard: SeqGuard::default(),
        }
    }

    pub fn authed(&self) -> bool {
        self.authed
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
            ClientMsg::Ping { seq, ts } => Outcome::reply(ServerMsg::Pong { seq, ts }),
            ClientMsg::SelectProfile { profile_id, .. } => {
                if self.agent.activate(&profile_id, None) {
                    Outcome::reply(self.agent.status())
                } else {
                    Outcome::reply(err("unknown_profile", "no such profile"))
                }
            }
            ClientMsg::GetStatus { .. } => Outcome::reply(self.agent.status()),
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
        } else if !self.agent.verify_device(device_id, secret) {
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
