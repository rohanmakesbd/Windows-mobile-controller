//! Tauri commands invoked from `dist/app.js`. Every command is a thin,
//! honest wrapper around `ug_agent` / `ug_profile_store` / `ug_core`: no
//! binding is ever created here directly, only forwarded to the wizard or
//! the scanner's "suggestions only" flow, per the PRD's confirm-before-active
//! rule.

use std::sync::Arc;
use tauri::{AppHandle, State};
use tauri_plugin_dialog::DialogExt;

use ug_agent::discover::{run_responder, DiscoveryInfo};
use ug_agent::scanner::{self, Suggestion};
use ug_agent::{server, tls};
use ug_core::model::Profile;
use ug_core::wizard::{KeyCaptureWizard, WizardStep, DEFAULT_WIZARD_ACTIONS};
use ug_protocol::{PairingInfo, PhoneEvent, ProfileSummary, ServerMsg, DISCOVERY_DEFAULT_PORT};

use crate::qr;
use crate::state::AppState;
use crate::version_compare;

// ---------------------------------------------------------------- DTOs ----

#[derive(serde::Serialize)]
pub struct PairingDto {
    pub uri: String,
    pub svg_data_uri: String,
    pub manual_host: String,
    pub manual_port: u16,
    pub manual_fingerprint: String,
    pub manual_token: String,
    pub pc_name: String,
}

#[derive(serde::Serialize)]
pub struct StatusDto {
    pub running: bool,
    pub active_game: Option<String>,
    pub active_profile: Option<String>,
    pub profiles: Vec<ProfileSummary>,
    pub input_enabled: bool,
    pub pc_name: String,
    pub port: u16,
    pub app_version: String,
    pub pairing: Option<PairingDto>,
}

#[derive(serde::Serialize)]
pub struct DeviceDto {
    pub id: String,
    pub name: String,
}

#[derive(serde::Serialize, serde::Deserialize, Clone)]
pub struct SuggestionDto {
    pub action: String,
    pub raw_name: String,
    pub key: String,
    pub file: String,
}

impl From<Suggestion> for SuggestionDto {
    fn from(s: Suggestion) -> Self {
        SuggestionDto {
            action: s.action,
            raw_name: s.raw_name,
            key: s.key,
            file: s.file,
        }
    }
}

#[derive(serde::Serialize)]
pub struct ScanResultDto {
    pub suggestions: Vec<SuggestionDto>,
    pub files_read: usize,
    pub files_skipped: Vec<String>,
}

#[derive(serde::Serialize)]
#[serde(tag = "step", rename_all = "snake_case")]
pub enum WizardStepDto {
    AwaitKey {
        action: String,
        display_name: String,
    },
    Confirm {
        action: String,
        display_name: String,
        key: String,
    },
    Done,
}

#[derive(serde::Serialize)]
pub struct WizardStateDto {
    pub step: WizardStepDto,
    pub actions_done: usize,
    pub actions_total: usize,
}

#[derive(serde::Serialize)]
pub struct UpdateInfoDto {
    pub version: String,
    pub current_version: String,
    pub body: Option<String>,
    pub date: Option<String>,
}

fn display_name_for(action: &str) -> String {
    DEFAULT_WIZARD_ACTIONS
        .iter()
        .find(|(id, _, _)| *id == action)
        .map(|(_, name, _)| name.to_string())
        .unwrap_or_else(|| action.to_string())
}

fn wizard_dto(w: &KeyCaptureWizard) -> WizardStateDto {
    let step = match w.step() {
        WizardStep::AwaitKey { action } => WizardStepDto::AwaitKey {
            display_name: display_name_for(&action),
            action,
        },
        WizardStep::Confirm { action, key } => WizardStepDto::Confirm {
            display_name: display_name_for(&action),
            action,
            key,
        },
        WizardStep::Done => WizardStepDto::Done,
    };
    let (done, total) = w.progress();
    WizardStateDto {
        step,
        actions_done: done,
        actions_total: total,
    }
}

