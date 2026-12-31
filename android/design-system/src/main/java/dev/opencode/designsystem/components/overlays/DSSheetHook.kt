package dev.opencode.designsystem.components.overlays

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** How far a Bottom Sheet with a [DSSheetHook] can be pulled up. */
enum class DSSheetGrows {
    /** It has one height. */
    none,

    /** From half of the window to all of it. */
    full,
}

/** The ground of a Bottom Sheet with a [DSSheetHook]. */
enum class DSSheetFill { raised, quiet }

/** What a screen reader calls the two ways to change the height of a sheet, on its title. */
@Immutable
class DSSheetLabels(
    val expand: String,
    val collapse: String,
)

/**
 * For an app that moves to the library and has sheets of its own: an aid for the move, as [DSMenuHook] is. Its names are those the
 * catalogue is to have, and it ends when the catalogue has them. It counts only in the window of the page, see [DSOverlaysInWindow].
 *
 * With it a sheet has stops, and is pulled by its head and by its content: up it grows before the content scrolls, down it shrinks once
 * the content is at its top. A flick goes to the next stop, or closes at the lowest. Let go under 0.6 of the lowest it closes, and
 * otherwise goes to the nearer one.
 * - detent `half` rests at half of the window, and [grows] from there;
 * - detent `content` that grows `full` is as high as its content up to [compactMost], and is one of `half` from then on;
 * - detent `content` that grows `none` is as high as its content up to all of the window;
 * - detent `full` has that one height.
 */
@Immutable
class DSSheetHook(
    val grows: DSSheetGrows = DSSheetGrows.full,
    val labels: DSSheetLabels? = null,
    /** Stays in view under the head. */
    val top: (@Composable ColumnScope.() -> Unit)? = null,
    /** Drawn in place of the title, which still names the sheet. */
    val titleContent: (@Composable () -> Unit)? = null,
    /** Drawn in place of `headStart`. */
    val headStart: (@Composable () -> Unit)? = null,
    /** Whether several buttons at the end of the head are one Button Group. A `DSBarPart` stays as it is. */
    val headGroupJoined: Boolean = true,
    val fill: DSSheetFill = DSSheetFill.quiet,
    /** Whether the lower corners go round with those of the screen. Otherwise they are the upper ones. */
    val footRadiusOfDisplay: Boolean = true,
    /** From this width on the sheet is a card, at most [cardWidth] wide with its `inset`. Null for never. */
    val wideFrom: Dp? = 600.dp,
    val cardWidth: Dp = 560.dp,
    val compactMost: Dp = 420.dp,
    /** How much higher a half sheet is than half of the window without its `inset`. */
    val halfPlus: Dp = 16.dp,
    val headTop: Dp = 12.dp,
    val headBottom: Dp = 8.dp,
    val headGap: Dp = 12.dp,
    /** At the sides of the content, or `padX`. */
    val bodySides: Dp? = 0.dp,
    /** Under content that scrolls and has nothing below it. */
    val bodyBottom: Dp = 20.dp,
    val footTop: Dp = 8.dp,
    /** Under everything in the sheet. */
    val under: Dp = 20.dp,
    /** Null takes the style's `moves`, or `slow`. */
    val enter: FiniteAnimationSpec<Float>? = null,
    val leave: FiniteAnimationSpec<Float>? = null,
    /** To another height: let go, or by new content. In pixels. */
    val settle: FiniteAnimationSpec<Float> = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
    /** On the panel, inside its `inset`. */
    val modifier: Modifier = Modifier,
)
