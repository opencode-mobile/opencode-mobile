import SwiftUI

/// A placeholder block shown while content loads. A line and a block take their parent's width.
/// It is decoration; say what is loading on the region around it.
public struct DSSkeleton: View {
    public enum Shape: String, CaseIterable, Sendable { case line, block, circle }
    private enum Motion: String, CaseIterable { case shimmer, pulse, none }

    private let shape: Shape
    @Environment(\.dsTheme) private var theme
    @Environment(\.accessibilityReduceMotion) private var reducesMotion

    /// The part of the text colour that shows, so the block reads on every background.
    private static let wash = 0.12

    public init(_ shape: Shape = .line) { self.shape = shape }

    public var body: some View {
        let style = theme.component("skeleton")
        Group {
            switch reducesMotion ? .none : style.option("animation", as: Motion.self) {
            case .none: block
            case .pulse: DSPulse { block }
            case .shimmer: block.overlay { DSShimmer(color: color) }
            }
        }
        .frame(width: shape == .circle ? theme.size.controlLg : nil, height: height)
        .clipShape(dsShape(radius(style)))
        .accessibilityHidden(true)
    }

    private var block: some View { Rectangle().fill(color) }
    private var color: Color { theme.colors.text.opacity(Self.wash) }

    private var height: CGFloat {
        switch shape {
        case .line: theme.space.lg
        case .block: theme.size.row * 2
        case .circle: theme.size.controlLg
        }
    }

    private func radius(_ style: DSComponentStyle) -> CGFloat {
        switch shape {
        case .line: style.radius("radius")
        // A pill step would turn a block into a lozenge.
        case .block: min(style.radius("radius"), theme.shape.lg)
        case .circle: theme.shape.full
        }
    }
}

/// Fades its content down and up again while `isOn`, unless the user asked for less motion.
struct DSPulse<Content: View>: View {
    var isOn = true
    @ViewBuilder let content: Content
    @Environment(\.dsTheme) private var theme
    @Environment(\.accessibilityReduceMotion) private var reducesMotion

    var body: some View {
        if reducesMotion || !isOn {
            content
        } else {
            DSPhase(period: theme.motion.seconds(.slow) * 5) { phase in
                content.opacity(0.725 + 0.275 * cos(2 * .pi * phase))
            }
        }
    }
}

/// A soft band of light that crosses its frame.
private struct DSShimmer: View {
    let color: Color
    @Environment(\.dsTheme) private var theme

    var body: some View {
        GeometryReader { area in
            DSPhase(period: theme.motion.seconds(.slow) * 5) { phase in
                LinearGradient(
                    stops: [
                        .init(color: color.opacity(0), location: 0.3),
                        .init(color: color, location: 0.5),
                        .init(color: color.opacity(0), location: 0.7),
                    ],
                    startPoint: .leading,
                    endPoint: .trailing
                )
                .frame(width: area.size.width * 3)
                .offset(x: area.size.width * 2 * (phase - 1))
            }
        }
        .environment(\.layoutDirection, .leftToRight)
    }
}
