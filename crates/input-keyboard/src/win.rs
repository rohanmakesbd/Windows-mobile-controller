//! Windows `SendInput` backend (user-mode, no admin / driver needed).

use crate::{Backend, Cmd, PowerAction};
use std::os::windows::process::CommandExt;
use std::process::Command;
use ug_core::model::MouseButton;
use windows_sys::Win32::UI::Input::KeyboardAndMouse::*;

pub struct SendInputBackend;

impl SendInputBackend {
    pub fn new() -> Self {
        SendInputBackend
    }
}

impl Default for SendInputBackend {
    fn default() -> Self {
        Self::new()
    }
}

fn send(input: INPUT) {
    // SAFETY: `input` is a fully initialised INPUT; we pass exactly one element.
    unsafe {
        SendInput(1, &input, std::mem::size_of::<INPUT>() as i32);
    }
}

fn key_input(vk: u16, extended: bool, up: bool) -> INPUT {
    // Prefer hardware scan codes: many games read DirectInput / raw input and
    // ignore virtual-key events.
    // Volume and media keys are only reliable as virtual keys.
    let scan = if (VK_VOLUME_MUTE..=VK_MEDIA_PLAY_PAUSE).contains(&vk) {
        0
    } else {
        unsafe { MapVirtualKeyW(vk as u32, MAPVK_VK_TO_VSC) as u16 }
    };
    let mut flags = 0;
    let (w_vk, w_scan) = if scan != 0 {
        flags |= KEYEVENTF_SCANCODE;
        (0, scan)
    } else {
        (vk, 0)
    };
    if extended {
        flags |= KEYEVENTF_EXTENDEDKEY;
    }
    if up {
        flags |= KEYEVENTF_KEYUP;
    }
    INPUT {
        r#type: INPUT_KEYBOARD,
        Anonymous: INPUT_0 {
            ki: KEYBDINPUT {
                wVk: w_vk,
                wScan: w_scan,
                dwFlags: flags,
                time: 0,
                dwExtraInfo: 0,
            },
        },
    }
}

fn unicode_input(unit: u16, up: bool) -> INPUT {
    INPUT {
        r#type: INPUT_KEYBOARD,
        Anonymous: INPUT_0 {
            ki: KEYBDINPUT {
                wVk: 0,
                wScan: unit,
                dwFlags: KEYEVENTF_UNICODE | if up { KEYEVENTF_KEYUP } else { 0 },
                time: 0,
                dwExtraInfo: 0,
            },
        },
    }
}

/// Run a Windows system tool by its full path, without flashing a console window.
fn power(action: PowerAction) {
    const CREATE_NO_WINDOW: u32 = 0x0800_0000;
    let root = std::env::var("SystemRoot").unwrap_or_else(|_| r"C:\Windows".into());
    let (program, args): (&str, &[&str]) = match action {
        PowerAction::Lock => ("rundll32.exe", &["user32.dll,LockWorkStation"]),
        PowerAction::Sleep => (
            r"WindowsPowerShell\v1.0\powershell.exe",
            &[
                "-NoProfile",
                "-Command",
                "Add-Type -A System.Windows.Forms; \
                 [System.Windows.Forms.Application]::SetSuspendState('Suspend',$false,$false)",
            ],
        ),
        // A 30 second delay leaves time to press "Cancel" on the phone.
        PowerAction::Shutdown => ("shutdown.exe", &["/s", "/t", "30"]),
        PowerAction::Restart => ("shutdown.exe", &["/r", "/t", "30"]),
        PowerAction::Cancel => ("shutdown.exe", &["/a"]),
    };
    let _ = Command::new(format!(r"{root}\System32\{program}"))
        .args(args)
        .creation_flags(CREATE_NO_WINDOW)
        .spawn();
}

fn mouse_input(dx: i32, dy: i32, flags: u32) -> INPUT {
    INPUT {
        r#type: INPUT_MOUSE,
        Anonymous: INPUT_0 {
            mi: MOUSEINPUT {
                dx,
                dy,
                mouseData: 0,
                dwFlags: flags,
                time: 0,
                dwExtraInfo: 0,
            },
        },
    }
}

impl Backend for SendInputBackend {
    fn send(&mut self, cmd: Cmd) {
        match cmd {
            Cmd::KeyDown { vk, extended } => send(key_input(vk, extended, false)),
            Cmd::KeyUp { vk, extended } => send(key_input(vk, extended, true)),
            Cmd::MouseDown(b) => send(mouse_input(
                0,
                0,
                match b {
                    MouseButton::Left => MOUSEEVENTF_LEFTDOWN,
                    MouseButton::Right => MOUSEEVENTF_RIGHTDOWN,
                    MouseButton::Middle => MOUSEEVENTF_MIDDLEDOWN,
                },
            )),
            Cmd::MouseUp(b) => send(mouse_input(
                0,
                0,
                match b {
                    MouseButton::Left => MOUSEEVENTF_LEFTUP,
                    MouseButton::Right => MOUSEEVENTF_RIGHTUP,
                    MouseButton::Middle => MOUSEEVENTF_MIDDLEUP,
                },
            )),
            Cmd::MouseMove { dx, dy } => send(mouse_input(dx, dy, MOUSEEVENTF_MOVE)),
            // Absolute positions are on a 0..=65535 grid over the primary
            // monitor, so Windows display scaling does not matter.
            Cmd::MouseTo { x, y } => send(mouse_input(
                i32::from(x),
                i32::from(y),
                MOUSEEVENTF_MOVE | MOUSEEVENTF_ABSOLUTE,
            )),
            Cmd::MouseWheel { delta, horizontal } => {
                let flags = if horizontal {
                    MOUSEEVENTF_HWHEEL
                } else {
                    MOUSEEVENTF_WHEEL
                };
                let mut input = mouse_input(0, 0, flags);
                // Only `mi` is ever written by `mouse_input`.
                input.Anonymous.mi.mouseData = delta as _;
                send(input);
            }
            Cmd::Char(unit) => {
                send(unicode_input(unit, false));
                send(unicode_input(unit, true));
            }
            Cmd::Power(action) => power(action),
            // Gamepad commands are handled by the gamepad backend, not here.
            Cmd::PadButton { .. } | Cmd::PadStick { .. } | Cmd::PadTrigger { .. } => {}
        }
    }
}
