package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonGroup
import dev.opencode.designsystem.components.actions.DSButtonGroupDistribution
import dev.opencode.designsystem.components.actions.DSButtonGroupItem
import dev.opencode.designsystem.components.data.DSCodeSnippet
import dev.opencode.designsystem.components.data.DSCodeSnippetKind
import dev.opencode.designsystem.components.data.DSMeter
import dev.opencode.designsystem.components.data.DSMeterKind
import dev.opencode.designsystem.components.data.DSStatTile
import dev.opencode.designsystem.components.data.DSStatTileTrend
import dev.opencode.designsystem.components.data.DSTagTone
import dev.opencode.designsystem.components.feedback.DSSnackbarTone
import dev.opencode.designsystem.components.feedback.DSStatusLabel
import dev.opencode.designsystem.components.feedback.DSStatusLabelTone
import dev.opencode.designsystem.components.layout.DSGrid
import dev.opencode.designsystem.components.lists.DSAccordion
import dev.opencode.designsystem.components.lists.DSAccordionGroup
import dev.opencode.designsystem.components.lists.DSAccordionItem
import dev.opencode.designsystem.components.lists.DSKeyValueRow
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.components.lists.DSStep
import dev.opencode.designsystem.components.lists.DSStepList
import dev.opencode.designsystem.components.lists.DSStepState
import dev.opencode.designsystem.components.navigation.DSBarAction
import dev.opencode.designsystem.components.navigation.DSToolbar
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.navigation.DSTopBarLeading
import dev.opencode.designsystem.components.overlays.DSTooltip
import dev.opencode.designsystem.components.overlays.DSTooltipEdge
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.playground.pages.stepWords
import dev.opencode.designsystem.spec.DSGlyph

/** The panels of the route screen by the name that opens one, as in `screen:overlays:dialog`. */
internal enum class Overlay { BottomSheet, Dialog, Menu, Snackbar, Tooltip }

/**
 * One walk. Share opens the sheet, a long press on it the tooltip, More the menu, Delete in the menu the dialog, and Save
 * for later the snackbar.
 *
 * With [first] it is the overlays screen: that one is open from the start, and buttons inside an overlay only show the tap
 * notice over it.
 */
@Composable
internal fun RouteScreen(
    place: SampleScreenPlace,
    first: Overlay? = null,
) {
    val scroll = rememberScrollState()
    val notices = rememberTapNotices()
    var open by remember { mutableStateOf(first) }
    val close = { open = null }
    val stays = first != null
    val covered = open == Overlay.BottomSheet || open == Overlay.Dialog || open == Overlay.Menu
    val save = { notices.show("Route saved", DSSnackbarTone.success, "Undo") }
    LaunchedEffect(Unit) { if (first == Overlay.Snackbar) save() }
    SampleScaffold(
        topBar = {
            DSTopBar(
                title = "Morning walk",
                leading = DSTopBarLeading.back,
                onLeading = place.onBack,
                leadingLabel = "Back",
                actions =
                    listOf(
                        shareAction(tooltip = open == Overlay.Tooltip) { open = Overlay.BottomSheet },
                        DSBarAction(
                            glyph = DSGlyph.more,
                            label = "More",
                            anchor = { button ->
                                RouteMenu(
                                    open = open == Overlay.Menu,
                                    onDismiss = { if (open == Overlay.Menu) close() },
                                    onDelete = { if (stays) notices.show("Delete") else open = Overlay.Dialog },
                                    stays = stays,
                                    button = button,
                                )
                            },
                        ) { open = Overlay.Menu },
                    ),
                scrolled = scroll.isScrolled(),
            )
        },
        bottomBar = { RouteToolbar(save) },
        notices = notices,
        noticesOver = stays && covered,
        scroll = scroll,
    ) {
        ScreenColumn {
            Picture()
            Together {
                DSText("Morning walk", role = DSTextRole.title, isHeading = true)
                DSStatusLabel("Open now", tone = DSStatusLabelTone.success)
                Tags("Easy" to DSTagTone.success, "Dog friendly" to DSTagTone.info)
            }
            DSGrid {
                DSStatTile("4.2 km", "Distance")
                DSStatTile("42 min", "Time", trend = DSStatTileTrend.up, delta = "3 min faster")
            }
            DSMeter(0.6f, "Shade", kind = DSMeterKind.segments)
            RouteDetails()
        }
    }
    ScreenPanels(place) {
        val inside: (String) -> Unit = { label -> if (stays) notices.show(label) else close() }
        ShareSheet(open == Overlay.BottomSheet, close, inside)
        DeleteDialog(open == Overlay.Dialog, close) { label ->
            inside(label)
            if (!stays && label == "Delete") notices.show("Route deleted", action = "Undo")
        }
        if (stays && covered) NoticesOver(place, notices, aboveSheet = open == Overlay.BottomSheet)
    }
}

private fun shareAction(
    tooltip: Boolean,
    onClick: () -> Unit,
) = DSBarAction(
    glyph = DSGlyph.share,
    label = "Share",
    anchor = { button -> DSTooltip("Share route", edge = DSTooltipEdge.below, shown = tooltip) { button() } },
    onClick = onClick,
)

@Composable
private fun RouteToolbar(onSave: () -> Unit) =
    DSToolbar(accessibilityLabel = "Route actions") {
        DSButtonGroup(
            buttons =
                listOf(
                    DSButtonGroupItem("Save for later", onSave, DSButtonEmphasis.secondary),
                    DSButtonGroupItem("Start walk", tapNotice("Start walk"), leadingIcon = DSGlyph.play),
                ),
            distribution = DSButtonGroupDistribution.fill,
        )
    }

@Composable
private fun RouteDetails() {
    Part("Stops") {
        DSStepList(
            steps =
                listOf(
                    DSStep("Old bridge", DSStepState.done),
                    DSStep("Market square", DSStepState.current),
                    DSStep("Boathouse", DSStepState.upcoming),
                ),
            stateLabel = ::stepWords,
        )
    }
    Part("Details") {
        DSListGroup {
            row { DSKeyValueRow("Surface", "Paved") }
            row { DSKeyValueRow("Climb", "38 m") }
            row { DSKeyValueRow("Best light", "Before nine") }
        }
    }
    DSAccordion(
        items =
            listOf(
                DSAccordionItem("Getting there", "Tram 4 stops at the bridge. Bike racks are on the north side."),
                DSAccordionItem("Accessibility", "Level paths and two benches."),
            ),
        group = DSAccordionGroup.multiple,
        initiallyExpanded = setOf("Getting there"),
    )
    DSCodeSnippet("trail://route/morning-walk", "Copy", "Copied", kind = DSCodeSnippetKind.block)
}
