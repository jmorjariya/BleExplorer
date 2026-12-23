package com.example.bleexplorer.core.permissions

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/** Result of evaluating the runtime permissions needed for BLE. */
enum class PermissionStatus {
    /** Every required permission is granted. */
    GRANTED,

    /** Never requested in this install; a system dialog can be shown. */
    NOT_REQUESTED,

    /** Denied, but Android will still show the dialog (rationale should be explained). */
    DENIED,

    /** Denied with "don't ask again"; only the app settings page can grant it now. */
    PERMANENTLY_DENIED,
}

/**
 * Computes which runtime permissions BLE needs on the running Android version.
 *
 * - Android 12+ (API 31): `BLUETOOTH_SCAN` (declared `neverForLocation`) and
 *   `BLUETOOTH_CONNECT`. No location permission is needed or requested.
 * - Android 10–11 (API 29–30): `ACCESS_FINE_LOCATION` is required to receive scan results.
 * - Android 8–9 (API 26–28): `ACCESS_FINE_LOCATION` also satisfies the coarse requirement.
 *
 * Background location is never requested: the app scans only while visible.
 * `BLUETOOTH` / `BLUETOOTH_ADMIN` on API ≤ 30 are install-time permissions, granted by the
 * manifest alone.
 */
// Permission names are compile-time string constants; every use is guarded by an sdkInt check.
@android.annotation.SuppressLint("InlinedApi")
object BlePermissions {

    /**
     * Lists the runtime permissions to request on [sdkInt].
     *
     * @param sdkInt Android API level, defaulting to the running device.
     * @return permission names suitable for `RequestMultiplePermissions`.
     */
    fun required(sdkInt: Int = Build.VERSION.SDK_INT): List<String> =
        if (sdkInt >= Build.VERSION_CODES.S) {
            listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            listOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

    /**
     * Permission needed to start a scan on [sdkInt].
     *
     * @return the single permission guarding `BluetoothLeScanner.startScan`.
     */
    fun scanPermission(sdkInt: Int = Build.VERSION.SDK_INT): String =
        if (sdkInt >= Build.VERSION_CODES.S) Manifest.permission.BLUETOOTH_SCAN else Manifest.permission.ACCESS_FINE_LOCATION

    /**
     * Permission needed for GATT connections on [sdkInt], or `null` when it is install-time.
     *
     * @return `BLUETOOTH_CONNECT` on Android 12+, otherwise `null`.
     */
    fun connectPermission(sdkInt: Int = Build.VERSION.SDK_INT): String? =
        if (sdkInt >= Build.VERSION_CODES.S) Manifest.permission.BLUETOOTH_CONNECT else null

    /**
     * Checks whether a single permission is granted.
     *
     * @param context any context.
     * @param permission permission name.
     * @return `true` when granted.
     */
    fun isGranted(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    /**
     * Lists required permissions that are not yet granted.
     *
     * @param context any context.
     * @return missing permission names, empty when BLE is fully permitted.
     */
    fun missing(context: Context): List<String> = required().filterNot { isGranted(context, it) }

    /**
     * Checks scan permission.
     *
     * @param context any context.
     * @return `true` when scanning is permitted.
     */
    fun canScan(context: Context): Boolean = isGranted(context, scanPermission())

    /**
     * Checks connect permission.
     *
     * @param context any context.
     * @return `true` when GATT connections are permitted.
     */
    fun canConnect(context: Context): Boolean =
        connectPermission()?.let { isGranted(context, it) } ?: true

    /**
     * Derives the overall status after a permission request.
     *
     * Android offers no direct "permanently denied" API. The accepted heuristic is: a
     * permission that is denied, has been requested before, and for which
     * `shouldShowRequestPermissionRationale` returns `false` can no longer be requested.
     *
     * @param allGranted whether every permission is granted.
     * @param anyRationale whether any denied permission should show a rationale.
     * @param requestedBefore whether the app has requested these permissions before.
     * @return the derived [PermissionStatus].
     */
    fun evaluate(
        allGranted: Boolean,
        anyRationale: Boolean,
        requestedBefore: Boolean
    ): PermissionStatus = when {
        allGranted -> PermissionStatus.GRANTED
        !requestedBefore -> PermissionStatus.NOT_REQUESTED
        anyRationale -> PermissionStatus.DENIED
        else -> PermissionStatus.PERMANENTLY_DENIED
    }
}
