import SwiftUI

/// What a screen shows when there is nothing to list, or loading failed.
public struct DSEmptyState: View {
    public enum Kind: String, CaseIterable, Sendable { case empty, error, noResults }
    private enum Align: String, CaseIterable { case center, start }
    private enum IconContainer: String, CaseIterable { case none, tonal, outline }

    private let kind: Kind
    private let glyph: DSGlyph
    private let title: String
    private let message: String?
    private let actionLabel: String?
    private let action: () -> Void
    @Environment(\.dsTheme) private var theme
    @Environment(\.dynamicTypeSize) private var typeSize
    @Environment(\.dsScreenMargin) private var screenMargin

    /// `glyph` nil shows the kind's own. Without `actionLabel` there is no button.
    public init(
        kind: Kind = .empty,
        title: String,
        body: String? = nil,
        glyph: DSGlyph? = nil,
        actionLabel: String? = nil,
        action: @escaping () -> Void = {}
    ) {
        self.kind = kind
        self.title = title
        message = body
        self.glyph = glyph ?? kind.glyph
        self.actionLabel = actionLabel
        self.action = action
    }

    public var body: some View {
        let style = theme.component("emptyState")
        let isCentered = style.option("align", as: Align.self) == .center
        VStack(alignment: isCentered ? .center : .leading, spacing: theme.space.sm) {
            icon(style.option("iconContainer", as: IconContainer.self)).padding(.bottom, theme.space.xs)
            Text(title)
                .dsTitleInk(style.text("titleText"))
                .dsTextStyle(style.text("titleText"))
                .foregroundStyle(theme.colors.text)
                .accessibilityAddTraits(.isHeader)
            if let message {
                Text(message)
                    .dsTextStyle(theme.type.body)
                    .foregroundStyle(theme.colors.textMuted)
                    // About 36 characters a line.
                    .frame(maxWidth: typeSize.isAccessibilitySize ? nil : theme.type.body.size * 20, alignment: isCentered ? .center : .leading)
            }
            if let actionLabel {
                DSButton(actionLabel, emphasis: kind.emphasis, action: action)
                    // A see-through button lines its label up with the text above it.
                    .padding(.leading, !isCentered && kind.emphasis == .tertiary ? -theme.component("button").space("padX") : 0)
                    .padding(.top, theme.space.md)
            }
        }
        .multilineTextAlignment(isCentered ? .center : .leading)
        .padding(.vertical, theme.space.xl)
        // A screen brings the page margin itself.
        .padding(.horizontal, screenMargin == nil ? theme.space.screen : 0)
        .frame(maxWidth: .infinity, alignment: isCentered ? .center : .leading)
        .accessibilityElement(children: .contain)
    }

    @ViewBuilder private func icon(_ container: IconContainer) -> some View {
        let isError = kind == .error
        let side = theme.size.iconLg * 2.5
        switch container {
        case .none: DSIcon(glyph, size: .large, tone: isError ? .danger : .muted)
        case .tonal, .outline:
            DSIcon(glyph, size: .large)
                .dsIconFrame(side)
                .dsBox(DSBox(
                    theme.fill(container == .tonal ? .tonal : .outline, tone: isError ? .danger : .neutral),
                    radius: theme.component("surface").radius("radius")
                ))
        }
    }
}

private extension DSEmptyState.Kind {
    var glyph: DSGlyph {
        switch self {
        case .empty: .inbox
        case .error: .warning
        case .noResults: .search
        }
    }

    var emphasis: DSButton.Emphasis {
        switch self {
        case .empty: .primary
        case .error: .secondary
        case .noResults: .tertiary
        }
    }
}
