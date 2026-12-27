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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.inputs.DSSegment
import dev.opencode.designsystem.components.inputs.DSSegmentedControl
import dev.opencode.designsystem.components.inputs.DSSegmentedControlWidth
import dev.opencode.designsystem.components.inputs.DSSelect
import dev.opencode.designsystem.components.inputs.DSSelectShape
import dev.opencode.designsystem.components.layout.DSEdgeToEdge
import dev.opencode.designsystem.components.primitives.DSDivider
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.playground.pages.sampleFor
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
    val what: @Composable () -> Unit = {
        val built =
            look.library.catalog.components
                .filter { sampleFor(it) != null }
        val names = listOf(OVERVIEW) + built.map { it.title }
        DSSelect(
            options = names,
            value = component?.title ?: OVERVIEW,
            onValueChange = { name -> picked = built.firstOrNull { it.title == name }?.id.orEmpty() },
            shape = DSSelectShape.chip,
            accessibilityLabel = "What to compare",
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
    DSEdgeToEdge(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            if (maxWidth >= WIDE) {
                val columns = pages.all(styles, choice.shown)
                CompareColumns(look, scroll, what) { style ->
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
}

@Composable
private fun ComparedPage<@Composable (DSComponentSpec?) -> Unit>.Drawn(component: DSComponentSpec?) =
    CompositionLocalProvider(LocalSaveableStateRegistry provides registry) { content(component) }

@Composable
private fun Compared(component: DSComponentSpec?) {
    val sample = component?.let(::sampleFor)
    Column(
        Modifier.padding(horizontal = DSTheme.space.lg, vertical = DSTheme.space.lg),
        verticalArrangement = Arrangement.spacedBy(DSTheme.space.xl),
    ) {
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
    what: @Composable () -> Unit,
    page: @Composable () -> Unit,
) {
    val styles = look.library.styles
    val shown = look.library.style(choice.shown)

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.padding(horizontal = DSTheme.space.screen, vertical = DSTheme.space.sm),
            verticalArrangement = Arrangement.spacedBy(DSTheme.space.sm),
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(DSTheme.space.sm),
                verticalArrangement = Arrangement.spacedBy(DSTheme.space.sm),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                what()
                StyleSelect("A", styles, choice.a) { onChoice(choice.pickA(it)) }
                StyleSelect("B", styles, choice.b) { onChoice(choice.pickB(it)) }
            }
            DSSegmentedControl(
                segments = listOf(choice.a, choice.b).map { DSSegment(look.library.style(it).name) },
                selected = if (choice.showsB) 1 else 0,
                onSelect = { onChoice(choice.copy(showsB = it == 1)) },
                width = DSSegmentedControlWidth.fill,
                accessibilityLabel = "Style shown",
            )
        }
        DSDivider()
        DSTheme(shown, look.themeId.takeIf { shown == look.style }, look.dark) {
            Column(Modifier.fillMaxSize().background(DSTheme.colors.bg).verticalScroll(scroll)) { page() }
        }
    }
}

@Composable
private fun StyleSelect(
    letter: String,
    styles: List<DSStyle>,
    value: String,
    onPick: (String) -> Unit,
) = Row(
    horizontalArrangement = Arrangement.spacedBy(DSTheme.space.xs),
    verticalAlignment = Alignment.CenterVertically,
) {
    DSText(letter, role = DSTextRole.label, tone = DSTextTone.muted)
    DSSelect(
        options = styles.map { it.name },
        value = styles.first { it.id == value }.name,
        onValueChange = { name -> onPick(styles.first { it.name == name }.id) },
        shape = DSSelectShape.chip,
        accessibilityLabel = "Style $letter",
    )
}

/** Every style, each in a column with a state of its own. The names stay at the top while the columns scroll. */
@Composable
private fun CompareColumns(
    look: PlaygroundLook,
    scroll: ScrollState,
    what: @Composable () -> Unit,
    page: @Composable (DSStyle) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.padding(horizontal = DSTheme.space.screen, vertical = DSTheme.space.sm)) { what() }
        DSDivider()
        Column(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
            Row(Modifier.height(IntrinsicSize.Max)) { look.library.styles.forEach { InStyle(it, look) { ColumnHead() } } }
            Row(Modifier.weight(1f).verticalScroll(scroll).height(IntrinsicSize.Max)) {
                look.library.styles.forEach { InStyle(it, look) { page(it) } }
            }
        }
    }
}

@Composable
private fun InStyle(
    style: DSStyle,
    look: PlaygroundLook,
    content: @Composable () -> Unit,
) = DSTheme(style, look.themeId.takeIf { style == look.style }, look.dark) {
    Box(Modifier.width(COLUMN).fillMaxHeight().background(DSTheme.colors.bg)) { content() }
}

@Composable
private fun ColumnHead() =
    Column {
        Column(
            Modifier.fillMaxWidth().heightIn(min = DSTheme.size.touch).padding(horizontal = DSTheme.space.lg, vertical = DSTheme.space.sm),
        ) {
            DSText(DSTheme.style.name, role = DSTextRole.bodyStrong)
            DSText(DSTheme.colorTheme.name, role = DSTextRole.caption, tone = DSTextTone.muted)
        }
        DSDivider()
    }

private const val OVERVIEW = "Overview"

/** From this width every style gets a column. */
private val WIDE = 700.dp
private val COLUMN = 300.dp
