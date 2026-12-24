#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

use nero_human_core::{
    detect_game_site, export_bookmarks_json, game_boost_script, import_bookmarks_json, Bookmark,
    BrowserSettings, BrowserStore, HistoryEntry, PersistedState, ShieldEngine, Workspace,
    COSMETIC_SHIELD_JS, READER_MODE_JS,
};
use parking_lot::Mutex;
use serde::{Deserialize, Serialize};
use std::path::PathBuf;
use std::sync::Arc;
use tauri::{
    window::WindowBuilder, AppHandle, Emitter, LogicalPosition, LogicalSize, Manager, State,
    WebviewBuilder, WebviewUrl, WindowEvent,
};
use url::Url;
use uuid::Uuid;

const NEWTAB_MARKER: &str = "nero://newtab";
const SIDEBAR_W: f64 = 236.0;
const TOPBAR_H: f64 = 52.0;

#[derive(Debug, Clone, Serialize, Deserialize)]
struct DesktopTab {
    id: String,
    label: String,
    url: String,
    title: String,
    workspace: String,
    hibernated: bool,
    is_game: bool,
    private: bool,
    #[serde(default)]
    pinned: bool,
}

#[derive(Debug, Clone, Serialize)]
struct UiSnapshot {
    tabs: Vec<DesktopTab>,
    active_tab_id: String,
    split_tab_id: Option<String>,
    recently_closed_count: usize,
    active_workspace: String,
    game_mode: bool,
    overlay_open: bool,
    zoom_pct: u32,
    shield_enabled: bool,
    shield_blocked: u64,
    shield_rules: usize,
    bookmarks: Vec<Bookmark>,
    history: Vec<HistoryEntry>,
    workspaces: Vec<Workspace>,
    settings: BrowserSettings,
}

struct BrowserState {
    tabs: Mutex<Vec<DesktopTab>>,
    recently_closed: Mutex<Vec<DesktopTab>>,
    active_tab_id: Mutex<String>,
    split_tab_id: Mutex<Option<String>>,
    active_workspace: Mutex<String>,
    game_mode: Mutex<bool>,
    overlay_open: Mutex<bool>,
    zoom_pct: Mutex<u32>,
    shield: Arc<ShieldEngine>,
    persisted: Mutex<PersistedState>,
    store: BrowserStore,
}

impl BrowserState {
    fn new(data_dir: PathBuf) -> Self {
        let store = BrowserStore::new(data_dir);
        let persisted = store.load();
        let shield_on = persisted.settings.shield_enabled;
        let shield = Arc::new(ShieldEngine::new());
        shield.set_enabled(shield_on);
        let first_id = Uuid::new_v4().simple().to_string()[..8].to_string();
        let first = DesktopTab {
            id: first_id.clone(),
            label: format!("tab-{first_id}"),
            url: NEWTAB_MARKER.into(),
            title: "New Tab & Game Hub".into(),
            workspace: "default".into(),
            hibernated: false,
            is_game: false,
            private: false,
            pinned: false,
        };
        Self {
            tabs: Mutex::new(vec![first]),
            recently_closed: Mutex::new(Vec::new()),
            active_tab_id: Mutex::new(first_id),
            split_tab_id: Mutex::new(None),
            active_workspace: Mutex::new("default".into()),
            game_mode: Mutex::new(false),
            overlay_open: Mutex::new(false),
            zoom_pct: Mutex::new(100),
            shield,
            persisted: Mutex::new(persisted),
            store,
        }
    }

    fn snapshot(&self) -> UiSnapshot {
        let p = self.persisted.lock().clone();
        let mut sorted_tabs = self.tabs.lock().clone();
        sorted_tabs.sort_by_key(|t| !t.pinned);
        UiSnapshot {
            tabs: sorted_tabs,
            active_tab_id: self.active_tab_id.lock().clone(),
            split_tab_id: self.split_tab_id.lock().clone(),
            recently_closed_count: self.recently_closed.lock().len(),
            active_workspace: self.active_workspace.lock().clone(),
            game_mode: *self.game_mode.lock(),
            overlay_open: *self.overlay_open.lock(),
            zoom_pct: *self.zoom_pct.lock(),
            shield_enabled: p.settings.shield_enabled,
            shield_blocked: self.shield.blocked_total(),
            shield_rules: self.shield.rule_count(),
            bookmarks: p.bookmarks,
            history: p.history.into_iter().take(120).collect(),
            workspaces: p.workspaces,
            settings: p.settings,
        }
    }

