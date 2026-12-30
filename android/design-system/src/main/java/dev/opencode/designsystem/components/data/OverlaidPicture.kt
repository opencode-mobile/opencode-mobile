package dev.opencode.designsystem.components.data

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.draw.DSAskedLayout
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.LocalDSPictureShape
import dev.opencode.designsystem.draw.OnPicture
import dev.opencode.designsystem.draw.PicturePill
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.pictureShade
import dev.opencode.designsystem.draw.shade
import dev.opencode.designsystem.theme.DSTheme

/** True for words that did not fit on their picture and stand under it. */
internal val LocalDSMovedOut = staticCompositionLocalOf { false }

/** The four corners of a picture, each with parts that stand beside each other. */
internal class PictureCorners(
    val topStart: (@Composable () -> Unit)? = null,
    val topEnd: (@Composable () -> Unit)? = null,
    val bottomStart: (@Composable () -> Unit)? = null,
    val bottomEnd: (@Composable () -> Unit)? = null,
)

/**
 * A [picture] and what stands on it: a Picture Overlay, and the picture of a Media Header. [words] are drawn on a shade at one edge, or
 * under the picture in the page's own colours when they are too many for it. What is in the [corners] is [padX] from the sides, [padTop]
 * from the top and [padBottom] from the bottom, and the words stand further in.
 *
 * With [onClick] the picture and its words are one button, called [name].
 */
