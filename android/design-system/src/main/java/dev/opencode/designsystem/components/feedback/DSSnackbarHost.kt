package dev.opencode.designsystem.components.feedback

import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.layout.LocalDSFocusReturn
import dev.opencode.designsystem.theme.DSTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The messages of one [DSSnackbarHost], shown one at a time. By the style a new one waits for its turn, or takes the place of the one that
 * is up.
 */
@Stable
class DSSnackbarHostState {
    private val turn = Mutex()

    internal var current by mutableStateOf<SnackbarVisit?>(null)
        private set

    /** Whether a new message takes the place of the one that is up. The host says it, by the style's `queue`. */
    internal var replaces = false

    /** Whether a message is on screen, also while it comes and goes. */
    val isShowing: Boolean get() = current != null

    /**
     * Shows a message for [time] milliseconds, or as long as the style says, and waits until it is gone. Where messages replace each other
     * it waits only until this one starts to go. With an [actionLabel] it has a button; true means it was pressed. [detail] is a second
     * line, and [actionContent] is drawn in place of the button.
     */
    suspend fun show(
        message: String,
        tone: DSSnackbarTone = DSSnackbarTone.neutral,
        actionLabel: String? = null,
        time: Long? = null,
        detail: String = "",
        actionContent: (@Composable () -> Unit)? = null,
    ): Boolean {
        val visit = SnackbarVisit(SnackbarSays(message, tone, actionLabel, detail, actionContent), time)
        if (replaces) return inPlace(visit)
        return turn.withLock {
            try {
                current = visit
                visit.gone.await()
            } finally {
                drop(visit)
            }
        }
    }

    /** The same message once more only has its time again. */
    private suspend fun inPlace(visit: SnackbarVisit): Boolean {
        val up = current
        val stays = up != null && up.state != DSSnackbarState.leaving && up.says.isSameAs(visit.says)
        val shown = if (up != null && stays) up else visit
        if (stays) {
            shown.again()
        } else {
            up?.leave(acted = false)
            current = visit
        }
        val round = shown.round
        try {
            return shown.answer.await()
        } catch (stopped: CancellationException) {
            // It goes as it always does, unless someone has asked for it again.
            if (shown.round == round) shown.leave(acted = false)
            throw stopped
        }
    }

    internal fun drop(visit: SnackbarVisit) {
        if (current === visit) current = null
    }
}

/** One message's time on screen. */
@Stable
internal class SnackbarVisit(
    val says: SnackbarSays,
    val time: Long?,
) {
    val message: String get() = says.message

    var state by mutableStateOf(DSSnackbarState.entering)
        private set

    /** One more each time the message is asked for while it is up. */
    var round by mutableIntStateOf(0)
        private set

    /** Completes when the bar starts to leave, with whether its button was pressed. */
    val answer = CompletableDeferred<Boolean>()

    /** The same once the bar has left. */
    val gone = CompletableDeferred<Boolean>()
    private var acted = false

    fun enter() {
        if (state == DSSnackbarState.entering) state = DSSnackbarState.shown
    }

    fun again() {
        round++
    }

    /** Starts leaving. Only the first call counts. */
    fun leave(acted: Boolean) {
        if (state == DSSnackbarState.leaving) return
        this.acted = acted
        state = DSSnackbarState.leaving
        answer.complete(acted)
    }

    fun finish() {
        gone.complete(acted)
    }
}

/**
 * Where the messages of [state] appear, centred; a Screen Scaffold's `message` slot is the place for it. A message leaves by itself, later
 * when the user's settings ask for more time, and not while the pointer or keyboard focus is on its action, unless the style says so.
 * [onHeightChange] hears how far it reaches above the foot of its place, the room that [modifier] gives it included, and 0 once it leaves.
 */
@Composable
fun DSSnackbarHost(
    state: DSSnackbarHostState,
    modifier: Modifier = Modifier,
    onHeightChange: (Dp) -> Unit = {},
) {
    val style = DSTheme.component("snackbar")
    val replaces = style.option("queue") == "replace"
    SideEffect { state.replaces = replaces }
    val visit = state.current
    val reach = remember { mutableIntStateOf(0) }
    TellHeight(visit != null && visit.state != DSSnackbarState.leaving, reach, onHeightChange)
    if (visit == null) return
    // Empty at the sides, where touches go through to what is below.
    Box(Modifier.onSizeChanged { reach.intValue = it.height }.then(modifier).fillMaxWidth(), contentAlignment = Alignment.Center) {
        key(visit) { ShownMessage(state, visit) }
    }
}

@Composable
private fun ShownMessage(
    state: DSSnackbarHostState,
    visit: SnackbarVisit,
) {
    val style = DSTheme.component("snackbar")
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    var focused by remember { mutableStateOf(false) }
    val back = LocalDSFocusReturn.current
    PlayVisit(state, visit, held = style.option("hold") != "none" && (hovered || focused))
    SnackbarBar(
        says = visit.says,
        onAction = {
            if (focused) back?.restore()
            visit.leave(acted = true)
        },
        pose = if (visit.state == DSSnackbarState.shown) SnackbarPose.shown else SnackbarPose.gone,
        modifier =
            Modifier
                .padding(horizontal = style.sizeBetween("inset") ?: 0.dp)
                .onFocusChanged { focused = it.hasFocus }
                .semantics {
                    dismiss {
                        visit.leave(acted = false)
                        true
                    }
                },
        // On the whole bar it would keep touches from what is under it.
        actionModifier = Modifier.hoverable(interactions),
        onTap = if (style.option("tap") == "dismiss") ({ visit.leave(acted = false) }) else null,
    )
}

/** Brings the message in, keeps it for its time, which does not run while it is [held], and takes it out. */
@Composable
private fun PlayVisit(
    state: DSSnackbarHostState,
    visit: SnackbarVisit,
    held: Boolean,
) {
    val style = DSTheme.component("snackbar")
    val accessibility = LocalAccessibilityManager.current
    val usual = visit.time ?: style.sizeBetween("time")?.value?.toLong() ?: READING_TIME
    val leaveTime = style.snackbarMove(entering = false).millis()
    LaunchedEffect(visit.state, held, visit.round) {
        when (visit.state) {
            DSSnackbarState.entering -> visit.enter()
            DSSnackbarState.shown ->
                if (!held) {
                    val time =
                        accessibility?.calculateRecommendedTimeoutMillis(
                            originalTimeoutMillis = usual,
                            containsIcons = visit.says.tone != DSSnackbarTone.neutral,
                            containsText = true,
                            containsControls = visit.says.hasAction,
                        ) ?: usual
                    delay(time)
                    visit.leave(acted = false)
                }
            DSSnackbarState.leaving -> {
                delay(leaveTime)
                visit.finish()
                state.drop(visit)
            }
        }
    }
    DisposableEffect(visit) {
        onDispose { if (visit.state == DSSnackbarState.leaving) state.drop(visit) }
    }
}

/** How long a way from 0 to 1 takes, for a spring until nobody can see it move. */
internal fun FiniteAnimationSpec<Float>.millis(): Long {
    val from = AnimationVector1D(0f)
    return vectorize(Float.VectorConverter).getDurationNanos(from, AnimationVector1D(1f), from) / NANOS_IN_A_MILLI
}

private const val NANOS_IN_A_MILLI = 1_000_000L

/** Milliseconds to read a short message. No style changes how fast people read. */
private const val READING_TIME = 5000L
