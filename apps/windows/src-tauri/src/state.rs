//! Shared application state: the embedded `ug-windows-agent` instance, the
//! profile store, and the handles needed to start/stop the TLS server from
//! the tray or the dashboard's own Start/Stop control.
//!
//! Design note (see docs/DECISIONS.md): the dashboard embeds the same
//! `Agent`/`DeviceStore`/`ProfileStore` types the `ug-agent` CLI binary uses
//! (`crates/windows-agent`, `crates/profile-store`) instead of shelling out
//! to it, so pairing/session/profile logic is never duplicated. It keeps its
//! own data directory (Tauri's per-app `app_data_dir`, not the CLI's
//! `%APPDATA%\UniversalGamepad`) because the two processes cannot usefully
//! share one TCP port at the same time; a user runs the dashboard **or**
//! the CLI, not both, and the dashboard is the intended product surface.

use std::path::PathBuf;
use std::sync::Arc;
use std::sync::Mutex as StdMutex;
use tokio::sync::Mutex as AsyncMutex;
use tokio::task::JoinHandle;

use ug_agent::tls::Identity;
use ug_agent::Agent;
use ug_core::wizard::KeyCaptureWizard;
use ug_profile_store::ProfileStore;
use ug_protocol::PairingInfo;

#[cfg(windows)]
pub type AgentBackend = ug_input_keyboard::win::SendInputBackend;
#[cfg(not(windows))]
pub type AgentBackend = ug_input_keyboard::NullBackend;

pub type AppAgent = Agent<AgentBackend>;

#[cfg(windows)]
pub fn make_backend() -> AgentBackend {
    ug_input_keyboard::win::SendInputBackend::new()
}
#[cfg(not(windows))]
pub fn make_backend() -> AgentBackend {
    ug_input_keyboard::NullBackend
}

/// Join handles for every background task the running agent owns. Dropping
/// (aborting) all of these is what "Stop agent" means; recreating them is
/// what "Start agent" means. The TLS identity, device store and profile
/// store all outlive a start/stop cycle.
#[derive(Default)]
pub struct ServerRuntime {
    pub running: bool,
    pub listener_task: Option<JoinHandle<()>>,
    pub discovery_task: Option<JoinHandle<()>>,
    pub ticker_task: Option<JoinHandle<()>>,
    pub detector_task: Option<JoinHandle<()>>,
}

impl ServerRuntime {
    pub fn abort_all(&mut self) {
        for task in [
            self.listener_task.take(),
            self.discovery_task.take(),
            self.ticker_task.take(),
            self.detector_task.take(),
        ]
        .into_iter()
        .flatten()
        {
            task.abort();
        }
        self.running = false;
    }
}

pub struct AppState {
    pub agent: Arc<AppAgent>,
    pub store: StdMutex<ProfileStore>,
    pub wizard: StdMutex<Option<KeyCaptureWizard>>,
    pub identity: Identity,
    pub data_dir: PathBuf,
    pub port: u16,
    pub pc_name: String,
    pub pairing: StdMutex<Option<PairingInfo>>,
    pub runtime: AsyncMutex<ServerRuntime>,
}

impl AppState {
    pub fn new(
        agent: Arc<AppAgent>,
        store: ProfileStore,
        identity: Identity,
        data_dir: PathBuf,
        port: u16,
        pc_name: String,
    ) -> Self {
        AppState {
            agent,
            store: StdMutex::new(store),
            wizard: StdMutex::new(None),
            identity,
            data_dir,
            port,
            pc_name,
            pairing: StdMutex::new(None),
            runtime: AsyncMutex::new(ServerRuntime::default()),
        }
    }
}

/// Only used by `devices.rs::DeviceStore::open`, kept here so callers never
/// have to remember the filename.
pub const DEVICES_FILE: &str = "devices.json";
pub const PROFILES_DB_FILE: &str = "profiles.sqlite3";
