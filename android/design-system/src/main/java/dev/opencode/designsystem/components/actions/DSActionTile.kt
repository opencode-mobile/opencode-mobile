package dev.opencode.designsystem.components.actions

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.MultiContentMeasurePolicy
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.layout.LocalDSToEdge
import dev.opencode.designsystem.components.primitives.DSIconFill
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSPress
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.LocalDSOverPage
import dev.opencode.designsystem.draw.LocalDSThing
import dev.opencode.designsystem.draw.OnFill
import dev.opencode.designsystem.draw.dsDisabled
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.dsFocusRing
import dev.opencode.designsystem.draw.dsPointer
import dev.opencode.designsystem.draw.dsRingOverTouch
import dev.opencode.designsystem.draw.dsShadow
import dev.opencode.designsystem.draw.focusRingRoom
import dev.opencode.designsystem.draw.focusShape
import dev.opencode.designsystem.draw.overPage
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.draw.ringLiesInside
import dev.opencode.designsystem.spec.DSElevation
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSTypeRole
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor
import dev.opencode.designsystem.theme.LocalDSStrongTitles
import dev.opencode.designsystem.theme.dsShape

enum class DSActionTileLayout { stacked, inline }

/**
 * A tile with an icon and a label, used in grids of actions. It takes its parent's width. In the `inline` [layout] a [source]
 * picture takes the glyph's place: flush with the tile's start, top and bottom, beside a label of up to two lines.
 *
 * [trailing] is one part at the end of an `inline` tile: a `DSIcon`, or a compact `DSButton` or a `DSIconButton`, which is pressed by itself. It
 * goes below the words when they would get too narrow.
 *
 * [badge] stands in the top corner at the end of a `stacked` tile, for a `DSBadge`, and a selected tile shows its check mark there instead.
 * A screen reader does not hear it: say it in [accessibilityLabel], which takes the place of [label] and [caption]. [labelMaxLines]
 * cuts the label with an ellipsis; without it a label takes the lines it needs, or two beside a picture.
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
    labelMaxLines: Int? = null,
    badge: (@Composable () -> Unit)? = null,
    accessibilityLabel: String? = null,
    /** What a screen reader calls it, or null for nothing. */
    role: Role? = Role.Button,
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
    val quiet = style.option("disabledLook") == "quiet"
    val weak = quiet && !enabled
    // What stands on the tile gets weaker by itself, so that the ground does not: all of it as one, or, without a ground, part by part.
    val strength = if (weak) style.sizeBetween("disabled")?.value ?: 1f else 1f
    val onGround = style.option("press") == "ground"
    val named = if (accessibilityLabel == null) Modifier else Modifier.semantics { contentDescription = accessibilityLabel }
    val atTop = layout == DSActionTileLayout.stacked && style.sizeBetween("minHeight") != null
    TileBox(
        onClick = onClick,
        fill = fill,
        shape = dsShape(style.sizeBetween("radius") ?: style.radius("radius")),
        modifier =
            modifier
                .fillMaxWidth()
                .then(if (selected) Modifier.semantics { this.selected = true } else Modifier)
                .then(named),
        elevation = style.elevation("elevation"),
        press = rememberDSPress(enabled),
        // Glyphs in one row of a Grid stand in one line where the style says how high a tile is.
        contentAlignment = if (atTop) Alignment.TopStart else Alignment.CenterStart,
        clipContent = picture != null,
        fades = !quiet,
        contentStrength = if (onGround) strength else 1f,
        role = role,
    ) {
        val look = style.tileLook(selected, weak, labelMaxLines ?: if (picture != null) PICTURE_LINES else Int.MAX_VALUE)
        val weakened = if (strength < 1f && !onGround) Modifier.alpha(strength) else Modifier
        if (picture != null) {
            PictureTile(picture, label, caption, look, selected, trailing, weakened)
            return@TileBox
        }
        val solid = glyphFill == DSIconFill.solid
        val mark: @Composable () -> Unit = {
            if (glyph != null) DSGlyphMark(glyph, DSTheme.size.iconLg, color = look.glyph, solid = solid)
        }
        when (layout) {
            DSActionTileLayout.stacked -> {
                StackedTile(style, selected, weakened, mark) { Words(label, caption, look) }
                if (badge != null && !selected) {
                    Box(Modifier.align(Alignment.TopEnd).then(weakened).padding(DSTheme.space.md).clearAndSetSemantics {}) { badge() }
                }
            }
            DSActionTileLayout.inline ->
                TileRow(
                    start = DSTheme.space.md,
                    padY = DSTheme.space.md,
                    gap = DSTheme.space.md,
                    selected = selected,
                    trailing = trailing,
                    modifier = weakened,
                    lead = mark,
                ) { Words(label, caption, look) }
        }
    }
}

