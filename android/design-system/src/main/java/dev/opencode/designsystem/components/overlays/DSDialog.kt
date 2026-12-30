package dev.opencode.designsystem.components.overlays

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.actions.DSButtonWidth
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.asGround
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

enum class DSDialogKind { alert, confirm, destructive }

/**
 * A question or message the user has to answer. Put the main one of [actions] last; a style that stacks them shows it
 * first. A [leadingAction] stands apart from them, at the start of their row or last in the stack. Back calls [onDismiss], and so does a tap outside a `confirm`; the other kinds need an answer.
 */
@Composable
fun DSDialog(
    open: Boolean,
    onDismiss: () -> Unit,
    title: String,
    body: String,
    actions: List<DSOverlayAction>,
    kind: DSDialogKind = DSDialogKind.alert,
    leadingAction: DSOverlayAction? = null,
) {
    val inline = LocalInlineOverlay.current != null
    OverlayWindow(open, onDismiss) { motion ->
        Scrim(motion) { if (kind == DSDialogKind.confirm) onDismiss() }
        val rise = DSTheme.space.md
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    // On the whole screen, so fading does not cut the panel's shadow.
                    .graphicsLayer {
                        alpha = motion.opacity
                        translationY = (1f - motion.fraction) * rise.toPx()
                    }.then(if (inline) Modifier else Modifier.safeDrawingPadding())
                    .padding(DSTheme.space.screen),
            contentAlignment = Alignment.Center,
        ) { DialogPanel(title, body, actions, leadingAction, kind) }
    }
}

@Composable
private fun DialogPanel(
    title: String,
    body: String,
    actions: List<DSOverlayAction>,
    leadingAction: DSOverlayAction?,
    kind: DSDialogKind,
) {
    val style = DSTheme.component("dialog")
    val centered = style.option("align") == "center"
    val align = if (centered) TextAlign.Center else TextAlign.Start
    DSContainer(
        fill = dsFill(style.option("fill"), stroke = style.stroke("stroke")).asGround(),
        shape = dsShape(style.sizeBetween("radius") ?: style.radius("radius")),
        modifier =
            Modifier
                .widthIn(max = DSTheme.size.touch * MAX_WIDTH_TOUCHES)
                .fillMaxWidth()
                .semantics { paneTitle = title }
                .outsideTap {},
        elevation = style.elevation("elevation"),
    ) {
        val space = DSTheme.space
        val sides = Modifier.padding(horizontal = space.xl)
        OverlayColumn(
            head = {
                DSLabel(
                    text = title,
                    type = style.text("titleText"),
                    modifier = sides.padding(top = space.xl).fillMaxWidth().semantics { heading() },
                    align = align,
                )
            },
            foot = {
                Box(sides.padding(top = space.sm, bottom = space.xl)) {
                    DialogActions(actions, leadingAction, style.option("actions") == "stack", centered, kind)
                }
            },
        ) {
            DSLabel(body, DSTheme.type.body, sides.padding(top = space.sm).fillMaxWidth(), DSTheme.colors.textMuted, align = align)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DialogActions(
    actions: List<DSOverlayAction>,
    leading: DSOverlayAction?,
    stacked: Boolean,
    centered: Boolean,
    kind: DSDialogKind,
) {
    val gap = DSTheme.space.md
    // With a keyboard, Enter must not delete by accident: a destructive dialog starts on its way out.
    val safe = if (kind == DSDialogKind.destructive) actions.firstOrNull { it.emphasis != DSButtonEmphasis.danger } else null
    val focus = remember { FocusRequester() }
    val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    val inline = LocalInlineOverlay.current != null
    LaunchedEffect(Unit) { if (safe != null && keyboard && !inline) focus.requestFocus() }

    fun Modifier.start(action: DSOverlayAction) = if (action === safe) focusRequester(focus) else this
    if (stacked) {
        Column(Modifier.padding(top = gap), verticalArrangement = Arrangement.spacedBy(gap)) {
            actions.asReversed().forEach { OverlayActionButton(it, Modifier.start(it)) }
            leading?.let { OverlayActionButton(it, usual = DSButtonEmphasis.secondary) }
        }
    } else if (leading != null) {
        SplitActions(leading, actions, Modifier.padding(top = gap)) { Modifier.start(it) }
    } else {
        FlowRow(
            modifier = Modifier.padding(top = gap).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(gap, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(DSTheme.space.sm),
        ) {
            actions.forEach {
                OverlayActionButton(
                    action = it,
                    modifier = Modifier.start(it).then(if (centered) Modifier.weight(1f) else Modifier),
                    size = DSButtonSize.compact,
                    width = if (centered) DSButtonWidth.fill else DSButtonWidth.hug,
                )
            }
        }
    }
}

private const val MAX_WIDTH_TOUCHES = 8
