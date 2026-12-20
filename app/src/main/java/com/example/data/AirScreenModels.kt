package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

enum class WindowKind(val storageKey: String, val label: String) {
    YOUTUBE("youtube", "YouTube"),
    BROWSER("browser", "Browser"),
    CLOCK("clock", "Clock"),
    NOTES("notes", "Notes");

    companion object {
        fun fromKey(key: String): WindowKind =
            entries.firstOrNull { it.storageKey == key } ?: BROWSER
    }
}

enum class SpatialMode(val label: String) {
    INTERACT("Interact"),
    MOVE("Move"),
    PLACE("Place"),
    PIN_TO_WALL("Pin"),
}

sealed interface ArAvailabilityState {
    data object Checking : ArAvailabilityState
    data object Supported : ArAvailabilityState
    data object NeedsInstall : ArAvailabilityState
    data object NeedsUpdate : ArAvailabilityState
    data class Unsupported(val reason: String) : ArAvailabilityState
    data class Error(val message: String) : ArAvailabilityState
}

enum class TrackingQuality(val label: String) {
    TRACKING("6DoF Locked"),
    SEARCHING("Scanning Room"),
    LIMITED("Low Detail"),
    PAUSED("Session Paused"),
}

@Entity(tableName = "spatial_windows")
data class WindowConfig(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val kindKey: String = WindowKind.BROWSER.storageKey,
    val title: String = "Browser",
    val content: String = "https://www.wikipedia.org",
    val widthMeters: Float = 0.88f,
    val heightMeters: Float = 0.495f, // 16:9 default
    val distanceMeters: Float = 1.5f,
    val yawOffsetDeg: Float = 0f,
    val pitchOffsetDeg: Float = 0f,
    val relOffsetX: Float = 0f,
    val relOffsetY: Float = 0f,
    val volume: Float = 0.8f,
    val isMuted: Boolean = false,
    val isLocked: Boolean = false,
    val isPinnedToPlane: Boolean = false,
    val sortOrder: Int = 0,
    val updatedAtMillis: Long = System.currentTimeMillis(),
) {
    val kind: WindowKind
        get() = WindowKind.fromKey(kindKey)
}

data class ActiveTextInputRequest(
    val windowId: String,
    val currentText: String,
    val isWebInput: Boolean,
    val hint: String,
)
