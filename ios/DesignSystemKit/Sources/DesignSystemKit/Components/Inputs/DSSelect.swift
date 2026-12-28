import SwiftUI

/// A field that opens a menu to pick one value.
public struct DSSelect<Value: Hashable>: View {
    public typealias Shape = DSSelectShape

    private let options: [DSInputOption<Value>]
    @Binding private var selection: Value?
    private let placeholder: String
    private let shape: Shape
    private let isError: Bool
    private let label: String?
    @State private var isOpen = false
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsFormContext) private var form
    @Environment(\.dsSelectShowsOpen) private var showsOpen

    public init(
        _ options: [DSInputOption<Value>],
        selection: Binding<Value?>,
        placeholder: String,
        shape: Shape = .field,
        isError: Bool = false,
        accessibilityLabel: String? = nil
    ) {
        self.options = options
        _selection = selection
        self.placeholder = placeholder
        self.shape = shape
        self.isError = isError
        label = accessibilityLabel
    }

    public var body: some View {
        VStack(alignment: .leading, spacing: theme.space.xs) {
            trigger
            // Shown open in the playground, the menu stays in the page and covers nothing.
            if showsOpen { menu }
        }
    }

    private var trigger: some View {
        Button { isOpen = true } label: { EmptyView() }
            .buttonStyle(DSControlStyle { phase in
                DSSelectTrigger(
                    text: selected?.label ?? placeholder,
                    isFilled: selected != nil,
                    shape: shape,
                    isOpen: isOpen || showsOpen,
                    isError: isError || form?.isError == true,
                    phase: phase
                )
            })
            .dsInputAccessibility(label: label, placeholder: placeholder)
            .accessibilityValue(selected?.label ?? placeholder)
            .modifier(DSMenuPresenter(isPresented: $isOpen, sections: sections, matchesAnchorWidth: shape == .field))
    }

    private var sections: [[DSMenu.Item]] {
        [options.map { option in .checked(option.label, isOn: option.value == selection) { selection = option.value } }]
    }

    private var menu: DSMenu {
        var menu = DSMenu(sections)
        menu.fillsWidth = shape == .field
        return menu
    }

    private var selected: DSInputOption<Value>? { options.first { $0.value == selection } }
}

public enum DSSelectShape: String, CaseIterable, Sendable { case field, chip }

public extension View {
    /// Shows a Select inside with its menu open, in the page flow. For the playground and captures only.
    func dsSelectShowsOpen(_ isOpen: Bool = true) -> some View { environment(\.dsSelectShowsOpen, isOpen) }
}

private extension EnvironmentValues {
    @Entry var dsSelectShowsOpen = false
}

// MARK: - Trigger

private struct DSSelectTrigger: View {
    let text: String
    let isFilled: Bool
    let shape: DSSelectShape
    let isOpen: Bool
    let isError: Bool
    let phase: DSControlPhase
    @Environment(\.dsTheme) private var theme

    var body: some View {
        switch shape {
        case .field: field
        case .chip: chip
        }
    }

    private var field: some View {
        let theme = theme.offGlass
        let look = DSFieldLook(input: theme.component("select"))
        return HStack(spacing: theme.space.sm) {
            Text(text)
                .dsTextStyle(look.text)
                .foregroundStyle(isFilled ? theme.colors.text : theme.colors.textMuted)
                .lineLimit(1)
                .frame(maxWidth: .infinity, alignment: .leading)
            DSSelectIndicator().foregroundStyle(theme.colors.textMuted)
        }
        .dsFieldFrame(look, DSFieldStatus(isActive: isOpen, isError: isError, isPressed: phase.isPressed))
        .dsFocusRing(radius: look.radius, isFocused: phase.isFocused)
    }

    private var chip: some View {
        let style = theme.component("chips")
        let plain = theme.chipBox(style, isSelected: isFilled)
        var fill = plain.fill
        if isError {
            fill.border = theme.colors.danger
            fill.borderWidth = max(style.stroke("stroke"), theme.stroke.thin)
        }
        return HStack(spacing: theme.space.xs) {
            Text(text).dsTextStyle(style.text("text")).lineLimit(1)
            DSSelectIndicator()
        }
        .dsChipPadding(style)
        .modifier(DSBoxModifier(box: DSBox(fill, radius: plain.radius), isPressed: phase.isPressed))
        .dsFocusRing(radius: plain.radius, isFocused: phase.isFocused)
    }
}

/// The sign that a menu opens, in the current foreground colour.
private struct DSSelectIndicator: View {
    private enum Indicator: String, CaseIterable { case chevron, caret, arrows }

    @Environment(\.dsTheme) private var theme
    @DSIconScale private var scale

    var body: some View {
        let size = theme.size.iconSm * scale
        switch theme.component("select").option("indicator", as: Indicator.self) {
        case .chevron: DSGlyphView(glyph: .chevronDown, size: size)
        case .caret:
            Path { path in
                path.move(to: .zero)
                path.addLine(to: CGPoint(x: size * 0.7, y: 0))
                path.addLine(to: CGPoint(x: size * 0.35, y: size * 0.42))
                path.closeSubpath()
            }
            .fill()
            .frame(width: size * 0.7, height: size * 0.42)
        case .arrows:
            // The glyphs' empty margins overlap.
            VStack(spacing: size * -0.36) {
                DSGlyphView(glyph: .chevronUp, size: size)
                DSGlyphView(glyph: .chevronDown, size: size)
            }
            .padding(.vertical, size * -0.18)
        }
    }
}
