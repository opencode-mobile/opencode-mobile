package dev.opencode.designsystem.components.inputs

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.dsContainer
import dev.opencode.designsystem.draw.dsDisabled
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.dsTouchTarget
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSTypeRole
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

enum class DSSegmentedControlWidth { hug, fill }

enum class DSSegmentedControlContent { label, icon }

/** One segment. The label is also the screen reader name when the control shows icons. */
@Immutable
data class DSSegment(
    val label: String,
    val glyph: DSGlyph? = null,
)

/** Picks one of two to five views or modes. All segments are as wide as the widest. */
@Composable
fun DSSegmentedControl(
    segments: List<DSSegment>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    width: DSSegmentedControlWidth = DSSegmentedControlWidth.hug,
    content: DSSegmentedControlContent = DSSegmentedControlContent.label,
    enabled: Boolean = true,
    accessibilityLabel: String? = null,
) {
    val style = DSTheme.component("segmentedControl")
    val colors = DSTheme.colors
    val press = rememberInputPress(enabled)
    val stroke = style.stroke("stroke")
    val track = style.option("track")
    val indicator = style.option("indicator")
    val line =
        when (track) {
            "none" -> DSTheme.stroke.none
            "outline" -> maxOf(stroke, DSTheme.stroke.thin)
            else -> stroke
        }
    // Solid segments in an outlined track fill it edge to edge and share their lines, like the cells of a table row.
    val cells = track == "outline" && indicator == "solid"
    val inset = if (cells || track == "none" || indicator == "underline") DSTheme.space.none else DSTheme.space.xxs
    val look =
        SegmentLook(
            fill = segmentFill(indicator, stroke),
            radius = if (indicator == "underline") 0.dp else (style.radius("radius") - line - inset).coerceAtLeast(0.dp),
            raised = indicator == "raised",
            underline = indicator == "underline",
            cellLine = if (cells) line else 0.dp,
            text = style.text("text"),
        )
    val trackFill =
        DSFill(
            background = if (track == "sunken") colors.surfaceSunken else Color.Transparent,
            content = colors.text,
            border = if (track == "outline") colors.borderStrong else colors.border,
            borderWidth = line,
        )
    val fill = width == DSSegmentedControlWidth.fill
    Row(
        modifier =
            modifier
                .inputLabel(accessibilityLabel)
                .then(if (fill) Modifier.fillMaxWidth() else Modifier)
                .dsTouchTarget()
                .dsDisabled(!press.enabled)
                .dsContainer(trackFill, style.shape("radius"))
                .defaultMinSize(minHeight = style.size("height"))
                .padding(line + inset)
                .then(if (fill) Modifier else Modifier.width(IntrinsicSize.Max))
                .height(IntrinsicSize.Min)
                .selectableGroup(),
    ) {
        segments.forEachIndexed { index, segment ->
            // The control dims as one, so its segments only stop taking input.
            ForcedStateFor(index == 1) {
                Segment(
                    segment = segment,
                    look = look,
                    chosen = index == selected,
                    takesInput = press.takesInput,
                    first = index == 0,
                    last = index == segments.lastIndex,
                    icon = content == DSSegmentedControlContent.icon,
                ) { onSelect(index) }
            }
        }
    }
}

@Immutable
private class SegmentLook(
    val fill: DSFill,
    val radius: Dp,
    val raised: Boolean,
    val underline: Boolean,
    /** Width of the line between cells; 0 when segments stand apart. */
    val cellLine: Dp,
    val text: DSTypeRole,
)

@Composable
private fun segmentFill(
    indicator: String,
    stroke: Dp,
): DSFill =
    when (indicator) {
        "solid" -> dsFill("solid", DSTone.primary)
        "outline" -> dsFill("outline", DSTone.primary, stroke)
        "underline" -> dsFill("ghost")
        else -> dsFill("raised", stroke = stroke)
    }

@Composable
private fun RowScope.Segment(
    segment: DSSegment,
    look: SegmentLook,
    chosen: Boolean,
    takesInput: Boolean,
    first: Boolean,
    last: Boolean,
    icon: Boolean,
    onSelect: () -> Unit,
) {
    val colors = DSTheme.colors
    val press = rememberDSPress(busy = !takesInput)
    val round = dsShape(look.radius)
    val square = CornerSize(0.dp)
    val shape =
        if (look.cellLine == 0.dp) {
            round
        } else {
            round.copy(
                topStart = if (first) round.topStart else square,
                bottomStart = if (first) round.bottomStart else square,
                topEnd = if (last) round.topEnd else square,
                bottomEnd = if (last) round.bottomEnd else square,
            )
        }
    val fill = if (chosen) look.fill else dsFill("ghost").copy(content = colors.textMuted)
    val elevation = if (chosen && look.raised) DSTheme.elevation.low else DSTheme.elevation.none
    val divider = if (first) 0.dp else look.cellLine
    val bar = if (chosen && look.underline) DSTheme.stroke.thick else 0.dp
    val name = if (icon) Modifier.semantics { contentDescription = segment.label } else Modifier
    Box(
        modifier =
            Modifier
                .weight(1f)
                .zIndex(if (press.focused) 1f else 0f)
                .semantics { selected = chosen }
                .then(name)
                .innerPressable(press, onSelect, shape, elevation, Role.RadioButton)
                .drawWithContent {
                    drawContent()
                    val start = divider.toPx()
                    val left = if (layoutDirection == LayoutDirection.Rtl) size.width - start else 0f
                    if (start > 0f) drawRect(colors.borderStrong, Offset(left, 0f), Size(start, size.height))
                    val height = bar.toPx()
                    if (height > 0f) drawRect(colors.primary, Offset(0f, size.height - height), Size(size.width, height))
                }.dsContainer(fill, shape, elevation, press)
                .fillMaxHeight()
                .defaultMinSize(minWidth = DSTheme.size.touch)
                .padding(start = divider)
                .padding(horizontal = DSTheme.space.md, vertical = DSTheme.space.xxs),
        contentAlignment = Alignment.Center,
    ) {
        if (icon && segment.glyph != null) {
            DSGlyphMark(segment.glyph, DSTheme.size.iconMd, color = fill.content)
        } else {
            DSLabel(segment.label, look.text, color = fill.content, align = TextAlign.Center)
        }
    }
}
