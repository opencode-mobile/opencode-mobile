import SwiftUI

/// A tile with an icon and a label, used in grids of actions. It takes its parent's width, and in a Grid
/// the height of its row.
public struct DSActionTile: View {
    public enum Layout: String, CaseIterable, Sendable { case stacked, inline }

    private let glyph: DSGlyph
    private let glyphFill: DSIcon.Fill
    private let source: DSImageSource?
    private let label: String
    private let caption: String?
    private let layout: Layout
    private let isSelected: Bool
    private let action: () -> Void
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsFillsCell) private var fillsCell
    @Environment(\.dynamicTypeSize) private var dynamicTypeSize
    @DSIconScale private var iconScale

    /// `source` is a picture in place of the glyph, in the `inline` layout.
    public init(
        _ glyph: DSGlyph = .image,
        glyphFill: DSIcon.Fill = .outline,
        source: DSImageSource? = nil,
        label: String,
        caption: String? = nil,
        layout: Layout = .stacked,
        isSelected: Bool = false,
        action: @escaping () -> Void
    ) {
        self.glyph = glyph
        self.glyphFill = glyphFill
        self.source = source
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
            case .inline: if let source { pictured(source) } else { inline }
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
            .overlay(alignment: .topLeading) { DSIcon(glyph, size: .large, fill: glyphFill) }
            .overlay(alignment: .topTrailing) { if isSelected { DSIcon(.check, size: .small) } }
            .padding(theme.space.md)
    }

    private var inline: some View {
        HStack(spacing: theme.space.md) {
            DSIcon(glyph, size: .large, fill: glyphFill)
            words.frame(maxWidth: .infinity, alignment: .leading)
            if isSelected { DSIcon(.check, size: .small) }
        }
        .padding(theme.space.md)
        .frame(minHeight: theme.size.touch, maxHeight: fillsCell ? .infinity : nil)
    }

    /// The words set the height and the picture stands behind their start, as tall as the tile.
    private func pictured(_ source: DSImageSource) -> some View {
        HStack(spacing: theme.space.sm) {
            words.frame(maxWidth: .infinity, alignment: .leading)
            if isSelected { DSIcon(.check, size: .small) }
        }
        .padding(.vertical, theme.space.xs)
        .padding(.leading, theme.size.touch + theme.space.sm)
        .padding(.trailing, theme.space.md)
        .frame(minHeight: theme.size.touch, maxHeight: fillsCell ? .infinity : nil)
        .background(alignment: .leading) {
            DSImageLoader(source: source) { phase in
                Color.clear.overlay {
                    switch phase {
                    case let .loaded(image): image.resizable().scaledToFill()
                    case .loading: DSPulse { DSIcon(.image, tone: .muted) }
                    case .failed: DSIcon(.warning, tone: .danger)
                    }
                }
            }
            .frame(width: theme.size.touch)
            .background(theme.colors.surfaceSunken)
            .clipped()
            .accessibilityHidden(true)
        }
        .clipShape(dsShape(box.radius))
    }

    private var words: some View {
        VStack(alignment: .leading, spacing: theme.space.xxs) {
            DSText(label, role: .label).lineLimit(source == nil || layout == .stacked || dynamicTypeSize.isAccessibilitySize ? nil : 2)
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
