package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.StickyNote2
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.data.WindowConfig
import com.example.data.WindowKind
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassMuted
import com.example.ui.theme.GlassWhite
import com.example.ui.theme.SpatialAmber
import com.example.ui.theme.SpatialRose
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Interactive visionOS / The Spatial App UI preview for emulators or non-ARCore devices.
 * Clearly badged "UI Preview · No AR" — showcases the exact frosted smoke-glass floating windows,
 * perspective arc, specular white rims, floating bottom grab bars, dismiss orbs, and Cinema Mode.
 */
@Composable
fun SpatialPreviewHost(
    windows: List<WindowConfig>,
    focusedWindowId: String?,
    onFocusWindow: (String) -> Unit,
    onDeleteWindow: (String) -> Unit,
    onOpenUrlBar: (String) -> Unit,
    onOpenNoteEditor: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Live local time tick for the preview Clock panel
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            delay(1000L)
        }
    }

    val dragOffsetsX = remember { mutableStateMapOf<String, Float>() }
    val dragOffsetsY = remember { mutableStateMapOf<String, Float>() }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val density = androidx.compose.ui.platform.LocalDensity.current
        val maxWidthPx = with(density) { maxWidth.toPx() }
        val maxHeightPx = with(density) { maxHeight.toPx() }
        val isCompactPortrait = maxWidth < 600.dp

        // Simulated room passthrough backdrop
        Image(
            painter = painterResource(id = R.drawable.img_spatial_hero_1797765571669),
            contentDescription = "Room backdrop for spatial UI preview",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0x28000000), Color(0x8806070A))
                    )
                )
        )

        // Render floating frosted glass panels in a curved arc
        windows.forEachIndexed { index, win ->
            val isFocused = win.id == focusedWindowId
            val spreadIndex = index - (windows.size - 1) / 2f
            val baseX = spreadIndex * (if (isCompactPortrait) maxWidthPx * 0.28f else maxWidthPx * 0.30f)
            val baseY = (if (isFocused) -maxHeightPx * 0.03f else (kotlin.math.abs(spreadIndex) * 18f))

            val offX = dragOffsetsX[win.id] ?: baseX
            val offY = dragOffsetsY[win.id] ?: baseY

            val targetScale by animateFloatAsState(
                targetValue = if (isFocused) 1.0f else 0.88f,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 320f),
                label = "preview_scale",
            )
            val targetRotY by animateFloatAsState(
                targetValue = if (isFocused) 0f else (-spreadIndex * 14f).coerceIn(-22f, 22f),
                animationSpec = spring(dampingRatio = 0.8f, stiffness = 260f),
                label = "preview_roty",
            )

            val panelWidth = if (isCompactPortrait) 292.dp else 360.dp

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.Center)
                    .zIndex(if (isFocused) 10f else index.toFloat())
                    .offset { IntOffset(offX.roundToInt(), offY.roundToInt()) }
                    .graphicsLayer {
                        scaleX = targetScale
                        scaleY = targetScale
                        rotationY = targetRotY
                        cameraDistance = 16f * density.density
                        shadowElevation = if (isFocused) 34f else 18f
                    }
                    .pointerInput(win.id, win.isLocked) {
                        detectDragGestures(
                            onDragStart = { onFocusWindow(win.id) },
                            onDrag = { change, dragAmount ->
                                if (!win.isLocked) {
                                    change.consume()
                                    dragOffsetsX[win.id] = (dragOffsetsX[win.id] ?: baseX) + dragAmount.x
                                    dragOffsetsY[win.id] = (dragOffsetsY[win.id] ?: baseY) + dragAmount.y
                                }
                            }
                        )
                    }
            ) {
                // Main rounded frosted glass window slab
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = Color(0xBD1E2027),
                    border = BorderStroke(
                        width = if (isFocused) 1.5.dp else 1.dp,
                        color = when {
                            win.isLocked -> SpatialAmber.copy(alpha = 0.82f)
                            isFocused -> Color.White.copy(alpha = 0.82f)
                            else -> Color.White.copy(alpha = 0.34f)
                        },
                    ),
                    modifier = Modifier
                        .width(panelWidth)
                        .aspectRatio(16f / 9f)
                        .clickable {
                            onFocusWindow(win.id)
                            when (win.kind) {
                                WindowKind.NOTES -> onOpenNoteEditor(win.id)
                                WindowKind.YOUTUBE, WindowKind.BROWSER -> onOpenUrlBar(win.id)
                                WindowKind.CLOCK -> Unit
                            }
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color(0x2EFFFFFF),
                                        Color(0x0AFFFFFF),
                                        Color(0x24000000),
                                    )
                                )
                            )
                    ) {
                        when (win.kind) {
                            WindowKind.YOUTUBE -> PreviewMediaPanel(win, isYouTube = true)
                            WindowKind.BROWSER -> PreviewMediaPanel(win, isYouTube = false)
                            WindowKind.CLOCK -> PreviewClockPanel(now)
                            WindowKind.NOTES -> PreviewNotesPanel(win)
                        }
                        if (win.isLocked) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = "Locked",
                                tint = SpatialAmber,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(12.dp)
                                    .size(16.dp),
                            )
                        }
                    }
                }

                // Iconic visionOS / Spatial App floating bottom grab bar + dismiss orb
                Spacer(Modifier.height(9.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(48.dp)
                            .clickable { onDeleteWindow(win.id) },
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0x66252730),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.32f)),
                            modifier = Modifier.size(22.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close ${win.title}",
                                    tint = Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .width(88.dp)
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(
                                if (isFocused) Color.White.copy(alpha = 0.88f)
                                else Color.White.copy(alpha = 0.42f)
                            )
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewMediaPanel(window: WindowConfig, isYouTube: Boolean) {
    Column(modifier = Modifier.fillMaxSize()) {
        // Minimal frosted top bar with centered URL pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0x33FFFFFF))
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = if (isYouTube) Icons.Default.PlayCircle else Icons.Default.Language,
                contentDescription = null,
                tint = if (isYouTube) SpatialRose else Color(0xFF93C5FD),
                modifier = Modifier.size(15.dp),
            )
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0x28FFFFFF),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = window.content.removePrefix("https://").removePrefix("www.").take(32),
                    style = MaterialTheme.typography.labelSmall,
                    color = GlassWhite.copy(alpha = 0.86f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                )
            }
        }

        // Body visual
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(
                    if (isYouTube) Brush.linearGradient(
                        listOf(Color(0xFF281722), Color(0xFF161A28))
                    ) else Brush.linearGradient(
                        listOf(Color(0xFF1D2230), Color(0xFF151821))
                    )
                ),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color(0x33FFFFFF),
                    border = BorderStroke(1.dp, GlassBorder),
                    modifier = Modifier.size(46.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isYouTube) Icons.Default.PlayArrow else Icons.Default.Language,
                            contentDescription = null,
                            tint = GlassWhite,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
                Text(
                    text = if (isYouTube) "Live YouTube WebView on ARCore Phone" else "Interactive Browser WebView on ARCore Phone",
                    style = MaterialTheme.typography.labelSmall,
                    color = GlassMuted,
                )
            }
        }
    }
}

@Composable
private fun PreviewClockPanel(now: LocalDateTime) {
    val timeFmt = remember { DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault()) }
    val dateFmt = remember { DateTimeFormatter.ofPattern("EEEE · MMM d", Locale.getDefault()) }
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Default.Schedule,
                contentDescription = null,
                tint = GlassWhite.copy(alpha = 0.65f),
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = now.format(timeFmt),
                fontSize = 48.sp,
                fontWeight = FontWeight.Medium,
                color = GlassWhite,
            )
            Text(
                text = now.format(dateFmt),
                style = MaterialTheme.typography.labelLarge,
                color = GlassMuted,
            )
        }
    }
}

@Composable
private fun PreviewNotesPanel(window: WindowConfig) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Default.StickyNote2,
                contentDescription = null,
                tint = SpatialAmber,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = window.title,
                style = MaterialTheme.typography.titleSmall,
                color = GlassWhite,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Color(0x28FFFFFF))
        )
        Text(
            text = window.content,
            style = MaterialTheme.typography.bodyMedium,
            color = GlassWhite.copy(alpha = 0.90f),
            maxLines = 5,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
