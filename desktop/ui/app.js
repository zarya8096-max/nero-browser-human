(() => {
  const invoke = window.__TAURI__.core.invoke;
  const listen = window.__TAURI__.event.listen;
  const qs = (id) => document.getElementById(id);
  let state = null;

  function render(st) {
    state = st;
    document.body.dataset.theme = st.settings.theme || "obsidian";
    document.body.dataset.layout = st.settings.tab_layout || "vertical";
    document.body.classList.toggle("game-mode", !!st.game_mode);
    qs("gameBar").classList.toggle("hidden", !st.game_mode);
    const fa = st.settings.language === "fa";
    qs("sbSub").textContent = fa ? "نسخه انسانی و گیمینگ" : "Human & Gaming";
    qs("newTabLabel").textContent = fa ? "تب جدید" : "New Tab";
    qs("sleepLabel").textContent = fa ? "خواباندن تب‌ها" : "Sleep Idle";
    qs("gameLabel").textContent = fa ? "حالت گیمینگ" : "Game Mode";
    qs("shieldBadge").textContent = `🛡️ ${st.shield_blocked}`;
    qs("splitBtn").style.borderColor = st.split_tab_id ? "var(--cyan)" : "";
    qs("splitBtn").style.color = st.split_tab_id ? "var(--cyan)" : "";

    const active = st.tabs.find((t) => t.id === st.active_tab_id);
    if (active && document.activeElement !== qs("urlInput")) {
      qs("urlInput").value = active.url === "nero://newtab" ? "" : active.url;
    }
    qs("gameBtn").classList.toggle("hot", !!(active && active.is_game && !st.game_mode));

    const wsEl = qs("workspaces");
    wsEl.innerHTML = "";
    for (const w of st.workspaces) {
      const cnt = st.tabs.filter((t) => t.workspace === w.id).length;
      const b = document.createElement("button");
      b.className = "ws-pill" + (w.id === st.active_workspace ? " active" : "");
      b.textContent = `${w.icon} ${w.name}${cnt ? " (" + cnt + ")" : ""}`;
      b.onclick = () => invoke("set_workspace", { workspace: w.id });
      wsEl.appendChild(b);
    }

    const listEl = qs("tabList");
    listEl.innerHTML = "";
    const filtered = st.tabs.filter((t) => t.workspace === st.active_workspace);
    for (const t of filtered) {
      const row = document.createElement("div");
      row.className = "tab-item" + (t.id === st.active_tab_id ? " active" : "");
      row.onclick = () => invoke("switch_tab", { tabId: t.id });
      const ico = document.createElement("span");
      ico.textContent = t.pinned ? "📌" : t.hibernated ? "💤" : t.private ? "🕶️" : t.is_game ? "🎮" : "🌐";
      const ttl = document.createElement("span");
      ttl.className = "tab-title";
      ttl.textContent = t.title || t.url;
      const pin = document.createElement("button");
      pin.className = "tab-pin" + (t.pinned ? " on" : "");
      pin.title = t.pinned ? "Unpin tab" : "Pin tab";
      pin.textContent = "📌";
      pin.onclick = (e) => { e.stopPropagation(); invoke("toggle_pin_tab", { tabId: t.id }); };
      const cls = document.createElement("button");
      cls.className = "tab-close";
      cls.textContent = t.pinned ? "" : "✕";
      cls.style.display = t.pinned ? "none" : "";
      cls.onclick = (e) => { e.stopPropagation(); invoke("close_tab", { tabId: t.id }); };
      row.append(ico, ttl, pin, cls);
      listEl.appendChild(row);
    }
  }

  async function openModal(title, renderFn) {
    await invoke("set_overlay_open", { open: true });
    qs("modalTitle").textContent = title;
    const body = qs("modalBody");
    body.innerHTML = "";
    renderFn(body);
    qs("modalBackdrop").classList.remove("hidden");
  }
  async function closeModal() {
    qs("modalBackdrop").classList.add("hidden");
    await invoke("set_overlay_open", { open: false });
  }
  qs("modalClose").onclick = closeModal;
  qs("modalBackdrop").onclick = (e) => { if (e.target === qs("modalBackdrop")) closeModal(); };

  function openPalette() {
    openModal("Command Palette (Ctrl+K)", (body) => {
      const inp = document.createElement("input");
      inp.className = "cmd-input";
      inp.placeholder = "Type a command, URL, or search query...";
      body.appendChild(inp);
      const list = document.createElement("div");
      body.appendChild(list);
      const cmds = [
        { label: "🎮 Toggle Game Mode (freeze background tabs + fullscreen)", run: () => invoke("toggle_game_mode", { enabled: !state.game_mode }) },
        { label: "◫ Toggle Split View (Ctrl+\\)", run: () => invoke("toggle_split_view") },
        { label: "⇄ Swap Split Panes", run: () => invoke("swap_split_view") },
        { label: "📌 Pin / Unpin Active Tab", run: () => state && invoke("toggle_pin_tab", { tabId: state.active_tab_id }) },
        { label: "🔎 Zoom In (Ctrl+=)", run: () => invoke("set_zoom", { delta: 10, reset: false }) },
        { label: "🔍 Zoom Out (Ctrl+-)", run: () => invoke("set_zoom", { delta: -10, reset: false }) },
        { label: "↺ Reset Zoom (Ctrl+0)", run: () => invoke("set_zoom", { delta: 0, reset: true }) },
        { label: "↩ Reopen Closed Tab (Ctrl+Shift+T)", run: () => invoke("reopen_closed_tab") },
        { label: "💤 Hibernate All Background Tabs", run: () => invoke("hibernate_idle") },
        { label: "📖 Toggle Reader Mode", run: () => invoke("toggle_reader") },
        { label: "⭐ Bookmark Active Page", run: () => invoke("add_bookmark_active") },
        { label: "🔍 Find in Page (Ctrl+F)", run: () => invoke("tab_eval", { script: "const q=prompt('Find in page:'); if(q) window.find(q);" }) },
        { label: "🧭 New Tab & Game Hub", run: () => invoke("new_tab", {}) },
        { label: "🕶️ New Private Tab", run: () => invoke("new_tab", { private: true }) },
        { label: "⚙️ Open Settings", run: () => { closeModal(); openSettings(); } },
        { label: "🕘 View History", run: () => { closeModal(); openHistory(); } },
      ];
      function draw(q) {
        list.innerHTML = "";
        const lq = q.toLowerCase();
        for (const c of cmds.filter((x) => x.label.toLowerCase().includes(lq))) {
          const el = document.createElement("div");
          el.className = "row-item";
          el.textContent = c.label;
          el.onclick = () => { closeModal(); c.run(); };
          list.appendChild(el);
        }
        if (q.trim()) {
          const go = document.createElement("div");
          go.className = "row-item";
          go.textContent = `🔎 Open / Search: ${q}`;
          go.onclick = () => { closeModal(); invoke("navigate_active", { input: q }); };
          list.appendChild(go);
        }
      }
      inp.oninput = () => draw(inp.value);
      inp.onkeydown = (e) => {
        if (e.key === "Enter" && inp.value.trim()) { closeModal(); invoke("navigate_active", { input: inp.value }); }
        if (e.key === "Escape") closeModal();
      };
      draw("");
      setTimeout(() => inp.focus(), 20);
    });
  }

  function openSettings() {
    if (!state) return;
    openModal("Settings & Privacy", (body) => {
      const s = Object.assign({}, state.settings);
      const addToggle = (label, key) => {
        const row = document.createElement("div");
        row.className = "row-item";
        row.innerHTML = `<span>${label}</span><strong>${s[key] ? "ON" : "OFF"}</strong>`;
        row.onclick = async () => {
          s[key] = !s[key];
          await invoke("update_settings", { settings: s });
          closeModal();
        };
        body.appendChild(row);
      };
      const addCycle = (label, key, a, b) => {
        const row = document.createElement("div");
        row.className = "row-item";
        row.innerHTML = `<span>${label}</span><strong>${s[key]}</strong>`;
        row.onclick = async () => {
          s[key] = s[key] === a ? b : a;
          await invoke("update_settings", { settings: s });
          closeModal();
        };
        body.appendChild(row);
      };
      addCycle("Theme", "theme", "obsidian", "pearl");
      addCycle("Language", "language", "en", "fa");
      addCycle("Tab Layout", "tab_layout", "vertical", "horizontal");
      addToggle(`Nero Shield (${state.shield_rules} rules)`, "shield_enabled");
      addToggle("Live FPS HUD in Game Mode", "game_mode_hud");

      const bmHead = document.createElement("h4");
      bmHead.textContent = `Bookmarks (${state.bookmarks.length}) — Zoom ${state.zoom_pct}%`;
      body.appendChild(bmHead);
      for (const b of state.bookmarks.slice(0, 12)) {
        const r = document.createElement("div");
        r.className = "row-item";
        const span = document.createElement("span");
        span.textContent = `⭐ ${b.title}`;
        span.style.flex = "1";
        span.onclick = () => { closeModal(); invoke("navigate_active", { input: b.url }); };
        const del = document.createElement("button");
        del.className = "tab-close";
        del.textContent = "✕";
        del.onclick = async (e) => { e.stopPropagation(); await invoke("delete_bookmark", { url: b.url }); closeModal(); };
        r.append(span, del);
        body.appendChild(r);
      }
      const expBtn = document.createElement("div");
      expBtn.className = "row-item";
      expBtn.innerHTML = "<span>Export Bookmarks JSON (Copy)</span><strong>📋</strong>";
      expBtn.onclick = async () => {
        const json = await invoke("export_bookmarks");
        try { await navigator.clipboard.writeText(json); } catch {}
        expBtn.querySelector("span").textContent = "Copied Bookmarks JSON!";
      };
      body.appendChild(expBtn);
      const impBox = document.createElement("textarea");
      impBox.className = "textarea-box";
      impBox.placeholder = "Paste Bookmarks JSON here to import...";
      body.appendChild(impBox);
      const impBtn = document.createElement("div");
      impBtn.className = "row-item";
      impBtn.innerHTML = "<span>Import Bookmarks JSON</span><strong>📥</strong>";
      impBtn.onclick = async () => {
        if (!impBox.value.trim()) return;
        try { await invoke("import_bookmarks", { raw: impBox.value }); closeModal(); }
        catch (err) { impBtn.querySelector("span").textContent = "Invalid JSON: " + err; }
      };
      body.appendChild(impBtn);
    });
  }

  function openHistory() {
    if (!state) return;
    openModal("History", (body) => {
      const filt = document.createElement("input");
      filt.className = "cmd-input";
      filt.placeholder = "Filter history...";
      body.appendChild(filt);
      const clr = document.createElement("div");
      clr.className = "row-item";
      clr.innerHTML = "<span>Clear All History</span><strong>🗑️</strong>";
      clr.onclick = async () => { await invoke("clear_history"); closeModal(); };
      body.appendChild(clr);
      const list = document.createElement("div");
      body.appendChild(list);
      const draw = (q) => {
        list.innerHTML = "";
        const lq = q.toLowerCase();
        for (const h of state.history.filter(x => !lq || (x.title + " " + x.url).toLowerCase().includes(lq)).slice(0, 50)) {
          const r = document.createElement("div");
          r.className = "row-item";
          r.textContent = `${h.title} — ${h.url}`;
          r.onclick = () => { closeModal(); invoke("navigate_active", { input: h.url }); };
          list.appendChild(r);
        }
      };
      filt.oninput = () => draw(filt.value);
      draw("");
    });
  }

  qs("newTabBtn").onclick = () => invoke("new_tab", {});
  qs("privateBtn").onclick = () => invoke("new_tab", { private: true });
  qs("hibernateBtn").onclick = () => invoke("hibernate_idle");
  qs("settingsBtn").onclick = openSettings;
  qs("cmdBtn").onclick = openPalette;
  qs("splitBtn").onclick = () => invoke("toggle_split_view");
  qs("readerBtn").onclick = () => invoke("toggle_reader");
  qs("bookmarkBtn").onclick = () => invoke("add_bookmark_active");
  qs("gameBtn").onclick = () => invoke("toggle_game_mode", { enabled: true });
  qs("exitGameBtn").onclick = () => invoke("toggle_game_mode", { enabled: false });
  qs("backBtn").onclick = () => invoke("tab_eval", { script: "history.back()" });
  qs("fwdBtn").onclick = () => invoke("tab_eval", { script: "history.forward()" });
  qs("reloadBtn").onclick = () => invoke("tab_eval", { script: "location.reload()" });
  qs("omnibox").onsubmit = (e) => {
    e.preventDefault();
    invoke("navigate_active", { input: qs("urlInput").value });
    qs("urlInput").blur();
  };

  window.addEventListener("keydown", (e) => {
    const mod = e.ctrlKey || e.metaKey;
    if (mod && e.key.toLowerCase() === "k") { e.preventDefault(); openPalette(); }
    if (mod && e.key.toLowerCase() === "t" && !e.shiftKey) { e.preventDefault(); invoke("new_tab", {}); }
    if (mod && e.key.toLowerCase() === "t" && e.shiftKey) { e.preventDefault(); invoke("reopen_closed_tab"); }
    if (mod && e.key.toLowerCase() === "w" && state) { e.preventDefault(); invoke("close_tab", { tabId: state.active_tab_id }); }
    if (mod && e.key === "\\") { e.preventDefault(); invoke("toggle_split_view"); }
    if (mod && e.key.toLowerCase() === "f") { e.preventDefault(); invoke("tab_eval", { script: "const q=prompt('Find in page:'); if(q) window.find(q);" }); }
    if (mod && e.key.toLowerCase() === "l") { e.preventDefault(); qs("urlInput").focus(); qs("urlInput").select(); }
    if (mod && (e.key === "=" || e.key === "+")) { e.preventDefault(); invoke("set_zoom", { delta: 10, reset: false }); }
    if (mod && e.key === "-") { e.preventDefault(); invoke("set_zoom", { delta: -10, reset: false }); }
    if (mod && e.key === "0") { e.preventDefault(); invoke("set_zoom", { delta: 0, reset: true }); }
    if (e.key === "F11" && state) { e.preventDefault(); invoke("toggle_game_mode", { enabled: !state.game_mode }); }
    if (e.key === "Escape" && state && state.game_mode) invoke("toggle_game_mode", { enabled: false });
  });

  listen("nero://state", (ev) => render(ev.payload));
  invoke("get_state").then(render);
})();
