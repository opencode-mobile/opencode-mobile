import SwiftUI

/// What the charts draw with marks as thin as a pixel: one drawing for all of them, which the system mirrors in right-to-left.
private struct DSChartCanvas: View {
    let draw: (inout GraphicsContext, CGSize) -> Void

    var body: some View { Canvas { context, size in draw(&context, size) }.flipsForRightToLeftLayoutDirection(true) }
}

/// The ground of a time that was not measured.
enum DSChartStripes {
    /// Along the foot, from one line to the next.
    private static let step: CGFloat = 5

    static func draw(in rect: CGRect, ink: Color, _ context: inout GraphicsContext) {
        context.fill(Path(rect), with: .color(ink.opacity(0.05)))
        let lines = Path { path in
            for x in stride(from: rect.minX - rect.height, to: rect.maxX, by: step) {
                path.move(to: CGPoint(x: x, y: rect.maxY))
                path.addLine(to: CGPoint(x: x + rect.height, y: rect.minY))
            }
        }
        var clipped = context
        clipped.clip(to: Path(rect))
        clipped.stroke(lines, with: .color(ink.opacity(0.10)), lineWidth: 1)
    }
}

/// What the height of a sparkline stands for.
enum DSChartRange: String, CaseIterable {
    case full, padded, lifted

    /// The values at the foot and at the top.
    func ends(_ values: [Double]) -> (low: Double, high: Double) {
        let low = values.min() ?? 0, high = values.max() ?? 0, spread = high - low
        switch self {
        case .full: return (low, high)
        case .padded: return (max(0, low - max(spread * 0.15, 1)), high + max(spread * 0.15, 1))
        case .lifted: return spread > 0 ? (max(0, low - spread * 0.25), high + spread * 0.15) : (0, max(high * 1.25, 1))
        }
    }
}

// MARK: Sparkline

/// A line with gaps, a range of its own or a wash that fades: what one shape cannot draw.
struct DSChartRuns: View {
    /// Nil is a gap that keeps its place.
    let values: [Double?]
    let chosen: Int?
    let marksGaps: Bool
    let color: Color
    @Environment(\.dsTheme) private var theme

    private enum Line: String, CaseIterable { case straight, smooth }
    private enum Area: String, CaseIterable { case none, fill, fade }
    private enum GapWidth: String, CaseIterable { case step, slot }

    var body: some View {
        let style = theme.component("charts"), range = style.option("range", as: DSChartRange.self), area = style.option("area", as: Area.self)
        let isSmooth = style.option("line", as: Line.self) == .smooth, isSlot = style.option("gapWidth", as: GapWidth.self) == .slot
        let line = style.between("stroke") ?? style.stroke("stroke"), dot = style.between("dot") ?? theme.space.sm, fade = Double(style.between("fade") ?? 0.14)
        // `full` keeps clear of the edge on all sides, the others only above and below.
        let inset = CGSize(width: range == .full ? theme.space.xs : 0, height: range == .full ? theme.space.xs : style.between("inset") ?? theme.space.xs)
        let gapColor = theme.colors.danger.opacity(0.14)
        DSChartCanvas { context, size in
            guard !values.isEmpty, size.width > 0, size.height > 0 else { return }
            let width = max(1, size.width - inset.width * 2), height = max(1, size.height - inset.height * 2)
            let step = values.count > 1 ? width / CGFloat(values.count - 1) : width
            func x(_ index: Int) -> CGFloat { inset.width + (values.count > 1 ? CGFloat(index) * step : width / 2) }
            if marksGaps {
                let wide = isSlot ? width / CGFloat(values.count) : step
                for index in values.indices where values[index] == nil {
                    let gap = CGRect(x: x(index) - wide / 2, y: 0, width: wide, height: size.height).intersection(CGRect(origin: .zero, size: size))
                    context.fill(Path(gap), with: .color(gapColor))
                }
            }
            let ends = range.ends(values.compactMap(\.self))
            func place(_ index: Int, _ value: Double) -> CGPoint {
                let share = ends.high > ends.low ? (value - ends.low) / (ends.high - ends.low) : 0.5
                return CGPoint(x: x(index), y: inset.height + height * (1 - CGFloat(share)))
            }
            for run in Self.runs(values) {
                let dots = run.map { place($0, values[$0] ?? 0) }
                guard dots.count > 1, let first = dots.first, let last = dots.last else {
                    context.fill(Self.dot(at: dots[0], wide: line * 2), with: .color(color))
                    continue
                }
                let path = DSChartLine.path(dots, isSmooth: isSmooth), foot = area == .fade ? size.height : inset.height + height
                if area != .none {
                    var under = path
                    under.addLine(to: CGPoint(x: last.x, y: foot))
                    under.addLine(to: CGPoint(x: first.x, y: foot))
                    under.closeSubpath()
                    let wash = Gradient(colors: [color.opacity(fade), color.opacity(0)])
                    context.fill(under, with: area == .fade ? .linearGradient(wash, startPoint: .zero, endPoint: CGPoint(x: 0, y: size.height)) : .color(color.opacity(0.14)))
                }
                context.stroke(path, with: .color(color), style: StrokeStyle(lineWidth: line, lineCap: .round, lineJoin: .round))
            }
            let end = chosen.flatMap { values.indices.contains($0) ? $0 : nil } ?? values.count - 1
            if let value = values[end] { context.fill(Self.dot(at: place(end, value), wide: dot), with: .color(color)) }
        }
    }

