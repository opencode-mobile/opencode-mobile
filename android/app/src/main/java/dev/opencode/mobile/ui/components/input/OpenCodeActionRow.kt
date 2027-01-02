package dev.opencode.mobile.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.components.actions.DSActionRow

/**
 * The answers to one question, drawn by the Design System library: the first at the start, the others at the end. The buttons give up
 * room at their sides before the line breaks; then the last has a line of its own. Each is an [OpenCodeButton] or an
 * [OpenCodeSplitButton], or one of them in the host of its menu.
 */
@Composable
fun OpenCodeActionRow(
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit,
) = DSActionRow(modifier, actions)
