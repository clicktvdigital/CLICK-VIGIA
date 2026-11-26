package com.voidnullvalue.icseelocal.video

/** Derive an observed bits-per-second rate from two successive Android UID counters.
 * -1 means unavailable (unsupported counter, invalid interval or device counter reset).
 * Not a bitrate estimate, nor a measure of Internet speed.
 */
internal fun calculateObservedBps(previousBytes: Long, currentBytes: Long, elapsedMs: Long): Long {
    if (previousBytes < 0L || currentBytes < previousBytes || elapsedMs <= 0L) return -1L
    return (((currentBytes - previousBytes).toDouble() * 8_000.0) / elapsedMs)
        .toLong().coerceAtLeast(0L)
}
