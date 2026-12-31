package dev.opencode.designsystem.components.overlays

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.systemShadow
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.ownShadow
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

// What a Dialog and a Modal of `kind: centered` have in common, by the settings of the Dialog.

/** The scrim of both, as strong as `dialog.scrim` says. */
@Composable
internal fun BoxScope.CenteredScrim(
    motion: OverlayMotion,
    onTap: () -> Unit,
) = Scrim(motion, DSTheme.component("dialog").sizeBetween("scrim")?.value, onTap)

/** The card in the middle, at most [width] wide. [wayOut] is what a screen reader's own way out does, or null when there is none. */
@Composable
internal fun BoxScope.CenteredCard(
    open: Boolean,
    motion: OverlayMotion,
    name: String,
    fill: DSFill,
    radius: Dp,
    width: Dp,
    modifier: Modifier,
    wayOut: (() -> Unit)?,
    content: @Composable BoxScope.() -> Unit,
) {
    val style = DSTheme.component("dialog")
    val inset = style.sizeBetween("inset") ?: DSTheme.space.screen
    val rise = style.sizeBetween("rise") ?: DSTheme.space.md
    val way = if (open) rise else style.sizeBetween("riseOut") ?: rise
    val moves = style.option("travel") != "fade"
    val shape = dsShape(radius)
    val elevation = style.ownShadow()
    val bySystem = style.option("shadowForm") == "system"
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                // On the whole screen, so fading does not cut the panel's shadow.
                .graphicsLayer {
                    alpha = motion.opacity
                    if (moves) translationY = (1f - motion.fraction) * way.toPx()
                }.then(if (LocalInlineOverlay.current != null) Modifier else Modifier.safeDrawingPadding())
                // One that is cut goes on to where the screen ends.
                .padding(horizontal = inset, vertical = if (style.option("tooTall") == "cut") 0.dp else inset),
        contentAlignment = Alignment.Center,
    ) {
        DSContainer(
            fill = fill,
            shape = shape,
            modifier =
                modifier
                    .widthIn(max = width)
                    .fillMaxWidth()
                    .then(if (bySystem) Modifier.systemShadow(fill.shadow(elevation), shape) else Modifier)
                    .named(name, wayOut)
                    .outsideTap {},
            elevation = if (bySystem) DSTheme.elevation.none else elevation,
            content = content,
        )
    }
}

@Composable
private fun Modifier.named(
    name: String,
    wayOut: (() -> Unit)?,
): Modifier {
    val leave by rememberUpdatedState(wayOut)
    val canLeave = wayOut != null
    return semantics {
        if (name.isNotEmpty()) paneTitle = name
        if (canLeave) {
            dismiss {
                leave?.invoke()
                true
            }
        }
    }
}

/** Puts the focus of a keyboard on the card itself and on none of its controls. Without semantics, so a screen reader hears no more. */
@Composable
internal fun Modifier.takesFirstFocus(): Modifier {
    val card = remember { FocusRequester() }
    val asks = LocalInputModeManager.current.inputMode == InputMode.Keyboard && LocalInlineOverlay.current == null
    LaunchedEffect(Unit) { if (asks) card.requestFocus() }
    return focusRequester(card).focusTarget()
}
