package dev.opencode.designsystem.playground.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.feedback.DSSnackbarHost
import dev.opencode.designsystem.components.feedback.DSSnackbarHostState
import dev.opencode.designsystem.components.feedback.DSSnackbarTone
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLeading
import dev.opencode.designsystem.components.navigation.DSBarAction
import dev.opencode.designsystem.components.overlays.DSBottomSheet
import dev.opencode.designsystem.components.overlays.DSDialog
import dev.opencode.designsystem.components.overlays.DSDialogKind
import dev.opencode.designsystem.components.overlays.DSInlineOverlays
import dev.opencode.designsystem.components.overlays.DSMenu
import dev.opencode.designsystem.components.overlays.DSMenuItem
import dev.opencode.designsystem.components.overlays.DSMenuItemKind
import dev.opencode.designsystem.components.overlays.DSOverlayAction
import dev.opencode.designsystem.components.overlays.DSTooltip
import dev.opencode.designsystem.components.overlays.DSTooltipEdge
import dev.opencode.designsystem.spec.DSGlyph
import kotlinx.coroutines.launch

/** The overlays by the name that opens them, as in `screen:overlays:dialog`. */
private enum class Overlay { BottomSheet, Dialog, Menu, Snackbar, Tooltip }

/**
 * The route screen with one overlay open. Its own buttons open them too: Share the sheet, a long press on it the
 * tooltip, More the menu, Delete in the menu the dialog, and Save for later the snackbar.
 */
@Composable
internal fun OverlaysScreen(place: SampleScreenPlace) {
    val first = Overlay.entries.firstOrNull { it.name.equals(place.overlay, ignoreCase = true) } ?: Overlay.BottomSheet
    var open by remember { mutableStateOf<Overlay?>(first) }
    val close = { open = null }
    val messages = remember { DSSnackbarHostState() }
    val scope = rememberCoroutineScope()
    val save: () -> Unit = { scope.launch { messages.show("Route saved", DSSnackbarTone.success, "Undo") } }
    LaunchedEffect(Unit) { if (first == Overlay.Snackbar) save() }

    RouteScreen(
        onBack = place.onBack,
        bars =
            RouteBars(
                share =
                    DSBarAction(
                        glyph = DSGlyph.share,
                        label = "Share",
                        anchor = { button ->
                            DSTooltip("Share route", edge = DSTooltipEdge.below, shown = open == Overlay.Tooltip) { button() }
                        },
                    ) { open = Overlay.BottomSheet },
                more =
                    DSBarAction(
                        glyph = DSGlyph.more,
                        label = "More",
                        anchor = { button ->
                            RouteMenu(open == Overlay.Menu, { if (open == Overlay.Menu) close() }, { open = Overlay.Dialog }) { button() }
                        },
                    ) { open = Overlay.Menu },
                onSave = save,
                floating = { DSSnackbarHost(messages) },
            ),
    )
    val panels = @Composable {
        ShareSheet(open == Overlay.BottomSheet, close)
        DeleteDialog(open == Overlay.Dialog, close)
    }
    // Side by side with other styles, the panels stay inside their own frame.
    if (place.framed) DSInlineOverlays { panels() } else panels()
}

@Composable
private fun RouteMenu(
    open: Boolean,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
    button: @Composable () -> Unit,
) = DSMenu(
    open = open,
    onDismiss = onDismiss,
    sections =
        listOf(
            listOf(
                DSMenuItem("Rename", DSMenuItemKind.icon, DSGlyph.edit),
                DSMenuItem("Duplicate", DSMenuItemKind.icon, DSGlyph.copy),
                DSMenuItem("Share", DSMenuItemKind.icon, DSGlyph.share),
            ),
            listOf(DSMenuItem("Delete", DSMenuItemKind.danger, DSGlyph.trash, onClick = onDelete)),
        ),
    accessibilityLabel = "Route actions",
    anchor = button,
)

@Composable
private fun ShareSheet(
    open: Boolean,
    onClose: () -> Unit,
) = DSBottomSheet(open, onClose, "Share route", actions = listOf(DSOverlayAction("Done", onClick = onClose))) {
    val rows = listOf(DSGlyph.copy to "Copy link", DSGlyph.send to "Send to a friend", DSGlyph.download to "Save offline")
    rows.forEach { (glyph, title) ->
        DSListItem(title, leading = DSListItemLeading.icon, leadingIcon = glyph, onClick = onClose)
    }
}

@Composable
private fun DeleteDialog(
    open: Boolean,
    onClose: () -> Unit,
) = DSDialog(
    open = open,
    onDismiss = onClose,
    title = "Delete this route?",
    body = "Your notes and photos for it are deleted too.",
    actions =
        listOf(
            DSOverlayAction("Cancel", DSButtonEmphasis.secondary, onClose),
            DSOverlayAction("Delete", DSButtonEmphasis.danger, onClose),
        ),
    kind = DSDialogKind.destructive,
)
