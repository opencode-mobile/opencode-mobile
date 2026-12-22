package dev.opencode.mobile.network

import kotlinx.coroutines.CancellationException
import java.io.IOException

/**
 * The request was cancelled rather than failed: a coroutine cancellation (including Ktor's
 * `JobCancellationException: Parent job is Completed` when the call's job ended under it) or
 * OkHttp's `IOException("Canceled")` for a call cancelled by its caller (a protocol probe that
 * lost the race, a load torn down). Report these as cancelled, never as failures. Same rule as
 * iOS `OpenCodeAPITrace.isCancellation`.
 */
fun isCancellation(error: Throwable): Boolean {
    var current: Throwable? = error
    var depth = 0
    while (current != null && depth < MAX_CAUSE_DEPTH) {
        if (current is CancellationException) return true
        if (current is IOException && current.message.equals(OKHTTP_CANCELED, ignoreCase = true)) return true
        current = current.cause
        depth += 1
    }
    return false
}

private const val OKHTTP_CANCELED = "Canceled"
private const val MAX_CAUSE_DEPTH = 8
