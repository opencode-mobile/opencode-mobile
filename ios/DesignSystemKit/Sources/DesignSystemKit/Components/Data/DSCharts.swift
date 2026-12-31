import SwiftUI

/// One value of a chart with its label. Without a value it is a gap.
public struct DSChartPoint: Equatable, Sendable {
    let label: String
    let low, high: Double?
    let text: String
    let tone: DSCharts.Tone?
    let isUnknown: Bool

    /// - Parameters:
    ///   - text: The value in words, such as "5.1 km". It is read, and shown where the chart shows a value.
    ///   - tone: The colour of a bar or of a part of a strip, in place of the chart's.
    ///   - isUnknown: That it was not measured, which is no gap and no zero. A bar and a part of a strip have a ground for it.
    public init(_ label: String, value: Double?, text: String = "", tone: DSCharts.Tone? = nil, isUnknown: Bool = false) {
        self.label = label
        self.tone = tone
        self.isUnknown = isUnknown
        low = value.map { _ in 0 }
        high = value
        self.text = text
    }

    /// From the lowest to the highest value of a point in a `band`.
    public init(_ label: String, low: Double?, high: Double?, text: String = "") {
        self.label = label
        self.low = high == nil ? nil : low
        self.high = low == nil ? nil : high
        self.text = text
        tone = nil
        isUnknown = false
    }

    var isKnown: Bool { high != nil }
    var spoken: String { [label, text.isEmpty ? high?.formatted() ?? "" : text].filter { !$0.isEmpty }.joined(separator: ", ") }
}

/// A small chart: a line, bars, a band, the parts of a whole or how each of many went. It has no axis, no grid and no second series, and takes no
/// taps. It is as wide as it is let.
public struct DSCharts: View {
    public enum Kind: String, CaseIterable, Sendable { case sparkline, bar, band, proportion, strip }
    public enum Tone: String, CaseIterable, Sendable { case auto, accent, success, warning, danger }
    /// What a `sparkline` does at a point without a value: leaves it out, ends its line there, or marks the place too.
    public enum Gaps: String, CaseIterable, Sendable { case skip, `break`, mark }

    private let kind: Kind
    private let tone: Tone
    private let points: [DSChartPoint]
    private let chosen: Int?
    private let height: CGFloat
    private let fillsHeight: Bool
    private let gaps: Gaps
    private let showsValue: Bool
    private let ends: (high: String, low: String)
    private let label: String
    private let summary: String
    private let emptyText: String
    @Environment(\.dsTheme) private var theme

    /// - Parameters:
    ///   - tone: A status colour in place of the style's. The words have to say the same.
    ///   - points: In time order, or the parts of a `proportion`. After five parts the colours begin again, so join the
    ///     smallest ones.
    ///   - chosen: The place of the point that stands out. A `sparkline` without one marks its last.
    ///   - height: Of the drawing alone, in units. It does not grow with the text. A `proportion` has its own.
    ///   - fillsHeight: Takes the height of its place instead.
    ///   - showsValue: Whether a `bar` has the words of the chosen point above it.
    ///   - highText: The highest value in words, beside the upper edge of a `band` or over the end of the bars. `lowText` is the lowest of a `band`.
    ///   - accessibilityLabel: With an empty one the chart is hidden from VoiceOver, for a place whose own words say what it shows.
    ///   - summary: What the chart shows in one sentence, read after its label.
    ///   - emptyText: Shown and read when no point has a value.
    public init(
        _ kind: Kind = .sparkline, tone: Tone = .auto, points: [DSChartPoint], chosen: Int? = nil, height: CGFloat? = nil, fillsHeight: Bool = false,
        gaps: Gaps = .skip, showsValue: Bool = false,
        highText: String = "", lowText: String = "", accessibilityLabel: String, summary: String = "", emptyText: String = ""
    ) {
        self.kind = kind
        self.points = points
        self.chosen = chosen
        self.tone = tone
        self.fillsHeight = fillsHeight
        self.gaps = gaps
        self.height = height ?? (kind == .sparkline ? 40 : kind == .strip ? 14 : 120)
        self.showsValue = showsValue
        ends = (highText, lowText)
        label = accessibilityLabel
        self.summary = summary
        self.emptyText = emptyText
    }

