package com.example.bleexplorer.data.nordic

import com.example.bleexplorer.core.constants.BleConstants.uuid16
import java.util.UUID

/**
 * Nordic Semiconductor UUIDs and identifiers.
 *
 * These are the UUIDs defined by Nordic's SDKs (nRF5 SDK, nRF Connect SDK). Important:
 * - Not every nRF52/nRF53/nRF54 product exposes any of these services. Firmware decides
 *   what is in the GATT database, so presence must always be checked after discovery.
 * - Some services (notably NUS) are popular enough that non-Nordic chips implement them too,
 *   so advertising NUS is evidence of a *Nordic-defined service*, not proof of Nordic silicon.
 */
object NordicUuidRegistry {
    /** Bluetooth SIG company identifier assigned to Nordic Semiconductor ASA. */
    const val NORDIC_COMPANY_ID = 0x0059

    // --- Nordic UART Service (NUS) -------------------------------------------------------

    /** NUS service: a serial-port emulation over two characteristics. */
    val NUS_SERVICE: UUID = UUID.fromString("6E400001-B5A3-F393-E0A9-E50E24DCCA9E")

    /** NUS RX: the *peripheral* receives on this characteristic, so the app writes to it. */
    val NUS_RX_CHARACTERISTIC: UUID = UUID.fromString("6E400002-B5A3-F393-E0A9-E50E24DCCA9E")

    /** NUS TX: the *peripheral* transmits on this characteristic via notifications. */
    val NUS_TX_CHARACTERISTIC: UUID = UUID.fromString("6E400003-B5A3-F393-E0A9-E50E24DCCA9E")

    // --- Secure DFU (nRF5 SDK 12+, nRF Connect SDK via MCUboot SMP is *different*) ---------

    /** Secure DFU service, a 16-bit UUID assigned to Nordic by the Bluetooth SIG. */
    val SECURE_DFU_SERVICE: UUID = uuid16(0xFE59)

    /** Secure DFU control point. */
    val SECURE_DFU_CONTROL_POINT: UUID = UUID.fromString("8EC90001-F315-4F60-9FB8-838830DAEA50")

    /** Secure DFU packet characteristic. */
    val SECURE_DFU_PACKET: UUID = UUID.fromString("8EC90002-F315-4F60-9FB8-838830DAEA50")

    /** Buttonless DFU (without bond sharing) – switches the app into the bootloader. */
    val BUTTONLESS_DFU_WITHOUT_BONDS: UUID = UUID.fromString("8EC90003-F315-4F60-9FB8-838830DAEA50")

    /** Buttonless DFU (with bond sharing). */
    val BUTTONLESS_DFU_WITH_BONDS: UUID = UUID.fromString("8EC90004-F315-4F60-9FB8-838830DAEA50")

    // --- Legacy DFU (nRF5 SDK ≤ 11) ------------------------------------------------------

    /** Legacy DFU service. */
    val LEGACY_DFU_SERVICE: UUID = UUID.fromString("00001530-1212-EFDE-1523-785FEABCD123")

    /** Legacy DFU control point. */
    val LEGACY_DFU_CONTROL_POINT: UUID = UUID.fromString("00001531-1212-EFDE-1523-785FEABCD123")

    /** Legacy DFU packet characteristic. */
    val LEGACY_DFU_PACKET: UUID = UUID.fromString("00001532-1212-EFDE-1523-785FEABCD123")

    /** Legacy DFU version characteristic. */
    val LEGACY_DFU_VERSION: UUID = UUID.fromString("00001534-1212-EFDE-1523-785FEABCD123")

    // --- LED Button Service (Blinky sample) ----------------------------------------------

    /** Nordic LED Button Service used by the "Blinky" sample. */
    val LBS_SERVICE: UUID = UUID.fromString("00001523-1212-EFDE-1523-785FEABCD123")

    /** LBS button state characteristic (read/notify). */
    val LBS_BUTTON: UUID = UUID.fromString("00001524-1212-EFDE-1523-785FEABCD123")

