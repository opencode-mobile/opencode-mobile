import SwiftUI

/// A button that shows only an icon.
public struct DSIconButton: View {
    public enum Emphasis: String, CaseIterable, Sendable { case primary, secondary, tertiary }
    public enum Size: String, CaseIterable, Sendable { case regular, compact }

    private let glyph: DSGlyph
    private let label: String
    private let emphasis: Emphasis
    private let size: Size
    private let isLoading: Bool
    private let action: () -> Void
    @Environment(\.dsTheme) private var theme

    public init(
        _ glyph: DSGlyph,
        accessibilityLabel: String,
        emphasis: Emphasis = .secondary,
        size: Size = .regular,
        isLoading: Bool = false,
        action: @escaping () -> Void
    ) {
        self.glyph = glyph
        label = accessibilityLabel
        self.emphasis = emphasis
        self.size = size
        self.isLoading = isLoading
        self.action = action
    }

    public var body: some View {
        let style = theme.component("iconButton")
        let side = style.size(size == .regular ? "size" : "sizeCompact")
        Button(action: action) {
            ZStack {
                if isLoading { DSSpinner(size: .small) } else { DSIcon(glyph, size: size == .regular ? .medium : .small) }
            }
            .frame(width: side, height: side)
        }
        .buttonStyle(.dsPressable(box(style)))
        .dsBusy(isLoading)
        .accessibilityLabel(label)
    }

    private func box(_ style: DSComponentStyle) -> DSBox {
        let stroke = style.stroke("stroke")
        let fill = switch emphasis {
        case .primary: theme.fill(.solid, tone: style.tone("primaryColor"), stroke: stroke)
        case .secondary: theme.fill(style.fill("secondaryFill"), stroke: stroke)
        case .tertiary: theme.fill(.ghost)
        }
        return DSBox(fill, radius: style.radius("radius"), elevation: style.elevation("elevation"))
    }
}
