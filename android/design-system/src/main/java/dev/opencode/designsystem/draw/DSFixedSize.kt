package dev.opencode.designsystem.draw

import androidx.compose.ui.unit.dp

/** Sizes that are the library's own and the same in every style, since no step of a style's scale is near them. They do not grow with the text. */
internal object DSFixedSize {
    /** The glyph of a `mini` control and of a Badge. */
    val glyph = 12.dp
    val mini = 16.dp

    /** A dot of its own colour before a label. */
    val dot = 10.dp
    val xl = 64.dp
    val wide = 80.dp
    val xxl = 88.dp
}
