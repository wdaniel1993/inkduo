package io.github.wdaniel1993.inkduo.core.bot

import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * Runs one bot turn on a background thread and delivers the answer through [deliver] on the UI
 * thread. A new request, a cancel (player left, restarted, took a move back) bumps the generation,
 * so any older answer is thrown away. The turn is capped at [timeoutMs] (default one second).
 */
class BotRunner<M>(
    private val timeoutMs: Long = 1000L,
    private val worker: ExecutorService = Executors.newCachedThreadPool { r -> Thread(r, "inkduo-bot").apply { isDaemon = true } },
    private val scheduler: ScheduledExecutorService = ScheduledThreadPoolExecutor(1) { r -> Thread(r, "inkduo-bot-timer").apply { isDaemon = true } },
    private val deliver: (Runnable) -> Unit = { it.run() },
) {
    private val lock = Any()
    private var generation = 0L
    private var timer: ScheduledFuture<*>? = null

    fun cancel() {
        synchronized(lock) {
            generation++
            timer?.cancel(false)
            timer = null
        }
    }

    fun request(compute: () -> M?, onResult: (M?) -> Unit) {
        val mine: Long
        synchronized(lock) {
            generation++
            mine = generation
            timer?.cancel(false)
            timer = scheduler.schedule({
                synchronized(lock) {
                    if (mine == generation) {
                        generation++
                        deliver(Runnable { onResult(null) })
                    }
                }
            }, timeoutMs, TimeUnit.MILLISECONDS)
        }
        worker.execute {
            val result = runCatching { compute() }.getOrNull()
            synchronized(lock) {
                if (mine == generation) {
                    generation++
                    timer?.cancel(false)
                    timer = null
                    deliver(Runnable { onResult(result) })
                }
            }
        }
    }
}
