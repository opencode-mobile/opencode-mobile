package dev.opencode.mobile.domain.live

import dev.opencode.mobile.network.isCancellation
import kotlinx.coroutines.CancellationException

/**
 * Rethrows a cancelled read as cancellation, so the sync coordinator reports it as cancelled and
 * no store publishes it as a failed load (a protocol probe that lost its race, a call whose job
 * ended under it, OkHttp's "Canceled"). Any other failure returns for the caller to handle.
 */
internal fun rethrowIfCancellation(error: Throwable) {
    if (error is CancellationException) throw error
    if (isCancellation(error)) throw CancellationException("request cancelled").apply { initCause(error) }
}
