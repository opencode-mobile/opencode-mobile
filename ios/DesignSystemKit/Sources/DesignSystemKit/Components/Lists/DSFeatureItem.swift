import SwiftUI

/// An icon, a title and a sentence, used to explain a feature.
public struct DSFeatureItem: View {
    public enum Layout: String, CaseIterable, Sendable { case row, stacked }
    private enum IconContainer: String, CaseIterable { case tonal, outline, none }
    private enum Lone: String, CaseIterable { case top, center }

    private let glyph: DSGlyph
    private let title: String
    private let text: String
    private let layout: Layout
    @Environment(\.dsTheme) private var theme

    /// `body` may be left out.
    public init(_ glyph: DSGlyph, title: String, body: String = "", layout: Layout = .row) {
        self.glyph = glyph
        self.title = title
        text = body
        self.layout = layout
    }

    public var body: some View {
        let style = theme.component("featureItem")
        let isCentered = text.isEmpty && style.option("lone", as: Lone.self) == .center
        let arrangement = layout == .row
            ? AnyLayout(HStackLayout(alignment: isCentered ? .center : .top, spacing: theme.space.lg))
            : AnyLayout(VStackLayout(alignment: .leading, spacing: theme.space.md))
        arrangement {
            icon(style)
            VStack(alignment: .leading, spacing: theme.space.xxs) {
                DSText(title, role: DSTextRole(rawValue: style.option("titleText")) ?? .heading)
                if !isCentered { DSText(text, role: DSTextRole(rawValue: style.option("bodyText")) ?? .body, tone: .muted) }
            }
            .multilineTextAlignment(.leading)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .dsDimsWhenDisabled()
        .accessibilityElement(children: .combine)
    }

    @ViewBuilder private func icon(_ style: DSComponentStyle) -> some View {
        switch style.option("iconContainer", as: IconContainer.self) {
        case .tonal: boxed(.tonal, style)
        case .outline: boxed(.outline, style)
        case .none: DSIcon(glyph, size: .large, tone: .accent)
        }
    }

    private func boxed(_ fill: DSFill, _ style: DSComponentStyle) -> some View {
        DSIcon(glyph)
            .dsIconFrame(theme.size.controlLg)
            .dsBox(DSBox(style.lined(theme.fill(fill), as: fill, "outlineColor"), radius: style.radius("radius")))
    }
}
