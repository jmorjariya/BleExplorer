package com.example.bleexplorer.core.constants

import com.example.bleexplorer.core.constants.BleConstants.uuid16
import java.util.UUID

/**
 * Human-readable names for common Bluetooth SIG assigned numbers.
 *
 * This is a curated subset of the SIG "Assigned Numbers" document covering the services,
 * characteristics and descriptors that appear most often on real devices. Vendor-specific
 * names (Nordic etc.) are provided by [com.example.bleexplorer.data.nordic.NordicUuidRegistry]
 * and merged in by [com.example.bleexplorer.data.nordic.UuidNameResolver].
 */
object GattUuidNames {
    /** Standard service names keyed by UUID. */
    val services: Map<UUID, String> = mapOf(
        0x1800 to "Generic Access",
        0x1801 to "Generic Attribute",
        0x1802 to "Immediate Alert",
        0x1803 to "Link Loss",
        0x1804 to "Tx Power",
        0x1805 to "Current Time",
        0x180A to "Device Information",
        0x180D to "Heart Rate",
        0x180F to "Battery",
        0x1810 to "Blood Pressure",
        0x1812 to "Human Interface Device",
        0x1814 to "Running Speed and Cadence",
        0x1816 to "Cycling Speed and Cadence",
        0x1818 to "Cycling Power",
        0x1819 to "Location and Navigation",
        0x181A to "Environmental Sensing",
        0x181C to "User Data",
        0x181D to "Weight Scale",
        0x1822 to "Pulse Oximeter",
        0x1826 to "Fitness Machine",
        0x1827 to "Mesh Provisioning",
        0x1828 to "Mesh Proxy",
    ).mapKeys { uuid16(it.key) }

    /** Standard characteristic names keyed by UUID. */
    val characteristics: Map<UUID, String> = mapOf(
        0x2A00 to "Device Name",
        0x2A01 to "Appearance",
        0x2A04 to "Peripheral Preferred Connection Parameters",
        0x2A05 to "Service Changed",
        0x2A06 to "Alert Level",
        0x2A07 to "Tx Power Level",
        0x2A19 to "Battery Level",
        0x2A23 to "System ID",
        0x2A24 to "Model Number String",
        0x2A25 to "Serial Number String",
        0x2A26 to "Firmware Revision String",
        0x2A27 to "Hardware Revision String",
        0x2A28 to "Software Revision String",
        0x2A29 to "Manufacturer Name String",
        0x2A2B to "Current Time",
        0x2A37 to "Heart Rate Measurement",
        0x2A38 to "Body Sensor Location",
        0x2A39 to "Heart Rate Control Point",
        0x2A50 to "PnP ID",
        0x2A6E to "Temperature",
        0x2A6F to "Humidity",
        0x2AA6 to "Central Address Resolution",
        0x2B29 to "Client Supported Features",
        0x2B2A to "Database Hash",
        0x2B3A to "Server Supported Features",
    ).mapKeys { uuid16(it.key) }

    /** Standard descriptor names keyed by UUID. */
    val descriptors: Map<UUID, String> = mapOf(
        0x2900 to "Characteristic Extended Properties",
        0x2901 to "Characteristic User Description",
        0x2902 to "Client Characteristic Configuration",
        0x2903 to "Server Characteristic Configuration",
        0x2904 to "Characteristic Presentation Format",
        0x2905 to "Characteristic Aggregate Format",
        0x2906 to "Valid Range",
    ).mapKeys { uuid16(it.key) }

    /** Selected Bluetooth SIG company identifiers used to label manufacturer data. */
    val companies: Map<Int, String> = mapOf(
        0x0006 to "Microsoft",
        0x004C to "Apple",
        0x0059 to "Nordic Semiconductor",
        0x0075 to "Samsung",
        0x00E0 to "Google",
        0x000D to "Texas Instruments",
        0x0131 to "Cypress Semiconductor",
        0x02E5 to "Espressif",
        0x0157 to "Anhui Huami",
        0x0310 to "SGL Italia",
        0x0499 to "Ruuvi Innovations",
        0x0822 to "adafruit industries",
    )
}
