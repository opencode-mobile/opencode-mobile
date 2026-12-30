package dev.opencode.designsystem.components.primitives

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.draw.DSForcedState
import dev.opencode.designsystem.draw.DSInteractionState
import dev.opencode.designsystem.theme.DSTheme

/**
 * Shows the focus ring on the component inside, with room around it, as if the keyboard were on it. Every pressable
 * component draws the ring by itself when it has keyboard focus, so app code does not need this.
 */
@Composable
fun DSFocusRing(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier.padding(DSTheme.state.focusWidth + DSTheme.state.focusOffset)) {
        DSForcedState(DSInteractionState.focused, content)
    }
}
