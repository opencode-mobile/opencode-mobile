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
        RoutePage(actions: [share, RouteOverlays.more(open: $open, notices: notices)], notices: notices)
        .routeOverlays(open: $open, notices: notices)
        .onAppear {
            if start == .snackbar { notices.routeSaved() } else { open = start }
        }
    }

    private var share: DSBarAction {
        let share = RouteOverlays.share(open: $open)
        return start == nil ? share : share.anchoring { $0.dsTooltip("Share route", edge: .below, isPresented: $open.shows(.tooltip)) }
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
        .dsBottomSheet(isPresented: $open.shows(.bottomSheet), title: RouteOverlays.title, actions: [DSOverlayAction("Done")], dismissLabel: "Close") {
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

extension SampleOverlay {
    static func picked(in model: PlaygroundModel) -> SampleOverlay { model.overlay.flatMap(SampleOverlay.init) ?? .bottomSheet }
}

extension View {
    /// What "Share" and "Delete" open.
    func routeOverlays(open: Binding<SampleOverlay?>, notices: ScreenNotices) -> some View {
        dsBottomSheet(isPresented: open.shows(.bottomSheet), title: RouteOverlays.title, actions: [DSOverlayAction("Done")], dismissLabel: "Close") {
            RouteOverlays.ShareRows { _ in open.wrappedValue = nil }
        }
        .dsDialog(
            isPresented: open.shows(.dialog), title: RouteOverlays.question, message: RouteOverlays.warning,
            kind: .destructive, actions: [DSOverlayAction("Cancel"), DSOverlayAction("Delete") { notices.show("Route deleted", actionLabel: "Undo") }]
        )
    }
}

/// What the overlays of the route screen say, and the buttons that open them.
@MainActor
enum RouteOverlays {
    static let title = "Share route"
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

    static func share(open: Binding<SampleOverlay?>) -> DSBarAction {
        DSBarAction(.share, label: "Share") { open.wrappedValue = .bottomSheet }
    }

    static func more(open: Binding<SampleOverlay?>, notices: ScreenNotices) -> DSBarAction {
        // The dialog waits until the menu has closed itself.
        let sections = menu { label in
            if label == "Delete" { Task { open.wrappedValue = .dialog } } else { notices.tap(label) }
        }
        return DSBarAction(.more, label: "More") { open.wrappedValue = .menu }
            .anchoring { $0.dsMenu(isPresented: open.shows(.menu), sections: sections, dismissLabel: "Close") }
    }

    static func menu(onTap: @escaping (String) -> Void) -> [[DSMenu.Item]] {
        [
            [("Rename", DSGlyph.edit), ("Duplicate", .copy), ("Share", .share)].map { label, glyph in .icon(label, glyph) { onTap(label) } },
            [.danger("Delete", glyph: .trash) { onTap("Delete") }],
        ]
    }
}
