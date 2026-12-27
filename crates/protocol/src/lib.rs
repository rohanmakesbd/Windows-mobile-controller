//! Versioned wire protocol between the Android client and the Windows agent.
//!
//! Transport: one TLS-protected TCP connection, newline-delimited JSON
//! (one message per line). Input events travel on the same connection with
//! TCP_NODELAY set; every message after `Hello` carries a strictly increasing
//! sequence number so stale/replayed messages can be dropped.

use serde::{Deserialize, Serialize};

pub const PROTOCOL_VERSION: u32 = 1;
/// Oldest client protocol version the agent still accepts.
pub const MIN_PROTOCOL_VERSION: u32 = 1;
pub const DEFAULT_PORT: u16 = 47615;
/// Lines longer than this are rejected (DoS guard).
pub const MAX_LINE_BYTES: usize = 64 * 1024;
/// Limit for a paired phone, whose screen pictures are far longer than input.
pub const MAX_SCREEN_LINE_BYTES: usize = 1024 * 1024;

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum ButtonState {
    Press,
    Release,
}

/// Messages sent by the phone.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(tag = "t", rename_all = "snake_case")]
pub enum ClientMsg {
    Hello {
        protocol_version: u32,
        device_id: String,
        device_name: String,
        /// One-time pairing token from the QR code (first connection) or the
        /// long-lived device secret returned by `HelloAck` (reconnect).
        secret: String,
    },
    /// Digital control (button / d-pad direction).
    Button {
        seq: u64,
        action: String,
        state: ButtonState,
    },
    /// Analog 2-axis control, each axis in -1.0..=1.0 (stick, camera pad).
    Axis {
        seq: u64,
        action: String,
        x: f32,
        y: f32,
    },
    /// Relative motion, e.g. touchpad / gyro delta (pixels or counts).
    Motion {
        seq: u64,
        action: String,
        dx: f32,
        dy: f32,
    },
    /// Analog 1-axis (trigger) 0.0..=1.0.
    Trigger {
        seq: u64,
        action: String,
        value: f32,
    },
    /// Text typed on the phone, sent to the PC as Unicode (any language, emoji).
    Text {
        seq: u64,
        text: String,
    },
    Ping {
        seq: u64,
        ts: u64,
    },
    /// Ask the agent to switch profile (manual game selection).
    SelectProfile {
        seq: u64,
        profile_id: String,
    },
    /// Phone requests the list of profiles / current status.
    GetStatus {
        seq: u64,
    },
    /// Phone asks for one picture of the PC screen.
    GetScreen {
        seq: u64,
    },
    /// Put the PC's mouse pointer at a place on the primary monitor. Each value
    /// is a share of its width or height, 0.0..=1.0 from the top left. Sent only
    /// after a `Screen` with `control` set; clicks travel as `Button` messages.
    Pointer {
        seq: u64,
        x: f32,
        y: f32,
    },
    /// The phone shows its own screen on the PC: a base64 JPEG, or empty when it stops.
    PhoneScreen {
        seq: u64,
        jpeg: String,
    },
    /// Start or stop sending the PC's sound to the phone.
    PcSound {
        seq: u64,
        on: bool,
    },
    /// Phone microphone: base64 of 16 kHz mono 16-bit PCM, or empty when it stops.
    Mic {
        seq: u64,
        pcm: String,
    },
    /// Phone is going away (screen off, app closed): release everything.
    ReleaseAll {
        seq: u64,
    },
    Bye,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct ProfileSummary {
    pub profile_id: String,
    pub game_name: String,
    pub input_mode: String,
    /// "verified" | "suggested" | "needs_verification" (never "detected" unless verified)
    pub confidence: String,
    pub actions: Vec<ActionSummary>,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct ActionSummary {
    pub id: String,
    pub display_name: String,
    pub control_type: String,
}

/// One thing the PC's owner did on the phone view. Positions are shares of the
/// phone's screen, 0.0..=1.0 from the top left.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(tag = "k", rename_all = "snake_case")]
pub enum PhoneEvent {
    /// A click, long press or drag: finger down at the first point, up at the second.
    Gesture {
        x0: f32,
        y0: f32,
        x1: f32,
        y1: f32,
        ms: u32,
    },
    Text {
        text: String,
    },
    /// "back" | "home" | "recents" | "backspace" | "enter"
    Key {
        key: String,
    },
}

/// Messages sent by the agent.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(tag = "t", rename_all = "snake_case")]
pub enum ServerMsg {
    HelloAck {
        accepted: bool,
        protocol_version: u32,
        reason: Option<String>,
        session_id: Option<String>,
        server_name: String,
        /// Long-lived per-device secret, only set when pairing succeeded with a token.
        device_secret: Option<String>,
    },
    Pong {
        seq: u64,
        ts: u64,
    },
    Status {
        active_game: Option<String>,
        active_profile: Option<String>,
        profiles: Vec<ProfileSummary>,
        /// `false` while the emergency stop is engaged.
        input_enabled: bool,
    },
    Error {
        code: String,
        message: String,
    },
    /// Mouse and keyboard input for the phone, sent only while it shows its screen.
    PhoneInput {
        events: Vec<PhoneEvent>,
    },
    /// A piece of the PC's sound: base64 of 16-bit interleaved PCM.
    Audio {
        rate: u32,
        channels: u16,
        pcm: String,
    },
    /// Answer to `GetScreen`: a base64 JPEG of the primary monitor.
    Screen {
        seq: u64,
        width: u16,
        height: u16,
        jpeg: String,
        /// This PC understands `Pointer`, so the phone may control it by touch.
        #[serde(default)]
        control: bool,
    },
}

#[derive(Debug, thiserror::Error)]
pub enum ProtocolError {
    #[error("line too long")]
    TooLong,
    #[error("bad json: {0}")]
    Json(#[from] serde_json::Error),
    #[error("unsupported protocol version {0}")]
    Version(u32),
}

pub fn encode<T: Serialize>(msg: &T) -> String {
    let mut s = serde_json::to_string(msg).expect("serialisable");
    s.push('\n');
    s
}

pub fn decode<'a, T: Deserialize<'a>>(line: &'a str) -> Result<T, ProtocolError> {
    decode_up_to(line, MAX_LINE_BYTES)
}

/// `decode` with another length limit, for the longer lines of a paired phone.
pub fn decode_up_to<'a, T: Deserialize<'a>>(
    line: &'a str,
    limit: usize,
) -> Result<T, ProtocolError> {
    if line.len() > limit {
        return Err(ProtocolError::TooLong);
    }
    Ok(serde_json::from_str(line.trim())?)
}

impl ClientMsg {
    /// Sequence number, if the message carries one.
    pub fn seq(&self) -> Option<u64> {
        match self {
            ClientMsg::Button { seq, .. }
            | ClientMsg::Axis { seq, .. }
            | ClientMsg::Motion { seq, .. }
            | ClientMsg::Trigger { seq, .. }
            | ClientMsg::Text { seq, .. }
            | ClientMsg::Ping { seq, .. }
            | ClientMsg::SelectProfile { seq, .. }
            | ClientMsg::GetStatus { seq }
            | ClientMsg::GetScreen { seq }
            | ClientMsg::Pointer { seq, .. }
            | ClientMsg::PhoneScreen { seq, .. }
            | ClientMsg::PcSound { seq, .. }
            | ClientMsg::Mic { seq, .. }
            | ClientMsg::ReleaseAll { seq } => Some(*seq),
            ClientMsg::Hello { .. } | ClientMsg::Bye => None,
        }
    }
}

/// Rejects replayed / out-of-order messages. Motion deltas must not be
/// replayed, so anything with `seq <= last` is dropped.
#[derive(Debug, Default)]
pub struct SeqGuard {
    last: Option<u64>,
}

impl SeqGuard {
    pub fn accept(&mut self, seq: u64) -> bool {
        match self.last {
            Some(l) if seq <= l => false,
            _ => {
                self.last = Some(seq);
                true
            }
        }
    }
}

pub fn check_version(v: u32) -> Result<(), ProtocolError> {
    if (MIN_PROTOCOL_VERSION..=PROTOCOL_VERSION).contains(&v) {
        Ok(())
    } else {
        Err(ProtocolError::Version(v))
    }
}

/// QR payload: `ugp://<host>:<port>?fp=<sha256 hex of server cert>&tok=<token>&name=<pc name>`
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct PairingInfo {
    pub host: String,
    pub port: u16,
    pub fingerprint: String,
    pub token: String,
    pub name: String,
}

impl PairingInfo {
    pub fn to_uri(&self) -> String {
        format!(
            "ugp://{}:{}?fp={}&tok={}&name={}",
            self.host,
            self.port,
            self.fingerprint,
            self.token,
            pct_encode(&self.name)
        )
    }

    pub fn parse(uri: &str) -> Option<PairingInfo> {
        let rest = uri.strip_prefix("ugp://")?;
        let (hostport, query) = rest.split_once('?')?;
        let (host, port) = hostport.rsplit_once(':')?;
        let port: u16 = port.parse().ok()?;
        let (mut fp, mut tok, mut name) = (None, None, String::new());
        for kv in query.split('&') {
            let (k, v) = kv.split_once('=')?;
            match k {
                "fp" => fp = Some(v.to_string()),
                "tok" => tok = Some(v.to_string()),
                "name" => name = pct_decode(v),
                _ => {}
            }
        }
        Some(PairingInfo {
            host: host.to_string(),
            port,
            fingerprint: fp?,
            token: tok?,
            name,
        })
    }
}

/// LAN discovery (UDP broadcast), a convenience alongside the QR/manual-IP
/// pairing path -- never the only way to find the agent, and never
/// sufficient on its own to pair: the one-time token is deliberately left
/// out, so a device still needs the QR code or a manually typed token.
pub const DISCOVERY_REQUEST_MAGIC: &str = "UGP_DISCOVER_V1";
pub const DISCOVERY_DEFAULT_PORT: u16 = 47616;

/// What the agent broadcasts back: everything `PairingInfo` has, minus the
/// one-time token, plus the host so the phone doesn't have to rely on
/// guessing the sender's address from the UDP packet.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct DiscoveryResponse {
    pub magic: String,
    pub host: String,
    pub port: u16,
    pub fingerprint: String,
    pub name: String,
}

impl DiscoveryResponse {
    pub const MAGIC: &'static str = "UGP_AGENT_V1";

    pub fn new(
        host: impl Into<String>,
        port: u16,
        fingerprint: impl Into<String>,
        name: impl Into<String>,
    ) -> Self {
        DiscoveryResponse {
            magic: Self::MAGIC.to_string(),
            host: host.into(),
            port,
            fingerprint: fingerprint.into(),
            name: name.into(),
        }
    }

    pub fn encode(&self) -> Vec<u8> {
        serde_json::to_vec(self).expect("DiscoveryResponse always serializes")
    }

    /// `None` for anything that isn't a well-formed response with the
    /// expected magic -- including garbage from something that isn't this
    /// agent at all, which must never be treated as a real reply.
    pub fn decode(bytes: &[u8]) -> Option<DiscoveryResponse> {
        let r: DiscoveryResponse = serde_json::from_slice(bytes).ok()?;
        (r.magic == Self::MAGIC).then_some(r)
    }
}

fn pct_encode(s: &str) -> String {
    let mut out = String::new();
    for b in s.bytes() {
        if b.is_ascii_alphanumeric() || b"-_.~".contains(&b) {
            out.push(b as char);
        } else {
            out.push_str(&format!("%{b:02X}"));
        }
    }
    out
}

fn pct_decode(s: &str) -> String {
    let b = s.as_bytes();
    let mut out = Vec::new();
    let mut i = 0;
    while i < b.len() {
        if b[i] == b'%' && i + 2 < b.len() {
            let hex = std::str::from_utf8(&b[i + 1..i + 3]).ok();
            if let Some(v) = hex.and_then(|h| u8::from_str_radix(h, 16).ok()) {
                out.push(v);
                i += 3;
                continue;
            }
        }
        out.push(b[i]);
        i += 1;
    }
    String::from_utf8_lossy(&out).into_owned()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn roundtrip_messages() {
        let m = ClientMsg::Button {
            seq: 7,
            action: "JUMP".into(),
            state: ButtonState::Press,
        };
        let line = encode(&m);
        assert!(line.ends_with('\n'));
        assert_eq!(decode::<ClientMsg>(&line).unwrap(), m);
        let a = ClientMsg::Axis {
            seq: 8,
            action: "MOVE".into(),
            x: 0.5,
            y: -1.0,
        };
        assert_eq!(decode::<ClientMsg>(&encode(&a)).unwrap(), a);
    }

    #[test]
    fn pointer_message_and_old_screen_reply() {
        let m = ClientMsg::Pointer {
            seq: 9,
            x: 0.25,
            y: 1.0,
        };
        assert_eq!(decode::<ClientMsg>(&encode(&m)).unwrap(), m);
        assert_eq!(m.seq(), Some(9));
        // A PC from before touch control sends no `control` field.
        let old = r#"{"t":"screen","seq":1,"width":2,"height":2,"jpeg":""}"#;
        assert!(matches!(
            decode::<ServerMsg>(old).unwrap(),
            ServerMsg::Screen { control: false, .. }
        ));
    }

    #[test]
    fn rejects_garbage_and_oversize() {
        assert!(decode::<ClientMsg>("not json").is_err());
        let big = "x".repeat(MAX_LINE_BYTES + 1);
        assert!(matches!(
            decode::<ClientMsg>(&big),
            Err(ProtocolError::TooLong)
        ));
    }

    #[test]
    fn seq_guard_drops_replays() {
        let mut g = SeqGuard::default();
        assert!(g.accept(1));
        assert!(g.accept(5));
        assert!(!g.accept(5));
        assert!(!g.accept(3));
        assert!(g.accept(6));
    }

    #[test]
    fn version_negotiation() {
        assert!(check_version(1).is_ok());
        assert!(check_version(0).is_err());
        assert!(check_version(PROTOCOL_VERSION + 1).is_err());
    }

    #[test]
    fn pairing_uri_roundtrip() {
        let p = PairingInfo {
            host: "192.168.0.5".into(),
            port: 47615,
            fingerprint: "ab12".into(),
            token: "tok123".into(),
            name: "My PC & Co".into(),
        };
        assert_eq!(PairingInfo::parse(&p.to_uri()), Some(p));
        assert_eq!(PairingInfo::parse("http://x"), None);
    }

    #[test]
    fn discovery_response_roundtrip_and_rejects_garbage() {
        let r = DiscoveryResponse::new("192.168.0.5", 47615, "ab12", "My PC & Co");
        assert_eq!(DiscoveryResponse::decode(&r.encode()), Some(r));
        // Not JSON at all.
        assert_eq!(DiscoveryResponse::decode(b"not json"), None);
        // Well-formed JSON, but not this agent's reply (wrong/missing magic):
        // must never be accepted as a real agent response.
        let spoofed = serde_json::json!({
            "magic": "something_else",
            "host": "1.2.3.4",
            "port": 1,
            "fingerprint": "x",
            "name": "y"
        });
        assert_eq!(
            DiscoveryResponse::decode(spoofed.to_string().as_bytes()),
            None
        );
    }
}
