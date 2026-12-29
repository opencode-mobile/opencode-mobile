import SwiftUI

/// A run of text in one typography role.
public struct DSText: View {
    public typealias Role = DSTextRole
    /// `soft` is for long reading, `strong` for a title in any role, `link` for words that lead somewhere. `faint` is for a unit or a mark
    /// beside a value, never for words that say something found nowhere else.
    public enum Tone: String, CaseIterable, Sendable { case `default`, muted, subtle, accent, danger, inverse, soft, faint, strong, link }

    private let text: String
    private let role: Role
    private let tone: Tone
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsContentColor) private var contentColor

    public init(_ text: String, role: Role = .body, tone: Tone = .default) {
        self.text = text
        self.role = role
        self.tone = tone
    }

    public var body: some View {
        DSWords(text, theme.type[role])
            .foregroundStyle(tone.color(role, on: contentColor, in: theme))
            .dsDimsWhenDisabled()
    }
}

extension DSText.Tone {
    /// The colour of words in `role`, on what may have a content colour of its own.
    @MainActor func color(_ role: DSText.Role, on contentColor: Color?, in theme: DSTheme) -> Color {
        switch self {
        case .default: (theme.type[role].isTitle ? theme.titleInk(on: contentColor) : nil) ?? contentColor ?? theme.colors.text
        case .muted: theme.colors.textMuted
        case .subtle: theme.colors.textSubtle
        case .accent: theme.colors.accentText
        case .danger: theme.content(.dangerText, .word)
        case .inverse: theme.colors.textInverse
        case .soft: theme.colors.textSoft
        case .faint: theme.colors.textFaint
        case .strong: theme.titleInk(on: contentColor) ?? contentColor ?? theme.colors.text
        case .link: theme.colors.link
        }
    }
}
