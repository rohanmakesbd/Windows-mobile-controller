//! Paired device registry. Only a SHA-256 hash of each device secret is stored.

use crate::util::{ct_eq, random_hex, sha256_hex};
use serde::{Deserialize, Serialize};
use std::collections::HashMap;
use std::path::PathBuf;

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DeviceRecord {
    pub name: String,
    pub secret_hash: String,
}

#[derive(Debug, Default)]
pub struct DeviceStore {
    devices: HashMap<String, DeviceRecord>,
    path: Option<PathBuf>,
}

impl DeviceStore {
    pub fn in_memory() -> Self {
        Self::default()
    }

    /// Load from `path` (missing file = empty). Changes are written back to `path`.
    pub fn open(path: PathBuf) -> std::io::Result<Self> {
        let devices = match std::fs::read_to_string(&path) {
            Ok(s) => serde_json::from_str(&s)
                .map_err(|e| std::io::Error::new(std::io::ErrorKind::InvalidData, e))?,
            Err(e) if e.kind() == std::io::ErrorKind::NotFound => HashMap::new(),
            Err(e) => return Err(e),
        };
        Ok(DeviceStore {
            devices,
            path: Some(path),
        })
    }

    fn save(&self) {
        if let Some(p) = &self.path {
            if let Ok(s) = serde_json::to_string_pretty(&self.devices) {
                let tmp = p.with_extension("tmp");
                if std::fs::write(&tmp, s).is_ok() {
                    let _ = std::fs::rename(&tmp, p);
                }
            }
        }
    }

    /// Register (or re-register) a device; returns the new plaintext secret.
    pub fn pair(&mut self, device_id: &str, name: &str) -> String {
        let secret = random_hex(32);
        self.devices.insert(
            device_id.to_string(),
            DeviceRecord {
                name: name.to_string(),
                secret_hash: sha256_hex(secret.as_bytes()),
            },
        );
        self.save();
        secret
    }

    pub fn verify(&self, device_id: &str, secret: &str) -> bool {
        match self.devices.get(device_id) {
            Some(r) => ct_eq(&r.secret_hash, &sha256_hex(secret.as_bytes())),
            None => false,
        }
    }

    pub fn revoke(&mut self, device_id: &str) -> bool {
        let had = self.devices.remove(device_id).is_some();
        if had {
            self.save();
        }
        had
    }

    pub fn list(&self) -> Vec<(String, String)> {
        let mut v: Vec<_> = self
            .devices
            .iter()
            .map(|(id, r)| (id.clone(), r.name.clone()))
            .collect();
        v.sort();
        v
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn pair_verify_revoke_persist() {
        let dir = std::env::temp_dir().join(format!("ug-dev-{}", random_hex(6)));
        std::fs::create_dir_all(&dir).unwrap();
        let path = dir.join("devices.json");
        let mut s = DeviceStore::open(path.clone()).unwrap();
        let secret = s.pair("phone1", "My Phone");
        assert!(s.verify("phone1", &secret));
        assert!(!s.verify("phone1", "wrong"));
        assert!(!s.verify("other", &secret));
        // plaintext secret never stored
        assert!(!std::fs::read_to_string(&path).unwrap().contains(&secret));
        let s2 = DeviceStore::open(path.clone()).unwrap();
        assert!(s2.verify("phone1", &secret));
        let mut s2 = s2;
        assert!(s2.revoke("phone1"));
        assert!(!s2.verify("phone1", &secret));
        let _ = std::fs::remove_dir_all(dir);
    }
}
