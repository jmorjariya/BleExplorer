package com.example.bleexplorer.data.bluetooth

import com.example.bleexplorer.core.common.BleException
import kotlinx.coroutines.async
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Verifies that GATT operations run strictly one at a time and fail cleanly. */
class BleOperationQueueTest {

    /** Verifies: operations run sequentially in request order. */
    @Test
    fun `operations run sequentially in request order`() = runTest {
        val queue = BleOperationQueue(defaultTimeoutMs = 5_000)
        val started = mutableListOf<String>()
        val first = async { queue.execute<Int>(GattOperationType.READ_CHARACTERISTIC, "A") { started += "A" } }
        val second = async { queue.execute<Int>(GattOperationType.READ_CHARACTERISTIC, "B") { started += "B" } }
        runCurrent()
        // B must not start until A's callback arrives.
        assertEquals(listOf("A"), started)
        assertTrue(queue.complete(GattOperationType.READ_CHARACTERISTIC, "A", 1))
        runCurrent()
        assertEquals(listOf("A", "B"), started)
        queue.complete(GattOperationType.READ_CHARACTERISTIC, "B", 2)
        assertEquals(1, first.await())
        assertEquals(2, second.await())
    }

    /** Verifies: callback for a different characteristic does not complete the pending read. */
    @Test
    fun `callback for a different characteristic does not complete the pending read`() = runTest {
        val queue = BleOperationQueue(5_000)
        val op = async { queue.execute<Int>(GattOperationType.READ_CHARACTERISTIC, "A") { } }
        runCurrent()
        assertFalse(queue.complete(GattOperationType.READ_CHARACTERISTIC, "B", 9))
        assertFalse(queue.complete(GattOperationType.WRITE_CHARACTERISTIC, "A", Unit))
        queue.complete(GattOperationType.READ_CHARACTERISTIC, "A", 7)
        assertEquals(7, op.await())
    }

    /** Verifies: operation times out when no callback arrives. */
    @Test
    fun `operation times out when no callback arrives`() = runTest {
        val queue = BleOperationQueue(1_000)
        val op = async { runCatching { queue.execute<Int>(GattOperationType.READ_RSSI) { } } }
        advanceTimeBy(1_001)
        assertTrue(op.await().exceptionOrNull() is BleException.OperationTimeout)
        // The queue is usable again after a timeout.
        val next = async { queue.execute<Int>(GattOperationType.READ_RSSI) { } }
        runCurrent()
        queue.complete(GattOperationType.READ_RSSI, null, -50)
        assertEquals(-50, next.await())
    }

    /** Verifies: failure callback is rethrown to the caller. */
    @Test
    fun `failure callback is rethrown to the caller`() = runTest {
        val queue = BleOperationQueue(5_000)
        val op = async { runCatching { queue.execute<Unit>(GattOperationType.WRITE_CHARACTERISTIC, "A") { } } }
        runCurrent()
        queue.fail(GattOperationType.WRITE_CHARACTERISTIC, "A", BleException.GattOperationFailed("Write", 3))
        assertTrue(op.await().exceptionOrNull() is BleException.GattOperationFailed)
    }

    /** Verifies: rejected start fails immediately and releases the queue. */
    @Test
    fun `rejected start fails immediately and releases the queue`() = runTest {
        val queue = BleOperationQueue(5_000)
        val result = runCatching { queue.execute<Unit>(GattOperationType.READ_DESCRIPTOR) { throw BleException.OperationRejected("Read") } }
        assertTrue(result.exceptionOrNull() is BleException.OperationRejected)
        val next = async { queue.execute<Int>(GattOperationType.READ_RSSI) { } }
        runCurrent()
        queue.complete(GattOperationType.READ_RSSI, null, 1)
        assertEquals(1, next.await())
    }

    /** Verifies: closing fails in-flight and queued operations. */
    @Test
    fun `closing fails in-flight and queued operations`() = runTest {
        val queue = BleOperationQueue(5_000)
        val first = async { runCatching { queue.execute<Int>(GattOperationType.READ_CHARACTERISTIC, "A") { } } }
        val second = async { runCatching { queue.execute<Int>(GattOperationType.READ_CHARACTERISTIC, "B") { } } }
        runCurrent()
        queue.close(BleException.UnexpectedDisconnection(8))
        assertTrue(first.await().exceptionOrNull() is BleException.UnexpectedDisconnection)
        assertTrue(second.await().exceptionOrNull() is BleException.UnexpectedDisconnection)
        assertTrue(queue.isClosed)
    }
}
