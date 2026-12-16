package app.tvbrowser.ui

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.http.SslError
import android.os.Build
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.RenderProcessGoneDetail
import android.webkit.SafeBrowsingResponse
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.input.key.onPreviewKeyEvent
import kotlinx.coroutines.delay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.tvbrowser.BuildConfig
import app.tvbrowser.ui.theme.ThemeTokens
import app.tvbrowser.util.AdBlockMatcher
import app.tvbrowser.util.InputResolver
import java.io.ByteArrayInputStream

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebViewScreen(
    initialUrl: String,
    adBlockerEnabled: Boolean,
    incognitoMode: Boolean,
    adBlockMatcher: AdBlockMatcher,
    onPinSite: (url: String, title: String?) -> Unit,
    onVisit: (url: String, title: String?) -> Unit = { _, _ -> },
    onBlockedRedirect: (String) -> Unit,
    onExitToHome: () -> Unit
) {
    val context = LocalContext.current
    var currentUrl by remember { mutableStateOf(initialUrl) }
    var currentTitle by remember { mutableStateOf<String?>(null) }
    var sslErrorMessage by remember { mutableStateOf<String?>(null) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var showUrlBar by remember { mutableStateOf(true) }
    var showWebKeyboard by remember { mutableStateOf(false) }
    var lastKeyboardDismissTime by remember { mutableLongStateOf(0L) }
    var lastActivityTick by remember { mutableLongStateOf(0L) }

    LaunchedEffect(lastActivityTick) {
        showUrlBar = true
        delay(5000)
        showUrlBar = false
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
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            if (BuildConfig.DEBUG) {
                WebView.setWebContentsDebuggingEnabled(true)
            }
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = !incognitoMode
                useWideViewPort = true
                loadWithOverviewMode = true
                textZoom = 115
                builtInZoomControls = false
                displayZoomControls = false
                userAgentString = "Mozilla/5.0 (Linux; Android 13; Android TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
                allowFileAccess = false
                allowContentAccess = false
                @Suppress("DEPRECATION")
                allowFileAccessFromFileURLs = false
                @Suppress("DEPRECATION")
                allowUniversalAccessFromFileURLs = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                setSupportMultipleWindows(true)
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
            showWebKeyboard -> {
                showWebKeyboard = false
                lastKeyboardDismissTime = System.currentTimeMillis()
                webView.evaluateJavascript("document.activeElement && document.activeElement.blur();", null)
            }
            customFullscreenView != null -> {
                customViewCallback?.onCustomViewHidden()
                customFullscreenView = null
                customViewCallback = null
            }
            sslErrorMessage != null -> {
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
            .onPreviewKeyEvent {
                lastActivityTick++
                false
            }
    ) {
        if (sslErrorMessage != null) {
            Box(
                modifier = Modifier.fillMaxSize().padding(32.dp),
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
                        text = sslErrorMessage ?: "TLS certificate verification failed.",
                        color = ThemeTokens.Muted
                    )
                    BrowserBarButton("Go Back", highlighted = true) {
                        sslErrorMessage = null
                        if (webView.canGoBack()) webView.goBack() else onExitToHome()
                    }
                }
            }
        } else {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = {
                    webView.setOnKeyListener { _, keyCode, event ->
                        lastActivityTick++
                        if ((keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) &&
                            event.action == KeyEvent.ACTION_DOWN
                        ) {
                            if (event.isLongPress) {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("url", currentUrl))
                                onPinSite(currentUrl, currentTitle)
                                return@setOnKeyListener true
                            }
                            webView.postDelayed({
                                if (System.currentTimeMillis() - lastKeyboardDismissTime < 700L) return@postDelayed
                                webView.evaluateJavascript(
                                    "(function(){var e=document.activeElement;if(!e)return '0';var t=e.tagName;return (t==='INPUT'||t==='TEXTAREA'||e.isContentEditable)?'1':'0';})();"
                                ) { res ->
                                    if (res == "\"1\"" && System.currentTimeMillis() - lastKeyboardDismissTime >= 700L) {
                                        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                                        imm?.hideSoftInputFromWindow(webView.windowToken, 0)
                                        showWebKeyboard = true
                                    }
                                }
                            }, 120)
                        }
                        false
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
                                return false
                            }

                            override fun shouldInterceptRequest(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): WebResourceResponse? {
                                val reqUrl = request?.url?.toString() ?: return null
                                if (adBlockerEnabled && adBlockMatcher.shouldBlockUrl(reqUrl)) {
                                    return WebResourceResponse(
                                        "text/plain",
                                        "utf-8",
                                        ByteArrayInputStream(ByteArray(0))
                                    )
                                }
                                return super.shouldInterceptRequest(view, request)
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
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
                                handler?.cancel()
                                sslErrorMessage = "Blocked untrusted certificate (${error?.primaryError ?: 0})."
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
                                onExitToHome()
                                return true
                            }
                        }

                        webView.webChromeClient = object : WebChromeClient() {
                            override fun onCreateWindow(
                                view: WebView?,
                                isDialog: Boolean,
                                isUserGesture: Boolean,
                                resultMsg: android.os.Message?
                            ): Boolean {
                                // Block all popup windows / target=_blank redirects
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

                            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                customFullscreenView = view
                                customViewCallback = callback
                            }

                            override fun onHideCustomView() {
                                customFullscreenView = null
                                customViewCallback = null
                            }
                        }

                        webView.loadUrl(initialUrl)
                        webView
                    }
                )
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
                BrowserBarButton("Pin") { onPinSite(currentUrl, currentTitle) }
                BrowserBarButton("Home", highlighted = true) { onExitToHome() }
            }
        }

        if (showWebKeyboard && sslErrorMessage == null && customFullscreenView == null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(ThemeTokens.Background.copy(alpha = 0.96f))
                    .padding(horizontal = 32.dp, vertical = 16.dp)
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

        customFullscreenView?.let { fsView ->
            AndroidView(
                modifier = Modifier.fillMaxSize().background(Color.Black),
                factory = { ctx ->
                    FrameLayout(ctx).apply {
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
    onClick: () -> Unit
) {
    val bg = if (highlighted) ThemeTokens.PrimaryContainer else ThemeTokens.SurfaceContainerHigh
    val fg = if (highlighted) ThemeTokens.Background else ThemeTokens.OnSurface
    Box(
        modifier = Modifier
            .background(bg, RoundedCornerShape(10.dp))
            .border(1.dp, ThemeTokens.FocusBorder.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .focusable()
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(text = label, color = fg)
    }
}
