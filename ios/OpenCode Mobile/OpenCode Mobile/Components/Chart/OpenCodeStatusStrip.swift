import DesignSystemKit
import SwiftUI

enum OpenCodeStatusStripSegment: Equatable, Sendable {
    case success
    case warning
    case error
    /// Not measured.
    case unobserved

    fileprivate var point: DSChartPoint {
        switch self {
        case .success: DSChartPoint("", value: 1, tone: .success)
        case .warning: DSChartPoint("", value: 1, tone: .warning)
        case .error: DSChartPoint("", value: 1, tone: .danger)
        case .unobserved: DSChartPoint("", value: nil, isUnknown: true)
        }
    }
}

/// A row of equal-width rounded bars, one per time slot, coloured by how that slot went.
struct OpenCodeStatusStrip: View {
    static let height: CGFloat = 14

    let segments: [OpenCodeStatusStripSegment]

    init(segments: [OpenCodeStatusStripSegment]) {
        self.segments = segments
    }

    var body: some View {
        if segments.isEmpty {
            Color.clear.frame(height: Self.height).accessibilityHidden(true)
        } else {
            DSCharts(.strip, points: segments.map(\.point), height: Self.height, accessibilityLabel: "")
        }
    }
}

#Preview("Status strip") {
    OpenCodeStatusStrip(segments: (0 ..< 96).map { index in
        switch index % 23 {
        case 0: .error
        case 1, 2: .warning
        case 10 ..< 14: .unobserved
        default: .success
        }
    })
    .padding()
    .openCodeTheme()
}