    /// What a bar or a strip draws, or the values of any other.
    private var drawn: [DSChartPoint] { points.filter { $0.isKnown || $0.isUnknown && [.bar, .strip].contains(kind) } }

    public var body: some View {
        let style = theme.component("charts")
        // Marked gaps are something to see, also with no value between them.
        if drawn.isEmpty, !(gaps == .mark && kind == .sparkline && !points.isEmpty) {
            spoken(empty(style))
        } else {
            spoken(drawing(style))
        }
    }

    @ViewBuilder private func drawing(_ style: DSComponentStyle) -> some View {
        switch kind {
        case .sparkline:
            if gaps != .skip || style.option("range") != "full" || style.option("area") == "fade" {
                DSChartRuns(values: (gaps == .skip ? drawn : points).map(\.high), chosen: chosen, marksGaps: gaps == .mark, color: DSChartColors(theme, tone).line)
                    .frame(height: fillsHeight ? nil : height)
            } else {
                DSSparkline(values: drawn.compactMap(\.high), chosen: chosen, height: fillsHeight ? nil : height, color: DSChartColors(theme, tone).line)
            }
        case .bar, .band:
            if fillsHeight {
                GeometryReader { area in columns(style, room: area.size.height) }
            } else {
                columns(style, room: nil)
            }
        case .proportion: DSProportion(parts: drawn)
        case .strip:
            DSChartStrip(parts: points.map { point in
                point.isUnknown ? .unknown : point.isKnown ? .known(DSChartColors(theme, point.tone ?? tone).fill) : .gap
            })
            .frame(height: fillsHeight ? nil : height)
        }
    }

    @ViewBuilder private func spoken(_ drawing: some View) -> some View {
        let known = drawn.filter { $0.isKnown || !$0.text.isEmpty }
        let picture = drawing.frame(maxWidth: .infinity, alignment: .leading).accessibilityHidden(true)
        if label.isEmpty {
            picture
        } else {
            picture
                // One element for each value, from the first to the last. `accessibilityChildren` would give them the place that they
                // had without the drawing: beside it, or nowhere.
                .overlay {
                    HStack(spacing: 0) {
                        ForEach(known.indices, id: \.self) { Color.clear.accessibilityElement().accessibilityLabel(known[$0].spoken) }
                    }
                    .allowsHitTesting(false)
                }
                // A group with nothing in it would not be read.
                .accessibilityElement(children: known.isEmpty ? .ignore : .contain)
                .accessibilityLabel([label, drawn.isEmpty ? emptyText : summary].filter { !$0.isEmpty }.joined(separator: ", "))
        }
    }

    private func empty(_ style: DSComponentStyle) -> some View {
        DSWords(emptyText, style.text("labelText"))
            .foregroundStyle(theme.colors.textMuted)
            .multilineTextAlignment(.center)
            .padding(.vertical, theme.space.sm)
            .frame(maxWidth: .infinity, minHeight: kind == .proportion || fillsHeight ? nil : height, maxHeight: fillsHeight ? .infinity : nil)
            .overlay(alignment: .bottom) { Rectangle().fill(theme.colors.border).frame(height: theme.stroke.hairline) }
    }

    private enum HighColor: String, CaseIterable { case textMuted, textSubtle, textFaint }

