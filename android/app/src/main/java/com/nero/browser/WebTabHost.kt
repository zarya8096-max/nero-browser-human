package com.nero.browser

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.view.View
import android.view.ViewGroup
import android.webkit.*
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature

@SuppressLint("SetJavaScriptEnabled")
fun createOptimizedWebView(
    context: Context,
    tab: TabState,
    shield: ShieldEngine,
    forceDark: Boolean,
    textZoomPct: Int,
    gameModeProvider: () -> Boolean,
    gameHudProvider: () -> Boolean,
    onStatePatch: ((TabState) -> TabState) -> Unit,
    onVisit: (String, String) -> Unit,
    onCustomView: (View?, WebChromeClient.CustomViewCallback?) -> Unit,
    onBlockedHit: () -> Unit,
    onRendererGone: () -> Unit
): WebView {
    val wv = WebView(context).apply {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        setLayerType(View.LAYER_TYPE_HARDWARE, null)
        setBackgroundColor(android.graphics.Color.parseColor("#070B14"))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
        }
    }

    val mobileUa = WebSettings.getDefaultUserAgent(context)
    val desktopUa = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"

    wv.settings.apply {
        javaScriptEnabled = true
        domStorageEnabled = true
        databaseEnabled = true
        allowFileAccess = true
        allowContentAccess = true
        mediaPlaybackRequiresUserGesture = false
        setSupportZoom(true)
        builtInZoomControls = true
        displayZoomControls = false
        textZoom = textZoomPct.coerceIn(75, 150)
        useWideViewPort = true
        loadWithOverviewMode = true
        mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        cacheMode = if (tab.isPrivate) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
        javaScriptCanOpenWindowsAutomatically = false
        setSupportMultipleWindows(false)
        userAgentString = if (tab.isDesktopMode) desktopUa else mobileUa
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            WebSettingsCompat.setAlgorithmicDarkeningAllowed(this, forceDark)
        }
    }

    if (tab.isPrivate) {
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, false)
    } else {
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, true)
    }

    wv.setDownloadListener { url, ua, contentDisposition, mimeType, _ ->
        try {
            val req = DownloadManager.Request(Uri.parse(url)).apply {
                setMimeType(mimeType)
                addRequestHeader("User-Agent", ua)
                setDescription("Downloading via Nero Browser")
                val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
                setTitle(fileName)
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
            }
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            dm.enqueue(req)
        } catch (_: Exception) {
        }
    }

    wv.webViewClient = object : WebViewClient() {
        override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
            if (shield.shouldBlock(request?.url)) {
                onBlockedHit()
                return shield.emptyBlockedResponse()
            }
            return super.shouldInterceptRequest(view, request)
        }

        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
            val uri = request?.url ?: return false
            val scheme = uri.scheme?.lowercase() ?: return false
            if (scheme in listOf("http", "https", "file", "about", "data")) {
                return false
            }
            return try {
                context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                true
            } catch (_: Exception) {
                true
            }
        }

        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
            val u = url ?: return
            onStatePatch { st ->
                st.copy(
                    url = u,
                    progress = 15,
                    isGameSite = isKnownGameUrl(u),
                    canGoBack = view?.canGoBack() ?: false,
                    canGoForward = view?.canGoForward() ?: false
                )
            }
        }

        override fun onPageFinished(view: WebView?, url: String?) {
            val u = url ?: return
            val t = view?.title?.takeIf { it.isNotBlank() } ?: displayHost(u)
            onStatePatch { st ->
                st.copy(
                    url = u,
                    title = t,
                    progress = 100,
                    isGameSite = isKnownGameUrl(u),
                    canGoBack = view?.canGoBack() ?: false,
                    canGoForward = view?.canGoForward() ?: false
                )
            }
            if (!tab.isPrivate && u != NEWTAB_URL && !u.startsWith("about:")) {
                onVisit(t, u)
            }
            if (shield.enabled && u != NEWTAB_URL) {
                view?.evaluateJavascript(COSMETIC_SHIELD_JS, null)
            }
            if (gameModeProvider() && u != NEWTAB_URL) {
                view?.evaluateJavascript(buildGameBoostJs(gameHudProvider()), null)
            }
        }

        override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
            onRendererGone()
            return true
        }
    }

    wv.webChromeClient = object : WebChromeClient() {
        override fun onProgressChanged(view: WebView?, newProgress: Int) {
            onStatePatch { it.copy(progress = newProgress) }
        }

        override fun onReceivedTitle(view: WebView?, title: String?) {
            if (!title.isNullOrBlank()) {
                onStatePatch { it.copy(title = title) }
            }
        }

        override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
            onCustomView(view, callback)
        }

        override fun onHideCustomView() {
            onCustomView(null, null)
        }

        override fun onPermissionRequest(request: PermissionRequest?) {
            val req = request ?: return
            val safe = req.resources.filter {
                it == PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID ||
                    it == PermissionRequest.RESOURCE_MIDI_SYSEX
            }.toTypedArray()
            if (safe.isNotEmpty()) req.grant(safe) else req.deny()
        }
    }

    wv.loadUrl(tab.url)
    return wv
}
