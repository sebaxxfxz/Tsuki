package com.example.tsuki.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Message
import android.util.Log
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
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
import androidx.compose.material.icons.filled.MusicNote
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
import com.example.tsuki.spotify.SpotifyAuthManager
import com.example.tsuki.spotify.SpotifyCookieHelper
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SpotifyWebLoginSheet(
    onDismiss: () -> Unit,
    onCookiesCaptured: (spDc: String, spKey: String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var rootContainer by remember { mutableStateOf<FrameLayout?>(null) }
    var captured by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val cookieManager = CookieManager.getInstance()
        while (!captured) {
            delay(800L)
            val cookies = SpotifyCookieHelper.readSpotifyCookies(cookieManager, null)
            val spDc = cookies["sp_dc"].orEmpty()
            if (spDc.isNotBlank() && !captured) {
                captured = true
                cookieManager.flush()
                onCookiesCaptured(spDc, cookies["sp_key"].orEmpty())
                break
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            rootContainer?.let { container ->
                for (i in container.childCount - 1 downTo 0) {
                    (container.getChildAt(i) as? WebView)?.destroySpotifyWebView()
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
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.import_spotify_login_title),
                        style = MaterialTheme.typography.titleLargeEmphasized
                    )
                    Text(
                        text = stringResource(R.string.import_spotify_login_waiting),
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
                    val cookieManager = CookieManager.getInstance()

                    lateinit var mainWebView: WebView

                    fun captureCookies(url: String?): Boolean {
                        if (captured) return true
                        val cookies = SpotifyCookieHelper.readSpotifyCookies(cookieManager, url)
                        val spDc = cookies["sp_dc"].orEmpty()
                        if (spDc.isBlank()) return false
                        captured = true
                        cookieManager.flush()
                        onCookiesCaptured(spDc, cookies["sp_key"].orEmpty())
                        return true
                    }

                    mainWebView = WebView(context).apply {
                        isFocusable = true
                        isFocusableInTouchMode = true
                        configureSpotifyWebView()
                        webViewClient = SpotifyLoginWebViewClient(::captureCookies)
                        webChromeClient = SpotifyPopupWebChromeClient(
                            container = container,
                            parentWebView = this,
                            captureCookies = ::captureCookies
                        )
                    }

                    container.addView(
                        mainWebView,
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    )

                    resetSpotifyWebViewSession(context, mainWebView) {
                        mainWebView.loadUrl(SpotifyAuthManager.LOGIN_URL)
                    }
                    container
                }
            )
        }
    }
}

private fun resetSpotifyWebViewSession(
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

private class SpotifyLoginWebViewClient(
    private val captureCookies: (String?) -> Boolean
) : WebViewClient() {
    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        return handleUrlOverride(view, request.url?.toString(), captureCookies)
    }

    @Deprecated("Deprecated in Java")
    override fun shouldOverrideUrlLoading(view: WebView, url: String?): Boolean {
        return handleUrlOverride(view, url, captureCookies)
    }

    override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
        captureCookies(url)
    }

    override fun onPageFinished(view: WebView, url: String?) {
        captureCookies(url)
    }

    override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
        super.doUpdateVisitedHistory(view, url, isReload)
        captureCookies(url)
    }

    override fun onReceivedHttpError(
        view: WebView,
        request: WebResourceRequest,
        errorResponse: WebResourceResponse
    ) {
        super.onReceivedHttpError(view, request, errorResponse)
        Log.w(
            "SpotifyWebView",
            "HTTP ${errorResponse.statusCode} ${request.url?.host.orEmpty()}${request.url?.path.orEmpty()}"
        )
    }

    override fun onReceivedError(
        view: WebView,
        request: WebResourceRequest,
        error: WebResourceError
    ) {
        super.onReceivedError(view, request, error)
        Log.w(
            "SpotifyWebView",
            "Error ${error.errorCode} ${error.description} ${request.url?.host.orEmpty()}${request.url?.path.orEmpty()}"
        )
    }
}

private class SpotifyPopupWebChromeClient(
    private val container: FrameLayout,
    private val parentWebView: WebView,
    private val captureCookies: (String?) -> Boolean
) : WebChromeClient() {
    override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
        Log.d("SpotifyWebView", "console: ${consoleMessage?.message()}")
        return super.onConsoleMessage(consoleMessage)
    }

    override fun onCreateWindow(
        view: WebView,
        isDialog: Boolean,
        isUserGesture: Boolean,
        resultMsg: Message
    ): Boolean {
        for (i in container.childCount - 1 downTo 0) {
            val child = container.getChildAt(i) as? WebView ?: continue
            if (child !== parentWebView) child.destroySpotifyWebView()
        }

        val popup = WebView(view.context).apply {
            isFocusable = true
            isFocusableInTouchMode = true
            val cm = CookieManager.getInstance()
            cm.setAcceptCookie(true)
            cm.setAcceptThirdPartyCookies(this, true)
            configureSpotifyWebView()
            webViewClient = SpotifyLoginWebViewClient(captureCookies)
        }

        val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
        container.addView(
            popup,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        popup.bringToFront()
        popup.requestFocus()
        transport.webView = popup
        resultMsg.sendToTarget()
        return true
    }

    override fun onCloseWindow(window: WebView) {
        window.destroySpotifyWebView()
    }
}

private fun handleUrlOverride(
    view: WebView,
    url: String?,
    captureCookies: (String?) -> Boolean
): Boolean {
    if (captureCookies(url)) return true
    val target = url?.takeIf { it.isNotBlank() } ?: return false
    if (target.isHttpOrHttps()) return false
    val fallback = runCatching {
        Intent.parseUri(target, Intent.URI_INTENT_SCHEME).getStringExtra("browser_fallback_url")
    }.getOrNull()
    if (!fallback.isNullOrBlank() && fallback.isHttpOrHttps()) {
        view.loadUrl(fallback)
    }
    return true
}

private fun String.isHttpOrHttps(): Boolean {
    val scheme = runCatching { Uri.parse(this).scheme?.lowercase() }.getOrNull()
    return scheme == "https" || scheme == "http"
}

@SuppressLint("SetJavaScriptEnabled")
private fun WebView.configureSpotifyWebView() {
    settings.apply {
        javaScriptEnabled = true
        domStorageEnabled = true
        databaseEnabled = true
        javaScriptCanOpenWindowsAutomatically = true
        setSupportMultipleWindows(true)
        useWideViewPort = true
        loadWithOverviewMode = true
        allowFileAccess = false
        allowContentAccess = false
        setSupportZoom(true)
        builtInZoomControls = true
        displayZoomControls = false
        mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        val defaultUa = userAgentString ?: WebSettings.getDefaultUserAgent(context)
        userAgentString = defaultUa
            .replace("; wv", "")
            .replace(Regex("Version/\\d+\\.\\d+\\s*"), "")
    }
}

private fun WebView.destroySpotifyWebView() {
    stopLoading()
    loadUrl("about:blank")
    (parent as? ViewGroup)?.removeView(this)
    destroy()
}
