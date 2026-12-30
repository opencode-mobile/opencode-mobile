package dev.opencode.designsystem.playground

import androidx.compose.animation.core.tween
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.DragScope
import androidx.compose.foundation.gestures.DraggableState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.playground.pages.sampleFor
import dev.opencode.designsystem.spec.DSCatalog
import dev.opencode.designsystem.spec.DSComponentSpec
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sign

/** The components in the order in which a swipe goes through their pages: the list's, whatever is typed in its search. */
internal fun componentOrder(
    catalog: DSCatalog,
    isBuilt: (DSComponentSpec) -> Boolean,
): List<String> = componentIndex(catalog, "", isBuilt).groups.flatMap { it.second }.map { it.id }

/** The page of the component [first]. A sideways swipe turns to the page before or after it. [onSeen] hears which one it came to. */
@Composable
internal fun ComponentPager(
    first: String,
    look: PlaygroundLook,
    onSeen: (String) -> Unit,
    open: (PlaygroundPage) -> Unit,
) {
    val order = remember(look.library) { componentOrder(look.library.catalog) { sampleFor(it) != null } }
    val at = order.indexOf(first)
    val place = rememberSaveable(saver = PagePlace.Saver) { PagePlace(at, 0) }
    if (at < 0) {
        // One that is only planned has no neighbours.
        ComponentPage(first, look, rememberScrollState(), open)
        return
    }
    val pager = rememberPagerState(place.page) { order.size }
    LaunchedEffect(place.page) { onSeen(order[place.page]) }
    val rests by remember(pager) { derivedStateOf { pager.currentPageOffsetFraction == 0f } }
    HorizontalPager(
        state = pager,
        modifier = Modifier.fillMaxSize().turnsPages(pager, place),
        beyondViewportPageCount = neighbours(rests, place.page),
        key = { order[it] },
        userScrollEnabled = false,
    ) { index ->
        val isHere = index == place.page
        val scroll = remember { ScrollState(if (isHere) place.scrolled else 0) }
        SideEffect { if (isHere) place.scroll = scroll }
        // Every page starts at its top.
        LaunchedEffect(isHere) { if (!isHere) scroll.scrollTo(0) }
        val stays = Modifier.focusProperties { onEnter = { if (index != place.page) cancelFocusChange() } }.focusGroup()
        Box(Modifier.fillMaxSize().shownWhen { isHere || !rests }.then(stays)) { ComponentPage(order[index], look, scroll, open) }
    }
}

/**
 * How many pages to have ready at either side of [page]: one, made once the pages have come to rest, so that a drag does not wait for
 * the next page and a page opens as fast as it would alone.
 */
@Composable
private fun neighbours(
    rests: Boolean,
    page: Int,
): Int {
    val count = remember { mutableIntStateOf(0) }
    LaunchedEffect(rests, page) {
        if (rests) delay(BREATH)
        count.intValue = if (rests) 1 else 0
    }
    return count.intValue
}

/** A page that is ready but not [shown] has its size and no place, so that neither focus nor a screen reader finds it. */
private fun Modifier.shownWhen(shown: () -> Boolean): Modifier =
    layout { measurable, constraints ->
        val page = measurable.measure(constraints)
        layout(page.width, page.height) { if (shown()) page.place(0, 0) }
    }

/** The page that a person is on, and how far it is scrolled, for when they come back to it from Compare. */
@Stable
private class PagePlace(
    page: Int,
    private val at: Int,
) {
    var page by mutableIntStateOf(page)
    var scroll: ScrollState? = null
    val scrolled: Int get() = scroll?.value ?: at

    companion object {
        val Saver = listSaver<PagePlace, Int>({ listOf(it.page, it.scrolled) }) { PagePlace(it[0], it[1]) }
    }
}

/**
 * Turns the pages with a finger. The pager's own gesture takes what a specimen leaves of a sideways drag, and any touch while it still
 * moves. This one starts only where nothing on the page has taken the drag, once it goes sideways.
 */
@Composable
private fun Modifier.turnsPages(
    pager: PagerState,
    place: PagePlace,
): Modifier {
    val way = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 1 else -1
    val fast = with(LocalDensity.current) { FAST.toPx() }
    val going = remember { mutableIntStateOf(place.page) }
    val drag =
        remember(pager, way) {
            object : DraggableState {
                override suspend fun drag(
                    dragPriority: MutatePriority,
                    block: suspend DragScope.() -> Unit,
                ) = pager.scroll(dragPriority) {
                    block(
                        object : DragScope {
                            override fun dragBy(pixels: Float) {
                                scrollBy(pixels * way)
                            }
                        },
                    )
                }

                override fun dispatchRawDelta(delta: Float) {
                    pager.dispatchRawDelta(delta * way)
                }
            }
        }
    return draggable(
        state = drag,
        orientation = Orientation.Horizontal,
        startDragImmediately = false,
        onDragStopped = { velocity ->
            val from = going.intValue
            val moved = pager.currentPage + pager.currentPageOffsetFraction - from
            val speed = velocity * way
            going.intValue = pageAfter(from, moved, if (abs(speed) < fast) 0f else speed, pager.pageCount)
            pager.animateScrollToPage(going.intValue, animationSpec = tween(TURN))
            place.page = going.intValue
        },
    )
}

/** The page to come to rest on after a drag that [moved] this part of a page from [from] and was let go at [speed], 0 for a slow one. */
internal fun pageAfter(
    from: Int,
    moved: Float,
    speed: Float,
    count: Int,
): Int {
    val by =
        when {
            speed != 0f && moved != 0f -> if (sign(speed) == sign(moved)) sign(moved).toInt() else 0
            abs(moved) > HALF -> sign(moved).toInt()
            else -> 0
        }
    return (from + by).coerceIn(0, count - 1)
}

private const val HALF = 0.5f

/** From this speed on, in units a second, a short drag turns the page too. */
private val FAST = 300.dp

/** Milliseconds that a page takes to come to rest. */
private const val TURN = 260

/** Milliseconds of rest before the pages at either side are made. */
private const val BREATH = 200L
