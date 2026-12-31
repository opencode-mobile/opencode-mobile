package dev.opencode.designsystem.components.lists

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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
 * `inline` value goes under its key, or stays beside it and wraps there, as the style says.
 *
 * [keyMaxLines] and [valueMaxLines] cut the two, and with [minScale] they get smaller first, down to that share of their size. In a List
 * Group the row has a List Item's padding, unless [ownPadding] says that its caller has put it into padding already.
 */
@Composable
fun DSKeyValueRow(
    key: String,
    value: String,
    modifier: Modifier = Modifier,
    layout: DSKeyValueRowLayout = DSKeyValueRowLayout.inline,
    keyMaxLines: Int = Int.MAX_VALUE,
    valueMaxLines: Int = Int.MAX_VALUE,
    minScale: Float = 1f,
    ownPadding: Boolean = false,
) {
    val style = DSTheme.component("keyValueRow")
    val keyColor = if (style.option("keyColor") == "text") DSTheme.colors.text else DSTheme.colors.textMuted
    val padding =
        if (LocalDSInListGroup.current && !ownPadding) {
            Modifier.padding(horizontal = rowInset().content, vertical = DSTheme.component("listItem").space("padY"))
        } else {
            Modifier
        }
    val name: @Composable () -> Unit = {
        DSLabel(key, style.text("keyText"), color = keyColor, maxLines = keyMaxLines, minScale = minScale)
    }
    val merged = modifier.semantics(mergeDescendants = true) {}
    when (layout) {
        DSKeyValueRowLayout.inline ->
            InlineRow(name, value, valueMaxLines, minScale, style, merged.dsNaturalWidth().fillMaxWidth().then(padding))
        DSKeyValueRowLayout.stacked -> {
            val type = DSTheme.type[style.option("stackedText")] ?: style.text("valueText")
            // It asks for no more width than its longer text, and fills what stretches it.
            Column(
                modifier = merged.then(padding),
                verticalArrangement = Arrangement.spacedBy(style.sizeBetween("stackedGap") ?: DSTheme.space.xxs),
            ) {
                name()
                DSLabel(value, type, maxLines = valueMaxLines, minScale = minScale)
            }
        }
    }
}

@Composable
private fun InlineRow(
    name: @Composable () -> Unit,
    value: String,
    valueMaxLines: Int,
    minScale: Float,
    style: DSComponentStyle,
    modifier: Modifier,
) {
    val between = style.space("gap")
    val overflow = style.option("inlineOverflow")
    val wraps = overflow != "stack"
    val type = style.text("valueText")
    val under = DSTheme.space.xxs
    DSAskedLayout(
        contents =
            listOf(
                name,
                { DSLabel(value, type, align = TextAlign.End, maxLines = valueMaxLines, minScale = minScale) },
                // Under its key a value starts where that does. Only one of the two is drawn.
                {
                    if (!wraps) DSLabel(value, type, Modifier.clearAndSetSemantics {}, maxLines = valueMaxLines, minScale = minScale)
                },
            ),
        modifier = modifier,
        narrowest = { (keys, values) ->
            val key = keys.single().minIntrinsicWidth(FREE)
            val said = values.single().minIntrinsicWidth(FREE)
            if (wraps) key + between.roundToPx() + said else maxOf(key, said)
        },
        widest = { (keys, values) ->
            keys.single().maxIntrinsicWidth(FREE) + between.roundToPx() + values.single().maxIntrinsicWidth(FREE)
        },
    ) { (keys, values, valuesUnder), constraints, take ->
        val row = constraints.maxWidth
        val gap = between.roundToPx()
        val keyWord = keys.single().minIntrinsicWidth(FREE)
        val valueWord = values.single().minIntrinsicWidth(FREE)
        val most =
            when (overflow) {
                // The key has the room its words ask for, and the value what is left, inside its words if need be.
                "squeeze" -> row
                "wrap" -> wrappedKeyRoom(row, gap, keyWord, valueWord)
                else -> keyRoom(row, gap, keyWord, valueWord)
            }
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
        val said = take(values.single(), Constraints(minWidth = if (wraps) 0 else room, maxWidth = room))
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

/**
 * The most a key may take of a [row] that never puts the value under it: all but the [gap] and the longest word of the [value]. The
 * longest word of the [key] stays whole, even where the value's then does not.
 */
internal fun wrappedKeyRoom(
    row: Int,
    gap: Int,
    key: Int,
    value: Int,
): Int = maxOf(row - gap - value, key).coerceIn(0, row)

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
