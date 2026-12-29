import SwiftUI

/// Picks a value from a range by dragging. A tap jumps there, arrow keys and VoiceOver move by one step.
public struct DSSlider: View {
    public enum Kind: String, CaseIterable, Sendable { case continuous, stepped }

    @Binding private var value: Double
    private let range: ClosedRange<Double>
    private let kind: Kind
    private let steps: Int
    private let label: String
    @State private var width: CGFloat = 0
    @State private var isDragging = false
    @FocusState private var isFocused: Bool
    /// Counts what the person changed.
    @State private var changes = 0
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsPreviewState) private var previewState
    @Environment(\.isEnabled) private var isEnabled
    @Environment(\.layoutDirection) private var layoutDirection

    private static let continuousMoves = 20

    /// `steps` counts the positions of the stepped kind, both ends included.
    public init(value: Binding<Double>, in range: ClosedRange<Double> = 0 ... 1, kind: Kind = .continuous, steps: Int = 5, accessibilityLabel: String) {
        _value = value
        self.range = range
        self.kind = kind
        self.steps = max(2, steps)
        label = accessibilityLabel
    }

    public var body: some View {
        let style = theme.component("slider")
        let configuration = configuration(style)
        DSRendered(renderer: style.renderer, configuration: configuration) { DefaultSlider(configuration: $0) }
            .frame(maxWidth: .infinity)
            .frame(height: theme.size.touch)
            .dsAnimates(.quick, value: configuration.isDragging)
            .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { width = $0 }
            .dsDimsWhenDisabled()
            .contentShape(Rectangle())
            .onTapGesture { move(to: $0.x, thumb: configuration.thumbWidth) }
            .modifier(DSSidewaysDrag(isDragging: $isDragging) { move(to: $0, thumb: configuration.thumbWidth) })
            .focusable(isEnabled)
            .focused($isFocused)
            .focusEffectDisabled()
            .onKeyPress(keys: [.leftArrow, .rightArrow, .upArrow, .downArrow]) { press in
                let forward: KeyEquivalent = layoutDirection == .rightToLeft ? .leftArrow : .rightArrow
                move(by: press.key == forward || press.key == .upArrow ? 1 : -1)
                return .handled
            }
            .accessibilityRepresentation {
                // An empty range has no step, and the system slider stops the app without one.
                if range.lowerBound < range.upperBound {
                    Slider(value: Binding { value } set: { change(to: $0) }, in: range, step: (range.upperBound - range.lowerBound) / moves) { Text(label) }
                }
            }
            .dsHaptic(.changed, changes)
    }

    /// How many arrow key presses or VoiceOver swipes cross the range.
    private var moves: Double { Double(kind == .stepped ? steps - 1 : Self.continuousMoves) }

    private var fraction: Double { DSSliderScale.fraction(of: value, in: range) }

    private func set(_ fraction: Double) {
        change(to: DSSliderScale.value(at: fraction, in: range, steps: kind == .stepped ? steps : nil))
    }

    /// Only steps are felt.
    private func change(to new: Double) {
        guard new != value else { return }
        value = new
        if kind == .stepped { changes += 1 }
    }

    private func move(by direction: Double) {
        set(fraction + direction / moves)
    }

    private func move(to x: CGFloat, thumb: CGFloat) {
        guard width > thumb else { return }
        let start = layoutDirection == .rightToLeft ? width - x : x
        set((start - thumb / 2) / (width - thumb))
    }

    private enum ThumbSize: String, CaseIterable { case regular, small }
    private enum TrackColor: String, CaseIterable { case strong, border, sunken }

    private static let smallThumb: CGFloat = 14

    private func configuration(_ style: DSComponentStyle) -> DSSliderConfiguration {
        let thumb = style.option("thumb", as: DSSliderConfiguration.Thumb.self)
        let stroke = style.stroke("stroke")
        let own = style.between("thumb")
        let thumbLength = own ?? (style.option("thumbSize", as: ThumbSize.self) == .small ? Self.smallThumb : theme.size.iconLg)
        let trackColor = switch style.option("trackColor", as: TrackColor.self) {
        case .strong: theme.colors.borderStrong
        case .border: theme.colors.border
        case .sunken: theme.colors.surfaceSunken
        }
        return DSSliderConfiguration(
            fraction: fraction,
            steps: kind == .stepped ? steps : nil,
            isDragging: isDragging || previewState == .pressed,
            isFocused: isFocused,
            fill: theme.fill(.solid, tone: style.tone("color")),
            track: style.track("track"),
            trackColor: trackColor,
            radius: style.radius("radius"),
            thumb: thumb,
            thumbWidth: thumb == .bar ? DSTrack.slim.thickness + 2 * stroke : thumbLength,
            thumbLength: thumbLength,
            // On a small one the gap would be nearly as large as the thumb.
            thumbGap: own.map { $0 < Self.smallThumb } == true ? 0 : theme.space.xxs,
            stroke: stroke
        )
    }
}