fn local_ip() -> String {
    std::net::UdpSocket::bind("0.0.0.0:0")
        .and_then(|s| s.connect("192.0.2.1:9").map(|_| s))
        .and_then(|s| s.local_addr())
        .map(|a| a.ip().to_string())
        .unwrap_or_else(|_| "127.0.0.1".into())
}

fn build_pairing_dto(state: &AppState, info: &PairingInfo) -> PairingDto {
    let svg = qr::render_pairing_svg(info).unwrap_or_default();
    PairingDto {
        uri: info.to_uri(),
        svg_data_uri: qr::svg_data_uri(&svg),
        manual_host: info.host.clone(),
        manual_port: info.port,
        manual_fingerprint: info.fingerprint.clone(),
        manual_token: info.token.clone(),
        pc_name: state.pc_name.clone(),
    }
}

// ------------------------------------------------------------ Status ------

#[tauri::command]
pub fn get_status(state: State<'_, AppState>, app: AppHandle) -> StatusDto {
    let msg = state.agent.status();
    let (active_game, active_profile, profiles, input_enabled) = match msg {
        ServerMsg::Status {
            active_game,
            active_profile,
            profiles,
            input_enabled,
        } => (active_game, active_profile, profiles, input_enabled),
        _ => (None, None, vec![], true),
    };
    let running = {
        // try_lock: a tokio::sync::Mutex locked only very briefly elsewhere;
        // if it is momentarily held, report the last-known value instead of
        // blocking the status poll.
        state.runtime.try_lock().map(|r| r.running).unwrap_or(false)
    };
    let pairing = state
        .pairing
        .lock()
        .unwrap()
        .as_ref()
        .map(|info| build_pairing_dto(&state, info));
    StatusDto {
        running,
        active_game,
        active_profile,
        profiles,
        input_enabled,
        pc_name: state.pc_name.clone(),
        port: state.port,
        app_version: app.package_info().version.to_string(),
        pairing,
    }
}

#[tauri::command]
pub async fn start_agent(state: State<'_, AppState>) -> Result<PairingDto, String> {
    {
        let mut rt = state.runtime.lock().await;
        if rt.running {
            drop(rt);
            let info = state
                .pairing
                .lock()
                .unwrap()
                .clone()
                .ok_or("agent already running but has no pairing info")?;
            return Ok(build_pairing_dto(&state, &info));
        }
        let acceptor = tokio_rustls::TlsAcceptor::from(tls::server_config(&state.identity)?);
        let listener = tokio::net::TcpListener::bind(("0.0.0.0", state.port))
            .await
            .map_err(|e| format!("cannot listen on port {}: {e}", state.port))?;

        resync_agent_profiles(&state);
        let token = state.agent.new_pairing_token();
        let info = PairingInfo {
            host: local_ip(),
            port: state.port,
            fingerprint: state.identity.fingerprint.clone(),
            token,
            name: state.agent.server_name.clone(),
        };
        *state.pairing.lock().unwrap() = Some(info.clone());

        let ticker_task = server::spawn_ticker(state.agent.clone());
        let detector_task = server::spawn_detector(state.agent.clone());
        let listener_task = tokio::spawn(server::serve(state.agent.clone(), listener, acceptor));
        let disc_info = Arc::new(DiscoveryInfo {
            host: info.host.clone(),
            tcp_port: info.port,
            fingerprint: info.fingerprint.clone(),
            name: info.name.clone(),
        });
        let discovery_task = tokio::spawn(async move {
            if let Err(e) = run_responder(DISCOVERY_DEFAULT_PORT, disc_info).await {
                eprintln!("warning: LAN discovery responder not running: {e}");
            }
        });

        rt.listener_task = Some(listener_task);
        rt.ticker_task = Some(ticker_task);
        rt.detector_task = Some(detector_task);
        rt.discovery_task = Some(discovery_task);
        rt.running = true;
    }
    let info = state.pairing.lock().unwrap().clone().expect("just set");
    Ok(build_pairing_dto(&state, &info))
}

