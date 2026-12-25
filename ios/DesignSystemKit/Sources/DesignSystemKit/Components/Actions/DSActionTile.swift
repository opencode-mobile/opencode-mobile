import SwiftUI

/// A tile with an icon and a label, used in grids of actions. It takes its parent's width, and in a Grid
/// the height of its row.
public struct DSActionTile: View {
    public enum Layout: String, CaseIterable, Sendable { case stacked, inline }

    private let glyph: DSGlyph
    private let label: String
    private let caption: String?
    private let layout: Layout
    private let isSelected: Bool
    private let action: () -> Void
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsFillsCell) private var fillsCell
    @DSIconScale private var iconScale

    public init(
        _ glyph: DSGlyph,
        label: String,
        caption: String? = nil,
        layout: Layout = .stacked,
        isSelected: Bool = false,
        action: @escaping () -> Void
    ) {
        self.glyph = glyph
        self.label = label
        self.caption = caption
        self.layout = layout
        self.isSelected = isSelected
        self.action = action
    }

    public var body: some View {
        Button(action: action) {
            switch layout {
            case .stacked: stacked
            case .inline: inline
            }
        }
        .buttonStyle(.dsPressable(box))
        .accessibilityAddTraits(isSelected ? .isSelected : [])
    }

    private var stacked: some View {
        words
            .padding(.top, theme.size.iconLg * iconScale + theme.space.md)
            .frame(
                maxWidth: .infinity,
                minHeight: theme.size.row * 2 - theme.space.md * 2,
                maxHeight: fillsCell ? .infinity : nil,
                alignment: .bottomLeading
            )
            .overlay(alignment: .topLeading) { DSIcon(glyph, size: .large) }
            .overlay(alignment: .topTrailing) { if isSelected { DSIcon(.check, size: .small) } }
            .padding(theme.space.md)
    }

    private var inline: some View {
        HStack(spacing: theme.space.md) {
            DSIcon(glyph, size: .large)
            words.frame(maxWidth: .infinity, alignment: .leading)
            if isSelected { DSIcon(.check, size: .small) }
        }
        .padding(theme.space.md)
        .frame(minHeight: theme.size.touch, maxHeight: fillsCell ? .infinity : nil)
    }

    private var words: some View {
        VStack(alignment: .leading, spacing: theme.space.xxs) {
            DSText(label, role: .label)
            if let caption { DSText(caption, role: .caption, tone: isSelected ? .default : .muted) }
        }
        .multilineTextAlignment(.leading)
        // Never cut short by a rounded height at large text sizes.
        .fixedSize(horizontal: false, vertical: true)
    }

    private var box: DSBox {
        let style = theme.component("actionTile")
        let stroke = style.stroke("stroke")
        var fill = theme.fill(isSelected ? .tonal : style.fill("fill"), tone: isSelected ? .accent : .neutral, stroke: stroke)
        if isSelected, stroke > 0 { fill.border = theme.colors.accentText }
        return DSBox(fill, radius: style.radius("radius"), elevation: style.elevation("elevation"))
    }
}
