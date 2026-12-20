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
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.Surface
import android.view.ViewGroup
import com.example.data.WindowConfig
import com.example.data.WindowKind
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class ClockWindowType : WindowType {
    override val kind: WindowKind = WindowKind.CLOCK
    override val displayName: String = "Clock"
    override val description: String = "Frosted glass clock with sweeping arc & stopwatch"
    override val defaultAspectRatio: Float = 16f / 9f
    override val defaultWidthMeters: Float = 0.72f
    override val supportsAudio: Boolean = false
    override val supportsUrlBar: Boolean = false
    override val defaultTitle: String = "Clock"
    override val defaultContent: String = "clock"

    override fun createRenderer(
        context: Context,
        offscreenHost: ViewGroup,
        config: WindowConfig,
        callbacks: WindowCallbacks,
    ): SpatialWindowRenderer = ClockWindowRenderer(config.id, config.title.ifBlank { defaultTitle })
}

private class ClockWindowRenderer(
    override val windowId: String,
    private var title: String,
    override val textureWidth: Int = 1024,
    override val textureHeight: Int = 576,
) : SpatialWindowRenderer {

    private val handler = Handler(Looper.getMainLooper())
    private var surface: Surface? = null
    private var released = false
    private var paused = false

    private var showStopwatch = false
    private var swRunning = false
    private var swAccumulatedMs = 0L
    private var swStartedAtMs = 0L

    private var focused = false
    private var hovered = false
    private var locked = false

    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
    private val secFmt = DateTimeFormatter.ofPattern("ss", Locale.getDefault())
    private val dateFmt = DateTimeFormatter.ofPattern("EEEE · MMM d", Locale.getDefault())

    private val fullRect = RectF(0f, 0f, textureWidth.toFloat(), textureHeight.toFloat())
    private val clipPath = Path().apply {
        addRoundRect(fullRect, 48f, 48f, Path.Direction.CW)
    }

    // Translucent frosted smoke glass matching visionOS / The Spatial App
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f,
            0f,
            textureWidth.toFloat(),
            textureHeight.toFloat(),
            Color.parseColor("#C22B2D35"),
            Color.parseColor("#D118191F"),
            Shader.TileMode.CLAMP,
        )
    }
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f,
            0f,
            0f,
            textureHeight * 0.45f,
            Color.parseColor("#24FFFFFF"),
            Color.parseColor("#00FFFFFF"),
            Shader.TileMode.CLAMP,
        )
    }
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 5f
        color = Color.parseColor("#26FFFFFF")
    }
    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 7f
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#F8FAFC")
    }
    private val bigTimePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFFFFF")
        textSize = 172f
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        textAlign = Paint.Align.CENTER
    }
    private val secPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#BFFFFFFF")
        textSize = 44f
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }
    private val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CCFFFFFF")
        textSize = 30f
        textAlign = Paint.Align.CENTER
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#99FFFFFF")
        textSize = 22f
    }
    private val chipBgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }

    private val tickRunnable = object : Runnable {
        override fun run() {
            if (released || paused) return
            renderFrame()
            handler.postDelayed(this, if (showStopwatch && swRunning) 60L else 250L)
        }
    }

    override fun bindSurface(surface: Surface) {
        this.surface = surface
        renderFrame()
        handler.removeCallbacks(tickRunnable)
        handler.postDelayed(tickRunnable, 100L)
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

            // Minimal top meta
            canvas.drawText(title, 48f, 58f, labelPaint)
            val tzLabel = ZoneId.systemDefault().id.substringAfterLast('/').replace('_', ' ')
            labelPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText(tzLabel, textureWidth - 48f, 58f, labelPaint)
            labelPaint.textAlign = Paint.Align.LEFT

            // Frosted pill mode selector
            drawModeButton(canvas, RectF(320f, 466f, 502f, 526f), "Clock", !showStopwatch)
            drawModeButton(
                canvas,
                RectF(522f, 466f, 704f, 526f),
                if (showStopwatch && swRunning) "Pause" else "Stopwatch",
                showStopwatch,
            )

            if (!showStopwatch) {
                val now = LocalDateTime.now()
                val sweep = (now.second + now.nano / 1_000_000_000f) / 60f * 360f
                val arcRect = RectF(164f, 92f, textureWidth - 164f, 438f)
                canvas.drawRoundRect(arcRect, 173f, 173f, trackPaint)
                canvas.drawArc(arcRect, -90f, sweep, false, arcPaint)

                canvas.drawText(now.format(timeFmt), textureWidth / 2f - 28f, 304f, bigTimePaint)
                canvas.drawText(":${now.format(secFmt)}", textureWidth / 2f + 220f, 250f, secPaint)
                canvas.drawText(now.format(dateFmt), textureWidth / 2f, 378f, datePaint)
            } else {
                val elapsedMs = swAccumulatedMs + if (swRunning) (System.currentTimeMillis() - swStartedAtMs) else 0L
                val minutes = elapsedMs / 60_000
                val seconds = (elapsedMs / 1_000) % 60
                val tenths = (elapsedMs / 100) % 10
                val display = String.format(Locale.US, "%02d:%02d", minutes, seconds)
                canvas.drawText(display, textureWidth / 2f - 28f, 304f, bigTimePaint)
                canvas.drawText(".$tenths", textureWidth / 2f + 220f, 250f, secPaint)
                canvas.drawText(
                    if (swRunning) "Tap Pause to stop" else "Tap Stopwatch to resume",
                    textureWidth / 2f,
                    378f,
                    datePaint,
                )
                drawModeButton(canvas, RectF(724f, 466f, 868f, 526f), "Reset", false)
            }

            // Crisp visionOS specular hairline border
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

    private fun drawModeButton(canvas: Canvas, rect: RectF, text: String, active: Boolean) {
        chipBgPaint.color = if (active) Color.parseColor("#E6FFFFFF") else Color.parseColor("#28FFFFFF")
        canvas.drawRoundRect(rect, 30f, 30f, chipBgPaint)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (active) Color.parseColor("#111318") else Color.parseColor("#F8FAFC")
            textSize = 21f
            isFakeBoldText = active
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(text, rect.centerX(), rect.centerY() + 7f, p)
    }

    override fun dispatchTouch(
        xNorm: Float,
        yNorm: Float,
        action: Int,
        downTime: Long,
        eventTime: Long,
    ) {
        if (action != MotionEvent.ACTION_UP) return
        val px = xNorm * textureWidth
        val py = yNorm * textureHeight
        if (py in 456f..538f) {
            when {
                px in 310f..512f -> showStopwatch = false
                px in 512f..714f -> {
                    if (!showStopwatch) {
                        showStopwatch = true
                        swRunning = true
                        swStartedAtMs = System.currentTimeMillis()
                    } else if (swRunning) {
                        swAccumulatedMs += System.currentTimeMillis() - swStartedAtMs
                        swRunning = false
                    } else {
                        swRunning = true
                        swStartedAtMs = System.currentTimeMillis()
                    }
                }
                showStopwatch && px in 714f..880f -> {
                    swRunning = false
                    swAccumulatedMs = 0L
                }
            }
            renderFrame()
        }
    }

    override fun injectText(text: String, submit: Boolean) = Unit
    override fun updateContent(content: String) = Unit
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

    override fun onPause() {
        paused = true
        handler.removeCallbacks(tickRunnable)
    }

    override fun onResume() {
        paused = false
        handler.removeCallbacks(tickRunnable)
        handler.post(tickRunnable)
    }

    override fun release() {
        released = true
        handler.removeCallbacks(tickRunnable)
        surface = null
    }
}
