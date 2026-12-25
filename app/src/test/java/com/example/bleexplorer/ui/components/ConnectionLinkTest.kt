package com.example.bleexplorer.ui.components

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.bleexplorer.data.model.AdvertisedDeviceType
import com.example.bleexplorer.data.model.BleConnectionState
import com.example.bleexplorer.ui.theme.BleExplorerTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/** Direction of the pulse between phone and device. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ConnectionLinkTest {

    @get:Rule
    val compose = createComposeRule()

    /** Verifies: a pulse that just left the phone is near the phone, which is on the left. */
    @Test
    fun pulseStartsAtThePhone() {
        val position = pulsePosition(LayoutDirection.Ltr)
        assertTrue("pulse is at $position", position < 0.5f)
    }

    /** Verifies: in right-to-left layouts the phone is on the right, and so is the pulse. */
    @Test
    fun pulseStartsAtThePhoneInRightToLeftLayouts() {
        val position = pulsePosition(LayoutDirection.Rtl)
        assertTrue("pulse is at $position", position > 0.5f)
    }

    /** Average horizontal position of the pulse from 0 (left) to 1 (right), early in a pass. */
    private fun pulsePosition(direction: LayoutDirection): Float {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                BleExplorerTheme {
                    ConnectionLink(
                        AdvertisedDeviceType.UNKNOWN,
                        BleConnectionState.READY,
                        color = Color.Black,
                        accent = Color.Red,
                        modifier = Modifier.width(300.dp),
                    )
                }
            }
        }
        compose.mainClock.advanceTimeBy(EARLY_IN_A_PASS_MILLIS)
        val pixels = compose.onRoot().captureToImage().toPixelMap()
        val red = (0 until pixels.width).filter { x ->
            (0 until pixels.height).any { y -> pixels[x, y].let { it.red > 0.5f && it.green < 0.1f } }
        }
        return red.average().toFloat() / pixels.width
    }

    private companion object {
        const val EARLY_IN_A_PASS_MILLIS = 700L
    }
}
