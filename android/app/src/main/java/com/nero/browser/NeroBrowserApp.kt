package com.nero.browser

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay

private val ObsidianBg = Color(0xFF070B14)
private val ObsidianSurface = Color(0xE60F172A)
private val ObsidianBorder = Color(0x2894A3B8)
private val AuroraCyan = Color(0xFF22D3EE)
private val AuroraViolet = Color(0xFF818CF8)
private val AuroraEmerald = Color(0xFF34D399)
private val PearlBg = Color(0xFFF1F5F9)
private val PearlSurface = Color(0xF0FFFFFF)
private val PearlInk = Color(0xFF0F172A)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NeroBrowserApp(
    onGameModeChanged: (Boolean) -> Unit,
    onSetCustomFullscreenView: (View?, WebChromeClient.CustomViewCallback?) -> Unit,
    fullscreenOverlay: View?
) {
    val context = LocalContext.current
    val store = remember { BrowserStore(context) }
    val shield = remember { ShieldEngine(context) }
    var settings by remember { mutableStateOf(store.loadSettings()) }
    LaunchedEffect(settings.shieldEnabled) { shield.enabled = settings.shieldEnabled }

    var bookmarks by remember { mutableStateOf(store.loadBookmarks()) }
    var history by remember { mutableStateOf(store.loadHistory()) }

    var tabs by remember { mutableStateOf(listOf(TabState())) }
    var activeTabId by remember { mutableStateOf(tabs.first().id) }
    val webViews = remember { mutableStateMapOf<String, WebView>() }

    var gameMode by remember { mutableStateOf(false) }
    var showTabSwitcher by remember { mutableStateOf(false) }
    var showMenuSheet by remember { mutableStateOf(false) }
    var showAddressEditor by remember { mutableStateOf(false) }
    var showHistorySheet by remember { mutableStateOf(false) }
    var showBookmarksSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var selectedWorkspace by remember { mutableStateOf(BrowserWorkspace.MAIN) }
    var omniboxText by remember { mutableStateOf("") }
    var ramLabel by remember { mutableStateOf("") }
    var shieldTotal by remember { mutableLongStateOf(0L) }

    val activeTab = tabs.firstOrNull { it.id == activeTabId } ?: tabs.first()
    val fa = settings.persianUi
    val dark = settings.darkTheme
    val bgColor = if (dark) ObsidianBg else PearlBg
    val surfaceColor = if (dark) ObsidianSurface else PearlSurface
    val inkColor = if (dark) Color(0xFFF8FAFC) else PearlInk
    val mutedColor = if (dark) Color(0xFF94A3B8) else Color(0xFF475569)

    LaunchedEffect(gameMode) {
        onGameModeChanged(gameMode)
        if (gameMode) {
            // Suspend ALL background tabs immediately so 100% CPU/GPU/RAM serves the active game!
            webViews.forEach { (id, wv) ->
                if (id != activeTabId) {
                    wv.onPause()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        wv.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_WAIVED, false)
                    }
                } else {
                    wv.onResume()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        wv.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                    }
                    wv.evaluateJavascript(buildGameBoostJs(settings.gameHudEnabled), null)
                }
            }
            // Also hibernate older background tabs beyond active tab
            tabs = tabs.map { t ->
                if (t.id != activeTabId && !t.isHibernated) {
                    webViews.remove(t.id)?.destroy()
                    t.copy(isHibernated = true)
                } else t
            }
        } else {
            webViews[activeTabId]?.onResume()
        }
    }

    LaunchedEffect(Unit) {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        while (true) {
            am.getMemoryInfo(mi)
            val freeMb = mi.availMem / (1024 * 1024)
            ramLabel = "${freeMb}MB free"
            shieldTotal = shield.blockedTotal()
            delay(1500)
        }
    }

    fun patchTab(id: String, transform: (TabState) -> TabState) {
        tabs = tabs.map { if (it.id == id) transform(it) else it }
    }

    fun getOrCreateWebView(tab: TabState): WebView {
        webViews[tab.id]?.let { return it }
        val created = createOptimizedWebView(
            context = context,
            tab = tab,
            shield = shield,
            forceDark = settings.forceDarkPages,
            gameModeProvider = { gameMode },
            gameHudProvider = { settings.gameHudEnabled },
            onStatePatch = { fn -> patchTab(tab.id, fn) },
            onVisit = { title, url ->
                val updated = listOf(HistoryItem(title, url)) + history.filterNot { it.url == url }
                history = updated.take(250)
                store.saveHistory(history)
            },
            onCustomView = onSetCustomFullscreenView,
            onBlockedHit = {
                patchTab(tab.id) { it.copy(blockedCount = it.blockedCount + 1) }
            }
        )
        webViews[tab.id] = created
        return created
    }

    fun switchToTab(tab: TabState) {
        webViews[activeTabId]?.onPause()
        activeTabId = tab.id
        selectedWorkspace = tab.workspace
        patchTab(tab.id) { it.copy(isHibernated = false, lastActiveAt = System.currentTimeMillis()) }
        webViews[tab.id]?.onResume()
        showTabSwitcher = false
    }

    fun newTab(url: String = NEWTAB_URL, isPrivate: Boolean = false, ws: BrowserWorkspace = selectedWorkspace) {
        webViews[activeTabId]?.onPause()
        val t = TabState(url = url, workspace = ws, isPrivate = isPrivate)
        tabs = tabs + t
        activeTabId = t.id
        showTabSwitcher = false
    }

    fun closeTab(tabId: String) {
        webViews.remove(tabId)?.destroy()
        val remaining = tabs.filterNot { it.id == tabId }
        if (remaining.isEmpty()) {
            val fresh = TabState()
            tabs = listOf(fresh)
            activeTabId = fresh.id
        } else {
            tabs = remaining
            if (activeTabId == tabId) activeTabId = remaining.last().id
        }
    }

    fun hibernateIdleTabs() {
        tabs = tabs.map { t ->
            if (t.id != activeTabId && !t.isHibernated) {
                webViews.remove(t.id)?.destroy()
                t.copy(isHibernated = true)
            } else t
        }
    }

    BackHandler(enabled = true) {
        val wv = webViews[activeTabId]
        when {
            fullscreenOverlay != null -> onSetCustomFullscreenView(null, null)
            showAddressEditor -> showAddressEditor = false
            showTabSwitcher -> showTabSwitcher = false
            showMenuSheet -> showMenuSheet = false
            wv?.canGoBack() == true -> wv.goBack()
            gameMode -> gameMode = false
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides if (fa) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        Box(modifier = Modifier.fillMaxSize().background(bgColor)) {
            if (fullscreenOverlay != null) {
                AndroidView(
                    factory = { fullscreenOverlay },
                    modifier = Modifier.fillMaxSize()
                )
                return@Box
            }

            Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
                // Slim loading progress bar
                if (activeTab.progress in 1..99) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(activeTab.progress / 100f)
                            .height(2.5.dp)
                            .background(Brush.horizontalGradient(listOf(AuroraCyan, AuroraViolet)))
                    )
                }

                // Active WebView Surface
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    val currentWv = remember(activeTab.id, activeTab.isHibernated, activeTab.isDesktopMode) {
                        getOrCreateWebView(activeTab)
                    }
                    key(currentWv) {
                        AndroidView(
                            factory = { wvCtx ->
                                FrameLayout(wvCtx).apply {
                                    (currentWv.parent as? ViewGroup)?.removeView(currentWv)
                                    addView(currentWv)
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    // Auto-detect game site floating boost pill
                    AnimatedVisibility(
                        visible = activeTab.isGameSite && !gameMode,
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(Brush.horizontalGradient(listOf(AuroraViolet, AuroraCyan)))
                                .clickable { gameMode = true }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.SportsEsports, null, tint = Color(0xFF050811), modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (fa) "فعال‌سازی حالت گیمینگ (آزادسازی رم)" else "Boost Game Mode",
                                color = Color(0xFF050811),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Exit Game Mode minimal floating pill
                    if (gameMode) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(10.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color(0xCC070B14))
                                .border(1.dp, AuroraCyan.copy(alpha = 0.4f), RoundedCornerShape(999.dp))
                                .clickable { gameMode = false }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.CloseFullscreen, null, tint = AuroraCyan, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(ramLabel, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // Floating Ergonomic Bottom Omnibox (hidden while Game Mode is active)
                if (!gameMode) {
                    Surface(
                        color = surfaceColor,
                        shape = RoundedCornerShape(22.dp),
                        tonalElevation = 8.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .border(1.dp, ObsidianBorder, RoundedCornerShape(22.dp))
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { webViews[activeTabId]?.goBack() },
                                enabled = activeTab.canGoBack,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = if (activeTab.canGoBack) inkColor else mutedColor.copy(0.4f))
                            }

                            // Domain / Shield Address Pill
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (dark) Color(0xFF1E293B).copy(0.75f) else Color(0xFFE2E8F0))
                                    .clickable {
                                        omniboxText = if (activeTab.url == NEWTAB_URL) "" else activeTab.url
                                        showAddressEditor = true
                                    }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    if (activeTab.isPrivate) Icons.Rounded.VisibilityOff else if (settings.shieldEnabled) Icons.Rounded.Shield else Icons.Rounded.Lock,
                                    null,
                                    tint = if (activeTab.isPrivate) AuroraViolet else if (settings.shieldEnabled) AuroraEmerald else mutedColor,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    displayHost(activeTab.url),
                                    color = inkColor,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (activeTab.blockedCount > 0) {
                                    Text(
                                        "${activeTab.blockedCount}",
                                        color = AuroraEmerald,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Spacer(Modifier.width(4.dp))

                            // One-tap Game Mode toggle
                            IconButton(onClick = { gameMode = !gameMode }, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Rounded.SportsEsports, "Game Mode", tint = AuroraCyan)
                            }

                            // Tab count pill
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .border(1.6.dp, inkColor.copy(alpha = 0.85f), RoundedCornerShape(9.dp))
                                    .clickable { showTabSwitcher = true },
                                contentAlignment = Alignment.Center
                            ) {
                                Text("${tabs.size}", color = inkColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }

                            IconButton(onClick = { showMenuSheet = true }, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Rounded.MoreVert, "Menu", tint = inkColor)
                            }
                        }
                    }
                }
            }

            // Address Bar Modal Editor
            if (showAddressEditor) {
                ModalBottomSheet(onDismissRequest = { showAddressEditor = false }, containerColor = surfaceColor) {
                    Column(Modifier.padding(16.dp).navigationBarsPadding()) {
                        OutlinedTextField(
                            value = omniboxText,
                            onValueChange = { omniboxText = it },
                            singleLine = true,
                            placeholder = { Text(if (fa) "جستجو یا آدرس سایت..." else "Search or enter URL...") },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(onGo = {
                                val next = normalizeInputToUrl(omniboxText, settings.searchEngine)
                                webViews[activeTabId]?.loadUrl(next)
                                showAddressEditor = false
                            }),
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    val next = normalizeInputToUrl(omniboxText, settings.searchEngine)
                                    webViews[activeTabId]?.loadUrl(next)
                                    showAddressEditor = false
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text(if (fa) "برو" else "Go") }
                            OutlinedButton(onClick = {
                                webViews[activeTabId]?.loadUrl(NEWTAB_URL)
                                showAddressEditor = false
                            }) { Text(if (fa) "خانه" else "Home") }
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }

            // Tab Switcher Grid Modal
            if (showTabSwitcher) {
                ModalBottomSheet(onDismissRequest = { showTabSwitcher = false }, containerColor = bgColor) {
                    Column(Modifier.fillMaxWidth().heightIn(max = 560.dp).padding(horizontal = 16.dp)) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(BrowserWorkspace.entries) { ws ->
                                val active = selectedWorkspace == ws
                                FilterChip(
                                    selected = active,
                                    onClick = { selectedWorkspace = ws },
                                    label = { Text("${ws.emoji} ${if (fa) ws.labelFa else ws.labelEn}") }
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { newTab(NEWTAB_URL, false) }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (fa) "تب جدید" else "New Tab")
                            }
                            OutlinedButton(onClick = { newTab(NEWTAB_URL, true) }) {
                                Icon(Icons.Rounded.VisibilityOff, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (fa) "ناشناس" else "Private")
                            }
                            OutlinedButton(onClick = { hibernateIdleTabs() }) {
                                Text("💤")
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            val visibleTabs = tabs.filter { it.workspace == selectedWorkspace }
                            items(visibleTabs, key = { it.id }) { t ->
                                val isCur = t.id == activeTabId
                                Column(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(if (dark) Color(0xFF0F172A) else Color.White)
                                        .border(
                                            if (isCur) 2.dp else 1.dp,
                                            if (isCur) AuroraCyan else ObsidianBorder,
                                            RoundedCornerShape(16.dp)
                                        )
                                        .clickable { switchToTab(t) }
                                        .padding(12.dp)
                                ) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            if (t.isHibernated) "💤" else if (t.isPrivate) "🕶️" else if (t.isGameSite) "🎮" else "🌐",
                                            fontSize = 14.sp
                                        )
                                        Icon(
                                            Icons.Rounded.Close,
                                            "Close",
                                            tint = mutedColor,
                                            modifier = Modifier.size(18.dp).clickable { closeTab(t.id) }
                                        )
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(t.title, color = inkColor, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(displayHost(t.url), color = mutedColor, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        Spacer(Modifier.height(20.dp))
                    }
                }
            }

            // Quick Menu Sheet (Shield / Reader / Desktop / Bookmark / History / Settings)
            if (showMenuSheet) {
                ModalBottomSheet(onDismissRequest = { showMenuSheet = false }, containerColor = surfaceColor) {
                    Column(Modifier.padding(16.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(if (fa) "محافظ نرو: $shieldTotal مسدودشده" else "Nero Shield: $shieldTotal blocked", color = AuroraEmerald, fontWeight = FontWeight.Bold)
                            Switch(
                                checked = settings.shieldEnabled,
                                onCheckedChange = {
                                    settings = settings.copy(shieldEnabled = it)
                                    store.saveSettings(settings)
                                }
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AssistChip(onClick = { webViews[activeTabId]?.reload(); showMenuSheet = false }, label = { Text(if (fa) "بارگذاری مجدد" else "Reload") }, leadingIcon = { Icon(Icons.Rounded.Refresh, null, Modifier.size(16.dp)) })
                            AssistChip(onClick = { webViews[activeTabId]?.goForward(); showMenuSheet = false }, label = { Text(if (fa) "جلو" else "Forward") }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(16.dp)) })
                            AssistChip(onClick = {
                                webViews[activeTabId]?.evaluateJavascript(READER_MODE_JS, null)
                                showMenuSheet = false
                            }, label = { Text(if (fa) "مطالعه" else "Reader") }, leadingIcon = { Icon(Icons.Rounded.MenuBook, null, Modifier.size(16.dp)) })
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AssistChip(onClick = {
                                val bm = BookmarkItem(activeTab.title, activeTab.url, activeTab.workspace.id)
                                bookmarks = (listOf(bm) + bookmarks.filterNot { it.url == bm.url })
                                store.saveBookmarks(bookmarks)
                                showMenuSheet = false
                            }, label = { Text(if (fa) "نشان‌گذاری" else "Bookmark") }, leadingIcon = { Icon(Icons.Rounded.BookmarkAdd, null, Modifier.size(16.dp)) })
                            AssistChip(onClick = {
                                val toggled = !activeTab.isDesktopMode
                                webViews.remove(activeTabId)?.destroy()
                                patchTab(activeTabId) { it.copy(isDesktopMode = toggled) }
                                showMenuSheet = false
                            }, label = { Text(if (activeTab.isDesktopMode) "Desktop ON" else "Desktop") }, leadingIcon = { Icon(Icons.Rounded.DesktopWindows, null, Modifier.size(16.dp)) })
                            AssistChip(onClick = { hibernateIdleTabs(); showMenuSheet = false }, label = { Text(if (fa) "خواباندن تب‌ها" else "Sleep Idle") })
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { showMenuSheet = false; showBookmarksSheet = true }) { Text(if (fa) "نشانک‌ها" else "Bookmarks") }
                            TextButton(onClick = { showMenuSheet = false; showHistorySheet = true }) { Text(if (fa) "تاریخچه" else "History") }
                            TextButton(onClick = { showMenuSheet = false; showSettingsSheet = true }) { Text(if (fa) "تنظیمات" else "Settings") }
                            TextButton(onClick = {
                                settings = settings.copy(persianUi = !settings.persianUi)
                                store.saveSettings(settings)
                            }) { Text(if (fa) "EN" else "فارسی") }
                        }
                        Text("${if (fa) "حافظه آزاد گوشی:" else "RAM:"} $ramLabel • ${shield.ruleCount()} rules", color = mutedColor, fontSize = 11.sp)
                    }
                }
            }

            if (showBookmarksSheet) {
                ModalBottomSheet(onDismissRequest = { showBookmarksSheet = false }, containerColor = surfaceColor) {
                    LazyColumn(Modifier.padding(16.dp).heightIn(max = 420.dp)) {
                        items(bookmarks) { bm ->
                            ListItem(
                                headlineContent = { Text(bm.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                supportingContent = { Text(displayHost(bm.url), maxLines = 1) },
                                modifier = Modifier.clickable {
                                    webViews[activeTabId]?.loadUrl(bm.url)
                                    showBookmarksSheet = false
                                }
                            )
                        }
                    }
                }
            }

            if (showHistorySheet) {
                ModalBottomSheet(onDismissRequest = { showHistorySheet = false }, containerColor = surfaceColor) {
                    Column(Modifier.padding(16.dp).heightIn(max = 420.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(if (fa) "تاریخچه" else "History", fontWeight = FontWeight.Bold, color = inkColor)
                            TextButton(onClick = { history = emptyList(); store.saveHistory(history) }) {
                                Text(if (fa) "پاک‌کردن" else "Clear")
                            }
                        }
                        LazyColumn {
                            items(history) { h ->
                                ListItem(
                                    headlineContent = { Text(h.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    supportingContent = { Text(displayHost(h.url), maxLines = 1) },
                                    modifier = Modifier.clickable {
                                        webViews[activeTabId]?.loadUrl(h.url)
                                        showHistorySheet = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (showSettingsSheet) {
                ModalBottomSheet(onDismissRequest = { showSettingsSheet = false }, containerColor = surfaceColor) {
                    Column(Modifier.padding(16.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(if (fa) "تنظیمات نرو" else "Nero Settings", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = inkColor)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(if (fa) "تم تاریک ابسیدین" else "Obsidian Dark Theme", color = inkColor)
                            Switch(checked = settings.darkTheme, onCheckedChange = { settings = settings.copy(darkTheme = it); store.saveSettings(settings) })
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(if (fa) "تاریک‌سازی صفحات وب" else "Force Dark Web Pages", color = inkColor)
                            Switch(checked = settings.forceDarkPages, onCheckedChange = {
                                settings = settings.copy(forceDarkPages = it)
                                store.saveSettings(settings)
                                webViews.remove(activeTabId)?.destroy()
                            })
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(if (fa) "نمایش FPS در حالت گیمینگ" else "Show Live FPS HUD in Game Mode", color = inkColor)
                            Switch(checked = settings.gameHudEnabled, onCheckedChange = { settings = settings.copy(gameHudEnabled = it); store.saveSettings(settings) })
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(if (fa) "زبان فارسی (RTL)" else "Persian UI (RTL)", color = inkColor)
                            Switch(checked = settings.persianUi, onCheckedChange = { settings = settings.copy(persianUi = it); store.saveSettings(settings) })
                        }
                    }
                }
            }
        }
    }
}
