package com.example.windows

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.RectF
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.Surface
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import com.example.data.WindowConfig
import org.json.JSONObject
import java.net.URLEncoder
import kotlin.math.max
import kotlin.math.min

/**
 * Renders a real interactive Android WebView into a Filament/SceneView SurfaceTexture
 * using Canvas.lockHardwareCanvas() with a glassmorphic rounded-rectangle bezel and header.
 */
@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
class WebViewTextureRenderer(
    private val context: Context,
    private val offscreenHost: ViewGroup,
    override val windowId: String,
    initialTitle: String,
    initialUrl: String,
    private val isYouTubeMode: Boolean,
    private val searchUrlTemplate: String,
    private val callbacks: WindowCallbacks,
    override val textureWidth: Int = 1024,
    override val textureHeight: Int = 576,
) : SpatialWindowRenderer {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val headerHeightPx = 56f
    private val cornerRadiusPx = 42f

    private val webWidth = textureWidth
    private val webHeight = (textureHeight - headerHeightPx).toInt().coerceAtLeast(320)

    private var boundSurface: Surface? = null
    private var isReleased = false
    private var isPaused = false

    private var windowTitle = initialTitle
    private var currentUrl = sanitizeOrSearchUrl(initialUrl, isYouTubeMode, searchUrlTemplate)
    private var volume = 0.8f
    private var isMuted = false
    private var isFocused = false
    private var isHovered = false
    private var isLocked = false
    private var loadingProgress = 0

    // Offscreen container holds the WebView (and fullscreen custom video view when active)
    private val container: FrameLayout = FrameLayout(context).apply {
        layoutParams = FrameLayout.LayoutParams(webWidth, webHeight)
        setBackgroundColor(Color.parseColor("#14161B"))
    }

    private var fullscreenCustomView: View? = null
    private var fullscreenCallback: WebChromeClient.CustomViewCallback? = null

    private val webView: WebView = WebView(context).apply {
        layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
        setLayerType(View.LAYER_TYPE_HARDWARE, null)
        setBackgroundColor(Color.parseColor("#14161B"))
        isFocusable = true
        isFocusableInTouchMode = true

        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            mediaPlaybackRequiresUserGesture = false
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = false
            displayZoomControls = false
            setSupportZoom(false)
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            cacheMode = WebSettings.LOAD_DEFAULT
            userAgentString = settings.userAgentString + " AirScreensAR/1.0"
        }

        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

        addJavascriptInterface(InputBridge(), "AirScreensBridge")

        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?,
            ): Boolean {
                val uri = request?.url ?: return false
                val scheme = uri.scheme?.lowercase() ?: return false
                // Only allow safe http/https navigation inside the floating window
                return scheme != "http" && scheme != "https"
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                if (!url.isNullOrBlank() && !url.startsWith("data:")) {
                    currentUrl = url
                    callbacks.onUrlOrContentChanged(this@WebViewTextureRenderer.windowId, url)
                }
                injectInputObserver()
                applyAudioSettingsJs()
                scheduleDrawNow()
            }
        }

        webChromeClient = object : WebChromeClient() {
            override fun onReceivedTitle(view: WebView?, title: String?) {
                super.onReceivedTitle(view, title)
                if (!title.isNullOrBlank() && title != "about:blank") {
                    windowTitle = title.take(36)
                    callbacks.onTitleChanged(this@WebViewTextureRenderer.windowId, windowTitle)
                }
            }

            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                super.onProgressChanged(view, newProgress)
                loadingProgress = newProgress
                if (newProgress == 100) {
                    applyAudioSettingsJs()
                }
            }

            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                if (view == null) return
                fullscreenCustomView?.let { container.removeView(it) }
                fullscreenCustomView = view
                fullscreenCallback = callback
                container.addView(
                    view,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    ),
                )
                scheduleDrawNow()
            }

            override fun onHideCustomView() {
                fullscreenCustomView?.let { container.removeView(it) }
                fullscreenCustomView = null
                fullscreenCallback?.onCustomViewHidden()
                fullscreenCallback = null
                scheduleDrawNow()
            }

            override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean = true
        }
    }

    // Reusable drawing paints (avoid allocations inside the frame loop)
    private val clipPath = Path()
    private val fullRect = RectF(0f, 0f, textureWidth.toFloat(), textureHeight.toFloat())
    private val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E616181F")
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F8FAFC")
        textSize = 19f
        isFakeBoldText = true
    }
    private val urlPillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#2BFFFFFF")
    }
    private val urlTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#DCE2EA")
        textSize = 15f
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F8FAFC")
        strokeWidth = 3f
    }

    private var frameCounter = 0

    // Frame timer loop ensures live video, CSS animations, and scrolling stay fluid (~24 fps target)
    private val drawRunnable = object : Runnable {
        override fun run() {
            if (isReleased || isPaused) return
            renderFrame()
            frameCounter++
            if (frameCounter % 48 == 0) {
                applyAudioSettingsJs()
            }
            mainHandler.postDelayed(this, 42L)
        }
    }

    init {
        clipPath.addRoundRect(fullRect, cornerRadiusPx, cornerRadiusPx, Path.Direction.CW)
        headerPaint.shader = LinearGradient(
            0f,
            0f,
            0f,
            headerHeightPx,
            Color.parseColor("#E632353E"),
            Color.parseColor("#E621232A"),
            Shader.TileMode.CLAMP,
        )

        mainHandler.post {
            if (!isReleased) {
                container.addView(webView)
                offscreenHost.addView(container)
                measureAndLayoutContainer()
                loadResolvedTarget(initialUrl)
                mainHandler.postDelayed(drawRunnable, 60L)
            }
        }
    }

    private fun measureAndLayoutContainer() {
        val wSpec = View.MeasureSpec.makeMeasureSpec(webWidth, View.MeasureSpec.EXACTLY)
        val hSpec = View.MeasureSpec.makeMeasureSpec(webHeight, View.MeasureSpec.EXACTLY)
        container.measure(wSpec, hSpec)
        container.layout(0, 0, webWidth, webHeight)
    }

    override fun bindSurface(surface: Surface) {
        boundSurface = surface
        scheduleDrawNow()
    }

    override fun renderFrame() {
        if (isReleased) return
        val surface = boundSurface ?: return
        if (!surface.isValid) return
        val canvas: Canvas = try {
            surface.lockHardwareCanvas()
        } catch (_: Throwable) {
            return
        }
        try {
            canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
            canvas.save()
            canvas.clipPath(clipPath)

            // Base fill
            canvas.drawRect(fullRect, bgPaint)

            // Draw live WebView / fullscreen video into region below title bar
            canvas.save()
            canvas.translate(0f, headerHeightPx)
            if (container.width != webWidth || container.height != webHeight) {
                measureAndLayoutContainer()
            }
            container.draw(canvas)
            canvas.restore()

            // Frosted glass top title bar with centered URL/search pill
            canvas.drawRect(0f, 0f, textureWidth.toFloat(), headerHeightPx, headerPaint)
            drawWindowHeader(canvas)

            // Loading progress hairline
            if (loadingProgress in 1..99) {
                val endX = textureWidth * (loadingProgress / 100f)
                canvas.drawLine(0f, headerHeightPx - 1.5f, endX, headerHeightPx - 1.5f, progressPaint)
            }

            // Delicate specular white glass rim highlight
            borderPaint.color = when {
                isLocked -> Color.parseColor("#CCFCD34D")
                isFocused -> Color.parseColor("#E6FFFFFF")
                isHovered -> Color.parseColor("#A6FFFFFF")
                else -> Color.parseColor("#59FFFFFF")
            }
            borderPaint.strokeWidth = if (isFocused) 5f else if (isHovered) 3.5f else 2.5f
            canvas.drawRoundRect(
                RectF(2f, 2f, textureWidth - 2f, textureHeight - 2f),
                cornerRadiusPx,
                cornerRadiusPx,
                borderPaint,
            )

            canvas.restore()
        } catch (_: Throwable) {
            // Prevent surface detachment race from crashing AR loop
        } finally {
            try {
                surface.unlockCanvasAndPost(canvas)
            } catch (_: Throwable) {
            }
        }
    }

    private fun drawWindowHeader(canvas: Canvas) {
        // Brand accent dot
        dotPaint.color = if (isYouTubeMode) Color.parseColor("#FF4D6A") else Color.parseColor("#38BDF8")
        canvas.drawCircle(26f, headerHeightPx / 2f, 7f, dotPaint)

        val shortTitle = windowTitle.take(18)
        canvas.drawText(shortTitle, 44f, headerHeightPx / 2f + 7f, titlePaint)

        // Interactive URL / Search pill inside the 3D window header
        val pillLeft = 260f
        val pillRight = textureWidth - 110f
        val pillRect = RectF(pillLeft, 10f, pillRight, headerHeightPx - 10f)
        canvas.drawRoundRect(pillRect, 17f, 17f, urlPillPaint)

        val displayUrl = currentUrl
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
            .take(56)
            .ifBlank { if (isYouTubeMode) "Search YouTube or paste URL…" else "Enter URL or search…" }
        canvas.drawText(displayUrl, pillLeft + 18f, headerHeightPx / 2f + 5.5f, urlTextPaint)

        // Mute / audio indicator badge on right
        dotPaint.color = if (isMuted) Color.parseColor("#475569") else Color.parseColor("#34D399")
        canvas.drawCircle(textureWidth - 70f, headerHeightPx / 2f, 6f, dotPaint)
        canvas.drawText(
            if (isMuted) "MUTE" else "${(volume * 100).toInt()}%",
            textureWidth - 58f,
            headerHeightPx / 2f + 5f,
            urlTextPaint,
        )
    }

    override fun dispatchTouch(
        xNorm: Float,
        yNorm: Float,
        action: Int,
        downTime: Long,
        eventTime: Long,
    ) {
        if (isReleased) return
        val px = xNorm.coerceIn(0f, 1f) * textureWidth
        val py = yNorm.coerceIn(0f, 1f) * textureHeight

        mainHandler.post {
            if (isReleased) return@post
            // Tapping the URL/Search pill inside the header opens the native keyboard URL bar
            if (py <= headerHeightPx) {
                if (action == MotionEvent.ACTION_UP) {
                    if (px in 240f..(textureWidth - 100f)) {
                        callbacks.onOpenUrlBarRequested(windowId)
                    } else if (px >= textureWidth - 100f) {
                        isMuted = !isMuted
                        applyAudioSettingsJs()
                        scheduleDrawNow()
                    }
                }
                return@post
            }

            val webY = (py - headerHeightPx).coerceIn(0f, webHeight.toFloat())
            val targetView: View = fullscreenCustomView ?: webView
            val event = MotionEvent.obtain(
                downTime,
                if (eventTime <= 0L) SystemClock.uptimeMillis() else eventTime,
                action,
                px,
                webY,
                0,
            )
            try {
                targetView.dispatchTouchEvent(event)
            } finally {
                event.recycle()
            }
            scheduleDrawNow()
        }
    }

    override fun injectText(text: String, submit: Boolean) {
        if (isReleased) return
        val quoted = JSONObject.quote(text)
        val submitJs = if (submit) {
            """
            if (el.form) { el.form.submit(); }
            else {
              el.dispatchEvent(new KeyboardEvent('keydown', {key:'Enter', code:'Enter', keyCode:13, bubbles:true}));
              el.dispatchEvent(new KeyboardEvent('keyup', {key:'Enter', code:'Enter', keyCode:13, bubbles:true}));
            }
            """.trimIndent()
        } else ""

        val js = """
            (function() {
              var el = document.activeElement;
              if (!el || (el.tagName !== 'INPUT' && el.tagName !== 'TEXTAREA' && !el.isContentEditable)) {
                el = document.querySelector('input[type="search"], input[type="text"], textarea');
              }
              if (el) {
                el.focus();
                if (el.isContentEditable) {
                  el.innerText = $quoted;
                } else {
                  var setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value');
                  if (setter && setter.set) setter.set.call(el, $quoted);
                  else el.value = $quoted;
                }
                el.dispatchEvent(new Event('input', { bubbles: true }));
                el.dispatchEvent(new Event('change', { bubbles: true }));
                $submitJs
              }
            })();
        """.trimIndent()

        mainHandler.post {
            if (!isReleased) webView.evaluateJavascript(js, null)
        }
    }

    override fun updateContent(content: String) {
        mainHandler.post {
            if (!isReleased) {
                loadResolvedTarget(content)
            }
        }
    }

    private fun loadResolvedTarget(raw: String) {
        val trimmed = raw.trim()
        if (isYouTubeMode) {
            val videoId = extractYouTubeVideoId(trimmed)
            if (videoId != null) {
                currentUrl = "https://www.youtube.com/watch?v=$videoId"
                // Load YouTube IFrame Player API wrapper for seamless autoplay + volume/mute API
                val html = buildYouTubeIFrameHtml(videoId)
                webView.loadDataWithBaseURL(
                    "https://www.youtube-nocookie.com",
                    html,
                    "text/html",
                    "UTF-8",
                    null,
                )
                return
            }
        }
        val resolved = sanitizeOrSearchUrl(trimmed, isYouTubeMode, searchUrlTemplate)
        currentUrl = resolved
        webView.loadUrl(resolved)
    }

    override fun setVolume(volume: Float, muted: Boolean) {
        this.volume = min(1f, max(0f, volume))
        this.isMuted = muted
        mainHandler.post { applyAudioSettingsJs() }
    }

    override fun setVisualState(title: String, focused: Boolean, hovered: Boolean, locked: Boolean) {
        if (title.isNotBlank()) this.windowTitle = title
        this.isFocused = focused
        this.isHovered = hovered
        this.isLocked = locked
        scheduleDrawNow()
    }

    override fun goBack() {
        mainHandler.post {
            if (!isReleased && webView.canGoBack()) {
                webView.goBack()
            }
        }
    }

    override fun reload() {
        mainHandler.post {
            if (!isReleased) webView.reload()
        }
    }

    override fun onPause() {
        isPaused = true
        mainHandler.removeCallbacks(drawRunnable)
        mainHandler.post {
            if (!isReleased) {
                webView.onPause()
            }
        }
    }

    override fun onResume() {
        isPaused = false
        mainHandler.post {
            if (!isReleased) {
                webView.onResume()
                mainHandler.removeCallbacks(drawRunnable)
                mainHandler.postDelayed(drawRunnable, 40L)
            }
        }
    }

    override fun release() {
        isReleased = true
        mainHandler.removeCallbacks(drawRunnable)
        mainHandler.post {
            try {
                fullscreenCustomView?.let { container.removeView(it) }
                offscreenHost.removeView(container)
                webView.stopLoading()
                webView.loadUrl("about:blank")
                webView.clearHistory()
                webView.removeAllViews()
                webView.destroy()
            } catch (_: Throwable) {
            }
        }
        boundSurface = null
    }

    private fun scheduleDrawNow() {
        if (!isReleased && !isPaused) {
            mainHandler.post { renderFrame() }
        }
    }

    private fun injectInputObserver() {
        val js = """
            (function() {
              if (window.__airScreensObserverInstalled) return;
              window.__airScreensObserverInstalled = true;
              document.addEventListener('focusin', function(e) {
                var t = e.target;
                if (!t) return;
                var tag = (t.tagName || '').toUpperCase();
                if (tag === 'INPUT' || tag === 'TEXTAREA' || t.isContentEditable) {
                  var val = t.isContentEditable ? (t.innerText || '') : (t.value || '');
                  var hint = t.placeholder || t.getAttribute('aria-label') || 'Type here…';
                  try { AirScreensBridge.onInputFocused(val, hint); } catch (err) {}
                }
              }, true);
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    private fun applyAudioSettingsJs() {
        if (isReleased) return
        val v = if (isMuted) 0f else volume
        val m = if (isMuted) "true" else "false"
        val js = """
            (function() {
              var media = document.querySelectorAll('video, audio');
              for (var i = 0; i < media.length; i++) {
                media[i].muted = $m;
                media[i].volume = $v;
              }
              if (window.__ytPlayer && typeof window.__ytPlayer.setVolume === 'function') {
                window.__ytPlayer.setVolume(${(volume * 100).toInt()});
                if ($m) window.__ytPlayer.mute(); else window.__ytPlayer.unMute();
              }
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    private inner class InputBridge {
        @JavascriptInterface
        fun onInputFocused(currentValue: String?, hint: String?) {
            mainHandler.post {
                if (!isReleased) {
                    callbacks.onTextInputRequested(
                        windowId = windowId,
                        currentText = currentValue.orEmpty(),
                        isWebInput = true,
                        hint = hint.orEmpty().ifBlank { "Type into window…" },
                    )
                }
            }
        }
    }

    private fun buildYouTubeIFrameHtml(videoId: String): String {
        val safeId = videoId.filter { it.isLetterOrDigit() || it == '_' || it == '-' }
        return """
            <!DOCTYPE html>
            <html>
            <head>
              <meta name="viewport" content="width=device-width, initial-scale=1.0">
              <style>
                html, body { margin:0; padding:0; width:100%; height:100%; background:#06090F; overflow:hidden; }
                #player { width:100%; height:100%; border:0; }
              </style>
            </head>
            <body>
              <div id="player"></div>
              <script src="https://www.youtube.com/iframe_api"></script>
              <script>
                function onYouTubeIframeAPIReady() {
                  window.__ytPlayer = new YT.Player('player', {
                    videoId: '$safeId',
                    playerVars: {
                      autoplay: 1,
                      playsinline: 1,
                      rel: 0,
                      modestbranding: 1,
                      fs: 1
                    },
                    events: {
                      onReady: function(e) {
                        e.target.setVolume(${(volume * 100).toInt()});
                        ${if (isMuted) "e.target.mute();" else "e.target.unMute();"}
                        e.target.playVideo();
                      }
                    }
                  });
                }
              </script>
            </body>
            </html>
        """.trimIndent()
    }

    companion object {
        fun sanitizeOrSearchUrl(
            raw: String,
            isYouTube: Boolean,
            searchTemplate: String,
        ): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) {
                return if (isYouTube) "https://m.youtube.com" else "https://www.wikipedia.org"
            }
            if (trimmed.startsWith("https://", ignoreCase = true) ||
                trimmed.startsWith("http://", ignoreCase = true)
            ) {
                return trimmed
            }
            // Reject unsafe schemes
            if (trimmed.contains("://") ||
                trimmed.startsWith("javascript:", ignoreCase = true) ||
                trimmed.startsWith("file:", ignoreCase = true) ||
                trimmed.startsWith("content:", ignoreCase = true)
            ) {
                return if (isYouTube) "https://m.youtube.com" else "https://www.wikipedia.org"
            }
            val looksLikeHost = trimmed.contains('.') && !trimmed.contains(' ')
            return if (looksLikeHost) {
                "https://$trimmed"
            } else {
                val encoded = URLEncoder.encode(trimmed, "UTF-8")
                searchTemplate.format(encoded)
            }
        }

        fun extractYouTubeVideoId(url: String): String? {
            val patterns = listOf(
                Regex("youtu\\.be/([A-Za-z0-9_-]{11})"),
                Regex("youtube\\.com/watch\\?.*v=([A-Za-z0-9_-]{11})"),
                Regex("youtube\\.com/embed/([A-Za-z0-9_-]{11})"),
                Regex("youtube\\.com/shorts/([A-Za-z0-9_-]{11})"),
            )
            for (p in patterns) {
                val match = p.find(url)
                if (match != null) return match.groupValues[1]
            }
            return null
        }
    }
}
