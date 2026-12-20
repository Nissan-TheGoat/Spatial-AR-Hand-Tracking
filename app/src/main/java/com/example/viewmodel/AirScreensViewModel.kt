package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ActiveTextInputRequest
import com.example.data.AirScreenDatabase
import com.example.data.ArAvailabilityState
import com.example.data.PreferencesRepository
import com.example.data.SpatialMode
import com.example.data.TrackingQuality
import com.example.data.UserPreferences
import com.example.data.WindowConfig
import com.example.data.WindowKind
import com.example.data.WindowRepository
import com.example.windows.WindowRegistry
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

sealed interface SpatialCommand {
    data class PlaceAhead(val config: WindowConfig) : SpatialCommand
    data object RecenterArc : SpatialCommand
    data class DeleteWindow(val windowId: String) : SpatialCommand
    data class UpdateDistance(val windowId: String, val distanceMeters: Float) : SpatialCommand
    data class UpdateContent(val windowId: String, val content: String) : SpatialCommand
    data class UpdateVolume(val windowId: String, val volume: Float, val muted: Boolean) : SpatialCommand
    data class InjectText(val windowId: String, val text: String, val submit: Boolean) : SpatialCommand
    data class GoBack(val windowId: String) : SpatialCommand
    data class Reload(val windowId: String) : SpatialCommand
    data class SyncWindowVisual(val window: WindowConfig) : SpatialCommand
}

data class AirScreensUiState(
    val arAvailability: ArAvailabilityState = ArAvailabilityState.Checking,
    val hasCameraPermission: Boolean = false,
    val trackingQuality: TrackingQuality = TrackingQuality.SEARCHING,
    val detectedPlaneCount: Int = 0,
    val activeMode: SpatialMode = SpatialMode.INTERACT,
    val focusedWindowId: String? = null,
    val hoveredWindowId: String? = null,
    val placedWindowIds: Set<String> = emptySet(),
    val pendingPlaceKind: WindowKind = WindowKind.YOUTUBE,
    val statusBanner: String? = null,
    val showAddSheet: Boolean = false,
    val showWindowsSheet: Boolean = false,
    val urlDialogWindowId: String? = null,
    val noteEditorWindowId: String? = null,
    val webKeyboardRequest: ActiveTextInputRequest? = null,
    val isInPipMode: Boolean = false,
    val cinemaDimAlpha: Float = 0f,
    val showDimSlider: Boolean = false,
    val isSpatialPreviewMode: Boolean = false,
    val isHandTrackingMode: Boolean = false,
)

class AirScreensViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: WindowRepository

    init {
        val db = AirScreenDatabase.getInstance(application)
        val prefs = PreferencesRepository(application)
        repository = WindowRepository(db.windowDao(), prefs)
    }

    val savedWindows: StateFlow<List<WindowConfig>> = repository.windows
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val preferences: StateFlow<UserPreferences> = repository.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences())

    private val _uiState = MutableStateFlow(AirScreensUiState())
    val uiState: StateFlow<AirScreensUiState> = _uiState.asStateFlow()

    private val _commands = MutableSharedFlow<SpatialCommand>(extraBufferCapacity = 32)
    val commands: SharedFlow<SpatialCommand> = _commands.asSharedFlow()

    fun setArAvailability(state: ArAvailabilityState) {
        _uiState.update { it.copy(arAvailability = state) }
    }

    fun setCameraPermissionGranted(granted: Boolean) {
        _uiState.update { it.copy(hasCameraPermission = granted) }
    }

    fun acceptSafetyNotice() {
        viewModelScope.launch { repository.setSafetyAccepted(true) }
    }

    fun togglePlaneMesh() {
        val next = !preferences.value.showPlaneMesh
        viewModelScope.launch { repository.setShowPlaneMesh(next) }
    }

    fun setMode(mode: SpatialMode) {
        _uiState.update { it.copy(activeMode = mode) }
    }

    fun setTrackingStatus(quality: TrackingQuality, planeCount: Int) {
        _uiState.update {
            if (it.trackingQuality == quality && it.detectedPlaneCount == planeCount) it
            else it.copy(trackingQuality = quality, detectedPlaneCount = planeCount)
        }
    }

    fun setFocusedWindow(windowId: String?) {
        _uiState.update { it.copy(focusedWindowId = windowId) }
    }

    fun setHoveredWindow(windowId: String?) {
        _uiState.update { if (it.hoveredWindowId == windowId) it else it.copy(hoveredWindowId = windowId) }
    }

    fun markWindowPlaced(windowId: String) {
        _uiState.update { it.copy(placedWindowIds = it.placedWindowIds + windowId, focusedWindowId = windowId) }
    }

    fun clearBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }

    fun showBanner(message: String) {
        _uiState.update { it.copy(statusBanner = message) }
    }

    fun setInPipMode(inPip: Boolean) {
        _uiState.update { it.copy(isInPipMode = inPip) }
    }

    fun toggleDimSlider() {
        _uiState.update { it.copy(showDimSlider = !it.showDimSlider) }
    }

    fun setCinemaDimAlpha(alpha: Float) {
        _uiState.update { it.copy(cinemaDimAlpha = alpha.coerceIn(0f, 0.72f)) }
    }

    fun setSpatialPreviewMode(enabled: Boolean) {
        _uiState.update { it.copy(isSpatialPreviewMode = enabled, isHandTrackingMode = false) }
        if (enabled && savedWindows.value.isEmpty()) {
            seedPreviewWindows()
        }
    }

    fun setHandTrackingMode(enabled: Boolean) {
        _uiState.update { it.copy(isHandTrackingMode = enabled, isSpatialPreviewMode = false) }
    }

    fun seedPreviewWindows() {
        if (savedWindows.value.isNotEmpty()) return
        val defaults = listOf(WindowKind.YOUTUBE, WindowKind.CLOCK, WindowKind.NOTES).mapIndexed { idx, kind ->
            val spec = WindowRegistry.get(kind)
            WindowConfig(
                kindKey = kind.storageKey,
                title = spec.defaultTitle,
                content = spec.defaultContent,
                widthMeters = spec.defaultWidthMeters,
                heightMeters = spec.defaultWidthMeters / spec.defaultAspectRatio,
                distanceMeters = 1.5f,
                relOffsetX = when (idx) { 0 -> 0f; 1 -> 0.58f; else -> -0.58f },
                relOffsetY = when (idx) { 0 -> -0.04f; 1 -> -0.02f; else -> 0.04f },
                volume = if (spec.supportsAudio) 0.8f else 0f,
                sortOrder = idx,
            )
        }
        viewModelScope.launch {
            repository.saveWindows(defaults)
            _uiState.update { it.copy(focusedWindowId = defaults.firstOrNull()?.id) }
        }
    }

    fun setShowAddSheet(show: Boolean) {
        _uiState.update { it.copy(showAddSheet = show) }
    }

    fun setShowWindowsSheet(show: Boolean) {
        _uiState.update { it.copy(showWindowsSheet = show) }
    }

    fun setPendingPlaceKind(kind: WindowKind) {
        _uiState.update { it.copy(pendingPlaceKind = kind, activeMode = SpatialMode.PLACE, showAddSheet = false) }
    }

    fun placeNewWindowAhead(kind: WindowKind) {
        val spec = WindowRegistry.get(kind)
        val width = spec.defaultWidthMeters
        val height = width / spec.defaultAspectRatio
        val config = WindowConfig(
            id = UUID.randomUUID().toString(),
            kindKey = kind.storageKey,
            title = spec.defaultTitle,
            content = spec.defaultContent,
            widthMeters = width,
            heightMeters = height,
            distanceMeters = 1.5f,
            volume = if (spec.supportsAudio) 0.8f else 0f,
            isMuted = false,
            isLocked = false,
            sortOrder = savedWindows.value.size,
        )
        viewModelScope.launch {
            repository.saveWindow(config)
            _uiState.update {
                it.copy(
                    focusedWindowId = config.id,
                    showAddSheet = false,
                    activeMode = SpatialMode.INTERACT,
                    statusBanner = "${spec.displayName} placed 1.5 m ahead",
                )
            }
            _commands.emit(SpatialCommand.PlaceAhead(config))
        }
    }

    fun recordWindowPlacedInScene(config: WindowConfig) {
        viewModelScope.launch {
            repository.saveWindow(config)
            _uiState.update {
                it.copy(
                    focusedWindowId = config.id,
                    placedWindowIds = it.placedWindowIds + config.id,
                    activeMode = SpatialMode.INTERACT,
                )
            }
        }
    }

    fun updateWindowTransform(windowId: String, widthMeters: Float, heightMeters: Float, distanceMeters: Float, yawDeg: Float) {
        val existing = savedWindows.value.firstOrNull { it.id == windowId } ?: return
        val updated = existing.copy(
            widthMeters = widthMeters.coerceIn(0.35f, 2.8f),
            heightMeters = heightMeters.coerceIn(0.2f, 1.8f),
            distanceMeters = distanceMeters.coerceIn(0.6f, 4.0f),
            yawOffsetDeg = yawDeg,
        )
        viewModelScope.launch { repository.saveWindow(updated) }
    }

    fun setWindowDistance(windowId: String, distanceMeters: Float) {
        val clamped = distanceMeters.coerceIn(0.6f, 4.0f)
        val existing = savedWindows.value.firstOrNull { it.id == windowId } ?: return
        val updated = existing.copy(distanceMeters = clamped)
        viewModelScope.launch {
            repository.saveWindow(updated)
            _commands.emit(SpatialCommand.UpdateDistance(windowId, clamped))
        }
    }

    fun updateWindowTitle(windowId: String, title: String) {
        val existing = savedWindows.value.firstOrNull { it.id == windowId } ?: return
        if (existing.title == title) return
        val updated = existing.copy(title = title.take(36))
        viewModelScope.launch {
            repository.saveWindow(updated)
            _commands.emit(SpatialCommand.SyncWindowVisual(updated))
        }
    }

    fun updateWindowContent(windowId: String, content: String, pushToRenderer: Boolean = true) {
        val existing = savedWindows.value.firstOrNull { it.id == windowId } ?: return
        val updated = existing.copy(content = content)
        viewModelScope.launch {
            repository.saveWindow(updated)
            if (pushToRenderer) {
                _commands.emit(SpatialCommand.UpdateContent(windowId, content))
            }
        }
    }

    fun updateWindowVolume(windowId: String, volume: Float, muted: Boolean) {
        val existing = savedWindows.value.firstOrNull { it.id == windowId } ?: return
        val updated = existing.copy(volume = volume.coerceIn(0f, 1f), isMuted = muted)
        viewModelScope.launch {
            repository.saveWindow(updated)
            _commands.emit(SpatialCommand.UpdateVolume(windowId, updated.volume, updated.isMuted))
        }
    }

    fun toggleWindowMute(windowId: String) {
        val existing = savedWindows.value.firstOrNull { it.id == windowId } ?: return
        updateWindowVolume(windowId, existing.volume, !existing.isMuted)
    }

    fun toggleWindowLock(windowId: String) {
        val existing = savedWindows.value.firstOrNull { it.id == windowId } ?: return
        val updated = existing.copy(isLocked = !existing.isLocked)
        viewModelScope.launch {
            repository.saveWindow(updated)
            _commands.emit(SpatialCommand.SyncWindowVisual(updated))
            showBanner(if (updated.isLocked) "Window locked in place" else "Window unlocked")
        }
    }

    fun deleteWindow(windowId: String) {
        viewModelScope.launch {
            repository.deleteWindow(windowId)
            _uiState.update { state ->
                state.copy(
                    focusedWindowId = if (state.focusedWindowId == windowId) null else state.focusedWindowId,
                    placedWindowIds = state.placedWindowIds - windowId,
                    statusBanner = "Window removed",
                )
            }
            _commands.emit(SpatialCommand.DeleteWindow(windowId))
        }
    }

    fun recenterAllWindows() {
        viewModelScope.launch {
            if (savedWindows.value.isEmpty()) {
                placeNewWindowAhead(WindowKind.YOUTUBE)
            } else {
                _commands.emit(SpatialCommand.RecenterArc)
                showBanner("Windows arranged in front of you")
            }
        }
    }

    fun openUrlDialog(windowId: String) {
        _uiState.update { it.copy(urlDialogWindowId = windowId) }
    }

    fun closeUrlDialog() {
        _uiState.update { it.copy(urlDialogWindowId = null) }
    }

    fun openNoteEditor(windowId: String) {
        _uiState.update { it.copy(noteEditorWindowId = windowId) }
    }

    fun closeNoteEditor() {
        _uiState.update { it.copy(noteEditorWindowId = null) }
    }

    fun onWebTextInputRequested(request: ActiveTextInputRequest) {
        _uiState.update { it.copy(webKeyboardRequest = request) }
    }

    fun dismissWebKeyboard() {
        _uiState.update { it.copy(webKeyboardRequest = null) }
    }

    fun sendWebTextInput(windowId: String, text: String, submit: Boolean) {
        viewModelScope.launch {
            _commands.emit(SpatialCommand.InjectText(windowId, text, submit))
            if (submit) dismissWebKeyboard()
        }
    }

    fun goBack(windowId: String) {
        viewModelScope.launch { _commands.emit(SpatialCommand.GoBack(windowId)) }
    }

    fun reload(windowId: String) {
        viewModelScope.launch { _commands.emit(SpatialCommand.Reload(windowId)) }
    }

    fun updateWindowPinnedState(windowId: String, pinned: Boolean) {
        val existing = savedWindows.value.firstOrNull { it.id == windowId } ?: return
        viewModelScope.launch {
            repository.saveWindow(existing.copy(isPinnedToPlane = pinned))
        }
    }
}