    /// `room` is the height of the place it fills, its labels included.
    private func columns(_ style: DSComponentStyle, room: CGFloat?) -> some View {
        let text = style.text("labelText"), hasHigh = kind == .bar && !ends.high.isEmpty
        return HStack(alignment: .top, spacing: theme.space.sm) {
            DSChartColumns(kind: kind, tone: tone, points: points, chosen: chosen, height: height, room: room, showsValue: showsValue, hasHigh: hasHigh)
                .overlay(alignment: .topTrailing) {
                    if hasHigh {
                        // At the size a style names the words are a mark on a drawing, and as tall as the font makes them.
                        DSChartHigh(text: ends.high, style: text, size: style.between("highSize"))
                            .foregroundStyle(theme.colors[style.option("highColor", as: HighColor.self) == .textMuted ? .textMuted : DSColorRole(rawValue: style.option("highColor")) ?? .textMuted])
                            .padding(.trailing, theme.space.xxs)
                    }
                }
            if kind == .band, !(ends.high + ends.low).isEmpty {
                VStack(alignment: .leading, spacing: 0) {
                    Text(ends.high)
                    Spacer(minLength: 0)
                    Text(ends.low)
                }
                .dsTextStyle(text)
                .monospacedDigit()
                .fixedSize(horizontal: true, vertical: false)
                .foregroundStyle(theme.colors.textMuted)
                .frame(height: height)
            }
        }
    }
}

private struct DSChartHigh: View {
    let text: String
    let style: DSTextStyle
    let size: CGFloat?
    @DSScaledMetric private var scaled: CGFloat

    init(text: String, style: DSTextStyle, size: CGFloat?) {
        (self.text, self.style, self.size) = (text, style, size)
        _scaled = DSScaledMetric(wrappedValue: size ?? 0, relativeTo: style.reference)
    }

    var body: some View {
        if size == nil {
            Text(text).dsTextStyle(style).monospacedDigit().lineLimit(1)
        } else {
            Text(text).font(style.font(size: scaled).monospacedDigit()).lineLimit(1)
        }
    }
}

/// The colours of a chart.
private struct DSChartColors {
    enum Main: String, CaseIterable { case accent, primary, text }
    enum Rest: String, CaseIterable { case soft, primary, border }
    enum Parts: String, CaseIterable { case mixed, tints }

    /// Of an area, and of a line on the page.
    let fill, line: Color
    private let rest: Rest
    private let theme: DSTheme
    private static let strengths = [1, 0.76, 0.56, 0.4, 0.27]

    init(_ theme: DSTheme, _ tone: DSCharts.Tone = .auto) {
        let style = theme.component("charts")
        self.theme = theme
        rest = style.option("restColor", as: Rest.self)
        switch tone {
        case .auto:
            switch style.option("color", as: Main.self) {
            case .accent: (fill, line) = (theme.colors.accent, theme.marks.accentText)
            case .primary: (fill, line) = (theme.colors.primary, theme.colors.primary)
            case .text: (fill, line) = (theme.colors.text, theme.colors.text)
            }
        case .accent: (fill, line) = (theme.colors.accent, theme.marks.accentText)
        case .success: (fill, line) = (theme.colors.success, theme.colors.success)
        case .warning: (fill, line) = (theme.colors.warning, theme.colors.warning)
        case .danger: (fill, line) = (theme.colors.danger, theme.colors.danger)
        }
    }

    /// `restFill` as one colour, over the other.
    var restParts: (ground: Color?, color: Color) {
        switch rest {
        case .soft: (theme.colors.surface, fill.opacity(Self.strengths[4]))
        case .primary: (nil, theme.colors.primary)
        case .border: (nil, theme.colors.borderStrong)
        }
    }

    /// The main colour lies over `surface`, so it is the same on any ground.
    private func tint(_ strength: Double) -> some View {
        ZStack {
            theme.colors.surface
            fill.opacity(strength)
        }
    }

    @ViewBuilder var restFill: some View {
        switch rest {
        case .soft: tint(Self.strengths[4])
        case .primary: theme.colors.primary
        case .border: theme.colors.borderStrong
        }
    }

