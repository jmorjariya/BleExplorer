package com.example.bleexplorer.ui.components

import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.bleexplorer.data.model.BleConnectionState
import com.example.bleexplorer.ui.accessibilityNodes
import com.example.bleexplorer.ui.spokenTexts
import com.example.bleexplorer.ui.theme.BleExplorerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** What screen readers make of the connection status. */
@RunWith(AndroidJUnit4::class)
class ConnectionStatusIndicatorTest {

    @get:Rule
    val compose = createComposeRule()

    /** Verifies: the status is read once and in context, not a second time as a bare word. */
    @Test
    fun statusIsSpokenOnce() {
        compose.setContent { BleExplorerTheme { ConnectionStatusIndicator(BleConnectionState.READY) } }

        assertEquals(listOf("Connection: Ready"), compose.spokenTexts())
    }

    /** Verifies: a change happens inside a live region that was there before, so it is announced. */
    @Test
    fun changesAreAnnounced() {
        var state by mutableStateOf(BleConnectionState.CONNECTED)
        compose.setContent { BleExplorerTheme(reduceMotion = true) { ConnectionStatusIndicator(state) } }
        val before = liveRegions()

        state = BleConnectionState.READY

        assertEquals(1, before.size)
        assertEquals(before, liveRegions())
        assertTrue("Connection: Ready" in compose.spokenTexts())
    }

    /** Nodes that screen readers announce when they change. */
    private fun liveRegions(): Set<Int> = compose.accessibilityNodes()
        .filterValues { it.liveRegion != View.ACCESSIBILITY_LIVE_REGION_NONE }.keys
}
