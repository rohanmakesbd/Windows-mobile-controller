//! TLS TCP server, engine ticker and foreground-window poller.

use crate::agent::Agent;
use crate::session::Session;
use std::sync::Arc;
use std::time::Duration;
use tokio::io::{AsyncBufReadExt, AsyncReadExt, AsyncWriteExt, BufReader};
use tokio::net::{TcpListener, TcpStream};
use tokio::task::JoinHandle;
use tokio_rustls::TlsAcceptor;
use ug_input_keyboard::Backend;
use ug_protocol::{
    decode_up_to, encode, ClientMsg, ServerMsg, MAX_LINE_BYTES, MAX_SCREEN_LINE_BYTES,
};

/// No message from an authenticated phone for this long = connection is dead.
pub const IDLE_TIMEOUT: Duration = Duration::from_secs(3);
const HELLO_TIMEOUT: Duration = Duration::from_secs(5);

pub async fn serve<B: Backend + 'static>(
    agent: Arc<Agent<B>>,
    listener: TcpListener,
    acceptor: TlsAcceptor,
) {
    loop {
        let Ok((stream, _addr)) = listener.accept().await else {
            tokio::time::sleep(Duration::from_millis(50)).await;
            continue;
        };
        let (agent, acceptor) = (agent.clone(), acceptor.clone());
        tokio::spawn(async move { handle_conn(agent, stream, acceptor).await });
    }
}

async fn handle_conn<B: Backend + 'static>(
    agent: Arc<Agent<B>>,
    stream: TcpStream,
    acceptor: TlsAcceptor,
) {
    let _ = stream.set_nodelay(true);
    let Ok(Ok(tls)) = tokio::time::timeout(HELLO_TIMEOUT, acceptor.accept(stream)).await else {
        return;
    };
    let (rd, mut wr) = tokio::io::split(tls);
    let mut rd = BufReader::new(rd);
    let input_ready = agent.phone_screen.lock().unwrap().input_ready.clone();
    let mut session = Session::new(agent.clone());
    let sound = session.sound.clone();
    let mut buf = String::new();
    loop {
        buf.clear();
        let limit = if session.authed() {
            IDLE_TIMEOUT
        } else {
            HELLO_TIMEOUT
        };
        // Only a paired phone may send long lines.
        let max_line = if session.authed() {
            MAX_SCREEN_LINE_BYTES
        } else {
            MAX_LINE_BYTES
        };
        let mut line = (&mut rd).take(max_line as u64 + 1);
        let read = tokio::time::timeout(limit, line.read_line(&mut buf));
        tokio::pin!(read);
        // The read is kept alive while input goes out, so no half line is lost.
        let read = loop {
            tokio::select! {
                r = &mut read => break r,
                _ = sound.ready.notified() => {
                    // The emergency stop also silences the phone.
                    let on = agent.engine.lock().unwrap().enabled();
                    for (rate, channels, pcm) in sound.take() {
                        if on {
                            let m = ServerMsg::Audio { rate, channels, pcm };
                            if wr.write_all(encode(&m).as_bytes()).await.is_ok() {
                                let _ = wr.flush().await;
                            }
                        }
                    }
                }
                _ = input_ready.notified(), if session.holds_slot() => {
                    let events = agent.phone_screen.lock().unwrap().take_input();
                    if !events.is_empty() {
                        let m = ServerMsg::PhoneInput { events };
                        if wr.write_all(encode(&m).as_bytes()).await.is_ok() {
                            let _ = wr.flush().await;
                        }
                    }
                }
            }
        };
        match read {
            Ok(Ok(n)) if n > 0 && buf.ends_with('\n') => {}
            _ => break, // timeout, EOF, I/O error or oversized line
        }
        let msg = match decode_up_to::<ClientMsg>(&buf, max_line) {
            Ok(m) => m,
            Err(_) => {
                let e = ServerMsg::Error {
                    code: "bad_message".into(),
                    message: "invalid json".into(),
                };
                let _ = wr.write_all(encode(&e).as_bytes()).await;
                if !session.authed() {
                    break;
                }
                continue;
            }
        };
        let out = session.handle(msg);
        for r in &out.replies {
            if wr.write_all(encode(r).as_bytes()).await.is_err() {
                break;
            }
        }
        let _ = wr.flush().await;
        if out.close {
            break;
        }
    }
    let _ = wr.shutdown().await;
    // `session` drops here: release_all + free the phone slot.
}

/// Drives time-based input (tap release, turbo, stick->mouse) every 5 ms.
pub fn spawn_ticker<B: Backend + 'static>(agent: Arc<Agent<B>>) -> JoinHandle<()> {
    tokio::spawn(async move {
        let mut iv = tokio::time::interval(Duration::from_millis(5));
        iv.set_missed_tick_behavior(tokio::time::MissedTickBehavior::Skip);
        loop {
            iv.tick().await;
            let now = agent.now_ms();
            agent.engine.lock().unwrap().tick(now);
        }
    })
}

/// Polls the foreground window once a second and auto-switches profiles.
pub fn spawn_detector<B: Backend + 'static>(agent: Arc<Agent<B>>) -> JoinHandle<()> {
    tokio::spawn(async move {
        let mut iv = tokio::time::interval(Duration::from_secs(1));
        loop {
            iv.tick().await;
            let fg = crate::detect::foreground_process();
            if let Some(id) = agent.on_foreground(fg.as_ref().map(|f| f.process_name.as_str())) {
                eprintln!("auto-selected profile: {id}");
            }
        }
    })
}
