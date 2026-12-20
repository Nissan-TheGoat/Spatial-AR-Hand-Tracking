package com.example.windows

import android.content.Context
import android.view.ViewGroup
import com.example.data.WindowConfig
import com.example.data.WindowKind

class BrowserWindowType : WindowType {
    override val kind: WindowKind = WindowKind.BROWSER
    override val displayName: String = "Browser"
    override val description: String = "Interactive WebView for any site or web search"
    override val defaultAspectRatio: Float = 16f / 9f
    override val defaultWidthMeters: Float = 0.88f
    override val supportsAudio: Boolean = true
    override val supportsUrlBar: Boolean = true
    override val defaultTitle: String = "Browser"
    override val defaultContent: String = "https://www.wikipedia.org"

    override fun createRenderer(
        context: Context,
        offscreenHost: ViewGroup,
        config: WindowConfig,
        callbacks: WindowCallbacks,
    ): SpatialWindowRenderer = WebViewTextureRenderer(
        context = context,
        offscreenHost = offscreenHost,
        windowId = config.id,
        initialTitle = config.title.ifBlank { defaultTitle },
        initialUrl = config.content.ifBlank { defaultContent },
        isYouTubeMode = false,
        searchUrlTemplate = "https://duckduckgo.com/?q=%s",
        callbacks = callbacks,
    )
}
