package dev.opencode.designsystem.playground

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics

/** The states that last only as long as a movement. */
private val movements = setOf("dragging", "lifted", "pulling", "armed", "committed", "entering", "leaving")

/** Draws [content], in a [state] that lasts only as long as a movement, as a picture: nothing in it takes the focus or a tap. */
@Composable
internal fun Picture(
    state: String,
    content: @Composable () -> Unit,
) {
    if (state !in movements) {
        content()
        return
    }
    Box(Modifier.clearAndSetSemantics {}) {
        Box(Modifier.focusProperties { onEnter = { cancelFocusChange() } }.focusGroup(), propagateMinConstraints = true) { content() }
        // Takes the taps, and leaves the page its scroll.
        Spacer(Modifier.matchParentSize().pointerInput(Unit) {})
    }
}
