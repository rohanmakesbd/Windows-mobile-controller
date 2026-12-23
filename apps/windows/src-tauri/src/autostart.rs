//! Starts the program quietly when Windows starts, so the phone can reach the PC
//! without anyone opening it first. It can be switched off in Task Manager >
//! Startup apps, and Windows keeps that choice.

/// Argument the startup entry passes: stay in the tray.
pub const HIDDEN: &str = "--hidden";

#[cfg(all(windows, not(debug_assertions)))]
pub fn register() {
    use std::os::windows::process::CommandExt;
    const CREATE_NO_WINDOW: u32 = 0x0800_0000;
    let Ok(exe) = std::env::current_exe() else {
        return;
    };
    let command = format!("\"{}\" {HIDDEN}", exe.display());
    let _ = std::process::Command::new("reg")
        .args(["add", r"HKCU\Software\Microsoft\Windows\CurrentVersion\Run"])
        .args([
            "/v",
            "UniversalGamepad",
            "/t",
            "REG_SZ",
            "/d",
            &command,
            "/f",
        ])
        .creation_flags(CREATE_NO_WINDOW)
        .status();
}

#[cfg(not(all(windows, not(debug_assertions))))]
pub fn register() {}
