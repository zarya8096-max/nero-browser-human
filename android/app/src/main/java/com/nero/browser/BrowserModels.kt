package com.nero.browser

import java.util.UUID

const val NEWTAB_URL = "file:///android_asset/newtab.html"

enum class BrowserWorkspace(val id: String, val labelEn: String, val labelFa: String, val emoji: String) {
    MAIN("default", "Main", "اصلی", "🧭"),
    GAMING("gaming", "Gaming", "گیمینگ", "🎮"),
    WORK("work", "Work", "کار", "⚡");

    companion object {
        fun fromId(id: String): BrowserWorkspace = entries.firstOrNull { it.id == id } ?: MAIN
    }
}

data class TabState(
    val id: String = UUID.randomUUID().toString(),
    val url: String = NEWTAB_URL,
    val title: String = "New Tab",
    val workspace: BrowserWorkspace = BrowserWorkspace.MAIN,
    val isPrivate: Boolean = false,
    val isHibernated: Boolean = false,
    val isDesktopMode: Boolean = false,
    val blockedCount: Int = 0,
    val progress: Int = 100,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isGameSite: Boolean = false,
    val lastActiveAt: Long = System.currentTimeMillis()
)

data class BookmarkItem(
    val title: String,
    val url: String,
    val workspaceId: String = "default",
    val createdAt: Long = System.currentTimeMillis()
)

data class HistoryItem(
    val title: String,
    val url: String,
    val visitedAt: Long = System.currentTimeMillis()
)

data class BrowserSettings(
    val darkTheme: Boolean = true,
    val persianUi: Boolean = false,
    val shieldEnabled: Boolean = true,
    val forceDarkPages: Boolean = false,
    val gameHudEnabled: Boolean = true,
    val landscapeInGame: Boolean = true,
    val textZoom: Int = 100,
    val searchEngine: String = "https://duckduckgo.com/?q="
)

val GAME_DOMAIN_HINTS = listOf(
    "krunker.io", "slowroads.io", "slither.io", "agar.io", "diep.io",
    "shellshock.io", "ev.io", "venge.io", "1v1.lol", "hexgl.bkcore.com",
    "play2048.co", "lichess.org", "chess.com", "poki.com", "crazygames.com",
    "itch.io", "roblox.com", "xbox.com/play", "geforcenow.com", "smashkarts.io",
    "bloxd.io", "paper-io.com"
)

fun isKnownGameUrl(rawUrl: String): Boolean {
    val lower = rawUrl.lowercase()
    return GAME_DOMAIN_HINTS.any { lower.contains(it) }
}

fun displayHost(url: String): String {
    if (url == NEWTAB_URL || url.startsWith("about:")) return "Nero"
    return try {
        val uri = java.net.URI(url)
        (uri.host ?: url).removePrefix("www.")
    } catch (_: Exception) {
        url
    }
}

fun normalizeInputToUrl(input: String, searchEngine: String): String {
    val trimmed = input.trim()
    if (trimmed.isEmpty()) return NEWTAB_URL
    if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true) || trimmed.startsWith("file://", true)) {
        return trimmed
    }
    if (!trimmed.contains(" ") && trimmed.contains(".")) {
        return "https://$trimmed"
    }
    return searchEngine + java.net.URLEncoder.encode(trimmed, "UTF-8")
}

