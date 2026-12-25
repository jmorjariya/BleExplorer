package com.example.bleexplorer.ui

import com.example.bleexplorer.core.constants.BleConstants
import com.example.bleexplorer.core.permissions.PermissionStatus
import com.example.bleexplorer.data.model.AdvertisedDeviceType
import com.example.bleexplorer.data.model.BleAdvertisement
import com.example.bleexplorer.data.model.BleConnectionState
import com.example.bleexplorer.data.model.BleDevice
import com.example.bleexplorer.data.model.BondState
import com.example.bleexplorer.data.model.CharacteristicProperty
import com.example.bleexplorer.data.model.CharacteristicValue
import com.example.bleexplorer.data.model.DeviceConnection
import com.example.bleexplorer.data.model.NotificationMode
import com.example.bleexplorer.data.model.ValueSource
import com.example.bleexplorer.data.model.WriteType
import com.example.bleexplorer.data.nordic.DfuState
import com.example.bleexplorer.data.nordic.NordicCapabilities
import com.example.bleexplorer.data.nordic.NordicUuidRegistry
import com.example.bleexplorer.data.nordic.SerialChannel
import com.example.bleexplorer.fakes.GattFixtures
import com.example.bleexplorer.presentation.device.DeviceDetailsUiState
import com.example.bleexplorer.presentation.gatt.GattUiState
import com.example.bleexplorer.presentation.gatt.key
import com.example.bleexplorer.presentation.permissions.BlePermissionController
import com.example.bleexplorer.presentation.terminal.TerminalMessage
import com.example.bleexplorer.presentation.terminal.TerminalUiState
import java.time.Instant
import java.util.UUID

/** Shared fixtures for Compose UI tests. */
object UiTestData {
    /** Permission controller in a fixed state. */
    fun permissions(status: PermissionStatus = PermissionStatus.GRANTED, onRequest: () -> Unit = {}) =
        BlePermissionController(status, onRequest, {})

    /** A scanned device. */
    fun device(
        address: String,
        name: String?,
        rssi: Int = -60,
        type: AdvertisedDeviceType = AdvertisedDeviceType.UNKNOWN,
    ) = BleDevice(
        address = address,
        name = name,
        rssi = rssi,
        advertisement = BleAdvertisement(deviceType = type),
        isConnectable = true,
        firstSeenMillis = 0,
        lastSeenMillis = 0,
    )

    /** A device that advertises as much as fits: a type, a bond, services and manufacturer data. */
    val talkativeDevice = device("E1:22:5B:90:4F:7A", "nRF52 UART", type = AdvertisedDeviceType.NORDIC_UART).copy(
        bondState = BondState.BONDED,
        advertisement = BleAdvertisement(
            flags = 6,
            serviceUuids = listOf(NordicUuidRegistry.NUS_SERVICE, BleConstants.uuid16(0x180F)),
            txPowerLevel = 4,
            manufacturerData = mapOf(0x0059 to byteArrayOf(1, 2, 3, 4)),
            deviceType = AdvertisedDeviceType.NORDIC_UART,
            nordicEvidence = "Nordic UART Service",
        ),
    )

    private val heartRate = BleConstants.uuid16(0x180D)

    /** Characteristic with an active subscription in [gatt]. */
    val measurement = GattFixtures.characteristic(
        heartRate,
        BleConstants.uuid16(0x2A37),
        CharacteristicProperty.NOTIFY,
        CharacteristicProperty.INDICATE,
    )

    /** Characteristic that supports reading and both kinds of writing. */
    val controlPoint = GattFixtures.characteristic(
        heartRate,
        BleConstants.uuid16(0x2A39),
        CharacteristicProperty.READ,
        CharacteristicProperty.WRITE,
        CharacteristicProperty.WRITE_WITHOUT_RESPONSE,
    )
    private val service = GattFixtures.service(heartRate, measurement, controlPoint)

    /** A connected device with one open service that is sending notifications. */
    fun gatt(value: ByteArray = byteArrayOf(0x10, 0x48)): GattUiState {
        val update = CharacteristicValue(measurement.ref, value, Instant.EPOCH, ValueSource.NOTIFICATION)
        return GattUiState(
            connectionState = BleConnectionState.READY,
            services = listOf(service),
            mtu = 247,
            expandedServices = setOf(service.key()),
            subscriptions = mapOf(measurement.ref to NotificationMode.NOTIFY),
            latestValues = mapOf(measurement.ref to update),
            history = mapOf(measurement.ref to listOf(update)),
        )
    }

    /** Details of [talkativeDevice] while connected, with every card on screen. */
    fun readyDetails() = DeviceDetailsUiState(
        address = talkativeDevice.address,
        device = talkativeDevice,
        connection = DeviceConnection(
            talkativeDevice.address,
            BleConnectionState.READY,
            services = listOf(service),
            mtu = 247,
            requestedMtu = 517,
            rssi = -58,
        ),
        nordic = NordicCapabilities(hasUart = true, hasSecureDfu = true, hasDeviceInformation = true),
        dfu = DfuState.Running(talkativeDevice.address, "Uploading", 42, 3.5f),
    )

    /** Characteristic of the Nordic UART Service. */
    private fun uart(uuid: UUID, property: CharacteristicProperty) =
        GattFixtures.characteristic(NordicUuidRegistry.NUS_SERVICE, uuid, property).ref

    /** An open Nordic UART terminal. */
    fun terminal(vararg messages: TerminalMessage) = TerminalUiState(
        address = talkativeDevice.address,
        deviceName = talkativeDevice.name,
        connectionState = BleConnectionState.READY,
        channel = SerialChannel(
            write = uart(NordicUuidRegistry.NUS_RX_CHARACTERISTIC, CharacteristicProperty.WRITE),
            notify = uart(NordicUuidRegistry.NUS_TX_CHARACTERISTIC, CharacteristicProperty.NOTIFY),
            writeType = WriteType.WITH_RESPONSE,
            notificationMode = NotificationMode.NOTIFY,
            isNordicUart = true,
        ),
        isOpen = true,
        messages = messages.toList(),
        mtu = 247,
    )
}
