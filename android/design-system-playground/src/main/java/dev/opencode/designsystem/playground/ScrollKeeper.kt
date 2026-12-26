package dev.opencode.designsystem.playground

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalWindowInfo

/** One block of a page that a [ScrollKeeper] can hold on to. */
internal class KeptBlock {
    var place: LayoutCoordinates? = null
}

/**
 * Keeps the block at the top of the page there while a new style makes the blocks above it longer or shorter, so the same
 * specimen stays under the thumb.
 */
@Stable
internal class ScrollKeeper(
    val scroll: ScrollState,
) {
    /** In the order of the page. */
    val blocks = mutableListOf<KeptBlock>()

    /** The block at the top, and how far the page had scrolled past the block's own top. */
    private var held: HeldBlock<KeptBlock>? = null
    private var place = -1

    /** Notes what is at the top now. */
    fun hold() {
        held = heldBlock(tops(), scroll.value)
        place = held?.let { blocks.indexOf(it.block) } ?: -1
    }

    /** Scrolls so that the noted block is where it was. */
    suspend fun restore() {
        val was = held ?: return
        val tops = tops()
        // A page drawn anew, in the other layout of a comparison, has the same blocks in the same order.
        val top = tops[was.block] ?: tops[blocks.getOrNull(place)] ?: return
        scroll.scrollTo(top + was.past)
    }

    /** Where each block starts, from the start of the page's first block. */
    private fun tops(): Map<KeptBlock, Int> {
        val places = blocks.mapNotNull { block -> block.place?.takeIf { it.isAttached }?.let { block to it.positionInRoot().y.toInt() } }
        val first = places.minOfOrNull { it.second } ?: return emptyMap()
        return places.associate { (block, y) -> block to y - first }
    }
}

/** A [block], and how far the page has scrolled [past] its top. */
internal data class HeldBlock<T>(
    val block: T,
    val past: Int,
)

/** The last block that starts at or above the top of a page [scrolled] this far, or null at the very top of the page. */
internal fun <T> heldBlock(
    tops: Map<T, Int>,
    scrolled: Int,
): HeldBlock<T>? {
    if (scrolled <= 0) return null
    val (block, top) = tops.entries.filter { it.value <= scrolled }.maxByOrNull { it.value } ?: return null
    return HeldBlock(block, scrolled - top)
}

internal val LocalScrollKeeper = compositionLocalOf<ScrollKeeper?> { null }

/** Holds the page of [scroll] in place across changes of [look] and of the window's width. */
@Composable
internal fun rememberScrollKeeper(
    scroll: ScrollState,
    look: Any,
): ScrollKeeper {
    val keeper = remember(scroll) { ScrollKeeper(scroll) }
    LaunchedEffect(keeper) {
        var moving = false
        snapshotFlow { scroll.isScrollInProgress to scroll.value }.collect { (moves, _) ->
            // A page that got shorter also changes the value, but nobody scrolled then.
            if (moves || moving) keeper.hold()
            moving = moves
        }
    }
    LaunchedEffect(keeper, look, LocalWindowInfo.current.containerSize.width) {
        // Once the page is laid out anew.
        withFrameNanos {}
        keeper.restore()
    }
    return keeper
}

/** Marks a block of the page the keeper can hold on to. */
internal fun Modifier.keptInView(): Modifier =
    composed {
        val keeper = LocalScrollKeeper.current
        val block = remember { KeptBlock() }
        DisposableEffect(keeper) {
            keeper?.blocks?.add(block)
            onDispose { keeper?.blocks?.remove(block) }
        }
        onPlaced { block.place = it }
    }
