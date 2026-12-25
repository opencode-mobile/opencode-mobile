import SwiftUI

/// A label and its value. Inside a List Group it has the padding of a List Item.
public struct DSKeyValueRow: View {
    public enum Layout: String, CaseIterable, Sendable { case inline, stacked }

    private let key: String
    private let value: String
    private let layout: Layout
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsGroupCorner) private var groupCorner
    @Environment(\.dsGroupHasEdges) private var groupHasEdges
    @Environment(\.dynamicTypeSize) private var dynamicTypeSize

    public init(_ key: String, value: String, layout: Layout = .inline) {
        self.key = key
        self.value = value
        self.layout = layout
    }

    public var body: some View {
        let style = theme.component("keyValueRow")
        let item = theme.component("listItem")
        let isGroupRow = groupCorner != nil
        let insets = DSRowInsets(theme, hasEdges: groupHasEdges)
        content(style)
            .padding(.horizontal, isGroupRow ? insets.content - insets.outset : 0)
            .padding(.vertical, isGroupRow ? item.space("padY") : 0)
            .dsDimsWhenDisabled()
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(key)
            .accessibilityValue(value)
    }

    @ViewBuilder private func content(_ style: DSComponentStyle) -> some View {
        let keyLabel = Text(key).dsTextStyle(style.text("keyText")).foregroundStyle(style.color("keyColor"))
        let valueLabel = Text(value).dsTextStyle(style.text("valueText"))
        // Side by side, the accessibility text sizes would leave a few letters per line.
        if layout == .stacked || dynamicTypeSize.isAccessibilitySize {
            VStack(alignment: .leading, spacing: theme.space.xxs) {
                keyLabel
                valueLabel
            }
            .multilineTextAlignment(.leading)
            .frame(maxWidth: .infinity, alignment: .leading)
        } else {
            HStack(alignment: .firstTextBaseline, spacing: theme.space.lg) {
                keyLabel.multilineTextAlignment(.leading)
                valueLabel.multilineTextAlignment(.trailing).frame(maxWidth: .infinity, alignment: .trailing)
            }
        }
    }
}
