import SwiftUI

/// The title above a section, with an optional action.
public struct DSSectionHeader: View {
    public enum Action: String, CaseIterable, Sendable { case none, link }
    private enum Rule: String, CaseIterable { case none, below, above }
    private enum Band: String, CaseIterable { case none, sunken }

    let title: String
    private let action: Action
    private let actionContent: String
    private let onAction: () -> Void
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsScreenMargin) private var margin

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
        let isBand = style.option("band", as: Band.self) == .sunken
        // A band runs to the edges of the page, while its words stay where they are.
        let reach = isBand ? margin ?? 0 : 0
        VStack(spacing: 0) {
            if rule == .above { DSDivider() }
            DSRowParts(space: theme.space, least: 0) {
                Text(title)
                    .dsTitleInk(style.text("text"))
                    .dsTextStyle(style.text("text"))
                    .foregroundStyle(style.color("color"))
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .accessibilityAddTraits(.isHeader)
                    .layoutValue(key: DSRowPart.self, value: .text)
                DSLongestWord(title, style.text("text")).layoutValue(key: DSRowPart.self, value: .word)
                if action == .link {
                    DSLink(actionContent, action: onAction)
                        .layoutValue(key: DSHasLabel.self, value: true)
                        .layoutValue(key: DSRowPart.self, value: .control)
                }
            }
            .padding(.top, isBand || rule == .above ? theme.space.sm : theme.space.xs)
            .padding(.bottom, isBand || rule == .below ? theme.space.sm : theme.space.xs)
            .padding(.horizontal, style.space("padX") + reach)
            if rule == .below { DSDivider() }
        }
        .background { if isBand { theme.grounds.colors.surfaceSunken.accessibilityHidden(true) } }
        .padding(.horizontal, -reach)
        .dsDimsWhenDisabled()
    }
}
