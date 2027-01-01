package dev.opencode.designsystem.components.overlays

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.unit.Dp
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.layout.LocalDSPageMargin
import dev.opencode.designsystem.components.layout.LocalDSToEdge
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSModalLook
import dev.opencode.designsystem.theme.DSTheme

/** A Modal of `kind: centered`: a card in the middle that holds [content] and a close button called [closeLabel] in its corner. */
@Composable
internal fun CenteredModal(
    open: Boolean,
    onDismiss: () -> Unit,
    name: String,
    closeLabel: String,
    closesOutside: Boolean,
    look: DSModalLook?,
    modifier: Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val style = DSTheme.component("modal", look)
    val standard = DSTheme.motion.standardSpec<Float>()
    val moves = OverlayMoves(style.move("enter", standard), style.move("leave", standard))
    OverlayWindow(open, onDismiss, moves = moves) { motion ->
        CenteredScrim(motion) { if (closesOutside) onDismiss() }
        CenteredCard(
            open = open,
            motion = motion,
            name = name,
            fill = DSFill(style.ground(DSTheme.colors), DSTheme.colors.text),
            radius = style.sizeBetween("cardRadius") ?: style.radius("radius"),
            width = style.sizeBetween("width") ?: DSTheme.size.touch * CARD_WIDTH_TOUCHES,
            modifier = modifier,
            wayOut = onDismiss,
        ) {
            val entry = remember { EntryField() }
            val close = remember { FocusRequester() }
            CenteredContent(style.sizeBetween("pad") ?: DSTheme.space.xl, style.sizeBetween("padTop") ?: usualTop(), entry, content)
            DSIconButton(
                glyph = DSGlyph.close,
                accessibilityLabel = closeLabel,
                onClick = onDismiss,
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(style.sizeBetween("corner") ?: DSTheme.space.sm)
                        .focusRequester(close),
            )
            StartOnField(entry, close)
        }
    }
}

/** The content starts under the close button. */
@Composable
private fun usualTop(): Dp = DSTheme.size.touch + DSTheme.space.sm

/** It scrolls when the window is too low for it, unless the style cuts what is too tall, as it does a Dialog. */
@Composable
private fun CenteredContent(
    pad: Dp,
    top: Dp,
    entry: EntryField,
    content: @Composable ColumnScope.() -> Unit,
) {
    val cuts = DSTheme.component("dialog").option("tooTall") == "cut"
    CompositionLocalProvider(LocalEntryField provides entry, LocalDSPageMargin provides pad, LocalDSToEdge provides pad) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .then(if (cuts) Modifier else Modifier.verticalScroll(rememberScrollState()))
                    .padding(start = pad, end = pad, top = top, bottom = pad),
            content = content,
        )
    }
}

/** The first text field has the focus, or with a keyboard the [close] button where there is none. */
@Composable
private fun StartOnField(
    entry: EntryField,
    close: FocusRequester,
) {
    val asks = LocalInlineOverlay.current == null
    val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    LaunchedEffect(Unit) {
        val field = entry.first
        when {
            !asks -> Unit
            field != null -> field.requestFocus()
            keyboard -> close.requestFocus()
        }
    }
}

private const val CARD_WIDTH_TOUCHES = 8