    fn save(&self) {
        let snap = self.persisted.lock().clone();
        let _ = self.store.save(&snap);
    }
}

fn content_bounds(app: &AppHandle, st: &BrowserState) -> (f64, f64, f64, f64) {
    let Some(win) = app.get_window("main") else {
        return (SIDEBAR_W, TOPBAR_H, 1044.0, 768.0);
    };
    let sf = win.scale_factor().unwrap_or(1.0);
    let sz = win
        .inner_size()
        .map(|s| (s.width as f64 / sf, s.height as f64 / sf))
        .unwrap_or((1280.0, 820.0));
    let game_mode = *st.game_mode.lock();
    let vertical = st.persisted.lock().settings.tab_layout != "horizontal";
    let (x, y) = if game_mode {
        (0.0, 38.0)
    } else if vertical {
        (SIDEBAR_W, TOPBAR_H)
    } else {
        (0.0, TOPBAR_H + 38.0)
    };
    (x, y, (sz.0 - x).max(100.0), (sz.1 - y).max(100.0))
}

fn sync_chrome_and_tabs(app: &AppHandle, st: &BrowserState) {
    let Some(win) = app.get_window("main") else {
        return;
    };
    let sf = win.scale_factor().unwrap_or(1.0);
    let (ww, wh) = win
        .inner_size()
        .map(|s| (s.width as f64 / sf, s.height as f64 / sf))
        .unwrap_or((1280.0, 820.0));
    if let Some(chrome) = app.get_webview("chrome") {
        let _ = chrome.set_position(LogicalPosition::new(0.0, 0.0));
        let _ = chrome.set_size(LogicalSize::new(ww, wh));
    }

    let (cx, cy, cw, ch) = content_bounds(app, st);
    let active_id = st.active_tab_id.lock().clone();
    let split_id = st.split_tab_id.lock().clone().filter(|s| s != &active_id);
    let overlay = *st.overlay_open.lock();
    let tabs = st.tabs.lock().clone();

    let half_w = if split_id.is_some() { (cw - 4.0) * 0.5 } else { cw };

    for t in &tabs {
        if let Some(wv) = app.get_webview(&t.label) {
            if !overlay && !t.hibernated && t.id == active_id {
                let _ = wv.set_position(LogicalPosition::new(cx, cy));
                let _ = wv.set_size(LogicalSize::new(half_w, ch));
                let _ = wv.show();
            } else if !overlay && !t.hibernated && Some(t.id.as_str()) == split_id.as_deref() {
                let _ = wv.set_position(LogicalPosition::new(cx + half_w + 4.0, cy));
                let _ = wv.set_size(LogicalSize::new(half_w, ch));
                let _ = wv.show();
            } else {
                let _ = wv.hide();
            }
        }
    }
    let _ = win.emit("nero://state", st.snapshot());
}

fn ensure_tab_webview(app: &AppHandle, st: &BrowserState, tab: &DesktopTab) -> Result<(), String> {
    if app.get_webview(&tab.label).is_some() {
        return Ok(());
    }
    let Some(win) = app.get_window("main") else {
        return Err("main window missing".into());
    };
    let wurl = if tab.url == NEWTAB_MARKER || tab.url.is_empty() {
        WebviewUrl::App("newtab.html".into())
    } else if let Ok(parsed) = Url::parse(&tab.url) {
        WebviewUrl::External(parsed)
    } else {
        WebviewUrl::App("newtab.html".into())
    };
    let shield_ref = Arc::clone(&st.shield);
    let shield_cosmetic = st.shield.is_enabled();
    let (cx, cy, cw, ch) = content_bounds(app, st);
    let mut builder = WebviewBuilder::new(&tab.label, wurl).on_navigation(move |nav_url| {
        if matches!(nav_url.scheme(), "http" | "https") && shield_ref.should_block(nav_url.as_str()) {
            return false;
        }
        true
    });
    if shield_cosmetic && tab.url != NEWTAB_MARKER {
        builder = builder.initialization_script(COSMETIC_SHIELD_JS);
    }
    win.add_child(
        builder,
        LogicalPosition::new(cx, cy),
        LogicalSize::new(cw, ch),
    )
    .map_err(|e| e.to_string())?;
    Ok(())
}

