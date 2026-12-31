import DesignSystemKit
import SwiftUI

/// A small line of recent values, filling the size it is given. Nil values break the line;
/// with `showsGaps` their columns are tinted in the error colour.
struct OpenCodeSparkline: View {
    let values: [Double?]
    let tone: OpenCodeChartTone
    let showsGaps: Bool

    init(values: [Double?], tone: OpenCodeChartTone = .interactive, showsGaps: Bool = true) {
        self.values = values
        self.tone = tone
        self.showsGaps = showsGaps
    }

    var body: some View {
        if showsGaps && !values.isEmpty || values.contains(where: { $0 != nil }) {
            DSCharts(
                .sparkline, tone: tone.libraryTone, points: values.map { DSChartPoint("", value: $0) }, fillsHeight: true, gaps: showsGaps ? .mark : .break,
                accessibilityLabel: ""
            )
        } else {
            Color.clear.accessibilityHidden(true)
        }
    }
}

#Preview("Sparkline") {
    VStack(spacing: 16) {
        OpenCodeSparkline(values: [24, 22, 28, 31, 26, nil, nil, 40, 33, 29, 27, 25], tone: .success)
            .frame(height: 40)
        OpenCodeSparkline(values: [60, 80, 120, 90, nil, 140, 110], tone: .warning)
            .frame(height: 40)
    }
    .padding()
    .openCodeTheme()
}
