import DesignSystemKit
import SwiftUI

enum OpenCodeProportionTone: Equatable, Sendable {
    case warning
    case error
    case info

    fileprivate var library: DSMeter.Tone {
        switch self {
        case .warning: .warning
        case .error: .danger
        case .info: .info
        }
    }
}

/// Label, a track filled to `fraction`, and a count: one share of a total.
struct OpenCodeProportionRow: View {
    let label: OpenCodeText
    /// Shown verbatim: counts are data.
    let count: String
    /// 0…1; clamped.
    let fraction: Double
    let tone: OpenCodeProportionTone

    init(label: OpenCodeText, count: String, fraction: Double, tone: OpenCodeProportionTone = .warning) {
        self.label = label
        self.count = count
        self.fraction = fraction
        self.tone = tone
    }

    var body: some View {
        DSMeter(label.resolved, value: fraction, layout: .row, tone: tone.library, valueText: count)
            .openCodeLibraryFixedText()
    }
}

#Preview("Proportion row") {
    VStack(spacing: 10) {
        OpenCodeProportionRow(label: .verbatim("Network"), count: "6", fraction: 0.6, tone: .warning)
        OpenCodeProportionRow(label: .verbatim("Server error"), count: "3", fraction: 0.3, tone: .error)
        OpenCodeProportionRow(label: .verbatim("Other"), count: "1", fraction: 0.1, tone: .info)
    }
    .padding()
    .openCodeTheme()
}
