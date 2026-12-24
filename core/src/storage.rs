use serde::{Deserialize, Serialize};
use std::path::{Path, PathBuf};

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Bookmark {
    pub id: String,
    pub title: String,
    pub url: String,
    pub workspace: String,
    pub created_at: i64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct HistoryEntry {
    pub title: String,
    pub url: String,
    pub visited_at: i64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Workspace {
    pub id: String,
    pub name: String,
    pub icon: String,
    pub color: String,
}

impl Workspace {
    pub fn defaults() -> Vec<Self> {
        vec![
            Self {
                id: "default".into(),
                name: "Main".into(),
                icon: "🧭".into(),
                color: "#22d3ee".into(),
            },
            Self {
                id: "gaming".into(),
                name: "Gaming".into(),
                icon: "🎮".into(),
                color: "#818cf8".into(),
            },
            Self {
                id: "work".into(),
                name: "Work".into(),
                icon: "⚡".into(),
                color: "#34d399".into(),
            },
        ]
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct BrowserSettings {
    pub theme: String,        // "obsidian" | "pearl"
    pub language: String,     // "en" | "fa"
    pub tab_layout: String,   // "vertical" | "horizontal"
    pub shield_enabled: bool,
    pub auto_hibernate_secs: u64,
    pub game_mode_hud: bool,
    pub search_engine: String,
}

impl Default for BrowserSettings {
    fn default() -> Self {
        Self {
            theme: "obsidian".into(),
            language: "en".into(),
            tab_layout: "vertical".into(),
            shield_enabled: true,
            auto_hibernate_secs: 900,
            game_mode_hud: true,
            search_engine: "https://duckduckgo.com/?q=".into(),
        }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct PersistedState {
    #[serde(default)]
    pub bookmarks: Vec<Bookmark>,
    #[serde(default)]
    pub history: Vec<HistoryEntry>,
    #[serde(default = "Workspace::defaults")]
    pub workspaces: Vec<Workspace>,
    #[serde(default)]
    pub settings: BrowserSettings,
}

impl Default for PersistedState {
    fn default() -> Self {
        Self {
            bookmarks: vec![
                Bookmark {
                    id: "bm-1".into(),
                    title: "GitHub".into(),
                    url: "https://github.com".into(),
                    workspace: "work".into(),
                    created_at: 0,
                },
                Bookmark {
                    id: "bm-2".into(),
                    title: "Slow Roads (WebGL)".into(),
                    url: "https://slowroads.io".into(),
                    workspace: "gaming".into(),
                    created_at: 0,
                },
            ],
            history: Vec::new(),
            workspaces: Workspace::defaults(),
            settings: BrowserSettings::default(),
        }
    }
}

pub struct BrowserStore {
    path: PathBuf,
}

impl BrowserStore {
    pub fn new(dir: impl Into<PathBuf>) -> Self {
        Self {
            path: dir.into().join("nero-human-state.json"),
        }
    }

    pub fn path(&self) -> &Path {
        &self.path
    }

    pub fn load(&self) -> PersistedState {
        std::fs::read_to_string(&self.path)
            .ok()
            .and_then(|s| serde_json::from_str(&s).ok())
            .unwrap_or_default()
    }

    pub fn save(&self, state: &PersistedState) -> std::io::Result<()> {
        if let Some(parent) = self.path.parent() {
            std::fs::create_dir_all(parent)?;
        }
        let bytes = serde_json::to_vec_pretty(state)
            .map_err(|e| std::io::Error::new(std::io::ErrorKind::InvalidData, e))?;
        let tmp = self.path.with_extension("json.tmp");
        std::fs::write(&tmp, bytes)?;
        std::fs::rename(tmp, &self.path)?;
        Ok(())
    }
}

/// Export bookmarks as formatted JSON suitable for backup or sharing between devices.
pub fn export_bookmarks_json(bookmarks: &[Bookmark]) -> String {
    serde_json::to_string_pretty(bookmarks).unwrap_or_else(|_| "[]".into())
}

/// Import bookmarks from JSON, keeping only safe `http://` / `https://` URLs and deduplicating.
pub fn import_bookmarks_json(raw: &str, existing: &mut Vec<Bookmark>) -> Result<usize, String> {
    let incoming: Vec<Bookmark> =
        serde_json::from_str(raw).map_err(|e| format!("invalid bookmarks JSON: {e}"))?;
    let mut added = 0usize;
    for mut bm in incoming {
        let trimmed = bm.url.trim();
        let is_safe = trimmed.starts_with("http://") || trimmed.starts_with("https://");
        if !is_safe || existing.iter().any(|e| e.url == trimmed) {
            continue;
        }
        bm.url = trimmed.to_string();
        if bm.id.trim().is_empty() {
            bm.id = format!("bm-{}", &uuid::Uuid::new_v4().simple().to_string()[..6]);
        }
        if bm.title.trim().is_empty() {
            bm.title = bm.url.clone();
        }
        existing.push(bm);
        added += 1;
    }
    Ok(added)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn persisted_state_round_trip() {
        let dir = std::env::temp_dir().join(format!("nero-human-store-{}", std::process::id()));
        let store = BrowserStore::new(&dir);
        let mut st = PersistedState::default();
        st.history.push(HistoryEntry {
            title: "Example".into(),
            url: "https://example.com".into(),
            visited_at: 123,
        });
        store.save(&st).unwrap();
        let loaded = store.load();
        assert_eq!(loaded.history.len(), 1);
        assert_eq!(loaded.workspaces.len(), 3);
        let _ = std::fs::remove_dir_all(&dir);
    }

    #[test]
    fn bookmarks_export_import_dedups_and_filters_unsafe_urls() {
        let initial = vec![Bookmark {
            id: "a".into(),
            title: "GitHub".into(),
            url: "https://github.com".into(),
            workspace: "work".into(),
            created_at: 1,
        }];
        let json = export_bookmarks_json(&initial);
        let mut target = initial.clone();
        assert_eq!(import_bookmarks_json(&json, &mut target).unwrap(), 0);
        let mixed = r#"[
          {"id":"b","title":"Lichess","url":"https://lichess.org","workspace":"gaming","created_at":2},
          {"id":"bad","title":"XSS","url":"javascript:alert(1)","workspace":"default","created_at":3}
        ]"#;
        assert_eq!(import_bookmarks_json(mixed, &mut target).unwrap(), 1);
        assert_eq!(target.len(), 2);
        assert_eq!(target[1].url, "https://lichess.org");
    }
}
