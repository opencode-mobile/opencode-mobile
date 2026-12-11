package dev.opencode.mobile.ui.components

import androidx.compose.ui.graphics.vector.ImageVector
import dev.opencode.mobile.theme.LetterAccent

sealed class StartDecorator {
    data object None : StartDecorator()

    data class Letter(
        val character: Char,
        val accent: LetterAccent,
        val statusDot: OpenCodeListItemStatusTone? = null,
        /** Small worktree mark on the bottom-end corner. With a status dot the two merge into one status-colored badge. */
        val worktree: Boolean = false,
    ) : StartDecorator()

    /**
     * Small round project letter badge, for [OpenCodeListItemVariant.Compact]. A [statusDot]
     * sits on its top-end edge; [pulsing] fades it while work runs.
     */
    data class Tile(
        val character: Char,
        val accent: LetterAccent,
        val statusDot: OpenCodeListItemStatusTone? = null,
        val pulsing: Boolean = false,
    ) : StartDecorator()

    data class Icon(
        val imageVector: ImageVector,
        val contentDescription: String?,
    ) : StartDecorator()

    /**
     * An icon in a soft circle. [tone] colours the icon and its circle, such as a success check;
     * null keeps the neutral text colour.
     */
    data class IconCircle(
        val imageVector: ImageVector,
        val contentDescription: String?,
        val tone: OpenCodeListItemStatusTone? = null,
    ) : StartDecorator()
}

internal fun normalizedBadgeLetter(character: Char): String {
    val upper = character.uppercaseChar()
    return if (upper.isLetterOrDigit()) upper.toString() else "?"
}
