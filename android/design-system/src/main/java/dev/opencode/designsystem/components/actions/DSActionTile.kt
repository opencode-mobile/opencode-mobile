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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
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
        shape = style.shape("radius"),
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
        val gap = Arrangement.spacedBy(DSTheme.space.md)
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
                Row(inside, horizontalArrangement = gap, verticalAlignment = Alignment.CenterVertically) {
                    glyph?.let { DSGlyphMark(it, DSTheme.size.iconLg, solid = glyphFill == DSIconFill.solid) }
                    WordsAndEnd(gap, selected, trailing, Modifier.weight(1f)) { Words(label, caption, selected, it) }
                }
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
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = side)
                .padding(start = side + space.sm, end = space.md)
                .padding(vertical = space.xs),
        horizontalArrangement = Arrangement.spacedBy(space.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WordsAndEnd(
            Arrangement.spacedBy(space.sm),
            selected,
            trailing,
            Modifier.weight(1f),
        ) { Words(label, caption, selected, it, lines = 2) }
    }
}

/** The [words], the mark of a [selected] tile and what is [trailing], which goes below when the words would get less than they need. */
@Composable
private fun WordsAndEnd(
    gap: Arrangement.HorizontalOrVertical,
    selected: Boolean,
    trailing: (@Composable () -> Unit)?,
    modifier: Modifier,
    words: @Composable (Modifier) -> Unit,
) {
    val apart = gap.spacing
    val under = DSTheme.space.sm
    val quiet = if (selected) LocalDSContentColor.current else DSTheme.colors.textMuted
    Layout(
        contents =
            listOf(
                {
                    Row(horizontalArrangement = gap, verticalAlignment = Alignment.CenterVertically) {
                        words(Modifier.weight(1f))
                        if (selected) SelectedMark()
                    }
                },
                {
                    if (trailing != null) {
                        CompositionLocalProvider(LocalDSContentColor provides quiet, LocalDSTileEnd provides true, content = trailing)
                    }
                },
            ),
        modifier = modifier,
    ) { (body, ends), constraints ->
        val end = ends.firstOrNull()?.measure(Constraints(maxWidth = constraints.maxWidth))
        val width = constraints.maxWidth
        val least = maxOf(LEAST_WORDS.roundToPx(), body.first().minIntrinsicWidth(Constraints.Infinity))
        val taken = if (end == null) 0 else end.width + apart.roundToPx()
        val isBelow = end != null && width - taken < least
        val text = body.first().measure(Constraints.fixedWidth((if (isBelow) width else width - taken).coerceAtLeast(0)))
        val height =
            when {
                end == null -> text.height
                isBelow -> text.height + under.roundToPx() + end.height
                else -> maxOf(text.height, end.height)
            }
        layout(width, height) {
            text.placeRelative(0, if (isBelow) 0 else (height - text.height) / 2)
            end?.placeRelative(width - end.width, if (isBelow) height - end.height else (height - end.height) / 2)
        }
    }
}

/** True at the end of an Action Tile, where an Icon is small and says nothing, since the tile is the button. */
internal val LocalDSTileEnd = staticCompositionLocalOf { false }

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
