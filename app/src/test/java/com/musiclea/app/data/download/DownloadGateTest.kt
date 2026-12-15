package com.musiclea.app.data.download

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DownloadGateTest {

    @Test
    fun `a download waits for a free slot`() = runTest {
        val gate = DownloadGate { 1 }
        val entered = mutableListOf<Int>()
        val hold = CompletableDeferred<Unit>()

        val first = backgroundScope.launch {
            gate.acquire()
            entered += 1
            hold.await()
            gate.release()
        }
        runCurrent()
        val second = backgroundScope.launch {
            gate.acquire()
            entered += 2
            gate.release()
        }
        runCurrent()

        assertEquals(listOf(1), entered)

        hold.complete(Unit)
        first.join()
        second.join()

        assertEquals(listOf(1, 2), entered)
    }

    @Test
    fun `the limit decides how many run at once`() = runTest {
        val gate = DownloadGate { 2 }
        var running = 0
        var peak = 0
        val hold = CompletableDeferred<Unit>()

        val jobs = (1..4).map { index ->
            backgroundScope.launch {
                gate.acquire()
                running++
                peak = maxOf(peak, running)
                hold.await()
                running--
                gate.release()
                index
            }
        }
        runCurrent()

        assertEquals(2, peak)

        hold.complete(Unit)
        jobs.forEach { it.join() }

        assertEquals(2, peak)
    }

    @Test
    fun `raising the limit lets a waiting download in`() = runTest {
        var limit = 1
        val gate = DownloadGate { limit }
        val entered = mutableListOf<Int>()
        val hold = CompletableDeferred<Unit>()

        val first = backgroundScope.launch {
            gate.acquire()
            entered += 1
            hold.await()
            gate.release()
        }
        runCurrent()
        val second = backgroundScope.launch {
            gate.acquire()
            entered += 2
            gate.release()
        }
        runCurrent()

        assertEquals(listOf(1), entered)

        limit = 2
        gate.wake()
        runCurrent()

        assertEquals(listOf(1, 2), entered)
        hold.complete(Unit)
        first.join()
        second.join()
    }
}
