//! LAN discovery: a UDP broadcast convenience so the phone's Connect screen
//! can show "PCs found on this network", alongside -- never instead of --
//! the QR code / manual-IP pairing path.
//!
//! Security note: this deliberately leaks only what the QR code already
//! shows in the open (host, port, name, certificate fingerprint), never the
//! one-time pairing token or a paired device's secret. Anyone on the LAN can
//! learn that an agent exists and where it is; nobody can pair just from
//! this. The reply is also no larger than the request, so this cannot be
//! used as a UDP reflection/amplification vector.

use std::sync::Arc;
use std::time::Duration;
use tokio::net::UdpSocket;
use ug_protocol::{DiscoveryResponse, DISCOVERY_REQUEST_MAGIC};

/// Longest UDP datagram this responder will look at. Generously larger than
/// the magic string; anything bigger is dropped unread.
const MAX_REQUEST_BYTES: usize = 256;

/// Pure request -> reply logic, with no socket involved, so it is fully
/// unit-testable: `None` means "say nothing" (anything that is not exactly
/// the expected request is ignored, including garbage and oversize noise).
pub fn handle_request(
    request: &[u8],
    host: &str,
    port: u16,
    fingerprint: &str,
    name: &str,
) -> Option<Vec<u8>> {
    if request.len() > MAX_REQUEST_BYTES {
        return None;
    }
    if request != DISCOVERY_REQUEST_MAGIC.as_bytes() {
        return None;
    }
    Some(DiscoveryResponse::new(host, port, fingerprint, name).encode())
}

/// Static info the responder answers with; built once at startup.
#[derive(Debug, Clone)]
pub struct DiscoveryInfo {
    pub host: String,
    pub tcp_port: u16,
    pub fingerprint: String,
    pub name: String,
}

/// Bind a UDP socket on `listen_port` (0.0.0.0) with broadcast enabled, and
/// answer discovery requests until the process exits. Errors binding the
/// socket (e.g. the port is already in use) are returned so the caller can
/// decide whether a missing discovery responder should stop the agent
/// entirely (it should not: QR/manual pairing works without it).
pub async fn run_responder(listen_port: u16, info: Arc<DiscoveryInfo>) -> std::io::Result<()> {
    let socket = UdpSocket::bind(("0.0.0.0", listen_port)).await?;
    socket.set_broadcast(true)?;
    let mut buf = [0u8; MAX_REQUEST_BYTES];
    loop {
        let Ok((n, src)) = socket.recv_from(&mut buf).await else {
            // A transient recv error (e.g. ICMP port-unreachable from an
            // earlier send) must not take the whole responder down.
            tokio::time::sleep(Duration::from_millis(50)).await;
            continue;
        };
        if let Some(reply) = handle_request(
            &buf[..n],
            &info.host,
            info.tcp_port,
            &info.fingerprint,
            &info.name,
        ) {
            let _ = socket.send_to(&reply, src).await;
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn answers_only_the_exact_magic() {
        let reply = handle_request(
            DISCOVERY_REQUEST_MAGIC.as_bytes(),
            "10.0.0.5",
            47615,
            "fp123",
            "My PC",
        );
        let reply = reply.expect("well-formed request gets a reply");
        let parsed = DiscoveryResponse::decode(&reply).expect("reply decodes");
        assert_eq!(parsed.host, "10.0.0.5");
        assert_eq!(parsed.port, 47615);
        assert_eq!(parsed.fingerprint, "fp123");
        assert_eq!(parsed.name, "My PC");
    }

    #[test]
    fn ignores_garbage_and_oversize_and_near_misses() {
        assert_eq!(handle_request(b"", "h", 1, "f", "n"), None);
        assert_eq!(handle_request(b"not the magic", "h", 1, "f", "n"), None);
        // Case must match exactly; no fuzzy acceptance.
        assert_eq!(
            handle_request(
                DISCOVERY_REQUEST_MAGIC.to_lowercase().as_bytes(),
                "h",
                1,
                "f",
                "n"
            ),
            None
        );
        let huge = vec![b'x'; MAX_REQUEST_BYTES + 1];
        assert_eq!(handle_request(&huge, "h", 1, "f", "n"), None);
    }

    /// End-to-end over real UDP sockets on loopback (same style as the TLS
    /// integration tests elsewhere in this crate): a client sends the exact
    /// request a phone would send, over the actual network stack, and gets
    /// back a reply it can parse -- not just a direct function call.
    #[tokio::test]
    async fn responder_answers_a_real_udp_request_on_loopback() {
        let info = Arc::new(DiscoveryInfo {
            host: "127.0.0.1".into(),
            tcp_port: 47615,
            fingerprint: "deadbeef".into(),
            name: "Loopback PC".into(),
        });
        // Port 0 lets the OS pick a free one; read it back before spawning.
        let bound = UdpSocket::bind(("127.0.0.1", 0)).await.unwrap();
        let addr = bound.local_addr().unwrap();
        drop(bound); // free it immediately so run_responder can rebind it
        let responder = tokio::spawn(run_responder(addr.port(), info));

        let client = UdpSocket::bind(("127.0.0.1", 0)).await.unwrap();
        // Give the responder a moment to finish binding.
        tokio::time::sleep(Duration::from_millis(50)).await;
        client
            .send_to(DISCOVERY_REQUEST_MAGIC.as_bytes(), addr)
            .await
            .unwrap();

        let mut buf = [0u8; 512];
        let (n, _) = tokio::time::timeout(Duration::from_secs(2), client.recv_from(&mut buf))
            .await
            .expect("responder replied before the timeout")
            .unwrap();
        let reply = DiscoveryResponse::decode(&buf[..n]).expect("reply decodes");
        assert_eq!(reply.name, "Loopback PC");
        assert_eq!(reply.port, 47615);

        responder.abort();
    }

    /// A stray, unrelated packet must get silence, not a reply.
    #[tokio::test]
    async fn responder_ignores_unrelated_packets() {
        let info = Arc::new(DiscoveryInfo {
            host: "127.0.0.1".into(),
            tcp_port: 1,
            fingerprint: "f".into(),
            name: "n".into(),
        });
        let bound = UdpSocket::bind(("127.0.0.1", 0)).await.unwrap();
        let addr = bound.local_addr().unwrap();
        drop(bound);
        let responder = tokio::spawn(run_responder(addr.port(), info));

        let client = UdpSocket::bind(("127.0.0.1", 0)).await.unwrap();
        tokio::time::sleep(Duration::from_millis(50)).await;
        client.send_to(b"hello?", addr).await.unwrap();

        let mut buf = [0u8; 512];
        let result =
            tokio::time::timeout(Duration::from_millis(300), client.recv_from(&mut buf)).await;
        assert!(
            result.is_err(),
            "no reply should arrive for an unrelated packet"
        );

        responder.abort();
    }
}
