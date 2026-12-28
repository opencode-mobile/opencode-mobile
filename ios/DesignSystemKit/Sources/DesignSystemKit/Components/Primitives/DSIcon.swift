import SwiftUI

/// One glyph from the icon set, tinted by a colour role. It grows with the text size. Hidden from VoiceOver unless it has a label.
public struct DSIcon: View {
    public enum Size: String, CaseIterable, Sendable { case small, medium, large }
    public enum Tone: String, CaseIterable, Sendable { case `default`, muted, accent, success, warning, danger, info, inverse }
    /// `solid` fills a glyph that still reads when filled. Any other glyph stays an outline.
    public enum Fill: String, CaseIterable, Sendable { case outline, solid }

    private let glyph: DSGlyph
    private let size: Size
    private let tone: Tone
    private let fill: Fill
    private let label: String?
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsContentColor) private var contentColor
    @Environment(\.dsIsChosenOnGlass) private var isChosenOnGlass
    @DSIconScale private var scale

    public init(_ glyph: DSGlyph, size: Size = .medium, tone: Tone = .default, fill: Fill = .outline, accessibilityLabel: String? = nil) {
        self.glyph = glyph
        self.size = size
        self.tone = tone
        self.fill = fill
        label = accessibilityLabel
    }

    public var body: some View {
        DSGlyphView(glyph: glyph, size: size.length(theme) * scale, isSolid: fill == .solid || isChosenOnGlass)
            .foregroundStyle(color)
            .dsDimsWhenDisabled()
            .accessibilityElement()
            .accessibilityLabel(label ?? "")
            .accessibilityAddTraits(.isImage)
            .accessibilityHidden(label == nil)
    }

    private var color: Color {
        switch tone {
        case .default: contentColor ?? theme.colors.text
        case .muted: theme.colors.textMuted
        case .accent: theme.colors.accentText
        case .success: theme.content(.success, .glyph)
        case .warning: theme.content(.warning, .glyph)
        case .danger: theme.content(.dangerText, .glyph)
        case .info: theme.content(.info, .glyph)
        case .inverse: theme.colors.textInverse
        }
    }
}

extension EnvironmentValues {
    /// Glyphs are the solid drawing, for something selected that has lost its colour on glass.
    @Entry var dsIsChosenOnGlass = false
}

extension DSIcon.Size {
    func length(_ theme: DSTheme) -> CGFloat {
        switch self {
        case .small: theme.size.iconSm
        case .medium: theme.size.iconMd
        case .large: theme.size.iconLg
        }
    }
}
