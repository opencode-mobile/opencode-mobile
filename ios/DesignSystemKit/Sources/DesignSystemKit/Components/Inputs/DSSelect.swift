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
    @State private var anchor = DSSelectAnchor()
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
            if showsOpen { menu.frame(minWidth: menuWidth).fixedSize(horizontal: shape == .chip, vertical: true) }
        }
    }

    private var trigger: some View {
        Button { setOpen(true) } label: { EmptyView() }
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
            .dsInputAccessibility(label: label, placeholder: placeholder, isError: isError)
            .accessibilityValue(selected?.label ?? placeholder)
            .onGeometryChange(for: CGRect.self) { $0.frame(in: .global) } action: { anchor.frame = $0 }
            .modifier(DSSelectPresentation(isOpen: isOpen, close: { setOpen(false) }) {
                DSSelectPopup(anchor: anchor.frame, width: menuWidth, matchesAnchor: shape == .field, close: { setOpen(false) }) { menu }
                    .environment(\.dsTheme, theme)
            })
    }

    private var menu: some View {
        DSSelectMenu(options: options, selection: selection) { value in
            selection = value
            setOpen(false)
        }
    }

    private var selected: DSInputOption<Value>? { options.first { $0.value == selection } }

    /// The least width of the menu; a chip is too narrow to set it alone.
    private var menuWidth: CGFloat { shape == .chip ? theme.size.touch * 4 : 0 }

    /// The menu draws its own entrance, so the platform's slide is off.
    private func setOpen(_ open: Bool) {
        var transaction = Transaction()
        transaction.disablesAnimations = true
        withTransaction(transaction) { isOpen = open }
    }
}

public enum DSSelectShape: String, CaseIterable, Sendable { case field, chip }

public extension View {
    /// Shows a Select inside with its menu open, in the page flow. For the playground and captures only.
    func dsSelectShowsOpen(_ isOpen: Bool = true) -> some View { environment(\.dsSelectShowsOpen, isOpen) }
}

private extension EnvironmentValues {
    @Entry var dsSelectShowsOpen = false
}

