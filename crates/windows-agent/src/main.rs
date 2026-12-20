//! `ug-agent` command line.
//!
//! ug-agent [--port 47615] [--data-dir DIR] [--profiles DIR] [--dry-run] [--scan GAME_FOLDER] [--no-discovery]
//!
//! Prints a pairing link (also shown as QR by the dashboard). Scan it with the phone app.

use std::path::PathBuf;
use std::sync::Arc;
use tokio::net::TcpListener;
use tokio_rustls::TlsAcceptor;
use ug_agent::discover::{run_responder, DiscoveryInfo};
use ug_agent::{scanner, server, tls, Agent, DeviceStore};
use ug_input_keyboard::Backend;
use ug_protocol::{PairingInfo, DEFAULT_PORT, DISCOVERY_DEFAULT_PORT};

struct Args {
    port: u16,
    data_dir: PathBuf,
    profiles: Option<PathBuf>,
    dry_run: bool,
    scan: Option<PathBuf>,
    no_discovery: bool,
}

fn parse_args() -> Result<Args, String> {
    let mut a = Args {
        port: DEFAULT_PORT,
        data_dir: default_data_dir(),
        profiles: None,
        dry_run: false,
        scan: None,
        no_discovery: false,
    };
    let mut it = std::env::args().skip(1);
    while let Some(arg) = it.next() {
        match arg.as_str() {
            "--port" => {
                a.port = it
                    .next()
                    .ok_or("--port needs a value")?
                    .parse()
                    .map_err(|_| "bad port")?
            }
            "--data-dir" => a.data_dir = it.next().ok_or("--data-dir needs a value")?.into(),
            "--profiles" => a.profiles = Some(it.next().ok_or("--profiles needs a value")?.into()),
            "--scan" => a.scan = Some(it.next().ok_or("--scan needs a folder")?.into()),
            "--dry-run" => a.dry_run = true,
            "--no-discovery" => a.no_discovery = true,
            "-h" | "--help" => {
                println!("ug-agent [--port N] [--data-dir DIR] [--profiles DIR] [--dry-run] [--scan GAME_FOLDER] [--no-discovery]");
                std::process::exit(0);
            }
            other => return Err(format!("unknown argument: {other}")),
        }
    }
    Ok(a)
}

fn default_data_dir() -> PathBuf {
    if let Ok(p) = std::env::var("APPDATA") {
        return PathBuf::from(p).join("UniversalGamepad");
    }
    if let Ok(h) = std::env::var("HOME") {
        return PathBuf::from(h).join(".universal-gamepad");
    }
    PathBuf::from(".universal-gamepad")
}

fn local_ip() -> String {
    // Connecting a UDP socket sends no packet; it only selects the outgoing interface.
    std::net::UdpSocket::bind("0.0.0.0:0")
        .and_then(|s| s.connect("192.0.2.1:9").map(|_| s))
        .and_then(|s| s.local_addr())
        .map(|a| a.ip().to_string())
        .unwrap_or_else(|_| "127.0.0.1".into())
}

fn pc_name() -> String {
    std::env::var("COMPUTERNAME")
        .or_else(|_| std::env::var("HOSTNAME"))
        .unwrap_or_else(|_| "My PC".into())
}

fn load_profiles(dir: &PathBuf) -> Vec<ug_core::Profile> {
    let mut out = vec![];
    let Ok(rd) = std::fs::read_dir(dir) else {
        eprintln!("warning: cannot read profiles folder {}", dir.display());
        return out;
    };
    for e in rd.flatten() {
        let p = e.path();
        if p.extension().and_then(|x| x.to_str()) != Some("json") {
            continue;
        }
        let parsed = std::fs::read_to_string(&p)
            .map_err(|e| e.to_string())
            .and_then(|s| serde_json::from_str::<serde_json::Value>(&s).map_err(|e| e.to_string()))
            .and_then(ug_core::migrate_profile_json);
        match parsed {
            Ok(profile) => out.push(profile),
            Err(e) => eprintln!("skipping {}: {e}", p.display()),
        }
    }
    out
}

