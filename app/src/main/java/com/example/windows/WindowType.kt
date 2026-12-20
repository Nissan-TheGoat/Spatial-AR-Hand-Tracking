package com.example.windows

import android.content.Context
import android.view.Surface
import android.view.ViewGroup
import com.example.data.WindowConfig
import com.example.data.WindowKind

/**
 * Callbacks emitted by a running spatial window renderer to the HUD / ViewModel.
 */
interface WindowCallbacks {
    fun onTitleChanged(windowId: String, title: String)
    fun onUrlOrContentChanged(windowId: String, content: String)
    fun onTextInputRequested(
        windowId: String,
        currentText: String,
        isWebInput: Boolean,
        hint: String,
    )
    fun onEditNoteRequested(windowId: String)
    fun onOpenUrlBarRequested(windowId: String)
}

/**
 * Live surface renderer driving one 3D floating window quad.
 * Subclasses render into the bound Filament SurfaceTexture Surface (via lockHardwareCanvas)
 * and accept ray-casted normalized touch coordinates [0..1].
 */
interface SpatialWindowRenderer {
    val windowId: String
    val textureWidth: Int
    val textureHeight: Int

    fun bindSurface(surface: Surface)
    fun renderFrame()
    fun dispatchTouch(
        xNorm: Float,
        yNorm: Float,
        action: Int,
        downTime: Long,
        eventTime: Long,
    )
    fun injectText(text: String, submit: Boolean)
    fun updateContent(content: String)
    fun setVolume(volume: Float, muted: Boolean)
    fun setVisualState(title: String, focused: Boolean, hovered: Boolean, locked: Boolean)
    fun goBack()
    fun reload()
    fun onPause()
    fun onResume()
    fun release()
}

/**
 * Generic plug-in contract for AirScreens floating windows.
 * Add a new window app by implementing WindowType and registering it in [WindowRegistry].
 */
interface WindowType {
    val kind: WindowKind
    val displayName: String
    val description: String
    val defaultAspectRatio: Float
    val defaultWidthMeters: Float
    val supportsAudio: Boolean
    val supportsUrlBar: Boolean
    val defaultTitle: String
    val defaultContent: String

    fun createRenderer(
        context: Context,
        offscreenHost: ViewGroup,
        config: WindowConfig,
        callbacks: WindowCallbacks,
    ): SpatialWindowRenderer
}
