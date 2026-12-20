package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.StickyNote2
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.SpatialMode
import com.example.data.TrackingQuality
import com.example.data.WindowConfig
import com.example.data.WindowKind
import com.example.ui.theme.FrostedPillFill
import com.example.ui.theme.FrostedPillSelected
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassBorderSoft
import com.example.ui.theme.GlassMuted
import com.example.ui.theme.GlassSubtle
import com.example.ui.theme.GlassWhite
import com.example.ui.theme.SoftIndigo
import com.example.ui.theme.SpaceObsidian
import com.example.ui.theme.SpaceSurfaceGlass
import com.example.ui.theme.SpaceSurfaceGlassStrong
import com.example.ui.theme.SpatialAmber
import com.example.ui.theme.SpatialMint
import com.example.ui.theme.SpatialRose
import java.util.Locale

@Composable
fun GlassHudOverlay(
    trackingQuality: TrackingQuality,
    detectedPlaneCount: Int,
    activeMode: SpatialMode,
    showPlaneMesh: Boolean,
    focusedWindow: WindowConfig?,
    hoveredWindowId: String?,
    windowCount: Int,
    statusBanner: String?,
    cinemaDimAlpha: Float,
    showDimSlider: Boolean,
    isPreviewMode: Boolean = false,
    onTogglePlaneMesh: () -> Unit,
    onToggleDimSlider: () -> Unit,
    onCinemaDimChange: (Float) -> Unit,
    onEnterPip: () -> Unit,
    onModeChange: (SpatialMode) -> Unit,
    onQuickAddKind: (WindowKind) -> Unit,
    onPlaceAhead: () -> Unit,
    onRecenter: () -> Unit,
    onOpenAddSheet: () -> Unit,
    onOpenWindowsList: () -> Unit,
    onDeleteWindow: (String) -> Unit,
    onToggleLock: (String) -> Unit,
    onToggleMute: (String) -> Unit,
    onVolumeChange: (String, Float) -> Unit,
    onDistanceChange: (String, Float) -> Unit,
    onOpenUrlBar: (String) -> Unit,
    onOpenNoteEditor: (String) -> Unit,
    onWebBack: (String) -> Unit,
    onWebReload: (String) -> Unit,
    onStartPinToWall: () -> Unit,
    onDismissBanner: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        // Subtle cinema room-dimming veil (like The Spatial App's Cinema Mode!)
        if (cinemaDimAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = cinemaDimAlpha))
            )
        }

        // Delicate gaze reticle dot (visionOS style soft white ring when hovering a panel)
        val isAimingAtWindow = hoveredWindowId != null
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(if (isAimingAtWindow) 16.dp else 6.dp)
                .clip(CircleShape)
                .background(if (isAimingAtWindow) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.45f))
                .border(
                    width = if (isAimingAtWindow) 1.5.dp else 1.dp,
                    color = if (isAimingAtWindow) Color.White.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.55f),
                    shape = CircleShape,
                )
        )

        // Top floating glass capsules
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 780.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Left minimal spatial status pill
                Surface(
                    color = SpaceSurfaceGlass,
                    shape = RoundedCornerShape(32.dp),
                    border = BorderStroke(1.dp, GlassBorder),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val dotColor = when {
                            isPreviewMode -> SpatialAmber
                            trackingQuality == TrackingQuality.TRACKING -> SpatialMint
                            trackingQuality == TrackingQuality.SEARCHING -> GlassWhite
                            trackingQuality == TrackingQuality.LIMITED -> SpatialAmber
                            else -> SpatialRose
                        }
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                        Text(
                            text = if (isPreviewMode) "UI Preview · No AR" else "AirScreens",
                            style = MaterialTheme.typography.titleSmall,
                            color = GlassWhite,
                        )
                        if (!isPreviewMode) {
                            Text(
                                text = "${trackingQuality.label} · ${detectedPlaneCount}p",
                                style = MaterialTheme.typography.labelSmall,
                                color = GlassMuted,
                            )
                        }
                    }
                }

                // Right floating capsule utilities: Cinema Dim, Plane Mesh, Windows, PiP
                Surface(
                    color = SpaceSurfaceGlass,
                    shape = RoundedCornerShape(32.dp),
                    border = BorderStroke(1.dp, GlassBorder),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onToggleDimSlider,
                            modifier = Modifier.testTag("toggle_dim_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.BrightnessMedium,
                                contentDescription = "Cinema room dimmer",
                                tint = if (cinemaDimAlpha > 0.05f || showDimSlider) GlassWhite else GlassMuted,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                        if (!isPreviewMode) {
                            IconButton(
                                onClick = onTogglePlaneMesh,
                                modifier = Modifier.testTag("toggle_planes_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Layers,
                                    contentDescription = if (showPlaneMesh) "Hide detected planes" else "Show detected planes",
                                    tint = if (showPlaneMesh) GlassWhite else GlassSubtle,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                        IconButton(
                            onClick = onOpenWindowsList,
                            modifier = Modifier.testTag("windows_list_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.GridView,
                                contentDescription = "Manage $windowCount windows",
                                tint = GlassWhite,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                        IconButton(
                            onClick = onEnterPip,
                            modifier = Modifier.testTag("pip_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.PictureInPictureAlt,
                                contentDescription = "Enter picture-in-picture mode",
                                tint = GlassWhite,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }
            }

            // Optional floating Cinema Mode dimmer bar
            AnimatedVisibility(
                visible = showDimSlider,
                enter = fadeIn() + slideInVertically { -it / 2 },
                exit = fadeOut() + slideOutVertically { -it / 2 },
            ) {
                Surface(
                    color = SpaceSurfaceGlassStrong,
                    shape = RoundedCornerShape(28.dp),
                    border = BorderStroke(1.dp, GlassBorder),
                    modifier = Modifier.widthIn(max = 320.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("Dim", style = MaterialTheme.typography.labelLarge, color = GlassWhite)
                        Slider(
                            value = cinemaDimAlpha,
                            onValueChange = onCinemaDimChange,
                            valueRange = 0f..0.72f,
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = Color.White,
                                inactiveTrackColor = GlassBorderSoft,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "${(cinemaDimAlpha * 100 / 0.72f).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = GlassMuted,
                            modifier = Modifier.width(34.dp),
                        )
                    }
                }
            }

            // Soft transient status capsule
            AnimatedVisibility(
                visible = statusBanner != null || (!isPreviewMode && activeMode != SpatialMode.INTERACT),
                enter = fadeIn() + slideInVertically { -it / 2 },
                exit = fadeOut() + slideOutVertically { -it / 2 },
            ) {
                val message = statusBanner ?: when (activeMode) {
                    SpatialMode.PLACE -> "Tap a surface or empty air to place window"
                    SpatialMode.MOVE -> "Drag to move · Pinch to resize · Twist to rotate"
                    SpatialMode.PIN_TO_WALL -> "Tap a wall or table plane to snap window flat"
                    SpatialMode.INTERACT -> ""
                }
                Surface(
                    onClick = onDismissBanner,
                    color = SpaceSurfaceGlassStrong,
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, GlassBorder),
                ) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.labelLarge,
                        color = GlassWhite,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                    )
                }
            }
        }

        // Bottom visionOS / Spatial App floating ornament + app dock stack
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .widthIn(max = 780.dp)
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Focused window sleek frosted ornament bar
            AnimatedVisibility(
                visible = focusedWindow != null,
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 },
            ) {
                focusedWindow?.let { win ->
                    FocusedWindowOrnamentBar(
                        window = win,
                        showDistanceSlider = activeMode == SpatialMode.MOVE && !isPreviewMode,
                        isPreviewMode = isPreviewMode,
                        onToggleLock = { onToggleLock(win.id) },
                        onToggleMute = { onToggleMute(win.id) },
                        onVolumeChange = { onVolumeChange(win.id, it) },
                        onDistanceChange = { onDistanceChange(win.id, it) },
                        onOpenUrlBar = { onOpenUrlBar(win.id) },
                        onOpenNoteEditor = { onOpenNoteEditor(win.id) },
                        onWebBack = { onWebBack(win.id) },
                        onWebReload = { onWebReload(win.id) },
                        onPinToWall = onStartPinToWall,
                        onDelete = { onDeleteWindow(win.id) },
                    )
                }
            }

            if (windowCount == 0 && !isPreviewMode) {
                Button(
                    onClick = onPlaceAhead,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FrostedPillSelected,
                        contentColor = SpaceObsidian,
                    ),
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier
                        .height(50.dp)
                        .testTag("place_first_window_button"),
                ) {
                    Icon(Icons.Default.ViewInAr, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Place window 1.5 m ahead", style = MaterialTheme.typography.titleSmall)
                }
            }

            // Iconic floating Spatial App dock capsule (circular app icons + mode toggles)
            Surface(
                color = SpaceSurfaceGlass,
                shape = RoundedCornerShape(36.dp),
                border = BorderStroke(1.dp, GlassBorder),
            ) {
                Row(
                    modifier = Modifier
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0x20FFFFFF), Color.Transparent)
                            )
                        )
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Quick app icons (Spatial App Home Dock feel)
                    SpatialDockAppIcon(
                        icon = Icons.Default.PlayCircle,
                        label = "YouTube",
                        tint = SpatialRose,
                        onClick = { onQuickAddKind(WindowKind.YOUTUBE) },
                        testTag = "dock_youtube_button",
                    )
                    SpatialDockAppIcon(
                        icon = Icons.Default.Language,
                        label = "Browser",
                        tint = Color(0xFF93C5FD),
                        onClick = { onQuickAddKind(WindowKind.BROWSER) },
                        testTag = "dock_browser_button",
                    )
                    SpatialDockAppIcon(
                        icon = Icons.Default.Schedule,
                        label = "Clock",
                        tint = GlassWhite,
                        onClick = { onQuickAddKind(WindowKind.CLOCK) },
                        testTag = "dock_clock_button",
                    )
                    SpatialDockAppIcon(
                        icon = Icons.Default.StickyNote2,
                        label = "Notes",
                        tint = SpatialAmber,
                        onClick = { onQuickAddKind(WindowKind.NOTES) },
                        testTag = "dock_notes_button",
                    )

                    // Hairline divider
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(26.dp)
                            .background(GlassBorderSoft)
                    )

                    SpatialDockToggle(
                        icon = Icons.Default.TouchApp,
                        label = "Use",
                        selected = activeMode == SpatialMode.INTERACT,
                        onClick = { onModeChange(SpatialMode.INTERACT) },
                        testTag = "mode_interact_button",
                    )
                    SpatialDockToggle(
                        icon = Icons.Default.OpenWith,
                        label = "Move",
                        selected = activeMode == SpatialMode.MOVE,
                        onClick = {
                            onModeChange(
                                if (activeMode == SpatialMode.MOVE) SpatialMode.INTERACT
                                else SpatialMode.MOVE
                            )
                        },
                        testTag = "mode_move_button",
                    )
                    if (!isPreviewMode) {
                        SpatialDockToggle(
                            icon = Icons.Default.PushPin,
                            label = "Pin",
                            selected = activeMode == SpatialMode.PIN_TO_WALL,
                            onClick = onStartPinToWall,
                            testTag = "pin_wall_button",
                        )
                    }
                    SpatialDockToggle(
                        icon = Icons.Default.CenterFocusStrong,
                        label = "Reset",
                        selected = false,
                        onClick = onRecenter,
                        testTag = "recenter_button",
                    )
                    SpatialDockToggle(
                        icon = Icons.Default.Add,
                        label = "Add",
                        selected = false,
                        onClick = onOpenAddSheet,
                        testTag = "add_window_button",
                    )
                }
            }
        }
    }
}

