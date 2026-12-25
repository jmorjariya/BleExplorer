package com.example.bleexplorer.ui.components

import com.example.bleexplorer.ui.UiTestData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Where the radar draws devices and how bright they are. */
class RadarTest {

    /** Verifies: a device moves in and out with its signal but never jumps around the radar. */
    @Test
    fun strongerSignalMovesABlipCloserInTheSameDirection() {
        val far = radarBlips(listOf(UiTestData.device("AA:01", null, rssi = -90))).single()
        val near = radarBlips(listOf(UiTestData.device("AA:01", null, rssi = -50))).single()

        assertEquals(far.angle, near.angle)
        assertTrue(near.distance < far.distance)
    }

    /** Verifies: blips never hide behind the icon or leave the radar, even for odd readings. */
    @Test
    fun blipsStayBetweenTheIconAndTheEdge() {
        listOf(-127, -100, -70, -40, 0, 20).forEach { rssi ->
            val blip = radarBlips(listOf(UiTestData.device("AA:01", null, rssi))).single()
            assertTrue("$rssi dBm is drawn at ${blip.distance}", blip.distance in ICON_EDGE..1f)
        }
    }

    /** Verifies: a crowded radar keeps the strongest devices. */
    @Test
    fun crowdedRadarKeepsTheStrongestDevices() {
        val devices = (0 until 40).map { UiTestData.device("AA:$it", null, rssi = -100 + it) }.shuffled()

        val shown = radarBlips(devices).map { it.id }

        val strongestFirst = (39 downTo 0).map { "AA:$it" }
        assertTrue(shown.size in 1 until devices.size)
        assertEquals(strongestFirst.take(shown.size), shown)
    }

    /** Verifies: a blip lights up once per turn and then fades until the sweep returns. */
    @Test
    fun blipLightsUpAsTheSweepPassesAndThenFades() {
        val steps = 90
        val turn = (0 until steps).map { blipGlow(angle = 200f, sweepProgress = it / steps.toFloat()) }
        val brightest = turn.indices.maxBy { turn[it] }

        val fromPeak = turn.drop(brightest) + turn.take(brightest)

        assertTrue("peak is only ${fromPeak.first()}", fromPeak.first() > 0.98f)
        assertTrue("dimmest is still ${fromPeak.last()}", fromPeak.last() < 0.02f)
        assertEquals(fromPeak.sortedDescending(), fromPeak)
    }

    /** Verifies: blips light up at the front edge of the beam, not somewhere behind it. */
    @Test
    fun blipIsBrightestAtTheFrontOfTheBeam() {
        val front = SWEEP_WIDTH * 360f

        assertEquals(1f, blipGlow(angle = front - 1f, sweepProgress = 0f), 0.01f)
        assertEquals(0f, blipGlow(angle = front + 1f, sweepProgress = 0f), 0.01f)
    }

    private companion object {
        /** The Bluetooth icon in the middle covers a quarter of the radius. */
        const val ICON_EDGE = 0.25f
    }
}
