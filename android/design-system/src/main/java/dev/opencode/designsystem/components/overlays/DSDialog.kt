package dev.opencode.designsystem.components.overlays

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.actions.DSButtonWidth
import dev.opencode.designsystem.components.layout.LocalDSPageMargin
import dev.opencode.designsystem.components.layout.LocalDSToEdge
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.asGround
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.theme.DSTheme

enum class DSDialogKind { alert, confirm, destructive }

/**
 * A question or message the user has to answer. Put the main one of [actions] last; a style that stacks them shows it first. A
 * [leadingAction] stands apart from them, at the start of their row or last in the stack. [content] is anything under the [body], such as
 * a field or a notice.
 *
 * [dismissOutside] says whether a tap outside and Back call [onDismiss]. Without it Back does, and so does a tap outside a `confirm`;
 * the other kinds need an answer. Escape always does.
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
    dismissOutside: Boolean? = null,
    modifier: Modifier = Modifier,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val style = DSTheme.component("dialog")
    val standard = DSTheme.motion.standardSpec<Float>()
    val moves = OverlayMoves(style.move("enter", standard), style.move("leave", standard))
    val closesOutside = dismissOutside ?: (kind == DSDialogKind.confirm)
    OverlayWindow(open, onDismiss, moves = moves, closesOnBack = dismissOutside != false) { motion ->
        CenteredScrim(motion) { if (closesOutside) onDismiss() }
        CenteredCard(
            open = open,
            motion = motion,
            name = title,
            fill = dsFill(style.option("fill"), stroke = style.stroke("stroke")).asGround(),
            radius = style.sizeBetween("radius") ?: style.radius("radius"),
            width = style.sizeBetween("width") ?: DSTheme.size.touch * MAX_WIDTH_TOUCHES,
            modifier = modifier.then(if (dismissOutside == false) Modifier.onEscape(onDismiss) else Modifier),
            // Only for a caller that says how it closes. The others keep what a screen reader had here.
            wayOut = wayOut(actions + listOfNotNull(leadingAction), closesOutside = dismissOutside == true, onDismiss),
        ) {
            Box(if (style.option("firstFocus") == "none") Modifier.takesFirstFocus() else Modifier) {
                DialogParts(title, body, actions, leadingAction, kind, content)
            }
        }
    }
}

/**
 * What a screen reader's own way out does: what the action that cancels does, nothing while that one is disabled, and without such an
 * action what a tap outside does. Null where the dialog has to be answered.
 */
internal fun wayOut(
    actions: List<DSOverlayAction>,
    closesOutside: Boolean,
    onDismiss: () -> Unit,
): (() -> Unit)? {
    val cancels = actions.firstOrNull { it.cancels }
    return when {
        cancels != null -> cancels.onClick.takeIf { cancels.enabled }
        closesOutside -> onDismiss
        else -> null
    }
}

/** Escape closes also what Back does not. */
private fun Modifier.onEscape(onDismiss: () -> Unit): Modifier =
    onKeyEvent {
        val isEscape = it.key == Key.Escape
        if (isEscape && it.type == KeyEventType.KeyUp) onDismiss()
        isEscape
    }

@Composable
private fun DialogParts(
    title: String,
    body: String,
    actions: List<DSOverlayAction>,
    leadingAction: DSOverlayAction?,
    kind: DSDialogKind,
    content: (@Composable ColumnScope.() -> Unit)?,
) {
    val style = DSTheme.component("dialog")
    val space = DSTheme.space
    val centered = style.option("align") == "center"
    val align = if (centered) TextAlign.Center else TextAlign.Start
    val pad = style.sizeBetween("pad") ?: space.xl
    val gap = style.sizeBetween("partGap")
    val sides = Modifier.padding(horizontal = pad)
    val head = @Composable {
        DSLabel(
            text = title,
            type = style.text("titleText"),
            modifier = sides.padding(top = pad).fillMaxWidth().semantics { heading() },
            align = align,
        )
    }
    val words = @Composable {
        Column(sides) {
            if (body.isNotEmpty()) {
                val under = Modifier.padding(top = space.sm).fillMaxWidth()
                DSLabel(body, style.text("bodyText"), under, DSTheme.colors.textMuted, align = align)
            }
            if (content != null) {
                CompositionLocalProvider(LocalDSPageMargin provides pad, LocalDSToEdge provides pad) {
                    Column(Modifier.padding(top = gap ?: space.md).fillMaxWidth(), content = content)
                }
            }
        }
    }
    val foot = @Composable {
        Box(sides.padding(top = gap ?: (space.sm + space.md), bottom = pad)) { DialogActions(actions, leadingAction, centered, kind) }
    }
    if (style.option("tooTall") == "cut") {
        Column {
            head()
            words()
            foot()
        }
    } else {
        OverlayColumn(head = head, foot = foot, body = words)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DialogActions(
    actions: List<DSOverlayAction>,
    leading: DSOverlayAction?,
    centered: Boolean,
    kind: DSDialogKind,
) {
    val style = DSTheme.component("dialog")
    val gap = style.sizeBetween("buttonGap") ?: DSTheme.space.md
    val size = if (style.option("actionSize") == "regular") DSButtonSize.regular else DSButtonSize.compact
    // With a keyboard, Enter must not delete by accident: a destructive dialog starts on its way out.
    val safe = if (kind == DSDialogKind.destructive) actions.firstOrNull { it.emphasis != DSButtonEmphasis.danger } else null
    val focus = remember { FocusRequester() }
    val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    val inline = LocalInlineOverlay.current != null
    val isFirst = style.option("firstFocus") != "none"
    LaunchedEffect(Unit) { if (safe != null && isFirst && keyboard && !inline) focus.requestFocus() }

    fun Modifier.start(action: DSOverlayAction) = if (action === safe) focusRequester(focus) else this
    if (style.option("actions") == "stack") {
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            actions.asReversed().forEach { OverlayActionButton(it, Modifier.start(it)) }
            leading?.let { OverlayActionButton(it, usual = DSButtonEmphasis.secondary) }
        }
    } else if (leading != null) {
        SplitActions(leading, actions) { Modifier.start(it) }
    } else if (style.option("actionsWidth") == "equal") {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(gap)) {
            actions.forEach { OverlayActionButton(it, Modifier.start(it).weight(1f), size) }
        }
    } else {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(gap, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(DSTheme.space.sm),
        ) {
            actions.forEach {
                OverlayActionButton(
                    action = it,
                    modifier = Modifier.start(it).then(if (centered) Modifier.weight(1f) else Modifier),
                    size = size,
                    width = if (centered) DSButtonWidth.fill else DSButtonWidth.hug,
                )
            }
        }
    }
}

private const val MAX_WIDTH_TOUCHES = 8
