package dev.opencode.designsystem.components.overlays

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import dev.opencode.designsystem.components.actions.BarLabels
import dev.opencode.designsystem.components.actions.LocalDSOnBar
import dev.opencode.designsystem.components.navigation.BarActionButton
import dev.opencode.designsystem.components.navigation.BarActions
import dev.opencode.designsystem.components.navigation.BesideCircles
import dev.opencode.designsystem.components.navigation.DSBarAction
import dev.opencode.designsystem.components.navigation.DSBarItem
import dev.opencode.designsystem.components.navigation.barButtonLook
import dev.opencode.designsystem.components.navigation.buttonHang
import dev.opencode.designsystem.components.navigation.widths
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.cased
import dev.opencode.designsystem.spec.DSTypeRole
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.WithSettings
import dev.opencode.designsystem.theme.dsShape

/** The grabber and the title of a sheet, with a button before it and up to three after it. */
@Composable
internal fun SheetHead(
    style: DSComponentStyle,
    title: String,
    headStart: DSBarAction?,
    headEnd: List<DSBarItem>,
    held: Boolean,
    modifier: Modifier,
) {
    val space = DSTheme.space
    val colors = DSTheme.colors
    val padX = style.space("padX")
    val grabber = style.option("grabber") == "bar"
    val hasButtons = headStart != null || headEnd.isNotEmpty()
    Column(
        modifier = modifier.fillMaxWidth().padding(top = if (grabber) space.sm else space.lg, bottom = space.md),
        verticalArrangement = Arrangement.spacedBy(if (hasButtons) space.sm else space.md),
    ) {
        if (grabber) {
            DSContainer(
                fill = DSFill(if (held) colors.textMuted else colors.borderStrong, colors.text),
                shape = dsShape(DSTheme.shape.full),
                modifier = Modifier.align(Alignment.CenterHorizontally).size(DSTheme.size.controlSm, space.xs),
            ) {}
        }
        val type = style.text("titleText")
        if (hasButtons) {
            HeadRow(title, type, headStart, headEnd, padX)
        } else if (title.isNotEmpty()) {
            DSLabel(title, type, Modifier.padding(horizontal = padX).semantics { heading() })
        }
    }
}

/** The title between buttons drawn as those of a Top Bar, or on a line under them when it would break inside a word there. */
@Composable
private fun HeadRow(
    title: String,
    type: DSTypeRole,
    headStart: DSBarAction?,
    headEnd: List<DSBarItem>,
    padX: Dp,
) = WithSettings("topBar", mapOf("actionMaterial" to "solid")) {
    val look = DSTheme.component("topBar").barButtonLook()
    val labels = remember { BarLabels() }
    val gap = DSTheme.space.sm
    val lineGap = DSTheme.space.sm
    val touch = DSTheme.size.touch
    val widthOf = widths(type)
    val parts = type.cased(title).split(SPACES)
    // A drag that starts on a button stays with the button.
    val holds = Modifier.draggable(rememberDraggableState {}, Orientation.Vertical)
    CompositionLocalProvider(LocalDSOnBar provides true) {
        Layout(
            contents =
                listOf(
                    { if (title.isNotEmpty()) DSLabel(title, type, Modifier.semantics { heading() }.semantics { traversalIndex = -1f }) },
                    {
                        headStart?.let {
                            Box(
                                holds.padding(start = buttonHang(look, it, padX)),
                            ) { BesideCircles(look, labels) { BarActionButton(it, look) } }
                        }
                    },
                    {
                        if (headEnd.isNotEmpty()) {
                            BesideCircles(look, labels) {
                                BarActions(headEnd, look, holds.padding(end = buttonHang(look, headEnd.last(), padX)))
                            }
                        }
                    },
                ),
            modifier = Modifier.semantics { isTraversalGroup = true },
        ) { (titles, starts, ends), constraints ->
            val width = constraints.maxWidth
            val loose = Constraints(maxWidth = width)
            val first = starts.firstOrNull()?.measure(loose)
            val last = ends.firstOrNull()?.measure(loose.copy(maxWidth = width - (first?.width ?: 0)))
            val places =
                headPlaces(
                    width = width,
                    start = first?.width ?: 0,
                    end = last?.width ?: 0,
                    // A line may not end at a hyphen, so only spaces part the words.
                    word = parts.maxOf { widthOf(it) },
                    edge = padX.roundToPx(),
                    gap = gap.roundToPx(),
                )
            val words = titles.firstOrNull()?.measure(Constraints(maxWidth = places.width))
            val buttons = maxOf(first?.height ?: 0, last?.height ?: 0)
            val row = maxOf(touch.roundToPx(), buttons, if (places.isUnder) 0 else words?.height ?: 0)
            layout(width, if (places.isUnder) row + lineGap.roundToPx() + (words?.height ?: 0) else row) {
                // The order of placing is the order of focus.
                words?.placeRelative(places.left, if (places.isUnder) row + lineGap.roundToPx() else (row - words.height) / 2)
                first?.placeRelative(0, (row - first.height) / 2)
                last?.placeRelative(width - last.width, (row - last.height) / 2)
            }
        }
    }
}

private val SPACES = Regex("\\s+")

/** Where the title of a head starts and how wide it may be, beside the buttons or [isUnder] them. */
internal data class HeadPlaces(
    val left: Int,
    val width: Int,
    val isUnder: Boolean,
)

/** The [start] and [end] widths have the room to the [edge] in them. [word] is the widest word of the title. */
internal fun headPlaces(
    width: Int,
    start: Int,
    end: Int,
    word: Int,
    edge: Int,
    gap: Int,
): HeadPlaces {
    val left = if (start > 0) start + gap else edge
    val right = if (end > 0) end + gap else edge
    val room = width - left - right
    if (word <= room) return HeadPlaces(left, room, isUnder = false)
    return HeadPlaces(edge, (width - 2 * edge).coerceAtLeast(0), isUnder = true)
}
