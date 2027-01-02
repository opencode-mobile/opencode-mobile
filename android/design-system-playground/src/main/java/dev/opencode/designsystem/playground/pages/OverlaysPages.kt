package dev.opencode.designsystem.playground.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.inputs.DSCheckbox
import dev.opencode.designsystem.components.inputs.DSFormField
import dev.opencode.designsystem.components.inputs.DSRadioGroup
import dev.opencode.designsystem.components.inputs.DSSearchField
import dev.opencode.designsystem.components.inputs.DSTextInput
import dev.opencode.designsystem.components.layout.DSScreenScaffold
import dev.opencode.designsystem.components.navigation.DSBarAction
import dev.opencode.designsystem.components.navigation.DSForcedItem
import dev.opencode.designsystem.components.navigation.DSTabBar
import dev.opencode.designsystem.components.navigation.DSTabBarItem
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.overlays.DSBottomSheet
import dev.opencode.designsystem.components.overlays.DSBottomSheetDetent
import dev.opencode.designsystem.components.overlays.DSBottomSheetEdge
import dev.opencode.designsystem.components.overlays.DSDialog
import dev.opencode.designsystem.components.overlays.DSDialogKind
import dev.opencode.designsystem.components.overlays.DSInlineOverlays
import dev.opencode.designsystem.components.overlays.DSMenu
import dev.opencode.designsystem.components.overlays.DSMenuItem
import dev.opencode.designsystem.components.overlays.DSMenuItemKind
import dev.opencode.designsystem.components.overlays.DSMenuSection
import dev.opencode.designsystem.components.overlays.DSOverlayAction
import dev.opencode.designsystem.components.overlays.DSTooltip
import dev.opencode.designsystem.components.overlays.DSTooltipEdge
import dev.opencode.designsystem.components.primitives.DSDivider
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.draw.DSInteractionState
import dev.opencode.designsystem.playground.Block
import dev.opencode.designsystem.playground.ComponentSample
import dev.opencode.designsystem.playground.SettingSection
import dev.opencode.designsystem.playground.Specimen
import dev.opencode.designsystem.spec.DSBottomSheetLook
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

val OverlaysPages: PageMap =
    mapOf(
        "bottomSheet" to
            ComponentSample(
                extra = {
                    Block("leadingAction") { Framed { LedSheet() } }
                    SheetParts()
                },
                settings = { SheetSettings() },
            ) {
                val detent = it.variant<DSBottomSheetDetent>("detent")
                val edge = it.variant<DSBottomSheetEdge>("edge")
                if (it.state == "closed") {
                    Trigger("Open sheet") { open, close -> SampleSheet(detent, open, close, edge) }
                } else if (edge == DSBottomSheetEdge.aboveBar) {
                    SheetOverPlaces(held = true, dragging = it.state == "dragging")
                } else {
                    ChromeFrame(height = 460.dp) {
                        DSInlineOverlays(dragging = it.state == "dragging") { SampleSheet(detent, edge = edge) }
                    }
                }
            },
        "dialog" to
            ComponentSample(extra = { LedDialogs() }, settings = { DialogSettings() }) {
                val kind = it.variant<DSDialogKind>("kind")
                if (it.state == "closed") {
                    Trigger(dialogTriggers.getValue(kind)) { open, close -> SampleDialog(kind, open, close) }
                } else {
                    ChromeFrame(height = 460.dp) { DSInlineOverlays { SampleDialog(kind) } }
                }
            },
        "menu" to
            ComponentSample(
                holdsStates = true,
                extra = { OpenMenus() },
                settings = { SettingSection("menu", "material") { OpenMenu(DSMenuItemKind.icon) } },
            ) {
                val item = it.variant<DSMenuItemKind>("item")
                when (it.state) {
                    "closed" -> SampleMenu(item)
                    "pressed" -> DSForcedItem(1, DSInteractionState.pressed) { OpenMenu(item) }
                    else -> OpenMenu(item, disabled = !it.enabled)
                }
            },
        "tooltip" to
            ComponentSample {
                val edge = it.variant<DSTooltipEdge>("edge")
                if (it.state == "shown") {
                    ChromeFrame(height = 150.dp, page = {}) {
                        Column(Modifier.align(Alignment.Center)) { DSInlineOverlays { SampleTooltip(edge) } }
                    }
                } else {
                    SampleTooltip(edge)
                }
            },
    )