fn normalize_url(input: &str, search_engine: &str) -> String {
    let trimmed = input.trim();
    if trimmed.is_empty() || trimmed == NEWTAB_MARKER {
        return NEWTAB_MARKER.into();
    }
    if trimmed.starts_with("http://") || trimmed.starts_with("https://") {
        return trimmed.to_string();
    }
    if !trimmed.contains(' ') && trimmed.contains('.') {
        return format!("https://{trimmed}");
    }
    let encoded: String = url::form_urlencoded::byte_serialize(trimmed.as_bytes()).collect();
    format!("{search_engine}{encoded}")
}

#[tauri::command]
fn get_state(st: State<'_, BrowserState>) -> UiSnapshot {
    st.snapshot()
}

#[tauri::command]
fn new_tab(
    app: AppHandle,
    st: State<'_, BrowserState>,
    url: Option<String>,
    workspace: Option<String>,
    private: Option<bool>,
) -> Result<UiSnapshot, String> {
    let search = st.persisted.lock().settings.search_engine.clone();
    let final_url = url
        .as_deref()
        .map(|u| normalize_url(u, &search))
        .unwrap_or_else(|| NEWTAB_MARKER.into());
    let id = Uuid::new_v4().simple().to_string()[..8].to_string();
    let ws = workspace.unwrap_or_else(|| st.active_workspace.lock().clone());
    let title = if final_url == NEWTAB_MARKER {
        "New Tab & Game Hub".into()
    } else {
        final_url.clone()
    };
    let tab = DesktopTab {
        id: id.clone(),
        label: format!("tab-{id}"),
        is_game: detect_game_site(&final_url).is_game,
        url: final_url,
        title,
        workspace: ws.clone(),
        hibernated: false,
        private: private.unwrap_or(false),
        pinned: false,
    };
    st.tabs.lock().push(tab.clone());
    *st.active_tab_id.lock() = id;
    *st.active_workspace.lock() = ws;
    ensure_tab_webview(&app, &st, &tab)?;
    sync_chrome_and_tabs(&app, &st);
    Ok(st.snapshot())
}

#[tauri::command]
fn switch_tab(app: AppHandle, st: State<'_, BrowserState>, tab_id: String) -> Result<UiSnapshot, String> {
    let maybe_tab = {
        let mut tabs = st.tabs.lock();
        tabs.iter_mut().find(|t| t.id == tab_id).map(|t| {
            t.hibernated = false;
            t.clone()
        })
    };
    if let Some(tab) = maybe_tab {
        *st.active_tab_id.lock() = tab.id.clone();
        *st.active_workspace.lock() = tab.workspace.clone();
        ensure_tab_webview(&app, &st, &tab)?;
        sync_chrome_and_tabs(&app, &st);
    }
    Ok(st.snapshot())
}

#[tauri::command]
fn close_tab(app: AppHandle, st: State<'_, BrowserState>, tab_id: String) -> Result<UiSnapshot, String> {
    let removed = {
        let mut tabs = st.tabs.lock();
        if let Some(pos) = tabs.iter().position(|t| t.id == tab_id) {
            if tabs[pos].pinned {
                return Ok(st.snapshot());
            }
            Some(tabs.remove(pos))
        } else {
            None
        }
    };
    if let Some(tab) = removed {
        if let Some(wv) = app.get_webview(&tab.label) {
            let _ = wv.close();
        }
        if !tab.private {
            let mut rc = st.recently_closed.lock();
            rc.push(tab);
            if rc.len() > 20 {
                rc.remove(0);
            }
        }
    }
    let mut split_guard = st.split_tab_id.lock();
    if split_guard.as_deref() == Some(tab_id.as_str()) {
        *split_guard = None;
    }
    drop(split_guard);
    let need_fresh = st.tabs.lock().is_empty();
    if need_fresh {
        return new_tab(app, st, None, None, Some(false));
    }
    let cur = st.active_tab_id.lock().clone();
    if cur == tab_id {
        let fallback = st.tabs.lock().last().cloned().unwrap();
        *st.active_tab_id.lock() = fallback.id.clone();
        ensure_tab_webview(&app, &st, &fallback)?;
    }
    sync_chrome_and_tabs(&app, &st);
    Ok(st.snapshot())
}

