import SwiftUI

/// One glyph from the icon set, tinted by a colour role. It grows with the text size. Hidden from VoiceOver unless it has a label.
public struct DSIcon: View {
    public enum Size: String, CaseIterable, Sendable { case small, medium, large }
    public enum Tone: String, CaseIterable, Sendable { case `default`, muted, accent, danger, inverse }

    private let glyph: DSGlyph
    private let size: Size
    private let tone: Tone
    private let label: String?
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsContentColor) private var contentColor
    @DSIconScale private var scale

    public init(_ glyph: DSGlyph, size: Size = .medium, tone: Tone = .default, accessibilityLabel: String? = nil) {
        self.glyph = glyph
        self.size = size
        self.tone = tone
        label = accessibilityLabel
    }

    public var body: some View {
        DSGlyphView(glyph: glyph, size: size.length(theme) * scale)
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
        case .danger: theme.colors.danger
        case .inverse: theme.colors.textInverse
        }
    }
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
