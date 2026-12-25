import DesignSystemKit
import SwiftUI

/// The overlay to show: `screen:overlays` or `screen:overlays:menu`.
enum SampleOverlay: String, CaseIterable {
    case bottomSheet, dialog, menu, snackbar, tooltip

    var title: String { self == .bottomSheet ? "Bottom sheet" : rawValue.capitalized }
}

/// The route screen and what its buttons open: Share the sheet, More the menu, its Delete the dialog, and
/// Save for later the snackbar.
struct RouteScreen: View {
    /// The overlay open at the start, for captures of the overlays screen.
    var start: SampleOverlay?
    @State private var open: SampleOverlay?
    @State private var notices = ScreenNotices()

    var body: some View {
        RoutePage(actions: [
            share,
            DSBarAction(.more, label: "More") { open = .menu }
                .anchoring { $0.dsMenu(isPresented: isOpen(.menu), sections: menu, dismissLabel: "Close") },
        ], notices: notices, host: notices.host)
        .dsBottomSheet(isPresented: isOpen(.bottomSheet), title: RouteOverlays.share, actions: [DSOverlayAction("Done")], dismissLabel: "Close") {
            RouteOverlays.ShareRows { _ in open = nil }
        }
        .dsDialog(
            isPresented: isOpen(.dialog), title: RouteOverlays.question, message: RouteOverlays.warning,
            kind: .destructive, actions: [DSOverlayAction("Cancel"), DSOverlayAction("Delete") { notices.show("Route deleted", actionLabel: "Undo") }]
        )
        .onAppear {
            if start == .snackbar { notices.routeSaved() } else { open = start }
        }
    }

    private var share: DSBarAction {
        let share = DSBarAction(.share, label: "Share") { open = .bottomSheet }
        return start == nil ? share : share.anchoring { $0.dsTooltip("Share route", edge: .below, isPresented: isOpen(.tooltip)) }
    }

    /// The dialog waits until the menu has closed itself.
    private var menu: [[DSMenu.Item]] {
        RouteOverlays.menu { label in
            if label == "Delete" { Task { open = .dialog } } else { notices.tap(label) }
        }
    }

    private func isOpen(_ overlay: SampleOverlay) -> Binding<Bool> {
        Binding { open == overlay } set: { isOpen in
            if isOpen { open = overlay } else if open == overlay { open = nil }
        }
    }
}

/// The route screen with one overlay drawn over it. The playground's bar says which; what is in the overlay
/// only shows the tap notice.
struct OverlaysScreen: View {
    let overlay: SampleOverlay
    @State private var notices = ScreenNotices()
    @Environment(\.dsTheme) private var theme

    var body: some View {
        RoutePage(actions: [
            DSBarAction(.share, label: "Share") { notices.tap("Share") }
                .anchoring { $0.dsTooltip("Share route", edge: .below, isPresented: .constant(overlay == .tooltip)) },
            DSBarAction(.more, label: "More") { notices.tap("More") }
                .anchoring { $0.anchorPreference(key: MenuAnchor.self, value: .bounds) { $0 } },
        ], notices: notices, host: coversPage ? nil : notices.host)
        .overlayPreferenceValue(MenuAnchor.self) { button in
            if overlay == .menu, let button { menu(below: button) }
        }
        .overlay {
            switch overlay {
            case .bottomSheet:
                DSBottomSheet(RouteOverlays.share, actions: [DSOverlayAction("Done") { notices.tap("Done") }]) {
                    RouteOverlays.ShareRows { notices.tap($0) }
                }
            case .dialog:
                DSDialog(
                    RouteOverlays.question, message: RouteOverlays.warning, kind: .destructive,
                    actions: ["Cancel", "Delete"].map { label in DSOverlayAction(label) { notices.tap(label) } }
                )
            case .menu, .snackbar, .tooltip: EmptyView()
            }
        }
        // Clear of the panel and the page's bars: high over a sheet, low under a dialog.
        .overlay(alignment: overlay == .bottomSheet ? .top : .bottom) {
            if coversPage { DSSnackbarHost(notices.host).padding(.vertical, theme.size.row * 2) }
        }
        .onAppear { if overlay == .snackbar { notices.routeSaved() } }
    }

    private var coversPage: Bool { overlay == .bottomSheet || overlay == .dialog }

    private func menu(below button: Anchor<CGRect>) -> some View {
        GeometryReader { area in
            DSMenu(RouteOverlays.menu { notices.tap($0) })
                .padding(.top, area[button].maxY + theme.space.xs)
                .padding(.trailing, theme.space.xs)
                .frame(maxWidth: .infinity, alignment: .trailing)
        }
    }
}

private struct MenuAnchor: PreferenceKey {
    static var defaultValue: Anchor<CGRect>? { nil }
    static func reduce(value: inout Anchor<CGRect>?, nextValue: () -> Anchor<CGRect>?) { value = value ?? nextValue() }
}

/// What the overlays of the route screen say.
private enum RouteOverlays {
    static let share = "Share route"
    static let question = "Delete this route?"
    static let warning = "Your notes and photos for it are deleted too."

    struct ShareRows: View {
        let onTap: (String) -> Void

        var body: some View {
            ForEach([(DSGlyph.copy, "Copy link"), (.send, "Send to a friend"), (.download, "Save offline")], id: \.1) { glyph, title in
                DSListItem(title, leading: .icon, action: { onTap(title) }, leadingContent: { DSIcon(glyph) })
            }
        }
    }

    static func menu(onTap: @escaping (String) -> Void) -> [[DSMenu.Item]] {
        [
            [("Rename", DSGlyph.edit), ("Duplicate", .copy), ("Share", .share)].map { label, glyph in .icon(label, glyph) { onTap(label) } },
            [.danger("Delete", glyph: .trash) { onTap("Delete") }],
        ]
    }
}
