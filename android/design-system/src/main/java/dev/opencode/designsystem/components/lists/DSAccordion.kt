package dev.opencode.designsystem.components.lists

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.dsNaturalWidth
import dev.opencode.designsystem.draw.outset
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor
import dev.opencode.designsystem.theme.dsShape

enum class DSAccordionGroup { single, multiple }

/** One section of a [DSAccordion]. [id] is unique in it. Text without a tone in [content] draws muted. */
@Immutable
class DSAccordionItem(
    val title: String,
    val id: String = title,
    val enabled: Boolean = true,
    val content: @Composable () -> Unit,
)

/** A section whose content is a paragraph. */
fun DSAccordionItem(
    title: String,
    text: String,
    id: String = title,
    enabled: Boolean = true,
): DSAccordionItem = DSAccordionItem(title, id, enabled) { DSLabel(text, DSTheme.type.body) }

/** Sections that open and close by their header, keeping track of which are open. */
@Composable
fun DSAccordion(
    items: List<DSAccordionItem>,
    modifier: Modifier = Modifier,
    group: DSAccordionGroup = DSAccordionGroup.single,
    initiallyExpanded: Set<String> = emptySet(),
) {
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    DSAccordion(items, expanded, { expanded = it }, modifier, group)
}

/** Sections of which the caller keeps the [expanded] ids. In a `single` [group], opening one closes the others. */
@Composable
fun DSAccordion(
    items: List<DSAccordionItem>,
    expanded: Set<String>,
    onExpandedChange: (Set<String>) -> Unit,
    modifier: Modifier = Modifier,
    group: DSAccordionGroup = DSAccordionGroup.single,
) {
    val style = DSTheme.component("accordion")
    val card = style.option("container") == "card"
    val stroke = style.stroke("stroke")
    val radius = style.radius("radius")
    val gap = if (card) DSTheme.space.sm else DSTheme.space.none
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(gap)) {
        if (!card) Line(stroke)
        items.forEach { item ->
            key(item.id) {
                val open = item.id in expanded
                val toggle = { onExpandedChange(expanded.toggled(item.id, group)) }
                if (card) {
                    DSContainer(dsFill("surface", stroke = stroke), dsShape(radius), Modifier.fillMaxWidth()) {
                        val inner = (radius - stroke).coerceAtLeast(0.dp)
                        Section(item, open, toggle, inner, DSRowInset(0.dp, DSTheme.space.lg), Modifier.padding(stroke))
                    }
                } else {
                    // Above the lines, which would cut through the header's focus ring.
                    Section(item, open, toggle, radius, rowInset(), Modifier.zIndex(1f))
                    Line(stroke)
                }
            }
        }
    }
}

/** The open sections after the header of [id] is pressed. */
internal fun Set<String>.toggled(
    id: String,
    group: DSAccordionGroup,
): Set<String> =
    when {
        id in this -> this - id
        group == DSAccordionGroup.single -> setOf(id)
        else -> this + id
    }

@Composable
private fun Line(stroke: Dp) {
    Spacer(Modifier.fillMaxWidth().height(stroke).background(DSTheme.colors.border))
}

@Composable
private fun Section(
    item: DSAccordionItem,
    open: Boolean,
    toggle: () -> Unit,
    headerRadius: Dp,
    inset: DSRowInset,
    modifier: Modifier = Modifier,
) {
    val muted = DSTheme.colors.textMuted
    Column(modifier) {
        DSPressable(
            onClick = toggle,
            fill = dsFill("ghost"),
            shape = dsShape(headerRadius),
            modifier =
                Modifier.outset(start = inset.outset, end = inset.outset).semantics {
                    if (item.enabled) {
                        val act = {
                            toggle()
                            true
                        }
                        if (open) collapse(action = act) else expand(action = act)
                    }
                },
            press = rememberDSPress(enabled = item.enabled),
        ) {
            Row(
                modifier =
                    Modifier
                        .dsNaturalWidth()
                        .fillMaxWidth()
                        .heightIn(min = maxOf(DSTheme.size.row, DSTheme.size.touch))
                        .padding(horizontal = inset.padding, vertical = DSTheme.space.sm),
                horizontalArrangement = Arrangement.spacedBy(DSTheme.space.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DSLabel(item.title, DSTheme.type.bodyStrong, Modifier.weight(1f))
                Indicator(open)
            }
        }
        AnimatedVisibility(
            visible = open,
            enter = expandVertically(DSTheme.motion.standardSpec(), Alignment.Top),
            exit = shrinkVertically(DSTheme.motion.standardSpec(), Alignment.Top),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(start = inset.content, top = DSTheme.space.xs, end = inset.content, bottom = DSTheme.space.lg),
            ) {
                CompositionLocalProvider(LocalDSContentColor provides muted) { item.content() }
            }
        }
    }
}

/** A chevron that turns over, or a plus that becomes a minus. */
@Composable
private fun Indicator(open: Boolean) {
    val color = DSTheme.colors.textMuted
    if (DSTheme.component("accordion").option("indicator") == "plus") {
        DSGlyphMark(if (open) DSGlyph.minus else DSGlyph.plus, DSTheme.size.iconMd, color = color)
    } else {
        val turn = animateFloatAsState(if (open) HALF_TURN else 0f, DSTheme.motion.standardSpec(), label = "indicator")
        DSGlyphMark(
            glyph = DSGlyph.chevronDown,
            size = DSTheme.size.iconMd,
            modifier = Modifier.graphicsLayer { rotationZ = turn.value },
            color = color,
        )
    }
}

private const val HALF_TURN = 180f
