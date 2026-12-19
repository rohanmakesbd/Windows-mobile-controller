//! Global emergency-stop hotkey: Ctrl+Alt+Pause toggles all input on/off.

use crate::agent::Agent;
use std::sync::Arc;
use ug_input_keyboard::Backend;

#[cfg(windows)]
pub fn spawn_emergency_hotkey<B: Backend + 'static>(agent: Arc<Agent<B>>) {
    use windows_sys::Win32::UI::Input::KeyboardAndMouse::{
        RegisterHotKey, MOD_ALT, MOD_CONTROL, MOD_NOREPEAT, VK_PAUSE,
    };
    use windows_sys::Win32::UI::WindowsAndMessaging::{GetMessageW, MSG, WM_HOTKEY};

    std::thread::spawn(move || {
        // SAFETY: the hotkey is registered for this thread, which then owns the message loop.
        unsafe {
            if RegisterHotKey(
                std::ptr::null_mut(),
                1,
                MOD_CONTROL | MOD_ALT | MOD_NOREPEAT,
                VK_PAUSE as u32,
            ) == 0
            {
                eprintln!("warning: could not register Ctrl+Alt+Pause emergency-stop hotkey");
                return;
            }
            let mut msg: MSG = std::mem::zeroed();
            while GetMessageW(&mut msg, std::ptr::null_mut(), 0, 0) > 0 {
                if msg.message == WM_HOTKEY {
                    let on = agent.toggle_emergency_stop();
                    eprintln!(
                        "emergency stop: input is now {}",
                        if on { "ENABLED" } else { "DISABLED" }
                    );
                }
            }
        }
    });
}

#[cfg(not(windows))]
pub fn spawn_emergency_hotkey<B: Backend + 'static>(_agent: Arc<Agent<B>>) {
    eprintln!("note: global emergency-stop hotkey is only available on Windows");
}
