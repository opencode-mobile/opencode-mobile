package dev.opencode.designsystem.playground

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.layout.DSHostedPart
import dev.opencode.designsystem.components.layout.dsPageScroll
import dev.opencode.designsystem.playground.pages.sampleFor
import dev.opencode.designsystem.playground.tool.LocalOnStage
import dev.opencode.designsystem.playground.tool.TOOL_RING_ROOM
import dev.opencode.designsystem.playground.tool.Tool
import dev.opencode.designsystem.playground.tool.ToolLine
import dev.opencode.designsystem.playground.tool.ToolMenu
import dev.opencode.designsystem.playground.tool.ToolRadius
import dev.opencode.designsystem.playground.tool.ToolRow
import dev.opencode.designsystem.playground.tool.ToolText
import dev.opencode.designsystem.playground.tool.ToolType
import dev.opencode.designsystem.playground.tool.toolEdge
import dev.opencode.designsystem.playground.tool.toolSides
import dev.opencode.designsystem.spec.DSComponentSpec
import dev.opencode.designsystem.spec.DSStyle
import dev.opencode.designsystem.theme.DSTheme

/**
 * The same specimens in several styles: the overview, or the variants and states of a component, [first] to begin with. A
 * wide window shows every style in columns, a narrower one two styles that take turns in the same place.
 */
@Composable
internal fun ComparePage(
    first: String?,
    look: PlaygroundLook,
) {
    var picked by rememberSaveable { mutableStateOf(first.orEmpty()) }
    val component = look.library.catalog.component(picked)
    val what: @Composable (Modifier) -> Unit = { modifier ->
        val built =
            look.library.catalog.components
                .filter { sampleFor(it) != null }
        val names = listOf(OVERVIEW) + built.map { it.title }
        ToolMenu(
            name = "What to compare",
            options = names,
            chosen = names.indexOf(component?.title ?: OVERVIEW),
            onChoose = { picked = built.getOrNull(it - 1)?.id.orEmpty() },
            modifier = modifier,
            framed = true,
        )
    }
    val styles = look.library.styles.map { it.id }
    var saved by rememberSaveable(stateSaver = CompareChoice.Saver) { mutableStateOf(CompareChoice.start(look.style.id, styles)) }
    val choice = saved.following(look.style.id)
    SideEffect { saved = choice }
    // Both layouts draw from these. Movable content has the same keys for its state wherever it is, so a copy fits both.
    val pages = remember(picked) { ComparedPages { movableContentOf<DSComponentSpec?> { Compared(it) } } }
    val scroll = rememberScrollState()
    val keeper = rememberScrollKeeper(scroll, "${choice.shown} ${look.key}", width = true)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= WIDE) {
            val columns = pages.all(styles, choice.shown)
            CompareColumns(look, scroll, maxWidth, what) { style ->
                CompositionLocalProvider(LocalScrollKeeper provides keeper.takeIf { style.id == choice.shown }) {
                    columns.getValue(style.id).Drawn(component)
                }
            }
        } else {
            val page = pages.one(choice.shown)
            CompareTwo(choice, { saved = it }, look, scroll, what) {
                CompositionLocalProvider(LocalScrollKeeper provides keeper) { page.Drawn(component) }
            }
        }
    }
}

@Composable
private fun ComparedPage<@Composable (DSComponentSpec?) -> Unit>.Drawn(component: DSComponentSpec?) =
    CompositionLocalProvider(LocalSaveableStateRegistry provides registry) { content(component) }

@Composable
private fun Compared(component: DSComponentSpec?) {
    val sample = component?.let(::sampleFor)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(24.dp)) {
        if (component == null || sample == null) {
            Overview()
        } else {
            VariantsSection(component, sample)
            StatesSection(component, sample)
        }
    }
}

