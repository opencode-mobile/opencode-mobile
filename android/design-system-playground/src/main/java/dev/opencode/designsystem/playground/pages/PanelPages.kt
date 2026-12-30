package dev.opencode.designsystem.playground.pages

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.DSLink
import dev.opencode.designsystem.components.inputs.DSCheckbox
import dev.opencode.designsystem.components.inputs.DSFormField
import dev.opencode.designsystem.components.inputs.DSFormFieldRequirement
import dev.opencode.designsystem.components.inputs.DSTextArea
import dev.opencode.designsystem.components.inputs.DSTextInput
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLeading
import dev.opencode.designsystem.components.lists.DSListItemLines
import dev.opencode.designsystem.components.navigation.DSBarAction
import dev.opencode.designsystem.components.navigation.DSBarButton
import dev.opencode.designsystem.components.navigation.DSBarItem
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.overlays.DSContextMenu
import dev.opencode.designsystem.components.overlays.DSImageViewer
import dev.opencode.designsystem.components.overlays.DSImageViewerLabels
import dev.opencode.designsystem.components.overlays.DSInlineOverlays
import dev.opencode.designsystem.components.overlays.DSMenuItem
import dev.opencode.designsystem.components.overlays.DSMenuItemKind
import dev.opencode.designsystem.components.overlays.DSModal
import dev.opencode.designsystem.components.overlays.DSModalLeading
import dev.opencode.designsystem.components.overlays.DSOverlayAction
import dev.opencode.designsystem.components.overlays.DSPopover
import dev.opencode.designsystem.components.overlays.DSPopoverAlign
import dev.opencode.designsystem.components.overlays.DSPopoverEdge
import dev.opencode.designsystem.components.overlays.DSViewerPicture
import dev.opencode.designsystem.components.primitives.DSSamplePicture
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.playground.BackdropPage
import dev.opencode.designsystem.playground.Block
import dev.opencode.designsystem.playground.ComponentSample
import dev.opencode.designsystem.playground.SettingSection
import dev.opencode.designsystem.playground.Specimen
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSModalLook
import dev.opencode.designsystem.theme.DSTheme

internal val PanelPages: PageMap =
    mapOf(
        "modal" to
            ComponentSample(extra = { ModalActions() }, settings = { ModalSettings() }) {
                val leading = it.variant<DSModalLeading>("leading")
                if (it.state == "closed") {
                    Trigger("New trip") { open, close -> TripModal(leading, open = open, close = close) }
                } else {
                    Framed { TripModal(leading) }
                }
            },
        "popover" to
            ComponentSample(settings = { PopoverSettings() }) {
                val edge = it.variant<DSPopoverEdge>("edge")
                val align = it.variant<DSPopoverAlign>("align")
                if (it.state == "closed") StreakPopover(edge, align) else OpenPopover(edge, align)
            },
        "contextMenu" to
            ComponentSample({ it.state == "closed" }, settings = { ContextMenuSettings() }) {
                if (it.state == "closed") WalkMenu() else OpenContextMenu()
            },
        "imageViewer" to
            ComponentSample(settings = { ViewerSettings() }) {
                if (it.state == "closed") {
                    Trigger("Show photos") { open, close -> SampleViewer(open, close) }
                } else {
                    Framed(zoomed = it.state == "zoomed") { SampleViewer() }
                }
            },
    )

@Composable
private fun Framed(
    zoomed: Boolean = false,
    overlay: @Composable () -> Unit,
) = ChromeFrame(height = 460.dp) { DSInlineOverlays(viewerZoomed = zoomed) { overlay() } }

/** Room that grows with the text size. */
@Composable
private fun Dp.withText(): Dp = this * LocalDensity.current.fontScale.coerceAtLeast(1f)

/** A button that opens the overlay [content] draws. */
@Composable
internal fun Trigger(
    label: String,
    content: @Composable (open: Boolean, close: () -> Unit) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    DSButton(label, { open = true }, emphasis = DSButtonEmphasis.secondary)
    content(open) { open = false }
}

// ---------- Modal ----------

@Composable
private fun TripModal(
    leading: DSModalLeading = DSModalLeading.close,
    action: DSBarItem? = null,
    open: Boolean = true,
    close: () -> Unit = {},
    headEnd: List<DSBarItem> = emptyList(),
    foot: (@Composable ColumnScope.() -> Unit)? = null,
    look: DSModalLook? = null,
) = DSModal(
    open = open,
    onDismiss = close,
    title = "New trip",
    leadingLabel = if (leading == DSModalLeading.back) "Back" else "Close",
    leading = leading,
    action = action,
    headEnd = headEnd,
    foot = foot,
    look = look,
    actions = if (action == null) listOf(DSOverlayAction("Create trip", onClick = close)) else emptyList(),
) {
    var name by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    DSFormField("Name") { DSTextInput(name, { name = it }, placeholder = "Weekend at the lake") }
    DSFormField(
        label = "Note",
        modifier = Modifier.padding(top = DSTheme.space.lg),
        requirement = DSFormFieldRequirement.optional,
        requirementLabel = "Optional",
    ) { DSTextArea(note, { note = it }, placeholder = "Add a note") }
}

@Composable
private fun RemindRow() {
    var on by rememberSaveable { mutableStateOf(true) }
    DSCheckbox(on, { on = it }, label = "Remind me the day before")
}

private val save = DSBarButton("Save", DSButtonEmphasis.primary) {}

