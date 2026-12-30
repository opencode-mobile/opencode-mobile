import SwiftUI

/// A card that is one of several choices. The caller keeps the choice and passes `isSelected`.
public struct DSSelectableCard: View {
    private enum Selected: String, CaseIterable { case outline, fill, check }

    private let title: String
    private let text: String?
    private let glyph: DSGlyph?
    private let isSelected: Bool
    private let action: () -> Void
    /// Counts what the person changed.
    @State private var changes = 0
    /// When it was last tapped. The caller keeps the choice, so what changes right after that is the person's.
    @State private var tapped: ContinuousClock.Instant?
    @Environment(\.dsTheme) private var theme

    public init(_ title: String, body: String? = nil, glyph: DSGlyph? = nil, isSelected: Bool, action: @escaping () -> Void) {
        self.title = title
        text = body
        self.glyph = glyph
        self.isSelected = isSelected
        self.action = action
    }

    public var body: some View {
        let style = theme.component("selectableCard")
        let look = style.option("selected", as: Selected.self)
        Button {
            tapped = .now
            action()
        } label: {
            DSRowParts(space: theme.space, lead: .firstLine) {
                if let glyph { icon(glyph).layoutValue(key: DSRowPart.self, value: .leading) }
                VStack(alignment: .leading, spacing: theme.space.xxs) {
                    DSText(title, role: .heading)
                    if let text {
                        DSText(text.dsBreakingAddresses, tone: look == .fill && isSelected ? .default : .muted).accessibilityLabel(text)
                    }
                }
                .multilineTextAlignment(.leading)
                .frame(maxWidth: .infinity, alignment: .leading)
                .layoutValue(key: DSRowPart.self, value: .text)
                DSLongestWord([(title, theme.type.heading)] + (text.map { [($0.dsBreakingAddresses, theme.type.body)] } ?? []))
                    .layoutValue(key: DSRowPart.self, value: .word)
                if look == .check { SelectionMark(isSelected: isSelected, line: style.stroke("selectedStroke")) }
            }
            .padding(style.space("pad"))
            .frame(minHeight: theme.size.touch)
        }
        .buttonStyle(.dsPressable(box(style, look)))
        .animation(theme.motion.animation(.quick), value: isSelected)
        .onChange(of: isSelected) {
            if let tapped, tapped.duration(to: .now) < .seconds(1) { changes += 1 }
            tapped = nil
        }
        .dsTicks("selectableCard", changes)
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(isSelected ? .isSelected : [])
    }

    /// Centred on the title's first line.
    private func icon(_ glyph: DSGlyph) -> some View {
        ZStack {
            Text(verbatim: "0").dsTextStyle(theme.type.heading).hidden()
            DSIcon(glyph)
        }
        .accessibilityHidden(true)
    }

    private func box(_ style: DSComponentStyle, _ look: Selected) -> DSBox {
        let stroke = style.stroke("stroke")
        var fill = theme.grounds.fill(.surface, stroke: stroke)
        if isSelected, look != .check {
            if look == .fill { fill = theme.fill(.tonal, tone: .accent, stroke: stroke) }
            let ring = style.stroke("selectedStroke")
            if ring > 0 {
                fill.border = theme.marks.accentText
                fill.borderWidth = ring
            }
        }
        return DSBox(fill, radius: style.radius("radius"), elevation: style.elevation("elevation"))
    }
}

/// The ring that fills and gets a check mark once its card is chosen.
private struct SelectionMark: View {
    let isSelected: Bool
    let line: CGFloat
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let side = theme.size.iconMd + theme.space.sm
        DSIcon(.check, size: .small)
            .opacity(isSelected ? 1 : 0)
            .dsIconFrame(side)
            .dsBox(DSBox(fill, radius: theme.shape.full))
            .accessibilityHidden(true)
    }

    private var fill: DSFillStyle {
        DSFillStyle(
            background: isSelected ? theme.colors.accent : nil,
            content: isSelected ? theme.colors.onAccent : theme.colors.text,
            border: line > 0 ? (isSelected ? theme.colors.accent : theme.colors.borderControl) : nil,
            borderWidth: line
        )
    }
}
