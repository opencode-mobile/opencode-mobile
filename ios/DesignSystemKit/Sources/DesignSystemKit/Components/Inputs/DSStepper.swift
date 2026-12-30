import SwiftUI

/// A number with minus and plus buttons. VoiceOver reads it as one adjustable value.
public struct DSStepper: View {
    @Binding private var value: Int
    private let range: ClosedRange<Int>
    private let label: String
    /// Counts what the person changed.
    @State private var changes = 0
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsPreviewState) private var previewState

    public init(value: Binding<Int>, in range: ClosedRange<Int>, accessibilityLabel: String) {
        _value = value
        self.range = range
        label = accessibilityLabel
    }

    public var body: some View {
        let style = theme.component("stepper")
        let fill = theme.fill(style.fill("fill"), stroke: style.stroke("stroke"))
        let radius = style.radius("radius")
        let height = style.size("height")
        let line = fill.border == nil ? 0 : fill.borderWidth
        HStack(spacing: 0) {
            button(.minus, by: -1, height: height, radius: max(0, radius - line)).environment(\.dsPreviewState, previewState)
            Text(value, format: .number)
                .dsTextStyle(theme.type.bodyStrong)
                .monospacedDigit()
                .lineLimit(1)
                .padding(.horizontal, theme.space.sm + line)
                .frame(minWidth: height, minHeight: height)
                .overlay { HStack { side(fill.border, line); Spacer(minLength: 0); side(fill.border, line) } }
            button(.plus, by: 1, height: height, radius: max(0, radius - line)).environment(\.dsPreviewState, nil)
        }
        .fixedSize()
        .dsBox(DSBox(fill, radius: radius))
        .dsDimsWhenDisabled()
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(label)
        .accessibilityValue(Text(value, format: .number))
        .accessibilityAdjustableAction { direction in
            switch direction {
            case .increment: change(by: 1)
            case .decrement: change(by: -1)
            @unknown default: break
            }
        }
        .dsTicks("stepper", changes)
    }

    private func side(_ color: Color?, _ width: CGFloat) -> some View {
        Rectangle().fill(color ?? .clear).frame(width: width)
    }

    private func button(_ glyph: DSGlyph, by step: Int, height: CGFloat, radius: CGFloat) -> some View {
        Button { change(by: step) } label: {
            DSIcon(glyph).frame(minWidth: max(height, theme.size.touch), minHeight: height)
        }
        .buttonStyle(.dsPressable(DSBox(theme.fill(.ghost), radius: radius)))
        .disabled(!range.contains(value + step))
    }

    private func change(by step: Int) {
        let new = min(range.upperBound, max(range.lowerBound, value + step))
        guard new != value else { return }
        value = new
        changes += 1
    }
}
