//! Shared data model for Universal Gamepad.
pub mod keys;
pub mod model;
pub mod validate;
pub mod wizard;

pub use model::*;
pub use validate::{migrate_profile_json, validate_profile, ValidationError};