    /** LBS LED characteristic (write). */
    val LBS_LED: UUID = UUID.fromString("00001525-1212-EFDE-1523-785FEABCD123")

    // --- Nordic Thingy:52 ----------------------------------------------------------------

    /** Thingy:52 configuration service. */
    val THINGY_CONFIGURATION_SERVICE: UUID = UUID.fromString("EF680100-9B35-4933-9B10-52FFA9740042")

    /** Thingy:52 environment service. */
    val THINGY_ENVIRONMENT_SERVICE: UUID = UUID.fromString("EF680200-9B35-4933-9B10-52FFA9740042")

    /** Thingy:52 user interface service. */
    val THINGY_UI_SERVICE: UUID = UUID.fromString("EF680300-9B35-4933-9B10-52FFA9740042")

    /** Thingy:52 motion service. */
    val THINGY_MOTION_SERVICE: UUID = UUID.fromString("EF680400-9B35-4933-9B10-52FFA9740042")

    /** Thingy:52 sound service. */
    val THINGY_SOUND_SERVICE: UUID = UUID.fromString("EF680500-9B35-4933-9B10-52FFA9740042")

    // --- MCUmgr / SMP (nRF Connect SDK firmware management) --------------------------------

    /** SMP service used by MCUboot-based (nRF Connect SDK) devices for image management. */
    val SMP_SERVICE: UUID = UUID.fromString("8D53DC1D-1DB7-4CD3-868B-8A527460AA84")

    /** Nordic-defined service names. */
    val serviceNames: Map<UUID, String> = mapOf(
        NUS_SERVICE to "Nordic UART Service",
        SECURE_DFU_SERVICE to "Secure DFU Service",
        LEGACY_DFU_SERVICE to "Legacy DFU Service",
        LBS_SERVICE to "Nordic LED Button Service",
        THINGY_CONFIGURATION_SERVICE to "Thingy Configuration",
        THINGY_ENVIRONMENT_SERVICE to "Thingy Environment",
        THINGY_UI_SERVICE to "Thingy User Interface",
        THINGY_MOTION_SERVICE to "Thingy Motion",
        THINGY_SOUND_SERVICE to "Thingy Sound",
        SMP_SERVICE to "SMP (MCUmgr)",
    )

    /** Nordic-defined characteristic names. */
    val characteristicNames: Map<UUID, String> = mapOf(
        NUS_RX_CHARACTERISTIC to "NUS RX",
        NUS_TX_CHARACTERISTIC to "NUS TX",
        SECURE_DFU_CONTROL_POINT to "DFU Control Point",
        SECURE_DFU_PACKET to "DFU Packet",
        BUTTONLESS_DFU_WITHOUT_BONDS to "Buttonless DFU",
        BUTTONLESS_DFU_WITH_BONDS to "Buttonless DFU (bonded)",
        LEGACY_DFU_CONTROL_POINT to "Legacy DFU Control Point",
        LEGACY_DFU_PACKET to "Legacy DFU Packet",
        LEGACY_DFU_VERSION to "Legacy DFU Version",
        LBS_BUTTON to "Button",
        LBS_LED to "LED",
        UUID.fromString("DA2E7828-FBCE-4E01-AE9E-261174997C48") to "SMP Characteristic",
    )

    /**
     * Services whose presence in an *advertisement* is accepted as Nordic evidence.
     *
     * Each maps to the explanation shown in the UI.
     */
    val advertisedEvidence: Map<UUID, String> = mapOf(
        NUS_SERVICE to "advertises the Nordic UART Service",
        SECURE_DFU_SERVICE to "advertises the Nordic Secure DFU service (0xFE59)",
        LEGACY_DFU_SERVICE to "advertises the Nordic Legacy DFU service",
        LBS_SERVICE to "advertises the Nordic LED Button Service",
        THINGY_CONFIGURATION_SERVICE to "advertises a Nordic Thingy service",
    )
}
