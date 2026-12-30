package dev.opencode.designsystem.draw

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout

/**
 * How high, in pixels, the nearest container that scrolls up and down round the content may be, such as the part of an overlay between
 * its head and its foot. It does not depend on the content. 0 while it is not known, and null where only the page scrolls.
 */
internal val LocalDSScrollRoom = staticCompositionLocalOf<(() -> Int)?> { null }

/** Tells [write] how high this may be at most, before the scroll that comes after it. */
internal fun Modifier.notesRoom(write: (Int) -> Unit): Modifier =
    layout { measurable, constraints ->
        if (constraints.hasBoundedHeight) write(constraints.maxHeight)
        val content = measurable.measure(constraints)
        layout(content.width, content.height) { content.place(0, 0) }
    }
