//! Local SQLite-backed profile and layout persistence.
use rusqlite::{params, Connection, OptionalExtension};
use serde::{Deserialize, Serialize};
use std::{fs, path::Path};
use thiserror::Error;
use ug_core::Profile;

const SCHEMA_VERSION: i64 = 1;
const EXPORT_VERSION: u32 = 1;

#[derive(Debug, Error)]
pub enum StoreError {
    #[error("database error: {0}")]
    Database(#[from] rusqlite::Error),
    #[error("JSON error: {0}")]
    Json(#[from] serde_json::Error),
    #[error("I/O error: {0}")]
    Io(#[from] std::io::Error),
    #[error("unsupported export version {0}")]
    UnsupportedVersion(u32),
    #[error("profile not found: {0}")]
    NotFound(String),
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
pub struct Layout {
    pub layout_id: String,
    pub profile_id: String,
    pub name: String,
    #[serde(default)]
    pub orientation: String,
    #[serde(default)]
    pub controls: Vec<serde_json::Value>,
}

#[derive(Debug, Serialize, Deserialize)]
pub struct ProfileExport {
    pub format_version: u32,
    pub profile: Profile,
    #[serde(default)]
    pub layouts: Vec<Layout>,
}

pub struct ProfileStore { conn: Connection }

impl ProfileStore {
    pub fn open(path: impl AsRef<Path>) -> Result<Self, StoreError> {
        let conn = Connection::open(path)?;
        Self::from_connection(conn)
    }

    pub fn open_in_memory() -> Result<Self, StoreError> {
        Self::from_connection(Connection::open_in_memory()?)
    }

    fn from_connection(conn: Connection) -> Result<Self, StoreError> {
        conn.pragma_update(None, "foreign_keys", "ON")?;
        let version: i64 = conn.pragma_query_value(None, "user_version", |row| row.get(0))?;
        if version > SCHEMA_VERSION { return Err(StoreError::UnsupportedVersion(version as u32)); }
        if version == 0 {
            conn.execute_batch("BEGIN IMMEDIATE;
                CREATE TABLE profiles (profile_id TEXT PRIMARY KEY NOT NULL, document TEXT NOT NULL);
                CREATE TABLE layouts (layout_id TEXT PRIMARY KEY NOT NULL, profile_id TEXT NOT NULL REFERENCES profiles(profile_id) ON DELETE CASCADE, document TEXT NOT NULL);
                PRAGMA user_version = 1;
                COMMIT;")?;
        }
        Ok(Self { conn })
    }

    pub fn save_profile(&mut self, profile: &Profile) -> Result<(), StoreError> {
        let json = serde_json::to_string(profile)?;
        self.conn.execute("INSERT INTO profiles(profile_id,document) VALUES (?1,?2) ON CONFLICT(profile_id) DO UPDATE SET document=excluded.document", params![profile.profile_id, json])?;
        Ok(())
    }

    pub fn get_profile(&self, id: &str) -> Result<Option<Profile>, StoreError> {
        let json: Option<String> = self.conn.query_row("SELECT document FROM profiles WHERE profile_id=?1", [id], |r| r.get(0)).optional()?;
        json.map(|s| serde_json::from_str(&s).map_err(StoreError::from)).transpose()
    }

    pub fn list_profiles(&self) -> Result<Vec<Profile>, StoreError> {
        let mut statement = self.conn.prepare("SELECT document FROM profiles ORDER BY profile_id")?;
        let rows = statement.query_map([], |r| r.get::<_, String>(0))?;
        rows.map(|r| Ok(serde_json::from_str(&r?)?)).collect()
    }

    pub fn delete_profile(&mut self, id: &str) -> Result<bool, StoreError> {
        Ok(self.conn.execute("DELETE FROM profiles WHERE profile_id=?1", [id])? != 0)
    }

    pub fn duplicate_profile(&mut self, source: &str, new_id: &str) -> Result<Profile, StoreError> {
        let mut profile = self.get_profile(source)?.ok_or_else(|| StoreError::NotFound(source.into()))?;
        if self.get_profile(new_id)?.is_some() { return Err(StoreError::NotFound(format!("duplicate profile id: {new_id}"))); }
        profile.profile_id = new_id.into();
        profile.game_name = format!("{} (copy)", profile.game_name);
        self.save_profile(&profile)?;
        Ok(profile)
    }

    pub fn save_layout(&mut self, layout: &Layout) -> Result<(), StoreError> {
        let document = serde_json::to_string(layout)?;
        self.conn.execute("INSERT INTO layouts(layout_id,profile_id,document) VALUES (?1,?2,?3) ON CONFLICT(layout_id) DO UPDATE SET profile_id=excluded.profile_id, document=excluded.document", params![layout.layout_id, layout.profile_id, document])?;
        Ok(())
    }

    pub fn layouts_for(&self, profile_id: &str) -> Result<Vec<Layout>, StoreError> {
        let mut stmt = self.conn.prepare("SELECT document FROM layouts WHERE profile_id=?1 ORDER BY layout_id")?;
        let rows = stmt.query_map([profile_id], |r| r.get::<_, String>(0))?;
        rows.map(|r| Ok(serde_json::from_str(&r?)?)).collect()
    }

    pub fn export_profile(&self, id: &str) -> Result<String, StoreError> {
        let profile = self.get_profile(id)?.ok_or_else(|| StoreError::NotFound(id.into()))?;
        Ok(serde_json::to_string_pretty(&ProfileExport { format_version: EXPORT_VERSION, profile, layouts: self.layouts_for(id)? })?)
    }

    pub fn import_profile(&mut self, json: &str) -> Result<Profile, StoreError> {
        let export: ProfileExport = serde_json::from_str(json)?;
        if export.format_version != EXPORT_VERSION { return Err(StoreError::UnsupportedVersion(export.format_version)); }
        let id = export.profile.profile_id.clone();
        let tx = self.conn.transaction()?;
        tx.execute("INSERT INTO profiles(profile_id,document) VALUES (?1,?2) ON CONFLICT(profile_id) DO UPDATE SET document=excluded.document", params![id, serde_json::to_string(&export.profile)?])?;
        for layout in &export.layouts {
            tx.execute("INSERT INTO layouts(layout_id,profile_id,document) VALUES (?1,?2,?3) ON CONFLICT(layout_id) DO UPDATE SET profile_id=excluded.profile_id,document=excluded.document", params![layout.layout_id, layout.profile_id, serde_json::to_string(layout)?])?;
        }
        tx.commit()?;
        Ok(export.profile)
    }

    /// Consistent SQLite snapshot; destination is replaced only after backup succeeds.
    pub fn backup(&self, destination: impl AsRef<Path>) -> Result<(), StoreError> {
        let mut backup_conn = Connection::open(destination)?;
        let backup = rusqlite::backup::Backup::new(&self.conn, &mut backup_conn)?;
        backup.run_to_completion(64, std::time::Duration::from_millis(10), None)?;
        Ok(())
    }

    pub fn reset(&mut self) -> Result<(), StoreError> {
        self.conn.execute_batch("DELETE FROM layouts; DELETE FROM profiles;")?;
        Ok(())
    }

    pub fn import_builtin_dir(&mut self, path: impl AsRef<Path>) -> Result<usize, StoreError> {
        let mut count = 0;
        for entry in fs::read_dir(path)? {
            let entry = entry?;
            if entry.path().extension().is_some_and(|ext| ext == "json") {
                let profile: Profile = serde_json::from_slice(&fs::read(entry.path())?)?;
                self.save_profile(&profile)?;
                count += 1;
            }
        }
        Ok(count)
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use ug_core::validate_profile;
    #[test]
    fn profile_roundtrip_duplicate_delete_and_reset() {
        let mut store = ProfileStore::open_in_memory().unwrap();
        let p = Profile::new("demo", "Demo");
        store.save_profile(&p).unwrap();
        assert_eq!(store.get_profile("demo").unwrap(), Some(p));
        let copy = store.duplicate_profile("demo", "copy").unwrap();
        assert_eq!(copy.profile_id, "copy");
        assert!(store.delete_profile("demo").unwrap());
        store.reset().unwrap();
        assert!(store.list_profiles().unwrap().is_empty());
    }

    #[test]
    fn every_built_in_profile_deserializes_and_validates() {
        let directory = Path::new(env!("CARGO_MANIFEST_DIR")).join("../../game-profiles/built-in");
        let files: Vec<_> = fs::read_dir(directory).unwrap().map(Result::unwrap).collect();
        assert!(files.len() >= 6);
        for file in files.into_iter().filter(|f| f.path().extension().is_some_and(|e| e == "json")) {
            let profile: Profile = serde_json::from_slice(&fs::read(file.path()).unwrap()).unwrap();
            validate_profile(&profile).unwrap_or_else(|err| panic!("{}: {err}", file.path().display()));
        }
    }

    #[test]
    fn export_import_includes_layout() {
        let mut store = ProfileStore::open_in_memory().unwrap();
        store.save_profile(&Profile::new("demo", "Demo")).unwrap();
        store.save_layout(&Layout { layout_id: "default".into(), profile_id: "demo".into(), name: "Default".into(), orientation: "landscape".into(), controls: vec![] }).unwrap();
        let text = store.export_profile("demo").unwrap();
        let mut other = ProfileStore::open_in_memory().unwrap();
        other.import_profile(&text).unwrap();
        assert_eq!(other.layouts_for("demo").unwrap().len(), 1);
    }
}