/// Values and their place on the track, from 0 to 1.
enum DSSliderScale {
    static func fraction(of value: Double, in range: ClosedRange<Double>) -> Double {
        let length = range.upperBound - range.lowerBound
        return length > 0 ? min(1, max(0, (value - range.lowerBound) / length)) : 0
    }

    /// `steps` counts positions, both ends included. Nil is continuous.
    static func value(at fraction: Double, in range: ClosedRange<Double>, steps: Int?) -> Double {
        var place = min(1, max(0, fraction))
        if let steps, steps > 1 { place = (place * Double(steps - 1)).rounded() / Double(steps - 1) }
        return range.lowerBound + place * (range.upperBound - range.lowerBound)
    }
}

/// What a slider renderer draws from, in a frame as tall as the touch size. It also draws the focus ring.
public struct DSSliderConfiguration: Sendable {
    public enum Thumb: String, CaseIterable, Sendable { case round, square, bar }

    /// Where the value sits, from 0 to 1.
    public let fraction: Double
    /// The positions of the stepped kind, nil for a continuous slider.
    public let steps: Int?
    public let isDragging: Bool
    public let isFocused: Bool
    public let fill: DSFillStyle
    public let track: CGFloat
    /// The colour of the unfilled track.
    public let trackColor: Color
    public let radius: CGFloat
    public let thumb: Thumb
    public let thumbWidth: CGFloat
    /// The size of the thumb across the track. A round or square one is as wide.
    public let thumbLength: CGFloat
    /// The room in the colour of the page round a thumb without a border.
    public let thumbGap: CGFloat
    public let stroke: CGFloat
}

extension View {
    /// Puts the middle of this view at `x` from the leading edge of a leading-aligned stack.
    func dsCentered(at x: CGFloat, width: CGFloat) -> some View {
        frame(width: width).padding(.leading, x - width / 2)
    }
}

private struct DefaultSlider: View {
    let configuration: DSSliderConfiguration
    @Environment(\.dsTheme) private var theme

    /// The spec's halo around the thumb while it is dragged.
    private static let haloReach: CGFloat = 8
    private static let haloOpacity = 0.16

    var body: some View {
        GeometryReader { area in
            let inset = configuration.thumbWidth / 2
            let length = area.size.width - configuration.thumbWidth
            ZStack(alignment: .leading) {
                track(filledTo: inset + configuration.fraction * length)
                if let steps = configuration.steps {
                    ForEach(0 ..< steps, id: \.self) { step in
                        Rectangle().fill(theme.marks.textSubtle)
                            .frame(height: DSTrack.slim.thickness * 3)
                            .dsCentered(at: inset + CGFloat(step) / CGFloat(steps - 1) * length, width: theme.stroke.thick)
                    }
                }
                halo.dsCentered(at: inset + configuration.fraction * length, width: configuration.thumbWidth)
                thumb.dsCentered(at: inset + configuration.fraction * length, width: configuration.thumbWidth)
            }
            .frame(width: area.size.width, height: area.size.height, alignment: .leading)
        }
    }

    private func track(filledTo end: CGFloat) -> some View {
        let isLined = configuration.stroke > 0
        let shape = dsShape(configuration.radius)
        return ZStack(alignment: .leading) {
            Rectangle().fill(configuration.trackColor)
            if let fill = configuration.fill.background { Rectangle().fill(fill).frame(width: max(0, end)) }
        }
        .frame(height: configuration.track)
        .clipShape(shape)
        .overlay { if isLined { shape.strokeBorder(theme.colors.borderStrong, lineWidth: configuration.stroke) } }
    }

    private var thumbRadius: CGFloat {
        switch configuration.thumb {
        case .round: configuration.thumbWidth / 2
        case .square: theme.shape.xs
        case .bar: configuration.radius
        }
    }

    /// Over the track and under the thumb, in the thumb's shape.
    private var halo: some View {
        dsShape(thumbRadius + Self.haloReach)
            .fill(configuration.fill.background ?? .clear)
            .padding(-Self.haloReach)
            .frame(height: configuration.thumbLength)
            .opacity(configuration.isDragging ? Self.haloOpacity : 0)
            .allowsHitTesting(false)
            .accessibilityHidden(true)
    }

    private var thumb: some View {
        let radius = thumbRadius
        let gap = configuration.thumbGap
        return dsShape(radius)
            .fill(configuration.fill.background ?? .clear)
            .overlay {
                if configuration.stroke > 0 { dsShape(radius).strokeBorder(theme.colors.borderStrong, lineWidth: configuration.stroke) }
            }
            .background {
                // Without a border, a gap in the page colour separates the thumb from its track.
                if configuration.stroke == 0, gap > 0 { dsShape(radius == 0 ? 0 : radius + gap).fill(theme.colors.bg).padding(-gap) }
            }
            .frame(height: configuration.thumbLength)
            .dsFocusRing(radius: radius, isFocused: configuration.isFocused)
    }
}
