package io.github.wdaniel1993.inkduo.core.bot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** B8: bot turns run off the caller's thread, are capped at one second, and stale answers die. */
class BotRunnerTest {

    private val delivered = CopyOnWriteArrayList<String?>()
    private val latch = CountDownLatch(1)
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
            { botThread = Thread.currentThread().name; "move" },
            { delivered.add(it); answer.countDown() },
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
        r.request({ Thread.sleep(150); "old" }, { delivered.add("old:$it") })
        r.cancel()
        r.request({ "new" }, { delivered.add("new:$it"); slow.countDown() })
        assertTrue(slow.await(2, TimeUnit.SECONDS))
        Thread.sleep(250)
        assertEquals(listOf("new:new"), delivered)
    }

    @Test
    fun aTurnLongerThanOneSecondComesBackEmpty() {
        val r = runner(timeoutMs = 80L)
        val done = CountDownLatch(1)
        val t0 = System.nanoTime()
        r.request({ Thread.sleep(400); "late" }, { delivered.add(it); done.countDown() })
        assertTrue("timeout answer arrives", done.await(2, TimeUnit.SECONDS))
        assertTrue("empty timeout answer", delivered.isNotEmpty() && delivered[0] == null)
        Thread.sleep(250)
        assertNull("the late answer never follows", delivered[0])
    }
}