    @ViewBuilder func part(_ index: Int) -> some View {
        let place = index % Self.strengths.count
        switch theme.component("charts").option("parts", as: Parts.self) {
        case .mixed: [theme.colors.accent, theme.colors.warning, theme.colors.info, theme.colors.success, theme.marks.textSubtle][place]
        case .tints: tint(Self.strengths[place])
        }
    }
}

// MARK: Sparkline

private struct DSSparkline: View {
    let values: [Double]
    let chosen: Int?
    /// Nil fills its place.
    let height: CGFloat?
    let color: Color
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let style = theme.component("charts"), line = DSChartLine(values: values, isSmooth: style.option("line", as: Line.self) == .smooth)
        ZStack {
            if style.option("area", as: Area.self) == .fill { DSChartArea(line: line).fill(color.opacity(0.14)) }
            line.stroke(color, style: StrokeStyle(lineWidth: style.between("stroke") ?? style.stroke("stroke"), lineCap: .round, lineJoin: .round))
            DSChartDot(line: line, index: chosen.flatMap { values.indices.contains($0) ? $0 : nil } ?? values.count - 1, size: style.between("dot") ?? theme.space.sm).fill(color)
        }
        // Clear of the edge by the size of the dot.
        .padding(theme.space.xs)
        .frame(height: height)
    }

    private enum Line: String, CaseIterable { case straight, smooth }
    private enum Area: String, CaseIterable { case none, fill, fade }
}

/// From the lowest value at the bottom to the highest at the top. The system mirrors it in right-to-left.
struct DSChartLine: Shape {
    let values: [Double]
    let isSmooth: Bool

    func dots(in rect: CGRect) -> [CGPoint] {
        let least = values.min() ?? 0, most = values.max() ?? 0
        return values.enumerated().map { index, value in
            CGPoint(
                x: rect.minX + rect.width * (values.count > 1 ? CGFloat(index) / CGFloat(values.count - 1) : 0.5),
                y: rect.maxY - rect.height * (most > least ? (value - least) / (most - least) : 0.5)
            )
        }
    }

    func path(in rect: CGRect) -> Path { Self.path(dots(in: rect), isSmooth: isSmooth) }

    static func path(_ dots: [CGPoint], isSmooth: Bool) -> Path {
        Path { path in
            guard let first = dots.first else { return }
            path.move(to: first)
            guard isSmooth else { return path.addLines(dots) }
            let slopes = slopes(dots)
            for (index, dot) in dots.enumerated().dropFirst() {
                let last = dots[index - 1], third = (dot.x - last.x) / 3
                path.addCurve(
                    to: dot, control1: CGPoint(x: last.x + third, y: last.y + slopes[index - 1] * third),
                    control2: CGPoint(x: dot.x - third, y: dot.y - slopes[index] * third)
                )
            }
        }
    }

    /// Flat at every peak and at both ends, so the line never goes past a point.
    static func slopes(_ dots: [CGPoint]) -> [CGFloat] {
        dots.indices.map { index in
            guard index > 0, index < dots.count - 1 else { return 0 }
            func slope(_ from: CGPoint, _ to: CGPoint) -> CGFloat { (to.y - from.y) / (to.x - from.x) }
            let before = slope(dots[index - 1], dots[index]), after = slope(dots[index], dots[index + 1])
            return before * after <= 0 ? 0 : 2 * before * after / (before + after)
        }
    }
}

private struct DSChartArea: Shape {
    let line: DSChartLine

    func path(in rect: CGRect) -> Path {
        var path = line.path(in: rect)
        let dots = line.dots(in: rect)
        if let first = dots.first, let last = dots.last {
            path.addLine(to: CGPoint(x: last.x, y: rect.maxY))
            path.addLine(to: CGPoint(x: first.x, y: rect.maxY))
            path.closeSubpath()
        }
        return path
    }
}

private struct DSChartDot: Shape {
    let line: DSChartLine
    let index: Int
    let size: CGFloat

