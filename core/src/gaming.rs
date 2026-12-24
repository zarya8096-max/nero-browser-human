use serde::{Deserialize, Serialize};
use url::Url;

const KNOWN_GAME_DOMAINS: &[&str] = &[
    "krunker.io",
    "slowroads.io",
    "slither.io",
    "agar.io",
    "diep.io",
    "surviv.io",
    "shellshock.io",
    "ev.io",
    "venge.io",
    "1v1.lol",
    "hexgl.bkcore.com",
    "play2048.co",
    "lichess.org",
    "chess.com",
    "poki.com",
    "crazygames.com",
    "itch.io",
    "roblox.com",
    "xbox.com/play",
    "geforcenow.com",
    "cloud.boosteroid.com",
    "retrobowl.me",
    "smashkarts.io",
    "bloxd.io",
    "paper-io.com",
];

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct GameProfile {
    pub is_game: bool,
    pub host: String,
    pub recommended_freeze_bg: bool,
    pub recommended_keep_screen_on: bool,
}

/// Automatically detects well-known browser/cloud-gaming URLs so Game Mode can suggest or auto-boost.
pub fn detect_game_site(raw_url: &str) -> GameProfile {
    let Ok(url) = Url::parse(raw_url) else {
        return GameProfile {
            is_game: false,
            host: String::new(),
            recommended_freeze_bg: false,
            recommended_keep_screen_on: false,
        };
    };
    let host = url.host_str().unwrap_or("").to_ascii_lowercase();
    let full = format!("{host}{}", url.path().to_ascii_lowercase());
    let is_game = KNOWN_GAME_DOMAINS
        .iter()
        .any(|d| full.contains(d) || host == *d || host.ends_with(&format!(".{d}")));
    GameProfile {
        is_game,
        host,
        recommended_freeze_bg: is_game,
        recommended_keep_screen_on: is_game,
    }
}

/// Lightweight injected JS optimizing web game ergonomics and displaying a live FPS / frame-time / Gamepad HUD.
pub fn game_boost_script(show_hud: bool) -> String {
    let hud_flag = if show_hud { "true" } else { "false" };
    format!(
        r#"(() => {{
  if (window.__neroGameBoosted) return;
  window.__neroGameBoosted = true;
  const st = document.createElement('style');
  st.textContent = `
    html, body {{ overscroll-behavior: none !important; }}
    canvas {{ touch-action: none; user-select: none; -webkit-user-select: none; }}
    #__nero_fps_hud {{
      position: fixed; top: 10px; right: 10px; z-index: 2147483647;
      font: 700 11px/1 ui-monospace, SFMono-Regular, Menlo, monospace;
      color: #22d3ee; background: rgba(7, 11, 20, 0.78);
      border: 1px solid rgba(34, 211, 238, 0.35); border-radius: 999px;
      padding: 6px 10px; backdrop-filter: blur(10px);
      pointer-events: none; letter-spacing: 0.03em;
    }}
  `;
  (document.head || document.documentElement).appendChild(st);
  if (!{hud_flag}) return;
  const hud = document.createElement('div');
  hud.id = '__nero_fps_hud';
  hud.textContent = 'GAME • -- FPS';
  (document.body || document.documentElement).appendChild(hud);
  let last = performance.now(), frames = 0, acc = 0, samples = [];
  function tick(now) {{
    const dt = now - last; last = now; acc += dt; frames++;
    if (dt > 0 && dt < 200) samples.push(dt);
    if (samples.length > 90) samples.shift();
    if (acc >= 350) {{
      const fps = Math.round((frames * 1000) / acc);
      const ms = (acc / frames).toFixed(1);
      let low1 = fps;
      if (samples.length >= 10) {{
        const sorted = samples.slice().sort((a, b) => b - a);
        low1 = Math.round(1000 / sorted[0]);
      }}
      const mem = performance.memory ? ` • ${{Math.round(performance.memory.usedJSHeapSize / 1048576)}}MB` : '';
      const pad = navigator.getGamepads && navigator.getGamepads()[0] ? ' • 🎮' : '';
      hud.textContent = `GAME • ${{fps}} FPS | 1%Low ${{low1}} | ${{ms}}ms${{mem}}${{pad}}`;
      frames = 0; acc = 0;
    }}
    requestAnimationFrame(tick);
  }}
  window.addEventListener('keydown', (e) => {{
    const tag = (document.activeElement && document.activeElement.tagName) || '';
    if (tag === 'CANVAS' && ['Space', 'ArrowUp', 'ArrowDown', 'ArrowLeft', 'ArrowRight'].includes(e.code)) {{
      e.preventDefault();
    }}
  }}, {{ passive: false }});
  requestAnimationFrame(tick);
}})();"#
    )
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn detects_known_web_game_domains() {
        assert!(detect_game_site("https://krunker.io/?game=FR").is_game);
        assert!(detect_game_site("https://www.xbox.com/play/games").is_game);
        assert!(!detect_game_site("https://en.wikipedia.org/wiki/Rust").is_game);
        assert!(game_boost_script(true).contains("__nero_fps_hud"));
    }
}
