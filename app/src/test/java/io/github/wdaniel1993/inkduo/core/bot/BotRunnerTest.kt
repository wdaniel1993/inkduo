package io.github.wdaniel1993.inkduo.core.bot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** B8 / P1: bot turns run off the caller's thread, honour their deadline, always answer, stale answers die. */
class BotRunnerTest {

    private val delivered = CopyOnWriteArrayList<String?>()
    private fun runner(timeoutMs: Long = 1000L) = BotRunner<String>(
        timeoutMs = timeoutMs,
        deliver = { it.run() },
    )

    @Test
    fun theTurnRunsOnABackgroundThreadAndReturnsAtOnce() {
        val r = runner()
        val caller = Thread.currentThread().name
        var botThread = ""
        val answer = CountDownLatch(1)
        val t0 = System.nanoTime()
        r.request(
            compute = { botThread = Thread.currentThread().name; "move" },
            onResult = { delivered.add(it); answer.countDown() },
        )
        assertTrue("request returns without waiting for the bot", System.nanoTime() - t0 < 200_000_000L)
        assertTrue(answer.await(2, TimeUnit.SECONDS))
        assertEquals(listOf("move"), delivered)
        assertTrue("bot ran off the caller's thread ($botThread)", botThread.isNotEmpty() && botThread != caller)
    }

    @Test
    fun aCancelledOrSupersededAnswerIsThrownAway() {
        val r = runner()
        val slow = CountDownLatch(1)
        r.request(compute = { Thread.sleep(150); "old" }, onResult = { delivered.add("old:$it") })
        r.cancel()
        r.request(compute = { "new" }, onResult = { delivered.add("new:$it"); slow.countDown() })
        assertTrue(slow.await(2, TimeUnit.SECONDS))
        Thread.sleep(250)
        assertEquals(listOf("new:new"), delivered)
    }

    @Test
    fun aTurnPastTheTimeoutIsAnsweredWithTheFallbackMove() {
        val r = runner(timeoutMs = 80L)
        val done = CountDownLatch(1)
        r.request(
            compute = { Thread.sleep(400); "late" },
            fallback = { "quick" },
            onResult = { delivered.add(it); done.countDown() },
        )
        assertTrue("fallback answer arrives", done.await(2, TimeUnit.SECONDS))
        assertEquals("the quick legal move answers, not null", listOf("quick"), delivered)
        Thread.sleep(400)
        assertEquals("the late answer never follows", listOf("quick"), delivered)
    }

    @Test
    fun aBotThatThrowsStillAnswersWithTheFallbackMove() {
        val r = runner()
        val done = CountDownLatch(1)
        r.request(
            compute = { throw IllegalStateException("boom") },
            fallback = { "quick" },
            onResult = { delivered.add(it); done.countDown() },
        )
        assertTrue(done.await(2, TimeUnit.SECONDS))
        assertEquals(listOf("quick"), delivered)
    }

    @Test
    fun cancelStopsTheRunningCalculationNotOnlyItsAnswer() {
        val r = runner()
        val started = CountDownLatch(1)
        val interrupted = CountDownLatch(1)
        r.request(
            compute = {
                started.countDown()
                try {
                    Thread.sleep(5000)
                } catch (e: InterruptedException) {
                    interrupted.countDown()
                }
                "stopped"
            },
            onResult = { delivered.add("old:$it") },
        )
        assertTrue(started.await(2, TimeUnit.SECONDS))
        val t0 = System.nanoTime()
        r.cancel()
        assertTrue("the worker thread is interrupted", interrupted.await(1, TimeUnit.SECONDS))
        assertTrue("the interrupt is immediate", System.nanoTime() - t0 < 500_000_000L)
        Thread.sleep(150)
        assertTrue("no answer is delivered after cancel", delivered.isEmpty())
    }

    /**
     * One calculation at a time: a superseded worker that ignores the interrupt must not overlap
     * the new compute (bots carry plain HashMap search memos, so two computes on one instance race).
     */
    @Test
    fun onlyOneCalculationRunsAtATime() {
        val r = runner()
        val active = java.util.concurrent.atomic.AtomicInteger(0)
        val maxActive = java.util.concurrent.atomic.AtomicInteger(0)
        val started = CountDownLatch(1)
        val done = CountDownLatch(1)
        val busy = {
            val n = active.incrementAndGet()
            maxActive.updateAndGet { maxOf(it, n) }
            started.countDown()
            val until = System.nanoTime() + 400_000_000L
            while (System.nanoTime() < until) Thread.onSpinWait()
            active.decrementAndGet()
            "move"
        }
        r.request(compute = busy, onResult = { delivered.add("old:$it") })
        assertTrue("the first compute started", started.await(2, TimeUnit.SECONDS))
        // Well inside the 400 ms busy window of the first compute, even on a loaded machine.
        r.request(compute = busy, onResult = { delivered.add("new:$it"); done.countDown() })
        assertTrue("the new turn answers", done.await(3, TimeUnit.SECONDS))
        assertEquals("two computes never run side by side", 1, maxActive.get())
        Thread.sleep(200)
        assertEquals("only the new answer is delivered", listOf("new:move"), delivered.toList())
    }

    /**
     * The timeout fallback runs on the same single worker as the compute, so a compute that
     * ignores the interrupt (a real bot can be mid-search for a moment) never overlaps the quick
     * fallback move — even then exactly one calculation is active at a time.
     */
    @Test
    fun theTimeoutFallbackNeverOverlapsAnInterruptIgnoringCompute() {
        val r = runner(timeoutMs = 80L)
        val active = java.util.concurrent.atomic.AtomicInteger(0)
        val maxActive = java.util.concurrent.atomic.AtomicInteger(0)
        val done = CountDownLatch(1)
        val holding = {
            val n = active.incrementAndGet()
            maxActive.updateAndGet { maxOf(it, n) }
            val until = System.nanoTime() + 250_000_000L
            while (System.nanoTime() < until) Thread.onSpinWait() // ignores the interrupt
            active.decrementAndGet()
            "move"
        }
        r.request(
            compute = { holding() },
            fallback = { holding() },
            onResult = { delivered.add(it); done.countDown() },
        )
        assertTrue("the fallback move still arrives", done.await(3, TimeUnit.SECONDS))
        assertEquals("the fallback never overlaps the compute", 1, maxActive.get())
        Thread.sleep(250)
        assertEquals("exactly one answer", listOf("move"), delivered.toList())
    }

    @Test
    fun aNewRequestInterruptsTheOldCalculation() {
        val r = runner()
        val started = CountDownLatch(1)
        val interrupted = CountDownLatch(1)
        r.request(
            compute = {
                started.countDown()
                try {
                    Thread.sleep(5000)
                } catch (e: InterruptedException) {
                    interrupted.countDown()
                }
                "old"
            },
            onResult = { delivered.add("old:$it") },
        )
        assertTrue(started.await(2, TimeUnit.SECONDS))
        val fresh = CountDownLatch(1)
        r.request(compute = { "new" }, onResult = { delivered.add("new:$it"); fresh.countDown() })
        assertTrue("the superseded worker is interrupted", interrupted.await(1, TimeUnit.SECONDS))
        assertTrue(fresh.await(2, TimeUnit.SECONDS))
        Thread.sleep(150)
        assertEquals(listOf("new:new"), delivered)
    }
}
