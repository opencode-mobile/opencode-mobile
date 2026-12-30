import SwiftUI

/// Picks exactly one option from a short set.
public struct DSRadioGroup<Value: Hashable>: View {
    public typealias Axis = DSRadioGroupAxis

    private let options: [DSInputOption<Value>]
    @Binding private var selection: Value?
    private let axis: Axis
    private let label: String
    /// Counts what the person changed.
    @State private var changes = 0
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsPreviewState) private var previewState

    /// A nil selection is a group nobody has answered yet.
    public init(_ options: [DSInputOption<Value>], selection: Binding<Value?>, axis: Axis = .stack, accessibilityLabel: String) {
        self.options = options
        _selection = selection
        self.axis = axis
        label = accessibilityLabel
    }

    public var body: some View {
        Group {
            switch axis {
            case .stack: VStack(alignment: .leading, spacing: 0) { buttons }
            case .row: DSInputFlow(spacing: theme.space.lg, lineSpacing: 0) { buttons }
            }
        }
        .accessibilityElement(children: .contain)
        .accessibilityLabel(label)
        .dsTicks("radioGroup", changes)
    }

    private func change(to new: Value) {
        guard new != selection else { return }
        selection = new
        changes += 1
    }

    private var buttons: some View {
        ForEach(options) { option in
            let isSelected = option.value == selection
            Button { change(to: option.value) } label: { EmptyView() }
                .buttonStyle(DSControlStyle { phase in
                    DSChoiceRow(label: option.label) { DSRadioRing(isSelected: isSelected, phase: phase) }
                })
                // A state shown in the playground belongs to the first option.
                .environment(\.dsPreviewState, option.value == options.first?.value ? previewState : nil)
                .accessibilityLabel(option.label)
                .accessibilityAddTraits(isSelected ? .isSelected : [])
        }
    }
}

public enum DSRadioGroupAxis: String, CaseIterable, Sendable { case stack, row }

private struct DSRadioRing: View {
    private enum Mark: String, CaseIterable { case dot, fill }

    let isSelected: Bool
    let phase: DSControlPhase
    @Environment(\.dsTheme) private var theme
    @DSIconScale private var scale

    var body: some View {
        let style = theme.component("radioGroup")
        let tone = style.tone("onColor")
        let line = max(style.stroke("stroke"), theme.stroke.thin)
        let showsDot = isSelected && style.option("mark", as: Mark.self) == .dot
        let side = theme.size.iconLg * scale
        Circle()
            .fill(showsDot ? theme.marks[tone.paintRole] : .clear)
            .frame(width: (side - 2 * line) / 2, height: (side - 2 * line) / 2)
            .frame(width: side, height: side)
            // Always a circle, whatever the style's radii.
            .modifier(DSBoxModifier(box: DSBox(fill(tone, line, showsDot: showsDot), radius: side / 2).solid(in: theme), isPressed: phase.isPressed))
            .dsFocusRing(radius: side / 2, isFocused: phase.isFocused)
            .dsAnimates(.quick, value: isSelected)
    }

    private func fill(_ tone: DSTone, _ line: CGFloat, showsDot: Bool) -> DSFillStyle {
        guard !isSelected || showsDot else { return theme.fill(.solid, tone: tone, stroke: line) }
        return DSFillStyle(
            background: theme.offGlass.colors.surface,
            content: theme.colors.text,
            border: showsDot ? theme.marks[tone.paintRole] : theme.colors.borderControl,
            borderWidth: line
        )
    }
}
