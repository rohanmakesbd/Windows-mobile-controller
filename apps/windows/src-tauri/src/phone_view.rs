//! Asks before showing the phone's screen, then shows it in its own full-screen
//! window, so the dashboard never has to be opened.

use tauri::{AppHandle, Manager, WebviewUrl, WebviewWindowBuilder};

use crate::state::AppState;

pub const LABEL: &str = "phone";

pub fn watch(app: AppHandle) {
    tauri::async_runtime::spawn(async move {
        loop {
            tokio::time::sleep(std::time::Duration::from_millis(300)).await;
            let agent = app.state::<AppState>().agent.clone();
            let (question, allowed) = {
                let mut screen = agent.phone_screen.lock().unwrap();
                (screen.take_question(), screen.allowed())
            };
            // The phone stopped sharing or left: take the black window away.
            if !allowed {
                if let Some(window) = app.get_webview_window(LABEL) {
                    let _ = window.destroy();
                }
            }
            let Some(request) = question else {
                continue;
            };
            let app = app.clone();
            // The box waits for a click, so it gets its own thread.
            tauri::async_runtime::spawn_blocking(move || {
                let yes = ug_agent::popup::ask(
                    "Universal Gamepad",
                    "Your phone wants to show its screen on this PC.\n\nDo you want to see it?",
                );
                if agent.phone_screen.lock().unwrap().answer(request, yes) && open(&app).is_err() {
                    agent.phone_screen.lock().unwrap().close();
                }
            });
        }
    });
}

fn open(app: &AppHandle) -> tauri::Result<()> {
    let window = match app.get_webview_window(LABEL) {
        Some(window) => window,
        None => WebviewWindowBuilder::new(app, LABEL, WebviewUrl::App("phone.html".into()))
            .title("Phone screen")
            .fullscreen(true)
            .build()?,
    };
    window.set_focus()
}
