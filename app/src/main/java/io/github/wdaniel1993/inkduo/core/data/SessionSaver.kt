package io.github.wdaniel1993.inkduo.core.data

import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Stores sessions off the UI thread, after the frame is on screen, in order (one worker thread),
 * and waits for them in [flush] (the screen's onStop) so nothing is lost. A save that has not
 * started writing yet is replaced by a newer snapshot instead of writing stale text.
 */
class SessionSaver(private val store: Store) {

    private val lock = Object()
    private var queued: Session? = null
    private val worker = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "inkduo-save").apply { isDaemon = true }
    }

    /** Queue [session] to be written after the current frame; never blocks the caller. */
    fun save(session: Session) {
        synchronized(lock) {
            val start = queued == null
            queued = session
            if (start) worker.execute { drain() }
        }
    }

    private fun drain() {
        while (true) {
            val next = synchronized(lock) {
                val s = queued
                queued = null
                s
            } ?: return
            store.saveSession(next)
        }
    }

    /** Waits (bounded) for every queued save to finish; call on the UI thread only in onStop. */
    fun flush() {
        runCatching { worker.submit { }.get(2, TimeUnit.SECONDS) }
    }

    fun close() {
        flush()
        worker.shutdown()
    }
}
