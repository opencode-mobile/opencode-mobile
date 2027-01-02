package dev.opencode.designsystem.components.overlays

import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.roundToIntRect
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import dev.opencode.designsystem.draw.LocalDSThing
import dev.opencode.designsystem.theme.DSTheme
import kotlin.math.roundToInt

/** Where a [DSMenu] opens, from what opened it. Without room there it takes the other side. */
enum class DSMenuPlacement {
    /** Under it, the start edges in one line. */
    below,

    /** Under it, the end edges in one line. */
    belowEnd,

    /** Over it, the start edges in one line. */
    above,

    /** Under a whole Top Bar, a little in from its end. */
    barEnd,

    /** Before it, the tops in one line, for a column of buttons at the end of the window. */
    beside,
}

/** Finds the top left corner of a panel in a window, all in pixels. */
internal fun interface MenuPlace {
    fun at(
        anchor: IntRect,
        panel: IntSize,
        window: IntSize,
        direction: LayoutDirection,
    ): IntOffset
}

/**
 * The place of a menu with [placement], [gap] away from its anchor. [inset] is from the end of a bar, [margin] from the window's sides
 * and [end] from its top and bottom.
 */
internal fun menuPlace(
    placement: DSMenuPlacement,
    gap: Int,
    inset: Int,
    margin: Int = 0,
    end: Int = margin,
): MenuPlace =
    MenuPlace { anchor, panel, window, direction ->
        val rtl = direction == LayoutDirection.Rtl
        when (placement) {
            DSMenuPlacement.barEnd ->
                IntOffset(
                    x = kept(if (rtl) anchor.left + inset else anchor.right - panel.width - inset, panel.width, window.width, margin),
                    y = anchor.bottom + gap,
                )
            DSMenuPlacement.beside ->
                IntOffset(
                    x = besideX(anchor, panel.width, window.width, gap, margin, rtl).let { kept(it, panel.width, window.width, margin) },
                    y = kept(anchor.top, panel.height, window.height, end),
                )
            else -> {
                val align = if (placement == DSMenuPlacement.belowEnd) AnchorAlign.End else AnchorAlign.Start
                IntOffset(
                    x = alignedLeft(anchor, panel.width, window.width, margin, align, rtl),
                    y = verticalPlace(anchor, panel.height, window.height, gap, end, above = placement == DSMenuPlacement.above),
                )
            }
        }
    }

/** The start corner of the panel at [pointer], a place in the anchor that is not mirrored from right to left. It stays in the window. */
internal fun pointerPlace(
    pointer: IntOffset,
    margin: Int = 0,
    end: Int = margin,
): MenuPlace =
    MenuPlace { anchor, panel, window, direction ->
        val at = anchor.left + pointer.x
        IntOffset(
            x = kept(if (direction == LayoutDirection.Rtl) at - panel.width else at, panel.width, window.width, margin),
            y = kept(anchor.top + pointer.y, panel.height, window.height, end),
        )
    }

/** The height a [window] this high has for a menu with [placement], or for one at the pointer without: all on its side, less [end]. */
internal fun menuRoom(
    placement: DSMenuPlacement?,
    anchor: IntRect,
    window: Int,
    gap: Int,
    end: Int,
    least: Int,
): Int =
    when (placement) {
        DSMenuPlacement.barEnd -> window - anchor.bottom - gap - end
        DSMenuPlacement.beside, null -> window - 2 * end
        else -> sideRooms(anchor, window, gap, end).largest
    }.coerceAtLeast(least)

private fun sideRooms(
    anchor: IntRect,
    window: Int,
    gap: Int,
    end: Int,
) = SideRooms(over = anchor.top - gap - end, under = window - anchor.bottom - gap - end)

private fun kept(
    at: Int,
    size: Int,
    room: Int,
    margin: Int,
): Int = at.coerceIn(margin, (room - size - margin).coerceAtLeast(margin))

/** Over the anchor or under it, never on it: its own side where it fits, else the other where it fits, else the one with more room. */
private fun verticalPlace(
    anchor: IntRect,
    height: Int,
    window: Int,
    gap: Int,
    end: Int,
    above: Boolean,
): Int {
    val goesAbove = sideRooms(anchor, window, gap, end).isAbove(height, wanted = above)
    return if (goesAbove) anchor.top - gap - height else anchor.bottom + gap
}

private fun besideX(
    anchor: IntRect,
    width: Int,
    window: Int,
    gap: Int,
    margin: Int,
    rtl: Boolean,
): Int {
    val left = anchor.left - gap - width
    val right = anchor.right + gap
    val fitsLeft = left >= margin
    val fitsRight = right + width <= window - margin
    return if (rtl) (if (fitsRight || !fitsLeft) right else left) else (if (fitsLeft || !fitsRight) left else right)
}

/** The window of a menu with a [DSMenuHook]: as large as the menu, there at once, and placed from the box this stands in. */
@Composable
internal fun MenuWindow(
    place: MenuPlace,
    onDismiss: () -> Unit,
    /** Stands for the bounds of the box, where they are cut. */
    anchor: Rect? = null,
    content: @Composable () -> Unit,
) {
    val page = insideOfWindow()
    val provider = remember(place, anchor, page) { PlaceProvider(place, anchor?.rounded(), page) }
    Popup(
        popupPositionProvider = provider,
        onDismissRequest = onDismiss,
        properties =
            PopupProperties(
                focusable = true,
                dismissOnBackPress = true,
                dismissOnClickOutside = true,
                usePlatformDefaultWidth = false,
            ),
    ) {
        OutsideAnyPart { CompositionLocalProvider(LocalDSThing provides null, content = content) }
    }
}

