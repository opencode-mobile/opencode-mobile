package dev.opencode.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.actions.DSActionRow
import dev.opencode.designsystem.components.actions.DSActionTile
import dev.opencode.designsystem.components.actions.DSActionTileLayout
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonGroup
import dev.opencode.designsystem.components.actions.DSButtonGroupDistribution
import dev.opencode.designsystem.components.actions.DSButtonGroupItem
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.actions.DSFloatingActionButton
import dev.opencode.designsystem.components.actions.DSFloatingActionButtonLabel
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonLabel
import dev.opencode.designsystem.components.actions.DSLink
import dev.opencode.designsystem.components.actions.DSSplitButton
import dev.opencode.designsystem.components.actions.DSSwipeAction
import dev.opencode.designsystem.components.actions.DSSwipeActions
import dev.opencode.designsystem.components.data.DSBadge
import dev.opencode.designsystem.components.data.DSBadgeKind
import dev.opencode.designsystem.components.data.DSCard
import dev.opencode.designsystem.components.data.DSCarousel
import dev.opencode.designsystem.components.data.DSCharts
import dev.opencode.designsystem.components.data.DSChartsKind
import dev.opencode.designsystem.components.data.DSChartsPoint
import dev.opencode.designsystem.components.data.DSChatMessage
import dev.opencode.designsystem.components.data.DSChatMessageKind
import dev.opencode.designsystem.components.data.DSChatThread
import dev.opencode.designsystem.components.data.DSChatThreadItem
import dev.opencode.designsystem.components.data.DSClampedContent
import dev.opencode.designsystem.components.data.DSCodeSnippet
import dev.opencode.designsystem.components.data.DSMarkdownBlock
import dev.opencode.designsystem.components.data.DSMarkdownDocument
import dev.opencode.designsystem.components.data.DSMarkdownInline
import dev.opencode.designsystem.components.data.DSMediaTile
import dev.opencode.designsystem.components.data.DSMeter
import dev.opencode.designsystem.components.data.DSPageIndicator
import dev.opencode.designsystem.components.data.DSPictureOverlay
import dev.opencode.designsystem.components.data.DSRenderedMarkdown
import dev.opencode.designsystem.components.data.DSSelectableCard
import dev.opencode.designsystem.components.data.DSStatTile
import dev.opencode.designsystem.components.data.DSStatTileTrend
import dev.opencode.designsystem.components.data.DSTag
import dev.opencode.designsystem.components.feedback.DSBanner
import dev.opencode.designsystem.components.feedback.DSBannerAction
import dev.opencode.designsystem.components.feedback.DSEmptyState
import dev.opencode.designsystem.components.feedback.DSInlineNotice
import dev.opencode.designsystem.components.feedback.DSInlineNoticeAction
import dev.opencode.designsystem.components.feedback.DSProgressBar
import dev.opencode.designsystem.components.feedback.DSProgressRing
import dev.opencode.designsystem.components.feedback.DSPullToRefresh
import dev.opencode.designsystem.components.feedback.DSSnackbar
import dev.opencode.designsystem.components.feedback.DSSnackbarAction
import dev.opencode.designsystem.components.feedback.DSSpinner
import dev.opencode.designsystem.components.feedback.DSStatusLabel
import dev.opencode.designsystem.components.feedback.DSStatusNotice
import dev.opencode.designsystem.components.feedback.DSStatusStack
import dev.opencode.designsystem.components.inputs.DSCheckbox
import dev.opencode.designsystem.components.inputs.DSChip
import dev.opencode.designsystem.components.inputs.DSChips
import dev.opencode.designsystem.components.inputs.DSCodeInput
import dev.opencode.designsystem.components.inputs.DSDateAndTimePicker
import dev.opencode.designsystem.components.inputs.DSFieldGroup
import dev.opencode.designsystem.components.inputs.DSFormField
import dev.opencode.designsystem.components.inputs.DSGroupField
import dev.opencode.designsystem.components.inputs.DSInputChips
import dev.opencode.designsystem.components.inputs.DSPicker
import dev.opencode.designsystem.components.inputs.DSPickerOption
import dev.opencode.designsystem.components.inputs.DSRadioGroup
import dev.opencode.designsystem.components.inputs.DSSearchField
import dev.opencode.designsystem.components.inputs.DSSegment
import dev.opencode.designsystem.components.inputs.DSSegmentedControl
import dev.opencode.designsystem.components.inputs.DSSelect
import dev.opencode.designsystem.components.inputs.DSSlider
import dev.opencode.designsystem.components.inputs.DSStepper
import dev.opencode.designsystem.components.inputs.DSSwitch
import dev.opencode.designsystem.components.inputs.DSTextArea
import dev.opencode.designsystem.components.inputs.DSTextInput
import dev.opencode.designsystem.components.layout.DSBottomFade
import dev.opencode.designsystem.components.layout.DSEdgeToEdge
import dev.opencode.designsystem.components.layout.DSFlowLayout
import dev.opencode.designsystem.components.layout.DSGrid
import dev.opencode.designsystem.components.layout.DSGridColumns
import dev.opencode.designsystem.components.layout.DSPageSection
import dev.opencode.designsystem.components.layout.DSReadableColumn
import dev.opencode.designsystem.components.layout.DSScreenScaffold
import dev.opencode.designsystem.components.layout.DSSplitRow
import dev.opencode.designsystem.components.lists.DSAccordion
import dev.opencode.designsystem.components.lists.DSAccordionItem
import dev.opencode.designsystem.components.lists.DSFeatureItem
import dev.opencode.designsystem.components.lists.DSKeyValueRow
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemTrailing
import dev.opencode.designsystem.components.lists.DSReorderableList
import dev.opencode.designsystem.components.lists.DSReorderableListRow
import dev.opencode.designsystem.components.lists.DSReorderableListWords
import dev.opencode.designsystem.components.lists.DSSectionHeader
import dev.opencode.designsystem.components.lists.DSStep
import dev.opencode.designsystem.components.lists.DSStepList
import dev.opencode.designsystem.components.lists.DSStepState
import dev.opencode.designsystem.components.lists.DSTable
import dev.opencode.designsystem.components.lists.DSTableCell
import dev.opencode.designsystem.components.lists.DSTableColumn
import dev.opencode.designsystem.components.lists.DSTreeRow
import dev.opencode.designsystem.components.lists.DSTreeRowItem
import dev.opencode.designsystem.components.navigation.DSBarAction
import dev.opencode.designsystem.components.navigation.DSBreadcrumbs
import dev.opencode.designsystem.components.navigation.DSFloatingDock
import dev.opencode.designsystem.components.navigation.DSMediaHeader
import dev.opencode.designsystem.components.navigation.DSMiniPlayer
import dev.opencode.designsystem.components.navigation.DSMiniPlayerAction
import dev.opencode.designsystem.components.navigation.DSNavigationDrawer
import dev.opencode.designsystem.components.navigation.DSNavigationDrawerSection
import dev.opencode.designsystem.components.navigation.DSNavigationRail
import dev.opencode.designsystem.components.navigation.DSNavigationRailItem
import dev.opencode.designsystem.components.navigation.DSPageHeader
import dev.opencode.designsystem.components.navigation.DSSplitPane
import dev.opencode.designsystem.components.navigation.DSTabBar
import dev.opencode.designsystem.components.navigation.DSTabBarItem
import dev.opencode.designsystem.components.navigation.DSTabs
import dev.opencode.designsystem.components.navigation.DSTabsItem
import dev.opencode.designsystem.components.navigation.DSToolbar
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.navigation.DSTopBarLeading
import dev.opencode.designsystem.components.overlays.DSBottomSheet
import dev.opencode.designsystem.components.overlays.DSContextMenu
import dev.opencode.designsystem.components.overlays.DSDialog
import dev.opencode.designsystem.components.overlays.DSImageViewer
import dev.opencode.designsystem.components.overlays.DSImageViewerLabels
import dev.opencode.designsystem.components.overlays.DSMenu
import dev.opencode.designsystem.components.overlays.DSMenuItem
import dev.opencode.designsystem.components.overlays.DSModal
import dev.opencode.designsystem.components.overlays.DSOverlayAction
import dev.opencode.designsystem.components.overlays.DSPopover
import dev.opencode.designsystem.components.overlays.DSTooltip
import dev.opencode.designsystem.components.overlays.DSViewerPicture
import dev.opencode.designsystem.components.primitives.DSAvatar
import dev.opencode.designsystem.components.primitives.DSAvatarGroup
import dev.opencode.designsystem.components.primitives.DSAvatarGroupItem
import dev.opencode.designsystem.components.primitives.DSDivider
import dev.opencode.designsystem.components.primitives.DSFocusRing
import dev.opencode.designsystem.components.primitives.DSIcon
import dev.opencode.designsystem.components.primitives.DSImage
import dev.opencode.designsystem.components.primitives.DSSkeleton
import dev.opencode.designsystem.components.primitives.DSSurface
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.draw.LocalDSLabelLines
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.math.roundToInt

