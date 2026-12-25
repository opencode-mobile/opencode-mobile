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

/// The Tab Bar the first screens share.
struct TrailTabBar: View {
    @State var selection: String

    var body: some View {
        DSTabBar([
            DSTabBarItem(id: "routes", glyph: .pin, label: "Routes"),
            DSTabBarItem(id: "saved", glyph: .bookmark, label: "Saved"),
            DSTabBarItem(id: "stats", glyph: .chart, label: "Stats", badge: 3),
            DSTabBarItem(id: "profile", glyph: .user, label: "Profile"),
        ], selection: $selection)
    }
}
