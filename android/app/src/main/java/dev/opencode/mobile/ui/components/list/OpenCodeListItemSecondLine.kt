package dev.opencode.mobile.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The shortest a list row's `secondaryTag` is cut to while the line has room for that much. */
private val SecondaryTagMinimumWidth = 32.dp

/** Test tags of [OpenCodeListItem] parts. */
object OpenCodeListItemTags {
    const val SECONDARY_TAG = "listItemSecondaryTag"
}

/**
 * Width sharing of a row's second line when it carries a `secondaryTag`: the status keeps its
 * width, the line text keeps its width up to what the status and the tag's shortest cut leave,
 * and the tag takes the rest, so the tag is cut before anything else.
 */
internal object OpenCodeListItemSecondLineSplit {
    data class Widths(
        val line: Int,
        val tag: Int,
    )

    /** [available] excludes the gaps between the parts; [line] is the most the line text takes. */
    fun widths(
        line: Int,
        status: Int,
        tag: Int,
        tagMinimum: Int,
        available: Int,
    ): Widths {
        val floor = minOf(tagMinimum, tag)
        val lineWidth = minOf(line, (available - status - floor).coerceAtLeast(0))
        val tagWidth = minOf(tag, (available - status - lineWidth).coerceAtLeast(0))
        return Widths(lineWidth, tagWidth)
    }
}

/**
 * A second line of [line] text, an optional [status] and a small [tag], with widths from
 * [OpenCodeListItemSecondLineSplit]. [fillsWidth] takes the whole line and puts the status and
 * tag at its end; otherwise the tag follows the text.
 */
@Composable
internal fun ListItemSecondLine(
    spacing: Dp,
    fillsWidth: Boolean,
    line: @Composable () -> Unit,
    status: (@Composable () -> Unit)?,
    tag: String,
    modifier: Modifier = Modifier,
) {
    Layout(
        contents =
            listOf(
                line,
                status ?: {},
                {
                    OpenCodeTag(
                        title = tag,
                        size = OpenCodeTagSize.Small,
                        modifier = Modifier.testTag(OpenCodeListItemTags.SECONDARY_TAG),
                    )
                },
            ),
        modifier = modifier,
    ) { (lineMeasurables, statusMeasurables, tagMeasurables), constraints ->
        val gap = spacing.roundToPx()
        val bounded = constraints.hasBoundedWidth
        val loose = Constraints(maxWidth = if (bounded) constraints.maxWidth else Constraints.Infinity)
        val statusPlaceable = statusMeasurables.firstOrNull()?.measure(loose)
        val statusWidth = statusPlaceable?.width ?: 0
        val gaps = if (statusPlaceable != null) gap * 2 else gap
        val tagMeasurable = tagMeasurables.first()
        val tagIdeal = tagMeasurable.maxIntrinsicWidth(Constraints.Infinity)
        val tagMinimum = SecondaryTagMinimumWidth.roundToPx()
        val available = if (bounded) (constraints.maxWidth - gaps).coerceAtLeast(0) else Int.MAX_VALUE / 2
        // The line wraps its text, so measuring it against its share gives its own width or the cut.
        val lineShare = OpenCodeListItemSecondLineSplit.widths(Int.MAX_VALUE / 2, statusWidth, tagIdeal, tagMinimum, available).line
        val linePlaceable = lineMeasurables.first().measure(Constraints(maxWidth = lineShare))
        val widths = OpenCodeListItemSecondLineSplit.widths(linePlaceable.width, statusWidth, tagIdeal, tagMinimum, available)
        val tagPlaceable = tagMeasurable.measure(Constraints(maxWidth = widths.tag))
        val used = linePlaceable.width + statusWidth + tagPlaceable.width + gaps
        val width =
            (if (fillsWidth && bounded) constraints.maxWidth else used)
                .coerceIn(constraints.minWidth, if (bounded) constraints.maxWidth else Int.MAX_VALUE)
        val height =
            maxOf(linePlaceable.height, statusPlaceable?.height ?: 0, tagPlaceable.height)
                .coerceAtLeast(constraints.minHeight)
        layout(width, height) {
            fun centered(h: Int) = (height - h) / 2
            linePlaceable.placeRelative(0, centered(linePlaceable.height))
            val tagX =
                if (fillsWidth) {
                    width - tagPlaceable.width
                } else {
                    linePlaceable.width + gap + (if (statusPlaceable != null) statusWidth + gap else 0)
                }
            statusPlaceable?.let {
                val statusX = if (fillsWidth) tagX - gap - statusWidth else linePlaceable.width + gap
                it.placeRelative(statusX, centered(it.height))
            }
            tagPlaceable.placeRelative(tagX, centered(tagPlaceable.height))
        }
    }
}
