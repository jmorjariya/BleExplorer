package com.example.bleexplorer.presentation.permissions

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.bleexplorer.core.permissions.BlePermissions
import com.example.bleexplorer.core.permissions.PermissionStatus
import com.example.bleexplorer.ui.components.EmptyState

/**
 * Current BLE permission status plus actions to change it.
 *
 * @property status evaluated status.
 * @property request shows the system permission dialog.
 * @property openAppSettings opens this app's system settings page (for permanently denied).
 */
@Stable
class BlePermissionController(
    val status: PermissionStatus,
    val request: () -> Unit,
    val openAppSettings: () -> Unit,
)

/**
 * Remembers a [BlePermissionController] that re-evaluates permissions whenever the screen
 * resumes (the user may have changed them in system settings) and after each request.
 *
 * @param requestedBefore whether permissions were requested earlier in this install.
 * @param onRequested called after the system dialog returns, to persist [requestedBefore].
 * @return the controller.
 */
@Composable
fun rememberBlePermissionController(
    requestedBefore: Boolean,
    onRequested: () -> Unit
): BlePermissionController {
    val context = LocalContext.current
    val permissions = remember { BlePermissions.required() }
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        refresh++
        onPauseOrDispose { }
    }
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            onRequested()
            refresh++
        }
    val status = remember(refresh, requestedBefore) {
        val granted = permissions.all { BlePermissions.isGranted(context, it) }
        val activity = context.findActivity()
        val rationale = activity != null && permissions.any {
            ActivityCompat.shouldShowRequestPermissionRationale(
                activity,
                it
            )
        }
        // A rationale can only be shown after a denial, so it also proves an earlier request.
        BlePermissions.evaluate(granted, rationale, requestedBefore || rationale)
    }
    return BlePermissionController(
        status = status,
        request = { launcher.launch(permissions.toTypedArray()) },
        openAppSettings = {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null)
                )
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        },
    )
}

/**
 * Explains why permissions are needed and offers the right action for the current status.
 *
 * @param controller permission controller.
 * @param modifier layout modifier.
 */
@Composable
fun PermissionRequiredState(controller: BlePermissionController, modifier: Modifier = Modifier) {
    val explanation = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
        "BLE Explorer needs the Nearby devices permission to scan for and connect to Bluetooth devices. " +
                "Scan results are never used to determine your location."
    } else {
        "On this Android version, Bluetooth scanning requires the Location permission. " +
                "BLE Explorer uses it only to receive scan results and never records your location."
    }
    val (title, message) = when (controller.status) {
        PermissionStatus.PERMANENTLY_DENIED ->
            "Permission blocked" to "$explanation\n\nThe permission was denied permanently. Open Settings › Permissions to allow it."

        PermissionStatus.DENIED -> "Permission needed" to explanation
        else -> "Allow Bluetooth access" to explanation
    }
    EmptyState(
        icon = Icons.Filled.Lock,
        title = title,
        message = message,
        modifier = modifier,
        action = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (controller.status == PermissionStatus.PERMANENTLY_DENIED) {
                    Button(onClick = controller.openAppSettings) { Text("Open settings") }
                } else {
                    Button(onClick = controller.request) { Text("Grant permission") }
                    if (controller.status == PermissionStatus.DENIED) {
                        TextButton(onClick = controller.openAppSettings) { Text("App settings") }
                    }
                }
            }
        },
    )
}

/**
 * Finds the hosting [Activity] by unwrapping [ContextWrapper]s.
 *
 * @return the activity, or `null` when the context is not attached to one.
 */
fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}
