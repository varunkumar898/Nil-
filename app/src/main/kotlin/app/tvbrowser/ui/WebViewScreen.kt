package app.tvbrowser.ui

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.http.SslError
import android.os.Build
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SafeBrowsingResponse
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import kotlinx.coroutines.delay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.tvbrowser.BuildConfig
import app.tvbrowser.data.SiteMode
import app.tvbrowser.data.UserSettings
import app.tvbrowser.ui.theme.ThemeTokens
import app.tvbrowser.util.AdBlockMatcher
import app.tvbrowser.util.InputResolver
import java.io.ByteArrayInputStream

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebViewScreen(
    initialUrl: String,
    settings: UserSettings,
    adBlockMatcher: AdBlockMatcher,
    onPinSite: (url: String, title: String?, mode: SiteMode, zoom: Int) -> Unit,
    onVisit: (url: String, title: String?) -> Unit = { _, _ -> },
    onChangeSiteMode: (url: String, mode: SiteMode) -> Unit = { _, _ -> },
    onChangeSiteZoom: (url: String, zoom: Int) -> Unit = { _, _ -> },
    onAllowDrm: (url: String) -> Unit = {},
    onBlockedRedirect: (String) -> Unit,
    onExitToHome: () -> Unit
) {
    val adBlockerEnabled = settings.adBlockerEnabled
    val incognitoMode = settings.incognitoMode
    val context = LocalContext.current
    val startMode = remember(initialUrl) { settings.siteModeFor(initialUrl) }
    val startUrl = remember(initialUrl, startMode) { SiteMode.applyUrlRewrite(initialUrl, startMode) }
    var currentUrl by remember { mutableStateOf(startUrl) }
    var currentMode by remember(currentUrl, settings.domainSiteModes) {
        mutableStateOf(settings.siteModeFor(currentUrl))
    }
    var currentZoom by remember(currentUrl, settings.domainZooms) {
        mutableStateOf(settings.zoomFor(currentUrl))
    }
    var currentTitle by remember { mutableStateOf<String?>(null) }
    var sslErrorMessage by remember { mutableStateOf<String?>(null) }
    var pageErrorMessage by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var loadProgress by remember { mutableStateOf(0) }
    var lastDebugError by remember { mutableStateOf("none") }
    var pendingSslHandler by remember { mutableStateOf<SslErrorHandler?>(null) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var pendingDrmRequest by remember { mutableStateOf<PermissionRequest?>(null) }
    var showUrlBar by remember { mutableStateOf(false) }
    var showWebKeyboard by remember { mutableStateOf(false) }
    var cursorMode by remember(initialUrl) { mutableStateOf(startMode == SiteMode.DESKTOP) }
    var cursorX by remember { mutableFloatStateOf(400f) }
    var cursorY by remember { mutableFloatStateOf(300f) }
    var showMenuHint by remember { mutableStateOf(true) }
    val menuFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        delay(3500)
        showMenuHint = false
    }

    LaunchedEffect(showUrlBar) {
        if (showUrlBar) {
            runCatching { menuFocusRequester.requestFocus() }
            delay(5000)
            showUrlBar = false
        }
    }

    val webView = remember {
        object : WebView(context) {
            override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection? {
                // Suppress default Android keyboard so it never blocks TV browsing
                post {
                    val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                    imm?.hideSoftInputFromWindow(windowToken, 0)
                }
                return null
            }
        }.apply {
            setBackgroundColor(0xFF131411.toInt())
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            if (BuildConfig.DEBUG) {
                WebView.setWebContentsDebuggingEnabled(true)
            }
            val screenWidthPx = context.resources.displayMetrics.widthPixels
            if (startMode == SiteMode.DESKTOP) {
                setInitialScale(((screenWidthPx * 100) / 1920).coerceIn(50, 150))
            }
            this.settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                useWideViewPort = true
                loadWithOverviewMode = true
                layoutAlgorithm = WebSettings.LayoutAlgorithm.TEXT_AUTOSIZING
                textZoom = currentZoom
                builtInZoomControls = false
                displayZoomControls = false
                userAgentString = startMode.userAgent
                allowFileAccess = false
                allowContentAccess = false
                @Suppress("DEPRECATION")
                allowFileAccessFromFileURLs = false
                @Suppress("DEPRECATION")
                allowUniversalAccessFromFileURLs = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                setSupportMultipleWindows(false)
                javaScriptCanOpenWindowsAutomatically = false
                mediaPlaybackRequiresUserGesture = true
                @Suppress("DEPRECATION")
                saveFormData = false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    safeBrowsingEnabled = true
                }
            }
            isFocusable = true
            isFocusableInTouchMode = true
            requestFocus()
            val wv = this
            CookieManager.getInstance().apply {
                setAcceptCookie(!incognitoMode)
                setAcceptThirdPartyCookies(wv, false)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (incognitoMode) {
                webView.clearHistory()
                webView.clearCache(true)
                CookieManager.getInstance().removeAllCookies(null)
            }
            webView.destroy()
        }
    }

    BackHandler {
        when {
            showUrlBar -> showUrlBar = false
            customFullscreenView != null -> {
                customViewCallback?.onCustomViewHidden()
                customFullscreenView = null
                customViewCallback = null
            }
            showWebKeyboard -> {
                showWebKeyboard = false
                webView.evaluateJavascript("document.activeElement && document.activeElement.blur();", null)
            }
            sslErrorMessage != null -> {
                pendingSslHandler?.cancel()
                pendingSslHandler = null
                sslErrorMessage = null
                if (webView.canGoBack()) webView.goBack() else onExitToHome()
            }
            webView.canGoBack() -> webView.goBack()
            else -> onExitToHome()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ThemeTokens.Background)
            .onPreviewKeyEvent { ev ->
                val native = ev.nativeKeyEvent
                if (native.action == KeyEvent.ACTION_DOWN) {
                    val isMenuKey = native.keyCode == KeyEvent.KEYCODE_MENU ||
                        native.keyCode == KeyEvent.KEYCODE_INFO ||
                        native.keyCode == KeyEvent.KEYCODE_SETTINGS ||
                        native.keyCode == KeyEvent.KEYCODE_TV ||
                        (native.keyCode == KeyEvent.KEYCODE_BACK && native.isLongPress)
                    if (isMenuKey) {
                        showUrlBar = !showUrlBar
                        return@onPreviewKeyEvent true
                    }
                    if (cursorMode && !showUrlBar && !showWebKeyboard && customFullscreenView == null) {
                        val step = (24f + native.repeatCount * 8f).coerceAtMost(72f)
                        val maxW = webView.width.toFloat().coerceAtLeast(200f)
                        val maxH = webView.height.toFloat().coerceAtLeast(200f)
                        when (native.keyCode) {
                            KeyEvent.KEYCODE_DPAD_UP -> {
                                if (cursorY <= 40f) webView.scrollBy(0, -120)
                                cursorY = (cursorY - step).coerceIn(10f, maxH - 10f)
                                return@onPreviewKeyEvent true
                            }
                            KeyEvent.KEYCODE_DPAD_DOWN -> {
                                if (cursorY >= maxH - 40f) webView.scrollBy(0, 120)
                                cursorY = (cursorY + step).coerceIn(10f, maxH - 10f)
                                return@onPreviewKeyEvent true
                            }
                            KeyEvent.KEYCODE_DPAD_LEFT -> {
                                cursorX = (cursorX - step).coerceIn(10f, maxW - 10f)
                                return@onPreviewKeyEvent true
                            }
                            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                                cursorX = (cursorX + step).coerceIn(10f, maxW - 10f)
                                return@onPreviewKeyEvent true
                            }
                            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                                if (native.isLongPress) {
                                    showUrlBar = true
                                } else {
                                    val now = SystemClock.uptimeMillis()
                                    val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, cursorX, cursorY, 0)
                                    val up = MotionEvent.obtain(now, now + 40, MotionEvent.ACTION_UP, cursorX, cursorY, 0)
                                    webView.dispatchTouchEvent(down)
                                    webView.dispatchTouchEvent(up)
                                    down.recycle()
                                    up.recycle()
                                }
                                return@onPreviewKeyEvent true
                            }
                        }
                    }
                }
                false
            }
    ) {
        // Keep one WebView always mounted so error/SSL overlays never destroy it
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = {
                webView.setOnKeyListener { _, keyCode, event ->
                    if (event.action == KeyEvent.ACTION_DOWN &&
                        (keyCode == KeyEvent.KEYCODE_MENU ||
                            keyCode == KeyEvent.KEYCODE_INFO ||
                            keyCode == KeyEvent.KEYCODE_SETTINGS ||
                            keyCode == KeyEvent.KEYCODE_TV ||
                            (keyCode == KeyEvent.KEYCODE_DPAD_CENTER && event.isLongPress) ||
                            (keyCode == KeyEvent.KEYCODE_ENTER && event.isLongPress))
                    ) {
                        showUrlBar = !showUrlBar
                        true
                    } else {
                        false
                    }
                }
                webView.webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        val target = request?.url?.toString() ?: return true
                        if (adBlockMatcher.isExternalAppRedirect(target)) {
                            onBlockedRedirect(target)
                            return true
                        }
                        // Never block main-frame navigation with Clean view rules
                        if (request?.isForMainFrame != true &&
                            adBlockerEnabled &&
                            !adBlockMatcher.isSameSite(target, currentUrl) &&
                            adBlockMatcher.shouldBlockUrl(target)
                        ) {
                            onBlockedRedirect(target)
                            return true
                        }
                        val targetMode = settings.siteModeFor(target)
                        val rewritten = SiteMode.applyUrlRewrite(target, targetMode)
                        if (view != null && (view.settings.userAgentString != targetMode.userAgent || rewritten != target)) {
                            view.settings.userAgentString = targetMode.userAgent
                            currentMode = targetMode
                            view.loadUrl(rewritten)
                            return true
                        }
                        return false
                    }

                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): WebResourceResponse? {
                        val reqUrl = request?.url?.toString() ?: return null
                        if (request?.isForMainFrame == true) return null
                        if (adBlockerEnabled &&
                            !adBlockMatcher.isSameSite(reqUrl, currentUrl) &&
                            adBlockMatcher.shouldBlockUrl(reqUrl)
                        ) {
                            return WebResourceResponse(
                                "text/plain",
                                "utf-8",
                                200,
                                "OK",
                                emptyMap(),
                                ByteArrayInputStream(ByteArray(0))
                            )
                        }
                        return super.shouldInterceptRequest(view, request)
                    }

                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                        isLoading = true
                        loadProgress = 10
                        pageErrorMessage = null
                        lastDebugError = "none"
                        if (url != null) currentUrl = url
                    }

                    override fun onReceivedError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        error: WebResourceError?
                    ) {
                        if (request?.isForMainFrame == true) {
                            isLoading = false
                            val msg = error?.description?.toString() ?: "Unable to reach website."
                            lastDebugError = msg
                            pageErrorMessage = msg
                        }
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        isLoading = false
                        loadProgress = 100
                        if (url != null) {
                            currentUrl = url
                            onVisit(url, view?.title)
                        }
                        currentTitle = view?.title
                        if (adBlockerEnabled && view != null) {
                            view.evaluateJavascript(
                                """
                                (function(){
                                  window.open = function(){ return null; };
                                  const s = document.createElement('style');
                                  s.textContent = '.ad-showing .video-ads, .ytp-ad-module, .ytp-ad-overlay-container, ytd-ad-slot-renderer { display:none !important; }';
                                  (document.head || document.documentElement).appendChild(s);
                                  const skip = document.querySelector('.ytp-ad-skip-button, .ytp-skip-ad-button');
                                  if (skip) skip.click();
                                })();
                                """.trimIndent(),
                                null
                            )
                        }
                    }

                    override fun onReceivedSslError(
                        view: WebView?,
                        handler: SslErrorHandler?,
                        error: SslError?
                    ) {
                        isLoading = false
                        lastDebugError = "SSL error ${error?.primaryError ?: 0}"
                        pendingSslHandler = handler
                        sslErrorMessage = "Site certificate is untrusted (${error?.primaryError ?: 0})."
                    }

                    override fun onSafeBrowsingHit(
                        view: WebView?,
                        request: WebResourceRequest?,
                        threatType: Int,
                        callback: SafeBrowsingResponse?
                    ) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                            callback?.backToSafety(true)
                        }
                    }

                    override fun onRenderProcessGone(
                        view: WebView?,
                        detail: RenderProcessGoneDetail?
                    ): Boolean {
                        isLoading = false
                        lastDebugError = "Render process crashed"
                        pageErrorMessage = "Web renderer restarted. Press Retry to reload."
                        return true
                    }
                }

                webView.webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                        loadProgress = newProgress
                        if (newProgress >= 85) isLoading = false
                    }
                    override fun onCreateWindow(
                        view: WebView?,
                        isDialog: Boolean,
                        isUserGesture: Boolean,
                        resultMsg: android.os.Message?
                    ): Boolean {
                        onBlockedRedirect("popup")
                        return false
                    }

                    override fun onJsAlert(
                        view: WebView?,
                        url: String?,
                        message: String?,
                        result: JsResult?
                    ): Boolean {
                        result?.cancel()
                        return true
                    }

                    override fun onJsConfirm(
                        view: WebView?,
                        url: String?,
                        message: String?,
                        result: JsResult?
                    ): Boolean {
                        result?.cancel()
                        return true
                    }

                    override fun onJsPrompt(
                        view: WebView?,
                        url: String?,
                        message: String?,
                        defaultValue: String?,
                        result: JsPromptResult?
                    ): Boolean {
                        result?.cancel()
                        return true
                    }

                    override fun onPermissionRequest(request: PermissionRequest?) {
                        if (request == null) return
                        val wantsDrm = request.resources?.contains(PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID) == true
                        if (!wantsDrm) {
                            request.deny()
                            return
                        }
                        val domain = SiteMode.normalizeDomain(currentUrl)
                        if (domain in settings.drmAllowedDomains) {
                            request.grant(arrayOf(PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID))
                        } else {
                            pendingDrmRequest = request
                        }
                    }

                    override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                        customFullscreenView = view
                        customViewCallback = callback
                    }

                    override fun onHideCustomView() {
                        customFullscreenView = null
                        customViewCallback = null
                    }
                }

                webView.settings.userAgentString = startMode.userAgent
                webView.loadUrl(startUrl)
                webView
            }
        )

        if (pageErrorMessage != null) {
            Box(
                modifier = Modifier.fillMaxSize().background(ThemeTokens.Background).padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Page could not load",
                        color = ThemeTokens.Error
                    )
                    Text(
                        text = pageErrorMessage ?: "Check your TV internet connection.",
                        color = ThemeTokens.Muted
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        BrowserBarButton("Retry", highlighted = true) {
                            pageErrorMessage = null
                            isLoading = true
                            webView.reload()
                        }
                        BrowserBarButton("Home") { onExitToHome() }
                    }
                }
            }
        } else if (sslErrorMessage != null) {
            val goBackFocus = remember { FocusRequester() }
            LaunchedEffect(sslErrorMessage) {
                runCatching { goBackFocus.requestFocus() }
            }
            Box(
                modifier = Modifier.fillMaxSize().background(ThemeTokens.Background).padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Connection not secure",
                        color = ThemeTokens.Error
                    )
                    Text(
                        text = sslErrorMessage ?: "Unable to verify site security.",
                        color = ThemeTokens.Muted
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        BrowserBarButton(
                            label = "Go Back",
                            highlighted = true,
                            modifier = Modifier.focusRequester(goBackFocus)
                        ) {
                            pendingSslHandler?.cancel()
                            pendingSslHandler = null
                            sslErrorMessage = null
                            if (webView.canGoBack()) webView.goBack() else onExitToHome()
                        }
                        BrowserBarButton("Open Anyway") {
                            val h = pendingSslHandler
                            pendingSslHandler = null
                            sslErrorMessage = null
                            if (h != null) h.proceed() else webView.reload()
                        }
                    }
                }
            }
        }

        if (BuildConfig.DEBUG) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
                    .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "${InputResolver.formatDisplayUrl(currentUrl)} | ${loadProgress}% | err=$lastDebugError",
                    color = ThemeTokens.Primary
                )
            }
        }

        if (isLoading && pageErrorMessage == null && sslErrorMessage == null) {
            Box(
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 16.dp)
                    .background(ThemeTokens.SurfaceContainerLow.copy(alpha = 0.9f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Text(text = "Loading...", color = ThemeTokens.Primary)
            }
        }

        AnimatedVisibility(
            visible = showUrlBar && sslErrorMessage == null && customFullscreenView == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 14.dp)
        ) {
            Row(
                modifier = Modifier
                    .background(ThemeTokens.SurfaceContainerLow.copy(alpha = 0.94f), RoundedCornerShape(14.dp))
                    .border(1.dp, ThemeTokens.FocusBorder.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = InputResolver.formatDisplayUrl(currentUrl),
                    color = ThemeTokens.OnSurface,
                    maxLines = 1
                )
                BrowserBarButton("Back") {
                    showUrlBar = false
                    if (webView.canGoBack()) webView.goBack() else onExitToHome()
                }
                BrowserBarButton("Keys") {
                    showUrlBar = false
                    showWebKeyboard = !showWebKeyboard
                }
                BrowserBarButton(if (cursorMode) "Cursor: ON" else "Cursor: OFF") {
                    cursorMode = !cursorMode
                    showUrlBar = false
                }
                BrowserBarButton("Mode: ${currentMode.label}") {
                    val modes = SiteMode.entries
                    val nextMode = modes[(modes.indexOf(currentMode) + 1) % modes.size]
                    currentMode = nextMode
                    onChangeSiteMode(currentUrl, nextMode)
                    webView.settings.userAgentString = nextMode.userAgent
                    val nextUrl = SiteMode.applyUrlRewrite(currentUrl, nextMode)
                    webView.loadUrl(nextUrl)
                    showUrlBar = false
                }
                BrowserBarButton("Zoom -") {
                    currentZoom = (currentZoom - 15).coerceAtLeast(60)
                    webView.settings.textZoom = currentZoom
                    onChangeSiteZoom(currentUrl, currentZoom)
                }
                BrowserBarButton("Zoom +") {
                    currentZoom = (currentZoom + 15).coerceAtMost(200)
                    webView.settings.textZoom = currentZoom
                    onChangeSiteZoom(currentUrl, currentZoom)
                }
                BrowserBarButton("Pin", modifier = Modifier.focusRequester(menuFocusRequester)) {
                    onPinSite(currentUrl, currentTitle, currentMode, currentZoom)
                    showUrlBar = false
                }
                BrowserBarButton("Home", highlighted = true) { onExitToHome() }
            }
        }

        if (showWebKeyboard && sslErrorMessage == null && customFullscreenView == null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 28.dp)
                    .fillMaxWidth(0.72f)
                    .background(ThemeTokens.SurfaceContainerLow.copy(alpha = 0.96f), RoundedCornerShape(20.dp))
                    .border(2.dp, ThemeTokens.FocusBorder.copy(alpha = 0.7f), RoundedCornerShape(20.dp))
                    .padding(16.dp)
            ) {
                InlineTvKeyboard(
                    goLabel = "GO",
                    onKey = { ch ->
                        val escaped = ch.replace("\\", "\\\\").replace("'", "\\'")
                        webView.evaluateJavascript(
                            """
                            (function(){
                              var e=document.activeElement;
                              if(!e)return;
                              var next=(e.value||'')+'$escaped';
                              var desc=Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype,'value')||Object.getOwnPropertyDescriptor(window.HTMLTextAreaElement.prototype,'value');
                              if(desc&&desc.set){desc.set.call(e,next);}else if('value' in e){e.value=next;}
                              e.dispatchEvent(new Event('input',{bubbles:true}));
                              e.dispatchEvent(new Event('change',{bubbles:true}));
                            })();
                            """.trimIndent(),
                            null
                        )
                    },
                    onBackspace = {
                        webView.evaluateJavascript(
                            """
                            (function(){
                              var e=document.activeElement;
                              if(!e||!e.value)return;
                              var next=e.value.slice(0,-1);
                              var desc=Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype,'value')||Object.getOwnPropertyDescriptor(window.HTMLTextAreaElement.prototype,'value');
                              if(desc&&desc.set){desc.set.call(e,next);}else{e.value=next;}
                              e.dispatchEvent(new Event('input',{bubbles:true}));
                              e.dispatchEvent(new Event('change',{bubbles:true}));
                            })();
                            """.trimIndent(),
                            null
                        )
                    },
                    onClear = {
                        webView.evaluateJavascript(
                            """
                            (function(){
                              var e=document.activeElement;
                              if(!e)return;
                              var desc=Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype,'value')||Object.getOwnPropertyDescriptor(window.HTMLTextAreaElement.prototype,'value');
                              if(desc&&desc.set){desc.set.call(e,'');}else if('value' in e){e.value='';}
                              e.dispatchEvent(new Event('input',{bubbles:true}));
                            })();
                            """.trimIndent(),
                            null
                        )
                    },
                    onGo = {
                        showWebKeyboard = false
                        webView.evaluateJavascript(
                            """
                            (function(){
                              var e=document.activeElement;
                              if(e&&e.form){e.form.submit();}
                              else{
                                var btn=document.querySelector('#search-icon-legacy, button[type="submit"], [aria-label="Search"]');
                                if(btn){btn.click();}
                                else if(e){e.dispatchEvent(new KeyboardEvent('keydown',{key:'Enter',keyCode:13,which:13,bubbles:true}));}
                              }
                              if(e&&e.blur)e.blur();
                            })();
                            """.trimIndent(),
                            null
                        )
                    }
                )
            }
        }

        if (cursorMode && !showUrlBar && !showWebKeyboard && customFullscreenView == null && sslErrorMessage == null && pageErrorMessage == null) {
            Box(
                modifier = Modifier
                    .offset { IntOffset(cursorX.roundToInt() - 12, cursorY.roundToInt() - 12) }
                    .size(20.dp)
                    .background(ThemeTokens.Primary.copy(alpha = 0.85f), CircleShape)
                    .border(2.dp, ThemeTokens.Background, CircleShape)
            )
        }

        AnimatedVisibility(
            visible = showMenuHint && !showUrlBar && customFullscreenView == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp)
        ) {
            Box(
                modifier = Modifier
                    .background(ThemeTokens.SurfaceContainerLow.copy(alpha = 0.9f), RoundedCornerShape(12.dp))
                    .border(1.dp, ThemeTokens.PrimaryContainer.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "Press Menu or hold OK / Back for page menu",
                    color = ThemeTokens.OnSurface
                )
            }
        }

        pendingDrmRequest?.let { req ->
            val denyFocus = remember { FocusRequester() }
            LaunchedEffect(req) { runCatching { denyFocus.requestFocus() } }
            Dialog(
                onDismissRequest = {
                    req.deny()
                    pendingDrmRequest = null
                },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth(0.5f)
                        .background(ThemeTokens.SurfaceContainerLow, RoundedCornerShape(20.dp))
                        .border(2.dp, ThemeTokens.PrimaryContainer, RoundedCornerShape(20.dp))
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Protected media permission",
                        color = ThemeTokens.Primary
                    )
                    Text(
                        text = "Allow ${SiteMode.normalizeDomain(currentUrl)} to play DRM-protected video? Note: paid streaming services (Netflix, Prime Video, Disney+) may refuse WebViews; use their TV app.",
                        color = ThemeTokens.OnSurface
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        BrowserBarButton("Deny", modifier = Modifier.focusRequester(denyFocus)) {
                            req.deny()
                            pendingDrmRequest = null
                        }
                        BrowserBarButton("Allow", highlighted = true) {
                            onAllowDrm(currentUrl)
                            req.grant(arrayOf(PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID))
                            pendingDrmRequest = null
                        }
                    }
                }
            }
        }

        customFullscreenView?.let { fsView ->
            AndroidView(
                modifier = Modifier.fillMaxSize().background(Color.Black),
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        keepScreenOn = true
                        (fsView.parent as? ViewGroup)?.removeView(fsView)
                        addView(fsView)
                    }
                }
            )
        }
    }
}

@Composable
private fun BrowserBarButton(
    label: String,
    highlighted: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bg = if (highlighted) ThemeTokens.PrimaryContainer else ThemeTokens.SurfaceContainerHigh
    val fg = if (highlighted) ThemeTokens.Background else ThemeTokens.OnSurface
    Box(
        modifier = modifier
            .background(bg, RoundedCornerShape(10.dp))
            .border(1.dp, ThemeTokens.FocusBorder.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(text = label, color = fg)
    }
}
