package com.example.ar

import android.os.SystemClock
import android.view.MotionEvent
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.ActiveTextInputRequest
import com.example.data.SpatialMode
import com.example.data.TrackingQuality
import com.example.data.WindowConfig
import com.example.viewmodel.AirScreensUiState
import com.example.viewmodel.AirScreensViewModel
import com.example.viewmodel.SpatialCommand
import com.example.windows.WindowCallbacks
import com.example.windows.WindowRegistry
import com.google.ar.core.Anchor
import com.google.ar.core.Config
import com.google.ar.core.Frame
import com.google.ar.core.Plane
import com.google.ar.core.Pose
import com.google.ar.core.Session
import com.google.ar.core.TrackingFailureReason
import com.google.ar.core.TrackingState
import dev.romainguy.kotlin.math.Float3
import io.github.sceneview.ar.ARScene
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberMaterialLoader
import io.github.sceneview.rememberModelLoader
import io.github.sceneview.rememberNodes
import io.github.sceneview.rememberRenderer
import io.github.sceneview.rememberScene
import io.github.sceneview.rememberView
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun ArSpatialHost(
    viewModel: AirScreensViewModel,
    uiState: AirScreensUiState,
    savedWindows: List<WindowConfig>,
    showPlaneMesh: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val engine = rememberEngine()
    val modelLoader = rememberModelLoader(engine)
    val materialLoader = rememberMaterialLoader(engine)
    val view = rememberView(engine)
    val scene = rememberScene(engine)
    val renderer = rememberRenderer(engine)
    val childNodes = rememberNodes()

    // Live window nodes keyed by WindowConfig.id
    val windowNodes = remember { mutableStateMapOf<String, SpatialWindowNode>() }

    // Latest ARCore session & frame references for gestures and commands
    var arSession by remember { mutableStateOf<Session?>(null) }
    var latestFrame by remember { mutableStateOf<Frame?>(null) }
    var hostViewGroup by remember { mutableStateOf<FrameLayout?>(null) }
    var viewSize by remember { mutableStateOf(IntSize(1, 1)) }

    // Gesture tracking state for Move (pinch/twist/drag) & Interact (WebView MotionEvent injection)
    val currentUiState by rememberUpdatedState(uiState)
    val currentSavedWindows by rememberUpdatedState(savedWindows)

    var lastDownTime by remember { mutableStateOf(0L) }
    var activeInteractTargetId by remember { mutableStateOf<String?>(null) }
    var lastPinchSpan by remember { mutableStateOf(0f) }
    var lastTwistAngleDeg by remember { mutableStateOf(0f) }
    var lastDragX by remember { mutableStateOf(0f) }
    var lastDragY by remember { mutableStateOf(0f) }
    var lastMoveTimestamp by remember { mutableStateOf(0L) }
    var didAutoRestoreArc by remember { mutableStateOf(false) }

    val windowCallbacks = remember {
        object : WindowCallbacks {
            override fun onTitleChanged(windowId: String, title: String) {
                viewModel.updateWindowTitle(windowId, title)
            }

            override fun onUrlOrContentChanged(windowId: String, content: String) {
                viewModel.updateWindowContent(windowId, content, pushToRenderer = false)
            }

            override fun onTextInputRequested(
                windowId: String,
                currentText: String,
                isWebInput: Boolean,
                hint: String,
            ) {
                viewModel.onWebTextInputRequested(
                    ActiveTextInputRequest(
                        windowId = windowId,
                        currentText = currentText,
                        isWebInput = isWebInput,
                        hint = hint,
                    )
                )
            }

            override fun onEditNoteRequested(windowId: String) {
                viewModel.openNoteEditor(windowId)
            }

            override fun onOpenUrlBarRequested(windowId: String) {
                viewModel.openUrlDialog(windowId)
            }
        }
    }

    fun cameraWorldPos(frame: Frame): Float3 {
        val t = frame.camera.displayOrientedPose.translation
        return Float3(t[0], t[1], t[2])
    }

    fun cameraForward(frame: Frame): Float3 {
        val zAxis = frame.camera.displayOrientedPose.zAxis
        // ARCore camera forward is -Z
        return normalize(Float3(-zAxis[0], -zAxis[1], -zAxis[2]))
    }

    fun screenPointToWorldRay(frame: Frame, screenX: Float, screenY: Float): Pair<Float3, Float3>? {
        if (viewSize.width <= 0 || viewSize.height <= 0) return null
        val ndcX = (2f * screenX / viewSize.width) - 1f
        val ndcY = 1f - (2f * screenY / viewSize.height)

        val proj = FloatArray(16)
        val viewMat = FloatArray(16)
        frame.camera.getProjectionMatrix(proj, 0, 0.1f, 30f)
        frame.camera.getViewMatrix(viewMat, 0)

        // Invert projection diagonal for view-space ray direction (perspective matrix)
        val fx = proj[0]
        val fy = proj[5]
        if (kotlin.math.abs(fx) < 1e-4f || kotlin.math.abs(fy) < 1e-4f) return null

        val vx = (ndcX + proj[8]) / fx
        val vy = (ndcY + proj[9]) / fy
        val vz = -1f

        // Rotate view-space ray by transpose of view rotation (camera-to-world)
        val wx = viewMat[0] * vx + viewMat[1] * vy + viewMat[2] * vz
        val wy = viewMat[4] * vx + viewMat[5] * vy + viewMat[6] * vz
        val wz = viewMat[8] * vx + viewMat[9] * vy + viewMat[10] * vz
        val origin = cameraWorldPos(frame)
        return origin to normalize(Float3(wx, wy, wz))
    }

    fun findHitWindow(rayOrigin: Float3, rayDir: Float3): Triple<SpatialWindowNode, Float, Float>? {
        var bestNode: SpatialWindowNode? = null
        var bestU = 0f
        var bestV = 0f
        var bestDist = Float.MAX_VALUE

        for (node in windowNodes.values) {
            val hit = node.intersectRayWorld(rayOrigin, rayDir) ?: continue
            val (uv, dist) = hit
            if (dist < bestDist) {
                bestDist = dist
                bestNode = node
                bestU = uv.first
                bestV = uv.second
            }
        }
        return bestNode?.let { Triple(it, bestU, bestV) }
    }

    fun spawnWindowNode(config: WindowConfig, anchor: Anchor, alignNormal: Float3? = null) {
        val offscreen = hostViewGroup ?: return
        val frame = latestFrame
        val spec = WindowRegistry.get(config.kind)

        // Remove any previous instance with same id
        windowNodes.remove(config.id)?.let { old ->
            childNodes.remove(old.anchorNode)
            old.release()
        }

        val windowRenderer = spec.createRenderer(
            context = context,
            offscreenHost = offscreen,
            config = config,
            callbacks = windowCallbacks,
        )
        windowRenderer.setVolume(config.volume, config.isMuted)

        val spatialNode = SpatialWindowNode(
            engine = engine,
            materialLoader = materialLoader,
            configId = config.id,
            anchor = anchor,
            initialConfig = config,
            renderer = windowRenderer,
        )

        if (frame != null) {
            val camPos = cameraWorldPos(frame)
            if (alignNormal != null) {
                spatialNode.alignToPlaneNormal(alignNormal, camPos)
            } else {
                spatialNode.faceCameraHorizontally(camPos)
            }
        }

        spatialNode.updateVisualState(
            title = config.title,
            focused = true,
            hovered = false,
            locked = config.isLocked,
        )

        // Unfocus other windows
        windowNodes.values.forEach { other ->
            other.updateVisualState(focused = false)
        }

        windowNodes[config.id] = spatialNode
        childNodes.add(spatialNode.anchorNode)
        viewModel.markWindowPlaced(config.id)
    }

    fun createPoseAhead(frame: Frame, distanceMeters: Float, lateralOffset: Float = 0f, heightOffset: Float = 0f): Pose {
        val camPose = frame.camera.displayOrientedPose
        val forward = cameraForward(frame)
        val right = normalize(Float3(camPose.xAxis[0], 0f, camPose.xAxis[2]))
        val x = camPose.translation[0] + forward.x * distanceMeters + right.x * lateralOffset
        val y = camPose.translation[1] + forward.y * distanceMeters + heightOffset
        val z = camPose.translation[2] + forward.z * distanceMeters + right.z * lateralOffset
        return Pose.makeTranslation(x, y, z)
    }

    fun arrangeWindowsInArc(session: Session, frame: Frame) {
        val allSaved = currentSavedWindows
        if (allSaved.isEmpty()) return

        val count = allSaved.size
        val radius = 1.5f
        val angleStepDeg = if (count <= 1) 0f else (38f).coerceAtMost(120f / (count - 1).coerceAtLeast(1))
        val startAngleDeg = -angleStepDeg * (count - 1) / 2f
        val camPose = frame.camera.displayOrientedPose
        val camForwardFlat = normalize(Float3(cameraForward(frame).x, 0f, cameraForward(frame).z))
        val baseYawRad = atan2(camForwardFlat.x, camForwardFlat.z)
        val camPos = cameraWorldPos(frame)

        allSaved.forEachIndexed { index, cfg ->
            val angleRad = baseYawRad + Math.toRadians((startAngleDeg + index * angleStepDeg).toDouble()).toFloat()
            val x = camPose.translation[0] + sin(angleRad) * radius
            val y = camPose.translation[1] + 0.05f
            val z = camPose.translation[2] + cos(angleRad) * radius
            val anchor = try {
                session.createAnchor(Pose.makeTranslation(x, y, z))
            } catch (_: Throwable) {
                return@forEachIndexed
            }

            val existing = windowNodes[cfg.id]
            if (existing != null) {
                existing.replaceAnchor(anchor, keepRotation = false)
                existing.faceCameraHorizontally(camPos)
                existing.updateVisualState(title = cfg.title, locked = cfg.isLocked)
            } else {
                spawnWindowNode(cfg, anchor, alignNormal = null)
            }
        }
    }

    fun syncFocusHighlights(focusedId: String?, hoveredId: String?) {
        windowNodes.forEach { (id, node) ->
            val isFocused = id == focusedId
            val isHovered = id == hoveredId
            if (node.isFocused != isFocused || node.isHovered != isHovered) {
                node.updateVisualState(focused = isFocused, hovered = isHovered)
            }
        }
    }

    LaunchedEffect(uiState.focusedWindowId, uiState.hoveredWindowId) {
        syncFocusHighlights(uiState.focusedWindowId, uiState.hoveredWindowId)
    }

    // Listen for ViewModel spatial commands
    LaunchedEffect(Unit) {
        viewModel.commands.collect { cmd ->
            val session = arSession
            val frame = latestFrame
            when (cmd) {
                is SpatialCommand.PlaceAhead -> {
                    if (session != null && frame != null && frame.camera.trackingState == TrackingState.TRACKING) {
                        val pose = createPoseAhead(frame, cmd.config.distanceMeters)
                        val anchor = try {
                            session.createAnchor(pose)
                        } catch (_: Throwable) {
                            null
                        }
                        if (anchor != null) {
                            spawnWindowNode(cmd.config, anchor)
                        } else {
                            viewModel.showBanner("Move phone slightly to finish room lock, then tap again.")
                        }
                    } else {
                        viewModel.showBanner("Scanning room — point at a textured surface and retry.")
                    }
                }
                SpatialCommand.RecenterArc -> {
                    if (session != null && frame != null && frame.camera.trackingState == TrackingState.TRACKING) {
                        arrangeWindowsInArc(session, frame)
                    } else {
                        viewModel.showBanner("Move phone slowly to acquire tracking before recentering.")
                    }
                }
                is SpatialCommand.DeleteWindow -> {
                    windowNodes.remove(cmd.windowId)?.let { node ->
                        childNodes.remove(node.anchorNode)
                        node.release()
                    }
                }
                is SpatialCommand.UpdateDistance -> {
                    val node = windowNodes[cmd.windowId] ?: return@collect
                    if (node.isLocked || session == null || frame == null) return@collect
                    val camPos = cameraWorldPos(frame)
                    val nodePos = node.anchorNode.worldPosition
                    val dir = normalize(
                        Float3(nodePos.x - camPos.x, nodePos.y - camPos.y, nodePos.z - camPos.z)
                    )
                    val nx = camPos.x + dir.x * cmd.distanceMeters
                    val ny = camPos.y + dir.y * cmd.distanceMeters
                    val nz = camPos.z + dir.z * cmd.distanceMeters
                    try {
                        val newAnchor = session.createAnchor(Pose.makeTranslation(nx, ny, nz))
                        node.replaceAnchor(newAnchor, keepRotation = true)
                        node.faceCameraHorizontally(camPos)
                    } catch (_: Throwable) {
                    }
                }
                is SpatialCommand.UpdateContent -> {
                    windowNodes[cmd.windowId]?.renderer?.updateContent(cmd.content)
                }
                is SpatialCommand.UpdateVolume -> {
                    windowNodes[cmd.windowId]?.renderer?.setVolume(cmd.volume, cmd.muted)
                }
                is SpatialCommand.InjectText -> {
                    windowNodes[cmd.windowId]?.renderer?.injectText(cmd.text, cmd.submit)
                }
                is SpatialCommand.GoBack -> {
                    windowNodes[cmd.windowId]?.renderer?.goBack()
                }
                is SpatialCommand.Reload -> {
                    windowNodes[cmd.windowId]?.renderer?.reload()
                }
                is SpatialCommand.SyncWindowVisual -> {
                    windowNodes[cmd.window.id]?.updateVisualState(
                        title = cmd.window.title,
                        locked = cmd.window.isLocked,
                    )
                }
            }
        }
    }

    // Lifecycle pause/resume for WebView and Clock renderers
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> windowNodes.values.forEach { it.renderer.onPause() }
                Lifecycle.Event.ON_RESUME -> windowNodes.values.forEach { it.renderer.onResume() }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            windowNodes.values.forEach { it.release() }
            windowNodes.clear()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { viewSize = it }
    ) {
        // Hidden offscreen ViewGroup hosting real Android WebViews so hardware rendering,
        // JS timers, video autoplay, and IME hooks function smoothly.
        AndroidView(
            factory = { ctx ->
                FrameLayout(ctx).also { hostViewGroup = it }
            },
            modifier = Modifier
                .size(1.dp)
                .alpha(0f),
        )

        // Full-screen ARCore camera pass-through + Filament 3D spatial window scene
        ARScene(
            modifier = Modifier.fillMaxSize(),
            engine = engine,
            modelLoader = modelLoader,
            materialLoader = materialLoader,
            view = view,
            scene = scene,
            renderer = renderer,
            planeRenderer = showPlaneMesh,
            childNodes = childNodes,
            sessionConfiguration = { session, config ->
                config.planeFindingMode = Config.PlaneFindingMode.HORIZONTAL_AND_VERTICAL
                config.lightEstimationMode = Config.LightEstimationMode.ENVIRONMENTAL_HDR
                config.focusMode = Config.FocusMode.AUTO
                config.depthMode = if (session.isDepthModeSupported(Config.DepthMode.AUTOMATIC)) {
                    Config.DepthMode.AUTOMATIC
                } else {
                    Config.DepthMode.DISABLED
                }
            },
            onSessionCreated = { session ->
                arSession = session
            },
            onSessionUpdated = { session, frame ->
                arSession = session
                latestFrame = frame

                val trackingState = frame.camera.trackingState
                val planes = session.getAllTrackables(Plane::class.java)
                    .count { it.trackingState == TrackingState.TRACKING }

                val quality = when (trackingState) {
                    TrackingState.TRACKING -> TrackingQuality.TRACKING
                    TrackingState.PAUSED -> {
                        if (frame.camera.trackingFailureReason == TrackingFailureReason.INSUFFICIENT_FEATURES) {
                            TrackingQuality.LIMITED
                        } else {
                            TrackingQuality.SEARCHING
                        }
                    }
                    TrackingState.STOPPED -> TrackingQuality.PAUSED
                }
                viewModel.setTrackingStatus(quality, planes)

                // Restore saved layout relative to the fresh session once tracking stabilizes
                if (!didAutoRestoreArc && trackingState == TrackingState.TRACKING && currentSavedWindows.isNotEmpty() && windowNodes.isEmpty()) {
                    didAutoRestoreArc = true
                    arrangeWindowsInArc(session, frame)
                }

                // Center gaze raycast highlight
                if (windowNodes.isNotEmpty() && viewSize.width > 0 && viewSize.height > 0) {
                    val centerRay = screenPointToWorldRay(frame, viewSize.width / 2f, viewSize.height / 2f)
                    val aimed = centerRay?.let { findHitWindow(it.first, it.second)?.first }
                    viewModel.setHoveredWindow(aimed?.configId)
                } else {
                    viewModel.setHoveredWindow(null)
                }
            },
        )

        // Transparent gesture layer mediating Interact (WebView MotionEvent injection),
        // Move (1-finger drag / 2-finger pinch scale / 2-finger twist rotate), Place, and Pin-to-Wall.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInteropFilter { event ->
                    val frame = latestFrame ?: return@pointerInteropFilter false
                    val session = arSession ?: return@pointerInteropFilter false
                    val mode = currentUiState.activeMode

                    when (mode) {
                        SpatialMode.PLACE -> {
                            if (event.actionMasked == MotionEvent.ACTION_UP) {
                                val hits = frame.hitTest(event)
                                val planeHit = hits.firstOrNull { hit ->
                                    val t = hit.trackable
                                    t is Plane && t.trackingState == TrackingState.TRACKING
                                }
                                val spec = WindowRegistry.get(currentUiState.pendingPlaceKind)
                                val newCfg = WindowConfig(
                                    kindKey = spec.kind.storageKey,
                                    title = spec.defaultTitle,
                                    content = spec.defaultContent,
                                    widthMeters = spec.defaultWidthMeters,
                                    heightMeters = spec.defaultWidthMeters / spec.defaultAspectRatio,
                                    distanceMeters = 1.5f,
                                    volume = if (spec.supportsAudio) 0.8f else 0f,
                                    sortOrder = currentSavedWindows.size,
                                )
                                val anchor = if (planeHit != null) {
                                    try { planeHit.createAnchor() } catch (_: Throwable) { null }
                                } else {
                                    val ray = screenPointToWorldRay(frame, event.x, event.y)
                                    val pose = if (ray != null) {
                                        Pose.makeTranslation(
                                            ray.first.x + ray.second.x * 1.5f,
                                            ray.first.y + ray.second.y * 1.5f,
                                            ray.first.z + ray.second.z * 1.5f,
                                        )
                                    } else {
                                        createPoseAhead(frame, 1.5f)
                                    }
                                    try { session.createAnchor(pose) } catch (_: Throwable) { null }
                                }
                                if (anchor != null) {
                                    spawnWindowNode(newCfg, anchor)
                                    viewModel.recordWindowPlacedInScene(newCfg)
                                    viewModel.showBanner("${spec.displayName} placed")
                                }
                                return@pointerInteropFilter true
                            }
                            return@pointerInteropFilter true
                        }

                        SpatialMode.PIN_TO_WALL -> {
                            if (event.actionMasked == MotionEvent.ACTION_UP) {
                                val targetId = currentUiState.focusedWindowId ?: windowNodes.keys.firstOrNull()
                                val targetNode = targetId?.let { windowNodes[it] }
                                if (targetNode == null) {
                                    viewModel.showBanner("Place a window first before pinning.")
                                    viewModel.setMode(SpatialMode.INTERACT)
                                    return@pointerInteropFilter true
                                }
                                if (targetNode.isLocked) {
                                    viewModel.showBanner("Unlock the window to pin it to a wall.")
                                    return@pointerInteropFilter true
                                }
                                val planeHit = frame.hitTest(event).firstOrNull { hit ->
                                    val t = hit.trackable
                                    t is Plane && t.trackingState == TrackingState.TRACKING
                                }
                                if (planeHit != null) {
                                    val plane = planeHit.trackable as Plane
                                    val normalArr = plane.centerPose.yAxis
                                    val normal = Float3(normalArr[0], normalArr[1], normalArr[2])
                                    val anchor = try { planeHit.createAnchor() } catch (_: Throwable) { null }
                                    if (anchor != null) {
                                        targetNode.replaceAnchor(anchor, keepRotation = false)
                                        targetNode.alignToPlaneNormal(normal, cameraWorldPos(frame))
                                        viewModel.updateWindowPinnedState(targetNode.configId, true)
                                        viewModel.setMode(SpatialMode.INTERACT)
                                        viewModel.showBanner(
                                            if (plane.type == Plane.Type.VERTICAL) "Pinned flat to wall"
                                            else "Pinned flat to surface"
                                        )
                                    }
                                } else {
                                    viewModel.showBanner("Tap a detected wall or table plane.")
                                }
                                return@pointerInteropFilter true
                            }
                            return@pointerInteropFilter true
                        }

                        SpatialMode.MOVE -> {
                            val targetId = currentUiState.focusedWindowId
                            val targetNode = targetId?.let { windowNodes[it] }
                            if (targetNode == null || targetNode.isLocked) {
                                if (event.actionMasked == MotionEvent.ACTION_UP) {
                                    val ray = screenPointToWorldRay(frame, event.x, event.y)
                                    val hit = ray?.let { findHitWindow(it.first, it.second) }
                                    if (hit != null) {
                                        viewModel.setFocusedWindow(hit.first.configId)
                                        if (hit.first.isLocked) {
                                            viewModel.showBanner("Window is locked — unlock to move.")
                                        }
                                    }
                                }
                                return@pointerInteropFilter true
                            }

                            when (event.actionMasked) {
                                MotionEvent.ACTION_DOWN -> {
                                    lastDragX = event.x
                                    lastDragY = event.y
                                }
                                MotionEvent.ACTION_POINTER_DOWN -> {
                                    if (event.pointerCount >= 2) {
                                        lastPinchSpan = pointerSpan(event)
                                        lastTwistAngleDeg = pointerAngleDeg(event)
                                    }
                                }
                                MotionEvent.ACTION_MOVE -> {
                                    val now = SystemClock.uptimeMillis()
                                    if (event.pointerCount >= 2) {
                                        // Two-finger pinch to resize & twist to rotate
                                        val span = pointerSpan(event)
                                        if (lastPinchSpan > 10f && span > 10f) {
                                            val ratio = span / lastPinchSpan
                                            targetNode.resize(targetNode.getEffectiveWidthMeters() * ratio)
                                        }
                                        val angle = pointerAngleDeg(event)
                                        val deltaAngle = angle - lastTwistAngleDeg
                                        targetNode.setRotationYawDegrees(targetNode.currentYawOffsetDeg + deltaAngle)
                                        lastPinchSpan = span
                                        lastTwistAngleDeg = angle
                                    } else if (now - lastMoveTimestamp > 45L) {
                                        // One-finger drag keeping window facing camera while moving
                                        val ray = screenPointToWorldRay(frame, event.x, event.y)
                                        if (ray != null) {
                                            val camPos = cameraWorldPos(frame)
                                            val curPos = targetNode.anchorNode.worldPosition
                                            val dist = distance(camPos, curPos).coerceIn(0.6f, 4.0f)
                                            val nx = ray.first.x + ray.second.x * dist
                                            val ny = ray.first.y + ray.second.y * dist
                                            val nz = ray.first.z + ray.second.z * dist
                                            try {
                                                val newAnchor = session.createAnchor(Pose.makeTranslation(nx, ny, nz))
                                                targetNode.replaceAnchor(newAnchor, keepRotation = false)
                                                targetNode.faceCameraHorizontally(camPos)
                                            } catch (_: Throwable) {
                                            }
                                            lastMoveTimestamp = now
                                        }
                                    }
                                    lastDragX = event.x
                                    lastDragY = event.y
                                }
                                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                                    val camPos = cameraWorldPos(frame)
                                    val dist = distance(camPos, targetNode.anchorNode.worldPosition)
                                    viewModel.updateWindowTransform(
                                        windowId = targetNode.configId,
                                        widthMeters = targetNode.getEffectiveWidthMeters(),
                                        heightMeters = targetNode.getEffectiveHeightMeters(),
                                        distanceMeters = dist,
                                        yawDeg = targetNode.currentYawOffsetDeg,
                                    )
                                }
                            }
                            return@pointerInteropFilter true
                        }

                        SpatialMode.INTERACT -> {
                            val ray = screenPointToWorldRay(frame, event.x, event.y) ?: return@pointerInteropFilter false
                            when (event.actionMasked) {
                                MotionEvent.ACTION_DOWN -> {
                                    val hit = findHitWindow(ray.first, ray.second)
                                    if (hit != null) {
                                        val (node, u, v) = hit
                                        activeInteractTargetId = node.configId
                                        lastDownTime = SystemClock.uptimeMillis()
                                        viewModel.setFocusedWindow(node.configId)
                                        node.renderer.dispatchTouch(u, v, MotionEvent.ACTION_DOWN, lastDownTime, lastDownTime)
                                        return@pointerInteropFilter true
                                    }
                                    activeInteractTargetId = null
                                    return@pointerInteropFilter false
                                }
                                MotionEvent.ACTION_MOVE -> {
                                    val targetId = activeInteractTargetId ?: return@pointerInteropFilter false
                                    val node = windowNodes[targetId] ?: return@pointerInteropFilter false
                                    val hit = node.intersectRayWorld(ray.first, ray.second) ?: return@pointerInteropFilter true
                                    val (uv, _) = hit
                                    node.renderer.dispatchTouch(
                                        uv.first,
                                        uv.second,
                                        MotionEvent.ACTION_MOVE,
                                        lastDownTime,
                                        SystemClock.uptimeMillis(),
                                    )
                                    return@pointerInteropFilter true
                                }
                                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                                    val targetId = activeInteractTargetId ?: return@pointerInteropFilter false
                                    val node = windowNodes[targetId] ?: return@pointerInteropFilter false
                                    val hit = node.intersectRayWorld(ray.first, ray.second)
                                    val (u, v) = hit?.first ?: (0.5f to 0.5f)
                                    node.renderer.dispatchTouch(
                                        u,
                                        v,
                                        if (event.actionMasked == MotionEvent.ACTION_CANCEL) MotionEvent.ACTION_CANCEL else MotionEvent.ACTION_UP,
                                        lastDownTime,
                                        SystemClock.uptimeMillis(),
                                    )
                                    activeInteractTargetId = null
                                    return@pointerInteropFilter true
                                }
                            }
                            return@pointerInteropFilter false
                        }
                    }
                }
        )
    }
}

private fun normalize(v: Float3): Float3 {
    val len = sqrt(v.x * v.x + v.y * v.y + v.z * v.z)
    return if (len > 1e-5f) Float3(v.x / len, v.y / len, v.z / len) else Float3(0f, 0f, -1f)
}

private fun distance(a: Float3, b: Float3): Float =
    sqrt((a.x - b.x) * (a.x - b.x) + (a.y - b.y) * (a.y - b.y) + (a.z - b.z) * (a.z - b.z))

private fun pointerSpan(e: MotionEvent): Float {
    val dx = e.getX(0) - e.getX(1)
    val dy = e.getY(0) - e.getY(1)
    return hypot(dx, dy)
}

private fun pointerAngleDeg(e: MotionEvent): Float {
    val dx = e.getX(1) - e.getX(0)
    val dy = e.getY(1) - e.getY(0)
    return Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
}
