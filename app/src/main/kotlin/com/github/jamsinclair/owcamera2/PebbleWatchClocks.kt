package com.github.jamsinclair.owcamera2

import android.content.Context
import android.util.Log

/**
 * Holds a [PebbleMessageClock] per watch and remembers the learned offsets between app runs.
 * Only [currentWatchTimestamp] may be called from outside the Pebble message thread.
 */
object PebbleWatchClocks {
    private const val TAG = "PebbleWatchClocks"
    private const val PREFS_NAME = "pebble_watch_clock_offsets"

    private val clocks = mutableMapOf<String, PebbleMessageClock>()
    @Volatile
    private var activeClock: PebbleMessageClock? = null

    fun acceptMessage(context: Context, watchId: String, watchTimestamp: Long, isCapture: Boolean): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val clock = clocks.getOrPut(watchId) { PebbleMessageClock(prefs.getLong(watchId, 0L)) }
        val previousOffset = clock.offset

        val accepted = clock.acceptMessage(watchTimestamp, phoneTimestamp(), isCapture)

        if (clock.offset != previousOffset) {
            Log.i(TAG, "Watch clock offset changed from ${previousOffset}s to ${clock.offset}s")
            prefs.edit().putLong(watchId, clock.offset).apply()
        }
        if (accepted) {
            activeClock = clock
        }
        return accepted
    }

    /** Current time on the watch's clock, as the watch drops replies too far from its own time. */
    fun currentWatchTimestamp(): Long = phoneTimestamp() - (activeClock?.offset ?: 0L)

    private fun phoneTimestamp(): Long = System.currentTimeMillis() / 1000L
}