    private static func dot(at place: CGPoint, wide: CGFloat) -> Path {
        Path(ellipseIn: CGRect(x: place.x - wide / 2, y: place.y - wide / 2, width: wide, height: wide))
    }

    /// The places of the values that follow each other without a gap.
    static func runs(_ values: [Double?]) -> [[Int]] {
        values.indices.reduce(into: []) { runs, index in
            guard values[index] != nil else { return }
            if index > 0, values[index - 1] != nil { runs[runs.count - 1].append(index) } else { runs.append([index]) }
        }
    }
}

// MARK: Bars and strips

/// Bars of a share of the width, with no room of their own between them.
struct DSChartShares: View {
    struct Bar {
        let value: Double?
        let isUnknown: Bool
        /// Under a colour that lets it through.
        let ground: Color?
        let color: Color
    }

    let bars: [Bar]
    /// Kept free over the bars.
    let top: CGFloat
    /// Nil where a bar of zero draws nothing.
    let zero: Color?
    let baseline: DSChartBaseline
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let style = theme.component("charts"), corner = style.between("barCorner") ?? style.radius("radius")
        let ink = theme.colors.text, lineColor = theme.colors.border, line = theme.stroke.hairline, thick = theme.stroke.thick
        DSChartCanvas { context, size in
            guard !bars.isEmpty, size.width > 0, size.height > 0 else { return }
            let slot = size.width / CGFloat(bars.count), wide = max(0.5, slot * 0.7), foot = baseline == .on ? size.height - line : size.height
            let room = max(1, foot - top), most = bars.compactMap(\.value).max() ?? 0, least: CGFloat = baseline == .on ? 1.5 : baseline == .under ? 0 : thick
            func under() {
                let path = Path { $0.move(to: CGPoint(x: 0, y: size.height - line / 2)); $0.addLine(to: CGPoint(x: size.width, y: size.height - line / 2)) }
                context.stroke(path, with: .color(lineColor), lineWidth: line)
            }
            for index in bars.indices where bars[index].isUnknown {
                DSChartStripes.draw(in: CGRect(x: CGFloat(index) * slot, y: 0, width: slot, height: size.height), ink: ink, &context)
            }
            if baseline == .under { under() }
            for (index, bar) in bars.enumerated() {
                guard let value = bar.value else { continue }
                let x = CGFloat(index) * slot + (slot - wide) / 2
                if value > 0 {
                    let tall = max(least, room * CGFloat(value / most)), rect = CGRect(x: x, y: foot - tall, width: wide, height: tall)
                    let path = Path(roundedRect: rect, cornerRadius: min(corner, wide / 2))
                    if let ground = bar.ground { context.fill(path, with: .color(ground)) }
                    context.fill(path, with: .color(bar.color))
                } else if let zero {
                    context.fill(Path(CGRect(x: x, y: foot - thick, width: wide, height: thick)), with: .color(zero))
                }
            }
            if baseline == .on { under() }
        }
    }
}

enum DSChartBaseline: String, CaseIterable { case none, on, under }

/// One part for each point, all as large as each other.
struct DSChartStrip: View {
    enum Part {
        case known(Color), unknown, gap
    }

    let parts: [Part]
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let corner = theme.component("charts").between("stripCorner") ?? theme.space.xxs, ink = theme.colors.text
        DSChartCanvas { context, size in
            guard !parts.isEmpty, size.width > 0 else { return }
            let gap: CGFloat = parts.count > 70 ? 0.5 : 1
            let wide = max(0.5, (size.width - gap * CGFloat(parts.count - 1)) / CGFloat(parts.count)), radius = min(corner, wide / 2)
            for (index, part) in parts.enumerated() {
                let rect = CGRect(x: CGFloat(index) * (wide + gap), y: 0, width: wide, height: size.height), path = Path(roundedRect: rect, cornerRadius: radius)
                switch part {
                case let .known(color): context.fill(path, with: .color(color))
                case .unknown:
                    var clipped = context
                    clipped.clip(to: path)
                    DSChartStripes.draw(in: rect, ink: ink, &clipped)
                case .gap: break
                }
            }
        }
    }
}

/// The stripes of a bar that was not measured, as wide as its column.
struct DSChartUnknown: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let ink = theme.colors.text
        DSChartCanvas { context, size in DSChartStripes.draw(in: CGRect(origin: .zero, size: size), ink: ink, &context) }
    }
}