@Composable
private fun Framed(overlay: @Composable () -> Unit) = ChromeFrame(height = 460.dp) { DSInlineOverlays { overlay() } }

@Composable
private fun LedSheet() =
    DSBottomSheet(
        open = true,
        onDismiss = {},
        title = "Sort places",
        leadingAction = DSOverlayAction("Reset", DSButtonEmphasis.danger) {},
        actions = listOf(DSOverlayAction("Cancel", DSButtonEmphasis.secondary) {}, DSOverlayAction("Apply") {}),
    ) { SortChoices() }

/** Sorting places in a frame of its own, for the looks of the sheet. */
@Composable
internal fun LookedSheet(look: DSBottomSheetLook?) = Framed { SampleSheet(DSBottomSheetDetent.content, look = look) }

private val closeButton = DSBarAction(DSGlyph.close, "Close", DSIconButtonEmphasis.secondary) {}

@Composable
private fun SheetParts() {
    Block("headEnd") { Framed { HeadedSheet("Sort places") } }
    Block("headStart and headEnd, a long word") {
        Framed { HeadedSheet("Neighbourhoodwide-announcements", DSBarAction(DSGlyph.arrowLeft, "Back") {}) }
    }
    Block("foot") {
        ChromeFrame(height = 520.dp) {
            DSInlineOverlays { HeadedSheet("Sort places", actions = listOf(DSOverlayAction("Done") {})) { ReverseRow() } }
        }
    }
    Block("without a title") { Framed { UntitledSheet() } }
    Block("aboveBar, open it and use the bar") { SheetOverPlaces() }
}

@Composable
private fun ReverseRow() {
    var on by rememberSaveable { mutableStateOf(false) }
    DSCheckbox(on, { on = it }, label = "In reverse order")
}

@Composable
private fun HeadedSheet(
    title: String,
    headStart: DSBarAction? = null,
    actions: List<DSOverlayAction> = emptyList(),
    foot: (@Composable ColumnScope.() -> Unit)? = null,
) = DSBottomSheet(
    open = true,
    onDismiss = {},
    title = title,
    headStart = headStart,
    headEnd = listOf(closeButton),
    actions = actions,
    foot = foot,
) { SortChoices() }

@Composable
private fun UntitledSheet() = DSBottomSheet(open = true, onDismiss = {}, accessibilityLabel = "Sort places") { SortChoices() }

/** A screen with a Tab Bar that works, and a sheet over it, which is [held] open or has a button. */
@Composable
private fun SheetOverPlaces(
    held: Boolean = false,
    dragging: Boolean = false,
) = ChromeFrame(height = 560.dp, page = {}) {
    var place by rememberSaveable { mutableIntStateOf(0) }
    var open by rememberSaveable { mutableStateOf(held) }
    val names = listOf("Places", "Trips", "Saved")
    DSScreenScaffold(
        topBar = { DSTopBar(names[place]) },
        bottomBar = {
            val glyphs = listOf(DSGlyph.map, DSGlyph.calendar, DSGlyph.heart)
            DSTabBar(names.zip(glyphs) { name, glyph -> DSTabBarItem(glyph, name) }, place, { place = it })
        },
    ) {
        DSButton("Sort", { open = true }, emphasis = DSButtonEmphasis.secondary)
        val sheet: @Composable () -> Unit = {
            SampleSheet(DSBottomSheetDetent.content, open, { open = false }, DSBottomSheetEdge.aboveBar)
        }
        if (held) DSInlineOverlays(dragging) { sheet() } else sheet()
    }
}

