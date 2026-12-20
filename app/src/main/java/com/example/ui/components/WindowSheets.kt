package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.StickyNote2
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.ActiveTextInputRequest
import com.example.data.WindowConfig
import com.example.data.WindowKind
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassBorderCyan
import com.example.ui.theme.GlassMuted
import com.example.ui.theme.GlassWhite
import com.example.ui.theme.SoftIndigo
import com.example.ui.theme.SpaceObsidian
import com.example.ui.theme.SpaceSlate
import com.example.ui.theme.SpaceSurface
import com.example.ui.theme.SpaceSurfaceGlassStrong
import com.example.ui.theme.SpatialAmber
import com.example.ui.theme.SpatialRose
import com.example.windows.WindowRegistry

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddWindowSheet(
    xrCapabilityLabel: String,
    onPlaceAhead: (WindowKind) -> Unit,
    onTapToPlace: (WindowKind) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SpaceSlate,
        contentColor = GlassWhite,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Add Floating Window",
                style = MaterialTheme.typography.headlineSmall,
                color = GlassWhite,
            )
            Text(
                text = "Place 1.5 m ahead instantly, or tap a real surface/wall. • $xrCapabilityLabel",
                style = MaterialTheme.typography.bodyMedium,
                color = GlassMuted,
            )

            WindowRegistry.all().forEach { type ->
                val icon = when (type.kind) {
                    WindowKind.YOUTUBE -> Icons.Default.PlayCircle
                    WindowKind.BROWSER -> Icons.Default.Language
                    WindowKind.CLOCK -> Icons.Default.Schedule
                    WindowKind.NOTES -> Icons.Default.StickyNote2
                }
                val tint = when (type.kind) {
                    WindowKind.YOUTUBE -> SpatialRose
                    WindowKind.BROWSER -> ElectricCyan
                    WindowKind.CLOCK -> SoftIndigo
                    WindowKind.NOTES -> SpatialAmber
                }
                Surface(
                    color = SpaceSurface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, GlassBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            color = tint.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.size(44.dp),
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = type.displayName,
                                tint = tint,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(type.displayName, style = MaterialTheme.typography.titleMedium, color = GlassWhite)
                            Text(type.description, style = MaterialTheme.typography.bodyMedium, color = GlassMuted)
                        }
                        IconButton(
                            onClick = { onTapToPlace(type.kind) },
                            modifier = Modifier.testTag("tap_place_${type.kind.storageKey}"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.AddLocationAlt,
                                contentDescription = "Tap surface to place ${type.displayName}",
                                tint = SoftIndigo,
                            )
                        }
                        IconButton(
                            onClick = { onPlaceAhead(type.kind) },
                            modifier = Modifier.testTag("place_ahead_${type.kind.storageKey}"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.ViewInAr,
                                contentDescription = "Place ${type.displayName} 1.5 m ahead",
                                tint = ElectricCyan,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WindowsManagerSheet(
    windows: List<WindowConfig>,
    focusedWindowId: String?,
    onFocusWindow: (String) -> Unit,
    onToggleLock: (String) -> Unit,
    onToggleMute: (String) -> Unit,
    onDeleteWindow: (String) -> Unit,
    onRecenterAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = SpaceSlate,
        contentColor = GlassWhite,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Saved Windows (${windows.size})",
                    style = MaterialTheme.typography.headlineSmall,
                )
                TextButton(onClick = {
                    onRecenterAll()
                    onDismiss()
                }) {
                    Text("Recenter Arc", color = ElectricCyan)
                }
            }

            if (windows.isEmpty()) {
                Text(
                    text = "No floating windows yet. Tap Add to place YouTube, Browser, Clock, or Notes in your room.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = GlassMuted,
                    modifier = Modifier.padding(vertical = 20.dp),
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(windows, key = { it.id }) { win ->
                        val isSelected = win.id == focusedWindowId
                        Surface(
                            color = if (isSelected) ElectricCyan.copy(alpha = 0.12f) else SpaceSurface,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, if (isSelected) GlassBorderCyan else GlassBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onFocusWindow(win.id)
                                    onDismiss()
                                },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = win.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = GlassWhite,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${win.kind.label} • ${win.content.take(40)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = GlassMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (win.kind == WindowKind.YOUTUBE || win.kind == WindowKind.BROWSER) {
                                    IconButton(onClick = { onToggleMute(win.id) }) {
                                        Icon(
                                            if (win.isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                            contentDescription = "Toggle mute",
                                            tint = if (win.isMuted) GlassMuted else ElectricCyan,
                                        )
                                    }
                                }
                                IconButton(onClick = { onToggleLock(win.id) }) {
                                    Icon(
                                        if (win.isLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                                        contentDescription = "Toggle lock",
                                        tint = if (win.isLocked) SpatialAmber else GlassWhite,
                                    )
                                }
                                IconButton(onClick = { onDeleteWindow(win.id) }) {
                                    Icon(Icons.Default.DeleteOutline, "Delete", tint = SpatialRose)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UrlSearchDialog(
    window: WindowConfig,
    onSubmit: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val isYouTube = window.kind == WindowKind.YOUTUBE
    var query by remember(window.id) { mutableStateOf(window.content) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    val quickLinks = if (isYouTube) {
        listOf(
            "YouTube Home" to "https://m.youtube.com",
            "Lo-Fi Beats" to "lofi hip hop radio",
            "Nature 4K" to "4K nature relaxation",
            "Tech News" to "android xr demo",
        )
    } else {
        listOf(
            "Wikipedia" to "https://www.wikipedia.org",
            "DuckDuckGo" to "https://duckduckgo.com",
            "Hacker News" to "https://news.ycombinator.com",
            "GitHub" to "https://github.com",
        )
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = SpaceSurfaceGlassStrong,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, GlassBorderCyan),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = if (isYouTube) "YouTube URL or Search" else "Browser URL or Search",
                    style = MaterialTheme.typography.titleMedium,
                    color = GlassWhite,
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text(if (isYouTube) "Search videos or paste YouTube URL" else "https://… or search term") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { onSubmit(query) }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = GlassBorder,
                        focusedTextColor = GlassWhite,
                        unfocusedTextColor = GlassWhite,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .testTag("url_input_field"),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    quickLinks.forEach { (label, url) ->
                        AssistChip(
                            onClick = { onSubmit(url) },
                            label = { Text(label) },
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel", color = GlassMuted) }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onSubmit(query) },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = SpaceObsidian),
                        modifier = Modifier.testTag("url_go_button"),
                    ) { Text("Open") }
                }
            }
        }
    }
}

@Composable
fun NoteEditorDialog(
    window: WindowConfig,
    onSave: (title: String, body: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var title by remember(window.id) { mutableStateOf(window.title) }
    var body by remember(window.id) { mutableStateOf(window.content) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = SpaceSurfaceGlassStrong,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, SoftIndigo),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Edit Spatial Note",
                    style = MaterialTheme.typography.titleMedium,
                    color = GlassWhite,
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SoftIndigo,
                        unfocusedBorderColor = GlassBorder,
                        focusedTextColor = GlassWhite,
                        unfocusedTextColor = GlassWhite,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    label = { Text("Note content") },
                    minLines = 5,
                    maxLines = 9,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SoftIndigo,
                        unfocusedBorderColor = GlassBorder,
                        focusedTextColor = GlassWhite,
                        unfocusedTextColor = GlassWhite,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .testTag("note_body_input"),
                )
                Text(
                    text = "Saved locally on your device.",
                    style = MaterialTheme.typography.labelSmall,
                    color = GlassMuted,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    OutlinedButton(onClick = onDismiss) { Text("Cancel", color = GlassMuted) }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onSave(title.ifBlank { "Spatial Note" }, body) },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = SpaceObsidian),
                        modifier = Modifier.testTag("save_note_button"),
                    ) { Text("Save") }
                }
            }
        }
    }
}

@Composable
fun WebKeyboardBridgeBar(
    request: ActiveTextInputRequest,
    onSend: (text: String, submit: Boolean) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var text by remember(request.windowId, request.currentText) { mutableStateOf(request.currentText) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(request) { focusRequester.requestFocus() }

    Surface(
        color = SpaceSurfaceGlassStrong,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, GlassBorderCyan),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, "Close keyboard", tint = GlassMuted)
            }
            OutlinedTextField(
                value = text,
                onValueChange = {
                    text = it
                    onSend(it, false)
                },
                placeholder = { Text(request.hint) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { onSend(text, true) }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ElectricCyan,
                    unfocusedBorderColor = GlassBorder,
                    focusedTextColor = GlassWhite,
                    unfocusedTextColor = GlassWhite,
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(54.dp)
                    .focusRequester(focusRequester)
                    .testTag("web_keyboard_input"),
            )
            IconButton(onClick = { onSend(text, true) }) {
                Icon(Icons.AutoMirrored.Filled.Send, "Submit text", tint = ElectricCyan)
            }
        }
    }
}
