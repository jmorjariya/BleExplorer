package com.example.bleexplorer.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.PhoneIphone
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.SystemUpdateAlt
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Window
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.bleexplorer.data.model.AdvertisedDeviceType
import com.example.bleexplorer.data.model.BleConnectionState
import com.example.bleexplorer.ui.theme.LocalStatusColors
import com.example.bleexplorer.ui.theme.rememberLoop

/** Time the ring takes to turn once while a connection is being set up or closed. */
private const val RING_TURN_MILLIS = 1_100

/** Gap between the avatar and its connection ring, including the ring itself. */
private val RingInset = 5.dp
private val RingWidth = 2.5.dp

/** Shortest visible arc in degrees; a rounded line cap would draw a dot below this. */
private const val MIN_VISIBLE_SWEEP = 1f

/**
 * Icon for a device category.
 *
 * @param type category found in the advertisement.
 * @return the icon.
 */
fun deviceIcon(type: AdvertisedDeviceType): ImageVector = when (type) {
    AdvertisedDeviceType.UNKNOWN -> Icons.Filled.Bluetooth
    AdvertisedDeviceType.IBEACON, AdvertisedDeviceType.EDDYSTONE -> Icons.Filled.Sensors
    AdvertisedDeviceType.NORDIC_UART -> Icons.Filled.Terminal
    AdvertisedDeviceType.NORDIC_DFU -> Icons.Filled.SystemUpdateAlt
    AdvertisedDeviceType.NORDIC -> Icons.Filled.Memory
    AdvertisedDeviceType.HEART_RATE -> Icons.Filled.MonitorHeart
    AdvertisedDeviceType.BATTERY -> Icons.Filled.BatteryStd
    AdvertisedDeviceType.APPLE -> Icons.Filled.PhoneIphone
    AdvertisedDeviceType.MICROSOFT -> Icons.Filled.Window
    AdvertisedDeviceType.GOOGLE_FAST_PAIR -> Icons.Filled.Headphones
}

/**
 * Round device icon with a ring that follows the connection: it turns and grows with each step
 * of connecting, closes when the device is ready and disappears when disconnected.
 *
 * Decorative: the same information is always shown as text next to it.
 *
 * @param type device category, which picks the icon and colour.
 * @param state connection state.
 * @param modifier layout modifier.
 * @param size outer diameter including the ring.
 */
@Composable
fun DeviceAvatar(
    type: AdvertisedDeviceType,
    state: BleConnectionState,
    modifier: Modifier = Modifier,
    size: Dp = 50.dp,
) {
    val motion = MaterialTheme.motionScheme
    val ringColor by animateColorAsState(
        LocalStatusColors.current.of(state),
        motion.defaultEffectsSpec(),
        label = "ringColor",
    )
    val sweep = animateFloatAsState(ringSweep(state), motion.slowSpatialSpec(), label = "ringSweep")
    val turn = rememberLoop(state.isTransitioning, RING_TURN_MILLIS)
    val (container, content) = avatarColors(type)
    Box(
        modifier
            .size(size)
            .drawBehind { drawRing(ringColor, turn.value * 360f, sweep.value) }
            .padding(RingInset)
            .background(container, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            deviceIcon(type),
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(size * 0.44f),
        )
    }
}

/** Known devices are colourful, Nordic ones warm, and unknown ones recede. */
@Composable
private fun avatarColors(type: AdvertisedDeviceType): Pair<Color, Color> {
    val scheme = MaterialTheme.colorScheme
    return when (type) {
        AdvertisedDeviceType.UNKNOWN -> scheme.surfaceContainerHighest to scheme.onSurfaceVariant
        AdvertisedDeviceType.NORDIC,
        AdvertisedDeviceType.NORDIC_UART,
        AdvertisedDeviceType.NORDIC_DFU -> scheme.tertiaryContainer to scheme.onTertiaryContainer

        else -> scheme.primaryContainer to scheme.onPrimaryContainer
    }
}

/** Length of the connection ring in degrees. */
private fun ringSweep(state: BleConnectionState): Float = when (state) {
    BleConnectionState.DISCONNECTED -> 0f
    BleConnectionState.CONNECTING, BleConnectionState.DISCONNECTING -> 90f
    BleConnectionState.CONNECTED -> 160f
    BleConnectionState.DISCOVERING_SERVICES -> 240f
    BleConnectionState.READY, BleConnectionState.ERROR -> 360f
}

/** Draws the ring just inside the bounds, starting at the top. */
private fun DrawScope.drawRing(color: Color, turn: Float, sweep: Float) {
    if (sweep < MIN_VISIBLE_SWEEP) return
    val width = RingWidth.toPx()
    drawArc(
        color = color,
        startAngle = turn - 90f,
        sweepAngle = sweep,
        useCenter = false,
        topLeft = Offset(width / 2, width / 2),
        size = Size(size.width - width, size.height - width),
        style = Stroke(width, cap = StrokeCap.Round),
    )
}
