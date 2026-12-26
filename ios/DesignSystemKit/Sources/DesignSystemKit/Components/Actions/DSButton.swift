import SwiftUI

/// Starts an action.
public struct DSButton: View {
    public enum Emphasis: String, CaseIterable, Sendable { case primary, secondary, tertiary, danger }
    public enum Size: String, CaseIterable, Sendable { case regular, compact }
    public enum Width: String, CaseIterable, Sendable { case hug, fill }

    private let label: String
    private let emphasis: Emphasis
    private let size: Size
    private let width: Width
    private let leadingIcon: DSGlyph?
    private let trailingIcon: DSGlyph?
    private let isLoading: Bool
    private let action: () -> Void
    /// Set by a Button Group: the corners that meet a neighbour, and whether to take the row's height.
    var squareEdges: Edge.Set = []
    var fillsHeight = false
    @Environment(\.dsBarButtonHeight) private var barHeight
    @Environment(\.dsTheme) private var theme

    public init(
        _ label: String,
        emphasis: Emphasis = .primary,
        size: Size = .regular,
        width: Width = .hug,
        leadingIcon: DSGlyph? = nil,
        trailingIcon: DSGlyph? = nil,
        isLoading: Bool = false,
        action: @escaping () -> Void
    ) {
        self.label = label
        self.emphasis = emphasis
        self.size = size
        self.width = width
        self.leadingIcon = leadingIcon
        self.trailingIcon = trailingIcon
        self.isLoading = isLoading
        self.action = action
    }

    public var body: some View {
        let style = theme.component("button")
        let iconSize: DSIcon.Size = size == .regular ? .medium : .small
        Button(action: action) {
            HStack(spacing: theme.space.sm) {
                if let leadingIcon { DSIcon(leadingIcon, size: iconSize) }
                Text(label)
                    .dsTextStyle(style.text("text"))
                    .multilineTextAlignment(.center)
                if let trailingIcon { DSIcon(trailingIcon, size: iconSize) }
            }
            .opacity(isLoading ? 0 : 1)
            .overlay { if isLoading { DSSpinner(size: size == .regular ? .medium : .small) } }
            .padding(.horizontal, style.space("padX"))
            .padding(.vertical, theme.space.xs)
            .frame(
                maxWidth: width == .fill ? .infinity : nil,
                minHeight: size == .compact ? barHeight ?? style.size("heightCompact") : style.size("height"),
                maxHeight: fillsHeight ? .infinity : nil
            )
        }
        .buttonStyle(.dsPressable(box(style)))
        .dsBusy(isLoading)
        .accessibilityLabel(label)
    }

    private func box(_ style: DSComponentStyle) -> DSBox {
        let stroke = style.stroke("stroke")
        let fill = switch emphasis {
        case .primary: theme.fill(style.fill("primaryFill"), tone: style.tone("primaryColor"), stroke: stroke)
        case .secondary: theme.fill(style.fill("secondaryFill"), stroke: stroke)
        case .tertiary: theme.fill(style.fill("tertiaryFill"))
        case .danger: theme.fill(style.fill("dangerFill"), tone: .danger, stroke: stroke)
        }
        var box = DSBox(fill, radius: style.radius("radius"), elevation: style.elevation("elevation"))
        box.squareEdges = squareEdges
        return box
    }
}
