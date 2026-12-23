//! The phone's screen on the PC: nothing is kept or shown until the PC's owner says yes.

use std::sync::Arc;
use tokio::sync::Notify;
use ug_protocol::PhoneEvent;

/// Input waiting for the phone beyond this is dropped.
const MAX_QUEUED: usize = 64;

#[derive(Debug, Default, Clone, Copy, PartialEq, Eq)]
enum Consent {
    #[default]
    NotAsked,
    Waiting,
    Allowed,
    Denied,
}

#[derive(Debug, Default)]
pub struct PhoneScreen {
    consent: Consent,
    /// Changes every time sharing starts or stops, so an old pop-up cannot allow a new request.
    request: u64,
    /// The pop-up for `request` has been handed out.
    asked: bool,
    jpeg: Option<String>,
    input: Vec<PhoneEvent>,
    /// Wakes the phone's connection when there is input to send.
    pub input_ready: Arc<Notify>,
}

impl PhoneScreen {
    /// A picture arrived. Returns `false` if the owner said no.
    pub fn frame(&mut self, jpeg: String) -> bool {
        match self.consent {
            Consent::NotAsked => {
                self.consent = Consent::Waiting;
                self.request += 1;
                self.asked = false;
            }
            Consent::Allowed => self.jpeg = Some(jpeg),
            Consent::Waiting => {}
            Consent::Denied => return false,
        }
        true
    }

    /// Sharing stopped or the phone left: the next time asks again.
    pub fn stop(&mut self) {
        self.consent = Consent::NotAsked;
        self.request += 1;
        self.jpeg = None;
        self.input.clear();
    }

    /// Mouse or keyboard input from the view. Ignored unless the owner said yes.
    pub fn control(&mut self, event: PhoneEvent) {
        if !self.allowed() || self.input.len() >= MAX_QUEUED {
            return;
        }
        // Letters typed quickly travel as one piece of text.
        match (self.input.last_mut(), &event) {
            (Some(PhoneEvent::Text { text }), PhoneEvent::Text { text: more }) => {
                text.push_str(more)
            }
            _ => self.input.push(event),
        }
        self.input_ready.notify_one();
    }

    pub fn take_input(&mut self) -> Vec<PhoneEvent> {
        std::mem::take(&mut self.input)
    }

    /// The request that needs a pop-up now, returned only once.
    pub fn take_question(&mut self) -> Option<u64> {
        if self.consent != Consent::Waiting || self.asked {
            return None;
        }
        self.asked = true;
        Some(self.request)
    }

    /// Returns `true` if this answer started the picture.
    pub fn answer(&mut self, request: u64, yes: bool) -> bool {
        if request != self.request || self.consent != Consent::Waiting {
            return false;
        }
        self.consent = if yes {
            Consent::Allowed
        } else {
            Consent::Denied
        };
        yes
    }

    pub fn allowed(&self) -> bool {
        self.consent == Consent::Allowed
    }

    /// The PC's owner closed the view: the phone is told to stop.
    pub fn close(&mut self) {
        if self.consent == Consent::Allowed {
            self.consent = Consent::Denied;
            self.jpeg = None;
            self.input.clear();
        }
    }

    pub fn picture(&self) -> Option<String> {
        self.jpeg.clone()
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn nothing_is_shown_before_yes() {
        let mut s = PhoneScreen::default();
        assert!(s.frame("a".into()));
        assert_eq!(s.picture(), None);
        let request = s.take_question().unwrap();
        assert_eq!(s.take_question(), None, "one pop-up per request");
        assert!(s.answer(request, true));
        assert!(s.frame("b".into()));
        assert_eq!(s.picture().as_deref(), Some("b"));
    }

    #[test]
    fn no_refuses_until_sharing_is_started_again() {
        let mut s = PhoneScreen::default();
        s.frame("a".into());
        let request = s.take_question().unwrap();
        assert!(!s.answer(request, false));
        assert!(!s.frame("b".into()));
        s.stop();
        assert!(s.frame("c".into()));
        assert!(s.take_question().is_some());
    }

    #[test]
    fn input_reaches_the_phone_only_while_the_view_is_allowed() {
        let key = || PhoneEvent::Key { key: "back".into() };
        let text = |t: &str| PhoneEvent::Text { text: t.into() };
        let mut s = PhoneScreen::default();
        s.control(key());
        s.frame("a".into());
        s.control(key());
        assert!(s.take_input().is_empty());
        let request = s.take_question().unwrap();
        s.answer(request, true);
        s.control(text("a"));
        s.control(text("b"));
        s.control(key());
        assert_eq!(s.take_input(), vec![text("ab"), key()]);
        s.control(key());
        s.close();
        assert!(s.take_input().is_empty());
    }

    #[test]
    fn closing_the_view_stops_the_phone() {
        let mut s = PhoneScreen::default();
        s.frame("a".into());
        let request = s.take_question().unwrap();
        s.answer(request, true);
        s.close();
        assert!(!s.allowed());
        assert!(!s.frame("b".into()));
    }

    #[test]
    fn an_old_pop_up_cannot_allow_a_new_request() {
        let mut s = PhoneScreen::default();
        s.frame("a".into());
        let old = s.take_question().unwrap();
        s.stop();
        s.frame("b".into());
        assert!(!s.answer(old, true));
        s.frame("c".into());
        assert_eq!(s.picture(), None);
    }
}
