package dev.opencode.mobile.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The shortest the line text is cut to before a list row's `secondaryTag` is dropped instead. */
private val SecondLineMinimumWidth = 48.dp

/** Test tags of [OpenCodeListItem] parts. */
object OpenCodeListItemTags {
    const val SECONDARY_TAG = "listItemSecondaryTag"
}

/**
 * Width sharing of a row's second line when it carries a `secondaryTag`: the status keeps its
 * width, the tag keeps its whole width, and the line text is cut first. When the line text would
 * be cut below [lineMinimum] (or its own width, if shorter), the tag is dropped instead of cut.
 */
internal object OpenCodeListItemSecondLineSplit {
    /** A [tag] of 0 means the tag is dropped and the line text takes its room. */
    data class Widths(
        val line: Int,
        val tag: Int,
    ) {
        val showsTag: Boolean get() = tag > 0
    }

    /**
     * [available] excludes the gaps between the parts except the tag's [tagGap]; [line] is the
     * most the line text takes.
     */
    fun widths(
        line: Int,
        status: Int,
        tag: Int,
        tagGap: Int,
        lineMinimum: Int,
        available: Int,
    ): Widths {
        val room = (available - status).coerceAtLeast(0)
        val lineBeside = room - tagGap - tag
        return if (tag > 0 && lineBeside >= minOf(lineMinimum, line)) {
            Widths(minOf(line, lineBeside), tag)
        } else {
            Widths(minOf(line, room), 0)
        }
    }
}

/**
 * A second line of [line] text, an optional [status] and a small [tag], with widths from
 * [OpenCodeListItemSecondLineSplit]. [fillsWidth] takes the whole line and puts the status and
 * tag at its end; otherwise the tag follows the text. A dropped tag is still placed, invisible,
 * so accessibility services keep reading it.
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
        val statusGap = if (statusPlaceable != null) gap else 0
        val tagPlaceable = tagMeasurables.first().measure(Constraints())
        val lineMinimum = SecondLineMinimumWidth.roundToPx()
        val available = if (bounded) (constraints.maxWidth - statusGap).coerceAtLeast(0) else Int.MAX_VALUE / 2

        fun split(line: Int) =
            OpenCodeListItemSecondLineSplit.widths(line, statusWidth, tagPlaceable.width, gap, lineMinimum, available)
        // The line wraps its text, so measuring it against its share gives its own width or the cut.
        // A line narrower than the minimum keeps the tag in the second split, never needing more room.
        val linePlaceable = lineMeasurables.first().measure(Constraints(maxWidth = split(Int.MAX_VALUE / 2).line))
        val widths = split(linePlaceable.width)
        val tagSpan = if (widths.showsTag) gap + tagPlaceable.width else 0
        val used = linePlaceable.width + statusGap + statusWidth + tagSpan
        val width =
            (if (fillsWidth && bounded) constraints.maxWidth else used)
                .coerceIn(constraints.minWidth, if (bounded) constraints.maxWidth else Int.MAX_VALUE)
        val height =
            maxOf(linePlaceable.height, statusPlaceable?.height ?: 0, if (widths.showsTag) tagPlaceable.height else 0)
                .coerceAtLeast(constraints.minHeight)
        layout(width, height) {
            fun centered(h: Int) = (height - h) / 2
            linePlaceable.placeRelative(0, centered(linePlaceable.height))
            val statusX = if (fillsWidth) width - tagSpan - statusWidth else linePlaceable.width + statusGap
            statusPlaceable?.placeRelative(statusX, centered(statusPlaceable.height))
            if (widths.showsTag) {
                tagPlaceable.placeRelative(statusX + statusWidth + gap, centered(tagPlaceable.height))
            } else {
                tagPlaceable.placeRelativeWithLayer(0, centered(tagPlaceable.height)) { alpha = 0f }
            }
        }
    }
}
