package com.example.ar

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.example.data.ArAvailabilityState
import com.google.ar.core.ArCoreApk
import com.google.ar.core.exceptions.UnavailableApkTooOldException
import com.google.ar.core.exceptions.UnavailableDeviceNotCompatibleException
import com.google.ar.core.exceptions.UnavailableUserDeclinedInstallationException

object ArAvailabilityHelper {

    private const val ARCORE_PACKAGE = "com.google.ar.core"
    private const val PLAY_STORE_PACKAGE = "com.android.vending"
    private const val PLAY_INSTALL_ACTION = "com.google.android.play.core.install.BIND_INSTALL_SERVICE"

    fun checkAvailability(context: Context): ArAvailabilityState {
        // Avoid triggering E/ARCore-InstallService bind errors when Play Store install service
        // is missing, disabled, or not bindable (e.g., streaming/local emulators or AOSP devices).
        val arCoreInstalled = isPackageInstalledAndEnabled(context, ARCORE_PACKAGE)
        val canBindPlayStore = canBindPlayInstallService(context)

        if (isLikelyEmulator() && !arCoreInstalled) {
            return ArAvailabilityState.Unsupported(
                "Running on an emulator without Google Play Services for AR. " +
                    "Install AirScreens on a physical ARCore-certified Android phone for 6DoF tracking."
            )
        }

        if (!arCoreInstalled && !canBindPlayStore) {
            return ArAvailabilityState.Unsupported(
                "Google Play Store install service is unavailable on this device. " +
                    "ARCore requires Google Play Services for AR on a certified Android phone."
            )
        }

        return try {
            val availability = ArCoreApk.getInstance().checkAvailability(context)
            when (availability) {
                ArCoreApk.Availability.SUPPORTED_INSTALLED -> ArAvailabilityState.Supported
                ArCoreApk.Availability.SUPPORTED_APK_TOO_OLD -> ArAvailabilityState.NeedsUpdate
                ArCoreApk.Availability.SUPPORTED_NOT_INSTALLED -> ArAvailabilityState.NeedsInstall
                ArCoreApk.Availability.UNKNOWN_CHECKING -> {
                    if (!canBindPlayStore) {
                        ArAvailabilityState.Unsupported(
                            "Google Play Store install service could not be reached to check ARCore support."
                        )
                    } else {
                        ArAvailabilityState.Checking
                    }
                }
                ArCoreApk.Availability.UNKNOWN_TIMED_OUT,
                ArCoreApk.Availability.UNKNOWN_ERROR,
                -> ArAvailabilityState.Error(
                    "Unable to verify ARCore support right now. Ensure Google Play Store and Google Play Services for AR are up to date."
                )
                ArCoreApk.Availability.UNSUPPORTED_DEVICE_NOT_CAPABLE ->
                    ArAvailabilityState.Unsupported(
                        "This device does not meet ARCore hardware requirements (motion sensors + calibrated camera)."
                    )
                else -> ArAvailabilityState.Unsupported(
                    "ARCore is not available on this device."
                )
            }
        } catch (t: Throwable) {
            ArAvailabilityState.Unsupported(
                t.localizedMessage ?: "ARCore check failed on this device."
            )
        }
    }

    /**
     * Requests Google Play Services for AR install/update if needed.
     * Guards against unbound Play Store install service errors and falls back to opening Play Store directly.
     */
    fun requestInstallIfNeeded(
        activity: Activity,
        userRequestedInstall: Boolean,
    ): ArAvailabilityState {
        if (!canBindPlayInstallService(activity)) {
            if (userRequestedInstall) {
                val opened = openPlayStoreForArCore(activity)
                return if (opened) {
                    ArAvailabilityState.NeedsInstall
                } else {
                    ArAvailabilityState.Unsupported(
                        "Google Play Store install service is unavailable on this device. " +
                            "Install Google Play Services for AR manually or run on a certified phone."
                    )
                }
            }
            return ArAvailabilityState.Unsupported(
                "Google Play Store install service could not be bound on this device."
            )
        }

        return try {
            when (ArCoreApk.getInstance().requestInstall(activity, userRequestedInstall)) {
                ArCoreApk.InstallStatus.INSTALLED -> ArAvailabilityState.Supported
                ArCoreApk.InstallStatus.INSTALL_REQUESTED -> ArAvailabilityState.NeedsInstall
            }
        } catch (_: UnavailableApkTooOldException) {
            ArAvailabilityState.NeedsUpdate
        } catch (_: UnavailableUserDeclinedInstallationException) {
            ArAvailabilityState.NeedsInstall
        } catch (_: UnavailableDeviceNotCompatibleException) {
            ArAvailabilityState.Unsupported("This device is not ARCore certified.")
        } catch (t: Throwable) {
            if (userRequestedInstall && openPlayStoreForArCore(activity)) {
                ArAvailabilityState.NeedsInstall
            } else {
                ArAvailabilityState.Error(
                    t.localizedMessage ?: "Could not bind Google Play Store to install ARCore."
                )
            }
        }
    }

    /**
     * Opens Google Play Services for AR directly in Play Store (or browser fallback).
     */
    fun openPlayStoreForArCore(context: Context): Boolean {
        val marketIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("market://details?id=$ARCORE_PACKAGE"),
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(marketIntent)
            true
        } catch (_: ActivityNotFoundException) {
            try {
                val webIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://play.google.com/store/apps/details?id=$ARCORE_PACKAGE"),
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(webIntent)
                true
            } catch (_: Throwable) {
                false
            }
        } catch (_: Throwable) {
            false
        }
    }

    private fun isPackageInstalledAndEnabled(context: Context, packageName: String): Boolean {
        return try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getApplicationInfo(
                    packageName,
                    PackageManager.ApplicationInfoFlags.of(0),
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getApplicationInfo(packageName, 0)
            }
            info.enabled
        } catch (_: PackageManager.NameNotFoundException) {
            false
        } catch (_: Throwable) {
            false
        }
    }

    private fun canBindPlayInstallService(context: Context): Boolean {
        if (!isPackageInstalledAndEnabled(context, PLAY_STORE_PACKAGE)) return false
        return try {
            val intent = Intent(PLAY_INSTALL_ACTION).setPackage(PLAY_STORE_PACKAGE)
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.resolveService(
                    intent,
                    PackageManager.ResolveInfoFlags.of(0),
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.resolveService(intent, 0)
            }
            resolved != null
        } catch (_: Throwable) {
            false
        }
    }

    private fun isLikelyEmulator(): Boolean {
        val fingerprint = Build.FINGERPRINT.lowercase()
        val model = Build.MODEL.lowercase()
        val hardware = Build.HARDWARE.lowercase()
        val product = Build.PRODUCT.lowercase()
        return fingerprint.startsWith("generic") ||
            fingerprint.startsWith("unknown") ||
            fingerprint.contains("emulator") ||
            model.contains("google_sdk") ||
            model.contains("emulator") ||
            model.contains("android sdk built for") ||
            hardware.contains("goldfish") ||
            hardware.contains("ranchu") ||
            hardware.contains("cutf") ||
            product.contains("sdk_gphone") ||
            product.contains("emulator")
    }
}
