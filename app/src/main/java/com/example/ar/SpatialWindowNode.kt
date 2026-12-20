package com.example.ar

import android.graphics.SurfaceTexture
import android.view.Surface
import com.example.data.WindowConfig
import com.example.windows.SpatialWindowRenderer
import com.google.android.filament.Engine
import com.google.android.filament.Stream
import com.google.android.filament.Texture
import com.google.ar.core.Anchor
import dev.romainguy.kotlin.math.Float3
import dev.romainguy.kotlin.math.Quaternion
import io.github.sceneview.ar.node.AnchorNode
import io.github.sceneview.loaders.MaterialLoader
import io.github.sceneview.math.Color
import io.github.sceneview.math.Position
import io.github.sceneview.math.Rotation
import io.github.sceneview.math.Size
import io.github.sceneview.node.CubeNode
import io.github.sceneview.node.PlaneNode
import io.github.sceneview.texture.VideoTexture
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * Wraps one ARCore [AnchorNode] with a visionOS / Spatial App inspired floating panel:
 * - Luminous rounded 16:9 content quad fed by a live Filament external [SurfaceTexture]
 * - Delicate frosted glass backing panel for physical thickness & soft shadow
 * - Subtle specular white perimeter rim when focused/aimed (amber when locked)
 * - Iconic floating bottom grab-handle pill bar & dismiss dot underneath the window
 * - Ray-to-quad 2D coordinate intersection for accurate WebView / Clock / Notes touch injection
 */
