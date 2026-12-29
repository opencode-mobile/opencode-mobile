package dev.opencode.designsystem.draw

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// "What is chosen stays in view", in the spec's README.

/** Where the items of a row stand that scrolls sideways, counted from where reading starts, as the scroll is. */
@Stable
internal class RowPlaces(
    private val rtl: Boolean,
) {
    private var row: LayoutCoordinates? = null
    private val spans = mutableStateMapOf<Int, IntRange>()

    operator fun get(index: Int): IntRange? = spans[index]

    /** Goes last on the row, inside its padding. */
    val ofRow: Modifier = Modifier.onPlaced { row = it }

    fun ofItem(index: Int): Modifier =
        Modifier.onPlaced { item ->
            val row = row?.takeIf { it.isAttached } ?: return@onPlaced
            val x = row.localPositionOf(item, Offset.Zero).x.roundToInt()
            val start = if (rtl) row.size.width - x - item.size.width else x
            spans[index] = start..start + item.size.width
        }
}

@Composable
internal fun rememberRowPlaces(): RowPlaces {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    return remember(rtl) { RowPlaces(rtl) }
}

/** What of a row shows, and the chosen items that have a place in it. */
private data class RowView(
    val at: Int,
    val layout: Layout,
) {
    data class Layout(
        val room: Int,
        val chosen: Map<Int, IntRange>,
    )

    fun way(index: Int): Int? = layout.chosen[index]?.let { scrollToShow(it, at, layout.room) }

    /** To the pixel that rounding may take. */
    fun shows(index: Int): Boolean = layout.chosen[index]?.let { scrollToShow(it.first + 1..it.last - 1, at, layout.room) == null } ?: false

    fun firstShown(): Int = layout.chosen.keys.firstOrNull(::shows) ?: NONE
}

/**
 * Keeps a [chosen] item in view that was so when the row, whose room before its first and after its last item together is [ends], or its
 * items change their width. One that a person has scrolled away from stays away. With [comesIn] one that is newly chosen scrolls into view.
 */
@Composable
internal fun KeepChosenInView(
    scroll: ScrollState,
    places: RowPlaces,
    chosen: Set<Int>,
    ends: () -> Int,
    comesIn: AnimationSpec<Float>? = null,
) {
    // Both outlast a turn of the phone that makes the screen anew.
    var known by rememberSaveable { mutableStateOf<String?>(null) }
    var held by rememberSaveable { mutableIntStateOf(NONE) }
    val room by rememberUpdatedState(ends)
    val motion by rememberUpdatedState(comesIn)
    LaunchedEffect(scroll, places, chosen) {
        fun now(): RowView? {
            if (scroll.viewportSize == 0 || chosen.any { places[it] == null }) return null
            // The room at both ends counts, so that the first and the last item scroll to the very ends and none rests outside the text edge.
            val spans = chosen.sorted().associateWith { places[it]!!.let { span -> span.first..span.last + room() } }
            return RowView(scroll.value, RowView.Layout(scroll.viewportSize, spans))
        }
        val views = snapshotFlow(::now).filterNotNull()
        var last: RowView.Layout? = null
        val name = chosen.sorted().joinToString()
        if (known != name) {
            val view = views.first()
            last = view.layout
            val spec = motion
            held = if (spec == null) view.firstShown() else chosen.minOrNull() ?: NONE
            known = name
            if (spec != null) view.way(held)?.let { to -> moved { scroll.animateScrollTo(to, spec) } }
        }
        // Where this put the row itself, which is nobody's wish to be away.
        var put: Int? = null
        views.collect { view ->
            if (view.layout != last) {
                last = view.layout
                view.way(held)?.let { to ->
                    moved { scroll.scrollTo(to) }
                    put = scroll.value
                }
                if (held == NONE) held = view.firstShown()
            } else if (view.at != put) {
                put = null
                held = view.firstShown()
            }
        }
    }
}

/** A finger on the row takes it over, which ends the [scroll] but not what waits for it. */
private suspend fun CoroutineScope.moved(scroll: suspend () -> Unit) = launch { scroll() }.join()

/** Where a row scrolled to [at], of which [view] shows, has to go to show [span], or null when it does. The start of one wider than that. */
internal fun scrollToShow(
    span: IntRange,
    at: Int,
    view: Int,
): Int? =
    when {
        span.last - span.first > view -> span.first.takeIf { it != at }
        span.first < at -> span.first
        span.last > at + view -> span.last - view
        else -> null
    }

private const val NONE = -1
