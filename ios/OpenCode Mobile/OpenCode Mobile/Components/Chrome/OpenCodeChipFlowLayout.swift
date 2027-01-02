import DesignSystemKit
import SwiftUI

/// Leading-aligned wrapping row: subviews flow left to right at their ideal
/// size and wrap to a new line when the proposed width runs out. Used for chip
/// rows (Tool Chips under a step paragraph).
struct OpenCodeChipFlowLayout<Items: View>: View {
    var spacing: CGFloat = 4
    var lineSpacing: CGFloat = 4
    @ViewBuilder let items: () -> Items

    var body: some View {
        DSFlowLayout(gap: .units(spacing), lineGap: .units(lineSpacing), items: items)
            // As wide as its place, however short the last line is.
            .frame(maxWidth: .infinity, alignment: .leading)
    }
}
