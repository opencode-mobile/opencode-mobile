package dev.opencode.designsystem.playground.pages

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonGroup
import dev.opencode.designsystem.components.actions.DSButtonGroupDistribution
import dev.opencode.designsystem.components.actions.DSButtonGroupItem
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.actions.DSFloatingActionButton
import dev.opencode.designsystem.components.actions.DSFloatingActionButtonLabel
import dev.opencode.designsystem.components.actions.DSFloatingActionButtonSize
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.DSIconButtonSize
import dev.opencode.designsystem.components.feedback.DSBanner
import dev.opencode.designsystem.components.inputs.DSChip
import dev.opencode.designsystem.components.inputs.DSChips
import dev.opencode.designsystem.components.inputs.DSSearchField
import dev.opencode.designsystem.components.layout.DSBottomFade
import dev.opencode.designsystem.components.layout.DSBottomFadeStrength
import dev.opencode.designsystem.components.layout.DSEdgeToEdge
import dev.opencode.designsystem.components.layout.DSEdgeToEdgeFlush
import dev.opencode.designsystem.components.layout.DSEdgeToEdgeKind
import dev.opencode.designsystem.components.layout.DSFlowLayout
import dev.opencode.designsystem.components.layout.DSGrid
import dev.opencode.designsystem.components.layout.DSGridColumns
import dev.opencode.designsystem.components.layout.DSReadableColumn
import dev.opencode.designsystem.components.layout.DSScreenScaffold
import dev.opencode.designsystem.components.layout.DSScreenScaffoldFloatingEdge
import dev.opencode.designsystem.components.layout.DSScreenScaffoldPlacement
import dev.opencode.designsystem.components.layout.DSScreenScaffoldStartPlace
import dev.opencode.designsystem.components.layout.DSScreenScaffoldWashReach
import dev.opencode.designsystem.components.layout.DSSplitRow
import dev.opencode.designsystem.components.layout.DSSplitRowAlign
import dev.opencode.designsystem.components.layout.DSSplitRowGap
import dev.opencode.designsystem.components.layout.DSSplitRowGlyphEdge
import dev.opencode.designsystem.components.layout.dsFillsRow
import dev.opencode.designsystem.components.navigation.DSBarAction
import dev.opencode.designsystem.components.navigation.DSToolbar
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.primitives.DSAvatar
import dev.opencode.designsystem.components.primitives.DSIcon
import dev.opencode.designsystem.components.primitives.DSIconSize
import dev.opencode.designsystem.components.primitives.DSIconTone
import dev.opencode.designsystem.components.primitives.DSSamplePicture
import dev.opencode.designsystem.components.primitives.DSSurface
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.playground.Block
import dev.opencode.designsystem.playground.ComponentSample
import dev.opencode.designsystem.playground.SettingSection
import dev.opencode.designsystem.playground.SpecimenProps
import dev.opencode.designsystem.playground.WideSpecimen
import dev.opencode.designsystem.playground.screens.SampleScaffold
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSScreenScaffoldLook
import dev.opencode.designsystem.theme.DSTheme

private val wide: (SpecimenProps) -> Boolean = { true }

val LayoutPages: PageMap =
    mapOf(
        "screenScaffold" to
            ComponentSample(wide, extra = {
                FloatingPlaces()
                WashedScaffold()
            }, settings = { ScaffoldSettings() }) {
                SampleScaffold(
                    it.variant("placement"),
                    if (it.washed) sampleWash(DSTheme.isDark) else null,
                    reach = it.variant("washReach"),
                    edge = it.variant("floatingEdge"),
                    start = it.variant("startPlace"),
                )
            },
        "readableColumn" to
            ComponentSample(wide, extra = {
                Block("maxWidth: 200") { DSReadableColumn(maxWidth = 200.dp) { DSText(walk) } }
            }) {
                DSReadableColumn(width = it.variant("width")) { DSText(walk) }
            },
        "flowLayout" to
            ComponentSample(wide, extra = {
                Block("gap: 10") { DSFlowLayout(gap = 10.dp) { Wishes() } }
                Block("gap: 4, lineGap: 16") { DSFlowLayout(gap = 4.dp, lineGap = 16.dp) { Wishes() } }
            }) {
                DSFlowLayout { Wishes() }
            },
        "grid" to
            ComponentSample(wide, extra = { BoundedGrids() }) {
                DSGrid(columns = it.variant("columns")) { (1..6).forEach { cell -> Cell("$cell") } }
            },
        "splitRow" to
            ComponentSample(wide, extra = { SplitRows() }, settings = { SplitRowSettings() }) {
                SampleSplitRow(it.variant("align"), it.variant("startGap"), it.variant("endGap"), it.variant("glyphEdge"))
            },
        "edgeToEdge" to ComponentSample(wide) { SampleEdges(it.variant("kind"), it.variant("flush")) },
        "bottomFade" to
            ComponentSample(wide, extra = {
                Block("height: 96") { FadedNotes(DSBottomFadeStrength.full, 96.dp) }
                Block("height: 96, strength: part") { FadedNotes(DSBottomFadeStrength.part, 96.dp) }
            }) { FadedNotes(it.variant("strength")) },
    )

