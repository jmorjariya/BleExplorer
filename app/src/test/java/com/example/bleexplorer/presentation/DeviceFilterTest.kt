package com.example.bleexplorer.presentation

import com.example.bleexplorer.core.constants.BleConstants
import com.example.bleexplorer.data.model.BleAdvertisement
import com.example.bleexplorer.data.model.BleDevice
import com.example.bleexplorer.presentation.scanner.DeviceFilter
import com.example.bleexplorer.presentation.scanner.ScanFilterState
import org.junit.Assert.assertEquals
import org.junit.Test

/** Scanner filtering and sorting. */
class DeviceFilterTest {

    /** Builds a scanned device fixture. */
    private fun device(address: String, name: String?, rssi: Int, first: Long, nordic: Boolean = false, services: Int? = null) = BleDevice(
        address = address,
        name = name,
        rssi = rssi,
        advertisement = BleAdvertisement(
            serviceUuids = listOfNotNull(services?.let { BleConstants.uuid16(it) }),
            nordicEvidence = if (nordic) "manufacturer data" else null,
        ),
        isConnectable = true,
        firstSeenMillis = first,
        lastSeenMillis = first,
    )

    private val devices = listOf(
        device("AA:00:00:00:00:01", "Heart Sensor", -80, 1, services = 0x180D),
        device("AA:00:00:00:00:02", null, -40, 2),
        device("BB:00:00:00:00:03", "nRF Blinky", -60, 3, nordic = true),
    )

    /** Verifies: sorts by signal strength when requested and the scan is stopped. */
    @Test
    fun `sorts by signal strength when requested`() {
        assertEquals(
            listOf(-40, -60, -80),
            DeviceFilter.apply(devices, ScanFilterState(), sortBySignal = true, isScanning = false).map { it.rssi },
        )
        assertEquals(
            listOf(1L, 2L, 3L),
            DeviceFilter.apply(devices, ScanFilterState(), sortBySignal = false, isScanning = false).map { it.firstSeenMillis },
        )
    }

    /** Verifies: signal sorting is suppressed during a scan so the list does not reshuffle. */
    @Test
    fun `keeps discovery order while scanning even when sorting by signal`() {
        assertEquals(
            listOf(1L, 2L, 3L),
            DeviceFilter.apply(devices, ScanFilterState(), sortBySignal = true, isScanning = true).map { it.firstSeenMillis },
        )
    }

    /** Verifies: filters by name address service and rssi. */
    @Test
    fun `filters by name address service and rssi`() {
        assertEquals(1, DeviceFilter.apply(devices, ScanFilterState(name = "heart"), true, false).size)
        assertEquals(2, DeviceFilter.apply(devices, ScanFilterState(address = "aa:00"), true, false).size)
        assertEquals("Heart Sensor", DeviceFilter.apply(devices, ScanFilterState(serviceUuid = "0x180D"), true, false).single().name)
        assertEquals(2, DeviceFilter.apply(devices, ScanFilterState(minRssi = -70), true, false).size)
    }

    /** Verifies: a signal range that reaches the end of the scale has no limit on that side. */
    @Test
    fun `untouched range shows signals beyond the scale`() {
        val far = device("AA:00:00:00:00:05", "Far", -104, 5)
        val close = device("AA:00:00:00:00:06", "Close", 4, 6)

        fun shown(filter: ScanFilterState) = DeviceFilter.apply(listOf(far, close), filter, sortBySignal = false, isScanning = false)

        assertEquals(listOf(far, close), shown(ScanFilterState()))
        assertEquals(listOf(far), shown(ScanFilterState(maxRssi = -50)))
        assertEquals(listOf(close), shown(ScanFilterState(minRssi = -50)))
    }

    /** Verifies: nordic filter uses advertisement evidence not name. */
    @Test
    fun `nordic filter uses advertisement evidence not name`() {
        val result = DeviceFilter.apply(devices, ScanFilterState(nordicOnly = true), true, false)
        assertEquals("BB:00:00:00:00:03", result.single().address)
        val namedNordic = device("CC:00:00:00:00:04", "Nordic thing", -50, 4)
        assertEquals(0, DeviceFilter.apply(listOf(namedNordic), ScanFilterState(nordicOnly = true), true, false).size)
    }

    /** Verifies: hide unnamed devices. */
    @Test
    fun `hide unnamed devices`() {
        assertEquals(2, DeviceFilter.apply(devices, ScanFilterState(hideUnnamed = true), true, false).size)
    }
}
