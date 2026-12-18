package com.musiclea.app.data.download

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Lets a few downloads run at the same time and keeps the rest waiting.
 *
 * Each download takes a process, a connection and a decoder, so a phone can only carry a handful
 * of them at once. The ones that do not fit wait here, still queued, instead of starting and
 * making everything crawl.
 *
 * The limit is read every time a slot is taken, so a change in the settings applies to the
 * downloads that are still waiting without restarting anything.
 */
internal class DownloadGate(private val limit: () -> Int) {

    private val mutex = Mutex()

    /** How many downloads hold a slot right now. */
    private var running = 0

    /** The signal the waiting downloads listen to. */
    private var released = CompletableDeferred<Unit>()

    /**
     * Waits until the limit allows another download to run, and takes that slot.
     *
     * The wait is cancellable: a download the user cancels while it is queued stops waiting and
     * never takes a slot.
     */
    suspend fun acquire() {
        while (true) {
            val signal = mutex.withLock {
                if (running < limit()) {
                    running++
                    return
                }
                released
            }
            signal.await()
        }
    }

    /** Gives the slot back and wakes one of the downloads that was waiting for it. */
    suspend fun release() {
        mutex.withLock {
            running--
            released.complete(Unit)
            released = CompletableDeferred()
        }
    }

    /** Wakes the waiting downloads so they can check the limit again. */
    suspend fun wake() {
        mutex.withLock {
            released.complete(Unit)
            released = CompletableDeferred()
        }
    }
}
