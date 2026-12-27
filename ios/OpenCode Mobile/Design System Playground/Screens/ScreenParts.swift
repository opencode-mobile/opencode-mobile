import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// The parts of a screen from top to bottom.
struct ScreenColumn<Content: View>: View {
    @ViewBuilder let content: Content
    @Environment(\.dsTheme) private var theme

    var body: some View { VStack(alignment: .leading, spacing: theme.space.lg) { content } }
}

/// Things that belong together, such as a section header and its rows.
struct ScreenGroup<Content: View>: View {
    @ViewBuilder let content: Content
    @Environment(\.dsTheme) private var theme

    var body: some View { VStack(alignment: .leading, spacing: theme.space.sm) { content } }
}

struct TagRow: View {
    let tags: [(label: String, tone: DSTag.Tone)]
    @Environment(\.dsTheme) private var theme

    init(_ tags: [(label: String, tone: DSTag.Tone)]) { self.tags = tags }

    var body: some View {
        HStack(spacing: theme.space.xs) {
            ForEach(tags, id: \.label) { DSTag($0.label, tone: $0.tone) }
        }
    }
}

extension Binding {
    /// Whether the value is `one`, for one of several things that can be open.
    func shows<Wrapped: Equatable & Sendable>(_ one: Wrapped) -> Binding<Bool> where Value == Wrapped? {
        Binding<Bool> { wrappedValue == one } set: { isOpen in
            if isOpen { wrappedValue = one } else if wrappedValue == one { wrappedValue = nil }
        }
    }
}

extension View {
    /// Opens an overlay when the screen starts with it: `screen:home:saved`. One that stands next to something, the view
    /// with the id `place`, has that scrolled into view.
    func startsWith(_ overlay: String, at place: String? = nil, open: @escaping () -> Void) -> some View {
        modifier(StartOverlay(overlay: overlay, place: place, open: open))
    }
}

private struct StartOverlay: ViewModifier {
    let overlay: String
    let place: String?
    let open: () -> Void
    @Environment(PlaygroundModel.self) private var model

    func body(content: Content) -> some View {
        ScrollViewReader { scroller in
            content.onAppear {
                guard model.overlay == overlay else { return }
                if let place { scroller.scrollTo(place, anchor: .center) }
                open()
            }
        }
    }
}

extension ScreenNotices {
    /// For a Tab Bar or Tabs whose items have nowhere to go: a tap says what it was and the selection stays.
    func staying(on place: String) -> Binding<String> {
        Binding { place } set: { if $0 != place { self.tap($0) } }
    }
}

/// The Tab Bar the first screens share.
struct TrailTabBar: View {
    let place: String
    let notices: ScreenNotices

    /// A Navigation Rail beside the screen has the same.
    static let items = [
        DSTabBarItem(id: "Routes", glyph: .pin, label: "Routes"),
        DSTabBarItem(id: "Saved", glyph: .bookmark, label: "Saved"),
        DSTabBarItem(id: "Stats", glyph: .chart, label: "Stats", badge: .count(3, accessibilityLabel: "3 new")),
        DSTabBarItem(id: "Profile", glyph: .user, label: "Profile"),
    ]

    var body: some View { DSTabBar(Self.items, selection: notices.staying(on: place)) }
}
