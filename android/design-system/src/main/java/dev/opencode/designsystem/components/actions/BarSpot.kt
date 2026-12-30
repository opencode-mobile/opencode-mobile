package dev.opencode.designsystem.components.actions

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.spec.DSGlyph

/** Where a labelled button stands in a Top Bar or at the end of a field, or null outside of both. */
internal val LocalDSBarSpot = staticCompositionLocalOf<BarSpot?> { null }

/**
 * The bar's [labels], a button's [order] in it, how tall it is there (null for its own height) and how large a glyph alone is. In a
 * field a button is as tall as [most], or less.
 */
internal data class BarSpot(
    val labels: BarLabels,
    val order: Int,
    val height: Dp?,
    val glyphSize: Dp,
    val most: Dp? = null,
) {
    val isField: Boolean get() = most != null
}

/** The labels of a Top Bar's buttons. Those with a glyph can give way to it. The bar decides while it measures. */
internal class BarLabels {
    private val all = mutableListOf<BarLabel>()

    val isEmpty get() = all.isEmpty()

    /** Whether a button has a label that cannot give way. */
    val anyFixed get() = all.any { !it.gives }

    /** Whether a button shows its glyph alone. */
    val anyDropped get() = all.any { it.dropped }

    /** Whether a button still shows its label. */
    val anyLeft get() = all.any { !it.dropped }

    fun add(label: BarLabel) {
        all += label
    }

    fun remove(label: BarLabel) {
        all -= label
    }

    /** Drops as many labels as it takes for buttons that are now [width] wide to fit in [room], and gives back the others. */
    fun fit(
        width: Int,
        room: Int,
    ) {
        val inOrder = all.filter { it.gives }.sortedBy { it.order }
        val whole = width + inOrder.filter { it.dropped }.sumOf { it.saving }
        val dropped = droppedLabels(whole, room, inOrder.map { it.saving }, inOrder.map { it.primary })
        inOrder.forEachIndexed { index, label -> label.dropped = index in dropped }
    }
}

internal class BarLabel(
    val order: Int,
) {
    var primary = false

    /** False for a button without a glyph, which keeps its label. */
    var gives = true

    /** How much narrower the button is without its label. */
    var saving = 0
    var dropped by mutableStateOf(false)
}

/**
 * Which buttons of a bar lose their label so that a line [width] wide fits in [room]: from the end, the `primary` ones last.
 * [savings] says how much narrower each gets.
 */
internal fun droppedLabels(
    width: Int,
    room: Int,
    savings: List<Int>,
    primary: List<Boolean>,
): Set<Int> {
    val dropped = mutableSetOf<Int>()
    var left = width
    for (index in savings.indices.reversed().sortedBy { primary[it] }) {
        if (left <= room) break
        dropped += index
        left -= savings[index]
    }
    return dropped
}

/**
 * The [content] of a button in a Top Bar, or only its [glyph] in a square of [side] when the bar has no room for the label.
 * The label is then not drawn but still read out. Without a glyph the label stays.
 */
@Composable
internal fun GivingWay(
    spot: BarSpot,
    glyph: DSGlyph?,
    side: Dp,
    primary: Boolean,
    content: @Composable () -> Unit,
) {
    val label = remember(spot.labels, spot.order) { BarLabel(spot.order) }
    SideEffect {
        label.primary = primary
        label.gives = glyph != null
        if (glyph == null) label.dropped = false
    }
    DisposableEffect(spot.labels, label) {
        spot.labels.add(label)
        onDispose { spot.labels.remove(label) }
    }
    Layout(
        contents =
            listOf(
                { Box(Modifier.drawWithContent { if (!label.dropped) drawContent() }) { content() } },
                { glyph?.let { DSGlyphMark(it, spot.glyphSize, Modifier.drawWithContent { if (label.dropped) drawContent() }) } },
            ),
    ) { (whole, alone), constraints ->
        val short = side.roundToPx()
        val full = whole.first().maxIntrinsicWidth(Constraints.Infinity)
        label.saving = (full - short).coerceAtLeast(0)
        val mark = alone.firstOrNull()?.measure(Constraints())
        val words = whole.first().measure(if (label.dropped) Constraints() else constraints)
        val width = if (label.dropped) short else words.width
        val height = if (label.dropped) short else words.height
        layout(width, height) {
            words.place((width - words.width) / 2, (height - words.height) / 2)
            mark?.place((width - mark.width) / 2, (height - mark.height) / 2)
        }
    }
}