/** What the words and the glyph of a tile are drawn in. */
@Immutable
internal data class TileLook(
    val text: DSTypeRole,
    val labelLines: Int,
    val glyph: Color,
    val label: Color,
    val caption: Color,
)

/** [weak] is a disabled tile with `disabledLook: quiet`, whose colours are those of `disabledColor`. Call it on the tile's fill. */
@Composable
internal fun DSComponentStyle.tileLook(
    selected: Boolean,
    weak: Boolean,
    labelLines: Int,
): TileLook {
    val colors = DSTheme.colors
    val text = text("labelText")
    val content = LocalDSContentColor.current
    return when {
        !weak -> TileLook(text, labelLines, content, content, if (selected) content else colors.textMuted)
        option("disabledColor") == "muted" -> TileLook(text, labelLines, colors.textMuted, colors.textMuted, colors.textMuted)
        else ->
            TileLook(text, labelLines, colors["glyphMuted"] ?: colors.textMuted, colors.textDisabled, colors.textDisabled)
    }
}

/** The ground of a tile and what a press does to it: `press: auto` is the style's own `state.press`, and `ground` is [GroundBox]. */
@Composable
private fun TileBox(
    onClick: () -> Unit,
    fill: DSFill,
    shape: Shape,
    modifier: Modifier,
    elevation: DSElevation,
    press: DSPress,
    contentAlignment: Alignment,
    clipContent: Boolean,
    fades: Boolean,
    contentStrength: Float,
    role: Role?,
    content: @Composable BoxScope.() -> Unit,
) {
    if (DSTheme.component("actionTile").option("press") == "ground") {
        GroundBox(onClick, fill, shape, modifier, elevation, press, contentAlignment, fades, contentStrength, role, content)
    } else {
        DSPressable(
            onClick = onClick,
            fill = fill,
            shape = shape,
            modifier = modifier,
            elevation = elevation,
            press = press,
            contentAlignment = contentAlignment,
            clipContent = clipContent,
            role = role,
            fades = fades,
            content = content,
        )
    }
}

/**
 * A tile that changes its ground to `surfacePressed` while pressed and shrinks, with the system's ripple over it. The ground is cut to the
 * [shape] and not drawn in it, since the ripple is cut as well: one edge for both.
 */
