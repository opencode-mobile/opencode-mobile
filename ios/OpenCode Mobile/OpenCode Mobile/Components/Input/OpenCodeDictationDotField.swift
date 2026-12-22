import SwiftUI

/// Pure geometry of the recording dot field: a travelling wave of halftone dots under a
/// vertical swell, whose amplitude follows the microphone level.
nonisolated enum DictationDotFieldGeometry {
    /// Grid pitch in points.
    static let unit: CGFloat = 5.25
    static let height: CGFloat = 100
    /// The frame shown under Reduce Motion.
    static let stillSeconds = 1.7
    /// After Done the field settles to its quiet pattern over this long.
    static let foldSeconds = 0.65
    /// No dot grows past this share of the pitch.
    static let maxRadiusFraction: CGFloat = 0.63

    struct Grid: Equatable {
        let columns: Int
        let rows: Int
        /// Leftover space, split on both sides so the grid sits centred.
        let inset: CGPoint
    }

    static func grid(width: CGFloat, height: CGFloat) -> Grid {
        let columns = max(0, Int((width / unit).rounded(.down)))
        let rows = max(0, Int((height / unit).rounded(.down)))
        return Grid(
            columns: columns,
            rows: rows,
            inset: CGPoint(x: (width - unit * CGFloat(columns)) / 2, y: (height - unit * CGFloat(rows)) / 2)
        )
    }

    static func center(column: Int, row: Int, in grid: Grid) -> CGPoint {
        CGPoint(
            x: (CGFloat(column) + 0.5) * unit + grid.inset.x,
            y: (CGFloat(row) + 0.5) * unit + grid.inset.y
        )
    }

    /// Dot radius in points at `seconds` for `amplitude` 0...1.
    static func radius(column: Int, row: Int, in grid: Grid, seconds t: Double, amplitude p: Double) -> CGFloat {
        guard grid.columns > 0, grid.rows > 0 else { return 0 }
        let u = Double(column) / Double(grid.columns)
        let theta = u * 10.6 - t * 2
        let z = (Double(row) + 0.5) / Double(grid.rows)
        let field = 0.5 + 0.3 * cos(theta + sin(z * 6.28 - t))
            + 0.29 * sin(z * 9 + 2.6 * t - u * 6)
            + 0.15 * sin(18 * u + 11 * z + t)
        let weight = (0.07 + min(1, max(0, field)) * (0.45 + 0.53 * p)) * (0.28 + 0.78 * sin(Double.pi * z))
        return min(maxRadiusFraction, CGFloat(weight * 0.68)) * unit
    }

    /// How much of the amplitude is left `seconds` after Done.
    static func foldRemaining(secondsSinceDone seconds: Double) -> Double {
        1 - min(1, max(0, seconds / foldSeconds))
    }

    /// Reduce Motion keeps a still frame but still answers the voice, in four coarse steps.
    static func steppedAmplitude(_ level: Double) -> Double {
        (min(1, max(0, level)) * 4).rounded() / 4
    }
}

/// Per-frame level smoothing. A reference type so advancing it while drawing a timeline frame
/// does not invalidate the view.
final class DictationLevelSmoother {
    private static let attack: Double = 0.05
    private static let release: Double = 0.22

    private(set) var value: Double = 0
    private var lastTime: TimeInterval?

    /// Fast attack, slower release, so speech swells and pauses settle.
    func advance(to target: Double, at time: TimeInterval) -> Double {
        let clamped = min(1, max(0, target.isFinite ? target : 0))
        let dt = lastTime.map { min(max(time - $0, 0), 0.1) } ?? 0
        lastTime = time
        guard dt > 0 else { return value }
        let tau = clamped > value ? Self.attack : Self.release
        value += (clamped - value) * (1 - exp(-dt / tau))
        return value
    }
}

/// The recording field. `doneAt` is when Done was tapped: the field folds to its quiet pattern.
struct OpenCodeDictationDotField: View {
    let level: Double
    let startedAt: Date
    var doneAt: Date?
    var color: Color = OpenCodeColors.textStrong

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var smoother = DictationLevelSmoother()

    var body: some View {
        Group {
            if reduceMotion {
                let amplitude = doneAt == nil ? DictationDotFieldGeometry.steppedAmplitude(level) : 0
                field(seconds: DictationDotFieldGeometry.stillSeconds, amplitude: amplitude)
            } else {
                TimelineView(.animation(minimumInterval: Self.frameInterval)) { context in
                    let now = context.date
                    let smoothed = smoother.advance(to: doneAt == nil ? level : 0, at: now.timeIntervalSinceReferenceDate)
                    let fold = doneAt.map {
                        DictationDotFieldGeometry.foldRemaining(secondsSinceDone: now.timeIntervalSince($0))
                    } ?? 1
                    field(seconds: now.timeIntervalSince(startedAt), amplitude: smoothed * fold)
                }
            }
        }
        .frame(height: DictationDotFieldGeometry.height)
        .frame(maxWidth: .infinity)
        .accessibilityHidden(true)
    }

    /// One path per frame.
    private func field(seconds: Double, amplitude: Double) -> some View {
        let ink = color
        return Canvas { context, size in
            let grid = DictationDotFieldGeometry.grid(width: size.width, height: size.height)
            var path = Path()
            for column in 0 ..< grid.columns {
                for row in 0 ..< grid.rows {
                    let radius = DictationDotFieldGeometry.radius(
                        column: column, row: row, in: grid, seconds: seconds, amplitude: amplitude
                    )
                    guard radius > 0.05 else { continue }
                    let center = DictationDotFieldGeometry.center(column: column, row: row, in: grid)
                    path.addEllipse(in: CGRect(x: center.x - radius, y: center.y - radius, width: radius * 2, height: radius * 2))
                }
            }
            context.fill(path, with: .color(ink))
        }
    }

    /// About 40 fps is smooth for a slow wave and cheap enough to keep up while speaking.
    private static let frameInterval: Double = 1.0 / 40
}

/// Pure geometry of the review mark: a small static halftone wave beside the recording count.
nonisolated enum DictationReviewMarkGeometry {
    static let size = CGSize(width: 32, height: 19)
    static let columns = [1, 3, 5, 7, 5, 3, 5, 5, 3, 3, 1]
    static let columnRadii: [CGFloat] = [0.76, 1.08, 1.26, 1.38, 1.31, 1.05, 1.16, 1.31, 1.15, 0.88, 0.65]

    struct Dot: Equatable {
        let center: CGPoint
        let radius: CGFloat
    }

    static let dots: [Dot] = columns.enumerated().flatMap { column, count in
        let half = (count - 1) / 2
        return (-half ... half).map { offset in
            Dot(
                center: CGPoint(x: 1.5 + 2.9 * CGFloat(column), y: 9.5 + 2.76 * CGFloat(offset)),
                radius: columnRadii[column] - 0.18 * CGFloat(abs(offset))
            )
        }
    }
}

/// The recording field collapsed to a static mark for Review.
struct OpenCodeDictationReviewMark: View {
    var color: Color = OpenCodeColors.textStrong

    var body: some View {
        Canvas { context, _ in
            var path = Path()
            for dot in DictationReviewMarkGeometry.dots {
                path.addEllipse(in: CGRect(
                    x: dot.center.x - dot.radius,
                    y: dot.center.y - dot.radius,
                    width: dot.radius * 2,
                    height: dot.radius * 2
                ))
            }
            context.fill(path, with: .color(color))
        }
        .frame(width: DictationReviewMarkGeometry.size.width, height: DictationReviewMarkGeometry.size.height)
        .accessibilityHidden(true)
    }
}