/** A and B in one place. Both are the same page, so what a person did in one is there in the other. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompareTwo(
    choice: CompareChoice,
    onChoice: (CompareChoice) -> Unit,
    look: PlaygroundLook,
    scroll: ScrollState,
    what: @Composable (Modifier) -> Unit,
    page: @Composable () -> Unit,
) {
    val styles = look.library.styles
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.toolSides().padding(vertical = 12.dp), Arrangement.spacedBy(12.dp)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                StyleSelect("A", styles, choice.a) { onChoice(choice.pickA(it)) }
                StyleSelect("B", styles, choice.b) { onChoice(choice.pickB(it)) }
                ToolRow(gap = 8.dp) {
                    ToolText("Show", color = Tool.colors.faint)
                    what(Modifier.widthIn(max = 180.dp))
                }
            }
            LookTrack(
                label = "Style shown",
                look = look,
                styles = listOf(choice.a, choice.b).map(look.library::style),
                chosen = if (choice.showsB) 1 else 0,
                onChoose = { onChoice(choice.copy(showsB = it == 1)) },
                modifier = Modifier.fillMaxWidth(),
                themeBelow = Tool.hasLargeText,
            )
        }
        val shown = look.library.style(choice.shown)
        DSTheme(shown, look.theme(shown).id, look.dark) {
            CompositionLocalProvider(LocalOnStage provides true) {
                ToolLine()
                DSHostedPart(
                    Modifier.fillMaxSize().dsPageScroll(scroll, edge = TOOL_RING_ROOM),
                    side = 16.dp,
                    vertical = 24.dp,
                    content = page,
                )
            }
        }
    }
}

@Composable
private fun StyleSelect(
    letter: String,
    styles: List<DSStyle>,
    value: String,
    onPick: (String) -> Unit,
) = ToolRow(gap = 8.dp) {
    ToolText(letter, color = Tool.colors.faint)
    ToolMenu("Style $letter", styles.map { it.name }, styles.indexOfFirst { it.id == value }, { onPick(styles[it].id) }, framed = true)
}

/** Every style, each on a stage of its own with a state of its own. The names stay at the top while the stages scroll. */
@Composable
private fun CompareColumns(
    look: PlaygroundLook,
    scroll: ScrollState,
    window: Dp,
    what: @Composable (Modifier) -> Unit,
    page: @Composable (DSStyle) -> Unit,
) {
    val styles = look.library.styles
    val margin = Tool.margin
    val column = maxOf(COLUMN, (window - margin * 2 - COLUMN_GAP * (styles.size - 1)) / styles.size)
    Column(Modifier.fillMaxSize()) {
        ToolRow(Modifier.toolSides().padding(top = 16.dp, bottom = 8.dp), gap = 8.dp) {
            ToolText("Show", color = Tool.colors.faint)
            what(Modifier)
        }
        Column(Modifier.weight(1f).horizontalScroll(rememberScrollState()).padding(horizontal = margin)) {
            Row(Modifier.height(IntrinsicSize.Max), Arrangement.spacedBy(COLUMN_GAP), Alignment.CenterVertically) {
                styles.forEach { ColumnHead(it, look, Modifier.width(column)) }
            }
            val shape = RoundedCornerShape(ToolRadius.stage)

            @Composable
            fun Each(part: @Composable (DSStyle) -> Unit) = styles.forEach { DSTheme(it, look.theme(it).id, look.dark) { part(it) } }
            AsTallAsTheTallest(
                fills = { Each { Box(Modifier.background(DSTheme.colors.bg, shape)) } },
                pages = {
                    Each { style ->
                        CompositionLocalProvider(LocalOnStage provides true) {
                            DSHostedPart(Modifier.clip(shape), side = 24.dp, vertical = 24.dp) { page(style) }
                        }
                    }
                },
                edges = { Each { Box(Modifier.toolEdge(shape)) } },
                width = column,
                modifier =
                    Modifier
                        .weight(1f)
                        .dsPageScroll(scroll, edge = TOOL_RING_ROOM)
                        .padding(top = 4.dp, bottom = 32.dp),
            )
        }
    }
}

/**
 * [pages] side by side, each of this [width], and under and over each one its fill and its edge, which reach down to the end of the
 * tallest. A row that asks how tall a page will be cannot hold the system's calendar, which does not know.
 */
@Composable
private fun AsTallAsTheTallest(
    fills: @Composable () -> Unit,
    pages: @Composable () -> Unit,
    edges: @Composable () -> Unit,
    width: Dp,
    modifier: Modifier,
) = Layout(listOf(fills, pages, edges), modifier) { (under, inside, over), limits ->
    val wide = width.roundToPx()
    val step = wide + COLUMN_GAP.roundToPx()
    val drawn = inside.map { it.measure(Constraints.fixedWidth(wide)) }
    val tall = maxOf(limits.minHeight, drawn.maxOf { it.height })
    val whole = Constraints.fixed(wide, tall)
    val parts = listOf(under.map { it.measure(whole) }, drawn, over.map { it.measure(whole) })
    layout(step * drawn.size - COLUMN_GAP.roundToPx(), tall) {
        parts.forEach { part -> part.forEachIndexed { index, it -> it.placeRelative(step * index, 0) } }
    }
}

/** The name of a style over its column, and the choice of its themes where it has several. */
@Composable
internal fun ColumnHead(
    style: DSStyle,
    look: PlaygroundLook,
    modifier: Modifier = Modifier,
) = ToolRow(modifier.heightIn(min = 44.dp), gap = 4.dp) {
    ToolText(style.name, style = ToolType.strong)
    if (style.themes.size > 1) {
        val choose = { index: Int -> look.onTheme(style.id, style.themes[index].id) }
        ToolMenu("${style.name} theme", style.themes.map { it.name }, style.themes.indexOf(look.theme(style)), choose)
    }
}

private const val OVERVIEW = "Overview"

/** From this width every style gets a column. */
private val WIDE = 700.dp
private val COLUMN = 280.dp
private val COLUMN_GAP = 16.dp
