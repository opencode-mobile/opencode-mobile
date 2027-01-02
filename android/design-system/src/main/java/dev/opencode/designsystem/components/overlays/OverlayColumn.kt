package dev.opencode.designsystem.components.overlays

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import dev.opencode.designsystem.draw.LocalDSScrollRoom
import dev.opencode.designsystem.draw.rememberScrollStop
import dev.opencode.designsystem.draw.verticalScroll
import dev.opencode.designsystem.theme.DSTheme

/**
 * What an overlay holds: a [head] and a [foot] that stay, and a [body] that scrolls between them when there is no room for all of
 * it. Where they would leave the body next to nothing, as in a low window with large text, all three scroll as one. The column is as
 * high as its parts, or as its place when it [fills] it. The parts bring their own padding, so nothing is cut at the edges.
 */
@Composable
internal fun OverlayColumn(
    modifier: Modifier = Modifier,
    fills: Boolean = false,
    scroll: ScrollState = rememberScrollState(),
    // What the body scrolls in: its own part, or the whole place where all scrolls as one.
    view: MutableIntState = remember { mutableIntStateOf(0) },
    head: @Composable () -> Unit = {},
    foot: @Composable () -> Unit = {},
    body: @Composable () -> Unit,
) {
    val part = rememberScrollStop(scroll)
    val whole = rememberScrollStop()
    // Written just before the column that reads it is measured. Inside a scroll there is no telling how high the place is.
    val place = remember { mutableIntStateOf(0) }
    val viewed = remember(view) { { view.intValue } }
    val least = DSTheme.size.touch * LEAST_TOUCHES
    Layout(
        contents =
            listOf(head, {
                Box(Modifier.fillMaxWidth().verticalScroll(part)) {
                    CompositionLocalProvider(
                        LocalDSScrollRoom provides viewed,
                        content = body,
                    )
                }
            }, foot),
        modifier =
            modifier
                .layout { measurable, constraints ->
                    place.intValue = constraints.maxHeight
                    val column = measurable.measure(constraints)
                    layout(column.width, column.height) { column.place(0, 0) }
                }.verticalScroll(whole),
    ) { (heads, bodies, feet), constraints ->
        val loose = constraints.copy(minHeight = 0)
        val tops = heads.map { it.measure(loose) }
        val ends = feet.map { it.measure(loose) }
        val top = tops.sumOf { it.height }
        val room = bodyRoom(place.intValue, top + ends.sumOf { it.height }, least.roundToPx())
        view.intValue = if (room.most == UNBOUNDED) place.intValue else room.left
        val main = bodies.first().measure(loose.copy(minHeight = if (fills) room.left else 0, maxHeight = room.most))
        layout(constraints.maxWidth, top + main.height + ends.sumOf { it.height }) {
            var y = 0
            // The order of placing is the order of focus.
            (tops + main + ends).forEach {
                it.placeRelative(0, y)
                y += it.height
            }
        }
    }
}

/** The height that is [left] for a body, and the [most] it may take, which is more when it does not scroll by itself. */
internal data class BodyRoom(
    val left: Int,
    val most: Int,
)

/** The room for a body in a place this high, where the parts that stay take [fixed]. With less than [least] all of it scrolls. */
internal fun bodyRoom(
    place: Int,
    fixed: Int,
    least: Int,
): BodyRoom {
    val left = (place - fixed).coerceAtLeast(0)
    return BodyRoom(left, if (left < least) UNBOUNDED else left)
}

private const val LEAST_TOUCHES = 2

/** Higher than any content. A scroll cannot be measured without an end. */
private const val UNBOUNDED = 32_000
