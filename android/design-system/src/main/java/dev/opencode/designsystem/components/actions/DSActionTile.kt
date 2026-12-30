package dev.opencode.designsystem.components.actions

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.MultiContentMeasurePolicy
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.primitives.DSIconFill
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor
import dev.opencode.designsystem.theme.dsShape

enum class DSActionTileLayout { stacked, inline }

/**
 * A tile with an icon and a label, used in grids of actions. It takes its parent's width. In the `inline` [layout] a [source]
 * picture takes the glyph's place: flush with the tile's start, top and bottom, beside a label of up to two lines.
 *
 * [trailing] is one part at the end of an `inline` tile: a `DSIcon`, or a compact `DSButton` or a `DSIconButton`, which is pressed by itself. It
 * goes below the words when they would get too narrow.
 */
@Composable
fun DSActionTile(
    glyph: DSGlyph?,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    layout: DSActionTileLayout = DSActionTileLayout.stacked,
    caption: String? = null,
    selected: Boolean = false,
    enabled: Boolean = true,
    glyphFill: DSIconFill = DSIconFill.outline,
    source: Painter? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val style = DSTheme.component("actionTile")
    val stroke = style.stroke("stroke")
    val fill =
        if (selected) {
            dsFill("tonal", DSTone.accent, stroke).copy(border = DSTheme.colors.accentText)
        } else {
            dsFill(style.option("fill"), DSTone.neutral, stroke)
        }
    val picture = source.takeIf { layout == DSActionTileLayout.inline }
    DSPressable(
        onClick = onClick,
        fill = fill,
        shape = dsShape(style.sizeBetween("radius") ?: style.radius("radius")),
        modifier = modifier.fillMaxWidth().then(if (selected) Modifier.semantics { this.selected = true } else Modifier),
        elevation = style.elevation("elevation"),
        press = rememberDSPress(enabled),
        contentAlignment = Alignment.CenterStart,
        clipContent = picture != null,
    ) {
        if (picture != null) {
            PictureTile(picture, label, caption, selected, trailing)
            return@DSPressable
        }
        val inside = Modifier.fillMaxWidth().padding(DSTheme.space.md)
        when (layout) {
            DSActionTileLayout.stacked ->
                Column(
                    modifier = Modifier.defaultMinSize(minHeight = DSTheme.size.row * STACKED_ROWS).then(inside),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(Modifier.fillMaxWidth().padding(bottom = DSTheme.space.md)) {
                        glyph?.let { DSGlyphMark(it, DSTheme.size.iconLg, solid = glyphFill == DSIconFill.solid) }
                        Spacer(Modifier.weight(1f))
                        if (selected) SelectedMark()
                    }
                    Words(label, caption, selected)
                }
            DSActionTileLayout.inline ->
                TileRow(
                    start = DSTheme.space.md,
                    padY = DSTheme.space.md,
                    gap = DSTheme.space.md,
                    selected = selected,
                    trailing = trailing,
                    lead = { glyph?.let { DSGlyphMark(it, DSTheme.size.iconLg, solid = glyphFill == DSIconFill.solid) } },
                ) { Words(label, caption, selected) }
        }
    }
}

/** The words set the height and the picture follows it, so a tile that a grid makes taller has a taller picture too. */
@Composable
private fun BoxScope.PictureTile(
    picture: Painter,
    label: String,
    caption: String?,
    selected: Boolean,
    trailing: (@Composable () -> Unit)?,
) {
    val side = DSTheme.size.touch
    val space = DSTheme.space
    Box(Modifier.matchParentSize()) {
        Image(picture, contentDescription = null, Modifier.width(side).fillMaxHeight(), contentScale = ContentScale.Crop)
    }
    TileRow(start = side + space.sm, padY = space.xs, gap = space.sm, selected = selected, trailing = trailing) {
        Words(label, caption, selected, lines = 2)
    }
}

/**
 * The [lead], the [words], the mark of a [selected] tile and what is [trailing] it. That goes below, at the end, when the words would get
 * less than they need, and the others stay in line with the words. A button with a shape stands closer to the tile's edge than words do.
 */
@Composable
private fun TileRow(
    start: Dp,
    padY: Dp,
    gap: Dp,
    selected: Boolean,
    trailing: (@Composable () -> Unit)?,
    lead: @Composable () -> Unit = {},
    words: @Composable () -> Unit,
) {
    val space = DSTheme.space
    val near = space.xs
    val touch = DSTheme.size.touch
    val quiet = if (selected) LocalDSContentColor.current else DSTheme.colors.textMuted
    Layout(
        contents =
            listOf(
                lead,
                words,
                { if (selected) SelectedMark() },
                {
                    if (trailing != null) {
                        CompositionLocalProvider(
                            LocalDSContentColor provides quiet,
                            LocalDSTileEnd provides touch - near * 2,
                            content = trailing,
                        )
                    }
                },
            ),
        modifier = Modifier.fillMaxWidth(),
        measurePolicy = TilePolicy(start, padY, gap, padEnd = space.md, near = near, under = space.sm, touch = touch),
    )
}

