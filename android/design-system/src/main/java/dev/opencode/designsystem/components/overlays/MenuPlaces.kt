package dev.opencode.designsystem.components.overlays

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
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Constraints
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

/** The place of a menu with [placement], [gap] away from its anchor. [inset] is from the end of a bar, [margin] from the window's sides. */
internal fun menuPlace(
    placement: DSMenuPlacement,
    gap: Int,
    inset: Int,
    margin: Int = 0,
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
                    y = kept(anchor.top, panel.height, window.height, margin),
                )
            else -> {
                val align = if (placement == DSMenuPlacement.belowEnd) AnchorAlign.End else AnchorAlign.Start
                IntOffset(
                    x = alignedLeft(anchor, panel.width, window.width, margin, align, rtl),
                    y = verticalPlace(anchor, panel.height, window.height, gap, above = placement == DSMenuPlacement.above),
                )
            }
        }
    }

/** The start corner of the panel at [pointer], a place in the anchor that is not mirrored from right to left. It stays in the window. */
internal fun pointerPlace(
    pointer: IntOffset,
    margin: Int = 0,
): MenuPlace =
    MenuPlace { anchor, panel, window, direction ->
        val at = anchor.left + pointer.x
        IntOffset(
            x = kept(if (direction == LayoutDirection.Rtl) at - panel.width else at, panel.width, window.width, margin),
            y = kept(anchor.top + pointer.y, panel.height, window.height, margin),
        )
    }

/** The height there is under a bar that ends at [barBottom]: a taller menu scrolls. Never under [least], so that one item shows. */
internal fun roomUnderBar(
    barBottom: Int,
    gap: Int,
    window: Int,
    safeBottom: Int,
    margin: Int,
    least: Int,
): Int = (window - safeBottom - margin - (barBottom + gap)).coerceAtLeast(least)

private fun kept(
    at: Int,
    size: Int,
    room: Int,
    margin: Int,
): Int = at.coerceIn(margin, (room - size - margin).coerceAtLeast(margin))

/** Over the anchor or under it. A menu that is to be under it stays there when neither side has room, and scrolls. */
private fun verticalPlace(
    anchor: IntRect,
    height: Int,
    window: Int,
    gap: Int,
    above: Boolean,
): Int {
    val over = anchor.top - gap - height
    val under = anchor.bottom + gap
    val fitsUnder = under + height <= window
    return if (over >= 0 && (above || !fitsUnder)) over else under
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
    val provider = remember(place, anchor) { PlaceProvider(place, anchor?.rounded()) }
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

private class PlaceProvider(
    private val place: MenuPlace,
    private val anchor: IntRect?,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset = place.at(anchor ?: anchorBounds, popupContentSize, windowSize, layoutDirection)
}

private fun Rect.rounded() = IntRect(left.roundToInt(), top.roundToInt(), right.roundToInt(), bottom.roundToInt())

/** [roomUnderBar] for a [bar] in this window. */
@Composable
internal fun roomUnder(
    bar: Rect,
    gap: Dp,
    least: Dp,
): Dp {
    val density = LocalDensity.current
    val window = LocalWindowInfo.current.containerSize.height
    val safeBottom = WindowInsets.safeDrawing.getBottom(density)
    val margin = DSTheme.space.sm
    return with(density) {
        roomUnderBar(bar.bottom.roundToInt(), gap.roundToPx(), window, safeBottom, margin.roundToPx(), least.roundToPx()).toDp()
    }
}

/** Puts its one child where [place] says, from [spot], in a layer over the page. [under] leaves it only the room under the spot. */
@Composable
internal fun PlacedPanel(
    spot: AnchorSpot,
    place: MenuPlace,
    margin: Dp,
    modifier: Modifier,
    under: Dp? = null,
    content: @Composable () -> Unit,
) {
    var origin by remember { mutableStateOf<Offset?>(null) }
    Layout(content = content, modifier = modifier.onPlaced { origin = it.positionOnScreen() }) { measurables, constraints ->
        val from = origin ?: Offset.Zero
        val anchor = (spot.bounds ?: Rect.Zero).translate(-from.x, -from.y).roundToIntRect()
        val window = IntSize(constraints.maxWidth, constraints.maxHeight)
        val side = margin.roundToPx()
        val top = if (under == null) side else anchor.bottom + under.roundToPx()
        val room =
            Constraints(
                maxWidth = (window.width - 2 * side).coerceAtLeast(0),
                maxHeight = (window.height - top - side).coerceAtLeast(0),
            )
        val panel = measurables.first().measure(room)
        val at = place.at(anchor, IntSize(panel.width, panel.height), window, layoutDirection)
        layout(window.width, window.height) {
            // Its place on the screen is known only once this layer has been placed itself.
            if (origin != null) panel.place(at)
        }
    }
}
