//! Universal Gamepad — Windows dashboard (Tauri 2).
//!
//! This binary *is* the agent: unlike `ug-agent` (a console program with no
//! UI, see `crates/windows-agent/src/main.rs`), the dashboard embeds the
//! same `Agent`/`DeviceStore` and starts the TLS listener itself, so a
//! non-technical owner never has to open a terminal. See
//! `docs/DECISIONS.md` for why it keeps its own data directory.

mod commands;
mod qr;
mod state;
mod version_compare;

use std::sync::Arc;
use tauri::menu::{Menu, MenuItem, PredefinedMenuItem};
use tauri::tray::{TrayIconBuilder, TrayIconEvent};
use tauri::{Manager, WindowEvent};

use ug_agent::{tls, Agent, DeviceStore};
use ug_profile_store::ProfileStore;

use crate::state::{make_backend, AppState, DEVICES_FILE, PROFILES_DB_FILE};

fn pc_name() -> String {
    std::env::var("COMPUTERNAME")
        .or_else(|_| std::env::var("HOSTNAME"))
        .unwrap_or_else(|_| "My PC".into())
}

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    tauri::Builder::default()
        .plugin(tauri_plugin_dialog::init())
        .plugin(tauri_plugin_updater::Builder::new().build())
        .plugin(tauri_plugin_process::init())
        .setup(|app| {
            let data_dir = app
                .path()
                .app_data_dir()
                .unwrap_or_else(|_| std::path::PathBuf::from("."));
            std::fs::create_dir_all(&data_dir)?;

            let identity = tls::load_or_create(&data_dir).map_err(std::io::Error::other)?;
            let devices = DeviceStore::open(data_dir.join(DEVICES_FILE))?;
            let name = pc_name();
            let agent = Arc::new(Agent::new(make_backend(), devices, &name));

            let store = ProfileStore::open(data_dir.join(PROFILES_DB_FILE))
                .map_err(|e| std::io::Error::other(e.to_string()))?;
            if let Ok(profiles) = store.list_profiles() {
                agent.set_profiles(profiles);
            }

            // The emergency-stop hotkey is a safety net independent of
            // whether the TLS listener is currently running: it must keep
            // working even while the owner has paused the agent from the
            // tray, so it is spawned once here rather than in start_agent.
            ug_agent::hotkey::spawn_emergency_hotkey(agent.clone());

            let port = ug_protocol::DEFAULT_PORT;
            app.manage(AppState::new(agent, store, identity, data_dir, port, name));

            setup_tray(app)?;
            ask_before_showing_phone(app.handle().clone());
            Ok(())
        })
        .on_window_event(|window, event| {
            // Closing the window hides it to the tray instead of quitting,
            // so the agent (and any paired phone's session) keeps running.
            if let WindowEvent::CloseRequested { api, .. } = event {
                let _ = window.hide();
                api.prevent_close();
            }
        })
        .invoke_handler(tauri::generate_handler![
            commands::get_status,
            commands::get_phone_screen,
            commands::start_agent,
            commands::stop_agent,
            commands::new_pairing_token,
            commands::list_devices,
            commands::revoke_device,
            commands::list_profiles,
            commands::activate_profile,
            commands::deactivate_profile,
            commands::import_profile,
            commands::export_profile,
            commands::duplicate_profile,
            commands::delete_profile,
            commands::backup_profiles,
            commands::pick_game_folder,
            commands::scan_folder,
            commands::confirm_scan_suggestions,
            commands::wizard_start,
            commands::wizard_on_key,
            commands::wizard_retry,
            commands::wizard_skip,
            commands::wizard_confirm,
            commands::wizard_confirm_move_keys,
            commands::wizard_cancel,
            commands::wizard_finish,
            commands::toggle_emergency_stop,
            commands::diagnostics_preview,
            commands::pick_diagnostics_destination,
            commands::export_diagnostics,
            commands::check_for_update,
            commands::install_update_and_restart,
            commands::get_app_version,
        ])
        .run(tauri::generate_context!())
        .expect("error while running the Universal Gamepad dashboard");
}

/// Pops up a yes/no box when the phone wants to show its screen, and opens the
/// "Phone screen" page on yes.
fn ask_before_showing_phone(app: tauri::AppHandle) {
    tauri::async_runtime::spawn(async move {
        loop {
            tokio::time::sleep(std::time::Duration::from_millis(300)).await;
            let agent = app.state::<AppState>().agent.clone();
            let question = agent.phone_screen.lock().unwrap().take_question();
            let Some(request) = question else {
                continue;
            };
            let app = app.clone();
            // The box waits for a click, so it gets its own thread.
            tauri::async_runtime::spawn_blocking(move || {
                let yes = ug_agent::popup::ask(
                    "Universal Gamepad",
                    "আপনার ফোনের স্ক্রিন PC-তে দেখাতে চাইছে। আপনি কি রাজি?\n\n\
                     রাজি হলে Yes, রাজি না হলে No চাপুন।",
                );
                let allowed = agent.phone_screen.lock().unwrap().answer(request, yes);
                if !allowed {
                    return;
                }
                if let Some(window) = app.get_webview_window("main") {
                    let _ = window.unminimize();
                    let _ = window.show();
                    let _ = window.set_focus();
                    let _ = window.eval("switchView('phone')");
                }
            });
        }
    });
}

fn setup_tray(app: &tauri::App) -> tauri::Result<()> {
    let start_stop = MenuItem::with_id(app, "start_stop", "Start agent", true, None::<&str>)?;
    let open = MenuItem::with_id(app, "open", "Open dashboard", true, None::<&str>)?;
    let quit = MenuItem::with_id(app, "quit", "Quit", true, None::<&str>)?;
    let separator = PredefinedMenuItem::separator(app)?;
    let menu = Menu::with_items(
        app,
        &[
            &start_stop as &dyn tauri::menu::IsMenuItem<tauri::Wry>,
            &open,
            &separator,
            &quit,
        ],
    )?;

    let icon = tauri::image::Image::from_bytes(include_bytes!("../icons/32x32.png"))?;
    TrayIconBuilder::with_id("main-tray")
        .icon(icon)
        .menu(&menu)
        .tooltip("Universal Gamepad")
        .on_menu_event(|app, event| match event.id().as_ref() {
            "open" => {
                if let Some(w) = app.get_webview_window("main") {
                    let _ = w.show();
                    let _ = w.set_focus();
                }
            }
            "start_stop" => {
                let app = app.clone();
                tauri::async_runtime::spawn(async move {
                    let state = app.state::<AppState>();
                    let running = state.runtime.lock().await.running;
                    if running {
                        let _ = commands::stop_agent(state.clone()).await;
                    } else {
                        let _ = commands::start_agent(state.clone()).await;
                    }
                });
            }
            "quit" => {
                app.exit(0);
            }
            _ => {}
        })
        .on_tray_icon_event(|tray, event| {
            if let TrayIconEvent::Click { .. } = event {
                if let Some(w) = tray.app_handle().get_webview_window("main") {
                    let _ = w.show();
                    let _ = w.set_focus();
                }
            }
        })
        .build(app)?;
    Ok(())
}
