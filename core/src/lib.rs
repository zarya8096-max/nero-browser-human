pub mod gaming;
pub mod reader;
pub mod shield;
pub mod storage;

pub use gaming::{detect_game_site, game_boost_script, GameProfile};
pub use reader::{extract_readable_text, READER_MODE_JS};
pub use shield::{ShieldEngine, COSMETIC_SHIELD_JS};
pub use storage::{
    export_bookmarks_json, import_bookmarks_json, Bookmark, BrowserSettings, BrowserStore,
    HistoryEntry, PersistedState, Workspace,
};
