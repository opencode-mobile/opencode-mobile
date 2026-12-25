import SwiftUI

/// `ledger.slider`: a ruler with ticks under a rule, and a needle at the value.
struct LedgerSlider: View {
    let configuration: DSSliderConfiguration
    @Environment(\.dsTheme) private var theme

    private static let continuousTicks = 11
    private static let tick: CGFloat = 6
    private static let majorTick: CGFloat = 10
    private static let needle = CGSize(width: 2, height: 22)
    private static let draggedNeedle: CGFloat = 4

    var body: some View {
        let ink = configuration.fill.background ?? theme.colors.primary
        let ticks = configuration.steps ?? Self.continuousTicks
        let inset = theme.stroke.thick / 2
        let needle = configuration.isDragging ? Self.draggedNeedle : Self.needle.width
        GeometryReader { area in
            let length = area.size.width - 2 * inset
            let value = inset + configuration.fraction * length
            ZStack(alignment: .leading) {
                Rectangle().fill(theme.colors.borderStrong).frame(height: theme.stroke.hairline)
                ForEach(0 ..< ticks, id: \.self) { index in
                    let height = isMajor(index, of: ticks) ? Self.majorTick : Self.tick
                    Rectangle().fill(theme.colors.borderStrong)
                        .frame(height: height)
                        .padding(.top, height) // hangs from the rule
                        .dsCentered(at: inset + CGFloat(index) / CGFloat(ticks - 1) * length, width: theme.stroke.hairline)
                }
                Rectangle().fill(ink).frame(width: value, height: theme.stroke.thick)
                Rectangle().fill(ink)
                    .frame(width: needle, height: Self.needle.height)
                    .dsFocusRing(radius: 0, isFocused: configuration.isFocused)
                    .dsCentered(at: value, width: needle)
            }
            .frame(width: area.size.width, height: area.size.height, alignment: .leading)
        }
    }

    /// The ends and, when there is one, the middle.
    private func isMajor(_ index: Int, of count: Int) -> Bool {
        index == 0 || index == count - 1 || index * 2 == count - 1
    }
}
