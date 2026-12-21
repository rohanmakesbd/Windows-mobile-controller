// Prevents an extra console window from appearing on Windows in release
// builds; the dashboard is a GUI app, not a CLI tool like `ug-agent`.
#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

fn main() {
    universal_gamepad_dashboard_lib::run();
}
