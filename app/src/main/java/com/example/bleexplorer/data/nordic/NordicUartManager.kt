package com.example.bleexplorer.data.nordic

import com.example.bleexplorer.core.common.BleException
import com.example.bleexplorer.core.utils.PayloadLimits
import com.example.bleexplorer.data.local.PacketMode
import com.example.bleexplorer.data.model.BleCharacteristic
import com.example.bleexplorer.data.model.BleService
import com.example.bleexplorer.data.model.CharacteristicRef
import com.example.bleexplorer.data.model.NotificationMode
import com.example.bleexplorer.data.model.WriteType
import com.example.bleexplorer.domain.repository.BleRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A bidirectional byte channel over two characteristics.
 *
 * For NUS, [write] is the RX characteristic and [notify] is TX (named from the peripheral's
 * point of view). The terminal also uses this type for any user-chosen pair of generic
 * characteristics.
 *
 * @property write characteristic the app writes to.
 * @property notify characteristic the app receives notifications/indications from.
 * @property writeType write type used for outgoing packets.
 * @property notificationMode NOTIFY or INDICATE for incoming data.
 * @property isNordicUart `true` when this is the standard Nordic UART Service.
 */
data class SerialChannel(
    val write: CharacteristicRef,
    val notify: CharacteristicRef,
    val writeType: WriteType,
    val notificationMode: NotificationMode,
    val isNordicUart: Boolean,
)

/**
 * Nordic UART Service (NUS) implementation, also used for generic serial-style channels.
 *
 * Protocol notes:
 * - NUS has no framing: each notification carries up to MTU − 3 bytes and a logical message
 *   may span several notifications. The terminal therefore shows packets as they arrive.
 * - Outgoing data longer than MTU − 3 is split into consecutive packets when
 *   [PacketMode.SPLIT_BY_MTU] is selected; with [PacketMode.SINGLE_WRITE] oversized data is
 *   rejected rather than truncated.
 * - Write without response is preferred for RX when supported (it is what Nordic's
 *   firmware samples expect and gives higher throughput); every packet still goes through the
 *   GATT queue, which waits for Android's per-packet write callback, providing flow control.
 */
@Singleton
class NordicUartManager @Inject constructor(
    private val repository: BleRepository,
) {
    /**
     * Opens a channel: enables notifications on the receive characteristic.
     *
     * @param address device MAC address.
     * @param channel the channel to open.
     * @return success once the remote CCCD write was acknowledged.
     */
    suspend fun open(address: String, channel: SerialChannel): Result<Unit> {
        val current = repository.connection(address).first().subscriptions[channel.notify]
        if (current == channel.notificationMode) return Result.success(Unit)
        return repository.setNotificationMode(address, channel.notify, channel.notificationMode)
    }

    /**
     * Closes a channel by disabling notifications. Failures are ignored when the device has
     * already disconnected, because the subscription no longer exists anyway.
     *
     * @param address device MAC address.
     * @param channel the channel to close.
     */
    suspend fun close(address: String, channel: SerialChannel): Result<Unit> =
        repository.setNotificationMode(address, channel.notify, NotificationMode.DISABLED)

    /**
     * Incoming packets on [channel].
     *
     * @param address device MAC address.
     * @param channel the open channel.
     * @return a hot flow of received payloads in arrival order.
     */
    fun incoming(
        address: String,
        channel: SerialChannel
    ): Flow<com.example.bleexplorer.data.model.CharacteristicValue> =
        repository.notifications(address).filter { it.ref == channel.notify }

    /**
     * Sends [data], splitting it into MTU-sized packets when allowed.
     *
     * @param address device MAC address.
     * @param channel the open channel.
     * @param data full message.
     * @param packetMode split or single write.
     * @return the number of packets written, or the first failure (later packets are not sent).
     */
    suspend fun send(
        address: String,
        channel: SerialChannel,
        data: ByteArray,
        packetMode: PacketMode
    ): Result<Int> {
        if (data.isEmpty()) return Result.failure(BleException.InvalidPayload("Nothing to send"))
        val mtu = repository.connection(address).first().mtu
        val packetSize = PayloadLimits.packetPayload(mtu)
        val packets = when (packetMode) {
            PacketMode.SPLIT_BY_MTU -> PayloadLimits.chunk(data, packetSize)
            PacketMode.SINGLE_WRITE -> {
                PayloadLimits.validate(data.size, mtu, channel.writeType)
                    .getOrElse { return Result.failure(it) }
                listOf(data)
            }
        }
        packets.forEach { packet ->
            repository.writeCharacteristic(address, channel.write, packet, channel.writeType)
                .getOrElse { return Result.failure(it) }
        }
        return Result.success(packets.size)
    }

    companion object {
        /**
         * Finds the NUS RX/TX characteristics in a discovered database.
         *
         * Validates properties as well as UUIDs: RX must be writable and TX must support
         * notifications (or indications). A service with the NUS UUID but wrong properties
         * is reported as absent rather than failing later.
         *
         * @param services discovered services.
         * @return a ready-to-open channel, or `null` when NUS is not (correctly) implemented.
         */
        fun findEndpoints(services: List<BleService>): SerialChannel? {
            val nus =
                services.firstOrNull { it.uuid == NordicUuidRegistry.NUS_SERVICE } ?: return null
            val rx =
                nus.characteristics.firstOrNull { it.uuid == NordicUuidRegistry.NUS_RX_CHARACTERISTIC && it.supportedWriteTypes.isNotEmpty() }
                    ?: return null
            val tx =
                nus.characteristics.firstOrNull { it.uuid == NordicUuidRegistry.NUS_TX_CHARACTERISTIC && (it.canNotify || it.canIndicate) }
                    ?: return null
            return channelFor(rx, tx, isNordicUart = true)
        }

        /**
         * Builds a channel for an arbitrary pair of characteristics.
         *
         * @param write characteristic to write to; must support a write type.
         * @param notify characteristic to receive from; must support notify or indicate.
         * @param isNordicUart whether this pair is the standard NUS.
         * @return the channel, or `null` if the properties do not allow it.
         */
        fun channelFor(
            write: BleCharacteristic,
            notify: BleCharacteristic,
            isNordicUart: Boolean = false
        ): SerialChannel? {
            val writeType = when {
                write.canWriteWithoutResponse -> WriteType.WITHOUT_RESPONSE
                write.canWrite -> WriteType.WITH_RESPONSE
                else -> return null
            }
            val mode = when {
                notify.canNotify -> NotificationMode.NOTIFY
                notify.canIndicate -> NotificationMode.INDICATE
                else -> return null
            }
            return SerialChannel(write.ref, notify.ref, writeType, mode, isNordicUart)
        }
    }
}
