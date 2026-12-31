package dev.opencode.designsystem.components.overlays

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationSource
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Density
import kotlin.math.roundToInt

/** What a Bottom Sheet in the window of the page does with the keyboard on the screen. See [DSOverlaysInWindow]. */
enum class DSSheetKeyboard {
    /** It stays. The sheet is as high as without it and stands over it, or as high as there is room. */
    keep,

    /** It stays, and while it is there the sheet takes all the room over it. */
    expand,

    /** The sheet takes the focus and puts the keyboard away, when it opens or comes to this. It makes no room for one. */
    dismiss,
}

/** How far a Bottom Sheet is scrolled, for its caller. Each time the sheet has gone it starts afresh. */
@Stable
class DSSheetState internal constructor() {
    var scroll by mutableStateOf(ScrollState(0))
        private set
    internal val room = mutableIntStateOf(0)

    /** Whether all of it shows at the height it has by its content, and nothing scrolls. Only with a [DSSheetHook]. */
    var fits by mutableStateOf(true)
        internal set

    /** How high the part is that scrolls, in pixels: 0 while there is no sheet. */
    val viewport: Int get() = room.intValue

    internal fun startAfresh() {
        scroll = ScrollState(0)
        room.intValue = 0
        fits = true
    }
}

@Composable
fun rememberDSSheetState(): DSSheetState = remember { DSSheetState() }

/**
 * The [value] as it was when [open] was last true, so that a sheet keeps its words and buttons on its way out. What its content reads can
 * still change: Compose puts the new values into the same content.
 */
@Composable
internal fun <T> whileOpen(
    open: Boolean,
    value: T,
): T = remember { LastShown<T>() }.of(open, value)

internal class LastShown<T> {
    private var last: List<T> = emptyList()

    fun of(
        open: Boolean,
        value: T,
    ): T {
        if (open || last.isEmpty()) last = listOf(value)
        return last.first()
    }
}

/** From the [least] to the [most] height a panel may have, and how far it stands above its place. */
internal data class SheetRoom(
    val least: Int,
    val most: Int,
    val lift: Int = 0,
)

/** The keyboard, in pixels: how far it reaches [over] the foot of the place now, and how far when it has [settled]. */
internal data class KeyboardReach(
    val over: Int,
    val settled: Int,
)

/**
 * The room of a panel in a [place] this high. [rest] is its height without a keyboard, or null when it is as high as its content, and
 * then [rested] is what that was, if it is known. A panel [on the edge][onEdge] goes on behind the keyboard, any other stands over it.
 * [gap] stays free at the top of one that expands.
 */
internal fun sheetRoom(
    place: Int,
    rest: Int?,
    rested: Int?,
    reach: KeyboardReach,
    keyboard: DSSheetKeyboard,
    onEdge: Boolean = false,
    gap: Int = 0,
): SheetRoom {
    if (keyboard == DSSheetKeyboard.dismiss || reach.over <= 0) return SheetRoom(rest ?: 0, rest ?: place)
    val left = (place - reach.over).coerceAtLeast(0)
    val behind = if (onEdge) reach.over else 0
    val lift = if (onEdge) 0 else reach.over
    if (keyboard == DSSheetKeyboard.keep) {
        val high = rest?.coerceAtMost(left)
        return SheetRoom(if (high == null) 0 else high + behind, (high ?: left) + behind, lift)
    }
    val settled = maxOf(reach.settled, reach.over)
    val full = (place - settled - gap).coerceAtLeast(0)
    val from = rest ?: rested ?: full
    val high = (from + (full - from) * (reach.over.toFloat() / settled)).roundToInt().coerceIn(0, left)
    return SheetRoom(high + behind, high + behind, lift)
}

/** The insets of the keyboard, read only where they are needed: in the layout, so that its frames do not compose the sheet again. */
@Stable
internal class KeyboardInsets(
    private val now: WindowInsets,
    private val from: WindowInsets,
    private val to: WindowInsets,
) {
    /** Over a foot that is [taken] by the system's bar and other things. */
    fun reach(
        density: Density,
        taken: Int,
    ): KeyboardReach {
        val over = now.getBottom(density)
        val settled = maxOf(over, from.getBottom(density), to.getBottom(density))
        return KeyboardReach((over - taken).coerceAtLeast(0), (settled - taken).coerceAtLeast(0))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun keyboardInsets(): KeyboardInsets {
    val now = WindowInsets.ime
    val from = WindowInsets.imeAnimationSource
    val to = WindowInsets.imeAnimationTarget
    return remember(now, from, to) { KeyboardInsets(now, from, to) }
}

/** The height of a panel by [sheetRoom], [part] of its place or as high as its content. */
@Composable
internal fun Modifier.overKeyboard(
    keyboard: DSSheetKeyboard,
    part: Float?,
    insets: KeyboardInsets,
    taken: Int,
    onEdge: Boolean,
    gap: Int,
): Modifier {
    // Only the layout reads and writes it.
    val rested = remember { arrayOfNulls<Int>(1) }
    return layout { measurable, constraints ->
        val place = constraints.maxHeight
        val reach = insets.reach(this, taken)
        val room = sheetRoom(place, part?.let { (place * it).roundToInt() }, rested[0], reach, keyboard, onEdge, gap)
        val panel = measurable.measure(constraints.copy(minHeight = room.least, maxHeight = room.most))
        if (reach.over == 0) rested[0] = panel.height
        layout(panel.width, panel.height + room.lift) { panel.place(0, 0) }
    }
}
