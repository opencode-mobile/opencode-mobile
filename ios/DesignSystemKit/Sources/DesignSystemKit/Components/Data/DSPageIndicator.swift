import SwiftUI

/// Shows which page of a few is current. `current` counts from 1.
public struct DSPageIndicator: View {
    private enum Mark: String, CaseIterable { case dot, bar, number, pill }

    private let count: Int
    private let current: Int
    private let label: String
    @Environment(\.dsTheme) private var theme
    @Environment(\.locale) private var locale
    @Environment(\.accessibilityReduceMotion) private var reducesMotion

    /// `accessibilityLabel` says the position in words, such as "Page 2 of 5".
    public init(count: Int, current: Int, accessibilityLabel: String) {
        self.count = max(0, count)
        self.current = current
        label = accessibilityLabel
    }

    public var body: some View {
        let style = theme.component("pageIndicator")
        let mark = style.option("shape", as: Mark.self)
        Group {
            switch mark {
            case .dot: marks(style, width: theme.space.sm, height: theme.space.sm, gap: theme.space.sm)
            case .bar: marks(style, width: theme.space.xl, height: DSTrack.slim.thickness, gap: theme.space.xs)
            case .number: numbers(style)
            case .pill:
                let dot = style.between("dot") ?? theme.space.sm
                marks(style, width: dot, height: dot, gap: style.between("gap") ?? theme.space.sm, wide: style.between("wide") ?? theme.space.xl)
            }
        }
        .animation(mark == .pill ? reducesMotion ? nil : style.animation("mark", or: theme.motion.animation(.standard)) : theme.motion.animation(.quick), value: current)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(label)
    }

    private func marks(_ style: DSComponentStyle, width: CGFloat, height: CGFloat, gap: CGFloat, wide: CGFloat? = nil) -> some View {
        HStack(spacing: gap) {
            ForEach(0 ..< count, id: \.self) { index in
                dsShape(style.radius("radius")).like(theme, isCapsule: wide != nil)
                    .fill(index + 1 == current ? style.color("color") : theme.colors.textDisabled)
                    .frame(width: index + 1 == current ? wide ?? width : width, height: height)
            }
        }
    }

    private func numbers(_ style: DSComponentStyle) -> some View {
        HStack(spacing: theme.space.xs) {
            Text(number(current)).foregroundStyle(style.color("color"))
            Text(verbatim: "/")
            Text(number(count))
        }
        .monospacedDigit()
        .dsTextStyle(theme.type.label)
        .foregroundStyle(theme.colors.textMuted)
    }

    private func number(_ value: Int) -> String { value.formatted(.number.locale(locale)) }
}
