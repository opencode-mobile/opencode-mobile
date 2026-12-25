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
    @GestureState private var isDragging = false
    @FocusState private var isFocused: Bool
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsPreviewState) private var previewState
    @Environment(\.isEnabled) private var isEnabled
    @Environment(\.layoutDirection) private var layoutDirection

    /// How many arrow key presses cross a continuous slider.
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
            .gesture(drag(thumb: configuration.thumbWidth))
            .focusable(isEnabled)
            .focused($isFocused)
            .focusEffectDisabled()
            .onKeyPress(keys: [.leftArrow, .rightArrow, .upArrow, .downArrow]) { press in
                let forward: KeyEquivalent = layoutDirection == .rightToLeft ? .leftArrow : .rightArrow
                move(by: press.key == forward || press.key == .upArrow ? 1 : -1)
                return .handled
            }
            .accessibilityElement()
            .accessibilityLabel(label)
            .accessibilityValue(value.formatted(.number.precision(.fractionLength(0 ... 2))))
            .accessibilityAdjustableAction { direction in
                switch direction {
                case .increment: move(by: 1)
                case .decrement: move(by: -1)
                @unknown default: break
                }
            }
    }

    private var fraction: Double { DSSliderScale.fraction(of: value, in: range) }

    private func set(_ fraction: Double) {
        value = DSSliderScale.value(at: fraction, in: range, steps: kind == .stepped ? steps : nil)
    }

    private func move(by direction: Double) {
        set(fraction + direction / Double(kind == .stepped ? steps - 1 : Self.continuousMoves))
    }

    private func move(to x: CGFloat, thumb: CGFloat) {
        guard width > thumb else { return }
        let start = layoutDirection == .rightToLeft ? width - x : x
        set((start - thumb / 2) / (width - thumb))
    }

    /// Only sideways, so a page still scrolls when a swipe starts on the slider.
    private func drag(thumb: CGFloat) -> some Gesture {
        func isSideways(_ drag: DragGesture.Value) -> Bool { abs(drag.translation.width) >= abs(drag.translation.height) }
        return DragGesture()
            .updating($isDragging) { drag, state, _ in state = state || isSideways(drag) }
            .onChanged { if isDragging || isSideways($0) { move(to: $0.location.x, thumb: thumb) } }
    }

    private func configuration(_ style: DSComponentStyle) -> DSSliderConfiguration {
        let thumb = style.option("thumb", as: DSSliderConfiguration.Thumb.self)
        let stroke = style.stroke("stroke")
        return DSSliderConfiguration(
            fraction: fraction,
            steps: kind == .stepped ? steps : nil,
            isDragging: isDragging || previewState == .pressed,
            isFocused: isFocused,
            fill: theme.fill(.solid, tone: style.tone("color")),
            track: style.track("track"),
            radius: style.radius("radius"),
            thumb: thumb,
            thumbWidth: thumb == .bar ? DSTrack.slim.thickness + 2 * stroke : theme.size.iconLg,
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
    public let radius: CGFloat
    public let thumb: Thumb
    public let thumbWidth: CGFloat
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

    private static let draggedScale: CGFloat = 1.2

    var body: some View {
        GeometryReader { area in
            let inset = configuration.thumbWidth / 2
            let length = area.size.width - configuration.thumbWidth
            ZStack(alignment: .leading) {
                track(filledTo: inset + configuration.fraction * length)
                if let steps = configuration.steps {
                    ForEach(0 ..< steps, id: \.self) { step in
                        Rectangle().fill(theme.colors.textSubtle)
                            .frame(height: DSTrack.slim.thickness * 3)
                            .dsCentered(at: inset + CGFloat(step) / CGFloat(steps - 1) * length, width: theme.stroke.thick)
                    }
                }
                thumb.dsCentered(at: inset + configuration.fraction * length, width: configuration.thumbWidth)
            }
            .frame(width: area.size.width, height: area.size.height, alignment: .leading)
        }
    }

    private func track(filledTo end: CGFloat) -> some View {
        let isLined = configuration.stroke > 0
        let shape = dsShape(configuration.radius)
        return ZStack(alignment: .leading) {
            Rectangle().fill(isLined ? theme.colors.surfaceSunken : theme.colors.borderStrong)
            if let fill = configuration.fill.background { Rectangle().fill(fill).frame(width: max(0, end)) }
        }
        .frame(height: configuration.track)
        .clipShape(shape)
        .overlay { if isLined { shape.strokeBorder(theme.colors.borderStrong, lineWidth: configuration.stroke) } }
    }

    private var thumb: some View {
        let radius: CGFloat = switch configuration.thumb {
        case .round: configuration.thumbWidth / 2
        case .square: theme.shape.xs
        case .bar: configuration.radius
        }
        let gap = theme.space.xxs
        return dsShape(radius)
            .fill(configuration.fill.background ?? .clear)
            .overlay {
                if configuration.stroke > 0 { dsShape(radius).strokeBorder(theme.colors.borderStrong, lineWidth: configuration.stroke) }
            }
            .background {
                // Without a border, a gap in the page colour separates the thumb from its track.
                if configuration.stroke == 0 { dsShape(radius == 0 ? 0 : radius + gap).fill(theme.colors.bg).padding(-gap) }
            }
            .frame(height: theme.size.iconLg)
            .dsFocusRing(radius: radius, isFocused: configuration.isFocused)
            .scaleEffect(configuration.isDragging ? Self.draggedScale : 1)
    }
}
