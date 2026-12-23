//! One JPEG picture of the primary monitor, for the phone's "PC Screen" view.

/// Width of the picture sent to the phone; smaller screens are not enlarged.
#[cfg(windows)]
const MAX_WIDTH: i32 = 960;

/// Returns `(base64 JPEG, width, height)`, or `None` if the screen cannot be read
/// (locked PC, UAC prompt, or not Windows).
#[cfg(windows)]
pub fn capture() -> Option<(String, u16, u16)> {
    use base64::Engine;
    use windows_sys::Win32::Graphics::Gdi::*;
    use windows_sys::Win32::UI::WindowsAndMessaging::{GetSystemMetrics, SM_CXSCREEN, SM_CYSCREEN};

    // SAFETY: every GDI handle is checked before use and released below, and
    // `pixels` is exactly the size of the 32-bit bitmap `GetDIBits` fills.
    let (pixels, width, height) = unsafe {
        let (sw, sh) = (GetSystemMetrics(SM_CXSCREEN), GetSystemMetrics(SM_CYSCREEN));
        if sw <= 0 || sh <= 0 {
            return None;
        }
        let width = sw.min(MAX_WIDTH);
        let height = (sh as i64 * width as i64 / sw as i64).max(1) as i32;

        let screen = GetDC(std::ptr::null_mut());
        if screen.is_null() {
            return None;
        }
        let memory = CreateCompatibleDC(screen);
        let bitmap = CreateCompatibleBitmap(screen, width, height);
        let mut pixels = vec![0u8; width as usize * height as usize * 4];
        let mut ok = false;
        if !memory.is_null() && !bitmap.is_null() {
            let previous = SelectObject(memory, bitmap);
            SetStretchBltMode(memory, HALFTONE);
            let copied = StretchBlt(memory, 0, 0, width, height, screen, 0, 0, sw, sh, SRCCOPY);
            // The bitmap must not be selected into a DC while GetDIBits reads it.
            SelectObject(memory, previous);
            let mut info: BITMAPINFO = std::mem::zeroed();
            info.bmiHeader.biSize = std::mem::size_of::<BITMAPINFOHEADER>() as u32;
            info.bmiHeader.biWidth = width;
            info.bmiHeader.biHeight = -height; // top row first
            info.bmiHeader.biPlanes = 1;
            info.bmiHeader.biBitCount = 32;
            info.bmiHeader.biCompression = BI_RGB;
            ok = copied != 0
                && GetDIBits(
                    memory,
                    bitmap,
                    0,
                    height as u32,
                    pixels.as_mut_ptr().cast(),
                    &mut info,
                    DIB_RGB_COLORS,
                ) == height;
        }
        if !bitmap.is_null() {
            DeleteObject(bitmap);
        }
        if !memory.is_null() {
            DeleteDC(memory);
        }
        ReleaseDC(std::ptr::null_mut(), screen);
        if !ok {
            return None;
        }
        (pixels, width as u16, height as u16)
    };

    let mut jpeg = Vec::new();
    jpeg_encoder::Encoder::new(&mut jpeg, 50)
        .encode(&pixels, width, height, jpeg_encoder::ColorType::Bgra)
        .ok()?;
    let data = base64::engine::general_purpose::STANDARD.encode(jpeg);
    Some((data, width, height))
}

#[cfg(not(windows))]
pub fn capture() -> Option<(String, u16, u16)> {
    None
}
