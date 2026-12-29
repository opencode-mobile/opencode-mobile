package dev.opencode.designsystem.components.inputs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import dev.opencode.designsystem.components.actions.BarLabels
import dev.opencode.designsystem.components.actions.BarSpot
import dev.opencode.designsystem.components.actions.GlyphRoom
import dev.opencode.designsystem.components.actions.LocalDSBarSpot
import dev.opencode.designsystem.components.actions.LocalDSFieldInk
import dev.opencode.designsystem.components.actions.LocalDSOnBar
import dev.opencode.designsystem.draw.DSAskedLayout
import dev.opencode.designsystem.draw.DSPress
import dev.opencode.designsystem.draw.InField
import dev.opencode.designsystem.draw.LocalDSOverPage
import dev.opencode.designsystem.draw.dsDisabled
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor

/**
 * What stands at the end inside a field: its [content], the width of the [rule] before it, and how much of the field is [taken] by
 * all that is not text, the padding at the start included.
 */
@Immutable
internal class FieldTrailing(
    val rule: Dp,
    val taken: Dp,
    val content: @Composable () -> Unit,
)

/** The room a field's own row leaves for what stands at its end, in pixels. The field finds it while it measures. */
internal class FieldRoom {
    /** From the field's end to the row, or null for the field's padding. */
    var end by mutableStateOf<Int?>(null)

    /** Under the text, when it has a line of its own there. */
    var below by mutableIntStateOf(0)
}

internal val LocalDSFieldRoom = staticCompositionLocalOf<FieldRoom?> { null }

/** The padding of a field's row: [padX] at both sides, with room for what stands at the field's end. */
@Composable
internal fun Modifier.fieldPadding(padX: Dp): Modifier {
    val room = LocalDSFieldRoom.current
    return layout { measurable, constraints ->
        val start = padX.roundToPx()
        val end = room?.end ?: start
        val below = room?.below ?: 0
        val inner = constraints.offset(horizontal = -(start + end))
        val row = measurable.measure(if (below > 0) inner.copy(minHeight = 0) else inner)
        // With a line below, the text stays where it is in a field without one.
        val top = if (below > 0) ((constraints.minHeight - row.height) / 2).coerceAtLeast(0) else 0
        layout(constraints.constrainWidth(row.width + start + end), constraints.constrainHeight(top + row.height + below)) {
            row.placeRelative(start, top)
        }
    }
}

/**
 * The [field] with [trailing] over its end. The text keeps [LEAST_TEXT]: a Button gives up its label for its glyph first, and one
 * without a glyph moves to a line of its own under the text.
 */
@Composable
internal fun TrailingInField(
    trailing: FieldTrailing,
    look: FieldLook,
    press: DSPress,
    field: @Composable () -> Unit,
) {
    val room = remember { FieldRoom() }
    val labels = remember { BarLabels() }
    val space = DSTheme.space
    val most = look.height - space.xs * 2
    val ink = look.ink(DSTheme.colors)
    DSAskedLayout(
        contents =
            listOf(
                { CompositionLocalProvider(LocalDSFieldRoom provides room, content = field) },
                {
                    if (trailing.rule > 0.dp) {
                        Spacer(
                            Modifier
                                .size(trailing.rule, DSTheme.size.iconMd)
                                .dsDisabled(!press.enabled)
                                .background(DSTheme.colors.border),
                        )
                    }
                },
                {
                    // A field held in the focused state does not hold its button in it too.
                    ForcedStateFor(false) {
                        InField {
                            CompositionLocalProvider(
                                LocalDSBarSpot provides
                                    BarSpot(labels, order = 0, height = null, glyphSize = DSTheme.size.iconSm, most = most),
                                LocalDSOnBar provides false,
                                LocalDSOverPage provides false,
                                LocalDSContentColor provides ink.glyph,
                                LocalDSFieldInk provides ink.text.takeIf { look.inverse },
                                content = trailing.content,
                            )
                        }
                    }
                },
            ),
    ) { (fields, rules, ends), constraints, take ->
        val end = ends.firstOrNull()
        val rule = rules.firstOrNull()?.measure(Constraints())
        val gap = space.sm.roundToPx()
        val under = space.xs.roundToPx()
        val bounded = constraints.hasBoundedWidth
        val width = constraints.maxWidth
        val taken = trailing.taken.roundToPx() + LEAST_TEXT.roundToPx()

        // From the field's end to its text, with a part this wide in it.
        fun reserved(part: Int) = edge(end, look, space.xs, labels) + part + gap + if (rule == null) 0 else rule.width + gap
        if (end != null && bounded && !labels.isEmpty && !take.isAsked) {
            labels.fit(taken + reserved(end.maxIntrinsicWidth(Constraints.Infinity)), width)
        }
        val widest = if (bounded) (width - under * 2).coerceAtLeast(0) else width
        val part = end?.let { take(it, Constraints(maxWidth = widest, maxHeight = most.roundToPx())) }
        val isBelow = part != null && bounded && labels.anyFixed && taken + reserved(part.width) > width
        if (!take.isAsked) {
            room.end = if (part == null || isBelow) null else reserved(part.width)
            room.below = if (part != null && isBelow) under + part.height + under else 0
        }
        val body = fields.first().measure(constraints)
        layout(body.width, body.height) {
            body.place(0, 0)
            if (part == null) return@layout
            val x = body.width - edge(end, look, space.xs, labels) - part.width
            part.placeRelative(x, if (isBelow) body.height - under - part.height else (body.height - part.height) / 2)
            if (!isBelow) rule?.placeRelative(x - gap - rule.width, (body.height - rule.height) / 2)
        }
    }
}

/** From the field's end to the part at it: a shape stands [near] the edge, and a bare glyph or word on the field's padding. */
private fun Density.edge(
    part: Measurable?,
    look: FieldLook,
    near: Dp,
    labels: BarLabels,
): Int {
    val own = part?.parentData as? GlyphRoom
    return when {
        own == null -> look.padX
        own.bare -> look.padX - if (labels.anyDropped) own.alone else own.room
        look.underlined -> look.padX
        else -> near
    }.roundToPx()
}

/** The width the text of a field keeps beside what stands at its end. */
private val LEAST_TEXT = 96.dp
