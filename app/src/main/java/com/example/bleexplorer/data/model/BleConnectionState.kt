package com.example.bleexplorer.data.model

/**
 * Lifecycle of a connection as presented to the user.
 *
 * Normal sequence: DISCONNECTED → CONNECTING → CONNECTED → DISCOVERING_SERVICES → READY →
 * DISCONNECTING → DISCONNECTED. Any step can move to ERROR, which behaves like
 * DISCONNECTED (no GATT resources are held) but keeps the failure reason visible.
 */
enum class BleConnectionState(val label: String) {
    DISCONNECTED("Disconnected"),
    CONNECTING("Connecting…"),
    CONNECTED("Connected"),
    DISCOVERING_SERVICES("Discovering services…"),
    READY("Ready"),
    DISCONNECTING("Disconnecting…"),
    ERROR("Error"),
    ;

    /** `true` while a link is being established or torn down. */
    val isTransitioning: Boolean get() = this == CONNECTING || this == CONNECTED || this == DISCOVERING_SERVICES || this == DISCONNECTING

    /** `true` when no GATT link exists and a new connection may be started. */
    val isIdle: Boolean get() = this == DISCONNECTED || this == ERROR
}

/**
 * Everything the UI needs to know about one device's connection.
 *
 * @property address MAC address of the remote device.
 * @property state current connection state.
 * @property services discovered GATT services (empty until READY).
 * @property mtu negotiated ATT MTU (23 until negotiated).
 * @property requestedMtu last MTU the user asked for, if any.
 * @property rssi most recent RSSI reading in dBm from the connected link.
 * @property errorMessage last connection-level error, if any.
 * @property subscriptions CCCD state per characteristic, updated only after the remote
 *   descriptor write succeeded.
 * @property latestValues last value seen per characteristic (read, notification or write).
 * @property connectionPriority last successfully requested priority.
 * @property reconnectAttempt current automatic-reconnect attempt, 0 when not reconnecting.
 */
data class DeviceConnection(
    val address: String,
    val state: BleConnectionState = BleConnectionState.DISCONNECTED,
    val services: List<BleService> = emptyList(),
    val mtu: Int = 23,
    val requestedMtu: Int? = null,
    val rssi: Int? = null,
    val errorMessage: String? = null,
    val subscriptions: Map<CharacteristicRef, NotificationMode> = emptyMap(),
    val latestValues: Map<CharacteristicRef, CharacteristicValue> = emptyMap(),
    val connectionPriority: ConnectionPriority = ConnectionPriority.BALANCED,
    val reconnectAttempt: Int = 0,
)