@Composable
private fun SheetSettings() {
    SettingSection("bottomSheet", "padX", values = listOf("md", "screen", "xl")) { Framed { SampleSheet(DSBottomSheetDetent.content) } }
    SettingSection("bottomSheet", "inset", values = listOf("sm", "lg")) {
        Framed { SampleSheet(DSBottomSheetDetent.content, edge = DSBottomSheetEdge.floating) }
    }
    SettingSection("bottomSheet", "foot") { Framed { SampleSheet(DSBottomSheetDetent.content, edge = DSBottomSheetEdge.floating) } }
    SettingSection("bottomSheet", "grabber", hint = "Without a title.") { Framed { UntitledSheet() } }
    SettingSection("bottomSheet", "material") { Framed { SampleSheet(DSBottomSheetDetent.content) } }
    SettingSection("bottomSheet", "material", hint = "With things to fill in.") {
        ChromeFrame(height = 620.dp) { DSInlineOverlays { FilterSheet() } }
    }
}

/** Fields and choices on a sheet, which keep a ground of their own on glass. */
@Composable
private fun FilterSheet() =
    DSBottomSheet(
        open = true,
        onDismiss = {},
        title = "Filter walks",
        actions = listOf(DSOverlayAction("Apply") {}),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(DSTheme.space.md)) {
            DSSearchField("", {}, clearLabel = "Clear", placeholder = "Search places")
            DSFormField("Longest walk", error = "Enter a number") { DSTextInput("", {}, placeholder = "10 km", error = true) }
            DSCheckbox(false, {}, label = "Only walks with a ferry")
            DSCheckbox(true, {}, label = "Dogs allowed")
            DSRadioGroup(listOf("In kilometres", "In miles"), 0, {})
        }
    }

@Composable
private fun LedDialog(leading: String = "Discard") =
    DSDialog(
        open = true,
        onDismiss = {},
        title = "Leave without saving?",
        body = "The changes to this trip are not saved yet.",
        leadingAction = DSOverlayAction(leading, DSButtonEmphasis.danger) {},
        actions = listOf(DSOverlayAction("Stay", DSButtonEmphasis.secondary) {}, DSOverlayAction("Save") {}),
        kind = DSDialogKind.confirm,
    )

@Composable
private fun LedDialogs() =
    Block("leadingAction") {
        Framed { LedDialog() }
        Specimen("too long for one line") { Framed { LedDialog("Throw the changes away") } }
    }

@Composable
private fun DialogSettings() = SettingSection("dialog", "actions") { Framed { LedDialog() } }

private val dialogTriggers =
    mapOf(DSDialogKind.alert to "Show alert", DSDialogKind.confirm to "Ask to confirm", DSDialogKind.destructive to "Delete trip")

@Composable
private fun SampleMenu(item: DSMenuItemKind) {
    var open by rememberSaveable { mutableStateOf(false) }
    DSMenu(open, { open = false }, menuSections(item), "Actions") {
        DSButton(if (item == DSMenuItemKind.checked) "Sort" else "Actions", { open = true }, emphasis = DSButtonEmphasis.secondary)
    }
}

@Composable
private fun OpenMenus() {
    Block("open, by item") { DSMenuItemKind.entries.forEach { item -> Specimen(item.name) { OpenMenu(item) } } }
    Block("heading, subtitle, shortcut and count") { OpenMenu(fullMenu()) }
}

@Composable
private fun OpenMenu(
    item: DSMenuItemKind,
    disabled: Boolean = false,
) = OpenMenu(menuSections(item, disabled))

private fun fullMenu(): List<List<DSMenuItem>> {
    val icon = DSMenuItemKind.icon
    return listOf(
        DSMenuSection(
            listOf(
                DSMenuItem("Rename", icon, DSGlyph.edit, shortcut = "R"),
                DSMenuItem("Photos", icon, DSGlyph.share, count = 12, countLabel = "12 photos"),
            ),
            heading = "This walk",
        ),
        DSMenuSection(
            listOf(DSMenuItem("Offline map", subtitle = "Needs 40 MB", enabled = false)),
            heading = "On this phone",
            divider = false,
        ),
        listOf(DSMenuItem("Delete", DSMenuItemKind.danger, DSGlyph.trash)),
    )
}

@Composable
private fun OpenMenu(sections: List<List<DSMenuItem>>) {
    ChromeFrame(height = 370.dp) {
        DSInlineOverlays {
            DSMenu(
                open = true,
                onDismiss = {},
                sections = sections,
                accessibilityLabel = "Actions",
                modifier = Modifier.align(Alignment.TopEnd).padding(top = DSTheme.size.controlLg + DSTheme.space.lg),
            ) {}
        }
    }
}

