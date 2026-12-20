package com.example.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ar.ArAvailabilityHelper
import com.example.ar.ArSpatialHost
import com.example.ar.XrCompatibilityHelper
import com.example.data.ArAvailabilityState
import com.example.data.SpatialMode
import com.example.data.WindowKind
import com.example.ui.components.AddWindowSheet
import com.example.ui.components.GlassHudOverlay
import com.example.ui.components.HandTrackingWebViewHost
import com.example.ui.components.NoteEditorDialog
import com.example.ui.components.SpatialPreviewHost
import com.example.ui.components.UrlSearchDialog
import com.example.ui.components.WebKeyboardBridgeBar
import com.example.ui.components.WindowsManagerSheet
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassBorderCyan
import com.example.ui.theme.GlassMuted
import com.example.ui.theme.GlassWhite
import com.example.ui.theme.SpaceObsidian
import com.example.ui.theme.SpaceSlate
import com.example.ui.theme.SpaceSurfaceGlassStrong
import com.example.ui.theme.SpatialAmber
import com.example.ui.theme.SpatialRose
import com.example.viewmodel.AirScreensViewModel
import kotlinx.coroutines.delay

@Composable
fun MainScreen(
    viewModel: AirScreensViewModel,
    onEnterPip: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val savedWindows by viewModel.savedWindows.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()

    val xrInfo = remember { XrCompatibilityHelper.inspectDevice(context) }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.setCameraPermissionGranted(granted)
    }

    fun refreshPermissionsAndAr() {
        val camGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA,
        ) == PackageManager.PERMISSION_GRANTED
        viewModel.setCameraPermissionGranted(camGranted)
        viewModel.setArAvailability(ArAvailabilityHelper.checkAvailability(context))
    }

    LaunchedEffect(Unit) {
        refreshPermissionsAndAr()
    }

    // Bounded re-check while ARCore reports UNKNOWN_CHECKING (avoids spinning forever)
    LaunchedEffect(uiState.arAvailability) {
        if (uiState.arAvailability is ArAvailabilityState.Checking) {
            var attempts = 0
            while (attempts < 4) {
                delay(400L)
                val next = ArAvailabilityHelper.checkAvailability(context)
                if (next !is ArAvailabilityState.Checking) {
                    viewModel.setArAvailability(next)
                    return@LaunchedEffect
                }
                attempts++
            }
            viewModel.setArAvailability(
                ArAvailabilityState.Unsupported(
                    "Timed out checking ARCore availability. Ensure Google Play Services for AR and Play Store are available on a certified device."
                )
            )
        }
    }

    // Re-check camera permission & ARCore status whenever returning from Play Store / Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshPermissionsAndAr()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Auto-clear transient status banner after 3.5 seconds
    LaunchedEffect(uiState.statusBanner) {
        if (uiState.statusBanner != null) {
            delay(3500L)
            viewModel.clearBanner()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SpaceObsidian),
    ) {
        when {
            // 1. First-launch safety notice
            !preferences.hasAcceptedSafety -> {
                OnboardingHeroScreen(
                    icon = {
                        Icon(
                            imageVector = Icons.Default.Security,
                            contentDescription = "Safety Notice",
                            tint = SpatialAmber,
                            modifier = Modifier.size(34.dp),
                        )
                    },
                    title = stringResource(R.string.safety_title),
                    headline = stringResource(R.string.safety_message),
                    body = stringResource(R.string.safety_detail),
                    primaryLabel = stringResource(R.string.safety_continue),
                    primaryTestTag = "safety_continue_button",
                    onPrimary = { viewModel.acceptSafetyNotice() },
                )
            }

            // 2. Runtime camera permission gate
            !uiState.hasCameraPermission -> {
                OnboardingHeroScreen(
                    icon = {
                        Icon(
                            imageVector = Icons.Default.CameraAlt,
                            contentDescription = "Camera Permission",
                            tint = ElectricCyan,
                            modifier = Modifier.size(34.dp),
                        )
                    },
                    title = stringResource(R.string.camera_permission_title),
                    headline = "Mixed-reality pass-through",
                    body = stringResource(R.string.camera_permission_message),
                    primaryLabel = stringResource(R.string.camera_permission_grant),
                    primaryTestTag = "grant_camera_button",
                    onPrimary = { cameraLauncher.launch(Manifest.permission.CAMERA) },
                    secondaryLabel = stringResource(R.string.camera_permission_settings),
                    onSecondary = {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", context.packageName, null)
                        }
                        context.startActivity(intent)
                    },
                )
            }

            // 3. Meta Quest / VR Headset Hand-Tracking Passthrough (MediaPipe Hands + YouTube Projector)
            uiState.isHandTrackingMode -> {
                HandTrackingWebViewHost(
                    onExit = { viewModel.setHandTrackingMode(false) },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // 4. Interactive Spatial UI Preview (accessible on emulators / unsupported devices)
            uiState.isSpatialPreviewMode -> {
                BackHandler {
                    viewModel.setSpatialPreviewMode(false)
                }
                SpatialPreviewHost(
                    windows = savedWindows,
                    focusedWindowId = uiState.focusedWindowId,
                    onFocusWindow = { viewModel.setFocusedWindow(it) },
                    onDeleteWindow = { viewModel.deleteWindow(it) },
                    onOpenUrlBar = { viewModel.openUrlDialog(it) },
                    onOpenNoteEditor = { viewModel.openNoteEditor(it) },
                    modifier = Modifier.fillMaxSize(),
                )

                if (!uiState.isInPipMode) {
                    val focusedWindow = remember(savedWindows, uiState.focusedWindowId) {
                        savedWindows.firstOrNull { it.id == uiState.focusedWindowId }
                    }
                    GlassHudOverlay(
                        trackingQuality = uiState.trackingQuality,
                        detectedPlaneCount = 0,
                        activeMode = uiState.activeMode,
                        showPlaneMesh = false,
                        focusedWindow = focusedWindow,
                        hoveredWindowId = null,
                        windowCount = savedWindows.size,
                        statusBanner = uiState.statusBanner,
                        cinemaDimAlpha = uiState.cinemaDimAlpha,
                        showDimSlider = uiState.showDimSlider,
                        isPreviewMode = true,
                        onTogglePlaneMesh = {},
                        onToggleDimSlider = { viewModel.toggleDimSlider() },
                        onCinemaDimChange = { viewModel.setCinemaDimAlpha(it) },
                        onEnterPip = onEnterPip,
                        onModeChange = { viewModel.setMode(it) },
                        onQuickAddKind = { viewModel.placeNewWindowAhead(it) },
                        onPlaceAhead = { viewModel.placeNewWindowAhead(WindowKind.YOUTUBE) },
                        onRecenter = { viewModel.setSpatialPreviewMode(false) },
                        onOpenAddSheet = { viewModel.setShowAddSheet(true) },
                        onOpenWindowsList = { viewModel.setShowWindowsSheet(true) },
                        onDeleteWindow = { viewModel.deleteWindow(it) },
                        onToggleLock = { viewModel.toggleWindowLock(it) },
                        onToggleMute = { viewModel.toggleWindowMute(it) },
                        onVolumeChange = { id, vol -> viewModel.updateWindowVolume(id, vol, muted = vol <= 0.01f) },
                        onDistanceChange = { id, dist -> viewModel.setWindowDistance(id, dist) },
                        onOpenUrlBar = { viewModel.openUrlDialog(it) },
                        onOpenNoteEditor = { viewModel.openNoteEditor(it) },
                        onWebBack = {},
                        onWebReload = {},
                        onStartPinToWall = {},
                        onDismissBanner = { viewModel.clearBanner() },
                    )
                }
            }

            // 4. ARCore availability gate
            uiState.arAvailability is ArAvailabilityState.Checking -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        CircularProgressIndicator(color = GlassWhite)
                        Text("Checking ARCore tracking support…", style = MaterialTheme.typography.bodyLarge, color = GlassWhite)
                    }
                }
            }

            uiState.arAvailability is ArAvailabilityState.NeedsInstall ||
                uiState.arAvailability is ArAvailabilityState.NeedsUpdate -> {
                val isUpdate = uiState.arAvailability is ArAvailabilityState.NeedsUpdate
                OnboardingHeroScreen(
                    icon = {
                        Icon(
                            imageVector = Icons.Default.SystemUpdate,
                            contentDescription = "Update ARCore",
                            tint = GlassWhite,
                            modifier = Modifier.size(34.dp),
                        )
                    },
                    title = stringResource(if (isUpdate) R.string.arcore_update_title else R.string.arcore_install_title),
                    headline = if (isUpdate) "Update required" else "One-time setup",
                    body = stringResource(if (isUpdate) R.string.arcore_update_message else R.string.arcore_install_message),
                    primaryLabel = stringResource(R.string.arcore_install_action),
                    primaryTestTag = "install_arcore_button",
                    onPrimary = {
                        activity?.let { act ->
                            viewModel.setArAvailability(
                                ArAvailabilityHelper.requestInstallIfNeeded(act, userRequestedInstall = true)
                            )
                        }
                    },
                    secondaryLabel = "Preview Spatial UI (No AR)",
                    onSecondary = { viewModel.setSpatialPreviewMode(true) },
                )
            }

            uiState.arAvailability is ArAvailabilityState.Unsupported -> {
                val reason = (uiState.arAvailability as ArAvailabilityState.Unsupported).reason
                OnboardingHeroScreen(
                    icon = {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = "ARCore Unsupported",
                            tint = SpatialRose,
                            modifier = Modifier.size(34.dp),
                        )
                    },
                    title = stringResource(R.string.arcore_unsupported_title),
                    headline = "Try Hand-Tracking Passthrough",
                    body = "$reason\n\nYou can still use the Meta Quest-style rear-camera hand laser + floating YouTube Projector right now.",
                    primaryLabel = "Launch Hand-Tracking Passthrough",
                    primaryTestTag = "launch_hand_tracking_button",
                    onPrimary = { viewModel.setHandTrackingMode(true) },
                    secondaryLabel = "Preview Spatial UI (No Camera)",
                    onSecondary = { viewModel.setSpatialPreviewMode(true) },
                )
            }

            uiState.arAvailability is ArAvailabilityState.Error -> {
                val message = (uiState.arAvailability as ArAvailabilityState.Error).message
                OnboardingHeroScreen(
                    icon = {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = "ARCore Error",
                            tint = SpatialAmber,
                            modifier = Modifier.size(34.dp),
                        )
                    },
                    title = "ARCore Check Failed",
                    headline = "Try Hand-Tracking Passthrough",
                    body = "$message\n\nYou can still launch the Meta Quest-style rear-camera hand laser + floating YouTube Projector.",
                    primaryLabel = "Launch Hand-Tracking Passthrough",
                    primaryTestTag = "launch_hand_tracking_error_button",
                    onPrimary = { viewModel.setHandTrackingMode(true) },
                    secondaryLabel = stringResource(R.string.arcore_retry),
                    onSecondary = { refreshPermissionsAndAr() },
                )
            }

            // 5. Live full-screen ARCore mixed-reality experience
            else -> {
                ArSpatialHost(
                    viewModel = viewModel,
                    uiState = uiState,
                    savedWindows = savedWindows,
                    showPlaneMesh = preferences.showPlaneMesh,
                    modifier = Modifier.fillMaxSize(),
                )

                // Hide glass HUD chrome when in Picture-in-Picture mode for clean miniature playback
                if (!uiState.isInPipMode) {
                    val focusedWindow = remember(savedWindows, uiState.focusedWindowId) {
                        savedWindows.firstOrNull { it.id == uiState.focusedWindowId }
                    }

                    GlassHudOverlay(
                        trackingQuality = uiState.trackingQuality,
                        detectedPlaneCount = uiState.detectedPlaneCount,
                        activeMode = uiState.activeMode,
                        showPlaneMesh = preferences.showPlaneMesh,
                        focusedWindow = focusedWindow,
                        hoveredWindowId = uiState.hoveredWindowId,
                        windowCount = savedWindows.size,
                        statusBanner = uiState.statusBanner,
                        cinemaDimAlpha = uiState.cinemaDimAlpha,
                        showDimSlider = uiState.showDimSlider,
                        isPreviewMode = false,
                        onTogglePlaneMesh = { viewModel.togglePlaneMesh() },
                        onToggleDimSlider = { viewModel.toggleDimSlider() },
                        onCinemaDimChange = { viewModel.setCinemaDimAlpha(it) },
                        onEnterPip = onEnterPip,
                        onModeChange = { viewModel.setMode(it) },
                        onQuickAddKind = { viewModel.placeNewWindowAhead(it) },
                        onPlaceAhead = { viewModel.placeNewWindowAhead(WindowKind.YOUTUBE) },
                        onRecenter = { viewModel.recenterAllWindows() },
                        onOpenAddSheet = { viewModel.setShowAddSheet(true) },
                        onOpenWindowsList = { viewModel.setShowWindowsSheet(true) },
                        onDeleteWindow = { viewModel.deleteWindow(it) },
                        onToggleLock = { viewModel.toggleWindowLock(it) },
                        onToggleMute = { viewModel.toggleWindowMute(it) },
                        onVolumeChange = { id, vol -> viewModel.updateWindowVolume(id, vol, muted = vol <= 0.01f) },
                        onDistanceChange = { id, dist -> viewModel.setWindowDistance(id, dist) },
                        onOpenUrlBar = { viewModel.openUrlDialog(it) },
                        onOpenNoteEditor = { viewModel.openNoteEditor(it) },
                        onWebBack = { viewModel.goBack(it) },
                        onWebReload = { viewModel.reload(it) },
                        onStartPinToWall = {
                            viewModel.setMode(
                                if (uiState.activeMode == SpatialMode.PIN_TO_WALL) SpatialMode.INTERACT
                                else SpatialMode.PIN_TO_WALL
                            )
                        },
                        onDismissBanner = { viewModel.clearBanner() },
                    )

                    // Native Android keyboard bridge when a WebView text input receives focus
                    uiState.webKeyboardRequest?.let { req ->
                        WebKeyboardBridgeBar(
                            request = req,
                            onSend = { text, submit -> viewModel.sendWebTextInput(req.windowId, text, submit) },
                            onDismiss = { viewModel.dismissWebKeyboard() },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .imePadding(),
                        )
                    }
                }
            }
        }

        // Sheets & Dialogs
        if (uiState.showAddSheet) {
            AddWindowSheet(
                xrCapabilityLabel = xrInfo.modeLabel,
                onPlaceAhead = { viewModel.placeNewWindowAhead(it) },
                onTapToPlace = { viewModel.setPendingPlaceKind(it) },
                onDismiss = { viewModel.setShowAddSheet(false) },
            )
        }

        if (uiState.showWindowsSheet) {
            WindowsManagerSheet(
                windows = savedWindows,
                focusedWindowId = uiState.focusedWindowId,
                onFocusWindow = { viewModel.setFocusedWindow(it) },
                onToggleLock = { viewModel.toggleWindowLock(it) },
                onToggleMute = { viewModel.toggleWindowMute(it) },
                onDeleteWindow = { viewModel.deleteWindow(it) },
                onRecenterAll = { viewModel.recenterAllWindows() },
                onDismiss = { viewModel.setShowWindowsSheet(false) },
            )
        }

        uiState.urlDialogWindowId?.let { id ->
            val win = savedWindows.firstOrNull { it.id == id }
            if (win != null) {
                UrlSearchDialog(
                    window = win,
                    onSubmit = { url ->
                        viewModel.updateWindowContent(win.id, url, pushToRenderer = true)
                        viewModel.closeUrlDialog()
                    },
                    onDismiss = { viewModel.closeUrlDialog() },
                )
            }
        }

        uiState.noteEditorWindowId?.let { id ->
            val win = savedWindows.firstOrNull { it.id == id }
            if (win != null) {
                NoteEditorDialog(
                    window = win,
                    onSave = { title, body ->
                        viewModel.updateWindowTitle(win.id, title)
                        viewModel.updateWindowContent(win.id, body, pushToRenderer = true)
                        viewModel.closeNoteEditor()
                    },
                    onDismiss = { viewModel.closeNoteEditor() },
                )
            }
        }
    }
}

