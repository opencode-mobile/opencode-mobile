package dev.opencode.designsystem.components.primitives

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.LocalDSPictureShape
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSImageLook
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape
import kotlin.math.roundToInt

enum class DSImageFit { cover, contain }

enum class DSImageRatio { square, wide, tall, free }

enum class DSImageState { loading, loaded, failed }

/** True in a Card's media area, where the card already draws the outline and the corners. */
internal val LocalDSBareImage = staticCompositionLocalOf { false }

/** True where the place gives a picture its size, such as a Media Header, and its ratio does not count. */
internal val LocalDSImageFills = staticCompositionLocalOf { false }

/**
 * A picture in a List Item: its [width], its [height] when it does not follow from the ratio, and which size an Avatar has beside such
 * pictures. One that is [set] by the style holds over a size the caller gives the picture.
 */
@Immutable
internal class DSThumbnail(
    val width: Dp,
    val height: Dp? = null,
    val avatar: DSAvatarSize? = null,
    val set: Boolean = false,
    /** How wide an Avatar is, whatever its size says. */
    val avatarSide: Dp? = null,
)

/** How large a picture is in a List Item, where its corners stop at `sm`. Null where it takes the size its place gives it. */
internal val LocalDSThumbnail = staticCompositionLocalOf<DSThumbnail?> { null }

/** How high a picture is that its place shows whole and without a ground, such as a logo in a Media Tile. Null for any other. */
internal val LocalDSWholeImage = staticCompositionLocalOf<Dp?> { null }

/** The shape of a picture inside a component that has a setting for it, such as a Media Tile. Null for the style's own. */
internal val LocalDSImageShape = staticCompositionLocalOf<Shape?> { null }

private val LocalDSSmallCorners = staticCompositionLocalOf { false }

/** Stops the corners of a small Image inside at `sm`, as at the start of a List Item, where a style's own would make it a circle. */
@Composable
fun DSSmallImageCorners(content: @Composable () -> Unit) = CompositionLocalProvider(LocalDSSmallCorners provides true, content = content)

/**
 * A picture with a [placeholder] while it loads or fails. It takes its parent's width; `free` is as tall as the picture is at that
 * width, or fills a place that has a height too, where [fit] says how. The caller loads the picture and says how that went in [state]. Without an [accessibilityLabel] it is decoration.
 */
@Composable
fun DSImage(
    source: Painter?,
    accessibilityLabel: String?,
    modifier: Modifier = Modifier,
    fit: DSImageFit = DSImageFit.cover,
    ratio: DSImageRatio = DSImageRatio.square,
    state: DSImageState = if (source == null) DSImageState.loading else DSImageState.loaded,
    placeholder: DSGlyph = DSGlyph.image,
    look: DSImageLook? = null,
) {
    val style = DSTheme.component("image", look)
    val bare = LocalDSBareImage.current
    val thumbnail = LocalDSThumbnail.current
    val radius = style.radius("radius")
    val picture = source?.takeIf { state == DSImageState.loaded }
    val ownRatio = picture?.intrinsicSize?.takeIf { it.isSpecified && it.width > 0f && it.height > 0f }?.let { it.width / it.height }
    val fills = LocalDSImageFills.current
    val whole = LocalDSWholeImage.current
    val shaped =
        when (ratio.takeUnless { fills || whole != null }) {
            null -> whole?.let { Modifier.height(it) } ?: Modifier.fillMaxHeight()
            DSImageRatio.square -> Modifier.aspectRatio(1f)
            DSImageRatio.wide -> Modifier.aspectRatio(WIDE)
            DSImageRatio.tall -> Modifier.aspectRatio(TALL)
            DSImageRatio.free ->
                if (ownRatio != null) {
                    Modifier.asTallAs(ownRatio)
                } else {
                    Modifier.defaultMinSize(minHeight = DSTheme.size.row * FREE_ROWS)
                }
        }
    val shape =
        LocalDSImageShape.current ?: dsShape(
            when {
                bare -> DSTheme.shape.none
                // A large image radius would make a picture this small a circle.
                thumbnail != null || LocalDSSmallCorners.current -> minOf(radius, DSTheme.shape.sm)
                else -> radius
            },
        )
    LocalDSPictureShape.current?.let { SideEffect { it(shape) } }
    // Wider than it is high, such as a car: one that is shown whole stands on the row itself.
    val isBarePicture = whole != null || picture != null && fit == DSImageFit.contain && thumbnail.isWide
    DSContainer(
        fill = dsFill(if (isBarePicture) "ghost" else "sunken", stroke = if (bare) DSTheme.stroke.none else style.stroke("stroke")),
        shape = shape,
        modifier =
            (if (thumbnail?.set == true) Modifier.size(thumbnail.width, thumbnail.height ?: thumbnail.width).then(modifier) else modifier)
                .clearAndSetSemantics {
                    accessibilityLabel?.let {
                        contentDescription = it
                        role = Role.Image
                        if (state == DSImageState.loading) progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
                    }
                }.then(
                    when {
                        thumbnail == null -> Modifier.fillMaxWidth().then(shaped)
                        thumbnail.height == null -> Modifier.width(thumbnail.width).then(shaped)
                        else -> Modifier.size(thumbnail.width, thumbnail.height)
                    },
                ),
        contentAlignment = Alignment.Center,
        clipContent = true,
    ) {
        when {
            picture != null ->
                Image(
                    painter = picture,
                    contentDescription = null,
                    modifier = Modifier.matchParentSize(),
                    contentScale = if (fit == DSImageFit.cover && whole == null) ContentScale.Crop else ContentScale.Fit,
                )
            state == DSImageState.failed -> DSGlyphMark(DSGlyph.warning, DSTheme.size.iconLg, color = DSTheme.colors.dangerText)
            else -> {
                val pulse = rememberPulse()
                DSGlyphMark(
                    glyph = placeholder,
                    size = DSTheme.size.iconLg,
                    modifier = Modifier.graphicsLayer { alpha = pulse.value },
                    color = DSTheme.colors.textMuted,
                )
            }
        }
    }
}

/** As tall as a picture of this [ratio] is at the width of its place, or as its place where that sets the height. */
private fun Modifier.asTallAs(ratio: Float): Modifier =
    layout { measurable, constraints ->
        val size = constraints.forFreeImage(ratio)
        val picture = measurable.measure(size)
        layout(picture.width, picture.height) { picture.place(0, 0) }
    }

internal fun Constraints.forFreeImage(ratio: Float): Constraints =
    when {
        hasFixedHeight && hasBoundedWidth -> Constraints.fixed(maxWidth, maxHeight)
        hasBoundedWidth -> Constraints.fixed(maxWidth, (maxWidth / ratio).roundToInt())
        hasBoundedHeight -> Constraints.fixed((maxHeight * ratio).roundToInt(), maxHeight)
        else -> this
    }

private val DSThumbnail?.isWide: Boolean get() = this?.height != null && width > height

private const val WIDE = 16f / 9f
private const val TALL = 3f / 4f

/** Height of a `free` image with no picture to take a ratio from, in rows. */
private const val FREE_ROWS = 2