@Composable
private fun SampleSheet(
    detent: DSBottomSheetDetent,
    open: Boolean = true,
    close: () -> Unit = {},
    edge: DSBottomSheetEdge = DSBottomSheetEdge.attached,
    look: DSBottomSheetLook? = null,
) {
    DSBottomSheet(
        open = open,
        onDismiss = close,
        title = "Sort places",
        detent = detent,
        edge = edge,
        look = look,
        actions = listOf(DSOverlayAction("Done", onClick = close)),
    ) {
        SortChoices()
    }
}

@Composable
private fun SortChoices() {
    val choices =
        listOf(
            "Nearest first" to "By walking time",
            "Newest first" to "By the day you saved it",
            "By name" to "A to Z",
        )
    Column(verticalArrangement = Arrangement.spacedBy(DSTheme.space.md)) {
        choices.forEachIndexed { index, (title, detail) ->
            if (index > 0) DSDivider()
            Column(verticalArrangement = Arrangement.spacedBy(DSTheme.space.xxs)) {
                DSText(title)
                DSText(detail, role = DSTextRole.caption, tone = DSTextTone.muted)
            }
        }
    }
}

@Composable
private fun SampleDialog(
    kind: DSDialogKind,
    open: Boolean = true,
    close: () -> Unit = {},
) {
    fun action(
        label: String,
        emphasis: DSButtonEmphasis = DSButtonEmphasis.primary,
    ) = DSOverlayAction(label, emphasis, onClick = close)
    when (kind) {
        DSDialogKind.alert ->
            DSDialog(
                open = open,
                onDismiss = close,
                title = "Ferry cancelled",
                body = "The evening ferry does not run today. The next one leaves at seven tomorrow.",
                actions = listOf(action("OK")),
                kind = kind,
            )
        DSDialogKind.confirm ->
            DSDialog(
                open = open,
                onDismiss = close,
                title = "Leave without saving?",
                body = "The changes to this trip are not saved yet.",
                actions = listOf(action("Stay", DSButtonEmphasis.secondary), action("Leave")),
                kind = kind,
            )
        DSDialogKind.destructive ->
            DSDialog(
                open = open,
                onDismiss = close,
                title = "Delete this trip?",
                body = "Its route, notes and photos go with it. This cannot be undone.",
                actions = listOf(action("Cancel", DSButtonEmphasis.secondary), action("Delete", DSButtonEmphasis.danger)),
                kind = kind,
            )
    }
}

@Composable
private fun menuSections(
    item: DSMenuItemKind,
    disabled: Boolean = false,
): List<List<DSMenuItem>> {
    var sort by rememberSaveable { mutableIntStateOf(0) }
    val icon = DSMenuItemKind.icon
    return when (item) {
        DSMenuItemKind.plain ->
            listOf(
                listOf(DSMenuItem("Rename"), DSMenuItem("Duplicate", enabled = !disabled), DSMenuItem("Move to folder")),
                listOf(DSMenuItem("Print")),
            )
        DSMenuItemKind.icon ->
            listOf(
                listOf(
                    DSMenuItem("Rename", icon, DSGlyph.edit),
                    DSMenuItem("Duplicate", icon, DSGlyph.copy),
                    DSMenuItem("Move to folder", icon, DSGlyph.folder),
                ),
                listOf(DSMenuItem("Share", icon, DSGlyph.share)),
            )
        DSMenuItemKind.checked ->
            listOf(
                listOf("Nearest first", "Newest first", "By name").mapIndexed { index, label ->
                    DSMenuItem(label, item, checked = index == sort) { sort = index }
                },
            )
        DSMenuItemKind.danger ->
            listOf(
                listOf(DSMenuItem("Rename", icon, DSGlyph.edit), DSMenuItem("Share", icon, DSGlyph.share)),
                listOf(DSMenuItem("Delete", item, DSGlyph.trash)),
            )
    }
}

@Composable
private fun SampleTooltip(edge: DSTooltipEdge) {
    DSTooltip("Mark as favourite", edge = edge) { DSIconButton(DSGlyph.star, "Favourite", {}) }
}
