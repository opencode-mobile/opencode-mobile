import SwiftUI

/// One glyph from the icon set, tinted by a colour role. It grows with the text size. Hidden from VoiceOver unless it has a label.
public struct DSIcon: View {
    public enum Size: String, CaseIterable, Sendable { case small, medium, large }
    public enum Tone: String, CaseIterable, Sendable { case `default`, muted, accent, success, warning, danger, info, inverse, faint, link }
    /// `solid` fills a glyph that still reads when filled. Any other glyph stays an outline.
    public enum Fill: String, CaseIterable, Sendable { case outline, solid }

    private let glyph: DSGlyph
    private let size: Size
    private let tone: Tone
    private let fill: Fill
    private let label: String?
    /// Set by a component whose glyph is none of the three sizes.
    var side: CGFloat?
    /// The glyph of a `mini` part.
    static let miniSide: CGFloat = 12
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsContentColor) private var contentColor
    @Environment(\.dsGlyphSide) private var slotSide
    @Environment(\.dsGlyphInk) private var slotInk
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
        DSGlyphView(glyph: glyph, size: (side ?? slotSide ?? size.length(theme)) * scale, isSolid: fill == .solid || isChosenOnGlass)
            .foregroundStyle(color)
            .dsDimsWhenDisabled(isOneDrawing: fill == .outline && !isChosenOnGlass)
            .accessibilityElement()
            .accessibilityLabel(label ?? "")
            .accessibilityAddTraits(.isImage)
            .accessibilityHidden(label == nil)
    }

    private var color: Color {
        if let slotInk { return slotInk }
        return switch tone {
        case .default: contentColor ?? theme.colors.text
        case .muted: theme.colors.textMuted
        case .accent: theme.colors.accentText
        case .success: theme.content(.success, .glyph)
        case .warning: theme.content(.warning, .glyph)
        case .danger: theme.content(.dangerText, .glyph)
        case .info: theme.content(.info, .glyph)
        case .inverse: theme.colors.textInverse
        case .faint: theme.colors.textFaint
        case .link: theme.colors.link
        }
    }
}

extension DSIcon {
    func sized(_ side: CGFloat?) -> DSIcon {
        var copy = self
        copy.side = side
        return copy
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

public extension View {
    /// An Icon in here without a tone of its own takes the colour of text, where its place would give it a quieter one, as the end of a List Item does.
    func dsIconInTextColor() -> some View { modifier(DSTextColored()) }
}

private struct DSTextColored: ViewModifier {
    @Environment(\.dsTheme) private var theme

    func body(content: Content) -> some View { content.environment(\.dsContentColor, theme.colors.text) }
}
