import SwiftUI

/// Pure geometry of the working indicator ("Binary"): two swells orbit a round field of dots.
/// Driven by a clock value, so a re-created view picks up where the last one was.
nonisolated enum OpenCodeBinaryGeometry {
    static let boxSize: CGFloat = 16
    static let periodSeconds = 3.2
    static let minRadius = 0.48
    static let maxRadius = 1.78
    /// The frame shown under Reduce Motion.
    static let stillSeconds = 0.71
    /// Dots fade out while the check fades in.
    static let doneSeconds = 0.38
    /// The plain crossfade under Reduce Motion.
    static let reducedDoneSeconds = 0.16
    static let checkStrokeWidth: CGFloat = 1.85
    static let checkLine = [CGPoint(x: 2.4, y: 8.3), CGPoint(x: 6.25, y: 11.8), CGPoint(x: 13.6, y: 3.8)]

    private static let pitch: CGFloat = 3
    private static let center: CGFloat = 8
    private static let orbit = 1.55
    private static let falloff = 0.65

    /// Grid cells, x and y in -2...2, inside the circle x² + y² ≤ 5: 21 dots.
    private static let cells: [(x: Int, y: Int)] = (-2 ... 2).flatMap { x in
        (-2 ... 2).compactMap { y in x * x + y * y <= 5 ? (x, y) : nil }
    }

    /// Dot centres in the 16-unit box.
    static let centers: [CGPoint] = cells.map {
        CGPoint(x: center + CGFloat($0.x) * pitch, y: center + CGFloat($0.y) * pitch)
    }

    /// Radius of the dot at `index` of `centers`, at clock time `seconds`.
    static func radius(index: Int, atSeconds seconds: Double) -> Double {
        let phase = seconds.truncatingRemainder(dividingBy: periodSeconds)
        let angle = 2 * Double.pi * phase / periodSeconds
        let (x, y) = (Double(cells[index].x), Double(cells[index].y))
        let along = abs(x * cos(angle) + y * sin(angle)) - orbit
        let across = y * cos(angle) - x * sin(angle)
        let distance = along * along + across * across
        return minRadius + (maxRadius - minRadius) * exp(-falloff * distance)
    }

    static func radii(atSeconds seconds: Double) -> [Double] {
        centers.indices.map { radius(index: $0, atSeconds: seconds) }
    }

    /// How far the dots have given way to the check, 0...1, smoothstepped.
    static func doneProgress(elapsedSeconds: Double, duration: Double = doneSeconds) -> Double {
        let time = min(max(elapsedSeconds / duration, 0), 1)
        return time * time * (3 - 2 * time)
    }
}

/// The working indicator: Binary while working; `done` fades the dots into a check in
/// `checkColor`. Clock-driven at about 30 fps, so a re-created view does not restart it.
/// A still frame under Reduce Motion, and Done is a short crossfade there.
struct OpenCodeBinaryIndicator: View {
    let color: Color
    var checkColor: Color?
    var done = false
    /// Drawn larger only to inspect it, as in the gallery.
    var size: CGFloat = OpenCodeBinaryGeometry.boxSize

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    /// When `done` turned true while this view was up; nil when it was done from the start.
    @State private var doneSince: Date?
    /// The check is fully in, so nothing moves any more.
    @State private var settled: Bool

    init(color: Color, checkColor: Color? = nil, done: Bool = false, size: CGFloat = OpenCodeBinaryGeometry.boxSize) {
        self.color = color
        self.checkColor = checkColor
        self.done = done
        self.size = size
        _settled = State(initialValue: done)
    }

    var body: some View {
        Group {
            if done, settled {
                frame(seconds: OpenCodeBinaryGeometry.stillSeconds, doneProgress: 1)
            } else if !done, reduceMotion {
                frame(seconds: OpenCodeBinaryGeometry.stillSeconds, doneProgress: 0)
            } else {
                TimelineView(.animation(minimumInterval: Self.frameInterval)) { context in
                    frame(
                        seconds: reduceMotion
                            ? OpenCodeBinaryGeometry.stillSeconds
                            : context.date.timeIntervalSinceReferenceDate,
                        doneProgress: progress(at: context.date)
                    )
                }
            }
        }
        .frame(width: size, height: size)
        .accessibilityHidden(true)
        .onChange(of: done) { _, isDone in
            doneSince = isDone ? Date() : nil
            settled = false
        }
        .task(id: doneSince) {
            guard doneSince != nil else { return }
            try? await Task.sleep(for: .seconds(doneDuration))
            guard !Task.isCancelled else { return }
            settled = true
        }
    }

    private var doneDuration: Double {
        reduceMotion ? OpenCodeBinaryGeometry.reducedDoneSeconds : OpenCodeBinaryGeometry.doneSeconds
    }

    private func progress(at date: Date) -> Double {
        guard done else { return 0 }
        guard let doneSince else { return 1 }
        return OpenCodeBinaryGeometry.doneProgress(
            elapsedSeconds: date.timeIntervalSince(doneSince),
            duration: doneDuration
        )
    }

    private func frame(seconds: Double, doneProgress: Double) -> some View {
        let dots = color
        let check = checkColor ?? color
        return Canvas { context, size in
            let unit = size.width / OpenCodeBinaryGeometry.boxSize
            if doneProgress < 1 {
                var path = Path()
                for (index, center) in OpenCodeBinaryGeometry.centers.enumerated() {
                    let radius = CGFloat(OpenCodeBinaryGeometry.radius(index: index, atSeconds: seconds)) * unit
                    path.addEllipse(in: CGRect(
                        x: center.x * unit - radius,
                        y: center.y * unit - radius,
                        width: radius * 2,
                        height: radius * 2
                    ))
                }
                context.fill(path, with: .color(dots.opacity(1 - doneProgress)))
            }
            if doneProgress > 0 {
                var path = Path()
                path.addLines(OpenCodeBinaryGeometry.checkLine.map { CGPoint(x: $0.x * unit, y: $0.y * unit) })
                context.stroke(
                    path,
                    with: .color(check.opacity(doneProgress)),
                    style: StrokeStyle(
                        lineWidth: OpenCodeBinaryGeometry.checkStrokeWidth * unit,
                        lineCap: .round,
                        lineJoin: .round
                    )
                )
            }
        }
    }

    /// About 30 fps: the dots swell slowly, so more frames only cost battery.
    private static let frameInterval: Double = 1.0 / 30
}

#if DEBUG
#Preview("Binary") {
    HStack(spacing: 16) {
        OpenCodeBinaryIndicator(color: OpenCodeColors.textBase)
        OpenCodeBinaryIndicator(color: OpenCodeColors.textBase, checkColor: OpenCodeColors.textStrong, done: true)
    }
    .padding()
    .openCodeTheme()
}
#endif
