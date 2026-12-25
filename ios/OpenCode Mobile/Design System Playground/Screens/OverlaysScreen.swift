import DesignSystemKit
import SwiftUI

/// The overlay open at the start: `screen:overlays` or `screen:overlays:menu`.
enum SampleOverlay: String, CaseIterable { case bottomSheet, dialog, menu, snackbar, tooltip }

/// The route screen with its overlays. Share opens the sheet, More the menu, its Delete the dialog, Save
/// for later the snackbar, and holding Share the tooltip.
struct OverlaysScreen: View {
    let start: SampleOverlay
    /// Draws the sheet inside this view and not over the whole window, for screens side by side.
    let isInPlace: Bool
    @State private var open: SampleOverlay?
    @State private var messages = DSSnackbarHostState()

    var body: some View {
        RoutePage(onSave: save) {
            DSIconButton(.share, accessibilityLabel: "Share", emphasis: .tertiary, size: .compact) { open = .bottomSheet }
                .dsTooltip("Share route", edge: .below, isPresented: isOpen(.tooltip))
            DSIconButton(.more, accessibilityLabel: "More", emphasis: .tertiary, size: .compact) { open = .menu }
                .dsMenu(isPresented: isOpen(.menu), sections: menu, dismissLabel: "Close")
        } floating: {
            DSSnackbarHost(messages)
        }
        .dsBottomSheet(isPresented: isOpen(.bottomSheet), title: "Share route", actions: [DSOverlayAction("Done")], dismissLabel: "Close") { rows }
        .dsDialog(
            isPresented: isOpen(.dialog), title: "Delete this route?", message: "Your notes and photos for it are deleted too.",
            kind: .destructive, actions: [DSOverlayAction("Cancel"), DSOverlayAction("Delete")]
        )
        .overlay {
            if isInPlace { DSBottomSheet("Share route", actions: [DSOverlayAction("Done")]) { rows } }
        }
        .onAppear {
            guard !isInPlace else { return }
            if start == .snackbar { save() } else { open = start }
        }
    }

    @ViewBuilder private var rows: some View {
        ForEach([(DSGlyph.copy, "Copy link"), (.send, "Send to a friend"), (.download, "Save offline")], id: \.1) { glyph, title in
            DSListItem(title, leading: .icon, action: { open = nil }, leadingContent: { DSIcon(glyph) })
        }
    }

    private var menu: [[DSMenu.Item]] {
        [
            [.icon("Rename", .edit) {}, .icon("Duplicate", .copy) {}, .icon("Share", .share) {}],
            [.danger("Delete", glyph: .trash) { Task { open = .dialog } }],
        ]
    }

    private func save() { Task { await messages.show("Route saved", tone: .success, actionLabel: "Undo") } }

    private func isOpen(_ overlay: SampleOverlay) -> Binding<Bool> {
        Binding { open == overlay } set: { isOpen in
            if isOpen { open = overlay } else if open == overlay { open = nil }
        }
    }
}
