import SwiftUI

/// A button that shows only an icon.
public struct DSIconButton: View {
    /// `danger` is a tertiary button whose glyph is in the danger colour.
    public enum Emphasis: String, CaseIterable, Sendable { case primary, secondary, tertiary, danger }
    public enum Size: String, CaseIterable, Sendable { case regular, compact }

    private let glyph: DSGlyph
    private let glyphFill: DSIcon.Fill
    private let label: String
    private let emphasis: Emphasis
    private let size: Size
    private let isLoading: Bool
    private let action: () -> Void
    /// Set by a bar, which has settings of its own for its buttons.
    var barLook: DSBarButtonLook?
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsEndsRow) private var endsRow

    public init(
        _ glyph: DSGlyph,
        glyphFill: DSIcon.Fill = .outline,
        accessibilityLabel: String,
        emphasis: Emphasis = .secondary,
        size: Size = .regular,
        isLoading: Bool = false,
        action: @escaping () -> Void
    ) {
        self.glyph = glyph
        self.glyphFill = glyphFill
        label = accessibilityLabel
        self.emphasis = emphasis
        self.size = size
        self.isLoading = isLoading
        self.action = action
    }

    public var body: some View {
        let style = theme.component("iconButton")
        let side = barLook?.circle ?? style.size(size == .regular ? "size" : "sizeCompact")
        let glyphSize = barLook?.glyph ?? (size == .regular ? .medium : .small)
        let button = Button(action: action) {
            ZStack {
                if isLoading { DSSpinner(size: glyphSize == .small ? .small : .medium) } else { DSIcon(glyph, size: glyphSize, fill: glyphFill) }
            }
            .dsIconFrame(side)
        }
        Group {
            // The cells of a capsule touch, so a focus ring stays inside its own.
            if barLook?.isInCapsule == true {
                button.buttonStyle(DSInsetPressableStyle(box: box(style)))
            } else {
                button.buttonStyle(.dsPressable(box(style)))
            }
        }
        .dsBusy(isLoading)
        .accessibilityLabel(label)
        // At the end of a row the glyph, not its empty frame, lines up with the row's edge.
        .padding(.trailing, endsRow && (emphasis == .tertiary || emphasis == .danger) ? (glyphSize.length(theme) - side) / 2 : 0)
    }

    private func box(_ style: DSComponentStyle) -> DSBox {
        let stroke = style.stroke("stroke")
        let fill = switch emphasis {
        case .primary: theme.fill(.solid, tone: style.tone("primaryColor"), stroke: stroke)
        case .secondary: theme.fill(style.fill("secondaryFill"), stroke: stroke)
        case .tertiary: theme.fill(.ghost)
        case .danger: theme.fill(.ghost).recoloured(theme.colors.danger)
        }
        if let barLook, barLook.circle != nil {
            // A primary action keeps its colour, or it would no longer stand out. In a capsule the capsule has the fill.
            var circle = barLook.isInCapsule ? theme.fill(.ghost) : theme.fill(.sunken, stroke: barLook.stroke)
            if emphasis == .primary { circle = fill }
            if emphasis == .danger { circle.content = fill.content }
            return DSBox(circle, radius: theme.shape.full)
        }
        return DSBox(fill, radius: style.radius("radius"), elevation: style.elevation("elevation"))
    }
}
