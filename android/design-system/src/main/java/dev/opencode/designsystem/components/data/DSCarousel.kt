package dev.opencode.designsystem.components.data

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.snapping.SnapLayoutInfoProvider
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.relocation.BringIntoViewModifierNode
import androidx.compose.ui.relocation.bringIntoView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.layout.LocalDSEdgeInset
import dev.opencode.designsystem.draw.AskedRoom
import dev.opencode.designsystem.draw.DSAskedLayout
import dev.opencode.designsystem.draw.DSCarouselItem
import dev.opencode.designsystem.draw.LocalDSCarouselItem
import dev.opencode.designsystem.draw.OnPicture
import dev.opencode.designsystem.draw.PicturePill
import dev.opencode.designsystem.draw.RoomForScroll
import dev.opencode.designsystem.draw.focusRingRoom
import dev.opencode.designsystem.draw.scrollsAcross
import dev.opencode.designsystem.draw.settle
import dev.opencode.designsystem.spec.DSCarouselLook
import dev.opencode.designsystem.theme.DSTheme
import kotlin.math.abs
import kotlin.math.roundToInt

enum class DSCarouselKind { paged, peek }

/** Where the Page Indicator of a `paged` Carousel stands: under the row, or on its pictures. */
enum class DSCarouselIndicator { below, over }

/** How tall the items of a Carousel are: each as its content, or all as the tallest. */
enum class DSCarouselHeights { own, equal }

/** How wide the items of a `peek` Carousel are. */
@Immutable
sealed interface DSCarouselWidth {
    data class Fixed(
        val width: Dp,
    ) : DSCarouselWidth

    /** A [share] of the page's content width. */
    data class Share(
        val share: Float,
    ) : DSCarouselWidth
}

/**
 * [pages] a person swipes through sideways, which come to rest with an item's start on the page's text edge. `paged` shows
 * one across the whole width, with a Page Indicator below. `peek` gives them [itemWidth] and tells [onFirstChange] which one is
 * first, counted from 0; at the end of the row that is the last. When something in an item gets focus, the whole item comes into
 * view.
 *
 * With [indicator] `over` the Page Indicator stands on the lower edge of the pages, which are pictures then.
 *
 * With [heights] `equal` every item is as tall as the tallest and at least [itemHeight], and a Card or a Surface fills it. The row
 * asks its items how tall they would be, so a list that makes its rows as it scrolls cannot be in one.
 *
 * It runs from edge to edge in a `DSEdgeToEdge` of the kind `scroll`. [positionLabel] says the position in
 * words for a page counted from 1, such as "Page 2 of 5".
 */
@Composable
fun DSCarousel(
    pages: List<@Composable () -> Unit>,
    modifier: Modifier = Modifier,
    kind: DSCarouselKind = DSCarouselKind.paged,
    itemWidth: DSCarouselWidth = DSCarouselWidth.Share(1f),
    onFirstChange: (Int) -> Unit = {},
    accessibilityLabel: String? = null,
    positionLabel: ((Int) -> String)? = null,
    indicator: DSCarouselIndicator = DSCarouselIndicator.below,
    heights: DSCarouselHeights = DSCarouselHeights.own,
    itemHeight: Dp? = null,
    look: DSCarouselLook? = null,
) {
    val gap = DSTheme.component("carousel", look).space("gap")
    val width = if (kind == DSCarouselKind.paged) DSCarouselWidth.Share(1f) else itemWidth
    val scroll = rememberScrollState()
    // Kept with a saver of its own, so that a gallery that shares states leaves it: it says how far this one is scrolled.
    var first by rememberSaveable(saver = Saver({ it.intValue }, ::mutableIntStateOf)) { mutableIntStateOf(0) }
    val step = remember { mutableIntStateOf(0) }
    val changed by rememberUpdatedState(onFirstChange)
    LaunchedEffect(scroll, pages.size) {
        var laidOut: Pair<Int, Int>? = null
        snapshotFlow { Triple(step.intValue, scroll.value, scroll.maxValue) }.collect { (now, at, most) ->
            if (now == 0 || most == Int.MAX_VALUE) return@collect
            if (laidOut != now to most) {
                // Another style or window has other widths or room. The same item stays first, also after a window that had room
                // for all of them and so scrolled back to the start.
                laidOut = now to most
                scroll.scrollTo((first * now).coerceAtMost(most))
            } else {
                val next = firstItem(at, most, now, pages.size)
                if (next != first) {
                    first = next
                    changed(next)
                }
            }
        }
    }
    Column(modifier, Arrangement.spacedBy(DSTheme.space.md), Alignment.CenterHorizontally) {
        val label = accessibilityLabel?.let { Modifier.semantics { contentDescription = it } } ?: Modifier
        val row = @Composable {
            val least = if (heights == DSCarouselHeights.equal) itemHeight ?: 0.dp else null
            CarouselRow(pages, label, width, least, gap, LocalDSEdgeInset.current, scroll, step, onePerSwipe = kind == DSCarouselKind.paged)
        }
        val position = @Composable { DSPageIndicator(pages.size, first + 1, accessibilityLabel = positionLabel?.invoke(first + 1)) }
        when {
            kind != DSCarouselKind.paged -> row()
            indicator == DSCarouselIndicator.over ->
                Box(contentAlignment = Alignment.BottomCenter) {
                    row()
                    Box(Modifier.padding(bottom = DSTheme.space.sm)) { OnPicture(dark = true) { PicturePill(position) } }
                }
            else -> {
                row()
                position()
            }
        }
    }
}

