package dev.opencode.designsystem.components.data

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.primitives.DSImage
import dev.opencode.designsystem.components.primitives.DSImageRatio
import dev.opencode.designsystem.components.primitives.DSImageState
import dev.opencode.designsystem.components.primitives.LocalDSImageShape
import dev.opencode.designsystem.components.primitives.LocalDSThumbnail
import dev.opencode.designsystem.components.primitives.LocalDSWholeImage
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSOverTint
import dev.opencode.designsystem.draw.dsContainer
import dev.opencode.designsystem.draw.dsPressOver
import dev.opencode.designsystem.draw.dsPressable
import dev.opencode.designsystem.draw.offGlass
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.spec.DSTypeRole
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

enum class DSMediaTileShape { square, wide, circle }

enum class DSMediaTileAlign { start, center }

/**
 * A picture over its [title] and [caption], pressed as one and as wide as its place, such as a `DSCarousel` item or a `DSGrid`
 * cell. Either line can be left out. A screen reader reads both in full, or [accessibilityLabel] in their place, which a tile
 * without words needs. [state] says how loading the picture went, as in `DSImage`. [badge] is a `DSBadge` on the edge of a `circle`, or a
 * `DSBadge` or `DSTag` inside the other shapes, in the corner at [badgePlace].
 */
@Composable
fun DSMediaTile(
    source: Painter?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    caption: String? = null,
    accessibilityLabel: String? = null,
    shape: DSMediaTileShape = DSMediaTileShape.square,
    align: DSMediaTileAlign = DSMediaTileAlign.start,
    enabled: Boolean = true,
    state: DSImageState = if (source == null) DSImageState.loading else DSImageState.loaded,
    badge: (@Composable () -> Unit)? = null,
    badgePlace: DSMediaTileBadgePlace = DSMediaTileBadgePlace.top,
) {
    val style = DSTheme.component("mediaTile")
    val words = listOfNotNull(title?.ifEmpty { null }, caption?.ifEmpty { null })
    // At the start of a List Item it is a picture like any other there.
    val thumbnail = LocalDSThumbnail.current?.takeIf { words.isEmpty() }
    val own = style.pictureCorner(shape)
    val corner = if (thumbnail != null && shape != DSMediaTileShape.circle) minOf(own, DSTheme.shape.sm) else own
    val picture = dsShape(corner)
    val press = rememberDSPress(enabled = enabled)
    val whole = LocalDensity.current.fontScale > CUT_UP_TO
    // Known once it is measured. A count that is too tall for the picture then gets smaller.
    var height by remember { mutableIntStateOf(0) }
    Column(
        modifier =
            modifier
                .semantics { contentDescription = accessibilityLabel ?: words.joinToString() }
                // A rounder ring would cut through the words at the bottom.
                .dsPressable(press, onClick, if (words.isEmpty()) picture else dsShape(minOf(corner, DSTheme.shape.sm)), over = null)
                .then(if (thumbnail == null) Modifier.fillMaxWidth() else Modifier.width(thumbnail.width)),
        verticalArrangement = Arrangement.spacedBy(style.space("gap")),
    ) {
        Box(if (badge == null) Modifier else Modifier.onSizeChanged { height = it.height }) {
            CompositionLocalProvider(LocalDSImageShape provides picture, LocalDSWholeImage provides style.pictureHeight(shape)) {
                val ratio = if (shape == DSMediaTileShape.wide) DSImageRatio.wide else DSImageRatio.square
                DSImage(source, accessibilityLabel = null, ratio = ratio, state = state)
            }
            // The pressed tint, on the picture only.
            val tint = DSFill(Color.Transparent, DSTheme.colors.text)
            Spacer(
                Modifier
                    .matchParentSize()
                    .dsPressOver(press, DSOverTint(picture).offGlass(tint))
                    .dsContainer(tint, picture, press = press),
            )
            badge?.let {
                val high = with(LocalDensity.current) { height.toDp() }
                if (shape == DSMediaTileShape.circle) {
                    val edge = if (badgePlace == DSMediaTileBadgePlace.bottom) DSBadgePlace.bottom else DSBadgePlace.top
                    val inset = cornerInset(high.coerceAtLeast(1.dp), DSTheme.shape.full)
                    CornerBadge(edge, high, inset, atStart = badgePlace == DSMediaTileBadgePlace.topStart, badge = it)
                } else {
                    InsideBadge(badgePlace, high, it)
                }
            }
        }
        if (words.isNotEmpty()) {
            Column(Modifier.clearAndSetSemantics {}) {
                Line(title, style.text("titleText"), DSTheme.colors.text, align, style.titleLines(whole))
                Line(caption, style.text("captionText"), DSTheme.colors.textMuted, align, if (whole) Int.MAX_VALUE else 2)
            }
        }
    }
}

@Composable
private fun Line(
    words: String?,
    type: DSTypeRole,
    color: Color,
    align: DSMediaTileAlign,
    maxLines: Int,
) {
    if (words.isNullOrEmpty()) return
    val side = if (align == DSMediaTileAlign.center) TextAlign.Center else TextAlign.Start
    DSLabel(words, type, Modifier.fillMaxWidth(), color, maxLines = maxLines, align = side)
}

/** A `full` radius would make a circle of any tile, so it counts as `lg`. */
@Composable
internal fun DSComponentStyle.pictureCorner(shape: DSMediaTileShape): Dp {
    val full = DSTheme.shape.full
    val radius = radius("pictureRadius")
    return when {
        shape == DSMediaTileShape.circle -> full
        radius == full -> DSTheme.shape.lg
        else -> radius
    }
}

/** How high a `wide` picture is that the style shows whole, or null for one that fills its shape. */
@Composable
internal fun DSComponentStyle.pictureHeight(shape: DSMediaTileShape): Dp? =
    option("pictureHeight").takeIf { shape == DSMediaTileShape.wide && it != "auto" }?.let { DSTheme.size[it] }

/** How many lines a title takes; all it needs when words are shown [whole]. */
internal fun DSComponentStyle.titleLines(whole: Boolean): Int =
    when {
        whole -> Int.MAX_VALUE
        option("titleLines") == "one" -> 1
        else -> 2
    }

/** Above this text size the words are shown in full. */
private const val CUT_UP_TO = 1.3f
