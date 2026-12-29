package dev.opencode.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.actions.DSActionTile
import dev.opencode.designsystem.components.actions.DSActionTileLayout
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonGroup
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
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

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

    companion object {
        private val library = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext)
        private val SCREEN = 320.dp
        private const val TEXT_SCALE = 2f

        /** Closed here, these draw nothing in the page, and a Bottom Fade leaves its place to the page when that scrolls. */
        private val WITHOUT_ROOM = setOf("bottomSheet", "dialog", "modal", "imageViewer", "navigationDrawer", "bottomFade")

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun components(): List<String> = library.catalog.components.map { it.id }
    }
}

private val glyph = DSGlyph.map
private val picture: Painter = ColorPainter(Color.Gray)
private val labels = listOf("Harbour", "Lighthouse", "Market")
private val document = DSMarkdownDocument(listOf(DSMarkdownBlock.Paragraph(listOf(DSMarkdownInline.Text("Along the shore")))))
private val menu = listOf(listOf(DSMenuItem("Rename"), DSMenuItem("Delete")))
private val barActions = labels.map { DSBarAction(glyph, it) {} }
private val places = labels.map { DSNavigationRailItem(glyph, it) }

/** With what makes a component rearrange itself by width: a button at the end, a second part, labels. */
private val gridSamples: Map<String, @Composable () -> Unit> =
    mapOf(
        "text" to { DSText("Harbour lights") },
        "icon" to { DSIcon(glyph) },
        "surface" to { DSSurface { DSText("Harbour") } },
        "divider" to { DSDivider() },
        "image" to { DSImage(picture, "Harbour") },
        "avatar" to { DSAvatar("RO") },
        "avatarGroup" to { DSAvatarGroup(labels.map { DSAvatarGroupItem(it, "RO") }) },
        "skeleton" to { DSSkeleton() },
        "focusRing" to { DSFocusRing { DSText("Harbour") } },
        "button" to { DSButton("Plan a trip", {}, leadingIcon = glyph) },
        "iconButton" to { DSIconButton(glyph, "Card number", {}, label = DSIconButtonLabel.below) },
        "buttonGroup" to { DSButtonGroup(labels.map { DSButtonGroupItem(it, {}) }) },
        "splitButton" to { DSSplitButton("Send now", {}, "More", {}) },
        "fab" to { DSFloatingActionButton(glyph, "New note", {}, label = DSFloatingActionButtonLabel.extended) },
        "link" to { DSLink("Read the guide", {}) },
        "actionTile" to {
            DSActionTile(glyph, "Plan a trip", {}, layout = DSActionTileLayout.inline, caption = "By boat", selected = true) {
                DSButton("Open", {}, size = DSButtonSize.compact)
            }
        },
        "swipeActions" to { DSSwipeActions(trailing = listOf(DSSwipeAction(glyph, "Delete") {})) { DSListItem("Harbour") } },
        "textInput" to { DSTextInput("Harbour", {}, trailing = { DSButton("Plan", {}, size = DSButtonSize.mini, leadingIcon = glyph) }) },
        "textArea" to { DSTextArea("Harbour", {}) },
        "searchField" to { DSSearchField("Harbour", {}, "Clear") },
        "formField" to { DSFormField("Name") { DSTextInput("Harbour", {}) } },
        "fieldGroup" to { DSFieldGroup(labels.map { DSGroupField { DSTextInput(it, {}) } }) },
        "switch" to { DSSwitch(true, {}, "Lamps") },
        "checkbox" to { DSCheckbox(true, {}, label = "Lamps on") },
        "radioGroup" to { DSRadioGroup(labels, 0, {}) },
        "segmentedControl" to { DSSegmentedControl(labels.map { DSSegment(it) }, 0, {}) },
        "slider" to { DSSlider(0.5f, {}, "Volume") },
        "stepper" to { DSStepper(2, {}, 0..9, "Guests", "Fewer", "More") },
        "select" to { DSSelect(labels, "Harbour", {}) },
        "picker" to { DSPicker(labels.map { DSPickerOption(it, "Open late") }, 0, {}, "Place") },
        "dateTimePicker" to { DSDateAndTimePicker("Start", {}) },
        "chips" to { DSChips(labels.map { DSChip(it) }) },
        "inputChips" to { DSInputChips(labels.map { DSChip(it) }, {}, "", {}, { "Remove $it" }) },
        "codeInput" to { DSCodeInput("12", {}) },
        "listItem" to { DSListItem("Harbour", trailing = DSListItemTrailing.value, trailingValue = "1,250.00", subtitle = "Two beds") },
        "listGroup" to { DSListGroup(header = "Places") { labels.forEach { row { DSListItem(it) } } } },
        "sectionHeader" to { DSSectionHeader("Places") },
        "keyValueRow" to { DSKeyValueRow("Distance", "4 km") },
        "treeRow" to { DSTreeRow(listOf(DSTreeRowItem("Harbour", items = listOf(DSTreeRowItem("Pier")), open = true)), "Places", {}) },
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
        "featureItem" to { DSFeatureItem(glyph, "Lamps", "One at every gate") },
        "stepList" to { DSStepList(labels.map { DSStep(it, DSStepState.current, "Now") }, { it.name }) },
        "card" to { DSCard { DSText("Harbour") } },
        "selectableCard" to { DSSelectableCard("Harbour", true, {}) },
        "tag" to { DSTag("Open late") },
        "badge" to { DSBadge(kind = DSBadgeKind.count, count = 3) },
        "statTile" to { DSStatTile("1,250.00", "Steps", trend = DSStatTileTrend.up, delta = "+12%") },
        "charts" to { DSCharts(labels.map { DSChartsPoint(it, 2.0, "2") }, "Steps", kind = DSChartsKind.proportion) },
        "meter" to { DSMeter(0.5f, "Battery", valueText = "50%") },
        "mediaTile" to { DSMediaTile(picture, {}, title = "Hill walks", caption = "Six easy routes") },
        "carousel" to { DSCarousel(labels.map { { DSText(it) } }) },
        "pageIndicator" to { DSPageIndicator(4, 1) },
        "codeSnippet" to { DSCodeSnippet("npm run build", "Copy", "Copied") },
        "renderedMarkdown" to { DSRenderedMarkdown(document, "Picture", "Copy", "Copied", "Table", {}) },
        "chatMessage" to
            { DSChatMessage(text = "On my way", kind = DSChatMessageKind.received, sender = "Robin", avatar = { DSAvatar("RO") }) },
        "chatThread" to { DSChatThread(listOf(DSChatThreadItem.Date("day", "Today")), "New", Modifier.height(TALL)) },
        "clampedContent" to { DSClampedContent("Show more") { DSText("Harbour") } },
        "pictureOverlay" to { DSPictureOverlay({ DSImage(picture, null) }, title = "Harbour", topEnd = { DSTag("New") }) },
        "spinner" to { DSSpinner() },
        "progressBar" to { DSProgressBar(0.5f) },
        "progressRing" to { DSProgressRing(0.5f, "Half") },
        "inlineNotice" to {
            DSInlineNotice("Rain", body = "From noon", action = DSInlineNoticeAction.button, actionLabel = "Plan", dismissLabel = "Close")
        },
        "banner" to { DSBanner("Boats are late", action = DSBannerAction.button, actionLabel = "Times") },
        "snackbar" to { DSSnackbar("Saved", action = DSSnackbarAction.button, actionLabel = "Undo") },
        "emptyState" to { DSEmptyState("No boats") },
        "statusStack" to { DSStatusStack(labels.map { DSStatusNotice(it, it) }, false, {}, "News", { "$it more" }, "Less") },
        "statusLabel" to { DSStatusLabel("Working") },
        "pullToRefresh" to { DSPullToRefresh(false, {}, "Refresh", "Refreshing", rememberScrollState()) { DSText("Harbour") } },
        "topBar" to { DSTopBar("Harbour", subtitle = "Open", leading = DSTopBarLeading.back, leadingLabel = "Back", actions = barActions) },
        "pageHeader" to { DSPageHeader("Harbour") },
        "tabBar" to { DSTabBar(labels.map { DSTabBarItem(glyph, it) }, 0, {}) },
        "tabs" to { DSTabs(labels.map { DSTabsItem(it) }, 0, {}) },
        "navigationRail" to { DSNavigationRail(places, 0, {}, "Places", Modifier.height(TALL)) },
        "navigationDrawer" to { DSNavigationDrawer(false, {}, listOf(DSNavigationDrawerSection(places)), 0, {}, "Places") },
        "breadcrumbs" to { DSBreadcrumbs(labels, {}, "Path", "More") },
        "miniPlayer" to { DSMiniPlayer(picture, "Night Ferry", labels.map { DSMiniPlayerAction(glyph, it) {} }, {}) },
        "toolbar" to { DSToolbar(barActions) },
        "floatingDock" to { DSFloatingDock(barActions) },
        "splitPane" to { DSSplitPane("Places", "Closed", Modifier.height(TALL), primary = { DSText("Harbour") }) { DSText("Pier") } },
        "mediaHeader" to { DSMediaHeader({ DSImage(picture, null) }, "Harbour") },
        "bottomSheet" to { DSBottomSheet(false, {}) { DSText("Harbour") } },
        "dialog" to { DSDialog(false, {}, "Leave", "Now", listOf(DSOverlayAction("Leave") {})) },
        "modal" to { DSModal(false, {}, "Leave", "Close") { DSText("Harbour") } },
        "menu" to { DSMenu(false, {}, menu, "More") { DSText("Harbour") } },
        "contextMenu" to { DSContextMenu(false, {}, menu, "More", "Open") { DSText("Harbour") } },
        "popover" to { DSPopover(false, {}, "More", anchor = { DSText("Harbour") }) { DSText("Pier") } },
        "tooltip" to { DSTooltip("Open late", anchor = { DSText("Harbour") }) },
        "imageViewer" to { DSImageViewer(false, {}, listOf(DSViewerPicture(picture, "Harbour")), 1, {}, "Pictures", viewerLabels) },
        "screenScaffold" to { DSScreenScaffold(Modifier.height(TALL)) { DSText("Harbour") } },
        "readableColumn" to { DSReadableColumn { DSText("Harbour") } },
        "flowLayout" to { DSFlowLayout { labels.forEach { DSText(it) } } },
        "grid" to { DSGrid { labels.forEach { DSText(it) } } },
        "bottomFade" to { DSBottomFade() },
        "splitRow" to { DSSplitRow({ DSText("Harbour") }, { DSButton("Open", {}) }) },
        "edgeToEdge" to { DSEdgeToEdge { DSText("Harbour") } },
        "pageSection" to { DSPageSection { DSText("Harbour") } },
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
