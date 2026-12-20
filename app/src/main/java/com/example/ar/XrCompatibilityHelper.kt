package com.example.ar

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/**
 * Stretch-goal readiness helper for future Android XR / projected glasses devices.
 * Uses safe runtime feature checks so the app compiles and runs on standard Android 8.0+ phones
 * without requiring the Android XR SDK to be bundled.
 */
object XrCompatibilityHelper {

    private const val FEATURE_XR_API_SPATIAL = "android.software.xr.api.spatial"
    private const val FEATURE_XR_API_OPENXR = "android.software.xr.api.openxr"

    data class XrCapabilityReport(
        val isSpatialXrDevice: Boolean,
        val supportsOpenXr: Boolean,
        val modeLabel: String,
    )

    fun inspectDevice(context: Context): XrCapabilityReport {
        val pm: PackageManager = context.packageManager
        val hasSpatial = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            pm.hasSystemFeature(FEATURE_XR_API_SPATIAL)
        } else {
            false
        }
        val hasOpenXr = pm.hasSystemFeature(FEATURE_XR_API_OPENXR)
        val label = when {
            hasSpatial -> "Android XR Spatial Mode Available"
            hasOpenXr -> "OpenXR Runtime Detected"
            else -> "Phone ARCore Pass-through"
        }
        return XrCapabilityReport(
            isSpatialXrDevice = hasSpatial,
            supportsOpenXr = hasOpenXr,
            modeLabel = label,
        )
    }
}
