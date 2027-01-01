package com.github.jamsinclair.owcamera2

import kotlin.math.abs

/**
 * Decides whether messages from one watch are live, without needing its clock to match the phone's.
 *
 * Pebble OS can flood us with old messages or replay them, so each message carries the watch's time.
 * We learn how far the watch's clock is behind ours and measure staleness against that offset.
 * All times are unix timestamps in seconds.
 */
class PebbleMessageClock(initialOffset: Long = 0L) {
    companion object {
        private const val STALENESS_THRESHOLD = 3L
        private const val MIN_LEARNING_GAP = 3L
        private const val LEARNING_TOLERANCE = 1L
    }

    private data class Sample(val watchTimestamp: Long, val receivedAt: Long) {
        val offset = receivedAt - watchTimestamp
    }

    /** Phone time minus watch time. Negative when the watch is ahead. */
    @Volatile
    var offset = initialOffset
        private set

    private var firstAgreeingSample: Sample? = null
    private var lastCaptureTimestamp: Long? = null

    fun acceptMessage(watchTimestamp: Long, receivedAt: Long, isCapture: Boolean): Boolean {
        val sample = Sample(watchTimestamp, receivedAt)
        learnOffset(sample)

        if (!isFresh(sample)) {
            return false
        }
        if (isCapture) {
            val lastCapture = lastCaptureTimestamp
            if (lastCapture != null && watchTimestamp <= lastCapture) {
                return false
            }
            lastCaptureTimestamp = watchTimestamp
        }
        return true
    }

    private fun isFresh(sample: Sample) = abs(sample.offset - offset) <= STALENESS_THRESHOLD

    /**
     * Only live messages are both sent and received at the same pace. A burst of old messages arrives
     * too close together, and a repeated message always has the same watch timestamp.
     */
    private fun learnOffset(sample: Sample) {
        val first = firstAgreeingSample
        if (first == null || abs(sample.offset - first.offset) > LEARNING_TOLERANCE) {
            firstAgreeingSample = sample
            return
        }

        val isLivePace = sample.watchTimestamp - first.watchTimestamp >= MIN_LEARNING_GAP &&
            sample.receivedAt - first.receivedAt >= MIN_LEARNING_GAP
        if (isLivePace && !isFresh(sample)) {
            offset = sample.offset
            lastCaptureTimestamp = null
        }
    }
}
