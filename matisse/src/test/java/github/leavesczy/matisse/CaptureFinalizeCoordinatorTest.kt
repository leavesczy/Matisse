package github.leavesczy.matisse

import github.leavesczy.matisse.internal.CaptureFinalizeCoordinator
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class CaptureFinalizeCoordinatorTest {

    @Before
    fun setUp() {
        CaptureFinalizeCoordinator.onNewCaptureSession()
    }

    @Test
    fun awaitOrRun_deduplicatesConcurrentCallersWithSameKey() = runBlocking {
        val executionCount = AtomicInteger(0)
        val started = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        val key = "content://media/external/images/media/1\u0000true"

        val first = async {
            CaptureFinalizeCoordinator.awaitOrRun(key = key) {
                executionCount.incrementAndGet()
                started.complete(Unit)
                gate.await()
                null
            }
        }
        started.await()
        val second = async {
            CaptureFinalizeCoordinator.awaitOrRun(key = key) {
                executionCount.incrementAndGet()
                null
            }
        }
        gate.complete(Unit)

        assertNull(first.await())
        assertNull(second.await())
        assertEquals(1, executionCount.get())
    }

    @Test
    fun markDelivered_returnsTrueOnlyOnceAndSkipsSubsequentAwaitOrRun() = runBlocking {
        val key = "content://media/external/images/media/2\u0000true"
        assertTrue(CaptureFinalizeCoordinator.markDelivered(key = key))
        assertFalse(CaptureFinalizeCoordinator.markDelivered(key = key))

        val executionCount = AtomicInteger(0)
        val result = CaptureFinalizeCoordinator.awaitOrRun(key = key) {
            executionCount.incrementAndGet()
            null
        }
        assertNull(result)
        assertEquals(0, executionCount.get())
    }

    @Test
    fun onNewCaptureSession_resetsDeliveredState() {
        val key = "content://media/external/images/media/3\u0000false"
        assertTrue(CaptureFinalizeCoordinator.markDelivered(key = key))
        assertFalse(CaptureFinalizeCoordinator.markDelivered(key = key))

        CaptureFinalizeCoordinator.onNewCaptureSession()
        assertTrue(CaptureFinalizeCoordinator.markDelivered(key = key))
    }

    @Test
    fun awaitOrRun_cleansUpRunningStateAfterFailure() = runBlocking {
        val key = "content://media/external/images/media/4\u0000true"
        var failed = false
        try {
            CaptureFinalizeCoordinator.awaitOrRun(key = key) {
                throw IllegalStateException("boom")
            }
        } catch (_: IllegalStateException) {
            failed = true
        }
        assertTrue(failed)

        val retryCount = AtomicInteger(0)
        CaptureFinalizeCoordinator.awaitOrRun(key = key) {
            retryCount.incrementAndGet()
            null
        }
        assertEquals(1, retryCount.get())
    }

}