private val walk =
    "The path follows the shore for an hour, then climbs through pines to a flat rock where the whole bay opens up. Stop there. " +
        "The light is best just before six."

@Composable
private fun Wishes() =
    listOf("Beach", "Mountains", "Quiet", "Near a station", "Dogs welcome", "Open all year", "Showers").forEach { label ->
        DSButton(label, {}, emphasis = DSButtonEmphasis.secondary, size = DSButtonSize.compact)
    }

@Composable
private fun BoundedGrids() {
    val cells = @Composable { (1..5).forEach { cell -> Cell("$cell") } }
    Block("adaptive, minItemWidth: 80") { DSGrid(columns = DSGridColumns.adaptive, minItemWidth = 80.dp) { cells() } }
    Block("adaptive, maxColumns: 2") {
        DSGrid(columns = DSGridColumns.adaptive, minItemWidth = 80.dp, maxColumns = 2) { cells() }
    }
    Block("adaptive, minColumns: 4") {
        DSGrid(columns = DSGridColumns.adaptive, minItemWidth = 200.dp, minColumns = 4) { cells() }
    }
}

@Composable
private fun FadedNotes(
    strength: DSBottomFadeStrength,
    height: Dp? = null,
) = Box(Modifier.height(DSTheme.size.row * 4)) {
    Column(Modifier.verticalScroll(rememberScrollState())) { Notes() }
    DSBottomFade(Modifier.align(Alignment.BottomCenter), height = height, strength = strength)
}

/** Icon buttons stand at the ends a gap of `none` and [glyphEdge] are for. [long] is a sample whose groups do not fit side by side. */
@Composable
private fun SampleSplitRow(
    align: DSSplitRowAlign = DSSplitRowAlign.center,
    startGap: DSSplitRowGap = DSSplitRowGap.regular,
    endGap: DSSplitRowGap = DSSplitRowGap.regular,
    glyphEdge: DSSplitRowGlyphEdge = DSSplitRowGlyphEdge.none,
    long: Boolean = false,
) {
    val edge = glyphEdge != DSSplitRowGlyphEdge.none
    DSSplitRow(
        start = {
            if (edge || startGap == DSSplitRowGap.none) {
                PlainButton(DSGlyph.download, "Download")
                PlainButton(DSGlyph.share, "Share")
            } else {
                DSAvatar("MW")
                DSText(if (long) "Everyone has arrived at the hut" else "Morning walk", role = DSTextRole.label)
            }
        },
        end = {
            if (edge || endGap == DSSplitRowGap.none) {
                PlainButton(DSGlyph.bookmark, "Save")
                PlainButton(DSGlyph.more, "More")
            } else {
                DSIcon(DSGlyph.clock, size = DSIconSize.small, tone = DSIconTone.muted)
                DSText(if (long) "Updated a minute ago" else "now", role = DSTextRole.caption, tone = DSTextTone.muted)
            }
        },
        align = align,
        startGap = startGap,
        endGap = endGap,
        glyphEdge = glyphEdge,
    )
}

@Composable
private fun PlainButton(
    glyph: DSGlyph,
    label: String,
    size: DSIconButtonSize = DSIconButtonSize.regular,
) = DSIconButton(glyph, label, {}, emphasis = DSIconButtonEmphasis.tertiary, size = size)

@Composable
private fun SplitRows() {
    Block("Buttons") {
        val compact = DSButtonSize.compact
        DSSplitRow(
            start = { DSButton("Decline", {}, emphasis = DSButtonEmphasis.danger, size = compact) },
            end = {
                DSButton("Later", {}, emphasis = DSButtonEmphasis.secondary, size = compact)
                DSButton("Accept", {}, size = compact)
            },
        )
    }
    Block("glyphEdge, compact") {
        val compact = DSIconButtonSize.compact
        DSSplitRow(
            start = {
                PlainButton(DSGlyph.download, "Download", compact)
                PlainButton(DSGlyph.share, "Share", compact)
            },
            end = {
                PlainButton(DSGlyph.bookmark, "Save", compact)
                PlainButton(DSGlyph.more, "More", compact)
            },
            startGap = DSSplitRowGap.none,
            endGap = DSSplitRowGap.none,
            glyphEdge = DSSplitRowGlyphEdge.both,
        )
    }
    Block("too long for one line") { SampleSplitRow(long = true) }
}

