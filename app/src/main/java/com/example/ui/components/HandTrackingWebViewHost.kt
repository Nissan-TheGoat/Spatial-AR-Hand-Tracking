package com.example.ui.components

import android.annotation.SuppressLint
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView

private const val TRUSTED_BASE_ORIGIN = "https://airscreens.local/"

@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
fun HandTrackingWebViewHost(
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    BackHandler {
        onExit()
    }

    val htmlContent = remember {
        context.assets.open("spatial_hand_ar.html").bufferedReader().use { it.readText() }
    }

    val webViewRef = remember { arrayOfNulls<WebView>(1) }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef[0]?.let { wv ->
                wv.stopLoading()
                wv.loadUrl("about:blank")
                wv.destroy()
            }
            webViewRef[0] = null
        }
    }

    AndroidView(
        modifier = modifier.fillMaxSize(),
        factory = { ctx ->
            WebView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                setLayerType(View.LAYER_TYPE_HARDWARE, null)
                setBackgroundColor(android.graphics.Color.BLACK)

                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    mediaPlaybackRequiresUserGesture = false
                    allowFileAccess = false
                    allowContentAccess = false
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    cacheMode = WebSettings.LOAD_DEFAULT
                    useWideViewPort = true
                    loadWithOverviewMode = true
                }

                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                addJavascriptInterface(
                    object {
                        @JavascriptInterface
                        fun exitHandTracking() {
                            post { onExit() }
                        }
                    },
                    "AirScreensHost",
                )

                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?,
                    ): Boolean {
                        val scheme = request?.url?.scheme?.lowercase() ?: return true
                        return scheme != "https" && scheme != "http"
                    }
                }

                webChromeClient = object : WebChromeClient() {
                    override fun onPermissionRequest(request: PermissionRequest?) {
                        if (request == null) return
                        val origin = request.origin?.toString().orEmpty()
                        // Only grant camera capture to our bundled trusted origin
                        if (origin.startsWith("https://airscreens.local")) {
                            val granted = request.resources.filter {
                                it == PermissionRequest.RESOURCE_VIDEO_CAPTURE
                            }.toTypedArray()
                            if (granted.isNotEmpty()) {
                                request.grant(granted)
                                return
                            }
                        }
                        request.deny()
                    }
                }

                loadDataWithBaseURL(
                    TRUSTED_BASE_ORIGIN,
                    htmlContent,
                    "text/html",
                    "UTF-8",
                    null,
                )
                webViewRef[0] = this
            }
        },
    )
}