/// Where the trigger is on screen. A class, so scrolling the page does not redraw the field.
@MainActor
private final class DSSelectAnchor {
    var frame = CGRect.zero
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
        let look = DSFieldLook(input: theme.component("select"))
        return HStack(spacing: theme.space.sm) {
            Text(text)
                .dsNaturalLineHeight()
                .dsTextStyle(look.text)
                .foregroundStyle(isFilled ? theme.colors.text : theme.colors.textSubtle)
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

    var body: some View {
        let size = theme.size.iconSm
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

// MARK: - Menu

/// A private stand-in that reads the Menu component's settings.
private struct DSSelectMenu<Value: Hashable>: View {
    let options: [DSInputOption<Value>]
    let selection: Value?
    let pick: (Value) -> Void
    @State private var active: Int?
    @FocusState private var isFocused: Bool
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let style = theme.component("menu")
        ViewThatFits(in: .vertical) {
            rows(style)
            ScrollView { rows(style) }
        }
        .dsBox(DSBox(
            theme.fill(.raised, stroke: style.stroke("stroke")),
            radius: style.radius("radius"),
            elevation: style.elevation("elevation")
        ))
        .focusable()
        .focused($isFocused)
        .focusEffectDisabled()
        .onKeyPress(keys: [.upArrow, .downArrow, .return, .space], action: handle)
        .onAppear { isFocused = true }
        .accessibilityElement(children: .contain)
    }

    private func rows(_ style: DSComponentStyle) -> some View {
        VStack(spacing: 0) {
            ForEach(Array(options.enumerated()), id: \.element.id) { index, option in
                row(option, isActive: index == activeIndex, style)
            }
        }
        .padding(theme.space.xs)
    }

    private func row(_ option: DSInputOption<Value>, isActive: Bool, _ style: DSComponentStyle) -> some View {
        let isSelected = option.value == selection
        let radius = max(0, style.radius("radius") - theme.space.xs)
        return Button { pick(option.value) } label: {
            HStack(spacing: theme.space.md) {
                Text(option.label)
                    .dsTextStyle(style.text("text"))
                    .multilineTextAlignment(.leading)
                    .frame(maxWidth: .infinity, alignment: .leading)
                DSIcon(.check, size: .small).opacity(isSelected ? 1 : 0)
            }
            .padding(.horizontal, theme.space.md)
            .frame(minHeight: style.size("itemHeight"))
        }
        .buttonStyle(.dsPressable(DSBox(theme.fill(isActive ? .sunken : .ghost), radius: radius)))
        .accessibilityAddTraits(isSelected ? .isSelected : [])
    }

    /// The highlighted row starts at the selection.
    private var activeIndex: Int { active ?? options.firstIndex { $0.value == selection } ?? 0 }

    private func handle(_ press: KeyPress) -> KeyPress.Result {
        guard !options.isEmpty else { return .ignored }
        switch press.key {
        case .upArrow: active = max(0, activeIndex - 1)
        case .downArrow: active = min(options.count - 1, activeIndex + 1)
        default: pick(options[activeIndex].value)
        }
        return .handled
    }
}

/// The menu over everything else on screen, next to its trigger. A tap outside or Escape closes it.
private struct DSSelectPopup<Menu: View>: View {
    let anchor: CGRect
    let width: CGFloat
    let matchesAnchor: Bool
    let close: () -> Void
    @ViewBuilder let menu: Menu
    @State private var isShown = false
    @Environment(\.dsTheme) private var theme
    @Environment(\.layoutDirection) private var layoutDirection

    var body: some View {
        GeometryReader { area in
            let bounds = area.frame(in: .global)
            // Layouts count from the leading edge, frames from the left.
            let x = layoutDirection == .rightToLeft ? bounds.maxX - anchor.maxX : anchor.minX - bounds.minX
            Color.clear
                .contentShape(Rectangle())
                .onTapGesture(perform: close)
                .ignoresSafeArea()
                .accessibilityHidden(true)
            DSSelectPlacement(
                anchor: CGRect(x: x, y: anchor.minY - bounds.minY, width: anchor.width, height: anchor.height),
                minWidth: width, matchesAnchor: matchesAnchor, gap: theme.space.xs, margin: theme.space.sm
            ) { menu }
        }
        .foregroundStyle(theme.colors.text)
        .opacity(isShown ? 1 : 0)
        .dsAnimates(.quick, value: isShown)
        .onAppear { isShown = true }
        .onKeyPress(.escape) {
            close()
            return .handled
        }
        .accessibilityAction(.escape, close)
    }
}

/// Below the anchor, or above it when there is more room.
private struct DSSelectPlacement: Layout {
    let anchor: CGRect
    let minWidth: CGFloat
    let matchesAnchor: Bool
    let gap: CGFloat
    let margin: CGFloat

    func sizeThatFits(proposal: ProposedViewSize, subviews _: Subviews, cache _: inout ()) -> CGSize {
        proposal.replacingUnspecifiedDimensions()
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        guard let menu = subviews.first else { return }
        let ideal = menu.sizeThatFits(.unspecified)
        let wanted = matchesAnchor ? anchor.width : max(anchor.width, minWidth, ideal.width)
        let width = max(0, min(wanted, bounds.width - 2 * margin))
        let below = bounds.height - anchor.maxY - gap - margin
        let above = anchor.minY - gap - margin
        let height = menu.sizeThatFits(ProposedViewSize(width: width, height: nil)).height
        let opensBelow = height <= below || below >= above
        let room = max(0, min(height, opensBelow ? below : above))
        let x = max(margin, min(anchor.minX, bounds.width - margin - width))
        let y = opensBelow ? anchor.maxY + gap : anchor.minY - gap - room
        menu.place(at: CGPoint(x: bounds.minX + x, y: bounds.minY + y), proposal: ProposedViewSize(width: width, height: room))
    }
}

/// The platform container that lifts the popup over the page. Everything visible is the popup's.
private struct DSSelectPresentation<Popup: View>: ViewModifier {
    let isOpen: Bool
    let close: () -> Void
    @ViewBuilder let popup: () -> Popup

    func body(content: Content) -> some View {
        let isPresented = Binding { isOpen } set: { if !$0 { close() } }
        #if os(iOS)
            content.fullScreenCover(isPresented: isPresented) { popup().presentationBackground(.clear) }
        #else
            content.popover(isPresented: isPresented) { popup() }
        #endif
    }
}
