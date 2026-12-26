import DesignSystemKit
import PlaygroundCore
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
                .anchoring { $0.dsMenu(isPresented: $open.shows(.menu), sections: menu, dismissLabel: "Close") },
        ], notices: notices)
        .dsBottomSheet(isPresented: $open.shows(.bottomSheet), title: RouteOverlays.share, actions: [DSOverlayAction("Done")], dismissLabel: "Close") {
            RouteOverlays.ShareRows { _ in open = nil }
        }
        .dsDialog(
            isPresented: $open.shows(.dialog), title: RouteOverlays.question, message: RouteOverlays.warning,
            kind: .destructive, actions: [DSOverlayAction("Cancel"), DSOverlayAction("Delete") { notices.show("Route deleted", actionLabel: "Undo") }]
        )
        .onAppear {
            if start == .snackbar { notices.routeSaved() } else { open = start }
        }
    }

    private var share: DSBarAction {
        let share = DSBarAction(.share, label: "Share") { open = .bottomSheet }
        return start == nil ? share : share.anchoring { $0.dsTooltip("Share route", edge: .below, isPresented: $open.shows(.tooltip)) }
    }

    /// The dialog waits until the menu has closed itself.
    private var menu: [[DSMenu.Item]] {
        RouteOverlays.menu { label in
            if label == "Delete" { Task { open = .dialog } } else { notices.tap(label) }
        }
    }
}

/// The route screen with one overlay open. The playground's controls say which; picking it again, or Reset, opens
/// it again.
struct OverlaysScreen: View {
    /// Shows over the open overlay what its buttons say.
    let front: ScreenNotices
    @State private var open: SampleOverlay?
    @State private var notices = ScreenNotices()
    @Environment(PlaygroundModel.self) private var model

    var body: some View {
        RoutePage(actions: [
            DSBarAction(.share, label: "Share") { notices.tap("Share") }
                .anchoring { $0.dsTooltip("Share route", edge: .below, isPresented: .constant(open == .tooltip)) },
            DSBarAction(.more, label: "More") { notices.tap("More") }
                .anchoring { $0.dsMenu(isPresented: $open.shows(.menu), sections: RouteOverlays.menu { notices.tap($0) }, dismissLabel: "Close") },
        ], notices: notices)
        .dsBottomSheet(isPresented: $open.shows(.bottomSheet), title: RouteOverlays.share, actions: [DSOverlayAction("Done")], dismissLabel: "Close") {
            RouteOverlays.ShareRows { front.tap($0) }
        }
        .dsDialog(
            isPresented: $open.shows(.dialog), title: RouteOverlays.question, message: RouteOverlays.warning,
            kind: .destructive, actions: [DSOverlayAction("Cancel"), DSOverlayAction("Delete") { front.tap("Delete") }]
        )
        .onChange(of: model.overlayRun, initial: true) {
            let picked = SampleOverlay.picked(in: model)
            if picked == .snackbar { notices.routeSaved() }
            open = picked
        }
    }
}

private extension Binding where Value == SampleOverlay? {
    func shows(_ overlay: SampleOverlay) -> Binding<Bool> {
        Binding<Bool> { wrappedValue == overlay } set: { isOpen in
            if isOpen { wrappedValue = overlay } else if wrappedValue == overlay { wrappedValue = nil }
        }
    }
}

extension SampleOverlay {
    static func picked(in model: PlaygroundModel) -> SampleOverlay { model.overlay.flatMap(SampleOverlay.init) ?? .bottomSheet }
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