    func path(in rect: CGRect) -> Path {
        let place = line.dots(in: rect)[index]
        return Path(ellipseIn: CGRect(x: place.x - size / 2, y: place.y - size / 2, width: size, height: size))
    }
}

// MARK: Bars and bands

private struct DSChartColumns: View {
    let kind: DSCharts.Kind
    let tone: DSCharts.Tone
    let points: [DSChartPoint]
    let chosen: Int?
    let height: CGFloat
    let room: CGFloat?
    let showsValue: Bool
    let hasHigh: Bool
    @Environment(\.dsTheme) private var theme

    /// Kept free over the bars for the words of the highest value.
    private static let highRoom: CGFloat = 14
    private enum BarWidth: String, CaseIterable { case fill, share }
    private enum Zero: String, CaseIterable { case line, none }
    private enum Ends: String, CaseIterable { case top, both }

    var body: some View {
        let style = theme.component("charts"), colors = DSChartColors(theme, tone), isBand = kind == .band
        let isShare = !isBand && style.option("barWidth", as: BarWidth.self) == .share, drawsZero = style.option("zero", as: Zero.self) == .line
        let baseline = isBand ? .none : style.option("baseline", as: DSChartBaseline.self), hasLabels = points.contains { !$0.label.isEmpty }
        let shares = DSChartShares(bars: isShare ? points.indices.map { bar($0, colors) } : [], top: hasHigh ? Self.highRoom : 0, zero: drawsZero ? theme.colors.borderStrong : nil, baseline: baseline)
        if isShare, !hasLabels, !showsValue {
            // By itself it keeps its own place between two pixels, which a layout rounds.
            shares.frame(height: room ?? height)
        } else {
            plot(shares, isShare: isShare, baseline: baseline, hasLabels: hasLabels, drawsZero: drawsZero)
        }
    }

    private func plot(_ shares: DSChartShares, isShare: Bool, baseline: DSChartBaseline, hasLabels: Bool, drawsZero: Bool) -> some View {
        let style = theme.component("charts"), text = style.text("labelText"), colors = DSChartColors(theme, tone)
        let isBand = kind == .band, radius = style.radius("radius")
        let most = points.compactMap(\.high).max() ?? 0, least = isBand ? points.compactMap(\.low).min() ?? 0 : 0
        let part: (Double) -> CGFloat = { most > least ? ($0 - least) / (most - least) : isBand ? 1 : 0 }
        let squares: Edge.Set = !isBand && style.option("barEnds", as: Ends.self) == .top ? .bottom : []
        return DSChartPlot(
            count: points.count, chosen: chosen, height: height, room: room, top: hasHigh ? Self.highRoom : 0, foot: baseline == .on ? theme.stroke.hairline : 0,
            hasLabels: hasLabels, gap: isShare ? 0 : style.space("gap"), widest: isBand ? theme.space.md : theme.size.controlLg,
            small: theme.space.xs, hasValue: showsValue && !isBand
        ) {
            if isBand {
                ForEach(0 ..< 2, id: \.self) { index in
                    Rectangle().fill(theme.colors.border).frame(height: theme.stroke.hairline).layoutValue(key: DSChartPart.self, value: .edge(index))
                }
            }
            if isShare {
                shares.layoutValue(key: DSChartPart.self, value: .whole)
            } else if !isBand {
                ForEach(points.indices, id: \.self) { index in
                    if points[index].isUnknown { DSChartUnknown().layoutValue(key: DSChartPart.self, value: .column(index)) }
                }
                if baseline == .under { line }
            }
            ForEach(points.indices, id: \.self) { index in
                if !isShare, let low = points[index].low, let high = points[index].high, isBand || high > 0 || drawsZero {
                    let isChosen = index == chosen, isZero = !isBand && high <= 0
                    let shape = isZero ? dsShape(0) : DSBoxShape(radius: radius, squareEdges: squares)
                    Group {
                        if isZero {
                            theme.colors.borderStrong
                        } else if !isBand, let own = points[index].tone {
                            DSChartColors(theme, own).fill
                        } else if isChosen || !isBand && !points.indices.contains(chosen ?? -1) {
                            colors.fill
                        } else {
                            colors.restFill
                        }
                    }
                    .overlay {
                        if isBand { Rectangle().fill(isChosen ? theme.colors.bg : colors.line).frame(height: style.stroke("stroke")) }
                    }
                    .clipShape(shape)
                    .layoutValue(key: DSChartPart.self, value: .bar(
                        index, low: isBand ? part(low) : 0, high: part(high), least: isZero ? theme.stroke.thick : theme.space.xs
                    ))
                }
                if hasLabels {
                    Text(points[index].label).dsTextStyle(text).lineLimit(1).fixedSize()
                        .foregroundStyle(index == chosen ? theme.colors.text : theme.colors.textMuted)
                        .layoutValue(key: DSChartPart.self, value: .label(index))
                }
            }
            if !isShare, baseline == .on { line }
            if showsValue, !isBand {
                Text(chosen.flatMap { points.indices.contains($0) ? points[$0].text : nil } ?? " ").dsTextStyle(text).lineLimit(1).fixedSize()
                    .foregroundStyle(theme.colors.text)
                    .layoutValue(key: DSChartPart.self, value: .value)
            }
        }
        // A label that is left out lies far below.
        .clipped()
    }

