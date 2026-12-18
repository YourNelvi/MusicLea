package com.musiclea.app.ui.session

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.musiclea.app.data.engine.NetscapeCookieConverter
import com.musiclea.app.domain.session.WebLoginConfig
import kotlinx.coroutines.delay

/**
 * Full-screen dialog hosting a WebView so the user can sign in on [config]'s official page
 * and have the resulting session cookies exported in Netscape format.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebLoginDialog(
    config: WebLoginConfig,
    onCookiesCaptured: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val latestOnCaptured by rememberUpdatedState(onCookiesCaptured)
    var isLoading by remember { mutableStateOf(true) }
    var captured by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    fun tryCaptureCookies() {
        if (captured) return
        val cookieManager = CookieManager.getInstance()
        val headers = config.cookieUrls.map { cookieManager.getCookie(it) }
        if (!NetscapeCookieConverter.hasRequiredCookies(headers, config.requiredCookieNames)) {
            return
        }
        cookieManager.flush()
        val refreshedHeaders = config.cookieUrls.map { cookieManager.getCookie(it) }
        val netscapeJar = NetscapeCookieConverter.toNetscapeJar(
            domain = config.cookieDomain,
            headers = refreshedHeaders,
        ) ?: return
        captured = true
        clearWebViewCookies(cookieManager)
        latestOnCaptured(netscapeJar)
    }

    // Instagram submits login over XHR/SPA transitions, so poll CookieManager gently in
    // addition to onPageFinished to catch the session cookie as soon as it is written.
    LaunchedEffect(config.storeId) {
        while (!captured) {
            delay(700L)
            tryCaptureCookies()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            clearWebViewCookies(CookieManager.getInstance())
            webViewRef?.apply {
                stopLoading()
                clearHistory()
                destroy()
            }
            webViewRef = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Iniciar sesión en ${config.storeId.displayName}",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 8.dp),
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Cerrar",
                        )
                    }
                }

                if (isLoading) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                Box(modifier = Modifier.weight(1f)) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { context ->
                            val cookieManager = CookieManager.getInstance()
                            clearWebViewCookies(cookieManager)
                            cookieManager.setAcceptCookie(true)

                            WebView(context).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                )
                                cookieManager.setAcceptThirdPartyCookies(this, true)
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.userAgentString =
                                    settings.userAgentString.replace("; wv)", ")")
                                webChromeClient = WebChromeClient()
                                webViewClient = object : WebViewClient() {
                                    override fun onPageStarted(
                                        view: WebView?,
                                        url: String?,
                                        favicon: Bitmap?,
                                    ) {
                                        isLoading = true
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        isLoading = false
                                        tryCaptureCookies()
                                    }
                                }
                                webViewRef = this
                                loadUrl(config.loginUrl)
                            }
                        },
                    )
                }
            }
        }
    }
}

private fun clearWebViewCookies(cookieManager: CookieManager) {
    cookieManager.removeAllCookies(null)
    cookieManager.flush()
}