#[tauri::command]
pub async fn stop_agent(state: State<'_, AppState>) -> Result<(), String> {
    let mut rt = state.runtime.lock().await;
    rt.abort_all();
    state.agent.release_all();
    Ok(())
}

#[tauri::command]
pub fn new_pairing_token(state: State<'_, AppState>) -> Result<PairingDto, String> {
    let token = state.agent.new_pairing_token();
    let mut guard = state.pairing.lock().unwrap();
    let Some(existing) = guard.as_mut() else {
        return Err("start the agent first".into());
    };
    existing.token = token;
    Ok(build_pairing_dto(&state, existing))
}

// ------------------------------------------------------------ Devices -----

#[tauri::command]
pub fn list_devices(state: State<'_, AppState>) -> Vec<DeviceDto> {
    state
        .agent
        .paired_devices()
        .into_iter()
        .map(|(id, name)| DeviceDto { id, name })
        .collect()
}

#[tauri::command]
pub fn revoke_device(state: State<'_, AppState>, id: String) -> bool {
    state.agent.revoke_device(&id)
}

// ------------------------------------------------------------ Profiles ----

#[tauri::command]
pub fn list_profiles(state: State<'_, AppState>) -> Result<Vec<Profile>, String> {
    state
        .store
        .lock()
        .unwrap()
        .list_profiles()
        .map_err(|e| e.to_string())
}

fn browser_profile() -> Option<Profile> {
    serde_json::from_str(include_str!(
        "../../../../game-profiles/built-in/auto-browser-game.json"
    ))
    .ok()
}

fn resync_agent_profiles(state: &AppState) {
    if let Ok(mut profiles) = state.store.lock().unwrap().list_profiles() {
        // Last, so a profile the user made for a browser game wins auto-detection.
        profiles.extend(browser_profile());
        state.agent.set_profiles(profiles);
    }
}

#[tauri::command]
pub fn activate_profile(state: State<'_, AppState>, id: String, game: Option<String>) -> bool {
    resync_agent_profiles(&state);
    state.agent.activate(&id, game.as_deref())
}

#[tauri::command]
pub fn deactivate_profile(state: State<'_, AppState>) {
    state.agent.deactivate();
}

#[tauri::command]
pub fn import_profile(state: State<'_, AppState>, json: String) -> Result<Profile, String> {
    let profile = state
        .store
        .lock()
        .unwrap()
        .import_profile(&json)
        .map_err(|e| e.to_string())?;
    resync_agent_profiles(&state);
    Ok(profile)
}

#[tauri::command]
pub fn export_profile(state: State<'_, AppState>, id: String) -> Result<String, String> {
    state
        .store
        .lock()
        .unwrap()
        .export_profile(&id)
        .map_err(|e| e.to_string())
}

#[tauri::command]
pub fn duplicate_profile(
    state: State<'_, AppState>,
    source: String,
    new_id: String,
) -> Result<Profile, String> {
    let profile = state
        .store
        .lock()
        .unwrap()
        .duplicate_profile(&source, &new_id)
        .map_err(|e| e.to_string())?;
    resync_agent_profiles(&state);
    Ok(profile)
}

#[tauri::command]
pub fn delete_profile(state: State<'_, AppState>, id: String) -> Result<bool, String> {
    let removed = state
        .store
        .lock()
        .unwrap()
        .delete_profile(&id)
        .map_err(|e| e.to_string())?;
    resync_agent_profiles(&state);
    Ok(removed)
}

#[tauri::command]
pub fn pick_game_folder(app: AppHandle) -> Option<String> {
    app.dialog()
        .file()
        .blocking_pick_folder()
        .and_then(|p| p.into_path().ok())
        .map(|p| p.display().to_string())
}

