import SwiftUI

/// The name of what a page is about, at the top of its content.
public struct DSPageHeader<Content: View>: View {
    public typealias Size = DSPageHeaderSize
    public typealias Icon = DSPageHeaderIcon
    private enum EyebrowColor: String, CaseIterable { case textSubtle, textMuted, accent }

    private let title: String
    private let eyebrow: String?
    private let glyph: DSGlyph?
    private let glyphTone: DSIcon.Tone
    private let subtitle: String?
    private let size: Size
    private let icon: Icon
    private let content: Content
    @Environment(\.dsTheme) private var theme

    /// - Parameters:
    ///   - eyebrow: A few words over the title, such as a number.
    ///   - icon: Where the `glyph` stands. `beside` keeps it next to the title's first line.
    ///   - content: What belongs to the name, such as a Status Label or Tags.
    public init(
        _ title: String,
        eyebrow: String? = nil,
        glyph: DSGlyph? = nil,
        glyphTone: DSIcon.Tone = .accent,
        subtitle: String? = nil,
        size: Size = .regular,
        icon: Icon = .above,
        @ViewBuilder content: () -> Content = { EmptyView() }
    ) {
        self.title = title
        self.eyebrow = eyebrow
        self.glyph = glyph
        self.glyphTone = glyphTone
        self.subtitle = subtitle
        self.size = size
        self.icon = icon
        self.content = content()
    }

    public var body: some View {
        let style = theme.component("pageHeader")
        let gap = style.space("gap"), titleText = style.text(size == .large ? "largeTitleText" : "titleText")
        VStack(alignment: .leading, spacing: gap) {
            if let eyebrow { line(eyebrow, style.text("eyebrowText"), eyebrowColor(style)) }
            if let glyph, icon == .above { mark(glyph, style) }
            HStack(alignment: .top, spacing: gap) {
                if let glyph, icon == .beside {
                    // As tall as the title's first line, with the icon in its middle.
                    Text(verbatim: " ").dsTextStyle(titleText).hidden()
                        .frame(width: iconSize(style).length(theme))
                        .overlay { mark(glyph, style) }
                        .accessibilityHidden(true)
                }
                line(title, titleText, theme.titleInk(on: nil).flatMap { titleText.isTitle ? $0 : nil } ?? theme.colors.text)
                    .accessibilityAddTraits(.isHeader)
                    .accessibilityHeading(.h1)
            }
            if let subtitle { line(subtitle, style.text("subtitleText"), theme.colors.textMuted) }
            content
        }
    }

    private func line(_ words: String, _ text: DSTextStyle, _ color: Color) -> some View {
        Text(words).dsTextStyle(text).foregroundStyle(color).fixedSize(horizontal: false, vertical: true)
    }

    /// It does not grow with the text.
    private func mark(_ glyph: DSGlyph, _ style: DSComponentStyle) -> some View {
        DSIcon(glyph, size: iconSize(style), tone: glyphTone).dynamicTypeSize(.large)
    }

    private func iconSize(_ style: DSComponentStyle) -> DSIcon.Size { style.option("iconSize") == "iconMd" ? .medium : .large }

    private func eyebrowColor(_ style: DSComponentStyle) -> Color {
        switch style.option("eyebrowColor", as: EyebrowColor.self) {
        case .textSubtle: theme.colors.textSubtle
        case .textMuted: theme.colors.textMuted
        case .accent: theme.colors.accentText
        }
    }
}

public enum DSPageHeaderSize: String, CaseIterable, Sendable { case regular, large }
public enum DSPageHeaderIcon: String, CaseIterable, Sendable { case above, beside }
