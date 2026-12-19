package com.example.bleexplorer.data.bluetooth

import com.example.bleexplorer.core.common.BleException
import com.example.bleexplorer.core.common.DiagnosticLogger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout

/** Kinds of GATT procedures that complete through a `BluetoothGattCallback`. */
enum class GattOperationType(val label: String) {
    DISCOVER_SERVICES("Service discovery"),
    READ_CHARACTERISTIC("Characteristic read"),
    WRITE_CHARACTERISTIC("Characteristic write"),
    READ_DESCRIPTOR("Descriptor read"),
    WRITE_DESCRIPTOR("Descriptor write"),
    REQUEST_MTU("MTU request"),
    READ_RSSI("RSSI read"),
    CONNECTION_PRIORITY("Connection priority request"),
}

/**
 * Serialises GATT procedures on a single connection.
 *
 * Android's `BluetoothGatt` can only run one procedure at a time: starting a second read or
 * write before the first callback arrives either returns `false` or, worse, silently drops a
 * callback. This queue guarantees strict ordering:
 *
 * 1. [execute] acquires a FIFO [Mutex] (fair, so operations run in request order).
 * 2. It records the operation as *pending* and invokes `start`, which calls the Android API.
 * 3. The caller suspends until the matching `BluetoothGattCallback` calls [complete] or
 *    [fail], or until the timeout elapses.
 * 4. The pending slot is cleared and the mutex is released for the next operation.
 *
 * When the link drops, [close] fails the in-flight operation and makes every waiting and
 * future operation fail fast with the close reason, so no coroutine is left hanging.
 *
 * A new queue is created for each GATT connection, so a closed queue is never reused.
 *
 * Late callbacks (arriving after a timeout) do not match the current pending operation and
 * are ignored, which prevents them from completing an unrelated later operation.
 */
class BleOperationQueue(
    private val defaultTimeoutMs: Long,
    private val logger: DiagnosticLogger? = null,
) {
    /** One in-flight operation awaiting its callback. */
    private class Pending(
        val type: GattOperationType,
        val key: Any?,
        val result: CompletableDeferred<Any?> = CompletableDeferred(),
    )

    private val mutex = Mutex()
    private val lock = Any()
    private var pending: Pending? = null

    @Volatile
    private var closedReason: BleException? = null

    /** `true` after [close] was called. */
    val isClosed: Boolean get() = closedReason != null

    /**
     * Runs one GATT procedure exclusively and waits for its callback.
     *
     * @param type operation kind, used to match the completing callback.
     * @param key optional identity (e.g. a characteristic reference) that the callback must
     *   also supply; prevents a callback for characteristic A completing a read of B.
     * @param timeoutMs how long to wait for the callback.
     * @param start invokes the Android API. Must throw [BleException.OperationRejected] if
     *   the stack refuses to start the procedure.
     * @return the value passed to [complete].
     * @throws BleException.OperationTimeout if no callback arrives in time.
     * @throws BleException when the connection is closed or the callback reports failure.
     */
    suspend fun <T> execute(
        type: GattOperationType,
        key: Any? = null,
        timeoutMs: Long = defaultTimeoutMs,
        start: () -> Unit,
    ): T = mutex.withLock {
        closedReason?.let { throw it }
        val operation = Pending(type, key)
        synchronized(lock) { pending = operation }
        try {
            start()
            @Suppress("UNCHECKED_CAST")
            withTimeout(timeoutMs) { operation.result.await() } as T
        } catch (timeout: TimeoutCancellationException) {
            logger?.w(TAG, "${type.label} timed out after ${timeoutMs}ms")
            throw BleException.OperationTimeout(type.label, timeoutMs)
        } finally {
            synchronized(lock) { if (pending === operation) pending = null }
        }
    }

    /**
     * Runs a synchronous Android call while holding the queue, without waiting for a callback.
     *
     * Used for APIs such as `requestConnectionPriority` that have no completion callback but
     * must still not interleave with in-flight procedures.
     *
     * @param block the call to run.
     * @return the block's result.
     */
    suspend fun <T> runExclusive(block: () -> T): T = mutex.withLock {
        closedReason?.let { throw it }
        block()
    }

    /**
     * Completes the pending operation if it matches [type] and [key].
     *
     * @param type operation kind reported by the callback.
     * @param key identity reported by the callback, or `null` when not applicable.
     * @param value result handed back to [execute].
     * @return `true` if an operation was completed, `false` if the callback was unsolicited.
     */
    fun complete(type: GattOperationType, key: Any?, value: Any?): Boolean =
        takeMatching(type, key)?.result?.complete(value) ?: false

    /**
     * Fails the pending operation if it matches [type] and [key].
     *
     * @param type operation kind reported by the callback.
     * @param key identity reported by the callback.
     * @param error exception rethrown from [execute].
     * @return `true` if an operation was failed.
     */
    fun fail(type: GattOperationType, key: Any?, error: Throwable): Boolean =
        takeMatching(type, key)?.result?.completeExceptionally(error) ?: false

    /**
     * Closes the queue: fails the in-flight operation and all future ones with [reason].
     *
     * @param reason exception delivered to every waiting caller.
     */
    fun close(reason: BleException) {
        closedReason = reason
        val current = synchronized(lock) { pending.also { pending = null } }
        current?.result?.completeExceptionally(reason)
    }

    /** Returns the pending operation when it matches, leaving it in place. */
    private fun takeMatching(type: GattOperationType, key: Any?): Pending? = synchronized(lock) {
        val current = pending
        if (current == null || current.type != type || (current.key != null && current.key != key)) {
            logger?.d(TAG, "Ignoring unsolicited ${type.label} callback")
            null
        } else {
            current
        }
    }

    private companion object {
        const val TAG = "OpQueue"
    }
}
