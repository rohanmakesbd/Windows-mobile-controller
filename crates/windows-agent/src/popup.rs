//! A yes/no box that appears above other windows, even when the app is minimized.

/// Blocks until the person answers. `false` on "No", and always outside Windows.
#[cfg(windows)]
pub fn ask(title: &str, message: &str) -> bool {
    use windows_sys::Win32::UI::WindowsAndMessaging::*;

    let wide = |s: &str| s.encode_utf16().chain(Some(0)).collect::<Vec<u16>>();
    let (title, message) = (wide(title), wide(message));
    // "No" is the default button, so a key pressed by accident never allows.
    let style =
        MB_YESNO | MB_ICONQUESTION | MB_DEFBUTTON2 | MB_TOPMOST | MB_SETFOREGROUND | MB_SYSTEMMODAL;
    // SAFETY: both strings are NUL-terminated and outlive the call.
    unsafe {
        MessageBoxW(
            std::ptr::null_mut(),
            message.as_ptr(),
            title.as_ptr(),
            style,
        ) == IDYES
    }
}

#[cfg(not(windows))]
pub fn ask(_title: &str, _message: &str) -> bool {
    false
}
