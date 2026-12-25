package com.example.tsuki.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.os.Message
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebViewDatabase
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.tsuki.BuildConfig
import com.example.tsuki.R
import kotlinx.coroutines.delay

private const val DISCORD_LOGIN_URL = "https://discord.com/login"

private const val DISCORD_TOKEN_EXTRACT_JS = """
(function() {
    try {
        var iframe = document.createElement('iframe');
        document.head.append(iframe);
        var pd = Object.getOwnPropertyDescriptor(iframe.contentWindow, 'localStorage');
        iframe.remove();
        if (pd) {
            Object.defineProperty(window, 'localStorage', pd);
        }
        var t = window.localStorage.getItem('token');
        if (t && t !== 'null') {
            TsukiDiscordBridge.onToken(t);
        }
    } catch (e) {}
})();
"""

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DiscordWebLoginSheet(
    onDismiss: () -> Unit,
    onTokenCaptured: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var rootContainer by remember { mutableStateOf<FrameLayout?>(null) }
    var activeWebView by remember { mutableStateOf<WebView?>(null) }
    var currentUrl by remember { mutableStateOf("") }
    var captured by remember { mutableStateOf(false) }

    LaunchedEffect(currentUrl, captured) {
        while (!captured) {
            delay(1000L)
            val webView = activeWebView ?: continue
            val url = currentUrl
            if (url.contains("discord.com/channels") || url.contains("discord.com/app")) {
                webView.post {
                    if (!captured) {
                        webView.evaluateJavascript(DISCORD_TOKEN_EXTRACT_JS, null)
                    }
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            activeWebView = null
            rootContainer?.let { container ->
                for (i in container.childCount - 1 downTo 0) {
                    (container.getChildAt(i) as? WebView)?.destroyDiscordWebView()
                }
            }
            rootContainer = null
        }
    }

    ModalBottomSheet(
        modifier = Modifier.fillMaxHeight(),
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetGesturesEnabled = false,
        dragHandle = null,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .imePadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(MaterialShapes.Cookie9Sided.toShape())
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Forum,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.discord_login_title),
                        style = MaterialTheme.typography.titleLargeEmphasized
                    )
                    Text(
                        text = stringResource(R.string.discord_login_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalIconButton(onClick = onDismiss, shapes = IconButtonDefaults.shapes()) {
                    Icon(imageVector = Icons.Default.Close, contentDescription = stringResource(R.string.common_close))
                }
            }

            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(MaterialTheme.shapes.extraLarge),
                factory = { context ->
                    WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)
                    val container = FrameLayout(context)
                    rootContainer = container

                    lateinit var mainWebView: WebView
                    mainWebView = WebView(context).apply {
                        isFocusable = true
                        isFocusableInTouchMode = true
                        configureDiscordWebView()
                        addJavascriptInterface(
                            object {
                                @JavascriptInterface
                                fun onToken(raw: String?) {
                                    val clean = raw?.trim()?.replace("\"", "").orEmpty()
                                    if (clean.isNotBlank() && clean != "null" && !captured) {
                                        captured = true
                                        post { onTokenCaptured(clean) }
                                    }
                                }
                            },
                            "TsukiDiscordBridge"
                        )
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView, url: String?) {
                                super.onPageFinished(view, url)
                                val safeUrl = url.orEmpty()
                                currentUrl = safeUrl
                                if (
                                    safeUrl.contains("discord.com/channels") ||
                                    safeUrl.contains("discord.com/app")
                                ) {
                                    view.evaluateJavascript(DISCORD_TOKEN_EXTRACT_JS, null)
                                }
                            }

                            override fun doUpdateVisitedHistory(
                                view: WebView?,
                                url: String?,
                                isReload: Boolean
                            ) {
                                super.doUpdateVisitedHistory(view, url, isReload)
                                val safeUrl = url.orEmpty()
                                currentUrl = safeUrl
                                if (
                                    view != null &&
                                    (safeUrl.contains("discord.com/channels") ||
                                        safeUrl.contains("discord.com/app"))
                                ) {
                                    view.evaluateJavascript(DISCORD_TOKEN_EXTRACT_JS, null)
                                }
                            }
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onCreateWindow(
                                view: WebView?,
                                isDialog: Boolean,
                                isUserGesture: Boolean,
                                resultMsg: Message?
                            ): Boolean {
                                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                                val popup = WebView(container.context).apply {
                                    isFocusable = true
                                    isFocusableInTouchMode = true
                                    configureDiscordWebView()
                                    webChromeClient = object : WebChromeClient() {
                                        override fun onCloseWindow(window: WebView?) {
                                            if (window != null) {
                                                container.removeView(window)
                                                window.destroyDiscordWebView()
                                            }
                                        }
                                    }
                                    webViewClient = object : WebViewClient() {
                                        override fun onPageFinished(view: WebView, url: String?) {
                                            val safeUrl = url.orEmpty()
                                            currentUrl = safeUrl
                                            if (
                                                safeUrl.contains("discord.com/channels") ||
                                                safeUrl.contains("discord.com/app")
                                            ) {
                                                container.removeView(view)
                                                view.destroyDiscordWebView()
                                                mainWebView.loadUrl(safeUrl)
                                            }
                                        }
                                    }
                                }
                                container.addView(
                                    popup,
                                    FrameLayout.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                )
                                transport.webView = popup
                                resultMsg.sendToTarget()
                                return true
                            }
                        }
                    }

                    activeWebView = mainWebView
                    container.addView(
                        mainWebView,
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    )

                    resetDiscordWebViewSession(context, mainWebView) {
                        mainWebView.loadUrl(DISCORD_LOGIN_URL)
                    }
                    container
                }
            )
        }
    }
}

private fun resetDiscordWebViewSession(
    context: Context,
    webView: WebView,
    onReady: () -> Unit
) {
    webView.stopLoading()
    webView.clearHistory()
    webView.clearFormData()
    webView.clearCache(true)
    runCatching {
        WebStorage.getInstance().deleteAllData()
        WebViewDatabase.getInstance(context.applicationContext).apply {
            clearFormData()
            clearHttpAuthUsernamePassword()
        }
    }
    val cookieManager = CookieManager.getInstance()
    cookieManager.setAcceptCookie(true)
    cookieManager.setAcceptThirdPartyCookies(webView, true)
    cookieManager.removeSessionCookies {
        cookieManager.removeAllCookies {
            cookieManager.flush()
            cookieManager.setAcceptCookie(true)
            cookieManager.setAcceptThirdPartyCookies(webView, true)
            onReady()
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
private fun WebView.configureDiscordWebView() {
    settings.javaScriptEnabled = true
    settings.domStorageEnabled = true
    settings.databaseEnabled = true
    settings.javaScriptCanOpenWindowsAutomatically = true
    settings.setSupportMultipleWindows(true)
    settings.useWideViewPort = true
    settings.loadWithOverviewMode = true
    settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
    val defaultUa = settings.userAgentString.orEmpty()
    if (defaultUa.isNotBlank()) {
        settings.userAgentString = defaultUa
            .replace("; wv", "")
            .replace(Regex("Version/\\d+\\.\\d+\\s*"), "")
            .trim()
    }
    CookieManager.getInstance().setAcceptCookie(true)
    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
}

private fun WebView.destroyDiscordWebView() {
    stopLoading()
    loadUrl("about:blank")
    clearHistory()
    removeAllViews()
    destroy()
}
