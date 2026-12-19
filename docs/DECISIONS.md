# Implementation decisions

- Work remains on the Arena-provided active branch; creating or switching branches would detach this session from its tracked work.
- Built-in profile bindings are suggestions, not verified game-specific detections. The templates intentionally carry no process names and must be customized by the user.
- The first profile-store schema stores versioned JSON documents in SQLite and uses SQLite `user_version` for migrations. JSON exports carry an explicit format version; unsupported future versions are rejected rather than silently downgraded.
- OCR is not implemented; no OCR result is fabricated. A signed Windows virtual-gamepad driver cannot be shipped from this repository and must remain blocked/experimental pending a safe maintained driver.
- The authoring environment does not expose Cargo, Java, Gradle, Android SDK, or a Windows host. No native build/test result is claimed from this turn.
