import SwiftUI

/// One choice in a Radio Group, Segmented Control, Chips or Select.
public struct DSInputOption<Value: Hashable>: Identifiable {
    public let value: Value
    public let label: String
    public let icon: DSGlyph?
    public var id: Value { value }

    public init(_ value: Value, label: String, icon: DSGlyph? = nil) {
        self.value = value
        self.label = label
        self.icon = icon
    }
}

public extension DSInputOption where Value == String {
    /// An option whose label is its value.
    init(_ label: String, icon: DSGlyph? = nil) { self.init(label, label: label, icon: icon) }
}

/// What a Form Field tells the control inside it.
struct DSFormContext {
    let label: String
    let note: String?
    let isError: Bool
    /// The word for "required" or "optional".
    let requirement: String?
}

extension EnvironmentValues {
    @Entry var dsFormContext: DSFormContext?
}

/// Press and focus of a control that draws itself, such as a switch.
struct DSControlPhase {
    let isPressed: Bool
    let isFocused: Bool
}

/// A button style for controls whose drawing depends on more than one box. It adds the disabled
/// opacity and the touch target; the drawing shows press and focus on the part they belong to.
struct DSControlStyle<Drawing: View>: ButtonStyle {
    @ViewBuilder let draw: @MainActor (DSControlPhase) -> Drawing

    func makeBody(configuration: Configuration) -> some View {
        DSPressPhase(isPressed: configuration.isPressed) { DSControlBody(isPressed: $0, draw: draw) }
    }
}

private struct DSControlBody<Drawing: View>: View {
    let isPressed: Bool
    let draw: @MainActor (DSControlPhase) -> Drawing
    @Environment(\.dsTheme) private var theme
    @Environment(\.isFocused) private var isFocused

    var body: some View {
        draw(DSControlPhase(isPressed: isPressed, isFocused: isFocused))
            .dsDimsWhenDisabled()
            .dsTouchTarget()
            .focusEffectDisabled()
            .dsAnimates(.quick, value: isPressed)
    }
}

/// The drawn part of a checkbox or radio button with its label beside it.
struct DSChoiceRow<Indicator: View>: View {
    let label: String
    @ViewBuilder let indicator: Indicator
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsLeadsRow) private var leadsRow

    var body: some View {
        // At the start of a row the title follows the box, not its touch target.
        let minimum = leadsRow ? 0 : theme.size.touch
        HStack(spacing: theme.space.sm) {
            indicator
            if !label.isEmpty {
                Text(label).dsTextStyle(theme.type.body).multilineTextAlignment(.leading)
            }
        }
        .frame(minWidth: minimum, minHeight: minimum, alignment: .leading)
        .dsTouchTarget()
    }
}

extension EnvironmentValues {
    /// Set by a List Item on its leading picture or control.
    @Entry var dsLeadsRow = false
    /// Set by a List Item on its trailing control.
    @Entry var dsEndsRow = false
}

extension View {
    /// Animates changes of `value` with the style's timing, or not at all with Reduce Motion.
    func dsAnimates(_ speed: DSMotion.Speed, value: some Equatable) -> some View {
        modifier(DSAnimates(speed: speed, value: value))
    }

    /// Label and hint of a text control: its own label, else the Form Field's, else the placeholder.
    func dsInputAccessibility(label: String?, placeholder: String = "") -> some View {
        modifier(DSInputAccessibility(label: label, placeholder: placeholder))
    }
}

private struct DSAnimates<Value: Equatable>: ViewModifier {
    let speed: DSMotion.Speed
    let value: Value
    @Environment(\.dsTheme) private var theme
    @Environment(\.accessibilityReduceMotion) private var reducesMotion

    func body(content: Content) -> some View {
        content.animation(reducesMotion ? nil : theme.motion.animation(speed), value: value)
    }
}

private struct DSInputAccessibility: ViewModifier {
    let label: String?
    let placeholder: String
    @Environment(\.dsFormContext) private var form

    func body(content: Content) -> some View {
        content
            .accessibilityLabel(label ?? form?.label ?? placeholder)
            .accessibilityHint([
                form?.requirement,
                form?.note,
            ].compactMap(\.self).filter { !$0.isEmpty }.joined(separator: ". "))
    }
}

/// Lays views out in rows and wraps where the width ends.
/// The room after an item of a flow, when it is not the flow's own.
struct DSInputFlowGap: LayoutValueKey {
    static let defaultValue: CGFloat? = nil
}

struct DSInputFlow: Layout {
    let spacing: CGFloat
    let lineSpacing: CGFloat
    /// Whether items stand in the middle of their line and not at its top.
    var isCentered = false

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let frames = frames(subviews, width: proposal.width ?? .infinity)
        return CGSize(width: frames.map(\.maxX).max() ?? 0, height: frames.map(\.maxY).max() ?? 0)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        for (subview, frame) in zip(subviews, frames(subviews, width: proposal.width ?? bounds.width)) {
            subview.place(at: CGPoint(x: bounds.minX + frame.minX, y: bounds.minY + frame.minY), proposal: ProposedViewSize(frame.size))
        }
    }

    private func frames(_ subviews: Subviews, width: CGFloat) -> [CGRect] {
        var origin = CGPoint.zero
        var frames: [CGRect] = []
        var line = 0
        func endLine() {
            let height = frames[line...].map(\.height).max() ?? 0
            if isCentered { for index in frames.indices[line...] { frames[index].origin.y += (height - frames[index].height) / 2 } }
            origin = CGPoint(x: 0, y: origin.y + height + lineSpacing)
            line = frames.count
        }
        for subview in subviews {
            var size = subview.sizeThatFits(.unspecified)
            if size.width > width { size = subview.sizeThatFits(ProposedViewSize(width: width, height: nil)) }
            if origin.x > 0, origin.x + size.width > width { endLine() }
            frames.append(CGRect(origin: origin, size: size))
            origin.x += size.width + (subview[DSInputFlowGap.self] ?? spacing)
        }
        endLine()
        return frames
    }
}

/// Columns as wide as the widest of them, or sharing the whole width.
struct DSEqualColumns: Layout {
    let spacing: CGFloat
    let fillsWidth: Bool

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        guard !subviews.isEmpty else { return .zero }
        let gaps = spacing * CGFloat(subviews.count - 1)
        let widest = subviews.map { $0.sizeThatFits(.unspecified).width }.max() ?? 0
        let ideal = widest * CGFloat(subviews.count) + gaps
        let width = proposal.width.map { fillsWidth ? $0 : min($0, ideal) } ?? ideal
        guard width.isFinite else { return CGSize(width: ideal, height: height(subviews, column: widest)) }
        return CGSize(width: width, height: height(subviews, column: (width - gaps) / CGFloat(subviews.count)))
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        guard !subviews.isEmpty else { return }
        let column = (bounds.width - spacing * CGFloat(subviews.count - 1)) / CGFloat(subviews.count)
        for (index, subview) in subviews.enumerated() {
            let x = bounds.minX + CGFloat(index) * (column + spacing)
            subview.place(at: CGPoint(x: x, y: bounds.minY), proposal: ProposedViewSize(width: column, height: bounds.height))
        }
    }

    private func height(_ subviews: Subviews, column: CGFloat) -> CGFloat {
        subviews.map { $0.sizeThatFits(ProposedViewSize(width: max(0, column), height: nil)).height }.max() ?? 0
    }
}