@Composable
private fun CarouselRow(
    pages: List<@Composable () -> Unit>,
    modifier: Modifier,
    itemWidth: DSCarouselWidth,
    /** The least height of items that are all as tall as each other, or null when each has its own. */
    leastHeight: Dp?,
    gap: Dp,
    inset: Dp,
    scroll: ScrollState,
    step: MutableIntState,
    onePerSwipe: Boolean,
) {
    val item = if (leastHeight == null) DSCarouselItem.own else DSCarouselItem.equal
    // The row is clipped this far outside its own edges, so the focus ring of what is in it stays whole.
    val room = focusRingRoom()
    // Written while measuring the row, before the items that read it are measured.
    val view = remember { mutableIntStateOf(0) }
    val snap =
        remember(scroll, step, onePerSwipe, pages.size) {
            object : SnapLayoutInfoProvider {
                override fun calculateApproachOffset(
                    velocity: Float,
                    decayOffset: Float,
                ): Float = if (onePerSwipe) 0f else decayOffset

                override fun calculateSnapOffset(velocity: Float): Float =
                    restingPlace(scroll.value, scroll.maxValue, step.intValue, pages.size, velocity) - scroll.value.toFloat()
            }
        }
    val motion = DSTheme.motion
    val density = LocalDensity.current
    val show: suspend (Int) -> Unit =
        remember(scroll, step, pages.size, gap, inset, motion, density) {
            { index ->
                val place =
                    with(density) {
                        placeShowing(
                            index = index,
                            scrolled = scroll.value,
                            most = scroll.maxValue,
                            step = step.intValue,
                            count = pages.size,
                            width = step.intValue - gap.roundToPx(),
                            edge = inset.roundToPx(),
                            view = view.intValue,
                        )
                    }
                if (place != scroll.value) {
                    scroll.scrollTo(place)
                    settle()
                }
            }
        }
    val touch = DSTheme.size.touch
    val asked = remember { AskedRoom() }
    val itemIn: Density.(Int) -> Int = { across ->
        val content = (across - 2 * inset.roundToPx()).coerceAtLeast(0)
        val wished =
            when (itemWidth) {
                is DSCarouselWidth.Fixed -> itemWidth.width.roundToPx()
                is DSCarouselWidth.Share -> (content * itemWidth.share).roundToInt()
            }
        // The end of a wider one, and a button there, would come to rest off the screen.
        wished.coerceAtMost(content)
    }
    DSAskedLayout(
        contents =
            listOf {
                CompositionLocalProvider(LocalDSEdgeInset provides 0.dp, LocalDSCarouselItem provides item) {
                    pages.forEachIndexed { index, page -> Box(ItemInViewElement(index, show)) { page() } }
                }
            },
        narrowest = { (parts) ->
            maxOf(parts.maxOfOrNull { it.minIntrinsicWidth(Constraints.Infinity) } ?: 0, touch.roundToPx()) + 2 * inset.roundToPx()
        },
        widest = { (parts) ->
            maxOf(parts.maxOfOrNull { it.maxIntrinsicWidth(Constraints.Infinity) } ?: 0, touch.roundToPx()) + 2 * inset.roundToPx()
        },
        height = { (parts), _ ->
            val across = itemIn(asked.width ?: view.intValue)
            maxOf(parts.maxOfOrNull { it.maxIntrinsicHeight(across) } ?: 0, leastHeight?.roundToPx() ?: 0)
        },
        modifier =
            modifier
                .then(
                    RoomForScroll(asked) { measurable, constraints ->
                        val extra = room.roundToPx()
                        val across = constraints.maxWidth
                        view.intValue = across
                        val row = measurable.measure(constraints.copy(minWidth = across + 2 * extra, maxWidth = across + 2 * extra))
                        layout(across, row.height) { row.place(-extra, 0) }
                    },
                ).scrollsAcross(scroll, flingBehavior = rememberSnapFlingBehavior(snap)),
    ) { (measurables), _, _ ->
        val edge = inset.roundToPx()
        val across = itemIn(view.intValue)
        val between = gap.roundToPx()
        val size =
            when (leastHeight) {
                null -> Constraints.fixedWidth(across)
                else -> Constraints.fixed(across, equalHeight(measurables.map { it.maxIntrinsicHeight(across) }, leastHeight.roundToPx()))
            }
        val items = measurables.map { it.measure(size) }
        step.intValue = across + between
        val start = edge + room.roundToPx()
        val all = items.size * across + (items.size - 1).coerceAtLeast(0) * between
        layout(all + 2 * start, items.maxOfOrNull { it.height } ?: 0) {
            items.forEachIndexed { index, item -> item.placeRelative(start + index * (across + between), 0) }
        }
    }
}

