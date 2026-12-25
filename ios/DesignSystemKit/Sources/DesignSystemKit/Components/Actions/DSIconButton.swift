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
    /// Set by a Top Bar whose `actionFill` is `tonal`: the button is a filled circle of the middle control size.
    var isBarCircle = false
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsEndsRow) private var endsRow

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
        let side = isBarCircle ? theme.size.controlMd : style.size(size == .regular ? "size" : "sizeCompact")
        let isLarge = size == .regular || isBarCircle
        Button(action: action) {
            ZStack {
                if isLoading { DSSpinner(size: isLarge ? .medium : .small) } else { DSIcon(glyph, size: isLarge ? .medium : .small) }
            }
            .dsIconFrame(side)
        }
        .buttonStyle(.dsPressable(box(style)))
        .dsBusy(isLoading)
        .accessibilityLabel(label)
        // At the end of a row the glyph, not its empty frame, lines up with the row's edge.
        .padding(.trailing, endsRow && emphasis == .tertiary ? ((isLarge ? theme.size.iconMd : theme.size.iconSm) - side) / 2 : 0)
    }

    private func box(_ style: DSComponentStyle) -> DSBox {
        let stroke = style.stroke("stroke")
        let fill = switch emphasis {
        case .primary: theme.fill(.solid, tone: style.tone("primaryColor"), stroke: stroke)
        case .secondary: theme.fill(style.fill("secondaryFill"), stroke: stroke)
        case .tertiary: theme.fill(.ghost)
        }
        if isBarCircle {
            // A primary action keeps its colour, or it would no longer stand out.
            return DSBox(emphasis == .primary ? fill : theme.fill(.sunken), radius: theme.shape.full)
        }
        return DSBox(fill, radius: style.radius("radius"), elevation: style.elevation("elevation"))
    }
}