    private var line: some View {
        Rectangle().fill(theme.colors.border).frame(height: theme.stroke.hairline).layoutValue(key: DSChartPart.self, value: .edge(1))
    }

    private func bar(_ index: Int, _ colors: DSChartColors) -> DSChartShares.Bar {
        let point = points[index], isMain = index == chosen || !points.indices.contains(chosen ?? -1)
        let own = point.tone.map { DSChartColors(theme, $0).fill }
        let parts = own.map { (nil, $0) } ?? (isMain ? (nil, colors.fill) : colors.restParts)
        return .init(value: point.high, isUnknown: point.isUnknown, ground: parts.0, color: parts.1)
    }
}

/// What a view in the plot is. The shares of a bar run from the bottom to the top of the drawing.
private enum DSChartPart: LayoutValueKey {
    case none, whole, column(Int), edge(Int), bar(Int, low: CGFloat, high: CGFloat, least: CGFloat), label(Int), value
    static let defaultValue = DSChartPart.none
}

private struct DSChartPlot: Layout {
    let count: Int
    let chosen: Int?
    let height: CGFloat
    /// The height of the place it fills, its labels included.
    let room: CGFloat?
    /// Kept free over and under the bars.
    let top, foot: CGFloat
    let hasLabels: Bool
    let gap, widest: CGFloat
    /// The least room between two labels, and under the value and over the labels.
    let small: CGFloat
    let hasValue: Bool

    private func size(_ subviews: Subviews, _ matches: (DSChartPart) -> Bool) -> CGSize {
        subviews.filter { matches($0[DSChartPart.self]) }.map { $0.sizeThatFits(.unspecified) }
            .reduce(.zero) { CGSize(width: max($0.width, $1.width), height: max($0.height, $1.height)) }
    }

    private func labels(_ subviews: Subviews) -> CGSize { size(subviews) { if case .label = $0 { true } else { false } } }
    private func value(_ subviews: Subviews) -> CGSize { size(subviews) { if case .value = $0 { true } else { false } } }