@Composable
private fun GroundBox(
    onClick: () -> Unit,
    fill: DSFill,
    shape: Shape,
    modifier: Modifier,
    elevation: DSElevation,
    press: DSPress,
    contentAlignment: Alignment,
    fades: Boolean,
    contentStrength: Float,
    role: Role?,
    content: @Composable BoxScope.() -> Unit,
) {
    val style = DSTheme.component("actionTile")
    val colors = DSTheme.colors
    val thing = LocalDSThing.current
    val smallest = style.sizeBetween("pressScale")?.value ?: DSTheme.motion.pressScale
    // One that is only held while its menu is open stands in its own place.
    val scale by animateFloatAsState(
        targetValue = if (press.pressed && thing?.held != true) smallest else 1f,
        animationSpec = style.move("press", tween<Float>(DSTheme.motion.standard, easing = DSTheme.motion.easing)),
        label = "tile press",
    )
    val ground = if (press.pressed) colors["surfacePressed"] ?: colors.surfaceSunken else fill.overPage().background
    val bordered = fill.borderWidth > 0.dp && fill.border != fill.background
    val ringInside = ringLiesInside()
    Box(
        modifier =
            modifier
                .then(thing?.modifier ?: Modifier)
                .focusShape(focusRingRoom(), isControl = press.enabled)
                .scale(scale)
                .dsDisabled(fades && !press.enabled)
                .then(if (ringInside) Modifier else Modifier.dsFocusRing(press.focused, shape))
                .dsShadow(fill.shadow(elevation), shape)
                .clip(shape)
                .background(ground)
                .then(if (bordered) Modifier.border(fill.borderWidth, fill.border, shape) else Modifier)
                // Cut with the ground, and over the ripple.
                .then(if (ringInside) Modifier.dsRingOverTouch(press.focused, shape) else Modifier)
                .dsPointer(press.enabled)
                .clickable(
                    interactionSource = press.interactions,
                    indication = ripple(),
                    enabled = press.enabled,
                    role = role,
                    onClick = onClick,
                ).then(if (contentStrength < 1f) Modifier.alpha(contentStrength) else Modifier),
        contentAlignment = contentAlignment,
    ) {
        OnFill(fill) {
            CompositionLocalProvider(
                LocalDSToEdge provides 0.dp,
                LocalDSOverPage provides false,
                LocalDSThing provides null,
                LocalDSStrongTitles provides false,
            ) { content() }
        }
    }
}

/**
 * The [glyph] over the [words]. In a tile that is higher than both the words stand at its foot, or right below the glyph where the style
 * gives the tile a height of its own.
 */
@Composable
private fun StackedTile(
    style: DSComponentStyle,
    selected: Boolean,
    modifier: Modifier,
    glyph: @Composable () -> Unit,
    words: @Composable () -> Unit,
) {
    val usual = DSTheme.space.md
    val padX = style.sizeBetween("padX") ?: usual
    val least = style.sizeBetween("minHeight")
    Column(
        modifier =
            Modifier
                .defaultMinSize(minHeight = least ?: (DSTheme.size.row * STACKED_ROWS))
                .then(modifier)
                .fillMaxWidth()
                .padding(
                    start = padX,
                    top = style.sizeBetween("padTop") ?: usual,
                    end = padX,
                    bottom = style.sizeBetween("padBottom") ?: usual,
                ),
        verticalArrangement = if (least == null) Arrangement.SpaceBetween else Arrangement.Top,
    ) {
        Row(Modifier.fillMaxWidth().padding(bottom = usual)) {
            glyph()
            Spacer(Modifier.weight(1f))
            if (selected) SelectedMark()
        }
        words()
    }
}

/** The words set the height and the picture follows it, so a tile that a grid makes taller has a taller picture too. */
@Composable
private fun BoxScope.PictureTile(
    picture: Painter,
    label: String,
    caption: String?,
    look: TileLook,
    selected: Boolean,
    trailing: (@Composable () -> Unit)?,
    modifier: Modifier,
) {
    val side = DSTheme.size.touch
    val space = DSTheme.space
    Box(Modifier.matchParentSize().then(modifier)) {
        Image(picture, contentDescription = null, Modifier.width(side).fillMaxHeight(), contentScale = ContentScale.Crop)
    }
    TileRow(start = side + space.sm, padY = space.xs, gap = space.sm, selected = selected, trailing = trailing, modifier = modifier) {
        Words(label, caption, look)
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
    modifier: Modifier = Modifier,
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
        modifier = modifier.fillMaxWidth(),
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
    look: TileLook,
) {
    Column(verticalArrangement = Arrangement.spacedBy(DSTheme.space.xxs)) {
        DSLabel(label, look.text, color = look.label, maxLines = look.labelLines)
        caption?.let { DSLabel(it, DSTheme.type.caption, color = look.caption) }
    }
}

/** The lines of a label beside a picture. */
private const val PICTURE_LINES = 2

/** A stacked tile is at least two rows high. */
private const val STACKED_ROWS = 2
