import DesignSystemKit
import SwiftUI

/// What the ring is about; the control it sits in has the same tone.
enum OpenCodeProgressRingTone {
    case base
    case strong
    case warning
    case error

    fileprivate var library: DSProgressRing.Tone {
        switch self {
        case .base: .muted
        case .strong: .text
        case .warning: .warning
        case .error: .danger
        }
    }
}

/// A small ring that fills from the top to `fraction` (0 to 1) over a faint track, for a download in a pill or
/// around a button. Without a fraction a quarter of the ring turns, still under Reduce Motion. Decorative: the
/// control it sits in names the progress.
struct OpenCodeProgressRing: View {
    let fraction: Double?
    var tone = OpenCodeProgressRingTone.strong
    @Environment(\.layoutDirection) private var layoutDirection

    var body: some View {
        // In right to left the app has always filled it from the bottom.
        DSProgressRing(
            value: Self.clamped(fraction ?? 0), kind: fraction == nil ? .indeterminate : .determinate, diameter: .infinity, tone: tone.library,
            start: layoutDirection == .rightToLeft ? .bottom : .top, isDecorative: true
        )
    }

    static func clamped(_ fraction: Double) -> Double {
        fraction.isFinite ? min(1, max(0, fraction)) : 0
    }
}

#if DEBUG
#Preview("Progress ring") {
    HStack(spacing: 24) {
        OpenCodeProgressRing(fraction: 0).frame(width: 20, height: 20)
        OpenCodeProgressRing(fraction: 0.26).frame(width: 20, height: 20)
        OpenCodeProgressRing(fraction: 1).frame(width: 20, height: 20)
        OpenCodeProgressRing(fraction: nil).frame(width: 20, height: 20)
    }
    .padding()
}
#endif