@Composable
private fun SplitRowSettings() {
    SettingSection("splitRow", "gap", values = listOf("xs", "sm", "lg")) { SampleSplitRow() }
    SettingSection("splitRow", "lineGap", values = listOf("none", "sm", "lg")) { SampleSplitRow(long = true) }
}

/** The top of a page in a frame, whose sides are the page's margin. */
@Composable
private fun SampleEdges(
    kind: DSEdgeToEdgeKind,
    flush: DSEdgeToEdgeFlush,
) {
    val part = @Composable {
        DSEdgeToEdge(kind = kind, flush = flush) {
            if (kind == DSEdgeToEdgeKind.scroll) {
                val chips =
                    listOf(
                        DSChip("Quiet", DSGlyph.moon),
                        DSChip("Near water"),
                        DSChip("Garden", DSGlyph.sun),
                        DSChip("Workshop"),
                        DSChip("Late"),
                    )
                DSChips(chips, selected = setOf(1), accessibilityLabel = "Sample")
            } else {
                DSBanner("The path by the river is closed.")
            }
        }
    }
    val margin = DSTheme.component("screenScaffold").space("padX")
    Column(
        modifier =
            Modifier
                .border(DSTheme.stroke.thin, DSTheme.colors.borderStrong)
                .clipToBounds()
                .padding(horizontal = margin, vertical = DSTheme.space.md),
        verticalArrangement = Arrangement.spacedBy(DSTheme.space.lg),
    ) {
        if (flush == DSEdgeToEdgeFlush.none) Cell(notes[0])
        part()
        Cell(notes[if (flush == DSEdgeToEdgeFlush.none) 1 else 0])
    }
}

@Composable
private fun FloatingPlaces() {
    val round: @Composable () -> Unit = { DSFloatingActionButton(DSGlyph.focus, "Where am I", {}, size = DSFloatingActionButtonSize.small) }
    val add: @Composable () -> Unit = { DSFloatingActionButton(DSGlyph.plus, "Add item", {}) }
    val pill: @Composable () -> Unit = {
        DSFloatingActionButton(DSGlyph.share, "Share list", {}, label = DSFloatingActionButtonLabel.extended)
    }
    val filters: @Composable () -> Unit = {
        DSChips(
            listOf(DSChip("Clothes"), DSChip("Kitchen"), DSChip("Tools"), DSChip("For rain")),
            selected = setOf(0),
            accessibilityLabel = "Filters",
        )
    }
    val writing: @Composable () -> Unit = {
        var text by remember { mutableStateOf("") }
        DSIconButton(DSGlyph.filter, "Filter", {}, size = DSIconButtonSize.match)
        DSSearchField(text, { text = it }, "Clear", Modifier.dsFillsRow(), placeholder = "Search the list")
        DSIconButton(DSGlyph.plus, "Add item", {}, emphasis = DSIconButtonEmphasis.primary, size = DSIconButtonSize.match)
    }
    Block("floatingStart") { FloatingScaffold(start = round) }
    Block("floatingStart, startPlace side") { FloatingScaffold(add, round, startPlace = DSScreenScaffoldStartPlace.side) }
    Block("floatingStart, startPlace side, attached") {
        FloatingScaffold(
            start = round,
            edge = DSScreenScaffoldFloatingEdge.attached,
            startPlace = DSScreenScaffoldStartPlace.side,
        )
    }
    Block("floatingBar, a round button before a row that scrolls") {
        FloatingScaffold(bar = {
            round()
            filters()
        })
    }
    Block("floatingCenter") { FloatingScaffold(center = pill) }
    Block("floatingTop") { FloatingScaffold(top = filters) }
    Block("floatingBar, a field between two round buttons") { FloatingScaffold(bar = writing) }
    Block("all together") { FloatingScaffold(add, round, pill, writing, filters) }
    Block("floatingEdge attached") { FloatingScaffold(add, round, edge = DSScreenScaffoldFloatingEdge.attached) }
}

