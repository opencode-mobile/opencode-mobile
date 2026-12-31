import SwiftUI

/// Picks any number of options from a set.
public struct DSCheckbox: View {
    public enum Value: String, CaseIterable, Sendable { case unchecked, checked, indeterminate }

    fileprivate enum Mark: String, CaseIterable { case check, fill, cross }

    @Binding private var value: Value
    private let label: String
    /// Counts what the person changed.
    @State private var changes = 0
    @Environment(\.dsTheme) private var theme
    @DSIconScale private var scale

    /// A tap turns `indeterminate` into `checked`.
    public init(_ label: String, value: Binding<Value>) {
        self.label = label
        _value = value
    }

    public init(_ label: String, isChecked: Binding<Bool>) {
        self.init(label, value: Binding { isChecked.wrappedValue ? .checked : .unchecked } set: { isChecked.wrappedValue = $0 == .checked })
    }

    public var body: some View {
        Button { change(to: value == .checked ? .unchecked : .checked) } label: { EmptyView() }
            .buttonStyle(DSControlStyle { phase in
                DSChoiceRow(label: label) { box(phase) }
            })
            // The system says the state, "mixed" included, in the user's language.
            .accessibilityRepresentation { Toggle(sources: spokenParts, isOn: \.self) { Text(label) } }
            .dsTicks("checkbox", changes)
    }

    private func change(to new: Value) {
        guard new != value else { return }
        value = new
        changes += 1
    }

    /// Parts that differ read as mixed.
    private var spokenParts: [Binding<Bool>] {
        let parts = switch value {
        case .unchecked: [false]
        case .checked: [true]
        case .indeterminate: [true, false]
        }
        return parts.map { part in Binding { part } set: { change(to: $0 ? .checked : .unchecked) } }
    }

    private func box(_ phase: DSControlPhase) -> some View {
        let style = theme.component("checkbox")
        let tone = style.tone("onColor")
        let line = max(style.stroke("stroke"), theme.stroke.thin)
        let mark = style.option("mark", as: Mark.self)
        let radius = style.radius("radius")
        let side = theme.size.iconLg * scale
        var fill = DSFillStyle(background: theme.offGlass.colors.surface, content: theme.colors.text, border: theme.colors.borderControl, borderWidth: line)
        if value != .unchecked {
            if mark == .fill {
                fill.content = theme.marks[tone.paintRole]
                fill.border = fill.content
            } else {
                fill = theme.fill(.solid, tone: tone, stroke: line)
            }
        }
        return DSCheckboxMark(value: value, mark: mark.glyph, side: side - 2 * line, radius: radius / 2)
            .frame(width: side, height: side)
            .modifier(DSBoxModifier(box: DSBox(fill, radius: radius).solid(in: theme), isPressed: phase.isPressed))
            .dsFocusRing(radius: radius, isFocused: phase.isFocused)
            .dsAnimates(.quick, value: value)
    }
}

private extension DSCheckbox.Mark {
    /// Nil for a filled square.
    var glyph: DSGlyph? {
        switch self {
        case .check: .check
        case .cross: .close
        case .fill: nil
        }
    }
}

/// The sign inside the box, in the box's content colour. `side` is the room inside the border.
private struct DSCheckboxMark: View {
    let value: DSCheckbox.Value
    let mark: DSGlyph?
    let side: CGFloat
    let radius: CGFloat
    @Environment(\.dsTheme) private var theme

    var body: some View {
        switch value {
        case .unchecked: Color.clear
        case .indeterminate: Rectangle().frame(width: side * 0.56, height: max(theme.stroke.thick, side * 0.14))
        case .checked:
            if let mark {
                DSGlyphView(glyph: mark, size: side * 0.88)
            } else {
                dsShape(radius).frame(width: side * 0.64, height: side * 0.64)
            }
        }
    }
}
