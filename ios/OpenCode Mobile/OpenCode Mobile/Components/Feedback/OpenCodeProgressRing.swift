import SwiftUI

/// A small ring that fills from the top to `fraction` (0 to 1) over a faint track, for a download in a pill or
/// around a button. Without a fraction a quarter of the ring turns, still under Reduce Motion. Decorative: the
/// control it sits in names the progress.
struct OpenCodeProgressRing: View {
    let fraction: Double?
    let color: Color
    var lineWidth: CGFloat = 2

    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        ZStack {
            Circle().stroke(color.opacity(0.25), lineWidth: lineWidth)
            if let fraction {
                arc(to: Self.clamped(fraction))
                    .animation(reduceMotion ? nil : .easeOut(duration: 0.25), value: fraction)
            } else if reduceMotion {
                arc(to: Self.spinnerShare)
            } else {
                TimelineView(.animation) { context in
                    let turn = context.date.timeIntervalSinceReferenceDate.truncatingRemainder(dividingBy: Self.turnPeriod)
                        / Self.turnPeriod
                    arc(to: Self.spinnerShare).rotationEffect(.degrees(360 * turn))
                }
            }
        }
        .padding(lineWidth / 2 + 1)
        .accessibilityHidden(true)
    }

    static func clamped(_ fraction: Double) -> Double {
        fraction.isFinite ? min(1, max(0, fraction)) : 0
    }

    private func arc(to end: Double) -> some View {
        Circle()
            .trim(from: 0, to: end)
            .stroke(color, style: StrokeStyle(lineWidth: lineWidth, lineCap: .round))
            .rotationEffect(.degrees(-90))
    }

    private static let spinnerShare = 0.28
    private static let turnPeriod = 1.1
}

#if DEBUG
#Preview("Progress ring") {
    HStack(spacing: 24) {
        OpenCodeProgressRing(fraction: 0, color: .primary).frame(width: 20, height: 20)
        OpenCodeProgressRing(fraction: 0.26, color: .primary).frame(width: 20, height: 20)
        OpenCodeProgressRing(fraction: 1, color: .primary).frame(width: 20, height: 20)
        OpenCodeProgressRing(fraction: nil, color: .primary).frame(width: 20, height: 20)
    }
    .padding()
}
#endif
