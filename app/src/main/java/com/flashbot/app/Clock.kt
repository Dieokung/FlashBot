package com.flashbot.app

import android.os.SystemClock

/**
 * Wall-clock time derived from the monotonic clock (elapsedRealtime).
 * Anchored to System.currentTimeMillis() and re-anchored on every resume,
 * so countdown frames never jump backwards or stall when the user edits the clock.
 */
object Clock {
    @Volatile private var anchorWall = System.currentTimeMillis()
    @Volatile private var anchorElapsed = SystemClock.elapsedRealtime()

    fun resync() {
        anchorWall = System.currentTimeMillis()
        anchorElapsed = SystemClock.elapsedRealtime()
    }

    fun now(): Long = anchorWall + (SystemClock.elapsedRealtime() - anchorElapsed)
}
