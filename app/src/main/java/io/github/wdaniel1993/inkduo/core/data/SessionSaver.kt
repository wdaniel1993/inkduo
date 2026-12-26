package io.github.wdaniel1993.inkduo.core.data

import android.util.Log
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit

/**
 * Stores sessions off the UI thread, after the frame is on screen, in order (one worker thread),
 * and waits for them in [flush] (the screen's onStop) so nothing is lost. A save that has not
 * started writing yet is replaced by a newer snapshot instead of writing stale text. Other small
 * writes that have to stay in order with the sessions (a gallery picture) go through [post].
 */
class SessionSaver(private val store: Store) {

    private val lock = Object()
    private var queued: Session? = null
    private var closed = false
    private val worker = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "inkduo-save").apply { isDaemon = true }
    }

    /** Queue [session] to be written after the current frame; never blocks the caller. */
    fun save(session: Session) {
        synchronized(lock) {
            if (closed) {
                // The screen is gone and the worker stopped: write now rather than lose the move.
                store.saveSession(session)
                return
            }
            val start = queued == null
            queued = session
            if (start) {
                try {
                    worker.execute { drain() }
                } catch (e: RejectedExecutionException) {
                    queued = null
                    Log.w(TAG, "save could not be queued", e)
                    store.saveSession(session)
                }
            }
        }
    }

    /** Queue any other write (e.g. a gallery picture) behind the queued sessions, in order. */
    fun post(work: () -> Unit) {
        val submitted = synchronized(lock) {
            if (closed) false else try {
                worker.execute(work)
                true
            } catch (e: RejectedExecutionException) {
                Log.w(TAG, "work could not be queued", e)
                false
            }
        }
        if (!submitted) work()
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

    /** Waits (bounded) for every queued write to finish; call on the UI thread only in onStop. */
    fun flush() {
        val done = try {
            worker.submit { }.get(FLUSH_SECONDS, TimeUnit.SECONDS)
            true
        } catch (e: Exception) {
            false
        }
        if (!done) Log.w(TAG, "session flush did not finish within $FLUSH_SECONDS s")
    }

    /** Stops the worker after flushing; a later [save] writes on the calling thread. */
    fun close() {
        synchronized(lock) { closed = true }
        flush()
        worker.shutdown()
        runCatching { worker.awaitTermination(FLUSH_SECONDS, TimeUnit.SECONDS) }
    }

    private companion object {
        const val TAG = "inkduo"
        const val FLUSH_SECONDS = 2L
    }
}
