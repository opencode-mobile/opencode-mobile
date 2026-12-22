package dev.opencode.mobile.ui.components

import androidx.compose.ui.graphics.vector.ImageVector
import dev.opencode.mobile.theme.LetterAccent

sealed class StartDecorator {
    data object None : StartDecorator()

    /**
     * Round 32 dp server or project badge. [editable] adds the pencil mark on its bottom-end
     * corner, for a badge that opens the icon editor; [editRing] names the surface the badge
     * sits on, which the mark's ring matches. With [onEdit] the badge is its own 48 dp tap target
     * (labelled [editLabel]) apart from the row, without changing the row's layout.
     */
    data class Letter(
        val glyph: BadgeGlyph,
        val accent: LetterAccent,
        val statusDot: OpenCodeListItemStatusTone? = null,
        /** Small worktree mark on the bottom-end corner. With a status dot the two merge into one status-colored badge. */
        val worktree: Boolean = false,
        val editable: Boolean = false,
        val onEdit: (() -> Unit)? = null,
        val editLabel: String? = null,
        val editRing: BadgeEditRing = BadgeEditRing.Background,
    ) : StartDecorator() {
        constructor(
            character: Char,
            accent: LetterAccent,
            statusDot: OpenCodeListItemStatusTone? = null,
            worktree: Boolean = false,
        ) : this(BadgeGlyph.letter(character), accent, statusDot, worktree)
    }

    /**
     * Small round project letter badge, for [OpenCodeListItemVariant.Compact]. A [statusDot]
     * sits on its top-end edge; [pulsing] fades it while work runs.
     */
    data class Tile(
        val glyph: BadgeGlyph,
        val accent: LetterAccent,
        val statusDot: OpenCodeListItemStatusTone? = null,
        val pulsing: Boolean = false,
    ) : StartDecorator() {
        constructor(
            character: Char,
            accent: LetterAccent,
            statusDot: OpenCodeListItemStatusTone? = null,
            pulsing: Boolean = false,
        ) : this(BadgeGlyph.letter(character), accent, statusDot, pulsing)
    }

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
