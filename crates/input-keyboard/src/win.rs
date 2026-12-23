//! Windows `SendInput` backend (user-mode, no admin / driver needed).

use crate::{Backend, Cmd};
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
    let scan = unsafe { MapVirtualKeyW(vk as u32, MAPVK_VK_TO_VSC) } as u16;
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
            // Gamepad commands are handled by the gamepad backend, not here.
            Cmd::PadButton { .. } | Cmd::PadStick { .. } | Cmd::PadTrigger { .. } => {}
        }
    }
}
