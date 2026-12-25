import DesignSystemKit
import SwiftUI

/// A titled block of specimens on a component page, for one variant or for the states.
struct SpecimenSection<Content: View>: View {
    let title: String
    @ViewBuilder let content: Content
    @Environment(\.dsTheme) private var theme

    init(_ title: String, @ViewBuilder content: () -> Content) {
        self.title = title
        self.content = content()
    }

    var body: some View {
        VStack(alignment: .leading, spacing: theme.space.md) {
            DSText(title, role: .overline, tone: .muted).accessibilityAddTraits(.isHeader)
            content
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

/// Specimens side by side, wrapping where the page is narrow.
struct SpecimenFlow<Content: View>: View {
    @ViewBuilder let content: Content
    @Environment(\.dsTheme) private var theme

    var body: some View {
        WrapLayout(spacing: theme.space.lg) { content }
    }
}

/// One specimen with the name of the variant or state under it.
struct Specimen<Content: View>: View {
    let name: String
    @ViewBuilder let content: Content
    @Environment(\.dsTheme) private var theme

    init(_ name: String, @ViewBuilder content: () -> Content) {
        self.name = name
        self.content = content()
    }

    var body: some View {
        VStack(alignment: .leading, spacing: theme.space.sm) {
            content
            DSText(name, role: .caption, tone: .muted)
        }
    }
}
