package com.example.bleexplorer.core.common

/**
 * Typed failure for every BLE operation in the app.
 *
 * Each subclass carries a human-readable [message] that is safe to show in the UI. Using a
 * closed hierarchy lets the presentation layer map errors to specific UI states (for example
 * a "turn Bluetooth on" button for [BluetoothDisabled]) instead of parsing strings.
 */
sealed class BleException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    /** The device has no Bluetooth LE hardware or the adapter could not be obtained. */
    class BluetoothUnavailable : BleException("Bluetooth LE is not available on this device")

    /** The Bluetooth adapter exists but is turned off. */
    class BluetoothDisabled : BleException("Bluetooth is turned off")

    /** Android 11 and below deliver no scan results while system location services are off. */
    class LocationServicesDisabled :
        BleException("Location services must be on to scan on this Android version")

    /** A required runtime permission has not been granted. */
    class PermissionDenied(permission: String) : BleException("Missing permission: $permission")

    /** The requested device address is unknown or invalid. */
    class DeviceNotFound(address: String) : BleException("Device $address not found")

    /** The device is not connected (or not yet ready) when an operation was requested. */
    class NotConnected(address: String) : BleException("Device $address is not connected")

    /** No connection could be established within the configured time. */
    class ConnectionTimeout(timeoutMs: Long) :
        BleException("Connection timed out after ${timeoutMs / 1000}s")

    /** Android reported a GATT error status while connecting. */
    class ConnectionFailed(val status: Int) :
        BleException("Connection failed (${GattStatus.describe(status)})")

    /** The link dropped without the user asking for it. */
    class UnexpectedDisconnection(val status: Int) :
        BleException("Device disconnected unexpectedly (${GattStatus.describe(status)})")

    /** Service discovery could not be started or completed. */
    class ServiceDiscoveryFailed(val status: Int) :
        BleException("Service discovery failed (${GattStatus.describe(status)})")

    /** A GATT procedure finished with a non-success status. */
    class GattOperationFailed(operation: String, val status: Int) :
        BleException("$operation failed (${GattStatus.describe(status)})")

    /** Android refused to start a GATT procedure (the call returned false / an error code). */
    class OperationRejected(
        operation: String,
        detail: String = "the Bluetooth stack refused the request"
    ) :
        BleException("$operation could not start: $detail")

    /** A GATT procedure did not complete within its timeout. */
    class OperationTimeout(operation: String, timeoutMs: Long) :
        BleException("$operation timed out after ${timeoutMs}ms")

    /** The characteristic or descriptor does not exist on the connected device. */
    class AttributeNotFound(what: String) : BleException("$what was not found on the device")

    /** The characteristic does not support the requested operation. */
    class UnsupportedOperation(operation: String) :
        BleException("The characteristic does not support $operation")

    /** User-supplied payload could not be parsed or is too large. */
    class InvalidPayload(detail: String) : BleException(detail)

    /** Scanning failed with one of the `ScanCallback.SCAN_FAILED_*` codes. */
    class ScanFailed(val errorCode: Int) :
        BleException("Scan failed: ${describeScanError(errorCode)}")

    /** The app started scans too frequently; Android would silently drop results. */
    class ScanThrottled(waitSeconds: Long) :
        BleException("Android limits apps to 5 scan starts per 30s. Try again in ${waitSeconds}s")

    /** The connection was closed while an operation was waiting in the queue. */
    class OperationCancelled(operation: String) :
        BleException("$operation was cancelled because the connection closed")

    companion object {
        /**
         * Maps a `ScanCallback.SCAN_FAILED_*` code to readable text.
         *
         * @param code the error code delivered to `ScanCallback.onScanFailed`.
         * @return a short description suitable for the UI.
         */
        fun describeScanError(code: Int): String = when (code) {
            1 -> "a scan is already running"
            2 -> "the app could not be registered with the Bluetooth stack"
            3 -> "internal Bluetooth error"
            4 -> "feature not supported"
            5 -> "out of hardware resources"
            6 -> "scanning too frequently"
            else -> "error code $code"
        }
    }
}

/** Helpers for describing raw `BluetoothGatt` status codes. */
object GattStatus {
    /** `BluetoothGatt.GATT_SUCCESS`. */
    const val SUCCESS = 0

    /** The infamous generic Android `GATT_ERROR` (133) usually caused by a stale stack state. */
    const val GATT_ERROR = 133

    /**
     * Converts a status code to a description that includes the numeric value.
     *
     * @param status the status passed to a `BluetoothGattCallback` method.
     * @return text such as "GATT_INSUFFICIENT_AUTHENTICATION (5)".
     */
    fun describe(status: Int): String {
        val name = when (status) {
            0 -> "GATT_SUCCESS"
            1 -> "GATT_INVALID_HANDLE"
            2 -> "GATT_READ_NOT_PERMITTED"
            3 -> "GATT_WRITE_NOT_PERMITTED"
            5 -> "GATT_INSUFFICIENT_AUTHENTICATION"
            6 -> "GATT_REQUEST_NOT_SUPPORTED"
            7 -> "GATT_INVALID_OFFSET"
            8 -> "GATT_CONN_TIMEOUT / INSUFFICIENT_AUTHORIZATION"
            13 -> "GATT_INVALID_ATTRIBUTE_LENGTH"
            15 -> "GATT_INSUFFICIENT_ENCRYPTION"
            19 -> "GATT_CONN_TERMINATE_PEER_USER"
            22 -> "GATT_CONN_TERMINATE_LOCAL_HOST"
            34 -> "GATT_CONN_LMP_TIMEOUT"
            62 -> "GATT_CONN_FAIL_ESTABLISH"
            133 -> "GATT_ERROR"
            143 -> "GATT_CONGESTED"
            257 -> "GATT_FAILURE"
            else -> "status"
        }
        return "$name ($status)"
    }
}
