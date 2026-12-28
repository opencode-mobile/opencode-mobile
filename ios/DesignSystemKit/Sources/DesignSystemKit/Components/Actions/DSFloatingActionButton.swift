import SwiftUI

/// The main action of a screen, floating above its content. `labelContent` shows when `label` is
/// `extended`; otherwise VoiceOver reads it.
public struct DSFloatingActionButton: View {
    public enum Size: String, CaseIterable, Sendable { case regular, small }
    /// `fill` takes all the width its place offers: in a row, what the other items leave.
    public enum Width: String, CaseIterable, Sendable { case hug, fill }
    public enum Label: String, CaseIterable, Sendable { case icon, extended }

    private let glyph: DSGlyph?
    private let labelContent: String
    private let size: Size
    private let label: Label
    private let width: Width
    private let action: () -> Void
    @Environment(\.dsTheme) private var theme
    @DSGlassReader private var glassRoom

    public init(
        _ glyph: DSGlyph,
        labelContent: String,
        size: Size = .regular,
        label: Label = .icon,
        width: Width = .hug,
        action: @escaping () -> Void
    ) {
        self.glyph = glyph
        self.labelContent = labelContent
        self.size = size
        self.label = label
        self.width = width
        self.action = action
    }

    /// Only text, without a glyph.
    public init(_ labelContent: String, size: Size = .regular, width: Width = .hug, action: @escaping () -> Void) {
        glyph = nil
        self.labelContent = labelContent
        self.size = size
        label = .extended
        self.width = width
        self.action = action
    }

    public var body: some View {
        let style = theme.component("fab")
        let space = theme.space
        let isSmall = size == .small
        let fills = width == .fill
        // One that fills its place is as tall as a Button there.
        let side = isSmall ? theme.size.controlMd : theme.size.controlLg + (fills ? 0 : space.sm)
        let fill = fill(style)
        Button(action: action) {
            HStack(spacing: space.sm) {
                if let glyph { DSIcon(glyph, size: isSmall || fills ? .medium : .large) }
                if label == .extended { Text(labelContent).dsTextStyle(theme.type.label) }
            }
            .padding(.vertical, label == .extended ? space.xs : 0)
            .padding(.leading, label == .extended ? (isSmall && glyph != nil && !fills ? space.md : space.lg) : 0)
            .padding(.trailing, label == .extended ? (isSmall || glyph == nil || fills ? space.lg : space.xl) : 0)
            .frame(minWidth: side, maxWidth: fills ? .infinity : nil, minHeight: side)
        }
        .buttonStyle(.dsPressable(DSBox(fill, radius: style.radius("radius"), elevation: style.elevation("elevation")).glass(style.isGlass("material", in: glassRoom), holds: label == .extended ? .words : .glyphsOnRaised)))
        .accessibilityLabel(labelContent)
    }

    private func fill(_ style: DSComponentStyle) -> DSFillStyle {
        // A light button over light content needs an edge, whatever the stroke setting says.
        if style.option("color") == "surface" { return theme.fill(.raised, stroke: theme.stroke.hairline) }
        return theme.fill(.solid, tone: style.tone("color"), stroke: style.stroke("stroke"))
    }
}
