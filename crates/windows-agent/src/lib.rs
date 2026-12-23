//! Universal Gamepad Windows agent library.
pub mod agent;
pub mod audio;
pub mod detect;
pub mod devices;
pub mod discover;
pub mod hotkey;
pub mod phone_screen;
pub mod popup;
pub mod scanner;
pub mod screen;
pub mod server;
pub mod session;
pub mod tls;
pub mod util;

pub use agent::Agent;
pub use devices::DeviceStore;
pub use session::Session;
