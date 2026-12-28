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
}
