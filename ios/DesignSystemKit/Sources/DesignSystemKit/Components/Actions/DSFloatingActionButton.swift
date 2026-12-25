import SwiftUI

/// The main action of a screen, floating above its content. `labelContent` shows when `label` is
/// `extended`; otherwise VoiceOver reads it.
public struct DSFloatingActionButton: View {
    public enum Size: String, CaseIterable, Sendable { case regular, small }
    public enum Label: String, CaseIterable, Sendable { case icon, extended }

    private let glyph: DSGlyph?
    private let labelContent: String
    private let size: Size
    private let label: Label
    private let action: () -> Void
    @Environment(\.dsTheme) private var theme

    public init(
        _ glyph: DSGlyph,
        labelContent: String,
        size: Size = .regular,
        label: Label = .icon,
        action: @escaping () -> Void
    ) {
        self.glyph = glyph
        self.labelContent = labelContent
        self.size = size
        self.label = label
        self.action = action
    }

    /// Only text, without a glyph.
    public init(_ labelContent: String, size: Size = .regular, action: @escaping () -> Void) {
        glyph = nil
        self.labelContent = labelContent
        self.size = size
        label = .extended
        self.action = action
    }

    public var body: some View {
        let style = theme.component("fab")
        let space = theme.space
        let isSmall = size == .small
        let side = isSmall ? theme.size.controlMd : theme.size.controlLg + space.sm
        let fill = fill(style)
        Button(action: action) {
            HStack(spacing: space.sm) {
                if let glyph { DSIcon(glyph, size: isSmall ? .medium : .large) }
                if label == .extended { Text(labelContent).dsTextStyle(theme.type.label) }
            }
            .padding(.vertical, label == .extended ? space.xs : 0)
            .padding(.leading, label == .extended ? (isSmall && glyph != nil ? space.md : space.lg) : 0)
            .padding(.trailing, label == .extended ? (isSmall || glyph == nil ? space.lg : space.xl) : 0)
            .frame(minWidth: side, minHeight: side)
        }
        .buttonStyle(.dsPressable(DSBox(fill, radius: style.radius("radius"), elevation: style.elevation("elevation"))))
        .accessibilityLabel(labelContent)
    }

    private func fill(_ style: DSComponentStyle) -> DSFillStyle {
        // A light button over light content needs an edge, whatever the stroke setting says.
        if style.option("color") == "surface" { return theme.fill(.raised, stroke: theme.stroke.hairline) }
        return theme.fill(.solid, tone: style.tone("color"), stroke: style.stroke("stroke"))
    }
}
