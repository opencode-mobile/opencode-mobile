package dev.opencode.designsystem.components.lists

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import dev.opencode.designsystem.R
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor
import dev.opencode.designsystem.theme.dsShape
import java.text.NumberFormat
import kotlin.math.roundToInt

enum class DSStepListAxis { vertical, horizontal }

/** Where one step stands; the names are the catalogue's states. */
enum class DSStepState { done, current, upcoming, failed }

/** One step. The [body] shows in a vertical list only. */
@Immutable
data class DSStep(
    val title: String,
    val state: DSStepState,
    val body: String? = null,
)

/** Steps in order. The colour of the line after a step says whether that step is done. */
@Composable
fun DSStepList(
    steps: List<DSStep>,
    modifier: Modifier = Modifier,
    axis: DSStepListAxis = DSStepListAxis.vertical,
) {
    when (axis) {
        DSStepListAxis.vertical ->
            Column(modifier.semantics { collectionInfo = CollectionInfo(steps.size, 1) }) {
                steps.forEachIndexed { index, step -> VerticalStep(step, index, last = index == steps.lastIndex) }
            }
        DSStepListAxis.horizontal ->
            Row(
                modifier = modifier.fillMaxWidth().semantics { collectionInfo = CollectionInfo(1, steps.size) },
                horizontalArrangement = Arrangement.spacedBy(DSTheme.space.xs),
            ) {
                steps.forEachIndexed { index, step ->
                    HorizontalStep(step, index, last = index == steps.lastIndex, Modifier.weight(1f))
                }
            }
    }
}

@Composable
private fun VerticalStep(
    step: DSStep,
    index: Int,
    last: Boolean,
) {
    val dot = DSTheme.component("stepList").option("marker") == "dot"
    // A dot is shorter than the title's first line, so it moves down to that line's middle.
    val railTop = if (dot) DSTheme.space.xs else DSTheme.space.none
    Row(
        modifier = Modifier.height(IntrinsicSize.Min).stepSemantics(step.state, row = index, column = 0),
        horizontalArrangement = Arrangement.spacedBy(DSTheme.space.md),
    ) {
        Column(
            modifier = Modifier.fillMaxHeight().padding(top = railTop),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(DSTheme.space.xs),
        ) {
            Marker(step.state, index)
            if (!last) Connector(step.state, DSStepListAxis.vertical, Modifier.weight(1f))
        }
        Column(Modifier.weight(1f, fill = false).padding(bottom = if (last) DSTheme.space.none else DSTheme.space.lg)) {
            DSLabel(step.title, DSTheme.type.bodyStrong, color = titleColor(step.state))
            step.body?.let { DSLabel(it, DSTheme.type.caption, color = DSTheme.colors.textMuted) }
        }
    }
}

@Composable
private fun HorizontalStep(
    step: DSStep,
    index: Int,
    last: Boolean,
    modifier: Modifier,
) {
    Column(
        modifier = modifier.stepSemantics(step.state, row = 0, column = index),
        verticalArrangement = Arrangement.spacedBy(DSTheme.space.sm),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(DSTheme.space.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Marker(step.state, index)
            if (!last) Connector(step.state, DSStepListAxis.horizontal, Modifier.weight(1f))
        }
        DSLabel(step.title, DSTheme.type.label, color = titleColor(step.state))
    }
}

/** Each step is read as one: its texts, its place and its state. */
@Composable
private fun Modifier.stepSemantics(
    state: DSStepState,
    row: Int,
    column: Int,
): Modifier {
    val description =
        stringResource(
            when (state) {
                DSStepState.done -> R.string.ds_step_done
                DSStepState.current -> R.string.ds_step_current
                DSStepState.upcoming -> R.string.ds_step_upcoming
                DSStepState.failed -> R.string.ds_step_failed
            },
        )
    return semantics(mergeDescendants = true) {
        stateDescription = description
        collectionItemInfo = CollectionItemInfo(row, 1, column, 1)
    }
}

@Composable
private fun titleColor(state: DSStepState): Color =
    when (state) {
        DSStepState.upcoming -> DSTheme.colors.textMuted
        DSStepState.failed -> DSTheme.colors.danger
        DSStepState.done, DSStepState.current -> DSTheme.colors.text
    }

@Composable
private fun Marker(
    state: DSStepState,
    index: Int,
) {
    val style = DSTheme.component("stepList")
    val kind = style.option("marker")
    val side = if (kind == "dot") DSTheme.space.md else DSTheme.size.iconMd + DSTheme.space.sm
    DSContainer(
        fill = markerFill(state, style.stroke("stroke")),
        shape = dsShape(DSTheme.shape.full),
        // The list says the place and the state in words.
        modifier = Modifier.sizeIn(minWidth = side, minHeight = side).clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        when (kind) {
            "number" -> DSLabel(NumberFormat.getIntegerInstance().format(index + 1), DSTheme.type.labelSmall, maxLines = 1)
            "icon" -> MarkerIcon(state)
        }
    }
}

@Composable
private fun MarkerIcon(state: DSStepState) {
    when (state) {
        DSStepState.done -> DSGlyphMark(DSGlyph.check, DSTheme.size.iconSm)
        DSStepState.failed -> DSGlyphMark(DSGlyph.close, DSTheme.size.iconSm)
        DSStepState.current ->
            Box(Modifier.size(DSTheme.space.sm).background(LocalDSContentColor.current, dsShape(DSTheme.shape.full)))
        DSStepState.upcoming -> Unit
    }
}

@Composable
private fun markerFill(
    state: DSStepState,
    stroke: Dp,
): DSFill =
    when (state) {
        // Inverse, not primary: a theme may use one colour for primary and accent.
        DSStepState.done -> dsFill("inverse", stroke = stroke).let { it.copy(border = it.background) }
        DSStepState.current -> dsFill("solid", DSTone.accent, stroke)
        DSStepState.upcoming -> dsFill("outline", stroke = stroke).copy(content = DSTheme.colors.textMuted)
        DSStepState.failed -> dsFill("solid", DSTone.danger, stroke)
    }

/** The line from one marker to the next. */
@Composable
private fun Connector(
    state: DSStepState,
    axis: DSStepListAxis,
    modifier: Modifier,
) {
    val style = DSTheme.component("stepList")
    val kind = style.option("connector")
    val stroke = style.stroke("stroke")
    val color = if (state == DSStepState.done) DSTheme.colors.surfaceInverse else DSTheme.colors.borderStrong
    val vertical = axis == DSStepListAxis.vertical
    Spacer(
        modifier.then(if (vertical) Modifier.width(stroke) else Modifier.height(stroke)).drawBehind {
            val width = if (vertical) size.width else size.height
            if (kind == "none" || width <= 0f) return@drawBehind
            drawLine(
                color = color,
                start = if (vertical) Offset(width / 2, 0f) else Offset(0f, width / 2),
                end = if (vertical) Offset(width / 2, size.height) else Offset(size.width, width / 2),
                strokeWidth = width,
                pathEffect = if (kind == "dashed") dashes(maxOf(size.width, size.height), width) else null,
            )
        },
    )
}

/** Dashes that start and end the line whole: the gaps stretch to fit. */
private fun dashes(
    length: Float,
    width: Float,
): PathEffect? {
    val dash = width * DASH
    val count = ((length + width * GAP) / (dash + width * GAP)).roundToInt()
    if (count < 2) return null
    return PathEffect.dashPathEffect(floatArrayOf(dash, (length - count * dash) / (count - 1)))
}

// In line widths.
private const val DASH = 2f
private const val GAP = 1.5f