/**
 * Any component can be the item of a Grid, which asks each how narrow and how tall it gets before it lays them out. A layout that has
 * no answer to that crashes, or gives a height of thousands. Every component of the catalogue needs a sample here.
 */
@RunWith(Parameterized::class)
class GridItemTest(
    private val id: String,
) {
    @get:Rule
    val rule = createComposeRule()

    // One that never comes to rest would hold up all the others.
    @Test(timeout = 60_000)
    fun aGridCanHoldIt() {
        val sample = requireNotNull(gridSamples[id]) { "$id is in the catalogue and has no sample in gridSamples" }
        var item by mutableStateOf(IntSize.Zero)
        var grid by mutableStateOf(IntSize.Zero)
        var beside by mutableStateOf(IntSize.Zero)
        var alone by mutableStateOf(IntSize.Zero)
        rule.setContent {
            DSTheme(library.style("opencode")) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, TEXT_SCALE)) {
                    Column(Modifier.width(SCREEN).verticalScroll(rememberScrollState())) {
                        DSGrid(Modifier.onSizeChanged { grid = it }) {
                            Box(Modifier.onSizeChanged { item = it }) { sample() }
                            DSText("Two", Modifier.onSizeChanged { beside = it })
                        }
                        val cell = with(LocalDensity.current) { item.width.toDp() }
                        if (cell > 0.dp) Box(Modifier.width(cell).onSizeChanged { alone = it }) { sample() }
                    }
                }
            }
        }
        rule.waitForIdle()
        val screen = with(rule.density) { SCREEN.roundToPx() }
        assertTrue("$id is $item in a grid of $grid", item.width in 1..screen)
        if (id !in WITHOUT_ROOM) assertTrue("$id takes no room: $alone", alone.width > 0 && alone.height > 0)
        // Either both stand in one row or under each other, and neither makes a row taller than itself.
        val gap = grid.height - item.height - beside.height
        val tallest = maxOf(alone.height, beside.height)
        assertTrue("$id is $alone by itself and $item in a grid", item.height <= tallest + 1)
        assertTrue("the grid is $grid round $item and $beside", grid.height <= tallest + 1 || gap in 0..screen / 4)
    }

    /** A Grid has a column less where a word needs a wider one, which it only knows when the item says so. */
    @Test(timeout = 120_000)
    fun noWordBreaksWhileAColumnCanGo() {
        if (id in OVER_THE_WINDOW) return
        val sample = requireNotNull(gridSamples[id])
        val lines = mutableMapOf<Any, TextLayoutResult>()
        var width by mutableStateOf(SCREEN)
        var columns by mutableStateOf<DSGridColumns?>(null)
        var cell = 0
        var gap = 0.dp
        rule.setContent {
            DSTheme(library.style("opencode")) {
                gap = DSTheme.component("grid").space("gap")
                CompositionLocalProvider(
                    LocalDensity provides Density(1f, TEXT_SCALE),
                    LocalDSLabelLines provides { label, result -> lines[label] = result },
                ) {
                    Column(Modifier.requiredWidth(width).verticalScroll(rememberScrollState())) {
                        key(width, columns) {
                            val item = @Composable { Box(Modifier.onSizeChanged { cell = it.width }) { sample() } }
                            columns?.let { DSGrid(columns = it, items = item) } ?: item()
                        }
                    }
                }
            }
        }

        fun broken(
            room: Dp,
            within: DSGridColumns?,
        ): String? {
            lines.clear()
            width = room
            columns = within
            rule.waitForIdle()
            val read =
                rule
                    .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
                    .fetchSemanticsNodes()
                    .flatMap { node ->
                        mutableListOf<TextLayoutResult>().also { node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(it) }
                    }
            println(
                "HEARD $id $room $within ${(lines.values + read).filter {
                    "eighbourhood" in it.layoutInput.text.text
                }.size} ${(lines.values + read).firstNotNullOfOrNull {
                    it
                        .brokenWord()
                }}",
            )
            return (lines.values + read).firstNotNullOfOrNull { it.brokenWord() }
        }
        val faults =
            listOf(DSGridColumns.two, DSGridColumns.three).flatMap { most ->
                WIDTHS.mapNotNull { room ->
                    val word = broken(room, most) ?: return@mapNotNull null
                    val own = cell
                    val count = ((room + gap) / (own.dp + gap)).roundToInt()
                    // One that breaks it in every wider cell too, such as a Navigation Rail, has no use for one.
                    val fits = (1 until count).any { broken((room - gap * (it - 1)) / it, null) == null }
                    if (fits) "$most in $room, a cell of $own: $word" else null
                }
            }
        assertEquals("", faults.joinToString("\n"))
    }

    companion object {
        private val WIDTHS = listOf(240, 288, 340, 400, 480, 560, 640).map { it.dp }

        /** These take the whole window and are never in a cell. */
        private val OVER_THE_WINDOW = setOf("bottomSheet", "modal", "navigationDrawer", "imageViewer")
        /** In the catalogue and not drawn on Android yet, as in `CatalogPending`. Empty again with the component itself. */
        private val OWED = setOf("actionRow")
        private val library = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext)
        private val SCREEN = 320.dp
        private const val TEXT_SCALE = 2f

        /** Closed here, these draw nothing in the page, and a Bottom Fade leaves its place to the page when that scrolls. */
        private val WITHOUT_ROOM = setOf("bottomSheet", "dialog", "modal", "imageViewer", "navigationDrawer", "bottomFade")

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun components(): List<String> = library.catalog.components.map { it.id } - OWED
    }
}

