package dev.opencode.designsystem.components.lists

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainWidth
import dev.opencode.designsystem.draw.DSAskedLayout
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.dsNaturalWidth
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme

enum class DSKeyValueRowLayout { inline, stacked }

/**
 * A label and its value, read as one. Long values wrap. Where the longest words of the two do not fit beside each other, an
 * `inline` value goes under its key.
 */
@Composable
fun DSKeyValueRow(
    key: String,
    value: String,
    modifier: Modifier = Modifier,
    layout: DSKeyValueRowLayout = DSKeyValueRowLayout.inline,
) {
    val style = DSTheme.component("keyValueRow")
    val keyColor = if (style.option("keyColor") == "text") DSTheme.colors.text else DSTheme.colors.textMuted
    val padding =
        if (LocalDSInListGroup.current) {
            Modifier.padding(horizontal = rowInset().content, vertical = DSTheme.component("listItem").space("padY"))
        } else {
            Modifier
        }
    val merged = modifier.semantics(mergeDescendants = true) {}
    when (layout) {
        DSKeyValueRowLayout.inline ->
            InlineRow(key, value, style, keyColor, merged.dsNaturalWidth().fillMaxWidth().then(padding))
        DSKeyValueRowLayout.stacked ->
            Column(
                modifier = merged.fillMaxWidth().then(padding),
                verticalArrangement = Arrangement.spacedBy(DSTheme.space.xxs),
            ) {
                DSLabel(key, style.text("keyText"), color = keyColor)
                DSLabel(value, style.text("valueText"))
            }
    }
}

@Composable
private fun InlineRow(
    key: String,
    value: String,
    style: DSComponentStyle,
    keyColor: Color,
    modifier: Modifier,
) {
    val between = DSTheme.space.lg
    val under = DSTheme.space.xxs
    DSAskedLayout(
        contents =
            listOf(
                { DSLabel(key, style.text("keyText"), color = keyColor) },
                { DSLabel(value, style.text("valueText"), align = TextAlign.End) },
                // Under its key a value starts where that does. Only one of the two is drawn.
                { DSLabel(value, style.text("valueText"), Modifier.clearAndSetSemantics {}) },
            ),
        modifier = modifier,
        narrowest = { (keys, values) -> maxOf(keys.single().minIntrinsicWidth(FREE), values.single().minIntrinsicWidth(FREE)) },
        widest = { (keys, values) ->
            keys.single().maxIntrinsicWidth(FREE) + between.roundToPx() + values.single().maxIntrinsicWidth(FREE)
        },
    ) { (keys, values, valuesUnder), constraints, take ->
        val row = constraints.maxWidth
        val gap = between.roundToPx()
        val most = keyRoom(row, gap, keys.single().minIntrinsicWidth(FREE), values.single().minIntrinsicWidth(FREE))
        if (most == null) {
            val name = take(keys.single(), Constraints(maxWidth = row))
            val said = take(valuesUnder.single(), Constraints(maxWidth = row))
            val top = name.height + under.roundToPx()
            return@DSAskedLayout layout(constraints.constrainWidth(row), top + said.height) {
                name.placeRelative(0, 0)
                said.placeRelative(0, top)
            }
        }
        val name = take(keys.single(), Constraints(maxWidth = most))
        val room = (row - gap - name.width).coerceAtLeast(0)
        val said = take(values.single(), Constraints(minWidth = room, maxWidth = room))
        val base = maxOf(name.base(), said.base())
        val nameTop = base - name.base()
        val saidTop = base - said.base()
        layout(constraints.constrainWidth(row), maxOf(nameTop + name.height, saidTop + said.height)) {
            name.placeRelative(0, nameTop)
            said.placeRelative(row - said.width, saidTop)
        }
    }
}

private const val FREE = Constraints.Infinity

/** Where the first line stands. A label that is only asked for its height does not say. */
private fun Placeable.base(): Int = this[FirstBaseline].takeIf { it != AlignmentLine.Unspecified } ?: 0

/**
 * The most a key may take of a [row], with the longest word of the [key] and of the [value] and the [gap] between them: half of the
 * row, or more where its word needs it, or less where the value's does. Null when the two words do not fit beside each other.
 */
internal fun keyRoom(
    row: Int,
    gap: Int,
    key: Int,
    value: Int,
): Int? {
    val left = row - gap - value
    return if (key > left) null else minOf(maxOf(row / 2, key), left)
}
