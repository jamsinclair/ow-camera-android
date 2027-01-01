package net.sourceforge.opencamera.test

import net.sourceforge.opencamera.PebbleMessageClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PebbleMessageClockTest {
    private val now = 1_797_259_071L
    private val watchReplyThreshold = 10L

    private fun PebbleMessageClock.request(sentAt: Long, receivedAt: Long) =
        acceptMessage(sentAt, receivedAt, isCapture = false)

    private fun PebbleMessageClock.capture(sentAt: Long, receivedAt: Long) =
        acceptMessage(sentAt, receivedAt, isCapture = true)

    private fun assertWorksAfterOnePreviewRetry(offset: Long) {
        val clock = PebbleMessageClock()

        assertFalse(clock.request(now - offset, now))
        assertTrue(clock.request(now + 4 - offset, now + 4))
        assertTrue(clock.capture(now + 5 - offset, now + 5))

        val replyTimestamp = now + 5 - clock.offset
        val watchTime = now + 5 - offset
        assertTrue(abs(watchTime - replyTimestamp) <= watchReplyThreshold)
    }

    @Test
    fun matchingClocksKeepThreeSecondLimit() {
        assertTrue(PebbleMessageClock().capture(now, now))
        assertTrue(PebbleMessageClock().capture(now - 3, now))
        assertTrue(PebbleMessageClock().capture(now + 3, now))
        assertFalse(PebbleMessageClock().capture(now - 4, now))
        assertFalse(PebbleMessageClock().capture(now + 4, now))
    }

    @Test
    fun watchBehindPhone() {
        listOf(4L, 9L, 23L, 3600L).forEach { assertWorksAfterOnePreviewRetry(it) }
    }

    @Test
    fun watchAheadOfPhone() {
        listOf(-4L, -9L, -23L, -3600L).forEach { assertWorksAfterOnePreviewRetry(it) }
    }

    @Test
    fun secondCaptureWorksWhenPreviewIsOff() {
        for (offset in listOf(23L, -23L)) {
            val clock = PebbleMessageClock()
            assertFalse(clock.capture(now - offset, now))
            assertTrue(clock.capture(now + 3 - offset, now + 3))
        }
    }

    @Test
    fun savedOffsetWorksOnFirstCapture() {
        assertTrue(PebbleMessageClock(23).capture(now - 23, now))
        assertTrue(PebbleMessageClock(-23).capture(now + 23, now))
    }

    @Test
    fun staleMessagesAreDroppedWithSkewedClocks() {
        for (offset in listOf(23L, -23L)) {
            assertFalse(PebbleMessageClock(offset).capture(now - offset - 4, now))
            assertFalse(PebbleMessageClock(offset).request(now - offset - 600, now))
        }
    }

    @Test
    fun clockChangeIsRelearned() {
        val clock = PebbleMessageClock(23)
        assertFalse(clock.request(now, now))
        assertTrue(clock.request(now + 4, now + 4))
        assertEquals(0L, clock.offset)
        assertTrue(clock.capture(now + 5, now + 5))
    }

    @Test
    fun captureWorksAfterClockIsSetBack() {
        val clock = PebbleMessageClock()
        assertTrue(clock.capture(now, now))
        assertFalse(clock.request(now + 10 - 600, now + 10))
        assertTrue(clock.request(now + 14 - 600, now + 14))
        assertTrue(clock.capture(now + 15 - 600, now + 15))
    }

    @Test
    fun jitterNearTheLimitIsLearned() {
        val clock = PebbleMessageClock()
        assertTrue(clock.request(now - 3, now))
        assertTrue(clock.request(now + 4 - 4, now + 4))
        assertEquals(4L, clock.offset)
    }

    @Test
    fun floodOfOldMessagesIsDropped() {
        val clock = PebbleMessageClock()
        for (i in 0L until 200L) {
            assertFalse(clock.capture(now - 600 + i, now + i / 100))
        }
        assertEquals(0L, clock.offset)
        assertTrue(clock.capture(now + 2, now + 2))
    }

    @Test
    fun repeatedOldMessageIsNeverLearned() {
        val clock = PebbleMessageClock()
        for (i in 0L until 60L) {
            assertFalse(clock.capture(now - 600, now + i))
        }
        assertEquals(0L, clock.offset)
    }

    @Test
    fun replayAtSessionStartIsDropped() {
        for (offset in listOf(0L, 23L, -23L)) {
            val clock = PebbleMessageClock(offset)
            assertFalse(clock.request(now - offset - 605, now))
            assertFalse(clock.capture(now - offset - 600, now))
            assertTrue(clock.request(now - offset, now))
            assertTrue(clock.capture(now + 1 - offset, now + 1))
        }
    }

    @Test
    fun replayMixedWithLiveMessagesIsNeverLearned() {
        val clock = PebbleMessageClock()
        for (i in 0L until 60L) {
            assertTrue(clock.request(now + i, now + i))
            assertFalse(clock.capture(now + i - 20, now + i))
        }
        assertEquals(0L, clock.offset)
    }

    @Test
    fun recentCapturesCannotBeReplayed() {
        val clock = PebbleMessageClock()
        assertTrue(clock.capture(now, now))
        assertTrue(clock.capture(now + 1, now + 1))
        assertFalse(clock.capture(now, now + 2))
        assertFalse(clock.capture(now + 1, now + 2))
        assertTrue(clock.capture(now + 2, now + 2))
    }

    @Test
    fun captureDoesNotBlockPreviewInTheSameSecond() {
        val clock = PebbleMessageClock()
        assertTrue(clock.capture(now, now))
        assertTrue(clock.request(now, now))
    }
}
