//! Tiny SemVer-ish comparison used only to decide whether to show an
//! "update available" badge before the updater plugin's own check resolves,
//! and to compare the Windows app's version against the `android-update.json`
//! version shown on the Home screen (so a beginner owner can see at a glance
//! whether both platforms are on the same release). The actual update
//! download/signature verification is handled entirely by
//! `tauri-plugin-updater`; this module never decides whether to install
//! anything.

use std::cmp::Ordering;

/// Parses `"MAJOR.MINOR.PATCH"` (extra `-suffix`/`+build` text is ignored).
/// Returns `None` for anything that does not start with three dot-separated
/// numbers, instead of guessing.
pub fn parse(version: &str) -> Option<(u64, u64, u64)> {
    let core = version
        .split(['-', '+'])
        .next()
        .unwrap_or(version);
    let mut parts = core.trim().trim_start_matches('v').split('.');
    let major = parts.next()?.parse().ok()?;
    let minor = parts.next()?.parse().ok()?;
    let patch = parts.next()?.parse().ok()?;
    if parts.next().is_some() {
        return None; // more than three numeric components: not plain SemVer
    }
    Some((major, minor, patch))
}

/// `true` when `candidate` is a strictly newer version than `current`.
/// Unparseable input is treated as "not newer" (never offers a bad update).
pub fn is_newer(current: &str, candidate: &str) -> bool {
    match (parse(current), parse(candidate)) {
        (Some(a), Some(b)) => b.cmp(&a) == Ordering::Greater,
        _ => false,
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_plain_semver() {
        assert_eq!(parse("1.2.3"), Some((1, 2, 3)));
        assert_eq!(parse("v1.2.3"), Some((1, 2, 3)));
    }

    #[test]
    fn parses_with_prerelease_and_build_suffix() {
        assert_eq!(parse("1.2.3-beta.1"), Some((1, 2, 3)));
        assert_eq!(parse("1.2.3+build.9"), Some((1, 2, 3)));
    }

    #[test]
    fn rejects_malformed_versions() {
        assert_eq!(parse("1.2"), None);
        assert_eq!(parse("1.2.3.4"), None);
        assert_eq!(parse("not-a-version"), None);
        assert_eq!(parse(""), None);
    }

    #[test]
    fn detects_newer_patch_minor_and_major() {
        assert!(is_newer("1.0.0", "1.0.1"));
        assert!(is_newer("1.0.0", "1.1.0"));
        assert!(is_newer("1.0.0", "2.0.0"));
    }

    #[test]
    fn does_not_flag_equal_or_older_as_newer() {
        assert!(!is_newer("1.2.3", "1.2.3"));
        assert!(!is_newer("1.2.3", "1.2.2"));
        assert!(!is_newer("2.0.0", "1.9.9"));
    }

    #[test]
    fn unparseable_input_is_never_newer() {
        assert!(!is_newer("garbage", "1.0.0"));
        assert!(!is_newer("1.0.0", "garbage"));
    }
}
