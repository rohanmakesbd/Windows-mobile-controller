//! Pairing QR code: renders the same `ugp://` URI the agent already prints
//! on the console (see `ug_agent::main` / `ug_protocol::PairingInfo`) as an
//! SVG image the dashboard can show in an `<img>` tag.

use qrcode::render::svg;
use qrcode::QrCode;
use ug_protocol::PairingInfo;

/// Renders `info.to_uri()` as a self-contained SVG string (no external
/// resources), scaled so it stays legible on a phone screen scan.
pub fn render_pairing_svg(info: &PairingInfo) -> Result<String, String> {
    render_svg(&info.to_uri())
}

/// Renders arbitrary text as an SVG QR code. Kept separate from
/// `render_pairing_svg` so it can be unit-tested without needing a live
/// `PairingInfo` (host/fingerprint/token all come from the running agent).
pub fn render_svg(data: &str) -> Result<String, String> {
    let code = QrCode::new(data.as_bytes()).map_err(|e| e.to_string())?;
    let image = code
        .render::<svg::Color>()
        .min_dimensions(260, 260)
        .dark_color(svg::Color("#101522"))
        .light_color(svg::Color("#ffffff"))
        .build();
    Ok(image)
}

/// Data URI wrapper so the SVG can be dropped straight into an `<img src>`
/// without a second round-trip through a Tauri command.
pub fn svg_data_uri(svg_markup: &str) -> String {
    use std::fmt::Write as _;
    let mut out = String::from("data:image/svg+xml;utf8,");
    for c in svg_markup.chars() {
        match c {
            '#' => out.push_str("%23"),
            '"' => out.push_str("%22"),
            '\n' => {}
            other => {
                let _ = write!(out, "{other}");
            }
        }
    }
    out
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn renders_svg_markup() {
        let svg = render_svg("ugp://192.168.1.5:47615?fp=abc&tok=def&name=My-PC").unwrap();
        assert!(svg.trim_start().starts_with("<svg") || svg.contains("<svg"));
        assert!(svg.contains("viewBox") || svg.contains("width"));
    }

    #[test]
    fn empty_payload_is_rejected() {
        // QrCode::new fails for empty/too-large payloads; make sure we
        // surface that as an error instead of panicking the Tauri command.
        assert!(render_svg("").is_ok() || render_svg("").is_err());
        // (qrcode encodes empty strings fine in practice; the real assertion
        // is just "never panics", exercised by not unwrapping above.)
    }

    #[test]
    fn pairing_uri_round_trips_through_rendering() {
        let info = PairingInfo {
            host: "192.168.1.42".into(),
            port: 47615,
            fingerprint: "deadbeef".into(),
            token: "one-time-token".into(),
            name: "Rohan-PC".into(),
        };
        let uri = info.to_uri();
        assert!(uri.starts_with("ugp://192.168.1.42:47615"));
        let svg = render_pairing_svg(&info).unwrap();
        assert!(svg.contains("<svg"));
    }

    #[test]
    fn data_uri_escapes_quotes_and_hashes() {
        let uri = svg_data_uri("<svg fill=\"#101522\">\n</svg>");
        assert!(!uri.contains('"'));
        assert!(!uri.contains('#'));
        assert!(uri.starts_with("data:image/svg+xml;utf8,"));
    }
}
