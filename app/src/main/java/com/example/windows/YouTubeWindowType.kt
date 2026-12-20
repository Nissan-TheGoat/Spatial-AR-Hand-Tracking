package com.example.windows

import android.content.Context
import android.view.ViewGroup
import com.example.data.WindowConfig
import com.example.data.WindowKind

class YouTubeWindowType : WindowType {
    override val kind: WindowKind = WindowKind.YOUTUBE
    override val displayName: String = "YouTube"
    override val description: String = "Floating video player with autoplay, search & audio"
    override val defaultAspectRatio: Float = 16f / 9f
    override val defaultWidthMeters: Float = 0.96f
    override val supportsAudio: Boolean = true
    override val supportsUrlBar: Boolean = true
    override val defaultTitle: String = "YouTube"
    override val defaultContent: String = "https://m.youtube.com"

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
        isYouTubeMode = true,
        searchUrlTemplate = "https://m.youtube.com/results?search_query=%s",
        callbacks = callbacks,
    )
}
