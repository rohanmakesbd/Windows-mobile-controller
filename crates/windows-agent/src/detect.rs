//! Foreground window -> process lookup (Windows). Other OSes: always `None`.

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Foreground {
    /// File name only, e.g. `game.exe`.
    pub process_name: String,
    pub path: String,
}

#[cfg(windows)]
pub fn foreground_process() -> Option<Foreground> {
    use windows_sys::Win32::Foundation::CloseHandle;
    use windows_sys::Win32::System::Threading::{
        OpenProcess, QueryFullProcessImageNameW, PROCESS_QUERY_LIMITED_INFORMATION,
    };
    use windows_sys::Win32::UI::WindowsAndMessaging::{
        GetForegroundWindow, GetWindowThreadProcessId,
    };

    // SAFETY: plain Win32 queries with valid out-pointers; the process handle is closed.
    unsafe {
        let hwnd = GetForegroundWindow();
        if hwnd as usize == 0 {
            return None;
        }
        let mut pid: u32 = 0;
        GetWindowThreadProcessId(hwnd, &mut pid);
        if pid == 0 {
            return None;
        }
        let h = OpenProcess(PROCESS_QUERY_LIMITED_INFORMATION, 0, pid);
        if h as usize == 0 {
            return None;
        }
        let mut buf = [0u16; 1024];
        let mut len = buf.len() as u32;
        let ok = QueryFullProcessImageNameW(h, 0, buf.as_mut_ptr(), &mut len);
        CloseHandle(h);
        if ok == 0 {
            return None;
        }
        let path = String::from_utf16_lossy(&buf[..len as usize]);
        let process_name = path.rsplit(['\\', '/']).next().unwrap_or("").to_string();
        if process_name.is_empty() {
            return None;
        }
        Some(Foreground { process_name, path })
    }
}

#[cfg(not(windows))]
pub fn foreground_process() -> Option<Foreground> {
    None
}