@Composable
private fun OnboardingHeroScreen(
    icon: @Composable () -> Unit,
    title: String,
    headline: String,
    body: String,
    primaryLabel: String,
    primaryTestTag: String,
    onPrimary: () -> Unit,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(id = R.drawable.img_spatial_hero_1797765571669),
            contentDescription = "AirScreens floating spatial windows preview",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0x9906090F),
                            Color(0xDD06090F),
                            Color(0xF506090F),
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Surface(
                color = SpaceSurfaceGlassStrong,
                shape = RoundedCornerShape(28.dp),
                border = BorderStroke(1.dp, GlassBorderCyan),
                modifier = Modifier.widthIn(max = 460.dp),
            ) {
                Column(
                    modifier = Modifier.padding(26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        color = SpaceSlate,
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, GlassBorder),
                        modifier = Modifier.size(64.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) { icon() }
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = GlassWhite,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = headline,
                        style = MaterialTheme.typography.titleMedium,
                        color = ElectricCyan,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = body,
                        style = MaterialTheme.typography.bodyLarge,
                        color = GlassMuted,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(6.dp))
                    Button(
                        onClick = onPrimary,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = SpaceObsidian,
                        ),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag(primaryTestTag),
                    ) {
                        Icon(Icons.Default.ViewInAr, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(primaryLabel, style = MaterialTheme.typography.titleSmall)
                    }
                    if (secondaryLabel != null && onSecondary != null) {
                        OutlinedButton(
                            onClick = onSecondary,
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, GlassBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                        ) {
                            Text(secondaryLabel, color = GlassWhite)
                        }
                    }
                }
            }
        }
    }
}