#[tauri::command]
fn navigate_active(app: AppHandle, st: State<'_, BrowserState>, input: String) -> Result<UiSnapshot, String> {
    let search = st.persisted.lock().settings.search_engine.clone();
    let final_url = normalize_url(&input, &search);
    let active_id = st.active_tab_id.lock().clone();
    let tab = {
        let mut tabs = st.tabs.lock();
        tabs.iter_mut().find(|t| t.id == active_id).map(|t| {
            t.url = final_url.clone();
            t.hibernated = false;
            t.is_game = detect_game_site(&final_url).is_game;
            t.title = if final_url == NEWTAB_MARKER {
                "New Tab & Game Hub".into()
            } else {
                Url::parse(&final_url)
                    .ok()
                    .and_then(|u| u.host_str().map(|h| h.to_string()))
                    .unwrap_or_else(|| final_url.clone())
            };
            t.clone()
        })
    };
    if let Some(tab) = tab {
        if let Some(wv) = app.get_webview(&tab.label) {
            let _ = wv.close();
        }
        ensure_tab_webview(&app, &st, &tab)?;
        if !tab.private && final_url != NEWTAB_MARKER {
            let mut p = st.persisted.lock();
            p.history.retain(|h| h.url != final_url);
            p.history.insert(
                0,
                HistoryEntry {
                    title: tab.title.clone(),
                    url: final_url,
                    visited_at: chrono::Utc::now().timestamp(),
                },
            );
            p.history.truncate(300);
            drop(p);
            st.save();
        }
    }
    sync_chrome_and_tabs(&app, &st);
    Ok(st.snapshot())
}

fn tab_eval_inner(app: &AppHandle, st: &BrowserState, script: &str) -> Result<(), String> {
    let active_id = st.active_tab_id.lock().clone();
    let label = st
        .tabs
        .lock()
        .iter()
        .find(|t| t.id == active_id)
        .map(|t| t.label.clone());
    if let Some(lbl) = label {
        if let Some(wv) = app.get_webview(&lbl) {
            wv.eval(script).map_err(|e| e.to_string())?;
        }
    }
    Ok(())
}

fn hibernate_idle_inner(app: &AppHandle, st: &BrowserState) {
    let active_id = st.active_tab_id.lock().clone();
    let to_sleep: Vec<String> = {
        let mut tabs = st.tabs.lock();
        let mut labels = Vec::new();
        for t in tabs.iter_mut() {
            if t.id != active_id && !t.hibernated {
                t.hibernated = true;
                labels.push(t.label.clone());
            }
        }
        labels
    };
    for lbl in to_sleep {
        if let Some(wv) = app.get_webview(&lbl) {
            let _ = wv.close();
        }
    }
}

#[tauri::command]
fn tab_eval(app: AppHandle, st: State<'_, BrowserState>, script: String) -> Result<(), String> {
    tab_eval_inner(&app, &st, &script)
}

#[tauri::command]
fn hibernate_idle(app: AppHandle, st: State<'_, BrowserState>) -> Result<UiSnapshot, String> {
    hibernate_idle_inner(&app, &st);
    sync_chrome_and_tabs(&app, &st);
    Ok(st.snapshot())
}

#[tauri::command]
fn toggle_game_mode(app: AppHandle, st: State<'_, BrowserState>, enabled: bool) -> Result<UiSnapshot, String> {
    *st.game_mode.lock() = enabled;
    if let Some(win) = app.get_window("main") {
        let _ = win.set_fullscreen(enabled);
    }
    if enabled {
        *st.split_tab_id.lock() = None;
        hibernate_idle_inner(&app, &st);
        let show_hud = st.persisted.lock().settings.game_mode_hud;
        let _ = tab_eval_inner(&app, &st, &game_boost_script(show_hud));
    }
    sync_chrome_and_tabs(&app, &st);
    Ok(st.snapshot())
}

#[tauri::command]
fn toggle_reader(app: AppHandle, st: State<'_, BrowserState>) -> Result<(), String> {
    tab_eval_inner(&app, &st, READER_MODE_JS)
}