/** How tall every item is where the tallest of them is as tall as one of [own], and none is lower than [least]. */
internal fun equalHeight(
    own: List<Int>,
    least: Int,
): Int = maxOf(own.maxOrNull() ?: 0, least)

/** Which of [count] items is first in a row [scrolled] this far, where they start [step] apart. */
internal fun firstItem(
    scrolled: Int,
    most: Int,
    step: Int,
    count: Int,
): Int {
    if (count == 0 || step <= 0) return 0
    if (scrolled > 0 && scrolled >= most - NEARLY) return count - 1
    return (scrolled / step.toFloat()).roundToInt().coerceIn(0, count - 1)
}

/** Where a row [scrolled] this far comes to rest: the nearest item's start, or with a [velocity] the next one that way. */
internal fun restingPlace(
    scrolled: Int,
    most: Int,
    step: Int,
    count: Int,
    velocity: Float = 0f,
): Int {
    val places = (0 until count).map { (it * step).coerceAtMost(most) } + most
    return when {
        velocity > 0f -> places.filter { it >= scrolled }.minOrNull() ?: most
        velocity < 0f -> places.filter { it <= scrolled }.maxOrNull() ?: 0
        else -> places.minBy { abs(it - scrolled) }
    }
}

/**
 * Where a row [scrolled] this far goes to show the whole item at [index]: nowhere when it already does, else to the nearest
 * resting place that does. An item is [width] wide, the first starts [edge] from the side, and [view] of the row can be seen.
 */
internal fun placeShowing(
    index: Int,
    scrolled: Int,
    most: Int,
    step: Int,
    count: Int,
    width: Int,
    edge: Int,
    view: Int,
): Int {
    fun shows(place: Int): Boolean {
        val start = edge + index * step - place
        return start >= 0 && start + width <= view
    }
    if (shows(scrolled)) return scrolled
    val places = (0 until count).map { (it * step).coerceAtMost(most) } + most
    return places.filter(::shows).minByOrNull { abs(it - scrolled) } ?: (index * step).coerceAtMost(most)
}

/** When something inside, such as a button that got focus, asks to be scrolled into view, [show] brings the item at [index] first. */
private data class ItemInViewElement(
    val index: Int,
    val show: suspend (Int) -> Unit,
) : ModifierNodeElement<ItemInViewNode>() {
    override fun create() = ItemInViewNode(index, show)

    override fun update(node: ItemInViewNode) {
        node.index = index
        node.show = show
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "itemInView"
    }
}

private class ItemInViewNode(
    var index: Int,
    var show: suspend (Int) -> Unit,
) : Modifier.Node(),
    BringIntoViewModifierNode {
    override suspend fun bringIntoView(
        childCoordinates: LayoutCoordinates,
        boundsProvider: () -> Rect?,
    ) {
        show(index)
        // The page around the row still has to scroll up or down to it.
        bringIntoView {
            if (isAttached && childCoordinates.isAttached) {
                boundsProvider()?.let { it.translate(requireLayoutCoordinates().localPositionOf(childCoordinates, Offset.Zero)) }
            } else {
                null
            }
        }
    }
}

/** Rounding can leave a row this many pixels short of its end. */
private const val NEARLY = 2
