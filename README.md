# Nero Browser — Human & Gaming Edition

**English** | **[فارسی](README.fa.md)**

Ultra-sleek, low-RAM **Desktop (Linux & Windows — Tauri v2 + Rust)** and **Android (Kotlin + Jetpack Compose + Chromium WebView)** browser crafted for real humans and **high-FPS web gaming** — bringing Nero's tab-hibernation & Shield superpowers to everyday browsing.

> Companion bot/agent headless engine: [zarya8096-max/nero-browser](https://github.com/zarya8096-max/nero-browser) (`v1.0.0`).

## Key Features

### Sleek UI/UX (Obsidian Aurora + Pearl Light + Persian RTL)
- **Android**: Floating translucent bottom omnibox, pill tab switcher grid with workspace filters (`Main` / `Gaming` / `Work`), private tabs, force-dark web pages, desktop UA toggle, one-tap Reader Mode (auto-RTL for Persian/Arabic), native `DownloadManager`, and full Persian RTL + English UI.
- **Desktop (Tauri v2 multi-webview)**: Arc/Zen-inspired collapsible vertical sidebar (or horizontal bar toggle), `Ctrl+K` Command Palette, `Ctrl+T`/`Ctrl+L`, Workspaces, Bookmarks, History, Private Tabs, and real OS child WebViews (WebKitGTK on Linux, Chromium WebView2 on Windows).

### Dedicated Web Gaming Mode
- **Auto-detects popular web/cloud games** (`krunker.io`, `slowroads.io`, `hexgl.bkcore.com`, `play2048.co`, `lichess.org`, `poki.com`, `crazygames.com`, `xbox.com/play`, `geforcenow.com`, etc.).
- **One-tap Game Mode**:
  - **Hibernates ALL background tabs** immediately (destroying hidden WebView renderers to free CPU/GPU/RAM for the active game — never pausing the active game!).
  - **Android**: Requests highest display refresh rate (90/120/144 Hz), enables immersive sticky fullscreen, `FLAG_KEEP_SCREEN_ON`, hardware layer rendering, `RENDERER_PRIORITY_IMPORTANT`, and autoplay audio.
  - **Desktop**: True OS fullscreen + collapses chrome to a minimal exit pill.
  - **Live FPS / Frame-Time / RAM / Gamepad HUD** injected cleanly with `overscroll-behavior: none` and `touch-action: none` on game canvases.
- **Built-in New Tab & Game Hub** featuring instant search, curated arcade games, GPU/WebGL2 detector, **Live Gamepad Visualizer** (sticks + buttons), **1% Low FPS & Frame Time**, and an offline **120 FPS "Nero Drift" Canvas benchmark mini-game**.
- **Power-User UX (`v1.1.0`–`v1.2.0`)**:
  - **Shared Game & New Tab Hub**: Editable Quick Access shortcuts (`localStorage`), **Reaction / Input-Latency Tester**, 6 curated web games, **Live Gamepad Visualizer**, **1% Low FPS** (`document.hidden`-safe), and **Nero Drift** benchmark.
  - **Desktop**: **Split View** (`Ctrl+\`) + **Swap Panes**, **Pinned Tabs**, **Page Zoom (`Ctrl+=`/`Ctrl+-`/`Ctrl+0`)**, auto-detected glowing Game Mode pill, **Recently Closed Tab restore** (`Ctrl+Shift+T`), `Ctrl+W`/`Ctrl+F`/`F11`, **History filter**, **Bookmark delete + JSON Export/Import**, and **Cosmetic Ad-Hiding CSS**.
  - **Android**: **JVM Unit Tests in CI**, **Landscape Lock in Game Mode**, **Quick Audio Mute**, **Swipe-Omnibox tab switching**, **Find in Page**, **Share/Copy URL**, **Desktop badge**, **Workspace tab counts**, **Close All Private Tabs**, **Bookmark delete + JSON Export/Import**, **Clear Cache/Cookies/History**, **Crash Recovery** (`onRenderProcessGone`), **Text Zoom (`75%–150%`)**, **Search Engine Picker**, and **History filter**.

### Built-in Nero Shield & Reader Mode
- Shared `shared/shield-rules.txt` blocking 85+ high-signal ad, tracker, telemetry, and crypto-miner domains.
  - **Android**: full subresource interception via native `WebViewClient.shouldInterceptRequest`.
  - **Desktop**: navigation-level blocker in Rust `core::ShieldEngine` (WebKitGTK/WebView2 subresource filter APIs are planned separately).

## Downloads
Grab ready-to-install **Android APK**, **Linux x86_64**, and **Windows x86_64** binaries straight from [GitHub Releases](https://github.com/zarya8096-max/nero-browser-human/releases) (all built automatically on GitHub Actions).