    private func over(_ subviews: Subviews) -> CGFloat { hasValue ? value(subviews).height + small : 0 }
    private func under(_ subviews: Subviews) -> CGFloat { hasLabels ? small + labels(subviews).height : 0 }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let width = proposal.replacingUnspecifiedDimensions(by: CGSize(width: 280, height: 0)).width
        if let room { return CGSize(width: width, height: room) }
        return CGSize(width: width, height: over(subviews) + height + under(subviews))
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        let columns = DSChartRoom(count: count, width: bounds.width, gap: gap), value = value(subviews)
        let height = room.map { max(0, $0 - over(subviews) - under(subviews)) } ?? height, plot = max(0, height - top - self.foot)
        let foot = bounds.minY + over(subviews) + height, bar = min(columns.column, widest)
        var widths = [CGFloat](repeating: 0, count: count), tops = [CGFloat?](repeating: nil, count: count)
        for view in subviews {
            switch view[DSChartPart.self] {
            case .none, .value: break
            case .whole:
                view.place(at: CGPoint(x: bounds.minX, y: foot), anchor: .bottomLeading, proposal: ProposedViewSize(width: bounds.width, height: height))
            case let .column(index):
                view.place(at: CGPoint(x: bounds.minX + columns.middle(index), y: foot), anchor: .bottom, proposal: ProposedViewSize(width: columns.column, height: height))
            case let .edge(index):
                view.place(at: CGPoint(x: bounds.minX, y: index == 0 ? foot - height : foot), anchor: index == 0 ? .topLeading : .bottomLeading, proposal: ProposedViewSize(width: bounds.width, height: nil))
            case let .bar(index, low, high, least):
                let tall = max(least, (high - low) * plot), bottom = min(low * plot, plot - tall) + self.foot
                tops[index] = bottom + tall
                view.place(
                    at: CGPoint(x: bounds.minX + columns.middle(index), y: foot - bottom), anchor: .bottom, proposal: ProposedViewSize(width: bar, height: tall)
                )
            case let .label(index): widths[index] = view.sizeThatFits(.unspecified).width
            }
        }
        let shown = columns.labels(widths, chosen: chosen, apart: small)
        for view in subviews {
            switch view[DSChartPart.self] {
            case let .label(index):
                let place = shown[index].map { CGPoint(x: bounds.minX + $0, y: foot + small) } ?? CGPoint(x: bounds.minX, y: bounds.maxY + 1000)
                view.place(at: place, anchor: .top, proposal: .unspecified)
            case .value:
                guard let chosen, (0 ..< count).contains(chosen) else { view.place(at: CGPoint(x: bounds.minX, y: bounds.maxY + 1000), proposal: .unspecified); break }
                let middle = columns.held(columns.middle(chosen), width: value.width)
                // Above every bar it reaches over, so that it lies on none.
                let under = (0 ..< count).filter { abs(columns.middle($0) - middle) < (value.width + bar) / 2 }.compactMap { tops[$0] }.max() ?? 0
                view.place(at: CGPoint(x: bounds.minX + middle, y: foot - under - small), anchor: .bottom, proposal: .unspecified)
            default: break
            }
        }
    }
}

/// How the width of a chart is shared among its columns, and which labels there is room for.
struct DSChartRoom {
    let count: Int
    let width: CGFloat
    let gap: CGFloat
    let column: CGFloat

    init(count: Int, width: CGFloat, gap: CGFloat) {
        self.count = count
        self.width = width
        // It gives way before a bar gets thinner than it.
        self.gap = min(gap, width / 2 / CGFloat(max(1, count)))
        column = max(0, (width - self.gap * CGFloat(max(0, count - 1))) / CGFloat(max(1, count)))
    }

    func middle(_ index: Int) -> CGFloat { CGFloat(index) * (column + gap) + column / 2 }

    /// `middle`, moved in when something as wide as this would leave the chart.
    func held(_ middle: CGFloat, width: CGFloat) -> CGFloat {
        middle + max(0, width / 2 - middle) - max(0, middle + width / 2 - self.width)
    }

