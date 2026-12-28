import SwiftUI

/// A run of text in one typography role.
public struct DSText: View {
    public typealias Role = DSTextRole
    public enum Tone: String, CaseIterable, Sendable { case `default`, muted, subtle, accent, danger, inverse }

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
        Text(text)
            .dsTextStyle(theme.type[role])
            .foregroundStyle(color)
            .dsDimsWhenDisabled()
    }

    private var color: Color {
        switch tone {
        case .default: contentColor ?? theme.colors.text
        case .muted: theme.colors.textMuted
        case .subtle: theme.colors.textSubtle
        case .accent: theme.colors.accentText
        case .danger: theme.content(.dangerText, .word)
        case .inverse: theme.colors.textInverse
        }
    }
}
