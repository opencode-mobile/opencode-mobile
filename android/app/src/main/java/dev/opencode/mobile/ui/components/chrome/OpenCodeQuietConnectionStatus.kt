package dev.opencode.mobile.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** How long a connection attempt shows only its dot, so a quick reconnect moves nothing. */
internal val QuietStatusConnectingDelay = 2.seconds

/**
 * How long a problem has to last before it shows. Coming back to the foreground can report
 * the stopped stream as offline for a moment before it starts again.
 */
internal val QuietStatusProblemDelay = 300.milliseconds

/** Once the status text is up it stays at least this long, so it never flashes. */
internal val QuietStatusMinimumTextDuration = 800.milliseconds

/** What a quiet status draws: always a dot, and a line of text only while [showsText]. */
internal data class OpenCodeQuietConnectionStatus(
    val dot: OpenCodeSessionConnectionStatus,
    /** Status named by the text; kept while the text fades out. */
    val text: OpenCodeSessionConnectionStatus = dot,
    val showsText: Boolean = false,
)

/** Turns the reported connection status into the calmer one on screen. */
internal class OpenCodeQuietConnectionStatusState(
    initial: OpenCodeSessionConnectionStatus,
    private val timeSource: TimeSource = TimeSource.Monotonic,
) {
    var displayed by mutableStateOf(OpenCodeQuietConnectionStatus(dot = initial))
        private set

    private var textShownAt: TimeMark? = null

    /** Moves the display to [status]; cancel it when a newer status arrives. */
    suspend fun show(status: OpenCodeSessionConnectionStatus) {
        when (status) {
            OpenCodeSessionConnectionStatus.Live -> {
                textShownAt?.let { delay(QuietStatusMinimumTextDuration - it.elapsedNow()) }
                textShownAt = null
                displayed = displayed.copy(dot = status, showsText = false)
            }
            OpenCodeSessionConnectionStatus.Connecting -> {
                if (!displayed.showsText) {
                    displayed = displayed.copy(dot = status)
                    delay(QuietStatusConnectingDelay)
                }
                showText(status)
            }
            OpenCodeSessionConnectionStatus.Offline,
            OpenCodeSessionConnectionStatus.AuthFailed,
            -> {
                delay(QuietStatusProblemDelay)
                showText(status)
            }
        }
    }

    private fun showText(status: OpenCodeSessionConnectionStatus) {
        if (!displayed.showsText) textShownAt = timeSource.markNow()
        displayed = OpenCodeQuietConnectionStatus(dot = status, text = status, showsText = true)
    }
}

@Composable
internal fun rememberQuietConnectionStatus(status: OpenCodeSessionConnectionStatus): OpenCodeQuietConnectionStatus {
    val state = remember { OpenCodeQuietConnectionStatusState(status) }
    LaunchedEffect(state, status) { state.show(status) }
    return state.displayed
}
