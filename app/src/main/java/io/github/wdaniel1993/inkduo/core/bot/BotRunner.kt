package io.github.wdaniel1993.inkduo.core.bot

import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * Runs one bot turn on a background thread and delivers the answer through [deliver] on the UI
 * thread. A new request or a cancel bumps the generation AND interrupts the running worker, so
 * the old calculation stops (it does not keep burning battery after leave, restart or undo) and
 * any older answer is thrown away. Bots return their best move by their own deadline; if a turn
 * still overruns [timeoutMs], [request]'s fallback (a quick legal move) is delivered instead, so
 * the bot always answers.
 *
 * Only one calculation runs at a time (single worker thread), the timeout fallback included: bot
 * instances carry plain hash maps as search memos, so no calculation may ever overlap another.
 */
class BotRunner<M>(
    private val timeoutMs: Long = 1000L,
    private val worker: ExecutorService = Executors.newSingleThreadExecutor { r -> Thread(r, "inkduo-bot").apply { isDaemon = true } },
    private val scheduler: ScheduledExecutorService = ScheduledThreadPoolExecutor(1) { r -> Thread(r, "inkduo-bot-timer").apply { isDaemon = true } },
    private val deliver: (Runnable) -> Unit = { it.run() },
) {
    private val lock = Any()
    private var generation = 0L
    private var timer: ScheduledFuture<*>? = null
    private var running: Future<*>? = null

    /** Drops the turn: the answer is ignored and the running calculation thread is interrupted. */
    fun cancel() {
        synchronized(lock) {
            generation++
            timer?.cancel(false)
            timer = null
            running?.cancel(true)
            running = null
        }
    }

    fun request(
        compute: () -> M?,
        fallback: (() -> M?)? = null,
        onResult: (M?) -> Unit,
    ) {
        val mine: Long
        synchronized(lock) {
            generation++
            mine = generation
            timer?.cancel(false)
            running?.cancel(true)
            running = null
            timer = scheduler.schedule({
                // Claim the turn first: bump the generation and stop the worker, so a superseded
                // timer does no duplicate work and the late answer is dropped. The quick move is
                // queued on the SAME single worker, so it can never overlap a compute that is
                // still unwinding (the bots' search memos are plain hash maps) and the timer
                // thread is free at once; delivery stays outside the lock.
                synchronized(lock) {
                    if (mine != generation) return@schedule
                    generation++
                    timer = null
                    running?.cancel(true)
                    val claim = generation
                    running = worker.submit {
                        val quick = runCatching { fallback?.invoke() }.getOrNull()
                        if (synchronized(lock) { generation == claim }) deliver(Runnable { onResult(quick) })
                    }
                }
            }, timeoutMs, TimeUnit.MILLISECONDS)
        }
        val task = worker.submit {
            val result = runCatching { compute() }.getOrNull() ?: runCatching { fallback?.invoke() }.getOrNull()
            val won = synchronized(lock) {
                if (mine == generation) {
                    generation++
                    timer?.cancel(false)
                    timer = null
                    running = null
                    true
                } else false
            }
            if (won) deliver(Runnable { onResult(result) })
        }
        synchronized(lock) {
            if (mine == generation) running = task else task.cancel(true)
        }
    }
}
