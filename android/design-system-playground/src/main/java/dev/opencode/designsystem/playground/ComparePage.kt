package dev.opencode.designsystem.playground

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import dev.opencode.designsystem.components.layout.DSHostedPart
import dev.opencode.designsystem.components.layout.dsPageScroll
import dev.opencode.designsystem.components.overlays.DSOverlaysWithin
import dev.opencode.designsystem.playground.pages.sampleFor
import dev.opencode.designsystem.playground.screens.toDpRect
import dev.opencode.designsystem.playground.tool.LocalOnStage
import dev.opencode.designsystem.playground.tool.TOOL_RING_ROOM
import dev.opencode.designsystem.playground.tool.Tool
import dev.opencode.designsystem.playground.tool.ToolGlyphButton
import dev.opencode.designsystem.playground.tool.ToolLine
import dev.opencode.designsystem.playground.tool.ToolMenu
import dev.opencode.designsystem.playground.tool.ToolRadius
import dev.opencode.designsystem.playground.tool.ToolRow
import dev.opencode.designsystem.playground.tool.ToolSays
import dev.opencode.designsystem.playground.tool.ToolText
import dev.opencode.designsystem.playground.tool.toolEdge
import dev.opencode.designsystem.playground.tool.toolSides
import dev.opencode.designsystem.spec.DSComponentSpec
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSStyle
import dev.opencode.designsystem.theme.DSTheme

/**
 * The same specimens in two styles, A and B: the overview, or the variants and states of a component, [first] to begin with. A window
 * with room for both shows them side by side, a narrower one lets them take turns in the same place.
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
    key(picked) {
        val state = remember { SharedState() }
        state.Follow()
        // The first copy is on the page in both layouts, so it keeps what is under a hand as well. Its movable content has the same keys
        // for its state as the second one's.
        val copies = remember { List(2) { movableContentOf<DSComponentSpec?> { Compared(it) } } }
        val copy: @Composable (Int) -> Unit = { index ->
            CompositionLocalProvider(LocalSaveableStateRegistry provides state.registry(index)) { copies[index](component) }
        }
        val scroll = rememberScrollState()
        BoxWithConstraints(Modifier.fillMaxSize().pointerInput(state) { awaitEachGesture { holds(state) } }) {
            val both = maxWidth >= WIDE
            val looks = listOf(choice.a, choice.b).map { id -> look.library.style(id).let { "$id ${look.theme(it).id}" } }
            val drawn = if (both) looks.toString() else looks[if (choice.showsB) 1 else 0]
            val keeper = rememberScrollKeeper(scroll, "$drawn ${look.dark}", width = true)
            val kept: @Composable () -> Unit = { CompositionLocalProvider(LocalScrollKeeper provides keeper) { copy(0) } }
            if (both) {
                CompareBoth(choice, { saved = it }, look, scroll, what) { index -> if (index == 0) kept() else copy(1) }
            } else {
                CompareOne(choice, { saved = it }, look, scroll, what, kept)
            }
        }
    }
}

/** Marks the [state] as held for as long as a finger is down. */
private suspend fun AwaitPointerEventScope.holds(state: SharedState) {
    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
    state.held = true
    try {
        do {
            val event = awaitPointerEvent(PointerEventPass.Final)
        } while (event.changes.any { it.pressed })
    } finally {
        state.held = false
    }
}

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
private fun CompareOne(
    choice: CompareChoice,
    onChoice: (CompareChoice) -> Unit,
    look: PlaygroundLook,
    scroll: ScrollState,
    what: @Composable (Modifier) -> Unit,
    page: @Composable () -> Unit,
) {
    val styles = look.library.styles
    var said by remember { mutableStateOf("") }
    val step = { by: Int ->
        val next = choice.step(choice.showsB, by, styles.map { it.id })
        said = look.library.style(next.shown).name
        onChoice(next)
    }
    ToolSays(said)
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
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Top) {
                ToolGlyphButton(DSGlyph.chevronLeft, PREVIOUS, { step(-1) }, Modifier.padding(top = 3.dp))
                LookTrack(
                    label = "Style shown",
                    look = look,
                    styles = listOf(choice.a, choice.b).map(look.library::style),
                    chosen = if (choice.showsB) 1 else 0,
                    onChoose = { onChoice(choice.copy(showsB = it == 1)) },
                    modifier = Modifier.weight(1f),
                    themeBelow = Tool.hasLargeText,
                )
                ToolGlyphButton(DSGlyph.chevronRight, NEXT, { step(1) }, Modifier.padding(top = 3.dp))
            }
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