@Composable
private fun FocusedWindowOrnamentBar(
    window: WindowConfig,
    showDistanceSlider: Boolean,
    isPreviewMode: Boolean,
    onToggleLock: () -> Unit,
    onToggleMute: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onDistanceChange: (Float) -> Unit,
    onOpenUrlBar: () -> Unit,
    onOpenNoteEditor: () -> Unit,
    onWebBack: () -> Unit,
    onWebReload: () -> Unit,
    onPinToWall: () -> Unit,
    onDelete: () -> Unit,
) {
    val isWeb = window.kind == WindowKind.YOUTUBE || window.kind == WindowKind.BROWSER

    Surface(
        color = SpaceSurfaceGlassStrong,
        shape = RoundedCornerShape(30.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (window.isLocked) SpatialAmber.copy(alpha = 0.72f) else GlassBorder,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = window.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = GlassWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )

                if (isWeb) {
                    IconButton(onClick = onWebBack, modifier = Modifier.testTag("web_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = GlassWhite, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onWebReload, modifier = Modifier.testTag("web_reload_button")) {
                        Icon(Icons.Default.Refresh, "Reload", tint = GlassWhite, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onOpenUrlBar, modifier = Modifier.testTag("open_url_bar_button")) {
                        Icon(Icons.Default.Language, "URL or Search", tint = GlassWhite, modifier = Modifier.size(19.dp))
                    }
                } else if (window.kind == WindowKind.NOTES) {
                    IconButton(onClick = onOpenNoteEditor, modifier = Modifier.testTag("edit_note_button")) {
                        Icon(Icons.Default.Edit, "Edit Note", tint = GlassWhite, modifier = Modifier.size(19.dp))
                    }
                }

                if (!isPreviewMode) {
                    IconButton(onClick = onPinToWall, modifier = Modifier.testTag("focused_pin_button")) {
                        Icon(Icons.Default.PushPin, "Pin to wall", tint = SoftIndigo, modifier = Modifier.size(18.dp))
                    }
                }
                IconButton(onClick = onToggleLock, modifier = Modifier.testTag("toggle_lock_button")) {
                    Icon(
                        imageVector = if (window.isLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                        contentDescription = if (window.isLocked) "Unlock window" else "Lock window",
                        tint = if (window.isLocked) SpatialAmber else GlassWhite,
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_window_button")) {
                    Icon(Icons.Default.DeleteOutline, "Close window", tint = SpatialRose, modifier = Modifier.size(19.dp))
                }
            }

            if (isWeb) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onToggleMute, modifier = Modifier.testTag("toggle_mute_button")) {
                        Icon(
                            imageVector = if (window.isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = if (window.isMuted) "Unmute window" else "Mute window",
                            tint = if (window.isMuted) GlassSubtle else GlassWhite,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Slider(
                        value = if (window.isMuted) 0f else window.volume,
                        onValueChange = onVolumeChange,
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color.White,
                            inactiveTrackColor = GlassBorderSoft,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("window_volume_slider"),
                    )
                    Text(
                        text = if (window.isMuted) "MUTE" else "${(window.volume * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = GlassMuted,
                        modifier = Modifier.width(38.dp),
                    )
                }
            }

            if (showDistanceSlider) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Dist",
                        style = MaterialTheme.typography.labelSmall,
                        color = GlassMuted,
                        modifier = Modifier.padding(start = 12.dp, end = 6.dp),
                    )
                    Slider(
                        value = window.distanceMeters,
                        onValueChange = onDistanceChange,
                        valueRange = 0.6f..4.0f,
                        enabled = !window.isLocked,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color.White,
                            inactiveTrackColor = GlassBorderSoft,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("window_distance_slider"),
                    )
                    Text(
                        text = String.format(Locale.US, "%.1fm", window.distanceMeters),
                        style = MaterialTheme.typography.labelSmall,
                        color = GlassWhite,
                        modifier = Modifier.width(38.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SpatialDockAppIcon(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    testTag: String,
) {
    Surface(
        onClick = onClick,
        color = FrostedPillFill,
        shape = CircleShape,
        border = BorderStroke(1.dp, GlassBorderSoft),
        modifier = Modifier
            .size(48.dp)
            .testTag(testTag),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = "Add $label window",
                tint = tint,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun SpatialDockToggle(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    val bg = if (selected) FrostedPillSelected else Color.Transparent
    val tint = if (selected) SpaceObsidian else GlassWhite
    Surface(
        onClick = onClick,
        color = bg,
        shape = CircleShape,
        modifier = Modifier
            .size(48.dp)
            .testTag(testTag),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
