package dev.opencode.mobile.ui.components.layout

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.unit.LayoutDirection

/**
 * A physical horizontal distance (positive is right) measured along the layout instead
 * (positive is toward the end edge).
 *
 * Compose reports touch positions in physical coordinates even in a right-to-left layout,
 * while `offset {}`, alignment and placement mirror. A drag that moves mirrored content
 * goes through this so the content follows the finger in both directions.
 */
fun LayoutDirection.alongLayout(dx: Float): Float = if (this == LayoutDirection.Rtl) -dx else dx

/**
 * Left and Right arrow keys as the layout reads them: in a right-to-left layout Left moves
 * toward the end and Right toward the start, so the keys swap. Other keys pass through.
 */
fun LayoutDirection.arrowAlongLayout(key: Key): Key =
    when {
        this != LayoutDirection.Rtl -> key
        key == Key.DirectionLeft -> Key.DirectionRight
        key == Key.DirectionRight -> Key.DirectionLeft
        else -> key
    }