/** A and B on a stage each, in one page that scrolls. What chooses them stays over it. */
@Composable
private fun CompareBoth(
    choice: CompareChoice,
    onChoice: (CompareChoice) -> Unit,
    look: PlaygroundLook,
    scroll: ScrollState,
    what: @Composable (Modifier) -> Unit,
    page: @Composable (Int) -> Unit,
) {
    val styles = look.library.styles
    val shown = listOf(choice.a, choice.b).map(look.library::style)
    val twins = remember { Twins.pair() }
    var said by remember { mutableStateOf("") }
    ToolSays(said)
    val density = LocalDensity.current
    var view by remember { mutableStateOf(DpRect(0.dp, 0.dp, 0.dp, 0.dp)) }
    Column(Modifier.fillMaxSize()) {
        ToolRow(Modifier.toolSides().padding(top = 16.dp, bottom = 8.dp), gap = 8.dp) {
            ToolText("Show", color = Tool.colors.faint)
            what(Modifier)
        }
        Row(Modifier.toolSides().padding(bottom = 8.dp), Arrangement.spacedBy(GAP), Alignment.Top) {
            shown.forEachIndexed { index, style ->
                val ofB = index == 1
                SideHead(
                    letter = if (ofB) "B" else "A",
                    style = style,
                    look = look,
                    onPick = { onChoice(if (ofB) choice.pickB(it) else choice.pickA(it)) },
                    onStep = { by ->
                        val next = choice.step(ofB, by, styles.map { it.id })
                        said = look.library.style(if (ofB) next.b else next.a).name
                        onChoice(next)
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        ToolLine()
        SideBySide(
            Modifier
                .weight(1f)
                .onGloballyPositioned { view = it.boundsInWindow().toDpRect(density) }
                .dsPageScroll(scroll, edge = TOOL_RING_ROOM)
                .toolSides()
                .padding(top = 12.dp, bottom = 32.dp),
        ) {
            val shape = RoundedCornerShape(ToolRadius.stage)
            val margin = Tool.margin
            shown.forEachIndexed { index, style ->
                val half = (view.width - margin * 2 - GAP) / 2
                val left = view.left + margin + (half + GAP) * index
                DSTheme(style, look.theme(style).id, look.dark) {
                    CompositionLocalProvider(LocalOnStage provides true, LocalTwins provides twins[index]) {
                        DSOverlaysWithin(DpRect(left, view.top, left + half, view.bottom), shares = true) {
                            DSHostedPart(Modifier.clip(shape), side = 24.dp, vertical = 24.dp) { page(index) }
                        }
                    }
                    Box(Modifier.background(DSTheme.colors.bg, shape))
                }
                Box(Modifier.toolEdge(shape))
            }
        }
    }
}

/**
 * Two pages in half the width each, in stages of the same height. For each it takes the page, the stage behind it and the edge over
 * both. The pages are measured first and only once, since some of what is on them cannot tell its height before.
 */
@Composable
private fun SideBySide(
    modifier: Modifier,
    content: @Composable () -> Unit,
) = Layout(content, modifier) { parts, constraints ->
    val gap = GAP.roundToPx()
    val half = (constraints.maxWidth - gap) / 2
    val sides = parts.chunked(parts.size / 2)
    val pages = sides.map { (page) -> page.measure(Constraints.fixedWidth(half)) }
    val height = pages.maxOf { it.height }
    val stages = sides.map { side -> side.drop(1).map { it.measure(Constraints.fixed(half, height)) } }
    layout(constraints.maxWidth, constraints.constrainHeight(height)) {
        pages.forEachIndexed { index, page ->
            val left = index * (half + gap)
            val (ground, edge) = stages[index]
            ground.placeRelative(left, 0)
            page.placeRelative(left, 0, zIndex = 1f)
            edge.placeRelative(left, 0, zIndex = 2f)
        }
    }
}

/** What chooses the style of one side: the Select, a step to either side of it, and its theme. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SideHead(
    letter: String,
    style: DSStyle,
    look: PlaygroundLook,
    onPick: (String) -> Unit,
    onStep: (Int) -> Unit,
    modifier: Modifier,
) = FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
    ToolRow(gap = 4.dp) {
        StyleSelect(letter, look.library.styles, style.id, onPick)
        ToolGlyphButton(DSGlyph.chevronLeft, PREVIOUS, { onStep(-1) })
        ToolGlyphButton(DSGlyph.chevronRight, NEXT, { onStep(1) })
    }
    if (style.themes.size > 1) {
        val choose = { index: Int -> look.onTheme(style.id, style.themes[index].id) }
        ToolMenu("Theme of $letter", style.themes.map { it.name }, style.themes.indexOf(look.theme(style)), choose)
    }
}

private const val OVERVIEW = "Overview"
private const val PREVIOUS = "Previous style"
private const val NEXT = "Next style"

/** From this width there is room for both. */
private val WIDE = 700.dp
private val GAP = 16.dp
