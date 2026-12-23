//! End-to-end: real TLS socket, fingerprint pinning, pairing, input, disconnect safety.

use std::sync::Arc;
use std::time::Duration;
use tokio::io::{AsyncBufReadExt, AsyncWriteExt, BufReader};
use tokio::net::{TcpListener, TcpStream};
use tokio_rustls::rustls::pki_types::ServerName;
use tokio_rustls::{TlsAcceptor, TlsConnector};
use ug_agent::{server, tls, Agent, DeviceStore};
use ug_core::model::*;
use ug_input_keyboard::{Cmd, MockBackend};
use ug_protocol::*;

fn profile() -> Profile {
    let mut p = Profile::new("demo", "Demo");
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

struct Rig {
    agent: Arc<Agent<MockBackend>>,
    port: u16,
    fingerprint: String,
    token: String,
}

async fn start() -> Rig {
    let dir = std::env::temp_dir().join(format!("ug-e2e-{}", ug_agent::util::random_hex(6)));
    let id = tls::load_or_create(&dir).unwrap();
    let agent = Arc::new(Agent::new(
        MockBackend::default(),
        DeviceStore::in_memory(),
        "Test PC",
    ));
    agent.set_profiles(vec![profile()]);
    agent.activate("demo", None);
    let token = agent.new_pairing_token();
    let listener = TcpListener::bind("127.0.0.1:0").await.unwrap();
    let port = listener.local_addr().unwrap().port();
    let acceptor = TlsAcceptor::from(tls::server_config(&id).unwrap());
    tokio::spawn(server::serve(agent.clone(), listener, acceptor));
    server::spawn_ticker(agent.clone());
    Rig {
        agent,
        port,
        fingerprint: id.fingerprint,
        token,
    }
}

type Tls = tokio_rustls::client::TlsStream<TcpStream>;

async fn connect(port: u16, fp: &str) -> Result<Tls, std::io::Error> {
    let cfg = tls::pinned_client_config(fp).unwrap();
    let tcp = TcpStream::connect(("127.0.0.1", port)).await?;
    let name = ServerName::try_from("ug-agent.local").unwrap();
    TlsConnector::from(cfg).connect(name, tcp).await
}

async fn send(s: &mut Tls, m: &ClientMsg) {
    s.write_all(encode(m).as_bytes()).await.unwrap();
}

async fn read_msg(r: &mut BufReader<tokio::io::ReadHalf<Tls>>) -> ServerMsg {
    let mut line = String::new();
    tokio::time::timeout(Duration::from_secs(3), r.read_line(&mut line))
        .await
        .expect("timed out")
        .unwrap();
    decode(&line).unwrap()
}

fn hello(secret: &str) -> ClientMsg {
    ClientMsg::Hello {
        protocol_version: PROTOCOL_VERSION,
        device_id: "phone1".into(),
        device_name: "Phone".into(),
        secret: secret.into(),
    }
}

async fn wait_until(mut f: impl FnMut() -> bool) -> bool {
    for _ in 0..100 {
        if f() {
            return true;
        }
        tokio::time::sleep(Duration::from_millis(20)).await;
    }
    false
}

#[tokio::test]
async fn pairing_input_and_disconnect_release() {
    let rig = start().await;
    let mut tls = connect(rig.port, &rig.fingerprint)
        .await
        .expect("pinned connect");
    send(&mut tls, &hello(&rig.token)).await;
    let (rd, mut wr) = tokio::io::split(tls);
    let mut rd = BufReader::new(rd);
    let ServerMsg::HelloAck {
        accepted,
        device_secret,
        ..
    } = read_msg(&mut rd).await
    else {
        panic!("expected ack")
    };
    assert!(accepted);
    assert!(device_secret.is_some());

    let press = ClientMsg::Button {
        seq: 1,
        action: "JUMP".into(),
        state: ButtonState::Press,
    };
    wr.write_all(encode(&press).as_bytes()).await.unwrap();
    assert!(
        wait_until(|| rig.agent.engine.lock().unwrap().held_count() == 1).await,
        "key pressed"
    );

    // Abrupt disconnect while the key is held: the agent must release it.
    drop(wr);
    drop(rd);
    assert!(
        wait_until(|| rig.agent.engine.lock().unwrap().held_count() == 0).await,
        "key released"
    );
    let log = rig.agent.engine.lock().unwrap().backend().log.clone();
    assert!(log.contains(&Cmd::KeyDown {
        vk: 0x20,
        extended: false
    }));
    assert!(log.contains(&Cmd::KeyUp {
        vk: 0x20,
        extended: false
    }));
}

#[tokio::test]
async fn wrong_fingerprint_is_rejected_before_any_data() {
    let rig = start().await;
    let bad = "00".repeat(32);
    let res = connect(rig.port, &bad).await;
    assert!(
        res.is_err(),
        "pinned client must refuse an unknown certificate"
    );
}

#[tokio::test]
async fn silent_phone_times_out_and_releases() {
    let rig = start().await;
    let mut tls = connect(rig.port, &rig.fingerprint).await.unwrap();
    send(&mut tls, &hello(&rig.token)).await;
    let (rd, mut wr) = tokio::io::split(tls);
    let mut rd = BufReader::new(rd);
    let _ack = read_msg(&mut rd).await;
    let press = ClientMsg::Button {
        seq: 1,
        action: "JUMP".into(),
        state: ButtonState::Press,
    };
    wr.write_all(encode(&press).as_bytes()).await.unwrap();
    assert!(wait_until(|| rig.agent.engine.lock().unwrap().held_count() == 1).await);
    // Keep the socket open but say nothing: idle timeout (3 s) must release the key.
    tokio::time::sleep(server::IDLE_TIMEOUT + Duration::from_millis(600)).await;
    assert_eq!(rig.agent.engine.lock().unwrap().held_count(), 0);
}

#[tokio::test]
async fn garbage_before_hello_closes_connection() {
    let rig = start().await;
    let mut tls = connect(rig.port, &rig.fingerprint).await.unwrap();
    tls.write_all(b"this is not json\n").await.unwrap();
    let (rd, _wr) = tokio::io::split(tls);
    let mut rd = BufReader::new(rd);
    let ServerMsg::Error { code, .. } = read_msg(&mut rd).await else {
        panic!("expected error")
    };
    assert_eq!(code, "bad_message");
    let mut rest = String::new();
    let n = tokio::time::timeout(Duration::from_secs(2), rd.read_line(&mut rest)).await;
    assert!(
        matches!(n, Ok(Ok(0)) | Ok(Err(_))),
        "server closes the connection"
    );
}

#[tokio::test]
async fn pc_input_is_pushed_to_the_phone_without_being_asked() {
    let rig = start().await;
    let mut tls = connect(rig.port, &rig.fingerprint).await.unwrap();
    send(&mut tls, &hello(&rig.token)).await;
    let (rd, mut wr) = tokio::io::split(tls);
    let mut rd = BufReader::new(rd);
    let _ack = read_msg(&mut rd).await;
    let frame = ClientMsg::PhoneScreen {
        seq: 1,
        jpeg: "abc".into(),
    };
    wr.write_all(encode(&frame).as_bytes()).await.unwrap();
    let mut request = None;
    assert!(
        wait_until(|| {
            request = rig.agent.phone_screen.lock().unwrap().take_question();
            request.is_some()
        })
        .await
    );
    let event = ug_protocol::PhoneEvent::Key { key: "home".into() };
    {
        let mut screen = rig.agent.phone_screen.lock().unwrap();
        screen.answer(request.unwrap(), true);
        screen.control(event.clone());
    }
    let msg = tokio::time::timeout(Duration::from_secs(1), read_msg(&mut rd))
        .await
        .expect("input arrives at once");
    assert_eq!(
        msg,
        ServerMsg::PhoneInput {
            events: vec![event]
        }
    );
}