#[tauri::command]
fn set_overlay_open(app: AppHandle, st: State<'_, BrowserState>, open: bool) -> UiSnapshot {
    *st.overlay_open.lock() = open;
    sync_chrome_and_tabs(&app, &st);
    st.snapshot()
}

#[tauri::command]
fn set_workspace(app: AppHandle, st: State<'_, BrowserState>, workspace: String) -> UiSnapshot {
    *st.active_workspace.lock() = workspace;
    sync_chrome_and_tabs(&app, &st);
    st.snapshot()
}

#[tauri::command]
fn add_bookmark_active(st: State<'_, BrowserState>) -> UiSnapshot {
    let active_id = st.active_tab_id.lock().clone();
    let maybe = st
        .tabs
        .lock()
        .iter()
        .find(|t| t.id == active_id)
        .cloned();
    if let Some(t) = maybe {
        if t.url != NEWTAB_MARKER {
            let mut p = st.persisted.lock();
            p.bookmarks.retain(|b| b.url != t.url);
            p.bookmarks.insert(
                0,
                Bookmark {
                    id: format!("bm-{}", &Uuid::new_v4().simple().to_string()[..6]),
                    title: t.title,
                    url: t.url,
                    workspace: t.workspace,
                    created_at: chrono::Utc::now().timestamp(),
                },
            );
            drop(p);
            st.save();
        }
    }
    st.snapshot()
}

#[tauri::command]
fn reopen_closed_tab(app: AppHandle, st: State<'_, BrowserState>) -> Result<UiSnapshot, String> {
    let restored = st.recently_closed.lock().pop();
    if let Some(mut tab) = restored {
        let fresh_id = Uuid::new_v4().simple().to_string()[..8].to_string();
        tab.id = fresh_id.clone();
        tab.label = format!("tab-{fresh_id}");
        tab.hibernated = false;
        st.tabs.lock().push(tab.clone());
        *st.active_tab_id.lock() = tab.id.clone();
        *st.active_workspace.lock() = tab.workspace.clone();
        ensure_tab_webview(&app, &st, &tab)?;
        sync_chrome_and_tabs(&app, &st);
    }
    Ok(st.snapshot())
}

#[tauri::command]
fn toggle_split_view(app: AppHandle, st: State<'_, BrowserState>) -> Result<UiSnapshot, String> {
    let cur_split = st.split_tab_id.lock().clone();
    if cur_split.is_some() {
        *st.split_tab_id.lock() = None;
    } else {
        let active_id = st.active_tab_id.lock().clone();
        let candidate = st
            .tabs
            .lock()
            .iter()
            .find(|t| t.id != active_id)
            .cloned();
        let second = if let Some(mut c) = candidate {
            c.hibernated = false;
            if let Some(t) = st.tabs.lock().iter_mut().find(|x| x.id == c.id) {
                t.hibernated = false;
            }
            c
        } else {
            let id = Uuid::new_v4().simple().to_string()[..8].to_string();
            let nt = DesktopTab {
                id: id.clone(),
                label: format!("tab-{id}"),
                url: NEWTAB_MARKER.into(),
                title: "Split Panel".into(),
                workspace: st.active_workspace.lock().clone(),
                hibernated: false,
                is_game: false,
                private: false,
                pinned: false,
            };
            st.tabs.lock().push(nt.clone());
            nt
        };
        ensure_tab_webview(&app, &st, &second)?;
        *st.split_tab_id.lock() = Some(second.id);
    }
    sync_chrome_and_tabs(&app, &st);
    Ok(st.snapshot())
}

#[tauri::command]
fn swap_split_view(app: AppHandle, st: State<'_, BrowserState>) -> UiSnapshot {
    let maybe_split = st.split_tab_id.lock().clone();
    if let Some(sid) = maybe_split {
        let prev_active = st.active_tab_id.lock().clone();
        *st.active_tab_id.lock() = sid;
        *st.split_tab_id.lock() = Some(prev_active);
        sync_chrome_and_tabs(&app, &st);
    }
    st.snapshot()
}

