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
    private let secondaryAction: String?
    private let onSecondaryAction: () -> Void
    private let actionContent, secondaryActionContent: AnyView?
    private let showsGlyph, titleIsHeading: Bool
    @Environment(\.dsTheme) private var theme
    @DSDrawnTextSize private var typeSize
    @Environment(\.dsScreenMargin) private var screenMargin

    /// `glyph` nil shows the kind's own, and `showsGlyph` false none. Without `actionLabel` there is no button, and without
    /// `secondaryAction`, which is its words, no second one under it. The two contents are controls of the caller's own in their place.
    /// `titleIsHeading` false leaves the title a plain text for a screen reader.
    public init<ActionContent: View, SecondaryContent: View>(
        kind: Kind = .empty,
        title: String,
        body: String? = nil,
        glyph: DSGlyph? = nil,
        showsGlyph: Bool = true,
        titleIsHeading: Bool = true,
        actionLabel: String? = nil,
        action: @escaping () -> Void = {},
        secondaryAction: String? = nil,
        onSecondaryAction: @escaping () -> Void = {},
        @ViewBuilder actionContent: () -> ActionContent = { EmptyView() },
        @ViewBuilder secondaryActionContent: () -> SecondaryContent = { EmptyView() }
    ) {
        self.showsGlyph = showsGlyph
        self.titleIsHeading = titleIsHeading
        self.secondaryAction = secondaryAction
        self.onSecondaryAction = onSecondaryAction
        self.actionContent = ActionContent.self == EmptyView.self ? nil : AnyView(actionContent())
        self.secondaryActionContent = SecondaryContent.self == EmptyView.self ? nil : AnyView(secondaryActionContent())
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
        VStack(alignment: isCentered ? .center : .leading, spacing: 0) {
            if showsGlyph {
                icon(style).padding(.bottom, style.space("iconGap", or: "auto") ?? theme.space.sm + theme.space.xs)
            }
            DSWords(title, style.text("titleText"))
                .dsTitleInk(style.text("titleText"))
                .foregroundStyle(theme.colors.text)
                .accessibilityAddTraits(titleIsHeading ? .isHeader : [])
                // On the words alone: a caller's own action keeps its own.
                .multilineTextAlignment(isCentered ? .center : .leading)
            if let message {
                let text = style.text("bodyText"), fills = style.option("bodyWidth") == "fill"
                DSWords(message, text)
                    .foregroundStyle(theme.colors.textMuted)
                    .multilineTextAlignment(isCentered ? .center : .leading)
                    // About 36 characters a line.
                    .frame(maxWidth: fills || typeSize.isAccessibilitySize ? nil : text.size * 20, alignment: isCentered ? .center : .leading)
                    .padding(.top, style.space("bodyGap", or: "auto") ?? theme.space.sm)
            }
            actions(style, isCentered: isCentered)
        }
        .padding(.vertical, style.space("padY"))
        // A screen brings the page margin itself.
        .padding(.horizontal, screenMargin == nil ? style.space("padX") : 0)
        .frame(maxWidth: .infinity, alignment: isCentered ? .center : .leading)
        .accessibilityElement(children: .contain)
    }

    @ViewBuilder private func actions(_ style: DSComponentStyle, isCentered: Bool) -> some View {
        let gap = style.space("actionGap", or: "auto") ?? theme.space.sm + theme.space.md
        let hasFirst = actionContent != nil || actionLabel != nil
        let width: DSButton.Width = style.option("actionWidth") == "fill" ? .fill : .hug
        if let actionContent {
            actionContent.padding(.top, gap)
        } else if let actionLabel {
            button(actionLabel, kind.emphasis, width, isCentered: isCentered, action).padding(.top, gap)
        }
        if let secondaryActionContent {
            secondaryActionContent.padding(.top, hasFirst ? theme.space.sm : gap)
        } else if let secondaryAction {
            button(secondaryAction, .secondary, width, isCentered: isCentered, onSecondaryAction).padding(.top, hasFirst ? theme.space.sm : gap)
        }
    }

    private func button(_ label: String, _ emphasis: DSButton.Emphasis, _ width: DSButton.Width, isCentered: Bool, _ action: @escaping () -> Void) -> some View {
        DSButton(label, emphasis: emphasis, width: width, action: action)
            // A see-through button lines its label up with the text above it.
            .padding(.leading, !isCentered && width == .hug && emphasis == .tertiary ? -theme.component("button").space("padX") : 0)
    }

    @ViewBuilder private func icon(_ style: DSComponentStyle) -> some View {
        let isError = kind == .error, container = style.option("iconContainer", as: IconContainer.self)
        let side = theme.size.iconLg * 2.5
        switch container {
        case .none: DSIcon(glyph, size: .large, tone: isError ? .danger : .muted).sized(style.size("iconSize"))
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
