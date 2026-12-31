package dev.opencode.mobile.ui.components

import androidx.compose.animation.core.calculateTargetValue
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.components.actions.DSSwipeAction
import dev.opencode.designsystem.components.actions.DSSwipeActions
import dev.opencode.designsystem.components.actions.DSSwipeActionsEdge
import dev.opencode.designsystem.components.actions.DSSwipeActionsTone
import dev.opencode.designsystem.components.actions.DSSwipeHook
import dev.opencode.designsystem.components.actions.LocalDSSwipeHook
import dev.opencode.designsystem.draw.DSPressHook
import dev.opencode.designsystem.draw.LocalDSPressHook
import dev.opencode.designsystem.spec.DSSwipeActionsLook
import dev.opencode.mobile.theme.openCodeColor

/** What the row sits on; the sliding row is painted with it so the action shows only beside it. */
enum class OpenCodeSwipeToRevealContainer {
    /** A screen's background. */
    Screen,

    /** An [OpenCodeBottomSheet] body. */
    Sheet,
}

private val RevealLook = DSSwipeActionsLook.own("opencode.reveal")

/** The part of each step that the row still takes when it is dragged past its action. */
private const val RESISTANCE = 0.25f

/**
 * A row whose swipe toward the start reveals one action at its end, such as Remove from
 * favorites. Unlike [OpenCodeSwipeToRemove] the swipe never acts by itself: the row settles open
 * and the user taps the action ([onAction]); a tap on the open row, or a swipe back, closes it.
 *
 * The open state is the caller's ([revealed] / [onRevealedChange]), so a list keeps at most one
 * row open and closes it when the list changes mode. The swipe follows the layout direction
 * (toward the left in left-to-right layouts, toward the right in right-to-left ones) and only
 * horizontal drags take it, so the list still scrolls vertically. Screen readers get the action
 * as a custom action named [actionDescription] whether or not the row is open. The Design System library draws it.
 */
@Composable
fun OpenCodeSwipeToReveal(
    actionLabel: String,
    actionDescription: String,
    revealed: Boolean,
    onRevealedChange: (Boolean) -> Unit,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    container: OpenCodeSwipeToRevealContainer = OpenCodeSwipeToRevealContainer.Screen,
    content: @Composable () -> Unit,
) {
    if (!enabled) {
        Box(modifier = modifier) { content() }
        return
    }
    val ground =
        when (container) {
            OpenCodeSwipeToRevealContainer.Screen -> openCodeColor("background-base")
            OpenCodeSwipeToRevealContainer.Sheet -> openCodeColor("surface-base")
        }
    val swipe =
        remember(ground) {
            DSSwipeHook(ground = ground, gives = RESISTANCE, staysOpen = ::swipeRevealSettlesOpen, clipsLabel = true)
        }
    val around = LocalDSPressHook.current
    val indication = LocalIndication.current
    // The action shows a press and the keyboard's focus with the ripple alone.
    val press = remember(indication) { DSPressHook(indication = indication, ring = { _, _ -> Modifier }) }
    CompositionLocalProvider(LocalDSSwipeHook provides swipe, LocalDSPressHook provides press) {
        DSSwipeActions(
            open = if (revealed) DSSwipeActionsEdge.trailing else null,
            onOpenChange = { onRevealedChange(it != null) },
            modifier = modifier,
            trailing =
                listOf(
                    DSSwipeAction(
                        glyph = null,
                        label = actionLabel,
                        tone = DSSwipeActionsTone.danger,
                        accessibilityLabel = actionDescription,
                        onClick = onAction,
                    ),
                ),
            look = RevealLook,
        ) {
            // What the row holds shows a press as it does outside of here.
            CompositionLocalProvider(LocalDSPressHook provides around, content = content)
        }
    }
}

/**
 * Whether a reveal swipe released at [travel] (pixels toward the start) with [velocityTowardStart]
 * (px/s, positive toward the start) settles open: past half the action, or flung far enough.
 */
internal fun swipeRevealSettlesOpen(
    travel: Float,
    velocityTowardStart: Float,
    actionWidth: Float,
): Boolean {
    if (actionWidth <= 0f) return false
    val projected = exponentialDecay<Float>().calculateTargetValue(travel, velocityTowardStart)
    return projected >= actionWidth / 2f
}
