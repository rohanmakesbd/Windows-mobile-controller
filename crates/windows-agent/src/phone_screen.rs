//! The phone's screen on the PC: nothing is kept or shown until the PC's owner says yes.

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