    /// The middle of every label that is shown. Every second or third one, counted from the chosen one or else the last.
    func labels(_ widths: [CGFloat], chosen: Int?, apart: CGFloat) -> [CGFloat?] {
        guard count > 0, widths.count == count else { return [] }
        let from = chosen.flatMap { widths.indices.contains($0) ? $0 : nil } ?? count - 1
        let step = max(1, Int((((widths.max() ?? 0) + apart) / (column + gap)).rounded(.up)))
        var places: [CGFloat?] = widths.indices.map { ($0 - from) % step == 0 ? held(middle($0), width: widths[$0]) : nil }
        let shown = places.indices.filter { places[$0] != nil }
        guard shown.count > 1 else { return places }
        // Moved in, an outer one may touch the next. The chosen one stays, or else the inner one.
        for (outer, inner) in [(shown[0], shown[1]), (shown[shown.count - 1], shown[shown.count - 2])] {
            guard let one = places[outer], let other = places[inner], abs(one - other) < (widths[outer] + widths[inner] + apart) / 2 else { continue }
            places[outer == from ? inner : outer] = nil
        }
        return places
    }
}

// MARK: Proportion

/// The parts of a whole over a key that names each one.
private struct DSProportion: View {
    let parts: [DSChartPoint]
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let style = theme.component("charts"), text = style.text("labelText"), colors = DSChartColors(theme), radius = style.radius("radius")
        VStack(alignment: .leading, spacing: theme.space.sm) {
            DSShares(values: parts.compactMap(\.high).filter { $0 > 0 }, gap: theme.space.xxs, least: theme.space.xs) {
                ForEach(parts.indices, id: \.self) { index in
                    if parts[index].high ?? 0 > 0 { colors.part(index).clipShape(dsShape(radius)) }
                }
            }
            .frame(height: style.track("track"))
            DSInputFlow(spacing: theme.space.lg, lineSpacing: theme.space.xs) {
                ForEach(parts.indices, id: \.self) { index in
                    HStack(alignment: .top, spacing: theme.space.xs) {
                        // As tall as a line of the text beside it.
                        Text(verbatim: " ").hidden().frame(width: theme.space.sm).overlay {
                            colors.part(index).frame(width: theme.space.sm, height: theme.space.sm).clipShape(dsShape(min(radius, theme.space.xs)))
                        }
                        key(parts[index], text)
                    }
                    .dsTextStyle(text)
                }
            }
        }
    }

    private func key(_ part: DSChartPoint, _ style: DSTextStyle) -> some View {
        let value = part.text.isEmpty ? part.high?.formatted() ?? "" : part.text
        return DSNumberFit([part.label, value], style) { keep in
            Text("\(Text(verbatim: keep(part.label))) \(Text(verbatim: keep(value)).monospacedDigit().foregroundStyle(theme.colors.textMuted))").dsTextStyle(style)
        }
    }
}

/// Shares a width by values, with a least width for the smallest.
struct DSShares: Layout {
    let values: [Double]
    let gap: CGFloat
    let least: CGFloat

    func widths(in width: CGFloat) -> [CGFloat] {
        let room = max(0, width - gap * CGFloat(max(0, values.count - 1)))
        var small: Set<Int> = []
        // What the smallest get more, the others get less.
        while true {
            let rest = room - least * CGFloat(small.count), total = values.indices.filter { !small.contains($0) }.map { values[$0] }.reduce(0, +)
            let widths = values.indices.map { small.contains($0) || total <= 0 ? least : rest * CGFloat(values[$0] / total) }
            let more = values.indices.filter { !small.contains($0) && widths[$0] < least }
            if more.isEmpty || small.count + more.count == values.count { return widths }
            small.formUnion(more)
        }
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews _: Subviews, cache _: inout ()) -> CGSize {
        proposal.replacingUnspecifiedDimensions(by: CGSize(width: 280, height: 8))
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        var x = bounds.minX
        for (view, width) in zip(subviews, widths(in: bounds.width)) {
            view.place(at: CGPoint(x: x, y: bounds.minY), proposal: ProposedViewSize(width: width, height: bounds.height))
            x += width + gap
        }
    }
}