#[tauri::command]
pub fn scan_folder(path: String) -> Result<ScanResultDto, String> {
    let report = scanner::scan_folder(std::path::Path::new(&path)).map_err(|e| e.to_string())?;
    Ok(ScanResultDto {
        suggestions: report.suggestions.into_iter().map(Into::into).collect(),
        files_read: report.files_read,
        files_skipped: report.files_skipped,
    })
}

#[tauri::command]
pub fn confirm_scan_suggestions(
    state: State<'_, AppState>,
    profile_id: String,
    game_name: String,
    suggestions: Vec<SuggestionDto>,
) -> Result<Profile, String> {
    let suggestions: Vec<Suggestion> = suggestions
        .into_iter()
        .map(|s| Suggestion {
            action: s.action,
            raw_name: s.raw_name,
            key: s.key,
            file: s.file,
        })
        .collect();
    let profile = scanner::suggestions_to_profile(&profile_id, &game_name, &suggestions);
    state
        .store
        .lock()
        .unwrap()
        .save_profile(&profile)
        .map_err(|e| e.to_string())?;
    resync_agent_profiles(&state);
    Ok(profile)
}

#[tauri::command]
pub fn backup_profiles(
    state: State<'_, AppState>,
    app: AppHandle,
) -> Result<Option<String>, String> {
    let Some(dest) = app
        .dialog()
        .file()
        .set_file_name("universal-gamepad-profiles-backup.sqlite3")
        .blocking_save_file()
    else {
        return Ok(None);
    };
    let path = dest.into_path().map_err(|e| e.to_string())?;
    state
        .store
        .lock()
        .unwrap()
        .backup(&path)
        .map_err(|e| e.to_string())?;
    Ok(Some(path.display().to_string()))
}

// ------------------------------------------------------------- Wizard -----

#[tauri::command]
pub fn wizard_start(
    state: State<'_, AppState>,
    profile_id: String,
    game_name: String,
    process_name: Option<String>,
) -> WizardStateDto {
    let w = KeyCaptureWizard::new(&profile_id, &game_name, process_name.as_deref());
    let dto = wizard_dto(&w);
    *state.wizard.lock().unwrap() = Some(w);
    dto
}

#[tauri::command]
pub fn wizard_on_key(state: State<'_, AppState>, raw: String) -> Result<WizardStateDto, String> {
    let mut guard = state.wizard.lock().unwrap();
    let w = guard.as_mut().ok_or("no wizard in progress")?;
    w.on_key(&raw);
    Ok(wizard_dto(w))
}

#[tauri::command]
pub fn wizard_retry(state: State<'_, AppState>) -> Result<WizardStateDto, String> {
    let mut guard = state.wizard.lock().unwrap();
    let w = guard.as_mut().ok_or("no wizard in progress")?;
    w.retry();
    Ok(wizard_dto(w))
}

#[tauri::command]
pub fn wizard_skip(state: State<'_, AppState>) -> Result<WizardStateDto, String> {
    let mut guard = state.wizard.lock().unwrap();
    let w = guard.as_mut().ok_or("no wizard in progress")?;
    w.skip();
    Ok(wizard_dto(w))
}

#[tauri::command]
pub fn wizard_confirm(state: State<'_, AppState>) -> Result<WizardStateDto, String> {
    let mut guard = state.wizard.lock().unwrap();
    let w = guard.as_mut().ok_or("no wizard in progress")?;
    w.confirm();
    Ok(wizard_dto(w))
}

#[tauri::command]
pub fn wizard_confirm_move_keys(
    state: State<'_, AppState>,
    up: String,
    down: String,
    left: String,
    right: String,
) -> Result<WizardStateDto, String> {
    let mut guard = state.wizard.lock().unwrap();
    let w = guard.as_mut().ok_or("no wizard in progress")?;
    if !w.confirm_move_keys(&up, &down, &left, &right) {
        return Err("could not confirm movement keys (unrecognised key name?)".into());
    }
    Ok(wizard_dto(w))
}

#[tauri::command]
pub fn get_phone_screen(state: State<'_, AppState>) -> Option<String> {
    state.agent.phone_screen.lock().unwrap().picture()
}