class SpatialWindowNode(
    private val engine: Engine,
    private val materialLoader: MaterialLoader,
    val configId: String,
    anchor: Anchor,
    initialConfig: WindowConfig,
    val renderer: SpatialWindowRenderer,
) {
    val anchorNode = AnchorNode(engine = engine, anchor = anchor)

    private val surfaceTexture: SurfaceTexture = SurfaceTexture(0).apply {
        detachFromGLContext()
        setDefaultBufferSize(renderer.textureWidth, renderer.textureHeight)
    }
    private val surface = Surface(surfaceTexture)

    private val stream: Stream = Stream.Builder()
        .stream(surfaceTexture)
        .build(engine)

    private val videoTexture: Texture = VideoTexture.Builder()
        .stream(stream)
        .build(engine)

    private val contentMaterial = materialLoader.createVideoInstance(
        videoTexture = videoTexture,
    )

    // Translucent smoke-glass backing plate giving subtle physical depth
    private val bezelMaterial = materialLoader.createColorInstance(
        color = Color(0.11f, 0.12f, 0.15f, 0.72f),
        metallic = 0.08f,
        roughness = 0.48f,
    )

    // Specular white glass rim highlight (turns warm amber when locked)
    private val highlightMaterial = materialLoader.createColorInstance(
        color = Color(0.95f, 0.97f, 1.0f, 0.78f),
        metallic = 0.0f,
        roughness = 0.25f,
    )

    // Iconic visionOS / Spatial App bottom floating grab bar pill
    private val grabBarMaterial = materialLoader.createColorInstance(
        color = Color(0.96f, 0.97f, 1.0f, 0.62f),
        metallic = 0.0f,
        roughness = 0.22f,
    )

    // Subtle dismiss circle next to the grab bar
    private val dismissDotMaterial = materialLoader.createColorInstance(
        color = Color(0.96f, 0.97f, 1.0f, 0.34f),
        metallic = 0.0f,
        roughness = 0.30f,
    )

    private var widthMeters: Float = initialConfig.widthMeters.coerceIn(0.32f, 2.8f)
    private var heightMeters: Float = initialConfig.heightMeters.coerceIn(0.18f, 1.6f)

    private val contentQuad: PlaneNode = PlaneNode(
        engine = engine,
        size = Size(x = widthMeters, y = heightMeters, z = 0f),
        normal = Position(0f, 0f, 1f),
        materialInstance = contentMaterial,
    ).apply {
        name = "window_content_$configId"
        isEditable = false
    }

    // Soft glass slab behind the content quad
    private val shadowBezel: CubeNode = CubeNode(
        engine = engine,
        size = Size(x = widthMeters + 0.022f, y = heightMeters + 0.022f, z = 0.012f),
        center = Position(0f, 0f, -0.010f),
        materialInstance = bezelMaterial,
    ).apply {
        name = "window_bezel_$configId"
    }

    // Delicate luminous rim halo shown when hovered, focused, or locked
    private val highlightFrame: CubeNode = CubeNode(
        engine = engine,
        size = Size(x = widthMeters + 0.032f, y = heightMeters + 0.032f, z = 0.006f),
        center = Position(0f, 0f, -0.015f),
        materialInstance = highlightMaterial,
    ).apply {
        name = "window_highlight_$configId"
        isVisible = false
    }

    // Floating Spatial App bottom grab handle pill positioned just below the window
    private val bottomGrabBar: CubeNode = CubeNode(
        engine = engine,
        size = Size(x = (widthMeters * 0.28f).coerceIn(0.14f, 0.30f), y = 0.012f, z = 0.010f),
        center = Position(0f, -(heightMeters * 0.5f) - 0.042f, 0.002f),
        materialInstance = grabBarMaterial,
    ).apply {
        name = "window_grabbar_$configId"
    }

    // Circular close/dismiss orb beside the grab handle (visual spatial affordance)
    private val bottomDismissDot: CubeNode = CubeNode(
        engine = engine,
        size = Size(x = 0.024f, y = 0.024f, z = 0.010f),
        center = Position(-(widthMeters * 0.14f).coerceIn(-0.15f, -0.07f) - 0.034f, -(heightMeters * 0.5f) - 0.042f, 0.002f),
        materialInstance = dismissDotMaterial,
    ).apply {
        name = "window_dismiss_$configId"
    }

    var currentYawOffsetDeg: Float = initialConfig.yawOffsetDeg
    var isFocused: Boolean = false
        private set
    var isHovered: Boolean = false
        private set
    var isLocked: Boolean = initialConfig.isLocked
        private set
    var windowTitle: String = initialConfig.title
        private set

    init {
        anchorNode.addChildNode(highlightFrame)
        anchorNode.addChildNode(shadowBezel)
        anchorNode.addChildNode(contentQuad)
        anchorNode.addChildNode(bottomGrabBar)
        anchorNode.addChildNode(bottomDismissDot)
        renderer.bindSurface(surface)
    }

    fun getWidth(): Float = widthMeters
    fun getHeight(): Float = heightMeters

    fun containsNodeName(nodeName: String?): Boolean {
        if (nodeName == null) return false
        return nodeName == "window_content_$configId" ||
            nodeName == "window_bezel_$configId" ||
            nodeName == "window_highlight_$configId" ||
            nodeName == "window_grabbar_$configId" ||
            nodeName == "window_dismiss_$configId"
    }

    fun resize(newWidthMeters: Float) {
        val aspect = if (heightMeters > 0.01f) widthMeters / heightMeters else (16f / 9f)
        val clampedW = newWidthMeters.coerceIn(0.35f, 2.8f)
        val clampedH = clampedW / aspect
        val scaleX = clampedW / widthMeters
        val scaleY = clampedH / heightMeters
        contentQuad.scale = Position(scaleX, scaleY, 1f)
        shadowBezel.scale = Position(scaleX, scaleY, 1f)
        highlightFrame.scale = Position(scaleX, scaleY, 1f)

        // Keep floating grab bar & dismiss dot anchored neatly beneath resized panel
        val offsetY = -(clampedH * 0.5f) - 0.042f
        val barHalf = ((widthMeters * 0.28f).coerceIn(0.14f, 0.30f) * scaleX.coerceIn(0.75f, 1.35f)) * 0.5f
        bottomGrabBar.scale = Position(scaleX.coerceIn(0.75f, 1.35f), 1f, 1f)
        bottomGrabBar.position = Position(0f, offsetY, 0.002f)
        bottomDismissDot.position = Position(-barHalf - 0.034f, offsetY, 0.002f)
    }

    fun getEffectiveWidthMeters(): Float = widthMeters * contentQuad.scale.x
    fun getEffectiveHeightMeters(): Float = heightMeters * contentQuad.scale.y

    fun setRotationYawDegrees(yawDeg: Float) {
        currentYawOffsetDeg = yawDeg
        anchorNode.rotation = Rotation(x = 0f, y = yawDeg, z = 0f)
    }

    fun faceCameraHorizontally(cameraWorldPos: Float3, additionalYawDeg: Float = 0f) {
        val nodePos = anchorNode.worldPosition
        val dx = cameraWorldPos.x - nodePos.x
        val dz = cameraWorldPos.z - nodePos.z
        val yawRad = atan2(dx, dz)
        val yawDeg = Math.toDegrees(yawRad.toDouble()).toFloat() + additionalYawDeg
        currentYawOffsetDeg = yawDeg
        anchorNode.rotation = Rotation(x = 0f, y = yawDeg, z = 0f)
    }

    fun alignToPlaneNormal(normal: Float3, cameraWorldPos: Float3) {
        val nLen = sqrt(normal.x * normal.x + normal.y * normal.y + normal.z * normal.z)
        if (nLen < 1e-4f) return
        val nx = normal.x / nLen
        val ny = normal.y / nLen
        val nz = normal.z / nLen

        if (kotlin.math.abs(ny) < 0.55f) {
            val yawDeg = Math.toDegrees(atan2(nx.toDouble(), nz.toDouble())).toFloat()
            currentYawOffsetDeg = yawDeg
            anchorNode.rotation = Rotation(x = 0f, y = yawDeg, z = 0f)
        } else {
            val nodePos = anchorNode.worldPosition
            val dx = cameraWorldPos.x - nodePos.x
            val dz = cameraWorldPos.z - nodePos.z
            val yawDeg = Math.toDegrees(atan2(dx.toDouble(), dz.toDouble())).toFloat()
            currentYawOffsetDeg = yawDeg
            val pitchDeg = if (ny > 0f) -90f else 90f
            anchorNode.rotation = Rotation(x = pitchDeg, y = yawDeg, z = 0f)
        }
    }

    fun replaceAnchor(newAnchor: Anchor, keepRotation: Boolean = true) {
        val savedRot = anchorNode.rotation
        val old = anchorNode.anchor
        anchorNode.anchor = newAnchor
        try {
            old?.detach()
        } catch (_: Throwable) {
        }
        if (keepRotation) {
            anchorNode.rotation = savedRot
        }
    }

    fun updateVisualState(
        title: String = windowTitle,
        focused: Boolean = isFocused,
        hovered: Boolean = isHovered,
        locked: Boolean = isLocked,
    ) {
        windowTitle = title
        isFocused = focused
        isHovered = hovered
        isLocked = locked

        highlightFrame.isVisible = focused || hovered || locked
        when {
            locked -> {
                highlightMaterial.setParameter("baseColorFactor", 0.99f, 0.83f, 0.30f, 0.88f)
                grabBarMaterial.setParameter("baseColorFactor", 0.99f, 0.83f, 0.30f, 0.80f)
            }
            focused -> {
                // Luminous visionOS white specular focus rim
                highlightMaterial.setParameter("baseColorFactor", 0.97f, 0.98f, 1.0f, 0.88f)
                grabBarMaterial.setParameter("baseColorFactor", 1.0f, 1.0f, 1.0f, 0.92f)
            }
            hovered -> {
                highlightMaterial.setParameter("baseColorFactor", 0.92f, 0.95f, 1.0f, 0.56f)
                grabBarMaterial.setParameter("baseColorFactor", 0.96f, 0.97f, 1.0f, 0.72f)
            }
            else -> {
                grabBarMaterial.setParameter("baseColorFactor", 0.96f, 0.97f, 1.0f, 0.42f)
            }
        }
        renderer.setVisualState(title, focused, hovered, locked)
    }

    fun intersectRayWorld(rayOrigin: Float3, rayDir: Float3): Pair<Pair<Float, Float>, Float>? {
        val qWorld = contentQuad.worldQuaternion
        val center = contentQuad.worldPosition

        val right = rotateVec(qWorld, Float3(1f, 0f, 0f))
        val up = rotateVec(qWorld, Float3(0f, 1f, 0f))
        val normal = rotateVec(qWorld, Float3(0f, 0f, 1f))

        val denom = dot(normal, rayDir)
        if (kotlin.math.abs(denom) < 1e-5f) return null

        val oc = Float3(center.x - rayOrigin.x, center.y - rayOrigin.y, center.z - rayOrigin.z)
        val t = dot(oc, normal) / denom
        if (t <= 0.05f || t > 12f) return null

        val hit = Float3(
            rayOrigin.x + rayDir.x * t,
            rayOrigin.y + rayDir.y * t,
            rayOrigin.z + rayDir.z * t,
        )
        val local = Float3(hit.x - center.x, hit.y - center.y, hit.z - center.z)
        val halfW = getEffectiveWidthMeters() * 0.5f
        val halfH = getEffectiveHeightMeters() * 0.5f

        val lx = dot(local, right)
        val ly = dot(local, up)

        if (lx < -halfW || lx > halfW || ly < -halfH || ly > halfH) return null

        val u = ((lx + halfW) / (2f * halfW)).coerceIn(0f, 1f)
        val v = ((halfH - ly) / (2f * halfH)).coerceIn(0f, 1f)
        return (u to v) to t
    }

    private fun dot(a: Float3, b: Float3): Float = a.x * b.x + a.y * b.y + a.z * b.z

    private fun rotateVec(q: Quaternion, v: Float3): Float3 {
        val qx = q.x
        val qy = q.y
        val qz = q.z
        val qw = q.w
        val ix = qw * v.x + qy * v.z - qz * v.y
        val iy = qw * v.y + qz * v.x - qx * v.z
        val iz = qw * v.z + qx * v.y - qy * v.x
        val iw = -qx * v.x - qy * v.y - qz * v.z
        return Float3(
            ix * qw + iw * -qx + iy * -qz - iz * -qy,
            iy * qw + iw * -qy + iz * -qx - ix * -qz,
            iz * qw + iw * -qz + ix * -qy - iy * -qx,
        )
    }

    fun release() {
        renderer.release()
        try {
            anchorNode.anchor?.detach()
        } catch (_: Throwable) {
        }
        try {
            surface.release()
            surfaceTexture.release()
        } catch (_: Throwable) {
        }
        try {
            engine.destroyStream(stream)
            engine.destroyTexture(videoTexture)
            engine.destroyMaterialInstance(contentMaterial)
            engine.destroyMaterialInstance(bezelMaterial)
            engine.destroyMaterialInstance(highlightMaterial)
            engine.destroyMaterialInstance(grabBarMaterial)
            engine.destroyMaterialInstance(dismissDotMaterial)
        } catch (_: Throwable) {
        }
    }
}
