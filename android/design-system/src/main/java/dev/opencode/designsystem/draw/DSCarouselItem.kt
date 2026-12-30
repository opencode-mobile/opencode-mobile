package dev.opencode.designsystem.draw

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Whether a Card or a Surface is an item of a Carousel, and then whether the items are as tall as each other. */
internal enum class DSCarouselItem { none, own, equal }

/** What a part stands in. Inside a Card or a Surface an item goes on as `own`, since only the outer one fills it. */
internal val LocalDSCarouselItem = staticCompositionLocalOf { DSCarouselItem.none }

/** What is inside a part that has filled its item. */
internal val DSCarouselItem.inside: DSCarouselItem get() = if (this == DSCarouselItem.equal) DSCarouselItem.own else this

/** How far a block with this [outset] reaches over the text edge. In a Carousel nothing does: the row says where an item stands. */
internal fun DSCarouselItem.outset(outset: Dp): Dp = if (this == DSCarouselItem.none) outset else 0.dp

/** The place of a Card or a Surface: out over the text edge by its [outset], or as large as its item of a Carousel. */
@Composable
internal fun Modifier.blockPlace(outset: Dp): Modifier {
    val item = LocalDSCarouselItem.current
    val out = item.outset(outset)
    return when {
        item == DSCarouselItem.equal -> fillMaxSize()
        out > 0.dp -> outset(start = out, end = out)
        else -> this
    }
}
