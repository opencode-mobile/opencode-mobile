import SwiftUI

/// A pill of actions floating above the content.
public struct DSFloatingDock: View {
    private let actions: [DSBarAction]
    private let label: String?
    @Environment(\.dsTheme) private var theme
    @DSGlassReader private var glassRoom

    public init(_ actions: [DSBarAction], accessibilityLabel: String? = nil) {
        self.actions = actions
        label = accessibilityLabel
    }

    public var body: some View {
        let style = theme.component("floatingDock")
        let word = style.fill("fill")
        let stroke = style.stroke("stroke")
        let fill = theme.grounds.fill(word, stroke: stroke)
        HStack(spacing: theme.space.sm) {
            ForEach(actions.indices, id: \.self) { DSDockButton(action: actions[$0], dock: fill, isInverse: word == .inverse) }
        }
        .dsTouchGap(horizontal: theme.space.sm)
        .padding(theme.space.sm + stroke)
        .dsBox(DSBox(fill, radius: style.radius("radius"), elevation: style.elevation("elevation")).glass(style.isGlass("material", in: glassRoom), holds: .glyphs))
        .accessibilityElement(children: .contain)
        .accessibilityLabel(label ?? "")
    }
}

/// Icon Button's compact shape, lying flat on the dock and readable on its fill, which may be inverse.
private struct DSDockButton: View {
    let action: DSBarAction
    let dock: DSFillStyle
    let isInverse: Bool
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let style = theme.component("iconButton")
        let side = style.size("sizeCompact")
        Button(action: action.action) {
            DSIcon(action.glyph, size: .small).dsIconFrame(side)
        }
        .buttonStyle(.dsPressable(DSBox(fill(style), radius: style.radius("radius"))))
        .disabled(!action.isEnabled)
        .accessibilityLabel(action.label)
    }

    private func fill(_ style: DSComponentStyle) -> DSFillStyle {
        let stroke = style.stroke("stroke")
        return switch action.emphasis {
        case .tertiary: .plain(dock.content)
        case .danger: .plain(theme.content(.dangerText, .glyph))
        // The inverse fill is the primary colour in most styles, so the two swap.
        case .primary where isInverse: theme.fill(.surface, stroke: stroke)
        case .primary: theme.fill(.solid, tone: style.tone("primaryColor"), stroke: stroke)
        case .secondary: theme.fill(style.fill("secondaryFill"), stroke: stroke)
        }
    }
}