#[tauri::command]
fn toggle_pin_tab(app: AppHandle, st: State<'_, BrowserState>, tab_id: String) -> UiSnapshot {
    if let Some(t) = st.tabs.lock().iter_mut().find(|t| t.id == tab_id) {
        t.pinned = !t.pinned;
    }
    sync_chrome_and_tabs(&app, &st);
    st.snapshot()
}

#[tauri::command]
fn set_zoom(app: AppHandle, st: State<'_, BrowserState>, delta: i32, reset: bool) -> Result<UiSnapshot, String> {
    let next = {
        let mut z = st.zoom_pct.lock();
        if reset {
            *z = 100;
        } else {
            let v = (*z as i32 + delta).clamp(50, 200);
            *z = v as u32;
        }
        *z
    };
    let js = format!("document.documentElement.style.zoom = '{}%';", next);
    let _ = tab_eval_inner(&app, &st, &js);
    sync_chrome_and_tabs(&app, &st);
    Ok(st.snapshot())
}

#[tauri::command]
fn delete_bookmark(st: State<'_, BrowserState>, url: String) -> UiSnapshot {
    st.persisted.lock().bookmarks.retain(|b| b.url != url);
    st.save();
    st.snapshot()
}

#[tauri::command]
fn export_bookmarks(st: State<'_, BrowserState>) -> String {
    export_bookmarks_json(&st.persisted.lock().bookmarks)
}

#[tauri::command]
fn import_bookmarks(st: State<'_, BrowserState>, raw: String) -> Result<UiSnapshot, String> {
    let mut p = st.persisted.lock();
    let _ = import_bookmarks_json(&raw, &mut p.bookmarks)?;
    drop(p);
    st.save();
    Ok(st.snapshot())
}

#[tauri::command]
fn clear_history(st: State<'_, BrowserState>) -> UiSnapshot {
    st.persisted.lock().history.clear();
    st.save();
    st.snapshot()
}

#[tauri::command]
fn update_settings(app: AppHandle, st: State<'_, BrowserState>, settings: BrowserSettings) -> UiSnapshot {
    st.shield.set_enabled(settings.shield_enabled);
    st.persisted.lock().settings = settings;
    st.save();
    sync_chrome_and_tabs(&app, &st);
    st.snapshot()
}

fn main() {
    let data_dir = std::env::var_os("XDG_DATA_HOME")
        .or_else(|| std::env::var_os("APPDATA"))
        .map(PathBuf::from)
        .unwrap_or_else(|| std::env::temp_dir().join("nero-browser-human"));
    let state = BrowserState::new(data_dir);

    tauri::Builder::default()
        .manage(state)
        .setup(|app| {
            let win = WindowBuilder::new(app, "main")
                .title("Nero Browser — Human & Gaming Edition")
                .inner_size(1320.0, 840.0)
                .min_inner_size(760.0, 500.0)
                .build()?;

            let chrome = WebviewBuilder::new("chrome", WebviewUrl::App("index.html".into()));
            win.add_child(
                chrome,
                LogicalPosition::new(0.0, 0.0),
                LogicalSize::new(1320.0, 840.0),
            )?;

            let handle = app.handle().clone();
            let first = handle.state::<BrowserState>().tabs.lock()[0].clone();
            let _ = ensure_tab_webview(&handle, &handle.state::<BrowserState>(), &first);
            sync_chrome_and_tabs(&handle, &handle.state::<BrowserState>());

            let h_resize = app.handle().clone();
            win.on_window_event(move |ev| {
                if matches!(ev, WindowEvent::Resized(_) | WindowEvent::ScaleFactorChanged { .. }) {
                    sync_chrome_and_tabs(&h_resize, &h_resize.state::<BrowserState>());
                }
            });
            Ok(())
        })
        .invoke_handler(tauri::generate_handler![
            get_state,
            new_tab,
            switch_tab,
            close_tab,
            navigate_active,
            tab_eval,
            hibernate_idle,
            toggle_game_mode,
            toggle_reader,
            set_overlay_open,
            set_workspace,
            add_bookmark_active,
            reopen_closed_tab,
            toggle_split_view,
            swap_split_view,
            toggle_pin_tab,
            set_zoom,
            delete_bookmark,
            export_bookmarks,
            import_bookmarks,
            clear_history,
            update_settings,
        ])
        .run(tauri::generate_context!())
        .expect("error while running Nero Browser");
}
