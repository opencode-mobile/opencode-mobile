import SwiftUI

/// An icon, a title and a sentence, used to explain a feature.
public struct DSFeatureItem: View {
    public enum Layout: String, CaseIterable, Sendable { case row, stacked }
    /// `success` is for something mended, and colours the icon.
    public enum Tone: String, CaseIterable, Sendable { case neutral, success }
    /// `content` starts title and body at the side their own first letter asks for, for a text that is not in the app's language.
    public enum TextDirection: String, CaseIterable, Sendable { case app, content }
    private enum IconContainer: String, CaseIterable { case tonal, surface, outline, none }
    private enum Lone: String, CaseIterable { case top, center }

    private let glyph: DSGlyph
    private let title: String
    private let text: String
    private let layout: Layout
    private let tone: Tone
    private let textDirection: TextDirection
    @Environment(\.dsTheme) private var theme
    @Environment(\.layoutDirection) private var layoutDirection

    /// `body` may be left out.
    public init(_ glyph: DSGlyph, title: String, body: String = "", layout: Layout = .row, tone: Tone = .neutral, textDirection: TextDirection = .app) {
        self.glyph = glyph
        self.title = title
        text = body
        self.layout = layout
        self.tone = tone
        self.textDirection = textDirection
    }

    public var body: some View {
        let style = theme.component("featureItem")
        let isCentered = text.isEmpty && style.option("lone", as: Lone.self) == .center
        let arrangement = layout == .row
            ? AnyLayout(HStackLayout(alignment: isCentered ? .center : .top, spacing: style.between("gap") ?? theme.space.lg))
            : AnyLayout(VStackLayout(alignment: .leading, spacing: theme.space.md))
        arrangement {
            icon(style)
            words(style, hasBody: !isCentered)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .dsDimsWhenDisabled()
        .accessibilityElement(children: .combine)
    }

    @ViewBuilder private func words(_ style: DSComponentStyle, hasBody: Bool) -> some View {
        let own = textDirection == .content ? LayoutDirection(firstLetterOf: title + " " + text) : nil, direction = own ?? layoutDirection
        VStack(alignment: .leading, spacing: theme.space.xxs) {
            DSText(own?.leading(title) ?? title, role: DSTextRole(rawValue: style.option("titleText")) ?? .heading)
            if hasBody {
                DSText(own?.leading(text) ?? text, role: DSTextRole(rawValue: style.option("bodyText")) ?? .body, tone: style.option("bodyColor") == "textSubtle" ? .subtle : .muted)
            }
        }
        .multilineTextAlignment(.leading)
        .frame(maxWidth: own == nil ? nil : .infinity, alignment: .leading)
        .environment(\.layoutDirection, direction)
    }

    @ViewBuilder private func icon(_ style: DSComponentStyle) -> some View {
        switch style.option("iconContainer", as: IconContainer.self) {
        case .tonal: boxed(theme.fill(.tonal), style)
        case .surface: boxed(tone == .success ? style.tinted(.success) : theme.fill(.surface), style)
        case .outline: boxed(style.lined(theme.fill(.outline), as: .outline, "outlineColor"), style)
        case .none: DSIcon(glyph, size: .large, tone: tone == .success ? .success : .accent)
        }
    }

    private func boxed(_ fill: DSFillStyle, _ style: DSComponentStyle) -> some View {
        DSIcon(glyph, tone: tone == .success ? .success : .default)
            .dsIconFrame(style.between("box") ?? theme.size.controlLg)
            .dsBox(DSBox(fill, radius: style.radius("radius")).filledExactly)
    }
}
