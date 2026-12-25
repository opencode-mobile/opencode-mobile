package dev.opencode.designsystem.playground.screens

import android.view.WindowManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.feedback.DSSnackbarHost
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLeading
import dev.opencode.designsystem.components.overlays.DSBottomSheet
import dev.opencode.designsystem.components.overlays.DSDialog
import dev.opencode.designsystem.components.overlays.DSDialogKind
import dev.opencode.designsystem.components.overlays.DSInlineOverlays
import dev.opencode.designsystem.components.overlays.DSMenu
import dev.opencode.designsystem.components.overlays.DSMenuItem
import dev.opencode.designsystem.components.overlays.DSMenuItemKind
import dev.opencode.designsystem.components.overlays.DSOverlayAction
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

/** The route screen with one overlay open from the start, named by the place's `overlay`. */
@Composable
internal fun OverlaysScreen(place: SampleScreenPlace) =
    RouteScreen(place, first = Overlay.entries.firstOrNull { it.name.equals(place.overlay, ignoreCase = true) } ?: Overlay.BottomSheet)

/** What opens over a screen. Side by side with other styles, it stays inside the screen's own frame. */
@Composable
internal fun ScreenPanels(
    place: SampleScreenPlace,
    panels: @Composable () -> Unit,
) = if (place.framed) DSInlineOverlays { panels() } else panels()

@Composable
internal fun RouteMenu(
    open: Boolean,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
    stays: Boolean,
    button: @Composable () -> Unit,
) {
    // A menu closes after any of its rows. One that stays leaves out that one time.
    var rowTapped by remember { mutableStateOf(false) }
    DSMenu(
        open = open,
        onDismiss = {
            if (!rowTapped) onDismiss()
            rowTapped = false
        },
        sections =
            listOf(
                listOf(
                    menuItem("Rename", DSGlyph.edit) { rowTapped = stays },
                    menuItem("Duplicate", DSGlyph.copy) { rowTapped = stays },
                    menuItem("Share", DSGlyph.share) { rowTapped = stays },
                ),
                listOf(
                    DSMenuItem("Delete", DSMenuItemKind.danger, DSGlyph.trash) {
                        rowTapped = stays
                        onDelete()
                    },
                ),
            ),
        accessibilityLabel = "Route actions",
        anchor = button,
    )
}

@Composable
private fun menuItem(
    label: String,
    glyph: DSGlyph,
    onTap: () -> Unit,
): DSMenuItem {
    val notice = tapNotice(label)
    return DSMenuItem(label, DSMenuItemKind.icon, glyph) {
        onTap()
        notice()
    }
}

@Composable
internal fun ShareSheet(
    open: Boolean,
    onClose: () -> Unit,
    onTap: (String) -> Unit,
) = DSBottomSheet(open, onClose, "Share route", actions = listOf(DSOverlayAction("Done") { onTap("Done") })) {
    val rows = listOf(DSGlyph.copy to "Copy link", DSGlyph.send to "Send to a friend", DSGlyph.download to "Save offline")
    rows.forEach { (glyph, title) ->
        DSListItem(title, leading = DSListItemLeading.icon, leadingIcon = glyph, onClick = { onTap(title) })
    }
}

@Composable
internal fun DeleteDialog(
    open: Boolean,
    onClose: () -> Unit,
    onTap: (String) -> Unit,
) = DSDialog(
    open = open,
    onDismiss = onClose,
    title = "Delete this route?",
    body = "Your notes and photos for it are deleted too.",
    actions =
        listOf(
            DSOverlayAction("Cancel", DSButtonEmphasis.secondary) { onTap("Cancel") },
            DSOverlayAction("Delete", DSButtonEmphasis.danger) { onTap("Delete") },
        ),
    kind = DSDialogKind.destructive,
)

/** Shows [notices] over an open overlay. An overlay is a window of its own, so they need one too; touches go through it. */
@Composable
internal fun NoticesOver(
    place: SampleScreenPlace,
    notices: TapNotices,
    aboveSheet: Boolean,
) {
    val host = @Composable {
        // At least the height of the share sheet in every style.
        val room = DSTheme.size.touch * if (aboveSheet) SHEET_TOUCHES else BAR_TOUCHES
        Box(
            Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(horizontal = DSTheme.space.screen)
                .padding(bottom = room),
            Alignment.BottomCenter,
        ) {
            DSSnackbarHost(notices.host)
        }
    }
    if (place.framed) {
        host()
        return
    }
    if (!notices.host.isShowing) return
    val dark = DSTheme.isDark
    Dialog({}, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val view = LocalView.current
        val window = (view.parent as? DialogWindowProvider)?.window
        SideEffect {
            // The top window decides the colour of the status bar's icons.
            window?.let {
                val bars = WindowCompat.getInsetsController(it, view)
                bars.isAppearanceLightStatusBars = !dark
                bars.isAppearanceLightNavigationBars = !dark
            }
            window?.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
            window?.setDimAmount(0f)
            window?.setWindowAnimations(0)
        }
        host()
    }
}

/** Room for the share sheet, or for the toolbar, in touch sizes. */
private const val SHEET_TOUCHES = 8
private const val BAR_TOUCHES = 2
