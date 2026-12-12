package dev.opencode.mobile.domain.sync

import kotlin.math.min
import kotlin.math.roundToLong

/** REST loader retry: 0.5, 1, 2, 4, 8 s (cap 8 s), ±20% jitter. Same values on iOS. */
internal object SyncRetryBackoff {
    const val INITIAL_MS = 500L
    const val CAP_MS = 8_000L
    const val JITTER_FRACTION = 0.2

    /** The un-jittered delay before retry [attempt] (0-based). */
    fun baseDelayMs(attempt: Int): Long {
        val shift = attempt.coerceIn(0, 16)
        return min(CAP_MS, INITIAL_MS shl shift)
    }

    /** [baseDelayMs] scaled by `1 ± JITTER_FRACTION`; [unitRandom] is uniform in `[0, 1)`. */
    fun delayMs(
        attempt: Int,
        unitRandom: Double,
    ): Long {
        val factor = 1.0 + (unitRandom.coerceIn(0.0, 1.0) * 2.0 - 1.0) * JITTER_FRACTION
        return (baseDelayMs(attempt) * factor).roundToLong()
    }
}
