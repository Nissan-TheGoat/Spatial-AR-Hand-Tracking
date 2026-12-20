package com.example.windows

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.RectF
import android.graphics.Shader
import android.text.StaticLayout
import android.text.TextPaint
import android.view.MotionEvent
import android.view.Surface
import android.view.ViewGroup
import com.example.data.WindowConfig
import com.example.data.WindowKind

class NotesWindowType : WindowType {
    override val kind: WindowKind = WindowKind.NOTES
    override val displayName: String = "Notes"
    override val description: String = "Frosted glass notes saved locally on device"
    override val defaultAspectRatio: Float = 16f / 9f
    override val defaultWidthMeters: Float = 0.78f
    override val supportsAudio: Boolean = false
    override val supportsUrlBar: Boolean = false
    override val defaultTitle: String = "Notes"
    override val defaultContent: String =
        "Living Room Ideas\n\n• Pin YouTube cinema screen above the sofa\n• Keep a floating clock to the right\n• Dim passthrough lighting for movie night"

    override fun createRenderer(
        context: Context,
        offscreenHost: ViewGroup,
        config: WindowConfig,
        callbacks: WindowCallbacks,
    ): SpatialWindowRenderer = NotesWindowRenderer(
        windowId = config.id,
        initialTitle = config.title.ifBlank { defaultTitle },
        initialNote = config.content.ifBlank { defaultContent },
        callbacks = callbacks,
    )
}

private class NotesWindowRenderer(
    override val windowId: String,
    initialTitle: String,
    initialNote: String,
    private val callbacks: WindowCallbacks,
    override val textureWidth: Int = 1024,
    override val textureHeight: Int = 576,
) : SpatialWindowRenderer {

    private var surface: Surface? = null
    private var released = false
    private var title = initialTitle
    private var noteText = initialNote
    private var focused = false
    private var hovered = false
    private var locked = false

    private val fullRect = RectF(0f, 0f, textureWidth.toFloat(), textureHeight.toFloat())
    private val clipPath = Path().apply {
        addRoundRect(fullRect, 48f, 48f, Path.Direction.CW)
    }

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f,
            0f,
            textureWidth.toFloat(),
            textureHeight.toFloat(),
            Color.parseColor("#C82D303A"),
            Color.parseColor("#D41A1C23"),
            Shader.TileMode.CLAMP,
        )
    }
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f,
            0f,
            0f,
            textureHeight * 0.42f,
            Color.parseColor("#22FFFFFF"),
            Color.parseColor("#00FFFFFF"),
            Shader.TileMode.CLAMP,
        )
    }
    private val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#24FFFFFF")
        strokeWidth = 1.5f
    }
    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFFFFF")
        textSize = 28f
        isFakeBoldText = true
    }
    private val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#99FFFFFF")
        textSize = 20f
    }
    private val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F1F5F9")
        textSize = 31f
    }
    private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#2AFFFFFF")
    }
    private val pillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFFFFF")
        textSize = 20f
        isFakeBoldText = true
        textAlign = Paint.Align.CENTER
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }

    override fun bindSurface(surface: Surface) {
        this.surface = surface
        renderFrame()
    }

    override fun renderFrame() {
        val target = surface ?: return
        if (released || !target.isValid) return
        val canvas: Canvas = try {
            target.lockHardwareCanvas()
        } catch (_: Throwable) {
            return
        }
        try {
            canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
            canvas.save()
            canvas.clipPath(clipPath)
            canvas.drawRect(fullRect, bgPaint)
            canvas.drawRect(fullRect, sheenPaint)

            // Clean frosted header
            canvas.drawText(title.take(30), 50f, 58f, titlePaint)
            val editPill = RectF(textureWidth - 156f, 24f, textureWidth - 36f, 68f)
            canvas.drawRoundRect(editPill, 22f, 22f, pillPaint)
            canvas.drawText("Edit", editPill.centerX(), editPill.centerY() + 7f, pillTextPaint)
            canvas.drawLine(44f, 88f, textureWidth - 44f, 88f, dividerPaint)

            canvas.save()
            canvas.translate(50f, 118f)
            val displayText = noteText.ifBlank { "Tap anywhere on this note to write…" }
            val layout = StaticLayout.Builder.obtain(
                displayText,
                0,
                displayText.length,
                bodyPaint,
                textureWidth - 100,
            )
                .setLineSpacing(12f, 1.12f)
                .setMaxLines(9)
                .build()
            layout.draw(canvas)
            canvas.restore()

            val words = noteText.trim().split(Regex("\\s+")).count { it.isNotBlank() }
            canvas.drawText("$words words · Saved locally", 50f, textureHeight - 30f, metaPaint)

            borderPaint.color = when {
                locked -> Color.parseColor("#CCFCD34D")
                focused -> Color.parseColor("#DDFFFFFF")
                hovered -> Color.parseColor("#99FFFFFF")
                else -> Color.parseColor("#59FFFFFF")
            }
            borderPaint.strokeWidth = if (focused) 5f else if (hovered) 3.5f else 2.5f
            canvas.drawRoundRect(
                RectF(2f, 2f, textureWidth - 2f, textureHeight - 2f),
                48f,
                48f,
                borderPaint,
            )

            canvas.restore()
        } catch (_: Throwable) {
        } finally {
            try {
                target.unlockCanvasAndPost(canvas)
            } catch (_: Throwable) {
            }
        }
    }

    override fun dispatchTouch(
        xNorm: Float,
        yNorm: Float,
        action: Int,
        downTime: Long,
        eventTime: Long,
    ) {
        if (action == MotionEvent.ACTION_UP) {
            callbacks.onEditNoteRequested(windowId)
        }
    }

    override fun injectText(text: String, submit: Boolean) {
        noteText = text
        callbacks.onUrlOrContentChanged(windowId, text)
        renderFrame()
    }

    override fun updateContent(content: String) {
        noteText = content
        renderFrame()
    }

    override fun setVolume(volume: Float, muted: Boolean) = Unit

    override fun setVisualState(title: String, focused: Boolean, hovered: Boolean, locked: Boolean) {
        if (title.isNotBlank()) this.title = title
        this.focused = focused
        this.hovered = hovered
        this.locked = locked
        renderFrame()
    }

    override fun goBack() = Unit
    override fun reload() { renderFrame() }
    override fun onPause() = Unit
    override fun onResume() { renderFrame() }

    override fun release() {
        released = true
        surface = null
    }
}