@Immutable
private data class TilePolicy(
    val start: Dp,
    val padY: Dp,
    val gap: Dp,
    val padEnd: Dp,
    val near: Dp,
    val under: Dp,
    val touch: Dp,
) : MultiContentMeasurePolicy {
    private fun Density.edge(end: IntrinsicMeasurable?): Int {
        val button = end?.parentData as? GlyphRoom
        return when {
            button == null -> padEnd
            button.bare -> (padEnd - button.room).coerceAtLeast(0.dp)
            else -> near
        }.roundToPx()
    }

    override fun MeasureScope.measure(
        measurables: List<List<Measurable>>,
        constraints: Constraints,
    ): MeasureResult {
        val (leads, texts, marks, ends) = measurables
        // Without a width to fill, the tile hugs its parts.
        val bounded = constraints.hasBoundedWidth
        val between = gap.roundToPx()
        val front = leads.firstOrNull()?.measureOwnWidth()
        val mark = marks.firstOrNull()?.measureOwnWidth()
        val from = start.roundToPx() + if (front == null) 0 else front.width + between
        val taken = from + if (mark == null) 0 else mark.width + between

        val button = ends.firstOrNull()?.parentData as? GlyphRoom
        val edge = edge(ends.firstOrNull())
        val most = if (bounded) (constraints.maxWidth - start.roundToPx() - edge).coerceAtLeast(0) else Constraints.Infinity
        val end = ends.firstOrNull()?.measureOwnWidth(most)
        val least = maxOf(LEAST_WORDS.roundToPx(), texts.first().minIntrinsicWidth(Constraints.Infinity))
        val besideEnd = if (end == null) padEnd.roundToPx() else edge + end.width + between
        val isBelow = end != null && bounded && constraints.maxWidth - taken - besideEnd < least
        val after = taken + if (isBelow) padEnd.roundToPx() else besideEnd
        val text =
            texts.first().measure(
                if (bounded) Constraints.fixedWidth((constraints.maxWidth - after).coerceAtLeast(0)) else Constraints(),
            )
        val width = if (bounded) constraints.maxWidth else after + text.width

        val line = maxOf(text.height, front?.height ?: 0, mark?.height ?: 0)
        val pad = padY.roundToPx()
        val endPad = if (button == null) pad else near.roundToPx()
        val height =
            when {
                end == null -> line + pad * 2
                isBelow -> pad + line + under.roundToPx() + end.height + endPad
                else -> maxOf(line + pad * 2, end.height + endPad * 2)
            }.coerceAtLeast(touch.roundToPx())
        val middle = if (isBelow) pad + line / 2 else height / 2
        return layout(width, height) {
            front?.placeRelative(start.roundToPx(), middle - front.height / 2)
            text.placeRelative(from, middle - text.height / 2)
            mark?.placeRelative(from + text.width + between, middle - mark.height / 2)
            end?.placeRelative(width - edge - end.width, if (isBelow) height - endPad - end.height else middle - end.height / 2)
        }
    }

    /** With what trails the words below them, as it is when the tile is narrow. */
    override fun IntrinsicMeasureScope.minIntrinsicWidth(
        measurables: List<List<IntrinsicMeasurable>>,
        height: Int,
    ): Int {
        val end = measurables[ENDS].firstOrNull()
        val below = if (end == null) 0 else start.roundToPx() + end.ownWidth() + edge(end)
        return maxOf(below, beforeWords(measurables) + measurables[WORDS].first().minIntrinsicWidth(height) + padEnd.roundToPx())
    }

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(
        measurables: List<List<IntrinsicMeasurable>>,
        height: Int,
    ): Int {
        val end = measurables[ENDS].firstOrNull()
        val after = if (end == null) padEnd.roundToPx() else gap.roundToPx() + end.ownWidth() + edge(end)
        return beforeWords(measurables) + measurables[WORDS].first().maxIntrinsicWidth(height) + after
    }

    /** What the padding, the glyph and the mark take on the line of the words. */
    private fun Density.beforeWords(parts: List<List<IntrinsicMeasurable>>) =
        start.roundToPx() + (parts[LEAD] + parts[MARK]).sumOf { it.ownWidth() + gap.roundToPx() }

    private fun IntrinsicMeasurable.ownWidth() = maxIntrinsicWidth(Constraints.Infinity)

    /**
     * Measures a part as wide as it wants to be, up to [most]. While a Grid asks how tall the tile gets, a part without a limit counts
     * as endlessly wide, and one with a limit as wide as that.
     */
    private fun Measurable.measureOwnWidth(most: Int = Constraints.Infinity) =
        measure(Constraints(maxWidth = ownWidth().coerceAtMost(most)))

    private companion object {
        const val LEAD = 0
        const val WORDS = 1
        const val MARK = 2
        const val ENDS = 3
    }
}

/** How tall a button may be at the end of an Action Tile, or null elsewhere. An Icon is small there and says nothing: the tile is the button. */
internal val LocalDSTileEnd = staticCompositionLocalOf<Dp?> { null }

/** What the words of a tile keep beside what stands at its end. */
private val LEAST_WORDS = 96.dp

@Composable
private fun SelectedMark() = DSGlyphMark(DSGlyph.check, DSTheme.size.iconSm)

@Composable
private fun Words(
    label: String,
    caption: String?,
    selected: Boolean,
    modifier: Modifier = Modifier,
    lines: Int = Int.MAX_VALUE,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(DSTheme.space.xxs)) {
        DSLabel(label, DSTheme.type.label, maxLines = lines)
        caption?.let {
            DSLabel(it, DSTheme.type.caption, color = if (selected) LocalDSContentColor.current else DSTheme.colors.textMuted)
        }
    }
}

/** A stacked tile is at least two rows high. */
private const val STACKED_ROWS = 2