/** Finds the place within [page], the window less the bars of the system. What a popup is told of the window is its size alone. */
private class PlaceProvider(
    private val place: MenuPlace,
    private val anchor: IntRect?,
    private val page: IntRect,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset = place.at((anchor ?: anchorBounds).translate(-page.left, -page.top), popupContentSize, page.size, layoutDirection) + page.topLeft
}

private fun Rect.rounded() = IntRect(left.roundToInt(), top.roundToInt(), right.roundToInt(), bottom.roundToInt())

/** The layer of a menu without a [DSMenuHook]: there until it has closed, in the times `menu.enter` and `menu.leave`. */
@Composable
internal fun MenuOverlay(
    open: Boolean,
    onDismiss: () -> Unit,
    content: @Composable BoxScope.(OverlayMotion) -> Unit,
) {
    val shown = remember { MutableTransitionState(false) }
    shown.targetState = open
    if (!shown.currentState && !shown.targetState) return
    val style = DSTheme.component("menu")
    val quick = DSTheme.motion.quickSpec<Float>()
    val enter = style.move("enter", quick)
    val leave = style.move("leave", quick)
    val progress =
        rememberTransition(shown, label = "menu")
            .animateFloat({ if (targetState) enter else leave }, label = "menu") { if (it) 1f else 0f }
    // The window goes with this, once the way out has played.
    OverlayWindow(open = true, onDismiss, OverlaySpeed.Quick) { content(remember(progress) { OverlayMotion(progress) }) }
}

/** How far a menu stays from the safe edge it grows towards: `menu.endInset`. A Context Menu has that of Menu. */
@Composable
internal fun menuEndInset(): Dp = DSTheme.component("menu").sizeBetween("endInset") ?: DSTheme.space.xs

/** The part of the window a menu grows to before it scrolls: `menu.tallestShare`. A Context Menu has that of Menu. */
@Composable
internal fun tallestShare(): Float = DSTheme.component("menu").sizeBetween("tallestShare")?.value ?: USUAL_SHARE

/** The most height the rows get in a [window] with its bars. The [share] is that of the whole menu, with the [frame] round the rows. */
internal fun tallestRows(
    window: Dp,
    share: Float,
    frame: Dp,
): Dp = window * share - frame

private const val USUAL_SHARE = 0.6f

/** The height a menu in a window of its own has on its side of [anchor], [margin] over the safe edge. */
@Composable
internal fun roomFor(
    placement: DSMenuPlacement,
    anchor: Rect,
    gap: Dp,
    margin: Dp,
    least: Dp,
): Dp {
    val page = insideOfWindow()
    return with(LocalDensity.current) {
        val from = anchor.roundToIntRect().translate(0, -page.top)
        menuRoom(placement, from, page.height, gap.roundToPx(), margin.roundToPx(), least.roundToPx()).toDp()
    }
}

/** What the bars of the system, a cutout and the keyboard leave of the window. */
@Composable
private fun insideOfWindow(): IntRect {
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val window = LocalWindowInfo.current.containerSize
    val safe = WindowInsets.safeDrawing
    return IntRect(
        left = safe.getLeft(density, direction),
        top = safe.getTop(density),
        right = window.width - safe.getRight(density, direction),
        bottom = window.height - safe.getBottom(density),
    )
}

/** The width a menu in a window of its own can have, [margin] clear of both sides of the page. */
@Composable
internal fun widthInside(margin: Dp): Dp = with(LocalDensity.current) { insideOfWindow().width.toDp() } - margin * 2

/** Puts its one child where [place] says, from [spot], in a layer over the page. [room] is the most height it gets there. */
@Composable
internal fun PlacedPanel(
    spot: AnchorSpot,
    place: MenuPlace,
    margin: Dp,
    modifier: Modifier,
    room: Density.(anchor: IntRect, window: IntSize) -> Int,
    content: @Composable () -> Unit,
) {
    var origin by remember { mutableStateOf<Offset?>(null) }
    Layout(content = content, modifier = modifier.onPlaced { origin = it.positionOnScreen() }) { measurables, constraints ->
        val from = origin ?: Offset.Zero
        val anchor = (spot.bounds ?: Rect.Zero).translate(-from.x, -from.y).roundToIntRect()
        val window = IntSize(constraints.maxWidth, constraints.maxHeight)
        val side = margin.roundToPx()
        val most = Constraints(maxWidth = (window.width - 2 * side).coerceAtLeast(0), maxHeight = room(anchor, window).coerceAtLeast(0))
        val panel = measurables.first().measure(most)
        val at = place.at(anchor, IntSize(panel.width, panel.height), window, layoutDirection)
        layout(window.width, window.height) {
            // Its place on the screen is known only once this layer has been placed itself.
            if (origin != null) panel.place(at)
        }
    }
}
