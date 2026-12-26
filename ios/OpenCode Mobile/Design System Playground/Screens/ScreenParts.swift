import DesignSystemKit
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

    var body: some View {
        DSTabBar([
            DSTabBarItem(id: "Routes", glyph: .pin, label: "Routes"),
            DSTabBarItem(id: "Saved", glyph: .bookmark, label: "Saved"),
            DSTabBarItem(id: "Stats", glyph: .chart, label: "Stats", badge: 3),
            DSTabBarItem(id: "Profile", glyph: .user, label: "Profile"),
        ], selection: notices.staying(on: place))
    }
}