#[tauri::command]
pub fn phone_input(window: tauri::WebviewWindow, state: State<'_, AppState>, event: PhoneEvent) {
    if window.label() == crate::phone_view::LABEL {
        state.agent.phone_screen.lock().unwrap().control(event);
    }
}

#[tauri::command]
pub fn close_phone_view(window: tauri::WebviewWindow) {
    // Goes through the close event, which also tells the phone to stop.
    let _ = window.close();
}

#[tauri::command]
pub fn wizard_cancel(state: State<'_, AppState>) {
    *state.wizard.lock().unwrap() = None;
}

#[tauri::command]
pub fn wizard_finish(state: State<'_, AppState>) -> Result<Profile, String> {
    let w = state
        .wizard
        .lock()
        .unwrap()
        .take()
        .ok_or("no wizard in progress")?;
    if w.step() != WizardStep::Done {
        // Put it back; the frontend should not be calling finish yet.
        *state.wizard.lock().unwrap() = Some(w);
        return Err("wizard is not finished yet".into());
    }
    let profile = w.finish();
    state
        .store
        .lock()
        .unwrap()
        .save_profile(&profile)
        .map_err(|e| e.to_string())?;
    resync_agent_profiles(&state);
    Ok(profile)
}

// --------------------------------------------------------- Emergency ------

#[tauri::command]
pub fn toggle_emergency_stop(state: State<'_, AppState>) -> bool {
    state.agent.toggle_emergency_stop()
}

// -------------------------------------------------------- Diagnostics -----

#[tauri::command]
pub fn diagnostics_preview(state: State<'_, AppState>) -> String {
    let status = state.agent.status();
    format!(
        "Universal Gamepad diagnostics\n\
         data dir: {}\n\
         port: {}\n\
         pc name: {}\n\
         status: {status:#?}\n",
        state.data_dir.display(),
        state.port,
        state.pc_name,
    )
}

#[tauri::command]
pub fn pick_diagnostics_destination(app: AppHandle) -> Option<String> {
    app.dialog()
        .file()
        .set_file_name("universal-gamepad-diagnostics.txt")
        .blocking_save_file()
        .and_then(|p| p.into_path().ok())
        .map(|p| p.display().to_string())
}

#[tauri::command]
pub fn export_diagnostics(state: State<'_, AppState>, destination: String) -> Result<(), String> {
    let text = diagnostics_preview(state);
    std::fs::write(&destination, text).map_err(|e| e.to_string())
}

// ------------------------------------------------------------- Update -----

#[tauri::command]
pub async fn check_for_update(app: AppHandle) -> Result<Option<UpdateInfoDto>, String> {
    use tauri_plugin_updater::UpdaterExt;
    let current_version = app.package_info().version.to_string();
    let updater = app.updater().map_err(|e| e.to_string())?;
    match updater.check().await {
        Ok(Some(update)) => {
            if version_compare::is_newer(&current_version, &update.version) {
                Ok(Some(UpdateInfoDto {
                    version: update.version.clone(),
                    current_version,
                    body: update.body.clone(),
                    date: update.date.map(|d| d.to_string()),
                }))
            } else {
                Ok(None)
            }
        }
        Ok(None) => Ok(None),
        Err(e) => Err(e.to_string()),
    }
}

#[tauri::command]
pub async fn install_update_and_restart(app: AppHandle) -> Result<(), String> {
    use tauri_plugin_updater::UpdaterExt;
    let updater = app.updater().map_err(|e| e.to_string())?;
    let Some(update) = updater.check().await.map_err(|e| e.to_string())? else {
        return Err("no update available".into());
    };
    update
        .download_and_install(|_chunk, _total| {}, || {})
        .await
        .map_err(|e| e.to_string())?;
    app.restart();
}

#[tauri::command]
pub fn get_app_version(app: AppHandle) -> String {
    app.package_info().version.to_string()
}