@Composable
private fun ModalActions() =
    Block("action") {
        Specimen("headEnd and foot") {
            Framed {
                TripModal(
                    headEnd =
                        listOf(
                            DSBarAction(DSGlyph.share, "Share", DSIconButtonEmphasis.secondary) {},
                            DSBarAction(DSGlyph.help, "Help", DSIconButtonEmphasis.secondary) {},
                        ),
                    foot = { RemindRow() },
                )
            }
        }
        Specimen("a Button") { Framed { TripModal(action = save) } }
        Specimen("an Icon Button") { Framed { TripModal(action = DSBarAction(DSGlyph.send, "Send", DSIconButtonEmphasis.secondary) {}) } }
    }

/** A new trip in a frame of its own, for the looks of the Modal. */
@Composable
internal fun LookedModal(look: DSModalLook?) = Framed { TripModal(look = look) }

@Composable
private fun ModalSettings() {
    SettingSection("modal", "padX", values = listOf("md", "screen", "xl")) { Framed { TripModal() } }
    SettingSection("modal", "cover") { Framed { TripModal() } }
    SettingSection("modal", "fill") { Framed { TripModal() } }
    SettingSection("modal", "titleText") { Framed { TripModal() } }
    SettingSection("modal", "titleAlign") { Framed { TripModal(action = save) } }
}

// ---------- Popover ----------

private const val ABOUT = "About the streak"

@Composable
private fun StreakPopover(
    edge: DSPopoverEdge,
    align: DSPopoverAlign,
    held: Boolean = false,
) {
    var open by rememberSaveable { mutableStateOf(held) }
    DSPopover(
        open = open,
        onDismiss = { open = false },
        accessibilityLabel = ABOUT,
        edge = edge,
        align = align,
        anchor = { DSIconButton(DSGlyph.info, ABOUT, { open = true }) },
    ) {
        DSText("Weekly streak", role = DSTextRole.bodyStrong)
        DSText(
            "Walk on five days of a week to keep it going.",
            Modifier.padding(vertical = DSTheme.space.xs),
            role = DSTextRole.caption,
            tone = DSTextTone.muted,
        )
        DSLink("How it is counted", { open = false })
    }
}

@Composable
private fun OpenPopover(
    edge: DSPopoverEdge,
    align: DSPopoverAlign,
) = ChromeFrame(
    height = 250.dp.withText(),
    page = { if (DSTheme.component("popover").asksForGlass("material")) BackdropPage() },
) {
    Box(Modifier.fillMaxWidth().align(Alignment.Center).padding(horizontal = DSTheme.space.screen), Alignment.Center) {
        DSInlineOverlays { StreakPopover(edge, align, held = true) }
    }
}

@Composable
private fun PopoverSettings() {
    SettingSection("popover", "material") { OpenPopover(DSPopoverEdge.below, DSPopoverAlign.start) }
    SettingSection("popover", "arrow") { OpenPopover(DSPopoverEdge.below, DSPopoverAlign.start) }
    SettingSection(
        "popover",
        "arrow",
        hint = "above, end",
        values = listOf("true"),
    ) { OpenPopover(DSPopoverEdge.above, DSPopoverAlign.end) }
}

// ---------- Context Menu ----------

@Composable
private fun WalkMenu(
    modifier: Modifier = Modifier,
    held: Boolean = false,
) {
    var open by rememberSaveable { mutableStateOf(held) }
    DSContextMenu(
        open = open,
        onOpenChange = { open = it },
        sections =
            listOf(
                listOf(DSMenuItem("Share", DSMenuItemKind.icon, DSGlyph.share)),
                listOf(DSMenuItem("Remove", DSMenuItemKind.danger, DSGlyph.trash)),
            ),
        accessibilityLabel = "Harbour walk",
        openLabel = "Show actions",
        modifier = modifier,
    ) { SampleWalk() }
}

@Composable
internal fun SampleWalk() =
    DSListItem(
        title = "Harbour walk",
        subtitle = "Two hours, mostly flat",
        lines = DSListItemLines.two,
        leading = DSListItemLeading.icon,
        leadingIcon = DSGlyph.pin,
        onClick = {},
    )

@Composable
private fun OpenContextMenu() =
    ChromeFrame(
        height = 340.dp.withText(),
        page = {
            Column {
                DSTopBar("Places", actions = listOf(DSBarAction(DSGlyph.more, "More") {}))
                Spacer(Modifier.height((DSTheme.size.row + DSTheme.space.lg).withText()))
                SampleRows()
            }
        },
    ) { DSInlineOverlays { WalkMenu(Modifier.padding(top = DSTheme.size.row + DSTheme.space.md), held = true) } }

@Composable
private fun ContextMenuSettings() = listOf("lift", "material").forEach { key -> SettingSection("contextMenu", key) { OpenContextMenu() } }

// ---------- Image Viewer ----------

internal val viewerLabels =
    DSImageViewerLabels(
        close = "Close",
        zoomIn = "Zoom in",
        zoomOut = "Zoom out",
        previous = "Previous",
        next = "Next",
        position = { number, count -> "$number of $count" },
    )

@Composable
private fun SampleViewer(
    open: Boolean = true,
    close: () -> Unit = {},
) {
    var current by rememberSaveable { mutableIntStateOf(1) }
    val pictures =
        listOf(0 to "Hills under a low sun", 2 to "The shore at dusk", 4 to "Lit windows in town").map { (index, label) ->
            DSViewerPicture(DSSamplePicture.all[index], label)
        }
    DSImageViewer(open, close, pictures, current, { current = it }, "Photos", viewerLabels)
}

@Composable
private fun ViewerSettings() {
    SettingSection("imageViewer", "mode") { Framed { SampleViewer() } }
    SettingSection("imageViewer", "position") { Framed { SampleViewer() } }
}
