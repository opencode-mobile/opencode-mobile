import SwiftUI

/// The title above a section, with an optional action.
public struct DSSectionHeader: View {
    public enum Action: String, CaseIterable, Sendable { case none, link }
    private enum Rule: String, CaseIterable { case none, below, above }

    private let title: String
    private let action: Action
    private let actionContent: String
    private let onAction: () -> Void
    @Environment(\.dsTheme) private var theme

    public init(_ title: String) {
        self.init(title, action: .none, actionContent: "") {}
    }

    /// `actionContent` is the link's label.
    public init(_ title: String, action: Action, actionContent: String, onAction: @escaping () -> Void) {
        self.title = title
        self.action = action
        self.actionContent = actionContent
        self.onAction = onAction
    }

    public var body: some View {
        let style = theme.component("sectionHeader")
        let rule = style.option("rule", as: Rule.self)
        VStack(spacing: 0) {
            if rule == .above { DSDivider() }
            HStack(spacing: theme.space.md) {
                Text(title)
                    .dsTextStyle(style.text("text"))
                    .foregroundStyle(style.color("color"))
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .accessibilityAddTraits(.isHeader)
                if action == .link { DSHeaderLink(label: actionContent, action: onAction) }
            }
            .padding(.top, rule == .above ? theme.space.sm : theme.space.xs)
            .padding(.bottom, rule == .below ? theme.space.sm : theme.space.xs)
            .padding(.horizontal, style.space("padX"))
            if rule == .below { DSDivider() }
        }
        .dsDimsWhenDisabled()
    }
}

/// Stands in for a standalone Link and reads its settings. Replace it with `DSLink` once that is here.
private struct DSHeaderLink: View {
    let label: String
    let action: () -> Void
    @Environment(\.dsTheme) private var theme

    var body: some View {
        Button(action: action) {
            Text(label).dsTextStyle(theme.component("link").text("text"))
        }
        .buttonStyle(DSHeaderLinkStyle(theme: theme))
        .accessibilityAddTraits(.isLink)
        .accessibilityRemoveTraits(.isButton)
    }
}

private struct DSHeaderLinkStyle: ButtonStyle {
    private enum Underline: String, CaseIterable { case none, always, pressed }

    let theme: DSTheme

    func makeBody(configuration: Configuration) -> some View {
        let style = theme.component("link")
        let underline = style.option("underline", as: Underline.self)
        var fill = theme.fill(.ghost)
        fill.content = style.color("color")
        fill.isUnderlined = underline == .always || (underline == .pressed && configuration.isPressed)
        return DSPressableStyle(box: DSBox(fill, radius: theme.shape.xs)).makeBody(configuration: configuration)
    }
}
