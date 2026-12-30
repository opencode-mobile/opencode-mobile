package dev.opencode.designsystem.components.feedback

import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.semantics
import dev.opencode.designsystem.components.layout.LocalDSFocusReturn
import dev.opencode.designsystem.theme.DSTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The messages of one [DSSnackbarHost], shown one at a time in the order they came. */
@Stable
class DSSnackbarHostState {
    private val turn = Mutex()

    internal var current by mutableStateOf<SnackbarVisit?>(null)
        private set

    /** Whether a message is on screen, also while it comes and goes. */
    val isShowing: Boolean get() = current != null

    /**
     * Shows a message for [time] milliseconds and waits until it is gone. With an [actionLabel] it has a button; true means
     * it was pressed.
     */
    suspend fun show(
        message: String,
        tone: DSSnackbarTone = DSSnackbarTone.neutral,
        actionLabel: String? = null,
        time: Long = READING_TIME,
    ): Boolean =
        turn.withLock {
            val visit = SnackbarVisit(message, tone, actionLabel, time)
            try {
                current = visit
                visit.gone.await()
            } finally {
                current = null
            }
        }
}

/** One message's time on screen. */
@Stable
internal class SnackbarVisit(
    val message: String,
    val tone: DSSnackbarTone,
    val actionLabel: String?,
    val time: Long,
) {
    var state by mutableStateOf(DSSnackbarState.entering)
        private set

    /** Completes once the bar has left, with whether its button was pressed. */
    val gone = CompletableDeferred<Boolean>()
    private var acted = false

    fun enter() {
        if (state == DSSnackbarState.entering) state = DSSnackbarState.shown
    }

    /** Starts leaving. Only the first call counts. */
    fun leave(acted: Boolean) {
        if (state == DSSnackbarState.leaving) return
        this.acted = acted
        state = DSSnackbarState.leaving
    }

    fun finish() {
        gone.complete(acted)
    }
}

/**
 * Where the messages of [state] appear, centred; a Screen Scaffold's `floating` slot is the place for it. A message leaves by
 * itself, but not while the pointer or keyboard focus is on its action, and later when the user's settings ask for more time.
 */
@Composable
fun DSSnackbarHost(
    state: DSSnackbarHostState,
    modifier: Modifier = Modifier,
) {
    val visit = state.current ?: return
    key(visit) {
        val interactions = remember { MutableInteractionSource() }
        val hovered by interactions.collectIsHoveredAsState()
        var focused by remember { mutableStateOf(false) }
        val accessibility = LocalAccessibilityManager.current
        val leaveTime = DSTheme.motion.standard.toLong()
        val held = hovered || focused
        val back = LocalDSFocusReturn.current

        LaunchedEffect(visit.state, held) {
            when (visit.state) {
                DSSnackbarState.entering -> visit.enter()
                DSSnackbarState.shown ->
                    if (!held) {
                        val time =
                            accessibility?.calculateRecommendedTimeoutMillis(
                                originalTimeoutMillis = visit.time,
                                containsIcons = visit.tone != DSSnackbarTone.neutral,
                                containsText = true,
                                containsControls = visit.actionLabel != null,
                            ) ?: visit.time
                        delay(time)
                        visit.leave(acted = false)
                    }
                DSSnackbarState.leaving -> {
                    delay(leaveTime)
                    visit.finish()
                }
            }
        }
        // Empty at the sides, where touches go through to what is below.
        Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            SnackbarBar(
                message = visit.message,
                tone = visit.tone,
                actionLabel = visit.actionLabel,
                onAction = {
                    if (focused) back?.restore()
                    visit.leave(acted = true)
                },
                pose = if (visit.state == DSSnackbarState.shown) SnackbarPose.shown else SnackbarPose.gone,
                modifier =
                    Modifier
                        .onFocusChanged { focused = it.hasFocus }
                        .semantics {
                            dismiss {
                                visit.leave(acted = false)
                                true
                            }
                        },
                // On the whole bar it would keep touches from what is under it.
                actionModifier = Modifier.hoverable(interactions),
            )
        }
    }
}

/** Milliseconds to read a short message. No style changes how fast people read. */
private const val READING_TIME = 5000L