/** A page under what stands in its floating places. */
@Composable
internal fun FloatingScaffold(
    end: (@Composable () -> Unit)? = null,
    start: (@Composable () -> Unit)? = null,
    center: (@Composable () -> Unit)? = null,
    bar: (@Composable () -> Unit)? = null,
    top: (@Composable () -> Unit)? = null,
    edge: DSScreenScaffoldFloatingEdge = DSScreenScaffoldFloatingEdge.inset,
    look: DSScreenScaffoldLook? = null,
    startPlace: DSScreenScaffoldStartPlace = DSScreenScaffoldStartPlace.corner,
) = ChromeFrame(height = 480.dp, page = {}) {
    val scroll = rememberScrollState()
    val scrolled by remember { derivedStateOf { scroll.value > 0 } }
    DSScreenScaffold(
        topBar = { DSTopBar("Packing list", actions = listOf(DSBarAction(DSGlyph.search, "Search") {}), scrolled = scrolled) },
        floating = end,
        floatingStart = start,
        floatingCenter = center,
        floatingBar = bar,
        floatingTop = top,
        floatingEdge = edge,
        startPlace = startPlace,
        scroll = scroll,
        look = look,
    ) { Notes() }
}

@Composable
private fun WashedScaffold() =
    Block("wash") {
        DSScreenScaffoldWashReach.entries.forEach { reach ->
            WideSpecimen(reach.name) { SampleScaffold(DSScreenScaffoldPlacement.top, sampleWash(DSTheme.isDark), reach = reach) }
        }
    }

/** The evening sky of a sample picture, paler in light mode: a wash is given for the mode the page is in, and `text` stands on it. */
internal fun sampleWash(dark: Boolean): Color = if (dark) DSSamplePicture.all[1].sky else Color(0xFFC9D1F7)

@Composable
private fun ScaffoldSettings() {
    SettingSection("screenScaffold", "pageRadius", hint = "Under a bar in the surface colour.", values = listOf("none", "lg", "xl")) {
        val style = DSTheme.style
        val barred = remember(style) { style.withSettings(mapOf("topBar" to mapOf("fill" to "surface"))) }
        DSTheme(barred, DSTheme.colorTheme.id, DSTheme.isDark) { FloatingScaffold() }
    }
    SettingSection("screenScaffold", "statusFill", hint = "Behind the status bar of a whole screen.") { FloatingScaffold() }
}

@Composable
private fun SampleScaffold(
    placement: DSScreenScaffoldPlacement,
    wash: Color? = null,
    edge: DSScreenScaffoldFloatingEdge = DSScreenScaffoldFloatingEdge.inset,
    reach: DSScreenScaffoldWashReach = DSScreenScaffoldWashReach.regular,
    start: DSScreenScaffoldStartPlace = DSScreenScaffoldStartPlace.corner,
) = ChromeFrame(height = SCREEN_HEIGHT, page = {}) {
    val scroll = rememberScrollState()
    val scrolled by remember { derivedStateOf { scroll.value > 0 } }
    DSScreenScaffold(
        topBar = { DSTopBar("Packing list", actions = listOf(DSBarAction(DSGlyph.search, "Search") {}), scrolled = scrolled) },
        bottomBar = {
            DSToolbar { DSButtonGroup(listOf(DSButtonGroupItem("Share list", {})), distribution = DSButtonGroupDistribution.fill) }
        },
        floating =
            if (placement == DSScreenScaffoldPlacement.top) {
                { DSFloatingActionButton(DSGlyph.plus, "Add item", {}) }
            } else {
                null
            },
        floatingEdge = edge,
        floatingStart =
            if (start == DSScreenScaffoldStartPlace.side) {
                { DSFloatingActionButton(DSGlyph.focus, "Where am I", {}, size = DSFloatingActionButtonSize.small) }
            } else {
                null
            },
        startPlace = start,
        wash = wash,
        washReach = reach,
        placement = placement,
        foot = if (placement == DSScreenScaffoldPlacement.spread) ({ Cell(notes.last()) }) else null,
        scroll = scroll,
    ) {
        when (placement) {
            DSScreenScaffoldPlacement.top -> Notes()
            DSScreenScaffoldPlacement.fill -> Box(Modifier.verticalScroll(scroll)) { Notes() }
            else -> Cell(notes.first())
        }
    }
}

private val SCREEN_HEIGHT = 640.dp

private val notes =
    listOf(
        "Pack the small tent",
        "Book the early train",
        "Charge the camera",
        "Fill two bottles",
        "Check the tide table",
        "Bring a paper map",
        "Call the campsite",
        "Leave the key next door",
    )

@Composable
private fun Notes() {
    Column(verticalArrangement = Arrangement.spacedBy(DSTheme.space.sm)) { notes.forEach { Cell(it) } }
}

@Composable
private fun Cell(text: String) {
    DSSurface(Modifier.fillMaxWidth()) { DSText(text, role = DSTextRole.label) }
}