fun buildGameBoostJs(showHud: Boolean): String = """
(() => {
  if (window.__neroGameBoosted) return;
  window.__neroGameBoosted = true;
  const st = document.createElement('style');
  st.textContent = `
    html, body { overscroll-behavior: none !important; }
    canvas { touch-action: none; user-select: none; -webkit-user-select: none; }
    #__nero_fps_hud {
      position: fixed; top: 10px; right: 10px; z-index: 2147483647;
      font: 700 11px/1 ui-monospace, monospace;
      color: #22d3ee; background: rgba(7,11,20,0.82);
      border: 1px solid rgba(34,211,238,0.4); border-radius: 999px;
      padding: 6px 10px; pointer-events: none;
    }
  `;
  (document.head || document.documentElement).appendChild(st);
  if (!${if (showHud) "true" else "false"}) return;
  const hud = document.createElement('div');
  hud.id = '__nero_fps_hud';
  hud.textContent = 'GAME • -- FPS';
  (document.body || document.documentElement).appendChild(hud);
  let last = performance.now(), frames = 0, acc = 0, samples = [];
  function tick(now) {
    const dt = now - last; last = now; acc += dt; frames++;
    if (dt > 0 && dt < 200) samples.push(dt);
    if (samples.length > 90) samples.shift();
    if (acc >= 350) {
      const fps = Math.round((frames * 1000) / acc);
      const ms = (acc / frames).toFixed(1);
      let low1 = fps;
      if (samples.length >= 10) {
        const sorted = samples.slice().sort((a, b) => b - a);
        low1 = Math.round(1000 / sorted[0]);
      }
      const pad = navigator.getGamepads && navigator.getGamepads()[0] ? ' • 🎮' : '';
      hud.textContent = 'GAME • ' + fps + ' FPS | 1%Low ' + low1 + ' | ' + ms + 'ms' + pad;
      frames = 0; acc = 0;
    }
    requestAnimationFrame(tick);
  }
  requestAnimationFrame(tick);
})();
""".trimIndent()

const val COSMETIC_SHIELD_JS = """
(() => {
  if (window.__neroCosmetic) return;
  window.__neroCosmetic = true;
  const st = document.createElement('style');
  st.textContent = `
    ins.adsbygoogle, [id^="google_ads_"], [id^="div-gpt-ad"], .ad-container,
    .ad-banner, .ad-slot, [data-ad-slot], .taboola-widget,
    #onetrust-consent-sdk, .fc-consent-root, .qc-cmp2-container {
      display: none !important; visibility: hidden !important; height: 0 !important;
    }
  `;
  (document.head || document.documentElement).appendChild(st);
})();
"""

const val READER_MODE_JS = """
(() => {
  if (window.__neroReaderActive) { location.reload(); return; }
  window.__neroReaderActive = true;
  const pick = document.querySelector('article, main, [role="main"]') || document.body;
  const title = (pick.querySelector('h1') && pick.querySelector('h1').innerText) || document.title || '';
  const blocks = Array.from(pick.querySelectorAll('h2, h3, p, li, blockquote, pre'))
    .map(el => ({ tag: el.tagName.toLowerCase(), text: (el.innerText || '').trim() }))
    .filter(b => b.text.length > 0 && b.text.length < 4000);
  const isRtl = /[\u0600-\u06FF]/.test(title + (blocks[0] ? blocks[0].text : ''));
  const esc = s => s.replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;');
  const html = blocks.map(b => '<' + b.tag + '>' + esc(b.text) + '</' + b.tag + '>').join('\n');
  document.documentElement.innerHTML = '<head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">' +
    '<title>' + esc(title) + '</title><style>' +
    'body{margin:0;padding:24px 16px 96px;background:#0b1020;color:#e5e7eb;font:17px/1.85 system-ui,Georgia,serif;}' +
    'article{max-width:720px;margin:0 auto;direction:' + (isRtl ? 'rtl' : 'ltr') + ';}' +
    'h1{font-size:26px;line-height:1.35;color:#f8fafc;}h2{color:#22d3ee;margin-top:26px;}' +
    'blockquote{border-' + (isRtl ? 'right' : 'left') + ':3px solid #818cf8;padding:6px 14px;color:#cbd5e1;margin:16px 0;}' +
    'pre{background:#111827;padding:12px;border-radius:12px;overflow-x:auto;font-size:13px;}' +
    '.bar{max-width:720px;margin:0 auto 18px;display:flex;justify-content:space-between;align-items:center;font-size:12px;color:#94a3b8;}' +
    'button{background:#1e293b;color:#f8fafc;border:1px solid #334155;border-radius:999px;padding:6px 14px;}' +
    '</style></head><body><div class="bar"><span>Nero Reader Mode</span><button onclick="location.reload()">Exit</button></div>' +
    '<article><h1>' + esc(title) + '</h1>' + html + '</article></body>';
})();
"""
