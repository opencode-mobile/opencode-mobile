import SwiftUI

/// An icon, a title and a sentence, used to explain a feature.
public struct DSFeatureItem: View {
    public enum Layout: String, CaseIterable, Sendable { case row, stacked }
    private enum IconContainer: String, CaseIterable { case tonal, outline, none }

    private let glyph: DSGlyph
    private let title: String
    private let text: String
    private let layout: Layout
    @Environment(\.dsTheme) private var theme

    public init(_ glyph: DSGlyph, title: String, body: String, layout: Layout = .row) {
        self.glyph = glyph
        self.title = title
        text = body
        self.layout = layout
    }

    public var body: some View {
        let arrangement = layout == .row
            ? AnyLayout(HStackLayout(alignment: .top, spacing: theme.space.lg))
            : AnyLayout(VStackLayout(alignment: .leading, spacing: theme.space.md))
        arrangement {
            icon
            VStack(alignment: .leading, spacing: theme.space.xxs) {
                DSText(title, role: .heading)
                DSText(text, tone: .muted)
            }
            .multilineTextAlignment(.leading)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .dsDimsWhenDisabled()
        .accessibilityElement(children: .combine)
    }

    @ViewBuilder private var icon: some View {
        let style = theme.component("featureItem")
        switch style.option("iconContainer", as: IconContainer.self) {
        case .tonal: boxed(.tonal, style)
        case .outline: boxed(.outline, style)
        case .none: DSIcon(glyph, size: .large, tone: .accent)
        }
    }

    private func boxed(_ fill: DSFill, _ style: DSComponentStyle) -> some View {
        DSIcon(glyph)
            .frame(width: theme.size.controlLg, height: theme.size.controlLg)
            .dsBox(DSBox(theme.fill(fill), radius: style.radius("radius")))
    }
}
