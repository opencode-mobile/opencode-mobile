import DesignSystemKit
import SwiftUI

/// Bars for counts per time slot, on a baseline, with the maximum labelled top right.
/// A zero draws no bar. Slots in `unobservedSlots` are striped as time that was not measured.
struct OpenCodeBarChart: View {
    let values: [Double]
    let unobservedSlots: Set<Int>
    let tone: OpenCodeChartTone
    let valueLabel: (Double) -> String

    init(
        values: [Double],
        unobservedSlots: Set<Int> = [],
        tone: OpenCodeChartTone = .warning,
        valueLabel: @escaping (Double) -> String = OpenCodeBarChart.integerLabel
    ) {
        self.values = values
        self.unobservedSlots = unobservedSlots
        self.tone = tone
        self.valueLabel = valueLabel
    }

    static func integerLabel(_ value: Double) -> String {
        "\(Int(value.rounded()))"
    }

    private var maximum: Double {
        values.max() ?? 0
    }

    var body: some View {
        if values.isEmpty {
            Color.clear.accessibilityHidden(true)
        } else {
            DSCharts(
                .bar, tone: tone.libraryTone, points: values.enumerated().map { DSChartPoint("", value: $1, isUnknown: unobservedSlots.contains($0)) }, fillsHeight: true,
                highText: maximum > 0 ? valueLabel(maximum) : "", accessibilityLabel: ""
            )
            .openCodeLibraryFixedText()
        }
    }
}

#Preview("Bar chart") {
    OpenCodeBarChart(values: [0, 0, 1, 0, 0, 3, 0, 0, 0, 2, 0, 0, 0, 0, 1, 0])
        .frame(height: 60)
        .padding()
        .openCodeTheme()
}