@Composable
internal fun OverlaidPicture(
    picture: @Composable () -> Unit,
    modifier: Modifier,
    dark: Boolean,
    fades: Boolean,
    atTop: Boolean,
    padX: Dp,
    padTop: Dp,
    padBottom: Dp,
    corners: PictureCorners,
    words: (@Composable () -> Unit)?,
    indicator: (@Composable () -> Unit)?,
    onClick: (() -> Unit)? = null,
    name: String? = null,
    /** How far words that are under the picture stand in from its sides. */
    outside: Dp = DSTheme.space.none,
    /** The height at the top that something else stands on, which words keep clear of. */
    topRoom: Dp = DSTheme.space.none,
    /** What the picture runs out into at its lower edge: over [padBottom] under words on it, or over a fade of its own. */
    runsInto: Color? = null,
    /** The shade under the words where it is not the colour of the page. */
    shade: Color? = null,
) {
    var shape by remember { mutableStateOf<Shape>(RectangleShape) }
    val apart = DSTheme.space.sm
    val ending = DSTheme.space.xxl
    val fade = if (fades) DSTheme.space.xxl else DSTheme.space.none
    val mute = if (onClick == null) Modifier else Modifier.clearAndSetSemantics {}
    val slots = listOf(corners.topStart, corners.topEnd, corners.bottomStart, corners.bottomEnd)
    DSAskedLayout(
        contents =
            listOf<@Composable () -> Unit>(
                {
                    CompositionLocalProvider(LocalDSPictureShape provides { shape = it }) {
                        Box(mute.semantics { traversalIndex = 0f }, propagateMinConstraints = true) { picture() }
                    }
                },
                { if (words != null) OnPicture(dark) { Spacer(Modifier.pictureShade(shade ?: DSTheme.colors.shade, fade, atTop)) } },
                { if (words != null) OnPicture(dark) { Box(mute.semantics { traversalIndex = 1f }) { words() } } },
                {
                    if (words != null) {
                        CompositionLocalProvider(LocalDSMovedOut provides true) {
                            Box(mute.semantics { traversalIndex = 1f }) { words() }
                        }
                    }
                },
                {
                    if (onClick != null) {
                        OnPicture(dark) {
                            DSPressable(
                                onClick,
                                dsFill("ghost"),
                                shape,
                                Modifier.semantics {
                                    traversalIndex = 0f
                                    name?.let { contentDescription = it }
                                },
                            ) { Spacer(Modifier.fillMaxSize()) }
                        }
                    }
                },
                { Corner(slots[0], dark, 2f) },
                { Corner(slots[1], dark, 3f, atEnd = true) },
                { Corner(slots[2], dark, 4f) },
                { Corner(slots[3], dark, 5f, atEnd = true) },
                { indicator?.let { OnPicture(dark) { Box(Modifier.semantics { traversalIndex = 6f }) { it() } } } },
                { indicator?.let { OnPicture(dark) { Box(Modifier.semantics { traversalIndex = 6f }) { PicturePill(it) } } } },
                { runsInto?.let { Spacer(Modifier.pictureShade(it, 0.dp, atTop = false, throughout = true)) } },
            ),
        modifier = modifier.semantics { isTraversalGroup = true },
        narrowest = { parts ->
            fun least(part: Int) = parts[part].firstOrNull()?.minIntrinsicWidth(Constraints.Infinity) ?: 0
            val inside = maxOf(least(WORDS), maxOf(least(DOTS), least(PILL)), (CORNERS..CORNERS + 3).maxOf(::least))
            maxOf(least(PICTURE), inside + 2 * padX.roundToPx(), least(UNDER) + 2 * outside.roundToPx())
        },
    ) { parts, constraints, _ ->
        val loose = constraints.copy(minHeight = 0)
        val image = parts[PICTURE].map { it.measure(loose) }
        val width = image.maxOfOrNull { it.width } ?: constraints.minWidth
        val height = image.maxOfOrNull { it.height } ?: 0
        val side = padX.roundToPx()
        val gap = apart.roundToPx()
        val room = (width - 2 * side).coerceAtLeast(0)
        val dots = parts[DOTS].firstOrNull()?.measure(Constraints(maxWidth = room))
        val pill = parts[PILL].firstOrNull()?.measure(Constraints(maxWidth = room))

        fun pair(
            first: Int,
            between: Int,
        ) = listOf(parts[first].firstOrNull(), parts[first + 1].firstOrNull()).let { (start, end) ->
            val wide = listOf(start, end).map { it?.maxIntrinsicWidth(Constraints.Infinity) ?: 0 }
            val (most, other) = cornerWidths(wide[0], wide[1], room, gap, between)
            listOf(start?.measure(Constraints(maxWidth = most)), end?.measure(Constraints(maxWidth = other)))
        }
        val tops = pair(CORNERS, 0)
        val bottoms = pair(CORNERS + 2, maxOf(dots?.width ?: 0, pill?.width ?: 0))
        val inside = parts[WORDS].firstOrNull()?.measure(Constraints(maxWidth = room))
        val places =
            overlayPlaces(
                height = height,
                words = inside?.height ?: 0,
                topRow = maxOf(tops.maxOf { it?.height ?: 0 }, topRoom.roundToPx()),
                bottomRow = maxOf(bottoms.maxOf { it?.height ?: 0 }, if (atTop) pill?.height ?: 0 else dots?.height ?: 0),
                padTop = padTop.roundToPx(),
                padBottom = padBottom.roundToPx(),
                gap = gap,
                atTop = atTop,
            )
        val margin = outside.roundToPx()
        val below =
            if (places.areUnder) {
                parts[UNDER].first().measure(Constraints(maxWidth = (width - 2 * margin).coerceAtLeast(0)))
            } else {
                null
            }
        val all = height + if (below == null) 0 else gap + below.height
        val shadeHeight = (places.shade + fade.roundToPx()).coerceAtMost(maxOf(height, places.shade))
        val under = if (inside == null || places.areUnder) null else parts[SHADE].first().measure(Constraints.fixed(width, shadeHeight))
        val press = parts[PRESS].firstOrNull()?.measure(Constraints.fixed(width, all))
        val corner = shape
        val onIt = inside != null && !places.areUnder
        val foot =
            parts[FOOT].firstOrNull()?.measure(
                Constraints.fixed(width, minOf(height, (if (onIt) padBottom else ending).roundToPx())),
            )
        layout(width, all) {
            image.forEach { it.place(0, 0) }
            under?.placeWithLayer(0, if (atTop) 0 else height - shadeHeight) {
                clip = true
                this.shape = PartOf(corner, height, if (atTop) 0 else height - shadeHeight)
            }
            foot?.place(0, height - foot.height)
            if (!places.areUnder) inside?.placeRelative(side, places.words)
            below?.placeRelative(margin, height + gap)
            press?.place(0, 0)
            val top = padTop.roundToPx()
            val bottom = height - padBottom.roundToPx()
            tops[0]?.placeRelative(side, top)
            tops[1]?.let { it.placeRelative(width - side - it.width, top) }
            bottoms[0]?.let { it.placeRelative(side, bottom - it.height) }
            bottoms[1]?.let { it.placeRelative(width - side - it.width, bottom - it.height) }
            // Dots under words stand on their shade.
            val mark = if (inside != null && !places.areUnder && !atTop) dots else pill
            mark?.let { it.place((width - it.width) / 2, bottom - it.height) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Corner(
    content: (@Composable () -> Unit)?,
    dark: Boolean,
    order: Float,
    atEnd: Boolean = false,
) {
    if (content == null) return
    OnPicture(dark) {
        val gap = DSTheme.space.xs
        FlowRow(
            Modifier.semantics {
                isTraversalGroup = true
                traversalIndex = order
            },
            Arrangement.spacedBy(gap, if (atEnd) Alignment.End else Alignment.Start),
            Arrangement.spacedBy(gap),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) { content() }
    }
}

/** The part of [whole], the shape of something [height] high, that is on a strip which starts at [top]. */
private class PartOf(
    private val whole: Shape,
    private val height: Int,
    private val top: Int,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val outline = whole.createOutline(size.copy(height = height.toFloat()), layoutDirection, density)
        val path =
            Path().apply {
                when (outline) {
                    is Outline.Rectangle -> addRect(outline.rect)
                    is Outline.Rounded -> addRoundRect(outline.roundRect)
                    is Outline.Generic -> addPath(outline.path)
                }
                translate(
                    Offset(0f, -top.toFloat()),
                )
            }
        return Outline.Generic(path)
    }
}

/** Where the words of a picture go: [words] is their top, unless they [areUnder] it, and [shade] how far what is under them reaches. */
internal data class OverlaidPlaces(
    val areUnder: Boolean,
    val words: Int,
    val shade: Int,
)

/**
 * The place of [words] this high on a picture [height] high, past the row of corners at their edge. They go under it when they take more
 * than 60% of it or leave the rows of the corners no room.
 */
internal fun overlayPlaces(
    height: Int,
    words: Int,
    topRow: Int,
    bottomRow: Int,
    padTop: Int,
    padBottom: Int,
    gap: Int,
    atTop: Boolean,
): OverlaidPlaces {
    fun reach(
        row: Int,
        pad: Int,
    ) = if (row > 0) pad + row + gap else pad
    val own = if (atTop) reach(topRow, padTop) else reach(bottomRow, padBottom)
    val other =
        if (atTop) {
            bottomRow.let {
                if (it >
                    0
                ) {
                    reach(it, padBottom)
                } else {
                    0
                }
            }
        } else {
            topRow.let { if (it > 0) reach(it, padTop) else 0 }
        }
    val areUnder = words > 0 && (words > height * MOST_WORDS || own + words + other > height)
    return OverlaidPlaces(areUnder, if (atTop) own else height - own - words, minOf(own + words + gap, height))
}

/**
 * How wide two corners may be: as much as they ask for, clear of what is [between] them. Where they would touch, one that fits in its half
 * stays whole and the other takes the rest.
 */
internal fun cornerWidths(
    start: Int,
    end: Int,
    room: Int,
    gap: Int,
    between: Int = 0,
): Pair<Int, Int> {
    if (between > 0) return ((room - between) / 2 - gap).coerceAtLeast(0).let { it to it }
    if (start == 0 || end == 0 || start + gap + end <= room) return room to room
    val half = ((room - gap) / 2).coerceAtLeast(0)
    return when {
        start <= half -> start to room - gap - start
        end <= half -> room - gap - end to end
        else -> half to half
    }
}

private const val PICTURE = 0
private const val SHADE = 1
private const val WORDS = 2
private const val UNDER = 3
private const val PRESS = 4
private const val CORNERS = 5
private const val DOTS = 9
private const val PILL = 10
private const val FOOT = 11

private const val MOST_WORDS = 0.6f