async fn run<B: Backend + 'static>(backend: B, args: Args) -> Result<(), String> {
    std::fs::create_dir_all(&args.data_dir).map_err(|e| e.to_string())?;
    let identity = tls::load_or_create(&args.data_dir)?;
    let devices =
        DeviceStore::open(args.data_dir.join("devices.json")).map_err(|e| e.to_string())?;
    let agent = Arc::new(Agent::new(backend, devices, &pc_name()));
    if let Some(dir) = &args.profiles {
        let skipped = agent.set_profiles(load_profiles(dir));
        for s in skipped {
            eprintln!("skipped invalid profile: {s}");
        }
        println!("loaded profiles: {:?}", agent.profile_ids());
    }

    let acceptor = TlsAcceptor::from(tls::server_config(&identity)?);
    let listener = TcpListener::bind(("0.0.0.0", args.port))
        .await
        .map_err(|e| format!("cannot listen on port {}: {e}", args.port))?;

    let token = agent.new_pairing_token();
    let info = PairingInfo {
        host: local_ip(),
        port: args.port,
        fingerprint: identity.fingerprint.clone(),
        token,
        name: agent.server_name.clone(),
    };
    println!("Universal Gamepad agent running.");
    println!(
        "Pairing link (valid 10 minutes, one use):\n  {}",
        info.to_uri()
    );
    println!("Emergency stop: Ctrl+Alt+Pause (Windows). Press Ctrl+C to quit.");

    ug_agent::hotkey::spawn_emergency_hotkey(agent.clone());
    server::spawn_ticker(agent.clone());
    server::spawn_detector(agent.clone());
    if args.no_discovery {
        println!("LAN discovery: disabled (--no-discovery)");
    } else {
        let disc_info = Arc::new(DiscoveryInfo {
            host: info.host.clone(),
            tcp_port: info.port,
            fingerprint: info.fingerprint.clone(),
            name: info.name.clone(),
        });
        tokio::spawn(async move {
            if let Err(e) = run_responder(DISCOVERY_DEFAULT_PORT, disc_info).await {
                // Not fatal: QR/manual-IP pairing still works without it.
                eprintln!("warning: LAN discovery responder not running: {e}");
            }
        });
        println!(
            "LAN discovery: listening on UDP {} (convenience only; QR/manual pairing is still the secure path)",
            DISCOVERY_DEFAULT_PORT
        );
    }
    let srv = tokio::spawn(server::serve(agent.clone(), listener, acceptor));
    let _ = tokio::signal::ctrl_c().await;
    srv.abort();
    agent.release_all();
    println!("bye");
    Ok(())
}

#[tokio::main]
async fn main() {
    let args = match parse_args() {
        Ok(a) => a,
        Err(e) => {
            eprintln!("error: {e}");
            std::process::exit(2);
        }
    };
    if let Some(folder) = &args.scan {
        match scanner::scan_folder(folder) {
            Ok(r) => {
                println!(
                    "read {} files, {} skipped",
                    r.files_read,
                    r.files_skipped.len()
                );
                for s in &r.suggestions {
                    println!("SUGGESTED  {:<24} = {:<10} ({})", s.action, s.key, s.file);
                }
                println!("These are suggestions only; confirm them in the app.");
            }
            Err(e) => eprintln!("scan failed: {e}"),
        }
        return;
    }
    #[cfg(windows)]
    let result = if args.dry_run {
        run(ug_input_keyboard::MockBackend::default(), args).await
    } else {
        run(ug_input_keyboard::win::SendInputBackend::new(), args).await
    };
    #[cfg(not(windows))]
    let result = {
        if !args.dry_run {
            eprintln!(
                "note: real keyboard/mouse output only works on Windows; running in dry-run mode"
            );
        }
        run(ug_input_keyboard::NullBackend, args).await
    };
    if let Err(e) = result {
        eprintln!("error: {e}");
        std::process::exit(1);
    }
}
