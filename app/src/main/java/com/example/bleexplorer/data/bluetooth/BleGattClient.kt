package com.example.bleexplorer.data.bluetooth

import com.example.bleexplorer.data.model.BleService
import com.example.bleexplorer.data.model.CharacteristicRef
import com.example.bleexplorer.data.model.CharacteristicValue
import com.example.bleexplorer.data.model.ConnectionPriority
import com.example.bleexplorer.data.model.NotificationMode
import com.example.bleexplorer.data.model.WriteType
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.UUID

/** Raw link-layer events reported by a [BleGattClient]. */
sealed interface LinkEvent {
    /** The link came up. */
    data object Connected : LinkEvent

    /**
     * The link went down.
     *
     * @property status GATT status from `onConnectionStateChange` (0 for a clean disconnect).
     * @property requested `true` when the app asked for the disconnection.
     */
    data class Disconnected(val status: Int, val requested: Boolean) : LinkEvent
}

/**
 * One GATT connection to one remote device.
 *
 * Every suspending call is executed through a [BleOperationQueue], so callers may invoke
 * them concurrently without breaking Android's one-procedure-at-a-time rule. All failures
 * are reported as [com.example.bleexplorer.core.common.BleException].
 *
 * The interface exists so the connection manager, repository and Nordic modules can be
 * unit-tested with a fake implementation; no physical device is needed in CI.
 */
interface BleGattClient {
    /** MAC address of the remote device. */
    val address: String

    /** Link up/down events; replay-free, so collect before calling [connect]. */
    val linkEvents: SharedFlow<LinkEvent>

    /** Values received via notifications or indications. */
    val notifications: SharedFlow<CharacteristicValue>

    /** Current ATT MTU, updated on negotiation (including peer- or system-initiated). */
    val mtu: StateFlow<Int>

    /**
     * Opens the GATT link and suspends until it is connected.
     *
     * Any previous `BluetoothGatt` for this client is closed first, so there is never more
     * than one native connection per device.
     *
     * @param timeoutMs maximum time to wait for the link.
     */
    suspend fun connect(timeoutMs: Long)

    /**
     * Discovers the remote GATT database.
     *
     * @return all services with characteristics and descriptors.
     */
    suspend fun discoverServices(): List<BleService>

    /**
     * Reads a characteristic value.
     *
     * @param ref the characteristic.
     * @return the value bytes.
     */
    suspend fun readCharacteristic(ref: CharacteristicRef): ByteArray

    /**
     * Writes a characteristic value. The payload is never truncated: if it exceeds the
     * limit for [writeType] at the current MTU the call fails.
     *
     * @param ref the characteristic.
     * @param data bytes to write.
     * @param writeType with or without response.
     */
    suspend fun writeCharacteristic(ref: CharacteristicRef, data: ByteArray, writeType: WriteType)

    /**
     * Reads a descriptor value.
     *
     * @param ref the owning characteristic.
     * @param descriptorUuid descriptor UUID.
     * @return the value bytes.
     */
    suspend fun readDescriptor(ref: CharacteristicRef, descriptorUuid: UUID): ByteArray

    /**
     * Writes a descriptor value.
     *
     * @param ref the owning characteristic.
     * @param descriptorUuid descriptor UUID.
     * @param data bytes to write.
     */
    suspend fun writeDescriptor(ref: CharacteristicRef, descriptorUuid: UUID, data: ByteArray)

    /**
     * Enables or disables notifications/indications by writing the CCCD.
     *
     * The call succeeds only after the remote device acknowledged the CCCD write; local
     * callback registration alone is not considered success.
     *
     * @param ref the characteristic.
     * @param mode NOTIFY, INDICATE or DISABLED.
     */
    suspend fun setNotificationMode(ref: CharacteristicRef, mode: NotificationMode)

    /**
     * Requests a larger ATT MTU.
     *
     * @param mtu desired MTU (23–517).
     * @return the MTU the peers agreed on, which may be smaller than requested.
     */
    suspend fun requestMtu(mtu: Int): Int

    /**
     * Reads the RSSI of the connected link.
     *
     * @return RSSI in dBm.
     */
    suspend fun readRssi(): Int

    /**
     * Requests a connection-interval preset.
     *
     * @param priority desired priority.
     */
    suspend fun requestConnectionPriority(priority: ConnectionPriority)

    /**
     * Starts Android's pairing flow for this device.
     *
     * The system shows its own pairing UI; this app never bypasses it.
     *
     * @return `true` if Android accepted the request.
     */
    fun createBond(): Boolean

    /** Requests a clean disconnection and waits briefly for it, then releases resources. */
    suspend fun disconnect()

    /** Releases the native `BluetoothGatt` immediately without waiting. */
    fun close()
}

/** Creates [BleGattClient]s; swapped for a fake factory in tests. */
fun interface BleGattClientFactory {
    /**
     * Creates a client for [address].
     *
     * @param address MAC address of the remote device.
     * @return a new, disconnected client.
     */
    fun create(address: String): BleGattClient
}
