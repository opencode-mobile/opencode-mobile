import SwiftUI

/// Shows that work is going on, with no known length. Hidden from VoiceOver unless it has a label.
public struct DSSpinner: View {
    public enum Size: String, CaseIterable, Sendable { case small, medium, large, xl }
    public enum Tone: String, CaseIterable, Sendable { case `default`, accent, inverse, muted }

    private let size: Size
    private let tone: Tone
    private let look: DSSpinnerLook?
    private let label: String?
    /// Set by a button, whose spinner is as large as its glyph.
    var side: CGFloat?
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsContentColor) private var contentColor

    public init(size: Size = .medium, tone: Tone = .default, look: DSSpinnerLook? = nil, accessibilityLabel: String? = nil) {
        self.size = size
        self.tone = tone
        self.look = look
        label = accessibilityLabel
    }

    public var body: some View {
        let style = theme.component("spinner", look: look)
        DSRendered(renderer: style.renderer, configuration: configuration(style)) { DefaultSpinner(configuration: $0) }
            // The system's own says that it is in progress, which it would no longer do as another element.
            .modifier(DSSpinnerElement(isOwn: style.option("kind") != "system"))
            .accessibilityLabel(label ?? "")
            .accessibilityAddTraits(.updatesFrequently)
            .accessibilityHidden(label == nil)
    }

    private func configuration(_ style: DSComponentStyle) -> DSSpinnerConfiguration {
        let length: CGFloat = switch size {
        case .small: theme.size.iconSm
        case .medium: theme.size.iconMd
        case .large: theme.size.iconLg
        case .xl: 32
        }
        let color = switch tone {
        case .default: contentColor ?? theme.colors.text
        case .accent: theme.colors.accentText
        case .inverse: theme.colors.textInverse
        case .muted: theme.colors.textMuted
        }
        return DSSpinnerConfiguration(
            kind: style.option("kind", as: DSSpinnerConfiguration.Kind.self),
            size: side ?? length,
            color: color,
            stroke: (size == .xl && side == nil ? style.between("strokeXl") : nil) ?? style.stroke("stroke"),
            track: style.option("track") == "none" ? nil : style.color("track"),
            period: theme.motion.seconds(.slow) * 3
        )
    }
}

private struct DSSpinnerElement: ViewModifier {
    let isOwn: Bool

    func body(content: Content) -> some View { if isOwn { content.accessibilityElement() } else { content } }
}

extension DSSpinner {
    func sized(_ side: CGFloat) -> DSSpinner {
        var copy = self
        copy.side = side
        return copy
    }
}

/// What a spinner renderer draws from.
public struct DSSpinnerConfiguration: Sendable {
    public enum Kind: String, CaseIterable, Sendable { case ring, dots, bars, system }

    public let kind: Kind
    public let size: CGFloat
    public let color: Color
    public let stroke: CGFloat
    /// The whole circle behind a ring. The system's spokes have none.
    public let track: Color?
    /// Seconds for one round.
    public let period: Double
}

/// Redraws `content` with a phase that runs from 0 to 1 every `period` seconds.
public struct DSPhase<Content: View>: View {
    let period: Double
    @ViewBuilder let content: (Double) -> Content
    @Environment(\.dsHoldsStill) private var holdsStill

    public init(period: Double, @ViewBuilder content: @escaping (Double) -> Content) {
        self.period = period
        self.content = content
    }

    public var body: some View {
        if holdsStill {
            content(0)
        } else {
            TimelineView(.animation) { timeline in
                content(timeline.date.timeIntervalSinceReferenceDate.truncatingRemainder(dividingBy: period) / period)
            }
        }
    }
}

extension EnvironmentValues {
    /// Loops inside stand at their start, such as a Spinner before the work begins.
    @Entry var dsHoldsStill = false
}

private struct DefaultSpinner: View {
    let configuration: DSSpinnerConfiguration

    var body: some View {
        Group { if configuration.kind == .system { system } else { drawn } }
            .frame(width: configuration.size, height: configuration.size)
    }

    /// The system draws it 20 units wide.
    private var system: some View {
        ProgressView().controlSize(.regular).tint(configuration.color).scaleEffect(configuration.size / 20)
    }

    private var drawn: some View {
        DSPhase(period: configuration.period) { phase in
            switch configuration.kind {
            case .ring: ring(phase)
            case .dots: dots(phase)
            case .bars: bars(phase)
            case .system: EmptyView()
            }
        }
    }

    private func ring(_ phase: Double) -> some View {
        // The gap starts at the top.
        Circle()
            .trim(from: 0, to: 0.75)
            .stroke(configuration.color, lineWidth: configuration.stroke)
            .rotationEffect(.degrees(phase * 360 - 45))
            .environment(\.layoutDirection, .leftToRight)
            .background { if let track = configuration.track { Circle().stroke(track, lineWidth: configuration.stroke) } }
            .padding(configuration.stroke / 2)
    }

    private func dots(_ phase: Double) -> some View {
        HStack(spacing: configuration.size * 0.11) {
            ForEach(0 ..< 3) { index in
                Circle()
                    .fill(configuration.color)
                    .frame(width: configuration.size * 0.26, height: configuration.size * 0.26)
                    .opacity(0.25 + 0.75 * pulse(phase, index))
            }
        }
    }

    private func bars(_ phase: Double) -> some View {
        HStack(spacing: configuration.size * 0.17) {
            ForEach(0 ..< 3) { index in
                Rectangle()
                    .fill(configuration.color)
                    .frame(width: configuration.size * 0.22, height: configuration.size * (0.4 + 0.6 * pulse(phase, index)))
            }
        }
    }

    /// 0 to 1 and back in the first part of a round, then rest. Each part starts a sixth of a round after the one before it.
    private func pulse(_ phase: Double, _ index: Int) -> Double {
        let time = (phase - Double(index) / 6 + 1).truncatingRemainder(dividingBy: 1)
        return time < 0.6 ? 0.5 - 0.5 * cos(2 * .pi * time / 0.6) : 0
    }
}
