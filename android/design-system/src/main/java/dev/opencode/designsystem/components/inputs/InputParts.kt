package dev.opencode.designsystem.components.inputs

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import dev.opencode.designsystem.draw.DSForcedState
import dev.opencode.designsystem.draw.DSInteractionState
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSOverTint
import dev.opencode.designsystem.draw.DSPress
import dev.opencode.designsystem.draw.LocalDSPressHook
import dev.opencode.designsystem.draw.around
import dev.opencode.designsystem.draw.dsDisabled
import dev.opencode.designsystem.draw.dsInsetFocusRing
import dev.opencode.designsystem.draw.dsPointer
import dev.opencode.designsystem.draw.dsPressMotion
import dev.opencode.designsystem.draw.dsRingOverTouch
import dev.opencode.designsystem.draw.focusShape
import dev.opencode.designsystem.draw.indication
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.draw.ringLiesOverTouch
import dev.opencode.designsystem.spec.DSElevation
import dev.opencode.designsystem.theme.DSTheme

/** What a Form Field tells the input inside it. */
@Immutable
internal class FormFieldInfo(
    /** Null in a Field Group, whose fields have names of their own. */
    val label: String?,
    val error: String?,
    val enabled: Boolean,
)

internal val LocalFormField = staticCompositionLocalOf<FormFieldInfo?> { null }

/** True inside a List Item, whose row is the touch target, so a choice in it takes only its own size. */
internal val LocalChoiceInRow = staticCompositionLocalOf { false }

/** The press state of an input. A disabled Form Field stops its input too, but has already dimmed it. */
@Composable
internal fun rememberInputPress(
    enabled: Boolean,
    move: FiniteAnimationSpec<Float>? = null,
): DSPress {
    val formOff = LocalFormField.current?.enabled == false
    return rememberDSPress(enabled = enabled || formOff, busy = formOff, move = move)
}

internal val DSPress.takesInput: Boolean get() = enabled && !busy

/** The screen reader name: the input's own, or its Form Field's label. */
@Composable
internal fun Modifier.inputLabel(accessibilityLabel: String?): Modifier {
    val label = accessibilityLabel ?: LocalFormField.current?.label ?: return this
    return semantics { contentDescription = label }
}

/**
 * `dsPressable` for a part inside another control: its focus ring lies inside it, clear of its neighbours.
 */
@Composable
internal fun Modifier.innerPressable(
    press: DSPress,
    onClick: () -> Unit,
    shape: Shape,
    /** What a press draws over it where the style asks for that, null for nothing. */
    over: DSOverTint?,
    elevation: DSElevation = DSTheme.elevation.none,
    role: Role? = Role.Button,
): Modifier {
    val hook = LocalDSPressHook.current
    val ringOver = ringLiesOverTouch()
    return focusShape(isControl = press.takesInput)
        .dsPointer(press.takesInput)
        .then(hook.around(shape, press.takesInput))
        .then(if (ringOver) Modifier.dsRingOverTouch(press.focused, shape) else Modifier)
        .clickable(
            interactionSource = press.interactions,
            indication = press.indication(over),
            enabled = press.takesInput,
            role = role,
            onClick = onClick,
        ).dsPressMotion(press, elevation)
        .dsDisabled(!press.enabled)
        .then(if (ringOver) Modifier else Modifier.dsInsetFocusRing(press.focused, shape))
}

/** Lets a [DSForcedState] around a group reach only one of its items. */
@Composable
internal fun ForcedStateFor(
    holds: Boolean,
    content: @Composable () -> Unit,
) {
    if (holds) content() else DSForcedState(DSInteractionState.enabled, content)
}

/** A checkbox or radio button's row: the drawn [mark], then the label. Input goes in [modifier]. */
@Composable
internal fun ChoiceRow(
    label: String?,
    press: DSPress,
    modifier: Modifier = Modifier,
    mark: @Composable RowScope.() -> Unit,
) {
    val touch = if (LocalChoiceInRow.current) DSTheme.space.none else DSTheme.size.touch
    Row(
        modifier = modifier.dsDisabled(!press.enabled).defaultMinSize(minWidth = touch, minHeight = touch),
        horizontalArrangement = Arrangement.spacedBy(DSTheme.space.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        mark()
        label?.let { DSLabel(it, DSTheme.type.body, Modifier.weight(1f, fill = false), DSTheme.colors.text) }
    }
}