/** The part of a word before a line that ends inside it. */
private fun TextLayoutResult.brokenWord(): String? {
    val text = layoutInput.text.text
    return (0 until lineCount - 1)
        .map { getLineEnd(it) }
        .firstOrNull { it in 1 until text.length && text[it - 1].isLetter() && text[it].isLetter() }
        ?.let { "${text.substring(0, it)}|${text.substring(it)}" }
}

private val glyph = DSGlyph.map
private val picture: Painter = ColorPainter(Color.Gray)
private val labels = listOf("Neighbourhood", "Lighthouse", "Market")
private val document = DSMarkdownDocument(listOf(DSMarkdownBlock.Paragraph(listOf(DSMarkdownInline.Text("Neighbourhood shore")))))
private val menu = listOf(listOf(DSMenuItem("Neighbourhood"), DSMenuItem("Delete")))
private val barActions = labels.map { DSBarAction(glyph, it) {} }
private val places = labels.map { DSNavigationRailItem(glyph, it) }

/** With what makes a component rearrange itself by width: a button at the end, a second part, labels. */
private val gridSamples: Map<String, @Composable () -> Unit> =
    mapOf(
        "text" to { DSText("Neighbourhood lights") },
        "icon" to { DSIcon(glyph) },
        "surface" to { DSSurface { DSText("Neighbourhood") } },
        "divider" to { DSDivider() },
        "image" to { DSImage(picture, "Neighbourhood") },
        "avatar" to { DSAvatar("RO") },
        "avatarGroup" to { DSAvatarGroup(labels.map { DSAvatarGroupItem(it, "RO") }) },
        "skeleton" to { DSSkeleton() },
        "focusRing" to { DSFocusRing { DSText("Neighbourhood") } },
        "button" to { DSButton("Neighbourhood trip", {}, leadingIcon = glyph) },
        "iconButton" to { DSIconButton(glyph, "Neighbourhood", {}, label = DSIconButtonLabel.below) },
        "buttonGroup" to {
            Column {
                DSButtonGroupDistribution.entries.forEach { DSButtonGroup(labels.map { DSButtonGroupItem(it, {}) }, distribution = it) }
            }
        },
        "splitButton" to { DSSplitButton("Neighbourhood", {}, "More", {}) },
        "actionRow" to {
            DSActionRow {
                DSSplitButton("Neighbourhood", {}, "More", {})
                DSButton("Later", {})
                DSButton("Open", {})
            }
        },
        "fab" to { DSFloatingActionButton(glyph, "Neighbourhood note", {}, label = DSFloatingActionButtonLabel.extended) },
        "link" to { DSLink("Neighbourhood guide", {}) },
        "actionTile" to {
            DSActionTile(glyph, "Neighbourhood trip", {}, layout = DSActionTileLayout.inline, caption = "By boat", selected = true) {
                DSButton("Open", {}, size = DSButtonSize.compact)
            }
        },
        "swipeActions" to { DSSwipeActions(trailing = listOf(DSSwipeAction(glyph, "Neighbourhood") {})) { DSListItem("Neighbourhood") } },
        "textInput" to
            { DSTextInput("Neighbourhood", {}, trailing = { DSButton("Plan", {}, size = DSButtonSize.mini, leadingIcon = glyph) }) },
        "textArea" to { DSTextArea("Neighbourhood", {}) },
        "searchField" to { DSSearchField("Neighbourhood", {}, "Clear") },
        "formField" to { DSFormField("Neighbourhood") { DSTextInput("Neighbourhood", {}) } },
        "fieldGroup" to { DSFieldGroup(labels.map { DSGroupField { DSTextInput(it, {}) } }) },
        "switch" to { DSSwitch(true, {}, "Lamps") },
        "checkbox" to { DSCheckbox(true, {}, label = "Neighbourhood lamps") },
        "radioGroup" to { DSRadioGroup(labels, 0, {}) },
        "segmentedControl" to { DSSegmentedControl(labels.map { DSSegment(it) }, 0, {}) },
        "slider" to { DSSlider(0.5f, {}, "Volume") },
        "stepper" to { DSStepper(2, {}, 0..9, "Guests", "Fewer", "More") },
        "select" to { DSSelect(labels, "Neighbourhood", {}) },
        "picker" to { DSPicker(labels.map { DSPickerOption(it, "Open late") }, 0, {}, "Place") },
        "dateTimePicker" to { DSDateAndTimePicker("Start", {}) },
        "chips" to { DSChips(labels.map { DSChip(it) }) },
        "inputChips" to { DSInputChips(labels.map { DSChip(it) }, {}, "", {}, { "Remove $it" }) },
        "codeInput" to { DSCodeInput("12", {}) },
        "listItem" to
            { DSListItem("Neighbourhood", trailing = DSListItemTrailing.value, trailingValue = "1,250.00", subtitle = "Two beds") },
        "listGroup" to { DSListGroup(header = "Places") { labels.forEach { row { DSListItem(it) } } } },
        "sectionHeader" to { DSSectionHeader("Neighbourhood") },
        "keyValueRow" to { DSKeyValueRow("Neighbourhood", "4 km") },
        "treeRow" to {
            DSTreeRow(
                listOf(DSTreeRowItem("Neighbourhood", items = listOf(DSTreeRowItem("Pier")), open = true)),
                "Places",
                {},
            )
        },
        "reorderableList" to {
            DSReorderableList(
                labels.map { DSReorderableListRow(it) { DSListItem(it) } },
                { _, _ -> },
                "Places",
                words,
            )
        },
        "accordion" to { DSAccordion(labels.map { DSAccordionItem(it, "Open every day") }) },
        "table" to { DSTable(labels.map { DSTableColumn(it) }, listOf(labels.map { DSTableCell(it) }), "Places") },
        "featureItem" to { DSFeatureItem(glyph, "Neighbourhood", "One at every gate") },
        "stepList" to { DSStepList(labels.map { DSStep(it, DSStepState.current, "Now") }, { it.name }) },
        "card" to { DSCard { DSText("Neighbourhood") } },
        "selectableCard" to { DSSelectableCard("Neighbourhood", true, {}) },
        "tag" to { DSTag("Neighbourhood") },
        "badge" to { DSBadge(kind = DSBadgeKind.count, count = 3) },
        "statTile" to { DSStatTile("1,250.00", "Neighbourhood", trend = DSStatTileTrend.up, delta = "+12%") },
        "charts" to { DSCharts(labels.map { DSChartsPoint(it, 2.0, "2") }, "Steps", kind = DSChartsKind.proportion) },
        "meter" to { DSMeter(0.5f, "Neighbourhood", valueText = "50%") },
        "mediaTile" to { DSMediaTile(picture, {}, title = "Neighbourhood walks", caption = "Six easy routes") },
        "carousel" to { DSCarousel(labels.map { { DSText(it) } }) },
        "pageIndicator" to { DSPageIndicator(4, 1) },
        "codeSnippet" to { DSCodeSnippet("neighbourhood build", "Copy", "Copied") },
        "renderedMarkdown" to { DSRenderedMarkdown(document, "Picture", "Copy", "Copied", "Table", {}) },
        "chatMessage" to
            {
                DSChatMessage(
                    text = "In the neighbourhood",
                    kind = DSChatMessageKind.received,
                    sender = "Robin",
                    avatar = { DSAvatar("RO") },
                )
            },
        "chatThread" to { DSChatThread(listOf(DSChatThreadItem.Date("day", "Neighbourhood")), "New", Modifier.height(TALL)) },
        "clampedContent" to { DSClampedContent("Show more") { DSText("Neighbourhood") } },
        "pictureOverlay" to { DSPictureOverlay({ DSImage(picture, null) }, title = "Neighbourhood", topEnd = { DSTag("New") }) },
        "spinner" to { DSSpinner() },
        "progressBar" to { DSProgressBar(0.5f) },
        "progressRing" to { DSProgressRing(0.5f, "Half") },
        "inlineNotice" to {
            DSInlineNotice(
                "Neighbourhood",
                body = "From noon",
                action = DSInlineNoticeAction.button,
                actionLabel = "Plan",
                dismissLabel = "Close",
            )
        },
        "banner" to { DSBanner("Neighbourhood boats", action = DSBannerAction.button, actionLabel = "Times") },
        "snackbar" to { DSSnackbar("Neighbourhood saved", action = DSSnackbarAction.button, actionLabel = "Undo") },
        "emptyState" to { DSEmptyState("Neighbourhood") },
        "statusStack" to { DSStatusStack(labels.map { DSStatusNotice(it, it) }, false, {}, "News", { "$it more" }, "Less") },
        "statusLabel" to { DSStatusLabel("Neighbourhood") },
        "pullToRefresh" to { DSPullToRefresh(false, {}, "Refresh", "Refreshing", rememberScrollState()) { DSText("Neighbourhood") } },
        "topBar" to
            { DSTopBar("Neighbourhood", subtitle = "Open", leading = DSTopBarLeading.back, leadingLabel = "Back", actions = barActions) },
        "pageHeader" to { DSPageHeader("Neighbourhood") },
        "tabBar" to { DSTabBar(labels.map { DSTabBarItem(glyph, it) }, 0, {}) },
        "tabs" to { DSTabs(labels.map { DSTabsItem(it) }, 0, {}) },
        "navigationRail" to { DSNavigationRail(places, 0, {}, "Places", Modifier.height(TALL)) },
        "navigationDrawer" to { DSNavigationDrawer(false, {}, listOf(DSNavigationDrawerSection(places)), 0, {}, "Places") },
        "breadcrumbs" to { DSBreadcrumbs(labels, {}, "Path", "More") },
        "miniPlayer" to { DSMiniPlayer(picture, "Neighbourhood Ferry", labels.map { DSMiniPlayerAction(glyph, it) {} }, {}) },
        "toolbar" to { DSToolbar(barActions) },
        "floatingDock" to { DSFloatingDock(barActions) },
        "splitPane" to { DSSplitPane("Places", "Closed", Modifier.height(TALL), primary = { DSText("Neighbourhood") }) { DSText("Pier") } },
        "mediaHeader" to { DSMediaHeader({ DSImage(picture, null) }, "Neighbourhood") },
        "bottomSheet" to { DSBottomSheet(false, {}) { DSText("Neighbourhood") } },
        "dialog" to { DSDialog(false, {}, "Leave", "Now", listOf(DSOverlayAction("Leave") {})) },
        "modal" to { DSModal(false, {}, "Leave", "Close") { DSText("Neighbourhood") } },
        "menu" to { DSMenu(false, {}, menu, "More") { DSText("Neighbourhood") } },
        "contextMenu" to { DSContextMenu(false, {}, menu, "More", "Open") { DSText("Neighbourhood") } },
        "popover" to { DSPopover(false, {}, "More", anchor = { DSText("Neighbourhood") }) { DSText("Pier") } },
        "tooltip" to { DSTooltip("Neighbourhood", anchor = { DSText("Neighbourhood") }) },
        "imageViewer" to { DSImageViewer(false, {}, listOf(DSViewerPicture(picture, "Neighbourhood")), 1, {}, "Pictures", viewerLabels) },
        "screenScaffold" to { DSScreenScaffold(Modifier.height(TALL)) { DSText("Neighbourhood") } },
        "readableColumn" to { DSReadableColumn { DSText("Neighbourhood") } },
        "flowLayout" to { DSFlowLayout { labels.forEach { DSText(it) } } },
        "grid" to { DSGrid { labels.forEach { DSText(it) } } },
        "bottomFade" to { DSBottomFade() },
        "splitRow" to { DSSplitRow({ DSText("Neighbourhood") }, { DSButton("Open", {}) }) },
        "edgeToEdge" to { DSEdgeToEdge { DSText("Neighbourhood") } },
        "pageSection" to { DSPageSection { DSText("Neighbourhood") } },
    )

/** For what fills the height of its place, and so needs one. */
private val TALL = 400.dp

private val viewerLabels = DSImageViewerLabels("Close", "In", "Out", "Previous", "Next") { number, count -> "$number of $count" }

private val words =
    DSReorderableListWords(
        handle = { it },
        lifted = { name, _, _ -> name },
        moved = { place, _ -> "$place" },
        dropped = { name, _, _ -> name },
        cancelled = { name, _, _ -> name },
        moveUp = "Up",
        moveDown = "Down",
        moveToTop = "Top",
        moveToBottom = "Bottom",
    )
