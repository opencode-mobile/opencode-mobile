package dev.opencode.designsystem.components.data

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import dev.opencode.designsystem.components.navigation.countPlace
import dev.opencode.designsystem.spec.DSTypeRole
import dev.opencode.designsystem.theme.DSTheme
import kotlin.math.roundToInt

/** Which corner of an Avatar, a Media Tile or an Icon Button its badge is on. It is always at the end side. */
enum class DSBadgePlace { top, bottom }

/** How tall a count or a Tag may grow with the text on the corner of a part. Null for one that stands by itself. */
internal val LocalDSCornerRoom = staticCompositionLocalOf<Dp?> { null }

/**
 * Puts the middle of the [badge] on a point of this box: [inset] of the box's width from its end, and as far from the top or the
 * bottom. The badge takes no room, and reaches past the box's end by [mostPast] at most, moving in where it would go further.
 */
@Composable
internal fun BoxScope.CornerBadge(
    place: DSBadgePlace,
    side: Dp,
    inset: Float,
    mostPast: Dp = Dp.Infinity,
    badge: @Composable () -> Unit,
) = Box(
    Modifier.matchParentSize().layout { measurable, constraints ->
        // Asked how wide it would like to be: it takes no room of its own.
        if (!constraints.hasBoundedWidth || !constraints.hasBoundedHeight) return@layout layout(0, 0) {}
        val mark = measurable.measure(Constraints())
        val width = constraints.maxWidth
        val near = (width * inset).roundToInt()
        val far = (width * (1 - inset)).roundToInt()
        val most = if (mostPast == Dp.Infinity) Int.MAX_VALUE else width + mostPast.roundToPx() - mark.width
        layout(width, constraints.maxHeight) {
            val y = if (place == DSBadgePlace.top) near else constraints.maxHeight - near
            mark.placeRelative(minOf(far - mark.width / 2, most), y - mark.height / 2)
        }
    },
) { CompositionLocalProvider(LocalDSCornerRoom provides side / 2, content = badge) }

/** Puts the [badge] wholly inside this box, `xs` from both edges of its corner. */
@Composable
internal fun BoxScope.InsideBadge(
    place: DSBadgePlace,
    height: Dp,
    badge: @Composable () -> Unit,
) = Box(
    Modifier
        .align(if (place == DSBadgePlace.top) Alignment.TopEnd else Alignment.BottomEnd)
        .padding(DSTheme.space.xs),
) { CompositionLocalProvider(LocalDSCornerRoom provides height / 2, content = badge) }

/** How far a point of a rounded corner at 45 degrees is from both sides of its box, as a share of the box's [side]. */
internal fun cornerInset(
    side: Dp,
    radius: Dp,
): Float = CORNER * (minOf(radius, side / 2) / side)

/**
 * [content] with words of the role [type] and [around] them in all. On the corner of a part they grow with the text only while the whole
 * is no taller than the room there, and are never smaller than at the usual text size.
 */
@Composable
internal fun CornerText(
    type: DSTypeRole,
    around: Dp,
    content: @Composable () -> Unit,
) {
    val room = LocalDSCornerRoom.current
    val density = LocalDensity.current
    if (room == null || density.fontScale <= 1f) {
        content()
        return
    }
    val place = countPlace(density.fontScale, room) { with(Density(density.density, it)) { type.text.lineHeight.toDp() } + around }
    if (place.scale == density.fontScale) {
        content()
    } else {
        CompositionLocalProvider(LocalDensity provides Density(density.density, place.scale), content = content)
    }
}

/** One minus the cosine of 45 degrees: how far the edge of a quarter circle is from its corner, as a share of the radius. */
private const val CORNER = 0.2929f
